// Bubbles
// Autor: Inigo Quilez
// Origen: https://www.shadertoy.com/view/4dl3zn
// Licencia: CC BY-NC-SA 3.0
// https://creativecommons.org/licenses/by-nc-sa/3.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;
uniform vec3 color1;
uniform vec3 color2;
uniform vec3 color3; // New 3rd color
uniform float count; // Used to control loop max

// Estado del móvil
uniform float u_dark;
uniform float u_charging;
uniform float u_torch;

#define BURBUJAS_EXTRA 16.0       // las que se suman al cargar (tope: 40 en total)
#define TAMANO_EXTRA 0.5         // más pequeñas, para que no tapen todo el fondo
#define LUZ vec2(0.0, 1.5)        // dónde está la luz de la linterna: arriba, fuera de la pantalla
#define COLOR_LUZ vec3(1.0, 0.97, 0.9)

// Pinta una burbuja sobre lo que ya hay.
// pha: por dónde va en su subida. siz: tamaño. pox: posición horizontal. mixVal: mezcla de colores.
vec3 burbuja(vec3 color, vec2 uv, float tamano, float pha, float siz, float pox, float mixVal)
{
    // bubble size, position and color
    float rad = 0.1 + 0.5*siz;
    vec2  pos = vec2( pox * resolution.x / resolution.y, -1.0-rad + (2.0+2.0*rad)*mod(pha+0.1*(time*speed)*(0.2+0.8*siz),1.0));
    rad *= tamano;
    vec2  d = (uv - pos)/rad; // de -1 a 1 dentro de la burbuja
    float f = dot(d, d);
    if (f >= 1.0) return color;
    float dis = sqrt(f);
    f = sqrt(1.0 - f);

    // User customized colors with 3-way mix
    vec3 col = mixVal < 0.5 ? mix(color1, color2, mixVal * 2.0) : mix(color2, color3, (mixVal - 0.5) * 2.0);

    // Soft blending: mix prevents it from getting too dark (subtractive) or blown out (additive)
    float dentro = 1.0-smoothstep( 0.95, 1.0, dis );
    color = mix(color, col, dentro * f * mix(0.8, 0.5, u_dark)); // 0.8 transparency

    // En oscuro, borde luminoso: más fuerte cuanto más cerca del filo
    float borde = 1.0 - f;
    borde *= borde*borde;
    color += u_dark * dentro * borde * 0.75 * (col + 0.12);

    // Linterna: brillo en el lado que mira a la luz y algo de sombra en el contrario
    float lado = dot(d, normalize(LUZ - pos)); // de -1 (sombra) a 1 (luz)
    float brillo = smoothstep(0.55, 0.95, lado) * dentro;
    color *= 1.0 - u_torch * 0.35 * dentro * smoothstep(0.0, 1.0, -lado);
    color = mix(color, col, u_torch * (1.0-u_dark) * 0.45 * borde * dentro); // que el filo no se pierda en el blanco
    return mix(color, COLOR_LUZ, u_torch * brillo * mix(0.8, 0.5, u_dark));
}

// La burbuja i se ve si i <= total; la última crece desde cero. Las de i > count son las del cargador
#define BURBUJA(i, pha, siz, pox, mezcla) if (total + 1.0 > i) color = burbuja(color, uv, smoothstep(0.0, 1.0, total + 1.0 - i)*(i > count ? TAMANO_EXTRA : 1.0), pha, siz, pox, mezcla);

void mainImage( out vec4 fragColor, in vec2 fragCoord )
{
    // Fix aspect ratio
	vec2 uv = (2.0*fragCoord-resolution.xy) / resolution.y;

    // Background (using white/grey gradient)
	vec3 color = mix(vec3(0.8 + 0.2*uv.y), vec3(0.022, 0.024, 0.038) + 0.014*uv.y, u_dark);

    // Cuántas hay. Con el cargador, las nuevas crecen de una en una desde cero
    float total = floor(count) + BURBUJAS_EXTRA*u_charging;

    // Las 40 burbujas del bucle original, con sus números «al azar» ya calculados:
    //   pha = sin(i*546.13+1.0)*0.5+0.5    siz = pow(sin(i*651.74+5.0)*0.5+0.5, 4.0)
    //   pox = sin(i*321.55+4.1)            mezcla = 0.5+0.5*sin(i*1.2+1.9)
    // Los tres primeros, con los ángulos redondeados a media precisión, como hacía el compilador del
    // móvil con el original. Dentro del bucle dependían de él: al añadir efectos cambiaban de sitio.
    BURBUJA(0.0, 0.92074, 0.00000, -0.81917, 0.97315)
    BURBUJA(1.0, 0.67748, 0.08911, -0.94102, 0.52079)
    BURBUJA(2.0, 0.36459, 0.79758, -0.16730, 0.04192)
    BURBUJA(3.0, 0.10483, 0.00000, 0.77673, 0.14723)
    BURBUJA(4.0, 0.22053, 0.00000, 0.93006, 0.70242)
    BURBUJA(5.0, 0.03664, 0.09643, -0.35505, 0.99947)
    BURBUJA(6.0, 0.81484, 0.00086, -0.79592, 0.65955)
    BURBUJA(7.0, 0.18493, 0.48605, -0.99570, 0.11616)
    BURBUJA(8.0, 0.96348, 0.68124, -0.10578, 0.06227)
    BURBUJA(9.0, 0.00359, 0.00474, 0.99290, 0.56662)
    BURBUJA(10.0, 0.45604, 0.00000, 0.13208, 0.98600)
    BURBUJA(11.0, 0.97826, 0.15418, 0.54377, 0.78560)
    BURBUJA(12.0, 0.01083, 0.00269, -0.83196, 0.22097)
    BURBUJA(13.0, 0.87820, 0.00026, -0.56581, 0.01219)
    BURBUJA(14.0, 0.25806, 0.00000, -0.86435, 0.42550)
    BURBUJA(15.0, 0.02191, 0.78438, 0.58745, 0.93382)
    BURBUJA(16.0, 0.84777, 0.88936, 0.87737, 0.88890)
    BURBUJA(17.0, 0.36919, 0.23125, 0.99832, 0.34802)
    BURBUJA(18.0, 0.38126, 0.00005, -0.88978, 0.00096)
    BURBUJA(19.0, 0.81460, 0.03148, -0.99950, 0.29032)
    BURBUJA(20.0, 0.41242, 0.50078, 0.90155, 0.84708)
    BURBUJA(21.0, 0.33873, 0.04463, 0.99999, 0.96122)
    BURBUJA(22.0, 0.77897, 0.00423, 0.90583, 0.48717)
    BURBUJA(23.0, 0.45634, 0.18657, -0.99977, 0.02948)
    BURBUJA(24.0, 0.29747, 0.83788, -0.89429, 0.17184)
    BURBUJA(25.0, 0.89826, 0.00304, -0.61659, 0.73269)
    BURBUJA(26.0, 0.00523, 0.00000, -0.93306, 0.99680)
    BURBUJA(27.0, 0.25780, 0.00441, -0.99723, 0.62734)
    BURBUJA(28.0, 0.92346, 0.04346, -0.86934, 0.09549)
    BURBUJA(29.0, 0.00079, 0.43973, -0.57402, 0.07950)
    BURBUJA(30.0, 0.22003, 0.00000, -0.95080, 0.59977)
    BURBUJA(31.0, 0.94533, 0.00005, -0.99189, 0.99280)
    BURBUJA(32.0, 0.00026, 0.22750, -0.84194, 0.75737)
    BURBUJA(33.0, 0.92964, 0.12975, -0.52985, 0.19372)
    BURBUJA(34.0, 0.24749, 0.78918, -0.11571, 0.02066)
    BURBUJA(35.0, 0.51246, 0.00000, -0.98376, 0.45890)
    BURBUJA(36.0, 0.73069, 0.60495, -0.81218, 0.94955)
    BURBUJA(37.0, 0.97844, 0.01747, -0.48419, 0.86690)
    BURBUJA(38.0, 0.01096, 0.38133, -0.06294, 0.31635)
    BURBUJA(39.0, 0.87781, 0.00000, 0.37042, 0.00001)

    // vigneting
	color *= sqrt(1.5-0.5*length(uv));

	fragColor = vec4(color,1.0);
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}
