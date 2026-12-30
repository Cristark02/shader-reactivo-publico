package com.example.shaderwallpaper

import android.opengl.GLES20
import android.opengl.GLES30
import android.util.Log
import java.nio.FloatBuffer
import kotlin.math.ceil

/**
 * Las dos imágenes guardadas de un fondo con `still_path`: un shader pesado las dibuja una vez, por
 * franjas, y el del fondo las lee en cada fotograma como `cristal` y `cristal_anterior`, con `mezcla`.
 * Solo se usa en el hilo de OpenGL. Los turnos los lleva [Relevo].
 *
 * @param fijo dibuja solo ese instante, de una vez y sin fundido (pantalla de pruebas).
 * @param primero el instante de la primera imagen. Null: al azar.
 */
class ImagenQuieta(
    private val programa: Int,
    private val fijo: Float?,
    primero: Float?,
    private val vertices: FloatBuffer
) {
    private var porEstrenar = primero
    private val relevo = Relevo { anterior ->
        fijo ?: porEstrenar.also { porEstrenar = null } ?: instanteAlAzar(anterior = anterior)
    }
    private val texturas = IntArray(2)
    private val marcos = IntArray(2)
    private var ancho = 0
    private var alto = 0
    private var conDecimales = GLES20.glGetString(GLES20.GL_VERSION).orEmpty().startsWith("OpenGL ES 3")

    val trabajando: Boolean get() = if (fijo != null) relevo.esperando else relevo.trabajando

    /** Ver [Relevo.pedir]. */
    fun pedir(animar: Boolean) {
        if (fijo == null) relevo.pedir(animar)
    }

    /** Dibuja lo que toque en este fotograma. Deja puesto el destino que hubiera, no el tamaño. */
    fun preparar(ahora: Long, nuevoAncho: Int, nuevoAlto: Int) {
        if (nuevoAncho <= 0 || nuevoAlto <= 0) return
        if (nuevoAncho != ancho || nuevoAlto != alto) {
            borrarTexturas()
            ancho = nuevoAncho
            alto = nuevoAlto
            relevo.reiniciar()
        }
        if (!trabajando) return
        val destino = IntArray(1)
        GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, destino, 0)
        if (fijo != null) {
            while (relevo.esperando) relevo.fotograma(ahora, 1)?.let { dibujar(it, 1) }
        } else {
            // Aún no hay nada que enseñar: el fondo liso, que no cuesta nada
            if (texturas[relevo.delante] == 0) dibujar(Relevo.Franja(0, 0f, relevo.delante), 1, vacio = true)
            val franjas = ceil(ancho.toFloat() * alto / PUNTOS_POR_FRANJA).toInt()
            relevo.fotograma(ahora, franjas)?.let { dibujar(it, franjas) }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, destino[0])
    }

    private fun dibujar(franja: Relevo.Franja, franjas: Int, vacio: Boolean = false) {
        if (texturas[franja.destino] == 0) crear(franja.destino)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marcos[franja.destino])
        GLES20.glViewport(0, 0, ancho, alto)
        val abajo = alto * franja.numero / franjas
        GLES20.glEnable(GLES20.GL_SCISSOR_TEST)
        GLES20.glScissor(0, abajo, ancho, alto * (franja.numero + 1) / franjas - abajo)
        GLES20.glUseProgram(programa)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(programa, "instante"), franja.instante)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(programa, "vacio"), if (vacio) 1f else 0f)
        GLES20.glUniform2f(GLES20.glGetUniformLocation(programa, "resolution"), ancho.toFloat(), alto.toFloat())
        val posicion = GLES20.glGetAttribLocation(programa, "position")
        GLES20.glEnableVertexAttribArray(posicion)
        GLES20.glVertexAttribPointer(posicion, 2, GLES20.GL_FLOAT, false, 0, vertices)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posicion)
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST)
    }

    private fun crear(i: Int) {
        GLES20.glGenTextures(1, texturas, i)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texturas[i])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glGenFramebuffers(1, marcos, i)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marcos[i])
        // Con decimales caben valores fuera de 0 a 1. Si el móvil no puede, las puntas salen más blancas
        if (conDecimales && !reservar(i, GLES30.GL_RGBA16F, GLES30.GL_HALF_FLOAT)) {
            Log.w(TAG, "sin imágenes con decimales: se usan de 8 bits")
            while (GLES20.glGetError() != GLES20.GL_NO_ERROR) Unit
            conDecimales = false
        }
        if (!conDecimales && !reservar(i, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE)) {
            Log.e(TAG, "no se puede guardar la imagen")
        }
    }

    private fun reservar(i: Int, formato: Int, tipo: Int): Boolean {
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, formato, ancho, alto, 0, GLES20.GL_RGBA, tipo, null)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texturas[i], 0
        )
        return GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
    }

    /** Se las da al shader del fondo, que ya tiene que estar en uso. */
    fun enlazar(programaFondo: Int, ahora: Long) {
        val delante = texturas[relevo.delante]
        val mezcla = relevo.mezcla(ahora)
        poner(programaFondo, "cristal", 0, delante)
        poner(programaFondo, "cristal_anterior", 1, if (mezcla < 1f) texturas[1 - relevo.delante] else delante)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(programaFondo, "mezcla"), mezcla)
    }

    private fun poner(programaFondo: Int, nombre: String, unidad: Int, textura: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unidad)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textura)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(programaFondo, nombre), unidad)
    }

    private fun borrarTexturas() {
        GLES20.glDeleteFramebuffers(2, marcos, 0)
        GLES20.glDeleteTextures(2, texturas, 0)
        texturas.fill(0)
        marcos.fill(0)
    }

    /** Solo si el contexto sigue siendo el mismo: si es nuevo, basta con olvidarla. */
    fun borrar() {
        borrarTexturas()
        GLES20.glDeleteProgram(programa)
    }

    private companion object {
        const val TAG = "ImagenQuieta"

        /** A pantalla completa salen 144 franjas: unos 3 s sin que baje la fluidez. */
        const val PUNTOS_POR_FRANJA = 18_000f
    }
}
