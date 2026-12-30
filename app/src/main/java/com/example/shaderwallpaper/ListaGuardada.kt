package com.example.shaderwallpaper

import android.content.Context
import android.util.Log

/**
 * «Mi lista» con los ajustes del móvil: la guarda y cambia el fondo cuando toca. No hay alarmas:
 * el fondo pregunta con [revisar] al encenderse la pantalla. Se puede usar desde cualquier hilo.
 */
class ListaGuardada(context: Context) {
    private val context = context.applicationContext
    private val store = WallpaperSettingsStore(this.context)

    /** @return true si ha cambiado el fondo. */
    fun revisar(): Boolean = synchronized(CERROJO) {
        val lista = store.getLista()
        // Con dos fondos a la vez, inicio y bloqueo, preguntan los dos: al segundo ya no le toca
        if (!lista.activa || !lista.toca(hoy(), fallaElPuesto = !vale(store.getWallpaperId()))) false
        else avanzar(lista)
    }

    /** El botón «Siguiente». El que venía después se queda para el próximo cambio. */
    fun siguiente(): Boolean = synchronized(CERROJO) { avanzar(store.getLista()) }

    private fun avanzar(lista: ListaFondos): Boolean {
        val nueva = lista.avanzar(hoy(), ::vale)
        val id = nueva?.ultimo
        if (id == null) {
            Log.w(TAG, "LISTA sin ningún fondo que valga")
            return false
        }
        Log.i(TAG, "LISTA pone $id")
        store.setLista(nueva, fondo = id)
        return true
    }

    fun cambiar(cambio: (ListaFondos) -> ListaFondos) = synchronized(CERROJO) {
        val antes = store.getLista()
        val nueva = cambio(antes)
        if (nueva != antes) store.setLista(nueva)
    }

    fun activar(activa: Boolean) =
        cambiar { if (activa) it.activar(store.getWallpaperId(), hoy()) else it.desactivar() }

    fun conCadencia(cada: Cadencia) = cambiar { it.conCadencia(cada, hoy()) }

    /** @return true si la lista estaba en marcha y se ha parado. */
    fun elegidoAMano(id: String): Boolean = synchronized(CERROJO) {
        val antes = store.getLista()
        val nueva = antes.elegidoAMano(id)
        if (nueva != antes) store.setLista(nueva)
        antes.activa && !nueva.activa
    }

    /** Se ha borrado [id]. Si era el que se veía, la lista pone otro. */
    fun borrado(id: String, puesto: Boolean): Boolean = synchronized(CERROJO) {
        cambiar { it.quitar(id) }
        val lista = store.getLista()
        puesto && lista.activa && avanzar(lista)
    }

    /** Existe y no ha fallado. Los importados, además, tienen que haberse visto bien en el editor. */
    fun vale(id: String): Boolean {
        if (!Importados.esImportado(id)) {
            return runCatching { context.assets.open("shaders/$id.json").close() }.isSuccess
        }
        val config = Importados(context).cargar(id) ?: return false
        val seguridad = Seguridad.de(context)
        return !seguridad.bloqueado(id) && seguridad.probado(id, config.fragmentShaderCode)
    }

    private fun hoy() = diaDe(System.currentTimeMillis())

    private companion object {
        const val TAG = "ListaFondos"
        val CERROJO = Any()
    }
}
