package com.example.shaderwallpaper

import android.util.Log
import androidx.compose.ui.graphics.Color
import org.json.JSONObject

object ShaderJsonParser {

    /** @param avisar recibe lo que no se entiende de `reactions` y `render_scale`, que se ignora sin fallar. */
    fun parseConfig(
        id: String,
        json: JSONObject,
        shaderCode: String,
        avisar: (String) -> Unit = { Log.w("ShaderJsonParser", "$id: $it") }
    ): ShaderConfig {

        val name = json.optString("name", id.replace("_", " ").run {

            replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.ROOT) else it.toString() }
        })

        val description = json.optString("description", "")
        val credit = json.optString("credit", "")
        val tags = mutableListOf<String>()
        val tagsArray = json.optJSONArray("tags")
        if (tagsArray != null) {
            for (i in 0 until tagsArray.length()) {
                tags.add(tagsArray.getString(i))
            }
        }

        val variables = json.optJSONObject("variables") ?: JSONObject()
        val floatParams = mutableMapOf<String, ShaderFloatParam>()
        val colorParams = mutableMapOf<String, ShaderColorParam>()

        val keys = variables.keys()
        while(keys.hasNext()) {
            val key = keys.next()
            val varObj = variables.getJSONObject(key)
            val type = varObj.getString("type")

            if (type == "float") {
                val defaultVal = varObj.getDouble("default").toFloat()
                val minVal = varObj.optDouble("min", 0.0).toFloat()
                val maxVal = varObj.optDouble("max", 10.0).toFloat()
                val desc = varObj.optString("description", "")

                floatParams[key] = ShaderFloatParam(
                    value = defaultVal,
                    defaultValue = defaultVal,
                    min = minVal,
                    max = maxVal,
                    description = desc
                )
            } else if (type == "color") {
                val defaultHex = varObj.getString("default")
                colorParams[key] = ShaderColorParam(
                    requireNotNull(leerColor(defaultHex)) { "color no válido: $defaultHex" },
                    acento = varObj.optBoolean("accent"),
                    papel = leerPapel(varObj, "role", avisar),
                    papelOscuro = leerPapel(varObj, "role_dark", avisar),
                    gamma = varObj.optDouble("gamma", 1.0).toFloat()
                )
            } else if (type == "tint") {
                val tono = varObj.optDouble("hue", 0.0).toFloat()
                colorParams[key] = ShaderColorParam(
                    Tinte.NEUTRO,
                    tinte = Tinte(tono, varObj.optDouble("hue_dark", tono.toDouble()).toFloat())
                )
            }
        }

        return ShaderConfig(
            shaderId = id,
            name = name,
            description = description,
            credit = credit,
            autor = json.optString("author", ""),
            licencia = json.optString("license", ""),
            tags = tags,
            fragmentShaderCode = shaderCode,
            floatParams = floatParams,
            colorParams = colorParams,
            reacciones = leerReacciones(json, colorParams.keys, avisar),
            escala = leerEscala(json, avisar)
        )
    }

    private fun leerPapel(variable: JSONObject, clave: String, avisar: (String) -> Unit): Papel? {
        if (!variable.has(clave)) return null
        val pedido = variable.optString(clave)
        return Papel.entries.find { it.clave == pedido }
            .also { if (it == null) avisar("$clave no válido: $pedido") }
    }

    private fun leerEscala(json: JSONObject, avisar: (String) -> Unit): Float {
        if (!json.has("render_scale")) return 1f
        val leida = json.optDouble("render_scale").toFloat()
        if (leida in ShaderConfig.ESCALA_MINIMA..1f) return leida
        avisar("render_scale no válido: ${json.opt("render_scale")}")
        return 1f
    }

    private fun leerReacciones(
        json: JSONObject,
        colores: Set<String>,
        avisar: (String) -> Unit
    ): Map<Reaccion, AjusteReaccion> {
        if (!json.has("reactions")) return emptyMap()
        val seccion = json.optJSONObject("reactions")
        if (seccion == null) {
            avisar("reactions no es un objeto")
            return emptyMap()
        }
        seccion.keys().asSequence()
            .filter { clave -> Reaccion.entries.none { it.clave == clave } }
            .forEach { avisar("reacción desconocida: $it") }

        val reacciones = linkedMapOf<Reaccion, AjusteReaccion>()
        Reaccion.entries.filter { seccion.has(it.clave) }.forEach { reaccion ->
            val datos = seccion.optJSONObject(reaccion.clave)
            if (datos == null) avisar("${reaccion.clave} no es un objeto")
            else reacciones[reaccion] = leerAjuste(reaccion, datos, colores, avisar)
        }
        return reacciones
    }

    private fun leerAjuste(
        reaccion: Reaccion,
        datos: JSONObject,
        colores: Set<String>,
        avisar: (String) -> Unit
    ): AjusteReaccion {
        val nombre = reaccion.clave
        if (reaccion.intensidad == null) {
            if (datos.length() > 0) avisar("$nombre no admite ajustes: lo resuelve el shader")
            return AjusteReaccion()
        }
        // Desbloqueado es siempre lo normal: no hay otro aspecto en el que quedarse al apagarla
        val conOff = reaccion.principal != Reaccion.UNLOCK
        val admitidos = if (conOff) setOf("colors", "rate", "off") else setOf("colors", "rate")
        datos.keys().asSequence()
            .filter { it !in admitidos }
            .forEach { avisar("$nombre: ajuste desconocido: $it") }

        var ritmo = 1f
        if (datos.has("rate")) {
            val leido = datos.optDouble("rate").toFloat()
            if (leido in 0f..RITMO_MAXIMO) ritmo = leido
            else avisar("$nombre: rate no válido: ${datos.opt("rate")}")
        }

        var apagada = 0f
        if (conOff && datos.has("off")) {
            val leido = datos.optDouble("off").toFloat()
            if (leido in 0f..1f) apagada = leido
            else avisar("$nombre: off no válido: ${datos.opt("off")}")
        }

        val paleta = mutableMapOf<String, Color>()
        if (datos.has("colors")) {
            val seccion = datos.optJSONObject("colors")
            if (seccion == null) avisar("$nombre: colors no es un objeto")
            seccion?.keys()?.forEach { clave ->
                val color = leerColor(seccion.optString(clave))
                when {
                    clave !in colores -> avisar("$nombre: el shader no tiene el color $clave")
                    color == null -> avisar("$nombre: color no válido en $clave")
                    else -> paleta[clave] = color
                }
            }
        }
        return AjusteReaccion(paleta, ritmo, apagada)
    }

    /** `#RRGGBB` o `#AARRGGBB`; null si no lo es. */
    private fun leerColor(hex: String): Color? {
        if (!HEX.matches(hex)) return null
        val numero = hex.drop(1).toLong(16)
        return Color(if (hex.length == 7) numero or 0xFF000000 else numero)
    }

    private val HEX = Regex("#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})")
    private const val RITMO_MAXIMO = 10f
}


