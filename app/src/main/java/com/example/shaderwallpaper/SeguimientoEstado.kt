package com.example.shaderwallpaper

/**
 * Lleva la cuenta del estado real del móvil y de cuándo cambió cada cosa. Es la parte de
 * [LectorMovil] que no depende de Android. Las horas son de `SystemClock.elapsedRealtime`.
 *
 * Un cambio descubierto al volver a ser visible ocurrió en algún momento mientras no se miraba:
 * se da por hecho que fue al ocultarse, así que solo se anima si la ausencia fue corta. El cable es
 * la excepción: cuenta como recién puesto (o quitado) al volver, para que su efecto se llegue a ver.
 * Casi siempre es verdad, porque enchufar enciende la pantalla, y así no hay que vigilarlo oculto.
 *
 * @param avisar recibe el estado completo y cuándo ocurrió el cambio, solo si algo ha cambiado.
 */
class SeguimientoEstado(
    inicial: EstadoMovil,
    private val avisar: (estado: EstadoMovil, ocurrioEn: Long) -> Unit
) {
    var estado = inicial
        private set

    private var visible = false
    private var ocultoDesde = MotorEstado.DESDE_SIEMPRE

    private val flashesEncendidos = mutableSetOf<String>()
    private val flashesLeidos = mutableSetOf<String>()

    /** [leer] actualiza el estado con lo que se puede consultar en el momento. */
    fun mostrar(ahora: Long, leer: (EstadoMovil) -> EstadoMovil) {
        val ocurrioEn = if (visible) ahora else ocultoDesde
        if (!visible) flashesLeidos.clear()
        visible = true
        val leido = leer(estado)
        cambiar(ocurrioEn) { leido.copy(charging = it.charging) }
        cambiar(ahora) { it.copy(charging = leido.charging) }
    }

    fun ocultar(ahora: Long) {
        if (!visible) return
        visible = false
        ocultoDesde = ahora
    }

    fun cambiar(ocurrioEn: Long, cambio: (EstadoMovil) -> EstadoMovil) {
        val nuevo = cambio(estado)
        if (nuevo == estado) return
        estado = nuevo
        avisar(nuevo, ocurrioEn)
    }

    /**
     * Android avisa de cada flash por separado. El primer aviso tras [mostrar] no es un cambio,
     * sino cómo estaba ya: no se sabe desde cuándo.
     */
    fun linterna(ahora: Long, flash: String, encendida: Boolean) {
        val primerAviso = flashesLeidos.add(flash)
        if (encendida) flashesEncendidos += flash else flashesEncendidos -= flash
        cambiar(if (primerAviso) ocultoDesde else ahora) {
            it.copy(torch = if (flashesEncendidos.isEmpty()) 0f else 1f)
        }
    }
}

/** De 0 a 1, o null si Android no da un dato válido. */
fun nivelBateria(nivel: Int, escala: Int): Float? =
    if (nivel < 0 || escala <= 0) null else (nivel / escala.toFloat()).coerceAtMost(1f)

fun horaDecimal(hora: Int, minuto: Int, segundo: Int): Float =
    hora + minuto / 60f + segundo / 3600f

/** Lo que se puede escribir en el registro. El sol no: de su posición se deduce dónde está el móvil. */
fun paraRegistro(estado: EstadoMovil): Map<String, Float> =
    estado.uniforms() - setOf("u_sun_alt", "u_sun_az", "u_night")

/** Lo que cambia de un estado a otro, para el registro. */
fun diferencias(antes: EstadoMovil, despues: EstadoMovil): String {
    val previos = paraRegistro(antes)
    return paraRegistro(despues)
        .filter { (nombre, valor) -> previos[nombre] != valor }
        .map { (nombre, valor) -> "$nombre ${previos[nombre]}→$valor" }
        .joinToString()
}
