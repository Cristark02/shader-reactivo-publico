package com.example.shaderwallpaper

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch

class WallpaperViewModel(application: Application) : AndroidViewModel(application) {

    // List of all loaded wallpapers found in assets/shaders/*.json
    private val _availableWallpapers = MutableStateFlow<List<ShaderConfig>>(emptyList())
    val availableWallpapers: StateFlow<List<ShaderConfig>> = _availableWallpapers.asStateFlow()

    // The currently active wallpaper configuration
    private val _shaderConfig = MutableStateFlow(ShaderConfig.DEFAULT_CONFIG)

    val shaderConfig: StateFlow<ShaderConfig> = _shaderConfig.asStateFlow()

    private val listaGuardada = ListaGuardada(application)
    private val _lista = MutableStateFlow(ListaFondos())
    val lista: StateFlow<ListaFondos> = _lista.asStateFlow()

    /** Id del fondo que se ve, o se vería, en el inicio. */
    private val _puesto = MutableStateFlow("")
    val puesto: StateFlow<String> = _puesto.asStateFlow()

    // La lista también la cambia el fondo, al encender la pantalla
    private val prefs = application.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
    private val alCambiarAjustes = SharedPreferences.OnSharedPreferenceChangeListener { _, clave ->
        if (clave == Constants.KEY_LISTA || clave == Constants.KEY_ACTIVE_WALLPAPER_ID) leerLista()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(alCambiarAjustes)
        leerLista()
    }

    override fun onCleared() = prefs.unregisterOnSharedPreferenceChangeListener(alCambiarAjustes)

    private fun leerLista() {
        val store = WallpaperSettingsStore(prefs)
        _lista.value = store.getLista()
        _puesto.value = store.getWallpaperId()
    }

    fun cambiarLista(cambio: (ListaFondos) -> ListaFondos) = listaGuardada.cambiar(cambio)

    fun activarLista(activa: Boolean) = listaGuardada.activar(activa)

    fun cadenciaLista(cada: Cadencia) = listaGuardada.conCadencia(cada)

    fun siguienteDeLista() {
        listaGuardada.siguiente()
    }

    // Reacciones elegidas en la galería. Aquí, para que siga puesto al volver de un shader
    private val _filtro = MutableStateFlow<Set<Reaccion>>(emptySet())
    val filtro: StateFlow<Set<Reaccion>> = _filtro.asStateFlow()

    fun alternarFiltro(reaccion: Reaccion) =
        _filtro.update { if (reaccion in it) it - reaccion else it + reaccion }

    private val _importacion = MutableStateFlow<Importacion?>(null)

    /** Lo último que se ha importado, hasta que el usuario lo vea. */
    val importacion: StateFlow<Importacion?> = _importacion.asStateFlow()

    // Lo que se importe nada más abrir la app no puede adelantarse a esto
    private val arranque = viewModelScope.launch(Dispatchers.IO) {
        loadAvailableWallpapers()

        val store = WallpaperSettingsStore(getApplication<Application>())
        val savedId = store.getWallpaperId()

        val targetId = if (savedId != "default") savedId else _availableWallpapers.value.firstOrNull()?.shaderId

        if (targetId != null) {
            selectWallpaperInternal(targetId)
        }
    }

    private fun loadAvailableWallpapers() {
        _availableWallpapers.value = ShaderRepository.loadAllConfigs(getApplication())
    }

    fun selectWallpaper(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            selectWallpaperInternal(id)
        }
    }

    private fun selectWallpaperInternal(id: String) {
        val configManager = WallpaperConfigurationManager(getApplication())
        _shaderConfig.value = configManager.getMergedConfig(id)
    }

    /** No lo pone de fondo: primero hay que verlo en el editor. */
    fun importar(uris: List<Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            arranque.join()
            val context = getApplication<Application>()
            val (archivos, ilegibles) = Importados.leer(context, uris)
            val resultados = Conversor.convertir(archivos)
            val fallos = (ilegibles + resultados.filterIsInstance<Resultado.Fallo>()).toMutableList()
            val nuevos = resultados.filterIsInstance<Resultado.Listo>().mapNotNull {
                try {
                    Importados(context).guardar(it.json)
                } catch (e: Exception) {
                    Log.e("WallpaperViewModel", "no se puede guardar el importado: $e")
                    fallos += Resultado.Fallo(it.json.optString("name"), Motivo.NO_SE_GUARDA)
                    null
                }
            }
            loadAvailableWallpapers()
            val nombres = _availableWallpapers.value.filter { it.shaderId in nuevos }.map { it.name }
            _importacion.value = Importacion(nuevos, nombres, fallos)
        }
    }

    fun importacionVista() {
        _importacion.value = null
    }

    fun renombrar(id: String, nombre: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                Importados(getApplication<Application>()).renombrar(id, nombre)
            } catch (e: Exception) {
                Log.e("WallpaperViewModel", "no se puede renombrar '$id': $e")
                return@launch
            }
            _shaderConfig.update { if (it.shaderId == id) it.copy(name = nombre.trim()) else it }
            loadAvailableWallpapers()
        }
    }

    /** Si es el que está puesto, pasa a verse el de por defecto. */
    fun borrar(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val store = WallpaperSettingsStore(context)
            val puesto = store.getWallpaperId() == id
            Importados(context).borrar(id)
            if (!listaGuardada.borrado(id, puesto) && puesto) store.setWallpaperId(Constants.DEFAULT_WALLPAPER_ID)
            store.olvidar(id)
            Seguridad.de(context).olvidar(id)
            loadAvailableWallpapers()
        }
    }

    /** Baja la resolución de un importado que va lento. Se guarda al momento, como los interruptores. */
    fun cambiarEscala(escala: Float) {
        val config = _shaderConfig.updateAndGet { it.copy(escala = escala) }
        WallpaperSettingsStore(getApplication<Application>()).saveEscala(config.shaderId, escala)
    }

    // --- Generic Update Actions ---


    /**
     * Updates a float parameter (like "speed" or "density") in the state.
     * This triggers the UI to redraw and the live preview to update.
     */
    fun updateFloatParam(key: String, value: Float) {
        _shaderConfig.update { current ->
            // Create a copy of the map with the new value
            val newMap = current.floatParams.toMutableMap()
            val existingParam = newMap[key]
            if (existingParam != null) {
                newMap[key] = existingParam.copy(value = value)
            }
            current.copy(floatParams = newMap)
        }
    }

    /** Cambia un color de la paleta clara o de la oscura. */
    fun updateColorParam(key: String, color: Color, oscuro: Boolean) =
        _shaderConfig.update { it.conColor(key, color, oscuro) }

    fun restaurarColores(oscuro: Boolean) =
        _shaderConfig.update { it.conColoresOriginales(oscuro) }

    /** Copia los colores de [elegido], que es el mismo fondo con otra paleta. */
    fun ponerColores(elegido: ShaderConfig) = _shaderConfig.update {
        if (it.shaderId == elegido.shaderId) it.copy(colorParams = elegido.colorParams) else it
    }

    /**
     * Enciende o apaga una reacción. A diferencia de los demás ajustes se guarda al momento: si
     * este shader ya es el fondo puesto, lo nota sin tener que volver a ponerlo.
     */
    fun cambiarReaccion(reaccion: Reaccion, encendida: Boolean) {
        val config = _shaderConfig.updateAndGet {
            it.copy(apagadas = if (encendida) it.apagadas - reaccion else it.apagadas + reaccion)
        }
        WallpaperSettingsStore(getApplication<Application>()).saveReaccionApagada(config.shaderId, reaccion, !encendida)
    }

    /**
     * Persists the current configuration to device storage.
     * This allows the LiveWallpaperService to pick up these changes later.
     *
     * @return true si la lista estaba en marcha y se ha pausado por elegir otro fondo.
     */
    fun saveSettingsToDevice(context: Context): Boolean {
        val store = WallpaperSettingsStore(context)
        val config = _shaderConfig.value

        // 1. Save the ID so the wallpaper service knows which JSON to load
        store.setWallpaperId(config.shaderId)

        // 2. Save all float overrides
        config.floatParams.forEach { (key, param) ->
            store.saveFloatOverride(config.shaderId, key, param.value)
        }

        // 3. Save color overrides
        store.saveColors(config)
        return listaGuardada.elegidoAMano(config.shaderId)
    }

    // Default config values to avoid duplication
    companion object {
    }
}

/** @param nuevos sus ids. */
data class Importacion(val nuevos: List<String>, val nombres: List<String>, val fallos: List<Resultado.Fallo>)
