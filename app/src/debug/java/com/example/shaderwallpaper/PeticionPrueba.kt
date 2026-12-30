package com.example.shaderwallpaper

import androidx.compose.ui.graphics.Color

/** Lo que se pide por `adb` a [PruebaShaderActivity]. */
data class PeticionPrueba(
    val shaderId: String,
    val tiempo: Float?,
    val estado: EstadoMovil,
    val ficha: String,
    val recrear: Boolean,
    val animar: Boolean,
    val real: Boolean,
    val apagadas: Set<Reaccion>,
    val ajustes: Boolean,
    val escala: Float?,
    val fps: Int?,
    val paleta: Paleta?,
    val colores: Map<String, Color>,
    val errores: List<String>
) {
    companion object {
        fun leer(extras: Map<String, Any?>): PeticionPrueba {
            val errores = mutableListOf<String>()
            val estado = mutableMapOf<String, Float>()
            var tiempo: Float? = null

            extras.forEach { (clave, valor) ->
                if (clave in setOf("shader", "ficha", "recrear", "animar", "real", "apagadas", "ajustes", "escala", "fps", "paleta", "colores")) return@forEach
                val numero = (valor as? Number)?.toFloat() ?: valor?.toString()?.toFloatOrNull()
                when {
                    clave != "t" && clave !in EstadoMovil.UNIFORMS -> errores += "clave desconocida: $clave"
                    numero == null || !numero.isFinite() -> errores += "$clave no es un número: $valor"
                    clave == "t" -> tiempo = numero
                    else -> estado[clave] = numero
                }
            }

            val shaderId = extras["shader"]?.toString().orEmpty()
            if (shaderId.isEmpty()) errores += "falta el shader"

            val apagadas = extras["apagadas"]?.toString().orEmpty()
                .split(',').filter { it.isNotEmpty() }
                .mapNotNull { clave ->
                    Reaccion.entries.find { it.clave == clave }
                        .also { if (it == null) errores += "reacción desconocida: $clave" }
                }.toSet()

            val paleta = extras["paleta"]?.toString()?.let { pedida ->
                Paleta.entries.find { it.name.equals(pedida, ignoreCase = true) }
                    .also { if (it == null) errores += "paleta desconocida: $pedida" }
            }
            val colores = extras["colores"]?.toString().orEmpty()
                .split(',').filter { it.isNotEmpty() }
                .mapNotNull { par ->
                    Regex("(\\w+):([0-9A-Fa-f]{6})").matchEntire(par)?.destructured
                        ?.let { (clave, hex) -> clave to Color(hex.toLong(16) or 0xFF000000) }
                        .also { if (it == null) errores += "color no válido: $par" }
                }.toMap()

            return PeticionPrueba(
                shaderId = shaderId,
                tiempo = tiempo,
                estado = EstadoMovil.desde(estado),
                ficha = extras["ficha"]?.toString().orEmpty(),
                recrear = extras["recrear"]?.toString().toBoolean(),
                animar = extras["animar"]?.toString().toBoolean(),
                real = extras["real"]?.toString().toBoolean(),
                apagadas = apagadas,
                ajustes = extras["ajustes"]?.toString().toBoolean(),
                escala = (extras["escala"] as? Number)?.toFloat(),
                fps = (extras["fps"] as? Number)?.toInt(),
                paleta = paleta,
                colores = colores,
                errores = errores
            )
        }
    }
}
