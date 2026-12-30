# Shader Reactivo

<img src="docs/capturas/icono.png" width="96" alt="Icono: un disco cortado por dos ondas">

Fondos de pantalla animados para Android que reaccionan al estado del móvil: la hora y el sol, el modo oscuro, el cargador, la batería, la linterna y el desbloqueo. Trae 28, y se pueden importar otros.

![Balatro Swirl con la linterna, Cloudy Sky al atardecer, Aero, Dorfic cargando, Cristal en modo oscuro, Colmena cargando, Plasma Waves en modo oscuro y Water Turbulence de noche, cargando y con linterna](docs/capturas/portada.jpg)

## Antes de usarlo
- **Uso no comercial.** El código de la app es MIT, pero muchos fondos no permiten uso comercial, y de tres no consta ningún permiso. Ver [Licencias](#licencias).
- **Hecho con agentes de IA.** Los cambios sobre la app original los ha programado Claude Code, siguiendo un plan.
- **Sin soporte ni garantías.** Es un proyecto personal: puede fallar, y puede que nadie conteste a las dudas ni lo arregle. Solo se ha probado en un Pixel 7a con Android 17.

## De dónde sale
Es una versión modificada de [ShaderWallpaper](https://github.com/dimitris-nik/ShaderWallpaper), de Dimitris Nikolaidis. La app, la galería, el editor y la adaptación de 16 fondos son suyos.

Aquí se añaden las reacciones al móvil, «Mi lista», las paletas, la importación desde Shadertoy y doce fondos más: Aero, Aurora Vista, Colmena, Cristal, Dorfic, Facetas, Frutiger Waves, Glossy Gradients, Onda XMB, Panel gráfico, Plasma Waves y Trazos. Aero y Dorfic están hechos desde cero; los demás proceden de otros autores, casi todos de [Shadertoy](https://www.shadertoy.com/).

## Instalarla
Descarga el `.apk` de [Releases](https://github.com/Cristark02/shader-reactivo-publico/releases/latest) y ábrelo en el móvil (Android 7.0 o posterior). Android pedirá permiso para instalar apps de fuera de Play Store. Después, abre un fondo y pulsa «Poner de fondo».

## Paletas
En los colores de cada fondo, el botón «Paletas» abre un panel con 24. Al tocar una se ve en la vista previa, y no cambia nada hasta pulsar «Usar». Cada una trae colores para claro (o día) y para oscuro (o noche).

| Grupo | Paletas |
|---|---|
| Básicas | Original, Aero, Dorfic, Noche |
| Azules | Azul, Cielo, Océano, Hielo |
| Cálidos | Atardecer, Melocotón, Fuego, Arena |
| Verdes | Verde, Menta, Bosque, Lima |
| Rosas y morados | Rosa, Lavanda, Vino, Neón |
| Neutros | Grafito, Café, Perla, Tinta |

<img src="docs/capturas/paletas_panel.jpg" width="540" alt="A la izquierda, el panel de paletas con Océano elegida en el fondo Aero. A la derecha, los colores del mismo fondo con la paleta original">

Balatro Swirl con las 20 que no son básicas, en claro y en oscuro:

![Veinte versiones de Balatro Swirl, una por paleta, en dos filas: claro arriba y oscuro abajo](docs/capturas/paletas_balatro.jpg)

Rocaille y Glossy Gradients solo giran sus colores, así que con cualquier paleta siguen teniendo varios. Con las paletas más claras, el reloj y los iconos blancos se leen peor.

## A qué reacciona cada fondo

| Fondo | Noche, sol o modo oscuro | Cargador | Linterna |
|---|---|---|---|
| Aero | Noche: azul profundo, aurora tenue y burbujas de cristal oscuro. Sol: luz dorada al amanecer y al atardecer | Suben burbujas pequeñas desde abajo y va más rápido | Reflejo de lente desde arriba |
| Atmospheric Scattering | Sigue al sol: amanece por un lado y atardece por el otro. De noche, borde azul | Brilla según la batería | Eclipse con aro naranja |
| Aurora Vista | Modo oscuro: fondo negro y luz que cambia de color. Noche, en modo claro: verde azulado casi negro | Las líneas brillan más y va más rápida | Se encienden las cortinas de arriba |
| Balatro Swirl | Modo oscuro: granate y azul noche | Gira más rápido | Banda holográfica cada 4 s |
| Bubble Rings | Modo oscuro: la mitad de brillo | Gira más rápido | — |
| Bubbles | Modo oscuro: fondo casi negro y bordes luminosos | Más burbujas y más rápidas | Brillo desde arriba |
| Cloudy Sky | Sigue al sol: amanecer, día, atardecer y noche | Relámpagos suaves | Foco sobre las nubes |
| Colmena | Modo oscuro: celdas apagadas y unas pocas encendidas | Las celdas se llenan de miel hasta el nivel de la batería | Luz de miel desde arriba |
| Cristal | Modo oscuro: cristal magenta y azul sobre violeta casi negro. Un cristal nuevo en cada desbloqueo | El cristal brilla por dentro | Destellos de arcoíris en los bordes |
| Dancing Disks | Modo oscuro: discos sobre negro | Bailan más rápido | Foco de discoteca |
| Domain Warp Noise | Modo oscuro: colores nocturnos | Más rápido | Vidriera con luz detrás |
| Dorfic | Modo oscuro: gris carbón con los arcos encendidos | Un arco indica la batería | Un brillo recorre los arcos |
| Ether | Modo oscuro: azules profundos | Núcleo encendido | — |
| Facetas | Modo oscuro: grafito | Las piezas se llenan de miel hasta el nivel de la batería | Luz de miel desde arriba |
| Frutiger Waves | Modo oscuro: mar azul noche | El agua se pone a la altura de la batería | La luz atraviesa las olas |
| Glossy Gradients | Modo oscuro: pliegues casi negros con reflejos violeta, azul y turquesa | Brillo nacarado y más rápido | Un punto de luz fijo arriba |
| Lava Lamp | Modo oscuro: brasas | Naranja y más rápida | Bombilla abajo |
| Neon Halo | Modo oscuro: la mitad de brillo | El anillo indica la batería | — |
| Neon Pulse | Modo oscuro: neón atenuado | Latido suave | — |
| Northern Lights | Noche: aurora completa. De día, tenue sobre cielo azul | Aurora más fuerte y rápida | Se apagan las estrellas y asoma un resplandor en el horizonte |
| Onda XMB | Sigue al sol: tonos cálidos al amanecer y al atardecer. De noche, gris oscuro | Más brillos, más luz y más rápida | Un reflejo recorre la cinta cada 6 s |
| Panel gráfico | Modo oscuro: trazos gris oscuro sobre negro. En claro, naranjas sobre gris | Los puntos de los paneles se encienden hasta el nivel de la batería | Un haz de escáner baja por la pantalla |
| Plasma Waves | Modo oscuro: líneas azules sobre negro, como el original. En claro, blancas sobre azul cielo | Más puntos de luz y más rápidos | Luz desde arriba que enciende las crestas |
| Rocaille | Modo oscuro: colores fríos | Estallido suave de 2 s al enchufar | — |
| Star Nest | Noche: más estrellas sobre un cielo casi negro | Viaje más rápido | — |
| TM Gyroid 2 | Modo oscuro: túnel en penumbra | Anillos de luz que se alejan | Alumbras el túnel |
| Trazos | Modo oscuro: trazos morados, granates y naranjas sobre casi negro, como el original. En claro, sobre crema | Una corriente de luz recorre los trazos | Se encienden los trazos de arriba |
| Water Turbulence | Noche: agua casi negra y lenta | Manchas cian que se encienden | Haces de luz desde arriba |

- Con todo en reposo y de día, los fondos se ven como los originales. Hay ocho excepciones: Atmospheric Scattering y Northern Lights siguen siempre al sol, Plasma Waves y Trazos tienen una versión clara propia (el original es su modo oscuro) y Frutiger Waves es más oscuro que el original, para que se lean los iconos; por lo mismo, Colmena y Facetas tienen las piezas más grandes y menos contraste, y Panel gráfico va más tenue, más lento y sin los números.
- Todos aparecen desde negro al encender la pantalla, van más lentos y algo más oscuros con el móvil bloqueado, y aceleran un momento al desbloquear. En diecinueve, en lugar del acelerón hay un efecto propio: una onda en el agua, nubes que se apartan, un salto entre las estrellas…
- «—» es a propósito: en esos fondos la linterna no hace nada.
- Se pueden importar fondos propios: un `.json` exportado de Shadertoy, un `.glsl` o un `.json` con el código dentro. Los que no traen reacciones reciben unas básicas. No valen los que usan imágenes, sonido o varios buffers. Hay una plantilla en [`docs/plantilla`](docs/plantilla/LEEME.md).
- Todos menos Atmospheric Scattering, Northern Lights y Star Nest tienen colores propios, uno para claro (o de día) y otro para oscuro (o de noche), y 24 [paletas ya hechas](#paletas).
- En el editor hay un interruptor para cada reacción y un botón para simularlas sin tocar el móvil.
- En «Mi lista» se marcan varios fondos para que se turnen solos cada día, semana o mes.

## Permisos

| Permiso | Para qué | ¿Obligatorio? |
|---|---|---|
| Ubicación aproximada | Calcular a qué hora sale y se pone el sol en tu zona | No. Sin él se usa la zona horaria, que puede desviarse más de una hora |

La ubicación se guarda en el móvil, redondeada a unos 10 km, y está excluida de las copias de seguridad. La app no pide permiso de Internet, así que no puede enviarla. Para saber si la linterna está encendida no hace falta permiso: no se usa la cámara.

## Batería

Un fondo animado gasta más que una foto. Los más pesados llevan la etiqueta `resource_intensive`: Atmospheric Scattering, Bubble Rings, Cloudy Sky, Northern Lights, Rocaille, Star Nest y TM Gyroid 2. Los más ligeros son Facetas, Colmena, Cristal, Lava Lamp, Dancing Disks y Neon Pulse. Con el fondo oculto no se dibuja nada.

En la galería se elige el límite de imágenes por segundo (30, 45 o 60; de serie, 45) y qué hacer en ahorro de batería: parar el fondo, ir lento o seguir igual.

## Cómo compilarlo

Hacen falta el SDK de Android (plataforma 36.1), un JDK compatible con Gradle 9 y un móvil con Android 7.0 o posterior. Solo se ha probado en un Pixel 7a con Android 17.

```bash
./gradlew assembleDebug                 # compila
./gradlew testDebugUnitTest --rerun     # pasa los tests
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

También se puede abrir en Android Studio. Se instala como `dev.shaderreactivo`, así que convive con la app original.

El icono se genera con `python3 scripts/icono.py` (hacen falta Inkscape e ImageMagick).

Para añadir un fondo: [guía del autor original](app/src/main/assets/shaders/PortFromShadertoyGuide.md). Las reacciones se declaran en la sección `reactions` de su `.json`; `balatro` sirve de ejemplo. Si el fondo es lento, `"render_scale": 0.6` lo dibuja a esa parte de la resolución (de 0,4 a 1) y lo amplía.

## Licencias
- **La app:** MIT, Copyright (c) 2026 Dimitris Nikolaidis. El texto está en [`LICENSE`](LICENSE).
- **Los fondos: esa licencia no los cubre**, salvo Aero y Dorfic. Cada uno conserva la de su autor. La lista completa, con autores y enlaces, está en [`LICENCIAS.md`](LICENCIAS.md), y también en el `.json` y el `.glsl` de cada fondo y en su botón de información dentro de la app.
- **Sin licencia confirmada:** Balatro Swirl, Cristal y Dancing Disks. No des por hecho que puedes reutilizarlos.

Este proyecto no tiene relación con el juego Balatro ni con ninguno de los autores citados.

## Si eres autor de un fondo
Si quieres que se retire, o hay un error en tu crédito, abre una incidencia («Issues») en este repositorio con el nombre del fondo y el enlace al original. No hace falta dar motivos: se retira o se corrige.
