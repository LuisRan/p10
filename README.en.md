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

## Augmented reality

Open **Abrir realidad aumentada → Iniciar RA**, grant camera access, and move the phone slowly over a well-lit table. Tap a detected horizontal plane to place the satellite. **Girar satélite** rotates it and tapping another point on a plane relocates it. The camera pauses after 90 seconds or when leaving the view.

Android requires [ARCore hardware](https://developers.google.com/ar/devices/) and Google Play Services for AR, or the [x86 virtual-scene emulator](https://developers.google.com/ar/develop/java/emulator). A supported physical iPhone or iPad is required for ARKit. `ios/build.sh device` builds the arm64 device app. Apply the appropriate signing and provisioning to install it on a device.

## Android TV and synchronization

Build `./gradlew :mobile:assembleDebug :tv:assembleDebug`. Install `tv/build/outputs/apk/debug/tv-debug.apk` on a TV or an Android TV virtual device. Open **Órbita QR TV** and enter the viewer token in **Configurar conexión**. Emulators on the same computer connect to `http://10.0.2.2:8080`. Use a shared HTTPS endpoint on physical devices.

Scan or enter `p10:v1:lunar` on the phone and tap **Enviar ficha a Android TV**. The TV automatically checks for new selections. Use the remote to select exhibit details and press Back to return. Stop and restart the demo service to exercise the error and reconnection states. The local solar exhibit, its QR, the filter and installed AR capabilities work without the exchange backend.

[Test matrix, captures and limits](README%20for%20IAS/Pruebas.md) · [Sprint and contribution](README%20for%20IAS/Entrega.md)
