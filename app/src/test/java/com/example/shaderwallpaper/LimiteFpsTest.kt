package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LimiteFpsTest {
    /** Instantes en que se dibuja en una pantalla de [hz] durante [segundos]. */
    private fun dibujar(fps: Int, hz: Int, segundos: Int = 10, desvio: (Int) -> Long = { 0L }): List<Long> {
        val limite = LimiteFps(fps)
        val dibujos = mutableListOf<Long>()
        var desde = Long.MIN_VALUE
        for (i in 0 until hz * segundos) {
            val refresco = i * 1_000_000_000L / hz + desvio(i)
            if (refresco < desde) continue
            dibujos += refresco
            desde = limite.dibujada(refresco)
        }
        return dibujos
    }

    @Test
    fun `cumple el limite en pantallas de 60, 90 y 120`() {
        for (hz in listOf(60, 90, 120)) for (fps in LimiteFps.OPCIONES) {
            assertEquals("$fps en $hz Hz", fps * 10.0, dibujar(fps, hz).size.toDouble(), 2.0)
        }
    }

    @Test
    fun `si la pantalla es multiplo, todas duran lo mismo`() {
        for ((fps, hz) in listOf(30 to 60, 30 to 90, 45 to 90, 60 to 60)) {
            // Refrescos que bailan hasta 1 ms
            val huecos = dibujar(fps, hz) { (it * 7 % 3 - 1) * 1_000_000L }.zipWithNext { a, b -> b - a }
            val periodo = 1_000_000_000L / fps
            assertTrue("$fps en $hz Hz", huecos.all { kotlin.math.abs(it - periodo) < 3_000_000L })
        }
    }

    @Test
    fun `tras un atasco no recupera con una rafaga`() {
        val limite = LimiteFps(30)
        limite.dibujada(0)
        val tarde = 1_000_000_000L
        assertTrue(limite.dibujada(tarde) > tarde + 25_000_000L)
    }

    @Test
    fun `en una pantalla mas lenta dibuja en cada refresco`() {
        assertEquals(300, dibujar(60, 30).size)
    }
}
