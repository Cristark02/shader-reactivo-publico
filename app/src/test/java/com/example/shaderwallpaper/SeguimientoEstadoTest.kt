package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeguimientoEstadoTest {
    private val avisos = mutableListOf<Pair<EstadoMovil, Long>>()
    private val inicial = EstadoMovil(hour = 9f, battery = 0.5f)
    private val s = SeguimientoEstado(inicial) { estado, ocurrioEn -> avisos += estado to ocurrioEn }

    @Test
    fun `un cambio a la vista se avisa con su hora`() {
        s.mostrar(1000) { it }
        s.cambiar(5000) { it.copy(charging = 1f) }
        assertEquals(listOf(inicial.copy(charging = 1f) to 5000L), avisos)
    }

    @Test
    fun `una lectura igual no avisa`() {
        s.mostrar(1000) { it }
        s.cambiar(5000) { it.copy(battery = 0.5f) }
        s.linterna(5000, "0", false)
        assertTrue(avisos.isEmpty())
    }

    @Test
    fun `lo que se descubre al volver cuenta como ocurrido al ocultarse`() {
        s.mostrar(1000) { it }
        s.ocultar(2000)
        s.mostrar(60_000) { it.copy(dark = 1f, hour = 9.5f) }
        assertEquals(listOf(inicial.copy(dark = 1f, hour = 9.5f) to 2000L), avisos)
    }

    @Test
    fun `el cable enchufado estando oculto cuenta como recien puesto al volver`() {
        s.mostrar(1000) { it }
        s.ocultar(2000)
        s.mostrar(60_000) { it.copy(charging = 1f, hour = 9.5f) }
        assertEquals("lo demás es viejo; el cable, de ahora", listOf(2000L, 60_000L), avisos.map { it.second })

        // Y el motor lo anima
        val motor = MotorEstado()
        motor.cambiar(inicial, 0)
        motor.fotograma(2000)
        avisos.forEach { (estado, cuando) -> motor.cambiar(estado, cuando) }
        val visto = motor.fotograma(60_000)
        assertEquals(0f, visto.charging)
        assertEquals(0f, visto.plugAge)
        assertEquals("la hora no se anima: es un cambio viejo", 9.5f, visto.hour)
    }

    @Test
    fun `mostrar dos veces seguidas no envejece los cambios`() {
        s.mostrar(1000) { it }
        s.mostrar(9000) { it.copy(dark = 1f) }
        assertEquals(9000L, avisos.single().second)
    }

    @Test
    fun `una linterna que ya estaba encendida al empezar no cuenta como recien encendida`() {
        s.mostrar(100_000) { it }
        s.linterna(100_020, "0", true)

        val motor = MotorEstado()
        motor.cambiar(inicial, 100_000)
        motor.fotograma(100_000)
        avisos.forEach { (estado, cuando) -> motor.cambiar(estado, cuando) }
        val visto = motor.fotograma(100_030)
        assertEquals(1f, visto.torch)
        assertEquals(EstadoMovil.SIN_EVENTO, visto.torchAge)
    }

    @Test
    fun `el primer aviso de linterna tras volver usa la hora en que se oculto, el segundo la suya`() {
        s.mostrar(1000) { it }
        s.linterna(1010, "0", false)
        s.ocultar(2000)
        s.mostrar(60_000) { it }
        s.linterna(60_010, "0", true)
        s.linterna(70_000, "0", false)
        assertEquals(listOf(1f to 2000L, 0f to 70_000L), avisos.map { it.first.torch to it.second })
    }

    @Test
    fun `con varios flashes basta uno encendido`() {
        s.mostrar(1000) { it }
        s.linterna(1010, "0", false)
        s.linterna(1010, "1", false)
        s.linterna(3000, "0", true)
        s.linterna(4000, "1", false)
        assertEquals(1f, s.estado.torch)
        s.linterna(5000, "0", false)
        assertEquals(0f, s.estado.torch)
        assertEquals(listOf(3000L, 5000L), avisos.map { it.second })
    }

    @Test
    fun `nivel de bateria`() {
        assertEquals(0.57f, nivelBateria(57, 100))
        assertEquals(0.5f, nivelBateria(100, 200))
        assertEquals(1f, nivelBateria(101, 100))
        assertNull("sin dato", nivelBateria(-1, 100))
        assertNull(nivelBateria(50, 0))
    }

    @Test
    fun `hora con decimales, siempre menor que 24`() {
        assertEquals(0f, horaDecimal(0, 0, 0))
        assertEquals(13.5f, horaDecimal(13, 30, 0))
        assertTrue(horaDecimal(23, 59, 59) < 24f)
    }

    @Test
    fun `el registro nombra solo lo que cambia`() {
        val nuevo = inicial.copy(charging = 1f, battery = 0.57f)
        assertEquals("u_charging 0.0→1.0, u_battery 0.5→0.57", diferencias(inicial, nuevo))
        assertEquals("", diferencias(inicial, inicial))
        assertEquals("la posición del sol no se escribe", "", diferencias(inicial, inicial.copy(sunAlt = 3f, sunAz = 90f, night = 0.2f)))
    }
}
