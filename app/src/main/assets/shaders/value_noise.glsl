// Domain Warp Noise
// Autor: Autor por anotar
// Origen: https://www.shadertoy.com/view/3XGBWh
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

// App-supplied uniforms
uniform float time;
uniform vec2 resolution;

uniform vec3 color1;
uniform vec3 color2;
uniform vec3 color3;
uniform vec3 color4;

// User-configurable uniforms
uniform float speed;
uniform float duration;

// Estado del móvil. La paleta oscura y la velocidad del cargador van en el .json
uniform float u_dark;
uniform float u_torch;

#define PUNTO_LUZ vec2(0.0, -0.12)      // donde está la luz: 0,0 es el centro; bajo el reloj
#define ALCANCE_LUZ 5.0                 // más alto, luz más recogida
#define COLOR_LUZ vec3(1.0, 0.86, 0.62)

// A mobile-safe hash function
float hash_21(vec2 p)
{
// p llega ya entre 0 y 289 (value_noise): repetir aquí el mod del original no cambiaba nada
vec3 p3 = fract(vec3(p.xyx) * 0.1031);
p3 += dot(p3, p3.yzx + 33.33);
return fract((p3.x + p3.y) * p3.z);
}

float rand1(float p)
{
    p = fract(p * 0.1031);
    p *= p + 33.33;
    p *= p + p;
    return fract(p);
}

float value_noise(vec2 p)
{
vec2 i = floor(p);
vec2 f = fract(p);

// QUINTIC INTERPOLATION:
// This entirely removes the C2 derivative discontinuities
// that cause grid-snapping when domain warping is applied.
f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);

// Explicitly wrap integer coordinates to prevent precision loss
float a = hash_21(mod(i, 289.0));
float b = hash_21(mod(i + vec2(1.0, 0.0), 289.0));
float c = hash_21(mod(i + vec2(0.0, 1.0), 289.0));
float d = hash_21(mod(i + vec2(1.0, 1.0), 289.0));

return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float stepsmooth(float v, float a)
{
    return smoothstep(v, v + 0.1, a);
}

vec3 samplePoint(vec2 p) {
// Prevent float precision explosion over days of phone uptime
// by seamlessly looping time on a large interval
float t = mod(time * speed, duration * 1000.0);
float dur = duration;
vec2 op = p;

// Restrict the seed to a safe float range
float seed = mod(9000.0 * (rand1(floor(t/dur)) - 0.5), 289.0);

float v = value_noise(18.0 * p + seed);

// Domain warp
p += v * mod(t, dur);

// FBM
v = value_noise(5.0 * p + seed);

float d = max(abs(op.x) / (resolution.x / resolution.y), abs(op.y));
v *= 1.0 / (1.0 + d * d * d * 5.0);

vec3 col = vec3(0.0);
col = mix(col, color1, stepsmooth(0.5, v));
col = mix(col, color2, stepsmooth(0.6, v));
col = mix(col, color3, stepsmooth(0.7, v));
col = mix(col, color4, stepsmooth(0.8, v));

// Linterna: lo que era negro pasa a ser cristal tintado, con un borde oscuro como el plomo
if (u_torch > 0.0) {
    float cristal = 1.0 - smoothstep(0.38, 0.43, v);
    col += u_torch * cristal * mix(color4, color3, smoothstep(0.18, 0.40, v)) * 0.3;
}

col *= smoothstep(0.0, 2.0, min(mod(t, dur), 2.0)); // fade in
// Con la linterna, el dibujo se apaga antes de cambiar: el corte se notaría mucho más
col *= 1.0 - u_torch * smoothstep(0.88, 1.0, mod(t, dur) / dur);

return col;
}

// Vidriera iluminada por detrás desde un punto que se mece despacio
vec3 vidriera(vec3 col, vec2 uv)
{
    vec2 q = uv - PUNTO_LUZ - vec2(0.07 * sin(time * 0.23), 0.05 * sin(time * 0.31));
    float luz = 1.0 / (1.0 + ALCANCE_LUZ * dot(q, q) * 4.0);
    float fuerza = mix(1.0, 0.75, u_dark);

    // Colores más vivos: se alejan de su gris
    float gris = dot(col, vec3(0.299, 0.587, 0.114));
    vec3 vivo = max(mix(vec3(gris), col, 1.35 + 0.35 * u_dark), 0.0);

    vivo *= mix(vec3(1.0), COLOR_LUZ, luz) * (0.08 + 4.0 * luz * fuerza);
    // Lo que se cuela alrededor del punto, aunque el dibujo esté apagado
    vivo += COLOR_LUZ * mix(0.35, 0.12, u_dark) * exp(-11.0 * length(q));
    return vivo / (1.0 + 0.35 * vivo); // sin quemar el centro
}

void mainImage(out vec4 fragColor, in vec2 fragCoord)
{
    vec2 uv = (fragCoord - 0.5 * resolution.xy) / resolution.y;
    vec3 col = vec3(0.0);

    // Anti-aliasing
    vec2 px = 1.0 / resolution.xy;
    float c = 0.0;

    for (int i = -1; i <= 1; i++) {
        for (int j = -1; j <= 1; j++) {
            col += samplePoint(uv + px / 4.0 * vec2(float(i), float(j)));
            c += 1.0;
        }
    }
    col /= c;

    if (u_torch > 0.0) col = mix(col, vidriera(col, uv), u_torch);

    col = pow(col, vec3(0.4545));
    fragColor = vec4(col, 1.0);
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}