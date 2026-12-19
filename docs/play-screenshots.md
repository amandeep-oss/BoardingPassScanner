# Google Play phone screenshots

Run the same Compose Preview Screenshot Testing and Docker workflow as Got Your Number and NYC Airports from this checkout.

```sh
./scripts/generate_marketing_screenshots.sh --webp
```

Use the project's usual Android SDK and JDK 25. Start Docker and build the shared
`app-store-screenshot-tools:chromium-geometric-111` image with
`docker/build-image.sh` in the sibling `AppStoreMarketingScreenshotsTools` checkout.
Set `MARKETING_TOOLS_REPO_DIR` if that checkout lives elsewhere.

The wrapper runs `updateFullDebugScreenshotTestDefaultTestSuite` for seven Pixel 9 views.
The fixtures in `app/src/screenshotTest/kotlin/ca/amandeep/bcbpscanner/marketing`
provide sample flight details and Drive state. They read the three existing
illustrations from `hosting/posters/manifest.json` and the local WebP files.
The previews load the app’s bundled airport names synchronously because
Compose does not run application startup. A missing city label fails the render.
The camera fixtures in `app/src/screenshotTest/camera/` use generated scenes
with separately typeset sample data. Only Paris appears in focus. Its PDF417
contains a sample notice. These fixtures are excluded from app builds.

Use these photographed layouts as references when replacing the fixtures.
Measurements are approximate image coordinates, not airline specifications.

- [Air France](https://flight-report.com/en/report/21319/Air-France-AF1240-Paris-CDG-Amsterdam-AMS/)
  shows a roughly 856 × 344 sheet at 950 px photo width. The code spans
  86–93% of the width. The sample uses the first flight block and leaves
  the second blank. The photo shows two legs departing from Europe.
- [JAL JL005](https://thepointsengineer.com/japan-airlines-first-class/)
  shows a foreshortened pass with a perforation near 72%, boxed gate and
  boarding time and an outlined F. The paper ratio is an estimate.
- [Emirates](https://livefromalounge.com/review-emirates-first-class-lounge-dubai-concourse-b/)
  shows cyan stock about 2.4 times as wide as tall with a stub at 74%.
  Neither this front nor the photographed JAL front shows a barcode.

The fixtures approximate the photographed typography and branding.
The source photos and real passenger details are excluded from the exports.
No emulator, account login or poster download is needed.

Edit the captions, highlights, order and composition in
`images/frames/marketing_jobs.yaml`. The shared runner replaces the generated
files in `images/frames/output/` and clears the temporary marketing references
after a successful run. Keep the WebP exports in Git. The PNGs are for Play
Console upload. Running without `--webp` replaces the output with PNGs only.

Inspect the six 1440 × 2560 PNGs before uploading. Check that the entire clock
and signal icons clear both rounded corners, that the clock is level with the
camera on each phone, and that both destination stamps remain visible.
Check the city labels on all three passes (New York to Paris, Dubai to
New York and New York to Tokyo). The compact flight log uses codes only.
The raw Pixel 9 renders are under
`app/build/intermediates/fullDebug/updateFullDebugScreenshotTestDefaultTestSuite/results/rendered/`.
This workflow does not publish anything.
