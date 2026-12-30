// Star Nest
// Autor: Pablo Roman Andrioli (Kali)
// Origen: https://www.shadertoy.com/view/XlfGRj
// Licencia: MIT
// Aviso completo: LICENCIAS.md.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;

// Estado del móvil. De día es el shader original; el cargador solo acelera el viaje, y va en el .json.
// Al desbloquear, la cámara coge carrerilla y salta hacia delante
uniform float u_night;
uniform float u_unlock_age;

#define ALCANCE_NOCHE 0.775 // como distfading, de noche: más alto, más estrellas lejanas
#define NIEBLA_NOCHE 0.420  // luz de fondo que se quita de noche
#define LUZ_NOCHE 1.60      // brillo de lo que queda

#define iterations 17
#define formuparam 0.53

#define volsteps 20
#define stepsize 0.1

#define zoom   0.800
#define tile   0.850

#define brightness 0.0015
#define darkmatter 0.300
#define distfading 0.730
#define saturation 0.850

// Azar sin sin(): igual en todos los móviles (Dave Hoskins)
vec3 azar(vec2 p) {
    vec3 q=fract(p.xyx*vec3(.1031,.1030,.0973));
    q+=dot(q,q.yxz+33.33);
    return fract((q.xxy+q.yzz)*q.zyx);
}

// Estrellas pequeñas a una profundidad fija: una por casilla, con su sitio, brillo y tono.
// Se desplazan lo mismo que lo que hay a esa profundidad en el viaje original
vec3 estrellas(vec2 uv, float t, float atras, float profundidad, float casillas) {
    vec2 q=(uv*(1.-atras/(profundidad*.5))+vec2(2.,1.)*t/(profundidad*.5*zoom))*casillas;
    vec2 casilla=mod(floor(q),97.);
    vec3 a=azar(casilla);
    vec3 b=azar(casilla+131.);
    float radio=max(1.3,resolution.x*.0023*(.6+.7*b.x))*casillas/resolution.x;
    vec2 d=(fract(q)-(.15+.7*a.xy))/radio;
    float brillo=.18+.82*a.z*a.z*a.z;
    return mix(vec3(1.,.8,.62),vec3(.66,.8,1.),b.y)*brillo*exp(-dot(d,d));
}

void mainImage( out vec4 fragColor, in vec2 fragCoord ) {
    //get coords and direction
    vec2 uv=fragCoord.xy/resolution.xy-.5;
    uv.y*=resolution.y/resolution.x;
    vec3 dir=vec3(uv*zoom,1.);

    // Use the uniform speed to scale time
    // Original speed was 0.010. We'll make the uniform speed default to 1.0 which effectively means 0.010 inside.
    // Or we can let speed uniform replace the constant 0.010 directly.
    // Let's rely on the speed uniform to be the multiplier.
    // The original code: float time=iTime*speed+.25; where speed was #define speed 0.010
    // So effectively iTime * 0.010.
    // If we pass 'speed' as 0.010 from the app, it works.
    // Or we can say app speed 1.0 corresponds to 0.010.
    // Let's scale it in the shader for better slider UX.
    // Slider 1.0 -> 0.01. Slider 2.0 -> 0.02.

    float t = time * speed * 0.01 + 0.25;

    //mouse rotation - removed for wallpaper, using fixed values matching iMouse=0
    float a1=.5;
    float a2=.8;

    mat2 rot1=mat2(cos(a1),sin(a1),-sin(a1),cos(a1));
    mat2 rot2=mat2(cos(a2),sin(a2),-sin(a2),cos(a2));

    dir.xz*=rot1;
    dir.xy*=rot2;
    vec3 from=vec3(1.,.5,0.5);
    from+=vec3(t*2.,t,-2.);
    from.xz*=rot1;
    from.xy*=rot2;
    float atras=0.;
    if (u_unlock_age<1.5) {
        atras=-.35*smoothstep(0.,.2,u_unlock_age)*(1.-smoothstep(.2,1.45,u_unlock_age));
        vec3 eje=vec3(0.,0.,1.);
        eje.xz*=rot1;
        eje.xy*=rot2;
        from+=atras*eje;
    }

    //volumetric rendering
    float s=0.1,fade=1.;
    float alcance=mix(distfading,ALCANCE_NOCHE,u_night);
    vec3 v=vec3(0.);
    for (int r=0; r<volsteps; r++) {
        vec3 p=from+s*dir*.5;
        p = abs(vec3(tile)-mod(p,vec3(tile*2.))); // tiling fold
        float pa,a=pa=0.;
        for (int i=0; i<iterations; i++) {
            p=abs(p)/dot(p,p)-formuparam; // the magic formula
            a+=abs(length(p)-pa); // absolute sum of average change
            pa=length(p);
        }
        float dm=max(0.,darkmatter-a*a*.001); //dark matter
        a*=a*a; // add contrast
        if (r>6) fade*=1.-dm; // dark matter, don't render near
        //v+=vec3(dm,dm*.5,0.);
        v+=fade;
        v+=vec3(s,s*s,s*s*s*s)*a*brightness*fade; // coloring based on distance
        fade*=alcance; // distance fading
        s+=stepsize;
    }
    v=mix(vec3(length(v)),v,saturation); //color adjust
    v*=.01;
    // Noche: se resta la niebla sin cambiar el tono, y las estrellas destacan sobre negro.
    // Lo muy brillante se frena para no quemar una mancha: solo el centro llega a blanco
    float luz=max(max(v.r,v.g),max(v.b,1e-4));
    float limpia=luz*luz/(luz+NIEBLA_NOCHE)*LUZ_NOCHE;
    vec3 noche=mix(v/luz,vec3(1.),smoothstep(1.,5.,limpia))*(1.-exp(-limpia));
    noche+=(1.-noche)*(estrellas(uv,t,atras,1.2,11.)+estrellas(uv,t,atras,1.6,17.)+estrellas(uv,t,atras,2.,25.));
    v=mix(v,noche,u_night);
    fragColor = vec4(v,1.);
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}

