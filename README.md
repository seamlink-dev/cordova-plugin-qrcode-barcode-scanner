# Cordova Plugin Qrcode Barcode Scanner
================================

## Installation

Install via repo url directly ( unstable )

    cordova plugin add @seamlink/cordova-plugin-qrcode-barcode-scanner

### Supported Platforms

- Android (cordova-android 13+): scanning uses [CameraX](https://developer.android.com/media/camera/camerax) and [Google ML Kit barcode scanning](https://developers.google.com/ml-kit/vision/barcode-scanning) (bundled model, works offline and without Google Play Services)
- iOS: scanning uses AVFoundation

### Optional Android variables

| Variable | Default | Notes |
|---|---|---|
| `ANDROIDX_CAMERA_VERSION` | `1.4.2` | CameraX 1.4.x needs compileSdk 34 (cordova-android 13). CameraX 1.5.x needs compileSdk 35 (cordova-android 14). |
| `MLKIT_BARCODE_SCANNING_VERSION` | `17.3.0` | `com.google.mlkit:barcode-scanning` |

```
cordova plugin add @seamlink/cordova-plugin-qrcode-barcode-scanner --variable ANDROIDX_CAMERA_VERSION="1.5.3"
```

## Using the plugin ##
The plugin creates the object `cordova.plugins.barcodeScanner` with the method `scan(success, fail)`.

The following barcode types are currently supported:

|  Barcode Type | Android | iOS |
|---------------|:-------:|:---:|
| QR_CODE       |    ✔    |  ✔  |
| DATA_MATRIX   |    ✔    |  ✔  |
| UPC_A         |    ✔    |  ✔  |
| UPC_E         |    ✔    |  ✔  |
| EAN_8         |    ✔    |  ✔  |
| EAN_13        |    ✔    |  ✔  |
| CODE_39       |    ✔    |  ✔  |
| CODE_93       |    ✔    |  ✔  |
| CODE_128      |    ✔    |  ✔  |
| CODABAR       |    ✔    |  ✖  |
| ITF           |    ✔    |  ✔  |
| RSS14         |    ✖    |  ✖  |
| PDF_417       |    ✔    |  ✔  |
| RSS_EXPANDED  |    ✖    |  ✖  |
| MSI           |    ✖    |  ✖  |
| AZTEC         |    ✔    |  ✔  |

`success` and `fail` are callback functions. Success is passed an object with data, type and cancelled properties. Data is the text representation of the barcode data, type is the type of barcode detected and cancelled is whether or not the user cancelled the scan.

A full example could be:
```js
   cordova.plugins.barcodeScanner.scan(
      function (result) {
          alert("We got a barcode\n" +
                "Result: " + result.text + "\n" +
                "Format: " + result.format + "\n" +
                "Cancelled: " + result.cancelled);
      },
      function (error) {
          alert("Scanning failed: " + error);
      },
      {
          preferFrontCamera : true, // iOS and Android
          showFlipCameraButton : true, // iOS and Android
          showTorchButton : true, // iOS and Android
          torchOn: true, // Android, launch with the torch switched on (if available)
          prompt : "Place a barcode inside the scan area", // Android
          formats : "QR_CODE,PDF_417", // default: all supported formats. Limiting formats makes scanning faster.
          orientation : "landscape", // Android only (portrait|landscape), default unset so it rotates with the device
          disableAnimations : true, // iOS
          disableSuccessBeep: false // iOS and Android
      }
   );
```

## Encoding a Barcode ##

The plugin creates the object `cordova.plugins.barcodeScanner` with the method `encode(type, data, success, fail)`. Encoding is only available on iOS.

Supported encoding types:

* TEXT_TYPE
* EMAIL_TYPE
* PHONE_TYPE
* SMS_TYPE

```
A full example could be:

   cordova.plugins.barcodeScanner.encode(cordova.plugins.barcodeScanner.Encode.TEXT_TYPE, "http://www.nytimes.com", function(success) {
            alert("encode success: " + success);
          }, function(fail) {
            alert("encoding failed: " + fail);
          }
        );
```

## Android quirks ##

- The Android scanner now uses CameraX and ML Kit instead of the ZXing library, and requires cordova-android 13 or later.
- The options `saveHistory` and `resultDisplayDuration` were ZXing-only and are now ignored. The scanner returns as soon as a code is read.
- The formats `RSS_14`, `RSS_EXPANDED`, `MAXICODE`, `MSI`, `PLESSEY` and `UPC_EAN_EXTENSION` are not supported by ML Kit. If you request them they are ignored, and a warning is logged.
- You can tap the camera preview to focus.

## iOS quirks ##

Since iOS 10 it's mandatory to add a `NSCameraUsageDescription` in the `Info.plist`.

`NSCameraUsageDescription` describes the reason that the app accesses the user's camera.
When the system prompts the user to allow access, this string is displayed as part of the dialog box. If you didn't provide the usage description, the app will crash before showing the dialog. Also, Apple will reject apps that access private data but don't provide an usage description.

To add this entry you can use the `edit-config` tag in the `config.xml` like this:

```
<edit-config target="NSCameraUsageDescription" file="*-Info.plist" mode="merge">
    <string>To scan barcodes</string>
</edit-config>
```

## Thanks on Github ##

So many -- check out the original [iOS](https://github.com/phonegap/phonegap-plugins/tree/DEPRECATED/iOS/BarcodeScanner),  [Android](https://github.com/phonegap/phonegap-plugins/tree/DEPRECATED/Android/BarcodeScanner) and
[BlackBerry 10](https://github.com/blackberry/WebWorks-Community-APIs/tree/master/BB10-Cordova/BarcodeScanner) repos.

## Licence ##

The MIT License

Copyright (c) 2010 Matt Kane

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
