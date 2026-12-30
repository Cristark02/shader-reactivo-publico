package com.example.shaderwallpaper

import android.content.SharedPreferences
import android.content.res.Configuration
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.util.Log
import android.view.SurfaceHolder
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LiveWallpaperService : WallpaperService() {
    // Puede haber varios a la vez: inicio, bloqueo y la vista previa del sistema
    private val lectores = mutableSetOf<LectorMovil>()

    override fun onCreateEngine(): Engine {
        return WallpaperEngine()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        lectores.forEach { it.cambioConfiguracion(newConfig) }
    }

    inner class WallpaperEngine : Engine(), SharedPreferences.OnSharedPreferenceChangeListener {
        private var glSurfaceView: WallpaperGLSurfaceView? = null
        private var renderer: WallpaperRenderer? = null
        private var lector: LectorMovil? = null
        private lateinit var pulso: Pulso
        private var ahorro: VigilanteAhorro? = null
        private val quietud = Quietud()
        private var aLaVista = false
        private var dibujadasAntes = 0
        private var cambioVisible = SystemClock.elapsedRealtime()
        private lateinit var store: WallpaperSettingsStore
        private lateinit var prefs: SharedPreferences

        private val engineScope = CoroutineScope(Dispatchers.Main + Job())

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)

            glSurfaceView = WallpaperGLSurfaceView()
            glSurfaceView?.elegirVersionGl()
            glSurfaceView?.setPreserveEGLContextOnPause(true)

            store = WallpaperSettingsStore(applicationContext)

            prefs = applicationContext.getSharedPreferences(Constants.PREFS_NAME, MODE_PRIVATE)
            prefs.registerOnSharedPreferenceChangeListener(this)

            pulso = Pulso(store.getLimiteFps(), ::latido)

            val fallbackConfig = ShaderConfig.DEFAULT_CONFIG
            // Si va a estar parado desde el principio, no en el segundo 0: hay fondos que ahí
            // aún están en negro
            val parado = VigilanteAhorro(this@LiveWallpaperService) {}.activo &&
                store.getModoAhorro() == ModoAhorro.PARAR
            renderer = WallpaperRenderer(
                fallbackConfig,
                faseInicial = if (parado) FASE_PARADO else 0f,
                seguridad = Seguridad.de(this@LiveWallpaperService),
                alRevisar = ::avisarSiBloqueado
            )

            // Antes de dibujar nada, para que el primer fotograma ya salga con el estado real
            lector = LectorMovil(this@LiveWallpaperService, "fondo") { suceso, ocurrioEn ->
                // Antes de que se vea nada: el fondo nuevo aparece ya desde el negro
                if (suceso == Suceso.ENCENDIDO) revisarLista()
                renderer?.suceder(suceso, ocurrioEn)
                despertar()
            }.also {
                lectores += it
                it.escuchar { estado, ocurrioEn ->
                    renderer?.cambiarEstado(estado, ocurrioEn)
                    if (quietud.cambio(estado)) despertar()
                }
            }
            ahorro = VigilanteAhorro(this@LiveWallpaperService) { ajustarFluidez() }

            glSurfaceView?.setRenderer(renderer)
            glSurfaceView?.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY // las pide el pulso

            // Al arrancar el móvil no hay encendido que contar
            if (!isPreview) ListaGuardada(this@LiveWallpaperService).revisar()
            // Load actual config in background
            reloadConfig()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            aLaVista = visible
            if (visible) {
                registrar(true) // antes de reanudar: la primera imagen ya cuenta como a la vista
                reloadConfig()
                lector?.mostrar()
                glSurfaceView?.onResume()
                ahorro?.mostrar()
                pulso.arrancar() // en ahorro, si nada ha cambiado, se para tras la primera imagen
            } else {
                pulso.parar()
                ahorro?.ocultar()
                lector?.ocultar()
                glSurfaceView?.onPause()
                registrar(false)
            }
        }

        /** También oculto: si se cargara al verse, asomaría un momento el de antes. */
        private fun revisarLista() {
            if (!isPreview && ListaGuardada(this@LiveWallpaperService).revisar()) reloadConfig()
        }

        /** Se ve el fondo de reserva: sin decir por qué, parecería un fallo de la app. */
        private fun avisarSiBloqueado(revision: Revision) {
            if (!revision.bloqueado || revision.config.shaderId !in Seguridad.de(this@LiveWallpaperService).avisos()) return
            Log.w(TAG, "BLOQUEADO ${revision.config.shaderId}")
            Toast.makeText(
                applicationContext, getString(R.string.bloqueado_aviso, revision.config.name), Toast.LENGTH_LONG
            ).show()
        }

        private fun latido() {
            glSurfaceView?.requestRender()
            if (quietud.puedeParar(SystemClock.elapsedRealtime(), renderer?.quieto == true)) {
                pulso.parar()
                Log.i(TAG, "QUIETO fase=${renderer?.fase}")
            }
        }

        /** Algo ha cambiado: si el fondo estaba quieto, vuelve a dibujar hasta que se asiente. */
        private fun despertar() {
            quietud.despertar(SystemClock.elapsedRealtime())
            if (aLaVista) pulso.arrancar()
        }

        /** Según el límite elegido y el ahorro de batería. */
        private fun ajustarFluidez() {
            val modo = if (ahorro?.activo == true) store.getModoAhorro() else ModoAhorro.IGUAL
            pulso.cambiarLimite(if (modo == ModoAhorro.LENTO) ModoAhorro.FPS_LENTO else store.getLimiteFps())
            val detenida = modo == ModoAhorro.PARAR
            if (renderer?.detenida == detenida) return
            Log.i(TAG, if (detenida) "se para por el ahorro de batería" else "sigue")
            renderer?.detenida = detenida
            despertar()
        }

        // De aquí saca `scripts/fondo.sh` la fluidez real y que la animación sigue donde estaba
        private fun registrar(visible: Boolean) {
            val ahora = SystemClock.elapsedRealtime()
            val dibujadas = renderer?.dibujadas ?: 0
            Log.i(
                TAG,
                "${if (visible) "VISIBLE" else "OCULTO"} fase=${renderer?.fase} " +
                    "imagenes=${dibujadas - dibujadasAntes} ms=${ahora - cambioVisible}"
            )
            dibujadasAntes = dibujadas
            cambioVisible = ahora
        }

        // Called automatically when the user modifies settings in the MainActivity
        override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
            ajustarFluidez()
            if (isVisible || key == Constants.KEY_ACTIVE_WALLPAPER_ID) {
                reloadConfig()
            }
        }

        private fun reloadConfig() {
            engineScope.launch {
                val newConfig = withContext(Dispatchers.IO) {
                    buildConfigFromPrefs()
                }
                if (newConfig == renderer?.config) return@launch
                glSurfaceView?.queueEvent {
                    renderer?.config = newConfig
                }
                despertar()
            }
        }

        /**
         * Loads the active wallpaper ID from storage, parses the corresponding JSON/GLSL from assets,
         * and applies any user overrides.
         */
        private fun buildConfigFromPrefs(): ShaderConfig {
            val configManager = WallpaperConfigurationManager(applicationContext)
            return configManager.getActiveWallpaperConfig()
        }

        override fun onDestroy() {
            super.onDestroy()
            aLaVista = false
            pulso.parar()
            ahorro?.ocultar()
            lector?.let {
                it.cerrar()
                lectores -= it
            }
            lector = null
            engineScope.cancel() // Clean up coroutines
            prefs.unregisterOnSharedPreferenceChangeListener(this)
            glSurfaceView?.destroy()
            glSurfaceView = null
        }

        inner class WallpaperGLSurfaceView : GLSurfaceView(this@LiveWallpaperService) {
            override fun getHolder(): SurfaceHolder {
                return this@WallpaperEngine.surfaceHolder
            }

            fun destroy() {
                super.onDetachedFromWindow()
            }
        }
    }

    private companion object {
        const val TAG = "LiveWallpaperService"
        const val FASE_PARADO = 12f
    }
}
