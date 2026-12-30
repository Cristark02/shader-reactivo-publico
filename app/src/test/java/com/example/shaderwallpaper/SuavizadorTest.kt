package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SuavizadorTest {
    @Test
    fun `va del principio al final en su duracion y sin pasarse`() {
        val s = Suavizador(0f, duracion = 1.2f)
        s.ir(1f)
        assertEquals(0f, s.valor)
        var anterior = 0f
        repeat(11) {
            s.avanzar(0.1f)
            assertTrue(s.valor > anterior && s.valor < 1f)
            anterior = s.valor
        }
        assertFalse(s.terminado)
        s.avanzar(0.2f)
        assertEquals(1f, s.valor)
        assertTrue(s.terminado)
    }

    @Test
    fun `a mitad de tiempo va por la mitad`() {
        val s = Suavizador(0f, duracion = 0.6f)
        s.ir(1f)
        s.avanzar(0.3f)
        assertEquals(0.5f, s.valor, 1e-5f)
    }

    @Test
    fun `cambiar de idea a medias no da un salto`() {
        val s = Suavizador(0f, duracion = 1f)
        s.ir(1f)
        s.avanzar(0.6f)
        val medio = s.valor
        s.ir(0f)
        assertEquals(medio, s.valor)
        s.avanzar(0.01f)
        assertEquals(medio, s.valor, 0.01f)
        s.avanzar(1f)
        assertEquals(0f, s.valor)
    }

    @Test
    fun `repetir el mismo destino no reinicia la transicion`() {
        val s = Suavizador(0f, duracion = 1f)
        s.ir(1f)
        s.avanzar(0.5f)
        s.ir(1f)
        s.avanzar(0.5f)
        assertEquals(1f, s.valor)
    }

    @Test
    fun `terminar aplica el destino al instante`() {
        val s = Suavizador(0f, duracion = 1f)
        s.ir(1f)
        s.terminar()
        assertEquals(1f, s.valor)
        assertTrue(s.terminado)
    }

    @Test
    fun `la hora cruza la medianoche por el camino corto`() {
        val s = Suavizador(23.9f, duracion = 1f, ciclo = 24f)
        s.ir(0.1f)
        s.avanzar(0.25f)
        assertTrue("${s.valor}", s.valor > 23.9f && s.valor < 24f)
        s.avanzar(0.5f)
        assertTrue("${s.valor}", s.valor >= 0f && s.valor < 0.1f)
        s.avanzar(0.25f)
        assertEquals(0.1f, s.valor)
    }

    @Test
    fun `tambien la cruza hacia atras`() {
        val s = Suavizador(10f, duracion = 1f, ciclo = 360f)
        s.ir(350f)
        s.avanzar(0.75f)
        assertTrue("${s.valor}", s.valor > 350f && s.valor < 360f)
    }
}
