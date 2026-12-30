package com.example.shaderwallpaper

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

/** Latitud (norte positivo) y longitud (este positivo), en grados. */
data class Coordenadas(val latitud: Double, val longitud: Double) {
    /** A un decimal, unos 10 km: para el sol sobra y no dice dónde vive nadie. */
    fun redondeadas() = Coordenadas(round(latitud * 10) / 10, round(longitud * 10) / 10)

    fun aTexto() = "$latitud;$longitud"

    companion object {
        /** Null si no hay nada guardado o no es válido. */
        fun desdeTexto(texto: String?): Coordenadas? {
            val partes = texto?.split(';')?.map { it.toDoubleOrNull() ?: return null } ?: return null
            if (partes.size != 2 || partes[0] !in -90.0..90.0 || partes[1] !in -180.0..180.0) return null
            return Coordenadas(partes[0], partes[1])
        }
    }
}

/**
 * Sin permiso de ubicación: la ciudad que da nombre a la zona horaria o, si no está en la tabla,
 * lo que se deduce del huso.
 */
fun coordenadasPorZona(zona: String, desfaseMs: Int): Coordenadas =
    ZONAS[zona] ?: coordenadasPorHuso(desfaseMs)

/**
 * Zona que no está en [ZONAS]: latitud 40 y el meridiano central del huso.
 *
 * @param desfaseMs el del huso sin horario de verano (`TimeZone.rawOffset`).
 */
fun coordenadasPorHuso(desfaseMs: Int): Coordenadas {
    val longitud = desfaseMs / 3_600_000.0 * 15
    return Coordenadas(40.0, if (longitud > 180) longitud - 360 else longitud)
}

/**
 * @property altura grados sobre el horizonte, de -90 a 90.
 * @property direccion grados desde el norte hacia el este, de 0 a 360 (180 = sur).
 */
data class PosicionSol(val altura: Float, val direccion: Float)

/**
 * Fórmula abreviada del Astronomical Almanac: se equivoca en centésimas de grado hasta 2050.
 * No cuenta la refracción (medio grado junto al horizonte).
 *
 * @param cuando milisegundos UTC (`System.currentTimeMillis`).
 */
fun posicionSol(cuando: Long, lugar: Coordenadas): PosicionSol {
    val dias = cuando / 86_400_000.0 - 10_957.5 // desde el 1-1-2000 a las 12:00 UTC
    val anomalia = rad(357.528 + 0.9856003 * dias)
    val ecliptica = rad(280.460 + 0.9856474 * dias + 1.915 * sin(anomalia) + 0.020 * sin(2 * anomalia))
    val inclinacion = rad(23.439 - 0.0000004 * dias)

    val ascension = atan2(cos(inclinacion) * sin(ecliptica), cos(ecliptica))
    val declinacion = asin(sin(inclinacion) * sin(ecliptica))
    val horario = rad((280.46061837 + 360.98564736629 * dias + lugar.longitud).mod(360.0)) - ascension
    val latitud = rad(lugar.latitud)

    val altura = asin(
        (sin(latitud) * sin(declinacion) + cos(latitud) * cos(declinacion) * cos(horario)).coerceIn(-1.0, 1.0)
    )
    val direccion = atan2(
        -cos(declinacion) * sin(horario),
        sin(declinacion) * cos(latitud) - cos(declinacion) * sin(latitud) * cos(horario)
    )
    // El segundo mod: al pasar a Float, 359,99999999 se redondea a 360
    return PosicionSol(
        Math.toDegrees(altura).toFloat(),
        Math.toDegrees(direccion).mod(360.0).toFloat().mod(360f)
    )
}

/** De 0, con el sol en el horizonte, a 1, con el sol 12 grados por debajo. */
fun noche(alturaSol: Float): Float = ((0f - alturaSol) / 12f).coerceIn(0f, 1f)

fun EstadoMovil.conSol(cuando: Long, lugar: Coordenadas): EstadoMovil {
    val sol = posicionSol(cuando, lugar)
    return copy(night = noche(sol.altura), sunAlt = sol.altura, sunAz = sol.direccion)
}

private fun rad(grados: Double) = Math.toRadians(grados)
