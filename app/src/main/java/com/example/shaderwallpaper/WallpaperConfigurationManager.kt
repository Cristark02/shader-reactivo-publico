package com.example.shaderwallpaper

import android.content.Context

class WallpaperConfigurationManager(private val context: Context) {

    private val store = WallpaperSettingsStore(context)

    fun getActiveWallpaperConfig(): ShaderConfig {
        val activeId = store.getWallpaperId()
        return getMergedConfig(activeId)
    }

    fun getMergedConfig(shaderId: String): ShaderConfig {
        // Use repository to load the base config
        // Start with finding it in the repository
        val baseConfig = ShaderRepository.loadConfigById(context, shaderId) ?: getFallbackConfig()

        // Apply User Overrides (Floats)
        val floatParams = baseConfig.floatParams.toMutableMap()
        floatParams.keys.forEach { key ->
            store.getFloatOverride(shaderId, key)?.let { savedValue ->
                val existing = floatParams[key]!!
                floatParams[key] = existing.copy(value = savedValue)
            }
        }

        return store.withSavedColors(baseConfig).copy(
            floatParams = floatParams,
            escala = store.getEscala(shaderId) ?: baseConfig.escala,
            apagadas = store.getReaccionesApagadas(shaderId)
        )
    }

    private fun getFallbackConfig(): ShaderConfig {
        // Return Default Config with saved speed if applicable
        val fallbackId = Constants.DEFAULT_WALLPAPER_ID
        val savedSpeed = store.getFloatOverride(fallbackId, "speed")

        var config = ShaderConfig.DEFAULT_CONFIG

        if (savedSpeed != null) {
            val floats = config.floatParams.toMutableMap()
            val speedParam = floats["speed"]
            if (speedParam != null) {
                floats["speed"] = speedParam.copy(value = savedSpeed)
                config = config.copy(floatParams = floats)
            }
        }
        return config
    }
}
