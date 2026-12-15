# Kaboas Nova Flashlight

A native Android flashlight application built with Java.

## Features
- Turn the device flashlight on and off using Android `CameraManager`.
- Check whether the device has an available flash unit before enabling the control.
- Integrate InMobi interstitial ads.
- Keep flashlight controls functional when an ad is unavailable.

## Permissions
- `CAMERA`: required to control the device flashlight on Android.
- `INTERNET` and `ACCESS_NETWORK_STATE`: used for ad requests and network status.
- `com.google.android.gms.permission.AD_ID`: advertising identifier support for the advertising SDK.

## Build
The Android APK is built with GitHub Actions. See the workflow runs in the Actions tab.
