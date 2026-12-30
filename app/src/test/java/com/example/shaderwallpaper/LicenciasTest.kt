package com.example.shaderwallpaper

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Autor, origen y licencia, iguales en el `.json`, en la cabecera del `.glsl` y en `LICENCIAS.md`. */
class LicenciasTest {
    private val carpeta = File("src/main/assets/shaders")
    private val licencias = File("../LICENCIAS.md").readText()
    private val fondos = carpeta.listFiles { f -> f.extension == "json" }.orEmpty().sorted()
        .associate { it.nameWithoutExtension to JSONObject(it.readText()) }

    private fun cabecera(archivo: File) = archivo.readLines().takeWhile { it.startsWith("//") }.joinToString("\n")

    private fun archivos(id: String, json: JSONObject) =
        listOf("shader_path", "still_path").mapNotNull { json.optString(it).ifEmpty { null } }
            .map { File("src/main", it) }.also { assertTrue(id, it.isNotEmpty()) }

    @Test
    fun `los 28 dicen su autor, su origen y su licencia en los tres sitios`() {
        assertEquals(28, fondos.size)
        for ((id, json) in fondos) {
            for (clave in listOf("author", "credit", "license")) {
                val valor = json.optString(clave)
                assertTrue("$id sin $clave", valor.isNotBlank())
                archivos(id, json).forEach { assertTrue("${it.name}: $clave", valor in cabecera(it)) }
            }
            assertTrue("$id no sale en LICENCIAS.md", "| ${json.getString("name")} |" in licencias)
            Regex("https://\\S+").findAll(json.getString("credit")).forEach { assertTrue("$id: ${it.value}", it.value in licencias) }
        }
    }

    @Test
    fun `los que no tienen licencia confirmada no anuncian ninguna`() {
        val sinConfirmar = fondos.filterValues { it.getString("license") == "licencia sin confirmar" }
        assertEquals(setOf("balatro", "cristal", "dancing_disks"), sinConfirmar.keys)
        for ((id, json) in sinConfirmar) {
            val textos = archivos(id, json).map(File::readText) + json.toString()
            textos.forEach { assertFalse(id, Regex("""\b(MIT|CC|Creative Commons)\b""").containsMatchIn(it)) }
        }
    }

    @Test
    fun `el APK lleva dentro los mismos textos de licencia`() = listOf("LICENSE", "LICENCIAS.md").forEach {
        assertEquals(File("../$it").readText(), File("src/main/assets/licencias/$it").readText())
    }

    @Test
    fun `la app lee el autor y la licencia`() {
        val config = ShaderJsonParser.parseConfig("balatro", fondos.getValue("balatro"), "codigo")
        assertTrue(config.autor, "LocalThunk" in config.autor)
        assertEquals("licencia sin confirmar", config.licencia)
    }
}
