# Matriz de pruebas

La prueba móvil local se ejecutó en el AVD Medium Phone con Android 37 y ARM64. La captura iOS se obtuvo en iPhone 18 Pro Simulator, iOS 27.2, con Xcode 27.2 (27B52). Los QR contienen IDs de la práctica y las fichas solar y lunar son datos de una exposición de demostración.

| Destino | Entrada o paso | Resultado esperado | Resultado observado |
| --- | --- | --- | --- |
| JVM compartida | Ejecutar `:shared:jvmTest` | Aceptar QR v1, conservar IDs válidos y rechazar formato no permitido | Pasó la suite de contrato |
| Servicio Node | `node --test service/server.test.mjs` | Distinguir roles y errores 400, 401, 403, 404 y 409. Conservar versión ante duplicado y retirar selección obsoleta | Pasó la suite de intercambio |
| Android 37 | Generar el QR solar e importar una imagen del QR generado | Recuperar y consultar `p10:v1:solar` | App mostró «Ficha consultada en el servicio» |
| Android 37 | Introducir `bad:solar` | Mostrar validación antes de consultar | QR inválido |
| Android 37 | Introducir `p10:v1:desconocido` | Mostrar 404 legible | La ficha solicitada no existe |
| Android 37 | Consultar la ficha solar con un token inválido | Mostrar 401 legible | Cuenta sin autorización |
| Android 37 | Consultar `p10:v1:lunar`, alternar filtro y enviar | Mostrar la ficha lunar, aplicar filtro y publicar con versión | Ficha lunar visible y publicación de versión 1 confirmada |
| Android 37 | Consultar `p10:v1:solar` sin un servicio alcanzable | Conservar la ficha local y ofrecer reintento | Ficha solar local y control Reintentar visibles |
| Android 37 | Abrir RA y negar permiso de cámara en el diálogo del sistema | Mostrar explicación y conservar el regreso a la ficha | App mostró «Permiso de cámara rechazado» |
| iOS 27.2 | Compilar para simulador, instalar y abrir | Mostrar ficha local y controles | Inicio visible y texto correcto |
| iOS arm64 | Compilar con el SDK de dispositivo | Crear la app arm64 | Compilación correcta. Firma, instalación y ARKit en hardware físico pendientes |

Las capturas de [generación del QR y ejecución en iOS](../README.md#aplicaciones-móviles) forman parte del README.

| Lectura del QR generado | Filtro en la ficha lunar |
| --- | --- |
| ![Ficha solar consultada al importar el QR](../evidence/android-qr-image-read.png) | ![Ficha lunar con el filtro frío](../evidence/android-filter.png) |

| QR inválido | Recurso inexistente | Sin autorización |
| --- | --- | --- |
| ![Mensaje de QR inválido](../evidence/android-qr-invalid.png) | ![Mensaje de ficha inexistente](../evidence/android-qr-not-found.png) | ![Mensaje de acceso sin autorización](../evidence/android-qr-unauthorized.png) |

| Ficha local sin conexión | Permiso de cámara rechazado |
| --- | --- |
| ![Ficha solar local y reintento](../evidence/android-offline.png) | ![Mensaje de permiso rechazado en la vista RA](../evidence/android-camera-denied.png) |

## Compilaciones y reproducción

[Salida de Gradle, Node y Xcode](../evidence/compilacion.txt). La compilación conjunta corresponde al commit `4d4f2c4`. La validación del QR y el rechazo de permisos se recorrieron en Android 37 en la integración móvil y de AR. En la [guía de RA](Realidad%20aumentada.md) están los pasos de colocación y el procedimiento de medición.

## Intercambio y navegación

| Destino | Entrada o paso | Resultado esperado | Resultado observado |
| --- | --- | --- | --- |
| Android 37, dos aplicaciones en un mismo AVD | Enviar la ficha lunar desde el cliente móvil y abrir el APK de TV | Comprobar que ambos clientes comparten una revisión | Móvil y módulo TV mostraron la versión 3 |
| Módulo TV en Android 37 | D-pad abajo, selección y Atrás | Enfocar detalles, mostrar el código, regresar | Foco de detalles visible, código `p10:v1:lunar` y retorno al estado sincronizado |
| Módulo TV en Android 37 | Detener y reiniciar el servicio de demostración | Mostrar error, retirar la ficha anterior y reconectar | «Conexión interrumpida» al detener, «Conectado · esperando al móvil» al reiniciar |
| AVD Android TV 36 x86_64 | Abrir el APK de TV con un token de visor y publicar la ficha lunar | Mostrar espera inicial, sincronización, foco, detalles, Atrás, error y reconexión | Pasó la prueba con un presentador simulado que publicó por la API |

| Publicación desde el móvil | Recepción y foco del módulo TV en el AVD del teléfono |
| --- | --- |
| ![Confirmación móvil de la versión 3](../evidence/android-mobile-sent.png) | ![Ficha lunar y botón enfocado](../evidence/tv-module-preview.png) |

| Detalles del módulo TV | Interrupción | Reconexión |
| --- | --- | --- |
| ![Código lunar en los detalles](../evidence/tv-module-details-preview.png) | ![Ficha retirada y mensaje de error](../evidence/tv-module-disconnected-preview.png) | ![Conexión restablecida](../evidence/tv-module-reconnected-preview.png) |

### AVD Android TV 36

El dispositivo reportó Leanback. El emulador móvil del runner mostró el aviso «System UI isn’t responding». Al agotar el tiempo de espera, el escenario publicó las selecciones desde un presentador simulado. La publicación real desde el cliente móvil se observó en la prueba local con las dos aplicaciones en Android 37. [Ejecución del AVD Android TV](https://github.com/LuisRan/p10/actions/runs/48251218656).

| En espera | Selección lunar y foco | Detalles con el código lunar |
| --- | --- | --- |
| ![Aplicación de TV conectada en el emulador](../evidence/android-tv-waiting.png) | ![Órbita lunar sincronizada y control enfocado](../evidence/android-tv-synchronized.png) | ![Detalles de la ficha en el emulador](../evidence/android-tv-details.png) |

| Interrupción del servicio | Nueva selección después de recuperar la conexión |
| --- | --- |
| ![Selección retirada durante la desconexión](../evidence/android-tv-disconnected.png) | ![Órbita lunar tras la reconexión](../evidence/android-tv-reconnected.png) |

## Validación de ARCore

El [ensayo x86 con Android 11](https://github.com/LuisRan/p10/actions/runs/48251218661) abrió la cámara de escena virtual y mostró pérdida de seguimiento. En el AVD local de Android 11 ARM64 se abrió la misma escena y se capturó el aviso dentro de la cámara. El emulador registró fallos al consultar la pose integrada de la IMU. Quedaron pendientes el plano estable, la colocación, el giro del objeto anclado y la recuperación. ARKit se compiló para simulador y arm64. Su seguimiento queda pendiente en un iPhone o iPad compatible.

| Pérdida de seguimiento dentro de la cámara virtual | Servicios AR faltantes |
| --- | --- |
| ![Escena de cámara virtual y aviso de seguimiento perdido](../evidence/android-ar-tracking-lost.png) | ![Mensaje para instalar o actualizar los servicios de RA](../evidence/android-ar-services.png) |

La sesión local de cámara procesó 1,219 cuadros en 57.214 s, con 21.31 cuadros por segundo y una media de 0.57 ms de CPU por cuadro en el render. El dato describe esa sesión del emulador con seguimiento inestable. [Registro de rendimiento](../evidence/rendimiento-ar.txt).
