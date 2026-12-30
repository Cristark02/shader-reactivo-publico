package com.example.shaderwallpaper

import android.app.Activity
import android.os.Bundle
import android.util.Log
import androidx.core.content.edit

/**
 * Cambia el shader y el límite de imágenes del fondo ya puesto, y mientras está delante lo tapa.
 * No pone ni quita el fondo. Solo en la versión de depuración; se usa con `scripts/fondo.sh`, que
 * lo deja como estaba.
 *
 * `--es fondo auroras --ei limite 45`. Con `limite` 0 se olvida el guardado.
 * `--es antiguo "void main() {}"` deja un importado como los guardaba las primeras versiones de la app.
 * `--ez lista_atrasada true` hace que «Mi lista» crea que ya ha pasado su periodo: cambia al encender.
 * `--es ahorro parar` (o `lento`, `igual`, `olvidar`) cambia lo que hace en ahorro de batería.
 */
class FondoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("lista_atrasada", false)) {
            ListaGuardada(this).cambiar { it.copy(periodo = it.periodo?.minus(31)) }
            Log.i("FondoActivity", "LISTA atrasada")
        }
        val fondo = intent.getStringExtra("fondo") ?: return
        val limite = intent.getIntExtra("limite", 0)
        getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE).edit(commit = true) {
            putString(Constants.KEY_ACTIVE_WALLPAPER_ID, fondo)
            intent.getStringExtra("ahorro")?.let {
                if (it == "olvidar") remove(Constants.KEY_MODO_AHORRO) else putString(Constants.KEY_MODO_AHORRO, it)
            }
            intent.getStringExtra("antiguo")?.let { putString(Constants.KEY_CUSTOM_SHADER_CODE, it) }
            if (limite == 0) remove(Constants.KEY_LIMITE_FPS) else putInt(Constants.KEY_LIMITE_FPS, limite)
        }
        Log.i("FondoActivity", "PUESTO $fondo $limite")
    }
}
