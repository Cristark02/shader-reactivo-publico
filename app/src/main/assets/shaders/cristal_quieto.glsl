// Cristal
// Autor: Hyeve
// Origen: https://www.shadertoy.com/view/flfyRS
// Licencia: licencia sin confirmar
// No consta permiso para redistribuirlo ni reutilizarlo. Ver LICENCIAS.md.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.
//
// Cristal, la parte pesada: se dibuja una vez y se guarda. Original: "Desire Crystal", de Hyeve,
// https://www.shadertoy.com/view/flfyRS
// Modificado: adaptado a OpenGL ES 2.0, con los giros calculados una sola vez por punto y un poco más
// de campo, para que el fondo pueda balancearla. En vez del color guarda cuánto hay de cada uno, y así
// cristal.glsl puede cambiarlos sin volver a dibujar: x, color del centro; y, color de fuera; z, fondo;
// w, luz blanca. El único cambio de la cuenta: el brillo del borde, al teñirse con el cristal, usa el
// tono medio del fondo original.
#ifdef GL_ES
precision highp float;
#endif

uniform vec2 resolution;
uniform float instante;
uniform float vacio; // 1: solo el fondo, sin cristal

#define CAMPO 1.04
#define TONO_FONDO 0.567

float sd;
float oa = 1.0;
vec4 oc = vec4(0.0);
mat2 giro_xz, giro_xy, corte_xy, corte_xz, corte_yz;

mat2 rot(float a) {
    float c = cos(a), s = sin(a);
    return mat2(c, s, -s, c);
}

const float D = 0.70710678;
const mat2 MAS = mat2(D, D, -D, D);
const mat2 MENOS = mat2(D, -D, D, D);

float caja(vec3 p, vec3 s) {
    vec3 q = abs(p) - s;
    return min(max(q.x, max(q.y, q.z)), 0.0) + length(max(q, 0.0));
}

float capsula(vec3 p, vec2 s) {
    p.y += s.x / 2.0;
    p.y -= clamp(p.y, 0.0, s.x);
    return length(p) - s.y;
}

float mezcla_forma;

float mapa(vec3 p) {
    float lejos = length(p);
    p.xz *= giro_xz;
    p.xy *= giro_xy;
    for (int i = 0; i < 3; i++) {
        p.xy *= MAS;
        p.xz *= MAS;
        p = abs(p) - 1.0;
        p.xy *= MENOS;
        p.xz *= MENOS;
    }
    sd = capsula(p, vec2(1.0)) - 0.05;
    vec3 c = p;
    c.xy *= corte_xy;
    c.xz *= corte_xz;
    c.yz *= corte_yz;
    sd = max(sd, 0.2 - abs(c.x));
    sd = min(sd, caja(p, vec3(0.1, 2.1, 8.0)) - 0.3);
    sd = mix(sd, capsula(p, vec2(4.0, 1.0)), mezcla_forma);
    sd = abs(sd) - 0.001;
    if (sd < 0.001) {
        float t = pow(lejos * 0.18, 1.5);
        oc = vec4(1.0 - t, t, 0.0, 0.0);
        oa = 1.05 - lejos * 0.2;
    }
    return sd;
}

void main() {
    vec2 uv = (gl_FragCoord.xy - 0.5 * resolution) / resolution.y * CAMPO;
    vec3 ro = vec3(0.0, 0.0, -15.0);
    vec3 rd = normalize(vec3(uv, 1.0));

    float tt = mod(instante, 260.0);
    giro_xz = rot(tt * 0.2);
    giro_xy = giro_xz;
    float a = sin(tt * 0.1);
    corte_xy = rot(a);
    corte_xz = rot(a * 0.5);
    corte_yz = rot(a + a);
    mezcla_forma = cos(tt * 0.5) * 0.5 + 0.5;

    vec4 suma = vec4(0.0);
    float alfa = 0.0;
    float es = 0.0;
    for (int i = 0; i < 20; i++) {
        float cd = 0.0;
        if (vacio > 0.5) cd = 1000.0;
        else {
            for (int j = 0; j < 512; j++) {
                mapa(ro + rd * cd);
                cd += sd;
                if (sd < 0.0001 || cd > 128.0) break;
            }
        }
        // El fondo depende de hacia dónde mira el rayo
        vec3 r3 = pow(abs(rd + vec3(0.0, 0.5, 0.0)), vec3(3.0));
        vec4 fondo = vec4(0.0, 0.0, 1.0, length(r3) * 0.3);
        if (cd > 128.0) {
            suma += fondo * (1.0 - alfa);
            alfa = 1.0;
            break;
        }

        vec3 cp = ro + rd * cd;
        vec3 cn = normalize(mapa(cp) - vec3(mapa(cp - vec3(0.001, 0.0, 0.0)),
                                            mapa(cp - vec3(0.0, 0.001, 0.0)),
                                            mapa(cp - vec3(0.0, 0.0, 0.001))));
        ro = cp - cn * 0.01;
        bool entra = mod(float(i), 2.0) < 0.5;
        vec3 cr = refract(rd, cn, entra ? 1.0 / 1.1 : 1.1);
        if (length(cr) == 0.0 && es <= 0.0) {
            cr = reflect(rd, cn);
            es = 2.0;
        }
        if (mod(max(es, 0.0), 3.0) < 0.5) rd = cr;
        es -= 1.0;

        r3 = pow(abs(rd + vec3(0.0, 0.5, 0.0)), vec3(3.0));
        fondo = vec4(0.0, 0.0, 1.0, length(r3) * 0.3);
        vec3 nl = cn * vec3(0.4, 0.7, 0.8);
        float df = clamp(length(nl), 0.0, 1.0);
        float k = pow(1.0 - df, 3.0) * 0.5;
        vec4 fr = k * (fondo + vec4(0.0, 0.0, 0.0, 0.4));
        float tinte = k * (TONO_FONDO + fondo.w + 0.4);
        float sp = (1.0 - length(cross(cr, nl))) * 0.2;
        vec4 color = oc;
        float opaco = oa;
        float ao = min(mapa(cp + cn * 0.3) - 0.3, 0.3) * 0.5;
        vec4 cc = color * (df + tinte) + fr + vec4(0.0, 0.0, 0.0, sp + ao);

        suma += cc * opaco * (1.0 - alfa);
        alfa += opaco * (1.0 - alfa);
        if (alfa >= 1.0) break;
    }
    suma /= alfa;

    // Caben valores algo negativos, que el original también tiene. El grano evita los escalones
    float grano = fract(52.98 * fract(dot(gl_FragCoord.xy, vec2(0.0671, 0.00584)))) - 0.5;
    gl_FragColor = suma * vec4(0.4, 0.4, 0.4, 0.5) + 0.25 + grano / 255.0;
}
