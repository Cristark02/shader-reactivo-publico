package com.example.shaderwallpaper

import android.view.Choreographer

/**
 * Reparte las imágenes para no pasar de [fps] por segundo. Solo cálculo: el reloj es el de la
 * pantalla, en nanosegundos.
 *
 * Si la pantalla no es múltiplo del límite (45 en una de 60), unas imágenes duran un refresco y
 * otras dos, pero la media se cumple.
 */
class LimiteFps(val fps: Int) {
    private val periodo = 1_000_000_000L / fps
    private var siguiente: Long? = null

    /** Se dibuja en [refresco]; devuelve a partir de qué instante toca la siguiente. */
    fun dibujada(refresco: Long): Long {
        val previsto = siguiente ?: refresco
        // Si se ha quedado muy atrás no intenta recuperar lo perdido con una ráfaga
        val base = if (refresco - previsto > periodo) refresco else previsto
        return (base + periodo).also { siguiente = it } - MARGEN
    }

    companion object {
        val OPCIONES = listOf(30, 45, 60)
        const val POR_DEFECTO = 45

        /** Los refrescos no llegan exactos: uno que se adelanta un poco también vale. */
        const val MARGEN = 4_000_000L
    }
}

/**
 * Llama a [pedir] cada vez que toca dibujar, al compás de la pantalla y sin pasar del límite.
 * Entre imagen e imagen no hace nada. Todo en el hilo principal.
 */
class Pulso(fps: Int, private val pedir: () -> Unit) {
    private var limite = LimiteFps(fps)
    private var enMarcha = false
    private val aviso = Choreographer.FrameCallback { alRefrescar(it) }

    fun arrancar() {
        if (enMarcha) return
        enMarcha = true
        limite = LimiteFps(limite.fps)
        Choreographer.getInstance().postFrameCallback(aviso)
    }

    fun parar() {
        enMarcha = false
        Choreographer.getInstance().removeFrameCallback(aviso)
    }

    fun cambiarLimite(fps: Int) {
        if (fps != limite.fps) limite = LimiteFps(fps)
    }

    private fun alRefrescar(refresco: Long) {
        if (!enMarcha) return
        pedir()
        val espera = (limite.dibujada(refresco) - System.nanoTime()) / 1_000_000
        Choreographer.getInstance().postFrameCallbackDelayed(aviso, espera.coerceAtLeast(0))
    }
}
