// Ether
// Autor: nimitz (@stormoid)
// Origen: https://www.shadertoy.com/view/MsjSW3
// Licencia: CC BY-NC-SA 3.0
// https://creativecommons.org/licenses/by-nc-sa/3.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec3 base_color;  // las sombras
uniform vec3 shine_color; // las crestas

// Estado del móvil
uniform float u_dark;
uniform float u_charging;

#define LUZ_OSCURO 0.75 // luz máxima en modo oscuro
#define LUZ_NUCLEO 1.0  // fuerza del núcleo al cargar

// Los del .json, en claro y en oscuro. Se multiplica por lo que se apartan de ellos: sin cambiar nada, por 1
#define BASE_JSON mix(vec3(26., 77., 102.), vec3(8., 43., 217.), u_dark)/255.
#define BRILLO_JSON mix(vec3(255., 128., 153.), vec3(89., 158., 255.), u_dark)/255.

// Ether by nimitz 2014 (twitter: @stormoid)
// https://www.shadertoy.com/view/MsjSW3
// License Creative Commons Attribution-NonCommercial-ShareAlike 3.0 Unported License

// Define t using uniform time and speed
#define t (time * speed)

mat2 m(float a){float c=cos(a), s=sin(a);return mat2(c,-s,s,c);}

float map(vec3 p){
    p.xz*= m(t*0.4);
    p.xy*= m(t*0.3);
    vec3 q = p*2.+t;
    return length(p+vec3(sin(t*0.7)))*log(length(p)+1.) + sin(q.x+sin(q.z+sin(q.y)))*0.5 - 1.;
}

// Luz del núcleo: lo cerca que pasa la mirada del centro de la forma, que se mueve con ella
float nucleo(vec3 dir){
    vec3 c = vec3(-sin(t*0.7))*.5;
    c.xy = m(t*0.3)*c.xy; // deshace los giros de map
    c.xz = m(t*0.4)*c.xz;
    c.z -= 5.;
    vec3 lejos = c - dir*dot(c, dir);
    float d2 = dot(lejos, lejos);
    return .75*exp(-d2*7.) + .5*exp(-d2*1.3);
}

// En claro la luz se multiplica por sí misma en cada paso y se desboca: un color propio puede bajar
// el brillo del original, pero no subirlo
vec3 sinPasarse(vec3 original, vec3 k){
    const vec3 BRILLO = vec3(.299,.587,.114);
    return k*min(1., dot(original, BRILLO)/max(dot(original*k, BRILLO), 1e-4));
}

void mainImage( out vec4 fragColor, in vec2 fragCoord ){
    // Original: vec2 p = fragCoord.xy/iResolution.y - vec2(.9,.5);
    // Adjusted for better centering on various aspect ratios (especially portrait)
    vec2 p = (fragCoord.xy - 0.5 * resolution.xy) / resolution.y;

    vec3 cl = vec3(0.);
    float d = 2.5;
    vec3 propioBase = base_color/(BASE_JSON);
    vec3 propioBrillo = shine_color/(BRILLO_JSON);
    // En oscuro se aplican al final, no aquí
    vec3 kBase = sinPasarse(vec3(.1,.3,.4), mix(propioBase, vec3(1.), u_dark));
    vec3 kBrillo = sinPasarse(vec3(5.,2.5,3.), mix(propioBrillo, vec3(1.), u_dark));

    for(int i=0; i<=5; i++)	{
		vec3 p3 = vec3(0,0,5.) + normalize(vec3(p, -1.))*d;
        float rz = map(p3);
		float f =  clamp((rz - map(p3+.1))*0.5, -.1, 1. );
        vec3 l = vec3(0.1,0.3,.4)*kBase + vec3(5., 2.5, 3.)*kBrillo*f;
        cl = cl*l + smoothstep(2.5, .0, rz)*.7*l;
		d += min(rz, 1.);
	}
    cl = max(cl, 0.);

    // Oscuro: todo pasa a una gama de azules, con los huecos casi negros
    float luz = 1. - exp(-.9*max(max(cl.r, cl.g), cl.b));
    vec3 azul = mix(vec3(.03,.17,.85)*propioBase, vec3(.35,.62,1.)*propioBrillo, luz*luz)*luz*LUZ_OSCURO;
    cl = mix(min(cl, 1.), azul, u_dark);

    // Cargador: el núcleo se enciende y tiñe la forma que lo rodea
    float n = nucleo(normalize(vec3(p, -1.)))*LUZ_NUCLEO*u_charging;
    vec3 tono = mix(vec3(.62,.5,1.), vec3(.08,.42,1.3), u_dark);
    vec3 brasa = n*(tono + mix(.35, .2, u_dark)*n*n)*mix(1., .75, u_dark);
    cl += (1. - cl)*(1. - exp(-brasa*(.25 + 2.2*luz)));

    fragColor = vec4(cl, 1.);
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}

