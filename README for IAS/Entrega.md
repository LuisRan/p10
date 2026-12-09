# Entrega y Sprint 1

## Objetivo y trabajo seleccionado

El visitante puede recorrer la ficha desde QR, interactuar con un satélite sobre una superficie y compartir la selección con un televisor. El trabajo del Sprint quedó en el [milestone de GitHub](https://github.com/LuisRan/p10/milestone/1). Las estimaciones son relativas al alcance de cada historia.

| Historia | Prioridad | Puntos | Iteración | PR |
| --- | --- | --- | --- | --- |
| [Intercambio autenticado](https://github.com/LuisRan/p10/issues/1) | Alta | 3 | Sprint 1 | [#5](https://github.com/LuisRan/p10/pull/5) |
| [Selección móvil por QR](https://github.com/LuisRan/p10/issues/2) | Alta | 3 | Sprint 1 | [#6](https://github.com/LuisRan/p10/pull/6) |
| [Satélite en realidad aumentada](https://github.com/LuisRan/p10/issues/3) | Alta | 5 | Sprint 1 | [#7](https://github.com/LuisRan/p10/pull/7) |
| [Visualización y D-pad en TV](https://github.com/LuisRan/p10/issues/4) | Alta | 3 | Sprint 1 | [#8](https://github.com/LuisRan/p10/pull/8) |

Cada issue conserva sus criterios y su estado. La credencial de LuisRan tiene alcance `repo` y `workflow`. GitHub requiere `project` para crear el tablero GitHub Projects y rechazó la operación por falta de ese alcance.

## Revisión y retrospectiva

La [matriz de pruebas](Pruebas.md) registra escenarios, resultados y destinos. El incremento mantiene la ficha solar local mientras el servicio no responde y permite comprobar que la selección de la TV cambia desde otro dispositivo.

Como mejora para el próximo Sprint, reservar al inicio un iPhone y un Android que admitan RA. Así se puede verificar el seguimiento y cronometrar la escena en hardware real antes de la revisión final.

## Autoría, revisión y herramientas

LuisRan es la cuenta autora de los commits y pull requests de la práctica. Cada PR vincula su issue y registra una revisión técnica. GitHub rechazó la aprobación del propio autor y no se obtuvo una aprobación independiente. El [CI](https://github.com/LuisRan/p10/actions/workflows/ci.yml) confirma que el workflow se ejecuta al subir commits y actualizar PR. Las compilaciones, la suite del servicio y las pruebas en dispositivos se ejecutaron por separado y se documentan en la matriz.

Se usó Codex para planear, escribir y revisar código, automatizar escenarios con ADB, documentar y gestionar los PR. Se contrastó el resultado con Gradle y Xcode, las pruebas del contrato, las respuestas del servicio y las capturas reales. Durante la verificación se corrigió una incompatibilidad entre el Kotlin de Android y KMP, y se corrigió la propiedad `description_` exportada a Swift para mostrar el texto de la ficha.

Salones y POW pertenecen al proyecto del semestre. Sus issues y contribuciones se coordinan en sus repositorios según la asignación docente. Esta entrega corresponde a Órbita QR.

Entre las contribuciones previas que figuran a nombre de LuisRan en POW están [preferencias de caché y FPS](https://github.com/gabrielhuav/PolitecnicoOpenWorld/pull/204) y [pruebas de las reglas de tráfico](https://github.com/gabrielhuav/PolitecnicoOpenWorld/pull/210). Los dos PR figuraban abiertos al registrar la entrega.
