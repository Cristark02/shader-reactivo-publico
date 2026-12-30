package com.example.shaderwallpaper

/**
 * Valores del estado del móvil que recibe un shader: de 0 a 1, salvo la hora, la posición del sol
 * (en grados) y las edades (`…Age`, segundos desde que ocurrió algo). Por defecto, en reposo: de día, sin cargar, batería llena,
 * linterna apagada y móvil desbloqueado.
 */
data class EstadoMovil(
    val dark: Float = 0f,
    val night: Float = 0f,
    val hour: Float = 12f,
    val sunAlt: Float = 60f,
    val sunAz: Float = 180f,
    val charging: Float = 0f,
    val battery: Float = 1f,
    val torch: Float = 0f,
    val plugAge: Float = SIN_EVENTO,
    val torchAge: Float = SIN_EVENTO,
    val locked: Float = 0f,
    val wakeAge: Float = SIN_EVENTO,
    val unlockAge: Float = SIN_EVENTO
) {
    fun uniforms(): Map<String, Float> = UNIFORMS.mapValues { (_, leer) -> leer(this) }

    /** El mismo estado con otros valores en los que se nombran. */
    fun con(valores: Map<String, Float>): EstadoMovil =
        if (valores.isEmpty()) this else desde(uniforms() + valores)

    companion object {
        /** Segundos «desde que ocurrió» algo que no ha ocurrido. */
        const val SIN_EVENTO = 1000f

        val REPOSO = EstadoMovil()

        /** Nombre en el shader de cada valor. */
        val UNIFORMS: Map<String, (EstadoMovil) -> Float> = mapOf(
            "u_dark" to EstadoMovil::dark,
            "u_night" to EstadoMovil::night,
            "u_hour" to EstadoMovil::hour,
            "u_sun_alt" to EstadoMovil::sunAlt,
            "u_sun_az" to EstadoMovil::sunAz,
            "u_charging" to EstadoMovil::charging,
            "u_battery" to EstadoMovil::battery,
            "u_torch" to EstadoMovil::torch,
            "u_plug_age" to EstadoMovil::plugAge,
            "u_torch_age" to EstadoMovil::torchAge,
            "u_locked" to EstadoMovil::locked,
            "u_wake_age" to EstadoMovil::wakeAge,
            "u_unlock_age" to EstadoMovil::unlockAge
        )

        /** Lee los valores por su nombre en el shader; los que falten quedan en reposo. */
        fun desde(valores: Map<String, Float>): EstadoMovil {
            fun v(nombre: String) = valores[nombre] ?: UNIFORMS.getValue(nombre)(REPOSO)
            return EstadoMovil(
                dark = v("u_dark"),
                night = v("u_night"),
                hour = v("u_hour"),
                sunAlt = v("u_sun_alt"),
                sunAz = v("u_sun_az"),
                charging = v("u_charging"),
                battery = v("u_battery"),
                torch = v("u_torch"),
                plugAge = v("u_plug_age"),
                torchAge = v("u_torch_age"),
                locked = v("u_locked"),
                wakeAge = v("u_wake_age"),
                unlockAge = v("u_unlock_age")
            )
        }
    }
}
