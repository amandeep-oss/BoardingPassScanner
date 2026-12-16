"""Build the offline boarding pass location map. See docs/airports.md."""
import argparse
import csv
import hashlib
import json
import re
import struct
import subprocess
from pathlib import Path

TOOLS = Path(__file__).resolve().parent
ASSET = TOOLS.parent / "app/src/main/assets/airport-cities.json"
COORDINATES = ASSET.with_name("airport-coordinates.bin")
OVERRIDES = TOOLS / "airport-overrides.json"
ALIASES = TOOLS / "airport-aliases.csv"
SOURCES = {
    "airports.json": "https://api.travelpayouts.com/data/en/airports.json",
    "cities.json": "https://api.travelpayouts.com/data/en/cities.json",
    "airports.csv": "https://davidmegginson.github.io/ourairports-data/airports.csv",
}


def unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate key: {key}")
        result[key] = value
    return result


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=unique)


def validate(mapping):
    for code, name in mapping.items():
        # Some historical and domestic codes use Cyrillic.
        if not re.fullmatch("[A-ZА-ЯЁ]{3}", code):
            raise ValueError(f"Unexpected location code: {code!r}")
        if not isinstance(name, str) or not name.strip() or name != name.strip() or not name.isprintable():
            raise ValueError(f"Invalid label for {code}: {name!r}")


def encode(mapping):
    return json.dumps(mapping, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode() + b"\n"


def read_aliases():
    with ALIASES.open(encoding="utf-8", newline="") as stream:
        return unique((r["code"], r["ourairports_id"]) for r in csv.DictReader(stream))


# One pair of signed hundredths of a degree per sorted city code.
PAIR = struct.Struct(">hh")
MISSING = (-32768, -32768)


def code_digest(labels):
    return hashlib.sha256("".join(sorted(labels)).encode()).digest()


def encode_coordinates(points, labels):
    data = bytearray(code_digest(labels))
    for code in sorted(labels):
        pair = [round(v * 100) for v in points[code]] if code in points else MISSING
        data.extend(PAIR.pack(*pair))
    return data


def read_coordinates(labels):
    data = COORDINATES.read_bytes()
    digest = code_digest(labels)
    if not data.startswith(digest) or len(data) != len(digest) + PAIR.size * len(labels):
        raise ValueError("Coordinates do not match the city code list")
    pairs = PAIR.iter_unpack(data[len(digest):])
    return {code: [lat / 100, lon / 100] for code, (lat, lon) in zip(sorted(labels), pairs)
            if (lat, lon) != MISSING}


def validate_coordinates(points, labels, aliases):
    if not aliases.keys() <= points.keys() <= labels.keys():
        raise ValueError("Check for missing aliases or coordinates without a label")
    if len(points) < 8000:
        raise ValueError("Incomplete airport coordinates")
    for code, (lat, lon) in points.items():
        if not (-90 <= lat <= 90 and -180 <= lon <= 180):
            raise ValueError(f"Invalid airport coordinates for {code}")


def coordinates(airports, labels, aliases):
    points = {code: [round(float(row[key]), 2) for key in ("latitude_deg", "longitude_deg")]
              for code, row in airports.items()}
    # The two East River facilities round to the same point. Use the adjacent
    # southern grid point for the seaplane base so the route stays measurable.
    if points.get("NYS") == points.get("TSS") == [40.74, -73.97]:
        points["NYS"][0] = 40.73
    validate_coordinates(points, labels, aliases)
    return points


def generate(folder, previous, overrides, aliases):
    cities = unique((r["code"], r["name"]) for r in read_json(folder / "cities.json"))
    locations = unique((r["code"], r) for r in read_json(folder / "airports.json"))
    # Strip stray left-to-right embedding marks in the English feed.
    primary = {code: cities[row["city_code"]].lstrip("\u202a").strip()
               for code, row in locations.items()}
    with (folder / "airports.csv").open(encoding="utf-8-sig", newline="") as stream:
        rows = unique((r["id"], r) for r in csv.DictReader(stream))
    airports = unique((r["iata_code"], r) for r in rows.values() if r["iata_code"])
    if len(primary) < 9000 or len(airports) < 8000:
        raise ValueError("Unexpectedly small source. Check for an incomplete download or schema change.")
    validate(primary)
    # Keep retired codes, fill gaps with municipalities, then prefer traveler-facing labels.
    merged = previous.copy()
    for code, row in airports.items():
        if code not in primary and code not in previous:
            merged[code] = row["municipality"].strip()
    merged.update(primary)
    merged.update(overrides)
    validate(merged)
    # Alias positions never supply city labels. A new direct assignment needs review.
    positions = airports.copy()
    for code, airport_id in aliases.items():
        if code in airports or airport_id not in rows or code not in merged:
            raise ValueError(f"Review airport alias {code} -> {airport_id} in {ALIASES}")
        positions[code] = rows[airport_id]
    return merged, primary, airports, locations, coordinates(positions, merged, aliases)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", nargs="?", type=Path, help="Directory for source files and review.csv")
    parser.add_argument("--download", action="store_true", help="Fetch new source files using curl")
    parser.add_argument("--write", action="store_true", help="Apply the reviewed snapshot")
    args = parser.parse_args()
    previous = read_json(ASSET)
    overrides = read_json(OVERRIDES)
    aliases = read_aliases()
    validate(previous)
    validate(overrides)
    if args.write and args.download:
        parser.error("Review the download first, then run with --write using the same folder")
    if args.folder is None:
        if args.download or args.write:
            parser.error("Specify a source directory")
        if (len(previous) < 10000 or ASSET.read_bytes() != encode(previous)
                or any(previous.get(k) != v for k, v in overrides.items())):
            raise ValueError("Check map size, canonical encoding and overrides")
        points = read_coordinates(previous)
        validate_coordinates(points, previous, aliases)
        if COORDINATES.read_bytes() != encode_coordinates(points, previous):
            raise ValueError("Check coordinate encoding")
        print(f"Validated {len(previous)} location codes and {len(points)} airport coordinates")
        return

    folder = args.folder.resolve()
    if folder.is_relative_to(ASSET.parent):
        parser.error("Keep the source files outside the packaged assets")
    if args.download:
        folder.mkdir(parents=True, exist_ok=True)
        for name, url in SOURCES.items():
            subprocess.run(["curl", "-fsSL", "--retry", "2", "--max-time", "90",
                            url, "-o", str(folder / name)], check=True)

    merged, primary, airports, locations, points = generate(folder, previous, overrides, aliases)
    with (folder / "review.csv").open("w", encoding="utf-8", newline="") as stream:
        report = csv.writer(stream)
        report.writerow(["code", "previous", "proposed", "Travelpayouts", "OurAirports municipality", "source",
                         "Travelpayouts country", "OurAirports country", "OurAirports name"])
        for code in sorted(merged):
            row = airports.get(code, {})
            if code in overrides:
                source = "override"
            elif code in primary:
                source = "Travelpayouts"
            elif code in previous:
                source = "retained"
            else:
                source = "OurAirports"
            country = locations.get(code, {}).get("country_code")
            conflict = row and country and country != row["iso_country"]
            if previous.get(code) != merged[code] or source != "Travelpayouts" or conflict:
                report.writerow([code, previous.get(code), merged[code], primary.get(code),
                                 row.get("municipality"), source, country, row.get("iso_country"), row.get("name")])
    print(f"{len(merged)} codes, {len(merged) - len(previous)} added, "
          f"{sum(merged[k] != v for k, v in previous.items())} changed. Review {folder / 'review.csv'}")
    old = read_coordinates(previous)
    with (folder / "coordinates.csv").open("w", encoding="utf-8", newline="") as stream:
        report = csv.writer(stream)
        report.writerow(["code", "previous", "proposed"])
        for code in sorted(old.keys() | points.keys()):
            if old.get(code) != points.get(code):
                report.writerow([code, old.get(code), points.get(code)])
    print(f"Review {folder / 'coordinates.csv'} for changes to airport positions")
    if args.write:
        COORDINATES.write_bytes(encode_coordinates(points, merged))
        tmp = ASSET.with_suffix(".tmp")
        tmp.write_bytes(encode(merged))
        tmp.replace(ASSET)


if __name__ == "__main__":
    main()
