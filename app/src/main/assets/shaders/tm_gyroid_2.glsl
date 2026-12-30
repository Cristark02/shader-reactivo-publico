// TM Gyroid 2
// Autor: tubeman
// Origen: «tm gyroid 2» en Shadertoy (falta el enlace)
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform vec2 offset;
uniform float speed;
uniform vec3 wall1_color;
uniform vec3 wall2_color;

// Estado del móvil
uniform float u_dark;
uniform float u_charging;
uniform float u_torch;

#define PENUMBRA 0.12                       // luz que queda en oscuro: se ve a un 38 % (se aplica antes del pow final)
#define PULSO_CADA 2.5                      // segundos entre pulsos
#define PULSO_SEPARACION 9.0                // distancia entre un pulso y el siguiente
#define COLOR_PULSO vec3(0.35, 0.85, 1.0)
#define COLOR_LINTERNA vec3(1.0, 0.88, 0.68)

// Los del .json: los del original, tal y como se ven tras el pow final
#define PARED1_JSON vec3(123., 90., 243.)/255.
#define PARED2_JSON vec3(202., 148., 90.)/255.

#define FAR 30.
#define PI 3.1415

int m = 0;
vec3 camara;    // dónde está la cámara
vec3 ejeFoco;   // hacia dónde apunta la linterna

mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, -s, s, c); }
mat3 lookAt(vec3 dir) {
    vec3 up=vec3(0.,1.,0.);
    vec3 rt=normalize(cross(dir,up));
    return mat3(rt, cross(rt,dir), dir);
}

float gyroid(vec3 p) { return dot(cos(p), sin(p.zxy)) + 1.; }

float map(vec3 p) {
    float r = 1e5, d;

    d = gyroid(p);
    if (d<r) { r=d; m=1; }

    d = gyroid(p - vec3(0,0,PI));
    if (d<r) { r=d; m=2; }

    return r;
}

float raymarch(vec3 ro, vec3 rd) {
    float t = 0.;
    for (int i=0; i<150; i++) {
        float d = map(ro + rd*t);
        if (abs(d) < .001) break;
        t += d;
        if (t > FAR) break;
    }
    return t;
}

float getAO(vec3 p, vec3 sn){
    float occ = 0.;
    for (float i=0.; i<4.; i++) {
        float t = i*.08;
        float d = map(p + sn*t);
        occ += t-d;
    }
    return clamp(1.-occ, 0., 1.);
}

vec3 getNormal(vec3 p){
    vec2 e = vec2(0.5773,-0.5773)*0.001;
    return normalize(e.xyy*map(p+e.xyy) + e.yyx*map(p+e.yyx) + e.yxy*map(p+e.yxy) + e.xxx*map(p+e.xxx));
}

// Anillo de luz que nace en la cámara y se aleja por el túnel (se avanza hacia -z)
float pulso(vec3 p) {
    float hondo = camara.z - p.z;
    float fase = fract(hondo / PULSO_SEPARACION - fract(time / PULSO_CADA));
    // Frente marcado y estela por detrás. Junto a la cámara nace flojo: ahí llenaría la pantalla de golpe
    return smoothstep(0.62, 0.88, fase) * (1. - smoothstep(0.88, 1., fase)) * mix(.3, 1., smoothstep(.5, 3.5, hondo));
}

// Linterna en la mano: cono desde la cámara que cae con la distancia
float linterna(vec3 p, vec3 sn) {
    vec3 v = p - camara;
    float d2 = dot(v, v);
    vec3 dir = v / sqrt(d2 + 1e-4);
    float cono = smoothstep(.86, .975, dot(dir, ejeFoco));
    return cono * (.25 + .75*max(0., -dot(sn, dir))) / (1. + .07*d2);
}

vec3 trace(vec3 ro, vec3 rd) {
    vec3 C = vec3(0);
    vec3 throughput = vec3(1);
    vec3 pared1 = vec3(.2, .1, .9) * pow(wall1_color/(PARED1_JSON), vec3(2.2));
    vec3 pared2 = vec3(.6, .3, .1) * pow(wall2_color/(PARED2_JSON), vec3(2.2));

    for (int bounce = 0; bounce < 2; bounce++) {
        float d = raymarch(ro, rd);
        if (d > FAR) { break; }

        // fog
        float fog = 1. - exp(-.008*d*d);
        C += throughput * fog * vec3(0); throughput *= 1. - fog;

        vec3 p = ro + rd*d;
        vec3 sn = normalize(getNormal(p) + pow(abs(cos(p*64.)), vec3(16))*.1);

        // lighting
        vec3 lp = vec3(10.,-10.,-10.+ro.z) ;
        vec3 ld = normalize(lp - p);
        float diff = max(0., .5+2.*dot(sn, ld));
        float diff2 = pow(length(sin(sn*2.)*.5+.5), 2.);
        float diff3 = max(0., .5+.5*dot(sn, vec2(1,0).yyx));

        float spec = max(0., dot(reflect(-ld, sn), -rd));
        float fres = 1. - max(0.,dot(-rd, sn));
        vec3 col = vec3(0), alb = vec3(0);

        col += vec3(.4, .6, .9) * diff;
        col += vec3(.5, .1, .1) * diff2;
        col += vec3(.9, .1, .4) * diff3;
        col += vec3(.3,.25,.25) * pow(spec,4.)*8.;

        float freck = dot(cos(p*23.),vec3(1));
        if (m==1) { alb = pared1;  alb *= max(.6, step(2.5, freck)); }
        if (m==2) { alb = pared2;  alb *= max(.8, step(-2.5, freck)); }
        // Modo oscuro: penumbra. Con la linterna, lo demás baja un poco para que destaque
        col *= mix(1., PENUMBRA, u_dark) * (1. - .35*u_torch);
        col += COLOR_PULSO * (u_charging * mix(3., 1.8, u_dark) * (1. - .4*u_torch) * pulso(p));
        col += COLOR_LINTERNA * (u_torch * mix(5.5, 4.2, u_dark) * linterna(p, sn));
        col *= alb;

        col *= getAO(p, sn);
        C += throughput * col;

        // reflection
        rd = reflect(rd, sn);
        ro = p + sn*.01;
        throughput *=  .9 * pow(fres, 1.);

    }
    return C;
}

void mainImage( out vec4 fragColor, in vec2 fragCoord ) {
    vec2 uv = (fragCoord.xy - resolution.xy*.5) / resolution.y;

    // Use speed uniform
    float t = time * speed;

    // Standard camera path
    vec3 ro = vec3(PI/2., 0.0, -t * 0.5);
    vec3 rd = normalize(vec3(uv, -0.5));

    // Default camera rotation logic
    rd.xy = rot(sin(t * 0.2)) * rd.xy;
    vec3 ta = vec3(cos(t * 0.4), sin(t * 0.4), 4.0);
    rd = lookAt(normalize(ta)) * rd;

    // La linterna apunta al frente, con un leve vaivén de la mano
    camara = ro;
    vec2 mano = .03 * vec2(sin(time*.7), cos(time*.53));
    ejeFoco = lookAt(normalize(ta)) * normalize(vec3(mano, -0.5));

    vec3 col = trace(ro, rd);

    col *= smoothstep(0.,1., 1.2-length(uv*.9));
    col = pow(col, vec3(0.4545));
    fragColor = vec4(col, 1.0);
}

// --- Standard Entry Point ---
void main() {
    // 1. Prepare the output variable
    vec4 color = vec4(0.0);

    // 2. Call the Shadertoy logic using standard GL inputs
    // gl_FragCoord contains the pixel coordinates (x, y)
    mainImage(color, gl_FragCoord.xy);

    // 3. Assign to the standard output
    gl_FragColor = color;
}