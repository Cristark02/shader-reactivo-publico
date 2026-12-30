package com.example.shaderwallpaper

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

/** Cada cuánto cambia la lista. Los días se cuentan desde el 1 de enero de 1970. */
enum class Cadencia(val clave: String) {
    DIA("dia"), SEMANA("semana"), MES("mes");

    /** Primer día del periodo al que pertenece [dia]: él mismo, su lunes o su día 1. */
    fun inicio(dia: Long): Long = when (this) {
        DIA -> dia
        SEMANA -> dia - (dia + 3).mod(7) // el día 0 fue jueves
        MES -> dia - (calendario(UTC, dia * MS_DIA).get(Calendar.DAY_OF_MONTH) - 1)
    }

    /** El día en que toca el cambio siguiente. */
    fun proximo(dia: Long): Long = when (this) {
        DIA -> dia + 1
        SEMANA -> inicio(dia) + 7
        MES -> inicio(inicio(dia) + 31) // ningún mes tiene más de 31, y el siguiente no es tan corto
    }
}

/** El día que marca el calendario en [zona]. No depende de cuántas horas tenga ese día. */
fun diaDe(ms: Long, zona: TimeZone = TimeZone.getDefault()): Long {
    val local = calendario(zona, ms)
    return calendario(UTC, 0).run {
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        timeInMillis / MS_DIA
    }
}

private val UTC: TimeZone get() = TimeZone.getTimeZone("UTC")
private const val MS_DIA = 86_400_000L

private fun calendario(zona: TimeZone, ms: Long) = java.util.GregorianCalendar(zona).apply { timeInMillis = ms }

/**
 * «Mi lista»: los fondos que se van turnando solos. No depende de Android.
 *
 * @param ultimo el último que ha puesto la lista: el siguiente se busca a partir de él.
 * @param salidos los que ya han salido en esta vuelta. Solo se usa al azar.
 * @param periodo primer día del periodo para el que ya se ha elegido fondo. Null: toca cambiar.
 * @param pausadaAMano se ha parado al elegir un fondo a mano, no con el interruptor.
 */
data class ListaFondos(
    val activa: Boolean = false,
    val ids: List<String> = emptyList(),
    val cada: Cadencia = Cadencia.DIA,
    val azar: Boolean = false,
    val periodo: Long? = null,
    val ultimo: String? = null,
    val salidos: Set<String> = emptySet(),
    val pausadaAMano: Boolean = false
) {
    /** @param fallaElPuesto el fondo que se ve está bloqueado o borrado: no se espera a que acabe el periodo. */
    fun toca(hoy: Long, fallaElPuesto: Boolean = false): Boolean {
        if (!activa || ids.isEmpty()) return false
        if (periodo == null || fallaElPuesto || cada.inicio(hoy) > periodo) return true
        // Viajar al oeste puede devolver al día anterior, y no es un cambio. Más atrás, es que el
        // reloj estaba mal: sin esto, la lista esperaría hasta aquella fecha
        return hoy < periodo - 1
    }

    /** Pasa al siguiente que valga, o null si no vale ninguno. Tras días apagado, avanza solo uno. */
    fun avanzar(hoy: Long, vale: (String) -> Boolean, suerte: Random = Random): ListaFondos? {
        val nuevo: String
        val vuelta: Set<String>
        if (azar) {
            val validos = ids.filter(vale)
            val quedan = validos - salidos
            if (quedan.isNotEmpty()) {
                nuevo = quedan.random(suerte)
                vuelta = salidos + nuevo
            } else {
                // Vuelta nueva, sin repetir justo el que se está viendo
                nuevo = (validos - setOfNotNull(ultimo)).ifEmpty { validos }.randomOrNull(suerte) ?: return null
                vuelta = setOf(nuevo)
            }
        } else {
            val desde = ids.indexOf(ultimo) // -1: empieza por el primero
            nuevo = (1..ids.size).map { ids[(desde + it).mod(ids.size)] }.firstOrNull(vale) ?: return null
            vuelta = setOf(nuevo)
        }
        return copy(ultimo = nuevo, salidos = vuelta, periodo = cada.inicio(hoy))
    }

    /** Si [puesto] es de la lista, sigue desde él; si no, cambiará al encender la pantalla. */
    fun activar(puesto: String, hoy: Long): ListaFondos = when {
        ids.isEmpty() -> this
        puesto in ids -> copy(
            activa = true, pausadaAMano = false, ultimo = puesto, salidos = salidos + puesto, periodo = cada.inicio(hoy)
        )
        else -> copy(activa = true, pausadaAMano = false, periodo = null)
    }

    fun desactivar() = copy(activa = false, pausadaAMano = false)

    /** El usuario ha puesto [id] en el editor. Si es el que ya tocaba, solo ha cambiado sus ajustes. */
    fun elegidoAMano(id: String): ListaFondos =
        if (!activa || (id == ultimo && periodo != null)) this else copy(activa = false, pausadaAMano = true)

    fun conCadencia(nueva: Cadencia, hoy: Long) =
        copy(cada = nueva, periodo = periodo?.let { nueva.inicio(hoy) })

    fun conAzar(nuevo: Boolean) = copy(azar = nuevo, salidos = setOfNotNull(ultimo))

    /** Los que sigan conservan su sitio; los nuevos van al final. */
    fun conMarcados(marcados: List<String>): ListaFondos {
        val quedan = ids.filter { it in marcados }
        return conIds(quedan + marcados.distinct().filter { it !in quedan })
    }

    fun quitar(id: String) = conIds(ids - id)

    /** [pasos]: -1 lo sube uno y 1 lo baja. */
    fun mover(id: String, pasos: Int): ListaFondos {
        val desde = ids.indexOf(id)
        val hasta = desde + pasos
        if (desde < 0 || hasta !in ids.indices) return this
        return copy(ids = ids.toMutableList().apply { add(hasta, removeAt(desde)) })
    }

    private fun conIds(nuevos: List<String>): ListaFondos {
        // Si se quita el último que salió, sigue tocando el que iba detrás de él
        val anterior = if (ultimo == null || ultimo in nuevos) ultimo
        else ids.take(ids.indexOf(ultimo).coerceAtLeast(0)).lastOrNull { it in nuevos }
        return copy(
            ids = nuevos, ultimo = anterior, salidos = salidos.intersect(nuevos.toSet()),
            activa = activa && nuevos.isNotEmpty(), pausadaAMano = pausadaAMano && nuevos.isNotEmpty()
        )
    }

    fun aTexto(): String = JSONObject()
        .put("activa", activa).put("ids", JSONArray(ids)).put("cada", cada.clave).put("azar", azar)
        .put("periodo", periodo ?: JSONObject.NULL).put("ultimo", ultimo ?: JSONObject.NULL)
        .put("salidos", JSONArray(salidos.toList())).put("pausada", pausadaAMano).toString()

    companion object {
        /** Lo que no se entienda, como si no hubiera lista. */
        fun desde(texto: String?): ListaFondos = try {
            val json = JSONObject(texto ?: "{}")
            fun textos(clave: String) =
                json.optJSONArray(clave)?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()
            val ids = textos("ids").distinct()
            ListaFondos(
                activa = json.optBoolean("activa") && ids.isNotEmpty(),
                ids = ids,
                cada = Cadencia.entries.firstOrNull { it.clave == json.optString("cada") } ?: Cadencia.DIA,
                azar = json.optBoolean("azar"),
                periodo = if (json.isNull("periodo")) null else json.getLong("periodo"),
                ultimo = if (json.isNull("ultimo")) null else json.getString("ultimo"),
                salidos = textos("salidos").toSet(),
                pausadaAMano = json.optBoolean("pausada") && ids.isNotEmpty()
            )
        } catch (_: org.json.JSONException) {
            ListaFondos()
        }
    }
}
