package com.example.shaderwallpaper

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Matrix
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Dibuja los fondos con todas las paletas, en claro y en oscuro, y los guarda en `files/paletas/`
 * como `<shader>_<c|o>_<paleta>.jpg`. Se usa con `scripts/paletas.sh`. Solo en depuración.
 *
 * No espera a la pantalla: cientos de imágenes salen en un par de minutos.
 */
class HojaPaletasActivity : Activity() {
    private lateinit var vista: GLSurfaceView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        fun lista(clave: String) = intent.getStringExtra(clave).orEmpty().split(',').filter { it.isNotEmpty() }
        val pedidas = lista("paletas").map { it.uppercase() }
        vista = GLSurfaceView(this).apply {
            elegirVersionGl()
            setRenderer(Dibujante(lista("shaders"), Paleta.entries.filter { pedidas.isEmpty() || it.name in pedidas }))
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        setContentView(vista)
    }

    override fun onPause() {
        super.onPause()
        vista.onPause()
        finish()
    }

    /** Un fondo en cada fotograma de la vista. */
    private inner class Dibujante(
        private val shaders: List<String>,
        private val paletas: List<Paleta>
    ) : GLSurfaceView.Renderer {
        private var cual = 0
        private val lienzo = IntArray(1)
        private val guardado = Executors.newFixedThreadPool(4) // comprimir es lo más lento

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            val textura = IntArray(1)
            GLES20.glGenTextures(1, textura, 0)
            GLES20.glGenFramebuffers(1, lienzo, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textura[0])
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, ANCHO, ALTO, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, lienzo[0])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, textura[0], 0
            )
        }

        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = Unit

        override fun onDrawFrame(gl: GL10?) {
            if (cual > shaders.size) return
            if (cual == shaders.size) {
                guardado.shutdown()
                guardado.awaitTermination(1, TimeUnit.MINUTES)
                Log.i(TAG, "FIN")
            } else dibujar(shaders[cual])
            if (cual++ == shaders.size) runOnUiThread { finish() }
        }

        private fun dibujar(id: String) {
            val config = ShaderRepository.loadConfigById(this@HojaPaletasActivity, id)
                ?: return Unit.also { Log.e(TAG, "FALLO $id: no existe") }
            val carpeta = File(filesDir, "paletas").apply { mkdirs() }
            // En «cristal», el instante elige también el dibujo: 97 es el de la galería
            val t = if (config.codigoQuieto != null) 97f else 12f
            val puntos = ByteBuffer.allocateDirect(ANCHO * ALTO * 4)
            for (oscuro in listOf(false, true)) {
                if (oscuro && config.reaccionPaletas == null) continue
                val estado = if (oscuro) NOCHE else EstadoMovil.REPOSO
                val renderer = WallpaperRenderer(config, t, estado) { error ->
                    if (error != null) Log.e(TAG, "FALLO $id: $error")
                }
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, lienzo[0])
                renderer.onSurfaceCreated(null, null)
                renderer.onSurfaceChanged(null, ANCHO, ALTO)
                if (config.codigoQuieto != null) {
                    renderer.onDrawFrame(null)
                    Thread.sleep(Relevo.FUNDIDO_MS + 100) // que acabe de aparecer
                }
                for (paleta in paletas) {
                    renderer.config = config.conPaleta(paleta, oscuro).copy(escala = 1f)
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, lienzo[0])
                    renderer.onDrawFrame(null)
                    puntos.position(0)
                    GLES20.glReadPixels(0, 0, ANCHO, ALTO, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, puntos)
                    guardar(puntos, File(carpeta, "${id}_${if (oscuro) "o" else "c"}_${paleta.name.lowercase()}.jpg"))
                }
            }
            Log.i(TAG, "HECHO $id")
        }

        /** A la mitad y del derecho: OpenGL la da boca abajo. */
        private fun guardar(puntos: ByteBuffer, archivo: File) {
            puntos.position(0)
            val entera = Bitmap.createBitmap(ANCHO, ALTO, Bitmap.Config.ARGB_8888)
            entera.setHasAlpha(false)
            entera.copyPixelsFromBuffer(puntos)
            guardado.execute {
                val giro = Matrix().apply { setScale(0.5f, -0.5f) }
                val pequena = Bitmap.createBitmap(entera, 0, 0, ANCHO, ALTO, giro, true)
                archivo.outputStream().use { pequena.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            }
        }
    }

    private companion object {
        const val TAG = "HojaPaletas"
        const val ANCHO = 540
        const val ALTO = 1200
        val NOCHE = EstadoMovil(dark = 1f, night = 1f, hour = 23f, sunAlt = -30f, sunAz = 340f)
    }
}
