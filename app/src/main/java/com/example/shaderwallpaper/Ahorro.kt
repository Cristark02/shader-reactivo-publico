package com.example.shaderwallpaper

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat

/** Qué hace el fondo mientras el móvil está en ahorro de batería. */
enum class ModoAhorro(val clave: String, @param:StringRes val etiqueta: Int) {
    PARAR("parar", R.string.ahorro_parar),
    LENTO("lento", R.string.ahorro_lento),
    IGUAL("igual", R.string.ahorro_igual);

    companion object {
        /** Imágenes por segundo de [LENTO]. */
        const val FPS_LENTO = 15

        fun desde(clave: String?) = entries.find { it.clave == clave } ?: PARAR
    }
}

/**
 * Decide cuándo se dibuja con la animación parada: solo si cambia el modo oscuro, el cargador, la
 * linterna o el bloqueo, o cada cuarto de hora. No depende de Android.
 */
class Quietud {
    private var dibujado: EstadoMovil? = null
    private var hasta = 0L

    /** True si hay que volver a dibujar por este cambio. */
    fun cambio(nuevo: EstadoMovil): Boolean {
        val previo = dibujado
        if (previo != null && previo.dark == nuevo.dark && previo.charging == nuevo.charging &&
            previo.torch == nuevo.torch && previo.locked == nuevo.locked && cuarto(previo) == cuarto(nuevo)
        ) return false
        dibujado = nuevo
        return true
    }

    /** A partir de [ahora] se dibuja un rato, para que las transiciones lleguen al final. */
    fun despertar(ahora: Long) {
        hasta = ahora + MINIMO_MS
    }

    /** @param motorQuieto la animación está parada y no hay ninguna transición a medias. */
    fun puedeParar(ahora: Long, motorQuieto: Boolean) = motorQuieto && ahora >= hasta

    private fun cuarto(estado: EstadoMovil) = (estado.hour * 4).toInt()

    companion object {
        /** Más que la transición más larga del motor (1,2 s): la hora y el sol no avisan al acabar. */
        const val MINIMO_MS = 1500L
    }
}

/** Avisa del ahorro de batería del sistema. Solo escucha entre [mostrar] y [ocultar]. */
class VigilanteAhorro(private val context: Context, private val alCambiar: (Boolean) -> Unit) {
    private val energia = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var escuchando = false
    private val receptor = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (escuchando) alCambiar(activo)
        }
    }

    val activo: Boolean get() = energia?.isPowerSaveMode == true

    fun mostrar() {
        if (!escuchando) {
            escuchando = true
            ContextCompat.registerReceiver(
                context, receptor, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        alCambiar(activo) // ha podido cambiar con el fondo oculto
    }

    fun ocultar() {
        if (!escuchando) return
        escuchando = false
        context.unregisterReceiver(receptor)
    }
}
