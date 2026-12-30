package com.example.shaderwallpaper

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ConversorTest {
    private val docs = File("../docs")
    private val vacio = "void mainImage(out vec4 c, vec2 p) {}"

    private fun uno(nombre: String, texto: String) = Conversor.convertir(listOf(Archivo(nombre, texto))).single()
    private fun listo(nombre: String, texto: String) = (uno(nombre, texto) as Resultado.Listo).json
    private fun codigo(vararg pases: Pair<String, String>) = listo("a.json", shadertoy(*pases)).getString("code")
    private fun motivo(nombre: String, texto: String) = (uno(nombre, texto) as Resultado.Fallo).motivo
    private fun JSONObject.config(avisos: MutableList<String> = mutableListOf()) =
        ShaderJsonParser.parseConfig("imp_1", this, getString("code")) { avisos += it }.comoImportado()

    private fun shadertoy(vararg pases: Pair<String, String>) = JSONObject()
        .put("info", JSONObject().put("id", "abc").put("name", "Prueba").put("username", "ana"))
        .put("renderpass", JSONArray(pases.map { JSONObject().put("type", it.first).put("code", it.second) }))
        .toString()

    // --- Shadertoy ---

    /** Con todo lo que trae una exportación de verdad. El código es de este proyecto. */
    private fun exportado(id: String, nombre: String, autor: String, codigo: String) = JSONObject()
        .put("ver", "0.1")
        .put("info", JSONObject().put("id", id).put("date", "1700000000").put("viewed", 7).put("name", nombre)
            .put("username", autor).put("description", "Una frase.\nY otra.").put("likes", 1).put("published", 3)
            .put("flags", 0).put("usePreview", 0).put("tags", JSONArray(listOf("2d", "ondas"))).put("hasliked", 0))
        .put("renderpass", JSONArray(listOf(JSONObject()
            .put("inputs", JSONArray()).put("outputs", JSONArray(listOf(JSONObject().put("id", "4dfGRr").put("channel", 0))))
            .put("code", codigo).put("name", "Image").put("description", "").put("type", "image"))))
        .toString()

    @Test
    fun `convierte una exportacion completa con su nombre, su autor y su enlace`() {
        val codigos = listOf(
            "void mainImage( out vec4 fragColor, in vec2 fragCoord )\n{\n    vec2 uv = fragCoord/iResolution.xy;\n" +
                "    fragColor = vec4(0.5 + 0.5*cos(iTime+uv.xyx+vec3(0,2,4)),1.0);\n}",
            "// mainImage\r\n#define T iTime\r\nfloat f(vec2 p){return sin(p.x+T);}\r\n" +
                "void mainImage(out vec4 O, vec2 I){ O = vec4(f(I/iResolution.y)); }",
            "#ifdef GL_ES\nprecision mediump float;\n#endif\nconst int N = 4;\n" +
                "void mainImage(out vec4 o, in vec2 u) { o = vec4(0); for (int i = 0; i < N; i++) o += iDate.w; }"
        )
        codigos.forEachIndexed { i, codigo ->
            val avisos = mutableListOf<String>()
            val config = listo("Xy${i}aBc.json", exportado("Xy${i}aBc", "Prueba $i", "autora_$i", codigo)).config(avisos)
            assertEquals(emptyList<String>(), avisos)
            assertEquals("Prueba $i", config.name)
            assertTrue(config.credit, "autora_$i" in config.credit)
            assertTrue(config.credit, "https://www.shadertoy.com/view/Xy${i}aBc" in config.credit)
            assertTrue(config.fragmentShaderCode.startsWith("#version 300 es\n"))
            assertEquals(1, Regex("""void main\(\)""").findAll(config.fragmentShaderCode).count())
            assertEquals(setOf("speed"), config.floatParams.keys)
            assertTrue(config.colorParams.isEmpty())
            assertEquals(setOf(Reaccion.DARK, Reaccion.CHARGING, Reaccion.TORCH, Reaccion.UNLOCK), config.etiquetas)
        }
    }

    @Test
    fun `el envoltorio conserva todo lo del ya probado`() {
        val codigo = codigo("image" to vacio)
        listOf("envoltorio_inicio.glsl", "envoltorio_fin.glsl").forEach { nombre ->
            File("src/test/archivos/$nombre").readLines().forEach { assertTrue(it, it in codigo) }
        }
        assertTrue("#line 1\n$vacio" in codigo)
    }

    @Test
    fun `la pestana comun va delante, este donde este`() {
        val codigo = codigo("image" to vacio, "common" to "vec4 f() { return vec4(1); }")
        assertTrue(codigo.indexOf("vec4 f()") in 0 until codigo.indexOf("void mainImage"))
    }

    @Test
    fun `lo que no se puede dice por que`() {
        val imagen = "image" to vacio
        assertEquals(Motivo.USA_BUFFERS, motivo("a.json", shadertoy(imagen, "buffer" to "x")))
        assertEquals(Motivo.USA_BUFFERS, motivo("a.json", shadertoy(imagen, "cubemap" to "x")))
        assertEquals(Motivo.USA_SONIDO, motivo("a.json", shadertoy(imagen, "sound" to "x")))
        val conCanal = "void mainImage(out vec4 c, vec2 p) { c = texture(iChannel0, p); }"
        assertEquals(Motivo.USA_ENTRADAS, motivo("a.json", shadertoy("image" to conCanal)))
        assertEquals(Motivo.USA_ENTRADAS, motivo("a.glsl", conCanal))
        assertEquals(Motivo.SIN_IMAGEN, motivo("a.json", shadertoy("common" to "x")))
        assertEquals(Motivo.JSON_ROTO, motivo("a.json", """{"renderpass": ["""))
        assertEquals(Motivo.NO_ES_FONDO, motivo("a.json", """{"hola": 1}"""))
        assertEquals(Motivo.VARIOS, motivo("a.json", "[{}, {}]"))
        assertEquals(Motivo.VACIO, motivo("a.glsl", "  \n"))
        assertEquals(Motivo.NO_ES_FONDO, motivo("lista.txt", "pan, leche"))
    }

    @Test
    fun `un canal que solo sale en un comentario no molesta`() {
        assertTrue(uno("a.json", shadertoy("image" to "// iChannel0\n$vacio")) is Resultado.Listo)
    }

    @Test
    fun `acepta el formato de la API y una lista de uno`() {
        val json = shadertoy("image" to vacio)
        assertEquals("Prueba", listo("a.json", """{"Shader": $json}""").getString("name"))
        assertEquals("Prueba", listo("a.json", "[$json]").getString("name"))
    }

    @Test
    fun `los nombres que chocan con los nuestros se cambian solo en su codigo`() {
        val codigo = codigo("image" to "const float speed = 2.0;\nvoid mainImage(out vec4 c, vec2 p) { float time = iTime * speed; }")
        assertTrue("const float speed_sr = 2.0;" in codigo)
        assertTrue("float time_sr = iTime * speed_sr;" in codigo)
        assertTrue("#define iTime (time * speed)" in codigo)
    }

    // --- Código suelto ---

    @Test
    fun `un glsl completo se queda como esta`() {
        val codigo = "precision highp float;\nuniform float time, speed;\nvoid main() { gl_FragColor = vec4(1.0); }"
        val config = listo("mi_fondo.glsl", codigo).config()
        assertEquals(codigo, config.fragmentShaderCode)
        assertEquals("Mi fondo", config.name)
        assertEquals(setOf("speed"), config.floatParams.keys)
    }

    @Test
    fun `un mainImage suelto se envuelve y se le quita lo que ya pone el envoltorio`() {
        val codigo = listo(
            "a.glsl",
            "#version 300 es\nprecision highp float;\nuniform vec3 iResolution;\nuniform float speed;\n" +
                "void mainImage(out vec4 c, in vec2 p) { c = vec4(speed); }"
        ).getString("code")
        assertEquals(1, Regex("#version").findAll(codigo).count())
        assertFalse("uniform vec3 iResolution" in codigo)
        assertEquals(1, Regex("uniform float speed;").findAll(codigo).count())
        assertTrue("c = vec4(speed);" in codigo)
        // Las mismas líneas que las suyas: los errores señalan la buena
        assertTrue("#line 1\n\n\n\n\nvoid mainImage(" in codigo)
    }

    @Test
    fun `los colores y numeros que nadie envia tienen valor y mando`() {
        val config = listo(
            "a.glsl",
            "uniform highp vec3 cielo, mar; // uniform vec3 nada;\nuniform float brillo; uniform float u_dark;\nvoid main() {}"
        ).config()
        assertEquals(setOf("cielo", "mar"), config.colorParams.keys)
        assertEquals(setOf("brillo"), config.floatParams.keys)
        assertEquals(1f, config.floatParams.getValue("brillo").value)
    }

    // --- Formato propio y plantilla ---

    @Test
    fun `un json propio con el codigo dentro conserva lo suyo`() {
        val config = listo(
            "a.json",
            """{"name": "Mío", "render_scale": 0.5, "code": "uniform vec3 c;\nvoid main() {}",
                "variables": {"c": {"type": "color", "default": "#112233"}},
                "reactions": {"dark": {"colors": {"c": "#000000"}, "rate": 0.5}}}"""
        ).config()
        assertEquals("Mío", config.name)
        assertEquals(0.5f, config.escala)
        assertEquals(0.5f, config.reacciones.getValue(Reaccion.DARK).ritmo)
        assertEquals(0f, config.sombra(EstadoMovil(dark = 1f)))
    }

    @Test
    fun `un json propio mal hecho no revienta`() {
        val malo = """{"code": "void main() {}", "variables": {"c": {"type": "color", "default": "rojo"}}}"""
        assertEquals(Motivo.JSON_ROTO, motivo("a.json", malo))
    }

    private val plantilla = listOf("plantilla.json", "plantilla.glsl")
        .map { Archivo(it, File(docs, "plantilla/$it").readText()) }

    @Test
    fun `la plantilla, con sus dos archivos a la vez, es un solo fondo`() {
        val avisos = mutableListOf<String>()
        val config = (Conversor.convertir(plantilla).single() as Resultado.Listo).json.config(avisos)
        assertEquals(emptyList<String>(), avisos)
        assertEquals("Mi fondo", config.name)
        assertEquals(setOf("color1", "color2"), config.colorParams.keys)
        // Ya reacciona sola: nada por encima
        val todo = EstadoMovil(dark = 1f, charging = 1f, torch = 1f)
        assertEquals(0f, config.sombra(todo))
        assertEquals(0f, config.haz(todo))
        assertEquals(1.4f, config.ritmo(todo), 1e-4f)
    }

    @Test
    fun `cada archivo de la plantilla por separado`() {
        assertEquals(Motivo.FALTA_GLSL, motivo("plantilla.json", plantilla[0].texto))
        val config = listo("plantilla.glsl", plantilla[1].texto).config()
        assertEquals(setOf("color1", "color2"), config.colorParams.keys)
        assertEquals(0f, config.haz(EstadoMovil(torch = 1f)))
    }

    @Test
    fun `cada json con su glsl y un archivo malo no estropea los demas`() {
        val json = """{"name": "%s", "shader_path": "assets/shaders/%s.glsl", "variables": {}}"""
        val r = Conversor.convertir(
            listOf(
                Archivo("a.json", json.format("A", "a")), Archivo("b.json", json.format("B", "b")),
                Archivo("b.glsl", "void main() { /* b */ }"), Archivo("a.glsl", "void main() { /* a */ }"),
                Archivo("mal.json", "{")
            )
        )
        val buenos = r.filterIsInstance<Resultado.Listo>()
            .associate { it.json.getString("name") to it.json.getString("code") }
        assertEquals(mapOf("A" to "void main() { /* a */ }", "B" to "void main() { /* b */ }"), buenos)
        assertEquals(1, r.filterIsInstance<Resultado.Fallo>().size)
    }

    @Test
    fun `la plantilla que comparte la app es la de docs`() {
        listOf("plantilla.json", "plantilla.glsl", "LEEME.md").forEach {
            assertEquals(File(docs, "plantilla/$it").readText(), File("src/main/assets/plantilla/$it").readText())
        }
    }
}
