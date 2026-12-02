package com.gonzalo.familia.nucleo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Un dispositivo con el reloj muy desviado se corrige con la hora de CUALQUIER respuesta del servidor, sin esperar a la primera subida
 * (con la hora de mañana en sus cambios, nadie más podía tocar ese campo durante un día).
 */
class RelojTest {
    private val dia = 86_400_000L

    @Test fun unRelojUnDiaAdelantadoSeCorrigeConLaPrimeraRespuesta() {
        val r = RelojSistema()
        val aqui = System.currentTimeMillis()            // el reloj de aquí (adelantado)
        val servidor = aqui - dia                        // la hora de verdad
        r.ajustaSiSeVa(servidor, antes = aqui, despues = aqui + 800)
        assertEquals(-dia, r.desfase)
        assertTrue(kotlin.math.abs(r.ahora() - (System.currentTimeMillis() - dia)) < 2_000)
        // Y atrasado, igual
        val r2 = RelojSistema(); r2.ajustaSiSeVa(aqui + dia, aqui, aqui + 300); assertEquals(dia, r2.desfase)
    }

    @Test fun unRelojQueVaBienNoSeToca() {
        val r = RelojSistema().apply { desfase = 1_234L }   // lo fino, ya ajustado con una subida
        val aqui = System.currentTimeMillis()
        // La cabecera va al segundo y la respuesta tarda: nada de eso es «irse»
        r.ajustaSiSeVa(aqui + 1_234L - 900, aqui, aqui + 2_000); assertEquals(1_234L, r.desfase)
        // Una bajada larga (40 s): la hora del servidor es la del principio, sigue dentro
        r.ajustaSiSeVa(aqui + 1_234L + 500, aqui, aqui + 40_000); assertEquals(1_234L, r.desfase)
        // Sin cabecera (0), nada
        r.ajustaSiSeVa(0L, aqui, aqui); assertEquals(1_234L, r.desfase)
    }

    @Test fun laRedDiceLaHoraDeCadaRespuesta() {
        val vistas = ArrayList<Long>()
        val falsa = object : Red {
            var fecha = 0L
            override fun pedir(metodo: String, url: String, cuerpo: String?, tipo: String, cabeceras: Map<String, String>) = Red.Respuesta(200, "{}", fecha)
            override fun escuchar(url: String, seguir: () -> Boolean, alEvento: (String, String) -> Unit) {}
        }
        val red = RedConHora(falsa) { servidor, antes, despues -> assertTrue(antes <= despues); vistas += servidor }
        red.pedir("GET", "http://x"); assertTrue("sin cabecera no se avisa", vistas.isEmpty())
        falsa.fecha = 1_700_000_000_000L
        assertEquals(200, red.pedir("GET", "http://x").codigo); assertEquals(listOf(1_700_000_000_000L), vistas)
    }
}
