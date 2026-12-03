package com.gonzalo.cian

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.nucleo.GoogleDrive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class PanelEditor(val etiqueta: String) {
    NINGUNO(""),
    DISPOSICION("Plantilla"),
    FOTOS("Fotos"),
    PEGATINAS("Stickers"),
    PAPEL("Papel"),
    TEXTO("Texto"),
}

private val COLORES_DECORACION = listOf(
    0xFF2D7A62L, 0xFF1E6B75L, 0xFFB43B2AL, 0xFFC45335L,
    0xFF7A4E8CL, 0xFFB8861BL, 0xFF16231DL, 0xFFF4EBD6L,
)

/**
 * Editor de páginas de Altair — rediseño editorial limpio 0.3.0:
 *  - Exclusión mutua estricta: nunca se apilan dos paneles a la vez.
 *  - Al tocar un cuadro con foto aparece una única barra (`Encuadrar`, `Cambiar`, `Marco`, `Quitar`) y
 *    `Encuadrar` abre `EditorEncuadreFoto` a pantalla completa con la proporción exacta del hueco.
 *  - Al tocar un cuadro vacío (o la pestaña `Fotos`) se muestran al instante las miniaturas cacheadas de
 *    las carpetas elegidas en Ajustes junto a la galería del móvil y el explorador completo de Drive.
 *  - Pegatinas con 2 dedos (pellizcar + girar), texto/color editable y ancho/alto independientes en pestaña limpia.
 */
@Composable
fun PantEditor(
    albumId: String,
    paginaIdInicial: String,
    onVolver: () -> Unit,
    onExportarPdf: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios

    val album = remember(albumId, cambios) { RepositorioAltair.album(albumId) }
    val paginas = remember(albumId, cambios) { RepositorioAltair.paginasDe(albumId) }
    var paginaActualId by remember { mutableStateOf(paginaIdInicial) }

    val paginaRemota = remember(paginaActualId, paginas) {
        paginas.firstOrNull { it.id == paginaActualId } ?: paginas.firstOrNull()
    }
    var pag by remember(paginaRemota?.id, paginaRemota?.actualizadaEn) { mutableStateOf(paginaRemota) }
    LaunchedEffect(paginaRemota) { if (paginaRemota != null) pag = paginaRemota }

    var tokenDrive by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { tokenDrive = DriveAltair.tokenValido(ctx) }

    // Estado UI sin apilamientos
    var panelAbierto by remember { mutableStateOf(PanelEditor.NINGUNO) }
    var huecoSelIdx by remember { mutableStateOf<Int?>(null) }
    var mostrarMarcosFoto by remember { mutableStateOf(false) }
    var decoSelId by remember { mutableStateOf<String?>(null) }
    var tabSticker by remember { mutableIntStateOf(0) } // 0 Tamaño y giro · 1 Texto y color
    var textoSelId by remember { mutableStateOf<String?>(null) }

    var huecoObjetivo by remember { mutableIntStateOf(0) }
    var encuadrandoHuecoIdx by remember { mutableStateOf<Int?>(null) }
    var categoriaAsset by remember { mutableStateOf(CategoriaAsset.ILUSTRADOS) }
    var mostrarCrearSticker by remember { mutableStateOf(false) }
    var mostrarDrivePicker by remember { mutableStateOf(false) }
    var mostrarGestorPaginas by remember { mutableStateOf(false) }

    var nuevoTexto by remember { mutableStateOf("") }
    var nuevoEstiloTexto by remember { mutableStateOf(EstiloTexto.GROTESCA) }

    fun limpiaSeleccion() {
        huecoSelIdx = null
        mostrarMarcosFoto = false
        decoSelId = null
        textoSelId = null
    }

    fun guardar(nueva: PaginaAlbum) {
        pag = nueva
        RepositorioAltair.guardaPagina(nueva)
    }

    fun insertaFotoDriveEnHueco(slot: Int, driveId: String, nombre: String, miniaturaUrl: String) {
        val paginaActual = pag ?: return
        val capaInmediata = CapaFoto(
            driveId = driveId,
            nombreArchivo = nombre,
            miniaturaUrl = miniaturaUrl,
            hueco = slot,
        )
        val sinHueco = paginaActual.fotos.filterNot { it.hueco == slot && it.x < 0f }
        val actualizada = paginaActual.copy(fotos = sinHueco + capaInmediata)
        guardar(actualizada)
        val totalHuecos = actualizada.disposicion.huecos.size.coerceAtLeast(1)
        huecoObjetivo = (slot + 1) % totalHuecos
        scope.launch {
            val cached = DriveAltair.descargaFotoCache(ctx, driveId, miniaturaUrl)
            if (cached != null) {
                val latest = RepositorioAltair.pagina(actualizada.id) ?: actualizada
                val conLocal = latest.copy(fotos = latest.fotos.map {
                    if (it.id == capaInmediata.id) it.copy(rutaLocal = cached.absolutePath) else it
                })
                guardar(conLocal)
            }
        }
    }

    val pickerGaleria = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        val p = pag ?: return@rememberLauncherForActivityResult
        val a = album ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            var actual = p
            var slot = huecoObjetivo
            val numHuecos = actual.disposicion.huecos.size.coerceAtLeast(1)
            for (uri in uris) {
                val capa = DriveAltair.importarYSubirFotoMovil(ctx, uri, a).copy(hueco = slot)
                val sinHueco = actual.fotos.filterNot { it.hueco == slot && it.x < 0f }
                actual = actual.copy(fotos = sinHueco + capa)
                guardar(actual)
                slot = (slot + 1) % numHuecos
            }
            huecoObjetivo = slot
        }
    }

    if (album == null || pag == null) {
        Box(Modifier.fillMaxSize().background(Paper), contentAlignment = Alignment.Center) {
            BotonC("Volver", modifier = Modifier.width(180.dp), onClick = onVolver)
        }
        return
    }

    val pagina = pag!!
    val idxPagina = paginas.indexOfFirst { it.id == pagina.id }.coerceAtLeast(0)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Paper)) {
            // Cabecera editorial oscura limpia con stepper de páginas
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Charcoal)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnlaceRevista("← Álbum", color = Paper.copy(alpha = 0.84f), onClick = onVolver)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        "‹",
                        fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 20.sp,
                        color = if (idxPagina > 0) Paper else Paper.copy(alpha = 0.25f),
                        modifier = Modifier
                            .clickable(enabled = idxPagina > 0) {
                                limpiaSeleccion()
                                panelAbierto = PanelEditor.NINGUNO
                                paginaActualId = paginas[idxPagina - 1].id
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .background(Paper.copy(alpha = 0.1f))
                            .clickable { mostrarGestorPaginas = true }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            "PÁG %02d / %02d ▾".format(idxPagina + 1, paginas.size),
                            fontFamily = Grotesca, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Paper,
                        )
                    }
                    Text(
                        "›",
                        fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 20.sp,
                        color = if (idxPagina < paginas.lastIndex) Paper else Paper.copy(alpha = 0.25f),
                        modifier = Modifier
                            .clickable(enabled = idxPagina < paginas.lastIndex) {
                                limpiaSeleccion()
                                panelAbierto = PanelEditor.NINGUNO
                                paginaActualId = paginas[idxPagina + 1].id
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Text(
                        "+",
                        fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 17.sp,
                        color = AcentoCabecera,
                        modifier = Modifier
                            .clickable {
                                limpiaSeleccion()
                                panelAbierto = PanelEditor.NINGUNO
                                val n = RepositorioAltair.creaPagina(album.id)
                                paginaActualId = n.id
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                EnlaceRevista("PDF →", color = AcentoCabecera) { onExportarPdf(album.id) }
            }

            if (DriveAltair.estadoSubida.isNotBlank()) {
                Box(Modifier.fillMaxWidth().background(Crudo).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(DriveAltair.estadoSubida, fontFamily = Body, fontSize = 11.sp, color = Acento, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // ESCENARIO CENTRAL DEL LIENZO
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Sand.copy(alpha = 0.5f))
                    .clickable {
                        limpiaSeleccion()
                        panelAbierto = PanelEditor.NINGUNO
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                LienzoPaginaInteractivo(
                    pagina = pagina,
                    formato = album.formato,
                    tokenDrive = tokenDrive,
                    huecoSelIdx = huecoSelIdx,
                    decoSelId = decoSelId,
                    textoSelId = textoSelId,
                    onTocarHuecoVacio = { h ->
                        limpiaSeleccion()
                        huecoObjetivo = h
                        panelAbierto = PanelEditor.FOTOS
                    },
                    onTocarHuecoConFoto = { h ->
                        val estabaSel = huecoSelIdx == h
                        limpiaSeleccion()
                        if (!estabaSel) {
                            huecoSelIdx = h
                            huecoObjetivo = h
                            panelAbierto = PanelEditor.NINGUNO
                        }
                    },
                    onSeleccionarDeco = { id ->
                        huecoSelIdx = null
                        mostrarMarcosFoto = false
                        textoSelId = null
                        panelAbierto = PanelEditor.NINGUNO
                        decoSelId = id
                    },
                    onTransformarDeco = { id, nx, ny, nuevaEscala, nuevaRot ->
                        val act = pagina.copy(decoraciones = pagina.decoraciones.map {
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
                        huecoSelIdx = null
                        mostrarMarcosFoto = false
                        decoSelId = null
                        panelAbierto = PanelEditor.NINGUNO
                        textoSelId = id
                    },
                    onTransformarTexto = { id, nx, ny, nuevoSp, nuevaRot ->
                        val act = pagina.copy(textos = pagina.textos.map {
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
                            EnlaceRevista("Listo ✓") { limpiaSeleccion() }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BotonAccionFoto("✥ Encuadrar", destacado = true, modifier = Modifier.weight(1.1f)) {
                                encuadrandoHuecoIdx = slotIdx
                            }
                            BotonAccionFoto("⇄ Cambiar", modifier = Modifier.weight(1f)) {
                                limpiaSeleccion()
                                huecoObjetivo = slotIdx
                                panelAbierto = PanelEditor.FOTOS
                            }
                            BotonAccionFoto("▢ Marco", destacado = mostrarMarcosFoto, modifier = Modifier.weight(0.95f)) {
                                mostrarMarcosFoto = !mostrarMarcosFoto
                            }
                            BotonAccionFoto("✕ Quitar", peligro = true, modifier = Modifier.weight(0.9f)) {
                                guardar(pagina.copy(fotos = pagina.fotos.filterNot { it.hueco == slotIdx }))
                                limpiaSeleccion()
                            }
                        }
                        if (mostrarMarcosFoto) {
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
                            }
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
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "ELIMINAR",
                                    fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, color = Color(0xFFB43B2A),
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
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    "BORRAR",
                                    fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, color = Color(0xFFB43B2A),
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
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 285.dp)
                            .background(Crudo)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Etiqueta(
                                when (panelAbierto) {
                                    PanelEditor.FOTOS -> "AÑADIR FOTO AL CUADRO #${huecoObjetivo + 1}"
                                    PanelEditor.DISPOSICION -> "DISEÑO DE PÁGINA (12 PLANTILLAS)"
                                    PanelEditor.PEGATINAS -> "STICKERS, WASHI Y DECORACIÓN"
                                    PanelEditor.PAPEL -> "FONDO DE PAPEL Y MARCO DE FOTOS"
                                    PanelEditor.TEXTO -> "TITULAR, PIE Y TEXTO LIBRE"
                                    PanelEditor.NINGUNO -> ""
                                },
                                color = Acento,
                            )
                            EnlaceRevista("Cerrar ✕") { panelAbierto = PanelEditor.NINGUNO }
                        }

                        when (panelAbierto) {
                            PanelEditor.DISPOSICION -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(DisposicionPagina.entries, key = { it.id }) { disp ->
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
                                                "${disp.huecos.size} fotos",
                                                fontFamily = Body, fontSize = 9.sp,
                                                color = if (sel) SobreBloque.copy(alpha = 0.8f) else Muted,
                                            )
                                        }
                                    }
                                }
                            }

                            PanelEditor.FOTOS -> {
                                PanelFotosRapidas(
                                    tokenDrive = tokenDrive,
                                    onElegirMovil = { pickerGaleria.launch("image/*") },
                                    onExplorarTodoDrive = { mostrarDrivePicker = true },
                                    onElegirArchivoDrive = { arch ->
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
                                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CampoRevista("Titular", pagina.titulo, "Título de la página") {
                                        guardar(pagina.copy(titulo = it))
                                    }
                                    CampoRevista("Pie", pagina.pie, "Crónica o pie de foto") {
                                        guardar(pagina.copy(pie = it))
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
                onElegirPagina = { pId ->
                    limpiaSeleccion()
                    panelAbierto = PanelEditor.NINGUNO
                    paginaActualId = pId
                    mostrarGestorPaginas = false
                },
                onNuevaPagina = {
                    val n = RepositorioAltair.creaPagina(album.id)
                    paginaActualId = n.id
                    mostrarGestorPaginas = false
                },
                onCerrar = { mostrarGestorPaginas = false },
            )
        }

        // Overlay completo de Google Drive (nunca desmonta PantEditor)
        if (mostrarDrivePicker) {
            PantDrive(
                onVolver = { mostrarDrivePicker = false },
                onElegirFoto = { driveId, nombre, miniaturaUrl ->
                    mostrarDrivePicker = false
                    insertaFotoDriveEnHueco(huecoObjetivo, driveId, nombre, miniaturaUrl)
                },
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
}

@Composable
private fun PanelFotosRapidas(
    tokenDrive: String,
    onElegirMovil: () -> Unit,
    onExplorarTodoDrive: () -> Unit,
    onElegirArchivoDrive: (GoogleDrive.Archivo) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios
    val versionCache = CacheMiniaturasDrive.version
    val conectado = DriveAltair.disponible(ctx)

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

    LaunchedEffect(carpetaSelId, conectado) {
        if (carpetaSelId.isBlank()) {
            fotos = emptyList()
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

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonAccionFoto("Galería del móvil ↑", destacado = true, modifier = Modifier.weight(1f), onClick = onElegirMovil)
            BotonAccionFoto("Explorar todo Drive →", modifier = Modifier.weight(1f), onClick = onExplorarTodoDrive)
        }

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
                "Sin fotos cacheadas en esta carpeta. Toca «Explorar todo Drive» o añade carpetas en Ajustes.",
                fontFamily = Body, fontSize = 12.sp, color = Muted,
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.heightIn(max = 170.dp),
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

@Composable
private fun OverlayGestorPaginas(
    album: Album,
    paginas: List<PaginaAlbum>,
    paginaActualId: String,
    tokenDrive: String,
    onElegirPagina: (String) -> Unit,
    onNuevaPagina: () -> Unit,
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
                            .clickable { onElegirPagina(pagItem.id) }
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MiniaturaPagina(pagItem, album.formato, tokenDrive = tokenDrive, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "PÁG %02d".format(idx + 1),
                                fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp,
                                color = if (actual) Acento else Charcoal,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (idx > 0) {
                                    Text("←", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Charcoal,
                                        modifier = Modifier.clickable { RepositorioAltair.reordenaPagina(album.id, pagItem.id, -1) })
                                }
                                if (idx < paginas.lastIndex) {
                                    Text("→", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Charcoal,
                                        modifier = Modifier.clickable { RepositorioAltair.reordenaPagina(album.id, pagItem.id, +1) })
                                }
                                Text("⎘", fontSize = 12.sp, color = Acento,
                                    modifier = Modifier.clickable { RepositorioAltair.duplicaPagina(pagItem) })
                                if (paginas.size > 1) {
                                    Text("✕", fontSize = 12.sp, color = Color(0xFFB43B2A),
                                        modifier = Modifier.clickable {
                                            RepositorioAltair.borraPagina(pagItem.id)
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
        peligro -> Color(0xFFB43B2A)
        else -> Charcoal
    }
    val brd = when {
        destacado -> Acento
        peligro -> Color(0xFFB43B2A)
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
    pagina: PaginaAlbum,
    formato: FormatoAlbum,
    tokenDrive: String,
    huecoSelIdx: Int?,
    decoSelId: String?,
    textoSelId: String?,
    onTocarHuecoVacio: (Int) -> Unit,
    onTocarHuecoConFoto: (Int) -> Unit,
    onSeleccionarDeco: (String) -> Unit,
    onTransformarDeco: (id: String, nx: Float, ny: Float, nuevaEscala: Float, nuevaRot: Float) -> Unit,
    onSeleccionarTexto: (String) -> Unit,
    onTransformarTexto: (id: String, nx: Float, ny: Float, nuevoSp: Float, nuevaRot: Float) -> Unit,
) {
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    val bgColor = Color(if (pagina.colorFondoPropio != 0L) pagina.colorFondoPropio else pagina.fondo.colorFondo)
    val inkColor = Color(pagina.fondo.colorTinta)
    val patColor = Color(pagina.fondo.colorPatron)

    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(formato.ratio)
            .background(bgColor)
            .border(1.dp, Charcoal.copy(alpha = 0.28f))
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            when (pagina.fondo.patron) {
                PatronPapel.CUADRICULA -> {
                    val step = size.width * 0.055f
                    var x = step; while (x < size.width) { drawLine(patColor, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
                    var y = step; while (y < size.height) { drawLine(patColor, Offset(0f, y), Offset(size.width, y), 1f); y += step }
                }
                PatronPapel.PUNTOS -> {
                    val step = size.width * 0.055f
                    var x = step; while (x < size.width) {
                        var y = step; while (y < size.height) { drawCircle(patColor, 2f, Offset(x, y)); y += step }
                        x += step
                    }
                }
                PatronPapel.MARCO_EDITORIAL -> {
                    val pad = size.width * 0.035f
                    drawRect(patColor, topLeft = Offset(pad, pad), size = Size(size.width - pad * 2, size.height - pad * 2), style = Stroke(2f))
                }
                else -> Unit
            }
        }

        if (pagina.disposicion.esCarrete35mm) {
            Box(
                Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.58f)
                    .align(Alignment.Center)
                    .background(Color(0xFF14181A))
            )
        }

        val cw = canvasSize.width.coerceAtLeast(1).toFloat()
        val ch = canvasSize.height.coerceAtLeast(1).toFloat()

        // Huecos de fotos con renderizado fiel de encuadre (ImagenFotoEncuadrada)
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
                val marco = if (foto?.marco?.isNotBlank() == true) MarcoFoto.de(foto.marco) else pagina.marcoPorDefecto
                val boxMod = when (marco) {
                    MarcoFoto.PASPARTU -> Modifier.fillMaxSize().background(PASPARTU_CREMA).padding(5.dp)
                    MarcoFoto.POLAROID -> Modifier.fillMaxSize().background(Color(0xFFFAF8F2)).border(1.dp, Color(0x2216231D))
                        .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 18.dp)
                    MarcoFoto.FILM_35MM -> Modifier.fillMaxSize().background(Color(0xFF14181A)).padding(horizontal = 3.dp, vertical = 9.dp)
                    MarcoFoto.BORDE_TINTA -> Modifier.fillMaxSize().border(1.5.dp, inkColor)
                    MarcoFoto.SIN_MARCO -> Modifier.fillMaxSize()
                }
                Box(boxMod, contentAlignment = Alignment.Center) {
                    if (tieneFoto && foto != null) {
                        ImagenFotoEncuadrada(
                            foto = foto,
                            modifier = Modifier.fillMaxSize(),
                            tokenDrive = tokenDrive,
                        )
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(Acento.copy(alpha = 0.08f)).border(1.dp, Acento.copy(alpha = 0.3f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("+ FOTO", fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = inkColor.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }

        if (pagina.titulo.isNotBlank()) {
            val align = when (pagina.disposicion) {
                DisposicionPagina.PORTADA_EDITORIAL -> Alignment.BottomStart
                DisposicionPagina.TITULAR_CITA -> Alignment.CenterStart
                else -> Alignment.TopStart
            }
            val pad = when (pagina.disposicion) {
                DisposicionPagina.PORTADA_EDITORIAL -> PaddingValues(start = 18.dp, bottom = 36.dp, end = 18.dp)
                else -> PaddingValues(start = 18.dp, top = 12.dp, end = 18.dp)
            }
            Text(
                pagina.titulo,
                fontFamily = Grotesca,
                fontWeight = FontWeight.Black,
                fontSize = if (pagina.disposicion == DisposicionPagina.TITULAR_CITA) 26.sp else 18.sp,
                color = inkColor,
                maxLines = 2,
                modifier = Modifier.align(align).padding(pad),
            )
        }
        if (pagina.pie.isNotBlank()) {
            Text(
                pagina.pie,
                fontFamily = EditorialSerif,
                fontStyle = FontStyle.Italic,
                fontSize = 11.sp,
                color = inkColor.copy(alpha = 0.78f),
                maxLines = 2,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 14.dp, end = 18.dp),
            )
        }

        // Pegatinas / decoraciones con gestos de 2 dedos (pellizcar + rotar + arrastrar) y escala independiente X/Y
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
                    .clickable { onSeleccionarDeco(deco.id) }
                    .pointerInput(deco.id, cw, ch) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            onSeleccionarDeco(deco.id)
                            curX = (curX + pan.x / cw).coerceIn(0.02f, 0.98f)
                            curY = (curY + pan.y / ch).coerceIn(0.02f, 0.98f)
                            curEscala = (curEscala * zoom).coerceIn(0.35f, 3.0f)
                            curRot = (curRot + rotation) % 360f
                            onTransformarDeco(deco.id, curX, curY, curEscala, curRot)
                        }
                    }
            ) {
                VistaAssetDecoracion(deco.assetId, Modifier.fillMaxSize(), deco.colorHex, deco.texto)
            }
        }

        // Textos libres con gestos de 2 dedos (pellizcar + rotar + arrastrar)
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
                    .clickable { onSeleccionarTexto(ct.id) }
                    .pointerInput(ct.id, cw, ch) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            onSeleccionarTexto(ct.id)
                            curX = (curX + pan.x / cw).coerceIn(0.05f, 0.95f)
                            curY = (curY + pan.y / ch).coerceIn(0.05f, 0.95f)
                            curSp = (curSp * zoom).coerceIn(10f, 48f)
                            curRot = (curRot + rotation) % 360f
                            onTransformarTexto(ct.id, curX, curY, curSp, curRot)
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
    }
}
