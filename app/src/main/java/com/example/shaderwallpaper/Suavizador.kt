package com.example.shaderwallpaper

import kotlin.math.round

/**
 * Lleva un valor a su destino poco a poco, arrancando y frenando con suavidad.
 *
 * @param duracion segundos que tarda cada transición.
 * @param ciclo si el valor da la vuelta (24 para la hora, 360 para una dirección), cada cuánto:
 *   se va por el camino corto.
 */
class Suavizador(inicial: Float, private val duracion: Float, private val ciclo: Float? = null) {
    var valor = inicial
        private set
    var terminado = true
        private set

    private var destino = inicial
    private var origen = inicial
    private var recorrido = 0f
    private var transcurrido = 0f

    /** Empieza a ir hacia [nuevo] desde donde esté. Si ya iba hacia ahí, no hace nada. */
    fun ir(nuevo: Float) {
        if (nuevo == destino) return
        destino = nuevo
        origen = valor
        recorrido = nuevo - valor
        if (ciclo != null) recorrido -= ciclo * round(recorrido / ciclo)
        transcurrido = 0f
        terminado = false
    }

    fun avanzar(dt: Float) {
        if (terminado) return
        transcurrido += dt
        val x = transcurrido / duracion
        if (x >= 1f) return terminar()
        valor = origen + recorrido * x * x * (3f - 2f * x)
        if (ciclo != null) valor = valor.mod(ciclo)
    }

    /** Se planta en el destino sin animar. */
    fun terminar() {
        valor = destino
        terminado = true
    }
}
