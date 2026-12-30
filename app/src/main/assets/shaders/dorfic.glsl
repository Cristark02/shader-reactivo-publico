// Dorfic
// Autor: Shader Reactivo
// Origen: Hecho desde cero para este proyecto
// Licencia: MIT
// Texto de la licencia: LICENSE.
//
// Dorfic. Fondo original de Shader Reactivo, al estilo DORFic: la rama industrial de
// Frutiger Aero, en naranja y rojo con luz de día. No parte de código ajeno.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform float thickness; // grosor de los arcos
uniform vec3 color1;     // fondo
uniform vec3 color2;     // naranja
uniform vec3 color3;     // rojo

// Estado del móvil. Los colores del modo oscuro van en el .json
uniform float u_dark;
uniform float u_charging;
uniform float u_battery;
uniform float u_torch;
uniform float u_unlock_age;

const float PI = 3.14159265;
const float R_NIVEL = 0.655; // radio del arco que marca la batería

// Medidas en anchos de pantalla. Todo se calcula en radio y ángulo alrededor del mismo centro
float rad, ang, px, t, destello;

// Distancia al borde de un tramo de anillo. a: ángulo contado desde el centro del tramo
float tramo(float a, float radio, float grueso, float medio) {
    vec2 q = vec2(abs(rad - radio) - grueso, (abs(a) - medio) * rad);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0);
}

// Ángulo dentro de un anillo de n tramos iguales que gira
float gira(float n, float giro) {
    float paso = 2.0 * PI / n;
    return mod(ang - giro + 0.5 * paso, paso) - 0.5 * paso;
}

// Pinta una pieza: de día deja una sombra leve; en oscuro, un resplandor de su color
vec3 pieza(vec3 col, float d, vec3 tono, float alfa, float halo) {
    if (d > 0.35) return col;
    float h = exp(-max(d, 0.0) * 24.0) * alfa * halo;
    col *= 1.0 - 0.055 * h * (1.0 - u_dark);
    if (u_dark > 0.0) col += (1.0 - col) * tono * 0.36 * h * u_dark;
    if (u_torch > 0.0) {
        col = mix(col, vec3(1.0, 0.70, 0.28), 0.38 * h * destello);
        tono = mix(tono, vec3(1.0, 0.86, 0.46), 0.88 * destello);
    }
    return mix(col, tono, alfa * (1.0 - smoothstep(-px, px, d)));
}

// Color de un arco grueso: de naranja a rojo a lo largo, y algo más claro por fuera
vec3 metal(float a, float medio, float radio, float grueso) {
    vec3 c = mix(color2, color3, smoothstep(-medio, medio, a));
    return c + (1.0 - c) * 0.16 * smoothstep(-grueso, grueso, rad - radio);
}

vec3 linea(vec3 col, float radio, vec3 tono, float alfa) {
    return pieza(col, abs(rad - radio) - 0.0012, tono, alfa, 0.25);
}

// Al desbloquear, los arcos se recogen y se despliegan uno tras otro. 1: abierto del todo
float abierto(float turno) {
    if (u_unlock_age >= 1.5) return 1.0;
    return 1.0 - 0.8 * smoothstep(0.0, 0.18, u_unlock_age)
                     * (1.0 - smoothstep(0.2 + 0.09 * turno, 1.05 + 0.09 * turno, u_unlock_age));
}

// Al cargar: un arco fijo que se llena de abajo arriba, con una marca cada 10 %
vec3 indicador(vec3 col, float g) {
    float u = mod(-ang, 2.0 * PI) - 0.5 * PI; // 0 abajo, PI arriba, pasando por la izquierda
    vec3 apagado = mix(color1, color3, 0.20);
    // La parte vacía no pasa por «pieza»: el brillo de la linterna la haría parecer llena
    float hueco = tramo(u - 0.5 * PI, R_NIVEL, g * 0.9, 0.5 * PI);
    col = mix(col, apagado, u_charging * (1.0 - smoothstep(-px, px, hueco)));

    float paso = PI / 10.0;
    float marca = mod(u + 0.5 * paso, paso) - 0.5 * paso;
    float d = max(max(abs(marca) * rad - 0.0016, abs(rad - R_NIVEL + 0.066) - 0.011), abs(u - 0.5 * PI) * rad - 0.5 * PI * rad - 0.004);
    col = pieza(col, d, mix(color1, color3, 0.75), u_charging, 0.0);

    float medio = 0.5 * PI * clamp(u_battery, 0.0, 1.0) * u_charging; // crece al enchufar
    vec3 c = mix(color3, color2, clamp(u / PI, 0.0, 1.0));
    return pieza(col, tramo(u - medio, R_NIVEL, g, medio), c, smoothstep(0.0, 0.3, u_charging), 1.0);
}

void main() {
    vec2 p = gl_FragCoord.xy / resolution.x;
    float alto = resolution.y / resolution.x;
    px = 0.75 / resolution.x;
    t = time * speed;

    vec2 c = p - vec2(0.85, 0.47 * alto);
    rad = length(c);
    ang = atan(c.y, c.x);
    destello = 0.0;
    if (u_torch > 0.0) {
        // Dos brillos opuestos: casi siempre hay uno a la vista
        float onda = 0.5 + 0.5 * cos(2.0 * (ang + time * 0.45 + rad * 0.7));
        destello = u_torch * pow(onda, 14.0);
    }

    // Luz de día desde arriba a la izquierda
    vec3 col = color1 * (1.0 - 0.07 * smoothstep(0.2, 2.4, length(p - vec2(0.1, alto))));

    float a, m, g;
    // Tramos translúcidos, anchos
    a = gira(3.0, 0.7 - t * 0.021);
    col = pieza(col, tramo(a, 1.10, 0.115, 0.62 * abierto(3.0)), color2, 0.20, 0.3);
    a = gira(2.0, 2.2 + t * 0.030);
    col = pieza(col, tramo(a, 0.86, 0.150, 0.55 * abierto(1.0)), color3, 0.13, 0.3);

    // Líneas finas
    col = linea(col, 0.545, color2, 0.75);
    col = linea(col, 0.725, color3, 0.55);
    col = linea(col, 0.965, color2, 0.90);
    col = linea(col, 1.215, color3, 0.55);
    col = linea(col, 1.235, color3, 0.55);
    col = linea(col, 1.400, color2, 0.70);

    // Arcos
    g = 0.052 * thickness; m = 0.80 * abierto(1.0);
    a = gira(2.0, 2.55 - t * 0.034);
    col = pieza(col, tramo(a, 0.80, g, m), metal(a, m, 0.80, g), 1.0, 1.0);
    g = 0.014 * thickness; m = 1.15 * abierto(2.0);
    a = gira(2.0, 0.9 + t * 0.050);
    col = pieza(col, tramo(a, 0.915, g, m), color3, 1.0, 0.7);
    g = 0.030 * thickness; m = 0.50 * abierto(3.0);
    a = gira(3.0, 0.2 + t * 0.026);
    col = pieza(col, tramo(a, 1.05, g, m), metal(a, m, 1.05, g), 1.0, 1.0);
    g = 0.045 * thickness; m = 0.42 * abierto(4.0);
    a = gira(3.0, 1.9 - t * 0.018);
    col = pieza(col, tramo(a, 1.310, g, m), metal(-a, m, 1.310, g), 1.0, 1.0);

    // El arco de dentro gira suelto; al cargar deja su sitio al indicador
    g = 0.022 * thickness;
    if (u_charging < 1.0) {
        a = gira(1.0, 2.9 + t * 0.042);
        col = pieza(col, tramo(a, R_NIVEL, g, 0.75 * abierto(0.0)), color2, 1.0 - u_charging, 0.8);
    }
    if (u_charging > 0.0) col = indicador(col, g);

    // Grano mínimo: evita los escalones de color en los degradados
    float grano = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    gl_FragColor = vec4(clamp(col, 0.0, 1.0) + (grano - 0.5) / 255.0, 1.0);
}
