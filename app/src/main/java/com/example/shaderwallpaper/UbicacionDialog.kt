package com.example.shaderwallpaper

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat

/**
 * Explica para qué sirve la ubicación y la pide. Al contestar, la actividad vuelve a primer plano
 * y es ella quien la busca (ver [MainActivity]).
 */
@Composable
fun UbicacionDialog(permitida: Boolean, onCambio: () -> Unit, onDismiss: () -> Unit) {
    val actividad = LocalActivity.current
    // Tras dos negativas Android ya no pregunta: solo queda ir a los ajustes
    var bloqueada by rememberSaveable { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        bloqueada = !concedido && actividad != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(actividad, UbicacionMovil.PERMISO)
        onCambio()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ubicacion_titulo)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.ubicacion_para_que))
                Text(
                    text = stringResource(
                        when {
                            permitida -> R.string.ubicacion_con_permiso
                            bloqueada -> R.string.ubicacion_bloqueada
                            else -> R.string.ubicacion_sin_permiso
                        }
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            if (permitida || bloqueada) {
                TextButton(onClick = {
                    actividad?.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", actividad.packageName, null)
                        )
                    )
                }) { Text(stringResource(R.string.ubicacion_ajustes)) }
            } else {
                TextButton(onClick = { pedir.launch(UbicacionMovil.PERMISO) }) {
                    Text(stringResource(R.string.ubicacion_usar))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ubicacion_cerrar)) }
        }
    )
}
