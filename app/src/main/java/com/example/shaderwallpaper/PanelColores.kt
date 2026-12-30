package com.example.shaderwallpaper

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * Selector de colores del editor. Va debajo de la vista previa, no encima: hay que verla mientras
 * se eligen. Con reacción al modo oscuro o a la noche hay dos paletas, una por pestaña.
 *
 * @param oscuro la pestaña abierta.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanelColores(
    config: ShaderConfig,
    oscuro: Boolean,
    onPaleta: (Boolean) -> Unit,
    onColor: (String, Color) -> Unit,
    onPreparada: (Paleta) -> Unit,
    onRestaurar: () -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val doble = config.reaccionPaletas
    val deNoche = doble == Reaccion.NIGHT
    Column(modifier.padding(horizontal = 20.dp)) {
        if (doble != null) {
            PrimaryTabRow(selectedTabIndex = if (oscuro) 1 else 0) {
                Tab(
                    selected = !oscuro,
                    onClick = { onPaleta(false) },
                    text = { Text(stringResource(if (deNoche) R.string.colores_dia else R.string.colores_claro)) }
                )
                Tab(
                    selected = oscuro,
                    onClick = { onPaleta(true) },
                    text = { Text(stringResource(if (deNoche) R.string.colores_noche else R.string.colores_oscuro)) }
                )
            }
        }
        // Cada pestaña empieza por arriba
        key(oscuro) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                PaletasPreparadas(config, oscuro, onPreparada)
                if (oscuro && doble in config.apagadas) {
                    Text(
                        stringResource(
                            if (deNoche) R.string.colores_noche_apagada else R.string.colores_oscuro_apagado
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                config.colores(oscuro).forEach { (key, color) ->
                    val label = key.replace("_", " ").replaceFirstChar {
                        if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
                    }

                    val tinte = config.colorParams.getValue(key).tinte
                    if (tinte != null) {
                        TinteEditor(tinte.de(oscuro), color) { onColor(key, it) }
                    } else ColorItemEditor(
                        label = label,
                        color = color,
                        onColorChanged = { newColor -> onColor(key, newColor) }
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onRestaurar, enabled = config.coloresCambiados(oscuro)) {
                Text(stringResource(R.string.colores_restaurar))
            }
            TextButton(onClick = onCerrar) {
                Text(stringResource(R.string.colores_listo))
            }
        }
    }
}

/** Las cuatro paletas ya hechas, con los colores que pondría cada una en este fondo. */
@Composable
private fun PaletasPreparadas(config: ShaderConfig, oscuro: Boolean, onPreparada: (Paleta) -> Unit) {
    val puesta = config.paletaPuesta(oscuro)
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        Paleta.entries.forEach { paleta ->
            FilterChip(
                selected = paleta == puesta,
                onClick = { onPreparada(paleta) },
                label = { Text(stringResource(paleta.etiqueta)) },
                leadingIcon = {
                    Row(horizontalArrangement = Arrangement.spacedBy((-3).dp)) {
                        muestras(config.conPaleta(paleta, oscuro), oscuro).forEach {
                            Box(Modifier.size(11.dp).clip(CircleShape).background(it)
                                .border(0.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
                        }
                    }
                }
            )
        }
    }
}

private fun muestras(config: ShaderConfig, oscuro: Boolean): List<Color> =
    config.colores(oscuro).map { (clave, color) ->
        config.colorParams.getValue(clave).tinte?.let { muestra(it.de(oscuro), color) } ?: color
    }.take(3)

/** Cómo queda el tono dominante del fondo con ese giro y esa saturación. */
private fun muestra(tono: Float, tinte: Color): Color = Color.hsv(
    (tono + Tinte.giro(tinte)).mod(360f), Tinte.saturacion(tinte) / Tinte.SATURACION_MAXIMA, 0.9f
)

@Composable
private fun TinteEditor(tono: Float, tinte: Color, onCambio: (Color) -> Unit) {
    val giro = Tinte.giro(tinte)
    val saturacion = Tinte.saturacion(tinte)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(muestra(tono, tinte))
                    .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
            )
            Spacer(Modifier.width(16.dp))
            Text(
                stringResource(R.string.tinte_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.tinte_tono), style = MaterialTheme.typography.labelMedium)
        // 359 y no 360: una vuelta entera es 0, y el deslizador saltaría al principio
        Slider(giro, { onCambio(Tinte.color(it, saturacion)) }, valueRange = 0f..359f)
        Text(stringResource(R.string.tinte_saturacion), style = MaterialTheme.typography.labelMedium)
        Slider(
            saturacion, { onCambio(Tinte.color(giro, it)) },
            valueRange = 0f..Tinte.SATURACION_MAXIMA
        )
    }
}

@Composable
fun ColorItemEditor(
    label: String,
    color: Color,
    onColorChanged: (Color) -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Red
        ColorSlider(
            label = "R",
            value = color.red,
            color = Color.Red,
            onValueChange = { onColorChanged(color.copy(red = it)) }
        )

        // Green
        ColorSlider(
            label = "G",
            value = color.green,
            color = Color.Green,
            onValueChange = { onColorChanged(color.copy(green = it)) }
        )

        // Blue
        ColorSlider(
            label = "B",
            value = color.blue,
            color = Color.Blue,
            onValueChange = { onColorChanged(color.copy(blue = it)) }
        )
    }
}

@Composable
fun ColorSlider(
    label: String,
    value: Float,
    color: Color,
    onValueChange: (Float) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(32.dp) // Compact
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = color,
                activeTrackColor = color,
                inactiveTrackColor = color.copy(alpha = 0.24f)
            )
        )
    }
}

