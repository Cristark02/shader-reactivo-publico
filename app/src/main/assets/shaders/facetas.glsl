// Facetas
// Autor: wormtilda
// Origen: https://www.shadertoy.com/view/4cdyDr
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Facetas. Original: "Beehive - 2", de wormtilda, https://www.shadertoy.com/view/4cdyDr
// Modificado: adaptado a OpenGL ES 2.0, con la proporción corregida (en vertical salía estirado),
// dos colores elegibles en lugar de la paleta fija, más lento y con menos contraste. El dibujo es
// el del original, con la cuenta resumida. Las reacciones son de este proyecto.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec3 shadow_color;
uniform vec3 shine_color;

// Estado del móvil. La paleta oscura va en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_battery;
uniform float u_torch;
uniform float u_unlock_age;

#define PI 3.14159265
#define ESCALA 5.0

// Relieve de una pieza: 0,5 en el pliegue y 1 en los bordes
float pieza(vec2 q) {
    q = abs(fract(q) - 0.5);
    return min(1.0, max(2.0 * (q.x + q.y), 1.0 - 2.0 * q.y));
}

void main() {
    float lado = min(resolution.x, resolution.y);
    vec2 p = (gl_FragCoord.xy - 0.5 * resolution) / lado;
    vec2 borde = 0.5 * resolution / lado;

    // Todo se repite cada 16 pi: se recorta ahí para no perder precisión con las horas
    float t = mod(time * speed, 16.0 * PI);

    vec2 q = p;
    q.y += 0.04 * cos(4.0 * PI * q.x + 0.25 * t);
    q.x += 0.02 * cos(4.0 * PI * q.y + 0.625 * t);
    q.x *= 1.0 - 0.05 * (cos(2.0 * PI * q.x) + 1.0);
    q *= ESCALA;

    float d = 1.6 * pieza(q) * pieza(q + 0.5) - 0.6;

    // El brillo está donde el relieve coincide con una altura que sube y baja
    float altura = 0.4 * (sin(t) + 1.0) + 0.2 * (cos(q.x + q.y - t) + 1.0);
    float b = max(d, 0.0);
    float c = 0.1 * b * b * b + 1.0 - 4.0 * abs(d - altura) + 0.25 * d;
    c = min(0.4 / (1.0 - min(c, 0.9)), 1.0);
    float luz = smoothstep(0.08, 1.0, c);

    vec3 col = mix(shadow_color, shine_color, luz);
    // Entre los dos, el tono rojizo del original
    col += vec3(0.07, -0.02, -0.03) * 4.0 * luz * (1.0 - luz) * (1.0 - u_dark);

    // Las piezas son rombos en dos rejillas intercaladas. Centro del que toca, para lo que va
    // pieza a pieza
    vec2 e = abs(fract(q) - 0.5);
    vec2 celda = e.x + e.y < 0.5 ? floor(q) + 0.5 : floor(q + 0.5);

    // Cargador: las piezas se llenan de abajo arriba hasta el nivel de la batería
    if (u_charging > 0.0) {
        float h = 0.5 + 0.5 * celda.y / (ESCALA * borde.y);
        float llena = clamp((u_battery * 1.05 - h) / 0.05, 0.0, 1.0);
        float onda = 0.5 + 0.5 * sin(time * 1.2 - h * 14.0);
        vec3 miel = mix(shadow_color * vec3(1.25, 0.95, 0.60), vec3(0.98, 0.70, 0.32), luz * (0.62 + 0.2 * onda) + 0.12);
        col = mix(col, mix(col * 0.78, miel, llena), u_charging);
    }

    // Desbloqueo: una onda de piezas sale del centro
    if (u_unlock_age < 1.5) {
        float k = u_unlock_age / 1.45;
        float frente = length(borde) * 1.1 * k;
        float r = length(celda) / ESCALA;
        float realce = smoothstep(frente + 0.04, frente - 0.10, r) * smoothstep(frente - 0.6, frente - 0.10, r);
        realce *= 1.0 - smoothstep(0.6, 1.0, k);
        col += (1.0 - col) * mix(shine_color, vec3(1.0, 0.86, 0.66), 0.5) * realce * (0.08 + 0.42 * (1.0 - b));
    }

    // Linterna: luz de miel desde arriba, que da en las caras y deja los pliegues
    if (u_torch > 0.0) {
        vec2 l = vec2(p.x / borde.x * 0.55, 1.0 - p.y / borde.y);
        float foco = u_torch * exp(-1.9 * dot(l, l));
        col *= 1.0 - 0.18 * (u_torch - foco) * (1.0 - u_dark);
        col = mix(col, vec3(1.0, 0.74, 0.34), foco * (0.14 + 0.28 * (1.0 - b) + 0.28 * luz));
    }

    gl_FragColor = vec4(col, 1.0);
}
