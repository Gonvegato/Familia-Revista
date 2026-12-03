package com.gonzalo.cian

import androidx.compose.ui.graphics.Color
import com.gonzalo.familia.nucleo.GoogleDrive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AltairTest {

    @Test
    fun albumIdaYVueltaEnCamposCuenta() {
        val original = Album(
            id = "alb_kioto",
            titulo = "Verano en Kioto",
            subtitulo = "Templos y té verde",
            lugar = "Kioto, Japón",
            fechaTexto = "Ago 2026",
            tipo = TipoAlbum.VIAJE,
            formato = FormatoAlbum.HORIZONTAL,
            portadaDriveId = "gd_cover_1",
            carpetaDriveId = "gd_dir_kioto",
            carpetaDriveRuta = "Familia/Altair/Verano en Kioto",
            encuadrePortada = EncuadreFoto(zoom = 1.75f, cx = 0.35f, cy = 0.62f),
            creadoEn = 1000L,
            actualizadoEn = 2000L,
        )
        val restaurado = Album.desdeCamposCuenta(original.id, original.aCamposCuenta())
        assertEquals(original, restaurado)
    }

    @Test
    fun paginaConCapasIdaYVuelta() {
        val enc = EncuadreFoto(zoom = 2.2f, cx = 0.42f, cy = 0.28f)
        val pag = PaginaAlbum(
            id = "pag_01",
            albumId = "alb_kioto",
            orden = 2,
            titulo = "FUSHIMI INARI",
            pie = "Amanecer entre toriis",
            disposicion = DisposicionPagina.CARRETE_35MM,
            fondo = FondoPapel.CUADRICULA,
            marcoPorDefecto = MarcoFoto.POLAROID,
            fotos = listOf(
                CapaFoto(id = "f1", driveId = "gd_1", nombreArchivo = "IMG_01.jpg", miniaturaUrl = "https://lh3/t1=s220", hueco = 0, encuadre = enc),
                CapaFoto(id = "f2", driveId = "gd_2", nombreArchivo = "IMG_02.jpg", hueco = 1, rotacion = -4f),
            ),
            decoraciones = listOf(
                CapaDecoracion(id = "d1", assetId = "sello_pasaporte", x = 0.75f, y = 0.25f, escala = 1.2f, escalaX = 1.5f, escalaY = 0.8f, rotacion = 12f, texto = "KIOTO"),
                CapaDecoracion(id = "d2", assetId = "washi_petroleo", x = 0.3f, y = 0.1f, escalaX = 2.4f, escalaY = 0.9f, rotacion = -8f),
            ),
            textos = listOf(
                CapaTexto(id = "t1", texto = "06:15 AM", x = 0.5f, y = 0.88f, tamanoSp = 22f, estilo = EstiloTexto.MONO),
            ),
            actualizadaEn = 9999L,
        )
        val restaurada = PaginaAlbum.desdeCamposCuenta(pag.id, pag.aCamposCuenta())
        assertEquals(pag.id, restaurada.id)
        assertEquals(pag.albumId, restaurada.albumId)
        assertEquals(pag.disposicion, restaurada.disposicion)
        assertEquals(pag.fondo, restaurada.fondo)
        assertEquals(pag.marcoPorDefecto, restaurada.marcoPorDefecto)
        assertEquals(2, restaurada.fotos.size)
        assertEquals("https://lh3/t1=s220", restaurada.fotos[0].miniaturaUrl)
        assertEquals(2.2f, restaurada.fotos[0].encuadre.zoom, 0.001f)
        assertEquals(0.42f, restaurada.fotos[0].encuadre.cx, 0.001f)
        assertEquals(0.28f, restaurada.fotos[0].encuadre.cy, 0.001f)
        assertEquals("gd_2", restaurada.fotos[1].driveId)
        assertEquals(2, restaurada.decoraciones.size)
        assertEquals("KIOTO", restaurada.decoraciones[0].texto)
        assertEquals(2.4f, restaurada.decoraciones[1].escalaX, 0.001f)
        assertEquals(0.9f, restaurada.decoraciones[1].escalaY, 0.001f)
        assertEquals(1, restaurada.textos.size)
        assertEquals(EstiloTexto.MONO, restaurada.textos[0].estilo)
    }

    @Test
    fun encuadreLimitaBordesYCalculaPlacement() {
        val neutro = EncuadreFoto()
        assertTrue(neutro.neutro)

        // Foto apaisada 2000x1000 en hueco cuadrado 400x400, zoom 1x -> cubre todo sin bordes vacíos
        val ajustadoMin = EncuadreFoto(zoom = 0.5f, cx = -0.3f, cy = 2.0f).ajustado(400f, 400f, 2000f, 1000f)
        assertEquals(1.0f, ajustadoMin.zoom, 0.001f)
        assertFalse(ajustadoMin.neutro && ajustadoMin.cx != 0.5f)
        // Al colocar encuadre: izq <= 0, arr <= 0, der >= 400, aba >= 400
        val col = colocarEncuadre(400f, 400f, 2000f, 1000f, ajustadoMin)
        assertTrue(col[0] <= 0.01f)
        assertTrue(col[1] <= 0.01f)
        assertTrue(col[0] + col[2] >= 399.99f)
        assertTrue(col[1] + col[3] >= 399.99f)

        // Con zoom 2x se duplica la dimensión respecto al ajuste base (800 -> 1600 en apaisado 2:1)
        val col2x = colocarEncuadre(400f, 400f, 2000f, 1000f, EncuadreFoto(zoom = 2f, cx = 0.5f, cy = 0.5f))
        assertEquals(1600f, col2x[2], 0.1f)
        assertEquals(800f, col2x[3], 0.1f)
    }

    @Test
    fun cacheMiniaturasDriveGuardaYLeeIndiceEnArchivo() {
        val tmp = kotlin.io.path.createTempFile("altair_idx_", ".json").toFile()
        try {
            val entrada = listOf(
                GoogleDrive.Archivo(id = "dir_1", nombre = "Viaje Roma", carpeta = true),
                GoogleDrive.Archivo(id = "img_1", nombre = "coliseo.jpg", carpeta = false, tamano = 123456L, mime = "image/jpeg", miniatura = "https://lh3/thumb=s220"),
            )
            CacheMiniaturasDrive.guardaIndiceEnArchivo(tmp, entrada)
            val leido = CacheMiniaturasDrive.leeIndiceDeArchivo(tmp)
            assertNotNull(leido)
            assertEquals(2, leido!!.size)
            assertTrue(leido[0].carpeta)
            assertEquals("Viaje Roma", leido[0].nombre)
            assertEquals("img_1", leido[1].id)
            assertEquals(123456L, leido[1].tamano)
            assertEquals("https://lh3/thumb=s220", leido[1].miniatura)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun colorDeCodigoAceptaFormatosHex() {
        assertEquals(Color(0xFF2D7A62L), colorDeCodigo("#2D7A62"))
        assertEquals(Color(0xFF2D7A62L), colorDeCodigo("2d7a62"))
        assertEquals(Color(0xFFAA5500L), colorDeCodigo("#A50"))
        assertEquals(Color(0xFF16231DL), colorDeCodigo("8016231D"))
        assertNull(colorDeCodigo("#12"))
        assertNull(colorDeCodigo("ZZZZZZ"))
    }

    @Test
    fun formatosRespetanProporcionPdf() {
        assertTrue(FormatoAlbum.VERTICAL.pdfAltoPt > FormatoAlbum.VERTICAL.pdfAnchoPt)
        assertTrue(FormatoAlbum.HORIZONTAL.pdfAnchoPt > FormatoAlbum.HORIZONTAL.pdfAltoPt)
        assertEquals(FormatoAlbum.CUADRADO.pdfAnchoPt, FormatoAlbum.CUADRADO.pdfAltoPt)
    }

    @Test
    fun catalogoAssetsSinDuplicadosYCompleto() {
        val ids = CATALOGO_ASSETS.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(CATALOGO_ASSETS.size >= 60)
        CategoriaAsset.entries.filter { it != CategoriaAsset.MIS_STICKERS }.forEach { cat ->
            assertTrue("Categoría $cat vacía", CATALOGO_ASSETS.any { it.categoria == cat })
        }
    }

    @Test
    fun actualizadorReconoceVersionesAltair() {
        assertEquals(listOf(0, 2, 1), Actualizador.versionDe("Altair-0.2.1.apk"))
        assertEquals(listOf(1, 0, 0), Actualizador.versionDe("Cian-1.0.0.apk"))
        assertNull(Actualizador.versionDe("Pulsar-0.10.3.apk"))
        assertNull(Actualizador.versionDe("Altair-0.2.1.apk.sha256"))
    }
}
