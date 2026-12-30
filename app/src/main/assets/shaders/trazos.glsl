// Trazos
// Autor: MakiXx
// Origen: https://www.shadertoy.com/view/ddKfR1
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Trazos. Original: "Cyberpunk 2077 Militarism SDF", de MakiXx,
// https://www.shadertoy.com/view/ddKfR1
// Modificado: adaptado a OpenGL ES 2.0, con tres colores elegibles en lugar de la paleta fija y
// el dibujo calculado con sus simetrías (3 trazos por punto en vez de 62). La forma y el
// movimiento son los del original. La versión clara y las reacciones son de este proyecto.
// Ruido «snoise»: Ian McEwan y Stefan Gustavson, Ashima Arts (webgl-noise). Licencia MIT; aviso en LICENCIAS.md.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec3 background_color;
uniform vec3 cold_color;
uniform vec3 warm_color;

// Estado del móvil. La paleta oscura va en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_torch;
uniform float u_unlock_age;

#define R 0.577350269       // tangente de 30 grados: la altura se mide en múltiplos de R
#define C30 0.866025404
#define MEDIA 11.547005     // largo de media onda, siguiendo el trazo
#define GRUESO 0.12

vec3 mod289(vec3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 mod289(vec4 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 permute(vec4 x) { return mod289(((x * 34.0) + 1.0) * x); }

float snoise(vec3 v) {
    const vec2 C = vec2(1.0 / 6.0, 1.0 / 3.0);
    vec3 i = floor(v + dot(v, C.yyy));
    vec3 x0 = v - i + dot(i, C.xxx);
    vec3 g = step(x0.yzx, x0.xyz);
    vec3 l = 1.0 - g;
    vec3 i1 = min(g.xyz, l.zxy);
    vec3 i2 = max(g.xyz, l.zxy);
    vec3 x1 = x0 - i1 + C.xxx;
    vec3 x2 = x0 - i2 + C.yyy;
    vec3 x3 = x0 - 0.5;
    i = mod289(i);
    vec4 p = permute(permute(permute(i.z + vec4(0.0, i1.z, i2.z, 1.0))
        + i.y + vec4(0.0, i1.y, i2.y, 1.0)) + i.x + vec4(0.0, i1.x, i2.x, 1.0));
    vec3 ns = 0.142857142857 * vec3(2.0, 0.5, 1.0) - vec3(0.0, 1.0, 0.0);
    vec4 j = p - 49.0 * floor(p * ns.z * ns.z);
    vec4 x_ = floor(j * ns.z);
    vec4 y_ = floor(j - 7.0 * x_);
    vec4 x = x_ * ns.x + ns.yyyy;
    vec4 y = y_ * ns.x + ns.yyyy;
    vec4 h = 1.0 - abs(x) - abs(y);
    vec4 b0 = vec4(x.xy, y.xy);
    vec4 b1 = vec4(x.zw, y.zw);
    vec4 s0 = floor(b0) * 2.0 + 1.0;
    vec4 s1 = floor(b1) * 2.0 + 1.0;
    vec4 sh = -step(h, vec4(0.0));
    vec4 a0 = b0.xzyw + s0.xzyw * sh.xxyy;
    vec4 a1 = b1.xzyw + s1.xzyw * sh.zzww;
    vec3 p0 = vec3(a0.xy, h.x);
    vec3 p1 = vec3(a0.zw, h.y);
    vec3 p2 = vec3(a1.xy, h.z);
    vec3 p3 = vec3(a1.zw, h.w);
    vec4 norm = 1.79284291400159 - 0.85373472095314
        * vec4(dot(p0, p0), dot(p1, p1), dot(p2, p2), dot(p3, p3));
    p0 *= norm.x; p1 *= norm.y; p2 *= norm.z; p3 *= norm.w;
    vec4 m = max(0.6 - vec4(dot(x0, x0), dot(x1, x1), dot(x2, x2), dot(x3, x3)), 0.0);
    m = m * m;
    return 42.0 * dot(m * m, vec4(dot(p0, x0), dot(p1, x1), dot(p2, x2), dot(p3, x3)));
}

// Tres tejados, uno dentro de otro, con la punta en u = 0. Devuelve la distancia al más cercano,
// lo recorrido desde la punta y cuál es (4 el de fuera, 2 el del medio, 0 el de dentro)
vec3 tejado(float u, float y) {
    float c = clamp(2.0 * floor((y + u) * 0.5 + 0.5), 0.0, 4.0);
    vec2 p = vec2(u, (y - c) * R);
    float s = clamp(dot(p, vec2(C30, -0.5)), 0.0, (0.5 * c + 2.0) / C30);
    return vec3(length(p - s * vec2(C30, -0.5)), s, c);
}

float tinta(float d, float punto) { return clamp(0.5 - (d - GRUESO) / punto, 0.0, 1.0); }
float halo(float d) { float k = max(1.0 - 2.0 * d, 0.0); return k * k; }

// Luz que avanza por una onda, con la cabeza viva y una cola larga
float corriente(float s, float fila, float linea) {
    float sentido = mod(fila, 2.0) < 0.5 ? 1.0 : -1.0;
    float f = fract(time * 0.32 - sentido * s * 2.0 / MEDIA + fila * 0.37 + linea * 0.09);
    return smoothstep(0.0, 0.08, f) * exp(-4.5 * f) * 1.25 * (1.0 - smoothstep(0.8, 1.0, f));
}

void main() {
    vec2 uv = (gl_FragCoord.xy - 0.5 * resolution) / resolution.y;
    float punto = 16.0 / resolution.y;
    float t = time * speed;
    float vaiven = sin(t * 0.5) * 0.5;

    // El dibujo se repite cada 12: el avance se recorta ahí para no perder precisión con las horas
    float x = uv.x * 16.0 + mod(t, 12.0) + 4.0;
    float y = (uv.y * 16.0 + vaiven) / R - 5.0;
    float celda = floor((x + 6.0) / 12.0);
    x -= 12.0 * celda;
    float u = abs(x);

    // Verticales: solo la columna más cercana
    float k = floor(u + 0.5);
    float centro = k < 2.5 ? -6.0 - k : (k > 3.5 ? 2.0 - k : -5.0);
    float dy = abs(mod(y - centro + 8.0, 16.0) - 8.0);
    float sobra = abs(k - 3.0) < 0.5 ? min(dy - 4.0, 6.0 - dy) : dy - 6.0;
    float dv = length(vec2(u - k, max(sobra, 0.0) * R));

    // Tejados hacia arriba y, con la misma cuenta del revés, hacia abajo
    float na = floor((y + 7.0) / 16.0);
    vec3 a = tejado(u, y - 16.0 * na);
    float nb = floor((13.0 - y) / 16.0);
    vec3 b = tejado(6.0 - u, 6.0 - y - 16.0 * nb);

    float trazo = tinta(min(dv, min(a.x, b.x)), punto);

    // Color del trazo, de frío a cálido. El verde y el azul cambian más tarde que el rojo: así
    // pasa por el granate, como la paleta original
    float n = snoise(vec3((uv * 16.0 + vec2(t, vaiven)) * 0.1, t * 0.1));
    float g = min(abs(n), 1.0);
    float m = smoothstep(0.0, 0.95, g);
    // Solo si el cálido es rojo o naranja: con un verde o un crema saldría morado
    float granate = clamp((warm_color.r - warm_color.g) * 4.0 - 0.8, 0.0, 1.0);
    vec3 col = mix(cold_color, warm_color, vec3(m, mix(m, g * g * g, granate), m));
    col.b += granate * 0.25 * smoothstep(0.05, 0.4, g) * (1.0 - smoothstep(0.45, 0.85, g)) * max(warm_color.r - cold_color.r, 0.0);

    col = mix(background_color, col, trazo);

    // Luz en el trazo (x) y alrededor (y)
    vec2 luz = vec2(0.0);
    float cerca = halo(min(dv, min(a.x, b.x)));

    if (u_charging > 0.0) {
        float lado = x < 0.0 ? -1.0 : 1.0;
        float base = celda * 2.0 * MEDIA;
        float ca = corriente(base + lado * a.y, na, 2.0 - 0.5 * a.z);
        float cb = corriente(base + lado * (MEDIA - b.y), 1.0 - nb, 0.5 * b.z);
        // De las verticales, solo el tramo que une dos tejados
        float fv = floor((y - k + 16.0) / 16.0);
        float ys = y - k + 8.0 - 16.0 * fv;
        float cv = 0.0;
        if (abs(k - 3.0) < 1.5 && abs(ys) < 4.0)
            cv = corriente(base + lado * (k / C30 + (4.0 - ys) * R), fv, 4.0 - k);
        vec3 c = vec3(ca, cb, cv);
        vec3 en = vec3(tinta(a.x, punto), tinta(b.x, punto), tinta(dv, punto)) * c;
        luz.x += u_charging * max(en.x, max(en.y, en.z));
        luz.y += u_charging * 0.5 * dot(vec3(halo(a.x), halo(b.x), halo(dv)), c);
    }

    // Linterna: enciende los trazos de arriba
    float foco = 0.0;
    if (u_torch > 0.0) {
        vec2 q = vec2(uv.x * 1.1, uv.y - 0.52);
        foco = u_torch * exp(-5.5 * dot(q, q));
        luz += foco * vec2(0.9 * trazo, 0.35 * cerca);
    }

    // Desbloqueo: se encienden desde el centro hacia fuera
    if (u_unlock_age < 1.5) {
        float p = u_unlock_age / 1.45;
        float frente = 0.75 * p * (1.5 - 0.5 * p);
        float r = length(uv);
        float dentro = 1.0 - smoothstep(frente - 0.16, frente, r);
        float fuerza = dentro * exp(-5.0 * max(frente - 0.16 - r, 0.0)) * (1.0 - smoothstep(0.55, 1.0, p));
        luz += fuerza * vec2(trazo, 0.4 * cerca);
    }

    if (luz.x + luz.y > 0.0) {
        luz = 1.0 - exp(-1.6 * luz);
        // En oscuro la luz se suma; en claro, el trazo se vuelve naranja vivo y el papel se dora
        vec3 viva = mix(warm_color, vec3(1.0, 0.80, 0.50), 0.10 + 0.60 * luz.x * luz.x);
        vec3 noche = col + (1.0 - col) * (viva * luz.x * 0.9 + warm_color * luz.y * 0.45);
        vec3 dia = mix(col, mix(warm_color, vec3(1.0, 0.66, 0.16), 0.75), luz.x);
        dia = mix(dia, vec3(1.0, 0.80, 0.50), luz.y * 0.6 * (1.0 - trazo));
        col = mix(dia, noche, u_dark);
    }
    if (foco > 0.0) {
        col += (1.0 - col) * vec3(1.0, 0.78, 0.52) * foco * mix(0.25, 0.07, u_dark) * (1.0 - trazo);
        col *= 1.0 - 0.10 * (u_torch - foco) * (1.0 - u_dark);
    }

    gl_FragColor = vec4(col, 1.0);
}
