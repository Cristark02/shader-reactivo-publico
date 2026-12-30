package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RelevoTest {
    private var ahora = 0L
    private var elegidos = 0
    private val relevo = Relevo { _ -> 100f + elegidos++ }

    /** Avanza de imagen en imagen hasta que no queda nada por hacer. Devuelve las franjas dibujadas. */
    private fun acabar(franjas: Int = 4): List<Relevo.Franja> {
        val hechas = mutableListOf<Relevo.Franja>()
        repeat(1000) {
            relevo.fotograma(ahora, franjas)?.let { hechas += it }
            ahora += 20
            if (!relevo.trabajando) return hechas
        }
        error("no acaba nunca")
    }

    @Test
    fun `la primera imagen se dibuja por franjas, entra con un fundido y deja otra preparada`() {
        val primeras = List(4) { relevo.fotograma(ahora, 4)!! }
        assertEquals(listOf(0, 1, 2, 3), primeras.map { it.numero })
        assertEquals(1, primeras.map { it.instante to it.destino }.toSet().size)
        assertNotEquals(relevo.delante, primeras[0].destino) // mientras tanto, la que se ve no se toca

        assertNull(relevo.fotograma(ahora, 4))
        assertEquals(primeras[0].destino, relevo.delante)
        assertEquals(0f, relevo.mezcla(ahora))
        assertEquals(0.5f, relevo.mezcla(ahora + Relevo.FUNDIDO_MS / 2), 0.01f)
        assertEquals(1f, relevo.mezcla(ahora + Relevo.FUNDIDO_MS))

        val segunda = acabar()
        assertEquals(4, segunda.size)
        assertEquals(1 - relevo.delante, segunda[0].destino)
        assertNotEquals(primeras[0].instante, segunda[0].instante)
    }

    @Test
    fun `durante el fundido no se dibuja encima de ninguna de las dos`() {
        repeat(5) { relevo.fotograma(ahora, 4) }
        repeat(10) {
            ahora += 20
            assertNull(relevo.fotograma(ahora, 4))
        }
    }

    @Test
    fun `al desbloquear cambia al momento y luego prepara la siguiente`() {
        acabar()
        val antes = relevo.delante
        relevo.pedir(animar = true)
        assertNull(relevo.fotograma(ahora, 4))
        assertEquals(1 - antes, relevo.delante)
        assertEquals(0f, relevo.mezcla(ahora))
        assertEquals(4, acabar().size)
    }

    @Test
    fun `un desbloqueo antiguo cambia sin fundido`() {
        acabar()
        val antes = relevo.delante
        relevo.pedir(animar = false)
        relevo.fotograma(ahora, 4)
        assertEquals(1 - antes, relevo.delante)
        assertEquals(1f, relevo.mezcla(ahora))
    }

    @Test
    fun `desbloquear con la siguiente a medias espera a que este entera`() {
        acabar()
        relevo.pedir(animar = true)
        relevo.fotograma(ahora, 4)
        ahora += Relevo.FUNDIDO_MS
        relevo.fotograma(ahora, 4)
        val antes = relevo.delante
        relevo.pedir(animar = true)
        repeat(3) {
            relevo.fotograma(ahora, 4)
            assertEquals(antes, relevo.delante)
        }
        relevo.fotograma(ahora, 4)
        assertEquals(1 - antes, relevo.delante)
    }

    @Test
    fun `al perderse las imagenes se rehace la que se veia`() {
        acabar()
        val visto = relevo.instante
        relevo.reiniciar()
        assertTrue(relevo.trabajando)
        assertEquals(visto, relevo.fotograma(ahora, 4)!!.instante)
        acabar()
        assertEquals(visto, relevo.instante)
        assertFalse(relevo.trabajando)
    }

    @Test
    fun `los cristales al azar esquivan los instantes sosos y varian`() {
        val azar = Random(1)
        val varios = List(500) { instanteAlAzar(azar) }
        varios.forEach {
            assertTrue("$it", it in 0f..260f)
            // Cada 4π segundos el original se queda en unas pocas cápsulas lisas
            val vuelta = it % CICLO_FORMA
            assertTrue("$it", vuelta in 1.2f..(CICLO_FORMA - 1.2f))
        }
        assertTrue(varios.toSet().size > 450)
    }

    @Test
    fun `dos cristales seguidos nunca se parecen`() {
        val azar = Random(2)
        var anterior = 5f
        repeat(500) {
            val nuevo = instanteAlAzar(azar, anterior)
            val salto = kotlin.math.abs(nuevo - anterior)
            assertTrue("$anterior $nuevo", minOf(salto, 260f - salto) >= 15f)
            anterior = nuevo
        }
    }
}
