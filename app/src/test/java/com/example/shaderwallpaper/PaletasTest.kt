package com.example.shaderwallpaper

import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PaletasTest {
    private fun leer(variables: String, reacciones: String) = ShaderJsonParser.parseConfig(
        "x", JSONObject("""{"variables": {$variables}, "reactions": {$reacciones}}"""), "codigo"
    ) {}

    private val conNoche = leer(
        """"cielo": {"type": "color", "default": "#66B3FF"}""",
        """"night": {"colors": {"cielo": "#090F22"}}, "sun": {}"""
    )
    private val conTinte = leer(
        """"tinte": {"type": "tint", "hue": 220, "hue_dark": 260}""", """"dark": {}"""
    )
    private val deLaApp = File("src/main/assets/shaders").listFiles { f -> f.extension == "json" }.orEmpty()
        .map { ShaderJsonParser.parseConfig(it.nameWithoutExtension, JSONObject(it.readText()), "") {} }
        .filter { it.colorParams.isNotEmpty() }

    // --- Día y noche ---

    @Test
    fun `sin modo oscuro, la segunda paleta es la de noche`() {
        assertEquals(Reaccion.NIGHT, conNoche.reaccionPaletas)
        val config = conNoche.conColor("cielo", Color.Red, oscuro = true)
        assertEquals(Color(0xFF66B3FF), config.color("cielo", EstadoMovil(night = 0f)))
        assertEquals(Color.Red, config.color("cielo", EstadoMovil(night = 1f)))
        assertEquals(Color(0xFF66B3FF), config.color("cielo", EstadoMovil(dark = 1f)))
        assertEquals(Color(0xFF090F22), conNoche.colores(oscuro = true)["cielo"])
    }

    @Test
    fun `con modo oscuro y noche, manda el modo oscuro`() {
        assertEquals(Reaccion.DARK, leer("", """"dark": {}, "night": {}""").reaccionPaletas)
        assertNull(leer("", """"charging": {}""").reaccionPaletas)
    }

    @Test
    fun `la vista previa de la noche mueve tambien el sol`() {
        val noche = EstadoMovil.REPOSO.con(conNoche.copy(vistaOscura = true).valoresFijos())
        assertEquals(1f, noche.night)
        assertTrue(noche.sunAlt < -18f)
        val dia = noche.con(conNoche.copy(vistaOscura = false).valoresFijos())
        assertEquals(0f, dia.night)
        assertTrue(dia.sunAlt > 11f)
    }

    // --- Tono y saturación ---

    @Test
    fun `el tinte neutro no gira y deja la saturacion en 1`() {
        val c = conTinte.color("tinte", EstadoMovil(dark = 1f))
        assertEquals(0f, Tinte.giro(c))
        assertEquals(1f, Tinte.saturacion(c), 1e-6f)
        assertEquals(Tinte.NEUTRO, Tinte.color(360f, 1f))
    }

    @Test
    fun `entre dos tonos se va por el camino corto`() {
        val config = conTinte.conColor("tinte", Tinte.color(350f, 1f), false)
            .conColor("tinte", Tinte.color(20f, 1f), true)
        assertEquals(5f, Tinte.giro(config.color("tinte", EstadoMovil(dark = 0.5f))), 1.5f)
    }

    @Test
    fun `las paletas giran desde el tono de cada modo`() {
        val claro = conTinte.conPaleta(Paleta.DORFIC, false).colores(false).getValue("tinte")
        val oscuro = conTinte.conPaleta(Paleta.DORFIC, true).colores(true).getValue("tinte")
        val naranja = tono(Paleta.DORFIC.acentos[0])
        assertEquals(naranja, (220f + Tinte.giro(claro)).mod(360f), 1.5f)
        assertEquals(naranja, (260f + Tinte.giro(oscuro)).mod(360f), 1.5f)
    }

    // --- Paletas en los fondos de verdad ---

    @Test
    fun `cada paleta cambia su pestana, no la otra, y original la deshace`() {
        assertTrue(deLaApp.size > 20)
        for (config in deLaApp) for (paleta in Paleta.entries - Paleta.ORIGINAL) for (oscuro in listOf(false, true)) {
            if (oscuro && config.reaccionPaletas == null) continue
            val nuevo = config.conPaleta(paleta, oscuro)
            val caso = "${config.shaderId} $paleta $oscuro"
            assertTrue(caso, nuevo.coloresCambiados(oscuro))
            assertFalse(caso, nuevo.coloresCambiados(!oscuro))
            assertEquals(caso, paleta, nuevo.paletaPuesta(oscuro))
            assertEquals(caso, config, nuevo.conPaleta(Paleta.ORIGINAL, oscuro))
        }
        deLaApp.forEach { assertEquals(Paleta.ORIGINAL, it.paletaPuesta(false)) }
    }

    @Test
    fun `cambiar de paleta no arrastra la anterior ni lo elegido a mano`() {
        for (config in deLaApp) {
            val clave = config.colorParams.keys.first()
            val sucio = config.conColor(clave, Color.Green, false).conPaleta(Paleta.NOCHE, false)
            assertEquals(config.conPaleta(Paleta.AERO, false), sucio.conPaleta(Paleta.AERO, false))
        }
    }

    @Test
    fun `si todos son grises, el mas claro toma color`() {
        val c = leer(
            """"a": {"type": "color", "default": "#000000"}, "b": {"type": "color", "default": "#FFFFFF"}""", ""
        ).conPaleta(Paleta.DORFIC, false).colores(false)
        assertEquals(tono(Paleta.DORFIC.acentos[0]), tono(c.getValue("b")), 3f)
        assertTrue(brillo(c.getValue("a")) < 0.05f)
    }

    @Test
    fun `lo claro sigue claro y lo oscuro, oscuro`() {
        val c = leer(
            """"a": {"type": "color", "default": "#F3F3F1"}, "b": {"type": "color", "default": "#17181B"},
                "vivo": {"type": "color", "default": "#FF7A1A"}""", ""
        )
        for (p in listOf(Paleta.AERO, Paleta.DORFIC)) {
            val colores = c.conPaleta(p, false).colores(false)
            assertEquals(brillo(Color(0xFFF3F3F1)), brillo(colores.getValue("a")), 0.01f)
            assertEquals(brillo(Color(0xFF17181B)), brillo(colores.getValue("b")), 0.01f)
        }
    }

    // --- Las de tres colores (N01) ---

    private val conPapeles = leer(
        """"fondo": {"type": "color", "default": "#EEEEEE", "role": "second", "role_dark": "main"},
            "trazo": {"type": "color", "default": "#FF0000", "role": "accent"},
            "zona": {"type": "color", "default": "#FF0000", "role": "blend"}""",
        """"dark": {"colors": {"fondo": "#101010", "trazo": "#400000", "zona": "#100000"}}"""
    )

    @Test
    fun `estan las 24, cinco grupos de cuatro y las cuatro de siempre`() {
        assertEquals(24, Paleta.entries.size)
        GrupoPaletas.entries.forEach { assertEquals(it.name, 4, it.paletas.size) }
        assertEquals(
            listOf(Paleta.ORIGINAL, Paleta.AERO, Paleta.DORFIC, Paleta.NOCHE), GrupoPaletas.BASICAS.paletas
        )
        (Paleta.entries - GrupoPaletas.BASICAS.paletas.toSet()).forEach {
            assertEquals(it.name, 3, it.claros.size)
            assertEquals(it.name, 3, it.oscuros.size)
        }
    }

    @Test
    fun `cada color recibe el de su papel, y puede cambiar en oscuro`() {
        val claro = conPapeles.conPaleta(Paleta.AZUL, false).colores(false)
        assertEquals(Color(0xFF1B3F8F), claro["fondo"])
        assertEquals(Color(0xFF8FD3FF), claro["trazo"])
        assertEquals(mezcla(Color(0xFF2F6FDE), Color(0xFF8FD3FF), 0.35f), claro["zona"])
        val zonaClara = conPapeles.conPaleta(Paleta.HIELO, false).colores(false).getValue("zona")
        assertEquals("con tope, para que se lean los iconos", 0.6f, brillo(zonaClara), 0.01f)
        val oscuro = conPapeles.conPaleta(Paleta.AZUL, true).colores(true)
        assertEquals(Color(0xFF16336B), oscuro["fondo"])
        assertEquals(Color(0xFF4C8DFF), oscuro["trazo"])
    }

    @Test
    fun `sin papel van por orden, y un papel desconocido se avisa`() {
        val c = leer(
            """"a": {"type": "color", "default": "#111111"}, "b": {"type": "color", "default": "#222222"},
                "c": {"type": "color", "default": "#333333"}""", ""
        ).conPaleta(Paleta.FUEGO, false).colores(false)
        assertEquals(Paleta.FUEGO.claros, c.values.toList())
        val avisos = mutableListOf<String>()
        ShaderJsonParser.parseConfig(
            "x", JSONObject("""{"variables": {"a": {"type": "color", "default": "#111111", "role": "fondo"}}}"""), "",
            avisos::add
        )
        assertEquals(1, avisos.size)
    }

    @Test
    fun `lo que ya oscurece el shader no se oscurece dos veces`() {
        val c = leer(""""a": {"type": "color", "default": "#1C86DC", "role": "main"}""", """"dark": {}""")
        val oscuro = c.conPaleta(Paleta.AZUL, true).colores(true).getValue("a")
        assertEquals(0xDE / 255f, oscuro.blue, 0.01f)
        assertEquals(tono(Color(0xFF16336B)), tono(oscuro), 2f)
    }

    @Test
    fun `en las dos pestanas a la vez, y solo una si no hay mas`() {
        for (config in deLaApp) for (paleta in Paleta.entries) {
            val nuevo = config.conPaletaEnTodo(paleta)
            val caso = "${config.shaderId} $paleta"
            assertEquals(caso, paleta, nuevo.paletaPuesta(false))
            if (config.reaccionPaletas != null) assertEquals(caso, paleta, nuevo.paletaPuesta(true))
        }
        val unica = leer(""""a": {"type": "color", "default": "#1C86DC"}""", "")
        assertNull(unica.conPaletaEnTodo(Paleta.ROSA).colorParams.getValue("a").oscuro)
    }

    @Test
    fun `todos los fondos dicen el papel de cada color`() {
        for (config in deLaApp) config.colorParams.filter { it.value.tinte == null }.forEach { (clave, param) ->
            assertTrue("${config.shaderId} $clave", param.papel != null)
        }
    }
}
