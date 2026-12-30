package com.example.shaderwallpaper

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner

class ShaderGLSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : GLSurfaceView(context, attrs) {

    private var renderer: WallpaperRenderer? = null
    private val pulso = Pulso(WallpaperSettingsStore(context).getLimiteFps()) { requestRender() }
    private var pausada = false
    private var colocada = false

    /** Si es false, solo dibuja cuando hay algo que cambiar (galería). */
    var animada = false
        set(valor) {
            field = valor
            ajustarPulso()
        }

    var onTouchListenerCallback: ((MotionEvent) -> Boolean)? = null

    /** Antes de [setConfig]. Ver [WallpaperRenderer]. */
    var soloProbados = false

    /** Recibe, en el hilo principal, si el fondo compila, si está bloqueado y cuánto tarda. */
    var alRevisar: ((Revision) -> Unit)? = null

    init {
        elegirVersionGl()
        setPreserveEGLContextOnPause(true)
    }

    fun setConfig(config: ShaderConfig) {
        if (renderer == null) {
            renderer = WallpaperRenderer(
                config,
                faseInicial = FASE_VISTA_PREVIA,
                seguridad = Seguridad.de(context),
                soloProbados = soloProbados,
                alRevisar = { alRevisar?.invoke(it) }
            ) {
                // La galería solo dibuja cuando se le pide: sin esto, un cambio se quedaría a medias
                if (renderer?.enTransicion == true && !animada) {
                    requestRender()
                }
            }
            setRenderer(renderer)
            // Siempre a petición: cuando está animada, las pide el pulso
            renderMode = RENDERMODE_WHEN_DIRTY
        } else {
            val currentRenderer = renderer!!
            if (currentRenderer.config != config) {
                currentRenderer.config = config
                requestRender()
            }
        }
    }

    private fun ajustarPulso() {
        if (animada && colocada && !pausada) pulso.arrancar() else pulso.parar()
    }

    override fun onResume() {
        super.onResume()
        pausada = false
        ajustarPulso()
    }

    override fun onPause() {
        pausada = true
        ajustarPulso()
        super.onPause()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        colocada = true
        ajustarPulso()
    }

    override fun onDetachedFromWindow() {
        colocada = false
        ajustarPulso()
        super.onDetachedFromWindow()
    }

    /** El límite se cambia en la galería, con sus vistas ya creadas. */
    fun cambiarLimite(fps: Int) = pulso.cambiarLimite(fps)

    /** Desde el hilo principal. Ver [MotorEstado.cambiar]. */
    fun cambiarEstado(nuevo: EstadoMovil, ocurrioEn: Long = SystemClock.elapsedRealtime()) {
        renderer?.cambiarEstado(nuevo, ocurrioEn)
        requestRender()
    }

    /** Desde el hilo principal. Ver [MotorEstado.suceder]. */
    fun suceder(suceso: Suceso, ocurrioEn: Long) {
        renderer?.suceder(suceso, ocurrioEn)
        requestRender()
    }

    fun getRenderer(): WallpaperRenderer? {
        return renderer
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        return onTouchListenerCallback?.invoke(event) ?: super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    /** Hay que llamar a lo que devuelve al quitar la vista: si no, se queda en memoria. */
    fun registerLifecycle(lifecycleOwner: LifecycleOwner): () -> Unit {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    onResume()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    onPause()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        return { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    private companion object {
        /**
         * La galería enseña un solo instante, y en el segundo 0 hay fondos que aún están en negro
         * (Domain Warp Noise entra con un fundido). Es el mismo instante que el de las capturas.
         */
        const val FASE_VISTA_PREVIA = 12f
    }
}
