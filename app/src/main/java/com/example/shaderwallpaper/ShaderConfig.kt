package com.example.shaderwallpaper

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

data class ShaderFloatParam(
    val value: Float,
    val defaultValue: Float,
    val min: Float,
    val max: Float,
    val description: String
)

/**
 * [defaultValue] es el del `.json`: solo comparando con él se sabe si el usuario lo ha cambiado.
 *
 * @param oscuro el elegido para el modo oscuro. Null: sale de la paleta del `.json` o de oscurecer
 *   [value].
 * @param tinte si no es un color, sino un tono y una saturación.
 * @param acento las paletas le dan un color vivo entero, aunque de fábrica sea blanco («sin teñir»).
 * @param papel cuál de los tres colores de una paleta le toca. Null: por orden.
 * @param papelOscuro lo mismo en la segunda pestaña. Null: igual que [papel].
 * @param gamma si el shader aclara los colores al final, la potencia que lo compensa en las paletas.
 */
data class ShaderColorParam(
    val value: Color,
    val defaultValue: Color = value,
    val oscuro: Color? = null,
    val tinte: Tinte? = null,
    val acento: Boolean = false,
    val papel: Papel? = null,
    val papelOscuro: Papel? = null,
    val gamma: Float = 1f
) {
    val personalizado: Boolean get() = value != defaultValue
}

data class ShaderConfig(
    val shaderId: String,
    val name: String,
    val description: String = "",
    /** Enlace o texto con el origen. */
    val credit: String = "",
    val autor: String = "",
    val licencia: String = "",
    val tags: List<String> = emptyList(),
    val fragmentShaderCode: String,
    val floatParams: Map<String, ShaderFloatParam> = emptyMap(),
    val colorParams: Map<String, ShaderColorParam> = emptyMap(),
    /** A qué reacciona, en el orden de [Reaccion]. De aquí salen las etiquetas. */
    val reacciones: Map<Reaccion, AjusteReaccion> = emptyMap(),
    /** Las que el usuario ha apagado en el editor. Siguen en [reacciones]: el shader sabe hacerlas. */
    val apagadas: Set<Reaccion> = emptySet(),
    /** Parte del ancho y del alto a la que se dibuja, de [ESCALA_MINIMA] a 1. Luego se amplía. */
    val escala: Float = 1f,
    /** Solo en la vista previa del editor: enseña ese modo (o esa hora, ver [reaccionPaletas]), esté como esté el móvil. No se guarda. */
    val vistaOscura: Boolean? = null,
    /** Lo ha traído el usuario: su código puede fallar o ser demasiado pesado. Ver [Seguridad]. */
    val importado: Boolean = false,
    /** Shader pesado que se dibuja una sola vez y se guarda (`still_path`). Ver [ImagenQuieta]. */
    val codigoQuieto: String? = null
) {
    /** Si es `false`, hay que volver a compilar. Cambiar solo los ajustes no lo exige. */
    fun mismoPrograma(otro: ShaderConfig?): Boolean =
        otro != null && shaderId == otro.shaderId && fragmentShaderCode == otro.fragmentShaderCode &&
            codigoQuieto == otro.codigoQuieto

    /** Tamaño al que se dibuja en una vista de [ancho] por [alto]. */
    fun tamanoDibujo(ancho: Int, alto: Int): Pair<Int, Int> {
        val lado = minOf(ancho, alto)
        if (escala >= 1f || lado <= LADO_MINIMO) return ancho to alto
        // Las vistas pequeñas (la galería) ya cuestan poco: reducirlas solo las emborrona
        val real = maxOf(escala, LADO_MINIMO / lado.toFloat())
        return (ancho * real).roundToInt() to (alto * real).roundToInt()
    }

    companion object {
        const val ESCALA_MINIMA = 0.4f

        /** Nunca se dibuja con menos puntos de lado corto: es la escala mínima en 1080. */
        const val LADO_MINIMO = 432

        /** Fondo de reserva: se ve cuando un shader falla o mientras carga el bueno. */
        val DEFAULT_SHADER = """
            #ifdef GL_ES
            precision highp float;
            #endif
            
            uniform vec2 resolution;

            void main() {
                float y = gl_FragCoord.y / max(resolution.y, 1.0);
                gl_FragColor = vec4(mix(vec3(0.05, 0.06, 0.10), vec3(0.16, 0.20, 0.30), y), 1.0);
            }
        """.trimIndent()

        val DEFAULT_CONFIG = ShaderConfig(
            shaderId = Constants.DEFAULT_WALLPAPER_ID,
            name = Constants.FALLBACK_SHADER_NAME,
            description = "Default fallback shader",
            credit = "Unknown",
            tags = listOf("simple"),
            fragmentShaderCode = DEFAULT_SHADER,
            floatParams = mapOf(
                "speed" to ShaderFloatParam(1.0f, 1.0f, 0.1f, 5.0f, "Speed")
            ),
            colorParams = emptyMap()
        )
    }
}
