package com.example.shaderwallpaper

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.shaderwallpaper.ui.theme.ShaderWallpaperTheme

open class MainActivity : ComponentActivity() {
    private lateinit var lector: LectorMovil
    private lateinit var ubicacion: UbicacionMovil
    private var ubicacionPermitida by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lector = LectorMovil(this, "app")
        ubicacion = UbicacionMovil(this)
        setContent {
            CompositionLocalProvider(LocalLectorMovil provides lector) { ShaderWallpaperTheme {
                // Navigation State
                var currentScreen by remember { mutableStateOf<Screen>(Screen.Gallery) }
                val viewModel: WallpaperViewModel = viewModel()

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when (currentScreen) {
                        is Screen.Gallery -> {
                            WallpaperGallery(
                                onWallpaperSelected = { id ->
                                    viewModel.selectWallpaper(id)
                                    currentScreen = Screen.Detail
                                },
                                viewModel = viewModel,
                                onLista = { currentScreen = Screen.Lista },
                                ubicacionPermitida = ubicacionPermitida,
                                onCambioUbicacion = ::revisarUbicacion
                            )
                        }
                        is Screen.Lista -> {
                            BackHandler { currentScreen = Screen.Gallery }
                            ListaScreen(
                                viewModel = viewModel,
                                onAnadir = { currentScreen = Screen.Elegir },
                                onBack = { currentScreen = Screen.Gallery }
                            )
                        }
                        is Screen.Elegir -> {
                            BackHandler { currentScreen = Screen.Lista }
                            ElegirParaLista(viewModel, onAcabar = { currentScreen = Screen.Lista })
                        }
                        is Screen.Detail -> {
                            // Handle system back button
                            BackHandler {
                                currentScreen = Screen.Gallery
                            }

                            WallpaperDetailScreen(
                                viewModel = viewModel,
                                onBack = { currentScreen = Screen.Gallery }
                            )
                        }
                    }
                }
            } }
        }
    }

    override fun onResume() {
        super.onResume()
        lector.mostrar()
        revisarUbicacion() // también al volver de los ajustes, por si allí se ha cambiado el permiso
    }

    private fun revisarUbicacion() {
        ubicacionPermitida = ubicacion.permitida()
        ubicacion.actualizar { lector.cambioUbicacion() }
    }

    override fun onPause() {
        super.onPause()
        lector.ocultar()
        ubicacion.cancelar()
    }

    // El modo oscuro no recrea la pantalla (ver el manifiesto): así la vista previa hace la transición
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        enableEdgeToEdge() // los iconos de la barra de estado cambian de color
        lector.cambioConfiguracion(newConfig)
    }

    override fun onDestroy() {
        super.onDestroy()
        lector.cerrar()
    }
}

sealed class Screen {
    object Gallery : Screen()
    object Detail : Screen()
    object Lista : Screen()
    object Elegir : Screen()
}

@Preview(showBackground = true,
        showSystemUi = true)
@Composable
fun WallpaperScreenPreview() {
    ShaderWallpaperTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background // This fixes the background for Dark Mode
        ) {
            WallpaperDetailScreen()
        }
    }
}
