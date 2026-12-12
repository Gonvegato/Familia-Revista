package com.gonzalo.cian

import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.nucleo.Coleccion
import com.gonzalo.familia.nucleo.Json
import com.gonzalo.familia.nucleo.comoLista
import com.gonzalo.familia.nucleo.comoMapa
import com.gonzalo.familia.nucleo.comoTexto
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

enum class OrdenAlbum(val id: String, val etiqueta: String) {
    RECIENTES("recientes", "Recientes"),
    FECHA("fecha", "Creación"),
    AZ("az", "A–Z"),
    FOTOS("fotos", "Más fotos");

    companion object {
        fun de(id: String): OrdenAlbum = entries.firstOrNull { it.id == id } ?: RECIENTES
    }
}

data class CarpetaCacheDrive(val id: String, val nombre: String, val ruta: String)

data class ResultadoBusquedaAlbum(
    val album: Album,
    val paginaId: String? = null,
    val detalleCoincidencia: String = "",
)

data class RecuerdoAlbum(
    val album: Album,
    val paginaId: String? = null,
    val foto: CapaFoto? = null,
    val anio: Int,
    val aniosAtras: Int,
    val esExactoHoy: Boolean,
    val etiqueta: String,
)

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
            portadaFam = primera?.famHash.orEmpty(),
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
        f.famHash.isNotBlank() -> "fam:${f.famHash}"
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
            val nuevoAlb = if (alb.portadaDriveId.isBlank() && alb.portadaLocal.isBlank() && alb.portadaFam.isBlank() && primeraFoto != null) {
                alb.copy(portadaDriveId = primeraFoto.driveId, portadaLocal = primeraFoto.rutaLocal, portadaFam = primeraFoto.famHash)
            } else if (alb.portadaFam.isBlank() && primeraFoto != null && primeraFoto.famHash.isNotBlank() &&
                (alb.portadaDriveId == primeraFoto.driveId || alb.portadaLocal == primeraFoto.rutaLocal)
            ) {
                alb.copy(portadaFam = primeraFoto.famHash)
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

    fun albumesArchivados(): List<Album> =
        colAlbumes.vivos()
            .map { Album.desdeCamposCuenta(it.ref, it.campos) }
            .filter { it.archivado }
            .sortedByDescending { it.actualizadoEn }

    fun archivaAlbum(albumId: String, archivar: Boolean = true): Album? {
        val alb = album(albumId) ?: return null
        val act = alb.copy(archivado = archivar, actualizadoEn = System.currentTimeMillis())
        colAlbumes.pon(act.id, act.aCamposCuenta())
        return act
    }

    fun reordenarListaPaginas(lista: List<PaginaAlbum>, desdeIdx: Int, hastaIdx: Int): List<PaginaAlbum> {
        if (desdeIdx !in lista.indices) return lista
        val destino = hastaIdx.coerceIn(0, lista.lastIndex)
        if (destino == desdeIdx) return lista
        val mutable = lista.toMutableList()
        val item = mutable.removeAt(desdeIdx)
        mutable.add(destino, item)
        val ahora = System.currentTimeMillis()
        return mutable.mapIndexed { i, p ->
            if (p.orden == i) p else p.copy(orden = i, actualizadaEn = ahora)
        }
    }

    fun muevePaginaA(albumId: String, desdeIdx: Int, hastaIdx: Int) {
        val originales = paginasDe(albumId)
        val reordenadas = reordenarListaPaginas(originales, desdeIdx, hastaIdx)
        if (reordenadas == originales) return
        reordenadas.forEachIndexed { i, p ->
            if (originales.getOrNull(i) != p) {
                colPaginas.pon(p.id, p.aCamposCuenta())
            }
        }
        album(albumId)?.let { guardaAlbum(it) }
    }

    private fun normalizaTextoBusqueda(texto: String): String {
        if (texto.isBlank()) return ""
        val sinDiacriticos = Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return sinDiacriticos.lowercase(Locale.ROOT).trim()
    }

    fun buscarEnLista(
        consulta: String,
        albumesLista: List<Album>,
        paginasPorAlbum: Map<String, List<PaginaAlbum>>,
    ): List<ResultadoBusquedaAlbum> {
        val q = normalizaTextoBusqueda(consulta)
        if (q.isBlank()) return emptyList()
        val resultados = ArrayList<ResultadoBusquedaAlbum>()
        for (alb in albumesLista) {
            if (alb.archivado) continue
            val camposAlbum = listOf(
                alb.titulo to "",
                alb.subtitulo to "Subtítulo: ${alb.subtitulo}",
                alb.lugar to "Lugar: ${alb.lugar}",
                alb.fechaTexto to "Fecha: ${alb.fechaTexto}",
                alb.tipo.nombre to "Tipo: ${alb.tipo.nombre}",
            )
            val matchAlb = camposAlbum.firstOrNull { (valor, _) ->
                normalizaTextoBusqueda(valor).contains(q)
            }
            if (matchAlb != null) {
                val detalle = matchAlb.second.ifBlank {
                    listOf(alb.lugar, alb.fechaTexto).filter { it.isNotBlank() }.joinToString(" · ")
                }
                resultados += ResultadoBusquedaAlbum(alb, paginaId = null, detalleCoincidencia = detalle)
                continue
            }

            val pags = paginasPorAlbum[alb.id].orEmpty()
            var hallado: ResultadoBusquedaAlbum? = null
            for (p in pags) {
                val num = "Pág. ${p.orden + 1}"
                when {
                    normalizaTextoBusqueda(p.titulo).contains(q) ->
                        hallado = ResultadoBusquedaAlbum(alb, p.id, "$num · «${p.titulo}»")
                    normalizaTextoBusqueda(p.pie).contains(q) ->
                        hallado = ResultadoBusquedaAlbum(alb, p.id, "$num · «${p.pie.take(42)}»")
                    p.textos.any { normalizaTextoBusqueda(it.texto).contains(q) } -> {
                        val txt = p.textos.first { normalizaTextoBusqueda(it.texto).contains(q) }.texto
                        hallado = ResultadoBusquedaAlbum(alb, p.id, "$num · nota «${txt.take(36)}»")
                    }
                    p.decoraciones.any { normalizaTextoBusqueda(it.texto).contains(q) } -> {
                        val dec = p.decoraciones.first { normalizaTextoBusqueda(it.texto).contains(q) }.texto
                        hallado = ResultadoBusquedaAlbum(alb, p.id, "$num · etiqueta «${dec.take(36)}»")
                    }
                    p.paradasRuta.any {
                        normalizaTextoBusqueda(it.nombre).contains(q) || normalizaTextoBusqueda(it.fecha).contains(q)
                    } -> {
                        val st = p.paradasRuta.first {
                            normalizaTextoBusqueda(it.nombre).contains(q) || normalizaTextoBusqueda(it.fecha).contains(q)
                        }
                        hallado = ResultadoBusquedaAlbum(alb, p.id, "$num · ruta ${st.nombre}")
                    }
                    p.fotos.any {
                        normalizaTextoBusqueda(it.nombreArchivo).contains(q) ||
                            normalizaTextoBusqueda(it.selloFechaTexto).contains(q)
                    } -> {
                        val f = p.fotos.first {
                            normalizaTextoBusqueda(it.nombreArchivo).contains(q) ||
                                normalizaTextoBusqueda(it.selloFechaTexto).contains(q)
                        }
                        val nombre = f.selloFechaTexto.ifBlank { f.nombreArchivo }
                        hallado = ResultadoBusquedaAlbum(alb, p.id, "$num · foto $nombre")
                    }
                }
                if (hallado != null) break
            }
            if (hallado != null) resultados += hallado
        }
        return resultados
    }

    fun buscar(consulta: String): List<ResultadoBusquedaAlbum> {
        val lista = albumes()
        val pags = lista.associate { it.id to paginasDe(it.id) }
        return buscarEnLista(consulta, lista, pags)
    }

    fun recuerdosEnLista(
        albumesLista: List<Album>,
        paginasPorAlbum: Map<String, List<PaginaAlbum>>,
        hoy: LocalDate = LocalDate.now(),
        zona: ZoneId = ZoneId.systemDefault(),
    ): List<RecuerdoAlbum> {
        val exactos = ArrayList<RecuerdoAlbum>()
        for (alb in albumesLista) {
            if (alb.archivado) continue
            val pags = paginasPorAlbum[alb.id].orEmpty()
            var mejorRecuerdo: RecuerdoAlbum? = null

            for (p in pags) {
                for (f in p.fotos) {
                    if (f.fechaExifMs <= 0L) continue
                    val fecha = Instant.ofEpochMilli(f.fechaExifMs).atZone(zona).toLocalDate()
                    if (fecha.year < hoy.year && fecha.month == hoy.month && fecha.dayOfMonth == hoy.dayOfMonth) {
                        val atras = hoy.year - fecha.year
                        val etiq = if (atras == 1) "TAL DÍA COMO HOY · HACE 1 AÑO" else "TAL DÍA COMO HOY · HACE $atras AÑOS"
                        mejorRecuerdo = RecuerdoAlbum(
                            album = alb,
                            paginaId = p.id,
                            foto = f,
                            anio = fecha.year,
                            aniosAtras = atras,
                            esExactoHoy = true,
                            etiqueta = etiq,
                        )
                        break
                    }
                }
                if (mejorRecuerdo != null) break
            }

            if (mejorRecuerdo == null) {
                val fBandeja = alb.fotosBandeja.firstOrNull { f ->
                    if (f.fechaExifMs <= 0L) false
                    else {
                        val fecha = Instant.ofEpochMilli(f.fechaExifMs).atZone(zona).toLocalDate()
                        fecha.year < hoy.year && fecha.month == hoy.month && fecha.dayOfMonth == hoy.dayOfMonth
                    }
                }
                if (fBandeja != null) {
                    val fecha = Instant.ofEpochMilli(fBandeja.fechaExifMs).atZone(zona).toLocalDate()
                    val atras = hoy.year - fecha.year
                    val etiq = if (atras == 1) "TAL DÍA COMO HOY · HACE 1 AÑO" else "TAL DÍA COMO HOY · HACE $atras AÑOS"
                    mejorRecuerdo = RecuerdoAlbum(
                        album = alb,
                        paginaId = null,
                        foto = fBandeja,
                        anio = fecha.year,
                        aniosAtras = atras,
                        esExactoHoy = true,
                        etiqueta = etiq,
                    )
                }
            }

            if (mejorRecuerdo == null && alb.creadoEn > 0L) {
                val fechaCre = Instant.ofEpochMilli(alb.creadoEn).atZone(zona).toLocalDate()
                if (fechaCre.year < hoy.year && fechaCre.month == hoy.month && fechaCre.dayOfMonth == hoy.dayOfMonth) {
                    val atras = hoy.year - fechaCre.year
                    val etiq = if (atras == 1) "TAL DÍA COMO HOY · HACE 1 AÑO" else "TAL DÍA COMO HOY · HACE $atras AÑOS"
                    mejorRecuerdo = RecuerdoAlbum(
                        album = alb,
                        paginaId = pags.firstOrNull()?.id,
                        foto = pags.firstOrNull()?.fotos?.firstOrNull() ?: alb.fotosBandeja.firstOrNull(),
                        anio = fechaCre.year,
                        aniosAtras = atras,
                        esExactoHoy = true,
                        etiqueta = etiq,
                    )
                }
            }

            if (mejorRecuerdo != null) exactos += mejorRecuerdo
        }
        return exactos.sortedBy { it.aniosAtras }
    }

    fun recuerdosParaHoy(hoy: LocalDate = LocalDate.now(), zona: ZoneId = ZoneId.systemDefault()): List<RecuerdoAlbum> {
        val lista = albumes()
        val pags = lista.associate { it.id to paginasDe(it.id) }
        return recuerdosEnLista(lista, pags, hoy, zona)
    }

    fun ordenarAlbumes(
        lista: List<Album>,
        orden: OrdenAlbum,
        paginasPorAlbum: Map<String, List<PaginaAlbum>> = emptyMap(),
    ): List<Album> = when (orden) {
        OrdenAlbum.RECIENTES -> lista.sortedByDescending { it.actualizadoEn }
        OrdenAlbum.FECHA -> lista.sortedByDescending { it.creadoEn }
        OrdenAlbum.AZ -> lista.sortedWith(compareBy({ normalizaTextoBusqueda(it.titulo) }, { -it.actualizadoEn }))
        OrdenAlbum.FOTOS -> lista.sortedByDescending { alb ->
            val nPags = paginasPorAlbum[alb.id]?.sumOf { it.fotos.size }
                ?: paginasDe(alb.id).sumOf { it.fotos.size }
            maxOf(nPags, alb.fotosBandeja.size)
        }
    }

    fun diaPrincipalAlbum(albumId: String, zona: ZoneId = ZoneId.systemDefault()): Long? {
        val alb = album(albumId) ?: return null
        val pags = paginasDe(albumId)
        val ts = (pags.flatMap { it.fotos } + alb.fotosBandeja)
            .map { it.fechaExifMs }
            .filter { it > 0L }
            .minOrNull()
            ?: alb.creadoEn.takeIf { it > 0L }
            ?: return null
        return Instant.ofEpochMilli(ts).atZone(zona).toLocalDate().toEpochDay()
    }

    fun cronicaMarkdownDesde(album: Album, paginas: List<PaginaAlbum>): String = buildString {
        appendLine("# ${album.titulo}")
        if (album.subtitulo.isNotBlank()) appendLine("*${album.subtitulo}*")
        val meta = listOf(album.lugar, album.fechaTexto).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) appendLine(meta)
        val paradas = paginas.flatMap { it.paradasRuta }
        if (paradas.isNotEmpty()) {
            val km = distanciaTotalKm(paradas)
            val rutaTxt = paradas.joinToString(" → ") { it.nombre }
            appendLine()
            append("Ruta: $rutaTxt")
            if (km > 0) append(" ($km km)")
            appendLine()
        }
        paginas.forEachIndexed { idx, p ->
            val notas = p.textos.map { it.texto.trim() }.filter { it.isNotBlank() }
            if (p.titulo.isBlank() && p.pie.isBlank() && notas.isEmpty()) return@forEachIndexed
            appendLine()
            val tit = p.titulo.ifBlank { "Página ${idx + 1}" }
            appendLine("## ${idx + 1}. $tit")
            if (p.pie.isNotBlank()) appendLine(p.pie)
            notas.forEach { n -> appendLine("- $n") }
        }
    }.trim()

    fun cronicaMarkdown(albumId: String): String {
        val alb = album(albumId) ?: return ""
        return cronicaMarkdownDesde(alb, paginasDe(albumId))
    }

    fun duplicaAlbum(albumId: String): Album? {
        val orig = album(albumId) ?: return null
        val nuevoId = "alb_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val ahora = System.currentTimeMillis()
        val copia = orig.copy(
            id = nuevoId,
            titulo = "${orig.titulo} (copia)",
            creadoEn = ahora,
            actualizadoEn = ahora,
            archivado = false,
        )
        colAlbumes.pon(copia.id, copia.aCamposCuenta())
        paginasDe(albumId).forEachIndexed { idx, pag ->
            val pId = "pag_" + UUID.randomUUID().toString().replace("-", "").take(10)
            val pCopia = pag.copy(id = pId, albumId = nuevoId, orden = idx, actualizadaEn = ahora)
            colPaginas.pon(pCopia.id, pCopia.aCamposCuenta())
        }
        return copia
    }

    fun aplicarEstiloGlobalAlbum(
        albumId: String,
        nuevoFondo: FondoPapel? = null,
        nuevoMarco: MarcoFoto? = null,
    ): List<PaginaAlbum> {
        val previas = paginasDe(albumId)
        val ahora = System.currentTimeMillis()
        previas.forEach { p ->
            val p2 = p.copy(
                fondo = nuevoFondo ?: p.fondo,
                marcoPorDefecto = nuevoMarco ?: p.marcoPorDefecto,
                fotos = if (nuevoMarco != null) p.fotos.map { it.copy(marco = "") } else p.fotos,
                actualizadaEn = ahora,
            )
            colPaginas.pon(p2.id, p2.aCamposCuenta())
        }
        album(albumId)?.let { guardaAlbum(it) }
        return previas
    }

    fun sugerirPieExifPagina(
        pagina: PaginaAlbum,
        paradasAlbum: List<ParadaRuta> = emptyList(),
        zona: ZoneId = ZoneId.systemDefault(),
    ): String {
        val fotos = pagina.fotos
        if (fotos.isEmpty()) return ""
        val fechas = fotos.mapNotNull { f ->
            if (f.fechaExifMs <= 0L) null
            else Instant.ofEpochMilli(f.fechaExifMs).atZone(zona).toLocalDate()
        }.distinct().sorted()
        val es = Locale("es", "ES")
        val fmtLargo = DateTimeFormatter.ofPattern("d MMM yyyy", es)
        val fmtCorto = DateTimeFormatter.ofPattern("d MMM", es)
        val fechaTxt = when {
            fechas.isEmpty() -> ""
            fechas.size == 1 -> fechas.first().format(fmtLargo)
            fechas.first().month == fechas.last().month && fechas.first().year == fechas.last().year ->
                "${fechas.first().dayOfMonth}–${fechas.last().format(fmtLargo)}"
            fechas.first().year == fechas.last().year ->
                "${fechas.first().format(fmtCorto)} – ${fechas.last().format(fmtLargo)}"
            else -> "${fechas.first().format(fmtLargo)} – ${fechas.last().format(fmtLargo)}"
        }
        val etapas = (pagina.paradasRuta + paradasAlbum).distinctBy { it.nombre }
        val fotoGps = fotos.firstOrNull { it.tieneGps }
        val etapaTxt = if (fotoGps != null) {
            etapas.filter { it.tieneCoords }
                .minByOrNull { distanciaKm(fotoGps.lat.toDouble(), fotoGps.lon.toDouble(), it.lat.toDouble(), it.lon.toDouble()) }
                ?.takeIf { distanciaKm(fotoGps.lat.toDouble(), fotoGps.lon.toDouble(), it.lat.toDouble(), it.lon.toDouble()) <= 15.0 }
                ?.nombre.orEmpty()
        } else ""
        return listOf(etapaTxt, fechaTxt).filter { it.isNotBlank() }.joinToString(" · ")
    }
}
