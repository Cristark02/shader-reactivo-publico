// Balatro Swirl
// Autor: LocalThunk, del juego Balatro; versión de xxidbr9
// Origen: https://www.shadertoy.com/view/XXtBRr
// Licencia: licencia sin confirmar
// No consta permiso para redistribuirlo ni reutilizarlo. Ver LICENCIAS.md.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;

// User configurable uniforms
uniform float speed_val;       // Maps to SPIN_SPEED
uniform float rotation_speed;  // Maps to SPIN_ROTATION
uniform float pixel_filter;    // Maps to PIXEL_FILTER
uniform float spin_amount;     // Maps to SPIN_AMOUNT
uniform float contrast;        // Maps to CONTRAST
uniform vec3 primary_color;    // Maps to COLOUR_1
uniform vec3 secondary_color;  // Maps to COLOUR_2

// Estado del móvil
uniform float u_dark;
uniform float u_torch;
uniform float u_torch_age;
uniform float u_unlock_age;

// Constants
#define OFFSET vec2(0.0)
#define COLOUR_3 vec4(0.086, 0.137, 0.145, 1.0) // Keeping dark background constant for now, or could be exposed
#define LIGTHING 0.4
#define COLOUR_3_OSCURO vec3(0.022, 0.030, 0.042) // casi negro, para que el azul noche destaque
#define LIGTHING_OSCURO 0.17
#define BRILLO_CADA 4.0     // segundos entre dos pasadas
#define BRILLO_ESPERA 0.3   // la galería se para a los 0,3 s: que no se quede con la banda a medias
#define BRILLO_DURA 1.8     // lo que tarda en cruzar
#define BRILLO_ANCHO 0.035  // sobre la diagonal de la pantalla
#define SPIN_EASE 1.0
#define PI 3.14159265359
// We will enable rotation by default in logic if rotation_speed is non-zero, or just follow the math

// Desbloqueo: de 0 a 1 en «sube» segundos y vuelta suave a 0 en «fin»
float golpe(float sube, float fin) {
    return smoothstep(0.0, sube, u_unlock_age) * (1.0 - smoothstep(sube, fin, u_unlock_age));
}

// Brillo de carta holográfica: una banda diagonal con arcoíris suave que cruza la pantalla.
// pos: posición desde el centro, en diagonales de pantalla. dibujo: 0-2, ondula los colores.
vec3 brillo(vec2 pos, vec2 medio, float dibujo) {
    vec2 dir = vec2(0.8, 0.6);
    float recorrido = dot(medio, dir) + 3.0 * BRILLO_ANCHO; // empieza y acaba fuera de la pantalla
    float paso = clamp((mod(u_torch_age, BRILLO_CADA) - BRILLO_ESPERA) / BRILLO_DURA, 0.0, 1.0);
    float d = (dot(pos, dir) - mix(-recorrido, recorrido, paso)) / BRILLO_ANCHO;
    vec3 arcoiris = 0.5 + 0.5*cos(2.0*PI*(0.42*d + 0.25*dibujo + vec3(0.0, 0.33, 0.67)));
    return exp(-d*d*d*d) * mix(vec3(0.6), arcoiris, 0.7);
}

vec4 effect(vec2 screenSize, vec2 screen_coords) {
    float pixel_size = length(screenSize.xy) / pixel_filter;
    vec2 uv = (floor(screen_coords.xy*(1.0/pixel_size))*pixel_size - 0.5*screenSize.xy)/length(screenSize.xy) - OFFSET;
    vec2 pos = uv;
    float uv_len = length(uv);

    // Rotation logic
    // variable 'speed' here determines the initial angle offset
    // The original code had IS_ROTATE check. We can just use time * rotation_speed
    float speed = (rotation_speed * SPIN_EASE * 0.2);
    // If we want it to rotate over time:
    speed = time * speed;

    speed += 302.2;
    float giro = speed - SPIN_EASE*20.0*(1.0*spin_amount*uv_len + (1.0 - 1.0*spin_amount));
    // Al desbloquear, el remolino se enrosca en el centro y se abre, como una mano de cartas
    float abre = 0.0;
    if (u_unlock_age < 1.5) {
        abre = golpe(0.2, 1.45) * exp(-14.0*uv_len*uv_len);
        giro -= 3.5*abre;
    }
    vec2 mid = (screenSize.xy/length(screenSize.xy))/2.0;
    // Girar el punto da lo mismo que sacar su ángulo, sumarle el giro y volver a colocarlo
    uv = uv.x*vec2(cos(giro), sin(giro)) + uv.y*vec2(-sin(giro), cos(giro));

    uv *= 30.0*(1.0 - 0.55*abre);

    // Animation speed
    speed = time * speed_val;
    vec2 uv2 = vec2(uv.x+uv.y);

    for(int i=0; i < 5; i++) {
        uv2 += sin(max(uv.x, uv.y)) + uv;
        uv  += 0.5*vec2(cos(5.1123314 + 0.353*uv2.y + speed*0.131121),sin(uv2.x - 0.113*speed));
        uv  -= 1.0*cos(uv.x + uv.y) - 1.0*sin(uv.x*0.711 - uv.y);
    }

    float contrast_mod = (0.25*contrast + 0.5*spin_amount + 1.2);
    float paint_res = min(2.0, max(0.0,length(uv)*(0.035)*contrast_mod));
    float c1p = max(0.0,1.0 - contrast_mod*abs(1.0-paint_res));
    float c2p = max(0.0,1.0 - contrast_mod*abs(paint_res));
    float c3p = 1.0 - min(1.0, c1p + c2p);
    float fuerza = mix(LIGTHING, LIGTHING_OSCURO, u_dark);
    float light = 0.5*fuerza*max(c1p*5.0 - 4.0, 0.0) + fuerza*max(c2p*5.0 - 4.0, 0.0);

    vec4 col1 = vec4(primary_color, 1.0);
    vec4 col2 = vec4(secondary_color, 1.0);
    vec3 col3 = mix(COLOUR_3.rgb, COLOUR_3_OSCURO, u_dark);

    vec4 color = (0.3/contrast)*col1 + (1.0 - 0.3/contrast)*(col1*c1p + col2*c2p + vec4(c3p*col3, c3p*col1.a)) + light;
    if (u_torch > 0.0) color.rgb += 0.45*u_torch*brillo(pos, mid, paint_res);
    return color;
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    fragColor = effect(resolution.xy, fragCoord.xy);
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}


