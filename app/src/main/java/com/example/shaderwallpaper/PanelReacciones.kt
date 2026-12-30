package com.example.shaderwallpaper

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Un interruptor por cada reacción que tiene el shader. */
@Composable
fun InterruptoresReacciones(config: ShaderConfig, onCambio: (Reaccion, Boolean) -> Unit) {
    Column {
        Text(stringResource(R.string.reacciones_titulo), style = MaterialTheme.typography.titleMedium)
        config.etiquetas.forEach { reaccion ->
            val encendida = reaccion !in config.apagadas
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .toggleable(encendida, role = Role.Switch) { onCambio(reaccion, it) }
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(reaccion.etiqueta), style = MaterialTheme.typography.bodyLarge)
                    if (reaccion == Reaccion.BATTERY) {
                        Text(
                            stringResource(R.string.reaccion_bateria_detalle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = encendida, onCheckedChange = null)
            }
        }
    }
}

/** @param simulacion null si la vista previa sigue al móvil. */
@Composable
fun Simulador(
    config: ShaderConfig,
    simulacion: Simulacion?,
    onEmpezar: () -> Unit,
    onCambio: (Simulacion?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = { if (simulacion == null) onEmpezar() else onCambio(null) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(if (simulacion == null) Icons.Filled.Tune else Icons.Filled.Close, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (simulacion == null) R.string.simular else R.string.simular_terminar))
        }
        if (simulacion == null) return@Column

        Text(
            stringResource(R.string.simular_aviso),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // En gris, lo que este fondo no nota
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = simulacion.oscuro,
                enabled = config.atiende(Reaccion.DARK),
                onClick = { onCambio(simulacion.copy(oscuro = !simulacion.oscuro)) },
                label = { Text(stringResource(R.string.reaccion_oscuro)) }
            )
            FilterChip(
                selected = simulacion.noche,
                enabled = config.atiendeHora(),
                onClick = { onCambio(simulacion.conNoche(!simulacion.noche)) },
                label = { Text(stringResource(R.string.reaccion_noche)) }
            )
            FilterChip(
                selected = simulacion.cargando,
                enabled = config.atiende(Reaccion.CHARGING),
                onClick = { onCambio(simulacion.copy(cargando = !simulacion.cargando)) },
                label = { Text(stringResource(R.string.reaccion_cargador)) }
            )
            FilterChip(
                selected = simulacion.linterna,
                enabled = config.atiende(Reaccion.TORCH),
                onClick = { onCambio(simulacion.copy(linterna = !simulacion.linterna)) },
                label = { Text(stringResource(R.string.reaccion_linterna)) }
            )
        }
        Text(stringResource(R.string.reaccion_desbloqueo), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = { onCambio(simulacion.encender(SystemClock.elapsedRealtime())) },
                label = { Text(stringResource(R.string.simular_encender)) }
            )
            FilterChip(
                selected = simulacion.bloqueado,
                onClick = {
                    onCambio(
                        if (simulacion.bloqueado) simulacion.desbloquear(SystemClock.elapsedRealtime())
                        else simulacion.bloquear()
                    )
                },
                label = { Text(stringResource(R.string.simular_bloqueado)) }
            )
            AssistChip(
                onClick = { onCambio(simulacion.desbloquear(SystemClock.elapsedRealtime())) },
                label = { Text(stringResource(R.string.simular_desbloquear)) }
            )
        }
        Deslizador(
            label = stringResource(R.string.simular_hora),
            value = simulacion.hora,
            valueRange = 0f..Simulacion.HORA_MAXIMA,
            texto = textoHora(simulacion.hora),
            enabled = config.atiendeHora(),
            valorSiempre = true
        ) { onCambio(simulacion.copy(hora = it)) }
        Deslizador(
            label = stringResource(R.string.reaccion_bateria),
            value = simulacion.bateria,
            valueRange = 0f..1f,
            texto = "${(simulacion.bateria * 100).roundToInt()} %",
            enabled = config.atiende(Reaccion.BATTERY),
            valorSiempre = true
        ) { onCambio(simulacion.copy(bateria = it)) }
    }
}
