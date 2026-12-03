package com.gonzalo.cian

import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.nucleo.Coleccion
import java.util.UUID

/**
 * Repositorio sincronizado con la cuenta de La Familia (`:nucleo` + `:familia`).
 * Colecciones usadas:
 *  - `albumes`: ficha de cada álbum (título, tipo, formato, carpeta de Drive, portada).
 *  - `album_paginas`: cada página con su disposición, fondo, fotos, pegatinas y textos.
 *  - `altair_config`: carpeta raíz de Google Drive elegida para Altair y preferencias sincronizadas.
 */
object RepositorioAltair {
    private val colAlbumes: Coleccion get() = LaFamilia.coleccion("albumes")
    private val colPaginas: Coleccion get() = LaFamilia.coleccion("album_paginas")
    private val colConfig: Coleccion get() = LaFamilia.coleccion("altair_config")

    fun albumes(): List<Album> =
        colAlbumes.vivos()
            .map { Album.desdeCamposCuenta(it.ref, it.campos) }
            .filter { !it.archivado }
            .sortedByDescending { it.actualizadoEn }

    fun album(id: String): Album? =
        colAlbumes.nodo(id)?.takeIf { !it.borrado }?.let { Album.desdeCamposCuenta(it.ref, it.campos) }

    fun paginasDe(albumId: String): List<PaginaAlbum> =
        colPaginas.vivos()
            .map { PaginaAlbum.desdeCamposCuenta(it.ref, it.campos) }
            .filter { it.albumId == albumId }
            .sortedBy { it.orden }

    fun pagina(id: String): PaginaAlbum? =
        colPaginas.nodo(id)?.takeIf { !it.borrado }?.let { PaginaAlbum.desdeCamposCuenta(it.ref, it.campos) }

    fun creaAlbum(
        titulo: String,
        lugar: String,
        fechaTexto: String,
        tipo: TipoAlbum,
        formato: FormatoAlbum,
        carpetaDriveId: String = "",
        carpetaDriveRuta: String = "",
    ): Album {
        val id = "alb_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val ahora = System.currentTimeMillis()
        val album = Album(
            id = id,
            titulo = titulo.trim().ifBlank { "Álbum sin título" },
            lugar = lugar.trim(),
            fechaTexto = fechaTexto.trim(),
            tipo = tipo,
            formato = formato,
            carpetaDriveId = carpetaDriveId,
            carpetaDriveRuta = carpetaDriveRuta,
            creadoEn = ahora,
            actualizadoEn = ahora,
        )
        colAlbumes.pon(album.id, album.aCamposCuenta())
        // Crear página 1 de portada automáticamente
        creaPagina(
            albumId = album.id,
            orden = 0,
            titulo = album.titulo.uppercase(),
            pie = listOf(album.lugar, album.fechaTexto).filter { it.isNotBlank() }.joinToString(" · "),
            disposicion = DisposicionPagina.PORTADA_EDITORIAL,
        )
        return album
    }

    fun guardaAlbum(album: Album) {
        val act = album.copy(actualizadoEn = System.currentTimeMillis())
        colAlbumes.pon(act.id, act.aCamposCuenta())
    }

    fun borraAlbum(albumId: String) {
        paginasDe(albumId).forEach { colPaginas.borra(it.id) }
        colAlbumes.borra(albumId)
    }

    fun creaPagina(
        albumId: String,
        orden: Int = paginasDe(albumId).size,
        titulo: String = "",
        pie: String = "",
        disposicion: DisposicionPagina = DisposicionPagina.COLLAGE_REVISTA_4,
        fondo: FondoPapel = FondoPapel.LINO,
        marco: MarcoFoto = MarcoFoto.PASPARTU,
    ): PaginaAlbum {
        val id = "pag_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val pag = PaginaAlbum(
            id = id,
            albumId = albumId,
            orden = orden,
            titulo = titulo,
            pie = pie,
            disposicion = disposicion,
            fondo = fondo,
            marcoPorDefecto = marco,
            actualizadaEn = System.currentTimeMillis(),
        )
        colPaginas.pon(pag.id, pag.aCamposCuenta())
        album(albumId)?.let { guardaAlbum(it) }
        return pag
    }

    fun guardaPagina(pagina: PaginaAlbum) {
        val act = pagina.copy(actualizadaEn = System.currentTimeMillis())
        colPaginas.pon(act.id, act.aCamposCuenta())
        album(pagina.albumId)?.let { alb ->
            // Si el álbum no tiene portada todavía y esta página tiene foto, usar la primera foto como portada
            val primeraFoto = act.fotos.firstOrNull()
            val nuevoAlb = if (alb.portadaDriveId.isBlank() && alb.portadaLocal.isBlank() && primeraFoto != null) {
                alb.copy(portadaDriveId = primeraFoto.driveId, portadaLocal = primeraFoto.rutaLocal)
            } else alb
            guardaAlbum(nuevoAlb)
        }
    }

    fun duplicaPagina(pagina: PaginaAlbum): PaginaAlbum {
        val nueva = pagina.copy(
            id = "pag_" + UUID.randomUUID().toString().replace("-", "").take(10),
            orden = paginasDe(pagina.albumId).size,
            actualizadaEn = System.currentTimeMillis(),
        )
        colPaginas.pon(nueva.id, nueva.aCamposCuenta())
        return nueva
    }

    fun borraPagina(paginaId: String) {
        colPaginas.borra(paginaId)
    }

    // --- Configuración sincronizada de Google Drive para Altair ---

    fun carpetaRaizDriveId(): String = colConfig.nodo("drive")?.texto("carpetaId").orEmpty()
    fun carpetaRaizDriveNombre(): String = colConfig.nodo("drive")?.texto("carpetaNombre").orEmpty().ifBlank { "Familia/Altair" }
    fun subidaAutomaticaActiva(): Boolean {
        val n = colConfig.nodo("drive") ?: return true
        return if (n["autoSubida"] == null) true else n.si("autoSubida")
    }

    fun guardaCarpetaRaizDrive(id: String, nombre: String) {
        colConfig.pon("drive", mapOf("carpetaId" to id, "carpetaNombre" to nombre))
    }

    fun ponSubidaAutomatica(activa: Boolean) {
        colConfig.pon("drive", mapOf("autoSubida" to activa))
    }

    fun totalFotosEnAlbumes(): Int =
        colPaginas.vivos().sumOf { PaginaAlbum.desdeCamposCuenta(it.ref, it.campos).fotos.size }
}
