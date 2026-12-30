package com.example.shaderwallpaper

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeticionPruebaTest {
    @Test
    fun `lo que no se pasa queda en reposo`() {
        val p = PeticionPrueba.leer(mapOf("shader" to "balatro"))
        assertEquals("balatro", p.shaderId)
        assertNull(p.tiempo)
        assertEquals(EstadoMovil.REPOSO, p.estado)
        assertTrue(p.errores.isEmpty())
    }

    @Test
    fun `lee el tiempo y los estados`() {
        val p = PeticionPrueba.leer(mapOf("shader" to "balatro", "t" to 12f, "u_dark" to 1f))
        assertEquals(12f, p.tiempo)
        assertEquals(1f, p.estado.dark)
        assertEquals(0f, p.estado.night)
    }

    @Test
    fun `admite enteros y numeros escritos como texto`() {
        val p = PeticionPrueba.leer(mapOf("shader" to "x", "t" to 3, "u_night" to "0.5"))
        assertEquals(3f, p.tiempo)
        assertEquals(0.5f, p.estado.night)
    }

    @Test
    fun `avisa de claves desconocidas, valores raros y falta de shader`() {
        assertEquals(1, PeticionPrueba.leer(mapOf("shader" to "x", "u_drak" to 1f)).errores.size)
        assertEquals(1, PeticionPrueba.leer(mapOf("shader" to "x", "t" to "doce")).errores.size)
        assertEquals(1, PeticionPrueba.leer(emptyMap()).errores.size)
    }

    @Test
    fun `lee las reacciones apagadas y avisa de las que no existen`() {
        val p = PeticionPrueba.leer(mapOf("shader" to "x", "apagadas" to "dark,torch", "ajustes" to true))
        assertEquals(setOf(Reaccion.DARK, Reaccion.TORCH), p.apagadas)
        assertTrue(p.ajustes)
        assertTrue(p.errores.isEmpty())
        assertEquals(1, PeticionPrueba.leer(mapOf("shader" to "x", "apagadas" to "luna")).errores.size)
    }

    @Test
    fun `lee la paleta y los colores, y avisa de los que no valen`() {
        val p = PeticionPrueba.leer(mapOf("shader" to "x", "paleta" to "aero", "colores" to "a_1:FF0000,b:00ff00"))
        assertEquals(Paleta.AERO, p.paleta)
        assertEquals(mapOf("a_1" to Color.Red, "b" to Color.Green), p.colores)
        assertTrue(p.errores.isEmpty())
        assertEquals(2, PeticionPrueba.leer(mapOf("shader" to "x", "paleta" to "luna", "colores" to "a:rojo")).errores.size)
    }

    @Test
    fun `la ficha y recrear no son estados`() {
        val p = PeticionPrueba.leer(mapOf("shader" to "x", "ficha" to "123", "recrear" to true, "animar" to true))
        assertTrue(p.errores.isEmpty())
        assertEquals("123", p.ficha)
        assertTrue(p.recrear)
        assertTrue(p.animar)
    }
}
