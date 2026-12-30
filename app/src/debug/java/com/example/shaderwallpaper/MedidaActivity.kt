package com.example.shaderwallpaper

import android.app.Activity
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.ceil

/**
 * Cronometra lo que tarda la gráfica en dibujar cada shader, comparado con el original. Se usa con
 * `scripts/medir.sh`, que deja los originales en `files/medida/`. Solo en la versión de depuración.
 *
 * Dibuja en una imagen oculta de 1080×2400, sin esperar a la pantalla, y alterna las versiones en
 * cada ronda: si el móvil se calienta y se frena, las frena a todas. Escribe en el registro
 * `MEDIDA <shader> <variante> <ronda> <ms por fotograma>`, y `FIN` al acabar.
 *
 * Con `--ef escala 0.5` la versión nueva se dibuja a esa escala, y no a la de su `.json`.
 *
 * Con `--ez comparar true` no cronometra: dibuja las dos versiones con los mismos estados e
 * instantes y escribe `COMPARA <shader> <estado> <instante> <máxima> <media> <% de puntos>`: la
 * diferencia mayor y la media, de 0 a 255, y cuántos puntos se separan más de 4.
 */
class MedidaActivity : Activity() {
    private lateinit var vista: GLSurfaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val shaders = intent.getStringExtra("shaders").orEmpty().split(',').filter { it.isNotEmpty() }
        val rondas = intent.getIntExtra("rondas", 7)
        val comparar = intent.getBooleanExtra("comparar", false)
        vista = GLSurfaceView(this).apply {
            elegirVersionGl()
            setRenderer(Medidor(shaders, rondas, comparar))
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        setContentView(vista)
    }

    // Si se tapa la pantalla se cierra: una medida a medias no vale
    override fun onPause() {
        super.onPause()
        vista.onPause()
        finish()
    }

    private class Variante(val nombre: String, val renderers: List<WallpaperRenderer>)

    /** Cada fotograma de la vista hace una ronda, para no bloquear el hilo de OpenGL mucho rato. */
    private inner class Medidor(
        private val shaders: List<String>,
        private val rondas: Int,
        private val comparar: Boolean
    ) : GLSurfaceView.Renderer {
        private val activo = ESTADOS[intent.getStringExtra("estado")] ?: TODO
        private var cual = 0
        private var ronda = 0
        private var variantes = emptyList<Variante>()
        private var repeticiones = 1
        private val lienzos = IntArray(2)
        private val pixel = ByteBuffer.allocateDirect(4)

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            val texturas = IntArray(2)
            GLES20.glGenTextures(2, texturas, 0)
            GLES20.glGenFramebuffers(2, lienzos, 0)
            repeat(2) { i ->
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texturas[i])
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, ANCHO, ALTO, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
                )
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, lienzos[i])
                GLES20.glFramebufferTexture2D(
                    GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texturas[i], 0
                )
            }
            Log.i(TAG, "EMPIEZA ${GLES20.glGetString(GLES20.GL_RENDERER)}")
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = Unit

        override fun onDrawFrame(gl: GL10?) {
            if (cual > shaders.size) return
            if (cual == shaders.size) {
                cual++
                Log.i(TAG, "FIN")
                runOnUiThread { finish() }
                return
            }
            val shader = shaders[cual]
            if (comparar) {
                comparar(shader)
                cual++
                return
            }
            if (ronda == 0) {
                variantes = preparar(shader)
                // Una pasada larga por cada una: que la gráfica suba de velocidad antes de contar
                val ms = variantes.maxOf { cronometrar(it, 1) }
                // El tiempo tiene que crecer con los fotogramas: si no, no se están dibujando todos
                variantes.firstOrNull()?.let {
                    Log.i(TAG, "ESCALA $shader x1 ${cronometrar(it, 1)} x4 ${cronometrar(it, 4)}")
                }
                repeticiones = ceil(MS_POR_TANDA / (ms * TIEMPOS.size)).toInt().coerceIn(1, 40)
            }
            // Cada ronda empieza por una distinta: ninguna va siempre detrás de la misma
            variantes.indices.map { variantes[(it + ronda) % variantes.size] }.forEach {
                Log.i(TAG, "MEDIDA $shader ${it.nombre} $ronda ${cronometrar(it, repeticiones)}")
            }
            val error = GLES20.glGetError()
            if (error != GLES20.GL_NO_ERROR) Log.e(TAG, "ERROR_GL $shader $error")
            if (++ronda == rondas) {
                ronda = 0
                cual++
            }
        }

        private fun deReferencia(id: String): ShaderConfig {
            val carpeta = File(filesDir, "medida")
            return ShaderJsonParser.parseConfig(
                id, JSONObject(File(carpeta, "$id.json").readText()), File(carpeta, "$id.glsl").readText()
            )
        }

        private fun nuevo(id: String) = ShaderRepository.loadConfigById(this@MedidaActivity, id)?.let {
            it.copy(escala = intent.getFloatExtra("escala", it.escala))
        }

        private fun comparar(id: String) {
            val nuevo = nuevo(id)
                ?: return Unit.also { Log.e(TAG, "FALLO $id: no existe") }
            val versiones = listOf(deReferencia(id), nuevo).map { it.copy(escala = 1f) } // compara el shader, no la escala
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, lienzos[0])
            ESTADOS.forEach { (nombre, estado) ->
                INSTANTES.forEach { t ->
                    val (a, b) = versiones.map { imagen(it, t, estado) }
                    var maxima = 0
                    var suma = 0L
                    var distintos = 0
                    for (punto in 0 until a.size / 4) {
                        var peor = 0
                        for (canal in 0..2) {
                            val d = kotlin.math.abs((a[punto * 4 + canal].toInt() and 255) - (b[punto * 4 + canal].toInt() and 255))
                            suma += d
                            if (d > peor) peor = d
                        }
                        if (peor > maxima) maxima = peor
                        if (peor > 4) distintos++
                    }
                    val media = suma / (a.size * 0.75)
                    Log.i(TAG, "COMPARA $id $nombre $t $maxima $media ${distintos * 400.0 / a.size}")
                }
            }
        }

        private fun imagen(config: ShaderConfig, t: Float, estado: EstadoMovil): ByteArray {
            val puntos = ByteBuffer.allocateDirect(ANCHO / 2 * (ALTO / 2) * 4)
            WallpaperRenderer(config, t, estado) { error ->
                if (error != null) Log.e(TAG, "FALLO ${config.shaderId}: $error")
            }.apply {
                onSurfaceCreated(null, null)
                onSurfaceChanged(null, ANCHO / 2, ALTO / 2)
                onDrawFrame(null)
            }
            GLES20.glReadPixels(0, 0, ANCHO / 2, ALTO / 2, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, puntos)
            return ByteArray(puntos.capacity()).also { puntos.position(0); puntos.get(it) }
        }

        private fun preparar(id: String): List<Variante> {
            val nuevo = nuevo(id)
            if (nuevo == null) {
                Log.e(TAG, "FALLO $id: no existe")
                return emptyList()
            }
            val original = deReferencia(id)
            fun variante(nombre: String, config: ShaderConfig, estado: EstadoMovil) = Variante(
                nombre,
                TIEMPOS.map { t ->
                    WallpaperRenderer(config, t, estado) { error ->
                        if (error != null) Log.e(TAG, "FALLO $id $nombre: $error")
                    }.also {
                        it.onSurfaceCreated(null, null)
                        it.onSurfaceChanged(null, ANCHO, ALTO)
                    }
                }
            )
            return listOf(
                variante("original", original, EstadoMovil.REPOSO),
                variante("reposo", nuevo, EstadoMovil.REPOSO),
                variante("activo", nuevo, activo),
                // La misma otra vez: lo que se separe de «original» es el error de la medida
                variante("control", original, EstadoMovil.REPOSO)
            )
        }

        private fun cronometrar(variante: Variante, veces: Int): Double {
            terminar()
            val antes = System.nanoTime()
            repeat(veces) { vez ->
                variante.renderers.forEachIndexed { i, renderer ->
                    // Dos lienzos y entregar cada fotograma: si no, la gráfica se salta los que
                    // quedan tapados por el siguiente y solo dibuja el último
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, lienzos[(vez * TIEMPOS.size + i) % 2])
                    renderer.onDrawFrame(null)
                    GLES20.glFlush()
                }
            }
            terminar()
            return (System.nanoTime() - antes) / 1e6 / (veces * variante.renderers.size)
        }

        /** Espera a que la gráfica acabe de verdad: leer un punto de la imagen obliga. */
        private fun terminar() {
            GLES20.glFinish()
            pixel.position(0)
            GLES20.glReadPixels(0, 0, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixel)
        }
    }

    private companion object {
        const val TAG = "MedidaShader"
        const val ANCHO = 1080
        const val ALTO = 2400
        const val MS_POR_TANDA = 120.0

        // Instantes repartidos: hay shaders que cuestan más en unos que en otros
        val TIEMPOS = listOf(3f, 12f, 47.3f)

        // De noche y en oscuro, recién enchufado y con la linterna
        val TODO = EstadoMovil(
            dark = 1f, night = 1f, hour = 23f, sunAlt = -30f, sunAz = 340f,
            charging = 1f, battery = 0.6f, torch = 1f, plugAge = 0.6f, torchAge = 1.2f
        )

        // Para comparar: cada reacción sola, a medias y todas juntas
        val INSTANTES = listOf(0.4f, 12f, 47.3f, 5000f)
        val ESTADOS = mapOf(
            "reposo" to EstadoMovil.REPOSO,
            "oscuro" to EstadoMovil(dark = 1f, night = 1f, hour = 23f, sunAlt = -30f, sunAz = 340f),
            "cargador" to EstadoMovil(charging = 1f, battery = 0.3f, plugAge = 0.6f),
            "linterna" to EstadoMovil(torch = 1f, torchAge = 1.2f),
            "medias" to EstadoMovil(
                dark = 0.4f, night = 0.4f, sunAlt = -4f, sunAz = 265f,
                charging = 0.5f, battery = 0.8f, torch = 0.6f, plugAge = 0.3f, torchAge = 1.6f
            ),
            "todo" to TODO
        )
    }
}
