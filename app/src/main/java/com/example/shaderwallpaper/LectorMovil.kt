package com.example.shaderwallpaper

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.Calendar

/**
 * Lee el estado real del móvil (modo oscuro, cargador, batería, linterna, hora y sol) y avisa de los
 * cambios. Lo usan igual el fondo y las vistas previas. Todo en el hilo principal.
 *
 * Solo escucha entre [mostrar] y [ocultar], salvo la pantalla y el desbloqueo: esos avisos llegan a
 * menudo con el fondo oculto y se escuchan hasta [cerrar], al que hay que llamar al terminar.
 *
 * @param context el del servicio o la actividad: el de la aplicación puede no reflejar el modo oscuro.
 * @param alSuceder recibe cuándo se enciende la pantalla y cuándo se desbloquea. Null si no interesa
 *   (las vistas previas de la app): entonces el móvil consta siempre como desbloqueado.
 */
class LectorMovil(
    private val context: Context,
    private val nombre: String,
    alSuceder: ((Suceso, Long) -> Unit)? = null
) {
    private val hilo = Handler(Looper.getMainLooper())
    private val oyentes = mutableListOf<(EstadoMovil, Long) -> Unit>()
    private val ubicacion = UbicacionMovil(context)
    private val cerradura = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    private var previo = leerAhora(
        EstadoMovil(locked = if (alSuceder != null && estaBloqueado()) 1f else 0f)
    )
    private val seguimiento = SeguimientoEstado(previo, ::avisar)
    private var escuchando = false
    private var cerrado = false

    private val receptorBateria = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // El sistema entrega ya encolados algunos avisos después de darse de baja
            if (escuchando) seguimiento.cambiar(ahora()) { conBateria(it, intent) }
        }
    }

    private val bloqueo = alSuceder?.let { avisarSuceso ->
        SeguimientoBloqueo(
            bloqueado = previo.locked > 0.5f,
            alBloquear = { bloqueado, ocurrioEn ->
                seguimiento.cambiar(ocurrioEn) { it.copy(locked = if (bloqueado) 1f else 0f) }
            },
            alSuceder = { suceso, ocurrioEn ->
                Log.i(TAG, "$nombre: $suceso")
                avisarSuceso(suceso, ocurrioEn)
            }
        )
    }

    private val receptorPantalla = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (cerrado) return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> bloqueo?.pantallaApagada(ahora(), estaBloqueado())
                Intent.ACTION_SCREEN_ON -> bloqueo?.pantallaEncendida(ahora(), estaBloqueado())
                Intent.ACTION_USER_PRESENT ->
                    bloqueo?.usuarioPresente(ahora(), conClave())
            }
            programarVigia()
        }
    }
    private val receptorLinterna = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (escuchando) seguimiento.linterna(ahora(), cameraId, enabled)
        }

        // Otra app está usando la cámara: la linterna no puede estar encendida
        override fun onTorchModeUnavailable(cameraId: String) {
            if (escuchando) seguimiento.linterna(ahora(), cameraId, false)
        }
    }

    /** Mira si sigue bloqueado, solo mientras el fondo se ve así. */
    private val vigia = Runnable {
        bloqueo?.vigilar(ahora(), estaBloqueado())
        programarVigia()
    }

    private fun programarVigia() {
        hilo.removeCallbacks(vigia)
        if (bloqueo?.porVigilar == true) hilo.postDelayed(vigia, CADA_VIGIA_MS)
    }

    private val reloj = object : Runnable {
        override fun run() {
            seguimiento.cambiar(ahora()) { conHora(it) }
            hilo.postDelayed(this, CADA_RELOJ_MS)
        }
    }

    init {
        if (bloqueo != null) {
            // EXPORTED: el de desbloqueo lo manda la interfaz de Android, que cuenta como otra app, y
            // si no, no llega. Son avisos protegidos: ninguna otra app puede enviarlos
            ContextCompat.registerReceiver(
                context, receptorPantalla, FILTRO_PANTALLA, ContextCompat.RECEIVER_EXPORTED
            )
        }
        Log.i(TAG, "$nombre: empieza con ${paraRegistro(previo)}")
    }

    /** Punto de partida del simulador: lo que hay ahora mismo. */
    fun simulacion(): Simulacion {
        val medianoche = Calendar.getInstance().apply {
            listOf(Calendar.HOUR_OF_DAY, Calendar.MINUTE, Calendar.SECOND, Calendar.MILLISECOND)
                .forEach { set(it, 0) }
        }
        return Simulacion.desde(
            seguimiento.estado.copy(hour = horaActual()), medianoche.timeInMillis, ubicacion.coordenadas()
        )
    }

    /** [oyente] recibe enseguida el estado actual y después cada cambio. */
    fun escuchar(oyente: (EstadoMovil, Long) -> Unit) {
        oyentes += oyente
        oyente(seguimiento.estado, ahora())
    }

    fun dejarDeEscuchar(oyente: (EstadoMovil, Long) -> Unit) {
        oyentes -= oyente
    }

    fun mostrar() {
        seguimiento.mostrar(ahora(), ::leerAhora)
        bloqueo?.mostrar(ahora(), estaBloqueado(), conClave())
        programarVigia()
        if (escuchando) return
        escuchando = true
        ContextCompat.registerReceiver(context, receptorBateria, FILTRO_BATERIA, ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            camaras()?.registerTorchCallback(receptorLinterna, hilo)
        } catch (e: RuntimeException) {
            Log.w(TAG, "$nombre: sin linterna", e)
        }
        hilo.postDelayed(reloj, CADA_RELOJ_MS)
        Log.i(TAG, "$nombre: escuchando")
    }

    fun ocultar() {
        seguimiento.ocultar(ahora())
        bloqueo?.vigilar(ahora(), estaBloqueado()) // por si se acaba de desbloquear
        bloqueo?.ocultar()
        programarVigia()
        if (!escuchando) return
        escuchando = false
        context.unregisterReceiver(receptorBateria)
        try {
            camaras()?.unregisterTorchCallback(receptorLinterna)
        } catch (e: RuntimeException) {
            Log.w(TAG, "$nombre: no se pudo soltar la linterna", e)
        }
        hilo.removeCallbacks(reloj)
        Log.i(TAG, "$nombre: en pausa")
    }

    /** La ubicación guardada ha cambiado, y con ella el sol. */
    fun cambioUbicacion() {
        if (escuchando) seguimiento.cambiar(ahora()) { conHora(it) }
    }

    fun cambioConfiguracion(nueva: Configuration) {
        seguimiento.cambiar(ahora()) { it.copy(dark = modoOscuro(nueva)) }
    }

    fun cerrar() {
        ocultar()
        if (bloqueo != null && !cerrado) context.unregisterReceiver(receptorPantalla)
        cerrado = true
        oyentes.clear()
        Log.i(TAG, "$nombre: cerrado")
    }

    private fun avisar(estado: EstadoMovil, ocurrioEn: Long) {
        diferencias(previo, estado).takeIf { it.isNotEmpty() }?.let { Log.i(TAG, "$nombre: $it") }
        previo = estado
        oyentes.toList().forEach { it(estado, ocurrioEn) }
    }

    /** Todo menos la linterna, que Android solo la cuenta por aviso. */
    private fun leerAhora(estado: EstadoMovil): EstadoMovil {
        // Sin receptor no registra nada: devuelve el último aviso de batería
        val bateria = ContextCompat.registerReceiver(
            context, null, FILTRO_BATERIA, ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val leido = conHora(estado.copy(dark = modoOscuro(context.resources.configuration)))
        return if (bateria == null) leido else conBateria(leido, bateria)
    }

    private fun conHora(estado: EstadoMovil): EstadoMovil =
        estado.copy(hour = horaActual()).conSol(System.currentTimeMillis(), ubicacion.coordenadas())

    private fun conBateria(estado: EstadoMovil, aviso: Intent): EstadoMovil = estado.copy(
        charging = if (aviso.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) 1f else 0f,
        battery = nivelBateria(
            aviso.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
            aviso.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        ) ?: estado.battery
    )

    private fun modoOscuro(configuracion: Configuration): Float {
        val noche = configuracion.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return if (noche == Configuration.UI_MODE_NIGHT_YES) 1f else 0f
    }

    private fun estaBloqueado() = cerradura?.isKeyguardLocked == true

    private fun conClave() = cerradura?.isDeviceSecure == true

    private fun horaActual(): Float = Calendar.getInstance().run {
        horaDecimal(get(Calendar.HOUR_OF_DAY), get(Calendar.MINUTE), get(Calendar.SECOND))
    }

    private fun camaras() = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    private fun ahora() = SystemClock.elapsedRealtime()

    private companion object {
        const val TAG = "LectorMovil"
        const val CADA_VIGIA_MS = 100L
        const val CADA_RELOJ_MS = 30_000L
        val FILTRO_PANTALLA = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val FILTRO_BATERIA = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    }
}
