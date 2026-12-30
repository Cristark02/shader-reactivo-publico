// NOMBRE. Autor original: ____  Enlace: ____  Licencia: ____
// Plantilla de Shader Reactivo (OpenGL ES 2.0). Funciona tal cual: cambia «dibujo».
#ifdef GL_ES
precision highp float;
#endif

// --- Siempre disponibles ---
uniform float time;         // segundos; ya incluye el ritmo de las reacciones
uniform vec2 resolution;    // tamaño en píxeles

// --- Tuyos: cada uno necesita su entrada en «variables» del .json ---
uniform float speed;
uniform vec3 color1;        // fondo
uniform vec3 color2;        // formas

// --- Estado del móvil: declara solo los que uses ---
uniform float u_dark;       // 0 claro, 1 oscuro
uniform float u_night;      // 0 día, 1 noche
uniform float u_charging;   // 0 no, 1 enchufado
uniform float u_battery;    // 0 a 1
uniform float u_torch;      // 0 no, 1 linterna encendida
uniform float u_unlock_age; // segundos desde el desbloqueo (1000 si no aplica)

// Pulso que nace en 0, sube rápido y se apaga: para enchufar, desbloquear...
float pulso(float edad, float duracion) {
    float x = clamp(edad / duracion, 0.0, 1.0);
    return 6.75 * x * (1.0 - x) * (1.0 - x);
}

// Aquí va tu dibujo. uv: centro en 0, y de -1 a 1.
vec3 dibujo(vec2 uv, float t) {
    float onda = sin(uv.x * 1.6 + t * 0.5) * 0.25 + sin(uv.x * 3.1 - t * 0.3) * 0.1;
    float cinta = 0.0;
    for (int n = 0; n < 5; n++) {
        float i = float(n);
        float d = abs(uv.y + 0.25 - onda * (1.0 - i * 0.28) - i * 0.03);
        cinta += 0.010 / (d + 0.02);
    }
    vec3 fondo = color1 * (0.75 + 0.35 * uv.y);
    return fondo + color2 * cinta * 0.45;
}

void main() {
    vec2 uv = (2.0 * gl_FragCoord.xy - resolution) / resolution.y;

    // Desbloqueo: el dibujo se acerca un poco y vuelve
    uv *= 1.0 - 0.15 * pulso(u_unlock_age, 1.2);
    vec3 col = dibujo(uv, time * speed);

    // Modo oscuro: más oscuro, y algo más si además es de noche
    col *= mix(1.0, 0.30, u_dark) * mix(1.0, 0.8, u_dark * u_night);

    // Cargador: luz que sube desde abajo hasta el nivel de batería
    float alto = gl_FragCoord.y / resolution.y;
    float nivel = 1.0 - smoothstep(u_battery - 0.15, u_battery + 0.02, alto);
    col += color2 * 0.22 * nivel * u_charging;

    // Linterna: haz de luz desde arriba
    float haz = exp(-2.5 * abs(uv.x) / (1.25 - uv.y)) * smoothstep(-0.9, 1.0, uv.y);
    col += vec3(1.0, 0.95, 0.85) * 0.45 * haz * u_torch;

    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
