package com.example.shaderwallpaper

/** Cosas que ocurren en un instante, al usar el móvil. */
enum class Suceso { ENCENDIDO, DESBLOQUEO }

/**
 * Deduce cuándo se enciende la pantalla y cuándo se desbloquea el móvil. No depende de Android.
 *
 * Los avisos del sistema pueden llegar tarde, después de que el fondo ya se vea, así que cuenta lo
 * que llegue antes: el aviso o ver el fondo con un estado distinto del último conocido. Lo que
 * llegue después ya no es un cambio, y así cada cosa se cuenta una sola vez.
 *
 * El desbloqueo se descubre de tres maneras, y cuenta la primera: [vigilar], que mira cada poco si
 * sigue bloqueado; [mostrar], si el fondo vuelve ya desbloqueado; y el aviso, [usuarioPresente].
 *
 * Con dos fondos distintos, inicio y bloqueo, hay uno de estos en cada uno.
 */
class SeguimientoBloqueo(
    bloqueado: Boolean,
    private val alBloquear: (bloqueado: Boolean, ocurrioEn: Long) -> Unit,
    private val alSuceder: (suceso: Suceso, ocurrioEn: Long) -> Unit
) {
    var bloqueado = bloqueado
        private set

    private var visible = false

    /** Se ha apagado la pantalla y aún no se ha contado que se encienda. */
    private var apagada = false

    /** Se ha apagado la pantalla y aún no se ha contado ningún desbloqueo. */
    private var porDesbloquear = false

    private var encendidaEn = MotorEstado.DESDE_SIEMPRE
    private var avisoEn = MotorEstado.DESDE_SIEMPRE

    /** El fondo se ve con el móvil bloqueado: hay que llamar a [vigilar] cada poco. */
    val porVigilar get() = visible && bloqueado && !apagada

    /** @param conClave el móvil tiene PIN, patrón o contraseña. */
    fun mostrar(ahora: Long, bloqueado: Boolean, conClave: Boolean) {
        visible = true
        if (apagada) {
            apagada = false
            encendidaEn = ahora
            alSuceder(Suceso.ENCENDIDO, ahora)
        }
        comprobar(ahora, bloqueado)
        // Huella directa: la pantalla se acaba de encender y nadie ha visto el bloqueo. Si se
        // encendió hace rato, es que se vuelve de una app
        val reciente = ahora - encendidaEn <= MotorEstado.DESBLOQUEO_RECIENTE_MS
        if (!bloqueado && porDesbloquear && conClave && reciente) desbloquear(ahora)
    }

    fun vigilar(ahora: Long, bloqueado: Boolean) {
        if (porVigilar) comprobar(ahora, bloqueado)
    }

    fun ocultar() {
        visible = false
    }

    /** El bloqueo suele llegar un poco después de apagarse: aquí aún puede no estar puesto. */
    fun pantallaApagada(ahora: Long, bloqueado: Boolean) {
        apagada = true
        porDesbloquear = true
        avisoEn = MotorEstado.DESDE_SIEMPRE
        poner(ahora, bloqueado)
    }

    fun pantallaEncendida(ahora: Long, bloqueado: Boolean) {
        // Si el fondo ya se estaba viendo, ponerlo ahora en negro sería un parpadeo
        if (apagada && !visible) alSuceder(Suceso.ENCENDIDO, ahora)
        if (apagada) encendidaEn = ahora
        apagada = false
        comprobar(ahora, bloqueado)
    }

    /**
     * Android avisa de que hay alguien delante. Con la huella puede ser lo único que llegue: nadie
     * ha visto el móvil bloqueado. Sin bloqueo también avisa, cada vez que se enciende la pantalla.
     *
     * @param conClave el móvil tiene PIN, patrón o contraseña.
     */
    fun usuarioPresente(ahora: Long, conClave: Boolean) {
        if (bloqueado || (porDesbloquear && conClave)) desbloquear(ahora)
        porDesbloquear = false
        avisoEn = ahora
    }

    private fun comprobar(ahora: Long, nuevo: Boolean) {
        // El aviso llega medio segundo antes de que Android dé el bloqueo por quitado
        if (nuevo && !bloqueado && ahora - avisoEn <= MARGEN_AVISO_MS) return
        if (bloqueado && !nuevo) desbloquear(ahora) else poner(ahora, nuevo)
    }

    private fun desbloquear(ahora: Long) {
        porDesbloquear = false
        alSuceder(Suceso.DESBLOQUEO, ahora)
        poner(ahora, false)
    }

    private fun poner(ahora: Long, nuevo: Boolean) {
        if (bloqueado == nuevo) return
        bloqueado = nuevo
        alBloquear(nuevo, ahora)
    }

    private companion object {
        const val MARGEN_AVISO_MS = 1500L
    }
}

/** Segundos que tarda el fondo en aparecer al encender la pantalla. */
const val DURACION_ENCENDIDO = 0.7f

/** Lo mismo si ya se ha desbloqueado: con huella directa, el negro taparía el efecto. */
const val DURACION_ENCENDIDO_DIRECTO = 0.2f

/** Segundos que dura el impulso de velocidad al desbloquear. */
const val DURACION_IMPULSO = 1.2f

private const val BRILLO_BLOQUEADO = 0.85f

/** Lo que hace el motor en los fondos que no traen lo suyo en `reactions`. */
val AJUSTES_COMUNES = mapOf(
    Reaccion.WAKE to AjusteReaccion(),
    Reaccion.LOCKED to AjusteReaccion(ritmo = 0.5f),
    Reaccion.UNLOCK to AjusteReaccion(ritmo = 3f)
)

/** De 1, justo al desbloquear, a 0. */
fun impulso(desdeDesbloqueo: Float): Float = 1f - escalon(desdeDesbloqueo / DURACION_IMPULSO)

/** Opacidad de la capa negra que va encima del fondo. En reposo, 0 exacto: no se dibuja. */
fun ShaderConfig.velo(estado: EstadoMovil): Float {
    var brillo = 1f
    if (Reaccion.WAKE !in reacciones) {
        val aparecer = escalon(estado.wakeAge / DURACION_ENCENDIDO)
        val directo = if (estado.unlockAge > estado.wakeAge) 0f
        else escalon(estado.unlockAge / DURACION_ENCENDIDO_DIRECTO)
        brillo *= maxOf(aparecer, directo)
    }
    if (Reaccion.LOCKED !in reacciones) brillo *= 1f - (1f - BRILLO_BLOQUEADO) * estado.locked
    return (1f - brillo).coerceIn(0f, 1f)
}

private fun escalon(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
