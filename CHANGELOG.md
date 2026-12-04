# Change Log

## [Unreleased]

## [11.0.0] - 2026-12-04

### Removed

- **iOS (breaking):** removed `encode()` and the `Encode` constants. Encoding was only available on iOS. Use a dedicated QR code generator library instead.
- Removed the unused npm dependencies `nopt` and `shelljs`, and the dev dependency `pluginpub`.

### Changed

- Tests now run on current Jasmine instead of the unmaintained `jasmine-node`.

## [10.0.0] - 2026-12-02

### Changed

- **Android (breaking):** replaced the ZXing scanner (legacy Camera API) with CameraX and Google ML Kit barcode scanning. Scanning is faster and more reliable. Tap the preview to focus.
- **Android (breaking):** now requires cordova-android 13 or later (CameraX needs compileSdk 34). You can override library versions with the `ANDROIDX_CAMERA_VERSION` and `MLKIT_BARCODE_SCANNING_VERSION` variables.
- Android: the options `saveHistory` and `resultDisplayDuration` are no longer used. The formats `RSS_14`, `RSS_EXPANDED`, `MAXICODE`, `MSI`, `PLESSEY` and `UPC_EAN_EXTENSION` are no longer supported.
- Android: removed the unused `FLASHLIGHT` permission. The camera is now declared as an optional feature (`android.hardware.camera.any`).
- iOS: the scanner opens immediately (the 1 s delay is removed), and a code is accepted after 2 consistent reads instead of 7.
- iOS: the capture session now starts and stops on a background queue, and detection runs on a dedicated high-priority queue.
- iOS: added automatic zoom on devices with a long minimum focus distance (iPhone 13 Pro and later), so small barcodes are easier to read.

### Fixed

- iOS: the torch toggle now checks the torch state (it used to check the flash) and controls the active camera.
- iOS: a success callback could fire twice.

## [9.0.0] - 2024-01-24

### Changed

- refactor deprecated methods
- removed deprecated version
- updated dependencies
