// Frutiger Waves
// Autor: HaleyHalcyon
// Origen: https://www.shadertoy.com/view/NXjSDc
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Frutiger Waves. Original: "Frutiger Aero Waves Wiggle Loop", de HaleyHalcyon,
// https://www.shadertoy.com/view/NXjSDc
// Modificado: adaptado a OpenGL ES 2.0, con colores elegibles y algo más oscuros, y con un
// tramado fijo en vez del que cambiaba en cada imagen. La forma y el movimiento de las olas son
// los del original. Las reacciones al estado del móvil son de este proyecto.
#extension GL_OES_standard_derivatives : enable
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec3 background_color;
uniform vec3 wave1_color;
uniform vec3 wave2_color;

// Estado del móvil. La paleta oscura y el ritmo del cargador van en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_battery;
uniform float u_torch;
uniform float u_unlock_age;

#define TURN 6.283185307
#define LUZ vec3(1.0, 1.0, 0.94)

// Curva de Bézier aplicada dos veces, como en el original
float curva(float t, float a, float b) {
    float v = 1.0 - t;
    return t * (3.0 * v * v * a + 3.0 * t * v * b + t * t);
}

float cresta(float x, float giro) {
    float f = mod(2.0 * x, 2.0);
    float a = sin(giro * TURN) * 0.4 + 0.5;
    float b = cos(giro * TURN) * 0.4 + 0.5;
    return sign(f - 1.0) * curva(clamp(curva(abs(f - 1.0), a, b), 0.0, 1.0), a, b) - f + 1.0;
}

// Pone una ola encima de lo que hay. «d» es lo que baja el punto desde la cresta
void ola(inout vec3 col, inout float brillo, float d, vec3 tono) {
    float borde = 0.75 * fwidth(d);
    float dentro = smoothstep(-borde, borde, d);
    float fondo = max(d, 0.0);
    // Cristal: más densa y clara junto a la cresta, más transparente hacia abajo
    float filo = exp(-3.5 * fondo);
    vec3 t = tono + (1.0 - tono) * filo * mix(0.30, 0.10, u_dark);
    col = mix(col, t, dentro * (0.30 + 0.22 * filo));
    if (u_torch > 0.0) brillo += dentro * (0.25 + exp(-2.2 * fondo) + exp(-14.0 * fondo));
}

void main() {
    vec2 uv = (2.0 * gl_FragCoord.xy - resolution) / length(resolution);
    float techo = resolution.y / length(resolution);
    float t = fract(time * speed / 30.0);

    // Fondo: claro en el centro y más intenso en los bordes
    float r2 = dot(uv, uv);
    float claridad = mix(0.33, 0.22, u_dark) * (1.0 - smoothstep(0.0, 0.95, r2));
    vec3 col = background_color * (1.0 - 0.22 * r2);
    col = mix(col, mix(vec3(1.0), wave1_color, u_dark), claridad);

    // Cargador: el agua se pone a la altura de la batería (0,24 es su sitio en reposo)
    float y = uv.y;
    if (u_charging > 0.0) y -= u_charging * (techo * mix(-0.92, 0.88, u_battery) + 0.24);

    // Desbloqueo: una ola sube y barre la pantalla. Al pasar levanta las demás
    float barrido = 10.0;
    if (u_unlock_age < 1.5) {
        float p = u_unlock_age / 1.45;
        float frente = mix(-techo - 0.17, techo + 1.5, p * (0.6 + 0.4 * p));
        barrido = uv.y - frente - 0.16 * sin(uv.x * 3.2 + 1.0 + p * 4.0);
        float cerca = uv.y - frente + 0.2;
        y -= 0.10 * exp(-6.0 * cerca * cerca) * (1.0 - smoothstep(0.8, 1.0, p));
    }

    float h = -4.0 * y - 0.7 * cos(1.2 * uv.x);
    float brillo = 0.0;
    ola(col, brillo, cresta(uv.x * 0.50 + t, t * 2.0) + h - 0.08, wave1_color);
    ola(col, brillo, cresta(uv.x * -0.43 + t + 0.2, t * 2.0 + 0.3) + h - 0.28, wave2_color);
    ola(col, brillo, cresta(uv.x * 0.36 + t + 0.1, t * 2.0 + 0.6) + h - 0.48, wave1_color);
    ola(col, brillo, cresta(uv.x * -0.30 + t + 0.3, t * 2.0 + 0.2) + h - 0.68, wave2_color);

    // El agua se oscurece con la profundidad: ahí van los iconos de abajo
    float hondo = smoothstep(0.6, 4.5, h);
    col = mix(col, background_color * mix(0.85, 0.55, u_dark), 0.6 * hondo);

    // Linterna: haces desde arriba que atraviesan las olas y las encienden por dentro
    if (u_torch > 0.0) {
        vec2 q = vec2(uv.x + 0.12, techo + 0.35 - uv.y);
        float a = q.x / q.y;
        float giro = time * speed * 0.12;
        float haces = 0.5 + 0.28 * sin(a * 13.0 + giro) + 0.22 * sin(a * 23.0 - giro * 1.4 + 1.0);
        haces *= haces * exp(-3.0 * a * a) * smoothstep(0.25, 0.9, q.y);
        float foco = exp(-3.2 * length(vec2(q.x, q.y - 0.35)));
        float lejos = exp(-0.45 * q.y);
        float luz = foco * 0.55 + lejos * haces * (0.35 + 0.42 * brillo) + 0.10 * lejos * brillo;
        col *= 1.0 - 0.10 * u_torch * (1.0 - u_dark);
        vec3 tono = mix(LUZ, wave1_color + 0.3, mix(0.3, 0.75, u_dark));
        col += (1.0 - col) * min(tono, 1.0) * u_torch * (1.0 - exp(-luz));
    }

    if (u_unlock_age < 1.5) {
        float d = -barrido;
        float borde = 2.0 / resolution.x;
        float cuerpo = smoothstep(-borde, borde, d);
        float resto = max(d, 0.0);
        vec3 tono = mix(wave1_color, wave2_color, smoothstep(0.0, 0.8, resto));
        tono += (1.0 - tono) * 0.45 * exp(-9.0 * resto);
        float fuerza = cuerpo * (0.75 * exp(-2.6 * resto)) * (1.0 - smoothstep(1.15, 1.45, u_unlock_age));
        col = mix(col, tono, fuerza);
    }

    // Tramado fijo: evita escalones en los degradados
    float grano = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    gl_FragColor = vec4(col + (grano - 0.5) / 255.0, 1.0);
}
