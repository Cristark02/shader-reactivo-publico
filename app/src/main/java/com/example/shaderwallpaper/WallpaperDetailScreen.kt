package com.example.shaderwallpaper

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.clickable
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.shaderwallpaper.ui.theme.ShaderWallpaperTheme

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WallpaperDetailScreen(
    viewModel: WallpaperViewModel = viewModel(),
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val config by viewModel.shaderConfig.collectAsState()
    var showFullscreen by remember { mutableStateOf(false) }
    // Pestaña abierta del selector de colores: false, la clara; true, la oscura. Null: cerrado
    var paletaAbierta by remember { mutableStateOf<Boolean?>(null) }
    // Panel de paletas abierto: el fondo con lo que se está probando. No se guarda hasta confirmar
    var probando by remember { mutableStateOf<ShaderConfig?>(null) }
    var enLasDos by remember { mutableStateOf(true) }
    var showInfoDialog by remember { mutableStateOf(false) }
    val lector = LocalLectorMovil.current
    // Null: la vista previa sigue al móvil. No se guarda: al salir del editor se acaba
    var simulacion by remember { mutableStateOf<Simulacion?>(null) }
    // Con el selector abierto se ve la paleta que se está tocando, no la del modo del móvil
    val configVista = (probando ?: config).copy(vistaOscura = paletaAbierta)
    val sistemaOscuro = isSystemInDarkTheme()
    // En los fondos que siguen al sol, la segunda paleta es la de noche
    fun pestanaDeAhora() = when (config.reaccionPaletas) {
        Reaccion.DARK -> simulacion?.oscuro ?: sistemaOscuro
        Reaccion.NIGHT -> simulacion?.noche ?: lector?.simulacion()?.noche ?: false
        else -> false
    }

    // Qué ha pasado al dibujarlo. La de otro fondo no vale: puede llegar tarde
    var ultimaRevision by remember { mutableStateOf<Revision?>(null) }
    val revision = ultimaRevision?.takeIf { it.config.mismoPrograma(config) }
    var renombrando by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf(false) }

    if (renombrando) {
        RenombrarDialog(
            nombre = config.name,
            onRenombrar = { viewModel.renombrar(config.shaderId, it) },
            onDismiss = { renombrando = false }
        )
    }
    if (borrando) {
        BorrarDialog(
            nombre = config.name,
            onBorrar = {
                viewModel.borrar(config.shaderId)
                onBack()
            },
            onDismiss = { borrando = false }
        )
    }

    BackHandler(enabled = paletaAbierta != null) {
        if (probando != null) probando = null else paletaAbierta = null
    }

    if (showInfoDialog) {
        WallpaperInfoDialog(
            config = config,
            onDismiss = { showInfoDialog = false }
        )
    }

    if (showFullscreen) {
        Dialog(
            onDismissRequest = { showFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false) // Fullscreen dialog
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                ShaderLivePreview(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { showFullscreen = false }, // Click to close
                    config = configVista,
                    simulacion = simulacion
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(config.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.volver)
                        )
                    }
                },
                actions = {
                    if (config.importado) {
                        IconButton(onClick = { renombrando = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.renombrar))
                        }
                        IconButton(onClick = { borrando = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.borrar))
                        }
                    }
                    if (config.colorParams.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                probando = null
                                paletaAbierta = when {
                                    paletaAbierta != null -> null
                                    else -> pestanaDeAhora()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Palette,
                                contentDescription = stringResource(R.string.cambiar_colores)
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Button(
                    onClick = {
                        if (viewModel.saveSettingsToDevice(context)) {
                            Toast.makeText(context, R.string.lista_se_pausa, Toast.LENGTH_LONG).show()
                        }
                        ponerDeFondo(context)
                    },
                    // Uno importado, solo cuando se sabe que se puede dibujar
                    // Con una paleta a medio elegir no: guardaría los colores de antes
                    enabled = probando == null && (!config.importado ||
                        (revision != null && revision.error == null && !revision.bloqueado)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Wallpaper, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.poner_fondo))
                }

                FilledTonalIconButton(onClick = { showInfoDialog = true }) {
                    Icon(Icons.Filled.Info, contentDescription = stringResource(R.string.informacion))
                }
            }
        }
    ) { paddingValues ->
        // La vista previa se queda fija arriba: hay que verla mientras se tocan los ajustes
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues) // Respect Scaffold padding
        ) {
            // --- Live Preview ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.55f)
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { showFullscreen = true }
            ) {
                ShaderLivePreview(
                    modifier = Modifier.matchParentSize(),
                    config = configVista,
                    isPaused = showFullscreen,
                    simulacion = simulacion,
                    onRevision = { ultimaRevision = it }
                )
            }

            paletaAbierta?.let { oscuro ->
                probando?.let { prueba ->
                    PanelPaletas(
                        config = prueba,
                        original = config,
                        oscuro = oscuro,
                        ambas = enLasDos,
                        onModo = { paletaAbierta = it },
                        onAmbas = { enLasDos = it },
                        onProbar = {
                            probando = if (enLasDos) prueba.conPaletaEnTodo(it) else prueba.conPaleta(it, oscuro)
                        },
                        onUsar = {
                            viewModel.ponerColores(prueba)
                            probando = null
                        },
                        onCancelar = { probando = null },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.45f)
                    )
                    return@Column
                }
                PanelColores(
                    config = config,
                    oscuro = oscuro,
                    onPaleta = { paletaAbierta = it },
                    onColor = { key, color -> viewModel.updateColorParam(key, color, oscuro) },
                    onPaletas = { probando = config },
                    onRestaurar = { viewModel.restaurarColores(oscuro) },
                    onCerrar = { paletaAbierta = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(0.45f)
                )
                return@Column
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.45f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                if (config.importado && revision != null) {
                    AvisoImportado(config, revision, onEscala = viewModel::cambiarEscala)
                }
                if (lector != null) {
                    Simulador(
                        config = config,
                        simulacion = simulacion,
                        onEmpezar = { simulacion = lector.simulacion() },
                        onCambio = { simulacion = it }
                    )
                }
                InterruptoresReacciones(config, viewModel::cambiarReaccion)
                config.floatParams.forEach { (key, param) ->
                    ShaderParamSlider(
                        paramKey = key,
                        param = param,
                        onValueChange = { newValue ->
                            viewModel.updateFloatParam(key, newValue)
                        }
                    )
                }
            }
        }
    }
}

@Preview(
    name = "Dark Mode",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
    showBackground = true,
    showSystemUi = true)
@Composable
fun WallpaperDetailScreenPreview() {
    ShaderWallpaperTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            WallpaperDetailScreen()
        }
    }
}
