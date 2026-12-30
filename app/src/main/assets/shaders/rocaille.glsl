// Rocaille
// Autor: Xor (@XorDev)
// Origen: https://www.shadertoy.com/view/WXyczK
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform float scale;
uniform vec3 tint;

// Estado del móvil
uniform float u_dark;
uniform float u_charging;
uniform float u_plug_age;
uniform float u_unlock_age;

#define LUZ_OSCURO 0.62         // brillo máximo en modo oscuro
#define FUERZA_ESTALLIDO 0.85   // cuánta luz añade el estallido al enchufar, en claro
#define DURACION_ESTALLIDO 2.0  // segundos hasta que se apaga del todo
#define DURACION_DESBLOQUEO 1.5 // el mismo estallido, al desbloquear

// Tanh approximation for GLES 2.0
// tanh(x) = (exp(2x) - 1) / (exp(2x) + 1)
vec4 tanh_approx(vec4 x) {
    vec4 ex = exp(2.0 * x);
    return (ex - 1.0) / (ex + 1.0);
}

// Luz del estallido: nace en el centro, se abre hacia los bordes y se apaga. 0 = no hay
// edad: de 0 a 1
float estallido(vec2 uv, float edad) {
    float r = length(uv);
    float frente = 1.5 * sqrt(edad);
    float onda = exp(-8.0 * (r - frente) * (r - frente));
    float brasa = 0.6 * exp(-2.0 * r * r);
    return (onda + brasa) * (1.0 - edad) * (1.0 - edad);
}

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

void mainImage(out vec4 O, vec2 I) {
    //Vector for scaling and turbulence
    vec2 v = resolution.xy;

    //Centered and scaled coordinates
    // Original: p = (I+I-v)/v.y/.3;
    // We use 'scale' uniform. Default should be 0.3 to match original.
    vec2 p = (I+I-v)/v.y / scale;

    //Iterators for layers and turbulence frequency
    float i = 0.0;
    float f = 0.0;

    O = vec4(0.0);

    // Original loop: for(O*=i;i++<9.; ... )
    // i starts at 0. Check (0<9) -> True, i becomes 1. Body runs with i=1.
    // ...
    // Check (8<9) -> True, i becomes 9. Body runs with i=9.
    // So loop runs with i = 1.0, 2.0, ... 9.0

    for(i=1.0; i<=9.0; i++) {
        //Turbulence loop
        v = p;
        // Inner loop: for(v=p,f=0.;f++<9.;v+=sin(v.yx*f+i+iTime)/f);
        // f starts 0. Check (0<9) -> True, f becomes 1. Body runs with f=1.
        for(f=1.0; f<=9.0; f++) {
            v += sin(v.yx * f + i + time * speed) / f;
        }

        //Add coloring, attenuating with turbulent coordinates
        O += (cos(i + vec4(0,1,2,3)) + 1.0) / 6.0 / length(v);
    }

    //Tanh tonemapping
    vec3 L = min(O.rgb * O.rgb, 1000.0);
    O = tanh_approx(O*O);

    // Estallido: aviva los hilos de luz y rellena solo lo que falta hasta el máximo, sin quemar
    vec2 uv = (I+I-resolution.xy)/resolution.y;
    // u_charging sube en 0,6 s: el arranque es gradual, y también el final si se desenchufa antes
    float luz = estallido(uv, clamp(u_plug_age / DURACION_ESTALLIDO, 0.0, 1.0)) * u_charging;
    if (u_unlock_age < DURACION_DESBLOQUEO)
        luz = max(luz, estallido(uv, u_unlock_age / DURACION_DESBLOQUEO) * smoothstep(0.0, 0.4, u_unlock_age));
    vec3 hilos = 1.0 - exp(-1.5 * L);
    O.rgb += (1.0 - O.rgb) * luz * FUERZA_ESTALLIDO * (0.12 + hilos);

    // Oscuro: cada color cálido pasa a uno frío, y lo más brillante no llega a blanco
    vec3 q = 1.0 - exp(-0.45 * L * (1.0 + 2.0 * luz));
    vec3 frio = q.r * vec3(0.30, 0.10, 0.45) + q.g * vec3(0.03, 0.42, 0.33) + q.b * vec3(0.05, 0.22, 0.25);
    O.rgb = mix(clamp(O.rgb, 0.0, 1.0), frio * LUZ_OSCURO, u_dark);
    if (tint.r > 0.001 || abs(tint.g * 1.5 - 1.0) > 0.003) O.rgb = tenir(O.rgb);
    O.a = 1.0;
}

void main() {
    vec4 color = vec4(0.0);
    mainImage(color, gl_FragCoord.xy);
    gl_FragColor = color;
}

