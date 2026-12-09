# Órbita QR

Práctica 10 de Desarrollo de aplicaciones móviles nativas, ESCOM. Un QR abre la ficha de un satélite en el móvil y permite enviarla a una aplicación independiente de Android TV.

[English](README.en.md) · [Arquitectura y Sprint](README%20for%20IAS/Arquitectura.md)

## Servicio de demostración

Se necesita Node.js 22 o posterior. Usa dos valores distintos generados con `openssl rand -hex 24`.

```sh
export P10_PRESENTER_TOKEN='<token del móvil>'
export P10_VIEWER_TOKEN='<token de la TV>'
node service/server.mjs
```

`curl http://127.0.0.1:8080/health` verifica que el servidor respondió. Ejecuta `node --test service/server.test.mjs` para probar el contrato. `./gradlew :shared:jvmTest` prueba el contrato QR en la JVM.

## Aplicaciones móviles

- Android. Instala Android SDK 36 y usa Java 17 o posterior. Ejecuta `./gradlew :mobile:assembleDebug` e instala `mobile/build/outputs/apk/debug/mobile-debug.apk` en Android 9 o posterior. El emulador del teléfono usa `http://10.0.2.2:8080`.
- iOS. Con Xcode y un simulador iOS 18 o posterior en Apple Silicon, ejecuta `ios/build.sh`, `xcrun simctl install booted ios/build/iphonesimulator/OrbitaQR.app` y `xcrun simctl launch booted mx.p10.ios`. El simulador usa `http://127.0.0.1:8080`.
- Abre **Configurar conexión** e ingresa tu token de presentador. Genera el QR de la ficha local y léelo desde una imagen o la cámara. También puedes ingresar `p10:v1:lunar` para comprobar la consulta. **Alternar filtro frío** cambia el color de la ficha.

| Android 37, QR generado | iOS 27.2, ficha local |
| --- | --- |
| ![Diálogo con el QR de la ficha solar](evidence/android-qr.png) | ![Órbita QR en iPhone 18 Pro Simulator](evidence/ios-home.png) |
