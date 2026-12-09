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

## Realidad aumentada

En el móvil, abre **Abrir realidad aumentada → Iniciar RA**. Concede permiso a la cámara, mueve el teléfono lentamente sobre una mesa bien iluminada y toca dentro del plano detectado. **Girar satélite** rota el contenido anclado. Otro toque dentro de un plano mueve el satélite. La app avisa cuando pierde y recupera el seguimiento y pausa la cámara al pasar 90 segundos o al salir de la vista.

- Android físico requiere un dispositivo compatible con [ARCore](https://developers.google.com/ar/devices/) y los Servicios de Google Play para RA. El [emulador de RA de Google](https://developers.google.com/ar/develop/java/emulator) usa una imagen x86 con cámara de escena virtual.
- iOS físico requiere un iPhone o iPad con ARKit. `ios/build.sh device` produce una compilación para iOS con arquitectura arm64. Firma la app y el framework con tu identidad y perfil para instalar en hardware. El simulador permite probar la ficha y las funciones de QR sin cámara física.

## Android TV y sincronización

1. Compila con `./gradlew :mobile:assembleDebug :tv:assembleDebug`. Instala `tv/build/outputs/apk/debug/tv-debug.apk` en un Android TV físico o en un AVD con imagen Android TV y abre **Órbita QR TV**.
2. En **Configurar conexión** del televisor escribe el endpoint y el token de visor. Los AVD del mismo equipo usan `http://10.0.2.2:8080`. Para equipos físicos usa un endpoint HTTPS alcanzable desde ambos, con el puerto del servicio tras un proxy.
3. Escanea o ingresa `p10:v1:lunar` en el móvil y pulsa **Enviar ficha a Android TV**. La TV consulta el estado cada 2.5 segundos mientras está visible. Usa el mando para moverte entre controles, pulsa selección para abrir detalles y Atrás para regresar.
4. Detén el servicio para ver el aviso de conexión. Reinícialo y vuelve a enviar la ficha. La TV reintenta sola cada cinco segundos durante la desconexión. El servicio requiere red para consultar y compartir. El QR local, la ficha solar, el filtro y la RA con servicios instalados funcionan sin backend.

[Pruebas, capturas y limitaciones](README%20for%20IAS/Pruebas.md) · [Detalles de RA](README%20for%20IAS/Realidad%20aumentada.md) · [Sprint y contribución](README%20for%20IAS/Entrega.md)
