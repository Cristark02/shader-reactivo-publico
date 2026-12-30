package com.example.shaderwallpaper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BloqueoTest {
    private val reposo = EstadoMovil.REPOSO
    private val sucesos = mutableListOf<Pair<Suceso, Long>>()
    private val bloqueos = mutableListOf<Pair<Boolean, Long>>()

    private fun seguimiento(bloqueado: Boolean = false) = SeguimientoBloqueo(
        bloqueado,
        alBloquear = { b, cuando -> bloqueos += b to cuando },
        alSuceder = { s, cuando -> sucesos += s to cuando }
    )

    // --- Avisos del móvil ---

    @Test
    fun `encender, ver el bloqueo y desbloquear`() {
        val s = seguimiento().apply { mostrar(0, false, true) }
        s.ocultar()
        s.pantallaApagada(1000, false) // el bloqueo aún no está puesto
        s.pantallaEncendida(9000, true)
        s.mostrar(9050, true, true)
        s.usuarioPresente(12_000, true)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L, Suceso.DESBLOQUEO to 12_000L), sucesos)
        assertEquals(listOf(true to 9000L, false to 12_000L), bloqueos)
    }

    @Test
    fun `los avisos que llegan con el fondo ya a la vista no se cuentan otra vez`() {
        val s = seguimiento().apply { mostrar(0, false, true) }
        s.ocultar()
        s.pantallaApagada(1000, true)
        s.mostrar(9000, true, true)
        s.pantallaEncendida(9400, true)
        s.ocultar()
        s.mostrar(12_000, false, true) // se ve el inicio antes de que llegue el aviso
        s.usuarioPresente(12_300, true)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L, Suceso.DESBLOQUEO to 12_000L), sucesos)
    }

    @Test
    fun `huella directa sin haber visto nunca el bloqueo`() {
        val s = seguimiento().apply { mostrar(0, false, true) }
        s.ocultar()
        s.pantallaApagada(1000, false)
        s.mostrar(9000, false, true)
        s.pantallaEncendida(9100, false)
        s.usuarioPresente(9200, true)
        s.usuarioPresente(9300, true)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L, Suceso.DESBLOQUEO to 9000L), sucesos)
        assertTrue(bloqueos.isEmpty())
    }

    @Test
    fun `sin bloqueo solo hay encendido, aunque Android avise de que hay alguien`() {
        val s = seguimiento().apply { mostrar(0, false, true) }
        s.ocultar()
        s.pantallaApagada(1000, false)
        s.usuarioPresente(8990, false)
        s.pantallaEncendida(9000, false)
        s.mostrar(9050, false, false)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L), sucesos)
        assertTrue(bloqueos.isEmpty())
    }

    @Test
    fun `sin clave pero con pantalla de bloqueo, deslizar es desbloquear`() {
        val s = seguimiento()
        s.pantallaApagada(1000, false)
        s.pantallaEncendida(9000, true)
        s.usuarioPresente(10_000, false)
        assertEquals(Suceso.DESBLOQUEO to 10_000L, sucesos.last())
    }

    @Test
    fun `encender y apagar sin desbloquear`() {
        val s = seguimiento()
        repeat(3) {
            s.pantallaApagada(it * 10_000L, true)
            s.pantallaEncendida(it * 10_000L + 5000, true)
            s.mostrar(it * 10_000L + 5050, true, true)
            s.ocultar()
        }
        assertEquals(List(3) { Suceso.ENCENDIDO to it * 10_000L + 5000 }, sucesos)
        assertEquals(listOf(true to 0L), bloqueos)
    }

    @Test
    fun `volver de una app no es encender ni desbloquear`() {
        val s = seguimiento()
        s.mostrar(0, false, true)
        s.ocultar()
        s.mostrar(5000, false, true)
        assertTrue(sucesos.isEmpty())
    }

    @Test
    fun `si se pierde el aviso de desbloqueo, basta con ver que ya no esta bloqueado`() {
        val s = seguimiento(bloqueado = true)
        s.mostrar(4000, false, true)
        s.ocultar()
        s.mostrar(8000, false, true)
        assertEquals(listOf(Suceso.DESBLOQUEO to 4000L), sucesos)
        assertFalse(s.bloqueado)
    }

    @Test
    fun `con dos fondos, cada uno cuenta lo suyo una vez`() {
        val bloqueo = seguimiento()
        val visto = mutableListOf<Pair<Suceso, Long>>()
        val inicio = SeguimientoBloqueo(false, { _, _ -> }, { s, cuando -> visto += s to cuando })
        inicio.mostrar(0, false, true)
        inicio.ocultar()
        for (s in listOf(bloqueo, inicio)) s.pantallaApagada(1000, true)
        bloqueo.mostrar(9000, true, true)
        for (s in listOf(bloqueo, inicio)) s.pantallaEncendida(9100, true)
        inicio.mostrar(12_000, true, true) // la pantalla de bloqueo todavía se está yendo
        bloqueo.ocultar()
        for (s in listOf(bloqueo, inicio)) s.usuarioPresente(12_200, true)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L, Suceso.DESBLOQUEO to 12_200L), sucesos)
        assertEquals(listOf(Suceso.ENCENDIDO to 9100L, Suceso.DESBLOQUEO to 12_200L), visto)
    }

    @Test
    fun `huella directa sin que llegue nunca el aviso de desbloqueo`() {
        val s = seguimiento().apply { mostrar(0, false, true) }
        s.pantallaApagada(1000, true)
        s.ocultar() // en el Pixel 7a llega al encender, no al apagar
        s.mostrar(9000, false, true)
        s.pantallaEncendida(9100, false)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L, Suceso.DESBLOQUEO to 9000L), sucesos)
        assertFalse(s.bloqueado)
        assertFalse(s.porVigilar)
    }

    @Test
    fun `huella directa si el aviso de encendido se adelanta al fondo`() {
        val s = seguimiento()
        s.pantallaApagada(1000, false)
        s.pantallaEncendida(9000, false)
        s.mostrar(9100, false, true)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L, Suceso.DESBLOQUEO to 9100L), sucesos)
    }

    @Test
    fun `desbloquear con el fondo a la vista y sin aviso, mirando el bloqueo`() {
        val s = seguimiento().apply { mostrar(0, false, true) }
        assertFalse(s.porVigilar)
        s.pantallaApagada(1000, true)
        assertFalse("con la pantalla apagada no se mira", s.porVigilar)
        s.ocultar()
        assertFalse(s.porVigilar)
        s.mostrar(9000, true, true)
        assertTrue(s.porVigilar)
        s.vigilar(9100, true)
        assertTrue(s.porVigilar)
        s.vigilar(9200, false)
        assertFalse(s.porVigilar)
        s.usuarioPresente(9300, true) // el aviso, de respaldo, no cuenta otra vez
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L, Suceso.DESBLOQUEO to 9200L), sucesos)
    }

    @Test
    fun `el aviso llega antes de que Android quite el bloqueo y no cuenta dos veces`() {
        val s = seguimiento()
        s.pantallaApagada(1000, true)
        s.mostrar(9000, true, true)
        s.usuarioPresente(11_000, true)
        assertFalse(s.porVigilar)
        s.pantallaEncendida(11_100, true) // la pantalla de bloqueo todavia se esta yendo
        s.ocultar()
        s.mostrar(11_300, true, true)
        s.vigilar(11_600, false)
        s.mostrar(20_000, false, true)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L, Suceso.DESBLOQUEO to 11_000L), sucesos)
        assertEquals(listOf(true to 1000L, false to 11_000L), bloqueos)
    }

    @Test
    fun `volver a bloquear enseguida cuenta como otro desbloqueo`() {
        val s = seguimiento().apply { mostrar(0, false, true) }
        s.pantallaApagada(1000, true)
        s.mostrar(2000, true, true)
        s.usuarioPresente(3000, true)
        s.pantallaApagada(3500, true)
        s.mostrar(4000, true, true)
        s.vigilar(4300, false)
        assertEquals(
            listOf(Suceso.ENCENDIDO to 2000L, Suceso.DESBLOQUEO to 3000L,
                Suceso.ENCENDIDO to 4000L, Suceso.DESBLOQUEO to 4300L), sucesos
        )
    }

    @Test
    fun `desbloquear sobre una app y volver despues al inicio no cuenta`() {
        val s = seguimiento()
        s.pantallaApagada(1000, false)
        s.pantallaEncendida(9000, false)
        s.mostrar(60_000, false, true) // ni siquiera ha llegado el aviso
        s.ocultar()
        s.mostrar(70_000, false, true)
        assertEquals(listOf(Suceso.ENCENDIDO to 9000L), sucesos)
    }

    // --- Motor ---

    private fun motor(inicial: EstadoMovil = reposo) = MotorEstado().apply {
        cambiar(inicial, 50_000)
        fotograma(50_000)
    }

    @Test
    fun `las edades cuentan desde que se ven y acaban en mil`() {
        val m = motor()
        m.suceder(Suceso.ENCENDIDO, 60_000)
        m.suceder(Suceso.DESBLOQUEO, 60_000)
        val primero = m.fotograma(60_200)
        assertEquals(0f, primero.wakeAge)
        assertEquals(0f, primero.unlockAge)
        assertTrue(m.efectoEnMarcha)
        assertEquals(0.5f, m.fotograma(60_700).wakeAge, 1e-3f)
        m.fotograma(61_900)
        assertFalse(m.efectoEnMarcha)
        assertEquals(EstadoMovil.SIN_EVENTO, m.fotograma(5_000_000).unlockAge)
    }

    @Test
    fun `lo que ocurrio hace rato con el fondo oculto no se ensena`() {
        val m = motor()
        m.suceder(Suceso.ENCENDIDO, 60_000)
        m.suceder(Suceso.DESBLOQUEO, 60_000)
        val e = m.fotograma(62_000)
        assertEquals(2f, e.wakeAge, 1e-3f)
        assertEquals(2f, e.unlockAge, 1e-3f)
        assertFalse(m.efectoEnMarcha)
    }

    @Test
    fun `el bloqueo se suaviza en 0,8 s`() {
        val m = motor()
        m.cambiar(reposo.copy(locked = 1f), 50_000)
        m.fotograma(50_020)
        var e = reposo
        for (t in 50_040L..50_420L step 20) e = m.fotograma(t)
        assertEquals(0.5f, e.locked, 0.06f)
        assertTrue(m.enTransicion)
        for (t in 50_440L..50_840L step 20) e = m.fotograma(t)
        assertEquals(1f, e.locked)
        assertFalse(m.enTransicion)
    }

    @Test
    fun `parado por el ahorro, espera a que el fondo haya aparecido`() {
        val m = motor().apply { detenida = true }
        for (t in 50_000L..52_000L step 100) m.fotograma(t)
        assertTrue(m.quieto)
        m.suceder(Suceso.ENCENDIDO, 60_000)
        m.fotograma(60_000)
        assertFalse(m.quieto)
        m.fotograma(60_600)
        assertFalse(m.quieto)
        val e = m.fotograma(60_800)
        assertTrue(m.quieto)
        assertEquals(0f, config(null).velo(e))
    }

    @Test
    fun `con el interruptor apagado no pasa nada`() {
        val m = motor()
        val c = config(null).copy(apagadas = setOf(Reaccion.UNLOCK))
        m.fijar(c.valoresFijos(), 50_000, animar = false)
        m.cambiar(reposo.copy(locked = 1f), 50_000)
        m.suceder(Suceso.ENCENDIDO, 50_000)
        m.suceder(Suceso.DESBLOQUEO, 50_000)
        for (t in 50_000L..51_000L step 100) {
            val e = m.fotograma(t)
            assertEquals(reposo, e)
            assertEquals(0f, c.velo(e))
            assertEquals(1f, c.ritmo(e))
        }
        assertFalse(m.efectoEnMarcha)
        // Volver a encenderlo tampoco enseña lo que ya pasó
        m.fijar(emptyMap(), 55_000, animar = true)
        assertEquals(0f, config(null).velo(m.fotograma(55_000).copy(locked = 0f)))
    }

    // --- Efecto común ---

    private val avisos = mutableListOf<String>()

    private fun config(reactions: String?) = ShaderJsonParser.parseConfig(
        "x", JSONObject("""{"variables": {}${reactions?.let { ""","reactions": $it""" }.orEmpty()}}"""), "codigo"
    ) { avisos += it }

    @Test
    fun `en reposo no hay capa ni cambia el ritmo`() {
        assertEquals(0f, config(null).velo(reposo))
        assertEquals(1f, config(null).ritmo(reposo))
    }

    @Test
    fun `al encender aparece desde negro en 0,7 s`() {
        val c = config(null)
        assertEquals(1f, c.velo(reposo.copy(wakeAge = 0f)))
        assertEquals(0.5f, c.velo(reposo.copy(wakeAge = 0.35f)), 1e-3f)
        assertEquals(0f, c.velo(reposo.copy(wakeAge = 0.7f)))
    }

    @Test
    fun `con huella directa el negro se quita enseguida y sin saltos`() {
        val c = config(null)
        val m = motor()
        m.suceder(Suceso.ENCENDIDO, 60_000)
        m.suceder(Suceso.DESBLOQUEO, 60_000)
        val velos = (60_000L..60_800L step 20).map { c.velo(m.fotograma(it)) }
        assertEquals(1f, velos.first())
        assertEquals(0f, velos[10]) // a los 0,2 s
        assertTrue("$velos", velos.zipWithNext().all { (a, b) -> b <= a })
        // Desbloquear con el fundido a medias tampoco lo oscurece
        val medio = reposo.copy(wakeAge = 0.35f)
        assertEquals(c.velo(medio), c.velo(medio.copy(unlockAge = 0f)), 1e-4f)
    }

    @Test
    fun `bloqueado va a media velocidad y al 85 por ciento de brillo`() {
        val e = reposo.copy(locked = 1f)
        assertEquals(0.15f, config(null).velo(e), 1e-4f)
        assertEquals(0.5f, config(null).ritmo(e), 1e-4f)
        assertEquals(1f, config(null).velo(e.copy(wakeAge = 0f)))
    }

    @Test
    fun `el impulso empieza en 3 y acaba en 1 sin subir por el camino`() {
        val c = config(null)
        assertEquals(3f, c.ritmo(reposo.copy(locked = 1f, unlockAge = 0f)), 1e-4f)
        assertEquals(1f, c.ritmo(reposo.copy(unlockAge = 1.2f)), 1e-4f)
        val m = motor(reposo.copy(locked = 1f))
        m.cambiar(reposo, 51_000)
        m.suceder(Suceso.DESBLOQUEO, 51_000)
        val ritmos = (51_000L..52_300L step 20).map { c.ritmo(m.fotograma(it)) }
        assertEquals(3f, ritmos.first(), 1e-4f)
        assertTrue("$ritmos", ritmos.zipWithNext().all { (a, b) -> b <= a + 1e-4f })
        assertEquals(1f, ritmos.last(), 1e-4f)
    }

    @Test
    fun `lo que declara el fondo sustituye al efecto comun`() {
        val c = config("""{"wake": {}, "locked": {"rate": 0.8}, "unlock": {}}""")
        assertTrue(avisos.isEmpty())
        assertEquals(0f, c.velo(reposo.copy(wakeAge = 0f, locked = 1f)))
        assertEquals(0.8f, c.ritmo(reposo.copy(locked = 1f)), 1e-4f)
        assertEquals(1f, c.ritmo(reposo.copy(unlockAge = 0f)))
        // Y su interruptor también lo deja en reposo
        val apagado = c.copy(apagadas = setOf(Reaccion.UNLOCK))
        val movido = reposo.copy(locked = 1f, wakeAge = 0.1f, unlockAge = 0.1f)
        assertEquals(reposo, movido.con(apagado.valoresFijos()))
    }

    @Test
    fun `off no vale en las de bloqueo`() {
        config("""{"unlock": {"off": 1}, "locked": {"off": 1}}""")
        assertEquals(2, avisos.size)
    }

    @Test
    fun `una sola etiqueta para las tres, tambien en los importados`() {
        assertEquals(setOf(Reaccion.UNLOCK), config(null).etiquetas)
        assertEquals(setOf(Reaccion.UNLOCK), ShaderConfig("x", "X", fragmentShaderCode = "codigo").etiquetas)
        assertEquals(
            listOf(Reaccion.DARK, Reaccion.UNLOCK),
            config("""{"wake": {}, "locked": {}, "unlock": {}, "dark": {"rate": 0.5}}""").etiquetas.toList()
        )
    }
}
