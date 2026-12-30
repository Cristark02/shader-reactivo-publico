// Onda XMB
// Autor: int_45h; colores y tramado, llmciv
// Origen: https://www.shadertoy.com/view/XdGfRR https://www.shadertoy.com/view/fcf3Dn
// Licencia: Uso libre (int_45h) y CC BY-NC-SA (por defecto en Shadertoy) (llmciv)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Onda XMB (PS3). Original: int_45h, https://www.shadertoy.com/view/XdGfRR
// «do whatever you want with this shader». Los colores por hora y el tramado son de
// una versión posterior, la de llmciv (https://www.shadertoy.com/view/fcf3Dn).
// Adaptado a OpenGL ES 2.0: hash sin enteros, un rayo por píxel en vez de 4 y menos pasos.
// Las reacciones al estado del móvil son de este proyecto.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform float dust;     // cantidad de brillos
uniform vec3 color1;    // tono claro del fondo
uniform vec3 color2;    // tono oscuro del fondo

// Estado del móvil. Los grises de la noche y el ritmo del cargador van en el .json
uniform float u_night;
uniform float u_sun_alt;
uniform float u_charging;
uniform float u_torch;
uniform float u_torch_age;
uniform float u_unlock_age;

#define PASOS 64
#define MIN_DIST 0.04
#define MAX_DIST 40.0
#define NORMAL vec2(0.998752, 0.049938) // normalize(vec3(0.0, 1.0, 0.05)), sin la x, que es 0

#define OCASO_CLARO vec3(0.98, 0.56, 0.30)
#define OCASO_OSCURO vec3(0.70, 0.28, 0.30)
#define REFLEJO vec3(1.0, 0.95, 0.86)

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float value2d(vec2 p) {
    vec2 g = floor(p), c = p - g;
    c *= c * c * (3.0 - 2.0 * c);
    return mix(mix(hash12(g), hash12(g + vec2(1.0, 0.0)), c.x),
               mix(hash12(g + vec2(0.0, 1.0)), hash12(g + vec2(1.0, 1.0)), c.x), c.y);
}

float sdf(vec3 p, float t) {
    p *= 2.0;
    float o = 8.2 * sin(0.05 * p.x + t * 0.25)
            + 0.04 * p.z * sin(p.x * 0.11 + t) * 2.0 * sin(p.z * 0.2 + t)
              * value2d(vec2(0.03, 0.4) * p.xz + vec2(t * 0.5, 0.0));
    return abs(dot(p.yz, NORMAL) + 2.5 + o * 0.5);
}

// Si el rayo pasa lejos de la onda en todo su recorrido: ni la toca ni lleva brillos cerca.
// Es la misma cuenta que sdf() con lo que ondula sustituido por su máximo y su mínimo. Lo que
// queda es una recta, así que basta con mirar los extremos. Ahorra recorrer media pantalla.
bool lejos(vec3 d, float tm) {
    float centro = 2.5 + 4.1 * sin(2.0 * d.x + tm * 0.25);
    float margen = 8.2 * abs(d.x);
    float pendiente = dot(d.yz, NORMAL);
    vec3 s = vec3(4.0, 20.0, 80.0); // el doble de la distancia: cerca, a 10 y a MAX_DIST
    vec3 minimo = centro - margen + s * (pendiente - 0.04);
    vec3 maximo = centro + margen + s * (pendiente + 0.04);
    return (minimo.x > MIN_DIST && min(minimo.y, minimo.z) > 3.0)
        || (maximo.x < -MIN_DIST && max(maximo.y, maximo.z) < -3.0);
}

// x: opacidad de la onda. y: cercanía, para colocar los brillos
vec2 onda(vec3 d, float ruido, float tm) {
    if (lejos(d, tm)) return vec2(0.0);
    float t = ruido * 2.0, a = 0.0, g = MAX_DIST, n = MAX_DIST;
    for (int i = 0; i < PASOS; i++) {
        vec3 p = d * t;
        n = sdf(p, tm);
        if (t > 10.0) g = min(g, n);
        if (t >= MAX_DIST) break;
        if (n < MIN_DIST) {
            a += 0.034 * smoothstep(0.0, 0.3, p.z * 0.009);
            t += 0.1;
        } else {
            t += n * 0.8;
        }
    }
    if (t <= 10.0) g = n; // se quedó sin pasos avanzando pegado a la onda: está cerca, no lejos
    return vec2(a, max(1.0 - g / 3.0, 0.0));
}

float brillos(vec2 uv, float tm) {
    vec2 p = uv * vec2(resolution.x / resolution.y, 1.0) * 60.0 + tm * vec2(0.9, -0.4);
    vec2 id = floor(p);
    float r = hash12(id);
    vec2 c = fract(p) - 0.5 - 0.3 * (vec2(hash12(id + 7.1), hash12(id + 3.7)) - 0.5);
    float punto = (1.0 - smoothstep(0.0, 0.16, length(c)))
                * max(step(0.86, r), u_charging * step(0.70, r)); // al cargar, el doble de puntos
    return punto * (0.5 + 0.5 * sin(tm * (0.6 + r) + r * 60.0));
}

void main() {
    vec2 uv = gl_FragCoord.xy / resolution;
    vec3 d = vec3((gl_FragCoord.xy - 0.5 * resolution) / resolution.y, 1.0);
    float t = time * speed;
    float ruido = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));

    // Al desbloquear, la cinta sube y se asienta, bajando un poco de más
    vec2 uvBrillos = uv;
    if (u_unlock_age < 1.5) {
        float e = u_unlock_age;
        float sube = 0.13 * sin(4.6 * e) * exp(-1.5 * e) * (1.0 - smoothstep(0.8, 1.45, e));
        d.y -= sube;
        uvBrillos.y -= sube;
    }

    vec2 o = onda(d, ruido, t);
    float mezcla = mix(uv.x, 1.0 - uv.x, uv.y);
    vec3 col = mix(color1, color2, mezcla);

    // Amanecer y atardecer: tono cálido, que se va apagando al hacerse de noche
    float ocaso = smoothstep(-12.0, -4.0, u_sun_alt) * (1.0 - smoothstep(4.0, 11.0, u_sun_alt));
    if (ocaso > 0.0) {
        vec3 calido = mix(OCASO_CLARO, OCASO_OSCURO, mezcla) * (1.0 - 0.6 * u_night);
        col = mix(col, calido, 0.88 * ocaso);
    }

    // Cargador: la onda gana luz y un halo alrededor
    col += col * (mix(0.13, 0.35, u_night) * u_charging * o.y * o.y);
    col = mix(col, vec3(1.0), clamp(o.x * (1.0 + 0.6 * u_charging), 0.0, 1.0));
    if (o.y > 0.0) col += brillos(uvBrillos, t) * o.y * dust * (1.0 + 0.4 * u_charging);

    // Linterna: un reflejo cruza la cinta en 4 s, cada 6. Con u_torch_age en 1000 queda fuera
    if (u_torch > 0.0) {
        float x = uv.x + 0.25 * (uv.y - 0.4) + 0.4 - 1.8 * min(mod(u_torch_age, 6.0) / 4.0, 1.0);
        float luz = u_torch * exp(-28.0 * x * x);
        col += REFLEJO * (luz * (1.4 * min(o.x, 0.5) + 0.10 * o.y * o.y * o.y));
    }

    col += (ruido - 0.5) / 255.0;
    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
