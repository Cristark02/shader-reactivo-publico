package com.example.shaderwallpaper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun ShaderLivePreview(
    modifier: Modifier = Modifier,
    config: ShaderConfig,
    isPaused: Boolean = false,
    simulacion: Simulacion? = null,
    onRevision: (Revision) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    val revisar by rememberUpdatedState(onRevision)
    val glSurfaceView = remember {
        ShaderGLSurfaceView(context).apply {
            alRevisar = { revisar(it) }
            setConfig(config)
            animada = true
        }
    }

    // Antes que la pausa: al registrarse llega un «onResume»
    DisposableEffect(lifecycleOwner) {
        val soltar = glSurfaceView.registerLifecycle(lifecycleOwner)
        onDispose { soltar() }
    }

    LaunchedEffect(isPaused) {
        if (isPaused) {
            glSurfaceView.onPause()
        } else {
            glSurfaceView.onResume()
        }
    }

    SeguirMovil(glSurfaceView, simulacion)

    AndroidView(
        modifier = modifier,
        factory = { glSurfaceView },
        update = { view ->
            view.setConfig(config)
        }
    )
}

