# Kaboas Nova

An Android utility app that keeps the flashlight and recording tools, with a separate Tools area.

## Included tools

- Flashlight, SOS, strobe and auto-off timer.
- Audio and screen recording, local library and voice-effect tools.
- Compass and Qibla direction.
- Calculator with arithmetic expressions and parentheses.
- Notes saved automatically on the device.
- Calendar date selection and event creation in the phone's calendar app.
- City weather using Open-Meteo (internet required).
- PDF and Word document selection, opened through a compatible viewer installed on the phone.
- Basic image editing: rotate, grayscale and save a copy.
- Basic video editing: trim a selected clip by start/end seconds and export MP4 with AndroidX Media3 Transformer.

## Build and signing

The app uses a permanent release keystore when these GitHub Actions repository secrets are configured:

- `RELEASE_KEYSTORE_BASE64` — base64-encoded private `.jks` or `.keystore` file.
- `RELEASE_KEY_ALIAS` — alias inside the keystore.
- `RELEASE_STORE_PASSWORD` — keystore password.
- `RELEASE_KEY_PASSWORD` — private-key password.

Add these under **Settings → Secrets and variables → Actions**. Never commit the keystore or passwords to this public repository.

Without all four secrets, GitHub Actions creates a debug-signed test APK and labels the artifact `kaboasnova-test-apk`. That file is only for device testing and must not be submitted to app stores. With the secrets configured, the workflow signs the APK with the same persistent key and labels the artifact `kaboasnova-release-apk`.

## Device compatibility

Minimum Android version: Android 6.0 (API 23). Media exports use the device's supported media codecs. Weather requires internet. PDF and Word viewing depends on a compatible app being installed.
