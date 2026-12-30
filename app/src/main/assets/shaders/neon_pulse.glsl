// Neon Pulse
// Autor: kishimisu
// Origen: https://www.shadertoy.com/view/mtyGWy
// Licencia: CC BY-NC-SA 4.0
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec3 color1; // capas primera y tercera
uniform vec3 color2; // segunda y cuarta

// Estado del móvil
uniform float u_dark;
uniform float u_charging;

#define TENUE 0.45         // luz del neón en modo oscuro
#define PERIODO_LATIDO 1.5 // segundos entre latidos al cargar
#define FUERZA_LATIDO 0.45 // cuánto crece el resplandor en cada latido

// Palette function from IQ
// https://iquilezles.org/articles/palettes/
// El original calculaba cos(6.28318 * (r + t + d)) en cada punto. Aquí el punto solo pone cos y sin
// de r, una vez, y lo que depende de t es igual en toda la pantalla: mismo color, muchas menos cuentas
vec3 palette(vec2 giro, float t) {
    vec3 fase = 6.28318 * (t + vec3(0.263, 0.416, 0.557));

    return 0.5 + 0.5 * (giro.x * cos(fase) - giro.y * sin(fase));
}

#define FUERZA_TINTE 1.5

// Tiñe un arcoíris con el color elegido. Blanco: nada. Casi blanco: lo colorea. Los demás: todo de ese color
void filtro(vec3 color, out vec3 deja, out vec3 pone) {
    float alto = max(max(color.r, color.g), max(color.b, 0.001));
    float vivo = 1.0 - pow(min(min(color.r, color.g), color.b) / alto, 6.0);
    deja = color * (1.0 - vivo);
    pone = color * (vivo * FUERZA_TINTE / 3.0);
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    // Normalization matching the original
    vec2 uv = (fragCoord * 2.0 - resolution.xy) / resolution.y;
    float r = length(uv);
    float caida = exp(-r);
    vec2 giro = vec2(cos(6.28318 * r), sin(6.28318 * r));
    vec3 finalColor = vec3(0.0);

    // Apply speed uniform to time
    float t = time * speed;

    vec3 deja1, pone1, deja2, pone2;
    filtro(color1, deja1, pone1);
    filtro(color2, deja2, pone2);

    for (float i = 0.0; i < 4.0; i++) {
        uv = fract(uv * 1.5) - 0.5;

        float d = length(uv) * caida;

        vec3 col = palette(giro, i * 0.4 + t * 0.4);
        float par = mod(i, 2.0);
        col = col * mix(deja1, deja2, par) + dot(col, vec3(1.0)) * mix(pone1, pone2, par);

        d = sin(d * 8.0 + t) / 8.0;
        d = abs(d);

        d = pow(0.01 / d, 1.2);

        finalColor += col * d;
    }

    // Cargador: el resplandor crece y vuelve. Va con time sin speed: el ritmo no depende de los ajustes
    float latido = 0.5 + 0.5 * cos(6.28318 * fract(time / PERIODO_LATIDO));
    latido *= latido * u_charging;
    finalColor = min(finalColor, 1000.0) * (1.0 + FUERZA_LATIDO * latido); // con tope: en el centro de una línea puede ser infinito

    // Oscuro: se baja la luz y cada línea conserva su color; solo el centro aclara un poco
    if (u_dark > 0.0) {
        float pico = max(max(finalColor.r, finalColor.g), max(finalColor.b, 0.0001));
        vec3 tono = mix(finalColor / pico, vec3(1.0), 0.6 * smoothstep(1.0, 6.0, pico));
        vec3 oscuro = tono * (1.0 - exp(-pico)) * TENUE * (1.0 + 0.35 * latido);
        finalColor = mix(min(finalColor, 1.0), oscuro, u_dark);
    }

    fragColor = vec4(finalColor, 1.0);
}

void main() {
    vec4 color = vec4(0.0);
    mainImage(color, gl_FragCoord.xy);
    gl_FragColor = color;
}

