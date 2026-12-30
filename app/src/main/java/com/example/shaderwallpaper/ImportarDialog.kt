package com.example.shaderwallpaper

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.roundToInt

private val PLANTILLA = listOf("plantilla.glsl", "plantilla.json", "LEEME.md")

private val Motivo.texto: Int
    @StringRes get() = when (this) {
        Motivo.VACIO -> R.string.importar_vacio
        Motivo.DEMASIADO_GRANDE -> R.string.importar_grande
        Motivo.NO_SE_LEE -> R.string.importar_no_se_lee
        Motivo.NO_SE_GUARDA -> R.string.importar_no_se_guarda
        Motivo.JSON_ROTO -> R.string.importar_json_roto
        Motivo.NO_ES_FONDO -> R.string.importar_no_es_fondo
        Motivo.FALTA_GLSL -> R.string.importar_falta_glsl
        Motivo.SIN_IMAGEN -> R.string.importar_sin_imagen
        Motivo.VARIOS -> R.string.importar_varios
        Motivo.USA_BUFFERS -> R.string.importar_buffers
        Motivo.USA_SONIDO -> R.string.importar_sonido
        Motivo.USA_ENTRADAS -> R.string.importar_entradas
    }

/** @param importacion lo que hay que contar de la última; null si solo se ha abierto. */
@Composable
fun ImportarDialog(importacion: Importacion?, onElegir: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.importar_titulo)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                if (importacion == null) {
                    Text(stringResource(R.string.importar_para_que))
                } else {
                    if (importacion.nombres.isNotEmpty()) {
                        Text(stringResource(R.string.importar_hecho, importacion.nombres.joinToString(", ")))
                    }
                    importacion.fallos.forEach { fallo ->
                        Column {
                            Text(fallo.nombre, style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(fallo.motivo.texto), color = MaterialTheme.colorScheme.error)
                            if (fallo.detalle.isNotBlank()) {
                                Text(fallo.detalle.take(300), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Button(onClick = onElegir, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.importar_elegir))
                }
                Text(stringResource(R.string.plantilla_para_que), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { compartirPlantilla(context) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.plantilla_compartir))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ubicacion_cerrar)) }
        }
    )
}

/** Saca los tres archivos de la app a una carpeta que otras pueden leer si se les da permiso. */
fun prepararPlantilla(context: Context): List<Uri> {
    val carpeta = File(context.cacheDir, "compartido").apply { mkdirs() }
    return PLANTILLA.map { nombre ->
        val archivo = File(carpeta, nombre)
        context.assets.open("plantilla/$nombre").use { origen ->
            archivo.outputStream().use { origen.copyTo(it) }
        }
        FileProvider.getUriForFile(context, "${context.packageName}.archivos", archivo)
    }
}

private fun compartirPlantilla(context: Context) {
    try {
        val uris = prepararPlantilla(context)
        val enviar = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            clipData = ClipData.newRawUri(null, uris.first()).apply {
                uris.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(enviar, context.getString(R.string.plantilla_compartir)))
    } catch (e: Exception) {
        Log.e("ImportarDialog", "no se puede compartir la plantilla: $e")
        Toast.makeText(context, R.string.plantilla_fallo, Toast.LENGTH_LONG).show()
    }
}

/** Una vez, al abrir la app, si algún importado se ha quedado bloqueado. */
@Composable
fun AvisoBloqueados(fondos: List<ShaderConfig>) {
    val seguridad = Seguridad.de(LocalContext.current)
    val nombres = fondos.filter { it.shaderId in seguridad.avisos() }.map { it.name }
    var visto by remember { mutableStateOf(false) }
    if (nombres.isEmpty() || visto) return
    val cerrar = {
        seguridad.avisado()
        visto = true
    }
    AlertDialog(
        onDismissRequest = cerrar,
        title = { Text(stringResource(R.string.bloqueado_titulo)) },
        text = { Text(stringResource(R.string.bloqueado_explicacion, nombres.joinToString(", "))) },
        confirmButton = { TextButton(onClick = cerrar) { Text(stringResource(R.string.ubicacion_cerrar)) } }
    )
}

/** En el editor: por qué no se ve un importado, o que va lento y qué hacer. Si va bien, nada. */
@Composable
fun AvisoImportado(config: ShaderConfig, revision: Revision, onEscala: (Float) -> Unit) {
    val context = LocalContext.current
    val metricas = context.resources.displayMetrics
    val error = revision.error
    val ms = revision.ms?.let {
        revision.config.msEnPantalla(it, revision.ancho, revision.alto, metricas.widthPixels, metricas.heightPixels)
    }
    when {
        revision.bloqueado -> Aviso(stringResource(R.string.bloqueado_titulo)) {
            Text(stringResource(R.string.bloqueado_editor))
            Button(onClick = { Seguridad.de(context).olvidar(config.shaderId) }) {
                Text(stringResource(R.string.bloqueado_probar))
            }
        }
        error != null -> Aviso(stringResource(R.string.error_titulo)) {
            Text(stringResource(R.string.error_explicacion))
            val limpio = error.replace("\u0000", "").trim()
            Button(onClick = { copiar(context, "${config.name}\n$limpio") }) {
                Text(stringResource(R.string.error_copiar))
            }
            SelectionContainer {
                Text(limpio.take(2000), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
        }
        // Al cambiar la resolución se vuelve a medir: hasta entonces, la medida es de la anterior
        ms != null && ms > MS_LENTO && revision.config.escala == config.escala ->
            Aviso(stringResource(R.string.lento_titulo)) {
                val propuesta = escalaPropuesta(ms, config.escala)
                if (propuesta == null) {
                    Text(stringResource(R.string.lento_sin_remedio, ms.roundToInt()))
                } else {
                    val porcentaje = (propuesta * 100).roundToInt()
                    Text(stringResource(R.string.lento_explicacion, ms.roundToInt()))
                    Button(onClick = { onEscala(propuesta) }) {
                        Text(stringResource(R.string.lento_bajar, porcentaje))
                    }
                }
            }
    }
}

@Composable
private fun Aviso(titulo: String, contenido: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium)
            contenido()
        }
    }
}

private fun copiar(context: Context, texto: String) {
    val portapapeles = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    portapapeles.setPrimaryClip(ClipData.newPlainText("shader", texto))
    Toast.makeText(context, R.string.error_copiado, Toast.LENGTH_SHORT).show()
}

@Composable
fun RenombrarDialog(nombre: String, onRenombrar: (String) -> Unit, onDismiss: () -> Unit) {
    var texto by remember { mutableStateOf(nombre) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.renombrar)) },
        text = { OutlinedTextField(value = texto, onValueChange = { texto = it.take(60) }, singleLine = true) },
        confirmButton = {
            TextButton(
                enabled = texto.isNotBlank(),
                onClick = {
                    onRenombrar(texto)
                    onDismiss()
                }
            ) { Text(stringResource(R.string.guardar)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancelar)) } }
    )
}

@Composable
fun BorrarDialog(nombre: String, onBorrar: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.borrar_titulo, nombre)) },
        text = { Text(stringResource(R.string.borrar_explicacion)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onBorrar()
                }
            ) { Text(stringResource(R.string.borrar)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancelar)) } }
    )
}
