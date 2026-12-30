package com.example.shaderwallpaper

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit

class WallpaperSettingsStore(private val prefs: SharedPreferences) {
    constructor(context: Context) :
        this(context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE))

    fun setWallpaperId(id: String) {
        prefs.edit { putString(Constants.KEY_ACTIVE_WALLPAPER_ID, id) }
    }

    fun getWallpaperId(): String {
        return prefs.getString(Constants.KEY_ACTIVE_WALLPAPER_ID, Constants.DEFAULT_WALLPAPER_ID)
            ?: Constants.DEFAULT_WALLPAPER_ID
    }

    fun getLista(): ListaFondos = ListaFondos.desde(prefs.getString(Constants.KEY_LISTA, null))

    /** @param fondo el que pasa a verse, si cambia. Las dos cosas se guardan juntas. */
    fun setLista(lista: ListaFondos, fondo: String? = null) = prefs.edit {
        putString(Constants.KEY_LISTA, lista.aTexto())
        if (fondo != null) putString(Constants.KEY_ACTIVE_WALLPAPER_ID, fondo)
    }

    /** Imágenes por segundo, como mucho, de todos los fondos. */
    fun setLimiteFps(fps: Int) = prefs.edit { putInt(Constants.KEY_LIMITE_FPS, fps) }

    fun getLimiteFps(): Int =
        prefs.getInt(Constants.KEY_LIMITE_FPS, LimiteFps.POR_DEFECTO)
            .takeIf { it in LimiteFps.OPCIONES } ?: LimiteFps.POR_DEFECTO

    fun setModoAhorro(modo: ModoAhorro) = prefs.edit { putString(Constants.KEY_MODO_AHORRO, modo.clave) }

    fun getModoAhorro(): ModoAhorro = ModoAhorro.desde(prefs.getString(Constants.KEY_MODO_AHORRO, null))

    /** Resolución elegida para un importado que va lento, en lugar de la de su `.json`. */
    fun saveEscala(shaderId: String, escala: Float) = prefs.edit { putFloat(claveEscala(shaderId), escala) }

    fun getEscala(shaderId: String): Float? =
        claveEscala(shaderId).let { if (prefs.contains(it)) prefs.getFloat(it, 1f) else null }

    private fun claveEscala(shaderId: String) = "${shaderId}_escala_elegida"

    /** Borra todos los ajustes de un importado. Sus ids no son nunca el principio de otro. */
    fun olvidar(shaderId: String) = prefs.edit {
        prefs.all.keys.filter { it.startsWith("${shaderId}_") }.forEach { remove(it) }
    }

    fun olvidarCustomShaderCode() = prefs.edit { remove(Constants.KEY_CUSTOM_SHADER_CODE) }

    /** El único importado que cabía antes. Ver [Importados]. */
    fun getCustomShaderCode(): String? {
        return prefs.getString(Constants.KEY_CUSTOM_SHADER_CODE, null)
    }

    fun saveFloatOverride(shaderId: String, key: String, value: Float) {
        val compositeKey = "${shaderId}_$key"
        prefs.edit { putFloat(compositeKey, value) }
    }

    fun getFloatOverride(shaderId: String, key: String): Float? {
        val compositeKey = "${shaderId}_$key"
        if (!prefs.contains(compositeKey)) return null
        return prefs.getFloat(compositeKey, 0f)
    }

    /**
     * Guarda las dos paletas. Los colores sin cambiar no se guardan: así, si cambia el del `.json`,
     * no parecen personalizados.
     */
    fun saveColors(config: ShaderConfig) = prefs.edit {
        config.colorParams.forEach { (key, param) ->
            putColor(lightKey(config.shaderId, key), param.value.takeIf { param.personalizado })
            putColor(darkKey(config.shaderId, key), param.oscuro)
        }
    }

    /** [config] con los colores guardados. Los que no lo estén se quedan como vienen. */
    fun withSavedColors(config: ShaderConfig): ShaderConfig = config.copy(
        colorParams = config.colorParams.mapValues { (key, param) ->
            param.copy(
                value = getColor(lightKey(config.shaderId, key)) ?: param.value,
                oscuro = getColor(darkKey(config.shaderId, key)) ?: param.oscuro
            )
        }
    )

    // La clara conserva la clave de cuando solo había una paleta: lo ya guardado sigue valiendo
    private fun lightKey(shaderId: String, key: String) = "${shaderId}_$key"

    private fun darkKey(shaderId: String, key: String) = "${shaderId}_${key}_en_oscuro"

    private fun SharedPreferences.Editor.putColor(key: String, color: Color?) {
        if (color == null) remove(key) else putLong(key, color.value.toLong())
    }

    private fun getColor(key: String): Color? =
        if (prefs.contains(key)) Color(prefs.getLong(key, 0).toULong()) else null

    fun saveReaccionApagada(shaderId: String, reaccion: Reaccion, apagada: Boolean) {
        val clave = claveReaccion(shaderId, reaccion)
        prefs.edit { if (apagada) putBoolean(clave, true) else remove(clave) }
    }

    fun getReaccionesApagadas(shaderId: String): Set<Reaccion> =
        Reaccion.entries.filterTo(mutableSetOf()) { prefs.getBoolean(claveReaccion(shaderId, it), false) }

    private fun claveReaccion(shaderId: String, reaccion: Reaccion) =
        "${shaderId}_reaccion_${reaccion.clave}_apagada"
}
