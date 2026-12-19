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
* Framing screenshots with [framer](https://github.com/amandeepg/framer)

## Screenshots
<a href="https://raw.githubusercontent.com/amandeepg/BoardingPassScanner/master/images/framescr1.webp"><img src="images/framescr1.webp" width="45%"/></a> 
<a href="https://raw.githubusercontent.com/amandeepg/BoardingPassScanner/master/images/framescr2.webp"><img src="images/framescr2.webp" width="45%"/></a> 
<a href="https://raw.githubusercontent.com/amandeepg/BoardingPassScanner/master/images/framescr3.webp"><img src="images/framescr3.webp" width="45%"/></a> 
<a href="https://raw.githubusercontent.com/amandeepg/BoardingPassScanner/master/images/framescr4.webp"><img src="images/framescr4.webp" width="45%"/></a>

## DeltaDrop phone preview

Build **Boarding Pass Test** (`ca.amandeep.bcbpscanner.phonepreview`) with

```sh
./gradlew :app:assemblePhonePreviewRelease --quiet --console=plain
```

The signed APK at `app/build/outputs/apk/phonePreview/release/app-phonePreview-release.apk` installs alongside the regular app with separate data. Use this ARM64 variant for DeltaDrop.
