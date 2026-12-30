// Atmospheric Scattering
// Autor: gltracy
// Origen: https://www.shadertoy.com/view/lslXDr
// Licencia: CC BY-NC-SA (por defecto en Shadertoy)
// https://creativecommons.org/licenses/by-nc-sa/4.0/ No permite uso comercial. Esta versión se comparte igual.
// Modificado por Shader Reactivo: adaptado a OpenGL ES 2.0, ajustes editables y reacciones al móvil.

#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;
uniform float speed;      // User controlled speed
uniform float scale;      // User controlled scale

// Estado del móvil
uniform float u_night;
uniform float u_sun_alt;
uniform float u_sun_az;
uniform float u_charging;
uniform float u_battery;
uniform float u_torch;
uniform float u_unlock_age;

// Math constants
#define PI 3.14159265359
#define MAX 10000.0

// Ray intersects sphere
// e = -b +/- sqrt( b^2 - c )
vec2 ray_vs_sphere( vec3 p, vec3 dir, float r ) {
	float b = dot( p, dir );
	float c = dot( p, p ) - r * r;

	float d = b * b - c;
	if ( d < 0.0 ) {
		return vec2( MAX, -MAX );
	}
	d = sqrt( d );

	return vec2( -b - d, -b + d );
}

// Mie phase function
float phase_mie( float g, float c, float cc ) {
	float gg = g * g;

	float a = ( 1.0 - gg ) * ( 1.0 + cc );

	float b = 1.0 + gg - 2.0 * g * c;
	b *= sqrt( b );
	b *= 2.0 + gg;

	return ( 3.0 / 8.0 / PI ) * a / b;
}

// Rayleigh phase function
float phase_ray( float cc ) {
	return ( 3.0 / 16.0 / PI ) * ( 1.0 + cc );
}

// Scatter constants
// Standardizing constants to floats for ES 2.0 safety
#define R_INNER 1.0
#define R 1.5
#define NUM_OUT_SCATTER 8
#define NUM_IN_SCATTER 40
// Reduced IN_SCATTER from 80 to 40 for mobile performance.
// 80 iterations per pixel is heavy for a background wallpaper.

// Las dos densidades a la distancia r del centro. x: Rayleigh (1/0.05), y: Mie (1/0.02)
vec2 density( float r ) {
	return exp( -max( r - R_INNER, 0.0 ) * vec2( 20.0, 50.0 ) );
}

// Densidad acumulada desde p hasta salir de la atmósfera hacia l. Mismos pasos que el original, con
// las dos densidades a la vez y sin mover un punto por el espacio: a una distancia d de p, el punto
// está a sqrt(d*d + 2*d*pl + pp) del centro. pp: dot(p, p). pl: dot(p, l).
vec2 optic( float pp, float pl ) {
	float paso = ( -pl + sqrt( pl * pl - pp + R * R ) ) / float( NUM_OUT_SCATTER );
	float d = paso * 0.5;

	vec2 sum = vec2( 0.0 );
	for ( int i = 0; i < NUM_OUT_SCATTER; i++ ) {
		sum += density( sqrt( ( d + 2.0 * pl ) * d + pp ) );
		d += paso;
	}
	return sum * paso;
}

vec3 in_scatter( vec3 o, vec3 dir, vec2 e, vec3 l ) {
    // vec3 constants must be constructed
    const vec3 k_ray = vec3( 3.8, 13.5, 33.1 );
    const vec3 k_mie = vec3( 21.0, 21.0, 21.0 );
    const float k_mie_ex = 1.1;

	vec3 sum_ray = vec3( 0.0 );
    vec3 sum_mie = vec3( 0.0 );

    vec2 n0 = vec2( 0.0 );

	float len = ( e.y - e.x ) / float( NUM_IN_SCATTER );
    vec3 s = dir * len;
	vec3 v = o + dir * ( e.x + len * 0.5 );

    for ( int i = 0; i < NUM_IN_SCATTER; i++ ) {
        float vv = dot( v, v );
        vec2 d = density( sqrt( vv ) ) * len;
        n0 += d;

        vec2 n = n0 + optic( vv, dot( v, l ) );
        vec3 att = exp( - n.x * k_ray - n.y * k_mie * k_mie_ex );

		sum_ray += d.x * att;
        sum_mie += d.y * att;
        v += s; // Moved increment here for ES 2.0 loop compatibility in some compilers
	}

	float c  = dot( dir, -l );
	float cc = c * c;
    vec3 scatter =
        sum_ray * k_ray * phase_ray( cc ) +
     	sum_mie * k_mie * phase_mie( -0.78, c, cc );

	return 10.0 * scatter;
}

const float SOL_NOCHE = 2.35;   // de noche el sol no se esconde más: queda un filo iluminado
const float SOL_ECLIPSE = 3.07; // casi detrás del todo: el aro brilla algo más por un lado

// Desbloqueo: de 0 a 1 en «sube» segundos y vuelta suave a 0 en «fin»
float golpe(float sube, float fin) {
	return smoothstep(0.0, sube, u_unlock_age) * (1.0 - smoothstep(sube, fin, u_unlock_age));
}

// Hacia dónde está el sol. El planeta se ve desde encima de donde está el móvil, como en un mapa:
// el centro del disco es «aquí», arriba el norte y a la derecha el este. Amanece por la derecha,
// a mediodía se ilumina de frente y atardece por la izquierda.
// Va ligado a la cámara: si girase con ella, no se reconocería la hora.
vec3 direccion_sol() {
	float alt = radians( u_sun_alt );
	float az = radians( u_sun_az );
	// Ángulos: cuánto se aparta el sol de quien mira, y hacia qué lado del disco
	float aparta = min( PI * 0.5 - alt, SOL_NOCHE );
	aparta = mix( aparta, SOL_ECLIPSE, u_torch );
	float lado = az;

	// Vaivén lento, en lugar de la vuelta completa del original
	float fase = time * speed * 0.5;
	aparta += 0.06 * sin( fase * 0.7 ) * ( 1.0 - u_torch );
	lado += 0.16 * sin( fase );

	// Al desbloquear, el sol se va al borde del planeta, asoma y vuelve a su sitio
	if ( u_unlock_age < 1.5 ) {
		float borde = mix( mix( 2.35, 1.75, u_night ), 2.6, u_torch );
		aparta = mix( aparta, borde, golpe( 0.3, 1.45 ) );
	}

	return vec3( sin( lado ) * sin( aparta ), cos( lado ) * sin( aparta ), cos( aparta ) );
}

// ray direction
vec3 solve_ray_dir( float fov, vec2 size, vec2 pos ) {
	vec2 xy = pos - size * 0.5;
	float cot_half_fov = tan( radians( 90.0 - fov * 0.5 ) );
	float z = size.y * 0.5 * cot_half_fov;

	return normalize( vec3( xy, -z ) );
}

void mainImage( out vec4 fragColor, in vec2 fragCoord ) {
	// default ray dir
	vec3 dir = solve_ray_dir( 45.0, resolution.xy, fragCoord.xy );

	// default ray origin
    float s = max(scale, 0.1);
	vec3 eye = vec3( 0.0, 0.0, 5.0 / s );

	vec3 l = direccion_sol();

	vec2 e = ray_vs_sphere( eye, dir, R );
	if ( e.x > e.y ) {
		fragColor = vec4( 0.0, 0.0, 0.0, 1.0 );
        return;
	}

	vec2 f = ray_vs_sphere( eye, dir, R_INNER );
	e.y = min( e.y, f.x );

	vec3 I = in_scatter( eye, dir, e, l );

	// Noche: la luz se apaga y se vuelve azul, y queda un borde fino todo alrededor para que el
	// planeta nunca desaparezca. En el eclipse no: ahí la luz la pone el aro
	float noche = u_night * ( 1.0 - u_torch );
	if ( u_unlock_age < 1.5 ) noche *= 1.0 - 0.45 * golpe( 0.3, 1.45 ); // el sol que asoma da algo de luz cálida
	I *= mix( vec3( 1.0 ), vec3( 0.06, 0.16, 0.42 ), noche );
	float b = length( eye - dir * dot( eye, dir ) ) - R_INNER;
	float borde = exp( -abs( b ) * ( b < 0.0 ? 45.0 : 22.0 ) );
	I += noche * borde * vec3( 0.010, 0.055, 0.20 );

	vec3 color = pow( I, vec3( 1.0 / 2.2 ) );
	// Mientras carga, el brillo dice cuánta batería hay
	color *= mix( 1.0, mix( 0.7, 1.2, u_battery ), u_charging );

	fragColor = vec4( color, 1.0 );
}

void main() {
    mainImage(gl_FragColor, gl_FragCoord.xy);
}
