# Órbita QR

Mobile development lab 10, ESCOM. Scan a QR to open a satellite exhibit on mobile and send it to a standalone Android TV app.

[Español](README.md) · [Architecture and Sprint](README%20for%20IAS/Arquitectura.md)

## Demo service

Use Node.js 22 or later. Generate two different tokens with `openssl rand -hex 24`, then set `P10_PRESENTER_TOKEN` and `P10_VIEWER_TOKEN` and run `node service/server.mjs`. The API listens on localhost port 8080.

Run `node --test service/server.test.mjs` for the exchange tests and `./gradlew :shared:jvmTest` for the shared QR contract tests.

## Mobile apps

- Android. With Android SDK 36 and Java 17 or later, run `./gradlew :mobile:assembleDebug`. Install `mobile/build/outputs/apk/debug/mobile-debug.apk` on Android 9 or later. The Android emulator connects to `http://10.0.2.2:8080`.
- iOS. With Xcode and an iOS 18 or later simulator on Apple Silicon, run `ios/build.sh`, then `xcrun simctl install booted ios/build/iphonesimulator/OrbitaQR.app` and `xcrun simctl launch booted mx.p10.ios`. The simulator connects to `http://127.0.0.1:8080`.
- Open **Configurar conexión**, enter the presenter token and generate a QR for the offline exhibit. Scan it from an image or the camera. You can also enter `p10:v1:lunar` to test the lookup. **Alternar filtro frío** applies a cool color filter to the card.

The [Spanish instructions](README.md#aplicaciones-móviles) include the Android and iOS screenshots.
