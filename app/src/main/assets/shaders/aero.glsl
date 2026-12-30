// Aero
// Autor: Shader Reactivo
// Origen: Hecho desde cero para este proyecto
// Licencia: MIT
// Texto de la licencia: LICENSE.
//
// Aero. Fondo original de Shader Reactivo, al estilo Frutiger Aero: cielo, césped, luces
// desenfocadas, burbujas de cristal y una onda translúcida. No parte de código ajeno.
#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform float bubbles;  // burbujas grandes, de 5 a 8
uniform vec3 color1;    // cielo
uniform vec3 color2;    // césped
uniform vec3 color3;    // luz

// Estado del móvil. El ritmo del cargador y el del desbloqueo van en el .json
uniform float u_night;
uniform float u_sun_alt;
uniform float u_charging;
uniform float u_torch;
uniform float u_unlock_age;

// Medidas en anchos de pantalla: x de 0 a 1, y de 0 a «alto» (unos 2,2)
float alto, px, t, ocaso;
vec3 luz;

// Aclara hacia un color sin pasarse nunca del máximo
vec3 velo(vec3 col, vec3 tono, float a) { return mix(col, tono, clamp(a, 0.0, 1.0)); }

float circulo(vec2 d, float r, float borde) { return 1.0 - smoothstep(r - borde, r, length(d)); }

vec3 paisaje(vec2 p) {
    float v = p.y / alto;
    float h = v - 0.30 - 0.022 * sin(p.x * 2.6 + 0.6 + t * 0.04);  // altura sobre el horizonte

    vec3 cieloAlto = color1 * 0.72;
    vec3 cieloBajo = mix(color1, luz, 0.42);
    vec3 cespedAlto = mix(color2, luz, 0.16);
    vec3 cespedBajo = color2 * 0.52;

    if (ocaso > 0.0) {
        cieloAlto = mix(cieloAlto, vec3(0.33, 0.40, 0.66), 0.85 * ocaso);
        cieloBajo = mix(cieloBajo, vec3(1.00, 0.70, 0.36), 0.88 * ocaso);
        cespedAlto = mix(cespedAlto, vec3(0.80, 0.66, 0.20), 0.70 * ocaso);
        cespedBajo = mix(cespedBajo, vec3(0.30, 0.30, 0.06), 0.60 * ocaso);
    }
    if (u_night > 0.0) {
        cieloAlto = mix(cieloAlto, color1 * 0.05 + vec3(0.005, 0.012, 0.05), u_night);
        cieloBajo = mix(cieloBajo, color1 * 0.20 + vec3(0.005, 0.02, 0.07), u_night * (1.0 - 0.45 * ocaso)); // queda un resto cálido
        cespedAlto = mix(cespedAlto, color2 * 0.14 + vec3(0.0, 0.07, 0.09), u_night);
        cespedBajo = mix(cespedBajo, color2 * 0.07 + vec3(0.0, 0.01, 0.03), u_night);
    }

    vec3 cielo = mix(cieloBajo, cieloAlto, smoothstep(0.0, 0.62, h));
    vec3 cesped = mix(cespedBajo, cespedAlto, smoothstep(-0.32, 0.0, h));
    return mix(cesped, cielo, smoothstep(-0.07, 0.07, h));
}

// Cortina tenue: el borde de abajo, más marcado; hacia arriba se deshace
vec3 aurora(vec2 p) {
    float v = p.y / alto;
    float base = 0.55 + 0.045 * sin(p.x * 3.4 + t * 0.10) + 0.025 * sin(p.x * 7.1 - t * 0.07);
    float d = v - base;
    float forma = smoothstep(-0.05, 0.03, d) * exp(-max(d, 0.0) * 6.5);
    float pliegues = 0.62 + 0.24 * sin(p.x * 13.0 + 2.0 * sin(p.x * 4.0 + t * 0.09) + t * 0.16)
                          + 0.14 * sin(p.x * 29.0 - t * 0.13);
    vec3 tono = mix(vec3(0.10, 0.75, 0.52), vec3(0.32, 0.30, 0.85), smoothstep(0.02, 0.28, d));
    return tono * forma * pliegues * 0.42;
}

vec3 desenfoque(vec3 col, vec2 p) {
    float suma = 0.0;
    for (int n = 0; n < 7; n++) {
        float i = float(n);
        float a = fract(i * 0.618 + 0.13), b = fract(i * 0.382 + 0.45);
        vec2 c = vec2(a + 0.07 * sin(t * 0.05 + i * 1.7), alto * (0.14 + 0.80 * fract(i * 0.29 + 0.1)) + 0.09 * sin(t * 0.04 + i * 2.3));
        float r = 0.13 + 0.17 * b;
        suma += circulo(p - c, r, r * 0.45) * (0.07 + 0.07 * a);
    }
    return velo(col, luz, suma * (1.0 - 0.6 * u_night));
}

// Una cinta: filo nítido arriba y cuerpo que se pierde hacia abajo
float cinta(float d, float cuerpo, float caida) {
    float dentro = smoothstep(0.0, 2.0 * px, d);
    return dentro * (cuerpo * exp(-d * caida) + 0.30 * exp(-d * 90.0));
}

vec3 onda(vec3 col, vec2 p) {
    float y1 = 0.50 + 0.085 * sin(p.x * 3.3 + t * 0.14) + 0.030 * sin(p.x * 6.1 - t * 0.09);
    float y2 = 0.43 + 0.075 * sin(p.x * 3.9 + 2.4 - t * 0.11) + 0.028 * sin(p.x * 5.3 + t * 0.08);
    float fuerza = 1.0 - 0.62 * u_night;
    col = velo(col, luz, cinta(y1 - p.y, 0.34, 6.0) * fuerza);
    return velo(col, luz, cinta(y2 - p.y, 0.26, 8.0) * fuerza);
}

// Centro (xy) y radio (z) de cada burbuja. Suben muy despacio y dan la vuelta fuera de la pantalla
vec3 lugar(float i) {
    // Al desbloquear, un empujón hacia arriba. Con el ritmo del .json, acaban más altas que antes
    float empujon = 0.0;
    if (u_unlock_age < 1.5) {
        empujon = smoothstep(0.0, 0.45, u_unlock_age) * (1.0 - smoothstep(0.45, 1.45, u_unlock_age))
                * (0.14 + 0.16 * fract(i * 0.47 + 0.1));
    }
    float r = 0.075 + 0.125 * fract(i * 0.618 + 0.30);
    float vuelta = alto + 0.5;
    float y = mod(vuelta * fract(i * 0.382 + 0.20) + t * (0.010 + 0.012 * fract(i * 0.73)) + empujon, vuelta) - 0.25;
    float x = 0.12 + 0.76 * fract(i * 0.55 + 0.22) + 0.05 * sin(t * 0.09 + i * 2.1);
    return vec3(x, y, r);
}

vec3 cristal(vec3 col, vec2 p, vec3 b) {
    vec2 d = p - b.xy;
    if (dot(d, d) > b.z * b.z) return col;
    vec2 n = d / b.z;
    float r = length(n);
    float fuera = smoothstep(1.0, 1.0 - 1.5 * px / b.z, r);

    // Cuerpo: de noche, cristal oscuro. El borde recoge luz
    vec3 c = col * (1.0 - 0.45 * u_night * (1.0 - 0.5 * r));
    float brillo = 1.0 - 0.55 * u_night;
    c = velo(c, luz, 0.34 * pow(r, 6.0) * brillo);

    // Luz que se junta abajo, como en una canica
    vec2 e = (n - vec2(0.0, -0.78)) * vec2(1.0, 1.9);
    c = velo(c, luz, 0.36 * exp(-3.5 * dot(e, e)) * brillo);

    // Reflejo de arriba: óvalo que se desvanece hacia el centro
    e = (n - vec2(0.0, 0.50)) / vec2(0.70, 0.42);
    float ovalo = 1.0 - smoothstep(0.90, 1.0, length(e));
    c = velo(c, luz, ovalo * mix(0.03, 0.62, smoothstep(0.08, 0.92, n.y)) * brillo);

    // Borde fino, más vivo arriba y abajo
    float g = max(2.0 * px / b.z, 0.016);
    float filo = 1.0 - smoothstep(0.0, g, abs(r - 1.0 + g));
    c = velo(c, luz, filo * (0.35 + 0.45 * n.y * n.y) * brillo);
    return mix(col, c, fuera);
}

// Cargador: burbujas pequeñas en columnas, cada una con su ritmo. Se encogen al subir
vec3 burbujitas(vec3 col, vec2 p, float columnas, float semilla) {
    float filas = columnas * 0.62;
    float i = floor(p.x * columnas);
    float h = fract(i * 0.618 + semilla);
    float sube = mod(t * (0.075 + 0.07 * h) * filas, 64.0) - h * 7.0;
    float fila = floor(p.y * filas - sube);
    float k = fract(mod(fila, 64.0) * 0.618 + h * 3.7);
    if (k > 0.50) return col;
    float cy = (fila + 0.5 + sube) / filas;
    float tam = u_charging * (1.0 - smoothstep(0.45, 1.65, cy));
    float r = (0.13 + 0.34 * k) / columnas * tam;
    if (r < px) return col;
    vec2 c = vec2((i + 0.5 + 0.10 * sin(t * 0.7 + k * 40.0)) / columnas, cy);
    vec2 n = (p - c) / r;
    float q = length(n);
    if (q > 1.0) return col;
    float suave = smoothstep(1.0, 1.0 - 1.5 * px / r, q);
    vec2 e = n - vec2(-0.30, 0.42);
    float a = 0.10 + 0.55 * pow(q, 5.0) + 0.75 * exp(-14.0 * dot(e, e));
    return velo(col, luz, a * suave * (1.0 - 0.35 * u_night));
}

// Linterna: la luz entra por arriba a la derecha y deja reflejos de lente en diagonal
vec3 lente(vec3 col, vec2 p) {
    vec2 foco = vec2(0.80, alto + 0.04);
    vec2 d = p - foco;
    float l = length(d);
    float giro = atan(d.x, -d.y);
    float rayos = 0.88 + smoothstep(0.1, 0.9, l) * (0.08 * sin(giro * 7.0 + t * 0.10) + 0.04 * sin(giro * 15.0 - t * 0.13));
    vec3 calida = mix(luz, vec3(1.0, 0.93, 0.74), 0.6);
    float fuerza = u_torch * mix(0.75, 0.85, u_night);
    col = velo(col, calida, fuerza * (0.75 * exp(-5.0 * l) + 0.42 * exp(-1.5 * l) * rayos));

    vec2 eje = vec2(0.22, 0.62) - foco;
    vec2 s = p - foco;
    float f1 = circulo(s - eje * 0.34, 0.055, 0.020);
    float f2 = circulo(s - eje * 0.52, 0.120, 0.035) * (0.45 + 0.55 * smoothstep(0.03, 0.12, length(s - eje * 0.52)));
    float f3 = circulo(s - eje * 0.70, 0.040, 0.016);
    float f4 = circulo(s - eje * 0.98, 0.190, 0.050) * (0.35 + 0.65 * smoothstep(0.06, 0.19, length(s - eje * 0.98)));
    col = velo(col, vec3(1.0, 0.90, 0.62), fuerza * (0.22 * f1 + 0.20 * f3));
    col = velo(col, vec3(0.62, 0.95, 0.88), fuerza * 0.20 * f2);
    return velo(col, vec3(0.72, 0.86, 1.0), fuerza * 0.17 * f4);
}

void main() {
    vec2 p = gl_FragCoord.xy / resolution.x;
    alto = resolution.y / resolution.x;
    px = 1.0 / resolution.x;
    t = time * speed;
    ocaso = smoothstep(-12.0, -4.0, u_sun_alt) * (1.0 - smoothstep(4.0, 11.0, u_sun_alt));
    luz = mix(color3, color3 * vec3(1.0, 0.86, 0.58), ocaso);
    luz = mix(luz, color3 * vec3(0.55, 0.82, 0.95), u_night);

    // Cada burbuja aumenta un poco lo que tiene detrás
    vec2 q = p;
    vec3 sitio[8];
    for (int n = 0; n < 8; n++) {
        if (float(n) >= floor(bubbles + 0.5)) break;
        vec3 b = lugar(float(n));
        sitio[n] = b;
        vec2 d = p - b.xy;
        float r2 = dot(d, d) / (b.z * b.z);
        if (r2 < 1.0) q -= d * 0.55 * (1.0 - r2);
    }

    vec3 col = paisaje(q);
    if (u_night > 0.0) col += aurora(q) * u_night;
    col = desenfoque(col, q);
    col = onda(col, q);

    if (u_charging > 0.0) {
        col = burbujitas(col, p, 9.0, 0.17);
        col = burbujitas(col, p, 15.0, 0.61);
    }
    for (int n = 0; n < 8; n++) {
        if (float(n) >= floor(bubbles + 0.5)) break;
        col = cristal(col, p, sitio[n]);
    }
    if (u_torch > 0.0) col = lente(col, p);

    // Grano mínimo: evita los escalones de color en los degradados
    float grano = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    gl_FragColor = vec4(clamp(col, 0.0, 1.0) + (grano - 0.5) / 255.0, 1.0);
}
