// Panel gráfico
// Autor: yasuo
// Origen: https://www.shadertoy.com/view/XcBGDK
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Panel gráfico. Original: "Graphic Design Experiment 12", de yasuo,
// https://www.shadertoy.com/view/XcBGDK
// Modificado: adaptado a OpenGL ES 2.0, sin los números, con dos columnas enteras en vertical, más
// lento, con menos contraste, la banda de piezas muy tenue y dos colores elegibles. Las piezas son
// las del original. Las reacciones son de este proyecto.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform float contrast;
uniform vec3 background_color;
uniform vec3 stroke_color;

// Estado del móvil. La paleta oscura va en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_battery;
uniform float u_torch;
uniform float u_unlock_age;

#define TAU 6.2831853
// Todos los movimientos dan un número entero de vueltas en este ciclo: se recorta ahí sin salto
#define CICLO 120.0
#define COLUMNAS 2.0
#define D45 0.70710678

float caja(vec2 p, vec2 s) {
    p = abs(p) - s;
    return max(p.x, p.y);
}

float tri(vec2 p, float s) {
    vec2 q = (p + vec2(p.y, -p.x)) * D45;
    return max(max(q.x, q.y), caja(p, vec2(s)));
}

// Mismo sentido de giro que el original
vec2 gira(vec2 p, float a) {
    float c = cos(a), s = sin(a);
    return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
}

float trazo(float d, float aa) {
    return 1.0 - smoothstep(-aa, aa, d);
}

// ---- Piezas de los paneles ----

float marco(vec2 p) {
    float d = abs(caja(p, vec2(0.16, 0.12))) - 0.002;
    return max(d, max(0.14 - abs(p.x), 0.1 - abs(p.y)));
}

// Lama con dos muescas y un agujero
float lama(vec2 p) {
    const vec2 n = vec2(0.64278761, -0.76604444);
    float d = caja(p, vec2(0.02, 0.13));
    vec2 q = p - vec2(0.02, 0.05);
    float m = caja(q, vec2(0.02, 0.04));
    d = max(d, -max(m, -dot(vec2(q.x, abs(q.y) - 0.04), n)));
    q = p + vec2(0.02, 0.05);
    m = caja(q, vec2(0.02, 0.04));
    d = max(d, -max(m, dot(vec2(q.x, abs(q.y) - 0.04), vec2(n.x, -n.y))));
    d = max(d, 0.005 - length(p));
    return max(d, -dot(vec2(p.x, abs(p.y) - 0.12), n));
}

float lamas(vec2 p, float t, float sentido) {
    vec2 q = p;
    q.x = mod(q.x + t * 0.03 * sentido, 0.06) - 0.03;
    float d = lama(gira(q, 0.34906585));
    return max(d, caja(p, vec2(0.15, 0.105)));
}

float aspa(vec2 p) {
    vec2 q = abs(p);
    q.x = -q.x;
    return caja(gira(q, -0.95993109), vec2(0.002, 0.15));
}

float roseta(vec2 p, float t, float sentido) {
    vec2 q = p;
    float d = 10.0;
    float giro = sentido * t * TAU * 7.0 / CICLO;
    for (int i = 0; i < 3; i++) {
        float n = float(i);
        // 0, 92,6 y 100 grados de partida, como en el original
        float base = i == 0 ? 0.0 : (i == 1 ? 1.61550 : 1.74572);
        q = gira(q, giro * n + base);
        q = abs(q) - 0.05;
        q.y += 0.05;
        q *= 1.1;
        d = min(d, lama(q));
    }
    return max(d, caja(p, vec2(0.15, 0.105)));
}

float flechas(vec2 p, float t) {
    vec2 q = p;
    q.x = mod(-abs(q.x) - t * 0.1, 0.12) - 0.06;
    q = vec2(-q.y, q.x - 0.06);
    float d = max(tri(q, 0.12), -tri(q + vec2(0.0, 0.05), 0.12));
    q.y += 0.05;
    q = gira(vec2(abs(q.x), q.y), -0.78539816) + vec2(-0.04, 0.05);
    float m = caja(q, vec2(0.02, 0.04));
    d = max(d, -max(m, -dot(vec2(q.x, abs(q.y) - 0.04), vec2(0.64278761, -0.76604444))));
    return max(d, caja(p, vec2(0.15, 0.12)));
}

// ---- Banda de piezas grandes ----

float equis(vec2 p, float g) {
    vec2 q = abs(p) - 0.1;
    float s = (q.y - q.x) * D45;
    return max(abs(s) - g * D45, abs(p.y) - 0.1);
}

float letraA(vec2 p) {
    float d = equis(p, 0.03);
    d = min(d, caja(abs(p) - vec2(0.1, 0.08), vec2(0.03, 0.02)));
    d = min(d, tri(vec2(p.x, 0.06 - abs(p.y)), 0.04));
    vec2 q = gira(vec2(abs(p.x) - 0.11, p.y - 0.02), 0.78539816);
    d = min(d, max(max(caja(q, vec2(0.02, 0.05)), p.y - 0.04), abs(p.x) - 0.13));
    q = vec2(abs(p.x) - 0.105, p.y + 0.05);
    return min(d, tri(vec2(q.y, -q.x), 0.025));
}

float letraB(vec2 p) {
    vec2 q = vec2(-p.y, p.x + 0.03);
    float d = max(tri(q, 0.1), -tri(q + vec2(0.0, 0.05), 0.1));
    d = min(d, tri(vec2(-p.y, p.x + 0.11), 0.02));
    q = p - vec2(0.0, 0.08);
    d = min(d, max(caja(q, vec2(0.13, 0.02)), -(q.x + 0.08 + q.y) * D45));
    float m = caja(gira(p - vec2(0.028, 0.0), -0.78539816), vec2(0.02, 0.17));
    d = min(d, max(max(m, p.y - 0.04), max(-p.y - 0.1, p.x - 0.13)));
    d = min(d, max(tri(vec2(p.x - 0.13, -p.y - 0.045), 0.085), p.x - 0.13));
    q = p + 0.015;
    return min(d, max(tri(q, 0.085), -tri(q + vec2(0.0, 0.05), 0.085)));
}

float letraC(vec2 p) {
    float s = (p.x - p.y) * D45;
    float g = 0.03 * D45;
    float d = max(abs(s) - g, abs(p.y) - 0.1);
    d = min(d, max(caja(p - vec2(0.0, 0.08), vec2(0.13, 0.02)), s - 0.02 * D45));
    d = min(d, caja(p + vec2(0.1, 0.08), vec2(0.03, 0.02)));
    d = min(d, max(max(abs(s - 0.09 * D45) - g, abs(p.y) - 0.1), p.x - 0.13));
    d = min(d, max(tri(p + vec2(-0.13, 0.02), 0.08), p.x - 0.13));
    return min(d, max(caja(p, vec2(0.13, 0.04)), s + 0.06 * D45));
}

float bandaHorizontal(vec2 p, float t) {
    if (abs(p.y) > 0.125) return 1.0;
    vec2 q = vec2((p.x - t * 0.15 - 0.5) * 3.0, p.y * 3.0 + 0.5);
    float n = fract(mod(floor(q.x), 18.0) * 0.618);
    vec2 g = (fract(q) - 0.5) * 0.28;
    if ((n >= 0.2 && n < 0.4) || n >= 0.8) g.x = -g.x;
    float d = n < 0.4 ? letraB(g) : (n < 0.6 ? letraA(g) : letraC(g));
    vec2 e = abs(g) - vec2(0.15, 0.06);
    d = max(d, (e.x + e.y) * D45) - 0.002;
    return max(max(d, abs(g.x) - 0.135), abs(p.y) - 0.12);
}

float flecha(vec2 p) {
    vec2 q = vec2(p.y, -p.x);
    float d = max(tri(q, 0.05), -tri(q + vec2(0.0, 0.025), 0.05));
    q = vec2(abs(q.x) - 0.036, q.y + 0.056);
    float m = caja(q, vec2(0.01));
    return max(d, -max(m, (abs(q.x) - 0.014 + q.y) * D45));
}

float bandaVertical(vec2 p, float t, float sube) {
    if (abs(p.x) > 0.27) return 1.0;
    vec2 q = vec2(mod(t * 0.11 - p.y, 0.22) - 0.11, p.x * 0.85);
    float d = equis(q, 0.04) - 0.002;
    d = min(d, flecha(vec2(abs(p.x) - 0.13, p.y + 0.4 * sin(t * TAU / 12.0))));
    // Hueco por donde pasa la banda horizontal, con sus dos remates
    q = vec2(p.x, p.y - sube);
    d = max(d, -caja(q, vec2(0.135, 0.14)));
    q.y = abs(q.y) - 0.28;
    float r = max(caja(q, vec2(0.15, 0.14)), (abs(q.x) - 0.26 - q.y) * D45);
    return min(d, max(abs(r) - 0.005, q.y + 0.12));
}

void main() {
    float lado = min(resolution.x, resolution.y);
    vec2 centro = gl_FragCoord.xy - 0.5 * resolution;
    float alto = gl_FragCoord.y / resolution.y;
    float t = mod(time * speed, CICLO);

    // Rejilla de paneles: sube 40 filas en cada ciclo y ahí se repite
    vec2 p = centro / lado * COLUMNAS;
    p.y += t * 40.0 / CICLO;
    vec2 id = floor(p);
    vec2 g = (p - id - 0.5) * 0.35;
    float aa = 0.35 * COLUMNAS / lado * 0.8;
    float fila = mod(id.y, 40.0);
    float columna = mod(id.x, 2.0);

    // Desbloqueo: cada pieza se abre en cuatro dentro de su marco y vuelve a encajar, del
    // centro hacia fuera
    float esquinas = marco(g);
    float hueco = 1.0;
    float encaje = 0.0;
    if (u_unlock_age < 1.5) {
        float lejos = length((id + 0.5 - vec2(0.0, t * 40.0 / CICLO)) / COLUMNAS);
        float k = u_unlock_age - 0.3 * min(lejos, 1.2);
        float abre = smoothstep(0.0, 0.22, k) * (1.0 - smoothstep(0.34, 0.72, k));
        vec2 q = abs(g) - 0.024 * abre;
        hueco = mix(1.0, step(0.0, min(q.x, q.y)), step(0.0001, abre));
        g = sign(g) * q;
        encaje = smoothstep(0.55, 0.72, k) * (1.0 - smoothstep(0.72, 1.08, k));
    }

    // Uno de cada cuatro paneles de una columna es de puntos: siempre hay alguno a la vista
    float panel = 0.0;
    float luz_puntos = 0.0;
    if (mod(fila + 2.0 * columna, 4.0) < 0.5) {
        if (abs(g.x) < 0.15 && abs(g.y) < 0.105) {
            vec2 r = g / 0.03 + vec2(5.0, 3.5);
            vec2 c = floor(r);
            float punto = length((fract(r) - 0.5) * 0.03);
            float orden = c.y * 10.0 + c.x;
            float azar = fract(orden * 0.618 + fila * 0.37);
            float vueltas = 6.0 + floor(azar * 12.0);
            float late = 0.5 + 0.5 * sin(TAU * (t * vueltas / CICLO + azar * 7.0));
            float suelto = trazo(punto - 0.0025 - 0.004 * late, aa) * step(fract(azar * 5.3), 0.45);
            if (u_charging > 0.0) {
                // Cargador: los 70 puntos salen todos y se encienden desde abajo hasta la batería
                float lleno = clamp(u_battery * 70.0 - orden, 0.0, 1.0);
                float apagado = trazo(punto - 0.0035, aa) * 0.7;
                luz_puntos = trazo(punto - 0.0095, aa) * lleno * u_charging;
                suelto = mix(suelto, apagado * (1.0 - lleno), u_charging);
            }
            panel = suelto;
        }
    } else {
        float tipo = floor(fract((fila * 2.0 + columna) * 0.618) * 4.0);
        float sentido = mod(fila, 2.0) < 0.5 ? 1.0 : -1.0;
        float d;
        if (tipo < 0.5) d = lamas(g, t, sentido);
        else if (tipo < 1.5) d = roseta(g, t, sentido);
        else if (tipo < 2.5) d = aspa(g);
        else {
            d = flechas(g, t);
            esquinas = 1.0;
        }
        panel = trazo(d, aa);
    }
    panel = max(panel * hueco, trazo(esquinas, aa));
    luz_puntos *= hueco;

    // Cruces entre las filas
    vec2 q = vec2(mod(p.x, 0.5) - 0.25, fract(p.y + 0.5) - 0.5);
    float cruz = trazo(min(caja(q, vec2(0.003, 0.03)), caja(q, vec2(0.03, 0.003))), COLUMNAS / lado * 0.8);

    // Banda
    vec2 b = centro / resolution.y;
    float sube = 0.35 * sin(t * TAU / 24.0);
    float db = min(bandaHorizontal(b - vec2(0.0, sube), t),
                   bandaVertical(b + vec2(0.6 * sin(t * TAU / 20.0), 0.0), t, sube));
    float banda = trazo(db, 0.8 / resolution.y);

    float tinta = max(panel * 0.9, cruz * 0.6);
    float fuerza = contrast * (1.0 + 0.9 * encaje * panel);
    vec3 col = mix(background_color, stroke_color, clamp(tinta * fuerza, 0.0, 1.0));
    col = mix(col, stroke_color, banda * contrast * 0.22);

    // Linterna: un haz de escáner baja por la pantalla y enciende los trazos por los que pasa
    if (u_torch > 0.0) {
        float y = alto - 1.1 + 1.5 * mod(time + 2.5, 6.0) / 6.0;
        float estela = y > 0.0 ? exp(-8.0 * y) : exp(-900.0 * y * y);
        float linea = exp(-60000.0 * y * y);
        vec3 calida = vec3(1.0, 0.90, 0.74);
        vec3 viva = mix(stroke_color, calida, u_dark * 0.55);
        col = mix(col, calida, u_torch * estela * mix(0.40, 0.10, u_dark));
        col = mix(col, viva, u_torch * estela * max(tinta, banda * 0.35) * 0.85);
        col = mix(col, calida, u_torch * linea * 0.7);
    }

    // Los puntos de la batería van encima de todo, para que se lean también con la linterna
    col = mix(col, mix(vec3(0.93, 0.36, 0.04), vec3(1.0, 0.52, 0.14), u_dark), luz_puntos * 0.92);

    gl_FragColor = vec4(col, 1.0);
}
