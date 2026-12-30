package com.example.shaderwallpaper

import android.view.GestureDetector
import android.view.MotionEvent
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
fun GalleryShaderPreview(
    config: ShaderConfig,
    isScrolling: Boolean,
    limiteFps: Int,
    modifier: Modifier = Modifier,
    onPreviewClicked: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val alTocar by rememberUpdatedState(onPreviewClicked)

    // Detect single taps for navigation vs long presses for preview
    val gestureDetector = remember {
        GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                alTocar()
                return true
            }
        })
    }

    val glSurfaceView = remember {
        ShaderGLSurfaceView(context).apply {
            soloProbados = true // los importados se estrenan en el editor, de uno en uno
            setConfig(config)
            animada = false

            onTouchListenerCallback = { event ->
                if (gestureDetector.onTouchEvent(event)) {
                    performClick()
                    animada = false
                    false // consumed
                } else {
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            animada = true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            animada = false
                        }
                    }
                    true
                }
            }
        }
    }

    LaunchedEffect(isScrolling) {
        if (!isScrolling) {
            glSurfaceView.animada = false
        }
    }

    // Lifecycle management is now easier if we use the helper or just keep existing observer
    DisposableEffect(lifecycleOwner) {
        val soltar = glSurfaceView.registerLifecycle(lifecycleOwner)
        onDispose { soltar() }
    }

    LaunchedEffect(limiteFps) { glSurfaceView.cambiarLimite(limiteFps) }

    SeguirMovil(glSurfaceView)

    AndroidView(
        modifier = modifier,
        factory = { glSurfaceView },
        update = { view ->
            view.setConfig(config)
            view.requestRender()
        }
    )
}



