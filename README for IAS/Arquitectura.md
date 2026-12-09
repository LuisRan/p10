# Órbita QR

## Objetivo

En una exposición, el visitante abre una ficha desde un QR, coloca un satélite sobre una superficie y comparte la selección con una pantalla Android TV. El Sprint 1 cubre Android, iOS y TV con contenido local y un servicio para la demostración.

| Historia | Aceptación | Prioridad | Puntos | Iteración |
| --- | --- | --- | --- | --- |
| Como visitante, quiero seleccionar una ficha por QR | Validar formato y mostrar ficha, 404 o 401 según corresponda. Mantener una ficha local sin red. | Alta | 3 | Sprint 1 |
| Como visitante, quiero colocar un satélite sobre una superficie | Mostrar tracking, plano, anclaje e interacción. Explicar las limitaciones del dispositivo. | Alta | 5 | Sprint 1 |
| Como visitante, quiero compartir mi ficha con TV | Un emisor autenticado publica y la TV autenticada actualiza la ficha. | Alta | 3 | Sprint 1 |
| Como espectador, quiero operar la aplicación con mando | D-pad, foco, selección, atrás, error y reconexión. | Alta | 3 | Sprint 1 |

```mermaid
flowchart LR
    QR["QR p10:v1:solar"] --> M["Móvil Android / iOS"]
    M --> K["KMP · Contrato QR y ficha local"]
    M --> A["ARCore / ARKit · Cámara, planos y anclaje"]
    M -->|"GET ficha / PUT selección"| S["Servicio HTTP Node · Roles y estado"]
    T["Android TV · Mando D-pad"] -->|"GET selección"| S
```

## Intercambio

- `GET /v1/exhibits/{id}` devuelve `{id,title,description,color}`. El QR incluye el identificador de la ficha. El prefijo y los caracteres permitidos se validan en KMP.
- `GET /v1/selection` devuelve `{version,exhibit,updatedAt}` con fecha Unix en milisegundos. `PUT /v1/selection` acepta `{id,version,key}`. La clave de idempotencia evita que una retransmisión vuelva a publicar y una versión obsoleta devuelve 409. La selección expira tras dos minutos y el estado se reinicia al reiniciar el servicio de demostración.
- Se usan tokens Bearer distintos para presentador y visor. Sólo el presentador publica. Los tokens se configuran fuera del repositorio. El puerto escucha en loopback por defecto. Al exponerlo fuera de los emuladores, usar HTTPS con un proxy y distribuir los tokens por un canal privado.
- El servicio Node no necesita una cuenta ni infraestructura de pago. Las fichas solar y lunar son datos propios de demostración. KMP comparte validación, modelo y ficha solar entre las dos aplicaciones móviles. Cada plataforma usa sus APIs nativas de cámara, red y RA.

## Integraciones móviles

Android SDK 36, AGP 9.1.1, Kotlin 2.4.20 y Gradle 9.3.1. Android usa ZXing Core 3.5.4 para generar y reconocer QR y ZXing Android Embedded 4.3.0 para cámara. iOS usa Core Image para crear el QR, Vision para imágenes y VisionKit para cámara. Ambas apps validan los valores con el módulo KMP. El filtro visual se aplica con colores nativos en Android y SwiftUI.
