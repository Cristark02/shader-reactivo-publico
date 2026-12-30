package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.TimeZone

class SolTest {
    private val malaga = Coordenadas(36.72, -4.42)

    private fun utc(texto: String): Long = SimpleDateFormat("yyyy-MM-dd HH:mm").run {
        timeZone = TimeZone.getTimeZone("UTC")
        parse(texto)!!.time
    }

    /** El minuto del día (UTC) en que el sol está más alto. */
    private fun mediodia(dia: String, lugar: Coordenadas): Long =
        (0 until 1440).map { utc("$dia 00:00") + it * 60_000L }.maxBy { posicionSol(it, lugar).altura }

    private fun comprobarMediodia(dia: String, altura: Float, horaUtc: String) {
        val cuando = mediodia(dia, malaga)
        val sol = posicionSol(cuando, malaga)
        assertEquals("altura el $dia", altura, sol.altura, 0.3f)
        assertEquals("al sur el $dia", 180f, sol.direccion, 1f)
        assertEquals("hora el $dia", utc("$dia $horaUtc").toDouble(), cuando.toDouble(), 2 * 60_000.0)
    }

    // Altura = 90 - latitud + declinación. Hora = 12:00 + 17 min 41 s por longitud - ecuación del tiempo
    @Test fun `mediodia en el solsticio de verano`() = comprobarMediodia("2026-06-21", 76.7f, "12:20")
    @Test fun `mediodia en el solsticio de invierno`() = comprobarMediodia("2026-12-21", 29.8f, "12:16")
    @Test fun `mediodia en el equinoccio de primavera`() = comprobarMediodia("2026-03-20", 53.2f, "12:25")
    @Test fun `mediodia en el equinoccio de otono`() = comprobarMediodia("2026-09-23", 53.2f, "12:10")

    @Test
    fun `sale por el este y se pone por el oeste`() {
        val manana = posicionSol(utc("2026-03-20 06:26"), malaga)
        val tarde = posicionSol(utc("2026-03-20 18:26"), malaga)
        assertEquals(90f, manana.direccion, 2f)
        assertEquals(270f, tarde.direccion, 2f)
        assertEquals(0f, manana.altura, 2f)
        assertEquals(0f, tarde.altura, 2f)
    }

    @Test
    fun `a medianoche de verano queda bajo el horizonte y al norte`() {
        val sol = posicionSol(utc("2026-06-21 00:20"), malaga)
        assertEquals(-29.8f, sol.altura, 0.3f)
        assertTrue("direccion ${sol.direccion}", sol.direccion < 2f || sol.direccion > 358f)
    }

    @Test
    fun `en el hemisferio sur el mediodia mira al norte`() {
        val sidney = Coordenadas(-33.9, 151.2)
        val sol = posicionSol(utc("2026-12-21 01:53"), sidney)
        assertEquals(79.5f, sol.altura, 0.5f)
        assertTrue("direccion ${sol.direccion}", sol.direccion < 5f || sol.direccion > 355f)
    }

    @Test
    fun `siempre dentro de los rangos, tambien en los polos`() {
        for (latitud in listOf(-90.0, -45.0, 0.0, 45.0, 90.0)) for (hora in 0 until 24 * 365 step 7) {
            val sol = posicionSol(utc("2026-01-01 00:00") + hora * 3_600_000L, Coordenadas(latitud, 179.9))
            assertTrue("$sol", sol.altura in -90f..90f && sol.direccion >= 0f && sol.direccion < 360f)
        }
    }

    @Test
    fun `la noche entra entre 0 y -12 grados`() {
        assertEquals(0f, noche(60f))
        assertEquals(0f, noche(0f))
        assertEquals(0.5f, noche(-6f))
        assertEquals(1f, noche(-12f))
        assertEquals(1f, noche(-60f))
    }

    @Test
    fun `al estado llegan los tres valores y no se toca lo demas`() {
        val antes = EstadoMovil(dark = 1f, battery = 0.4f, hour = 23f)
        val despues = antes.conSol(utc("2026-06-21 00:20"), malaga)
        assertEquals(1f, despues.night)
        assertEquals(-29.8f, despues.sunAlt, 0.3f)
        assertEquals(antes, despues.copy(night = antes.night, sunAlt = antes.sunAlt, sunAz = antes.sunAz))
    }

    @Test
    fun `sin permiso, latitud 40 y la longitud del huso`() {
        assertEquals(Coordenadas(40.0, 15.0), coordenadasPorHuso(3_600_000))
        assertEquals(Coordenadas(40.0, 0.0), coordenadasPorHuso(0))
        assertEquals(Coordenadas(40.0, -75.0), coordenadasPorHuso(-5 * 3_600_000))
        assertEquals("India, y media", Coordenadas(40.0, 82.5), coordenadasPorHuso(5 * 3_600_000 + 1_800_000))
        assertEquals("Kiribati, +14, da la vuelta", Coordenadas(40.0, -150.0), coordenadasPorHuso(14 * 3_600_000))
    }

    @Test
    fun `se redondea a un decimal`() {
        assertEquals(Coordenadas(36.7, -4.4), Coordenadas(36.7213, -4.4214).redondeadas())
        assertEquals(Coordenadas(-33.9, 151.2), Coordenadas(-33.8688, 151.2093).redondeadas())
    }

    @Test
    fun `lo guardado se lee igual y lo estropeado se descarta`() {
        val lugar = Coordenadas(36.7, -4.4)
        assertEquals(lugar, Coordenadas.desdeTexto(lugar.aTexto()))
        for (malo in listOf(null, "", "36.7", "a;b", "NaN;0", "91;0", "0;181", "1;2;3")) {
            assertNull("$malo", Coordenadas.desdeTexto(malo))
        }
    }

    @Test
    fun `sin permiso, la ciudad de la zona horaria`() {
        assertEquals(Coordenadas(40.4, -3.7), coordenadasPorZona("Europe/Madrid", 3_600_000))
        assertEquals(Coordenadas(-33.9, 151.2), coordenadasPorZona("Australia/Sydney", 36_000_000))
        assertEquals("nombre antiguo", ZONAS["Asia/Kolkata"], ZONAS["Asia/Calcutta"])
    }

    @Test
    fun `una zona fuera de la tabla se deduce del huso`() {
        assertEquals(coordenadasPorHuso(3_600_000), coordenadasPorZona("Etc/GMT-1", 3_600_000))
        assertEquals(coordenadasPorHuso(-18_000_000), coordenadasPorZona("", -18_000_000))
    }

    @Test
    fun `la tabla cuadra con los husos`() {
        ZONAS.forEach { (zona, lugar) ->
            assertTrue("no existe $zona", zona in TimeZone.getAvailableIDs())
            val delHuso = coordenadasPorHuso(TimeZone.getTimeZone(zona).rawOffset).longitud
            // China, España o Argentina van con más de una hora de diferencia; más de tres, errata
            assertTrue("$zona $lugar", kotlin.math.abs(lugar.longitud - delHuso) < 45)
            assertEquals(lugar, lugar.redondeadas())
        }
    }

    @Test
    fun `en Malaga, sin permiso, el sol se desvia menos de 10 minutos a mediodia`() {
        val zona = coordenadasPorZona("Europe/Madrid", 3_600_000)
        val desvio = mediodia("2026-03-20", zona) - mediodia("2026-03-20", malaga)
        assertTrue("$desvio ms", kotlin.math.abs(desvio) < 10 * 60_000)
    }
}
