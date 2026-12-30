package com.example.shaderwallpaper

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/** Un archivo elegido para importar, ya leído. */
data class Archivo(val nombre: String, val texto: String)

/** Por qué no se puede importar un archivo. El texto para el usuario está en `ImportarDialog`. */
enum class Motivo {
    VACIO, DEMASIADO_GRANDE, NO_SE_LEE, NO_SE_GUARDA, JSON_ROTO, NO_ES_FONDO, FALTA_GLSL, SIN_IMAGEN,
    VARIOS, USA_BUFFERS, USA_SONIDO, USA_ENTRADAS
}

sealed interface Resultado {
    /** @param json como los de la app, pero con el código dentro, en `code`. Es lo que se guarda. */
    data class Listo(val json: JSONObject) : Resultado
    data class Fallo(val nombre: String, val motivo: Motivo, val detalle: String = "") : Resultado
}

/** Convierte lo que se importa al formato propio. No depende de Android. */
object Conversor {
    /** Un `.json` propio sin código y su `.glsl`, elegidos a la vez, cuentan como un solo fondo. */
    fun convertir(archivos: List<Archivo>): List<Resultado> {
        val limpios = archivos.map { it.copy(texto = it.texto.removePrefix("\uFEFF").trim()) }
        val (jsons, codigos) = limpios.partition { it.texto.startsWith("{") || it.texto.startsWith("[") }
        val sueltos = codigos.toMutableList()
        val sinCodigo = jsons.count { faltaCodigo(it) }

        val deJson = jsons.map { archivo ->
            if (!faltaCodigo(archivo)) return@map deJson(archivo)
            val json = JSONObject(archivo.texto)
            val ruta = json.optString("shader_path").substringAfterLast('/').substringBeforeLast('.')
            val pareja = sueltos.find { it.base == archivo.base }
                ?: sueltos.find { it.base == ruta }
                ?: sueltos.singleOrNull()?.takeIf { sinCodigo == 1 }
                ?: return@map Resultado.Fallo(archivo.nombre, Motivo.FALTA_GLSL)
            sueltos -= pareja
            propio(archivo.nombre, json, pareja.texto)
        }
        return deJson + sueltos.map(::deCodigo)
    }

    private val Archivo.base get() = nombre.substringBeforeLast('.')

    private fun faltaCodigo(archivo: Archivo): Boolean {
        val json = runCatching { JSONTokener(archivo.texto).nextValue() }.getOrNull() as? JSONObject ?: return false
        return !json.has("code") && !json.has("renderpass") && !json.has("Shader") &&
            (json.has("shader_path") || json.has("variables"))
    }

    private fun deJson(archivo: Archivo): Resultado {
        val nombre = archivo.nombre
        var leido = try {
            JSONTokener(archivo.texto).nextValue()
        } catch (e: JSONException) {
            return Resultado.Fallo(nombre, Motivo.JSON_ROTO, e.message.orEmpty())
        }
        if (leido is JSONArray) {
            if (leido.length() > 1) return Resultado.Fallo(nombre, Motivo.VARIOS)
            leido = leido.opt(0)
        }
        val json = leido as? JSONObject ?: return Resultado.Fallo(nombre, Motivo.NO_ES_FONDO)
        val shadertoy = json.optJSONObject("Shader") ?: json
        return when {
            shadertoy.has("renderpass") -> deShadertoy(nombre, shadertoy)
            json.optString("code").isNotBlank() -> propio(nombre, json, json.getString("code"))
            else -> Resultado.Fallo(nombre, Motivo.NO_ES_FONDO)
        }
    }

    // --- Shadertoy ---

    private fun deShadertoy(nombre: String, json: JSONObject): Resultado {
        val pases = json.optJSONArray("renderpass") ?: JSONArray()
        var imagen: String? = null
        var comun = ""
        for (i in 0 until pases.length()) {
            val pase = pases.optJSONObject(i) ?: continue
            when (pase.optString("type")) {
                "image" -> imagen = pase.optString("code")
                "common" -> comun = pase.optString("code")
                "sound" -> return Resultado.Fallo(nombre, Motivo.USA_SONIDO)
                else -> return Resultado.Fallo(nombre, Motivo.USA_BUFFERS)
            }
        }
        val codigo = imagen?.takeIf { it.isNotBlank() } ?: return Resultado.Fallo(nombre, Motivo.SIN_IMAGEN)
        // Hay fondos con una imagen puesta que el código no usa: esos sí valen
        if (usaEntradas(comun + "\n" + codigo)) return Resultado.Fallo(nombre, Motivo.USA_ENTRADAS)

        val info = json.optJSONObject("info") ?: JSONObject()
        val id = info.optString("id")
        val credito = listOf(
            info.optString("username"),
            if (id.isEmpty()) "Shadertoy" else "https://www.shadertoy.com/view/$id"
        ).filter { it.isNotEmpty() }.joinToString(" · ")
        return Resultado.Listo(
            JSONObject()
                .put("name", info.optString("name").ifBlank { titulo(nombre) })
                .put("description", info.optString("description"))
                .put("credit", credito)
                .put("tags", info.optJSONArray("tags") ?: JSONArray())
                .put("variables", JSONObject().put("speed", velocidad(3.0)))
                .put("code", envolver(codigo, comun))
        )
    }

    /** Imágenes, sonido, cámara, teclado o buffers: todo llega por los mismos canales. */
    private fun usaEntradas(codigo: String) = ENTRADAS.containsMatchIn(sinComentarios(codigo))

    /** Mete un `mainImage` de Shadertoy en un shader completo. Las líneas de los errores no cambian. */
    private fun envolver(codigo: String, comun: String = "", nuestros: Set<String> = emptySet()): String {
        val pestanas = if (comun.isBlank()) "$codigo\n" else "#line 1 1\n$comun\n#line 1 0\n$codigo\n"
        // Lo que se llame como un valor nuestro es suyo: en Shadertoy esos nombres están libres
        return INICIO + PROPIOS.replace(pestanas) { if (it.value in nuestros) it.value else "${it.value}_sr" } + FIN
    }

    // --- Código suelto y formato propio ---

    private fun deCodigo(archivo: Archivo): Resultado {
        val codigo = archivo.texto
        if (codigo.isEmpty()) return Resultado.Fallo(archivo.nombre, Motivo.VACIO)
        return propio(archivo.nombre, JSONObject().put("name", titulo(archivo.nombre)), codigo)
    }

    private fun propio(nombre: String, json: JSONObject, codigo: String): Resultado {
        val limpio = sinComentarios(codigo)
        if (usaEntradas(codigo)) return Resultado.Fallo(nombre, Motivo.USA_ENTRADAS)
        val completo = when {
            MAIN.containsMatchIn(limpio) -> codigo.trim()
            MAIN_IMAGE.containsMatchIn(limpio) -> envolver(sinCabecera(codigo), nuestros = declarados(codigo))
            else -> return Resultado.Fallo(nombre, Motivo.NO_ES_FONDO)
        }
        val listo = JSONObject(json.toString()) // copia: el original no se toca
            .put("code", completo)
            .put("variables", conDeducidas(json.optJSONObject("variables"), completo))
        listo.remove("shader_path") // ya no hay archivo aparte
        return try {
            ShaderJsonParser.parseConfig("x", listo, completo) {}
            Resultado.Listo(listo)
        } catch (e: Exception) {
            Resultado.Fallo(nombre, Motivo.JSON_ROTO, e.message.orEmpty())
        }
    }

    /** Los valores nuestros que el código declara: ahí sí se refiere a ellos. */
    private fun declarados(codigo: String): Set<String> =
        codigo.lines().mapNotNullTo(mutableSetOf()) { CABECERA.find(it)?.groupValues?.get(3) }

    /** Las líneas que el envoltorio ya pone. Se dejan en blanco para no mover las demás. */
    private fun sinCabecera(codigo: String) = codigo.lines().joinToString("\n") {
        if (CABECERA.containsMatchIn(it)) "" else it
    }

    /**
     * Un valor que nadie envía llega como 0: un color saldría negro. Los que no estén en el `.json`
     * tienen aquí uno por defecto, y su mando en el editor.
     */
    private fun conDeducidas(variables: JSONObject?, codigo: String): JSONObject {
        val todas = JSONObject((variables ?: JSONObject()).toString())
        var color = 0
        UNIFORM.findAll(sinComentarios(codigo)).forEach { linea ->
            val (tipo, nombres) = linea.destructured
            nombres.split(',').map { it.trim() }.forEach { nombre ->
                if (!NOMBRE.matches(nombre) || todas.has(nombre) || nombre in DEL_MOTOR) return@forEach
                when {
                    tipo == "vec3" -> todas.put(
                        nombre,
                        JSONObject().put("type", "color").put("default", COLORES[color++ % COLORES.size])
                            .put("description", nombre)
                    )
                    nombre == "speed" -> todas.put(nombre, velocidad(5.0))
                    else -> todas.put(
                        nombre,
                        JSONObject().put("type", "float").put("default", 1.0).put("min", 0.0).put("max", 5.0)
                            .put("description", nombre)
                    )
                }
            }
        }
        return todas
    }

    private fun velocidad(maxima: Double) = JSONObject()
        .put("type", "float").put("default", 1.0).put("min", 0.1).put("max", maxima).put("description", "Speed")

    /** `mi_fondo.glsl` pasa a «Mi fondo». */
    private fun titulo(archivo: String) = archivo.substringBeforeLast('.').replace('_', ' ').trim()
        .replaceFirstChar { it.uppercaseChar() }.ifEmpty { "Shader" }

    fun sinComentarios(codigo: String) = COMENTARIO.replace(codigo, " ")

    private val COMENTARIO = Regex("""//[^\n]*|/\*[\s\S]*?\*/""")
    private val MAIN = Regex("""\bvoid\s+main\s*\(""")
    private val MAIN_IMAGE = Regex("""\bvoid\s+mainImage\s*\(""")
    private val ENTRADAS = Regex("""\biChannel(\d|Time|Resolution)""")
    private val PROPIOS = Regex("""\b(time|speed|resolution|date|frame)\b""")
    private val CABECERA = Regex(
        """^\s*(#version\b|precision\s|uniform\s+(\w+\s+)?\w+\s+(iTime|iGlobalTime|iResolution|iMouse|iDate|iFrame|iTimeDelta|iFrameRate|iSampleRate|time|speed|resolution|date|frame)\s*;)"""
    )
    private val UNIFORM = Regex("""\buniform\s+(?:(?:lowp|mediump|highp)\s+)?(float|vec3)\s+([^;]+);""")
    private val NOMBRE = Regex("""\w+""")
    private val DEL_MOTOR = EstadoMovil.UNIFORMS.keys +
        setOf("time", "u_time", "iTime", "uTime", "iGlobalTime", "iResolution", "frame")
    private val COLORES = listOf("#0E7C86", "#9BE8C8", "#F2B66D", "#FFFFFF")

    // Los de app/src/test/archivos, con lo poco de Shadertoy que les faltaba
    private val INICIO = """
        #version 300 es
        precision highp float;
        precision highp int;
        uniform float time;
        uniform vec2 resolution;
        uniform float speed;
        uniform vec4 date;
        uniform int frame;
        out vec4 salida_;
        #define iTime (time * speed)
        #define iGlobalTime iTime
        #define iResolution vec3(resolution, 1.0)
        #define iMouse vec4(0.0)
        #define iDate date
        #define iFrame frame
        #define iTimeDelta 0.0167
        #define iFrameRate 60.0
        #define iSampleRate 44100.0
        #line 1
    """.trimIndent() + "\n"

    private val FIN = """

        void main() {
            vec4 c_ = vec4(0.0);
            mainImage(c_, gl_FragCoord.xy);
            salida_ = vec4(c_.rgb, 1.0);
        }
    """.trimIndent() + "\n"
}
