// Glossy Gradients
// Autor: Peace
// Origen: https://www.shadertoy.com/view/lX2GDR
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Glossy Gradients, de Peace. https://www.shadertoy.com/view/lX2GDR
// Adaptado a OpenGL ES 2.0 con las mismas cuentas. Son de este proyecto «speed», «softness»
// y las reacciones al estado del móvil.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform float softness; // 0: colores del original. 1: un solo color, el de la media
uniform vec3 tint;

// Estado del móvil. El ritmo del cargador va en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_torch;

#define MEDIA vec3(0.753, 0.815, 0.942)   // color medio del original, medido en capturas
#define NEGRO vec3(0.016, 0.014, 0.035)
#define VIOLETA vec3(0.36, 0.11, 0.62)
#define AZUL vec3(0.08, 0.17, 0.62)
#define TURQUESA vec3(0.02, 0.38, 0.42)
#define MEDIA_OSCURA vec3(0.055, 0.065, 0.17)

// tinte.r: giro del tono, de 0 a 1. tinte.g: saturación, 1 = 1,5 veces. Conserva el brillo
vec3 tenir(vec3 c) {
    const vec3 BRILLO = vec3(0.299, 0.587, 0.114);
    float a = 6.28318 * tint.r;
    vec3 eje = vec3(0.57735);
    float antes = dot(c, BRILLO);
    c = c * cos(a) + cross(eje, c) * sin(a) + eje * (dot(eje, c) * (1.0 - cos(a)));
    c += antes - dot(c, BRILLO);
    return clamp(mix(vec3(antes), c, tint.g * 1.5), 0.0, 1.0);
}

void main() {
    float mr = min(resolution.x, resolution.y);
    vec2 uv = (gl_FragCoord.xy * 2.0 - resolution) / mr;
    float t = time * speed;

    float d = -t * 0.5;
    float a = 0.0;
    for (int n = 0; n < 8; n++) {
        float i = float(n);
        a += cos(i - d - a * uv.x);
        d += sin(uv.y * i + a);
    }
    d += t * 0.5;
    vec3 col = vec3(cos(uv * vec2(d, a)) * 0.6 + 0.4, cos(a + d) * 0.5 + 0.5);
    col = cos(col * cos(vec3(d, a, 2.5)) * 0.5 + 0.5);

    // Cuánto le falta a cada canal para el máximo (el original va de 0,54 a 1): dibuja los pliegues
    vec3 falta = clamp((1.0 - col) / 0.46, 0.0, 1.0);

    col = mix(col, MEDIA, softness);

    // Oscuro: lo blanco del original pasa a negro y solo quedan los reflejos de color
    if (u_dark > 0.0) {
        float v = falta.g * falta.g, q = falta.r * falta.r, z = falta.r * falta.g;
        vec3 noche = NEGRO + VIOLETA * v * (1.0 - 0.6 * falta.r)
                   + TURQUESA * q * (1.0 - falta.g) + AZUL * z;
        col = mix(col, mix(noche, MEDIA_OSCURA, softness * 0.6), u_dark);
    }

    // Cargador: vetas de nácar, rosa, crema y verde agua, que siguen los pliegues
    if (u_charging > 0.0) {
        float veta = 0.5 + 0.5 * cos(a * 1.3 - d * 0.7);
        veta *= veta;
        vec3 nacar = 0.5 + 0.5 * cos((a + d) * 0.8 + vec3(0.0, 1.3, 2.9));
        vec3 claro = mix(vec3(1.0, 0.95, 0.90), 0.72 + 0.28 * nacar, 0.7);
        vec3 oscuro = col + (0.05 + 0.20 * nacar) * veta;
        col = mix(col, mix(mix(col, claro, 0.75 * veta), oscuro, u_dark), u_charging);
    }

    // Antes de la linterna: su luz no cambia de color
    if (tint.r > 0.001 || abs(tint.g * 1.5 - 1.0) > 0.003) col = tenir(col);

    // Linterna: el reflejo de una lámpara fija, arriba. Los pliegues lo deforman un poco
    if (u_torch > 0.0) {
        vec2 p = uv - vec2(0.38, resolution.y / mr - 0.62);
        p += 0.06 * (falta.rg - 0.4);
        float r2 = dot(p, p);
        float luz = 0.75 * exp(-45.0 * r2) + 0.38 * exp(-3.5 * r2);
        vec3 tono = mix(vec3(1.0, 0.99, 0.96), vec3(0.62, 0.66, 0.92), u_dark);
        col = mix(col, tono, min(luz, 1.0) * u_torch);
    }

    // Grano mínimo: evita los escalones de color en los degradados oscuros
    float grano = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    gl_FragColor = vec4(col + (grano - 0.5) / 255.0, 1.0);
}
