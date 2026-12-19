<span><picture><img src="images/play_store_512_rounded.webp" width="256" alt="Logo icon"/></picture></span> &nbsp;&nbsp;
<a href='https://play.google.com/store/apps/details?id=ca.amandeep.bcbpscanner&pcampaignid=pcampaignidMKT-Other-global-all-co-prtnr-py-PartBadge-Mar2515-1'><img alt='Get it on Google Play' src='images/play_store_qr_code.webp' height="256"/></a> &nbsp;

# Boarding Pass Scanner

An Android app for scanning boarding passes to view the information encoded in them.

Some features of the app:
* Scan boarding passes, whether they are mobile boarding passes or printed ones.
* Get information about the flight, such as the airline, flight number, departure and arrival airports, departure and arrival times, and boarding time.
* See if the boarding pass is TSA PreCheck approved.

## Development

[Updating and validating the offline airport map](docs/airports.md)

[![Build with Gradle](https://github.com/amandeepg/BoardingPassScanner/actions/workflows/gradle.yml/badge.svg)](https://github.com/amandeepg/BoardingPassScanner/actions/workflows/gradle.yml)

Install JDK 25 and Android SDK Platform 37.2, then run `./gradlew assembleDebug --quiet --console=plain` from the repository root.

Use `./gradlew :app:assembleFullRelease` to build only the regular release APK. The `assembleRelease` task builds both flavors.

### Google Play signing

Run `python3 tools/sign_play_bundle.py /path/to/upload.jks alias` from a terminal.
Keep the keystore outside the checkout and enter passwords only at the hidden prompts.
The script builds the full release, checks the certificate against the Play upload
key, and verifies the signed bundle before writing
`app/build/outputs/bundle/fullRelease/boarding-pass-play.aab`. Use that file
only after the command succeeds. The Gradle bundle remains unsigned.

If Play approves an upload key reset, update the SHA-256 pin in the script using
the **Upload key** section in Play Console. Android OAuth clients for the Play
build use the separate **App signing key** SHA-1 and package `ca.amandeep.bcbpscanner`.

Run `./gradlew :app:connectedFullDebugAndroidTest` on a test emulator to exercise both barcode paths.
The tests generate fictional boarding passes as NV21 frames and image files. Filter Logcat by
`ScanMatrix` for the source, format, case, detection result and elapsed milliseconds.
File timings include image decoding. Camera timings start with a prepared frame and exclude focus and UI animation.

Built with:
* 100% Kotlin except included library code.
* UI in ~99% [Jetpack Compose](https://developer.android.com/jetpack/compose)
* [Kotlin Flow](https://kotlinlang.org/docs/flow.html)
* [Android ViewModels](https://developer.android.com/topic/libraries/architecture/viewmodel)
* On-device barcode scanning with [ZXing-C++](https://github.com/zxing-cpp/zxing-cpp) and [ML Kit](https://developers.google.com/ml-kit/vision/barcode-scanning)

## Screenshots

<a href="images/frames/output/01-pass.webp?raw=true"><img src="images/frames/output/01-pass.webp" alt="Decoded Air France boarding pass from New York to Paris" width="45%"/></a>
<a href="images/frames/output/02-scanner.webp?raw=true"><img src="images/frames/output/02-scanner.webp" alt="Camera scanning a printed boarding pass" width="45%"/></a>

<a href="images/frames/output/03-log.webp?raw=true"><img src="images/frames/output/03-log.webp" alt="Flight log grouped by month" width="45%"/></a>
<a href="images/frames/output/04-cities.webp?raw=true"><img src="images/frames/output/04-cities.webp" alt="New York and Tokyo destination posters on saved passes" width="45%"/></a>

<a href="images/frames/output/05-backup.webp?raw=true"><img src="images/frames/output/05-backup.webp" alt="Flight log export, import and Google Drive backup" width="45%"/></a>
<a href="images/frames/output/06-themes.webp?raw=true"><img src="images/frames/output/06-themes.webp" alt="Flight log in light and dark mode" width="45%"/></a>

To refresh the screenshots, start Docker and follow the [screenshot setup instructions](docs/play-screenshots.md). The script renders the Compose previews and applies the [frames and captions](images/frames/marketing_jobs.yaml) in Google Play listing order.

```sh
./scripts/generate_marketing_screenshots.sh --webp
```

## DeltaDrop phone preview

Build **Boarding Pass Test** (`ca.amandeep.bcbpscanner.phonepreview`) with

```sh
./gradlew :app:assemblePhonePreviewRelease --quiet --console=plain
```

The signed APK at `app/build/outputs/apk/phonePreview/release/app-phonePreview-release.apk` installs alongside the regular app with separate data. Use this ARM64 variant for DeltaDrop.
