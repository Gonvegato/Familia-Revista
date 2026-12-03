package com.gonzalo.cian

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
            creadoEn = 1000L,
            actualizadoEn = 2000L,
        )
        val restaurado = Album.desdeCamposCuenta(original.id, original.aCamposCuenta())
        assertEquals(original, restaurado)
    }

    @Test
    fun paginaConCapasIdaYVuelta() {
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
                CapaFoto(id = "f1", driveId = "gd_1", nombreArchivo = "IMG_01.jpg", miniaturaUrl = "https://lh3/t1=s220", hueco = 0),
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
        assertEquals("gd_2", restaurada.fotos[1].driveId)
        assertEquals(2, restaurada.decoraciones.size)
        assertEquals("KIOTO", restaurada.decoraciones[0].texto)
        assertEquals(2.4f, restaurada.decoraciones[1].escalaX, 0.001f)
        assertEquals(0.9f, restaurada.decoraciones[1].escalaY, 0.001f)
        assertEquals(1, restaurada.textos.size)
        assertEquals(EstiloTexto.MONO, restaurada.textos[0].estilo)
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
