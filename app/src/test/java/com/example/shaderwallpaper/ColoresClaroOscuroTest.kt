package com.example.shaderwallpaper

import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColoresClaroOscuroTest {
    private val rojo = Color(0xFFDE443B)
    private val granate = Color(0xFF4A1420)
    private val verde = Color(0xFF00FF00)
    private val cian = Color(0xFF20C0D0)

    /** «rojo» tiene color oscuro en el `.json`; «azul», no: lo oscurece el shader. */
    private val base = ShaderJsonParser.parseConfig(
        "x",
        JSONObject(
            """{"variables": {
                "rojo": {"type": "color", "default": "#DE443B"},
                "azul": {"type": "color", "default": "#006BB4"}},
              "reactions": {"dark": {"colors": {"rojo": "#4A1420"}}, "charging": {"rate": 2}}}"""
        ),
        "codigo"
    ) {}

    private fun ShaderConfig.enClaro(clave: String = "rojo") = color(clave, EstadoMovil.REPOSO)
    private fun ShaderConfig.enOscuro(clave: String = "rojo") = color(clave, EstadoMovil(dark = 1f))

    // --- Las cuatro combinaciones ---

    @Test
    fun `sin cambiar ninguna, las dos son las del json`() {
        assertEquals(rojo, base.enClaro())
        assertEquals(granate, base.enOscuro())
    }

    @Test
    fun `cambiada solo la clara, la oscura es la suya oscurecida`() {
        val config = base.conColor("rojo", verde, oscuro = false)
        assertEquals(verde, config.enClaro())
        val oscuro = config.enOscuro()
        assertEquals(0f, oscuro.red)
        assertEquals(0f, oscuro.blue)
        assertTrue("$oscuro", oscuro.green in 0.15f..0.6f)
    }

    @Test
    fun `cambiada solo la oscura, la clara sigue siendo la original`() {
        val config = base.conColor("rojo", cian, oscuro = true)
        assertEquals(rojo, config.enClaro())
        assertEquals(cian, config.enOscuro())
    }

    @Test
    fun `cambiadas las dos, cada una es la elegida`() {
        val config = base.conColor("rojo", verde, oscuro = false).conColor("rojo", cian, oscuro = true)
        assertEquals(verde, config.enClaro())
        assertEquals(cian, config.enOscuro())
        assertEquals(config, base.conColor("rojo", cian, oscuro = true).conColor("rojo", verde, oscuro = false))
    }

    @Test
    fun `cambiar un color oscuro no toca los demas`() {
        val config = base.conColor("rojo", cian, oscuro = true)
        assertEquals(base.enOscuro("azul"), config.enOscuro("azul"))
    }

    @Test
    fun `un color sin paleta oscura en el json tambien admite uno propio`() {
        assertEquals(base.enClaro("azul"), base.enOscuro("azul"))
        val config = base.conColor("azul", cian, oscuro = true)
        assertEquals(Color(0xFF006BB4), config.enClaro("azul"))
        assertEquals(cian, config.enOscuro("azul"))
    }

    @Test
    fun `a media transicion el color queda entre los dos elegidos`() {
        val config = base.conColor("rojo", Color.Black, oscuro = false).conColor("rojo", Color.White, oscuro = true)
        assertEquals(0.5f, config.color("rojo", EstadoMovil(dark = 0.5f)).green, 0.01f)
    }

    // --- Selector ---

    @Test
    fun `cada pestana ensena lo que se dibuja en su modo`() {
        val config = base.conColor("rojo", verde, oscuro = false)
        assertEquals(mapOf("rojo" to config.enClaro(), "azul" to config.enClaro("azul")), config.colores(oscuro = false))
        assertEquals(mapOf("rojo" to config.enOscuro(), "azul" to config.enOscuro("azul")), config.colores(oscuro = true))
    }

    @Test
    fun `restaurar solo afecta a su pestana`() {
        val config = base.conColor("rojo", verde, oscuro = false).conColor("rojo", cian, oscuro = true)
        val sinClara = config.conColoresOriginales(oscuro = false)
        assertEquals(rojo, sinClara.enClaro())
        assertEquals(cian, sinClara.enOscuro())
        val sinOscura = config.conColoresOriginales(oscuro = true)
        assertEquals(verde, sinOscura.enClaro())
        assertEquals(base.conColor("rojo", verde, oscuro = false).enOscuro(), sinOscura.enOscuro())
        assertEquals(base, sinClara.conColoresOriginales(oscuro = true))
    }

    @Test
    fun `solo se puede restaurar lo que se ha cambiado`() {
        assertFalse(base.coloresCambiados(oscuro = false))
        assertFalse(base.coloresCambiados(oscuro = true))
        val config = base.conColor("rojo", cian, oscuro = true)
        assertFalse(config.coloresCambiados(oscuro = false))
        assertTrue(config.coloresCambiados(oscuro = true))
    }

    @Test
    fun `la vista previa manda sobre el movil y sobre el interruptor`() {
        val enOscuro = EstadoMovil(dark = 1f, charging = 1f)
        assertEquals(enOscuro, enOscuro.con(base.valoresFijos()))
        assertEquals(0f, enOscuro.con(base.copy(vistaOscura = false).valoresFijos()).dark)
        assertEquals(1f, enOscuro.con(base.copy(vistaOscura = false).valoresFijos()).charging)
        val apagada = base.copy(apagadas = setOf(Reaccion.DARK), vistaOscura = true)
        assertEquals(1f, EstadoMovil.REPOSO.con(apagada.valoresFijos()).dark)
    }

    // --- Lo guardado ---

    private val prefs = PrefsEnMemoria()
    private val store = WallpaperSettingsStore(prefs)

    @Test
    fun `las cuatro combinaciones se guardan y se recuperan`() {
        val clara = base.conColor("rojo", verde, oscuro = false)
        val oscura = base.conColor("rojo", cian, oscuro = true)
        // Una tras otra sobre lo mismo: lo que se restaura tiene que borrarse
        listOf(clara.conColor("rojo", cian, oscuro = true), clara, oscura, base).forEach {
            store.saveColors(it)
            assertEquals(it, store.withSavedColors(base))
        }
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun `los colores guardados antes de haber dos paletas siguen valiendo`() {
        // Así los escribía la versión anterior: todos, aunque no se hubieran cambiado
        prefs.edit().putLong("x_rojo", verde.value.toLong())
            .putLong("x_azul", Color(0xFF006BB4).value.toLong()).apply()
        val config = store.withSavedColors(base)
        assertEquals(verde, config.enClaro())
        assertEquals(base.conColor("rojo", verde, oscuro = false), config)
        assertFalse(config.colorParams.getValue("azul").personalizado)
        assertFalse(config.coloresCambiados(oscuro = true))
    }
}

private class PrefsEnMemoria : SharedPreferences {
    private val datos = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = datos
    override fun contains(key: String) = key in datos
    override fun getLong(key: String, defValue: Long) = datos[key] as Long? ?: defValue
    override fun getInt(key: String, defValue: Int) = datos[key] as Int? ?: defValue
    override fun getFloat(key: String, defValue: Float) = datos[key] as Float? ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = datos[key] as Boolean? ?: defValue
    override fun getString(key: String, defValue: String?) = datos[key] as String? ?: defValue
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = defValues
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit() = object : SharedPreferences.Editor {
        private fun poner(key: String, valor: Any?) = apply { datos[key] = valor }
        override fun putLong(key: String, value: Long) = poner(key, value)
        override fun putInt(key: String, value: Int) = poner(key, value)
        override fun putFloat(key: String, value: Float) = poner(key, value)
        override fun putBoolean(key: String, value: Boolean) = poner(key, value)
        override fun putString(key: String, value: String?) = poner(key, value)
        override fun putStringSet(key: String, values: MutableSet<String>?) = poner(key, values)
        override fun remove(key: String) = apply { datos.remove(key) }
        override fun clear() = apply { datos.clear() }
        override fun commit() = true
        override fun apply() = Unit
    }
}
