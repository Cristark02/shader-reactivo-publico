// Neon Halo
// Autor: magician0809
// Origen: https://www.shadertoy.com/view/3tBGRm
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed; // User controlled speed
uniform float scale; // User controlled scale

// User customizable colors
uniform vec3 color1;
uniform vec3 color2;
uniform vec3 color3;

// Estado del móvil
uniform float u_dark;
uniform float u_charging;
uniform float u_battery;
uniform float u_unlock_age;

#define TENUE 0.5           // luz del anillo en modo oscuro
#define VACIO 0.14          // luz de la parte sin cargar
#define ANCHO_CARGANDO 0.96 // parte del ancho de la pantalla que ocupa el anillo al cargar

// Fallback constants if uniforms aren't set (though in this app they always should be if defined in json)
// const vec3 color1 = vec3(0.611765, 0.262745, 0.996078);
// const vec3 color2 = vec3(0.298039, 0.760784, 0.913725);
// const vec3 color3 = vec3(0.062745, 0.078431, 0.600000);

// Helper for mapping uniforms to the shader's expected variables
// #define color1 _color1
// #define color2 _color2
// #define color3 _color3

const float innerRadius = 0.6;
const float noiseScale = 0.65;

// Hash function from Shadertoy
vec3 hash33(vec3 p3) {
    p3 = fract(p3 * vec3(.1031,.11369,.13787));
    p3 += dot(p3, p3.yxz+19.19);
    return -1.0 + 2.0 * fract(vec3(p3.x+p3.y, p3.x+p3.z, p3.y+p3.z)*p3.zyx);
}

float snoise3(vec3 p) {
    const float K1 = 0.333333333;
    const float K2 = 0.166666667;
    vec3 i = floor(p + (p.x + p.y + p.z) * K1);
    vec3 d0 = p - (i - (i.x + i.y + i.z) * K2);
    vec3 e = step(vec3(0.0), d0 - d0.yzx);
    vec3 i1 = e * (1.0 - e.zxy);
    vec3 i2 = 1.0 - e.zxy * (1.0 - e);
    vec3 d1 = d0 - (i1 - K2);
    vec3 d2 = d0 - (i2 - K1);
    vec3 d3 = d0 - 0.5;
    vec4 h = max(0.6 - vec4(dot(d0, d0), dot(d1, d1), dot(d2, d2), dot(d3, d3)), 0.0);
    vec4 n = h * h * h * h * vec4(dot(d0, hash33(i)), dot(d1, hash33(i + i1)), dot(d2, hash33(i + i2)), dot(d3, hash33(i + 1.0)));
    return dot(vec4(31.316), n);
}

float light1(float intensity, float attenuation, float dist) {
    return intensity / (1.0 + dist * attenuation);
}

float light2(float intensity, float attenuation, float dist) {
    return intensity / (1.0 + dist * dist * attenuation);
}

// Parte del anillo que está llena: 1 dentro, 0 fuera. Empieza arriba y va en sentido horario
float lleno(vec2 uv, float nivel) {
    float vuelta = fract(atan(uv.x, uv.y) / 6.2831853);
    float fuera = vuelta <= nivel ? 0.0 : min(vuelta - nivel, 1.0 - vuelta);
    return 1.0 - smoothstep(0.0, 0.008, fuera);
}

void draw( out vec3 _FragColor, in vec2 vUv ) {
    vec2 uv = vUv;
    float len = length(uv);
    float v0, v1, v2, v3, cl;
    float r0, d0, n0;
    float r, d;

    // Use uniform time * speed
    float t = time * speed;

    // ring
    n0 = snoise3( vec3(uv * noiseScale, t * 0.5) ) * 0.5 + 0.5;
    r0 = mix(mix(innerRadius, 1.0, 0.4), mix(innerRadius, 1.0, 0.6), n0);
    d0 = abs(len - r0); // distancia al anillo
    v0 = light1(1.0, 10.0, d0);
    v0 *= smoothstep(r0 * 1.05, r0, len);
    // cos(ángulo + 2t), sin calcular el ángulo
    cl = (uv.x * cos(t * 2.0) - uv.y * sin(t * 2.0)) / len * 0.5 + 0.5;

    // high light
    v1 = 0.0;
    if (u_charging < 1.0) {
        float a = t * -1.0;
        vec2 pos = vec2(cos(a), sin(a)) * r0;
        d = distance(uv, pos);
        v1 = light2(1.5, 5.0, d);
        v1 *= light1(1.0, 50.0 , d0);
        v1 *= 1.0 - u_charging; // al cargar, el único brillo es el del extremo
    }

    // Batería: sin cargador, el anillo entero y sin extremo
    float carga = 1.0;
    float punta = 0.0;
    if (u_charging > 0.0) {
        float nivel = mix(1.0, clamp(u_battery, 0.0, 1.0), u_charging);
        carga = mix(1.0, mix(VACIO, 1.0, lleno(uv, nivel)), u_charging);
        float giro = nivel * 6.2831853;
        float dp = distance(uv, vec2(sin(giro), cos(giro)) * r0);
        punta = light2(1.5, 220.0, dp) * light1(1.0, 14.0, d0);
        punta *= u_charging * (0.88 + 0.12 * sin(time * 2.5));
        punta *= 1.0 - smoothstep(0.985, 1.0, nivel); // con la batería llena no hay extremo
    }

    // back decay
    v2 = smoothstep(1.0, mix(innerRadius, 1.0, n0 * 0.5), len);

    // hole
    v3 = smoothstep(innerRadius, mix(innerRadius, 1.0, 0.5), len);

    // color
    vec3 c = mix(color1, color2, cl);
    vec3 col = mix(color3, c, v0);
    col = ((col + v1) * carga + punta * mix(c, vec3(1.0), clamp(punta, 0.0, 1.0))) * v2 * v3;
    col *= mix(1.0, TENUE, u_dark);
    col.rgb = clamp(col.rgb, 0.0, 1.0);

    _FragColor = col;
}

void mainImage( out vec4 fragColor, in vec2 fragCoord ) {
    vec2 uv = (fragCoord * 2.0 - resolution.xy) / resolution.y;
    // El anillo no cabe a lo ancho del móvil: al cargar se encoge para que se vea el nivel entero
    float cabe = min(scale, ANCHO_CARGANDO * resolution.x / resolution.y / 0.88);
    float tamano = mix(scale, cabe, u_charging);
    // Al desbloquear, el anillo se abre como un candado: se cierra un poco, crece de más y se asienta
    if (u_unlock_age < 1.5) {
        float e = u_unlock_age;
        tamano *= 1.0 - 0.42 * smoothstep(0.0, 0.18, e) * exp(-2.6 * max(e - 0.18, 0.0))
                      * cos(5.6 * max(e - 0.18, 0.0)) * (1.0 - smoothstep(0.9, 1.45, e));
    }
    uv /= tamano; // Apply scaling

    // El original separaba el color en tono y transparencia y los volvía a juntar sobre negro:
    // el resultado es el mismo color
    vec3 col;
    draw(col, uv);
    fragColor = vec4(col, 1.0);
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}

