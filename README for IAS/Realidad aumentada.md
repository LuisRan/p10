# Realidad aumentada en el móvil

Android usa ARCore 1.58.0 y OpenGL ES 2. La cámara llega a una textura OES. El render usa la matriz de vista de ARCore y la pose del anclaje para dibujar el satélite en metros. El código acepta impactos dentro del polígono de un plano horizontal que mira hacia arriba. Cada nueva colocación desancla el objeto anterior. El botón de giro rota el modelo 30 grados alrededor del eje vertical.

iOS usa ARKit y SceneKit del SDK de Xcode. La configuración sigue el entorno y detecta planos horizontales. El raycast exige la geometría de un plano existente. SceneKit dibuja los componentes del satélite en un nodo asociado al anclaje de ARKit y anima su giro.

El color del cuerpo se toma de la ficha seleccionada. El filtro frío modifica el color de la tarjeta y del satélite. El render de Android usa tonos por cara para que se aprecie el giro. El seguimiento y el anclaje dependen de las APIs nativas en cada sistema.

Si el dispositivo rechaza el permiso o carece de servicios AR, la vista conserva el acceso de regreso a la ficha. Cuando la cámara se interrumpe, la vista informa el estado. Pausar, salir o llegar a 90 segundos detiene la cámara. Al regresar se puede iniciar una sesión nueva.

Para medir el rendimiento en Android, inicia RA, escanea durante 15 segundos, coloca el objeto y vuelve a la ficha. `adb logcat -s OrbitaAR:I` muestra duración, cuadros procesados, cuadros por segundo y tiempo medio de render en CPU. En iOS se registran duración, cuadros del frame de ARKit y cuadros por segundo en la categoría `AR` del subsistema `mx.p10.ios`. Estas métricas requieren una sesión activa.

- [Fundamentos de ARCore](https://developers.google.com/ar/develop/fundamentals)
- [Escena virtual de Android](https://developers.google.com/ar/develop/java/emulator)
- [Seguimiento del entorno en ARKit](https://developer.apple.com/documentation/arkit/arworldtrackingconfiguration)
