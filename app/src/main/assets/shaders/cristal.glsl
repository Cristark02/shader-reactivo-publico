// Cristal
// Autor: Hyeve
// Origen: https://www.shadertoy.com/view/flfyRS
// Licencia: licencia sin confirmar
// No consta permiso para redistribuirlo ni reutilizarlo. Ver LICENCIAS.md.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Cristal. Original: "Desire Crystal", de Hyeve, https://www.shadertoy.com/view/flfyRS
// Modificado: el original es demasiado pesado para animarlo, así que cristal_quieto.glsl dibuja un
// instante distinto en cada desbloqueo y aquí solo se colorea y se le ponen la luz y el balanceo por
// encima. Los tres colores se pueden elegir. Las reacciones son de este proyecto.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec3 background_color;
uniform vec3 core_color;
uniform vec3 outer_color;

// Las dos imágenes guardadas y cuánto se ve la nueva
uniform sampler2D cristal;
uniform sampler2D cristal_anterior;
uniform float mezcla;

// Estado del móvil. La paleta oscura va en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_torch;
uniform float u_unlock_age;

#define TAU 6.2831853
#define CAMPO 1.04

// Cuánto hay de cada color: x, centro; y, fuera; z, fondo; w, luz blanca
vec4 leer(vec2 q) {
    vec2 uv = q / CAMPO * vec2(resolution.y / resolution.x, 1.0) + 0.5;
    vec4 w = texture2D(cristal, uv);
    if (mezcla < 1.0) w = mix(texture2D(cristal_anterior, uv), w, smoothstep(0.0, 1.0, mezcla));
    return (w - 0.25) / vec4(0.4, 0.4, 0.4, 0.5);
}

// El fondo elegido es el que se ve: ya cuenta con 0.3 de luz blanca
vec3 colorear(vec4 w) {
    float luz = w.w - 0.3 * w.z;
    vec3 col = core_color * w.x + outer_color * w.y + background_color * w.z + luz;
    if (u_dark > 0.0) {
        // Las puntas del original restan azul al fondo claro: sobre uno oscuro saldrían rojas y
        // negras, así que aquí son un velo del color de fuera. Y con menos blanco, más contraste
        float punta = min(w.y, 0.0);
        vec3 noche = core_color * max(w.x + punta, 0.0) + outer_color * (max(w.y, 0.0) - 0.30 * punta)
                   + clamp(luz, 0.0, 1.0) * 0.16;
        float gris = dot(noche, vec3(0.3, 0.59, 0.11));
        noche = max(mix(vec3(gris), noche, 1.25), 0.0) * (0.6 + 1.0 * gris);
        noche += background_color * clamp(w.z, 0.0, 1.0);
        col = mix(col, noche, u_dark);
    }
    return col;
}

float luzBlanca(vec4 w) {
    return max(w.w - 0.3 * w.z, 0.0);
}

void main() {
    vec2 p = (gl_FragCoord.xy - 0.5 * resolution) / resolution.y;
    float t = time * speed;

    // Balanceo mínimo: siempre dentro del margen que deja CAMPO
    float a = 0.005 * sin(t * TAU / 23.0);
    vec2 q = mat2(cos(a), sin(a), -sin(a), cos(a)) * p;
    q += 0.003 * vec2(sin(t * TAU / 31.0), cos(t * TAU / 19.0));

    // Desbloqueo: el cristal se acerca un poco y vuelve, con un reflejo que sube
    float golpe = 0.0;
    if (u_unlock_age < 1.5) {
        golpe = smoothstep(0.0, 0.25, u_unlock_age) * (1.0 - smoothstep(0.3, 1.45, u_unlock_age));
        q *= 1.0 - 0.05 * golpe;
    }

    vec4 w = leer(q);
    vec3 col = colorear(w);
    float vidrio = clamp((w.x + w.y) * 1.8, 0.0, 1.0);

    // Brillo lento que cruza el cristal cada 16 s
    float x = dot(p, vec2(0.8, 0.6));
    float d = x + 0.9 - 1.8 * fract(t / 16.0);
    float brillo = exp(-90.0 * d * d) * 0.16;
    if (golpe > 0.0) {
        float g = x + 0.6 - 1.3 * u_unlock_age;
        brillo += exp(-40.0 * g * g) * 0.25 * golpe;
    }
    float facetas = 0.35 + 1.6 * clamp(w.w, 0.0, 0.6);
    col += brillo * vidrio * facetas * mix(vec3(1.0), outer_color + 0.35, 0.4 * u_dark);

    // Cargador: luz desde dentro. Divide en vez de sumar: aviva los colores sin volverlos lechosos
    if (u_charging > 0.0) {
        float latido = 0.9 + 0.1 * sin(time * TAU / 5.0);
        float dentro = exp(-9.0 * dot(q, q)) * vidrio * latido * u_charging;
        vec3 tono = mix(vec3(0.62, 0.42, 0.42), vec3(0.62, 0.54, 0.52), u_dark);
        col = max(col, 0.0) / (1.0 - tono * dentro);
        float nucleo = exp(-60.0 * dot(q, q)) * vidrio * latido * u_charging;
        col += vec3(1.0, 0.80, 0.62) * nucleo * (0.12 + 0.35 * clamp(w.z + luzBlanca(w), 0.0, 1.0));
    }

    // Linterna: algunos bordes separan la luz en colores, más arriba que abajo. Van cambiando despacio
    if (u_torch > 0.0) {
        vec2 e = vec2(0.0008, 0.0011);
        vec4 mas = leer(q + e), menos = leer(q - e);
        vec3 abierto = vec3(colorear(mas).r, col.g, colorear(menos).b);
        float borde = smoothstep(0.04, 0.5, length(mas - menos));
        float arriba = mix(0.3, 1.0, smoothstep(-0.45, 0.4, p.y));
        float turno = 0.35 + 0.65 * smoothstep(-0.2, 0.9, sin(q.x * 11.0 + q.y * 7.0 - t * 0.5) * sin(q.y * 13.0 - q.x * 5.0 + t * 0.37));
        vec3 arco = 0.5 + 0.5 * cos(TAU * (q.x * 1.7 + q.y * 2.3 + t / 20.0) + vec3(0.0, 2.1, 4.2));
        float fuerza = u_torch * arriba;
        col = mix(col, abierto, fuerza * 0.5 * (1.0 - u_charging * 0.5));
        col = mix(col, 0.3 + 0.8 * arco, fuerza * borde * turno * 0.95);
        // Y un poco de luz que entra desde arriba
        col += (1.0 - clamp(col, 0.0, 1.0)) * vidrio * fuerza * mix(0.10, 0.07, u_dark) * smoothstep(-0.1, 0.5, p.y);
    }

    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
