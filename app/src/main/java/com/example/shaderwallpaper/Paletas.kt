package com.example.shaderwallpaper

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import kotlin.math.pow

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

/** Pestañas del panel de paletas. */
enum class GrupoPaletas(@param:StringRes val etiqueta: Int) {
    BASICAS(R.string.grupo_basicas),
    AZULES(R.string.grupo_azules),
    CALIDOS(R.string.grupo_calidos),
    VERDES(R.string.grupo_verdes),
    ROSAS(R.string.grupo_rosas),
    NEUTROS(R.string.grupo_neutros);

    val paletas: List<Paleta> get() = Paleta.entries.filter { it.grupo == this }
}

/**
 * Para qué usa un fondo cada color (`role` en el `.json`): así las paletas saben cuál darle.
 * [MEDIO] es una mezcla de principal y acento, para zonas grandes donde el acento taparía el texto.
 */
enum class Papel(val clave: String) { PRINCIPAL("main"), SECUNDARIO("second"), ACENTO("accent"), MEDIO("blend") }

/**
 * Paletas ya hechas del selector. Las hay de dos clases:
 * - Las básicas no son colores fijos: se adaptan a cada fondo conservando lo claro u oscuro que era
 *   cada color. Usan [acentos], [neutro], [luz] y [saturacion].
 * - Las del usuario (N01) traen tres colores para claro y tres para oscuro, y se reparten según el
 *   [Papel] de cada color en el fondo.
 *
 * @param claros principal, secundario y acento, en ese orden. Vacía en las básicas.
 * @param acentos para los colores vivos, por turnos.
 * @param neutro para los grises, blancos y negros.
 * @param luz cuánto baja el brillo en la pestaña clara.
 */
enum class Paleta(
    @param:StringRes val etiqueta: Int,
    val grupo: GrupoPaletas = GrupoPaletas.BASICAS,
    val claros: List<Color> = emptyList(),
    val oscuros: List<Color> = emptyList(),
    val acentos: List<Color> = emptyList(),
    val neutro: Color = Color.White,
    val luz: Float = 1f,
    val saturacion: Float = 1f
) {
    ORIGINAL(R.string.paleta_original),
    AERO(
        R.string.paleta_aero, acentos = listOf(Color(0xFF1C86DC), Color(0xFF4FA81E), Color(0xFF35C4D8)),
        neutro = Color(0xFFD6EBFF)
    ),
    DORFIC(
        R.string.paleta_dorfic, acentos = listOf(Color(0xFFFF7A1A), Color(0xFFE0301E), Color(0xFFFFB347)),
        neutro = Color(0xFFF3EDE4), saturacion = 1.2f
    ),
    NOCHE(
        R.string.paleta_noche, acentos = listOf(Color(0xFF3550C8), Color(0xFF7A45C0), Color(0xFF2F86A8)),
        neutro = Color(0xFFA9B4EA), luz = 0.5f, saturacion = 0.8f
    ),
    AZUL(R.string.paleta_azul, GrupoPaletas.AZULES, trio(0x2F6FDE, 0x1B3F8F, 0x8FD3FF), trio(0x16336B, 0x0B1A3A, 0x4C8DFF)),
    CIELO(R.string.paleta_cielo, GrupoPaletas.AZULES, trio(0x5BB4E5, 0x2E86C1, 0xFFE9B8), trio(0x1B4965, 0x0D2436, 0x7FD1FF)),
    OCEANO(R.string.paleta_oceano, GrupoPaletas.AZULES, trio(0x1F8A9E, 0x0F4C5C, 0xF2C57C), trio(0x0E3B47, 0x071E26, 0x3FC1C9)),
    HIELO(R.string.paleta_hielo, GrupoPaletas.AZULES, trio(0x8DB9D6, 0x5A86A8, 0xF3F7FA), trio(0x24394A, 0x101C26, 0xBFE3F7)),
    ATARDECER(R.string.paleta_atardecer, GrupoPaletas.CALIDOS, trio(0xF08A5D, 0xB83B5E, 0xFFD07A), trio(0x6A2C3E, 0x2A1230, 0xFF9E5E)),
    MELOCOTON(R.string.paleta_melocoton, GrupoPaletas.CALIDOS, trio(0xF0A37F, 0xC96F5A, 0xFFE3C2), trio(0x5C3429, 0x291612, 0xFFB08F)),
    FUEGO(R.string.paleta_fuego, GrupoPaletas.CALIDOS, trio(0xE4572E, 0x9B2226, 0xFFB703), trio(0x5A1A12, 0x240A08, 0xFF6B35)),
    ARENA(R.string.paleta_arena, GrupoPaletas.CALIDOS, trio(0xC9A66B, 0x8C6A3F, 0xF4E3C1), trio(0x463722, 0x1F180E, 0xE0BC7E)),
    VERDE(R.string.paleta_verde, GrupoPaletas.VERDES, trio(0x4FA66B, 0x24704A, 0xD8EE9A), trio(0x1D4A33, 0x0C2419, 0x7BE0A0)),
    MENTA(R.string.paleta_menta, GrupoPaletas.VERDES, trio(0x6FC7AE, 0x3A8F7B, 0xFBE4B5), trio(0x1C4A40, 0x0B241F, 0x8FF0D2)),
    BOSQUE(R.string.paleta_bosque, GrupoPaletas.VERDES, trio(0x4B7350, 0x2A4530, 0xD9A85B), trio(0x1E3323, 0x0C1810, 0x8DBB7A)),
    LIMA(R.string.paleta_lima, GrupoPaletas.VERDES, trio(0x8DB83A, 0x4E7A2A, 0xFFF0A0), trio(0x34491A, 0x17220B, 0xC6F05A)),
    ROSA(R.string.paleta_rosa, GrupoPaletas.ROSAS, trio(0xE77FA6, 0xB84A7A, 0xFFD1C2), trio(0x5E2440, 0x2B1020, 0xFF8FB8)),
    LAVANDA(R.string.paleta_lavanda, GrupoPaletas.ROSAS, trio(0x9A86DB, 0x6250A8, 0xF5C6E8), trio(0x372C66, 0x181230, 0xB9A3FF)),
    VINO(R.string.paleta_vino, GrupoPaletas.ROSAS, trio(0xA83C52, 0x6B2137, 0xF0B98D), trio(0x4A1625, 0x1E0A12, 0xE0607A)),
    NEON(R.string.paleta_neon, GrupoPaletas.ROSAS, trio(0xC13BD9, 0x5B2BD0, 0x35E0E6), trio(0x3D1161, 0x150628, 0xFF4FD8)),
    GRAFITO(R.string.paleta_grafito, GrupoPaletas.NEUTROS, trio(0x7A858F, 0x4A545E, 0xE2B66B), trio(0x2A3036, 0x121518, 0xC9A15A)),
    CAFE(R.string.paleta_cafe, GrupoPaletas.NEUTROS, trio(0x8A6248, 0x54382A, 0xE8CFA8), trio(0x38251B, 0x180F0A, 0xC99A6B)),
    PERLA(R.string.paleta_perla, GrupoPaletas.NEUTROS, trio(0xA9A3B5, 0x777088, 0xF5EBDD), trio(0x35313E, 0x17151C, 0xD6CCE8)),
    TINTA(R.string.paleta_tinta, GrupoPaletas.NEUTROS, trio(0x4C5578, 0x2A3050, 0xE8E4D8), trio(0x1A1F36, 0x0A0C18, 0x8C9BD8));

    fun colores(oscuro: Boolean) = if (oscuro) oscuros else claros

    /** Solo en las que traen tres colores. */
    fun color(papel: Papel, oscuro: Boolean): Color {
        val (principal, secundario, acento) = colores(oscuro)
        return when (papel) {
            Papel.PRINCIPAL -> principal
            Papel.SECUNDARIO -> secundario
            Papel.ACENTO -> acento
            // En claro, con tope: encima van los iconos blancos
            Papel.MEDIO -> mezcla(principal, acento, 0.35f).let { conBrillo(it, minOf(brillo(it), MEDIO_MAX)) }
        }
    }
}

private fun trio(vararg rgb: Long) = rgb.map { Color(it or 0xFF000000) }

/** Pone [paleta] en la pestaña clara o en la oscura. La otra no se toca. */
fun ShaderConfig.conPaleta(paleta: Paleta, oscuro: Boolean): ShaderConfig {
    val limpia = conColoresOriginales(oscuro)
    if (paleta == Paleta.ORIGINAL) return limpia
    if (paleta.claros.isNotEmpty()) return limpia.conTrio(paleta, oscuro)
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

/** Pone [paleta] en claro y, si el fondo tiene segunda paleta, también en oscuro. */
fun ShaderConfig.conPaletaEnTodo(paleta: Paleta): ShaderConfig {
    val clara = conPaleta(paleta, false)
    return if (reaccionPaletas == null) clara else clara.conPaleta(paleta, true)
}

/** Reparte los tres colores de [paleta] según el papel que tiene cada uno en el fondo. */
private fun ShaderConfig.conTrio(paleta: Paleta, oscuro: Boolean): ShaderConfig {
    val deFabrica = conColoresOriginales(false).conColoresOriginales(true)
    val claros = deFabrica.colores(false)
    val oscuros = deFabrica.colores(true)
    return colorParams.entries.foldIndexed(this) { i, config, (clave, param) ->
        val papel = param.papelOscuro.takeIf { oscuro } ?: param.papel ?: POR_ORDEN[i % POR_ORDEN.size]
        val color = paleta.color(papel, oscuro)
        val claro = claros.getValue(clave)
        val deOscuro = oscuros.getValue(clave)
        val nuevo = when {
            param.tinte != null -> Tinte.color(
                tono(color) - param.tinte.de(oscuro), (saturacion(color) * 1.4f).coerceAtMost(1.1f)
            )
            // Son luces: un color apagado no se vería, y uno casi blanco dejaría el arcoíris de fábrica
            param.acento -> conSaturacion(conLuz(color, if (oscuro) 1f else LUZ_CLARO), (saturacion(color) * 3f).coerceIn(SATURACION_LUZ, SATURACION_LUZ * 2))
            !oscuro -> color
            // De fábrica brilla igual en los dos modos: es una luz, o la oscurece ya el shader
            maximo(deOscuro) >= maximo(claro) * BRILLA_IGUAL ->
                conLuz(color, maxOf(maximo(color), maximo(paleta.color(papel, false))))
            // Que las formas no se pierdan en el fondo
            brillo(color) < brillo(deOscuro) * BRILLO_MINIMO ->
                conLuz(color, maximo(color) * brillo(deOscuro) * BRILLO_MINIMO / brillo(color))
            else -> color
        }
        config.conColor(clave, if (param.gamma == 1f) nuevo else conGamma(nuevo, param.gamma), oscuro)
    }
}

/** La que está puesta en esa pestaña, o null si los colores son otros. */
fun ShaderConfig.paletaPuesta(oscuro: Boolean): Paleta? =
    Paleta.entries.firstOrNull { conPaleta(it, oscuro) == this }

private val POR_ORDEN = listOf(Papel.PRINCIPAL, Papel.SECUNDARIO, Papel.ACENTO)
private const val SATURACION_LUZ = 0.3f
private const val LUZ_CLARO = 0.7f
private const val MEDIO_MAX = 0.6f
private const val BRILLA_IGUAL = 0.75f
private const val BRILLO_MINIMO = 0.7f

private const val NEUTRO_HASTA = 0.2f
private const val NEUTRO_OSCURO = 0.3f

// En el negro y el blanco puros no cabe ningún matiz
private const val NEUTRO_MIN = 0.03f
private const val NEUTRO_MAX = 0.95f

private fun viveza(c: Color) = maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue)

private fun maximo(c: Color) = maxOf(c.red, c.green, c.blue)

private fun saturacion(c: Color) = if (maximo(c) == 0f) 0f else viveza(c) / maximo(c)

/** Mismo tono y saturación, con el canal más alto en [luz]. */
private fun conLuz(c: Color, luz: Float): Color {
    val f = luz / maximo(c).coerceAtLeast(0.01f)
    return Color((c.red * f).coerceAtMost(1f), (c.green * f).coerceAtMost(1f), (c.blue * f).coerceAtMost(1f))
}

/** Le quita blanco hasta llegar al menos a esa saturación. */
private fun conSaturacion(c: Color, minima: Float): Color {
    val tiene = saturacion(c)
    if (tiene == 0f || tiene >= minima) return c
    val alto = maximo(c)
    fun canal(v: Float) = alto - (alto - v) * minima / tiene
    return Color(canal(c.red), canal(c.green), canal(c.blue))
}

private fun conGamma(c: Color, g: Float) = Color(c.red.pow(g), c.green.pow(g), c.blue.pow(g))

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
