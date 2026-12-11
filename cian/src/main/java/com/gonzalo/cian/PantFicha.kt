package com.gonzalo.cian

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gonzalo.familia.LaFamilia
import kotlinx.coroutines.launch

/**
 * Ficha editorial «doble página» de un álbum — calco de `marfil/PantFicha.kt`:
 *  - Barra fija superior oscura (`Volver · Álbum · Editar · PDF`).
 *  - Apertura protagonista con portada en `MarcoPaspartu` tocable para cambiar o encuadrar (`EditorEncuadreFoto`).
 *  - Rejilla 01 «Las páginas» con `MiniaturaPagina` y menú `⋯` para editar, reordenar, duplicar o borrar.
 *  - Bloque 02 «Datos y carpeta» con `MagFact`, enlaces a Drive / PDF y edición editorial con `CampoRevista`.
 */
@Composable
fun PantFicha(
    albumId: String,
    onVolver: () -> Unit,
    onEditarPagina: (albumId: String, paginaId: String) -> Unit,
    onExportarPdf: (String) -> Unit,
    onAbrirDrive: () -> Unit,
    onHojearAlbum: (String) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios
    val album = remember(albumId, cambios) { RepositorioAltair.album(albumId) }
    val paginas = remember(albumId, cambios) { RepositorioAltair.paginasDe(albumId) }

    var tokenDrive by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { tokenDrive = DriveAltair.tokenValido(ctx) }

    var mostrarMenuPortada by remember { mutableStateOf(false) }
    var mostrarEncuadrarPortada by remember { mutableStateOf(false) }
    var mostrarDrivePortada by remember { mutableStateOf(false) }
    var mostrarEditarDatos by remember { mutableStateOf(false) }
    var confirmarBorrar by remember { mutableStateOf(false) }
    var mostrarBorradorMagico by remember { mutableStateOf(false) }
    var callbackCarpetaBorrador by remember { mutableStateOf<((String, String) -> Unit)?>(null) }

    val pickerPortadaMovil = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val a = album ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val capa = DriveAltair.importarYSubirFotoMovil(ctx, uri, a)
            RepositorioAltair.guardaAlbum(
                a.copy(
                    portadaDriveId = capa.driveId.ifBlank { a.portadaDriveId },
                    portadaLocal = capa.rutaLocal,
                    encuadrePortada = EncuadreFoto(),
                )
            )
        }
    }

    if (album == null) {
        Box(Modifier.fillMaxSize().background(Paper), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Álbum no encontrado", fontFamily = Grotesca, fontWeight = FontWeight.Bold, color = Charcoal)
                BotonC("Volver", modifier = Modifier.width(180.dp), onClick = onVolver)
            }
        }
        return
    }

    val totalFotos = paginas.sumOf { it.fotos.size }
    val capaPortada = remember(album.portadaDriveId, album.portadaLocal, album.encuadrePortada) {
        CapaFoto(
            id = "cover_${album.id}",
            driveId = album.portadaDriveId,
            rutaLocal = album.portadaLocal,
            encuadre = album.encuadrePortada,
        )
    }
    val tienePortada = album.portadaDriveId.isNotBlank() || album.portadaLocal.isNotBlank()

    Box(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            // Barra fija superior (calco de barra superior de Ficha en marfil)
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Charcoal)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnlaceRevista("← Volver", color = Paper.copy(alpha = 0.85f), onClick = onVolver)
                NombreConPunto("Álbum", 20.sp, Paper)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    EnlaceRevista("Editar", color = Paper.copy(alpha = 0.82f)) { mostrarEditarDatos = true }
                    EnlaceRevista("PDF →", color = AcentoCabecera) { onExportarPdf(album.id) }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f).navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Apertura editorial oscura con portada en paspartú y botón principal
                item(span = { GridItemSpan(2) }) {
                    Column {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(Charcoal)
                                .clickable { mostrarMenuPortada = true }
                        ) {
                            if (tienePortada) {
                                ImagenFotoEncuadrada(
                                    foto = capaPortada,
                                    tokenDrive = tokenDrive,
                                    modifier = Modifier.matchParentSize().alpha(0.24f),
                                )
                            }
                            Box(
                                Modifier.matchParentSize().background(
                                    Brush.verticalGradient(listOf(Charcoal.copy(alpha = 0.55f), Charcoal.copy(alpha = 0.94f)))
                                )
                            )
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalAlignment = Alignment.Bottom,
                                ) {
                                    MarcoPaspartu(
                                        Modifier
                                            .size(116.dp, 154.dp)
                                            .clickable { mostrarMenuPortada = true },
                                        grosor = 5.dp,
                                    ) {
                                        if (tienePortada) {
                                            ImagenFotoEncuadrada(
                                                foto = capaPortada,
                                                tokenDrive = tokenDrive,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Box(Modifier.fillMaxSize().background(AcentoBloque), contentAlignment = Alignment.Center) {
                                                VistaAssetDecoracion("estrella_altair", Modifier.size(44.dp), colorOverride = 0xFFF4EBD6)
                                            }
                                        }
                                    }

                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.background(AcentoBloque).padding(horizontal = 8.dp, vertical = 3.dp)) {
                                            Text(
                                                album.tipo.nombre.uppercase(),
                                                fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp,
                                                color = SobreBloque, letterSpacing = 1.sp,
                                            )
                                        }
                                        FitTitle(
                                            text = album.titulo,
                                            fontSize = 32.sp,
                                            lineHeight = 34.sp,
                                            color = Paper,
                                            fontWeight = FontWeight.ExtraBold,
                                            minSize = 20f,
                                            family = Display,
                                            maxLines = 3,
                                        )
                                        val meta = listOf(album.subtitulo, album.lugar, album.fechaTexto)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · ")
                                        if (meta.isNotBlank()) {
                                            Text(
                                                meta,
                                                fontFamily = Body, fontSize = 13.sp, lineHeight = 18.sp,
                                                color = Paper.copy(alpha = 0.78f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            if (tienePortada) "Toca la portada para encuadrar o cambiar" else "+ Toca para elegir portada",
                                            fontFamily = Body, fontSize = 11.sp, color = AcentoCabecera,
                                        )
                                    }
                                }
                            }
                        }

                        BotonC(
                            texto = "Abrir y editar páginas",
                            flecha = "→",
                            fondo = AcentoBloque,
                            letra = SobreBloque,
                            onClick = {
                                val primera = paginas.firstOrNull() ?: RepositorioAltair.creaPagina(album.id)
                                onEditarPagina(album.id, primera.id)
                            },
                        )

                        Row(Modifier.fillMaxWidth()) {
                            BotonSuave(
                                texto = "📖 Hojear libro",
                                modifier = Modifier.weight(1f),
                            ) { onHojearAlbum(album.id) }
                            BotonSuave(
                                texto = "✦ Borrador mágico",
                                modifier = Modifier.weight(1f),
                                peligro = true,
                            ) { mostrarBorradorMagico = true }
                        }

                        // Rejilla dura de 3 cifras
                        Row(Modifier.fillMaxWidth()) {
                            BloqueCifra(paginas.size.toString(), "Páginas", Modifier.weight(1f))
                            BloqueCifra(totalFotos.toString(), "Fotos", Modifier.weight(1f))
                            BloqueCifra(
                                album.formato.etiquetaCorta.substringBefore(" "),
                                album.formato.etiquetaCorta.substringAfter(" "),
                                Modifier.weight(1f),
                            )
                        }
                    }
                }

                // 01 · Las páginas
                item(span = { GridItemSpan(2) }) {
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        SeccionNumerada(
                            n = 1,
                            texto = "Las páginas",
                            accion = "+ Añadir" to {
                                val nueva = RepositorioAltair.creaPagina(album.id)
                                onEditarPagina(album.id, nueva.id)
                            },
                            arriba = 14.dp,
                        )
                    }
                }

                itemsIndexed(paginas, key = { _, p -> p.id }) { idx, pag ->
                    val padStart = if (idx % 2 == 0) 20.dp else 6.dp
                    val padEnd = if (idx % 2 == 1) 20.dp else 6.dp
                    var menuAbierto by remember { mutableStateOf(false) }

                    Column(
                        Modifier
                            .padding(start = padStart, end = padEnd)
                            .background(Crudo)
                            .border(1.dp, Line)
                            .clickable { onEditarPagina(album.id, pag.id) }
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiniaturaPagina(
                            pagina = pag,
                            formato = album.formato,
                            tokenDrive = tokenDrive,
                            filtroAlbum = album.filtroAlbum,
                            album = album,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "PÁG %02d · ${pag.fotos.size}F".format(idx + 1),
                                    fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp,
                                    color = Acento, letterSpacing = 0.8.sp,
                                )
                                Text(
                                    pag.titulo.ifBlank { pag.disposicion.nombre },
                                    fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                    color = Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box {
                                Text(
                                    "⋯",
                                    fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 18.sp,
                                    color = Charcoal,
                                    modifier = Modifier
                                        .clickable { menuAbierto = true }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                                DropdownMenu(
                                    expanded = menuAbierto,
                                    onDismissRequest = { menuAbierto = false },
                                    modifier = Modifier.background(Paper),
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Abrir en el editor", fontFamily = Body, color = Charcoal) },
                                        onClick = { menuAbierto = false; onEditarPagina(album.id, pag.id) },
                                    )
                                    if (idx > 0) {
                                        DropdownMenuItem(
                                            text = { Text("Mover antes", fontFamily = Body, color = Charcoal) },
                                            onClick = {
                                                menuAbierto = false
                                                RepositorioAltair.reordenaPagina(album.id, pag.id, -1)
                                            },
                                        )
                                    }
                                    if (idx < paginas.lastIndex) {
                                        DropdownMenuItem(
                                            text = { Text("Mover después", fontFamily = Body, color = Charcoal) },
                                            onClick = {
                                                menuAbierto = false
                                                RepositorioAltair.reordenaPagina(album.id, pag.id, +1)
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Duplicar página", fontFamily = Body, color = Charcoal) },
                                        onClick = { menuAbierto = false; RepositorioAltair.duplicaPagina(pag) },
                                    )
                                    if (paginas.size > 1) {
                                        DropdownMenuItem(
                                            text = { Text("Borrar página", fontFamily = Body, color = Color(0xFFB43B2A)) },
                                            onClick = { menuAbierto = false; RepositorioAltair.borraPagina(pag.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 02 · Datos y carpeta
                item(span = { GridItemSpan(2) }) {
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeccionNumerada(
                            n = 2,
                            texto = "Datos y carpeta",
                            accion = "Editar" to { mostrarEditarDatos = true },
                        )
                        MagFact("Tipo de álbum", album.tipo.nombre)
                        MagFact("Lugar", album.lugar.ifBlank { "—" })
                        MagFact("Fecha / etapa", album.fechaTexto.ifBlank { "—" })
                        MagFact("Formato de página", album.formato.nombre)
                        val textoContenido = buildString {
                            append("${paginas.size} págs · $totalFotos puestas")
                            if (album.fotosBandeja.isNotEmpty()) append(" · ${album.fotosBandeja.size} elegidas")
                        }
                        MagFact("Contenido", textoContenido)
                        MagFact(
                            "Carpeta Drive",
                            album.carpetaDriveRuta.ifBlank { "${RepositorioAltair.carpetaRaizDriveNombre()}/${album.titulo}" },
                        )

                        Spacer(Modifier.height(6.dp))
                        MagChoice(
                            options = FiltroFoto.entries.map { it.nombre },
                            selected = FiltroFoto.entries.indexOf(album.filtroAlbum).coerceAtLeast(0),
                            label = "Filtro de color del álbum",
                        ) { idx ->
                            RepositorioAltair.guardaAlbum(album.copy(filtroAlbum = FiltroFoto.entries[idx]))
                            Widgets.refrescarTodos(ctx)
                        }
                        Filete(1.dp, Line)
                        MagLink(
                            text = "Borrador mágico automático",
                            sub = "ORDENA POR FECHA EXIF Y CREA MAPA DE RUTA GPS",
                            accent = true,
                            onClick = { mostrarBorradorMagico = true },
                        )
                        MagLink(
                            text = "Hojear álbum en modo libro",
                            sub = "LECTURA A PANTALLA COMPLETA Y PLIEGOS DOBLES",
                            onClick = { onHojearAlbum(album.id) },
                        )
                        MagLink(
                            text = "Explorar carpeta en Google Drive",
                            sub = if (DriveAltair.disponible(ctx)) "SUBIDA AUTOMÁTICA ACTIVA" else "CONECTA DRIVE EN POLARIS → AJUSTES",
                            onClick = onAbrirDrive,
                        )
                        MagLink(
                            text = "Exportar álbum a PDF",
                            sub = "${album.formato.pdfAnchoPt}×${album.formato.pdfAltoPt} PT · LISTO PARA IMPRIMIR",
                            accent = true,
                            onClick = { onExportarPdf(album.id) },
                        )

                        Spacer(Modifier.height(10.dp))
                        BotonSuave("Borrar álbum", Modifier.fillMaxWidth(), peligro = true) {
                            confirmarBorrar = true
                        }
                    }
                }
            }
        }

        // Overlay de Drive para elegir portada sin desmontar PantFicha
        if (mostrarDrivePortada) {
            PantDrive(
                onVolver = { mostrarDrivePortada = false },
                onElegirFoto = { driveId, _, miniaturaUrl ->
                    mostrarDrivePortada = false
                    RepositorioAltair.guardaAlbum(album.copy(portadaDriveId = driveId, encuadrePortada = EncuadreFoto()))
                    scope.launch {
                        val cached = DriveAltair.descargaFotoCache(ctx, driveId, miniaturaUrl)
                        if (cached != null) {
                            RepositorioAltair.album(album.id)?.let { latest ->
                                RepositorioAltair.guardaAlbum(latest.copy(portadaLocal = cached.absolutePath))
                            }
                        }
                    }
                },
                tituloPersonalizado = "Portada del álbum",
            )
        }
    }

    if (mostrarEncuadrarPortada && tienePortada) {
        EditorEncuadreFoto(
            foto = capaPortada,
            ratioHueco = 3f / 4f,
            tokenDrive = tokenDrive,
            tituloContexto = "PORTADA DEL ÁLBUM",
            alGuardar = { enc ->
                RepositorioAltair.guardaAlbum(album.copy(encuadrePortada = enc))
            },
            alCerrar = { mostrarEncuadrarPortada = false },
        )
    }

    if (mostrarMenuPortada) {
        AlertDialog(
            onDismissRequest = { mostrarMenuPortada = false },
            containerColor = Paper,
            shape = esquina(4.dp),
            title = { Text("Portada del álbum", fontFamily = Display, fontWeight = FontWeight.Bold, color = Charcoal) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (tienePortada) {
                        MagLink("Encuadrar portada", "AJUSTAR ZOOM Y POSICIÓN", accent = true) {
                            mostrarMenuPortada = false
                            mostrarEncuadrarPortada = true
                        }
                        Filete(0.75.dp, Line)
                    }
                    MagLink("Elegir desde Google Drive", "FOTOS EN LA NUBE") {
                        mostrarMenuPortada = false
                        mostrarDrivePortada = true
                    }
                    Filete(0.75.dp, Line)
                    MagLink("Subir desde galería del móvil", "SE GUARDA EN DRIVE AUTO") {
                        mostrarMenuPortada = false
                        pickerPortadaMovil.launch("image/*")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mostrarMenuPortada = false }) { Text("CERRAR", color = Acento, fontWeight = FontWeight.Black) }
            },
        )
    }

    if (mostrarEditarDatos) {
        DialogoEditarAlbum(
            album = album,
            onCerrar = { mostrarEditarDatos = false },
            onGuardar = { actualizado ->
                RepositorioAltair.guardaAlbum(actualizado)
                mostrarEditarDatos = false
            },
        )
    }

    if (confirmarBorrar) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            containerColor = Paper,
            shape = esquina(4.dp),
            title = { Text("¿Borrar álbum?", fontFamily = Display, fontWeight = FontWeight.Bold, color = Charcoal) },
            text = {
                Text(
                    "Se borrarán sus páginas de tu cuenta de La Familia. Las fotos originales en tu Google Drive no se borran.",
                    fontFamily = Body, color = Muted,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    RepositorioAltair.borraAlbum(album.id)
                    confirmarBorrar = false
                    onVolver()
                }) { Text("BORRAR", fontWeight = FontWeight.Black, color = Color(0xFFB43B2A)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar", color = Muted) }
            },
        )
    }

    if (mostrarBorradorMagico) {
        DialogoBorradorMagico(
            album = album,
            onElegirCarpetaDrive = { cb -> callbackCarpetaBorrador = cb },
            onCompletado = { primeraId ->
                mostrarBorradorMagico = false
                onEditarPagina(album.id, primeraId)
            },
            onCerrar = { mostrarBorradorMagico = false },
        )
    }

    if (callbackCarpetaBorrador != null) {
        Dialog(
            onDismissRequest = { callbackCarpetaBorrador = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            PantDrive(
                onVolver = { callbackCarpetaBorrador = null },
                onElegirCarpeta = { id, nombre, _ ->
                    val cb = callbackCarpetaBorrador
                    callbackCarpetaBorrador = null
                    cb?.invoke(id, nombre)
                },
                tituloPersonalizado = "Carpeta para borrador",
            )
        }
    }
}

@Composable
private fun DialogoEditarAlbum(
    album: Album,
    onCerrar: () -> Unit,
    onGuardar: (Album) -> Unit,
) {
    var titulo by remember(album.id) { mutableStateOf(album.titulo) }
    var subtitulo by remember(album.id) { mutableStateOf(album.subtitulo) }
    var lugar by remember(album.id) { mutableStateOf(album.lugar) }
    var fecha by remember(album.id) { mutableStateOf(album.fechaTexto) }
    var tipo by remember(album.id) { mutableStateOf(album.tipo) }
    var formato by remember(album.id) { mutableStateOf(album.formato) }

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = Paper,
        shape = esquina(4.dp),
        title = { NombreConPunto("Editar álbum", 26.sp, Charcoal) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CampoRevista("Título", titulo, "Nombre del álbum") { titulo = it }
                CampoRevista("Subtítulo", subtitulo, "Resumen o capítulo") { subtitulo = it }
                CampoRevista("Lugar", lugar, "Ciudad o viaje") { lugar = it }
                CampoRevista("Fecha", fecha, "Ej. Ago 2026") { fecha = it }
                Spacer(Modifier.height(4.dp))
                MagChoice(
                    options = TipoAlbum.entries.map { it.nombre },
                    selected = TipoAlbum.entries.indexOf(tipo).coerceAtLeast(0),
                    label = "Tipo",
                ) { idx -> tipo = TipoAlbum.entries[idx] }
                MagChoice(
                    options = FormatoAlbum.entries.map { it.etiquetaCorta },
                    selected = FormatoAlbum.entries.indexOf(formato).coerceAtLeast(0),
                    label = "Formato de página y PDF",
                ) { idx -> formato = FormatoAlbum.entries[idx] }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onGuardar(
                    album.copy(
                        titulo = titulo.trim().ifBlank { album.titulo },
                        subtitulo = subtitulo.trim(),
                        lugar = lugar.trim(),
                        fechaTexto = fecha.trim(),
                        tipo = tipo,
                        formato = formato,
                    )
                )
            }) { Text("GUARDAR", fontFamily = Body, fontWeight = FontWeight.Black, color = Acento) }
        },
        dismissButton = {
            TextButton(onClick = onCerrar) { Text("Cancelar", fontFamily = Body, color = Muted) }
        },
    )
}
