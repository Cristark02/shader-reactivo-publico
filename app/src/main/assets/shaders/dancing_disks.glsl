// Dancing Disks
// Autor: Autor desconocido
// Origen: Sin enlace: llegó con ShaderWallpaper
// Licencia: licencia sin confirmar
// No consta permiso para redistribuirlo ni reutilizarlo. Ver LICENCIAS.md.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
// Enable standard derivatives to calculate exact pixel widths for anti-aliasing
#extension GL_OES_standard_derivatives : enable
precision highp float;
#endif

#define PI 3.14159265359

uniform float time;
uniform vec2 resolution;
uniform float speed_val;
uniform float scale;
// Los colores, en mediump: la gráfica los calcula al doble de velocidad y no se nota en la imagen
uniform mediump vec3 col1;
uniform mediump vec3 col2;
uniform mediump vec3 col3;

// Estado del móvil. La velocidad del cargador va en el .json
uniform mediump float u_dark;
uniform mediump float u_torch;

#define ATENUAR_OSCURO 0.85              // brillo de los discos en oscuro
#define RADIO_FOCO 0.42                  // 1.0 = media altura de la pantalla
#define PENUMBRA vec3(0.20, 0.19, 0.30)  // lo que se ve fuera del foco
#define PENUMBRA_OSCURO vec3(0.36, 0.34, 0.42) // más clara: en negro, la otra borra los discos
#define LUZ_FOCO vec3(1.0, 0.95, 0.82)
#define SUELO_FOCO vec3(0.21, 0.18, 0.15) // mancha del foco sobre el fondo negro

// fwidth gives us the exact change in distance between adjacent pixels.
// This ensures a perfectly crisp, 1-pixel anti-aliased edge regardless of distortion.
float nitidez(float dist) {
return 0.5 / fwidth(dist);
}

// Lo mismo que 1.0 - smoothstep(radius - fw, radius + fw, dist)
mediump float disk(float dist, float nitido, float radius) {
mediump float b = clamp((dist - radius) * nitido + 0.5, 0.0, 1.0);
return 1.0 - b * b * (3.0 - 2.0 * b);
}

// Foco de discoteca: 1 dentro, 0 fuera. Va y viene en ochos, sin salirse de la pantalla
float foco(vec2 p) {
    vec2 ancho = vec2(resolution.x / resolution.y, 1.0);
    vec2 centro = ancho * vec2(0.6 * sin(time * 0.62), 0.68 * sin(time * 0.37 + 1.0));
    return 1.0 - smoothstep(RADIO_FOCO * 0.8, RADIO_FOCO * 1.1, length(p - centro));
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    float t = time * 2.0;
    vec2 r = (2.0 * fragCoord.xy - resolution.xy) / resolution.y;
    vec2 pantalla = r; // sin deformar, para el foco

    // Space distortion
    r *= 1.0 + 0.05 * sin(r.x * 5.0 + time) + 0.05 * sin(r.y * 3.0 + time);
    r *= 1.0 + 0.2 * length(r);
    r *= scale;

    float side = 0.5;
    vec2 r2 = mod(r, side);
    vec2 r3 = r2 - side / 2.0;

    float i = floor(r.x / side) + 2.0;
    float j = floor(r.y / side) + 4.0;
    float ii = r.x / side + 2.0;
    float jj = r.y / side + 4.0;

    mediump vec3 pix = vec3(1.0 - u_dark);
    float rad;
    mediump float disks;

    float centro = length(r3); // los discos 1 y 3 comparten centro
    float nitido = nitidez(centro);

    // Disk 1
    rad = 0.15 + 0.05 * sin(t + ii * jj);
    disks = disk(centro, nitido, rad);
    pix = mix(pix, col2, disks);

    // Disk 2 (Moving)
    float speed = speed_val * 2.0;
    float tt = time * speed + 0.1 * i + 0.08 * j;
    float stopEveryAngle = PI / 2.0;
    float stopRatio = 0.7;
    float t1 = (floor(tt) + smoothstep(0.0, 1.0 - stopRatio, fract(tt))) * stopEveryAngle;

    float x = -0.07 * cos(t1 + i);
    // Tweaked max Y multiplier from 0.055 to 0.04 to stop it from clipping the cell boundary
    float y = 0.04 * (sin(t1 + j) + cos(t1 + i));
    rad = 0.1 + 0.05 * sin(t + i + j);
    float movil = length(r3 - vec2(x, y));
    disks = disk(movil, nitidez(movil), rad);
    pix = mix(pix, col1, disks);

    // Disk 3 (Outer)
    // Tweaked base radius from 0.2 to 0.19 to stop the blurred edge from clipping
    rad = 0.19 + 0.05 * sin(t * (1.0 + 0.01 * i));
    disks = disk(centro, nitido, rad);
    mediump float onda = sin(t + i * j + i);
    mediump vec3 suma = 0.2 * col3 * (disks * onda);
    // En oscuro, lo que suma se frena cerca del máximo para no quemar el color
    pix = clamp(pix + suma * (1.0 - pix * (u_dark * step(0.0, onda))), 0.0, 1.0);
    pix *= mix(1.0, ATENUAR_OSCURO, u_dark);

    // Linterna: foco que recorre la pantalla, con lo demás en penumbra
    if (u_torch > 0.0) {
        // Con sombra = PENUMBRA o PENUMBRA_OSCURO, suelo = SUELO_FOCO * u_dark y f = el foco:
        //   iluminado = pix * mix(sombra, LUZ_FOCO, f);  iluminado += suelo * f * (1.0 - iluminado);
        //   pix = mix(pix, iluminado, u_torch);
        // Desarrollado así, lo que no depende del punto (k0, k1, k2) se calcula una vez por imagen
        mediump float f = foco(pantalla);
        mediump vec3 sombra = mix(PENUMBRA, PENUMBRA_OSCURO, u_dark);
        mediump vec3 suelo = SUELO_FOCO * u_dark;
        mediump vec3 k0 = 1.0 - u_torch + u_torch * sombra;
        mediump vec3 k1 = u_torch * (LUZ_FOCO - sombra - sombra * suelo);
        mediump vec3 k2 = -u_torch * (LUZ_FOCO - sombra) * suelo;
        pix = pix * (k0 + f * (k1 + f * k2)) + f * (u_torch * suelo);
    }

    fragColor = vec4(pix, 1.0);
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}