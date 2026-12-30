package com.example.shaderwallpaper

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.location.LocationManagerCompat
import java.util.TimeZone

/**
 * Dónde está el móvil, a unos 10 km, para calcular el sol. Es opcional: sin permiso se estima con
 * la zona horaria.
 *
 * Solo la app, abierta y a la vista, pregunta a Android ([actualizar]). El fondo usa lo guardado,
 * así que nunca hace falta la ubicación en segundo plano. Se guarda en un archivo propio que las
 * copias de seguridad excluyen (ver `res/xml`), y nunca se escribe en el registro.
 */
class UbicacionMovil(private val context: Context) {
    private val prefs = context.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
    private var busqueda: CancellationSignal? = null

    fun permitida(): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISO) == PackageManager.PERMISSION_GRANTED

    /** Null sin permiso, aunque hubiera una guardada, o si aún no se ha encontrado ninguna. */
    fun guardada(): Coordenadas? =
        if (permitida()) Coordenadas.desdeTexto(prefs.getString(CLAVE, null)) else null

    fun coordenadas(): Coordenadas =
        guardada() ?: TimeZone.getDefault().let { coordenadasPorZona(it.id, it.rawOffset) }

    /**
     * Busca la ubicación actual y la guarda. Si se ha retirado el permiso, borra la guardada.
     * [alCambiar] se llama en el hilo principal, y solo si hay una distinta.
     */
    @SuppressLint("MissingPermission") // lo comprueba permitida()
    fun actualizar(alCambiar: () -> Unit) {
        cancelar()
        if (!permitida()) {
            if (prefs.contains(CLAVE)) prefs.edit { remove(CLAVE) }
            return
        }
        val gestor = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        try {
            val disponibles = PROVEEDORES.filter { it in gestor.allProviders }
            val ultima = disponibles.mapNotNull { gestor.getLastKnownLocation(it) }
                .maxByOrNull { it.elapsedRealtimeNanos }
            if (ultima != null) guardar(ultima, alCambiar)
            if (ultima != null && edadMs(ultima) < RECIENTE_MS) return

            val proveedor = disponibles.firstOrNull { gestor.isProviderEnabled(it) } ?: return
            val senal = CancellationSignal().also { busqueda = it }
            LocationManagerCompat.getCurrentLocation(
                gestor, proveedor, senal, ContextCompat.getMainExecutor(context)
            ) { nueva: Location? ->
                if (nueva != null && !senal.isCanceled) guardar(nueva, alCambiar)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "permiso retirado a mitad", e)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "sin proveedor de ubicación", e)
        }
    }

    /** Al dejar de verse la app. */
    fun cancelar() {
        busqueda?.cancel()
        busqueda = null
    }

    private fun guardar(lugar: Location, alCambiar: () -> Unit) {
        val nueva = Coordenadas(lugar.latitude, lugar.longitude).redondeadas()
        if (nueva == guardada()) return
        prefs.edit { putString(CLAVE, nueva.aTexto()) }
        Log.i(TAG, "ubicación actualizada")
        alCambiar()
    }

    private fun edadMs(lugar: Location) =
        (SystemClock.elapsedRealtimeNanos() - lugar.elapsedRealtimeNanos) / 1_000_000

    companion object {
        const val PERMISO = Manifest.permission.ACCESS_COARSE_LOCATION
        private const val TAG = "UbicacionMovil"
        private const val ARCHIVO = "ubicacion"
        private const val CLAVE = "coordenadas"
        private const val RECIENTE_MS = 3_600_000L

        /** «fused» existe desde Android 12; en los anteriores queda la red. */
        private val PROVEEDORES = listOf("fused", LocationManager.NETWORK_PROVIDER)
    }
}
