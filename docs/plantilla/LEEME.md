# Añadir tus propios fondos

## Desde el móvil
Galería, icono de importar, y elige uno de estos:
- **Un `.json` exportado de Shadertoy.** Se convierte solo.
- **La plantilla rellena:** marca a la vez el `.glsl` y el `.json`.
- **Un `.glsl` suelto**, también con `mainImage`.
- **Un `.json` de Shader Reactivo**, con el código dentro.

Todos reaccionan de forma básica al modo oscuro, el cargador, la linterna y el bloqueo. Para algo a medida, usa la plantilla.

El fondo se abre en el editor. Míralo ahí antes de pulsar «Poner de fondo».

**No funcionan** los que usen imágenes, sonido, cámara, teclado o varios buffers.

## Con la plantilla
1. Copia `plantilla.glsl` y `plantilla.json` con otro nombre, solo minúsculas y `_`.
2. Cambia la función `dibujo`. El resto ya reacciona.
3. Cada `uniform` tuyo necesita su entrada en `variables`. Los colores salen solos en el selector.
4. Deja en `reactions` solo lo que hayas programado.

Para dejarlo fijo en la app, ponlos en `app/src/main/assets/shaders/` y ejecuta `./gradlew installDebug`.

## Con una IA, sin saber programar
Pega en cualquier chat `plantilla.glsl`, `plantilla.json`, el shader que te guste y este mensaje:

> Adapta este shader a mi plantilla. Devuélveme los dos archivos completos, `.glsl` y `.json`.
> - OpenGL ES 2.0: bucles de límite constante, sin `uint`, `round`, `tanh`, `texelFetch` ni texturas. Nada de `smoothstep` con los límites al revés.
> - Como fondo de móvil: vertical, tranquilo, sin texto, y que se lean el reloj y los iconos.
> - Saca los colores principales a `uniform vec3`, entre 1 y 4, y ponlos en el `.json`.
> - Con todas las reacciones a 0 debe verse como el original.
> - Modo oscuro: ____. Cargador: ____. Linterna: ____. Desbloqueo: ____.
> - Mantén el autor, el enlace y la licencia en la cabecera.

## Si algo falla
- **Sale el fondo de reserva:** hay un error en el código. Pásale a la IA el mensaje que muestra la app.
- **Va lento:** baja `render_scale` a 0.6 o 0.5.
