package com.gonzalo.marfil

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Una copia de seguridad lleva la ruta del archivo de cada libro en el dispositivo donde se hizo. Importada en otro, ese archivo no está:
 * el libro tiene que quedar «en otro dispositivo» (se ofrece bajarlo), no «con archivo aquí» y sin nada que abrir.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CopiaSinArchivoTest {
    @Test fun elLibroCuyoArchivoNoEstaQuedaSinRuta() {
        val aqui = File.createTempFile("libro", ".epub").apply { writeText("x") }
        val conArchivo = Biblioteca.aLibro(JSONObject().put("titulo", "Solaris").put("autor", "Lem").put("uri", android.net.Uri.fromFile(aqui).toString()))
        val sinArchivo = Biblioteca.aLibro(JSONObject().put("titulo", "Dune").put("autor", "Herbert").put("uri", "file:///data/user/0/otro.movil/files/libros/dune.epub"))
        assertEquals("el que sí está, tal cual", conArchivo.uri, Biblioteca.sinArchivoQueNoEsta(conArchivo).uri)
        val r = Biblioteca.sinArchivoQueNoEsta(sinArchivo)
        assertTrue(r.enOtroDispositivo); assertEquals("Dune", r.titulo)
        assertFalse(Biblioteca.sinArchivoQueNoEsta(conArchivo).enOtroDispositivo)
        aqui.delete()
    }
}
