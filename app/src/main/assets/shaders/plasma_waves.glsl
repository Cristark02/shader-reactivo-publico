// Plasma Waves
// Autor: scarletshark
// Origen: https://www.shadertoy.com/view/ltXczj
// Licencia: CC BY-NC-SA 3.0
// https://creativecommons.org/licenses/by-nc-sa/3.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Plasma Waves. Original: scarletshark, https://www.shadertoy.com/view/ltXczj
// This work is protected under a Creative Commons Attribution-NonCommercial-ShareAlike 3.0
// Unported License: https://creativecommons.org/licenses/by-nc-sa/3.0/deed.en_US
// Modificado: adaptado a OpenGL ES 2.0, sin la rejilla de pruebas y con las cuentas comunes a
// todas las líneas fuera del bucle. La versión clara y las reacciones al estado del móvil son de
// este proyecto. En modo oscuro es el original. Se comparte con la misma licencia.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform float thickness;  // grosor de las líneas
uniform vec3 line_color;
uniform vec3 left_color;  // fondo, a la izquierda
uniform vec3 right_color; // fondo, a la derecha

// Estado del móvil. La paleta oscura y el ritmo del cargador van en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_torch;
uniform float u_unlock_age;

#define LINEAS 16
#define BORDE 0.015
#define LUZ vec3(1.0, 0.93, 0.78)

float ondula(float t) {
    return (cos(t) + cos(t * 1.3 + 1.3) + cos(t * 1.4 + 1.4)) / 3.0;
}

void main() {
    float t = time * speed * 0.2;
    vec2 uv = gl_FragCoord.xy / resolution;
    vec2 p = (gl_FragCoord.xy - resolution * 0.5) / resolution.x * 10.0;

    float ancho = 0.5 - 0.5 * cos(uv.x * 6.28); // 0 en los lados, 1 en el centro
    float alto = 0.5 - 0.5 * cos(uv.y * 6.28);

    p.y += ondula(p.x * 0.5 + t * 0.2) * (0.5 + ancho);
    p.x += ondula(p.y * 0.5 + t * 0.2 + 2.0) * ancho;

    // Al desbloquear, las ondas se agitan y se calman
    if (u_unlock_age < 1.5) {
        float fuerza = smoothstep(0.0, 0.2, u_unlock_age) * (1.0 - smoothstep(0.2, 1.45, u_unlock_age));
        p.y += fuerza * (0.75 * sin(p.x * 1.3 - u_unlock_age * 9.0)
                       + 0.30 * sin(p.x * 2.9 + u_unlock_age * 13.0));
    }

    float base = ondula(p.x * 0.2 + t) * ancho;
    float reparto = mix(0.6, 2.0, ancho); // lo más que se separa una línea de la base
    float lineas = 0.0;
    float chispas = 0.0;
    float halo = 0.0;

    // Fuera de esta franja no llega ninguna línea
    if (abs(p.y - base) < reparto + 0.25 * max(thickness, 1.0) + 0.05 + 0.6 * max(u_torch, u_charging)) {
        for (int i = 0; i < LINEAS; i++) {
            float n = float(i);
            float sitio = n + p.x * 0.5;
            float azar = ondula(sitio + t * 1.33) * 0.5 + 0.5;
            float medio = mix(0.02, 0.5, azar * ancho) * 0.5 * thickness;
            float offset = ondula(sitio + t * 1.33 * (1.0 + n / float(LINEAS))) * reparto;
            float d = abs(base + offset - p.y);

            float linea = (1.0 - smoothstep(0.0, medio, d)) * 0.5
                        + 1.0 - smoothstep(medio * 0.15, medio * 0.15 + BORDE, d);

            // Punto de luz que recorre la línea
            float x = mod(n + t, 25.0) - 12.0;
            if (abs(p.x - x) < 0.03) {
                vec2 punto = vec2(x, ondula(x * 0.2 + t) * ancho + offset);
                linea += 4.0 * (1.0 - smoothstep(0.01, 0.01 + BORDE, length(p - punto)));
            }
            lineas += linea * azar;

            if (u_torch > 0.0) halo += azar * exp(-7.0 * d);

            // Con el cargador, otro más por línea, tres veces más rápido y con halo
            if (u_charging > 0.0) {
                vec2 q = vec2(p.x - mod(n * 5.3 + t * 3.0, 13.0) + 6.5, d);
                q.x *= q.x < 0.0 ? 0.35 : 1.0; // estela
                float r2 = dot(q, q);
                chispas += (exp(-500.0 * r2) + 0.45 * exp(-50.0 * r2)) * (0.4 + 0.6 * azar);
            }
        }
    }
    chispas *= u_charging;

    vec3 fondo = mix(left_color, right_color, uv.x);

    // Oscuro: el original, que suma luz. Claro: las líneas tapan el fondo, sin quemarlo
    vec3 oscuro = fondo * alto + line_color * lineas;
    vec3 claro = fondo * (0.86 + 0.14 * alto);
    claro = mix(claro, line_color, 0.95 * (1.0 - exp(-1.1 * lineas)));
    vec3 col = mix(claro, oscuro, u_dark);

    // Linterna: luz desde arriba, que enciende sobre todo las crestas de las ondas
    if (u_torch > 0.0) {
        float cresta = smoothstep(-1.0, 1.6, p.y - base);
        float brillo = 1.0 - exp(-1.6 * lineas - 0.55 * halo);
        float haz = exp(-3.0 * length((uv - vec2(0.5, 1.02)) * vec2(1.0, 1.3)));
        vec3 luz = mix(LUZ, line_color, 0.35);
        col = clamp(col * (1.0 - 0.14 * u_torch * (1.0 - u_dark)), 0.0, 1.0);
        col += (1.0 - col) * luz * u_torch * (0.9 * cresta * brillo + mix(0.4, 0.25, u_dark) * haz);
    }
    if (u_charging > 0.0) {
        col = clamp(col, 0.0, 1.0);
        col += (1.0 - col) * (1.0 - exp(-1.5 * chispas));
    }

    gl_FragColor = vec4(col, 1.0);
}
