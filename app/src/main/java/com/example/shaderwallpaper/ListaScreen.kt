package com.example.shaderwallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** «Mi lista»: los fondos que se turnan solos, en qué orden y cada cuánto. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListaScreen(viewModel: WallpaperViewModel, onAnadir: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val lista by viewModel.lista.collectAsState()
    val puesto by viewModel.puesto.collectAsState()
    val fondos by viewModel.availableWallpapers.collectAsState()
    val nombres = remember(fondos) { fondos.associate { it.shaderId to it.name } }
    val guardada = remember { ListaGuardada(context) }
    var somosElFondo by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        somosElFondo = WallpaperManager.getInstance(context).wallpaperInfo?.packageName == context.packageName
        onPauseOrDispose { }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lista_titulo)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.volver)
                        )
                    }
                }
            )
        }
    ) { margen ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            modifier = Modifier.fillMaxSize().padding(margen)
        ) {
            item(key = "ajustes") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().toggleable(
                            value = lista.activa,
                            enabled = lista.ids.isNotEmpty(),
                            role = Role.Switch,
                            onValueChange = viewModel::activarLista
                        )
                    ) {
                        Text(
                            stringResource(R.string.lista_activar),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = lista.activa, onCheckedChange = null, enabled = lista.ids.isNotEmpty())
                    }
                    Text(
                        text = when {
                            lista.ids.isEmpty() -> stringResource(R.string.lista_vacia)
                            lista.pausadaAMano -> stringResource(R.string.lista_pausada)
                            !lista.activa -> stringResource(R.string.lista_apagada)
                            lista.periodo == null -> stringResource(R.string.lista_cambia_ya)
                            else -> stringResource(
                                R.string.lista_cambia_el, fechaLarga(lista.cada.proximo(diaDe(System.currentTimeMillis())))
                            )
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (lista.activa && !somosElFondo) {
                        Text(stringResource(R.string.lista_sin_fondo), color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = { ponerDeFondo(context) }) {
                            Text(stringResource(R.string.poner_fondo))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Cadencia.DIA to R.string.lista_dia,
                            Cadencia.SEMANA to R.string.lista_semana,
                            Cadencia.MES to R.string.lista_mes
                        ).forEach { (cada, texto) ->
                            FilterChip(
                                selected = lista.cada == cada,
                                onClick = { viewModel.cadenciaLista(cada) },
                                label = { Text(stringResource(texto)) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to R.string.lista_en_orden, true to R.string.lista_al_azar)
                            .forEach { (azar, texto) ->
                                FilterChip(
                                    selected = lista.azar == azar,
                                    onClick = { viewModel.cambiarLista { it.conAzar(azar) } },
                                    label = { Text(stringResource(texto)) }
                                )
                            }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        Button(onClick = onAnadir) { Text(stringResource(R.string.lista_elegir)) }
                        OutlinedButton(
                            onClick = viewModel::siguienteDeLista,
                            enabled = lista.activa && lista.ids.size > 1
                        ) { Text(stringResource(R.string.lista_siguiente)) }
                    }
                }
            }
            itemsIndexed(lista.ids, key = { _, id -> id }) { i, id ->
                val nombre = nombres[id] ?: id
                val vale = remember(id, fondos) { guardada.vale(id) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().animateItem()) {
                    Column(Modifier.weight(1f)) {
                        Text(nombre, style = MaterialTheme.typography.bodyLarge)
                        val nota = when {
                            !vale -> R.string.lista_se_salta
                            id == puesto -> R.string.lista_puesto
                            else -> null
                        }
                        if (nota != null) {
                            Text(
                                stringResource(nota),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (vale) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.cambiarLista { it.mover(id, -1) } }, enabled = i > 0) {
                        Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.lista_subir, nombre))
                    }
                    IconButton(
                        onClick = { viewModel.cambiarLista { it.mover(id, 1) } }, enabled = i < lista.ids.lastIndex
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.lista_bajar, nombre))
                    }
                    IconButton(onClick = { viewModel.cambiarLista { it.quitar(id) } }) {
                        Icon(Icons.Filled.Close, stringResource(R.string.lista_quitar, nombre))
                    }
                }
            }
        }
    }
}

private fun fechaLarga(dia: Long): String {
    val idioma = Locale.getDefault()
    val formato = java.text.SimpleDateFormat(DateFormat.getBestDateTimePattern(idioma, "EEEEdMMMM"), idioma)
    formato.timeZone = TimeZone.getTimeZone("UTC") // los días de la lista son del calendario, sin hora
    return formato.format(Date(dia * 86_400_000L))
}

/** Abre la pantalla de Android que pone Shader Reactivo de fondo. */
fun ponerDeFondo(context: Context) = context.startActivity(
    Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, LiveWallpaperService::class.java)
    )
)
