package com.gonzalo.cobalto

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** La mezcla a tres bandas con los casos de herramientas/casos/mezcla.json (los mismos que prueba el PC). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EscribirMezclaTest {
    private fun casos(): JSONObject {
        var dir = File("").absoluteFile
        while (!File(dir, "herramientas/casos/mezcla.json").exists()) dir = dir.parentFile ?: error("no encuentro herramientas/casos")
        return JSONObject(File(dir, "herramientas/casos/mezcla.json").readText())
    }

    @Test fun textos() {
        val a = casos().getJSONArray("texto")
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i)
            val m = EscribirMezcla.texto(c.getString("base"), c.getString("nuestro"), c.getString("suyo"), c.getString("prefiere") == "nuestro", c.optBoolean("ambos"))
            assertEquals(c.getString("nombre"), c.getString("esperado"), m.texto)
            assertEquals(c.getString("nombre") + " (choques)", c.getInt("choques"), m.choques)
        }
    }

    @Test fun documentos() {
        val a = casos().getJSONArray("docs")
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i)
            val m = EscribirMezcla.docs(c.optJSONObject("base"), c.getJSONObject("nuestro"), c.getJSONObject("suyo"), c.getString("prefiere") == "nuestro")
            assertEquals(c.getString("nombre"), EscribirMezcla.canon(c.getJSONObject("esperado")), EscribirMezcla.canon(m.o))
            assertEquals(c.getString("nombre") + " (choques)", c.getInt("choques"), m.choques)
            c.optJSONArray("chocan")?.let { ch -> assertEquals(c.getString("nombre") + " (dónde)", (0 until ch.length()).map { ch.getString(it) }.toSet(), m.chocan) }
        }
    }

    @Test fun textosLargos() {
        // Una escena de 3.000 párrafos con cambios en los dos extremos: se junta sin choques y deprisa
        val base = (1..3000).joinToString("\n") { "Párrafo $it." }
        val nuestro = base.replace("Párrafo 2.\n", "Párrafo 2 (móvil).\n")
        val suyo = base.replace("Párrafo 2999.", "Párrafo 2999 (PC).")
        val t0 = System.currentTimeMillis()
        val m = EscribirMezcla.texto(base, nuestro, suyo, true)
        assertEquals(0, m.choques)
        assertEquals(base.replace("Párrafo 2.\n", "Párrafo 2 (móvil).\n").replace("Párrafo 2999.", "Párrafo 2999 (PC)."), m.texto)
        assert(System.currentTimeMillis() - t0 < 3000) { "demasiado lento" }
    }

    @Test fun unParrafoReescritoNoSeJuntaPorPalabrasConUnRetoque() {
        // Uno lo reescribe entero, el otro lo retoca: antes salía «Cuando Ana entró, su hermano despacio ya no estaba muerto en la casa.», sin choque
        val base = "Ana abrió la puerta y vio a su hermano en el suelo."
        val aqui = "Cuando Ana entró, su hermano ya no estaba en la casa."
        val fuera = "Ana abrió la puerta despacio y vio a su hermano muerto en el suelo."
        val m = EscribirMezcla.texto(base, aqui, fuera, true)
        assertEquals("es un choque", 1, m.choques)
        assertEquals("se queda el preferido, entero", aqui, m.texto)
        assertEquals(fuera, EscribirMezcla.texto(base, aqui, fuera, false).texto)
        val m2 = EscribirMezcla.texto("El rey miró la torre.", "La noche cayó sobre la ciudad.", "El rey miró la torre negra.", true)
        assertEquals(1, m2.choques); assertEquals("La noche cayó sobre la ciudad.", m2.texto)
        // Dos retoques del mismo párrafo en sitios distintos se siguen juntando
        val m3 = EscribirMezcla.texto(base, "Ana abrió la puerta despacio y vio a su hermano en el suelo.", "Ana abrió la puerta y vio a su hermano muerto en el suelo.", true)
        assertEquals(0, m3.choques); assertEquals("Ana abrió la puerta despacio y vio a su hermano muerto en el suelo.", m3.texto)
    }

    @Test fun sinBaseUnaEscenaDeVariosParrafosChocaYNoSeDuplica() {
        // Lo que pasaba al salir de la cuenta y volver a entrar: sin base, los párrafos de uno quedaban seguidos de los del otro
        val viejo = (1..5).joinToString("\n\n") { "Párrafo $it de siempre." }
        val nuevo = (1..8).joinToString("\n\n") { if (it == 3) "Párrafo 3 retocado." else "Párrafo $it de siempre." }
        fun escena(t: String) = JSONObject().put("id", "e1").put("t", Escritos.T_ESCENA).put("titulo", "Uno").put("texto", t)
        val m = EscribirMezcla.docs(null, escena(viejo), escena(nuevo), prefiereNuestro = false)
        assertEquals(nuevo, m.o.getString("texto"))
        assertEquals(1, m.choques); assertEquals(setOf("texto"), m.chocan)
        // Iguales, o uno vacío: sin choque
        assertEquals(0, EscribirMezcla.docs(null, escena(nuevo), escena(nuevo), true).choques)
    }
}
