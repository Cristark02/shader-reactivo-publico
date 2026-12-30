package com.example.shaderwallpaper

import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReaccionTest {
    private val reposo = EstadoMovil.REPOSO
    private val avisos = mutableListOf<String>()

    private fun leer(reactions: String?): ShaderConfig {
        val seccion = reactions?.let { ""","reactions": $it""" }.orEmpty()
        val json = """{"name": "X", "variables": {
            "speed": {"type": "float", "default": 1.0},
            "rojo": {"type": "color", "default": "#DE443B"},
            "azul": {"type": "color", "default": "#006BB4"}}$seccion}"""
        return ShaderJsonParser.parseConfig("x", JSONObject(json), "codigo") { avisos += it }
    }

    private fun ShaderConfig.personalizar(clave: String, color: Color) =
        copy(colorParams = colorParams + (clave to colorParams.getValue(clave).copy(value = color)))

    private fun comprobar(esperado: Color, real: Color, margen: Float = 0.003f) {
        assertEquals(esperado.red, real.red, margen)
        assertEquals(esperado.green, real.green, margen)
        assertEquals(esperado.blue, real.blue, margen)
    }

    // --- Lectura ---

    @Test
    fun `sin reactions todo sigue como antes`() {
        val config = leer(null)
        assertTrue(config.reacciones.isEmpty())
        val todo = reposo.copy(dark = 1f, night = 1f, charging = 1f, torch = 1f)
        assertEquals(Color(0xFFDE443B), config.color("rojo", todo))
        assertEquals(1f, config.ritmo(todo))
        assertTrue(avisos.isEmpty())
    }

    @Test
    fun `lee el ejemplo del plan`() {
        val config = leer(
            """{"dark": {"colors": {"rojo": "#4A1420"}, "rate": 0.7}, "charging": {"rate": 1.6}, "torch": {}}"""
        )
        assertEquals(setOf(Reaccion.DARK, Reaccion.CHARGING, Reaccion.TORCH), config.reacciones.keys)
        assertEquals(
            AjusteReaccion(colores = mapOf("rojo" to Color(0xFF4A1420)), ritmo = 0.7f),
            config.reacciones[Reaccion.DARK]
        )
        assertEquals(AjusteReaccion(ritmo = 1.6f), config.reacciones[Reaccion.CHARGING])
        assertEquals(AjusteReaccion(), config.reacciones[Reaccion.TORCH])
        assertTrue(avisos.isEmpty())
    }

    @Test
    fun `reconoce las nueve claves y siempre en el mismo orden`() {
        val config = leer("""{"unlock":{}, "locked":{}, "wake":{}, "sun":{}, "torch":{}, "battery":{}, "charging":{}, "night":{}, "dark":{}}""")
        assertEquals(Reaccion.entries, config.reacciones.keys.toList())
    }

    @Test
    fun `lo que no se entiende se avisa y no estropea el resto`() {
        val config = leer(
            """{"luna": {}, "torch": true, "battery": {"rate": 2}, "charging": {"rate": -1, "otra": 1},
                "dark": {"colors": {"verde": "#000000", "azul": "nada", "rojo": "#4A1420"}, "rate": 0.5}}"""
        )
        assertEquals(setOf(Reaccion.DARK, Reaccion.CHARGING, Reaccion.BATTERY), config.reacciones.keys)
        assertEquals(setOf("rojo"), config.reacciones.getValue(Reaccion.DARK).colores.keys)
        assertEquals(0.5f, config.reacciones.getValue(Reaccion.DARK).ritmo)
        assertEquals(AjusteReaccion(), config.reacciones[Reaccion.CHARGING])
        assertEquals(AjusteReaccion(), config.reacciones[Reaccion.BATTERY])
        assertEquals(avisos.toString(), 7, avisos.size)
    }

    @Test
    fun `una seccion reactions que no es un objeto se ignora`() {
        assertTrue(leer("[]").reacciones.isEmpty())
        assertEquals(1, avisos.size)
    }

    // --- Ritmo ---

    @Test
    fun `el ritmo acompana a la transicion y se combina`() {
        val config = leer("""{"dark": {"rate": 0.5}, "charging": {"rate": 1.6}}""")
        assertEquals(1f, config.ritmo(reposo))
        assertEquals(0.75f, config.ritmo(reposo.copy(dark = 0.5f)), 1e-4f)
        assertEquals(1.6f, config.ritmo(reposo.copy(charging = 1f)), 1e-4f)
        assertEquals(0.8f, config.ritmo(reposo.copy(dark = 1f, charging = 1f)), 1e-4f)
    }

    // --- Colores ---

    @Test
    fun `el color por defecto va hacia la paleta sin saltos`() {
        val config = leer("""{"dark": {"colors": {"rojo": "#4A1420"}}}""")
        assertEquals(Color(0xFFDE443B), config.color("rojo", reposo))
        comprobar(Color(0xFF942C2E), config.color("rojo", reposo.copy(dark = 0.5f)))
        comprobar(Color(0xFF4A1420), config.color("rojo", reposo.copy(dark = 1f)))
        assertEquals(Color(0xFF006BB4), config.color("azul", reposo.copy(dark = 1f)))
    }

    @Test
    fun `un color personalizado se oscurece y conserva su tono`() {
        val config = leer("""{"dark": {"colors": {"rojo": "#4A1420"}}}""")
            .personalizar("rojo", Color(0xFF00FF00))
        assertEquals(Color(0xFF00FF00), config.color("rojo", reposo))
        val oscuro = config.color("rojo", reposo.copy(dark = 1f))
        assertEquals(0f, oscuro.red)
        assertEquals(0f, oscuro.blue)
        assertTrue("$oscuro", oscuro.green in 0.15f..0.6f)
    }

    @Test
    fun `un color personalizado se oscurece aunque la paleta apenas baje o el original sea negro`() {
        val config = leer("""{"dark": {"colors": {"rojo": "#DE443B"}}}""")
            .personalizar("rojo", Color.White)
        assertEquals(0.6f, config.color("rojo", reposo.copy(dark = 1f)).green, 0.003f)
        val negro = ShaderColorParam(value = Color.White, defaultValue = Color.Black)
        val conNegro = config.copy(colorParams = mapOf("rojo" to negro))
        assertEquals(0.6f, conNegro.color("rojo", reposo.copy(dark = 1f)).green, 0.003f)
    }

    @Test
    fun `de noche y en oscuro a la vez no se oscurece dos veces`() {
        val paleta = """{"colors": {"rojo": "#4A1420"}}"""
        val config = leer("""{"dark": $paleta, "night": $paleta}""")
            .personalizar("rojo", Color.White)
        val uno = config.color("rojo", reposo.copy(dark = 1f))
        comprobar(uno, config.color("rojo", reposo.copy(dark = 1f, night = 1f)))
    }

    @Test
    fun `al cargar un color personalizado no se toca`() {
        val config = leer("""{"charging": {"colors": {"rojo": "#FF8800"}}}""")
        comprobar(Color(0xFFFF8800), config.color("rojo", reposo.copy(charging = 1f)))
        val propio = config.personalizar("rojo", Color(0xFF00FF00))
        assertEquals(Color(0xFF00FF00), propio.color("rojo", reposo.copy(charging = 1f)))
    }

    @Test
    fun `volver al color por defecto deja de contar como personalizado`() {
        val param = leer(null).colorParams.getValue("rojo")
        assertFalse(param.personalizado)
        assertTrue(param.copy(value = Color.White).personalizado)
        assertFalse(param.copy(value = Color.White).copy(value = Color(0xFFDE443B)).personalizado)
        // Tal y como se guarda en el móvil
        assertFalse(param.copy(value = Color(param.value.value.toLong().toULong())).personalizado)
    }

    // --- Interruptores ---

    @Test
    fun `una reaccion apagada deja colores y ritmo como en reposo`() {
        val config = leer("""{"dark": {"colors": {"rojo": "#4A1420"}, "rate": 0.5}, "charging": {"rate": 2}}""")
        val todo = reposo.copy(dark = 1f, charging = 1f, plugAge = 1f)
        assertEquals(todo, todo.con(config.valoresFijos()))
        val sinOscuro = config.copy(apagadas = setOf(Reaccion.DARK))
        val visto = todo.con(sinOscuro.valoresFijos())
        assertEquals(todo.copy(dark = 0f), visto)
        assertEquals(Color(0xFFDE443B), sinOscuro.color("rojo", visto))
        assertEquals(2f, sinOscuro.ritmo(visto))
    }

    @Test
    fun `cada interruptor deja en reposo todos sus valores`() {
        val config = leer("""{"dark":{}, "night":{}, "charging":{}, "battery":{}, "torch":{}, "sun":{}}""")
            .copy(apagadas = Reaccion.entries.toSet())
        val movido = EstadoMovil(1f, 1f, 3f, -30f, 20f, 1f, 0.2f, 1f, 4f, 5f, 1f, 6f, 7f)
        assertEquals(reposo.copy(hour = 3f), movido.con(config.valoresFijos()))
    }

    @Test
    fun `off dice donde se queda al apagarla`() {
        val config = leer("""{"night": {"off": 1}, "dark": {"off": 2}}""")
        assertEquals(1, avisos.size)
        val apagada = config.copy(apagadas = setOf(Reaccion.NIGHT, Reaccion.DARK))
        val e = reposo.copy(dark = 1f).con(apagada.valoresFijos())
        assertEquals(1f, e.night)
        assertEquals(0f, e.dark)
    }

    @Test
    fun `un shader importado atiende a lo que nombra su codigo`() {
        val importado = ShaderConfig("x", "X", fragmentShaderCode = "uniform float u_torch, u_hour;")
        assertTrue(importado.atiende(Reaccion.TORCH))
        assertFalse(importado.atiende(Reaccion.DARK))
        assertTrue(importado.atiendeHora())
        assertTrue(leer("""{"dark": {"rate": 0.5}}""").atiende(Reaccion.DARK))
        assertFalse(leer(null).atiendeHora())
    }

    // --- Filtro de la galería ---

    @Test
    fun `el filtro deja los que tienen todas las etiquetas elegidas`() {
        val a = leer("""{"dark": {}, "torch": {}}""").copy(shaderId = "a")
        val b = leer("""{"dark": {}}""").copy(shaderId = "b")
        val c = leer(null).copy(shaderId = "c")
        val todos = listOf(a, b, c)
        assertEquals(todos, todos.conReacciones(emptySet()))
        assertEquals(listOf(a, b), todos.conReacciones(setOf(Reaccion.DARK)))
        assertEquals(listOf(a), todos.conReacciones(setOf(Reaccion.DARK, Reaccion.TORCH)))
        assertEquals(emptyList<ShaderConfig>(), todos.conReacciones(setOf(Reaccion.SUN)))
        assertEquals(listOf(Reaccion.DARK, Reaccion.TORCH, Reaccion.UNLOCK), todos.reaccionesPresentes())
    }

    // --- Los shaders de verdad ---

    @Test
    fun `los json de la app se leen sin avisos y sus etiquetas no mienten`() {
        val carpeta = File("src/main/assets/shaders")
        val archivos = carpeta.listFiles { f -> f.extension == "json" }.orEmpty()
        assertEquals(28, archivos.size)
        archivos.forEach { archivo ->
            val json = JSONObject(archivo.readText())
            val codigo = File("src/main", json.getString("shader_path").let {
                if (it.startsWith("assets/")) it else "assets/$it"
            }).readText()
            val id = archivo.nameWithoutExtension
            val config = ShaderJsonParser.parseConfig(id, json, codigo) { avisos += "$id: $it" }
            avisos += config.etiquetasFalsas().map { "$id: $it" }
        }
        assertEquals(emptyList<String>(), avisos)
    }

    @Test
    fun `solo los fondos con efecto propio cambian el impulso comun al desbloquear`() {
        val propios = File("src/main/assets/shaders").listFiles { f -> f.extension == "json" }.orEmpty()
            .filter { JSONObject(it.readText()).getJSONObject("reactions").has("unlock") }
            .map { it.nameWithoutExtension }.toSet()
        assertEquals(
            setOf(
                "balatro", "water_turbulence", "atmospheric_scattering", "cloudy_sky", "star_nest", "neon_halo",
                "rocaille", "1_lava_lamp", "bubbles", "xmb", "aero", "dorfic", "plasma_waves",
                "frutiger_waves", "trazos", "colmena", "facetas", "panel_grafico",
                "cristal"
            ),
            propios
        )
    }

    @Test
    fun `detecta etiquetas de mas y de menos`() {
        val vacia = leer("""{"torch": {}}""")
        assertEquals(1, vacia.etiquetasFalsas().size)
        assertEquals(0, vacia.copy(fragmentShaderCode = "uniform float u_torch;").etiquetasFalsas().size)
        assertEquals(1, leer(null).copy(fragmentShaderCode = "uniform float u_dark;").etiquetasFalsas().size)
        assertEquals(0, leer("""{"dark": {"rate": 0.5}}""").etiquetasFalsas().size)
    }

    /** Reacciones anunciadas que nadie resuelve, y valores usados que no se anuncian. */
    private fun ShaderConfig.etiquetasFalsas(): List<String> = Reaccion.entries.mapNotNull { r ->
        val enShader = r.uniforms.any { Regex("\\b$it\\b").containsMatchIn(fragmentShaderCode) }
        val ajuste = reacciones[r]
        when {
            ajuste == null && enShader -> "usa ${r.clave} y no lo dice en reactions"
            ajuste?.copy(apagada = 0f) == AjusteReaccion() && !enShader -> "dice ${r.clave} y no lo usa"
            else -> null
        }
    }

    // --- Resolución ---

    @Test
    fun `lee render_scale y descarta lo que no vale`() {
        fun escala(valor: String?) = ShaderJsonParser.parseConfig(
            "x", JSONObject("""{"variables": {}${valor?.let { ""","render_scale": $it""" }.orEmpty()}}"""), "codigo"
        ) { avisos += it }.escala
        assertEquals(1f, escala(null))
        assertEquals(0.4f, escala("0.4"))
        assertEquals(1f, escala("1"))
        assertTrue(avisos.isEmpty())
        for (malo in listOf("0.39", "1.1", "0", "-1", "\"grande\"")) assertEquals(malo, 1f, escala(malo))
        assertEquals(5, avisos.size)
    }
}
