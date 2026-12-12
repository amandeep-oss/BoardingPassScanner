"""Build the offline boarding pass location map. See docs/airports.md."""
import argparse
import csv
import json
import re
import subprocess
from pathlib import Path

TOOLS = Path(__file__).resolve().parent
ASSET = TOOLS.parent / "app/src/main/assets/airport-cities.json"
OVERRIDES = TOOLS / "airport-overrides.json"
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


def generate(folder, previous, overrides):
    cities = unique((r["code"], r["name"]) for r in read_json(folder / "cities.json"))
    locations = unique((r["code"], r) for r in read_json(folder / "airports.json"))
    # Strip stray left-to-right embedding marks in the English feed.
    primary = {code: cities[row["city_code"]].lstrip("\u202a").strip()
               for code, row in locations.items()}
    with (folder / "airports.csv").open(encoding="utf-8-sig", newline="") as stream:
        airports = unique((r["iata_code"], r) for r in csv.DictReader(stream) if r["iata_code"])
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
    return merged, primary, airports, locations


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", nargs="?", type=Path, help="Directory for source files and review.csv")
    parser.add_argument("--download", action="store_true", help="Fetch new source files using curl")
    parser.add_argument("--write", action="store_true", help="Apply the reviewed snapshot")
    args = parser.parse_args()
    previous = read_json(ASSET)
    overrides = read_json(OVERRIDES)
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
        print(f"Validated {len(previous)} unique location codes")
        return

    folder = args.folder.resolve()
    if folder.is_relative_to(ASSET.parent):
        parser.error("Keep the source files outside the packaged assets")
    if args.download:
        folder.mkdir(parents=True, exist_ok=True)
        for name, url in SOURCES.items():
            subprocess.run(["curl", "-fsSL", "--retry", "2", "--max-time", "90",
                            url, "-o", str(folder / name)], check=True)

    merged, primary, airports, locations = generate(folder, previous, overrides)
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
    if args.write:
        tmp = ASSET.with_suffix(".tmp")
        tmp.write_bytes(encode(merged))
        tmp.replace(ASSET)


if __name__ == "__main__":
    main()
