// Colmena
// Autor: wormtilda
// Origen: https://www.shadertoy.com/view/4cdyR7
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Colmena. Original: "Beehive 1 - lmhurley", de wormtilda, https://www.shadertoy.com/view/4cdyR7
// Modificado: adaptado a OpenGL ES 2.0, con hexágonos regulares (en vertical salían estirados) y
// 2,5 veces más grandes, tres colores elegibles en lugar de la paleta fija y menos contraste.
// El recorrido de los colores es el del original. Las reacciones son de este proyecto.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec3 border_color;
uniform vec3 cell1_color;
uniform vec3 cell2_color;

// Estado del móvil. La paleta oscura va en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_battery;
uniform float u_torch;
uniform float u_unlock_age;

#define CELDAS 16.0         // a lo ancho; el original tiene 40
#define RAIZ3 1.7320508
#define VUELTA 6.2831853

float azar(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

void main() {
    float lado = min(resolution.x, resolution.y);
    float punto = CELDAS / lado;
    vec2 p = (gl_FragCoord.xy - 0.5 * resolution) * punto;
    vec2 alto = 0.5 * resolution * punto;

    // Celda más cercana de las dos rejillas intercaladas: g es la posición dentro y c, su centro
    vec2 s = vec2(1.0, RAIZ3);
    vec2 a = mod(p, s) - 0.5 * s;
    vec2 b = mod(p - 0.5 * s, s) - 0.5 * s;
    vec2 g = dot(a, a) < dot(b, b) ? a : b;
    vec2 c = p - g;
    float borde = 0.5 - max(abs(g.x), dot(abs(g), vec2(0.5, 0.5 * RAIZ3)));
    // Número entero de la celda, para el azar
    vec2 celda = floor(vec2(c.x * 2.0, c.y * 2.0 / RAIZ3) + 0.5);
    float n = azar(celda + 64.0);

    // Todo se repite cada 3: se recorta ahí para no perder precisión con las horas
    float t = mod(time * speed * 0.3, 3.0);
    float giro = t * VUELTA / 3.0;
    float fase = 0.5 * distance(vec2(c.x, c.y / RAIZ3) / 13.0, 2.0 * vec2(cos(giro), sin(giro))) + t;
    fase = VUELTA * (fase + 0.06 * (n - 0.5));

    // Del color 1 al 2 y vuelta: por un lado pasa por un tono claro y por el otro, por uno oscuro
    float w = smoothstep(-0.75, 0.75, sin(fase));
    float brillo = cos(fase);
    vec3 tono = mix(cell1_color, cell2_color, w);
    float medio = 4.0 * w * (1.0 - w);
    tono = mix(tono, brillo > 0.0 ? 0.45 * (cell1_color + cell2_color) + 0.14 : 0.24 * (cell1_color + cell2_color),
               medio * abs(brillo) * 0.75);

    float centro = 1.0 - smoothstep(0.0, 0.62, length(g));
    vec3 col = tono * (0.80 + 0.12 * brillo + 0.18 * centro);

    // Oscuro: casi todas apagadas y unas pocas encendidas, que se turnan
    if (u_dark > 0.0) {
        float turno = abs(fract(t / 3.0 + n) - 0.5);
        float encendida = 1.0 - smoothstep(0.045, 0.085, turno);
        col = mix(col, tono * (0.10 + 0.05 * centro + encendida * (0.42 + 0.35 * centro)), u_dark);
    }

    // Cargador: las celdas se llenan de abajo arriba hasta el nivel de la batería
    if (u_charging > 0.0) {
        float altura = 0.5 + 0.5 * c.y / alto.y;
        float llena = clamp((u_battery * 1.05 - altura) / 0.05, 0.0, 1.0);
        float onda = 0.5 + 0.5 * sin(time * 1.2 - altura * 14.0 + n * 1.5);
        vec3 miel = cell1_color * (0.72 + 0.24 * centro + 0.12 * onda);
        miel *= 1.0 - 0.25 * u_dark;
        vec3 vacia = col * mix(0.50, 0.75, u_dark);
        col = mix(col, mix(vacia, miel, llena), u_charging);
    }

    // Desbloqueo: una onda de celdas sale del centro
    float realce = 0.0;
    if (u_unlock_age < 1.5) {
        float q = u_unlock_age / 1.45;
        float frente = length(alto) * 1.1 * q;
        float r = length(c) + n;
        realce = smoothstep(frente + 0.5, frente - 1.5, r) * smoothstep(frente - 9.0, frente - 1.5, r);
        realce *= 1.0 - smoothstep(0.6, 1.0, q);
        col += (1.0 - col) * mix(cell1_color, vec3(1.0, 0.86, 0.60), 0.5) * realce * (0.35 + 0.35 * centro);
    }

    // Borde. Al paso de la onda, la celda se encoge un poco
    float grueso = 0.045 + 0.07 * realce;
    col = mix(border_color, col, smoothstep(grueso - punto, grueso + punto, borde));

    // Linterna: luz de miel desde arriba, que atraviesa las celdas
    if (u_torch > 0.0) {
        vec2 l = vec2(p.x / alto.x * 0.55, 1.0 - p.y / alto.y);
        float foco = u_torch * exp(-1.9 * dot(l, l));
        float dentro = smoothstep(0.03, 0.14, borde);
        col *= 1.0 - 0.22 * (u_torch - foco) * (1.0 - u_dark);
        col = mix(col, vec3(1.0, 0.77, 0.36), foco * (0.22 + 0.50 * dentro));
    }

    gl_FragColor = vec4(col, 1.0);
}
