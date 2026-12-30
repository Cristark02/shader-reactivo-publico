package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotorEstadoTest {
    private val reposo = EstadoMovil.REPOSO
    private var ahora = 50_000L

    /** Un motor que ya conoce el estado inicial y ha dibujado un fotograma. */
    private fun motor(inicial: EstadoMovil = reposo) = MotorEstado().apply {
        cambiar(inicial, ahora)
        fotograma(ahora)
    }

    /** Dibuja a 50 fotogramas por segundo y devuelve el último estado. */
    private fun MotorEstado.correr(ms: Long, ritmo: Float = 1f): EstadoMovil {
        var e = reposo
        repeat((ms / 20).toInt()) {
            ahora += 20
            e = fotograma(ahora) { ritmo }
        }
        return e
    }

    @Test
    fun `en reposo entrega exactamente los valores de reposo`() {
        assertEquals(reposo, MotorEstado().fotograma(ahora))
        assertEquals(reposo, motor().correr(5000))
    }

    @Test
    fun `el primer estado conocido se aplica al instante y no cuenta como enchufar`() {
        val m = MotorEstado()
        m.fotograma(ahora)
        m.cambiar(reposo.copy(dark = 1f, charging = 1f, torch = 1f), ahora)
        val e = m.fotograma(ahora + 20)
        assertEquals(reposo.copy(dark = 1f, charging = 1f, torch = 1f), e)
        assertFalse(m.enTransicion)
    }

    @Test
    fun `al enchufar hay un efecto en marcha hasta que se apaga el estallido`() {
        val m = motor()
        assertFalse(m.efectoEnMarcha)
        m.cambiar(reposo.copy(charging = 1f), ahora)
        m.correr(1000)
        assertFalse(m.enTransicion)
        assertTrue(m.efectoEnMarcha)
        val ultimo = m.correr(1500)
        assertFalse(m.efectoEnMarcha)
        assertTrue(ultimo.plugAge > 2f)
    }

    @Test
    fun `arrancar ya enchufado no pone en marcha ningún efecto`() {
        val m = motor(reposo.copy(charging = 1f))
        assertFalse(m.efectoEnMarcha)
    }

    @Test
    fun `cada valor tarda lo suyo`() {
        fun comprobar(ms: Long, destino: EstadoMovil, leer: (EstadoMovil) -> Float) {
            val m = motor()
            m.cambiar(destino, ahora)
            assertEquals(0f, leer(m.correr(20)))
            assertEquals(0.5f, leer(m.correr(ms / 2 / 20 * 20)), 0.06f)
            assertTrue(m.enTransicion)
            assertEquals(1f, leer(m.correr(ms / 2 + 40)))
            assertFalse(m.enTransicion)
        }
        comprobar(1200, reposo.copy(dark = 1f)) { it.dark }
        comprobar(600, reposo.copy(charging = 1f)) { it.charging }
        comprobar(300, reposo.copy(torch = 1f)) { it.torch }
    }

    @Test
    fun `un cambio no reinicia las transiciones de los demas`() {
        val m = motor()
        m.cambiar(reposo.copy(dark = 1f), ahora)
        m.correr(1000)
        m.cambiar(reposo.copy(dark = 1f, torch = 1f), ahora)
        assertEquals(1f, m.correr(260).dark)
    }

    @Test
    fun `lo que cambio oculto hace mas de 3 s se aplica al instante`() {
        val m = motor()
        m.cambiar(reposo.copy(dark = 1f, charging = 1f), ahora + 10_000)
        ahora += 13_500
        val e = m.fotograma(ahora)
        assertEquals(1f, e.dark)
        assertEquals(1f, e.charging)
        assertEquals(3.5f, e.plugAge, 1e-3f)
    }

    @Test
    fun `lo que cambio oculto hace menos de 3 s se ve entero desde el primer fotograma`() {
        val m = motor()
        m.cambiar(reposo.copy(charging = 1f), ahora + 10_000)
        ahora += 12_000
        val e = m.fotograma(ahora)
        assertEquals(0f, e.charging)
        assertEquals(0f, e.plugAge)
        assertEquals(0.5f, m.correr(300).charging, 0.01f)
        assertEquals(1f, m.correr(320).charging)
    }

    @Test
    fun `una transicion cortada por una pausa larga aparece terminada`() {
        val m = motor()
        m.cambiar(reposo.copy(dark = 1f), ahora)
        m.correr(400)
        ahora += 60_000
        assertEquals(1f, m.fotograma(ahora).dark)
    }

    @Test
    fun `la edad cuenta desde que se enchufa y desaparece al desenchufar sin corte brusco`() {
        val m = motor()
        m.cambiar(reposo.copy(charging = 1f), ahora)
        assertEquals(2f, m.correr(2020).plugAge, 1e-3f)
        m.cambiar(reposo, ahora)
        val saliendo = m.correr(300)
        assertTrue(saliendo.charging > 0f)
        assertEquals(2.3f, saliendo.plugAge, 1e-3f)
        val fuera = m.correr(400)
        assertEquals(0f, fuera.charging)
        assertEquals(EstadoMovil.SIN_EVENTO, fuera.plugAge)
    }

    @Test
    fun `volver a encender la linterna empieza la edad de cero`() {
        val m = motor()
        m.cambiar(reposo.copy(torch = 1f), ahora)
        m.correr(2000)
        m.cambiar(reposo, ahora)
        m.correr(100)
        m.cambiar(reposo.copy(torch = 1f), ahora)
        assertEquals(0f, m.correr(20).torchAge)
    }

    @Test
    fun `la edad no pasa de mil`() {
        val m = motor()
        m.cambiar(reposo.copy(charging = 1f), ahora)
        m.correr(100)
        ahora += 5_000_000
        assertEquals(EstadoMovil.SIN_EVENTO, m.fotograma(ahora).plugAge)
    }

    @Test
    fun `la fase avanza como el reloj a ritmo 1`() {
        val m = motor()
        m.correr(10_000)
        assertEquals(10f, m.fase, 1e-3f)
    }

    @Test
    fun `cambiar el ritmo cambia la velocidad sin que la fase salte`() {
        val m = motor()
        m.correr(10_000)
        m.correr(20, ritmo = 3f)
        assertEquals(10.06f, m.fase, 1e-3f)
        m.correr(980, ritmo = 3f)
        assertEquals(13f, m.fase, 1e-3f)
        m.correr(1000, ritmo = 0f)
        assertEquals(13f, m.fase, 1e-3f)
    }

    @Test
    fun `el ritmo recibe el estado ya suavizado de ese fotograma`() {
        val m = motor(reposo.copy(dark = 1f))
        var visto = -1f
        m.fotograma(ahora + 20) { visto = it.dark; 1f }
        assertEquals(1f, visto)
    }

    @Test
    fun `tras una pausa la fase sigue donde estaba`() {
        val m = motor()
        m.correr(5000)
        ahora += 3_600_000
        m.fotograma(ahora)
        assertTrue("${m.fase}", m.fase in 5f..(5f + MotorEstado.DT_MAXIMO + 1e-3f))
    }

    @Test
    fun `un reloj que retrocede no mueve la fase`() {
        val m = motor()
        m.correr(1000)
        m.fotograma(ahora - 500)
        assertEquals(1f, m.fase, 1e-3f)
    }

    // --- Interruptores ---

    @Test
    fun `lo fijado no sigue al movil y lo demas si`() {
        val m = motor()
        m.fijar(mapOf("u_dark" to 0f, "u_battery" to 1f), ahora, animar = true)
        m.cambiar(reposo.copy(dark = 1f, battery = 0.2f, torch = 1f), ahora)
        assertEquals(1f, m.correr(2000).torch)
        val e = m.correr(20)
        assertEquals(0f, e.dark)
        assertEquals(1f, e.battery)
    }

    @Test
    fun `apagar y encender una reaccion a la vista se anima, aunque el cambio del movil sea viejo`() {
        val m = motor(reposo.copy(dark = 1f))
        m.correr(10_000)
        m.fijar(mapOf("u_dark" to 0f), ahora, animar = true)
        assertTrue(m.correr(600).dark in 0.3f..0.7f)
        assertEquals(0f, m.correr(700).dark)
        m.fijar(emptyMap(), ahora, animar = true)
        assertTrue(m.correr(600).dark in 0.3f..0.7f)
        assertEquals(1f, m.correr(700).dark)
    }

    @Test
    fun `cargar un shader con una reaccion apagada no se anima`() {
        val m = motor(reposo.copy(dark = 1f))
        m.correr(10_000)
        m.fijar(mapOf("u_dark" to 0f), ahora, animar = false)
        assertEquals(0f, m.correr(20).dark)
    }

    @Test
    fun `con el cargador apagado enchufar no cuenta, y al encenderlo empieza de cero`() {
        val m = motor()
        m.fijar(mapOf("u_charging" to 0f, "u_plug_age" to EstadoMovil.SIN_EVENTO), ahora, animar = true)
        m.cambiar(reposo.copy(charging = 1f), ahora)
        val e = m.correr(1000)
        assertEquals(0f, e.charging)
        assertEquals(EstadoMovil.SIN_EVENTO, e.plugAge)
        assertFalse(m.efectoEnMarcha)
        m.fijar(emptyMap(), ahora, animar = true)
        assertEquals(1f, m.correr(1020).plugAge, 1e-3f)
    }

    @Test
    fun `puede arrancar con la animacion ya empezada`() {
        val m = MotorEstado(faseInicial = 12f)
        m.fotograma(ahora)
        assertEquals(12f, m.fase, 1e-3f)
        m.fotograma(ahora + 100)
        assertEquals(12.1f, m.fase, 1e-3f)
    }

    @Test
    fun `con la linterna encendida la edad no se para nunca`() {
        val m = motor()
        m.cambiar(reposo.copy(torch = 1f), ahora)
        m.correr(20)
        val inicio = ahora
        ahora += 7_200_000
        assertEquals((ahora - inicio) / 1000f, m.fotograma(ahora).torchAge, 0.01f)
        assertEquals(7201f, m.correr(1000).torchAge, 0.01f)
        m.cambiar(reposo, ahora)
        assertEquals(EstadoMovil.SIN_EVENTO, m.correr(1000).torchAge)
    }

    // --- Ahorro de batería ---

    @Test
    fun `al detenerla se frena poco a poco y se queda quieta`() {
        val m = motor()
        m.correr(5000)
        m.detenida = true
        m.correr(20)
        val antes = m.fase
        m.correr(300)
        assertTrue("al principio casi no frena", m.fase - antes > 0.2f)
        assertFalse(m.quieto)
        m.correr(1300)
        assertTrue(m.quieto)
        val parada = m.fase
        m.correr(2000)
        assertEquals(parada, m.fase)
    }

    @Test
    fun `al seguir continua donde estaba, aunque no se haya dibujado en una hora`() {
        val m = motor()
        m.detenida = true
        m.correr(2000)
        val parada = m.fase
        ahora += 3_600_000
        m.detenida = false
        m.fotograma(ahora)
        assertEquals(parada, m.fase, 1e-3f)
        assertFalse(m.quieto)
        m.correr(1600)
        val antes = m.fase
        m.correr(1000)
        assertEquals("vuelve a su ritmo", 1f, m.fase - antes, 1e-2f)
    }

    @Test
    fun `parada, un cambio del movil se anima hasta el final`() {
        val m = motor()
        m.detenida = true
        m.correr(2000)
        ahora += 600_000
        m.cambiar(reposo.copy(dark = 1f), ahora)
        assertTrue(m.correr(600).dark in 0.3f..0.7f)
        assertFalse(m.quieto)
        assertEquals(1f, m.correr(700).dark)
        assertTrue(m.quieto)
    }

    @Test
    fun `parada, al enchufar no esta quieto hasta que acaba el estallido`() {
        val m = motor()
        m.detenida = true
        m.correr(2000)
        m.cambiar(reposo.copy(charging = 1f), ahora)
        m.correr(1500)
        assertFalse(m.quieto)
        m.correr(1000)
        assertTrue(m.quieto)
    }

    @Test
    fun `parada, los efectos de la linterna se paran y siguen por donde iban`() {
        val m = motor()
        m.cambiar(reposo.copy(torch = 1f), ahora)
        m.correr(5000)
        m.detenida = true
        val parada = m.correr(2000).torchAge
        ahora += 900_000
        assertEquals(parada, m.fotograma(ahora).torchAge, 0.02f)
        m.detenida = false
        assertTrue(m.correr(1000).torchAge in parada..parada + 1f)
    }
}
