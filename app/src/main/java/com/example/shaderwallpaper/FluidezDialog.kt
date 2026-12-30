package com.example.shaderwallpaper

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Imágenes por segundo de todos los fondos. Se aplica al tocar, también al fondo ya puesto. */
@Composable
fun FluidezDialog(
    elegido: Int,
    onElegir: (Int) -> Unit,
    ahorro: ModoAhorro,
    onAhorro: (ModoAhorro) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fluidez_titulo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.fluidez_para_que), Modifier.padding(bottom = 12.dp))
                Column(Modifier.selectableGroup()) {
                    LimiteFps.OPCIONES.forEach { fps ->
                        Opcion(stringResource(R.string.fluidez_opcion, fps), fps == elegido) { onElegir(fps) }
                    }
                }
                Text(
                    text = stringResource(R.string.ahorro_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                )
                Column(Modifier.selectableGroup()) {
                    ModoAhorro.entries.forEach { modo ->
                        Opcion(stringResource(modo.etiqueta), modo == ahorro) { onAhorro(modo) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ubicacion_cerrar)) }
        }
    )
}

@Composable
private fun Opcion(texto: String, elegida: Boolean, onElegir: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(elegida, role = Role.RadioButton, onClick = onElegir)
            .padding(vertical = 12.dp)
    ) {
        RadioButton(selected = elegida, onClick = null)
        Text(texto, Modifier.padding(start = 12.dp))
    }
}
