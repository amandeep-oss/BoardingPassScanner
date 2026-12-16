# Updating airport and city labels

The scanner and the flight log share [airport-cities.json](../app/src/main/assets/airport-cities.json).
Each three-letter code maps directly to an English destination label. The app reads the
map once in the background. All lookup data ships in the APK and works offline. An
unknown code still appears on the pass with its city label blank.

The flight log estimates direct distances using [airport-coordinates.bin](../app/src/main/assets/airport-coordinates.bin).
Each covered code maps to latitude and longitude rounded to two decimal places from
[OurAirports](https://ourairports.com/data/). The app omits distance when a position is
unknown. Review updates in `coordinates.csv`, including removals and reassigned codes.

The binary starts with the SHA-256 digest of the sorted city codes concatenated as
UTF-8. Each code in that order has two signed big-endian 16-bit integers holding
latitude and longitude in hundredths of a degree. Two values of −32768 mark a
missing position. The app checks the digest before pairing codes and positions.
Regenerate both assets together when the set of city codes changes. NYS uses
the adjacent grid point to its south to keep it distinct from TSS after rounding.

For codes missing from the IATA column, [airport-aliases.csv](../tools/airport-aliases.csv)
links historical, alternate and domestic codes to the OurAirports record ID. For
example, KIV and RMO share one airfield. The name in the CSV is a review aid.
Only the ID selects the coordinates. The generator stops if an ID disappears or
an alias gets a direct IATA assignment. Check the new assignment and remove the
obsolete alias before regenerating.

To add an alias, compare the country, facility name, former codes and location
against the Travelpayouts entry or other records for that specific airfield.
Keywords can refer to unrelated locations. Avoid assigning the nearest airport
or a city centre to an unmatched code. Leave ambiguous codes and surface
transport stops without a flight distance.

## Refresh procedure

Use Python 3.9 or later and curl from the repository root. Start from a clean checkout
so the existing map can act as the historical baseline. Run a refresh when a code
changes or a new airport opens. A quarterly review is a reasonable default.

1. Download the three feeds into a fresh temporary directory and preview the changes.

   ```sh
   snapshot=$(mktemp -d)
   python3 tools/update_airports.py "$snapshot" --download
   open "$snapshot/review.csv" "$snapshot/coordinates.csv"
   ```

2. Review added and changed labels, country conflicts, historical fallbacks and
   overrides. The CSV includes the previous label, proposed label and both sources.
   A municipality can differ from the destination travelers recognize. Check
   ambiguous cases with the airport or airline and [IATA's code search](https://www.iata.org/en/publications/directories/code-search/).
   Put decisions in [airport-overrides.json](../tools/airport-overrides.json).
   Rerun `python3 tools/update_airports.py "$snapshot"` after edits. Save a copy of
   the report before applying if you want to keep the original comparison.

3. Write from the same snapshot, then validate. Only the first step uses the network.

   ```sh
   python3 tools/update_airports.py "$snapshot" --write
   python3 tools/update_airports.py
   python3 tools/update_airports.py "$snapshot"
   ./gradlew :app:assembleFullDebug :app:assembleFullRelease :app:lintFullDebug :app:lintKotlin
   unzip -lv app/build/outputs/apk/full/release/app-full-release-unsigned.apk | grep -E 'airport-(cities|coordinates)'
   ```

   The second preview should report zero additions and changes. The column named
   Size in the unzip output is the compressed asset size. The no-argument check
   also runs in GitHub Actions. It checks canonical JSON, unique codes, nonempty
   printable labels, the overrides and a minimum entry count. It cannot confirm
   whether a destination name is geographically correct.

4. Test a new route in the scanner and open an existing saved flight. Check a metro
   pair such as JFK/LGA, a historical pair such as KIV/RMO and any changed codes.
   Commit the generated map alongside any override or script edits. Keep downloads
   and review reports outside the app. Retain the snapshot separately if exact
   reproduction is needed because the feeds change over time.

## Sources and precedence

The [generator](../tools/update_airports.py) contains the download URLs. Highest
priority comes first.

1. **Reviewed overrides** cover conflicting codes, familiar destination names and
   missing municipalities. Examples include [Navi Mumbai](https://www.nmiairport.co.in/)
   for NMI, [Jaén](https://www.latamairlines.com/pe/es/destinos/vuelos-desde-lima-a-jaen)
   for JAE and [Cabo San Lucas](https://www.inm.gob.mx/static/pdf/ANEXO_IATA.pdf)
   for CSW. Check overrides again on each refresh.
2. **[Travelpayouts / Aviasales](https://support.travelpayouts.com/hc/en-us/articles/360018907280-Flight-data-by-Aviasales)**
   supplies English city names. Join each location's city_code to the city table.
   Keep inactive locations, rail and bus connections, and domestic Cyrillic codes.
   Filtering by flightable loses codes found on older passes and some scheduled routes.
3. **The committed map** keeps a label when its code disappears from the primary feed.
   These rows appear as retained in the next report. Check them against the supplied
   OurAirports municipality and update overrides when needed.
4. **[OurAirports](https://ourairports.com/data/)** fills remaining gaps from
   airports.csv using iata_code and municipality. The generator stops if a new code
   has no usable label. Add a verified override for it. Check the
   [column definitions](https://ourairports.com/help/data-dictionary.html) if the feed changes.

Each code has one label. When a code is reassigned, prefer the current destination.
Old passes with that same code will also show the current label. To retire a mistaken
fallback that no longer exists in either feed, remove it from both the baseline and
any override, regenerate, and document why in the commit. Restore the previous
committed map from Git if the baseline is missing.

## Initial migration

On 2026-12-12 the original two tables from commit `2ba487e` were joined using
airport.city_code and city.code. That baseline preserved 3,675 distinct location
codes. The first refresh contained 10,928 codes, adding 7,253 and changing 271
display labels. The old tables remain available in Git history.
