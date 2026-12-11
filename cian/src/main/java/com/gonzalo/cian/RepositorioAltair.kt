package com.gonzalo.cian

import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.nucleo.Coleccion
import com.gonzalo.familia.nucleo.Json
import com.gonzalo.familia.nucleo.comoLista
import com.gonzalo.familia.nucleo.comoMapa
import com.gonzalo.familia.nucleo.comoTexto
import java.util.UUID

data class CarpetaCacheDrive(val id: String, val nombre: String, val ruta: String)

/**
 * Repositorio sincronizado con la cuenta de La Familia (`:nucleo` + `:familia`).
 * Colecciones usadas:
 *  - `albumes`: ficha de cada álbum (título, tipo, formato, carpeta de Drive, portada y encuadre).
 *  - `album_paginas`: cada página con su disposición, fondo, fotos (con su encuadre), pegatinas y textos.
 *  - `altair_config`: carpeta raíz de Drive, carpetas con caché de miniaturas y preferencias de álbumes/PDF.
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
        formato: FormatoAlbum = formatoDefecto(),
        carpetaDriveId: String = "",
        carpetaDriveRuta: String = "",
        fotosBandeja: List<CapaFoto> = emptyList(),
    ): Album {
        val id = "alb_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val ahora = System.currentTimeMillis()
        val primera = fotosBandeja.firstOrNull()
        val album = Album(
            id = id,
            titulo = titulo.trim().ifBlank { "Álbum sin título" },
            lugar = lugar.trim(),
            fechaTexto = fechaTexto.trim(),
            tipo = tipo,
            formato = formato,
            portadaDriveId = primera?.driveId.orEmpty(),
            portadaLocal = primera?.rutaLocal.orEmpty(),
            carpetaDriveId = carpetaDriveId,
            carpetaDriveRuta = carpetaDriveRuta,
            fotosBandeja = fotosBandeja,
            creadoEn = ahora,
            actualizadoEn = ahora,
        )
        colAlbumes.pon(album.id, album.aCamposCuenta())
        creaPagina(
            albumId = album.id,
            orden = 0,
            titulo = album.titulo.uppercase(),
            pie = listOf(album.lugar, album.fechaTexto).filter { it.isNotBlank() }.joinToString(" · "),
            disposicion = DisposicionPagina.PORTADA_EDITORIAL,
            marco = marcoDefecto(),
        )
        return album
    }

    fun anadirFotosABandeja(albumId: String, nuevas: List<CapaFoto>): Album? {
        val alb = album(albumId) ?: return null
        if (nuevas.isEmpty()) return alb
        val existentes = alb.fotosBandeja
        val claves = existentes.map { claveFoto(it) }.toMutableSet()
        val combinadas = ArrayList(existentes)
        for (f in nuevas) {
            val k = claveFoto(f)
            if (k.isNotBlank() && claves.add(k)) {
                combinadas += f
            }
        }
        val act = alb.copy(fotosBandeja = combinadas)
        guardaAlbum(act)
        return act
    }

    private fun claveFoto(f: CapaFoto): String = when {
        f.driveId.isNotBlank() -> "gd:${f.driveId}"
        f.rutaLocal.isNotBlank() -> "loc:${f.rutaLocal}"
        else -> "id:${f.id}"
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
        marco: MarcoFoto = marcoDefecto(),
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
            val primeraFoto = act.fotos.firstOrNull()
            val nuevoAlb = if (alb.portadaDriveId.isBlank() && alb.portadaLocal.isBlank() && primeraFoto != null) {
                alb.copy(portadaDriveId = primeraFoto.driveId, portadaLocal = primeraFoto.rutaLocal)
            } else alb
            guardaAlbum(nuevoAlb)
        }
    }

    fun reordenaPagina(albumId: String, paginaId: String, delta: Int) {
        val lista = paginasDe(albumId).toMutableList()
        val idx = lista.indexOfFirst { it.id == paginaId }
        if (idx < 0) return
        val destino = (idx + delta).coerceIn(0, lista.lastIndex)
        if (destino == idx) return
        val item = lista.removeAt(idx)
        lista.add(destino, item)
        val ahora = System.currentTimeMillis()
        lista.forEachIndexed { i, p ->
            if (p.orden != i) {
                colPaginas.pon(p.id, p.copy(orden = i, actualizadaEn = ahora).aCamposCuenta())
            }
        }
        album(albumId)?.let { guardaAlbum(it) }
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
        val p = pagina(paginaId) ?: return
        colPaginas.borra(paginaId)
        paginasDe(p.albumId).forEachIndexed { i, rest ->
            if (rest.orden != i) colPaginas.pon(rest.id, rest.copy(orden = i).aCamposCuenta())
        }
    }

    // --- Configuración sincronizada de Google Drive y caché de miniaturas ---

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

    fun cacheMiniaturasAuto(): Boolean {
        val n = colConfig.nodo("drive") ?: return true
        return if (n["cacheAuto"] == null) true else n.si("cacheAuto")
    }

    fun ponCacheMiniaturasAuto(activa: Boolean) {
        colConfig.pon("drive", mapOf("cacheAuto" to activa))
    }

    fun carpetasCacheDrive(): List<CarpetaCacheDrive> {
        val raw = colConfig.nodo("drive")?.texto("cacheDirs").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching { Json.lee(raw) }.getOrNull().comoLista().mapNotNull { item ->
            val m = item.comoMapa()
            val id = m["id"].comoTexto()
            val nombre = m["n"].comoTexto()
            val ruta = m["r"].comoTexto().ifBlank { nombre }
            if (id.isBlank()) null else CarpetaCacheDrive(id, nombre.ifBlank { ruta }, ruta)
        }
    }

    fun anadeCarpetaCacheDrive(c: CarpetaCacheDrive) {
        if (c.id.isBlank()) return
        val actuales = carpetasCacheDrive().filterNot { it.id == c.id } + c
        guardaCarpetasCacheDrive(actuales)
    }

    fun quitaCarpetaCacheDrive(id: String) {
        guardaCarpetasCacheDrive(carpetasCacheDrive().filterNot { it.id == id })
    }

    private fun guardaCarpetasCacheDrive(lista: List<CarpetaCacheDrive>) {
        val raw = Json.escribe(lista.map { mapOf("id" to it.id, "n" to it.nombre, "r" to it.ruta) })
        colConfig.pon("drive", mapOf("cacheDirs" to raw))
    }

    // --- Preferencias sincronizadas de álbumes y PDF por defecto ---

    fun formatoDefecto(): FormatoAlbum =
        FormatoAlbum.de(colConfig.nodo("preferencias")?.texto("formato").orEmpty())

    fun ponFormatoDefecto(f: FormatoAlbum) {
        colConfig.pon("preferencias", mapOf("formato" to f.id))
    }

    fun marcoDefecto(): MarcoFoto =
        MarcoFoto.de(colConfig.nodo("preferencias")?.texto("marco").orEmpty())

    fun ponMarcoDefecto(m: MarcoFoto) {
        colConfig.pon("preferencias", mapOf("marco" to m.id))
    }

    fun pdfAltaCalidadDefecto(): Boolean {
        val n = colConfig.nodo("preferencias") ?: return true
        return if (n["pdfAlta"] == null) true else n.si("pdfAlta")
    }

    fun ponPdfAltaCalidadDefecto(alta: Boolean) {
        colConfig.pon("preferencias", mapOf("pdfAlta" to alta))
    }

    fun pdfGuardarDriveDefecto(): Boolean {
        val n = colConfig.nodo("preferencias") ?: return true
        return if (n["pdfDrive"] == null) true else n.si("pdfDrive")
    }

    fun ponPdfGuardarDriveDefecto(guardar: Boolean) {
        colConfig.pon("preferencias", mapOf("pdfDrive" to guardar))
    }

    fun totalFotosEnAlbumes(): Int =
        colPaginas.vivos().sumOf { PaginaAlbum.desdeCamposCuenta(it.ref, it.campos).fotos.size }
}
