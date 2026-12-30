package com.example.shaderwallpaper

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import org.json.JSONObject
import java.io.File

/**
 * Los fondos importados. Cada uno es un `.json` en la carpeta privada de la app, igual que los de
 * serie pero con el código dentro, en `code`.
 */
class Importados(private val carpeta: File) {
    constructor(context: Context) : this(File(context.filesDir, "importados")) {
        traerElAntiguo(context)
    }

    fun ids(): List<String> = carpeta.listFiles { f -> f.extension == "json" }.orEmpty()
        .map { it.nameWithoutExtension }
        .sortedWith(compareBy({ numero(it) }, { it }))

    /** Null si no existe (puede estar borrado) o no se puede leer. */
    fun cargar(id: String): ShaderConfig? {
        if (!archivo(id).isFile) return null
        return try {
            val json = JSONObject(archivo(id).readText())
            ShaderJsonParser.parseConfig(id, json, json.getString("code")).comoImportado()
        } catch (e: Exception) {
            Log.e(TAG, "no se puede leer el importado '$id': $e")
            null
        }
    }

    /** Guarda uno nuevo y devuelve su id. Si el nombre ya está cogido, le añade un número. */
    fun guardar(json: JSONObject): String = synchronized(CERROJO) {
        val id = PREFIJO + ((ids().maxOfOrNull(::numero) ?: 0) + 1)
        val usados = ids().mapNotNull { cargar(it)?.name }
        val nombre = json.optString("name").ifBlank { "Shader" }
        val libre = generateSequence(1) { it + 1 }
            .map { if (it == 1) nombre else "$nombre ($it)" }.first { it !in usados }
        escribir(id, JSONObject(json.toString()).put("name", libre))
        id
    }

    fun renombrar(id: String, nombre: String) = synchronized(CERROJO) {
        escribir(id, JSONObject(archivo(id).readText()).put("name", nombre.trim()))
    }

    fun borrar(id: String) = synchronized(CERROJO) { archivo(id).delete() }

    private fun archivo(id: String) = File(carpeta, "$id.json")

    /** Primero en otro archivo: si el móvil se apaga a medias, no queda uno a medio escribir. */
    private fun escribir(id: String, json: JSONObject) {
        carpeta.mkdirs()
        val nuevo = File(carpeta, "$id.nuevo")
        nuevo.writeText(json.toString())
        check(nuevo.renameTo(archivo(id))) { "no se puede guardar $id" }
    }

    /** Antes solo cabía uno y estaba con los ajustes. Conserva su id, y con él lo que tenga elegido. */
    private fun traerElAntiguo(context: Context) = synchronized(CERROJO) {
        val store = WallpaperSettingsStore(context)
        val codigo = store.getCustomShaderCode() ?: return@synchronized
        try {
            if (!archivo(Constants.CUSTOM_WALLPAPER_ID).exists() && codigo.isNotBlank()) {
                escribir(Constants.CUSTOM_WALLPAPER_ID, antiguo(codigo))
            }
            store.olvidarCustomShaderCode()
        } catch (e: Exception) {
            Log.e(TAG, "no se puede traer el importado antiguo: $e")
        }
    }

    companion object {
        private const val TAG = "Importados"
        private const val PREFIJO = "imp_"

        /** Más grande que esto no es un shader. */
        private const val MAXIMO = 1_000_000

        // La app y el fondo comparten proceso, y pueden tocar los archivos a la vez
        private val CERROJO = Any()

        fun esImportado(id: String) = id.startsWith(PREFIJO) || id == Constants.CUSTOM_WALLPAPER_ID

        private fun numero(id: String) = id.removePrefix(PREFIJO).toIntOrNull() ?: 0

        fun antiguo(codigo: String): JSONObject =
            (Conversor.convertir(listOf(Archivo("Imported Shader", codigo))).single() as? Resultado.Listo)?.json
                // No parece un shader, pero era suyo: se conserva, y la app dirá qué le pasa
                ?: JSONObject().put("name", "Imported Shader").put("code", codigo)

        /** Lee lo elegido en el selector de Android. Un archivo malo no estropea los demás. */
        fun leer(context: Context, uris: List<Uri>): Pair<List<Archivo>, List<Resultado.Fallo>> {
            val leidos = mutableListOf<Archivo>()
            val fallos = mutableListOf<Resultado.Fallo>()
            uris.forEach { uri ->
                val nombre = nombre(context, uri)
                try {
                    val bytes = checkNotNull(context.contentResolver.openInputStream(uri)).use { entrada ->
                        val tope = ByteArray(MAXIMO + 1)
                        var total = 0
                        while (total < tope.size) {
                            val n = entrada.read(tope, total, tope.size - total)
                            if (n < 0) break
                            total += n
                        }
                        tope.copyOf(total)
                    }
                    if (bytes.size > MAXIMO) fallos += Resultado.Fallo(nombre, Motivo.DEMASIADO_GRANDE)
                    else leidos += Archivo(nombre, String(bytes, Charsets.UTF_8))
                } catch (e: Exception) {
                    Log.e(TAG, "no se puede leer lo elegido: $e")
                    fallos += Resultado.Fallo(nombre, Motivo.NO_SE_LEE)
                }
            }
            return leidos to fallos
        }

        private fun nombre(context: Context, uri: Uri): String = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "shader"
    }
}

/**
 * Marca el fondo como importado y le da las reacciones básicas que no traiga hechas: más oscuro en
 * modo oscuro, más rápido al cargar y un haz con la linterna. Van por encima, sin tocar su código.
 */
fun ShaderConfig.comoImportado(): ShaderConfig {
    val todas = linkedMapOf<Reaccion, AjusteReaccion>()
    Reaccion.entries.forEach { reaccion ->
        val suya = reacciones[reaccion]
        val laHaceElCodigo = reaccion.uniforms.any(::nombra)
        val ajuste = when {
            suya != null && (laHaceElCodigo || suya != AjusteReaccion()) -> suya
            laHaceElCodigo -> AjusteReaccion()
            // Anunciada pero sin hacer, o ni anunciada
            else -> BASICAS[reaccion] ?: return@forEach
        }
        todas[reaccion] = ajuste
    }
    // Si ya se oscurece de noche a su manera, en modo oscuro no se le quita la mitad de la luz
    if (todas[Reaccion.DARK] === BASICAS[Reaccion.DARK] && Reaccion.NIGHT in todas) todas -= Reaccion.DARK
    return copy(reacciones = todas, importado = true)
}

private val BASICAS = mapOf(
    Reaccion.DARK to AjusteReaccion(brillo = 0.45f),
    Reaccion.CHARGING to AjusteReaccion(ritmo = 1.5f),
    Reaccion.TORCH to AjusteReaccion(haz = 1f)
)
