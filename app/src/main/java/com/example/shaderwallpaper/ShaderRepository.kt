package com.example.shaderwallpaper

import android.content.Context
import org.json.JSONObject

object ShaderRepository {

    fun loadAllConfigs(context: Context): List<ShaderConfig> {
        val assetManager = context.assets
        val loadedConfigs = mutableListOf<ShaderConfig>()

        try {
            val files = assetManager.list("shaders") ?: emptyArray()
            files.filter { it.endsWith(".json") }.forEach { filename ->
                val id = filename.removeSuffix(".json")
                loadConfigById(context, id)?.let { loadedConfigs.add(it) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        // Al final, para que los de serie no se muevan de sitio
        val importados = Importados(context)
        return loadedConfigs + importados.ids().mapNotNull(importados::cargar)
    }

    fun loadConfigById(context: Context, id: String): ShaderConfig? {
        if (Importados.esImportado(id)) return Importados(context).cargar(id)
        try {
            val assetManager = context.assets
            val jsonPath = "shaders/${id}.json"

            val jsonStream = assetManager.open(jsonPath)
            val jsonString = jsonStream.bufferedReader().use { it.readText() }

            // Extract shader path from JSON to load the shader code
            val json = JSONObject(jsonString)
            fun leer(ruta: String) =
                assetManager.open(ruta.removePrefix("assets/")).bufferedReader().use { it.readText() }

            val shaderCode = leer(json.getString("shader_path"))
            val quieto = json.optString("still_path").takeIf { it.isNotEmpty() }?.let(::leer)

            return ShaderJsonParser.parseConfig(id, json, shaderCode).copy(codigoQuieto = quieto)
        } catch (e: Exception) {

            e.printStackTrace()
            return null
        }
    }
}




