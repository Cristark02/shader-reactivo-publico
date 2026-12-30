package com.example.shaderwallpaper

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperGallery(
    onWallpaperSelected: (String) -> Unit,
    viewModel: WallpaperViewModel = viewModel(),
    onLista: () -> Unit = {},
    ubicacionPermitida: Boolean = false,
    onCambioUbicacion: () -> Unit = {}
) {
    val availableWallpapers by viewModel.availableWallpapers.collectAsState()
    val context = LocalContext.current
    var pidiendoUbicacion by rememberSaveable { mutableStateOf(false) }
    if (pidiendoUbicacion) {
        UbicacionDialog(ubicacionPermitida, onCambioUbicacion, onDismiss = { pidiendoUbicacion = false })
    }

    val store = remember { WallpaperSettingsStore(context) }
    var limiteFps by remember { mutableIntStateOf(store.getLimiteFps()) }
    var modoAhorro by remember { mutableStateOf(store.getModoAhorro()) }
    var eligiendoFluidez by rememberSaveable { mutableStateOf(false) }
    if (eligiendoFluidez) {
        FluidezDialog(
            elegido = limiteFps,
            onElegir = {
                limiteFps = it
                store.setLimiteFps(it)
            },
            ahorro = modoAhorro,
            onAhorro = {
                modoAhorro = it
                store.setModoAhorro(it)
            },
            onDismiss = { eligiendoFluidez = false }
        )
    }

    var importando by rememberSaveable { mutableStateOf(false) }
    val importacion by viewModel.importacion.collectAsState()
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importar(uris)
    }
    LaunchedEffect(importacion) {
        val hecha = importacion ?: return@LaunchedEffect
        val unico = hecha.nuevos.singleOrNull()
        if (unico != null && hecha.fallos.isEmpty()) {
            importando = false
            viewModel.importacionVista()
            onWallpaperSelected(unico)
        }
    }
    val porContar = importacion?.takeIf { it.fallos.isNotEmpty() || it.nuevos.size != 1 }
    if (importando || porContar != null) {
        ImportarDialog(
            importacion = porContar,
            onElegir = {
                viewModel.importacionVista()
                // Todos: Android no reconoce los .glsl y, con un filtro, saldrían en gris
                importLauncher.launch(arrayOf("*/*"))
            },
            onDismiss = {
                importando = false
                viewModel.importacionVista()
            }
        )
    }
    AvisoBloqueados(availableWallpapers)

    Surface(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column {
            TopAppBar(
                title = { Text("Shader Reactivo") },
                actions = {
                    IconButton(onClick = onLista) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = stringResource(R.string.lista_titulo)
                        )
                    }
                    IconButton(onClick = { eligiendoFluidez = true }) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = stringResource(R.string.fluidez_titulo)
                        )
                    }
                    IconButton(onClick = { pidiendoUbicacion = true }) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = stringResource(R.string.ubicacion_titulo)
                        )
                    }
                    IconButton(onClick = { importando = true }) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = stringResource(R.string.importar_titulo)
                        )
                    }
                }
            )

            Rejilla(viewModel, limiteFps, onTocar = { onWallpaperSelected(it.shaderId) })
        }
    }
}

/** La galería para marcar fondos. Lo desmarcado sale de la lista; no se guarda hasta pulsar «Guardar». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElegirParaLista(viewModel: WallpaperViewModel, onAcabar: () -> Unit) {
    val context = LocalContext.current
    val guardada = remember { ListaGuardada(context) }
    val limiteFps = remember { WallpaperSettingsStore(context).getLimiteFps() }
    var marcados by rememberSaveable { mutableStateOf(viewModel.lista.value.ids) }
    Surface(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column {
            TopAppBar(
                title = { Text(pluralStringResource(R.plurals.lista_marcados, marcados.size, marcados.size)) },
                navigationIcon = {
                    IconButton(onClick = onAcabar) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cancelar))
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            viewModel.cambiarLista { it.conMarcados(marcados) }
                            onAcabar()
                        }
                    ) { Text(stringResource(R.string.guardar)) }
                }
            )
            Rejilla(viewModel, limiteFps, marcados = marcados.toSet()) { config ->
                val id = config.shaderId
                when {
                    id in marcados -> marcados = marcados - id
                    guardada.vale(id) -> marcados = marcados + id
                    else -> Toast.makeText(context, R.string.lista_sin_probar, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

/** Los filtros y las tarjetas. Con [marcados], cada una enseña si lo está. */
@Composable
private fun Rejilla(
    viewModel: WallpaperViewModel,
    limiteFps: Int,
    marcados: Set<String>? = null,
    onTocar: (ShaderConfig) -> Unit
) {
    val availableWallpapers by viewModel.availableWallpapers.collectAsState()
    val filtro by viewModel.filtro.collectAsState()
    val visibles = remember(availableWallpapers, filtro) { availableWallpapers.conReacciones(filtro) }
    val presentes = remember(availableWallpapers) { availableWallpapers.reaccionesPresentes() }
    val listState = rememberLazyGridState()
    val isScrolling = listState.isScrollInProgress
    if (presentes.isNotEmpty()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(presentes) { reaccion ->
                FilterChip(
                    selected = reaccion in filtro,
                    onClick = { viewModel.alternarFiltro(reaccion) },
                    label = { Text(stringResource(reaccion.etiqueta)) }
                )
            }
        }
    }
    if (visibles.isEmpty() && filtro.isNotEmpty()) {
        Text(
            text = stringResource(R.string.filtro_sin_resultados),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(32.dp)
        )
    }

    LazyVerticalGrid(
        state = listState,
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // La clave evita que, al filtrar, una tarjeta herede la vista (y el toque) de otra
        items(visibles, key = { it.shaderId }) { config ->
            WallpaperGridItem(
                config = config,
                isScrolling = isScrolling,
                limiteFps = limiteFps,
                marcado = marcados?.let { config.shaderId in it },
                onClick = { onTocar(config) }
            )
        }
    }
}

@Composable
fun WallpaperGridItem(
    config: ShaderConfig,
    isScrolling: Boolean,
    limiteFps: Int,
    marcado: Boolean? = null,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.6f),
        onClick = onClick
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            GalleryShaderPreview(
                config = config,
                isScrolling = isScrolling,
                limiteFps = limiteFps,
                modifier = Modifier.fillMaxSize(),
                onPreviewClicked = onClick
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.7f)
                            )
                        )
                    )
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .padding(12.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        text = config.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    Etiquetas(config.etiquetas)
                }
            }

            if (marcado != null) {
                Icon(
                    imageVector = if (marcado) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = stringResource(if (marcado) R.string.lista_marcado else R.string.lista_sin_marcar),
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(
                            if (marcado) Color(0xFF2E7D32) else Color.Black.copy(alpha = 0.55f), CircleShape
                        )
                        .padding(4.dp)
                )
            }
        }
    }
}

@Composable
private fun Etiquetas(reacciones: Set<Reaccion>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        reacciones.forEach { reaccion ->
            Text(
                text = stringResource(reaccion.etiqueta),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
