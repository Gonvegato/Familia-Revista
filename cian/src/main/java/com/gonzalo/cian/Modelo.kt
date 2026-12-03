package com.gonzalo.cian

import com.gonzalo.familia.nucleo.Json
import com.gonzalo.familia.nucleo.comoBool
import com.gonzalo.familia.nucleo.comoLista
import com.gonzalo.familia.nucleo.comoLong
import com.gonzalo.familia.nucleo.comoMapa
import com.gonzalo.familia.nucleo.comoTexto
import java.util.UUID

/**
 * Modelo de datos de Altair (álbumes de viajes y días chulos).
 * Todo se serializa a mapas planos para sincronizarse campo a campo en la cuenta de La Familia
 * (`albumes` y `album_paginas`), y las imágenes viven en la carpeta elegida de Google Drive.
 */

enum class FormatoAlbum(
    val id: String,
    val nombre: String,
    val etiquetaCorta: String,
    val ratio: Float,
    val pdfAnchoPt: Int,
    val pdfAltoPt: Int,
) {
    VERTICAL("vertical", "Vertical (A4 · 3:4)", "3:4 VERT.", 3f / 4f, 595, 793),
    HORIZONTAL("horizontal", "Horizontal (4:3)", "4:3 HORIZ.", 4f / 3f, 793, 595),
    CUADRADO("cuadrado", "Cuadrado (1:1)", "1:1 CUAD.", 1f, 620, 620);

    companion object {
        fun de(id: String): FormatoAlbum = entries.firstOrNull { it.id == id } ?: VERTICAL
    }
}

enum class TipoAlbum(val id: String, val nombre: String) {
    VIAJE("viaje", "Viaje"),
    DIA("dia", "Día chulo"),
    ESPECIAL("especial", "Especial");

    companion object {
        fun de(id: String): TipoAlbum = entries.firstOrNull { it.id == id } ?: VIAJE
    }
}

/** Un hueco normalizado (0f..1f) dentro de una disposición de página. */
data class HuecoFoto(
    val x: Float,
    val y: Float,
    val ancho: Float,
    val alto: Float,
    val rotacion: Float = 0f,
)

enum class DisposicionPagina(
    val id: String,
    val nombre: String,
    val descripcion: String,
    val huecos: List<HuecoFoto>,
    val tieneTitular: Boolean = true,
    val tienePie: Boolean = true,
    val esCarrete35mm: Boolean = false,
    val esPostal: Boolean = false,
) {
    PORTADA_EDITORIAL(
        "portada_editorial", "Portada Editorial", "Foto protagonista + titular grande",
        listOf(HuecoFoto(0.08f, 0.12f, 0.84f, 0.62f))
    ),
    UNA_FOTO_CRONICA(
        "una_foto_cronica", "Foto + Crónica", "Una foto amplia con espacio para escribir",
        listOf(HuecoFoto(0.08f, 0.08f, 0.84f, 0.56f))
    ),
    DOS_VERTICALES(
        "dos_verticales", "Díptico Vertical", "Dos fotos lado a lado estilo revista",
        listOf(
            HuecoFoto(0.06f, 0.16f, 0.42f, 0.66f),
            HuecoFoto(0.52f, 0.16f, 0.42f, 0.66f),
        )
    ),
    DOS_HORIZONTALES(
        "dos_horizontales", "Díptico Apilado", "Dos panorámicas una sobre otra",
        listOf(
            HuecoFoto(0.07f, 0.14f, 0.86f, 0.34f),
            HuecoFoto(0.07f, 0.52f, 0.86f, 0.34f),
        )
    ),
    DOBLE_POLAROID(
        "doble_polaroid", "Doble Polaroid", "Dos instantáneas inclinadas con nota",
        listOf(
            HuecoFoto(0.09f, 0.14f, 0.48f, 0.48f, rotacion = -5.5f),
            HuecoFoto(0.43f, 0.30f, 0.48f, 0.48f, rotacion = 5f),
        )
    ),
    CARRETE_35MM(
        "carrete_35mm", "Carrete 35mm", "Tira perforada con 3 fotogramas",
        listOf(
            HuecoFoto(0.07f, 0.25f, 0.27f, 0.46f),
            HuecoFoto(0.365f, 0.25f, 0.27f, 0.46f),
            HuecoFoto(0.66f, 0.25f, 0.27f, 0.46f),
        ),
        esCarrete35mm = true
    ),
    COLLAGE_REVISTA_3(
        "collage_3", "Revista (3 fotos)", "Una destacada y dos secundarias",
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.54f, 0.68f),
            HuecoFoto(0.63f, 0.15f, 0.31f, 0.32f),
            HuecoFoto(0.63f, 0.51f, 0.31f, 0.32f),
        )
    ),
    COLLAGE_REVISTA_4(
        "collage_4", "Collage Revista (4)", "Rejilla asimétrica editorial + pie",
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.52f, 0.42f),
            HuecoFoto(0.61f, 0.15f, 0.33f, 0.28f),
            HuecoFoto(0.61f, 0.46f, 0.33f, 0.36f),
            HuecoFoto(0.06f, 0.60f, 0.52f, 0.22f),
        )
    ),
    MOSAICO_6(
        "mosaico_6", "Hoja de Contactos (6)", "Seis recuerdos ordenados en rejilla",
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.27f, 0.32f),
            HuecoFoto(0.365f, 0.15f, 0.27f, 0.32f),
            HuecoFoto(0.67f, 0.15f, 0.27f, 0.32f),
            HuecoFoto(0.06f, 0.51f, 0.27f, 0.32f),
            HuecoFoto(0.365f, 0.51f, 0.27f, 0.32f),
            HuecoFoto(0.67f, 0.51f, 0.27f, 0.32f),
        )
    ),
    POSTAL_VIAJE(
        "postal_viaje", "Postal de Viaje", "Foto superior y reverso con sello",
        listOf(HuecoFoto(0.07f, 0.08f, 0.86f, 0.52f)),
        esPostal = true
    ),
    TITULAR_CITA(
        "titular_cita", "Capítulo / Cita", "Apertura tipográfica sin fotos",
        emptyList()
    ),
    LIENZO_LIBRE(
        "lienzo_libre", "Lienzo Libre", "Coloca y rota fotos y pegatinas libremente",
        listOf(
            HuecoFoto(0.08f, 0.16f, 0.48f, 0.40f, rotacion = -2.5f),
            HuecoFoto(0.46f, 0.44f, 0.46f, 0.38f, rotacion = 3f),
        )
    );

    companion object {
        fun de(id: String): DisposicionPagina = entries.firstOrNull { it.id == id } ?: COLLAGE_REVISTA_4
    }
}

enum class PatronPapel { LISO, CUADRICULA, PUNTOS, RAYAS, MARCO_EDITORIAL }

enum class FondoPapel(
    val id: String,
    val nombre: String,
    val colorFondo: Long,
    val colorTinta: Long,
    val colorPatron: Long,
    val patron: PatronPapel = PatronPapel.LISO,
) {
    LINO("lino", "Lino cálido", 0xFFF5F2EA, 0xFF152024, 0x12152024),
    CIANOTIPIA("cian", "Cianotipia", 0xFFE6F0F1, 0xFF122328, 0x181E6B75),
    CUADRICULA("cuadricula", "Cuadrícula 5mm", 0xFFFAF9F5, 0xFF152024, 0x221E6B75, PatronPapel.CUADRICULA),
    PUNTOS("puntos", "Puntos Bullet", 0xFFF7F4EC, 0xFF152024, 0x33152024, PatronPapel.PUNTOS),
    KRAFT("kraft", "Papel Kraft", 0xFFDECAA8, 0xFF281D13, 0x1C3B2818),
    PERGAMINO("pergamino", "Pergamino", 0xFFF8F0D4, 0xFF15120F, 0x1815120F, PatronPapel.MARCO_EDITORIAL),
    SALVIA("salvia", "Salvia suave", 0xFFE8EFEA, 0xFF17241D, 0x182A5E4B),
    ROSA_ANTIGUO("rosa", "Rosa antiguo", 0xFFF4EAE8, 0xFF2B1A1D, 0x189E4A56),
    PIZARRA("pizarra", "Pizarra noche", 0xFF162226, 0xFFE8F0EE, 0x224FA8B5),
    NOIR("noir", "Negro editorial", 0xFF111315, 0xFFF3F5F2, 0x22F4EBD6, PatronPapel.MARCO_EDITORIAL);

    companion object {
        fun de(id: String): FondoPapel = entries.firstOrNull { it.id == id } ?: LINO
    }
}

enum class MarcoFoto(val id: String, val nombre: String) {
    PASPARTU("paspartu", "Paspartú"),
    POLAROID("polaroid", "Polaroid"),
    FILM_35MM("film35", "35mm"),
    BORDE_TINTA("tinta", "Línea tinta"),
    SIN_MARCO("ninguno", "Limpio");

    companion object {
        fun de(id: String): MarcoFoto = entries.firstOrNull { it.id == id } ?: PASPARTU
    }
}

enum class EstiloTexto(val id: String, val nombre: String) {
    GROTESCA("grotesca", "Grotesca"),
    EDITORIAL("editorial", "Serif"),
    CURSIVA("cursiva", "Cursiva"),
    MONO("mono", "Máquina");

    companion object {
        fun de(id: String): EstiloTexto = entries.firstOrNull { it.id == id } ?: GROTESCA
    }
}

/** Encuadre de una imagen dentro de su cuadro: zoom >= 1 y centro normalizado (0..1) que cubre el hueco sin bordes vacíos. */
data class EncuadreFoto(val zoom: Float = 1f, val cx: Float = 0.5f, val cy: Float = 0.5f) {
    val neutro: Boolean get() = zoom == 1f && cx == 0.5f && cy == 0.5f

    fun ajustado(w: Float, h: Float, iw: Float, ih: Float): EncuadreFoto {
        val z = zoom.coerceIn(ZOOM_MIN, ZOOM_MAX)
        val (dw, dh) = tamanoEncuadre(w, h, iw, ih, z)
        fun lim(c: Float, hueco: Float, d: Float): Float {
            val m = (hueco / 2f) / d.coerceAtLeast(1f)
            return if (m >= 0.5f) 0.5f else c.coerceIn(m, 1f - m)
        }
        return EncuadreFoto(z, lim(cx, w, dw), lim(cy, h, dh))
    }

    companion object {
        const val ZOOM_MIN = 1f
        const val ZOOM_MAX = 6f
    }
}

/** Foto colocada en una página (en un hueco de plantilla o en posición libre). */
data class CapaFoto(
    val id: String = UUID.randomUUID().toString().take(8),
    val driveId: String = "",
    val nombreArchivo: String = "",
    val rutaLocal: String = "",
    val miniaturaUrl: String = "",
    val hueco: Int = 0,
    val x: Float = -1f, // < 0 significa que sigue el hueco de la disposición
    val y: Float = -1f,
    val ancho: Float = 0.45f,
    val alto: Float = 0.40f,
    val rotacion: Float = 0f,
    val marco: String = "", // vacío = usa el marco por defecto de la página
    val encuadre: EncuadreFoto = EncuadreFoto(),
) {
    fun aMapa(): Map<String, Any?> = mapOf(
        "id" to id, "gd" to driveId, "n" to nombreArchivo, "l" to rutaLocal, "th" to miniaturaUrl,
        "h" to hueco, "x" to x.toDouble(), "y" to y.toDouble(),
        "w" to ancho.toDouble(), "ht" to alto.toDouble(), "r" to rotacion.toDouble(), "m" to marco,
        "ez" to encuadre.zoom.toDouble(), "ecx" to encuadre.cx.toDouble(), "ecy" to encuadre.cy.toDouble(),
    )

    companion object {
        fun desdeMapa(m: Map<String, Any?>) = CapaFoto(
            id = m["id"].comoTexto().ifBlank { UUID.randomUUID().toString().take(8) },
            driveId = m["gd"].comoTexto(),
            nombreArchivo = m["n"].comoTexto(),
            rutaLocal = m["l"].comoTexto(),
            miniaturaUrl = m["th"].comoTexto(),
            hueco = m["h"].comoLong().toInt(),
            x = (m["x"] as? Number)?.toFloat() ?: -1f,
            y = (m["y"] as? Number)?.toFloat() ?: -1f,
            ancho = (m["w"] as? Number)?.toFloat() ?: 0.45f,
            alto = (m["ht"] as? Number)?.toFloat() ?: 0.40f,
            rotacion = (m["r"] as? Number)?.toFloat() ?: 0f,
            marco = m["m"].comoTexto(),
            encuadre = EncuadreFoto(
                zoom = ((m["ez"] as? Number)?.toFloat() ?: 1f).coerceIn(EncuadreFoto.ZOOM_MIN, EncuadreFoto.ZOOM_MAX),
                cx = ((m["ecx"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f),
                cy = ((m["ecy"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f),
            ),
        )
    }
}

/** Pegatina, sello, cinta washi o adorno vectorial sobre la página (soporta escala independiente en X e Y). */
data class CapaDecoracion(
    val id: String = UUID.randomUUID().toString().take(8),
    val assetId: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val escala: Float = 1f,
    val escalaX: Float = 1f,
    val escalaY: Float = 1f,
    val rotacion: Float = 0f,
    val colorHex: Long = 0L, // 0 = color por defecto del asset
    val texto: String = "",
) {
    fun aMapa(): Map<String, Any?> = mapOf(
        "id" to id, "a" to assetId, "x" to x.toDouble(), "y" to y.toDouble(),
        "s" to escala.toDouble(), "sx" to escalaX.toDouble(), "sy" to escalaY.toDouble(),
        "r" to rotacion.toDouble(), "c" to colorHex, "t" to texto,
    )

    companion object {
        fun desdeMapa(m: Map<String, Any?>) = CapaDecoracion(
            id = m["id"].comoTexto().ifBlank { UUID.randomUUID().toString().take(8) },
            assetId = m["a"].comoTexto(),
            x = (m["x"] as? Number)?.toFloat() ?: 0.5f,
            y = (m["y"] as? Number)?.toFloat() ?: 0.5f,
            escala = (m["s"] as? Number)?.toFloat() ?: 1f,
            escalaX = (m["sx"] as? Number)?.toFloat() ?: 1f,
            escalaY = (m["sy"] as? Number)?.toFloat() ?: 1f,
            rotacion = (m["r"] as? Number)?.toFloat() ?: 0f,
            colorHex = m["c"].comoLong(),
            texto = m["t"].comoTexto(),
        )
    }
}

/** Bloque de texto libre añadido a la página. */
data class CapaTexto(
    val id: String = UUID.randomUUID().toString().take(8),
    val texto: String,
    val x: Float = 0.5f,
    val y: Float = 0.86f,
    val tamanoSp: Float = 18f,
    val estilo: EstiloTexto = EstiloTexto.GROTESCA,
    val colorHex: Long = 0L, // 0 = tinta del papel
    val fondoHex: Long = 0L, // 0 = transparente
    val rotacion: Float = 0f,
) {
    fun aMapa(): Map<String, Any?> = mapOf(
        "id" to id, "t" to texto, "x" to x.toDouble(), "y" to y.toDouble(),
        "sp" to tamanoSp.toDouble(), "e" to estilo.id, "c" to colorHex, "bg" to fondoHex, "r" to rotacion.toDouble(),
    )

    companion object {
        fun desdeMapa(m: Map<String, Any?>) = CapaTexto(
            id = m["id"].comoTexto().ifBlank { UUID.randomUUID().toString().take(8) },
            texto = m["t"].comoTexto(),
            x = (m["x"] as? Number)?.toFloat() ?: 0.5f,
            y = (m["y"] as? Number)?.toFloat() ?: 0.86f,
            tamanoSp = (m["sp"] as? Number)?.toFloat() ?: 18f,
            estilo = EstiloTexto.de(m["e"].comoTexto()),
            colorHex = m["c"].comoLong(),
            fondoHex = m["bg"].comoLong(),
            rotacion = (m["r"] as? Number)?.toFloat() ?: 0f,
        )
    }
}

/** Una página completa de un álbum. */
data class PaginaAlbum(
    val id: String,
    val albumId: String,
    val orden: Int = 0,
    val titulo: String = "",
    val pie: String = "",
    val disposicion: DisposicionPagina = DisposicionPagina.COLLAGE_REVISTA_4,
    val fondo: FondoPapel = FondoPapel.LINO,
    val colorFondoPropio: Long = 0L,
    val marcoPorDefecto: MarcoFoto = MarcoFoto.PASPARTU,
    val fotos: List<CapaFoto> = emptyList(),
    val decoraciones: List<CapaDecoracion> = emptyList(),
    val textos: List<CapaTexto> = emptyList(),
    val actualizadaEn: Long = System.currentTimeMillis(),
) {
    fun aCamposCuenta(): Map<String, Any?> = mapOf(
        "album" to albumId,
        "orden" to orden,
        "titulo" to titulo,
        "pie" to pie,
        "disp" to disposicion.id,
        "fondo" to fondo.id,
        "fondoC" to colorFondoPropio,
        "marco" to marcoPorDefecto.id,
        "fotos" to Json.escribe(fotos.map { it.aMapa() }),
        "decos" to Json.escribe(decoraciones.map { it.aMapa() }),
        "textos" to Json.escribe(textos.map { it.aMapa() }),
        "act" to actualizadaEn,
    )

    companion object {
        fun desdeCamposCuenta(id: String, m: Map<String, Any?>): PaginaAlbum {
            val fotosList = runCatching { Json.lee(m["fotos"].comoTexto()) }.getOrNull().comoLista()
                .map { CapaFoto.desdeMapa(it.comoMapa()) }
            val decosList = runCatching { Json.lee(m["decos"].comoTexto()) }.getOrNull().comoLista()
                .map { CapaDecoracion.desdeMapa(it.comoMapa()) }
            val textosList = runCatching { Json.lee(m["textos"].comoTexto()) }.getOrNull().comoLista()
                .map { CapaTexto.desdeMapa(it.comoMapa()) }
            return PaginaAlbum(
                id = id,
                albumId = m["album"].comoTexto(),
                orden = m["orden"].comoLong().toInt(),
                titulo = m["titulo"].comoTexto(),
                pie = m["pie"].comoTexto(),
                disposicion = DisposicionPagina.de(m["disp"].comoTexto()),
                fondo = FondoPapel.de(m["fondo"].comoTexto()),
                colorFondoPropio = m["fondoC"].comoLong(),
                marcoPorDefecto = MarcoFoto.de(m["marco"].comoTexto()),
                fotos = fotosList,
                decoraciones = decosList,
                textos = textosList,
                actualizadaEn = m["act"].comoLong(),
            )
        }
    }
}

/** Un álbum de Altair (viaje, día chulo o especial). */
data class Album(
    val id: String,
    val titulo: String,
    val subtitulo: String = "",
    val lugar: String = "",
    val fechaTexto: String = "",
    val tipo: TipoAlbum = TipoAlbum.VIAJE,
    val formato: FormatoAlbum = FormatoAlbum.VERTICAL,
    val portadaDriveId: String = "",
    val portadaLocal: String = "",
    val encuadrePortada: EncuadreFoto = EncuadreFoto(),
    val carpetaDriveId: String = "",
    val carpetaDriveRuta: String = "",
    val creadoEn: Long = System.currentTimeMillis(),
    val actualizadoEn: Long = System.currentTimeMillis(),
    val archivado: Boolean = false,
) {
    fun aCamposCuenta(): Map<String, Any?> = mapOf(
        "titulo" to titulo,
        "sub" to subtitulo,
        "lugar" to lugar,
        "fecha" to fechaTexto,
        "tipo" to tipo.id,
        "formato" to formato.id,
        "portadaGd" to portadaDriveId,
        "portadaLoc" to portadaLocal,
        "pz" to encuadrePortada.zoom.toDouble(),
        "pcx" to encuadrePortada.cx.toDouble(),
        "pcy" to encuadrePortada.cy.toDouble(),
        "dirGd" to carpetaDriveId,
        "dirRuta" to carpetaDriveRuta,
        "creado" to creadoEn,
        "act" to actualizadoEn,
        "arch" to archivado,
    )

    companion object {
        fun desdeCamposCuenta(id: String, m: Map<String, Any?>) = Album(
            id = id,
            titulo = m["titulo"].comoTexto().ifBlank { "Sin título" },
            subtitulo = m["sub"].comoTexto(),
            lugar = m["lugar"].comoTexto(),
            fechaTexto = m["fecha"].comoTexto(),
            tipo = TipoAlbum.de(m["tipo"].comoTexto()),
            formato = FormatoAlbum.de(m["formato"].comoTexto()),
            portadaDriveId = m["portadaGd"].comoTexto(),
            portadaLocal = m["portadaLoc"].comoTexto(),
            encuadrePortada = EncuadreFoto(
                zoom = ((m["pz"] as? Number)?.toFloat() ?: 1f).coerceIn(EncuadreFoto.ZOOM_MIN, EncuadreFoto.ZOOM_MAX),
                cx = ((m["pcx"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f),
                cy = ((m["pcy"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f),
            ),
            carpetaDriveId = m["dirGd"].comoTexto(),
            carpetaDriveRuta = m["dirRuta"].comoTexto(),
            creadoEn = m["creado"].comoLong(),
            actualizadoEn = m["act"].comoLong(),
            archivado = m["arch"].comoBool(),
        )
    }
}
