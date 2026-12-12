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
    fun disposicionesPaginaValidasYSinIdsDuplicados() {
        val todas = DisposicionPagina.entries
        assertTrue("Se esperaban >= 45 disposiciones, hay ${todas.size}", todas.size >= 45)
        val ids = todas.map { it.id }
        assertEquals("Hay IDs de disposición duplicados", ids.size, ids.toSet().size)

        CategoriaDisposicion.entries.filter { it != CategoriaDisposicion.TODAS }.forEach { cat ->
            assertTrue("Categoría $cat vacía", todas.any { it.categoria == cat })
        }

        val legados = listOf(
            "portada_editorial", "una_foto_cronica", "dos_verticales", "dos_horizontales",
            "doble_polaroid", "carrete_35mm", "collage_3", "collage_4",
            "mosaico_6", "postal_viaje", "titular_cita", "lienzo_libre",
        )
        legados.forEach { legacyId ->
            assertEquals(legacyId, DisposicionPagina.de(legacyId).id)
        }

        todas.forEach { disp ->
            disp.huecos.forEach { h ->
                assertTrue("${disp.id} x fuera de rango: ${h.x}", h.x in -0.05f..1.05f)
                assertTrue("${disp.id} y fuera de rango: ${h.y}", h.y in -0.05f..1.05f)
                assertTrue("${disp.id} ancho inválido: ${h.ancho}", h.ancho > 0f && h.x + h.ancho <= 1.05f)
                assertTrue("${disp.id} alto inválido: ${h.alto}", h.alto > 0f && h.y + h.alto <= 1.05f)
            }
        }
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

    @Test
    fun modelosExtendidosMapaFormasYFiltrosIdaYVuelta() {
        val album = Album(
            id = "alb_ruta",
            titulo = "Ruta Sur",
            filtroAlbum = FiltroFoto.KODAK_CALIDO,
        )
        val albumRest = Album.desdeCamposCuenta(album.id, album.aCamposCuenta())
        assertEquals(FiltroFoto.KODAK_CALIDO, albumRest.filtroAlbum)

        val parada1 = ParadaRuta(nombre = "Granada", lat = 37.1773f, lon = -3.5986f, tieneCoords = true, fecha = "12 Ago")
        val parada2 = ParadaRuta(nombre = "Cádiz", lat = 36.5297f, lon = -6.2929f, tieneCoords = true, fecha = "14 Ago")
        val pag = PaginaAlbum(
            id = "pag_mapa",
            albumId = album.id,
            disposicion = DisposicionPagina.MAPA_ITINERARIO,
            paradasRuta = listOf(parada1, parada2),
            fotos = listOf(
                CapaFoto(
                    id = "f_ext",
                    driveId = "gd_ext",
                    hueco = 0,
                    forma = FormaFoto.SELLO,
                    filtro = FiltroFoto.CIANOTIPIA,
                    selloFechaTexto = "'26 08 14",
                    fechaExifMs = 1_786_708_800_000L,
                    tieneGps = true,
                    lat = 37.1773f,
                    lon = -3.5986f,
                )
            ),
        )
        val pagRest = PaginaAlbum.desdeCamposCuenta(pag.id, pag.aCamposCuenta())
        assertEquals(DisposicionPagina.MAPA_ITINERARIO, pagRest.disposicion)
        assertEquals(2, pagRest.paradasRuta.size)
        assertEquals("Granada", pagRest.paradasRuta[0].nombre)
        assertTrue(pagRest.paradasRuta[1].tieneCoords)
        val fRest = pagRest.fotos.single()
        assertEquals(FormaFoto.SELLO, fRest.forma)
        assertEquals(FiltroFoto.CIANOTIPIA, fRest.filtro)
        assertEquals("'26 08 14", fRest.selloFechaTexto)
        assertEquals(1_786_708_800_000L, fRest.fechaExifMs)
        assertTrue(fRest.tieneGps)
        assertEquals(37.1773f, fRest.lat, 0.0001f)
    }

    @Test
    fun filtrosMatricesYFiltroEfectivoValidados() {
        assertNull(matrizColorFiltro(FiltroFoto.ORIGINAL))
        FiltroFoto.entries.filter { it != FiltroFoto.ORIGINAL }.forEach { filtro ->
            val m = matrizColorFiltro(filtro)
            assertNotNull("Matriz nula para $filtro", m)
            assertEquals(20, m!!.size)
        }
        val fDefault = CapaFoto(id = "f1", filtro = FiltroFoto.ORIGINAL)
        val fOverride = CapaFoto(id = "f2", filtro = FiltroFoto.BLANCO_Y_NEGRO)
        assertEquals(FiltroFoto.PORTRA, filtroEfectivo(fDefault, FiltroFoto.PORTRA))
        assertEquals(FiltroFoto.BLANCO_Y_NEGRO, filtroEfectivo(fOverride, FiltroFoto.PORTRA))
    }

    @Test
    fun selloRetroExifFormateaFechaYYMMDD() {
        val cal = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 14, 15, 30, 0)
        }
        assertEquals("'26 08 14", formatearSelloRetro(cal.timeInMillis))
        assertEquals("", formatearSelloRetro(0L))
    }

    @Test
    fun mapaRutaCalculaDistanciaAgrupaYProyectaEnRango() {
        // Madrid (~40.4168, -3.7038) <-> Barcelona (~41.3874, 2.1686) ≈ 504 km
        val kmMadBcn = distanciaKm(40.4168, -3.7038, 41.3874, 2.1686)
        assertTrue("Se esperaba distancia ~500 km, fue $kmMadBcn", kmMadBcn in 490.0..520.0)

        val fotos = listOf(
            CapaFoto(id = "a1", fechaExifMs = 1000L, tieneGps = true, lat = 40.4168f, lon = -3.7038f),
            CapaFoto(id = "a2", fechaExifMs = 2000L, tieneGps = true, lat = 40.4170f, lon = -3.7040f), // < 2km: mismo cluster
            CapaFoto(id = "b1", fechaExifMs = 3000L, tieneGps = true, lat = 41.3874f, lon = 2.1686f),
        )
        val paradas = agruparParadasGps(fotos)
        assertEquals(2, paradas.size)
        assertTrue(distanciaTotalKm(paradas) in 490..520)

        val proj = proyectarParadas(paradas)
        assertEquals(2, proj.size)
        proj.forEach { (nx, ny) ->
            assertTrue(nx.isFinite() && nx in 0f..1f)
            assertTrue(ny.isFinite() && ny in 0f..1f)
        }
    }

    @Test
    fun borradorMagicoGeneraPortadaPaginasCronologicasYMapaGps() {
        val t1 = 1_750_000_000_000L
        val t2 = t1 + 86_400_000L
        val candidatas = listOf(
            FotoCandidataBorrador(CapaFoto(id = "c3", nombreArchivo = "03.jpg", fechaExifMs = t2, tieneGps = true, lat = 41.38f, lon = 2.17f), fechaMs = t2, ancho = 4000, alto = 3000),
            FotoCandidataBorrador(CapaFoto(id = "c1", nombreArchivo = "01.jpg", fechaExifMs = t1, tieneGps = true, lat = 40.41f, lon = -3.70f), fechaMs = t1, ancho = 3000, alto = 4000),
            FotoCandidataBorrador(CapaFoto(id = "c2", nombreArchivo = "02.jpg", fechaExifMs = t1 + 3600_000L, tieneGps = true, lat = 40.42f, lon = -3.71f), fechaMs = t1 + 3600_000L, ancho = 3000, alto = 4000),
            FotoCandidataBorrador(CapaFoto(id = "c4", nombreArchivo = "04.jpg", fechaExifMs = t2 + 7200_000L, tieneGps = true, lat = 41.90f, lon = 12.49f), fechaMs = t2 + 7200_000L, ancho = 4000, alto = 3000),
        )
        val paginas = construirPaginasBorrador("alb_mag", "Gran Viaje", "Europa", candidatas)
        assertTrue(paginas.size >= 3)
        assertEquals(DisposicionPagina.PORTADA_EDITORIAL, paginas.first().disposicion)
        assertEquals("c1", paginas.first().fotos.first().id)
        val mapa = paginas.firstOrNull { it.disposicion == DisposicionPagina.MAPA_ITINERARIO }
        assertNotNull("Se esperaba página de mapa automática", mapa)
        assertTrue(mapa!!.paradasRuta.size >= 3)
    }

    @Test
    fun albumBandejaYWidgetFotosDeduplicanCorrectamente() {
        val f1 = CapaFoto(id = "f1", driveId = "gd_10", nombreArchivo = "a.jpg")
        val f2 = CapaFoto(id = "f2", driveId = "gd_20", nombreArchivo = "b.jpg")
        val album = Album(
            id = "alb_bandeja",
            titulo = "Lisboa",
            fotosBandeja = listOf(f1, f2),
        )
        val rest = Album.desdeCamposCuenta(album.id, album.aCamposCuenta())
        assertEquals(2, rest.fotosBandeja.size)
        assertEquals("gd_10", rest.fotosBandeja[0].driveId)
        assertEquals("gd_20", rest.fotosBandeja[1].driveId)

        val pag = PaginaAlbum(
            id = "p1",
            albumId = album.id,
            fotos = listOf(f1.copy(id = "f1_en_pag")),
        )
        val combinadas = Widgets.fotosDeAlbum(rest, listOf(pag))
        assertEquals(2, combinadas.size)
        assertEquals(listOf("gd_10", "gd_20"), combinadas.map { it.driveId })
    }

    @Test
    fun albumArchivadoSerializaYDeserializaCorrectamente() {
        val original = Album(id = "alb_arch", titulo = "Archivo Antiguo", archivado = true)
        val restaurado = Album.desdeCamposCuenta(original.id, original.aCamposCuenta())
        assertTrue(restaurado.archivado)
        val activo = Album.desdeCamposCuenta("alb_act", Album(id = "alb_act", titulo = "Activo").aCamposCuenta())
        assertFalse(activo.archivado)
    }

    @Test
    fun reordenarListaPaginasMueveYActualizaOrden() {
        val p0 = PaginaAlbum(id = "p0", albumId = "a1", orden = 0)
        val p1 = PaginaAlbum(id = "p1", albumId = "a1", orden = 1)
        val p2 = PaginaAlbum(id = "p2", albumId = "a1", orden = 2)
        val movida = RepositorioAltair.reordenarListaPaginas(listOf(p0, p1, p2), 0, 2)
        assertEquals(listOf("p1", "p2", "p0"), movida.map { it.id })
        assertEquals(listOf(0, 1, 2), movida.map { it.orden })
    }

    @Test
    fun busquedaProfundaEncuentraEnTitulosNotasEtiquetasYRutasSinTildes() {
        val albKioto = Album(id = "a_kioto", titulo = "Templos de Otoño", lugar = "Kioto", fechaTexto = "Nov 2025")
        val albSoria = Album(id = "a_soria", titulo = "Escapada Rural", lugar = "Soria")
        val albArchivado = Album(id = "a_old", titulo = "Borrador Kioto", archivado = true)

        val pagKioto = PaginaAlbum(
            id = "pk1",
            albumId = "a_kioto",
            orden = 0,
            pie = "Amanecer frente al pabellón dorado",
        )
        val pagSoria = PaginaAlbum(
            id = "ps1",
            albumId = "a_soria",
            orden = 1,
            textos = listOf(CapaTexto(texto = "Merienda en el cañón")),
            decoraciones = listOf(CapaDecoracion(assetId = "etiqueta_kraft", texto = "BOLETUS")),
            paradasRuta = listOf(ParadaRuta(nombre = "Calatañazor", fecha = "Día 2")),
            fotos = listOf(CapaFoto(id = "fs1", nombreArchivo = "IMG_HAYEDO.jpg", selloFechaTexto = "'25 10 12")),
        )

        val pags = mapOf("a_kioto" to listOf(pagKioto), "a_soria" to listOf(pagSoria))
        val lista = listOf(albKioto, albSoria, albArchivado)

        // Ignora archivados y tildes
        val rOtono = RepositorioAltair.buscarEnLista("otono", lista, pags)
        assertEquals(listOf("a_kioto"), rOtono.map { it.album.id })

        // Encuentra en nota libre de página 2
        val rCanon = RepositorioAltair.buscarEnLista("canon", lista, pags)
        assertEquals("a_soria", rCanon.single().album.id)
        assertEquals("ps1", rCanon.single().paginaId)
        assertTrue(rCanon.single().detalleCoincidencia.contains("nota"))

        // Encuentra en pegatina con texto
        val rBoletus = RepositorioAltair.buscarEnLista("boletus", lista, pags)
        assertEquals("a_soria", rBoletus.single().album.id)
        assertTrue(rBoletus.single().detalleCoincidencia.contains("etiqueta"))

        // Encuentra en parada de ruta GPS
        val rRuta = RepositorioAltair.buscarEnLista("calatanazor", lista, pags)
        assertEquals("a_soria", rRuta.single().album.id)
        assertTrue(rRuta.single().detalleCoincidencia.contains("ruta"))

        // Encuentra en nombre de foto o sello fecha
        val rFoto = RepositorioAltair.buscarEnLista("hayedo", lista, pags)
        assertEquals("a_soria", rFoto.single().album.id)
        assertTrue(rFoto.single().detalleCoincidencia.contains("foto"))
    }

    @Test
    fun recuerdosParaHoyDetectaAniversariosExactos() {
        val zona = java.time.ZoneId.of("Europe/Madrid")
        val hoy = java.time.LocalDate.of(2026, 12, 11)
        val haceDosAnosMs = java.time.LocalDate.of(2024, 12, 11).atTime(10, 0).atZone(zona).toInstant().toEpochMilli()
        val hoyMs = hoy.atTime(9, 0).atZone(zona).toInstant().toEpochMilli()
        val otroMesMs = java.time.LocalDate.of(2024, 7, 15).atTime(12, 0).atZone(zona).toInstant().toEpochMilli()

        val albViejo = Album(id = "a_2024", titulo = "Puente en Lisboa", creadoEn = otroMesMs)
        val albHoy = Album(id = "a_2026", titulo = "Hoy mismo", creadoEn = hoyMs)
        val albOtro = Album(id = "a_julio", titulo = "Verano", creadoEn = otroMesMs)

        val pagConAniversario = PaginaAlbum(
            id = "p_aniv",
            albumId = "a_2024",
            fotos = listOf(CapaFoto(id = "f_aniv", driveId = "gd_aniv", fechaExifMs = haceDosAnosMs)),
        )

        val recuerdos = RepositorioAltair.recuerdosEnLista(
            albumesLista = listOf(albViejo, albHoy, albOtro),
            paginasPorAlbum = mapOf("a_2024" to listOf(pagConAniversario)),
            hoy = hoy,
            zona = zona,
        )
        assertEquals(1, recuerdos.size)
        val r = recuerdos.single()
        assertEquals("a_2024", r.album.id)
        assertEquals("p_aniv", r.paginaId)
        assertEquals(2024, r.anio)
        assertEquals(2, r.aniosAtras)
        assertTrue(r.esExactoHoy)
        assertTrue(r.etiqueta.contains("HACE 2 AÑOS"))
    }

    @Test
    fun famHashYPortadaFamSobrevivenMapaYCamposCuenta() {
        val foto = CapaFoto(
            id = "f_fam",
            driveId = "gd_99",
            rutaLocal = "/tmp/f.jpg",
            famHash = "hash_abc_123",
            nombreArchivo = "paseo.jpg",
        )
        val fotoDesdeMapa = CapaFoto.desdeMapa(foto.aMapa())
        assertEquals("hash_abc_123", fotoDesdeMapa.famHash)

        val alb = Album(
            id = "alb_fam",
            titulo = "Paseo de domingo",
            portadaDriveId = "gd_99",
            portadaLocal = "/tmp/f.jpg",
            portadaFam = "hash_abc_123",
            fotosBandeja = listOf(foto),
        )
        val albDesdeCuenta = Album.desdeCamposCuenta("alb_fam", alb.aCamposCuenta())
        assertEquals("hash_abc_123", albDesdeCuenta.portadaFam)
        assertEquals("hash_abc_123", albDesdeCuenta.fotosBandeja.single().famHash)

        val pag = PaginaAlbum(id = "pag_fam", albumId = "alb_fam", fotos = listOf(foto))
        val pagDesdeCuenta = PaginaAlbum.desdeCamposCuenta("pag_fam", pag.aCamposCuenta())
        assertEquals("hash_abc_123", pagDesdeCuenta.fotos.single().famHash)
    }

    @Test
    fun ordenarAlbumesSoportaLosCuatroCriterios() {
        val a1 = Album(id = "a1", titulo = "Ávila", creadoEn = 300L, actualizadoEn = 100L)
        val a2 = Album(id = "a2", titulo = "Bilbao", creadoEn = 100L, actualizadoEn = 300L)
        val a3 = Album(id = "a3", titulo = "Cádiz", creadoEn = 200L, actualizadoEn = 200L)
        val lista = listOf(a1, a2, a3)
        val pags = mapOf(
            "a1" to listOf(PaginaAlbum("p1", "a1", fotos = listOf(CapaFoto("f1"), CapaFoto("f2"), CapaFoto("f3")))),
            "a2" to listOf(PaginaAlbum("p2", "a2", fotos = listOf(CapaFoto("f4")))),
            "a3" to listOf(PaginaAlbum("p3", "a3", fotos = listOf(CapaFoto("f5"), CapaFoto("f6")))),
        )

        assertEquals(listOf("a2", "a3", "a1"), RepositorioAltair.ordenarAlbumes(lista, OrdenAlbum.RECIENTES, pags).map { it.id })
        assertEquals(listOf("a1", "a3", "a2"), RepositorioAltair.ordenarAlbumes(lista, OrdenAlbum.FECHA, pags).map { it.id })
        assertEquals(listOf("a1", "a2", "a3"), RepositorioAltair.ordenarAlbumes(listOf(a3, a2, a1), OrdenAlbum.AZ, pags).map { it.id })
        assertEquals(listOf("a1", "a3", "a2"), RepositorioAltair.ordenarAlbumes(lista, OrdenAlbum.FOTOS, pags).map { it.id })
    }

    @Test
    fun cronicaMarkdownYSugerirPieExifFuncionan() {
        val zona = java.time.ZoneId.of("Europe/Madrid")
        val ms1 = java.time.LocalDate.of(2026, 8, 12).atTime(10, 0).atZone(zona).toInstant().toEpochMilli()
        val ms2 = java.time.LocalDate.of(2026, 8, 14).atTime(18, 0).atZone(zona).toInstant().toEpochMilli()

        val parada = ParadaRuta(nombre = "O Cebreiro", lat = 42.7077f, lon = -7.0436f, tieneCoords = true)
        val parada2 = ParadaRuta(nombre = "Sarria", lat = 42.7808f, lon = -7.4142f, tieneCoords = true)
        val pagina = PaginaAlbum(
            id = "p_camino",
            albumId = "alb_cam",
            titulo = "Subida con niebla",
            pie = "Café caliente en el puerto",
            fotos = listOf(
                CapaFoto(id = "f1", fechaExifMs = ms1, tieneGps = true, lat = 42.7080f, lon = -7.0440f),
                CapaFoto(id = "f2", fechaExifMs = ms2),
            ),
            textos = listOf(CapaTexto(id = "t1", texto = "Cruces de piedra al amanecer")),
            paradasRuta = listOf(parada, parada2),
        )
        val album = Album(id = "alb_cam", titulo = "Camino de Santiago", subtitulo = "Etapa gallega", lugar = "Lugo", fechaTexto = "Ago 2026")

        val pie = RepositorioAltair.sugerirPieExifPagina(pagina, zona = zona)
        assertTrue(pie.contains("O Cebreiro"))
        assertTrue(pie.contains("12–14"))
        assertTrue(pie.contains("2026"))

        val md = RepositorioAltair.cronicaMarkdownDesde(album, listOf(pagina))
        assertTrue(md.contains("# Camino de Santiago"))
        assertTrue(md.contains("*Etapa gallega*"))
        assertTrue(md.contains("Ruta: O Cebreiro → Sarria"))
        assertTrue(md.contains("## 1. Subida con niebla"))
        assertTrue(md.contains("- Cruces de piedra al amanecer"))
    }
}
