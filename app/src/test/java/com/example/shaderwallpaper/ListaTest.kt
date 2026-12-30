package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.GregorianCalendar
import java.util.TimeZone
import kotlin.random.Random

class ListaTest {
    private val madrid = TimeZone.getTimeZone("Europe/Madrid")

    private fun ms(a: Int, m: Int, d: Int, h: Int = 12, min: Int = 0, zona: TimeZone = madrid) =
        GregorianCalendar(zona).apply { clear(); set(a, m - 1, d, h, min) }.timeInMillis

    private fun dia(a: Int, m: Int, d: Int, h: Int = 12, min: Int = 0) = diaDe(ms(a, m, d, h, min), madrid)

    private val hoy = dia(2026, 12, 30) // miércoles
    private val todos: (String) -> Boolean = { true }
    private fun lista(vararg ids: String, cada: Cadencia = Cadencia.DIA, azar: Boolean = false) =
        ListaFondos(ids = ids.toList(), cada = cada, azar = azar).activar(ids.first(), hoy)

    // --- Fechas ---

    @Test
    fun `cambia a las 00 00, no antes`() {
        val l = lista("a", "b")
        assertFalse(l.toca(dia(2026, 12, 30, 23, 59)))
        assertTrue(l.toca(dia(2026, 12, 31, 0, 0)))
    }

    @Test
    fun `semanal, los lunes, tambien al cambiar de anyo`() {
        val l = lista("a", "b", cada = Cadencia.SEMANA)
        assertEquals(dia(2026, 12, 28), l.periodo)
        assertFalse(l.toca(dia(2027, 1, 1)))
        assertFalse(l.toca(dia(2027, 1, 3, 23, 59)))
        assertTrue(l.toca(dia(2027, 1, 4, 0, 0)))
        assertEquals(dia(2027, 1, 4), Cadencia.SEMANA.proximo(hoy))
    }

    @Test
    fun `mensual, el dia 1, con meses cortos y cambio de anyo`() {
        val l = lista("a", "b", cada = Cadencia.MES)
        assertFalse(l.toca(dia(2026, 12, 31, 23, 59)))
        assertTrue(l.toca(dia(2027, 1, 1, 0, 0)))
        assertEquals(dia(2027, 1, 1), Cadencia.MES.proximo(hoy))
        assertEquals(dia(2027, 3, 1), Cadencia.MES.proximo(dia(2027, 2, 1)))
        assertEquals(dia(2028, 3, 1), Cadencia.MES.proximo(dia(2028, 2, 29)))
        assertEquals(dia(2027, 2, 1), Cadencia.MES.proximo(dia(2027, 1, 31)))
    }

    @Test
    fun `el cambio de hora no adelanta ni retrasa el cambio de dia`() {
        // 28 de marzo de 2027, de 23 horas; 31 de octubre, de 25
        for ((m, d) in listOf(3 to 28, 10 to 31)) {
            val ese = dia(2027, m, d, 0, 0)
            for (h in 0..23) assertEquals("$m-$d a las $h", ese, dia(2027, m, d, h, 59))
            assertEquals(ese - 1, dia(2027, m, d - 1, 23, 59))
            assertEquals(ese + 1, diaDe(ms(2027, m, d, 23, 59) + 60_000, madrid))
        }
    }

    @Test
    fun `viajar al oeste no es un cambio, pero un reloj que estaba en el futuro si`() {
        val l = lista("a", "b")
        assertFalse(l.toca(hoy - 1))
        assertTrue(l.toca(hoy - 2))
        val noche = ms(2026, 12, 30, 1)
        assertEquals(hoy, diaDe(noche, madrid))
        assertEquals(hoy - 1, diaDe(noche, TimeZone.getTimeZone("America/New_York")))
    }

    @Test
    fun `tras dias apagado se pone al dia una sola vez`() {
        val l = lista("a", "b", "c")
        assertTrue(l.toca(hoy + 5))
        val nueva = l.avanzar(hoy + 5, todos)!!
        assertEquals("b", nueva.ultimo)
        assertFalse(nueva.toca(hoy + 5))
        assertTrue(nueva.toca(hoy + 6))
    }

    // --- Orden ---

    private fun ListaFondos.vueltas(n: Int, vale: (String) -> Boolean = todos): List<String> {
        var l = this
        return List(n) { l = l.avanzar(hoy, vale, Random(7L + it))!!; l.ultimo!! }
    }

    @Test
    fun `en orden y vuelta a empezar`() =
        assertEquals(listOf("b", "c", "a", "b"), lista("a", "b", "c").vueltas(4))

    @Test
    fun `al azar no repite hasta que han salido todos`() {
        val ids = listOf("a", "b", "c", "d", "e")
        for (semilla in 0..200) {
            val suerte = Random(semilla)
            var l = ListaFondos(ids = ids, azar = true).activar("fuera", hoy)
            val salen = List(15) { l = l.avanzar(hoy, todos, suerte)!!; l.ultimo!! }
            salen.chunked(5).forEach { assertEquals(ids.toSet(), it.toSet()) }
            assertTrue("$salen", salen.zipWithNext().all { (x, y) -> x != y })
        }
    }

    @Test
    fun `se salta los que fallan, en los dos ordenes`() {
        val sinB: (String) -> Boolean = { it != "b" }
        assertEquals(listOf("c", "a", "c"), lista("a", "b", "c").vueltas(3, sinB))
        assertFalse("b" in lista("a", "b", "c", azar = true).vueltas(20, sinB))
        assertNull(lista("a", "b").avanzar(hoy, { false }))
        assertNull(lista("a", "b", azar = true).avanzar(hoy, { false }))
    }

    @Test
    fun `si falla el que se ve, no espera al dia siguiente`() {
        assertFalse(lista("a", "b").toca(hoy))
        assertTrue(lista("a", "b").toca(hoy, fallaElPuesto = true))
    }

    @Test
    fun `con uno solo, se queda ese`() {
        assertEquals(listOf("a", "a"), lista("a").vueltas(2))
        assertEquals(listOf("a", "a"), lista("a", azar = true).vueltas(2))
    }

    // --- Cambios en la lista ---

    @Test
    fun `marcar conserva el orden, anyade al final y quita lo desmarcado`() {
        val l = lista("a", "b", "c").mover("c", -1)
        assertEquals(listOf("a", "c", "b"), l.ids)
        assertEquals(listOf("c", "b", "z", "y"), l.conMarcados(listOf("z", "b", "y", "c", "z")).ids)
        assertEquals(l, l.mover("a", -1))
        assertEquals(l, l.mover("b", 1))
        assertEquals(l, l.mover("nada", 1))
    }

    @Test
    fun `al quitar el que se ve, sigue el que iba detras`() {
        val l = lista("a", "b", "c").avanzar(hoy, todos)!!
        assertEquals("c", l.quitar("b").avanzar(hoy, todos)!!.ultimo)
        assertEquals("b", lista("a", "b", "c").quitar("a").avanzar(hoy, todos)!!.ultimo)
        assertFalse(lista("a").quitar("a").activa)
        assertFalse(lista("a").elegidoAMano("x").quitar("a").pausadaAMano)
    }

    @Test
    fun `elegir otro a mano la pausa, y retocar el que toca no`() {
        val l = lista("a", "b")
        assertTrue(l.elegidoAMano("a").activa)
        val pausada = l.elegidoAMano("b")
        assertFalse(pausada.activa)
        assertTrue(pausada.pausadaAMano)
        assertFalse(pausada.toca(hoy + 10))
        assertEquals(ListaFondos(), ListaFondos().elegidoAMano("b"))
        // Al volver a activarla, sigue desde el que haya
        val otra = pausada.activar("b", hoy)
        assertFalse(otra.pausadaAMano)
        assertFalse(otra.toca(hoy))
        assertEquals("a", otra.avanzar(hoy, todos)!!.ultimo)
    }

    @Test
    fun `activarla con un fondo de fuera cambia al encender y sigue donde iba`() {
        val l = lista("a", "b", "c").avanzar(hoy, todos)!!.elegidoAMano("fuera").activar("fuera", hoy)
        assertTrue(l.toca(hoy))
        assertEquals("c", l.avanzar(hoy, todos)!!.ultimo)
        assertFalse(ListaFondos().activar("a", hoy).activa)
    }

    @Test
    fun `cambiar la cadencia no cambia el fondo de hoy`() {
        val l = lista("a", "b", cada = Cadencia.MES).conCadencia(Cadencia.DIA, hoy)
        assertFalse(l.toca(hoy))
        assertTrue(l.toca(hoy + 1))
    }

    @Test
    fun `se guarda y se lee igual`() {
        val l = lista("a", "b", cada = Cadencia.SEMANA, azar = true)
        for (caso in listOf(l, l.elegidoAMano("b"), ListaFondos())) {
            assertEquals(caso, ListaFondos.desde(caso.aTexto()))
        }
        for (roto in listOf(null, "", "{", "[]", """{"periodo": "x"}""")) {
            assertEquals(ListaFondos(), ListaFondos.desde(roto))
        }
    }
}
