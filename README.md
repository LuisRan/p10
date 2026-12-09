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
