package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AhorroTest {
    private val base = EstadoMovil(hour = 10.1f, battery = 0.5f)

    @Test
    fun `por defecto se para, tambien con un ajuste que no se entiende`() {
        assertEquals(ModoAhorro.PARAR, ModoAhorro.desde(null))
        assertEquals(ModoAhorro.PARAR, ModoAhorro.desde("otro"))
        ModoAhorro.entries.forEach { assertEquals(it, ModoAhorro.desde(it.clave)) }
    }

    @Test
    fun `redibuja con el modo oscuro, el cargador, la linterna y el bloqueo`() {
        for (nuevo in listOf(base.copy(dark = 1f), base.copy(charging = 1f), base.copy(torch = 1f), base.copy(locked = 1f))) {
            val q = Quietud()
            assertTrue(q.cambio(base))
            assertTrue(q.cambio(nuevo))
            assertFalse(q.cambio(nuevo))
            assertTrue(q.cambio(base))
        }
    }

    @Test
    fun `no redibuja con la bateria ni con el sol`() {
        val q = Quietud()
        q.cambio(base)
        assertFalse(q.cambio(base.copy(battery = 0.4f)))
        assertFalse(q.cambio(base.copy(sunAlt = 12f, sunAz = 100f, night = 0.1f)))
    }

    @Test
    fun `con la hora redibuja cada cuarto, 96 veces al dia`() {
        val q = Quietud()
        q.cambio(base.copy(hour = 0f))
        // Un aviso cada 30 s, como el lector, hasta la medianoche siguiente
        val veces = (1..2880).count { q.cambio(base.copy(hour = (it / 120f).mod(24f))) }
        assertEquals(96, veces)
    }

    @Test
    fun `no para hasta que el motor se asienta y pasa el minimo`() {
        val q = Quietud()
        q.despertar(1000)
        assertFalse(q.puedeParar(1000 + Quietud.MINIMO_MS - 1, motorQuieto = true))
        assertFalse(q.puedeParar(9000, motorQuieto = false))
        assertTrue(q.puedeParar(1000 + Quietud.MINIMO_MS, motorQuieto = true))
    }
}
