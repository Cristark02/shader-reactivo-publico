package com.example.shaderwallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ShaderConfigTest {
    private val base = ShaderConfig(shaderId = "a", name = "A", fragmentShaderCode = "codigo 1")

    @Test
    fun `cambiar solo los ajustes no obliga a recompilar`() {
        val conAjuste = base.copy(
            floatParams = mapOf("speed" to ShaderFloatParam(2f, 1f, 0f, 5f, ""))
        )
        assertTrue(base.mismoPrograma(conAjuste))
    }

    @Test
    fun `mismo id con otro codigo obliga a recompilar`() {
        assertFalse(base.mismoPrograma(base.copy(fragmentShaderCode = "codigo 2")))
    }

    @Test
    fun `otro id obliga a recompilar`() {
        assertFalse(base.mismoPrograma(base.copy(shaderId = "b")))
        assertFalse(base.mismoPrograma(null))
    }

    @Test
    fun `el shader por defecto existe`() {
        val carpeta = File("src/main/assets/shaders")
        assertTrue(File(carpeta, "${Constants.DEFAULT_WALLPAPER_ID}.json").isFile)
        assertTrue(File(carpeta, "${Constants.DEFAULT_WALLPAPER_ID}.glsl").isFile)
    }

    @Test
    fun `sin escala se dibuja al tamano de la vista`() {
        assertEquals(1080 to 2400, base.tamanoDibujo(1080, 2400))
    }

    @Test
    fun `la escala reduce el ancho y el alto por igual`() {
        assertEquals(540 to 1200, base.copy(escala = 0.5f).tamanoDibujo(1080, 2400))
        assertEquals(1200 to 540, base.copy(escala = 0.5f).tamanoDibujo(2400, 1080))
    }

    @Test
    fun `las vistas pequenas no bajan del lado minimo`() {
        val config = base.copy(escala = 0.4f)
        assertEquals(400 to 700, config.tamanoDibujo(400, 700))
        assertEquals(432 to 864, config.tamanoDibujo(600, 1200))
        assertEquals(432 to 960, config.tamanoDibujo(1080, 2400))
    }

    @Test
    fun `cambiar la escala no obliga a recompilar`() {
        assertTrue(base.mismoPrograma(base.copy(escala = 0.5f)))
    }
}
