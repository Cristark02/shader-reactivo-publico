package com.example.shaderwallpaper

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/** El lector que comparten todas las vistas previas de la app. Null en las de Android Studio. */
val LocalLectorMovil = staticCompositionLocalOf<LectorMovil?> { null }

/**
 * Mientras esté en pantalla, [vista] recibe el estado real del móvil o, si lo hay, lo de la [simulacion].
 * Al pasar de uno a otro hay transición, como en un cambio de verdad.
 */
@Composable
fun SeguirMovil(vista: ShaderGLSurfaceView, simulacion: Simulacion? = null) {
    val lector = LocalLectorMovil.current
    if (simulacion != null) {
        val simulado = remember(simulacion) { simulacion.estado() }
        LaunchedEffect(vista, simulado) { vista.cambiarEstado(simulado) }
        // Al abrir otra vista se repiten, pero el motor no enseña los que ya son viejos
        LaunchedEffect(vista, simulacion.encendidoEn) {
            simulacion.encendidoEn?.let { vista.suceder(Suceso.ENCENDIDO, it) }
        }
        LaunchedEffect(vista, simulacion.desbloqueadoEn) {
            simulacion.desbloqueadoEn?.let { vista.suceder(Suceso.DESBLOQUEO, it) }
        }
        return
    }
    DisposableEffect(lector, vista) {
        val oyente = { estado: EstadoMovil, ocurrioEn: Long -> vista.cambiarEstado(estado, ocurrioEn) }
        lector?.escuchar(oyente)
        onDispose { lector?.dejarDeEscuchar(oyente) }
    }
}
