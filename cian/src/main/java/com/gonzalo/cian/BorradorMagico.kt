package com.gonzalo.cian

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.LaFamilia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * «Borrador Mágico» de álbumes (estilo Journi Print / Popsa):
 * ordena cronológicamente por fecha EXIF, agrupa por días, elige plantillas entre las 49 disponibles
 * adaptándose a fotos verticales/apaisadas y genera automáticamente un Mapa de Ruta si detecta paradas GPS.
 */

data class FotoCandidataBorrador(
    val capa: CapaFoto,
    val fechaMs: Long = capa.fechaExifMs,
    val ancho: Int = 4,
    val alto: Int = 3,
) {
    val esVertical: Boolean get() = alto > ancho * 1.05f
    val esApaisada: Boolean get() = ancho > alto * 1.05f
}

private fun eligeDisposicionPorGrupo(
    grupo: List<FotoCandidataBorrador>,
    esPortada: Boolean,
    anterior: DisposicionPagina?,
): DisposicionPagina {
    if (esPortada && grupo.size == 1) return DisposicionPagina.PORTADA_EDITORIAL
    val nVert = grupo.count { it.esVertical }
    val nHoriz = grupo.count { it.esApaisada }

    val candidatas = when (grupo.size) {
        1 -> if (nHoriz > 0) {
            listOf(DisposicionPagina.UNA_FOTO_CRONICA, DisposicionPagina.PANORAMICA_CINE, DisposicionPagina.A_SANGRE)
        } else {
            listOf(DisposicionPagina.PORTADA_EDITORIAL, DisposicionPagina.PASPARTU_MUSEO, DisposicionPagina.POLAROID_UNICA)
        }
        2 -> when {
            nVert == 2 -> listOf(DisposicionPagina.DOS_VERTICALES, DisposicionPagina.DOBLE_POLAROID, DisposicionPagina.LIENZO_LIBRE)
            nHoriz == 2 -> listOf(DisposicionPagina.DOS_HORIZONTALES, DisposicionPagina.DOBLE_A_SANGRE, DisposicionPagina.DIAGONAL_DOS)
            else -> listOf(DisposicionPagina.ASIMETRICO_DOS, DisposicionPagina.GRANDE_Y_DETALLE, DisposicionPagina.SCRAP_SUPERPUESTO)
        }
        3 -> if (nVert >= 2) {
            listOf(DisposicionPagina.TRIPTICO_VERTICAL, DisposicionPagina.COLLAGE_REVISTA_3, DisposicionPagina.COLLAGE_3_DERECHA)
        } else {
            listOf(DisposicionPagina.CABECERA_Y_DOS, DisposicionPagina.DOS_Y_FALDON, DisposicionPagina.COLLAGE_REVISTA_3)
        }
        4 -> listOf(DisposicionPagina.COLLAGE_REVISTA_4, DisposicionPagina.CUADRICULA_2X2, DisposicionPagina.HERO_Y_TRES, DisposicionPagina.MOLINETE_4)
        5 -> listOf(DisposicionPagina.REPORTAJE_5, DisposicionPagina.DOS_Y_TRES_5, DisposicionPagina.CRUZ_EDITORIAL_5)
        else -> listOf(DisposicionPagina.MOSAICO_6, DisposicionPagina.REJILLA_2X3)
    }
    return candidatas.firstOrNull { it != anterior } ?: candidatas.first()
}

fun construirPaginasBorrador(
    albumId: String,
    tituloAlbum: String,
    lugarAlbum: String,
    candidatas: List<FotoCandidataBorrador>,
    ordenInicial: Int = 0,
    fondo: FondoPapel = FondoPapel.LINO,
    marco: MarcoFoto = MarcoFoto.PASPARTU,
): List<PaginaAlbum> {
    if (candidatas.isEmpty()) return emptyList()

    val ordenadas = candidatas.sortedWith(
        compareBy<FotoCandidataBorrador> { if (it.fechaMs > 0L) it.fechaMs else Long.MAX_VALUE }
            .thenBy { it.capa.nombreArchivo.lowercase() }
    )

    val paginas = ArrayList<PaginaAlbum>()
    var orden = ordenInicial
    val ahora = System.currentTimeMillis()
    var dispAnterior: DisposicionPagina? = null

    val inicioResto = if (ordenInicial == 0) {
        val primera = ordenadas.first()
        val piePortada = listOf(lugarAlbum, formatearFechaLegible(primera.fechaMs))
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        paginas += PaginaAlbum(
            id = "pag_" + UUID.randomUUID().toString().replace("-", "").take(10),
            albumId = albumId,
            orden = orden++,
            titulo = tituloAlbum.uppercase(),
            pie = piePortada,
            disposicion = DisposicionPagina.PORTADA_EDITORIAL,
            fondo = fondo,
            marcoPorDefecto = marco,
            fotos = listOf(primera.capa.copy(hueco = 0)),
            actualizadaEn = ahora,
        )
        dispAnterior = DisposicionPagina.PORTADA_EDITORIAL

        val paradas = agruparParadasGps(ordenadas.map { it.capa })
        if (paradas.size >= 2) {
            val km = distanciaTotalKm(paradas)
            paginas += PaginaAlbum(
                id = "pag_" + UUID.randomUUID().toString().replace("-", "").take(10),
                albumId = albumId,
                orden = orden++,
                titulo = if (lugarAlbum.isNotBlank()) "RUTA · ${lugarAlbum.uppercase()}" else "ITINERARIO DEL VIAJE",
                pie = if (km > 0) "${paradas.size} etapas · $km km recorridos" else "${paradas.size} paradas del viaje",
                disposicion = DisposicionPagina.MAPA_ITINERARIO,
                fondo = fondo,
                marcoPorDefecto = marco,
                paradasRuta = paradas,
                actualizadaEn = ahora,
            )
            dispAnterior = DisposicionPagina.MAPA_ITINERARIO
        }
        1
    } else {
        0
    }

    val resto = ordenadas.drop(inicioResto)
    if (resto.isEmpty()) return paginas

    val fmtDia = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val gruposDia = ArrayList<Pair<String, MutableList<FotoCandidataBorrador>>>()
    resto.forEach { item ->
        val clave = if (item.fechaMs > 0L) fmtDia.format(Date(item.fechaMs)) else "sin_fecha"
        val ultimo = gruposDia.lastOrNull()
        if (ultimo != null && ultimo.first == clave) {
            ultimo.second += item
        } else {
            gruposDia += clave to mutableListOf(item)
        }
    }

    val ritmo = intArrayOf(3, 2, 4, 1, 6, 2, 3, 5)
    var pasoRitmo = 0

    gruposDia.forEach { (claveDia, fotosDia) ->
        var cursor = 0
        var esPrimeraDelDia = true
        while (cursor < fotosDia.size) {
            val quedan = fotosDia.size - cursor
            val deseado = ritmo[pasoRitmo++ % ritmo.size]
            val tam = when {
                quedan <= 6 && quedan == 5 && deseado > 4 -> 5
                quedan <= 4 -> quedan
                quedan - deseado == 1 && deseado >= 3 -> deseado - 1
                else -> deseado.coerceAtMost(6).coerceAtMost(quedan)
            }
            val sub = fotosDia.subList(cursor, cursor + tam)
            cursor += tam

            val disp = eligeDisposicionPorGrupo(sub, esPortada = false, anterior = dispAnterior)
            dispAnterior = disp

            val capas = sub.mapIndexed { slotIdx, cand ->
                cand.capa.copy(hueco = slotIdx)
            }
            val fechaDia = if (esPrimeraDelDia && claveDia != "sin_fecha") {
                formatearFechaLegible(sub.first().fechaMs)
            } else {
                ""
            }
            esPrimeraDelDia = false

            paginas += PaginaAlbum(
                id = "pag_" + UUID.randomUUID().toString().replace("-", "").take(10),
                albumId = albumId,
                orden = orden++,
                titulo = fechaDia.uppercase(),
                pie = "",
                disposicion = disp,
                fondo = fondo,
                marcoPorDefecto = marco,
                fotos = capas,
                actualizadaEn = ahora,
            )
        }
    }

    return paginas
}

private fun persistePaginasBorrador(
    album: Album,
    nuevas: List<PaginaAlbum>,
    reemplazarVacias: Boolean,
    filtroElegido: FiltroFoto,
): List<PaginaAlbum> {
    if (nuevas.isEmpty()) return emptyList()
    val existentes = RepositorioAltair.paginasDe(album.id)
    val todasVacias = existentes.all { it.fotos.isEmpty() && it.decoraciones.isEmpty() && it.textos.isEmpty() }

    val baseOrden = if (reemplazarVacias && existentes.isNotEmpty()) {
        existentes.filter { it.fotos.isEmpty() && it.decoraciones.isEmpty() && it.textos.isEmpty() }
            .forEach { RepositorioAltair.borraPagina(it.id) }
        val quedan = RepositorioAltair.paginasDe(album.id)
        if (quedan.isEmpty()) 0 else quedan.size
    } else {
        existentes.size
    }

    val primerasCandidatas = nuevas.flatMap { it.fotos }.firstOrNull()
    val usarPortadaNueva = (todasVacias || (album.portadaDriveId.isBlank() && album.portadaFam.isBlank())) && primerasCandidatas != null

    val paginasFinales = if (baseOrden == nuevas.first().orden) {
        nuevas
    } else {
        nuevas.mapIndexed { i, p -> p.copy(orden = baseOrden + i) }
    }

    paginasFinales.forEach { RepositorioAltair.guardaPagina(it) }
    val albAct = album.copy(
        filtroAlbum = filtroElegido,
        portadaDriveId = if (usarPortadaNueva) primerasCandidatas!!.driveId else album.portadaDriveId,
        portadaLocal = if (usarPortadaNueva) primerasCandidatas!!.rutaLocal else album.portadaLocal,
        portadaFam = if (usarPortadaNueva && primerasCandidatas!!.famHash.isNotBlank()) primerasCandidatas.famHash else album.portadaFam,
    )
    RepositorioAltair.guardaAlbum(albAct)
    return paginasFinales
}

suspend fun generarBorradorDesdeCapas(
    ctx: Context,
    album: Album,
    capas: List<CapaFoto>,
    reemplazarVacias: Boolean = true,
    fondo: FondoPapel = FondoPapel.LINO,
    filtroElegido: FiltroFoto = album.filtroAlbum,
    onProgreso: (String) -> Unit = {},
): List<PaginaAlbum> = withContext(Dispatchers.IO) {
    if (capas.isEmpty()) return@withContext emptyList()
    val token = DriveAltair.tokenValido(ctx)
    val candidatas = ArrayList<FotoCandidataBorrador>(capas.size)
    capas.take(48).forEachIndexed { idx, capaBase ->
        withContext(Dispatchers.Main) { onProgreso("Analizando foto ${idx + 1} de ${capas.size}…") }
        val local = DriveAltair.archivoLocalSiExiste(ctx, capaBase)
            ?: capaBase.driveId.takeIf { it.isNotBlank() }?.let { gdId ->
                CacheMiniaturasDrive.miniaturaLocal(ctx, gdId)
                    ?: if (token.isNotBlank()) {
                        CacheMiniaturasDrive.cachearMiniatura(
                            ctx,
                            com.gonzalo.familia.nucleo.GoogleDrive.Archivo(
                                id = gdId,
                                nombre = capaBase.nombreArchivo.ifBlank { "foto.jpg" },
                                carpeta = false,
                                miniatura = capaBase.miniaturaUrl,
                            ),
                            token,
                        )
                    } else null
            }
        val meta = local?.let { leerMetadatosExif(it) } ?: MetadatosExifFoto()
        val famH = capaBase.famHash.ifBlank { DriveAltair.guardarEnFamiliaImg(local) }
        val capaFinal = capaBase.copy(
            famHash = famH,
            fechaExifMs = if (capaBase.fechaExifMs > 0L) capaBase.fechaExifMs else meta.fechaMs,
            tieneGps = capaBase.tieneGps || meta.tieneGps,
            lat = if (capaBase.tieneGps) capaBase.lat else meta.lat,
            lon = if (capaBase.tieneGps) capaBase.lon else meta.lon,
        )
        candidatas += FotoCandidataBorrador(
            capa = capaFinal,
            fechaMs = capaFinal.fechaExifMs,
            ancho = meta.ancho.takeIf { it > 0 } ?: 4,
            alto = meta.alto.takeIf { it > 0 } ?: 3,
        )
    }
    withContext(Dispatchers.Main) { onProgreso("Maquetando páginas automáticamente…") }
    val existenConContenido = RepositorioAltair.paginasDe(album.id)
        .any { it.fotos.isNotEmpty() || it.decoraciones.isNotEmpty() || it.textos.isNotEmpty() }
    val ordenInicial = if (reemplazarVacias && !existenConContenido) 0 else RepositorioAltair.paginasDe(album.id).size
    val construidas = construirPaginasBorrador(
        albumId = album.id,
        tituloAlbum = album.titulo,
        lugarAlbum = album.lugar,
        candidatas = candidatas,
        ordenInicial = ordenInicial,
        fondo = fondo,
        marco = RepositorioAltair.marcoDefecto(),
    )
    withContext(Dispatchers.Main) {
        persistePaginasBorrador(album, construidas, reemplazarVacias, filtroElegido)
    }
}

suspend fun generarBorradorDesdeDrive(
    ctx: Context,
    album: Album,
    carpetaId: String,
    reemplazarVacias: Boolean,
    fondo: FondoPapel,
    filtroElegido: FiltroFoto,
    onProgreso: (String) -> Unit,
): List<PaginaAlbum> = withContext(Dispatchers.IO) {
    withContext(Dispatchers.Main) { onProgreso("Leyendo carpeta de Google Drive…") }
    val archivos = DriveAltair.listarCarpeta(ctx, carpetaId).filter { !it.carpeta }.take(48)
    if (archivos.isEmpty()) error("La carpeta seleccionada no contiene imágenes.")

    CacheMiniaturasDrive.guardaIndiceCache(ctx, carpetaId, archivos)
    val token = DriveAltair.tokenValido(ctx)
    val candidatas = ArrayList<FotoCandidataBorrador>(archivos.size)

    archivos.forEachIndexed { idx, arch ->
        withContext(Dispatchers.Main) { onProgreso("Analizando foto ${idx + 1} de ${archivos.size}…") }
        val local = DriveAltair.archivoLocalSiExiste(ctx, CapaFoto(driveId = arch.id))
            ?: CacheMiniaturasDrive.miniaturaLocal(ctx, arch.id)
            ?: CacheMiniaturasDrive.cachearMiniatura(ctx, arch, token)

        val meta = local?.let { leerMetadatosExif(it) } ?: MetadatosExifFoto()
        val fullLocal = DriveAltair.archivoLocalSiExiste(ctx, CapaFoto(driveId = arch.id))
        val capa = CapaFoto(
            driveId = arch.id,
            nombreArchivo = arch.nombre,
            rutaLocal = fullLocal?.absolutePath.orEmpty(),
            miniaturaUrl = arch.miniatura,
            famHash = DriveAltair.guardarEnFamiliaImg(fullLocal ?: local),
            fechaExifMs = meta.fechaMs,
            tieneGps = meta.tieneGps,
            lat = meta.lat,
            lon = meta.lon,
        )
        candidatas += FotoCandidataBorrador(
            capa = capa,
            fechaMs = meta.fechaMs,
            ancho = meta.ancho.takeIf { it > 0 } ?: 4,
            alto = meta.alto.takeIf { it > 0 } ?: 3,
        )
    }

    withContext(Dispatchers.Main) { onProgreso("Maquetando páginas…") }
    val existenConContenido = RepositorioAltair.paginasDe(album.id)
        .any { it.fotos.isNotEmpty() || it.decoraciones.isNotEmpty() || it.textos.isNotEmpty() }
    val ordenInicial = if (reemplazarVacias && !existenConContenido) 0 else RepositorioAltair.paginasDe(album.id).size

    val construidas = construirPaginasBorrador(
        albumId = album.id,
        tituloAlbum = album.titulo,
        lugarAlbum = album.lugar,
        candidatas = candidatas,
        ordenInicial = ordenInicial,
        fondo = fondo,
        marco = RepositorioAltair.marcoDefecto(),
    )
    withContext(Dispatchers.Main) {
        persistePaginasBorrador(album, construidas, reemplazarVacias, filtroElegido)
    }
}

suspend fun generarBorradorDesdeMovil(
    ctx: Context,
    album: Album,
    uris: List<Uri>,
    reemplazarVacias: Boolean,
    fondo: FondoPapel,
    filtroElegido: FiltroFoto,
    onProgreso: (String) -> Unit,
): List<PaginaAlbum> = withContext(Dispatchers.IO) {
    if (uris.isEmpty()) return@withContext emptyList()
    val candidatas = ArrayList<FotoCandidataBorrador>(uris.size)
    uris.take(48).forEachIndexed { idx, uri ->
        withContext(Dispatchers.Main) { onProgreso("Importando foto ${idx + 1} de ${uris.size}…") }
        val capa = DriveAltair.importarYSubirFotoMovil(ctx, uri, album)
        val local = DriveAltair.archivoLocalSiExiste(ctx, capa)
        val dims = local?.let { medidasFoto(it) } ?: (4 to 3)
        candidatas += FotoCandidataBorrador(
            capa = capa,
            fechaMs = capa.fechaExifMs,
            ancho = dims.first,
            alto = dims.second,
        )
    }
    withContext(Dispatchers.Main) { onProgreso("Maquetando páginas…") }
    val existenConContenido = RepositorioAltair.paginasDe(album.id)
        .any { it.fotos.isNotEmpty() || it.decoraciones.isNotEmpty() || it.textos.isNotEmpty() }
    val ordenInicial = if (reemplazarVacias && !existenConContenido) 0 else RepositorioAltair.paginasDe(album.id).size
    val construidas = construirPaginasBorrador(
        albumId = album.id,
        tituloAlbum = album.titulo,
        lugarAlbum = album.lugar,
        candidatas = candidatas,
        ordenInicial = ordenInicial,
        fondo = fondo,
        marco = RepositorioAltair.marcoDefecto(),
    )
    withContext(Dispatchers.Main) {
        persistePaginasBorrador(album, construidas, reemplazarVacias, filtroElegido)
    }
}

@Composable
fun DialogoBorradorMagico(
    album: Album,
    onElegirCarpetaDrive: ((carpetaId: String, nombre: String) -> Unit) -> Unit,
    onCompletado: (primeraPaginaId: String) -> Unit,
    onCerrar: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios
    val conectado = DriveAltair.disponible(ctx)

    val raizId = remember(cambios) { RepositorioAltair.carpetaRaizDriveId() }
    val raizNombre = remember(cambios) { RepositorioAltair.carpetaRaizDriveNombre().substringAfterLast('/') }
    val carpetasCache = remember(cambios) { RepositorioAltair.carpetasCacheDrive() }

    var fondoElegido by remember { mutableStateOf(FondoPapel.LINO) }
    var filtroElegido by remember { mutableStateOf(album.filtroAlbum) }
    var reemplazarVacias by remember { mutableStateOf(true) }
    var trabajando by remember { mutableStateOf(false) }
    var progreso by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    fun lanzaDesdeDrive(carpetaId: String) {
        scope.launch {
            trabajando = true; error = ""; progreso = "Preparando…"
            runCatching {
                generarBorradorDesdeDrive(ctx, album, carpetaId, reemplazarVacias, fondoElegido, filtroElegido) {
                    progreso = it
                }
            }.onSuccess { generadas ->
                trabajando = false
                if (generadas.isNotEmpty()) {
                    onCompletado(generadas.first().id)
                } else {
                    error = "No se generaron páginas nuevas."
                }
            }.onFailure {
                trabajando = false
                error = it.message ?: "Error al crear el borrador desde Drive"
            }
        }
    }

    val pickerMovil = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            trabajando = true; error = ""; progreso = "Importando…"
            runCatching {
                generarBorradorDesdeMovil(ctx, album, uris, reemplazarVacias, fondoElegido, filtroElegido) {
                    progreso = it
                }
            }.onSuccess { generadas ->
                trabajando = false
                if (generadas.isNotEmpty()) {
                    onCompletado(generadas.first().id)
                }
            }.onFailure {
                trabajando = false
                error = it.message ?: "Error al importar fotos del móvil"
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!trabajando) onCerrar() },
        containerColor = Paper,
        shape = esquina(4.dp),
        title = { NombreConPunto("Borrador mágico", 26.sp, Charcoal) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Ordena tus fotos por fecha, elige plantillas adaptadas a su formato vertical/horizontal y crea un Mapa de Ruta si detecta GPS.",
                    fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, color = Muted,
                )

                Etiqueta("PAPEL DE LAS PÁGINAS", color = Acento)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FondoPapel.entries.take(6).forEach { f ->
                        val sel = fondoElegido == f
                        Row(
                            Modifier
                                .background(if (sel) Charcoal else Crudo)
                                .border(1.dp, if (sel) Charcoal else Line)
                                .clickable(enabled = !trabajando) { fondoElegido = f }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(Modifier.size(12.dp).background(Color(f.colorFondo)).border(0.75.dp, Color(f.colorTinta)))
                            Text(f.nombre, fontFamily = Body, fontSize = 11.sp, color = if (sel) Paper else Charcoal, maxLines = 1)
                        }
                    }
                }

                Etiqueta("FILTRO DE COLOR DEL ÁLBUM", color = Acento)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FiltroFoto.entries.forEach { fl ->
                        val sel = filtroElegido == fl
                        Box(
                            Modifier
                                .background(if (sel) AcentoBloque else Crudo)
                                .border(1.dp, if (sel) AcentoBloque else Line)
                                .clickable(enabled = !trabajando) { filtroElegido = fl }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                        ) {
                            Text(fl.nombre, fontFamily = Body, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (sel) SobreBloque else Charcoal)
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !trabajando) { reemplazarVacias = !reemplazarVacias }.padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Sustituir páginas vacías", fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Charcoal)
                    Interruptor(reemplazarVacias) { if (!trabajando) reemplazarVacias = it }
                }

                Filete(1.dp, Line)
                if (trabajando) {
                    Text(progreso.ifBlank { "Maquetando…" }, fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Acento)
                } else {
                    if (album.fotosBandeja.isNotEmpty()) {
                        BotonC(
                            texto = "✦ Hacer álbum con tus ${album.fotosBandeja.size} fotos",
                            flecha = "→",
                            fondo = AcentoBloque,
                            letra = SobreBloque,
                        ) {
                            scope.launch {
                                trabajando = true; error = ""; progreso = "Preparando…"
                                runCatching {
                                    generarBorradorDesdeCapas(
                                        ctx = ctx,
                                        album = album,
                                        capas = album.fotosBandeja,
                                        reemplazarVacias = reemplazarVacias,
                                        fondo = fondoElegido,
                                        filtroElegido = filtroElegido,
                                    ) { progreso = it }
                                }.onSuccess { generadas ->
                                    trabajando = false
                                    if (generadas.isNotEmpty()) {
                                        MauAltair.borradorMagico()
                                        onCompletado(generadas.first().id)
                                    } else error = "No se generaron páginas nuevas."
                                }.onFailure {
                                    trabajando = false
                                    error = it.message ?: "Error al crear el álbum automáticamente"
                                }
                            }
                        }
                    }
                    if (conectado) {
                        val atajos = buildList {
                            carpetasCache.forEach { add(it.id to it.nombre) }
                            if (raizId.isNotBlank() && none { it.first == raizId }) add(raizId to raizNombre)
                        }
                        if (atajos.isNotEmpty()) {
                            Etiqueta("CREAR DESDE CARPETA EN CACHÉ", color = Acento)
                            atajos.forEach { (id, nombre) ->
                                Box(
                                    Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line)
                                        .clickable { lanzaDesdeDrive(id) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        "✦ Automaquetar desde «$nombre»",
                                        fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                                        color = Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        BotonEditorial("Elegir otra carpeta de Google Drive", flecha = "☁", primario = false) {
                            onElegirCarpetaDrive { id, _ -> lanzaDesdeDrive(id) }
                        }
                    }
                    BotonC(
                        texto = "Elegir fotos de mi galería",
                        flecha = "↑",
                        fondo = AcentoBloque,
                        letra = SobreBloque,
                    ) {
                        pickerMovil.launch("image/*")
                    }
                }

                if (error.isNotBlank()) {
                    Text(error, fontFamily = Body, fontSize = 12.sp, color = Peligro)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !trabajando, onClick = onCerrar) {
                Text("CERRAR", fontFamily = Body, fontWeight = FontWeight.Black, color = if (trabajando) Muted else Acento)
            }
        },
    )
}
