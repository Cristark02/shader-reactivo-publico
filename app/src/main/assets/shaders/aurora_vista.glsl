// Aurora Vista
// Autor: SliweQ, sobre las ondas de bank84
// Origen: https://www.shadertoy.com/view/3Xl3DN https://www.shadertoy.com/view/mlGXRc
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Aurora Vista. Une dos fondos de Shadertoy con las mismas ondas:
//  - «Vista-Esque wallpaper thing», de bank84 (2023), https://www.shadertoy.com/view/mlGXRc:
//    las ondas, el fondo negro y la luz que cambia de color. Aquí, el modo oscuro.
//  - El verde de SliweQ (2025), https://www.shadertoy.com/view/3Xl3DN. Aquí, el modo claro.
// Adaptado a OpenGL ES 2.0, con un límite para que la división no se dispare. Son de este
// proyecto «glow», los colores editables y las reacciones al estado del móvil.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform float glow;     // brillo de las líneas de abajo. 1: como en los originales
uniform vec3 color1;    // fondo, abajo
uniform vec3 color2;    // fondo, arriba
uniform vec3 color3;    // luz. En oscuro tiñe la luz que cambia de color

// Estado del móvil. Los colores del modo oscuro y el ritmo del cargador van en el .json
uniform float u_dark;
uniform float u_night;
uniform float u_charging;
uniform float u_torch;

// La luz de bank84: pasa despacio por verde, amarillo, blanco y turquesa
vec3 paleta(float t) {
    return vec3(0.667, 0.5, 0.5)
         + vec3(0.5, 0.667, 0.5) * cos(6.28318 * vec3(0.1334, 0.0, 0.25) * t);
}

void main() {
    vec2 uv = gl_FragCoord.xy / resolution;
    float t = time * speed;
    float vaiven = sin(t * 2.0);

    float lineas = 0.0, cortinas = 0.0;
    for (int n = 0; n < 7; n++) {
        float i = float(n);
        float d = sin(uv.y - 0.03 * (vaiven / 5.0 + 5.0))
                + sin(uv.x * 2.0 + t / 2.0) / 20.0
                - sin(i) / 10.0
                + sin(uv.x * 4.3 + t * 0.26 * i) / 20.0;
        lineas += 0.000375 * i / max(abs(d * 0.5), 0.0008);

        float w = uv.x + sin(uv.y * 2.0 + t) / 60.0;
        w = abs(sin(w * 5.0 * i + t * sin(i)) / 20.0 + sin(w * 10.0 * i) / 17.0) * 30.0;
        w = (w + uv.y * 2.4 - 1.6) / 3.0;
        cortinas += smoothstep(0.4, 0.7, w) / 20.0;
    }

    vec3 fondo = mix(color1, color2, uv.y * (0.5 + 0.5 * sin(t * 0.3)));
    vec3 luz = color3;
    if (u_dark > 0.0) {
        // Con luz blanca, todos los colores del original. Si se elige un color, manda él
        vec3 cambia = paleta(uv.x + t / 3.0);
        float alto = max(max(color3.r, color3.g), max(color3.b, 0.001));
        float vivo = 1.0 - pow(min(min(color3.r, color3.g), color3.b) / alto, 6.0);
        cambia = mix(cambia, vec3(max(max(cambia.r, cambia.g), cambia.b)), vivo);
        luz *= mix(vec3(1.0), cambia, u_dark);
    }

    // Noche en modo claro: el mismo fondo, casi negro, y cortinas del color de abajo (verde
    // azulado). En modo oscuro el fondo ya es negro y manda la luz que cambia de color
    float noche = u_night * (1.0 - u_dark);
    fondo *= 1.0 - 0.85 * noche;
    vec3 tela = mix(luz, color1 * 1.5, 0.75 * noche);
    cortinas *= 1.0 + 0.3 * noche;

    // Cargador: las líneas de abajo ganan luz
    lineas *= glow * (1.0 + 0.9 * u_charging);

    vec3 col = fondo + luz * lineas + tela * cortinas;

    // Linterna: las cortinas se encienden, más cuanto más arriba
    if (u_torch > 0.0) {
        float alto = smoothstep(0.25, 0.95, uv.y);
        float fuerza = 1.0 - exp(-4.0 * cortinas * alto);
        col += (1.0 - clamp(col, 0.0, 1.0)) * mix(tela, vec3(1.0), 0.35)
             * (mix(0.5, 0.75, max(u_dark, noche)) * fuerza * u_torch); // en claro, menos: el reloj es blanco
    }

    // Grano mínimo: evita los escalones de color en los degradados oscuros
    float grano = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    gl_FragColor = vec4(clamp(col, 0.0, 1.0) + (grano - 0.5) / 255.0, 1.0);
}
