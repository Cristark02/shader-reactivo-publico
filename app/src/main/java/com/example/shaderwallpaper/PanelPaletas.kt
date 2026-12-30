package com.example.shaderwallpaper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Paletas ya hechas, por grupos. Tocar una solo la prueba en la vista previa: hasta [onUsar] no
 * cambia nada.
 *
 * @param config el fondo con lo que se está probando.
 * @param original el fondo antes de abrir el panel.
 * @param ambas si la paleta se pone en claro y en oscuro a la vez, o solo en lo que se ve.
 */
@Composable
fun PanelPaletas(
    config: ShaderConfig,
    original: ShaderConfig,
    oscuro: Boolean,
    ambas: Boolean,
    onModo: (Boolean) -> Unit,
    onAmbas: (Boolean) -> Unit,
    onProbar: (Paleta) -> Unit,
    onUsar: () -> Unit,
    onCancelar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val puesta = config.paletaPuesta(oscuro)
    // Se abre por el grupo de la que está puesta
    var grupo by remember { mutableStateOf(puesta?.grupo ?: GrupoPaletas.BASICAS) }
    Column(modifier.padding(horizontal = 20.dp)) {
        SecondaryScrollableTabRow(selectedTabIndex = grupo.ordinal, edgePadding = 0.dp) {
            GrupoPaletas.entries.forEach {
                Tab(selected = it == grupo, onClick = { grupo = it }, text = { Text(stringResource(it.etiqueta)) })
            }
        }
        key(grupo) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                items(grupo.paletas) { paleta ->
                    Tarjeta(
                        nombre = stringResource(paleta.etiqueta),
                        // Las básicas se adaptan al fondo: se enseña lo que ponen en este
                        colores = paleta.colores(oscuro).ifEmpty { muestras(original.conPaleta(paleta, oscuro), oscuro) },
                        elegida = paleta == puesta,
                        onClick = { onProbar(paleta) }
                    )
                }
            }
        }
        if (original.reaccionPaletas != null) {
            val deNoche = original.reaccionPaletas == Reaccion.NIGHT
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !oscuro,
                    onClick = { onModo(false) },
                    label = { Text(stringResource(if (deNoche) R.string.colores_dia else R.string.colores_claro)) }
                )
                FilterChip(
                    selected = oscuro,
                    onClick = { onModo(true) },
                    label = { Text(stringResource(if (deNoche) R.string.colores_noche else R.string.colores_oscuro)) }
                )
                Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = ambas,
                    onClick = { onAmbas(!ambas) },
                    label = { Text(stringResource(R.string.paletas_ambas)) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.cancelar)) }
            TextButton(onClick = onUsar, enabled = config != original) { Text(stringResource(R.string.paletas_usar)) }
        }
    }
}

@Composable
private fun Tarjeta(nombre: String, colores: List<Color>, elegida: Boolean, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        border = if (elegida) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.semantics { selected = elegida }
    ) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val forma = RoundedCornerShape(6.dp)
            Row(
                Modifier.fillMaxWidth().height(28.dp).clip(forma)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, forma)
            ) {
                colores.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(it)) }
            }
            Spacer(Modifier.height(4.dp))
            Text(nombre, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
