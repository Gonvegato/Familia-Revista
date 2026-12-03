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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class PanelEditor { NINGUNO, DISPOSICION, FOTOS, PEGATINAS, PAPEL, TEXTO, PAGINAS }

private val COLORES_DECORACION = listOf(
    0xFF2D7A62L, 0xFF1E6B75L, 0xFFB9382CL, 0xFFC45335L,
    0xFF803D6BL, 0xFFD99A26L, 0xFF16231DL, 0xFFF4EBD6L,
)

/**
 * Editor híbrido de páginas de Altair:
 *  - Selector de Google Drive superpuesto (`overlay`) para que NUNCA se cancele la inserción de fotos.
 *  - Fotos de Drive visibles al instante (vía miniatura autenticada) mientras se cachean para el PDF.
 *  - Gestos con dos dedos (`detectTransformGestures`) para escalar, rotar y mover pegatinas y textos.
 *  - Sliders independientes de **Ancho (`escalaX`)** y **Alto (`escalaY`)** (ideal para cintas washi y etiquetas).
 *  - Edición en vivo del texto y color dentro de etiquetas, sellos, billetes y notas adhesivas.
 */
@Composable
fun PantEditor(
    albumId: String,
    paginaIdInicial: String,
    onVolver: () -> Unit,
    onExportarPdf: (String) -> Unit,
) {
    val t = LocalTonos.current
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

    var panelAbierto by remember { mutableStateOf(PanelEditor.NINGUNO) }
    var decoSelId by remember { mutableStateOf<String?>(null) }
    var textoSelId by remember { mutableStateOf<String?>(null) }
    var huecoObjetivo by remember { mutableStateOf(0) }
    var categoriaAsset by remember { mutableStateOf(CategoriaAsset.ILUSTRADOS) }
    var mostrarCrearSticker by remember { mutableStateOf(false) }
    var mostrarDrivePicker by remember { mutableStateOf(false) }
    var nuevoTexto by remember { mutableStateOf("") }
    var nuevoEstiloTexto by remember { mutableStateOf(EstiloTexto.GROTESCA) }

    fun guardar(nueva: PaginaAlbum) {
        pag = nueva
        RepositorioAltair.guardaPagina(nueva)
    }

    // Selector de fotos desde la galería del móvil → subida automática a Google Drive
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
        }
    }

    if (album == null || pag == null) {
        Box(Modifier.fillMaxSize().background(t.papel), contentAlignment = Alignment.Center) {
            BotonEditorial("Volver", onClick = onVolver, modifier = Modifier.width(180.dp))
        }
        return
    }

    val pagina = pag!!
    val idxPagina = paginas.indexOfFirst { it.id == pagina.id }.coerceAtLeast(0)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(t.papel)) {
            // Barra superior editorial del editor
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(t.cabeceraFondo)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnlaceRevista("← Ficha", color = t.cabeceraTinta, onClick = onVolver)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "PÁG %02d / %02d".format(idxPagina + 1, paginas.size),
                        fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                        color = t.cabeceraTinta,
                    )
                    Text(
                        album.formato.etiquetaCorta + if (DriveAltair.subiendoAhora) " · SUBIENDO…" else "",
                        fontFamily = Cuerpo, fontSize = 10.sp, color = t.acentoBrillante,
                    )
                }
                Box(
                    Modifier.background(t.acento).clickable { onExportarPdf(album.id) }.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("PDF →", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.sobreAcento)
                }
            }

            if (DriveAltair.estadoSubida.isNotBlank()) {
                Box(Modifier.fillMaxWidth().background(t.arena).padding(horizontal = 16.dp, vertical = 5.dp)) {
                    Text(DriveAltair.estadoSubida, fontFamily = Cuerpo, fontSize = 11.sp, color = t.apagado, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // ESCENARIO DEL LIENZO (respeta formato 3:4, 4:3 o 1:1)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(t.arena)
                    .clickable { decoSelId = null; textoSelId = null }
                    .padding(14.dp),
                contentAlignment = Alignment.Center,
            ) {
                LienzoPaginaInteractivo(
                    pagina = pagina,
                    formato = album.formato,
                    tokenDrive = tokenDrive,
                    decoSelId = decoSelId,
                    textoSelId = textoSelId,
                    onTocarHueco = { h ->
                        huecoObjetivo = h
                        panelAbierto = PanelEditor.FOTOS
                    },
                    onSeleccionarDeco = { id -> decoSelId = id; textoSelId = null },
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
                    onSeleccionarTexto = { id -> textoSelId = id; decoSelId = null },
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

            // BARRA CONTEXTUAL DE PEGATINA SELECCIONADA (Texto editable + Ancho/Alto independientes + Rotar + Color)
            val decoSel = pagina.decoraciones.firstOrNull { it.id == decoSelId }
            if (decoSel != null) {
                val assetSel = buscaAsset(decoSel.assetId)
                val soportaTexto = assetSel.textoDefecto.isNotEmpty() || assetSel.id.startsWith("sello_") || assetSel.id in setOf("billete_tren", "nota_adhesiva", "etiqueta_papel")
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(t.crudo)
                        .border(1.5.dp, t.tinta)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${assetSel.nombre.uppercase()} · PELLIZCA CON 2 DEDOS",
                            fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 10.5.sp, color = t.acento, letterSpacing = 0.6.sp,
                        )
                        Text(
                            "ELIMINAR", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = Color(0xFFB9382C),
                            modifier = Modifier.clickable {
                                guardar(pagina.copy(decoraciones = pagina.decoraciones.filterNot { it.id == decoSel.id }))
                                decoSelId = null
                            }.padding(4.dp),
                        )
                    }

                    // Campo para cambiar el texto dentro de etiquetas, sellos, billetes y notas adhesivas
                    if (soportaTexto) {
                        OutlinedTextField(
                            value = decoSel.texto.ifBlank { assetSel.textoDefecto },
                            onValueChange = { txt ->
                                guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                    if (it.id == decoSel.id) it.copy(texto = txt) else it
                                }))
                            },
                            label = { Text("Texto de la etiqueta / sello", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Sliders independientes de ANCHO (escalaX), ALTO (escalaY) y ROTACIÓN
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Ancho (${(decoSel.escalaX * 100).roundToInt()}%)", fontSize = 10.sp, color = t.apagado, fontWeight = FontWeight.Bold)
                            Slider(
                                value = decoSel.escalaX,
                                onValueChange = { sx ->
                                    guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                        if (it.id == decoSel.id) it.copy(escalaX = sx) else it
                                    }))
                                },
                                valueRange = 0.4f..3.2f,
                                colors = SliderDefaults.colors(thumbColor = t.acento, activeTrackColor = t.acento),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Alto (${(decoSel.escalaY * 100).roundToInt()}%)", fontSize = 10.sp, color = t.apagado, fontWeight = FontWeight.Bold)
                            Slider(
                                value = decoSel.escalaY,
                                onValueChange = { sy ->
                                    guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                        if (it.id == decoSel.id) it.copy(escalaY = sy) else it
                                    }))
                                },
                                valueRange = 0.4f..3.2f,
                                colors = SliderDefaults.colors(thumbColor = t.acento, activeTrackColor = t.acento),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Girar (${decoSel.rotacion.roundToInt()}°)", fontSize = 10.sp, color = t.apagado, fontWeight = FontWeight.Bold)
                            Slider(
                                value = decoSel.rotacion,
                                onValueChange = { r ->
                                    guardar(pagina.copy(decoraciones = pagina.decoraciones.map {
                                        if (it.id == decoSel.id) it.copy(rotacion = r) else it
                                    }))
                                },
                                valueRange = -180f..180f,
                                colors = SliderDefaults.colors(thumbColor = t.acento, activeTrackColor = t.acento),
                            )
                        }
                    }

                    // Selector de color para assets vectoriales (cintas washi, sellos, etiquetas, etc.)
                    if (assetSel.archivoAsset.isBlank() && !decoSel.assetId.startsWith("custom:")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("COLOR", fontSize = 9.sp, fontWeight = FontWeight.Black, color = t.apagado)
                            COLORES_DECORACION.forEach { hex ->
                                val sel = decoSel.colorHex == hex
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .background(Color(hex))
                                        .border(if (sel) 2.dp else 1.dp, if (sel) t.acento else t.tinta)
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

            // BARRA CONTEXTUAL DE TEXTO LIBRE SELECCIONADO
            val txtSel = pagina.textos.firstOrNull { it.id == textoSelId }
            if (txtSel != null) {
                Column(
                    Modifier.fillMaxWidth().background(t.crudo).border(1.5.dp, t.tinta).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("TEXTO LIBRE · PELLIZCA PARA ESCALAR/GIRAR", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 10.sp, color = t.acento)
                        Text("BORRAR", fontWeight = FontWeight.Black, fontSize = 11.sp, color = Color(0xFFB9382C), modifier = Modifier.clickable {
                            guardar(pagina.copy(textos = pagina.textos.filterNot { it.id == txtSel.id }))
                            textoSelId = null
                        }.padding(4.dp))
                    }
                    OutlinedTextField(
                        value = txtSel.texto,
                        onValueChange = { v ->
                            guardar(pagina.copy(textos = pagina.textos.map { if (it.id == txtSel.id) it.copy(texto = v) else it }))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // PANEL DESPLEGABLE DEL EDITOR
            if (panelAbierto != PanelEditor.NINGUNO) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .background(t.crudo)
                        .border(1.5.dp, t.tinta)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when (panelAbierto) {
                        PanelEditor.DISPOSICION -> {
                            Text("ELIGE DISPOSICIÓN DE PÁGINA (12)", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento)
                            LazyVerticalGrid(columns = GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(DisposicionPagina.entries) { disp ->
                                    val sel = pagina.disposicion == disp
                                    Column(
                                        Modifier.background(if (sel) t.acento else t.papel).border(1.dp, t.tinta)
                                            .clickable { guardar(pagina.copy(disposicion = disp)) }.padding(8.dp),
                                    ) {
                                        Text(disp.nombre, fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (sel) t.sobreAcento else t.tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${disp.huecos.size} fotos", fontFamily = Cuerpo, fontSize = 10.sp, color = if (sel) t.sobreAcento.copy(alpha = 0.8f) else t.apagado)
                                    }
                                }
                            }
                        }

                        PanelEditor.FOTOS -> {
                            Text("AÑADIR FOTOS (HUECO #${huecoObjetivo + 1})", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento)
                            BotonEditorial("Subir desde galería (→ Drive auto)", flecha = "↑", primario = true) {
                                pickerGaleria.launch("image/*")
                            }
                            BotonEditorial("Elegir foto desde Google Drive", flecha = "☁", primario = false) {
                                mostrarDrivePicker = true
                            }
                            Text("MARCO DE LAS FOTOS", fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = t.apagado)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MarcoFoto.entries.forEach { m ->
                                    val sel = pagina.marcoPorDefecto == m
                                    Box(
                                        Modifier.background(if (sel) t.acento else t.papel).border(1.dp, t.tinta)
                                            .clickable { guardar(pagina.copy(marcoPorDefecto = m)) }.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(m.nombre, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sel) t.sobreAcento else t.tinta)
                                    }
                                }
                            }
                        }

                        PanelEditor.PEGATINAS -> {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CategoriaAsset.entries.forEach { cat ->
                                    val sel = categoriaAsset == cat
                                    Box(
                                        Modifier.background(if (sel) t.acento else t.papel).border(1.dp, t.tinta)
                                            .clickable { categoriaAsset = cat }.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(cat.nombre, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sel) t.sobreAcento else t.tinta)
                                    }
                                }
                            }
                            if (categoriaAsset == CategoriaAsset.MIS_STICKERS) {
                                val propios = remember(cambios) { CreadorStickers.listarPropios() }
                                BotonEditorial("+ Crear sticker propio (sin fondo + borde)", flecha = "✦", primario = true) {
                                    mostrarCrearSticker = true
                                }
                                if (propios.isEmpty()) {
                                    Text("Añade una imagen desde tu móvil o desde Drive/stickers para recortarle el fondo y ponerle borde.", fontSize = 11.sp, color = t.apagado)
                                } else {
                                    LazyVerticalGrid(columns = GridCells.Fixed(4), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(propios, key = { it.id }) { stk ->
                                            val assetId = "custom:${stk.id}"
                                            Column(
                                                Modifier.background(t.papel).border(1.dp, t.linea)
                                                    .clickable {
                                                        val nueva = CapaDecoracion(assetId = assetId, x = 0.5f, y = 0.5f)
                                                        guardar(pagina.copy(decoraciones = pagina.decoraciones + nueva))
                                                        decoSelId = nueva.id
                                                    }.padding(6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                            ) {
                                                VistaAssetDecoracion(assetId, Modifier.size(44.dp))
                                                Text(stk.nombre, fontSize = 9.sp, color = t.tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            } else {
                                val itemsCat = remember(categoriaAsset) { CATALOGO_ASSETS.filter { it.categoria == categoriaAsset } }
                                LazyVerticalGrid(columns = GridCells.Fixed(4), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(itemsCat) { asset ->
                                        Column(
                                            Modifier.background(t.papel).border(1.dp, t.linea)
                                                .clickable {
                                                    val nueva = CapaDecoracion(assetId = asset.id, x = 0.5f, y = 0.5f, texto = asset.textoDefecto)
                                                    guardar(pagina.copy(decoraciones = pagina.decoraciones + nueva))
                                                    decoSelId = nueva.id
                                                }.padding(6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            VistaAssetDecoracion(asset.id, Modifier.size(44.dp))
                                            Text(asset.nombre, fontSize = 9.sp, color = t.tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }

                        PanelEditor.PAPEL -> {
                            Text("TEXTURA Y COLOR DE PAPEL", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento)
                            LazyVerticalGrid(columns = GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(FondoPapel.entries) { f ->
                                    val sel = pagina.fondo == f && pagina.colorFondoPropio == 0L
                                    Row(
                                        Modifier.background(if (sel) t.acento else t.papel).border(1.dp, t.tinta)
                                            .clickable { guardar(pagina.copy(fondo = f, colorFondoPropio = 0L)) }.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(Modifier.size(20.dp).background(Color(f.colorFondo)).border(1.dp, Color(f.colorTinta)))
                                        Text(f.nombre, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (sel) t.sobreAcento else t.tinta, maxLines = 1)
                                    }
                                }
                            }
                        }

                        PanelEditor.TEXTO -> {
                            OutlinedTextField(
                                value = pagina.titulo,
                                onValueChange = { guardar(pagina.copy(titulo = it)) },
                                label = { Text("Titular de la página") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = pagina.pie,
                                onValueChange = { guardar(pagina.copy(pie = it)) },
                                label = { Text("Pie de foto o crónica") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = nuevoTexto, onValueChange = { nuevoTexto = it },
                                    placeholder = { Text("Texto libre arrastrable…", fontSize = 12.sp) },
                                    singleLine = true, modifier = Modifier.weight(1f),
                                )
                                Box(
                                    Modifier.background(t.acento).clickable {
                                        if (nuevoTexto.isNotBlank()) {
                                            val ct = CapaTexto(texto = nuevoTexto.trim(), estilo = nuevoEstiloTexto)
                                            guardar(pagina.copy(textos = pagina.textos + ct))
                                            textoSelId = ct.id
                                            nuevoTexto = ""
                                        }
                                    }.padding(horizontal = 12.dp, vertical = 14.dp)
                                ) {
                                    Text("+ AÑADIR", fontSize = 11.sp, fontWeight = FontWeight.Black, color = t.sobreAcento)
                                }
                            }
                        }

                        PanelEditor.PAGINAS -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("PÁGINAS DEL ÁLBUM (${paginas.size})", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("DUPLICAR", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = t.tinta, modifier = Modifier.clickable {
                                        val dup = RepositorioAltair.duplicaPagina(pagina)
                                        paginaActualId = dup.id
                                    })
                                    Text("+ NUEVA", fontSize = 11.sp, fontWeight = FontWeight.Black, color = t.acento, modifier = Modifier.clickable {
                                        val n = RepositorioAltair.creaPagina(album.id)
                                        paginaActualId = n.id
                                    })
                                }
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                paginas.forEachIndexed { idx, pItem ->
                                    val sel = pItem.id == pagina.id
                                    Column(
                                        Modifier.width(74.dp).background(if (sel) t.acento else t.papel).border(1.dp, t.tinta)
                                            .clickable { paginaActualId = pItem.id }.padding(8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Text("%02d".format(idx + 1), fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 18.sp, color = if (sel) t.sobreAcento else t.tinta)
                                        Text("${pItem.fotos.size}f", fontSize = 10.sp, color = if (sel) t.sobreAcento else t.apagado)
                                    }
                                }
                            }
                        }

                        PanelEditor.NINGUNO -> Unit
                    }
                }
            }

            // DOCK INFERIOR DEL EDITOR
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(t.papel)
                    .border(1.5.dp, t.tinta)
                    .navigationBarsPadding(),
            ) {
                val botones = listOf(
                    PanelEditor.DISPOSICION to "DISEÑO",
                    PanelEditor.FOTOS to "FOTOS",
                    PanelEditor.PEGATINAS to "PEGATINAS",
                    PanelEditor.PAPEL to "PAPEL",
                    PanelEditor.TEXTO to "TEXTO",
                    PanelEditor.PAGINAS to "PÁGS",
                )
                botones.forEach { (panel, etiqueta) ->
                    val activo = panelAbierto == panel
                    Box(
                        Modifier
                            .weight(1f)
                            .background(if (activo) t.acento else t.papel)
                            .clickable { panelAbierto = if (activo) PanelEditor.NINGUNO else panel }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            etiqueta,
                            fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 0.5.sp,
                            color = if (activo) t.sobreAcento else t.tinta, maxLines = 1,
                        )
                    }
                }
            }
        }

        // OVERLAY DE GOOGLE DRIVE (encima del editor: nunca desmonta PantEditor ni cancela la corrutina!)
        if (mostrarDrivePicker) {
            PantDrive(
                onVolver = { mostrarDrivePicker = false },
                onElegirFoto = { driveId, nombre, miniaturaUrl ->
                    mostrarDrivePicker = false
                    val slot = huecoObjetivo
                    val paginaActual = pag ?: return@PantDrive
                    // 1. Insertar AL INSTANTE la foto con su miniaturaUrl para que se vea en 0ms
                    val capaInmediata = CapaFoto(
                        driveId = driveId,
                        nombreArchivo = nombre,
                        miniaturaUrl = miniaturaUrl,
                        hueco = slot,
                    )
                    val sinHueco = paginaActual.fotos.filterNot { it.hueco == slot && it.x < 0f }
                    val actualizada = paginaActual.copy(fotos = sinHueco + capaInmediata)
                    guardar(actualizada)
                    // 2. Descargar en segundo plano a caché local para el PDF y acceso offline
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
                },
            )
        }
    }

    if (mostrarCrearSticker) {
        DialogoCrearSticker(
            onCerrar = { mostrarCrearSticker = false },
            onStickerCreado = { creado ->
                mostrarCrearSticker = false
                val nueva = CapaDecoracion(assetId = "custom:${creado.id}", x = 0.5f, y = 0.5f)
                guardar(pagina.copy(decoraciones = pagina.decoraciones + nueva))
                decoSelId = nueva.id
            },
        )
    }
}

@Composable
private fun LienzoPaginaInteractivo(
    pagina: PaginaAlbum,
    formato: FormatoAlbum,
    tokenDrive: String,
    decoSelId: String?,
    textoSelId: String?,
    onTocarHueco: (Int) -> Unit,
    onSeleccionarDeco: (String) -> Unit,
    onTransformarDeco: (id: String, nx: Float, ny: Float, nuevaEscala: Float, nuevaRot: Float) -> Unit,
    onSeleccionarTexto: (String) -> Unit,
    onTransformarTexto: (id: String, nx: Float, ny: Float, nuevoSp: Float, nuevaRot: Float) -> Unit,
) {
    val ctx = LocalContext.current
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
            .border(1.dp, Color(0x5516231D))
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
                    drawRect(patColor, topLeft = Offset(pad, pad), size = androidx.compose.ui.geometry.Size(size.width - pad * 2, size.height - pad * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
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

        // Huecos de fotos de la disposición
        pagina.disposicion.huecos.forEachIndexed { idx, hueco ->
            val foto = pagina.fotos.firstOrNull { it.hueco == idx }
            val file = foto?.let { DriveAltair.archivoLocalSiExiste(ctx, it) }
            val px = (hueco.x * cw).roundToInt()
            val py = (hueco.y * ch).roundToInt()
            val pwDp = with(density) { (hueco.ancho * cw).toDp() }
            val phDp = with(density) { (hueco.alto * ch).toDp() }

            Box(
                Modifier
                    .offset { IntOffset(px, py) }
                    .size(pwDp, phDp)
                    .graphicsLayer { rotationZ = hueco.rotacion }
                    .clickable { onTocarHueco(idx) }
            ) {
                val marco = if (foto?.marco?.isNotBlank() == true) MarcoFoto.de(foto.marco) else pagina.marcoPorDefecto
                val boxMod = when (marco) {
                    MarcoFoto.PASPARTU -> Modifier.fillMaxSize().background(PASPARTU_CREMA).padding(5.dp)
                    MarcoFoto.POLAROID -> Modifier.fillMaxSize().background(Color(0xFFFAF8F2)).border(1.dp, Color(0x2216231D)).padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 18.dp)
                    MarcoFoto.FILM_35MM -> Modifier.fillMaxSize().background(Color(0xFF14181A)).padding(horizontal = 3.dp, vertical = 9.dp)
                    MarcoFoto.BORDE_TINTA -> Modifier.fillMaxSize().border(1.5.dp, inkColor)
                    MarcoFoto.SIN_MARCO -> Modifier.fillMaxSize()
                }
                Box(boxMod, contentAlignment = Alignment.Center) {
                    val imgModel: Any? = when {
                        file != null -> file
                        foto != null && foto.miniaturaUrl.isNotBlank() -> {
                            val hiRes = foto.miniaturaUrl.replace(Regex("=s\\d+$"), "=s1200")
                            ImageRequest.Builder(ctx).data(hiRes).apply {
                                if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
                            }.crossfade(true).build()
                        }
                        foto != null && foto.driveId.isNotBlank() && DriveAltair.disponible(ctx) -> {
                            val url = com.gonzalo.familia.NubeFamilia.gdrive(ctx).urlDescarga(foto.driveId)
                            ImageRequest.Builder(ctx).data(url).apply {
                                if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
                            }.crossfade(true).build()
                        }
                        else -> null
                    }
                    if (imgModel != null) {
                        AsyncImage(model = imgModel, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(Color(0x182D7A62)).border(1.dp, Color(0x442D7A62)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("+ FOTO", fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = inkColor.copy(alpha = 0.55f))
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
                    .then(if (sel) Modifier.border(1.5.dp, Color(0xFF2D7A62)) else Modifier)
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
                    .then(if (sel) Modifier.border(1.5.dp, Color(0xFF2D7A62)) else Modifier)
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
