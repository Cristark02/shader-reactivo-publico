package com.example.shaderwallpaper

import android.app.Activity
import android.content.res.Configuration
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject

/**
 * Muestra un shader a pantalla completa con el tiempo y el estado del móvil simulados.
 * Solo existe en la versión de depuración. Se usa con `scripts/foto.sh` o directamente:
 *
 * `adb shell am start -S -n dev.shaderreactivo/com.example.shaderwallpaper.PruebaShaderActivity
 *  --es shader balatro --ef t 12 --ef u_dark 1`
 *
 * Cuando la imagen está lista escribe en el registro `LISTO <ficha>` o `FALLO <ficha> <motivo>`.
 * Con `--ez recrear true` tira el contexto de OpenGL y lo crea de nuevo antes de avisar.
 * Con `--ez animar true` el estado pasa por el motor, como en el fondo: arranca en reposo y,
 * [ESPERA_ANIMAR_MS] después de que la imagen esté lista, cambia al pedido.
 * Ahí, `u_wake_age 0` enciende la pantalla en ese momento, y `u_unlock_age 0` la desbloquea: hasta
 * entonces ha estado bloqueada.
 * Con `--ez real true` no se simula nada: el estado es el del móvil, leído igual que en el fondo.
 * Con `--es apagadas dark,torch` se apagan esas reacciones, como con sus interruptores.
 * Con `--ez ajustes true` se cargan los ajustes guardados en la app, igual que hace el fondo.
 * Con `--es paleta aero` y `--es colores clave:RRGGBB,…` se cambian los colores.
 * Con `--ef escala 0.5` se dibuja a esa escala en vez de a la del `.json`.
 * Con `--ei fps 45` se limita como el fondo; sin él va a la velocidad de la pantalla.
 */
class PruebaShaderActivity : Activity() {
    private lateinit var vista: GLSurfaceView
    private var lector: LectorMovil? = null
    private var pulso: Pulso? = null

    // Solo se tocan en el hilo de OpenGL
    private var fotogramas = 0
    private var porRecrear = false

    private var alEstarLista: () -> Unit = {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        @Suppress("DEPRECATION")
        val extras = intent.extras?.let { e -> e.keySet().associateWith { e.get(it) } }.orEmpty()
        val peticion = PeticionPrueba.leer(extras)
        val errores = peticion.errores.toMutableList()

        val base = REACCIONES.takeIf { it.shaderId == peticion.shaderId } ?: PROPIOS[peticion.shaderId]?.let { codigo ->
            ShaderConfig(peticion.shaderId, peticion.shaderId, fragmentShaderCode = codigo)
        } ?: ShaderRepository.loadConfigById(this, peticion.shaderId)?.let {
            if (peticion.ajustes) WallpaperConfigurationManager(this).getMergedConfig(it.shaderId) else it
        } ?: ShaderConfig.DEFAULT_CONFIG.also { errores += "no existe el shader '${peticion.shaderId}'" }

        val config = base.copy(
            apagadas = base.apagadas + peticion.apagadas,
            escala = peticion.escala ?: base.escala
        ).let { inicial ->
            // En las dos pestañas: se ve la que toque según el estado pedido
            listOf(false, true).fold(inicial) { previa, oscuro ->
                val conPaleta = peticion.paleta?.let { previa.conPaleta(it, oscuro) } ?: previa
                peticion.colores.entries.fold(conPaleta) { c, (clave, color) -> c.conColor(clave, color, oscuro) }
            }
        }
        errores += (peticion.colores.keys - config.colorParams.keys).map { "el shader no tiene el color $it" }
        porRecrear = peticion.recrear
        val estadoFijo = peticion.estado.takeUnless { peticion.animar || peticion.real }
        val renderer = WallpaperRenderer(config, peticion.tiempo, estadoFijo) { errorShader ->
            alDibujar(peticion.ficha, errores + listOfNotNull(errorShader))
        }
        if (peticion.animar) {
            val encender = peticion.estado.wakeAge < EstadoMovil.SIN_EVENTO
            val desbloquear = peticion.estado.unlockAge < EstadoMovil.SIN_EVENTO
            renderer.cambiarEstado(EstadoMovil(locked = if (desbloquear) 1f else 0f))
            alEstarLista = {
                vista.postDelayed({
                    Log.i(TAG, "CAMBIO ${peticion.ficha}")
                    val ahora = SystemClock.elapsedRealtime()
                    if (encender) renderer.suceder(Suceso.ENCENDIDO, ahora)
                    if (desbloquear) renderer.suceder(Suceso.DESBLOQUEO, ahora)
                    renderer.cambiarEstado(peticion.estado)
                }, ESPERA_ANIMAR_MS)
            }
        }
        if (peticion.real) {
            lector = LectorMovil(this, "prueba", renderer::suceder).also {
                it.escuchar(renderer::cambiarEstado)
            }
        }
        vista = GLSurfaceView(this).apply {
            elegirVersionGl()
            preserveEGLContextOnPause = false
            setRenderer(renderer)
        }
        peticion.fps?.let { fps ->
            vista.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            pulso = Pulso(fps) { vista.requestRender() }
        }
        setContentView(vista)
    }

    private fun alDibujar(ficha: String, errores: List<String>) {
        fotogramas++
        // Al tercero, los dos primeros ya se han entregado a la pantalla
        if (fotogramas != 3) return
        if (porRecrear) {
            porRecrear = false
            fotogramas = 0
            Log.i(TAG, "RECREAR $ficha")
            runOnUiThread {
                vista.onPause()
                vista.onResume()
            }
        } else if (errores.isEmpty()) {
            Log.i(TAG, "LISTO $ficha")
            alEstarLista()
        } else {
            Log.e(TAG, "FALLO $ficha " + errores.joinToString("; ").replace('\n', ' '))
        }
    }

    override fun onResume() {
        super.onResume()
        lector?.mostrar()
        vista.onResume()
        pulso?.arrancar()
    }

    override fun onPause() {
        super.onPause()
        lector?.ocultar()
        pulso?.parar()
        vista.onPause()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        lector?.cambioConfiguracion(newConfig)
    }

    override fun onDestroy() {
        super.onDestroy()
        lector?.cerrar()
    }

    private companion object {
        const val TAG = "PruebaShader"
        const val ESPERA_ANIMAR_MS = 2000L

        /**
         * Lo que aplica el motor, sin que el shader sepa nada. Tres franjas: arriba, un color por
         * defecto (rojo; granate en oscuro, naranja al cargar); en medio, uno personalizado
         * (verde; más apagado en oscuro, igual al cargar); abajo, una barra que se llena cada
         * 20 s, a la mitad de velocidad en oscuro y al triple al cargar.
         */
        val REACCIONES = ShaderJsonParser.parseConfig(
            "_reacciones",
            JSONObject(
                """{"variables": {
                    "suyo": {"type": "color", "default": "#DE443B"},
                    "mio": {"type": "color", "default": "#DE443B"}},
                  "reactions": {
                    "dark": {"colors": {"suyo": "#4A1420", "mio": "#4A1420"}, "rate": 0.5},
                    "charging": {"colors": {"suyo": "#FF8800", "mio": "#FF8800"}, "rate": 3}}}"""
            ),
            "precision highp float;\nuniform vec3 suyo, mio;\nuniform float time;\n" +
                "uniform vec2 resolution;\nvoid main() {\n" +
                "  vec2 p = gl_FragCoord.xy / resolution;\n" +
                "  vec3 barra = vec3(step(p.x, mod(time, 20.0) / 20.0));\n" +
                "  gl_FragColor = vec4(p.y > 0.66 ? suyo : p.y > 0.33 ? mio : barra, 1.0);\n}"
        ).let {
            val mio = it.colorParams.getValue("mio").copy(value = Color.Green)
            it.copy(colorParams = it.colorParams + ("mio" to mio))
        }

        /**
         * Shaders de comprobación. Los rotos sirven para ver que la app aguanta; `_estado`, para
         * ver que los valores llegan. Mitad de arriba: rojo = u_dark, verde = u_charging,
         * azul = u_plug_age / 1000. Debajo, tres barras: u_battery, u_hour / 24 y u_torch.
         * `_sol`, cuatro barras de arriba abajo: u_night, u_sun_alt (la mitad es el horizonte),
         * u_sun_az / 360 (la mitad es el sur) y u_hour / 24.
         */
        val PROPIOS = mapOf(
            "_roto_compila" to "precision highp float;\nvoid main() { gl_FragColor = esto_no_existe; }",
            "_roto_enlaza" to "precision highp float;\nvarying vec2 nadie;\n" +
                "void main() { gl_FragColor = vec4(nadie, 0.0, 1.0); }",
            "_sol" to "precision highp float;\nuniform float u_night, u_sun_alt, u_sun_az, u_hour;\n" +
                "uniform vec2 resolution;\nvoid main() {\n" +
                "  vec2 p = gl_FragCoord.xy / resolution;\n" +
                "  float v = p.y > 0.75 ? u_night : p.y > 0.5 ? u_sun_alt / 180.0 + 0.5 : p.y > 0.25 ? u_sun_az / 360.0 : u_hour / 24.0;\n" +
                "  vec3 c = mix(vec3(0.15), vec3(1.0, 0.7, 0.2), step(p.x, v)) * step(0.02, mod(p.y, 0.25));\n" +
                "  gl_FragColor = vec4(mix(c, vec3(0.0, 0.5, 1.0), step(abs(p.x - 0.5), 0.004)), 1.0);\n}",
            "_estado" to "precision highp float;\nuniform float u_dark, u_charging, u_plug_age, u_battery, u_hour, u_torch;\n" +
                "uniform vec2 resolution;\nvoid main() {\n" +
                "  vec3 c = vec3(u_dark, u_charging, u_plug_age / 1000.0);\n" +
                "  vec2 p = gl_FragCoord.xy / resolution;\n" +
                "  float v = p.y > 0.34 ? u_battery : p.y > 0.17 ? u_hour / 24.0 : u_torch;\n" +
                "  float barra = step(p.x, v) * step(0.02, mod(p.y, 0.17));\n" +
                "  gl_FragColor = vec4(p.y > 0.5 ? c : vec3(barra), 1.0);\n}"
        )
    }
}
