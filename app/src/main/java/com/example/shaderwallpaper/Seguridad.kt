package com.example.shaderwallpaper

import android.content.Context
import androidx.core.content.edit

/**
 * Impide que un fondo importado demasiado pesado deje el móvil inservible. Antes de dibujarlo lo
 * apunta como «probando», y lo borra al cabo de unos segundos. Si la app se cierra de golpe, el
 * apunte se queda: la próxima vez se ve el fondo de reserva y no se vuelve a intentar solo.
 *
 * Hay uno por proceso, que comparten la app y el fondo. Se puede usar desde cualquier hilo.
 */
class Seguridad(private val almacen: Almacen) {
    interface Almacen {
        fun leer(clave: String): Set<String>

        /** Tiene que quedar escrito antes de volver: puede que no haya otra ocasión. */
        fun guardar(clave: String, valores: Set<String>)
    }

    private val enPrueba = mutableMapOf<String, Int>() // el mismo puede estar en varias vistas
    private var bloqueados: Set<String>
    private var probados: Set<String>
    private var porAvisar: Set<String>

    init {
        // Lo que siga apuntado viene de otra vez que acabó mal
        val aMedias = almacen.leer(PROBANDO)
        bloqueados = almacen.leer(BLOQUEADOS) + aMedias
        probados = almacen.leer(PROBADOS).filterTo(mutableSetOf()) { it.substringBefore(':') !in bloqueados }
        porAvisar = almacen.leer(POR_AVISAR) + aMedias
        if (aMedias.isNotEmpty()) {
            almacen.guardar(BLOQUEADOS, bloqueados)
            almacen.guardar(PROBADOS, probados)
            almacen.guardar(POR_AVISAR, porAvisar)
            almacen.guardar(PROBANDO, emptySet())
        }
    }

    @Synchronized
    fun bloqueado(id: String) = id in bloqueados

    /** Si ese código ya se ha dibujado unos segundos sin problemas. */
    @Synchronized
    fun probado(id: String, codigo: String) = firma(id, codigo) in probados

    @Synchronized
    fun empezar(id: String) {
        enPrueba[id] = (enPrueba[id] ?: 0) + 1
        if (enPrueba[id] == 1) almacen.guardar(PROBANDO, enPrueba.keys.toSet())
    }

    @Synchronized
    fun acabar(id: String, codigo: String, bien: Boolean) {
        val quedan = (enPrueba[id] ?: return) - 1
        if (quedan > 0) enPrueba[id] = quedan else enPrueba -= id
        if (quedan == 0) almacen.guardar(PROBANDO, enPrueba.keys.toSet())
        if (bien && id !in bloqueados && firma(id, codigo) !in probados) {
            probados = sinEl(id) + firma(id, codigo)
            almacen.guardar(PROBADOS, probados)
        }
    }

    /** Va tan lento que no se debe seguir, aunque la app no se haya cerrado. */
    @Synchronized
    fun bloquear(id: String) {
        if (id in bloqueados) return
        bloqueados = bloqueados + id
        porAvisar = porAvisar + id
        probados = sinEl(id)
        almacen.guardar(BLOQUEADOS, bloqueados)
        almacen.guardar(POR_AVISAR, porAvisar)
        almacen.guardar(PROBADOS, probados)
    }

    /** El usuario quiere probarlo otra vez, o lo ha borrado. */
    @Synchronized
    fun olvidar(id: String) {
        bloqueados = bloqueados - id
        porAvisar = porAvisar - id
        probados = sinEl(id)
        almacen.guardar(BLOQUEADOS, bloqueados)
        almacen.guardar(POR_AVISAR, porAvisar)
        almacen.guardar(PROBADOS, probados)
    }

    /** Los bloqueados de los que aún no se ha enterado el usuario. */
    @Synchronized
    fun avisos(): Set<String> = porAvisar

    @Synchronized
    fun avisado() {
        porAvisar = emptySet()
        almacen.guardar(POR_AVISAR, porAvisar)
    }

    private fun sinEl(id: String) = probados.filterTo(mutableSetOf()) { it.substringBefore(':') != id }

    private fun firma(id: String, codigo: String) = "$id:${codigo.hashCode()}"

    companion object {
        const val PROBANDO = "probando"
        const val BLOQUEADOS = "bloqueados"
        const val PROBADOS = "probados"
        const val POR_AVISAR = "por_avisar"

        @Volatile
        private var unica: Seguridad? = null

        fun de(context: Context): Seguridad = unica ?: synchronized(this) {
            unica ?: Seguridad(EnAjustes(context.applicationContext)).also { unica = it }
        }
    }

    /** Aparte de los demás ajustes: el fondo se recarga cada vez que aquellos cambian. */
    private class EnAjustes(context: Context) : Almacen {
        private val prefs = context.getSharedPreferences("seguridad", Context.MODE_PRIVATE)

        override fun leer(clave: String): Set<String> = prefs.getStringSet(clave, null).orEmpty().toSet()

        override fun guardar(clave: String, valores: Set<String>) =
            prefs.edit(commit = true) { putStringSet(clave, valores) }
    }
}

/**
 * Los primeros segundos de un fondo importado: cuándo se puede dar por bueno y cuánto cuesta. Los
 * tiempos, en milisegundos. Se puede usar desde cualquier hilo.
 */
class Ensayo(private val duracion: Long = 3000) {
    private var primera: Long? = null
    private var empezada: Long? = null
    private val tiempos = mutableListOf<Float>()
    private var lentasSeguidas = 0

    @Synchronized
    fun empiezaImagen(ahora: Long) {
        empezada = ahora
    }

    /** @return true si va tan lento que hay que quitarlo ya. */
    @Synchronized
    fun acabaImagen(ahora: Long, ms: Float): Boolean {
        empezada = null
        if (ms > INSOPORTABLE) return true
        if (primera == null) {
            primera = ahora // incluye el arranque: no cuenta como medida
            return false
        }
        tiempos += ms
        lentasSeguidas = if (ms > MUY_LENTA) lentasSeguidas + 1 else 0
        return lentasSeguidas >= 2
    }

    /** Ha pasado el tiempo y no hay ninguna imagen atascada a medio dibujar. */
    @Synchronized
    fun superado(ahora: Long): Boolean {
        val desde = primera ?: return false
        val enCurso = empezada?.let { ahora - it } ?: 0
        return enCurso < ATASCADA && ahora - desde >= duracion
    }

    /** La imagen del medio, ordenadas por lo que tardan. Null si no hay bastantes. */
    @Synchronized
    fun ms(): Float? = tiempos.sorted().takeIf { it.size >= 5 }?.let { it[it.size / 2] }

    private companion object {
        const val MUY_LENTA = 600f
        const val INSOPORTABLE = 3000f
        const val ATASCADA = 1000L
    }
}

/** A partir de aquí, un fondo gasta demasiado y se propone bajarle la resolución. */
const val MS_LENTO = 25f
private const val MS_OBJETIVO = 18f

/**
 * Lo que costaría a pantalla completa algo que tarda [ms] en una vista más pequeña. Es una
 * aproximación: supone que cuesta lo mismo cada punto.
 */
fun ShaderConfig.msEnPantalla(ms: Float, ancho: Int, alto: Int, pantallaAncho: Int, pantallaAlto: Int): Float {
    val vista = tamanoDibujo(ancho, alto)
    val pantalla = tamanoDibujo(pantallaAncho, pantallaAlto)
    val puntos = vista.first.toFloat() * vista.second
    return if (puntos > 0f) ms * pantalla.first * pantalla.second / puntos else ms
}

/** Resolución a la que [ms] bajaría a algo razonable, o null si ya va bien o no se puede bajar más. */
fun escalaPropuesta(ms: Float, escala: Float): Float? {
    if (ms <= MS_LENTO || escala <= ShaderConfig.ESCALA_MINIMA) return null
    val ideal = escala * kotlin.math.sqrt(MS_OBJETIVO / ms)
    // De 5 en 5 centésimas, hacia abajo
    return (kotlin.math.floor(ideal * 20f) / 20f).coerceIn(ShaderConfig.ESCALA_MINIMA, 0.95f)
        .takeIf { it < escala }
}
