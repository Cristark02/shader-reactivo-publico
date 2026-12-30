package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeguridadTest {
    /** Lo que queda guardado aunque la app se cierre de golpe. */
    private val disco = object : Seguridad.Almacen {
        val datos = mutableMapOf<String, Set<String>>()
        override fun leer(clave: String) = datos[clave].orEmpty()
        override fun guardar(clave: String, valores: Set<String>) {
            datos[clave] = valores
        }
    }

    private fun arrancar() = Seguridad(disco)

    @Test
    fun `si la app se cierra probando uno, al volver esta bloqueado y se avisa una vez`() {
        arrancar().empezar("imp_1")
        val seguridad = arrancar()
        assertTrue(seguridad.bloqueado("imp_1"))
        assertFalse(seguridad.bloqueado("imp_2"))
        assertEquals(setOf("imp_1"), seguridad.avisos())
        seguridad.avisado()
        val despues = arrancar()
        assertTrue(despues.bloqueado("imp_1"))
        assertTrue(despues.avisos().isEmpty())
    }

    @Test
    fun `superada la prueba no queda marca y cuenta como probado con ese codigo`() {
        arrancar().apply { empezar("imp_1"); acabar("imp_1", "codigo", bien = true) }
        val seguridad = arrancar()
        assertFalse(seguridad.bloqueado("imp_1"))
        assertTrue(seguridad.probado("imp_1", "codigo"))
        assertFalse(seguridad.probado("imp_1", "otro"))
    }

    @Test
    fun `con dos vistas a la vez la marca sigue hasta que acaban las dos`() {
        arrancar().apply { empezar("imp_1"); empezar("imp_1"); acabar("imp_1", "c", bien = true) }
        assertTrue(arrancar().bloqueado("imp_1"))
    }

    @Test
    fun `uno que se cierra deja de estar probado`() {
        arrancar().apply { empezar("imp_1"); acabar("imp_1", "c", bien = true); empezar("imp_1") }
        assertFalse(arrancar().probado("imp_1", "c"))
    }

    @Test
    fun `bloquear en marcha y volver a probar`() {
        val seguridad = arrancar()
        seguridad.empezar("imp_1")
        seguridad.bloquear("imp_1")
        seguridad.acabar("imp_1", "c", bien = true)
        assertTrue(seguridad.bloqueado("imp_1"))
        assertFalse(seguridad.probado("imp_1", "c"))
        seguridad.olvidar("imp_1")
        assertFalse(seguridad.bloqueado("imp_1"))
        assertFalse(arrancar().bloqueado("imp_1"))
    }

    // --- Los primeros segundos ---

    @Test
    fun `se supera a los tres segundos de la primera imagen, si no hay otra atascada`() {
        val ensayo = Ensayo()
        assertFalse(ensayo.superado(99_000))
        ensayo.empiezaImagen(0)
        assertFalse(ensayo.superado(5000))
        ensayo.acabaImagen(1000, 20f)
        assertFalse(ensayo.superado(3999))
        assertTrue(ensayo.superado(4000))
        ensayo.empiezaImagen(3000)
        assertFalse(ensayo.superado(9000))
        // Uno lento siempre tiene alguna a medias: eso no es estar atascado
        ensayo.empiezaImagen(8900)
        assertTrue(ensayo.superado(9000))
    }

    @Test
    fun `mide la imagen del medio sin contar la primera`() {
        val ensayo = Ensayo()
        ensayo.acabaImagen(0, 400f)
        listOf(10f, 12f, 11f, 90f).forEach { ensayo.acabaImagen(1, it) }
        assertNull(ensayo.ms())
        ensayo.acabaImagen(1, 9f)
        assertEquals(11f, ensayo.ms())
    }

    @Test
    fun `corta si va insoportable, pero no por un tropiezo`() {
        val ensayo = Ensayo()
        assertFalse(ensayo.acabaImagen(0, 900f))
        assertFalse(ensayo.acabaImagen(1, 700f))
        assertFalse(ensayo.acabaImagen(2, 20f))
        assertFalse(ensayo.acabaImagen(3, 700f))
        assertTrue(ensayo.acabaImagen(4, 700f))
        assertTrue(Ensayo().acabaImagen(0, 3500f))
    }

    // --- Resolución ---

    @Test
    fun `propone bajar la resolucion solo si pasa de 25 ms`() {
        assertNull(escalaPropuesta(25f, 1f))
        assertEquals(0.75f, escalaPropuesta(30f, 1f)!!, 1e-4f)
        assertEquals(0.4f, escalaPropuesta(150f, 1f)!!, 1e-4f)
        assertNull(escalaPropuesta(40f, 0.4f))
    }

    @Test
    fun `el coste se calcula a pantalla completa`() {
        val config = ShaderConfig("x", "X", fragmentShaderCode = "")
        assertEquals(40f, config.msEnPantalla(10f, 540, 1200, 1080, 2400), 1e-3f)
        // A 0,4 las dos vistas se dibujan igual de pequeñas
        assertEquals(10f, config.copy(escala = 0.4f).msEnPantalla(10f, 540, 1200, 1080, 2400), 1e-3f)
    }
}
