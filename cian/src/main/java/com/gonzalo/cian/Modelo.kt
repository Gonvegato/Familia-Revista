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

enum class CategoriaDisposicion(val id: String, val etiqueta: String) {
    TODAS("todas", "Todas"),
    UNA("una", "1 foto"),
    DOS("dos", "2 fotos"),
    TRES("tres", "3 fotos"),
    CUATRO("cuatro", "4 fotos"),
    MOSAICOS("mosaicos", "5+ fotos"),
    ESPECIALES("especiales", "Especiales"),
}

enum class PosicionTitular {
    ARRIBA_IZQ,
    ARRIBA_CENTRO,
    ABAJO_IZQ,
    ABAJO_CENTRO,
    ABAJO_SOBRE_FOTO,
    CENTRO,
    POSTAL_DER,
    COLUMNA_DER,
}

enum class EspecialPagina {
    NINGUNO,
    CARRETE_35MM,
    CARRETE_DOBLE,
    POSTAL,
    PORTADA_REVISTA,
    PASAPORTE,
    CUADERNO_CAMPO,
    TENDEDERO,
    MAPA_RUTA,
}

enum class DisposicionPagina(
    val id: String,
    val nombre: String,
    val descripcion: String,
    val categoria: CategoriaDisposicion,
    val huecos: List<HuecoFoto>,
    val posTitular: PosicionTitular = PosicionTitular.ARRIBA_IZQ,
    val especial: EspecialPagina = EspecialPagina.NINGUNO,
) {
    // ────────── 1 FOTO (8) ──────────
    PORTADA_EDITORIAL(
        "portada_editorial", "Portada Editorial", "Foto protagonista y titular abajo",
        CategoriaDisposicion.UNA,
        listOf(HuecoFoto(0.08f, 0.10f, 0.84f, 0.66f)),
        posTitular = PosicionTitular.ABAJO_IZQ,
    ),
    A_SANGRE(
        "a_sangre", "A Sangre Total", "Foto completa de borde a borde",
        CategoriaDisposicion.UNA,
        listOf(HuecoFoto(0f, 0f, 1f, 1f)),
        posTitular = PosicionTitular.ABAJO_SOBRE_FOTO,
    ),
    UNA_FOTO_CRONICA(
        "una_foto_cronica", "Foto + Crónica", "Foto amplia arriba y espacio de diario",
        CategoriaDisposicion.UNA,
        listOf(HuecoFoto(0.08f, 0.08f, 0.84f, 0.56f)),
        posTitular = PosicionTitular.ABAJO_IZQ,
    ),
    CRONICA_ARRIBA(
        "cronica_arriba", "Crónica + Foto", "Titular y relato arriba, foto abajo",
        CategoriaDisposicion.UNA,
        listOf(HuecoFoto(0.08f, 0.28f, 0.84f, 0.64f)),
        posTitular = PosicionTitular.ARRIBA_IZQ,
    ),
    PASPARTU_MUSEO(
        "paspartu_museo", "Galería Museo", "Mucho aire blanco y foto centrada",
        CategoriaDisposicion.UNA,
        listOf(HuecoFoto(0.18f, 0.18f, 0.64f, 0.52f)),
        posTitular = PosicionTitular.ABAJO_CENTRO,
    ),
    POLAROID_UNICA(
        "polaroid_unica", "Polaroid Única", "Instantánea girada con pie centrado",
        CategoriaDisposicion.UNA,
        listOf(HuecoFoto(0.14f, 0.15f, 0.72f, 0.58f, rotacion = -3.2f)),
        posTitular = PosicionTitular.ABAJO_CENTRO,
    ),
    PANORAMICA_CINE(
        "panoramica_cine", "Banda Panorámica", "Franja cinematográfica de lado a lado",
        CategoriaDisposicion.UNA,
        listOf(HuecoFoto(0f, 0.27f, 1f, 0.44f)),
        posTitular = PosicionTitular.ARRIBA_CENTRO,
    ),
    COLUMNA_EDITORIAL(
        "columna_editorial", "Revista Lateral", "Foto vertical izquierda y columna derecha",
        CategoriaDisposicion.UNA,
        listOf(HuecoFoto(0.06f, 0.10f, 0.52f, 0.80f)),
        posTitular = PosicionTitular.COLUMNA_DER,
    ),

    // ────────── 2 FOTOS (9) ──────────
    DOS_VERTICALES(
        "dos_verticales", "Díptico Vertical", "Dos columnas gemelas lado a lado",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0.06f, 0.16f, 0.42f, 0.66f),
            HuecoFoto(0.52f, 0.16f, 0.42f, 0.66f),
        ),
    ),
    DOS_HORIZONTALES(
        "dos_horizontales", "Díptico Apilado", "Dos panorámicas una sobre otra",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0.07f, 0.14f, 0.86f, 0.34f),
            HuecoFoto(0.07f, 0.52f, 0.86f, 0.34f),
        ),
    ),
    DOBLE_POLAROID(
        "doble_polaroid", "Doble Polaroid", "Dos instantáneas inclinadas",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0.08f, 0.14f, 0.48f, 0.48f, rotacion = -5.5f),
            HuecoFoto(0.44f, 0.30f, 0.48f, 0.48f, rotacion = 5f),
        ),
    ),
    DOBLE_A_SANGRE(
        "doble_sangre", "Mitad y Mitad", "Dos mitades a sangre sin márgenes",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0f, 0f, 1f, 0.495f),
            HuecoFoto(0f, 0.505f, 1f, 0.495f),
        ),
        posTitular = PosicionTitular.ABAJO_SOBRE_FOTO,
    ),
    ASIMETRICO_DOS(
        "asimetrico_2", "Editorial Asimétrico", "Una vertical grande y detalle bajo",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.56f, 0.70f),
            HuecoFoto(0.65f, 0.43f, 0.29f, 0.42f),
        ),
    ),
    GRANDE_Y_DETALLE(
        "grande_detalle", "Foco + Detalle", "Panorámica superior y recorte inferior",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0.07f, 0.14f, 0.86f, 0.46f),
            HuecoFoto(0.45f, 0.63f, 0.48f, 0.24f),
        ),
    ),
    DIAGONAL_DOS(
        "diagonal_2", "Escalonado Diagonal", "Dos cuadros desplazados en diagonal",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0.07f, 0.14f, 0.52f, 0.38f),
            HuecoFoto(0.41f, 0.48f, 0.52f, 0.38f),
        ),
    ),
    SCRAP_SUPERPUESTO(
        "scrap_2", "Collage Superpuesto", "Foto base amplia y recuerdo montado",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0.07f, 0.13f, 0.74f, 0.60f),
            HuecoFoto(0.46f, 0.52f, 0.46f, 0.35f, rotacion = 4f),
        ),
    ),
    LIENZO_LIBRE(
        "lienzo_libre", "Dúo Libre", "Dos fotos sueltas con giro suave",
        CategoriaDisposicion.DOS,
        listOf(
            HuecoFoto(0.08f, 0.16f, 0.48f, 0.40f, rotacion = -2.5f),
            HuecoFoto(0.46f, 0.44f, 0.46f, 0.38f, rotacion = 3f),
        ),
    ),

    // ────────── 3 FOTOS (8) ──────────
    COLLAGE_REVISTA_3(
        "collage_3", "Revista Izquierda (3)", "Una destacada y dos secundarias",
        CategoriaDisposicion.TRES,
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.54f, 0.68f),
            HuecoFoto(0.63f, 0.15f, 0.31f, 0.32f),
            HuecoFoto(0.63f, 0.51f, 0.31f, 0.32f),
        ),
    ),
    COLLAGE_3_DERECHA(
        "collage_3_der", "Revista Derecha (3)", "Dos detalles izquierda y grande derecha",
        CategoriaDisposicion.TRES,
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.31f, 0.32f),
            HuecoFoto(0.06f, 0.51f, 0.31f, 0.32f),
            HuecoFoto(0.40f, 0.15f, 0.54f, 0.68f),
        ),
    ),
    CABECERA_Y_DOS(
        "cabecera_dos", "Panorámica + Dos", "Cabecera ancha y dos cuadros debajo",
        CategoriaDisposicion.TRES,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.88f, 0.38f),
            HuecoFoto(0.06f, 0.55f, 0.425f, 0.30f),
            HuecoFoto(0.515f, 0.55f, 0.425f, 0.30f),
        ),
    ),
    DOS_Y_FALDON(
        "dos_faldon", "Dos + Panorámica", "Dos cuadros arriba y faldón ancho",
        CategoriaDisposicion.TRES,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.425f, 0.30f),
            HuecoFoto(0.515f, 0.14f, 0.425f, 0.30f),
            HuecoFoto(0.06f, 0.47f, 0.88f, 0.38f),
        ),
    ),
    TRIPTICO_VERTICAL(
        "triptico_vert", "Tríptico Columnas", "Tres tiras verticales estilizadas",
        CategoriaDisposicion.TRES,
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.28f, 0.68f),
            HuecoFoto(0.36f, 0.15f, 0.28f, 0.68f),
            HuecoFoto(0.66f, 0.15f, 0.28f, 0.68f),
        ),
    ),
    TRIPTICO_BANDAS(
        "triptico_bandas", "Tres Bandas", "Tres franjas horizontales en secuencia",
        CategoriaDisposicion.TRES,
        listOf(
            HuecoFoto(0.07f, 0.14f, 0.86f, 0.22f),
            HuecoFoto(0.07f, 0.39f, 0.86f, 0.22f),
            HuecoFoto(0.07f, 0.64f, 0.86f, 0.22f),
        ),
    ),
    ABANICO_TRES(
        "abanico_3", "Cascada Polaroid (3)", "Tres instantáneas en cascada diagonal",
        CategoriaDisposicion.TRES,
        listOf(
            HuecoFoto(0.06f, 0.13f, 0.46f, 0.33f, rotacion = -5.5f),
            HuecoFoto(0.27f, 0.33f, 0.46f, 0.33f, rotacion = 3.5f),
            HuecoFoto(0.47f, 0.53f, 0.46f, 0.33f, rotacion = -3f),
        ),
    ),
    GALERIA_CENTRO_3(
        "galeria_centro_3", "Centro + Alas", "Foto central mayor escoltada por dos",
        CategoriaDisposicion.TRES,
        listOf(
            HuecoFoto(0.05f, 0.24f, 0.25f, 0.48f),
            HuecoFoto(0.325f, 0.15f, 0.35f, 0.66f),
            HuecoFoto(0.70f, 0.24f, 0.25f, 0.48f),
        ),
    ),

    // ────────── 4 FOTOS (7) ──────────
    COLLAGE_REVISTA_4(
        "collage_4", "Collage Revista (4)", "Rejilla asimétrica editorial + pie",
        CategoriaDisposicion.CUATRO,
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.52f, 0.42f),
            HuecoFoto(0.61f, 0.15f, 0.33f, 0.28f),
            HuecoFoto(0.61f, 0.46f, 0.33f, 0.36f),
            HuecoFoto(0.06f, 0.60f, 0.52f, 0.22f),
        ),
    ),
    CUADRICULA_2X2(
        "cuadricula_2x2", "Cuadrícula 2×2", "Cuatro bloques simétricos",
        CategoriaDisposicion.CUATRO,
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.425f, 0.335f),
            HuecoFoto(0.515f, 0.15f, 0.425f, 0.335f),
            HuecoFoto(0.06f, 0.515f, 0.425f, 0.335f),
            HuecoFoto(0.515f, 0.515f, 0.425f, 0.335f),
        ),
    ),
    HERO_Y_TRES(
        "hero_y_tres", "Portada + 3 Abajo", "Gran foto arriba y fila de tres",
        CategoriaDisposicion.CUATRO,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.88f, 0.45f),
            HuecoFoto(0.06f, 0.62f, 0.275f, 0.23f),
            HuecoFoto(0.3625f, 0.62f, 0.275f, 0.23f),
            HuecoFoto(0.665f, 0.62f, 0.275f, 0.23f),
        ),
    ),
    COLUMNA_Y_TRES(
        "columna_y_tres", "Vertical + 3 Derecha", "Vertical izquierda y tres detalles",
        CategoriaDisposicion.CUATRO,
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.54f, 0.70f),
            HuecoFoto(0.63f, 0.15f, 0.31f, 0.215f),
            HuecoFoto(0.63f, 0.3925f, 0.31f, 0.215f),
            HuecoFoto(0.63f, 0.635f, 0.31f, 0.215f),
        ),
    ),
    MOLINETE_4(
        "molinete_4", "Mosaico Molinete", "Alternancia dinámica de proporciones",
        CategoriaDisposicion.CUATRO,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.52f, 0.33f),
            HuecoFoto(0.61f, 0.14f, 0.33f, 0.44f),
            HuecoFoto(0.06f, 0.50f, 0.33f, 0.36f),
            HuecoFoto(0.42f, 0.61f, 0.52f, 0.25f),
        ),
    ),
    TIRA_FOTOMATON(
        "tira_fotomaton", "Tira Fotomatón", "Cuatro poses verticales y crónica",
        CategoriaDisposicion.CUATRO,
        listOf(
            HuecoFoto(0.08f, 0.08f, 0.38f, 0.195f),
            HuecoFoto(0.08f, 0.295f, 0.38f, 0.195f),
            HuecoFoto(0.08f, 0.51f, 0.38f, 0.195f),
            HuecoFoto(0.08f, 0.725f, 0.38f, 0.195f),
        ),
        posTitular = PosicionTitular.COLUMNA_DER,
    ),
    MESA_POLAROIDS_4(
        "mesa_polaroids_4", "Mesa Polaroid (4)", "Cuatro instantáneas con giro suave",
        CategoriaDisposicion.CUATRO,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.42f, 0.33f, rotacion = -4f),
            HuecoFoto(0.51f, 0.15f, 0.42f, 0.33f, rotacion = 3.5f),
            HuecoFoto(0.07f, 0.51f, 0.42f, 0.33f, rotacion = 3f),
            HuecoFoto(0.50f, 0.52f, 0.42f, 0.33f, rotacion = -3.5f),
        ),
    ),

    // ────────── 5+ FOTOS (7) ──────────
    REPORTAJE_5(
        "reportaje_5", "Reportaje (5)", "Destacada superior y cuatro apoyos",
        CategoriaDisposicion.MOSAICOS,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.55f, 0.44f),
            HuecoFoto(0.64f, 0.14f, 0.30f, 0.205f),
            HuecoFoto(0.64f, 0.375f, 0.30f, 0.205f),
            HuecoFoto(0.06f, 0.61f, 0.425f, 0.25f),
            HuecoFoto(0.515f, 0.61f, 0.425f, 0.25f),
        ),
    ),
    DOS_Y_TRES_5(
        "dos_y_tres_5", "Dos + Tres (5)", "Dos grandes arriba y tres abajo",
        CategoriaDisposicion.MOSAICOS,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.425f, 0.35f),
            HuecoFoto(0.515f, 0.14f, 0.425f, 0.35f),
            HuecoFoto(0.06f, 0.52f, 0.275f, 0.33f),
            HuecoFoto(0.3625f, 0.52f, 0.275f, 0.33f),
            HuecoFoto(0.665f, 0.52f, 0.275f, 0.33f),
        ),
    ),
    CRUZ_EDITORIAL_5(
        "cruz_5", "Centro + Esquinas (5)", "Cuatro esquinas y foto central encima",
        CategoriaDisposicion.MOSAICOS,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.42f, 0.34f),
            HuecoFoto(0.52f, 0.14f, 0.42f, 0.34f),
            HuecoFoto(0.06f, 0.51f, 0.42f, 0.34f),
            HuecoFoto(0.52f, 0.51f, 0.42f, 0.34f),
            HuecoFoto(0.28f, 0.31f, 0.44f, 0.36f, rotacion = -2.5f),
        ),
    ),
    MOSAICO_6(
        "mosaico_6", "Contactos 3×2 (6)", "Seis recuerdos ordenados en 2 filas",
        CategoriaDisposicion.MOSAICOS,
        listOf(
            HuecoFoto(0.06f, 0.15f, 0.27f, 0.32f),
            HuecoFoto(0.365f, 0.15f, 0.27f, 0.32f),
            HuecoFoto(0.67f, 0.15f, 0.27f, 0.32f),
            HuecoFoto(0.06f, 0.51f, 0.27f, 0.32f),
            HuecoFoto(0.365f, 0.51f, 0.27f, 0.32f),
            HuecoFoto(0.67f, 0.51f, 0.27f, 0.32f),
        ),
    ),
    REJILLA_2X3(
        "rejilla_2x3", "Álbum Clásico 2×3", "Seis cuadros en tres filas dobles",
        CategoriaDisposicion.MOSAICOS,
        listOf(
            HuecoFoto(0.07f, 0.13f, 0.415f, 0.23f),
            HuecoFoto(0.515f, 0.13f, 0.415f, 0.23f),
            HuecoFoto(0.07f, 0.385f, 0.415f, 0.23f),
            HuecoFoto(0.515f, 0.385f, 0.415f, 0.23f),
            HuecoFoto(0.07f, 0.64f, 0.415f, 0.23f),
            HuecoFoto(0.515f, 0.64f, 0.415f, 0.23f),
        ),
    ),
    MURAL_8(
        "mural_8", "Mural Viajero (8)", "Ocho momentos en cuadrícula 2×4",
        CategoriaDisposicion.MOSAICOS,
        listOf(
            HuecoFoto(0.07f, 0.13f, 0.415f, 0.165f),
            HuecoFoto(0.515f, 0.13f, 0.415f, 0.165f),
            HuecoFoto(0.07f, 0.315f, 0.415f, 0.165f),
            HuecoFoto(0.515f, 0.315f, 0.415f, 0.165f),
            HuecoFoto(0.07f, 0.50f, 0.415f, 0.165f),
            HuecoFoto(0.515f, 0.50f, 0.415f, 0.165f),
            HuecoFoto(0.07f, 0.685f, 0.415f, 0.165f),
            HuecoFoto(0.515f, 0.685f, 0.415f, 0.165f),
        ),
    ),
    MOSAICO_9(
        "mosaico_9", "Cuadrícula 3×3 (9)", "Nueve cuadraditos en bloque limpio",
        CategoriaDisposicion.MOSAICOS,
        listOf(
            HuecoFoto(0.06f, 0.14f, 0.27f, 0.22f),
            HuecoFoto(0.365f, 0.14f, 0.27f, 0.22f),
            HuecoFoto(0.67f, 0.14f, 0.27f, 0.22f),
            HuecoFoto(0.06f, 0.39f, 0.27f, 0.22f),
            HuecoFoto(0.365f, 0.39f, 0.27f, 0.22f),
            HuecoFoto(0.67f, 0.39f, 0.27f, 0.22f),
            HuecoFoto(0.06f, 0.64f, 0.27f, 0.22f),
            HuecoFoto(0.365f, 0.64f, 0.27f, 0.22f),
            HuecoFoto(0.67f, 0.64f, 0.27f, 0.22f),
        ),
    ),

    // ────────── ESPECIALES (8) ──────────
    CARRETE_35MM(
        "carrete_35mm", "Carrete 35mm (3)", "Tira perforada con 3 fotogramas",
        CategoriaDisposicion.ESPECIALES,
        listOf(
            HuecoFoto(0.07f, 0.25f, 0.27f, 0.46f),
            HuecoFoto(0.365f, 0.25f, 0.27f, 0.46f),
            HuecoFoto(0.66f, 0.25f, 0.27f, 0.46f),
        ),
        posTitular = PosicionTitular.ARRIBA_IZQ,
        especial = EspecialPagina.CARRETE_35MM,
    ),
    CARRETE_DOBLE_6(
        "carrete_doble_6", "Doble Carrete 35mm (6)", "Dos tiras de película analógica",
        CategoriaDisposicion.ESPECIALES,
        listOf(
            HuecoFoto(0.08f, 0.19f, 0.26f, 0.24f),
            HuecoFoto(0.37f, 0.19f, 0.26f, 0.24f),
            HuecoFoto(0.66f, 0.19f, 0.26f, 0.24f),
            HuecoFoto(0.08f, 0.55f, 0.26f, 0.24f),
            HuecoFoto(0.37f, 0.55f, 0.26f, 0.24f),
            HuecoFoto(0.66f, 0.55f, 0.26f, 0.24f),
        ),
        posTitular = PosicionTitular.ARRIBA_IZQ,
        especial = EspecialPagina.CARRETE_DOBLE,
    ),
    POSTAL_VIAJE(
        "postal_viaje", "Postal de Viaje", "Foto superior y reverso con sello",
        CategoriaDisposicion.ESPECIALES,
        listOf(HuecoFoto(0.07f, 0.08f, 0.86f, 0.52f)),
        posTitular = PosicionTitular.POSTAL_DER,
        especial = EspecialPagina.POSTAL,
    ),
    PORTADA_REVISTA(
        "portada_revista", "Portada de Revista", "Cabecera con doble filete y gran foto",
        CategoriaDisposicion.ESPECIALES,
        listOf(HuecoFoto(0.06f, 0.24f, 0.88f, 0.64f)),
        posTitular = PosicionTitular.ARRIBA_CENTRO,
        especial = EspecialPagina.PORTADA_REVISTA,
    ),
    HOJA_PASAPORTE(
        "hoja_pasaporte", "Hoja de Pasaporte", "Retrato de viaje y casillas de sellos",
        CategoriaDisposicion.ESPECIALES,
        listOf(
            HuecoFoto(0.08f, 0.16f, 0.38f, 0.42f),
            HuecoFoto(0.52f, 0.16f, 0.40f, 0.28f),
        ),
        posTitular = PosicionTitular.ARRIBA_IZQ,
        especial = EspecialPagina.PASAPORTE,
    ),
    CUADERNO_CAMPO(
        "cuaderno_campo", "Cuaderno de Campo", "Dos fotos sobre papel pautado",
        CategoriaDisposicion.ESPECIALES,
        listOf(
            HuecoFoto(0.07f, 0.14f, 0.41f, 0.36f, rotacion = -2f),
            HuecoFoto(0.52f, 0.14f, 0.41f, 0.36f, rotacion = 2f),
        ),
        posTitular = PosicionTitular.ABAJO_IZQ,
        especial = EspecialPagina.CUADERNO_CAMPO,
    ),
    TENDEDERO_FOTOS(
        "tendedero_3", "Tendedero Polaroid", "Tres fotos colgadas de un cordel",
        CategoriaDisposicion.ESPECIALES,
        listOf(
            HuecoFoto(0.05f, 0.24f, 0.28f, 0.40f, rotacion = -4f),
            HuecoFoto(0.36f, 0.26f, 0.28f, 0.40f, rotacion = 2.5f),
            HuecoFoto(0.67f, 0.23f, 0.28f, 0.40f, rotacion = -3f),
        ),
        posTitular = PosicionTitular.ABAJO_CENTRO,
        especial = EspecialPagina.TENDEDERO,
    ),
    TITULAR_CITA(
        "titular_cita", "Capítulo / Cita", "Apertura tipográfica sin fotos",
        CategoriaDisposicion.ESPECIALES,
        emptyList(),
        posTitular = PosicionTitular.CENTRO,
        especial = EspecialPagina.NINGUNO,
    ),
    MAPA_ITINERARIO(
        "mapa_itinerario", "Mapa de Ruta", "Atlas del recorrido con paradas y km",
        CategoriaDisposicion.ESPECIALES,
        emptyList(),
        posTitular = PosicionTitular.ARRIBA_IZQ,
        especial = EspecialPagina.MAPA_RUTA,
    ),
    MAPA_Y_DOS_FOTOS(
        "mapa_y_dos", "Ruta + 2 Fotos", "Mapa superior del trayecto y dos recuerdos",
        CategoriaDisposicion.ESPECIALES,
        listOf(
            HuecoFoto(0.06f, 0.56f, 0.425f, 0.30f),
            HuecoFoto(0.515f, 0.56f, 0.425f, 0.30f),
        ),
        posTitular = PosicionTitular.ARRIBA_IZQ,
        especial = EspecialPagina.MAPA_RUTA,
    );

    val esCarrete35mm: Boolean get() = especial == EspecialPagina.CARRETE_35MM
    val esPostal: Boolean get() = especial == EspecialPagina.POSTAL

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

enum class FormaFoto(val id: String, val nombre: String) {
    RECTANGULO("rect", "Rectángulo"),
    REDONDEADA("redondeada", "Redondeado"),
    ARCO("arco", "Arco"),
    CIRCULO("circulo", "Círculo"),
    SELLO("sello", "Sello postal"),
    PAPEL_RASGADO("rasgado", "Papel rasgado");

    companion object {
        fun de(id: String): FormaFoto = entries.firstOrNull { it.id == id } ?: RECTANGULO
    }
}

enum class FiltroFoto(val id: String, val nombre: String) {
    ORIGINAL("original", "Original"),
    KODAK_CALIDO("kodak", "Cálido Kodak"),
    PORTRA("portra", "Portra Suave"),
    BLANCO_Y_NEGRO("bn", "B/N Editorial"),
    SEPIA("sepia", "Sepia Archivo"),
    CIANOTIPIA("cianotipia", "Cianotipia"),
    PELICULA_MATE("mate", "Película Mate");

    companion object {
        fun de(id: String): FiltroFoto = entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

data class ParadaRuta(
    val nombre: String,
    val lat: Float = 0f,
    val lon: Float = 0f,
    val tieneCoords: Boolean = false,
    val fecha: String = "",
) {
    fun aMapa(): Map<String, Any?> = mapOf(
        "n" to nombre,
        "lat" to (if (lat.isFinite()) lat.toDouble() else 0.0),
        "lon" to (if (lon.isFinite()) lon.toDouble() else 0.0),
        "gps" to tieneCoords,
        "f" to fecha,
    )

    companion object {
        fun desdeMapa(m: Map<String, Any?>) = ParadaRuta(
            nombre = m["n"].comoTexto().ifBlank { "Parada" },
            lat = ((m["lat"] as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it else 0f },
            lon = ((m["lon"] as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it else 0f },
            tieneCoords = m["gps"].comoBool(),
            fecha = m["f"].comoTexto(),
        )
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
    val famHash: String = "",
    val hueco: Int = 0,
    val x: Float = -1f, // < 0 significa que sigue el hueco de la disposición
    val y: Float = -1f,
    val ancho: Float = 0.45f,
    val alto: Float = 0.40f,
    val rotacion: Float = 0f,
    val marco: String = "", // vacío = usa el marco por defecto de la página
    val encuadre: EncuadreFoto = EncuadreFoto(),
    val forma: FormaFoto = FormaFoto.RECTANGULO,
    val filtro: FiltroFoto = FiltroFoto.ORIGINAL,
    val selloFechaTexto: String = "",
    val fechaExifMs: Long = 0L,
    val tieneGps: Boolean = false,
    val lat: Float = 0f,
    val lon: Float = 0f,
) {
    fun aMapa(): Map<String, Any?> = mapOf(
        "id" to id, "gd" to driveId, "n" to nombreArchivo, "l" to rutaLocal, "th" to miniaturaUrl,
        "fam" to famHash,
        "h" to hueco, "x" to x.toDouble(), "y" to y.toDouble(),
        "w" to ancho.toDouble(), "ht" to alto.toDouble(), "r" to rotacion.toDouble(), "m" to marco,
        "ez" to encuadre.zoom.toDouble(), "ecx" to encuadre.cx.toDouble(), "ecy" to encuadre.cy.toDouble(),
        "sh" to forma.id, "fl" to filtro.id, "dt" to selloFechaTexto, "tms" to fechaExifMs,
        "gps" to tieneGps,
        "lat" to (if (lat.isFinite()) lat.toDouble() else 0.0),
        "lon" to (if (lon.isFinite()) lon.toDouble() else 0.0),
    )

    companion object {
        fun desdeMapa(m: Map<String, Any?>) = CapaFoto(
            id = m["id"].comoTexto().ifBlank { UUID.randomUUID().toString().take(8) },
            driveId = m["gd"].comoTexto(),
            nombreArchivo = m["n"].comoTexto(),
            rutaLocal = m["l"].comoTexto(),
            miniaturaUrl = m["th"].comoTexto(),
            famHash = m["fam"].comoTexto(),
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
            forma = FormaFoto.de(m["sh"].comoTexto()),
            filtro = FiltroFoto.de(m["fl"].comoTexto()),
            selloFechaTexto = m["dt"].comoTexto(),
            fechaExifMs = m["tms"].comoLong(),
            tieneGps = m["gps"].comoBool(),
            lat = ((m["lat"] as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it else 0f },
            lon = ((m["lon"] as? Number)?.toFloat() ?: 0f).let { if (it.isFinite()) it else 0f },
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
    val paradasRuta: List<ParadaRuta> = emptyList(),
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
        "ruta" to Json.escribe(paradasRuta.map { it.aMapa() }),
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
            val rutaList = runCatching { Json.lee(m["ruta"].comoTexto()) }.getOrNull().comoLista()
                .map { ParadaRuta.desdeMapa(it.comoMapa()) }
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
                paradasRuta = rutaList,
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
    val portadaFam: String = "",
    val encuadrePortada: EncuadreFoto = EncuadreFoto(),
    val carpetaDriveId: String = "",
    val carpetaDriveRuta: String = "",
    val filtroAlbum: FiltroFoto = FiltroFoto.ORIGINAL,
    val fotosBandeja: List<CapaFoto> = emptyList(),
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
        "portadaFam" to portadaFam,
        "pz" to encuadrePortada.zoom.toDouble(),
        "pcx" to encuadrePortada.cx.toDouble(),
        "pcy" to encuadrePortada.cy.toDouble(),
        "dirGd" to carpetaDriveId,
        "dirRuta" to carpetaDriveRuta,
        "filtro" to filtroAlbum.id,
        "bandeja" to Json.escribe(fotosBandeja.map { it.aMapa() }),
        "creado" to creadoEn,
        "act" to actualizadoEn,
        "arch" to archivado,
    )

    companion object {
        fun desdeCamposCuenta(id: String, m: Map<String, Any?>): Album {
            val bandejaList = runCatching { Json.lee(m["bandeja"].comoTexto()) }.getOrNull().comoLista()
                .map { CapaFoto.desdeMapa(it.comoMapa()) }
            return Album(
                id = id,
                titulo = m["titulo"].comoTexto().ifBlank { "Sin título" },
                subtitulo = m["sub"].comoTexto(),
                lugar = m["lugar"].comoTexto(),
                fechaTexto = m["fecha"].comoTexto(),
                tipo = TipoAlbum.de(m["tipo"].comoTexto()),
                formato = FormatoAlbum.de(m["formato"].comoTexto()),
                portadaDriveId = m["portadaGd"].comoTexto(),
                portadaLocal = m["portadaLoc"].comoTexto(),
                portadaFam = m["portadaFam"].comoTexto(),
                encuadrePortada = EncuadreFoto(
                    zoom = ((m["pz"] as? Number)?.toFloat() ?: 1f).coerceIn(EncuadreFoto.ZOOM_MIN, EncuadreFoto.ZOOM_MAX),
                    cx = ((m["pcx"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f),
                    cy = ((m["pcy"] as? Number)?.toFloat() ?: 0.5f).coerceIn(0f, 1f),
                ),
                carpetaDriveId = m["dirGd"].comoTexto(),
                carpetaDriveRuta = m["dirRuta"].comoTexto(),
                filtroAlbum = FiltroFoto.de(m["filtro"].comoTexto()),
                fotosBandeja = bandejaList,
                creadoEn = m["creado"].comoLong(),
                actualizadoEn = m["act"].comoLong(),
                archivado = m["arch"].comoBool(),
            )
        }
    }
}
