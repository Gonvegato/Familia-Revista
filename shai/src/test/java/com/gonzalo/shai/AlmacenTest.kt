package com.gonzalo.shai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Las carreras viven en un solo archivo de este móvil. Si un día no se puede leer (se cortó la luz al guardar, se quedó a medias), no se
 * arranca en blanco para pisarlo con el primer guardado: se aparta y se sigue con la copia de antes.
 */
class AlmacenTest {
    private fun carpeta() = java.nio.file.Files.createTempDirectory("shai").toFile()

    @Test fun guardaYVuelveALeer() {
        val f = File(carpeta(), "carreras.json")
        AlmacenArchivo(f).apply { pon("u1", mapOf("o" to "uno")); pon("u2", mapOf("o" to "dos")) }
        val otra = AlmacenArchivo(f)
        assertEquals("uno", otra.nodo("u1")?.get("o")); assertEquals("dos", otra.nodo("u2")?.get("o"))
        assertTrue("queda la copia de antes del último guardado", File(f.path + ".bak").isFile)
    }

    @Test fun unArchivoRotoNoSePisa() {
        val dir = carpeta(); val f = File(dir, "carreras.json")
        AlmacenArchivo(f).apply { pon("u1", mapOf("o" to "uno")); pon("u2", mapOf("o" to "dos")) }
        f.writeText("{\"u1\":{\"o\":\"un")   // cortado a medias
        val a = AlmacenArchivo(f)
        // Se sigue con la copia (lo de antes del último guardado: la primera carrera), y el roto se aparta sin tocarlo
        assertEquals("uno", a.nodo("u1")?.get("o")); assertNull(a.nodo("u2"))
        val rotos = dir.listFiles { x -> x.name.startsWith("carreras.json.roto-") }.orEmpty()
        assertEquals(1, rotos.size); assertTrue(rotos[0].readText().endsWith("\"un"))
        // Y lo siguiente que se guarda no se lleva por delante lo recuperado
        a.pon("u3", mapOf("o" to "tres"))
        AlmacenArchivo(f).let { assertEquals("uno", it.nodo("u1")?.get("o")); assertEquals("tres", it.nodo("u3")?.get("o")) }
    }

    @Test fun unArchivoVacioTrasUnApagonUsaLaCopia() {
        val f = File(carpeta(), "carreras.json")
        AlmacenArchivo(f).apply { pon("u1", mapOf("o" to "uno")); pon("u1", mapOf("o" to "uno bis")) }
        f.writeText("")
        assertEquals("uno", AlmacenArchivo(f).nodo("u1")?.get("o"))
        // Sin archivo ni copia (la primera vez): vacío, sin más
        assertTrue(AlmacenArchivo(File(carpeta(), "carreras.json")).nodos().isEmpty())
    }
}
