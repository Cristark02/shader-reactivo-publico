package com.example.shaderwallpaper

/**
 * Lo elegido en el simulador del editor. Solo lo ve la vista previa. La hora manda sobre el sol y
 * la noche, para que nunca se contradigan.
 *
 * @param encendidoEn cuándo se ha pulsado «Encender» (`SystemClock.elapsedRealtime`). Null: nunca.
 * @param desbloqueadoEn lo mismo con «Desbloquear».
 * @param medianoche inicio del día de hoy, en milisegundos UTC.
 */
data class Simulacion(
    val oscuro: Boolean,
    val cargando: Boolean,
    val linterna: Boolean,
    val hora: Float,
    val bateria: Float,
    val bloqueado: Boolean = false,
    val encendidoEn: Long? = null,
    val desbloqueadoEn: Long? = null,
    private val medianoche: Long,
    private val lugar: Coordenadas
) {
    fun estado(): EstadoMovil = EstadoMovil(
        dark = if (oscuro) 1f else 0f,
        hour = hora,
        charging = if (cargando) 1f else 0f,
        battery = bateria,
        torch = if (linterna) 1f else 0f,
        locked = if (bloqueado) 1f else 0f
    ).conSol(instante(hora), lugar)

    val noche: Boolean get() = estado().night > 0.5f

    fun encender(ahora: Long) = copy(encendidoEn = ahora)

    fun bloquear() = copy(bloqueado = true)

    fun desbloquear(ahora: Long) = copy(bloqueado = false, desbloqueadoEn = ahora)

    /** Salta a la hora más oscura o a la más clara del día. */
    fun conNoche(noche: Boolean): Simulacion {
        fun altura(hora: Float) = posicionSol(instante(hora), lugar).altura
        val horas = List(24 * 4) { it / 4f }
        return copy(hora = if (noche) horas.minBy(::altura) else horas.maxBy(::altura))
    }

    private fun instante(hora: Float) = medianoche + (hora * 3_600_000.0).toLong()

    companion object {
        /** Un minuto antes de las 24, que ya sería otro día. */
        const val HORA_MAXIMA = 24f - 1f / 60f

        fun desde(real: EstadoMovil, medianoche: Long, lugar: Coordenadas) = Simulacion(
            oscuro = real.dark > 0.5f,
            cargando = real.charging > 0.5f,
            linterna = real.torch > 0.5f,
            hora = real.hour.coerceIn(0f, HORA_MAXIMA),
            bateria = real.battery,
            medianoche = medianoche,
            lugar = lugar
        )
    }
}

/** 7,5 → «07:30». */
fun textoHora(hora: Float): String {
    val minutos = Math.round(hora * 60)
    return "%02d:%02d".format(java.util.Locale.ROOT, minutos / 60, minutos % 60)
}
