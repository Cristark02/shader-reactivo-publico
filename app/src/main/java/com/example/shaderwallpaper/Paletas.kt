package com.example.shaderwallpaper

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color

/**
 * Tono y saturación de un fondo donde un color suelto no tiene sentido. Se guardan dentro de un
 * [Color], y así valen para ellos las dos paletas, el guardado y el envío al shader: el rojo es el
 * giro del tono (de 0 a 1, una vuelta) y el verde, la saturación (1 llega a [SATURACION_MAXIMA]).
 *
 * @param tono el que domina en el fondo sin tocar, en grados. Las paletas giran desde él.
 * @param tonoOscuro lo mismo en modo oscuro.
 */
data class Tinte(val tono: Float, val tonoOscuro: Float) {
    fun de(oscuro: Boolean) = if (oscuro) tonoOscuro else tono

    companion object {
        const val SATURACION_MAXIMA = 1.5f

        /** 170/255 de 1,5 es justo 1: el fondo sale idéntico al original. */
        val NEUTRO = Color(0xFF00AA00)

        fun color(giro: Float, saturacion: Float) =
            Color(giro.mod(360f) / 360f, (saturacion / SATURACION_MAXIMA).coerceIn(0f, 1f), 0f)

        fun giro(color: Color) = color.red * 360f
        fun saturacion(color: Color) = color.green * SATURACION_MAXIMA

        /** El giro va por el camino corto: de 350° a 10° se pasa por 0, no por todos los colores. */
        internal fun mezcla(a: Color, b: Color, t: Float): Color {
            val salto = (b.red - a.red + 0.5f).mod(1f) - 0.5f
            return Color((a.red + salto * t).mod(1f), a.green + (b.green - a.green) * t, 0f)
        }
    }
}

/**
 * Paletas ya hechas del selector. No son colores fijos: se adaptan a cada fondo conservando lo claro
 * u oscuro que era cada color, para que se sigan distinguiendo entre sí y del fondo.
 *
 * @param acentos para los colores vivos, por turnos.
 * @param neutro para los grises, blancos y negros.
 * @param luz cuánto baja el brillo en la pestaña clara.
 */
enum class Paleta(
    @param:StringRes val etiqueta: Int,
    val acentos: List<Color>,
    val neutro: Color,
    val luz: Float = 1f,
    val saturacion: Float = 1f
) {
    ORIGINAL(R.string.paleta_original, emptyList(), Color.White),
    AERO(
        R.string.paleta_aero, listOf(Color(0xFF1C86DC), Color(0xFF4FA81E), Color(0xFF35C4D8)),
        neutro = Color(0xFFD6EBFF)
    ),
    DORFIC(
        R.string.paleta_dorfic, listOf(Color(0xFFFF7A1A), Color(0xFFE0301E), Color(0xFFFFB347)),
        neutro = Color(0xFFF3EDE4), saturacion = 1.2f
    ),
    NOCHE(
        R.string.paleta_noche, listOf(Color(0xFF3550C8), Color(0xFF7A45C0), Color(0xFF2F86A8)),
        neutro = Color(0xFFA9B4EA), luz = 0.5f, saturacion = 0.8f
    )
}

/** Pone [paleta] en la pestaña clara o en la oscura. La otra no se toca. */
fun ShaderConfig.conPaleta(paleta: Paleta, oscuro: Boolean): ShaderConfig {
    val limpia = conColoresOriginales(oscuro)
    if (paleta == Paleta.ORIGINAL) return limpia
    // Siempre desde los del fondo, no desde lo elegido: pulsar dos paletas seguidas no acumula
    val originales = conColoresOriginales(false).conColoresOriginales(true).colores(oscuro)
    // Si todos son grises, el más claro toma el color: si no, la paleta apenas se notaría
    val sinColor = originales.none { (clave, color) ->
        colorParams.getValue(clave).let { it.tinte != null || it.acento } || viveza(color) >= NEUTRO_HASTA
    }
    val elegido = if (sinColor) originales.maxByOrNull { brillo(it.value) }?.key else null
    // Los oscuros llevan algo del color principal: en ellos el matiz del neutro no se vería
    val neutroOscuro = mezcla(paleta.neutro, paleta.acentos.firstOrNull() ?: paleta.neutro, 0.5f)
    // Por turnos en el orden del .json: el primero suele ser el que más se ve
    // En oscuro los colores ya vienen bajos
    val luz = if (oscuro) 1f else paleta.luz
    var turno = 0
    return originales.entries.fold(limpia) { config, (clave, original) ->
        val param = colorParams.getValue(clave)
        val nuevo = when {
            param.tinte != null ->
                Tinte.color(tono(paleta.acentos[0]) - param.tinte.de(oscuro), paleta.saturacion)
            param.acento -> paleta.acentos[turno++ % paleta.acentos.size]
            viveza(original) < NEUTRO_HASTA && clave != elegido ->
                conBrillo(
                    if (brillo(original) < NEUTRO_OSCURO) neutroOscuro else paleta.neutro,
                    (brillo(original) * luz).coerceIn(NEUTRO_MIN, NEUTRO_MAX)
                )
            else -> {
                val acento = paleta.acentos[turno++ % paleta.acentos.size]
                conBrillo(acento, (brillo(original) + brillo(acento)) / 2 * luz)
            }
        }
        config.conColor(clave, nuevo, oscuro)
    }
}

/** La que está puesta en esa pestaña, o null si los colores son otros. */
fun ShaderConfig.paletaPuesta(oscuro: Boolean): Paleta? =
    Paleta.entries.firstOrNull { conPaleta(it, oscuro) == this }

private const val NEUTRO_HASTA = 0.2f
private const val NEUTRO_OSCURO = 0.3f

// En el negro y el blanco puros no cabe ningún matiz
private const val NEUTRO_MIN = 0.03f
private const val NEUTRO_MAX = 0.95f

private fun viveza(c: Color) = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)

/** El mismo color con otro brillo: hacia el negro o, si no llega, hacia el blanco. */
private fun conBrillo(color: Color, destino: Float): Color {
    val tiene = brillo(color)
    if (destino <= tiene) {
        val f = destino / tiene
        return Color(color.red * f, color.green * f, color.blue * f)
    }
    val t = ((destino - tiene) / (1f - tiene)).coerceIn(0f, 1f)
    return Color(color.red + (1 - color.red) * t, color.green + (1 - color.green) * t, color.blue + (1 - color.blue) * t)
}

/** Tono de un color, en grados. */
internal fun tono(c: Color): Float {
    val max = maxOf(c.red, c.green, c.blue)
    val d = viveza(c)
    if (d == 0f) return 0f
    val sexto = when (max) {
        c.red -> (c.green - c.blue) / d
        c.green -> (c.blue - c.red) / d + 2f
        else -> (c.red - c.green) / d + 4f
    }
    return (sexto * 60f).mod(360f)
}
