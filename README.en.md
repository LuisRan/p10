# Órbita QR

Mobile development lab 10, ESCOM. Scan a QR to open a satellite exhibit on mobile and send it to a standalone Android TV app.

[Español](README.md) · [Architecture and Sprint](README%20for%20IAS/Arquitectura.md)

## Demo service

Use Node.js 22 or later. Generate two different tokens with `openssl rand -hex 24`, then set `P10_PRESENTER_TOKEN` and `P10_VIEWER_TOKEN` and run `node service/server.mjs`. The API listens on localhost port 8080.

Run `node --test service/server.test.mjs` for the exchange tests and `./gradlew :shared:jvmTest` for the shared QR contract tests.
