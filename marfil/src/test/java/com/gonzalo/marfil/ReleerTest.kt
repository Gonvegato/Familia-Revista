package com.gonzalo.marfil

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Un libro leído que pasas a «Leyendo» a mano (para releerlo) se queda en «Leyendo»: antes, en cuanto el lector guardaba algo, volvía solo
 * a «Leído» (lo leído era «lo más lejos que llegaste», el final de la primera vez), con fecha de hoy y una lectura más.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReleerTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Test fun pasarUnLeidoALeyendoNoVuelveSoloALeido() {
        Skin.cargar(ctx); Cuenta.cargar(ctx); Biblioteca.cargar(ctx); Biblioteca.libros.clear(); Biblioteca.borrados.clear()
        Biblioteca.fijaParaPruebas(listOf(Libro("1", "El nombre de la rosa", "Umberto Eco", uri = "file:///x", archivo = "rosa.epub", estado = Estado.LEIDO, fraccion = 1f)))
        // Como quedó el lector la primera vez: al final
        EstadoLectura.ponerSinAvisar(ctx, "1", JSONObject().put("cfi", "fin").put("fraction", 0.999).put("label", "Epílogo").put("bestCfi", "fin").put("bestFrac", 0.999).put("read", 1_000L))
        assertEquals(Estado.LEIDO, Biblioteca.por("1")!!.estado)
        // En la ficha: «LEYENDO»
        EstadoLectura.sacaDeLeido(ctx, Biblioteca.por("1")!!, Estado.LEYENDO)
        assertEquals(Estado.LEYENDO, Biblioteca.por("1")!!.estado)
        assertEquals("empieza desde el principio", 0f, Biblioteca.por("1")!!.fraccion, 1e-6f)
        // Se abre y el lector guarda (lo que antes lo devolvía a Leído): sigue en «Leyendo», por donde va
        val o = EstadoLectura.estado(ctx, "1")
        assertEquals(0.0, o.optDouble("bestFrac"), 1e-9); assertTrue(o.optLong("bestSet") > 0)
        o.put("cfi", "cap2").put("fraction", 0.05).put("bestCfi", "cap2").put("bestFrac", 0.05)
        EstadoLectura.poner(ctx, "1", o); EstadoLectura.alCerrar(ctx, "1")
        assertEquals(Estado.LEYENDO, Biblioteca.por("1")!!.estado)
        assertEquals(0.05f, Biblioteca.por("1")!!.fraccion, 1e-4f)
        // Y al acabarlo otra vez, vuelve a «Leído»
        o.put("fraction", 0.995).put("bestFrac", 0.995)
        EstadoLectura.poner(ctx, "1", o); EstadoLectura.alCerrar(ctx, "1")
        assertEquals(Estado.LEIDO, Biblioteca.por("1")!!.estado)
    }

    @Test fun dosLibrosConElMismoTituloNoCompartenArchivoEnLaNube() {
        val poe = Libro("libro:cuentos completos:edgar allan poe", "Cuentos completos", "Edgar Allan Poe")
        val cortazar = Libro("libro:cuentos completos:julio cortazar", "Cuentos completos", "Julio Cortázar")
        val dune = Libro("libro:dune:frank herbert", "Dune", "Frank Herbert")
        val todos = listOf(poe, cortazar, dune)
        assertEquals("un título único, como siempre", "Dune", NubeLibros.nombreEnNube(dune, todos))
        assertEquals("Cuentos completos - Edgar Allan Poe", NubeLibros.nombreEnNube(poe, todos))
        assertEquals("Cuentos completos - Julio Cortázar", NubeLibros.nombreEnNube(cortazar, todos))
        // Mismo título y mismo autor (dos ediciones): con unas letras de su clave
        val otra = Libro("libro:cuentos completos:edgar allan poe:2", "Cuentos completos", "Edgar Allan Poe")
        val a = NubeLibros.nombreEnNube(poe, todos + otra); val b = NubeLibros.nombreEnNube(otra, todos + otra)
        assertTrue(a != b); assertTrue(a.startsWith("Cuentos completos - Edgar Allan Poe [")); assertTrue(b.startsWith("Cuentos completos - Edgar Allan Poe ["))
    }
}
