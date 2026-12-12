package com.gonzalo.cian

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.MauFuera
import com.gonzalo.familia.MauLugar
import com.gonzalo.familia.MauMargenAbajo
import com.gonzalo.familia.Vibra
import com.gonzalo.familia.nucleo.GoogleDrive
import com.gonzalo.familia.pasoDePagina
import com.gonzalo.mau.Lugar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class PanelEditor(val etiqueta: String) {
    NINGUNO(""),
    DISPOSICION("Plantilla"),
    FOTOS("Fotos"),
    PEGATINAS("Stickers"),
    PAPEL("Papel"),
    TEXTO("Texto"),
}

private enum class SubMenuFoto { NINGUNO, MARCO, FORMA, FILTRO, FECHA }

private val COLORES_DECORACION = listOf(
    0xFF2D7A62L, 0xFF1E6B75L, 0xFFB43B2AL, 0xFFC45335L,
    0xFF7A4E8CL, 0xFFB8861BL, 0xFF16231DL, 0xFFF4EBD6L,
)

/**
 * Editor de páginas de Altair — 0.4.0:
 *  - Cambio fluido entre páginas deslizando horizontalmente (`HorizontalPager` + `pasoDePagina` + `Vibra.tic`),
 *    con bordes asomando de las páginas vecinas e indicadores interactivos.
 *  - 47 disposiciones de página filtrables por categoría (1 foto, 2, 3, 4, 5+ y Especiales).
 *  - Exclusión mutua estricta: nunca se apilan dos paneles a la vez.
 *  - Encuadre por cuadro (`EditorEncuadreFoto`), fotos cacheadas instantáneas y gestos de 1/2 dedos sin conflicto con el pager.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantEditor(
    albumId: String,
    paginaIdInicial: String,
    onVolver: () -> Unit,
    onExportarPdf: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val vista = LocalView.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios

    var revLocal by remember { mutableIntStateOf(0) }
    val album = remember(albumId, cambios) { RepositorioAltair.album(albumId) }
    val paginasBase = remember(albumId, cambios, revLocal) { RepositorioAltair.paginasDe(albumId) }
    val paginasOptimizadas = remember(albumId) { mutableStateMapOf<String, PaginaAlbum>() }
    val paginas = paginasBase.map { base ->
        val opt = paginasOptimizadas[base.id]
        if (opt != null && opt.actualizadaEn >= base.actualizadaEn) opt else base
    }

    val idxInicial = remember(albumId, paginaIdInicial) {
        paginasBase.indexOfFirst { it.id == paginaIdInicial }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = idxInicial) { paginas.size.coerceAtLeast(1) }

    var tokenDrive by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { tokenDrive = DriveAltair.tokenValido(ctx) }

    // Estado UI sin apilamientos
    var panelAbierto by remember { mutableStateOf(PanelEditor.NINGUNO) }
    var panelExpandido by remember { mutableStateOf(false) }
    var catDisposicion by remember { mutableStateOf(CategoriaDisposicion.TODAS) }
    var huecoSelIdx by remember { mutableStateOf<Int?>(null) }
    var subMenuFoto by remember { mutableStateOf(SubMenuFoto.NINGUNO) }
    var permutandoDesdeHueco by remember { mutableStateOf<Int?>(null) }
    var editarRutaAbierto by remember { mutableStateOf(false) }
    var exportandoLamina by remember { mutableStateOf(false) }
    var decoSelId by remember { mutableStateOf<String?>(null) }
    var tabSticker by remember { mutableIntStateOf(0) } // 0 Tamaño y giro · 1 Texto y color
    var textoSelId by remember { mutableStateOf<String?>(null) }

    var huecoObjetivo by remember { mutableIntStateOf(0) }
    var encuadrandoHuecoIdx by remember { mutableStateOf<Int?>(null) }
    var categoriaAsset by remember { mutableStateOf(CategoriaAsset.ILUSTRADOS) }
    var mostrarCrearSticker by remember { mutableStateOf(false) }
    var mostrarDrivePicker by remember { mutableStateOf(false) }
    var mostrarDriveAnadirMas by remember { mutableStateOf(false) }
    var mostrarAutoMaquetar by remember { mutableStateOf(false) }
    var callbackCarpetaAuto by remember { mutableStateOf<((String, String) -> Unit)?>(null) }
    var mostrarGestorPaginas by remember { mutableStateOf(false) }

    var nuevoTexto by remember { mutableStateOf("") }
    var nuevoEstiloTexto by remember { mutableStateOf(EstiloTexto.GROTESCA) }

    val undoMap = remember(albumId) { mutableStateMapOf<String, List<PaginaAlbum>>() }
    val redoMap = remember(albumId) { mutableStateMapOf<String, List<PaginaAlbum>>() }
    var ultimoSnapMs by remember(albumId) { mutableLongStateOf(0L) }

    fun limpiaSeleccion() {
        huecoSelIdx = null
        subMenuFoto = SubMenuFoto.NINGUNO
        permutandoDesdeHueco = null
        decoSelId = null
        textoSelId = null
    }

    var asentadaPrev by remember { mutableIntStateOf(idxInicial) }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != asentadaPrev) {
            asentadaPrev = pagerState.settledPage
            limpiaSeleccion()
            panelAbierto = PanelEditor.NINGUNO
            Vibra.tic(vista)
        }
    }
    LaunchedEffect(paginas.size) {
        if (paginas.isNotEmpty() && pagerState.currentPage >= paginas.size) {
            pagerState.scrollToPage(paginas.lastIndex)
        }
    }

    MauMargenAbajo(56.dp)
    if (
        panelAbierto != PanelEditor.NINGUNO ||
        huecoSelIdx != null ||
        decoSelId != null ||
        textoSelId != null ||
        encuadrandoHuecoIdx != null ||
        mostrarGestorPaginas ||
        mostrarDrivePicker ||
        mostrarDriveAnadirMas
    ) {
        MauFuera()
    } else {
        MauLugar(Lugar.FOTOS)
    }

    fun guardar(nueva: PaginaAlbum, registrarUndo: Boolean = true) {
        val prev = paginasOptimizadas[nueva.id] ?: paginasBase.firstOrNull { it.id == nueva.id }
        val ahora = System.currentTimeMillis()
        if (registrarUndo && prev != null && prev != nueva) {
            val pila = undoMap[nueva.id].orEmpty()
            if (pila.isEmpty() || ahora - ultimoSnapMs > 350L) {
                undoMap[nueva.id] = (pila + prev).takeLast(25)
                ultimoSnapMs = ahora
            }
            redoMap[nueva.id] = emptyList()
        }
        val act = nueva.copy(actualizadaEn = ahora)
        paginasOptimizadas[act.id] = act
        RepositorioAltair.guardaPagina(act)
    }

    val paginaActual = paginas.getOrNull(pagerState.currentPage.coerceIn(0, (paginas.size - 1).coerceAtLeast(0)))

    fun deshacer() {
        val p = paginaActual ?: return
        val pila = undoMap[p.id].orEmpty()
        if (pila.isEmpty()) return
        val anterior = pila.last()
        undoMap[p.id] = pila.dropLast(1)
        redoMap[p.id] = (redoMap[p.id].orEmpty() + p).takeLast(25)
        guardar(anterior, registrarUndo = false)
        Vibra.tic(vista)
    }

    fun rehacer() {
        val p = paginaActual ?: return
        val pila = redoMap[p.id].orEmpty()
        if (pila.isEmpty()) return
        val siguiente = pila.last()
        redoMap[p.id] = pila.dropLast(1)
        undoMap[p.id] = (undoMap[p.id].orEmpty() + p).takeLast(25)
        guardar(siguiente, registrarUndo = false)
        Vibra.tic(vista)
    }

    fun insertaFotoDriveEnHueco(slot: Int, driveId: String, nombre: String, miniaturaUrl: String) {
        val pObjetivo = paginaActual ?: return
        val capaInmediata = CapaFoto(
            driveId = driveId,
            nombreArchivo = nombre,
            miniaturaUrl = miniaturaUrl,
            hueco = slot,
        )
        val sinHueco = pObjetivo.fotos.filterNot { it.hueco == slot && it.x < 0f }
        val actualizada = pObjetivo.copy(fotos = sinHueco + capaInmediata)
        guardar(actualizada)
        val totalHuecos = actualizada.disposicion.huecos.size.coerceAtLeast(1)
        huecoObjetivo = (slot + 1) % totalHuecos
        scope.launch {
            val cached = DriveAltair.descargaFotoCache(ctx, driveId, miniaturaUrl)
            if (cached != null) {
                val meta = withContext(Dispatchers.IO) { leerMetadatosExif(cached) }
                val famH = withContext(Dispatchers.IO) { DriveAltair.guardarEnFamiliaImg(cached) }
                val latest = paginasOptimizadas[actualizada.id] ?: RepositorioAltair.pagina(actualizada.id) ?: actualizada
                val conLocal = latest.copy(fotos = latest.fotos.map {
                    if (it.id == capaInmediata.id) {
                        it.copy(
                            rutaLocal = cached.absolutePath,
                            famHash = famH.ifBlank { it.famHash },
                            fechaExifMs = if (meta.fechaMs > 0L) meta.fechaMs else it.fechaExifMs,
                            tieneGps = meta.tieneGps,
                            lat = meta.lat,
                            lon = meta.lon,
                        )
                    } else it
                })
                guardar(conLocal, registrarUndo = false)
            }
        }
    }

    fun insertaCapaEnHueco(slot: Int, capaOrigen: CapaFoto) {
        val pObjetivo = paginaActual ?: return
        val capaNueva = capaOrigen.copy(
            id = "f_" + java.util.UUID.randomUUID().toString().replace("-", "").take(10),
            hueco = slot,
            x = -1f,
            y = -1f,
        )
        val sinHueco = pObjetivo.fotos.filterNot { it.hueco == slot && it.x < 0f }
        val actualizada = pObjetivo.copy(fotos = sinHueco + capaNueva)
        guardar(actualizada)
        val totalHuecos = actualizada.disposicion.huecos.size.coerceAtLeast(1)
        huecoObjetivo = (slot + 1) % totalHuecos
        if (capaNueva.driveId.isNotBlank() && (capaNueva.rutaLocal.isBlank() || capaNueva.famHash.isBlank())) {
            scope.launch {
                val cached = DriveAltair.descargaFotoCache(ctx, capaNueva.driveId, capaNueva.miniaturaUrl)
                if (cached != null) {
                    val meta = withContext(Dispatchers.IO) { leerMetadatosExif(cached) }
                    val famH = if (capaNueva.famHash.isNotBlank()) capaNueva.famHash else withContext(Dispatchers.IO) { DriveAltair.guardarEnFamiliaImg(cached) }
                    val latest = paginasOptimizadas[actualizada.id] ?: RepositorioAltair.pagina(actualizada.id) ?: actualizada
                    val conLocal = latest.copy(fotos = latest.fotos.map {
                        if (it.id == capaNueva.id) {
                            it.copy(
                                rutaLocal = cached.absolutePath,
                                famHash = famH,
                                fechaExifMs = if (meta.fechaMs > 0L) meta.fechaMs else it.fechaExifMs,
                                tieneGps = meta.tieneGps,
                                lat = meta.lat,
                                lon = meta.lon,
                            )
                        } else it
                    })
                    guardar(conLocal, registrarUndo = false)
                }
            }
        }
    }

    val pickerGaleria = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val p = paginaActual ?: return@rememberLauncherForActivityResult
        val a = album ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var actual = p
            var slot = huecoObjetivo
            val numHuecos = actual.disposicion.huecos.size.coerceAtLeast(1)
            val nuevasBandeja = ArrayList<CapaFoto>(uris.size)
            for (uri in uris) {
                val capa = DriveAltair.importarYSubirFotoMovil(ctx, uri, a).copy(hueco = slot)
                nuevasBandeja += capa
                val sinHueco = actual.fotos.filterNot { it.hueco == slot && it.x < 0f }
                actual = actual.copy(fotos = sinHueco + capa)
                guardar(actual)
                slot = (slot + 1) % numHuecos
            }
            RepositorioAltair.anadirFotosABandeja(a.id, nuevasBandeja)
            huecoObjetivo = slot
        }
    }

    val pickerAnadirMasMovil = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val a = album ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val nuevas = uris.map { uri -> DriveAltair.importarYSubirFotoMovil(ctx, uri, a) }
            RepositorioAltair.anadirFotosABandeja(a.id, nuevas)
        }
    }

    if (album == null || paginaActual == null) {
        Box(Modifier.fillMaxSize().background(Paper), contentAlignment = Alignment.Center) {
            BotonC("Volver", modifier = Modifier.width(180.dp), onClick = onVolver)
        }
        return
    }

    val pagina = paginaActual
    val idxPagina = paginas.indexOfFirst { it.id == pagina.id }.coerceAtLeast(0)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Paper)) {
            // Cabecera editorial oscura limpia con stepper de páginas
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(BarraOscuraFondo)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnlaceRevista("← Álbum", color = BarraOscuraTinta.copy(alpha = 0.84f), onClick = onVolver)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "‹",
                        fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 20.sp,
                        color = if (idxPagina > 0) BarraOscuraTinta else BarraOscuraTinta.copy(alpha = 0.25f),
                        modifier = Modifier
                            .clickable(enabled = idxPagina > 0) {
                                limpiaSeleccion()
                                panelAbierto = PanelEditor.NINGUNO
                                scope.launch { pagerState.animateScrollToPage((idxPagina - 1).coerceAtLeast(0)) }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .background(BarraOscuraTinta.copy(alpha = 0.1f))
                            .clickable { mostrarGestorPaginas = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            "PÁG %02d / %02d ▾".format(idxPagina + 1, paginas.size),
                            fontFamily = Grotesca, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = BarraOscuraTinta,
                        )
                    }
                    Text(
                        "›",
                        fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 20.sp,
                        color = if (idxPagina < paginas.lastIndex) BarraOscuraTinta else BarraOscuraTinta.copy(alpha = 0.25f),
                        modifier = Modifier
                            .clickable(enabled = idxPagina < paginas.lastIndex) {
                                limpiaSeleccion()
                                panelAbierto = PanelEditor.NINGUNO
                                scope.launch { pagerState.animateScrollToPage((idxPagina + 1).coerceAtMost(paginas.lastIndex)) }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Text(
                        "+",
                        fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 17.sp,
                        color = BarraOscuraAcento,
                        modifier = Modifier
                            .clickable {
                                limpiaSeleccion()
                                panelAbierto = PanelEditor.NINGUNO
                                val n = RepositorioAltair.creaPagina(album.id)
                                revLocal++
                                scope.launch {
                                    yield()
                                    val nuevoIdx = RepositorioAltair.paginasDe(album.id).indexOfFirst { it.id == n.id }
                                    if (nuevoIdx >= 0) pagerState.animateScrollToPage(nuevoIdx)
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val puedeDeshacer = undoMap[pagina.id].orEmpty().isNotEmpty()
                    val puedeRehacer = redoMap[pagina.id].orEmpty().isNotEmpty()
                    Text(
                        "↶",
                        fontFamily = Grotesca,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = if (puedeDeshacer) BarraOscuraTinta else BarraOscuraTinta.copy(alpha = 0.28f),
                        modifier = Modifier
                            .clickable(enabled = puedeDeshacer) { deshacer() }
                            .padding(horizontal = 3.dp, vertical = 2.dp),
                    )
                    Text(
                        "↷",
                        fontFamily = Grotesca,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = if (puedeRehacer) BarraOscuraTinta else BarraOscuraTinta.copy(alpha = 0.28f),
                        modifier = Modifier
                            .clickable(enabled = puedeRehacer) { rehacer() }
                            .padding(horizontal = 3.dp, vertical = 2.dp),
                    )
                    Text(
                        if (exportandoLamina) "…" else "↗",
                        fontFamily = Grotesca,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        color = BarraOscuraAcento,
                        modifier = Modifier
                            .clickable(enabled = !exportandoLamina) {
                                exportandoLamina = true
                                scope.launch {
                                    runCatching {
                                        val f = ExportadorPdf.exportarPaginaImagen(
                                            ctx = ctx,
                                            album = album,
                                            pagina = pagina,
                                            numeroPagina = idxPagina + 1,
                                            totalPaginas = paginas.size,
                                        )
                                        ExportadorPdf.compartirPaginaImagen(ctx, f, album.titulo)
                                        MauAltair.laminaLista()
                                    }
                                    exportandoLamina = false
                                }
                            }
                            .padding(horizontal = 3.dp, vertical = 2.dp),
                    )
                    EnlaceRevista("PDF →", color = BarraOscuraAcento) { onExportarPdf(album.id) }
                }
            }

            if (DriveAltair.estadoSubida.isNotBlank()) {
                Box(Modifier.fillMaxWidth().background(Crudo).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(DriveAltair.estadoSubida, fontFamily = Body, fontSize = 11.sp, color = Acento, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (permutandoDesdeHueco != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(AcentoBloque)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "⇄ Toca otro cuadro para permutar con #${permutandoDesdeHueco!! + 1}",
                        fontFamily = Body,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = SobreBloque,
                    )
                    EnlaceRevista("Cancelar", color = SobreBloque) { permutandoDesdeHueco = null }
                }
            } else if (pagina.disposicion.especial == EspecialPagina.MAPA_RUTA) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Crudo)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "🗺 ITINERARIO GPS (${pagina.paradasRuta.size} paradas)",
                        fontFamily = Body,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = Charcoal,
                    )
                    EnlaceRevista("Editar ruta →", acento = true) { editarRutaAbierto = true }
                }
            }

            // ESCENARIO CENTRAL DESLIZABLE ENTRE PÁGINAS (HorizontalPager + pasoDePagina)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Sand.copy(alpha = 0.5f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        limpiaSeleccion()
                        panelAbierto = PanelEditor.NINGUNO
                    }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HorizontalPager(
                    state = pagerState,
                    key = { pos -> paginas.getOrNull(pos)?.id ?: "pag_$pos" },
                    beyondViewportPageCount = 1,
                    flingBehavior = pasoDePagina(pagerState),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { pageIdx ->
                    val pageModel = paginas.getOrNull(pageIdx)
                    if (pageModel != null) {
                        val esActiva = pageIdx == pagerState.currentPage
                        fun permutarHuecos(origen: Int, destino: Int) {
                            if (origen == destino) {
                                permutandoDesdeHueco = null
                                return
                            }
                            val base = paginasOptimizadas[pageModel.id] ?: pageModel
                            val fotoA = base.fotos.firstOrNull { it.hueco == origen && it.x < 0f }
                            val fotoB = base.fotos.firstOrNull { it.hueco == destino && it.x < 0f }
                            val otras = base.fotos.filterNot { (it.hueco == origen || it.hueco == destino) && it.x < 0f }
                            val nuevas = buildList {
                                addAll(otras)
                                if (fotoA != null) add(fotoA.copy(hueco = destino))
                                if (fotoB != null) add(fotoB.copy(hueco = origen))
                            }
                            val act = base.copy(fotos = nuevas)
                            guardar(act)
                            Vibra.tic(vista)
                            permutandoDesdeHueco = null
                            huecoSelIdx = if (act.fotos.any { it.hueco == destino && it.x < 0f }) destino else null
                        }
                        Box(
                            Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LienzoPaginaInteractivo(
                                album = album,
                                pagina = pageModel,
                                formato = album.formato,
                                tokenDrive = tokenDrive,
                                huecoSelIdx = if (esActiva) huecoSelIdx else null,
                                decoSelId = if (esActiva) decoSelId else null,
                                textoSelId = if (esActiva) textoSelId else null,
                                onEditarMapa = {
                                    if (esActiva) editarRutaAbierto = true
                                    else scope.launch { pagerState.animateScrollToPage(pageIdx) }
                                },
                                onTocarHuecoVacio = { h ->
                                    if (esActiva) {
                                        if (permutandoDesdeHueco != null) {
                                            permutarHuecos(permutandoDesdeHueco!!, h)
                                        } else {
                                            limpiaSeleccion()
                                            huecoObjetivo = h
                                            panelAbierto = PanelEditor.FOTOS
                                        }
                                    } else {
                                        scope.launch { pagerState.animateScrollToPage(pageIdx) }
                                    }
                                },
                                onTocarHuecoConFoto = { h ->
                                    if (esActiva) {
                                        if (permutandoDesdeHueco != null) {
                                            permutarHuecos(permutandoDesdeHueco!!, h)
                                        } else {
                                            val estabaSel = huecoSelIdx == h
                                            limpiaSeleccion()
                                            if (!estabaSel) {
                                                huecoSelIdx = h
                                                huecoObjetivo = h
                                                panelAbierto = PanelEditor.NINGUNO
                                            }
                                        }
                                    } else {
                                        scope.launch { pagerState.animateScrollToPage(pageIdx) }
                                    }
                                },
                                onSeleccionarDeco = { id ->
                                    if (!esActiva) scope.launch { pagerState.animateScrollToPage(pageIdx) }
                                    huecoSelIdx = null
                                    subMenuFoto = SubMenuFoto.NINGUNO
                                    permutandoDesdeHueco = null
                                    textoSelId = null
                                    panelAbierto = PanelEditor.NINGUNO
                                    decoSelId = id
                                },
                                onTransformarDeco = { id, nx, ny, nuevaEscala, nuevaRot ->
                                    val base = paginasOptimizadas[pageModel.id] ?: pageModel
                                    val act = base.copy(decoraciones = base.decoraciones.map {
                                        if (it.id == id) it.copy(
                                            x = nx.coerceIn(0.02f, 0.98f),
                                            y = ny.coerceIn(0.02f, 0.98f),
                                            escala = nuevaEscala.coerceIn(0.35f, 3.0f),
                                            rotacion = nuevaRot,
                                        ) else it
                                    })
                                    guardar(act)
                                },
                                onSeleccionarTexto = { id ->
                                    if (!esActiva) scope.launch { pagerState.animateScrollToPage(pageIdx) }
                                    huecoSelIdx = null
                                    subMenuFoto = SubMenuFoto.NINGUNO
                                    permutandoDesdeHueco = null
                                    decoSelId = null
                                    panelAbierto = PanelEditor.NINGUNO
                                    textoSelId = id
                                },
                                onTransformarTexto = { id, nx, ny, nuevoSp, nuevaRot ->
                                    val base = paginasOptimizadas[pageModel.id] ?: pageModel
                                    val act = base.copy(textos = base.textos.map {
                                        if (it.id == id) it.copy(
                                            x = nx.coerceIn(0.05f, 0.95f),
                                            y = ny.coerceIn(0.05f, 0.95f),
                                            tamanoSp = nuevoSp.coerceIn(10f, 48f),
                                            rotacion = nuevaRot,
                                        ) else it
                                    })
                                    guardar(act)
                                },
                            )
                        }
                    }
                }

                // Indicadores discretos de página cuando hay varias páginas
                if (paginas.size in 2..16) {
                    Row(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        paginas.forEachIndexed { idx, pDot ->
                            val activa = idx == idxPagina
                            Box(
                                Modifier
                                    .size(if (activa) 18.dp else 6.dp, 6.dp)
                                    .clip(CircleShape)
                                    .background(if (activa) Acento else Charcoal.copy(alpha = 0.25f))
                                    .clickable {
                                        limpiaSeleccion()
                                        panelAbierto = PanelEditor.NINGUNO
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    }
                            )
                        }
                    }
                }
            }

            // ZONA CONTEXTUAL EXCLUSIVA (nunca se apilan dos paneles)
            val fotoSel = huecoSelIdx?.let { h -> pagina.fotos.firstOrNull { it.hueco == h } }
            val decoSel = decoSelId?.let { id -> pagina.decoraciones.firstOrNull { it.id == id } }
            val txtSel = textoSelId?.let { id -> pagina.textos.firstOrNull { it.id == id } }

            when {
                fotoSel != null && huecoSelIdx != null -> {
                    val slotIdx = huecoSelIdx!!
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Paper)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Filete(1.5.dp, Charcoal)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Etiqueta("CUADRO #${slotIdx + 1}", color = Acento)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                EnlaceRevista("Cambiar foto", acento = true) {
                                    limpiaSeleccion()
                                    huecoObjetivo = slotIdx
                                    panelAbierto = PanelEditor.FOTOS
                                }
                                EnlaceRevista("Listo ✓") { limpiaSeleccion() }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BotonAccionFoto("✥ Encuadrar", destacado = true, modifier = Modifier.weight(1.1f)) {
                                encuadrandoHuecoIdx = slotIdx
                            }
                            if (pagina.disposicion.huecos.size > 1) {
                                BotonAccionFoto(
                                    "⇄ Permutar",
                                    destacado = permutandoDesdeHueco == slotIdx,
                                    modifier = Modifier.weight(1.05f),
                                ) {
                                    permutandoDesdeHueco = if (permutandoDesdeHueco == slotIdx) null else slotIdx
                                }
                            }
                            BotonAccionFoto("✕ Quitar", peligro = true, modifier = Modifier.weight(0.9f)) {
                                guardar(pagina.copy(fotos = pagina.fotos.filterNot { it.hueco == slotIdx }))
                                limpiaSeleccion()
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BotonAccionFoto(
                                "▢ Marco",
                                destacado = subMenuFoto == SubMenuFoto.MARCO,
                                modifier = Modifier.weight(1f),
                            ) {
                                subMenuFoto = if (subMenuFoto == SubMenuFoto.MARCO) SubMenuFoto.NINGUNO else SubMenuFoto.MARCO
                            }
                            BotonAccionFoto(
                                "◠ Forma",
                                destacado = subMenuFoto == SubMenuFoto.FORMA,
                                modifier = Modifier.weight(1f),
                            ) {
                                subMenuFoto = if (subMenuFoto == SubMenuFoto.FORMA) SubMenuFoto.NINGUNO else SubMenuFoto.FORMA
                            }
                            BotonAccionFoto(
                                "◐ Filtro",
                                destacado = subMenuFoto == SubMenuFoto.FILTRO,
                                modifier = Modifier.weight(1f),
                            ) {
                                subMenuFoto = if (subMenuFoto == SubMenuFoto.FILTRO) SubMenuFoto.NINGUNO else SubMenuFoto.FILTRO
                            }
                            BotonAccionFoto(
                                "📅 Fecha",
                                destacado = subMenuFoto == SubMenuFoto.FECHA,
                                modifier = Modifier.weight(1f),
                            ) {
                                subMenuFoto = if (subMenuFoto == SubMenuFoto.FECHA) SubMenuFoto.NINGUNO else SubMenuFoto.FECHA
                            }
                        }
                        when (subMenuFoto) {
                            SubMenuFoto.MARCO -> {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val marcoActual = fotoSel.marco
                                    ChipEditor("Por defecto", activo = marcoActual.isBlank()) {
                                        guardar(pagina.copy(fotos = pagina.fotos.map {
                                            if (it.id == fotoSel.id) it.copy(marco = "") else it
                                        }))
                                    }
                                    MarcoFoto.entries.forEach { m ->
                                        ChipEditor(m.nombre, activo = marcoActual == m.id) {
                                            guardar(pagina.copy(fotos = pagina.fotos.map {
                                                if (it.id == fotoSel.id) it.copy(marco = m.id) else it
                                            }))
                                        }
                                    }
                                    ChipEditor("Toda la pág.", activo = false) {
                                        val mEff = if (marcoActual.isNotBlank()) MarcoFoto.de(marcoActual) else pagina.marcoPorDefecto
                                        guardar(
                                            pagina.copy(
                                                marcoPorDefecto = mEff,
                                                fotos = pagina.fotos.map { it.copy(marco = "") },
                                            )
                                        )
                                    }
                                }
                            }
                            SubMenuFoto.FORMA -> {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FormaFoto.entries.forEach { fm ->
                                        ChipEditor(fm.nombre, activo = fotoSel.forma == fm) {
                                            guardar(pagina.copy(fotos = pagina.fotos.map {
                                                if (it.id == fotoSel.id) it.copy(forma = fm) else it
                                            }))
                                        }
                                    }
                                    ChipEditor("Toda la pág.", activo = false) {
                                        guardar(pagina.copy(fotos = pagina.fotos.map { it.copy(forma = fotoSel.forma) }))
                                    }
                                }
                            }
                            SubMenuFoto.FILTRO -> {
                                val activoFiltro = filtroEfectivo(fotoSel, album.filtroAlbum)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FiltroFoto.entries.forEach { fl ->
                                        ChipEditor(fl.nombre, activo = activoFiltro == fl) {
                                            guardar(pagina.copy(fotos = pagina.fotos.map {
                                                if (it.id == fotoSel.id) it.copy(filtro = fl) else it
                                            }))
                                        }
                                    }
                                    ChipEditor("Todo el álbum", activo = false) {
                                        RepositorioAltair.guardaAlbum(album.copy(filtroAlbum = activoFiltro))
                                        guardar(pagina.copy(fotos = pagina.fotos.map { it.copy(filtro = FiltroFoto.ORIGINAL) }))
                                    }
                                }
                            }
                            SubMenuFoto.FECHA -> {
                                val msExif = remember(fotoSel.id, fotoSel.fechaExifMs, fotoSel.rutaLocal) {
                                    if (fotoSel.fechaExifMs > 0L) fotoSel.fechaExifMs
                                    else DriveAltair.archivoLocalSiExiste(ctx, fotoSel)?.let { leerMetadatosExif(it).fechaMs } ?: 0L
                                }
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val tieneSello = fotoSel.selloFechaTexto.isNotBlank()
                                    ChipEditor(
                                        if (tieneSello) "Sello '90s ✓" else "Sello '90s",
                                        activo = tieneSello,
                                    ) {
                                        val texto = if (tieneSello) "" else formatearSelloRetro(msExif.takeIf { it > 0L } ?: System.currentTimeMillis())
                                        guardar(pagina.copy(fotos = pagina.fotos.map {
                                            if (it.id == fotoSel.id) it.copy(
                                                selloFechaTexto = texto,
                                                fechaExifMs = if (msExif > 0L) msExif else it.fechaExifMs,
                                            ) else it
                                        }))
                                    }
                                    if (msExif > 0L) {
                                        val fechaBonita = formatearFechaLegible(msExif)
                                        ChipEditor("Fecha EXIF al pie", activo = pagina.pie == fechaBonita) {
                                            guardar(pagina.copy(pie = fechaBonita))
                                        }
                                    }
                                }
                            }
                            SubMenuFoto.NINGUNO -> Unit
                        }
                    }
                }

                decoSel != null -> {
                    val assetSel = buscaAsset(decoSel.assetId)
                    val soportaTexto = assetSel.textoDefecto.isNotEmpty() || assetSel.id.startsWith("sello_") ||
                        assetSel.id in setOf("billete_tren", "nota_adhesiva", "etiqueta_papel")
                    val esVectorColoreable = assetSel.archivoAsset.isBlank() && !decoSel.assetId.startsWith("custom:")
                    val sliderColors = SliderDefaults.colors(thumbColor = Acento, activeTrackColor = Acento, inactiveTrackColor = Sand)

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Paper)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Filete(1.5.dp, Charcoal)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                assetSel.nombre.uppercase(),
                                fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 11.sp,
                                color = Acento, letterSpacing = 0.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (pagina.decoraciones.size > 1) {
                                    Text(
                                        "↓ ATRÁS",
                                        fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Muted,
                                        modifier = Modifier.clickable {
                                            val movida = listOf(decoSel) + pagina.decoraciones.filterNot { it.id == decoSel.id }
                                            guardar(pagina.copy(decoraciones = movida))
                                        }.padding(4.dp),
                                    )
                                    Text(
                                        "↑ FRENTE",
                                        fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Charcoal,
                                        modifier = Modifier.clickable {
                                            val movida = pagina.decoraciones.filterNot { it.id == decoSel.id } + decoSel
                                            guardar(pagina.copy(decoraciones = movida))
                                        }.padding(4.dp),
                                    )
                                }
                                Text(
                                    "ELIMINAR",
                                    fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, color = Peligro,
                                    modifier = Modifier.clickable {
                                        guardar(pagina.copy(decoraciones = pagina.decoraciones.filterNot { it.id == decoSel.id }))
                                        decoSelId = null
                                    }.padding(4.dp),
                                )
                                EnlaceRevista("Listo ✓") { decoSelId = null }
                            }
                        }

                        if (soportaTexto || esVectorColoreable) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ChipEditor("Tamaño y giro", activo = tabSticker == 0) { tabSticker = 0 }
                                ChipEditor("Texto y color", activo = tabSticker == 1) { tabSticker = 1 }
                            }
                        }

                        if (tabSticker == 0 || (!soportaTexto && !esVectorColoreable)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Etiqueta("Ancho ${(decoSel.escalaX * 100).roundToInt()}%")
                                    Slider(
                                        value = decoSel.escalaX,
                                        onValueChange = { sx ->
                                            guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                                if (it.id == decoSel.id) it.copy(escalaX = sx) else it
                                            }))
                                        },
                                        valueRange = 0.4f..3.2f,
                                        colors = sliderColors,
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Etiqueta("Alto ${(decoSel.escalaY * 100).roundToInt()}%")
                                    Slider(
                                        value = decoSel.escalaY,
                                        onValueChange = { sy ->
                                            guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                                if (it.id == decoSel.id) it.copy(escalaY = sy) else it
                                            }))
                                        },
                                        valueRange = 0.4f..3.2f,
                                        colors = sliderColors,
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Etiqueta("Girar ${decoSel.rotacion.roundToInt()}°")
                                    Slider(
                                        value = decoSel.rotacion,
                                        onValueChange = { r ->
                                            guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                                if (it.id == decoSel.id) it.copy(rotacion = r) else it
                                            }))
                                        },
                                        valueRange = -180f..180f,
                                        colors = sliderColors,
                                    )
                                }
                            }
                        } else {
                            if (soportaTexto) {
                                CampoRevista(
                                    etiqueta = "Etiqueta",
                                    valor = decoSel.texto.ifBlank { assetSel.textoDefecto },
                                    pista = "Texto interior…",
                                ) { txt ->
                                    guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                        if (it.id == decoSel.id) it.copy(texto = txt) else it
                                    }))
                                }
                            }
                            if (esVectorColoreable) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Etiqueta("Color")
                                    COLORES_DECORACION.forEach { hex ->
                                        val sel = decoSel.colorHex == hex
                                        Box(
                                            Modifier
                                                .size(24.dp)
                                                .background(Color(hex))
                                                .border(if (sel) 2.dp else 1.dp, if (sel) Charcoal else Line)
                                                .clickable {
                                                    guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                                        if (it.id == decoSel.id) it.copy(colorHex = hex) else it
                                                    }))
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                txtSel != null -> {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Paper)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Filete(1.5.dp, Charcoal)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Etiqueta("TEXTO LIBRE · PELLIZCA PARA ESCALAR Y GIRAR", color = Acento)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (pagina.textos.size > 1) {
                                    Text(
                                        "↓ ATRÁS",
                                        fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Muted,
                                        modifier = Modifier.clickable {
                                            val movida = listOf(txtSel) + pagina.textos.filterNot { it.id == txtSel.id }
                                            guardar(pagina.copy(textos = movida))
                                        }.padding(4.dp),
                                    )
                                    Text(
                                        "↑ FRENTE",
                                        fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Charcoal,
                                        modifier = Modifier.clickable {
                                            val movida = pagina.textos.filterNot { it.id == txtSel.id } + txtSel
                                            guardar(pagina.copy(textos = movida))
                                        }.padding(4.dp),
                                    )
                                }
                                Text(
                                    "BORRAR",
                                    fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, color = Peligro,
                                    modifier = Modifier.clickable {
                                        guardar(pagina.copy(textos = pagina.textos.filterNot { it.id == txtSel.id }))
                                        textoSelId = null
                                    },
                                )
                                EnlaceRevista("Listo ✓") { textoSelId = null }
                            }
                        }
                        CampoRevista("Texto", txtSel.texto, "Escribe aquí…") { v ->
                            guardar(pagina.copy(textos = pagina.textos.map { if (it.id == txtSel.id) it.copy(texto = v) else it }))
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            EstiloTexto.entries.forEach { st ->
                                ChipEditor(st.nombre, activo = txtSel.estilo == st) {
                                    guardar(pagina.copy(textos = pagina.textos.map { if (it.id == txtSel.id) it.copy(estilo = st) else it }))
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            COLORES_DECORACION.forEach { hex ->
                                val sel = txtSel.colorHex == hex
                                Box(
                                    Modifier.size(20.dp).background(Color(hex)).border(if (sel) 2.dp else 1.dp, Charcoal)
                                        .clickable {
                                            guardar(pagina.copy(textos = pagina.textos.map {
                                                if (it.id == txtSel.id) it.copy(colorHex = hex) else it
                                            }))
                                        }
                                )
                            }
                        }
                    }
                }

                panelAbierto != PanelEditor.NINGUNO -> {
                    val screenH = LocalConfiguration.current.screenHeightDp
                    val alturaPanel = when {
                        panelExpandido -> (screenH * 0.78f).coerceAtLeast(460f).dp
                        panelAbierto in setOf(PanelEditor.DISPOSICION, PanelEditor.FOTOS, PanelEditor.PEGATINAS) ->
                            (screenH * 0.56f).coerceIn(380f, 540f).dp
                        else -> (screenH * 0.46f).coerceIn(320f, 440f).dp
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(alturaPanel)
                            .background(Crudo)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clickable { panelExpandido = !panelExpandido }
                                .padding(bottom = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(40.dp, 4.dp)
                                    .clip(CircleShape)
                                    .background(Charcoal.copy(alpha = 0.25f))
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Etiqueta(
                                when (panelAbierto) {
                                    PanelEditor.FOTOS -> "AÑADIR FOTO AL CUADRO #${huecoObjetivo + 1}"
                                    PanelEditor.DISPOSICION -> "DISEÑO DE PÁGINA (${DisposicionPagina.entries.size} PLANTILLAS)"
                                    PanelEditor.PEGATINAS -> "STICKERS, WASHI Y DECORACIÓN"
                                    PanelEditor.PAPEL -> "FONDO DE PAPEL Y MARCO DE FOTOS"
                                    PanelEditor.TEXTO -> "TITULAR, PIE Y TEXTO LIBRE"
                                    PanelEditor.NINGUNO -> ""
                                },
                                color = Acento,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                EnlaceRevista(
                                    if (panelExpandido) "⤡ Reducir" else "⤢ Ampliar",
                                    acento = true,
                                ) { panelExpandido = !panelExpandido }
                                EnlaceRevista("Cerrar ✕") {
                                    panelExpandido = false
                                    panelAbierto = PanelEditor.NINGUNO
                                }
                            }
                        }

                        when (panelAbierto) {
                            PanelEditor.DISPOSICION -> {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(CategoriaDisposicion.entries, key = { it.id }) { cat ->
                                        val count = if (cat == CategoriaDisposicion.TODAS) {
                                            DisposicionPagina.entries.size
                                        } else {
                                            DisposicionPagina.entries.count { it.categoria == cat }
                                        }
                                        ChipEditor("${cat.etiqueta} ($count)", activo = catDisposicion == cat) {
                                            catDisposicion = cat
                                        }
                                    }
                                }
                                val visibles = remember(catDisposicion) {
                                    if (catDisposicion == CategoriaDisposicion.TODAS) DisposicionPagina.entries
                                    else DisposicionPagina.entries.filter { it.categoria == catDisposicion }
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(visibles, key = { it.id }) { disp ->
                                        val sel = pagina.disposicion == disp
                                        Column(
                                            Modifier
                                                .background(if (sel) AcentoBloque else Paper)
                                                .border(1.dp, if (sel) Charcoal else Line)
                                                .clickable { guardar(pagina.copy(disposicion = disp)) }
                                                .padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            DiagramaDisposicion(disp, seleccionado = sel, modifier = Modifier.fillMaxWidth(0.76f))
                                            Text(
                                                disp.nombre,
                                                fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 10.sp,
                                                color = if (sel) SobreBloque else Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                if (disp.huecos.isEmpty()) "Sin fotos" else "${disp.huecos.size} fotos",
                                                fontFamily = Body, fontSize = 9.sp,
                                                color = if (sel) SobreBloque.copy(alpha = 0.8f) else Muted,
                                            )
                                        }
                                    }
                                }
                            }

                            PanelEditor.FOTOS -> {
                                val usadas = remember(paginas) {
                                    paginas.flatMap { it.fotos }.map { f ->
                                        if (f.driveId.isNotBlank()) "gd:${f.driveId}" else "loc:${f.rutaLocal}"
                                    }.toSet()
                                }
                                val huecosVacios = remember(pagina) {
                                    val ocupados = pagina.fotos.filter { it.x < 0f }.map { it.hueco }.toSet()
                                    pagina.disposicion.huecos.indices.filter { it !in ocupados }
                                }
                                PanelFotosRapidas(
                                    album = album,
                                    fotosUsadasClaves = usadas,
                                    huecosVaciosCount = huecosVacios.size,
                                    tokenDrive = tokenDrive,
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    onElegirCapaBandeja = { capa -> insertaCapaEnHueco(huecoObjetivo, capa) },
                                    onRellenarHuecosVacios = {
                                        val libres = album.fotosBandeja.filter { c ->
                                            val k = if (c.driveId.isNotBlank()) "gd:${c.driveId}" else "loc:${c.rutaLocal}"
                                            k !in usadas
                                        }
                                        if (huecosVacios.isNotEmpty() && libres.isNotEmpty()) {
                                            val nuevasCapas = huecosVacios.zip(libres).map { (slot, orig) ->
                                                orig.copy(
                                                    id = "f_" + java.util.UUID.randomUUID().toString().replace("-", "").take(10),
                                                    hueco = slot,
                                                    x = -1f,
                                                    y = -1f,
                                                )
                                            }
                                            val act = pagina.copy(fotos = pagina.fotos + nuevasCapas)
                                            guardar(act)
                                            Vibra.clic(vista)
                                            panelAbierto = PanelEditor.NINGUNO
                                            panelExpandido = false
                                        }
                                    },
                                    onAnadirMasDrive = { mostrarDriveAnadirMas = true },
                                    onAnadirMasMovil = { pickerAnadirMasMovil.launch("image/*") },
                                    onAutoMaquetar = { mostrarAutoMaquetar = true },
                                    onElegirMovil = { pickerGaleria.launch("image/*") },
                                    onExplorarTodoDrive = { mostrarDrivePicker = true },
                                    onElegirArchivoDrive = { arch ->
                                        RepositorioAltair.anadirFotosABandeja(
                                            album.id,
                                            listOf(CapaFoto(driveId = arch.id, nombreArchivo = arch.nombre, miniaturaUrl = arch.miniatura)),
                                        )
                                        insertaFotoDriveEnHueco(huecoObjetivo, arch.id, arch.nombre, arch.miniatura)
                                    },
                                )
                            }

                            PanelEditor.PEGATINAS -> {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CategoriaAsset.entries.forEach { cat ->
                                        ChipEditor(cat.nombre, activo = categoriaAsset == cat) { categoriaAsset = cat }
                                    }
                                }
                                if (categoriaAsset == CategoriaAsset.MIS_STICKERS) {
                                    val propios = remember(cambios) { CreadorStickers.listarPropios() }
                                    BotonEditorial("+ Crear sticker propio (sin fondo + borde)", flecha = "✦", primario = true) {
                                        mostrarCrearSticker = true
                                    }
                                    if (propios.isEmpty()) {
                                        Text(
                                            "Importa una imagen desde tu galería o desde Drive/stickers para quitarle el fondo y ponerle borde.",
                                            fontFamily = Body, fontSize = 12.sp, color = Muted,
                                        )
                                    } else {
                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(4),
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            items(propios, key = { it.id }) { stk ->
                                                val assetId = "custom:${stk.id}"
                                                Column(
                                                    Modifier.background(Paper).border(1.dp, Line)
                                                        .clickable {
                                                            val nueva = CapaDecoracion(assetId = assetId, x = 0.5f, y = 0.5f)
                                                            guardar(pagina.copy(decoraciones = pagina.decoraciones + nueva))
                                                            panelAbierto = PanelEditor.NINGUNO
                                                            decoSelId = nueva.id
                                                        }.padding(6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                ) {
                                                    VistaAssetDecoracion(assetId, Modifier.size(44.dp))
                                                    Text(stk.nombre, fontFamily = Body, fontSize = 9.sp, color = Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    val itemsCat = remember(categoriaAsset) { CATALOGO_ASSETS.filter { it.categoria == categoriaAsset } }
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(4),
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        items(itemsCat, key = { it.id }) { asset ->
                                            Column(
                                                Modifier.background(Paper).border(1.dp, Line)
                                                    .clickable {
                                                        val nueva = CapaDecoracion(assetId = asset.id, x = 0.5f, y = 0.5f, texto = asset.textoDefecto)
                                                        guardar(pagina.copy(decoraciones = pagina.decoraciones + nueva))
                                                        panelAbierto = PanelEditor.NINGUNO
                                                        decoSelId = nueva.id
                                                    }.padding(6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                VistaAssetDecoracion(asset.id, Modifier.size(44.dp))
                                                Text(asset.nombre, fontFamily = Body, fontSize = 9.sp, color = Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }

                            PanelEditor.PAPEL -> {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MarcoFoto.entries.forEach { m ->
                                        ChipEditor("Marco ${m.nombre}", activo = pagina.marcoPorDefecto == m) {
                                            guardar(pagina.copy(marcoPorDefecto = m))
                                        }
                                    }
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(FondoPapel.entries, key = { it.id }) { f ->
                                        val sel = pagina.fondo == f && pagina.colorFondoPropio == 0L
                                        Row(
                                            Modifier.background(if (sel) Charcoal else Paper).border(1.dp, if (sel) Charcoal else Line)
                                                .clickable { guardar(pagina.copy(fondo = f, colorFondoPropio = 0L)) }.padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(Modifier.size(20.dp).background(Color(f.colorFondo)).border(1.dp, Color(f.colorTinta)))
                                            Text(f.nombre, fontFamily = Body, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (sel) Paper else Charcoal, maxLines = 1)
                                        }
                                    }
                                }
                            }

                            PanelEditor.TEXTO -> {
                                val sugerenciaExif = remember(pagina.id, pagina.fotos, album.id) {
                                    RepositorioAltair.sugerirPieExifPagina(pagina, pagina.paradasRuta)
                                }
                                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CampoRevista("Titular", pagina.titulo, "Título de la página") {
                                        guardar(pagina.copy(titulo = it))
                                    }
                                    CampoRevista("Pie", pagina.pie, "Crónica o pie de foto") {
                                        guardar(pagina.copy(pie = it))
                                    }
                                    if (sugerenciaExif.isNotBlank() && pagina.pie != sugerenciaExif) {
                                        Text(
                                            "✦ Auto-pie EXIF: $sugerenciaExif",
                                            fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                                            color = Acento,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Sand)
                                                .border(1.dp, Acento)
                                                .clickable {
                                                    guardar(pagina.copy(pie = sugerenciaExif))
                                                    Vibra.tic(vista)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.weight(1f)) {
                                            CampoRevista("Nota libre", nuevoTexto, "Etiqueta o fecha suelta…") { nuevoTexto = it }
                                        }
                                        Text(
                                            "+ AÑADIR",
                                            fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 11.sp,
                                            color = SobreAcento,
                                            modifier = Modifier
                                                .background(Acento)
                                                .clickable {
                                                    if (nuevoTexto.isNotBlank()) {
                                                        val ct = CapaTexto(texto = nuevoTexto.trim(), estilo = nuevoEstiloTexto)
                                                        guardar(pagina.copy(textos = pagina.textos + ct))
                                                        nuevoTexto = ""
                                                        panelAbierto = PanelEditor.NINGUNO
                                                        textoSelId = ct.id
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                        )
                                    }
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        EstiloTexto.entries.forEach { st ->
                                            ChipEditor(st.nombre, activo = nuevoEstiloTexto == st) { nuevoEstiloTexto = st }
                                        }
                                    }
                                }
                            }

                            PanelEditor.NINGUNO -> Unit
                        }
                    }
                }
            }

            // DOCK EDITORIAL INFERIOR LIMPIO (5 pestañas)
            Filete(1.dp, Line)
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Paper)
                    .navigationBarsPadding(),
            ) {
                listOf(
                    PanelEditor.DISPOSICION,
                    PanelEditor.FOTOS,
                    PanelEditor.PEGATINAS,
                    PanelEditor.PAPEL,
                    PanelEditor.TEXTO,
                ).forEach { panel ->
                    val activo = panelAbierto == panel
                    Box(
                        Modifier
                            .weight(1f)
                            .background(if (activo) Charcoal else Paper)
                            .clickable {
                                limpiaSeleccion()
                                panelAbierto = if (activo) PanelEditor.NINGUNO else panel
                            }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            panel.etiqueta.uppercase(),
                            fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 0.7.sp,
                            color = if (activo) Paper else Charcoal, maxLines = 1,
                        )
                    }
                }
            }
        }

        // Gestor visual de páginas del álbum (al pulsar PÁG XX / YY ▾)
        if (mostrarGestorPaginas) {
            OverlayGestorPaginas(
                album = album,
                paginas = paginas,
                paginaActualId = pagina.id,
                tokenDrive = tokenDrive,
                onElegirPagina = { idx ->
                    limpiaSeleccion()
                    panelAbierto = PanelEditor.NINGUNO
                    mostrarGestorPaginas = false
                    scope.launch { pagerState.animateScrollToPage(idx.coerceIn(0, paginas.lastIndex)) }
                },
                onNuevaPagina = {
                    val n = RepositorioAltair.creaPagina(album.id)
                    revLocal++
                    mostrarGestorPaginas = false
                    scope.launch {
                        yield()
                        val nuevoIdx = RepositorioAltair.paginasDe(album.id).indexOfFirst { it.id == n.id }
                        if (nuevoIdx >= 0) pagerState.animateScrollToPage(nuevoIdx)
                    }
                },
                onCambioOrden = { revLocal++ },
                onCerrar = { mostrarGestorPaginas = false },
            )
        }

        // Overlay completo de Google Drive (nunca desmonta PantEditor)
        if (mostrarDrivePicker) {
            PantDrive(
                onVolver = { mostrarDrivePicker = false },
                onElegirFoto = { driveId, nombre, miniaturaUrl ->
                    mostrarDrivePicker = false
                    RepositorioAltair.anadirFotosABandeja(
                        album.id,
                        listOf(CapaFoto(driveId = driveId, nombreArchivo = nombre, miniaturaUrl = miniaturaUrl)),
                    )
                    insertaFotoDriveEnHueco(huecoObjetivo, driveId, nombre, miniaturaUrl)
                },
            )
        }

        // Añadir más fotos a la bandeja del álbum (multiselección de Drive)
        if (mostrarDriveAnadirMas) {
            PantDrive(
                onVolver = { mostrarDriveAnadirMas = false },
                onElegirMultiplesFotos = { lista ->
                    mostrarDriveAnadirMas = false
                    val nuevas = lista.map { arch ->
                        CapaFoto(driveId = arch.id, nombreArchivo = arch.nombre, miniaturaUrl = arch.miniatura)
                    }
                    RepositorioAltair.anadirFotosABandeja(album.id, nuevas)
                },
                tituloPersonalizado = "Añadir más fotos",
            )
        }
    }

    // Editor de encuadre para el cuadro de foto seleccionado
    val slotEncuadre = encuadrandoHuecoIdx
    val huecoEncuadre = slotEncuadre?.let { pagina.disposicion.huecos.getOrNull(it) }
    val fotoEncuadre = slotEncuadre?.let { idx -> pagina.fotos.firstOrNull { it.hueco == idx } }
    if (slotEncuadre != null && huecoEncuadre != null && fotoEncuadre != null) {
        val ratioSlot = (huecoEncuadre.ancho * album.formato.ratio) / huecoEncuadre.alto.coerceAtLeast(0.05f)
        EditorEncuadreFoto(
            foto = fotoEncuadre,
            ratioHueco = ratioSlot,
            tokenDrive = tokenDrive,
            tituloContexto = "CUADRO #${slotEncuadre + 1} · ${pagina.disposicion.nombre}",
            alGuardar = { enc ->
                guardar(pagina.copy(fotos = pagina.fotos.map {
                    if (it.id == fotoEncuadre.id) it.copy(encuadre = enc) else it
                }))
            },
            alCerrar = { encuadrandoHuecoIdx = null },
        )
    }

    if (mostrarCrearSticker) {
        DialogoCrearSticker(
            onCerrar = { mostrarCrearSticker = false },
            onStickerCreado = { creado ->
                mostrarCrearSticker = false
                val nueva = CapaDecoracion(assetId = "custom:${creado.id}", x = 0.5f, y = 0.5f)
                guardar(pagina.copy(decoraciones = pagina.decoraciones + nueva))
                panelAbierto = PanelEditor.NINGUNO
                decoSelId = nueva.id
            },
        )
    }

    if (editarRutaAbierto) {
        DialogoEditarRuta(
            album = album,
            pagina = pagina,
            paginasAlbum = paginas,
            onGuardar = { paradas ->
                guardar(pagina.copy(paradasRuta = paradas))
                editarRutaAbierto = false
            },
            onCerrar = { editarRutaAbierto = false },
        )
    }

    if (mostrarAutoMaquetar) {
        DialogoBorradorMagico(
            album = album,
            onElegirCarpetaDrive = { cb -> callbackCarpetaAuto = cb },
            onCompletado = { primeraId ->
                mostrarAutoMaquetar = false
                panelAbierto = PanelEditor.NINGUNO
                revLocal++
                scope.launch {
                    yield()
                    val idx = RepositorioAltair.paginasDe(album.id).indexOfFirst { it.id == primeraId }
                    if (idx >= 0) pagerState.animateScrollToPage(idx)
                }
            },
            onCerrar = { mostrarAutoMaquetar = false },
        )
    }

    if (callbackCarpetaAuto != null) {
        Dialog(
            onDismissRequest = { callbackCarpetaAuto = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            PantDrive(
                onVolver = { callbackCarpetaAuto = null },
                onElegirCarpeta = { id, nombre, _ ->
                    val cb = callbackCarpetaAuto
                    callbackCarpetaAuto = null
                    cb?.invoke(id, nombre)
                },
                tituloPersonalizado = "Carpeta para auto-álbum",
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PanelFotosRapidas(
    album: Album,
    fotosUsadasClaves: Set<String>,
    huecosVaciosCount: Int,
    tokenDrive: String,
    modifier: Modifier = Modifier,
    onElegirCapaBandeja: (CapaFoto) -> Unit,
    onRellenarHuecosVacios: () -> Unit,
    onAnadirMasDrive: () -> Unit,
    onAnadirMasMovil: () -> Unit,
    onAutoMaquetar: () -> Unit,
    onElegirMovil: () -> Unit,
    onExplorarTodoDrive: () -> Unit,
    onElegirArchivoDrive: (GoogleDrive.Archivo) -> Unit,
) {
    val ctx = LocalContext.current
    val vista = LocalView.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios
    val versionCache = CacheMiniaturasDrive.version
    val conectado = DriveAltair.disponible(ctx)

    // 0 = Fotos elegidas del álbum (bandeja), 1 = Carpetas de Drive
    var pestana by remember(album.id) { mutableIntStateOf(if (album.fotosBandeja.isNotEmpty()) 0 else 1) }
    var soloSinUsar by remember(album.id) { mutableStateOf(false) }
    var fotoPreview by remember { mutableStateOf<CapaFoto?>(null) }

    val libresBandeja = remember(album.fotosBandeja, fotosUsadasClaves) {
        album.fotosBandeja.filter { c ->
            val k = if (c.driveId.isNotBlank()) "gd:${c.driveId}" else "loc:${c.rutaLocal}"
            k !in fotosUsadasClaves
        }
    }

    val raizId = remember(cambios) { RepositorioAltair.carpetaRaizDriveId() }
    val raizNombre = remember(cambios) { RepositorioAltair.carpetaRaizDriveNombre().substringAfterLast('/') }
    val carpetasCache = remember(cambios) { RepositorioAltair.carpetasCacheDrive() }

    val carpetasOpciones = remember(raizId, raizNombre, carpetasCache) {
        buildList {
            carpetasCache.forEach { add(it.id to it.nombre) }
            if (raizId.isNotBlank() && none { it.first == raizId }) add(raizId to raizNombre)
            if (isEmpty() && conectado) add("root" to "Mi unidad")
        }
    }

    var carpetaSelId by remember(carpetasOpciones) { mutableStateOf(carpetasOpciones.firstOrNull()?.first.orEmpty()) }
    var fotos by remember { mutableStateOf<List<GoogleDrive.Archivo>>(emptyList()) }
    var cargando by remember { mutableStateOf(false) }

    LaunchedEffect(pestana, carpetaSelId, conectado) {
        if (pestana != 1 || carpetaSelId.isBlank()) {
            return@LaunchedEffect
        }
        val idxLocal = CacheMiniaturasDrive.leeIndiceCache(ctx, carpetaSelId)
        if (idxLocal != null) {
            fotos = idxLocal.filter { !it.carpeta }
            cargando = false
        } else {
            cargando = true
        }
        if (conectado) {
            runCatching { DriveAltair.listarCarpeta(ctx, carpetaSelId) }.onSuccess { lista ->
                fotos = lista.filter { !it.carpeta }
                CacheMiniaturasDrive.guardaIndiceCache(ctx, carpetaSelId, lista)
                if (tokenDrive.isNotBlank()) {
                    scope.launch {
                        for (a in lista.filter { !it.carpeta }.take(30)) {
                            if (CacheMiniaturasDrive.miniaturaLocal(ctx, a.id) == null) {
                                CacheMiniaturasDrive.cachearMiniatura(ctx, a, tokenDrive)
                            }
                        }
                    }
                }
            }
        }
        cargando = false
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BotonAccionFoto(
                "+ Añadir más",
                destacado = true,
                modifier = Modifier.weight(1.05f),
                onClick = { if (conectado) onAnadirMasDrive() else onAnadirMasMovil() },
            )
            BotonAccionFoto(
                "+ Móvil ↑",
                modifier = Modifier.weight(0.9f),
                onClick = if (pestana == 0) onAnadirMasMovil else onElegirMovil,
            )
            BotonAccionFoto(
                "✦ Auto-álbum",
                modifier = Modifier.weight(1.05f),
                onClick = onAutoMaquetar,
            )
        }

        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChipEditor("Del álbum (${album.fotosBandeja.size})", activo = pestana == 0) { pestana = 0 }
            if (pestana == 0 && album.fotosBandeja.isNotEmpty()) {
                ChipEditor("Sin usar (${libresBandeja.size})", activo = soloSinUsar) { soloSinUsar = !soloSinUsar }
            }
            if (pestana == 0 && huecosVaciosCount > 0 && libresBandeja.isNotEmpty()) {
                ChipEditor("⚡ Rellenar ($huecosVaciosCount)", activo = true, onClick = onRellenarHuecosVacios)
            }
            ChipEditor("Drive", activo = pestana == 1) { pestana = 1 }
            if (conectado) {
                ChipEditor("Explorar todo →", activo = false, onClick = onExplorarTodoDrive)
            }
        }

        if (pestana == 0) {
            val mostradas = if (soloSinUsar) libresBandeja else album.fotosBandeja
            if (mostradas.isEmpty()) {
                Text(
                    if (soloSinUsar && album.fotosBandeja.isNotEmpty())
                        "¡Ya has colocado todas las fotos elegidas del álbum! Toca «+ Añadir más» si quieres incluir otras."
                    else
                        "Todavía no hay fotos en la bandeja de este álbum. Toca «+ Añadir más» o «+ Móvil ↑» para cargar fotos.",
                    fontFamily = Body, fontSize = 12.sp, color = Muted,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(mostradas, key = { it.id }) { capa ->
                        val clave = when {
                            capa.driveId.isNotBlank() -> "gd:${capa.driveId}"
                            capa.rutaLocal.isNotBlank() -> "loc:${capa.rutaLocal}"
                            capa.famHash.isNotBlank() -> "fam:${capa.famHash}"
                            else -> "id:${capa.id}"
                        }
                        val yaUsada = clave in fotosUsadasClaves
                        val localFile = remember(capa.id, capa.rutaLocal, capa.driveId, capa.famHash, versionCache, DriveAltair.famImgVersion) {
                            DriveAltair.archivoLocalSiExiste(ctx, capa)
                                ?: capa.driveId.takeIf { it.isNotBlank() }?.let { CacheMiniaturasDrive.miniaturaLocal(ctx, it) }
                                ?: capa.famHash.takeIf { it.isNotBlank() }
                                    ?.let { com.gonzalo.familia.PortadasFamilia.archivo(ctx, it) }
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { java.io.File(it) }
                        }
                        val req = remember(localFile, capa.miniaturaUrl, capa.driveId, tokenDrive) {
                            if (localFile != null) {
                                ImageRequest.Builder(ctx).data(localFile).crossfade(false).build()
                            } else {
                                val url = capa.miniaturaUrl.ifBlank {
                                    if (capa.driveId.isNotBlank()) {
                                        DriveAltair.urlMiniatura(ctx, GoogleDrive.Archivo(capa.driveId, capa.nombreArchivo, false), 360)
                                    } else ""
                                }
                                ImageRequest.Builder(ctx).data(url).apply {
                                    if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
                                }.crossfade(true).build()
                            }
                        }
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .background(Paper)
                                .border(if (yaUsada) 2.dp else 1.dp, if (yaUsada) Acento else Line)
                                .combinedClickable(
                                    onClick = { onElegirCapaBandeja(capa) },
                                    onLongClick = {
                                        Vibra.tic(vista)
                                        fotoPreview = capa
                                    },
                                )
                        ) {
                            AsyncImage(
                                model = req,
                                contentDescription = capa.nombreArchivo,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (yaUsada) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(3.dp)
                                        .size(18.dp)
                                        .background(Acento),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("✓", fontSize = 10.sp, fontWeight = FontWeight.Black, color = SobreAcento)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (carpetasOpciones.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(carpetasOpciones, key = { it.first }) { (id, nombre) ->
                        ChipEditor(nombre, activo = carpetaSelId == id) { carpetaSelId = id }
                    }
                }
            }

            if (!conectado) {
                Text(
                    "Conecta Google Drive en Polaris → Ajustes para ver tus fotos de Drive aquí.",
                    fontFamily = Body, fontSize = 12.sp, color = Muted,
                )
            } else if (cargando && fotos.isEmpty()) {
                Text("Cargando miniaturas de Drive…", fontFamily = Body, fontSize = 12.sp, color = Muted)
            } else if (fotos.isEmpty()) {
                Text(
                    "Sin fotos cacheadas en esta carpeta. Toca «Explorar todo →» o añade carpetas en Ajustes.",
                    fontFamily = Body, fontSize = 12.sp, color = Muted,
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(fotos, key = { it.id }) { foto ->
                        val localThumb = remember(foto.id, versionCache) { CacheMiniaturasDrive.miniaturaLocal(ctx, foto.id) }
                        val urlThumb = remember(foto.id, foto.miniatura) { DriveAltair.urlMiniatura(ctx, foto, 360) }
                        val req = remember(localThumb, urlThumb, tokenDrive) {
                            if (localThumb != null) {
                                ImageRequest.Builder(ctx).data(localThumb).crossfade(false).build()
                            } else {
                                ImageRequest.Builder(ctx).data(urlThumb).apply {
                                    if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
                                }.crossfade(true).build()
                            }
                        }
                        Box(
                            Modifier
                                .aspectRatio(1f)
                                .background(Paper)
                                .border(1.dp, Line)
                                .clickable { onElegirArchivoDrive(foto) }
                        ) {
                            AsyncImage(
                                model = req,
                                contentDescription = foto.nombre,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }

    fotoPreview?.let { capa ->
        val localFile = remember(capa.id, capa.rutaLocal, capa.driveId, capa.famHash) {
            DriveAltair.archivoLocalSiExiste(ctx, capa)
                ?: capa.driveId.takeIf { it.isNotBlank() }?.let { CacheMiniaturasDrive.miniaturaLocal(ctx, it) }
                ?: capa.famHash.takeIf { it.isNotBlank() }?.let { h ->
                    com.gonzalo.familia.PortadasFamilia.archivo(ctx, h).takeIf { it.isNotBlank() }?.let { java.io.File(it) }
                }
        }
        val reqGrande = remember(localFile, capa.miniaturaUrl, capa.driveId, tokenDrive) {
            val urlHi = if (capa.driveId.isNotBlank()) {
                DriveAltair.urlMiniatura(ctx, GoogleDrive.Archivo(capa.driveId, capa.nombreArchivo, false, miniatura = capa.miniaturaUrl), 1400)
            } else ""
            val data: Any? = if (capa.rutaLocal.isNotBlank() && localFile != null) localFile else urlHi.ifBlank { localFile }
            ImageRequest.Builder(ctx).data(data).apply {
                if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
            }.crossfade(true).build()
        }
        Dialog(
            onDismissRequest = { fotoPreview = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xDE0B1215))
                    .clickable { fotoPreview = null }
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = false) {}
                        .background(Paper)
                        .border(1.5.dp, Charcoal)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            capa.nombreArchivo.ifBlank { "Vista previa" },
                            fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Charcoal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        EnlaceRevista("Cerrar ✕", acento = true) { fotoPreview = null }
                    }
                    MarcoPaspartu(
                        Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 440.dp),
                        grosor = 6.dp,
                    ) {
                        AsyncImage(
                            model = reqGrande,
                            contentDescription = capa.nombreArchivo,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    BotonC(
                        texto = "Poner en este cuadro",
                        flecha = "→",
                        fondo = AcentoBloque,
                        letra = SobreBloque,
                    ) {
                        fotoPreview = null
                        onElegirCapaBandeja(capa)
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayGestorPaginas(
    album: Album,
    paginas: List<PaginaAlbum>,
    paginaActualId: String,
    tokenDrive: String,
    onElegirPagina: (Int) -> Unit,
    onNuevaPagina: () -> Unit,
    onCambioOrden: () -> Unit,
    onCerrar: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xD90E1612))
            .clickable(onClick = onCerrar)
            .padding(horizontal = 16.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .clickable(enabled = false) {}
                .background(Paper)
                .border(1.5.dp, Charcoal)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Etiqueta("MAPA DE PÁGINAS (${paginas.size})", color = Acento)
                    Text(album.titulo, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    EnlaceRevista("+ Nueva", acento = true, onClick = onNuevaPagina)
                    EnlaceRevista("Cerrar ✕", onClick = onCerrar)
                }
            }
            Filete(1.dp, Line)
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(paginas, key = { _, p -> p.id }) { idx, pagItem ->
                    val actual = pagItem.id == paginaActualId
                    Column(
                        Modifier
                            .background(Crudo)
                            .border(if (actual) 2.dp else 1.dp, if (actual) Acento else Line)
                            .clickable { onElegirPagina(idx) }
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MiniaturaPagina(
                            pagItem,
                            album.formato,
                            tokenDrive = tokenDrive,
                            filtroAlbum = album.filtroAlbum,
                            album = album,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "PÁG %02d".format(idx + 1),
                                fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp,
                                color = if (actual) Acento else Charcoal,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (idx > 0) {
                                    Text("←", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Charcoal,
                                        modifier = Modifier.clickable {
                                            RepositorioAltair.reordenaPagina(album.id, pagItem.id, -1)
                                            onCambioOrden()
                                        })
                                }
                                if (idx < paginas.lastIndex) {
                                    Text("→", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Charcoal,
                                        modifier = Modifier.clickable {
                                            RepositorioAltair.reordenaPagina(album.id, pagItem.id, +1)
                                            onCambioOrden()
                                        })
                                }
                                Text("⎘", fontSize = 12.sp, color = Acento,
                                    modifier = Modifier.clickable {
                                        RepositorioAltair.duplicaPagina(pagItem)
                                        onCambioOrden()
                                    })
                                if (paginas.size > 1) {
                                    Text("✕", fontSize = 12.sp, color = Peligro,
                                        modifier = Modifier.clickable {
                                            RepositorioAltair.borraPagina(pagItem.id)
                                            onCambioOrden()
                                        })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BotonAccionFoto(
    texto: String,
    modifier: Modifier = Modifier,
    destacado: Boolean = false,
    peligro: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        destacado -> Acento
        peligro -> Paper
        else -> Crudo
    }
    val fg = when {
        destacado -> SobreAcento
        peligro -> Peligro
        else -> Charcoal
    }
    val brd = when {
        destacado -> Acento
        peligro -> Peligro
        else -> Line
    }
    Box(
        modifier
            .background(bg)
            .border(1.dp, brd)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texto,
            fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = fg,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ChipEditor(texto: String, activo: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (activo) AcentoBloque else Paper)
            .border(1.dp, if (activo) AcentoBloque else Line)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(
            texto,
            fontFamily = Body, fontWeight = if (activo) FontWeight.Bold else FontWeight.Medium,
            fontSize = 11.sp, color = if (activo) SobreBloque else Charcoal, maxLines = 1,
        )
    }
}

@Composable
private fun LienzoPaginaInteractivo(
    album: Album,
    pagina: PaginaAlbum,
    formato: FormatoAlbum,
    tokenDrive: String,
    huecoSelIdx: Int?,
    decoSelId: String?,
    textoSelId: String?,
    onEditarMapa: () -> Unit = {},
    onTocarHuecoVacio: (Int) -> Unit,
    onTocarHuecoConFoto: (Int) -> Unit,
    onSeleccionarDeco: (String) -> Unit,
    onTransformarDeco: (id: String, nx: Float, ny: Float, nuevaEscala: Float, nuevaRot: Float) -> Unit,
    onSeleccionarTexto: (String) -> Unit,
    onTransformarTexto: (id: String, nx: Float, ny: Float, nuevoSp: Float, nuevaRot: Float) -> Unit,
) {
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var guiaVertical by remember { mutableStateOf(false) }
    var guiaHorizontal by remember { mutableStateOf(false) }

    val bgColor = Color(if (pagina.colorFondoPropio != 0L) pagina.colorFondoPropio else pagina.fondo.colorFondo)
    val inkColor = Color(pagina.fondo.colorTinta)

    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(formato.ratio)
            .background(bgColor)
            .border(1.dp, Charcoal.copy(alpha = 0.28f))
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
    ) {
        FondoYEspecialPagina(pagina = pagina, factor = 1f, album = album)

        val cw = canvasSize.width.coerceAtLeast(1).toFloat()
        val ch = canvasSize.height.coerceAtLeast(1).toFloat()

        if (pagina.disposicion.especial == EspecialPagina.MAPA_RUTA) {
            val esDoble = pagina.disposicion == DisposicionPagina.MAPA_Y_DOS_FOTOS
            val mapTop = 0.13f
            val mapBot = if (esDoble) 0.52f else 0.86f
            Box(
                Modifier
                    .offset { IntOffset((0.06f * cw).roundToInt(), (mapTop * ch).roundToInt()) }
                    .size(
                        with(density) { (0.88f * cw).toDp() },
                        with(density) { ((mapBot - mapTop) * ch).toDp() },
                    )
                    .clickable { onEditarMapa() }
            )
        }

        // Huecos de fotos con renderizado fiel de encuadre, formas, filtros y sello retro
        pagina.disposicion.huecos.forEachIndexed { idx, hueco ->
            val foto = pagina.fotos.firstOrNull { it.hueco == idx }
            val tieneFoto = foto != null && (foto.driveId.isNotBlank() || foto.rutaLocal.isNotBlank() || foto.miniaturaUrl.isNotBlank())
            val sel = huecoSelIdx == idx

            val px = (hueco.x * cw).roundToInt()
            val py = (hueco.y * ch).roundToInt()
            val pwDp = with(density) { (hueco.ancho * cw).toDp() }
            val phDp = with(density) { (hueco.alto * ch).toDp() }

            Box(
                Modifier
                    .offset { IntOffset(px, py) }
                    .size(pwDp, phDp)
                    .graphicsLayer { rotationZ = hueco.rotacion }
                    .then(if (sel) Modifier.border(2.5.dp, Acento) else Modifier)
                    .clickable {
                        if (tieneFoto) onTocarHuecoConFoto(idx) else onTocarHuecoVacio(idx)
                    }
            ) {
                CuadroFotoEstilizado(
                    foto = foto,
                    marcoDefecto = pagina.marcoPorDefecto,
                    filtroAlbum = album.filtroAlbum,
                    inkColor = inkColor,
                    tokenDrive = tokenDrive,
                    factor = 1f,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        Modifier.fillMaxSize().background(Acento.copy(alpha = 0.08f)).border(1.dp, Acento.copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+ FOTO", fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = inkColor.copy(alpha = 0.6f))
                    }
                }
            }
        }

        SobrecapaEspecialPagina(pagina = pagina)
        TitularYPiePagina(pagina = pagina, factor = 1f)

        // Pegatinas / decoraciones: gestos de 1 dedo (mover) y 2 dedos (pellizcar + rotar) consumidos antes que el Pager
        pagina.decoraciones.forEach { deco ->
            val asset = buscaAsset(deco.assetId)
            val sel = deco.id == decoSelId

            var curX by remember(deco.id, deco.x) { mutableFloatStateOf(deco.x) }
            var curY by remember(deco.id, deco.y) { mutableFloatStateOf(deco.y) }
            var curEscala by remember(deco.id, deco.escala) { mutableFloatStateOf(deco.escala) }
            var curRot by remember(deco.id, deco.rotacion) { mutableFloatStateOf(deco.rotacion) }

            val wPx = (asset.anchoBase / 400f) * cw * curEscala * deco.escalaX
            val hPx = (asset.altoBase / 400f) * cw * curEscala * deco.escalaY
            val wDp = with(density) { wPx.toDp() }
            val hDp = with(density) { hPx.toDp() }

            Box(
                Modifier
                    .offset { IntOffset((curX * cw - wPx / 2f).roundToInt(), (curY * ch - hPx / 2f).roundToInt()) }
                    .size(wDp, hDp)
                    .graphicsLayer { rotationZ = curRot }
                    .then(if (sel) Modifier.border(1.5.dp, Acento) else Modifier)
                    .pointerInput(deco.id, cw, ch) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            var moved = false
                            var panAccX = 0f
                            var panAccY = 0f
                            var lx = curX
                            var ly = curY
                            var le = curEscala
                            var lr = curRot

                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val rot = event.calculateRotation()
                                val pan = event.calculatePan()
                                val dedos = event.changes.count { it.pressed }

                                if (!moved) {
                                    panAccX += pan.x
                                    panAccY += pan.y
                                    if (hypot(panAccX, panAccY) > slop || dedos > 1 || zoom != 1f || rot != 0f) {
                                        moved = true
                                        onSeleccionarDeco(deco.id)
                                    }
                                }
                                if (moved) {
                                    val rawX = (lx + pan.x / cw).coerceIn(0.02f, 0.98f)
                                    val rawY = (ly + pan.y / ch).coerceIn(0.02f, 0.98f)
                                    val snapX = abs(rawX - 0.5f) < 0.02f
                                    val snapY = abs(rawY - 0.5f) < 0.02f
                                    guiaVertical = snapX
                                    guiaHorizontal = snapY
                                    lx = if (snapX) 0.5f else rawX
                                    ly = if (snapY) 0.5f else rawY
                                    le = (le * zoom).coerceIn(0.35f, 3.0f)
                                    lr = (lr + rot) % 360f
                                    curX = lx; curY = ly; curEscala = le; curRot = lr
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } while (event.changes.any { it.pressed })

                            guiaVertical = false
                            guiaHorizontal = false
                            if (moved) {
                                onTransformarDeco(deco.id, lx, ly, le, lr)
                            } else {
                                onSeleccionarDeco(deco.id)
                            }
                        }
                    }
            ) {
                VistaAssetDecoracion(deco.assetId, Modifier.fillMaxSize(), deco.colorHex, deco.texto)
            }
        }

        // Textos libres con gestos de 1/2 dedos consumidos antes que el HorizontalPager
        pagina.textos.forEach { ct ->
            val sel = ct.id == textoSelId
            var curX by remember(ct.id, ct.x) { mutableFloatStateOf(ct.x) }
            var curY by remember(ct.id, ct.y) { mutableFloatStateOf(ct.y) }
            var curSp by remember(ct.id, ct.tamanoSp) { mutableFloatStateOf(ct.tamanoSp) }
            var curRot by remember(ct.id, ct.rotacion) { mutableFloatStateOf(ct.rotacion) }

            Box(
                Modifier
                    .offset { IntOffset((curX * cw - 60f).roundToInt(), (curY * ch - 18f).roundToInt()) }
                    .graphicsLayer { rotationZ = curRot }
                    .then(if (ct.fondoHex != 0L) Modifier.background(Color(ct.fondoHex)) else Modifier)
                    .then(if (sel) Modifier.border(1.5.dp, Acento) else Modifier)
                    .pointerInput(ct.id, cw, ch) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            var moved = false
                            var panAccX = 0f
                            var panAccY = 0f
                            var lx = curX
                            var ly = curY
                            var ls = curSp
                            var lr = curRot

                            do {
                                val event = awaitPointerEvent()
                                val zoom = event.calculateZoom()
                                val rot = event.calculateRotation()
                                val pan = event.calculatePan()
                                val dedos = event.changes.count { it.pressed }

                                if (!moved) {
                                    panAccX += pan.x
                                    panAccY += pan.y
                                    if (hypot(panAccX, panAccY) > slop || dedos > 1 || zoom != 1f || rot != 0f) {
                                        moved = true
                                        onSeleccionarTexto(ct.id)
                                    }
                                }
                                if (moved) {
                                    val rawX = (lx + pan.x / cw).coerceIn(0.05f, 0.95f)
                                    val rawY = (ly + pan.y / ch).coerceIn(0.05f, 0.95f)
                                    val snapX = abs(rawX - 0.5f) < 0.02f
                                    val snapY = abs(rawY - 0.5f) < 0.02f
                                    guiaVertical = snapX
                                    guiaHorizontal = snapY
                                    lx = if (snapX) 0.5f else rawX
                                    ly = if (snapY) 0.5f else rawY
                                    ls = (ls * zoom).coerceIn(10f, 48f)
                                    lr = (lr + rot) % 360f
                                    curX = lx; curY = ly; curSp = ls; curRot = lr
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } while (event.changes.any { it.pressed })

                            guiaVertical = false
                            guiaHorizontal = false
                            if (moved) {
                                onTransformarTexto(ct.id, lx, ly, ls, lr)
                            } else {
                                onSeleccionarTexto(ct.id)
                            }
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    ct.texto,
                    fontFamily = when (ct.estilo) {
                        EstiloTexto.GROTESCA -> Grotesca
                        EstiloTexto.EDITORIAL, EstiloTexto.CURSIVA -> EditorialSerif
                        EstiloTexto.MONO -> FontFamily.Monospace
                    },
                    fontStyle = if (ct.estilo == EstiloTexto.CURSIVA) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (ct.estilo == EstiloTexto.GROTESCA) FontWeight.Black else FontWeight.Medium,
                    fontSize = curSp.sp,
                    color = if (ct.colorHex != 0L) Color(ct.colorHex) else inkColor,
                )
            }
        }

        if (guiaVertical) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(Acento.copy(alpha = 0.75f))
            )
        }
        if (guiaHorizontal) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Acento.copy(alpha = 0.75f))
            )
        }
    }
}
