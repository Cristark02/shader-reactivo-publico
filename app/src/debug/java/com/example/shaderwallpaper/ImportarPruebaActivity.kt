package com.example.shaderwallpaper

import android.net.Uri
import android.os.Bundle
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import java.io.File

/**
 * La app, importando unos archivos nada más abrirse, como si se hubieran elegido en el selector de
 * Android. Así se prueba sin abrir el selector, que enseña archivos personales. Solo en depuración.
 *
 * `--es archivos a.json,b.glsl` los busca en `cache/compartido/`. `--es archivos plantilla` importa
 * la plantilla que comparte la app. `--es borrar imp_1,imp_2` borra esos importados y sus ajustes.
 */
class ImportarPruebaActivity : MainActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val modelo = ViewModelProvider(this)[WallpaperViewModel::class.java]
        intent.getStringExtra("borrar")?.split(',')?.filter(Importados::esImportado)?.forEach(modelo::borrar)
        val pedidos = intent.getStringExtra("archivos").orEmpty()
        val uris: List<Uri> = if (pedidos == "plantilla") {
            prepararPlantilla(this).filterNot { it.toString().endsWith(".md") }
        } else {
            pedidos.split(',').filter { it.isNotEmpty() }.map {
                FileProvider.getUriForFile(this, "$packageName.archivos", File(cacheDir, "compartido/$it"))
            }
        }
        if (uris.isNotEmpty()) modelo.importar(uris)
    }
}
