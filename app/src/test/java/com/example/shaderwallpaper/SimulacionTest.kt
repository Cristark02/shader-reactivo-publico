package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulacionTest {
    // 20 de marzo de 2026, medianoche en Málaga (UTC+1)
    private val medianoche = 1_773_961_200_000L
    private val malaga = Coordenadas(36.7, -4.4)
    private val real = EstadoMovil(dark = 1f, hour = 13f, battery = 0.4f, charging = 1f)
    private val s = Simulacion.desde(real, medianoche, malaga)

    @Test
    fun `empieza como el movil`() {
        val e = s.estado()
        assertEquals(1f, e.dark)
        assertEquals(1f, e.charging)
        assertEquals(0f, e.torch)
        assertEquals(0.4f, e.battery)
        assertEquals(13f, e.hour)
        assertFalse(s.noche)
    }

    @Test
    fun `la hora mueve el sol y la noche a la vez`() {
        assertEquals(52.8f, s.estado().sunAlt, 0.5f)
        val alba = s.copy(hora = 7f).estado()
        assertEquals(-5.1f, alba.sunAlt, 0.5f)
        assertEquals(0.43f, alba.night, 0.05f)
        assertTrue(s.copy(hora = 23f).noche)
    }

    @Test
    fun `el interruptor de noche lleva a una hora que le corresponde`() {
        val noche = s.conNoche(true)
        assertTrue(noche.noche)
        assertEquals(1f, noche.estado().night)
        val dia = noche.conNoche(false)
        assertFalse(dia.noche)
        assertTrue(dia.estado().sunAlt > 50f)
        assertEquals(s.oscuro, dia.oscuro)
    }

    @Test
    fun `bloquear, encender y desbloquear`() {
        assertEquals(0f, s.estado().locked)
        val bloqueado = s.bloquear().encender(5000)
        assertEquals(1f, bloqueado.estado().locked)
        assertEquals(5000L, bloqueado.encendidoEn)
        val libre = bloqueado.desbloquear(7000)
        assertEquals(0f, libre.estado().locked)
        assertEquals(7000L, libre.desbloqueadoEn)
        assertEquals("encender y desbloquear no cambian nada más", s.estado(), libre.estado())
    }

    @Test
    fun `la hora se escribe con dos cifras y no llega a las 24`() {
        assertEquals("07:30", textoHora(7.5f))
        assertEquals("00:00", textoHora(0f))
        assertEquals("23:59", textoHora(Simulacion.HORA_MAXIMA))
    }
}
