package com.example.shaderwallpaper

import kotlin.math.PI
import kotlin.math.abs
import kotlin.random.Random

/**
 * Lleva los turnos de un fondo que se dibuja una sola vez y se guarda: qué imagen se ve, cuál se está
 * preparando y cuándo se cambian. Hay dos sitios, 0 y 1: el que se ve ([delante]) y el otro, donde se
 * dibuja la siguiente por franjas, una por fotograma. Así, al desbloquear, ya está lista. No depende
 * de Android ni de OpenGL.
 *
 * @param elegir el instante de la animación original que se dibuja en cada imagen nueva. Recibe el de
 *   la que se está viendo.
 */
class Relevo(private val elegir: (anterior: Float?) -> Float) {
    /** Lo que toca dibujar en un fotograma: la franja [numero] del instante [instante], en [destino]. */
    data class Franja(val numero: Int, val instante: Float, val destino: Int)

    var delante = 0
        private set

    /** El de la imagen que se ve. Null si aún no hay ninguna. */
    var instante: Float? = null
        private set

    private var siguiente: Float? = null
    private var hechas = 0
    private var completa = false
    private var pedida = true
    private var animar = true
    private var fundidoDesde: Long? = null

    /** Todavía no ha salido la imagen pedida. */
    val esperando: Boolean get() = pedida

    /** Queda algo por dibujar o por fundir. */
    val trabajando: Boolean get() = pedida || !completa || fundidoDesde != null

    /** Se quiere una imagen nueva. Con [animar] false, se cambia de golpe: nadie estaba mirando. */
    fun pedir(animar: Boolean) {
        pedida = true
        this.animar = animar
    }

    /** Las imágenes se han perdido o ya no valen: se rehace la que se veía. */
    fun reiniciar() {
        siguiente = instante ?: siguiente
        hechas = 0
        completa = false
        fundidoDesde = null
        pedir(animar = true)
    }

    /** Avanza un fotograma y devuelve lo que hay que dibujar en él, si hay algo. */
    fun fotograma(ahora: Long, franjas: Int): Franja? {
        fundidoDesde?.let {
            if (ahora - it < FUNDIDO_MS) return null // las dos se están viendo
            fundidoDesde = null
        }
        if (completa) {
            if (pedida) {
                delante = 1 - delante
                instante = siguiente
                siguiente = null
                hechas = 0
                completa = false
                pedida = false
                if (animar) fundidoDesde = ahora
            }
            return null
        }
        val cual = siguiente ?: elegir(instante).also { siguiente = it }
        return Franja(hechas, cual, 1 - delante).also {
            hechas++
            completa = hechas >= franjas
        }
    }

    /** Cuánto se ve la de delante sobre la anterior, de 0 a 1. */
    fun mezcla(ahora: Long): Float =
        fundidoDesde?.let { ((ahora - it) / FUNDIDO_MS.toFloat()).coerceIn(0f, 1f) } ?: 1f

    companion object {
        const val FUNDIDO_MS = 1200L
    }
}

/** Cada cuántos segundos vuelve Desire Crystal a su forma más simple. */
const val CICLO_FORMA = (4 * PI).toFloat()

private const val CICLO_CRISTAL = 260f
private const val MARGEN_FORMA = 1.2f
private const val SALTO_MINIMO = 15f

/**
 * Un instante de Desire Crystal, lejos de aquellos en los que solo quedan unas cápsulas lisas y del
 * [anterior], para que no se parezcan.
 */
fun instanteAlAzar(azar: Random = Random.Default, anterior: Float? = null): Float {
    while (true) {
        val t = azar.nextFloat() * CICLO_CRISTAL
        val salto = anterior?.let { abs(t - it) } ?: (CICLO_CRISTAL / 2)
        if (minOf(salto, CICLO_CRISTAL - salto) < SALTO_MINIMO) continue
        if (t % CICLO_FORMA in MARGEN_FORMA..(CICLO_FORMA - MARGEN_FORMA)) return t
    }
}
