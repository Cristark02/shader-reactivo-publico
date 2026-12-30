package com.example.shaderwallpaper

/**
 * Convierte los cambios del móvil en valores suaves para el shader y lleva el tiempo de la
 * animación. No depende de Android: el reloj se le pasa siempre en milisegundos, y tiene que ser
 * uno que siga contando con el móvil dormido (`SystemClock.elapsedRealtime`).
 *
 * [cambiar] se llama siempre desde el mismo hilo (el principal) y [fotograma], desde el de OpenGL.
 *
 * @param faseInicial segundo de la animación en el que arranca.
 */
class MotorEstado(faseInicial: Float = 0f) {
    /** Inmutable: pasa de un hilo al otro de una pieza. `cambios[i]` es cuándo cambió `CAMPOS[i]`. */
    private class Objetivo(val estado: EstadoMovil, val cambios: List<Long>)

    @Volatile
    private var objetivo: Objetivo? = null

    /** Frena la animación hasta pararla, o la deja seguir donde estaba. Desde cualquier hilo. */
    @Volatile
    var detenida = false

    // Cuándo ocurrió por última vez cada cosa. Desde cualquier hilo
    @Volatile
    private var encendidoEn = DESDE_SIEMPRE

    @Volatile
    private var desbloqueadoEn = DESDE_SIEMPRE

    // Lo que sigue solo se toca en el hilo de OpenGL
    private val marcha = Suavizador(1f, DURACION_FRENADA) // 1: a su ritmo; 0: parada
    private val suaves = CAMPOS.map { Suavizador(it.leer(EstadoMovil.REPOSO), it.duracion, it.ciclo) }
    private val edadCargador = Edad(EstadoMovil.SIN_EVENTO)
    // Sin tope: hay efectos que se repiten con ella mientras siga encendida
    private val edadLinterna = Edad(Float.MAX_VALUE)
    private val edadEncendido = EdadSuceso("u_wake_age", ENCENDIDO_RECIENTE_MS)
    private val edadDesbloqueo = EdadSuceso("u_unlock_age", DESBLOQUEO_RECIENTE_MS)
    private var ultimo: Long? = null
    private val fijos = arrayOfNulls<Float>(CAMPOS.size) // null: sigue al móvil
    private val fijadoEn = LongArray(CAMPOS.size) { DESDE_SIEMPRE }
    private var faseExacta = faseInicial.toDouble() // en Float se quedaría sin decimales a las pocas horas

    /** Segundos de animación acumulados: es lo que el shader recibe como `time`. */
    val fase: Float get() = faseExacta.toFloat()

    /**
     * Hay una transición a la vista sin terminar. Las de batería, hora y sol no cuentan: son
     * pasos diminutos y continuos, y no merecen mantener animada una vista parada.
     */
    @Volatile
    var enTransicion = false
        private set

    /** Ni la animación avanza ni hay cambios a medias: otro fotograma saldría igual. */
    @Volatile
    var quieto = false
        private set

    /**
     * El móvil se acaba de enchufar, encender o desbloquear y puede quedar a la vista un efecto que
     * se mueve con `u_plug_age`, `u_wake_age` o `u_unlock_age`. Dura más que la transición: sin
     * contarlo, una vista que no está animada lo dejaría a medias.
     */
    var efectoEnMarcha = false
        private set

    /**
     * Fija el estado real del móvil. Las edades (`plugAge`, `wakeAge`…) se ignoran: las calcula el
     * motor.
     * La primera vez se aplica al instante, porque no es un cambio sino el punto de partida.
     *
     * @param ocurrioEn cuándo cambió lo que cambia. Si fue con el fondo oculto hay que dar el
     *   momento real: decide si la transición se anima o se da por hecha.
     */
    fun cambiar(nuevo: EstadoMovil, ocurrioEn: Long) {
        val previo = objetivo
        objetivo = Objetivo(
            nuevo,
            CAMPOS.mapIndexed { i, campo ->
                when {
                    previo == null -> DESDE_SIEMPRE
                    campo.leer(nuevo) != campo.leer(previo.estado) -> ocurrioEn
                    else -> previo.cambios[i]
                }
            }
        )
    }

    /** Se ha encendido la pantalla o se ha desbloqueado el móvil. */
    fun suceder(suceso: Suceso, ocurrioEn: Long) = when (suceso) {
        Suceso.ENCENDIDO -> encendidoEn = ocurrioEn
        Suceso.DESBLOQUEO -> desbloqueadoEn = ocurrioEn
    }

    /**
     * Deja quietos esos valores (nombre en el shader y valor), pase lo que pase en el móvil; los
     * demás lo siguen. Se llama desde el hilo de OpenGL.
     *
     * @param animar false si no es un cambio que se esté viendo, sino el punto de partida.
     */
    fun fijar(valores: Map<String, Float>, ahora: Long, animar: Boolean) {
        CAMPOS.forEachIndexed { i, campo ->
            val nuevo = valores[campo.nombre]
            if (nuevo == fijos[i]) return@forEachIndexed
            fijos[i] = nuevo
            fijadoEn[i] = if (animar) ahora else DESDE_SIEMPRE
        }
        edadEncendido.fijar(valores)
        edadDesbloqueo.fijar(valores)
    }

    private fun destino(i: Int, objetivo: Objetivo) = fijos[i] ?: CAMPOS[i].leer(objetivo.estado)

    private fun cambio(i: Int, objetivo: Objetivo) = maxOf(objetivo.cambios[i], fijadoEn[i])

    /**
     * Avanza hasta [ahora] y devuelve el estado que toca dibujar. [ritmo] es la velocidad de la
     * animación (1 = normal) según ese estado; cambiarlo nunca hace saltar [fase].
     */
    fun fotograma(ahora: Long, ritmo: (EstadoMovil) -> Float = { 1f }): EstadoMovil {
        val dt = ((ahora - (ultimo ?: ahora)) / 1000f).coerceIn(0f, DT_MAXIMO)
        // Con la animación parada tampoco corren los efectos que se repiten con la linterna
        edadLinterna.retrasar(((ahora - (ultimo ?: ahora)) * (1f - marcha.valor)).toLong())
        ultimo = ahora
        marcha.avanzar(dt)
        marcha.ir(if (detenida) 0f else 1f)

        val objetivo = objetivo
        suaves.forEachIndexed { i, suave ->
            suave.avanzar(dt)
            if (objetivo != null) {
                // Tras avanzar: una transición nueva empieza a verse desde cero en este fotograma
                suave.ir(destino(i, objetivo))
                if (ahora - cambio(i, objetivo) > RECIENTE_MS) suave.terminar()
            }
        }
        enTransicion = VISTOSOS.any { !suaves[it].terminado }

        val estado = EstadoMovil(
            dark = suaves[DARK].valor,
            night = suaves[NIGHT].valor,
            hour = suaves[HOUR].valor,
            sunAlt = suaves[SUN_ALT].valor,
            sunAz = suaves[SUN_AZ].valor,
            charging = suaves[CHARGING].valor,
            battery = suaves[BATTERY].valor,
            torch = suaves[TORCH].valor,
            plugAge = edadCargador.leer(ahora, objetivo, CHARGING, suaves[CHARGING].valor),
            torchAge = edadLinterna.leer(ahora, objetivo, TORCH, suaves[TORCH].valor),
            locked = suaves[LOCKED].valor,
            wakeAge = edadEncendido.leer(ahora, encendidoEn),
            unlockAge = edadDesbloqueo.leer(ahora, desbloqueadoEn)
        )
        efectoEnMarcha = estado.plugAge < DURACION_EFECTO || estado.wakeAge < DURACION_ENCENDIDO ||
            estado.unlockAge < DURACION_DESBLOQUEO
        quieto = marcha.valor == 0f && detenida && !enTransicion && !efectoEnMarcha
        faseExacta += dt * ritmo(estado) * marcha.valor
        return estado
    }

    /** Segundos desde que algo se encendió, contados desde que se pudo ver. */
    private inner class Edad(private val tope: Float) {
        private var cambioVisto: Long? = null
        private var inicio = DESDE_SIEMPRE

        fun retrasar(ms: Long) {
            if (inicio != DESDE_SIEMPRE) inicio += ms
        }

        fun leer(ahora: Long, objetivo: Objetivo?, campo: Int, suave: Float): Float {
            if (objetivo != null && destino(campo, objetivo) > 0.5f) {
                val cambio = cambio(campo, objetivo)
                if (cambio != cambioVisto) {
                    cambioVisto = cambio
                    inicio = if (ahora - cambio > RECIENTE_MS) cambio else ahora
                }
            } else if (suave == 0f) {
                // Hasta que no se apaga del todo sigue contando, para no cortar el efecto en seco
                inicio = DESDE_SIEMPRE
            }
            if (inicio == DESDE_SIEMPRE) return EstadoMovil.SIN_EVENTO
            return ((ahora - inicio) / 1000f).coerceIn(0f, tope)
        }
    }

    /** Segundos desde un suceso, contados desde que se pudo ver. */
    private class EdadSuceso(private val nombre: String, private val recienteMs: Long) {
        private var visto = DESDE_SIEMPRE
        private var inicio = DESDE_SIEMPRE
        private var fijo: Float? = null

        fun fijar(valores: Map<String, Float>) {
            fijo = valores[nombre]
        }

        fun leer(ahora: Long, ocurrioEn: Long): Float {
            if (ocurrioEn != visto) {
                visto = ocurrioEn
                inicio = if (ahora - ocurrioEn > recienteMs) ocurrioEn else ahora
            }
            fijo?.let { return it }
            if (inicio == DESDE_SIEMPRE) return EstadoMovil.SIN_EVENTO
            return ((ahora - inicio) / 1000f).coerceIn(0f, EstadoMovil.SIN_EVENTO)
        }
    }

    private class Campo(
        val nombre: String,
        val duracion: Float,
        val ciclo: Float? = null
    ) {
        val leer: (EstadoMovil) -> Float = EstadoMovil.UNIFORMS.getValue(nombre)
    }

    companion object {
        /** Lo máximo que avanza la animación entre dos fotogramas, en segundos. */
        const val DT_MAXIMO = 0.25f

        /** Segundos que tarda la animación en pararse o en volver a su ritmo. */
        const val DURACION_FRENADA = 1.5f

        /** Un cambio más viejo que esto ya no se anima. */
        const val RECIENTE_MS = 3000L

        /** Segundos que dura, como mucho, un efecto al enchufar (Rocaille: 2). */
        const val DURACION_EFECTO = 2.1f

        /** Segundos que dura, como mucho, un efecto al desbloquear. */
        const val DURACION_DESBLOQUEO = 1.6f

        /**
         * Un encendido más viejo que esto ya no se enseña desde el principio. Es corto: con otro
         * fondo en el bloqueo, el de inicio se ve por primera vez al desbloquear, y no debe salir
         * de negro porque la pantalla se encendiera hace un momento.
         */
        const val ENCENDIDO_RECIENTE_MS = 500L

        /** Lo mismo con el desbloqueo, que también puede acabar en una app que tape el fondo. */
        const val DESBLOQUEO_RECIENTE_MS = 1500L

        /** Hora de un cambio que no se sabe cuándo ocurrió: hace muchísimo. */
        const val DESDE_SIEMPRE = Long.MIN_VALUE / 2

        // Posiciones en CAMPOS
        private const val DARK = 0
        private const val NIGHT = 1
        private const val HOUR = 2
        private const val SUN_ALT = 3
        private const val SUN_AZ = 4
        private const val CHARGING = 5
        private const val BATTERY = 6
        private const val TORCH = 7
        private const val LOCKED = 8

        private val CAMPOS = listOf(
            Campo("u_dark", 1.2f),
            Campo("u_night", 1.2f),
            Campo("u_hour", 1.2f, ciclo = 24f),
            Campo("u_sun_alt", 1.2f),
            Campo("u_sun_az", 1.2f, ciclo = 360f),
            Campo("u_charging", 0.6f),
            Campo("u_battery", 1.2f),
            Campo("u_torch", 0.3f),
            Campo("u_locked", 0.8f)
        )
        private val VISTOSOS = listOf(DARK, CHARGING, TORCH, LOCKED)
    }
}
