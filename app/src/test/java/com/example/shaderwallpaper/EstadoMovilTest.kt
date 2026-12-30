package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EstadoMovilTest {
    @Test
    fun `en reposo no reacciona a nada y el sol esta alto`() {
        val r = EstadoMovil.REPOSO.uniforms()
        listOf("u_dark", "u_night", "u_charging", "u_torch", "u_locked").forEach { assertEquals(it, 0f, r[it]) }
        listOf("u_plug_age", "u_torch_age", "u_wake_age", "u_unlock_age").forEach { assertEquals(it, 1000f, r[it]) }
        assertTrue(r.getValue("u_sun_alt") > 30f)
        assertEquals(13, r.size)
    }

    @Test
    fun `cada nombre de uniform lleva su propio valor, a la ida y a la vuelta`() {
        val distintos = EstadoMovil.UNIFORMS.keys.withIndex().associate { (i, k) -> k to i + 1f }
        val e = EstadoMovil.desde(distintos)
        assertEquals(distintos, e.uniforms())
        assertEquals(distintos["u_dark"], e.dark)
        assertEquals(distintos["u_sun_az"], e.sunAz)
        assertEquals(distintos["u_torch_age"], e.torchAge)
        assertEquals(distintos["u_unlock_age"], e.unlockAge)
    }

    @Test
    fun `lo que falta queda en reposo`() {
        assertEquals(EstadoMovil.REPOSO.copy(night = 1f), EstadoMovil.desde(mapOf("u_night" to 1f)))
    }
}
