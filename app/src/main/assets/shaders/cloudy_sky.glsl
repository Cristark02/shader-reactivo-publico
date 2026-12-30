// Cloudy Sky
// Autor: drift
// Origen: https://www.shadertoy.com/view/4tdSWr
// Licencia: Permiso del autor para cualquier uso
// Ver LICENCIAS.md.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed; // User controlled speed multiplier
uniform vec3 sky_color;   // el de abajo; el de arriba sale de él
uniform vec3 cloud_color;

// Estado del móvil
uniform float u_night;
uniform float u_sun_alt;
uniform float u_charging;
uniform float u_torch;
uniform float u_unlock_age;

// Original constants
const float cloudscale = 1.1;
const float base_speed = 0.03;
const float clouddark = 0.5;
const float cloudlight = 0.3;
const float cloudcover = 0.2;
const float cloudalpha = 8.0;
const float skytint = 0.5;
const vec3 skycolour1 = vec3(0.2, 0.4, 0.6);
const vec3 skycolour2 = vec3(0.4, 0.7, 1.0);

// Noche en la ciudad: las nubes, más claras que el cielo y más cálidas hacia abajo
const vec3 NOCHE_ARRIBA = vec3(0.008, 0.014, 0.040);
const vec3 NOCHE_ABAJO = vec3(0.035, 0.060, 0.135);
const vec3 NUBE_NOCHE_ARRIBA = vec3(0.29, 0.29, 0.32);
const vec3 NUBE_NOCHE_ABAJO = vec3(0.52, 0.43, 0.35);

// Los del .json. Se multiplica por lo que se apartan de ellos: sin cambiar nada, por 1
const vec3 CIELO_JSON = vec3(102.0, 179.0, 255.0)/255.0;
const vec3 CIELO_JSON_NOCHE = vec3(9.0, 15.0, 34.0)/255.0;
const vec3 NUBE_JSON = vec3(255.0, 255.0, 209.0)/255.0;
const vec3 NUBE_JSON_NOCHE = vec3(133.0, 110.0, 89.0)/255.0;

// Sol junto al horizonte
const vec3 OCASO_ARRIBA = vec3(0.20, 0.27, 0.50);
const vec3 OCASO_MEDIO = vec3(0.80, 0.45, 0.52);
const vec3 OCASO_ABAJO = vec3(1.00, 0.56, 0.26);
const vec3 NUBE_OCASO_ARRIBA = vec3(1.00, 0.62, 0.66);
const vec3 NUBE_OCASO_ABAJO = vec3(1.25, 0.80, 0.50);

const float CADA = 7.0;      // segundos por relámpago
const float MARGEN = 2.0;    // retraso al azar; entre dos pasan al menos CADA - MARGEN = 5 s

const mat2 m = mat2( 1.6,  1.2, -1.2,  1.6 );

vec2 hash( vec2 p ) {
p = vec2(dot(p,vec2(127.1,311.7)), dot(p,vec2(269.5,183.3)));
return -1.0 + 2.0*fract(sin(p)*43758.5453123);
}

float noise( in vec2 p ) {
    const float K1 = 0.366025404; // (sqrt(3)-1)/2;
    const float K2 = 0.211324865; // (3-sqrt(3))/6;
    vec2 i = floor(p + (p.x+p.y)*K1);
    vec2 a = p - i + (i.x+i.y)*K2;
    vec2 o = (a.x>a.y) ? vec2(1.0,0.0) : vec2(0.0,1.0);
    vec2 b = a - o + K2;
    vec2 c = a - 1.0 + 2.0*K2;
    vec3 h = max(0.5-vec3(dot(a,a), dot(b,b), dot(c,c) ), 0.0 );
    vec3 n = h*h*h*h*vec3( dot(a,hash(i+0.0)), dot(b,hash(i+o)), dot(c,hash(i+1.0)));
    return dot(n, vec3(70.0));
}

float fbm(vec2 n) {
float total = 0.0, amplitude = 0.1;
for (int i = 0; i < 7; i++) {
total += noise(n) * amplitude;
n = m * n;
amplitude *= 0.4;
}
return total;
}

float azar(float n) {
    return fract(sin(n*127.1)*43758.5453);
}

// Desbloqueo: de 0 a 1 en «sube» segundos y vuelta suave a 0 en «fin»
float golpe(float sube, float fin) {
    return smoothstep(0.0, sube, u_unlock_age) * (1.0 - smoothstep(sube, fin, u_unlock_age));
}

// Resplandor dentro de las nubes. pos: en anchos de pantalla.
float relampago(vec2 pos) {
    float turno = mod(floor(time/CADA), 1000.0);
    // Multiplicaciones y no «azar»: cambian de sitio cada vez y dan lo mismo en cualquier móvil
    float edad = mod(time, CADA) - MARGEN*fract(turno*0.618);
    // Sube en medio segundo y se apaga despacio: nada de destellos
    float fuerza = smoothstep(0.0, 0.5, edad) * exp(-2.0*max(edad - 0.5, 0.0));
    vec2 centro = vec2(fract(turno*0.755 + 0.2), fract(turno*0.57 + 0.4)*resolution.y/resolution.x);
    vec2 d = pos - centro;
    return fuerza * exp(-3.5*dot(d, d));
}

// Foco redondo que se pasea despacio por las nubes
float foco(vec2 pos) {
    vec2 centro = vec2(0.5 + 0.13*sin(time*0.23), 0.55*resolution.y/resolution.x + 0.12*sin(time*0.17));
    return 1.0 - smoothstep(0.22, 0.42, length(pos - centro));
}

// -----------------------------------------------

void mainImage( out vec4 fragColor, in vec2 fragCoord ) {
    vec2 p = fragCoord.xy / resolution.xy;
    vec2 uv = p*vec2(resolution.x/resolution.y,1.0);
    vec2 uvNubes = uv;

    // Al desbloquear, las nubes se apartan del centro y vuelven
    float hueco = 0.0;
    if (u_unlock_age < 1.5) {
        vec2 d = uv - vec2(0.5*resolution.x/resolution.y, 0.55);
        hueco = golpe(0.35, 1.45) * exp(-7.0*dot(d, d));
        uvNubes -= d*0.6*hueco;
    }

    // FIX: Keep time small using mod, but apply it separately from the scaled UVs
    // Use a smaller modulo to keep coordinates in a safe range for float precision (mediump safe ~1000, highp safe ~65536)
    // 1000 is safe. But if it pixelates, maybe the hash function is unstable at large inputs.
    // Let's try to mix the noise to avoid the cut? No, user accepted modulo but wants it smooth.
    // The "pixelated" look after 2 minutes suggests effective coordinates are exceeding float precision (~16 million for float32 integer part implies 0 precision for fractional).
    // But 2 minutes is small.
    // Maybe `speed` is huge?
    // Let's force a modulo.

    // We blend two time offsets to make the transition smooth
    float period = 360.0; // Repeat every 6 minutes at base speed
    float t = time * speed * base_speed;

    // We are not blending here to keep it simple and performant,
    // just using a modulo that matches a multiple of 2PI might help if using Sin, but Hash is random.
    // The user says "smooth transition or vary rare".
    // Let's use a very large modulo, but smaller than "pixelation" threshold.
    // 2 minutes causes issues? 2 mins * speed 1.0 * base_speed 0.03 = 3.6.
    // This implies the original shader had something else or speed is huge.
    // Or maybe on their device highp is failing.

    // Let's use 100.0 simply.
    float timeVal = mod(t, 200.0);

    float q = fbm(uvNubes * cloudscale * 0.5);

    //ridged noise shape
    float r = 0.0;
    vec2 uv2 = uvNubes * cloudscale;
    uv2 -= q; // Offset by FBM, but NOT by time yet

    float weight = 0.8;
    for (int i=0; i<8; i++){
        // FIX: Add timeVal here directly to the noise lookup.
        // This ensures the value being hashed stays relatively small (~1000 + small UV)
        // instead of getting multiplied by matrix 'm' repeatedly.
        r += abs(weight*noise( uv2 + timeVal ));
        uv2 = m*uv2;
        weight *= 0.7;
    }

    //noise shape
    float f = 0.0;
    uv2 = uvNubes;
    uv2 *= cloudscale;
    uv2 -= q; // Removed timeVal from here

    weight = 0.7;
    for (int i=0; i<8; i++){
        // FIX: Add timeVal here
        f += weight*noise( uv2 + timeVal );
        uv2 = m*uv2;
        weight *= 0.6;
    }

    f *= r + f;

    //noise colour
    float c = 0.0;
    float time2 = mod(time * speed * base_speed * 2.0, 1000.0);
    uv2 = uvNubes;
    uv2 *= cloudscale*2.0;
    uv2 -= q; // Removed time2 from here

    weight = 0.4;
    for (int i=0; i<7; i++){
        // FIX: Add time2 here
        c += weight*noise( uv2 + time2 );
        uv2 = m*uv2;
        weight *= 0.6;
    }

    //noise ridge colour
    float c1 = 0.0;
    float time3 = mod(time * speed * base_speed * 3.0, 1000.0);
    uv2 = uvNubes;
    uv2 *= cloudscale*3.0;
    uv2 -= q; // Removed time3 from here

    weight = 0.4;
    for (int i=0; i<7; i++){
        // FIX: Add time3 here
        c1 += abs(weight*noise( uv2 + time3 ));
        uv2 = m*uv2;
        weight *= 0.6;
    }

    c += c1;

    // Con el sol 6 grados bajo el horizonte ya manda la noche
    float noche = u_night*(2.0 - u_night);
    float ocaso = smoothstep(-12.0, -4.0, u_sun_alt) * (1.0 - smoothstep(4.0, 11.0, u_sun_alt));

    vec3 skycolour = mix(skycolour2, skycolour1, p.y);
    vec3 cieloOcaso = mix(mix(OCASO_ABAJO, OCASO_MEDIO, smoothstep(0.0, 0.45, p.y)),
                          OCASO_ARRIBA, smoothstep(0.3, 1.0, p.y));
    skycolour = mix(skycolour, cieloOcaso, ocaso);
    skycolour = mix(skycolour, mix(NOCHE_ABAJO, NOCHE_ARRIBA, p.y), noche);

    // Colores propios. Al amanecer y al atardecer mandan los del ocaso
    float propio = 1.0 - ocaso*(1.0 - noche);
    skycolour *= mix(vec3(1.0), sky_color/mix(CIELO_JSON, CIELO_JSON_NOCHE, u_night), propio);

    vec3 tinteNube = mix(vec3(1.1, 1.1, 0.9), mix(NUBE_OCASO_ABAJO, NUBE_OCASO_ARRIBA, p.y), ocaso);
    tinteNube = mix(tinteNube, mix(NUBE_NOCHE_ABAJO, NUBE_NOCHE_ARRIBA, p.y), noche);
    tinteNube *= mix(vec3(1.0), cloud_color/mix(NUBE_JSON, NUBE_JSON_NOCHE, u_night), propio);
    // De día, nubes de tormenta: sobre las blancas no se vería el relámpago
    tinteNube *= 1.0 - 0.35*u_charging*(1.0 - noche);
    vec3 cloudcolour = tinteNube * clamp((clouddark + cloudlight*c), 0.0, 1.0);

    vec2 pos = fragCoord.xy / resolution.x;
    float grosor = clamp(0.45 + 0.6*c, 0.0, 1.0);
    float luzFoco = u_torch * foco(pos);
    // Dentro del foco el relámpago se nota menos, para que juntos no quemen la nube
    cloudcolour += u_charging * relampago(pos) * (1.0 - 0.65*luzFoco) * grosor * vec3(0.62, 0.66, 0.95);
    cloudcolour += luzFoco * grosor * mix(0.6, 1.0, noche) * vec3(0.85, 0.78, 0.62);

    f = cloudcover + cloudalpha*f*r - 0.45*hueco;

    vec3 result = mix(skycolour, clamp(skytint * skycolour + cloudcolour, 0.0, 1.0), clamp(f + c, 0.0, 1.0));

    // El aire también se ilumina un poco: el foco se ve aunque pille cielo despejado
    result += luzFoco * vec3(0.060, 0.058, 0.055);
    // Grano invisible para que el degradado oscuro no salga a escalones
    result += noche * (azar(dot(fragCoord.xy, vec2(0.0129, 0.0782))) - 0.5) / 255.0;

    fragColor = vec4( result, 1.0 );
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}
