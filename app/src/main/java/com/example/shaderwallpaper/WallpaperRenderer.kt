package com.example.shaderwallpaper

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * @param tiempoFijo congela la animación en ese segundo (pantalla de pruebas).
 * @param estadoFijo envía siempre ese estado, sin pasar por el motor (pantalla de pruebas).
 * @param faseInicial segundo en el que arranca la animación.
 * @param alDibujar se llama en el hilo de OpenGL tras cada fotograma, con el error del shader
 *   si se está mostrando el de reserva.
 * @param seguridad vigila los fondos importados. Null: se dibujan sin más (pantalla de pruebas).
 * @param soloProbados no estrena ningún importado: hasta que otra vista lo pruebe, sale el de reserva.
 * @param alRevisar se llama en el hilo principal al saber si un fondo compila, si está bloqueado y,
 *   a los pocos segundos, cuánto tarda un importado.
 */
class WallpaperRenderer(
    @Volatile var config: ShaderConfig,
    private val tiempoFijo: Float? = null,
    private val estadoFijo: EstadoMovil? = null,
    private val faseInicial: Float = 0f,
    private val seguridad: Seguridad? = null,
    private val soloProbados: Boolean = false,
    private val alRevisar: ((Revision) -> Unit)? = null,
    private val alDibujar: ((error: String?) -> Unit)? = null
) : GLSurfaceView.Renderer {

    private var program = 0

    // Standard uniforms that ALMOST ALL shaders will need
    private var timeLocation = 0
    private var resolutionLocation = 0
    private var offsetLocation = 0
    private var dateLocation = 0
    private var frameLocation = 0
    private var frameEntero = true

    // Imágenes dibujadas con este shader: es lo que recibe como `frame`
    private var imagenes = 0

    private val principal = Handler(Looper.getMainLooper())

    @Volatile
    private var prueba: Prueba? = null

    // Si el shader compilado es el pedido o, por seguridad, el de reserva
    private var permitidoCompilado = true

    // Último shader que se intentó compilar, haya salido bien o no: así uno roto no se
    // reintenta en cada fotograma
    private var configCompilada: ShaderConfig? = null

    // Última configuración cuyos interruptores se han pasado al motor
    private var configAjustada: ShaderConfig? = null
    private var estadoFijoAjustado = estadoFijo

    // Por qué se está mostrando el shader de reserva; null si el pedido funciona
    private var errorShader: String? = null

    // Dynamic uniforms: Maps "variable_name" -> GL integer location
    private val uniformLocations = mutableMapOf<String, Int>()

    // Valores del estado del móvil que declara el shader, con su sitio
    private val estadoLocations = mutableListOf<Pair<Int, (EstadoMovil) -> Float>>()

    private val motor = MotorEstado(faseInicial)

    /** Queda una transición o un efecto a medias. Se lee en el hilo de OpenGL, dentro de [alDibujar]. */
    val enTransicion: Boolean get() = motor.enTransicion || motor.efectoEnMarcha || preparandoImagen

    /** Ver [MotorEstado.detenida]. */
    var detenida: Boolean
        get() = motor.detenida
        set(valor) {
            motor.detenida = valor
        }

    /** Ver [MotorEstado.quieto]. */
    val quieto: Boolean get() = motor.quieto && !preparandoImagen

    // Solo en los fondos con `still_path`
    private var imagenQuieta: ImagenQuieta? = null

    @Volatile
    private var preparandoImagen = false

    // Sube desde el hilo principal: con uno nuevo, imagen nueva
    private val desbloqueos = AtomicInteger()
    private var desbloqueosVistos = 0

    /** Segundo de la animación por el que va. Fuera del hilo de OpenGL, solo orientativo. */
    val fase: Float get() = motor.fase

    /** Imágenes dibujadas desde el principio, para el registro. */
    @Volatile
    var dibujadas = 0
        private set

    private var surfaceWidth = 0
    private var surfaceHeight = 0

    // Capa negra: encender, bloquear y el modo oscuro de los importados
    private val velo = Capa(NEGRO, GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

    // Luz de la linterna en los importados. Rellena lo que falta hasta el blanco: nunca lo pasa
    private val haz = Capa(HAZ, GLES20.GL_ONE_MINUS_DST_COLOR, GLES20.GL_ONE)

    // Para los fondos que se dibujan a menor resolución
    private val lienzo = LienzoReducido()

    private val vertices = floatArrayOf(
        -1.0f, -1.0f,
        1.0f, -1.0f,
        -1.0f,  1.0f,
        1.0f,  1.0f
    )

    private val vertexBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(vertices.size * 4) // 4 bytes per float
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .put(vertices)

    // A simple pass-through vertex shader (doesn't change)
    private val vertexShaderCode = """
        attribute vec2 position;
        void main() {
            gl_Position = vec4(position, 0.0, 1.0);
        }
    """.trimIndent()

    // La pareja tiene que ser de la misma versión que el shader del fondo
    private val vertexShaderCode3 = """
        #version 300 es
        in vec2 position;
        void main() {
            gl_Position = vec4(position, 0.0, 1.0);
        }
    """.trimIndent()

    private val timeUniformAliases = listOf("time", "u_time", "iTime", "uTime", "iGlobalTime")
    private val timeUniformLocations = mutableListOf<Int>()

    init {
        vertexBuffer.position(0)
    }

    /**
     * Imagen intermedia, más pequeña que la pantalla. Un fondo no puede cambiar el tamaño de su
     * superficie (`setFixedSize` lanza una excepción), así que se dibuja aquí y se amplía.
     * Solo se usa en el hilo de OpenGL.
     */
    private inner class LienzoReducido {
        private var textura = 0
        private var marco = 0
        private var ancho = 0
        private var alto = 0
        private var programa = 0
        private var falla = false
        private val destino = IntArray(1)

        /** El contexto es nuevo: lo de antes ya no existe. */
        fun olvidar() {
            textura = 0
            marco = 0
            ancho = 0
            alto = 0
            programa = 0
            falla = false
        }

        /** Lo que se dibuje a partir de ahora va a la imagen. Si no se puede, false y a la pantalla. */
        fun empezar(nuevoAncho: Int, nuevoAlto: Int): Boolean {
            if (falla) return false
            GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, destino, 0)
            if (programa == 0) {
                programa = crearPrograma(AMPLIAR) { Log.e(TAG, "no se puede ampliar: $it") }
            }
            if (programa != 0 && (nuevoAncho != ancho || nuevoAlto != alto)) crear(nuevoAncho, nuevoAlto)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marco)
            falla = programa == 0 ||
                GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE
            if (falla) {
                Log.e(TAG, "sin imagen intermedia: se dibuja a tamaño completo")
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, destino[0])
            }
            return !falla
        }

        private fun crear(nuevoAncho: Int, nuevoAlto: Int) {
            val id = IntArray(1)
            if (textura == 0) {
                GLES20.glGenTextures(1, id, 0)
                textura = id[0]
                GLES20.glGenFramebuffers(1, id, 0)
                marco = id[0]
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textura)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, nuevoAncho, nuevoAlto, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, marco)
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, textura, 0
            )
            ancho = nuevoAncho
            alto = nuevoAlto
        }

        /** Lleva la imagen, ampliada, a donde se iba a dibujar. */
        fun ampliar(anchoFinal: Int, altoFinal: Int) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, destino[0])
            GLES20.glViewport(0, 0, anchoFinal, altoFinal)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(programa)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textura)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(programa, "imagen"), 0)
            GLES20.glUniform2f(
                GLES20.glGetUniformLocation(programa, "tamano"), anchoFinal.toFloat(), altoFinal.toFloat()
            )
            val posicion = GLES20.glGetAttribLocation(programa, "position")
            GLES20.glEnableVertexAttribArray(posicion)
            GLES20.glVertexAttribPointer(posicion, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(posicion)
        }
    }

    /**
     * Capa translúcida encima del fondo ya dibujado: cambia cualquiera sin tocar su shader.
     * Si algo falla no se dibuja, y el fondo se ve normal. Solo se usa en el hilo de OpenGL.
     */
    private inner class Capa(private val codigo: String, private val origen: Int, private val destino: Int) {
        private var programa = 0
        private var falla = false

        /** El contexto es nuevo: lo de antes ya no existe. */
        fun olvidar() {
            programa = 0
            falla = false
        }

        fun dibujar(opacidad: Float) {
            if (falla || opacidad <= 0f) return
            if (programa == 0) {
                programa = crearPrograma(codigo) { Log.e(TAG, "sin capa: $it") }
                falla = programa == 0
                if (falla) return
            }
            GLES20.glUseProgram(programa)
            GLES20.glUniform1f(GLES20.glGetUniformLocation(programa, "opacidad"), opacidad)
            GLES20.glUniform2f(
                GLES20.glGetUniformLocation(programa, "tamano"), surfaceWidth.toFloat(), surfaceHeight.toFloat()
            )
            GLES20.glEnable(GLES20.GL_BLEND)
            // La transparencia de la imagen no se toca: detrás del fondo no hay nada que enseñar
            GLES20.glBlendFuncSeparate(origen, destino, GLES20.GL_ZERO, GLES20.GL_ONE)
            val posicion = GLES20.glGetAttribLocation(programa, "position")
            GLES20.glEnableVertexAttribArray(posicion)
            GLES20.glVertexAttribPointer(posicion, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(posicion)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
    }

    /** Un importado que se está probando. Se acaba una sola vez, desde el hilo que sea. */
    private inner class Prueba(val config: ShaderConfig, private val seguridad: Seguridad) {
        val ensayo = Ensayo()
        private val acabada = AtomicBoolean(false)
        private var avisada = false

        init {
            seguridad.empezar(config.shaderId)
        }

        fun acabar(bien: Boolean) {
            if (acabada.compareAndSet(false, true)) {
                seguridad.acabar(config.shaderId, config.fragmentShaderCode, bien)
            }
        }

        /** En el hilo de OpenGL, con la imagen ya terminada. */
        fun trasImagen(ms: Float) {
            if (ensayo.acabaImagen(SystemClock.elapsedRealtime(), ms)) {
                Log.e(TAG, "'${config.shaderId}' se quita: tarda $ms ms por imagen")
                seguridad.bloquear(config.shaderId)
                acabar(bien = false)
                prueba = null
            } else if (!avisada) {
                avisada = true
                // Con reloj aparte: si la vista se oculta, no llegan más imágenes
                principal.postDelayed(::revisar, ESPERA_PRUEBA_MS)
            }
        }

        private fun revisar() {
            if (acabada.get()) return
            if (!ensayo.superado(SystemClock.elapsedRealtime())) {
                principal.postDelayed(::revisar, 1000)
                return
            }
            acabar(bien = true)
            if (prueba !== this) return
            prueba = null
            val ms = ensayo.ms()
            Log.i(TAG, "PROBADO ${config.shaderId} ms=$ms vista=${surfaceWidth}x$surfaceHeight escala=${config.escala}")
            alRevisar?.invoke(Revision(config, ms = ms, ancho = surfaceWidth, alto = surfaceHeight))
        }
    }

    /** Desde el hilo principal. Ver [MotorEstado.suceder]. */
    fun suceder(suceso: Suceso, ocurrioEn: Long) {
        motor.suceder(suceso, ocurrioEn)
        if (suceso == Suceso.DESBLOQUEO) desbloqueos.incrementAndGet()
    }

    /** Desde el hilo principal. Ver [MotorEstado.cambiar]. */
    fun cambiarEstado(nuevo: EstadoMovil, ocurrioEn: Long = SystemClock.elapsedRealtime()) =
        motor.cambiar(nuevo, ocurrioEn)

    override fun onSurfaceCreated(gl: GL10?, eglConfig: EGLConfig?) {
        // El contexto es nuevo: los identificadores del anterior ya no valen, y borrarlos
        // podría llevarse por delante uno recién creado con el mismo número
        program = 0
        configCompilada = null
        lienzo.olvidar()
        velo.olvidar()
        haz.olvidar()
        imagenQuieta = null
        preparar(config)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
    }

    private fun permitido(config: ShaderConfig): Boolean {
        if (seguridad == null || !config.importado) return true
        return !seguridad.bloqueado(config.shaderId) &&
            (!soloProbados || seguridad.probado(config.shaderId, config.fragmentShaderCode))
    }

    private fun preparar(config: ShaderConfig) {
        val permitido = permitido(config)
        permitidoCompilado = permitido
        empezarPrueba(config.takeIf { permitido }) // antes de compilar: también eso puede colgarse
        recompileShader(config, permitido)
        val error = errorShader
        if (error != null) empezarPrueba(null)
        val bloqueado = !permitido && !soloProbados
        principal.post { alRevisar?.invoke(Revision(config, error, bloqueado)) }
    }

    /** Null, o un fondo de serie: deja la que hubiera sin empezar otra. */
    private fun empezarPrueba(config: ShaderConfig?) {
        prueba?.acabar(bien = false)
        prueba = if (seguridad != null && !soloProbados && config?.importado == true) Prueba(config, seguridad) else null
    }

    /** Prepara el shader pedido o, si falla, el de reserva. Nunca lanza excepciones. */
    private fun recompileShader(config: ShaderConfig, permitido: Boolean) {
        if (program != 0) GLES20.glDeleteProgram(program)
        configCompilada = config
        errorShader = null
        imagenes = 0
        imagenQuieta?.borrar()
        imagenQuieta = null
        preparandoImagen = false

        program = if (!permitido) 0 else crearPrograma(config.fragmentShaderCode) { error ->
            errorShader = error
            Log.e(TAG, "Falla el shader '${config.shaderId}', se usa el de reserva: $error")
        }
        if (program != 0 && config.codigoQuieto != null) {
            val quieto = crearPrograma(config.codigoQuieto) { error ->
                errorShader = "still_path: $error"
                Log.e(TAG, "Falla la imagen quieta de '${config.shaderId}', se usa el de reserva: $error")
            }
            if (quieto != 0) {
                // Las vistas previas, siempre el mismo: la galería no baila cada vez que se abre
                val primero = INSTANTE_VISTA_PREVIA.takeIf { faseInicial > 0f }
                imagenQuieta = ImagenQuieta(quieto, tiempoFijo, primero, vertexBuffer)
            } else {
                GLES20.glDeleteProgram(program)
                program = 0
            }
        }
        if (program == 0) {
            program = crearPrograma(ShaderConfig.DEFAULT_SHADER) { error ->
                Log.e(TAG, "Falla también el shader de reserva: $error")
            }
        }

        timeUniformLocations.clear()
        uniformLocations.clear()
        estadoLocations.clear()
        if (program == 0) return

        timeLocation = GLES20.glGetUniformLocation(program, "time")
        resolutionLocation = GLES20.glGetUniformLocation(program, "resolution")
        offsetLocation = GLES20.glGetUniformLocation(program, "offset")
        dateLocation = GLES20.glGetUniformLocation(program, "date").takeIf { tipo("date") == GLES20.GL_FLOAT_VEC4 } ?: -1
        frameLocation = GLES20.glGetUniformLocation(program, "frame")
        frameEntero = tipo("frame") == GLES20.GL_INT

        timeUniformAliases.forEach { name ->
            val loc = GLES20.glGetUniformLocation(program, name)
            if (loc != -1) timeUniformLocations.add(loc)
        }

        config.floatParams.keys.forEach { key ->
            val loc = GLES20.glGetUniformLocation(program, key)
            if (loc != -1) uniformLocations[key] = loc
        }

        config.colorParams.keys.forEach { key ->
            val loc = GLES20.glGetUniformLocation(program, key)
            if (loc != -1) uniformLocations[key] = loc
        }

        EstadoMovil.UNIFORMS.forEach { (key, leer) ->
            val loc = GLES20.glGetUniformLocation(program, key)
            if (loc != -1) estadoLocations += loc to leer
        }
    }

    /** El tipo de un valor del shader, o null si no lo usa. */
    private fun tipo(nombre: String): Int? {
        val dato = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_ACTIVE_UNIFORMS, dato, 0)
        val tipo = IntArray(1)
        return (0 until dato[0]).firstOrNull {
            GLES20.glGetActiveUniform(program, it, IntArray(1), 0, tipo, 0) == nombre
        }?.let { tipo[0] }
    }

    /** Devuelve 0 si no compila o no enlaza, tras llamar a [alFallar] con el motivo. */
    private fun crearPrograma(fragmentShaderCode: String, alFallar: (String) -> Unit): Int {
        val vertexShader = loadShader(
            GLES20.GL_VERTEX_SHADER,
            if (VERSION_3.containsMatchIn(fragmentShaderCode)) vertexShaderCode3 else vertexShaderCode,
            alFallar
        )
        if (vertexShader == 0) return 0
        val fragmentShader = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentShaderCode, alFallar)
        if (fragmentShader == 0) {
            GLES20.glDeleteShader(vertexShader)
            return 0
        }

        val nuevo = GLES20.glCreateProgram()
        GLES20.glAttachShader(nuevo, vertexShader)
        GLES20.glAttachShader(nuevo, fragmentShader)
        GLES20.glLinkProgram(nuevo)

        // Detach and delete shaders after linking
        GLES20.glDetachShader(nuevo, vertexShader)
        GLES20.glDetachShader(nuevo, fragmentShader)
        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(nuevo, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            alFallar("no enlaza: ${GLES20.glGetProgramInfoLog(nuevo)}")
            GLES20.glDeleteProgram(nuevo)
            return 0
        }
        return nuevo
    }

    override fun onDrawFrame(gl: GL10?) {
        dibujadas++
        val currentConfig = config
        val ahora = SystemClock.elapsedRealtime()
        if (currentConfig !== configAjustada) {
            val fijos = currentConfig.valoresFijos()
            // Tocar un interruptor se anima; cargar otro shader, no
            motor.fijar(fijos, ahora, animar = currentConfig.mismoPrograma(configAjustada))
            estadoFijoAjustado = estadoFijo?.con(fijos)
            configAjustada = currentConfig
        }
        val delMotor = motor.fotograma(ahora) { currentConfig.ritmo(estadoFijoAjustado ?: it) }
        val estado = estadoFijoAjustado ?: delMotor

        if (!currentConfig.mismoPrograma(configCompilada) || permitido(currentConfig) != permitidoCompilado) {
            preparar(currentConfig)
        } else if (currentConfig.importado && currentConfig.escala != configCompilada?.escala) {
            configCompilada = currentConfig
            if (permitidoCompilado && errorShader == null) empezarPrueba(currentConfig) // a ver cuánto tarda ahora
        }
        val prueba = prueba
        prueba?.ensayo?.empiezaImagen(ahora)
        val empieza = System.nanoTime()

        imagenQuieta?.let {
            val cuantos = desbloqueos.get()
            if (cuantos != desbloqueosVistos && Reaccion.UNLOCK !in currentConfig.apagadas) {
                it.pedir(animar = estado.unlockAge < MotorEstado.DURACION_DESBLOQUEO)
            }
            desbloqueosVistos = cuantos
            it.preparar(ahora, surfaceWidth, surfaceHeight)
            preparandoImagen = it.trabajando
        }

        val (pedidoAncho, pedidoAlto) = currentConfig.tamanoDibujo(surfaceWidth, surfaceHeight)
        val reducido = program != 0 && (pedidoAncho != surfaceWidth || pedidoAlto != surfaceHeight) &&
            lienzo.empezar(pedidoAncho, pedidoAlto)
        val ancho = if (reducido) pedidoAncho else surfaceWidth
        val alto = if (reducido) pedidoAlto else surfaceHeight
        GLES20.glViewport(0, 0, ancho, alto)

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (program == 0) {
            alDibujar?.invoke(errorShader)
            return
        }
        GLES20.glUseProgram(program)
        imagenQuieta?.enlazar(program, ahora)

        val time = tiempoFijo ?: motor.fase
        if (timeLocation != -1) GLES20.glUniform1f(timeLocation, time)
        timeUniformLocations.forEach { loc ->
            if (loc != timeLocation) {
                GLES20.glUniform1f(loc, time)
            }
        }

        if (resolutionLocation != -1) {
            GLES20.glUniform2f(resolutionLocation, ancho.toFloat(), alto.toFloat())
        }

        if (dateLocation != -1) {
            // Como en Shadertoy: año, mes desde 0, día y segundos desde medianoche
            val c = Calendar.getInstance()
            val segundos = c[Calendar.HOUR_OF_DAY] * 3600 + c[Calendar.MINUTE] * 60 + c[Calendar.SECOND] +
                c[Calendar.MILLISECOND] / 1000f
            GLES20.glUniform4f(
                dateLocation, c[Calendar.YEAR].toFloat(), c[Calendar.MONTH].toFloat(),
                c[Calendar.DAY_OF_MONTH].toFloat(), segundos
            )
        }
        if (frameLocation != -1) {
            val frame = tiempoFijo?.let { (it * 60f).toInt() } ?: imagenes
            if (frameEntero) GLES20.glUniform1i(frameLocation, frame)
            else GLES20.glUniform1f(frameLocation, frame.toFloat())
        }
        imagenes++

        currentConfig.floatParams.forEach { (key, param) ->
            uniformLocations[key]?.let { loc ->
                GLES20.glUniform1f(loc, param.value)
            }
        }

        currentConfig.colorParams.keys.forEach { key ->
            uniformLocations[key]?.let { loc ->
                val color = currentConfig.color(key, estado)
                GLES20.glUniform3f(loc, color.red, color.green, color.blue)
            }
        }

        estadoLocations.forEach { (loc, leer) -> GLES20.glUniform1f(loc, leer(estado)) }

        val positionHandle = GLES20.glGetAttribLocation(program, "position")
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(positionHandle)
        if (reducido) lienzo.ampliar(surfaceWidth, surfaceHeight)
        if (currentConfig.importado) {
            velo.dibujar(currentConfig.sombra(estado))
            haz.dibujar(currentConfig.haz(estado))
        }
        velo.dibujar(currentConfig.velo(estado))
        if (prueba != null) {
            GLES20.glFinish() // que la gráfica acabe de verdad: solo en los primeros segundos
            prueba.trasImagen((System.nanoTime() - empieza) / 1e6f)
        }
        alDibujar?.invoke(errorShader)
    }

    private fun loadShader(type: Int, shaderCode: String, alFallar: (String) -> Unit): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, shaderCode)
        GLES20.glCompileShader(shader)

        // Check compile status
        val compileStatus = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compileStatus, 0)

        if (compileStatus[0] == 0) {
            alFallar("no compila: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }

        return shader
    }

    private companion object {
        const val TAG = "WallpaperRenderer"
        const val ESPERA_PRUEBA_MS = 3000L
        const val INSTANTE_VISTA_PREVIA = 97f

        val VERSION_3 = Regex("""^\s*#version\s+3\d\d\s+es""", RegexOption.MULTILINE)

        // Centro suave y más ancho cuanto más lejos del foco. El grano evita que se vean escalones
        val HAZ = """
            precision highp float;
            uniform float opacidad;
            uniform vec2 tamano;
            void main() {
                vec2 uv = (2.0 * gl_FragCoord.xy - tamano) / tamano.y;
                float lado = sqrt(uv.x * uv.x + 0.01) - 0.1;
                float haz = exp(-2.5 * lado / (1.35 - uv.y)) * smoothstep(-0.9, 1.0, uv.y);
                float grano = fract(52.98 * fract(dot(gl_FragCoord.xy, vec2(0.0671, 0.00584)))) - 0.5;
                gl_FragColor = vec4(vec3(1.0, 0.95, 0.85) * 0.4 * haz * opacidad + grano / 255.0, 1.0);
            }
        """.trimIndent()

        val NEGRO = """
            precision mediump float;
            uniform float opacidad;
            void main() {
                gl_FragColor = vec4(0.0, 0.0, 0.0, opacidad);
            }
        """.trimIndent()

        val AMPLIAR = """
            precision highp float;
            uniform sampler2D imagen;
            uniform vec2 tamano;
            void main() {
                gl_FragColor = texture2D(imagen, gl_FragCoord.xy / tamano);
            }
        """.trimIndent()
    }
}

/** Lo que se sabe de un fondo tras intentar dibujarlo. [ms], por imagen, en una vista de [ancho] por [alto]. */
data class Revision(
    val config: ShaderConfig,
    val error: String? = null,
    val bloqueado: Boolean = false,
    val ms: Float? = null,
    val ancho: Int = 0,
    val alto: Int = 0
)

/** OpenGL ES 3.0 si el móvil puede: lo piden los fondos de Shadertoy. Si no, 2.0, como siempre. */
fun GLSurfaceView.elegirVersionGl() {
    val sistema = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    setEGLContextClientVersion(if (sistema.deviceConfigurationInfo.reqGlEsVersion >= 0x30000) 3 else 2)
}
