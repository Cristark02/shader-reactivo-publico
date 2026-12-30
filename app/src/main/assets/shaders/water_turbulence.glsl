// Water Turbulence
// Autor: Dave_Hoskins, sobre un efecto de joltz0r
// Origen: https://www.shadertoy.com/view/MdlXz8
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;      // User controlled speed
uniform float intensity;  // User controlled intensity (was 0.005)

uniform vec3 water_color;
uniform vec3 light_color;  // reflejos

// Estado del móvil
uniform mediump float u_night;
uniform mediump float u_charging;
uniform mediump float u_torch;
uniform float u_unlock_age;

#define TAU 6.28318530718
#define MAX_ITER 5
#define TINTE vec3(0.0, 0.35, 0.5)
#define TINTE_NOCHE vec3(0.0, 0.02, 0.05)
#define REFLEJOS_NOCHE vec3(0.17, 0.25, 0.32) // al 25 %, algo azulados
// Los del .json, de día y de noche. Se suma lo que se aparta de ellos: sin cambiar nada, el resultado es el de siempre
#define AGUA_JSON mix(vec3(0.0, 89.0, 128.0), vec3(0.0, 5.0, 13.0), u_night)/255.0
#define LUZ_JSON mix(vec3(255.0), vec3(43.0, 64.0, 82.0), u_night)/255.0
#define CIAN vec3(0.05, 0.85, 0.95)

float azar(vec2 celda) {
    return fract(sin(dot(celda, vec2(127.1, 311.7))) * 43758.5453);
}

// Cada punto de la rejilla se enciende y se apaga despacio, a su propio compás
mediump float pulso(vec2 celda) {
    float a = azar(celda);
    return 0.5 + 0.5*sin(TAU*a + time*(1.0 + 0.8*fract(a*7.3)));
}

// Manchas de bioluminiscencia, de 0 a 1. pos: en anchos de pantalla.
mediump float manchas(vec2 pos) {
    pos = pos*3.0 + 0.35*sin(pos.yx*7.0 + time*0.15); // bordes irregulares, que no se vea la rejilla
    vec2 celda = floor(pos);
    vec2 f = fract(pos);
    // De aquí en adelante, en mediump: para colores sobra, y la gráfica va al doble
    mediump vec2 g = f;
    g = g*g*(3.0 - 2.0*g);
    mediump float v = mix(mix(pulso(celda), pulso(celda + vec2(1.0, 0.0)), g.x),
                  mix(pulso(celda + vec2(0.0, 1.0)), pulso(celda + vec2(1.0, 1.0)), g.x), g.y);
    return smoothstep(0.35, 0.95, v);
}

// Luz que entra por arriba, se abre en haces y se pierde con la profundidad (el rojo, antes).
// pantalla: de 0 a 1, con el 1 arriba. cresta: de 0 a 1, los reflejos del agua.
mediump vec3 luzDesdeArriba(vec2 pantalla, mediump float cresta) {
    mediump float fondo = 1.0 - pantalla.y;
    // atan(k), con un polinomio que se equivoca en 0,00001 entre -1 y 1. En vertical, k no pasa de 0,9
    float k = clamp((pantalla.x - 0.5)*resolution.x/resolution.y/(fondo + 0.25), -1.0, 1.0);
    float kk = k*k;
    float angulo = k*(0.999866 + kk*(-0.3302995 + kk*(0.180141 + kk*(-0.085133 + kk*0.0208351))));
    mediump float haces = 0.5 + 0.5*sin(angulo*17.0 + time*0.25)*sin(angulo*29.0 - time*0.17);
    mediump vec3 alcance = exp(-fondo*vec3(6.0, 3.4, 2.8));
    return vec3(0.7, 0.93, 1.0) * (u_torch * mix(0.7, 1.0, u_night)) * alcance * (0.12 + 0.23*haces + 0.45*cresta);
}

void mainImage( out vec4 fragColor, in vec2 fragCoord )
{
    // Apply user speed. Original was iTime * .5
    float t_val = time * speed + 23.0;

    vec2 uv = fragCoord.xy / resolution.xy;

    // Al desbloquear, una onda sale de donde está la huella y mueve el agua a su paso
    float anillo = 0.0;
    if (u_unlock_age < 1.5) {
        vec2 d = (fragCoord.xy - vec2(0.5, 0.42)*resolution.x) / resolution.x;
        float r = length(d);
        float x = (r - 1.75*u_unlock_age) / 0.20;
        anillo = exp(-x*x) * smoothstep(0.0, 0.12, u_unlock_age) * (1.0 - smoothstep(0.7, 1.45, u_unlock_age));
        uv -= d/max(r, 0.001) * (0.12*anillo) * vec2(1.0, resolution.x/resolution.y);
    }

    // Correct aspect ratio
    uv.x *= resolution.x / resolution.y;

    // Tiling logic from original
    vec2 p = mod(uv*TAU, TAU)-250.0;

    // Mismo cálculo que el original, con menos senos: cos(t - x) y cos(t + x) salen de los senos y
    // cosenos de t y de x por separado. Los de t son iguales en toda la pantalla, y los de cada
    // punto sirven también para la vuelta siguiente
    vec2 si = sin(p);
    vec2 ci = cos(p);
    float c = 0.0;
    float inten = .005; // Default fallback
    if (intensity > 0.0) inten = intensity;

    for (int n = 0; n < MAX_ITER; n++)
    {
        float t = t_val * (1.0 - (3.5 / float(n+1)));
        float st = sin(t);
        float ct = cos(t);
        vec2 a = vec2(ct*ci.x, st*ci.y); // cos(t -+ x) = a.x +- b.x    sin(t +- y) = a.y +- b.y
        vec2 b = vec2(st*si.x, ct*si.y);
        vec2 i = p + vec2(a.x + b.x + a.y + b.y, a.y - b.y + a.x - b.x);
        si = sin(i);
        ci = cos(i);
        float sx = si.x*ct + ci.x*st; // sin(i.x + t)
        float cy = ci.y*ct - si.y*st; // cos(i.y + t)
        vec2 q = vec2(p.x*cy, p.y*sx);
        c += abs(sx*cy)*inversesqrt(dot(q, q));
    }

    c = (1.0 + c/inten) / float(MAX_ITER);
    c = 1.17-pow(c, 1.4);

    c *= c;
    c *= c;
    c = min(c*c, 100.0); // elevado a 8. El tope es para que quepa en mediump: más de 6 ya sale blanco

    mediump vec3 colour = vec3(c);
    mediump float cresta = min(c, 1.0);

    // Original: clamp(colour + vec3(0.0, 0.35, 0.5), 0.0, 1.0)
    // Blue-ish tint
    colour = colour*max(mix(vec3(1.0), REFLEJOS_NOCHE, u_night) + (light_color - LUZ_JSON), 0.0)
           + max(mix(TINTE, TINTE_NOCHE, u_night) + (water_color - AGUA_JSON), 0.0);

    // Con «if», lo que está apagado no gasta
    if (u_charging > 0.0) {
        mediump vec3 cian = CIAN * (u_charging * mix(0.35, 1.0, u_night));
        colour += cian * (manchas(fragCoord.xy/resolution.x) * (0.04 + 1.15*cresta));
    }
    colour += vec3(0.55, 0.85, 1.0) * (anillo * mix(0.30, 0.16, u_night) * (0.6 + cresta));
    if (u_torch > 0.0) {
        colour += luzDesdeArriba(fragCoord.xy/resolution.xy, cresta);
    }
    colour = clamp(colour, 0.0, 1.0);

    fragColor = vec4(colour, 1.0);
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}


