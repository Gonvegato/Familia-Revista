package com.gonzalo.marfil

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * El brillo del lector es de cada dispositivo: no se guarda con el libro (así no viaja con él a los demás ni cambia de un libro a otro) y,
 * al abrir, manda el de aquí aunque el libro traiga uno guardado por una versión anterior o por otro dispositivo.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AjustesLectorTest {
    @Test fun elBrilloNoSeGuardaConElLibro() {
        val todos = JSONObject("""{"font":"garamond","size":120,"brightness":0.08,"brilloMovil":true,"pdfTexto":true,"warm":0.3}""")
        val libro = AjustesLector.delLibro(todos)
        assertFalse(libro.has("brightness")); assertFalse(libro.has("brilloMovil"))
        // (lo del PDF sí es del libro; la letra, el tamaño y la luz cálida viajan como siempre)
        assertTrue(libro.optBoolean("pdfTexto")); assertEquals("garamond", libro.optString("font")); assertEquals(0.3, libro.optDouble("warm"), 1e-9)
        // (y no toca el original)
        assertTrue(todos.has("brightness"))
    }

    @Test fun alAbrirMandaElBrilloDeEsteDispositivo() {
        // Este dispositivo: al 60 %, solo en el lector. El libro llega de otro (o de una versión anterior) con el 8 % y «también en el móvil»
        val aqui = JSONObject("""{"font":"literata","size":100,"brightness":0.6,"brilloMovil":false,"pdfTexto":true}""")
        val libro = JSONObject("""{"font":"garamond","brightness":0.08,"brilloMovil":true}""")
        val s = AjustesLector.paraAbrir(aqui, libro)
        assertEquals("la letra, la del libro", "garamond", s.optString("font"))
        assertEquals("lo que el libro no dice, lo de aquí", 100, s.optInt("size"))
        assertEquals("el brillo, el de aquí", 0.6, s.optDouble("brightness"), 1e-9)
        assertFalse(s.optBoolean("brilloMovil", true))
        assertFalse("el formato del PDF de otro libro no es punto de partida", s.has("pdfTexto"))
        // Un dispositivo que nunca ha tocado el brillo: se queda sin él (= el del móvil), no con el del libro
        val nuevo = AjustesLector.paraAbrir(JSONObject("""{"size":100}"""), libro)
        assertFalse(nuevo.has("brightness")); assertFalse(nuevo.has("brilloMovil"))
        // Sin ajustes del libro, los de aquí
        assertEquals(0.6, AjustesLector.paraAbrir(aqui, null).optDouble("brightness"), 1e-9)
    }

    @Test fun moverSoloElBrilloNoCuentaComoCambioQueViaja() {
        val a = JSONObject("""{"font":"garamond","size":120,"brightness":0.3}""")
        val b = JSONObject("""{"size":120,"brightness":0.9,"brilloMovil":true,"font":"garamond"}""")
        assertTrue("solo cambia el brillo (y el orden)", AjustesLector.iguales(a, b, AjustesLector.PROPIOS))
        assertFalse(AjustesLector.iguales(a, b))
        assertFalse("cambia la letra", AjustesLector.iguales(a, JSONObject("""{"font":"literata","size":120}"""), AjustesLector.PROPIOS))
        assertFalse(AjustesLector.iguales(null, a, AjustesLector.PROPIOS)); assertTrue(AjustesLector.iguales(null, JSONObject()))
    }
}
