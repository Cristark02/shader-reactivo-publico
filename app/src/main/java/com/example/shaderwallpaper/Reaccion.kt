package com.example.shaderwallpaper

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color

/**
 * Cosas del móvil a las que puede reaccionar un shader. Cada una es una etiqueta de la galería.
 *
 * @param clave su nombre en la sección `reactions` del `.json`.
 * @param uniforms los valores que usa el shader cuando la resuelve él. El primero es el principal.
 * @param oscurece si un color personalizado se oscurece con ella; si no, se deja como está.
 * @param intensidad de 0 a 1, para aplicar `colors` y `rate`. Null si no los admite: el nivel de
 *   batería y la posición del sol no son algo que se encienda y se apague.
 */
enum class Reaccion(
    val clave: String,
    @param:StringRes val etiqueta: Int,
    val uniforms: List<String>,
    val oscurece: Boolean = false,
    val intensidad: ((EstadoMovil) -> Float)? = null
) {
    DARK("dark", R.string.reaccion_oscuro, listOf("u_dark"), oscurece = true, intensidad = { it.dark }),
    NIGHT("night", R.string.reaccion_noche, listOf("u_night"), oscurece = true, intensidad = { it.night }),
    CHARGING(
        "charging", R.string.reaccion_cargador, listOf("u_charging", "u_plug_age"),
        intensidad = { it.charging }
    ),
    BATTERY("battery", R.string.reaccion_bateria, listOf("u_battery")),
    TORCH(
        "torch", R.string.reaccion_linterna, listOf("u_torch", "u_torch_age"),
        intensidad = { it.torch }
    ),
    SUN("sun", R.string.reaccion_sol, listOf("u_sun_alt", "u_sun_az")),
    WAKE("wake", R.string.reaccion_desbloqueo, listOf("u_wake_age")),
    LOCKED("locked", R.string.reaccion_desbloqueo, listOf("u_locked"), intensidad = { it.locked }),
    UNLOCK(
        "unlock", R.string.reaccion_desbloqueo, listOf("u_unlock_age"),
        intensidad = { impulso(it.unlockAge) }
    );

    /** La que da la etiqueta y el interruptor: encendido, bloqueo y desbloqueo comparten uno. */
    val principal: Reaccion get() = if (this == WAKE || this == LOCKED) UNLOCK else this
}

/**
 * Las etiquetas y los interruptores del fondo. El desbloqueo está siempre: si el fondo no trae el
 * suyo, lo hace el motor.
 */
val ShaderConfig.etiquetas: Set<Reaccion>
    get() = (reacciones.keys.map { it.principal } + Reaccion.UNLOCK).toSortedSet()

/** Lo que aplica el motor en cada reacción: lo del fondo y, donde no diga nada, lo común. */
private val ShaderConfig.ajustes: Map<Reaccion, AjusteReaccion>
    get() = AJUSTES_COMUNES + reacciones

/**
 * Lo que aplica el motor en una reacción. Vacío: lo resuelve el shader por su cuenta, también en
 * las de bloqueo, donde sustituye al efecto común ([AJUSTES_COMUNES]).
 *
 * @param apagada intensidad con la que se queda al apagar su interruptor. Casi siempre 0; es 1 si
 *   el aspecto original del shader es el de esa reacción (las auroras son de noche).
 * @param brillo parte de la luz que deja pasar una capa negra por encima. Solo en los importados.
 * @param haz fuerza de una luz desde arriba, también por encima. Solo en los importados.
 */
data class AjusteReaccion(
    val colores: Map<String, Color> = emptyMap(),
    val ritmo: Float = 1f,
    val apagada: Float = 0f,
    val brillo: Float = 1f,
    val haz: Float = 0f
)

/** Los valores del estado que no deben moverse porque su reacción está apagada, y dónde se quedan. */
fun ShaderConfig.valoresFijos(): Map<String, Float> = buildMap {
    val reposo = EstadoMovil.REPOSO.uniforms()
    Reaccion.entries.filter { it.principal in apagadas }.forEach { reaccion ->
        reaccion.uniforms.forEach { put(it, reposo.getValue(it)) }
        val apagada = reacciones[reaccion]?.apagada ?: 0f
        if (apagada != 0f) put(reaccion.uniforms.first(), apagada)
    }
    vistaOscura?.let { oscura ->
        val reaccion = reaccionPaletas ?: Reaccion.DARK
        put(reaccion.uniforms.first(), if (oscura) 1f else 0f)
        // La noche y el sol tienen que ir juntos
        if (reaccion == Reaccion.NIGHT) put("u_sun_alt", if (oscura) -30f else 45f)
    }
}

/** Si [reaccion] puede cambiar algo en este shader. Uno importado no la anuncia, pero puede usarla. */
fun ShaderConfig.atiende(reaccion: Reaccion): Boolean =
    reaccion in etiquetas || reaccion.uniforms.any(::nombra)

fun ShaderConfig.atiendeHora(): Boolean =
    atiende(Reaccion.NIGHT) || atiende(Reaccion.SUN) || nombra("u_hour")

internal fun ShaderConfig.nombra(uniform: String) =
    Regex("\\b$uniform\\b").containsMatchIn(fragmentShaderCode)

/** Velocidad de la animación en ese estado; 1 es la normal. */
fun ShaderConfig.ritmo(estado: EstadoMovil): Float {
    var ritmo = 1f
    ajustes.forEach { (reaccion, ajuste) ->
        var fuerza = reaccion.intensidad?.invoke(estado) ?: 0f
        // El impulso del desbloqueo no espera a que se suelte el freno del bloqueo
        if (reaccion == Reaccion.LOCKED) fuerza *= 1f - impulso(estado.unlockAge)
        ritmo *= mezcla(1f, ajuste.ritmo, fuerza)
    }
    return ritmo
}

/** Opacidad de la capa negra de las reacciones básicas de un importado. 0: no se dibuja. */
fun ShaderConfig.sombra(estado: EstadoMovil): Float = 1f - reacciones.entries.fold(1f) { brillo, (reaccion, ajuste) ->
    brillo * mezcla(1f, ajuste.brillo, reaccion.intensidad?.invoke(estado) ?: 0f)
}

/** Fuerza, de 0 a 1, de la luz desde arriba de un importado. 0: no se dibuja. */
fun ShaderConfig.haz(estado: EstadoMovil): Float =
    reacciones.maxOfOrNull { (reaccion, ajuste) -> ajuste.haz * (reaccion.intensidad?.invoke(estado) ?: 0f) } ?: 0f

/**
 * La que separa las dos paletas: el modo oscuro o, en los fondos que solo siguen al sol, la noche.
 * Null: hay una sola paleta.
 */
val ShaderConfig.reaccionPaletas: Reaccion?
    get() = listOf(Reaccion.DARK, Reaccion.NIGHT).firstOrNull { it in reacciones }

/** El color que toca dibujar en ese estado. En reposo es exactamente el elegido. */
fun ShaderConfig.color(clave: String, estado: EstadoMovil): Color {
    val param = colorParams.getValue(clave)
    var color = param.value
    val doble = reaccionPaletas
    reacciones.forEach { (reaccion, ajuste) ->
        val fuerza = reaccion.intensidad?.invoke(estado) ?: 0f
        val paleta = ajuste.colores[clave]
        if (fuerza <= 0f) return@forEach
        val destino = when {
            reaccion == doble && param.oscuro != null -> param.oscuro
            paleta == null -> return@forEach
            !param.personalizado -> paleta
            // Siempre desde el color elegido: con dos a la vez no se oscurece dos veces
            reaccion.oscurece -> oscurecer(param.value, comoDe = param.defaultValue, a = paleta)
            else -> return@forEach
        }
        color = if (param.tinte != null) Tinte.mezcla(color, destino, fuerza) else mezcla(color, destino, fuerza)
    }
    return color
}

/** Los colores de una de las dos paletas, tal y como llegan al shader. */
fun ShaderConfig.colores(oscuro: Boolean): Map<String, Color> {
    val fuerza = if (oscuro) 1f else 0f
    val estado =
        if (reaccionPaletas == Reaccion.NIGHT) EstadoMovil(night = fuerza) else EstadoMovil(dark = fuerza)
    return colorParams.mapValues { (clave, _) -> color(clave, estado) }
}

/** Cambia un color en una de las dos paletas. La otra no se toca. */
fun ShaderConfig.conColor(clave: String, color: Color, oscuro: Boolean): ShaderConfig {
    val param = colorParams[clave] ?: return this
    return copy(
        colorParams = colorParams +
            (clave to if (oscuro) param.copy(oscuro = color) else param.copy(value = color))
    )
}

fun ShaderConfig.conColoresOriginales(oscuro: Boolean): ShaderConfig = copy(
    colorParams = colorParams.mapValues { (_, param) ->
        if (oscuro) param.copy(oscuro = null) else param.copy(value = param.defaultValue)
    }
)

/** Si hay algo que restaurar en esa paleta. */
fun ShaderConfig.coloresCambiados(oscuro: Boolean): Boolean =
    colorParams.values.any { if (oscuro) it.oscuro != null else it.personalizado }

/** Baja [color] en la misma proporción en que la paleta oscura baja el original. */
private fun oscurecer(color: Color, comoDe: Color, a: Color): Color {
    val antes = brillo(comoDe)
    val factor = (if (antes > 0f) brillo(a) / antes else 1f).coerceIn(OSCURECER_MIN, OSCURECER_MAX)
    return Color(color.red * factor, color.green * factor, color.blue * factor)
}

internal fun brillo(c: Color) = 0.299f * c.red + 0.587f * c.green + 0.114f * c.blue

private fun mezcla(a: Float, b: Float, t: Float) = a + (b - a) * t

internal fun mezcla(a: Color, b: Color, t: Float) =
    Color(mezcla(a.red, b.red, t), mezcla(a.green, b.green, t), mezcla(a.blue, b.blue, t))

// Que un color propio siempre se note más oscuro, pero sin llegar a negro
private const val OSCURECER_MIN = 0.15f
private const val OSCURECER_MAX = 0.6f

/** Los que tienen todas las reacciones de [filtro]. */
fun List<ShaderConfig>.conReacciones(filtro: Set<Reaccion>): List<ShaderConfig> =
    filter { it.etiquetas.containsAll(filtro) }

/** Las reacciones que tiene al menos uno, en el orden de [Reaccion]. */
fun List<ShaderConfig>.reaccionesPresentes(): List<Reaccion> =
    Reaccion.entries.filter { r -> any { r in it.etiquetas } }
