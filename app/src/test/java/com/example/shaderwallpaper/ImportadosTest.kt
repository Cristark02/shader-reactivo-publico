package com.example.shaderwallpaper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImportadosTest {
    @get:Rule
    val carpeta = TemporaryFolder()

    private fun json(nombre: String, codigo: String = "void main() {}") =
        JSONObject().put("name", nombre).put("code", codigo)

    private fun config(codigo: String, reactions: String = "{}") = ShaderJsonParser.parseConfig(
        "imp_1", JSONObject("""{"variables": {}, "reactions": $reactions}"""), codigo
    ) {}.comoImportado()

    private val todo = EstadoMovil(dark = 1f, charging = 1f, torch = 1f)

    // --- Guardar ---

    @Test
    fun `caben varios y cada uno tiene su id y su nombre`() {
        val importados = Importados(carpeta.root)
        assertEquals("imp_1", importados.guardar(json("A")))
        assertEquals("imp_2", importados.guardar(json("A")))
        assertEquals(listOf("A", "A (2)"), importados.ids().map { importados.cargar(it)!!.name })
        assertTrue(importados.cargar("imp_1")!!.importado)
    }

    @Test
    fun `el orden aguanta mas de nueve y el antiguo va delante`() {
        val importados = Importados(carpeta.root)
        repeat(11) { importados.guardar(json("F")) }
        carpeta.newFile("custom_import.json").writeText(json("Viejo").toString())
        assertEquals(listOf("custom_import", "imp_1", "imp_2"), importados.ids().take(3))
        assertEquals("imp_11", importados.ids().last())
    }

    @Test
    fun `renombrar y borrar`() {
        val importados = Importados(carpeta.root)
        val id = importados.guardar(json("A"))
        importados.renombrar(id, " B ")
        assertEquals("B", importados.cargar(id)!!.name)
        importados.borrar(id)
        assertEquals(emptyList<String>(), importados.ids())
        assertNull(importados.cargar(id))
    }

    @Test
    fun `el que ya hubiera se conserva aunque no parezca un shader`() {
        assertEquals("void main() {}", Importados.antiguo("void main() {}").getString("code"))
        assertEquals("cualquier cosa", Importados.antiguo("cualquier cosa").getString("code"))
    }

    // --- Reacciones básicas ---

    @Test
    fun `sin reacciones propias tiene las tres basicas`() {
        val config = config("void main() {}")
        assertEquals(0.55f, config.sombra(todo), 1e-4f)
        assertEquals(1f, config.haz(todo))
        assertEquals(1.5f, config.ritmo(todo), 1e-4f)
        assertEquals(0f, config.sombra(EstadoMovil.REPOSO))
        assertEquals(0f, config.haz(EstadoMovil.REPOSO))
    }

    @Test
    fun `sus interruptores las apagan`() {
        val config = config("void main() {}").copy(apagadas = setOf(Reaccion.DARK, Reaccion.TORCH, Reaccion.CHARGING))
        val visto = todo.con(config.valoresFijos())
        assertEquals(0f, config.sombra(visto))
        assertEquals(0f, config.haz(visto))
        assertEquals(1f, config.ritmo(visto))
    }

    @Test
    fun `la que hace su codigo no se repite por encima, la diga o no`() {
        for (reactions in listOf("{}", """{"torch": {}}""")) {
            val config = config("uniform float u_torch;", reactions)
            assertEquals(0f, config.haz(todo))
            assertTrue(Reaccion.TORCH in config.etiquetas)
            assertEquals(0.55f, config.sombra(todo), 1e-4f)
        }
    }

    @Test
    fun `una anunciada que su codigo no hace recibe la basica o se quita`() {
        val config = config("void main() {}", """{"torch": {}, "sun": {}}""")
        assertEquals(1f, config.haz(todo))
        assertFalse(Reaccion.SUN in config.etiquetas)
    }

    @Test
    fun `si ya se oscurece de noche no se le quita luz en modo oscuro`() {
        assertEquals(0f, config("uniform float u_night;").sombra(todo))
    }

    @Test
    fun `los de serie no llevan nada por encima`() {
        val propio = ShaderConfig("x", "X", fragmentShaderCode = "void main() {}")
        assertEquals(0f, propio.sombra(todo))
        assertEquals(0f, propio.haz(todo))
    }
}
