package com.gonzalo.cian

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.Vibra
import com.gonzalo.familia.apareceSegun
import com.gonzalo.familia.pasoDePagina
import com.gonzalo.familia.pulsable
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * Pantalla principal de Altair — calco exacto de `marfil/Secciones.kt` y `marfil/PantInicio.kt`:
 *  - Cabecera plegable con `NestedScrollConnection` (`BUSCAR · + AÑADIR · fecha · ⚙` y `ALTAIR.` a 64 sp).
 *  - Una sola fila de pestañas (`PestanasPaginas`) + `HorizontalPager` con `pasoDePagina` y `Vibra.tic`.
 *  - Cartel protagonista a sangre arriba y listas limpias separadas por `Filete` (sin recuadros).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantPrincipal(
    onAbrirAlbum: (String) -> Unit,
    onEditarAlbum: (String) -> Unit,
    onExportarAlbum: (String) -> Unit,
    onAbrirDrive: () -> Unit,
    onAbrirAjustes: () -> Unit,
) {
    val t = LocalTonos.current
    val scope = rememberCoroutineScope()
    val vista = LocalView.current
    val cambios = LaFamilia.cambios
    val todos = remember(cambios) { RepositorioAltair.albumes() }
    val viajes = remember(todos) { todos.filter { it.tipo == TipoAlbum.VIAJE } }
    val dias = remember(todos) { todos.filter { it.tipo == TipoAlbum.DIA || it.tipo == TipoAlbum.ESPECIAL } }

    val pagerState = rememberPagerState(initialPage = 0) { 5 }
    var asentada by remember { mutableIntStateOf(pagerState.settledPage) }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != asentada) {
            asentada = pagerState.settledPage
            Vibra.tic(vista)
        }
    }

    var mostrarCrear by remember { mutableStateOf(false) }
    var mostrarBuscar by remember { mutableStateOf(false) }
    var consulta by remember { mutableStateOf("") }

    // Cabecera plegable exacta de marfil/Secciones.kt
    var altoNombre by remember { mutableIntStateOf(0) }
    var recogido by remember { mutableFloatStateOf(0f) }
    val conexion = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y >= 0f || altoNombre == 0) return Offset.Zero
                val antes = recogido
                recogido = (recogido - available.y).coerceIn(0f, altoNombre.toFloat())
                return Offset(0f, -(recogido - antes))
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f) return Offset.Zero
                val antes = recogido
                recogido = (recogido - available.y).coerceIn(0f, altoNombre.toFloat())
                return Offset(0f, antes - recogido)
            }
        }
    }
    val ancho = minOf(LocalConfiguration.current.screenWidthDp, 1080)
    val fechaHoy = remember { SimpleDateFormat("dd.MM.yy", Locale("es", "ES")).format(Date()) }

    Column(Modifier.fillMaxSize().background(t.papel).nestedScroll(conexion)) {
        // ---- Cabecera Dirección C exacta (idéntica a Lyra / Orion / Sirius)
        Column(Modifier.fillMaxWidth().background(t.cabeceraFondo).statusBarsPadding().padding(horizontal = 20.dp)) {
            val plegado = if (altoNombre > 0) ((recogido / altoNombre - 0.6f) / 0.4f).coerceIn(0f, 1f) else 0f
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp * plegado), verticalAlignment = Alignment.CenterVertically) {
                if (plegado > 0f) {
                    NombreConPunto("Altair", 22.sp, t.cabeceraTinta, Modifier.apareceSegun(plegado).padding(end = 14.dp))
                }
                EnlaceRevista("Buscar", color = t.cabeceraTinta.copy(alpha = 0.78f)) {
                    Vibra.clic(vista)
                    mostrarBuscar = !mostrarBuscar
                }
                EnlaceRevista("+ Añadir", Modifier.padding(start = 14.dp), color = t.acentoBrillante) {
                    Vibra.clic(vista)
                    mostrarCrear = true
                }
                Spacer(Modifier.weight(1f))
                if (plegado < 1f) {
                    Text(
                        fechaHoy,
                        color = t.cabeceraTinta.copy(alpha = 0.75f), fontFamily = Cuerpo, fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, maxLines = 1,
                        modifier = Modifier.apareceSegun(1f - plegado),
                    )
                }
                Icon(
                    Icons.Filled.Settings,
                    contentDescription = "Ajustes",
                    tint = t.cabeceraTinta.copy(alpha = 0.78f),
                    modifier = Modifier.padding(start = 4.dp).clickable(onClick = onAbrirAjustes).padding(6.dp).size(20.dp),
                )
            }

            Box(Modifier.fillMaxWidth().layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                if (altoNombre != p.height) altoNombre = p.height
                val h = (p.height - recogido.toInt()).coerceAtLeast(0)
                val escala = if (p.height > 0) h.toFloat() / p.height else 1f
                layout(p.width, h) {
                    if (h > 0) p.placeWithLayer(0, 0) {
                        scaleX = escala; scaleY = escala
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                }
            }) {
                NombreConPunto("Altair", if (ancho >= 700) 96.sp else 64.sp, t.cabeceraTinta, Modifier.padding(top = 2.dp, bottom = 12.dp))
            }
        }

        if (mostrarBuscar) {
            Row(
                Modifier.fillMaxWidth().background(t.crudo).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = consulta,
                    onValueChange = { consulta = it },
                    placeholder = { Text("Buscar álbum o lugar…", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                EnlaceRevista("Cerrar", acento = true) { consulta = ""; mostrarBuscar = false }
            }
            Filete(1.dp)
        }

        PestanasPaginas(
            nombres = listOf("Portada", "Álbumes", "Viajes", "Días", "Carrete"),
            contadores = listOf(null, todos.size, viajes.size, dias.size, null),
            seleccionada = pagerState.currentPage,
            onElegir = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
        )

        // Banner si hay actualización nueva lista en Google Drive
        val nuevaVer = Actualizador.nueva
        if (nuevaVer != null) {
            val ctx = LocalContext.current
            Row(
                Modifier.fillMaxWidth().background(t.acento).clickable { Actualizador.instalarAhora(ctx) }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("NUEVA VERSIÓN LISTA: ${nuevaVer.nombre}", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.sobreAcento, letterSpacing = 0.8.sp)
                Text("INSTALAR →", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.sobreAcento)
            }
        }

        val filtrados = remember(todos, consulta) {
            if (consulta.isBlank()) todos
            else todos.filter {
                it.titulo.contains(consulta, ignoreCase = true) ||
                    it.lugar.contains(consulta, ignoreCase = true) ||
                    it.fechaTexto.contains(consulta, ignoreCase = true)
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            flingBehavior = pasoDePagina(pagerState),
        ) { page ->
            when (page) {
                0 -> PaginaPortada(
                    albumes = filtrados,
                    onCrear = { mostrarCrear = true },
                    onAbrir = onAbrirAlbum,
                    onEditar = onEditarAlbum,
                    onExportar = onExportarAlbum,
                    onVerTodos = { scope.launch { pagerState.animateScrollToPage(1) } },
                )
                1 -> ListaAlbumesPagina("Álbumes · ${filtrados.size}", filtrados, onAbrirAlbum, onCrear = { mostrarCrear = true })
                2 -> ListaAlbumesPagina("Viajes · ${viajes.size}", viajes, onAbrirAlbum, onCrear = { mostrarCrear = true })
                3 -> ListaAlbumesPagina("Días chulos · ${dias.size}", dias, onAbrirAlbum, onCrear = { mostrarCrear = true })
                4 -> PaginaCarreteResumen(onAbrirDrive = onAbrirDrive)
            }
        }
    }

    if (mostrarCrear) {
        DialogoNuevoAlbum(
            onCerrar = { mostrarCrear = false },
            onCrear = { titulo, lugar, fecha, tipo, formato ->
                val nuevo = RepositorioAltair.creaAlbum(titulo, lugar, fecha, tipo, formato)
                mostrarCrear = false
                onEditarAlbum(nuevo.id)
            },
        )
    }
}

@Composable
private fun PaginaPortada(
    albumes: List<Album>,
    onCrear: () -> Unit,
    onAbrir: (String) -> Unit,
    onEditar: (String) -> Unit,
    onExportar: (String) -> Unit,
    onVerTodos: () -> Unit,
) {
    val t = LocalTonos.current
    val destacado = albumes.firstOrNull()
    val totalFotos = remember(LaFamilia.cambios) { RepositorioAltair.totalFotosEnAlbumes() }

    LazyColumn(
        Modifier.fillMaxSize().background(t.papel).navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        // ---- CARTEL PROTAGONISTA A SANGRE (idéntico a marfil/PantInicio.kt)
        item {
            if (destacado != null) {
                CartelAlbumDestacado(
                    album = destacado,
                    numPaginas = RepositorioAltair.paginasDe(destacado.id).size,
                    onAbrir = { onAbrir(destacado.id) },
                    onEditar = { onEditar(destacado.id) },
                    onExportar = { onExportar(destacado.id) },
                )
            } else {
                Column(
                    Modifier.fillMaxWidth().background(t.cabeceraFondo).padding(horizontal = 20.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("TU PRIMER ÁLBUM", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acentoBrillante, letterSpacing = 1.4.sp)
                    Text(
                        "GUARDA TUS VIAJES Y DÍAS CHULOS.",
                        fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 34.sp,
                        color = t.cabeceraTinta,
                    )
                    Text(
                        "Elige tu carpeta de Google Drive, combina plantillas editoriales con pegatinas y exporta el resultado en PDF.",
                        fontFamily = Cuerpo, fontSize = 14.sp, lineHeight = 20.sp, color = t.cabeceraTinta.copy(alpha = 0.78f),
                    )
                    Spacer(Modifier.height(6.dp))
                    BotonEditorial("Crear primer álbum", onClick = onCrear)
                }
            }
        }

        // ---- REJILLA DURA DE CIFRAS
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp)) {
                BloqueCifra(albumes.size.toString(), "Álbumes", Modifier.weight(1f), destacado = true)
                BloqueCifra(totalFotos.toString(), "Fotos", Modifier.weight(1f), destacado = false)
            }
        }

        if (albumes.isNotEmpty()) {
            item {
                Box(Modifier.padding(horizontal = 20.dp)) {
                    AntetituloEditorial("01", "Recientes", accion = "Ver todos →", onAccion = onVerTodos)
                }
            }
            itemsIndexed(albumes.take(8)) { idx, alb ->
                Column(Modifier.padding(horizontal = 20.dp)) {
                    FilaAlbumEditorial(
                        numero = "%02d".format(idx + 1),
                        album = alb,
                        numPaginas = RepositorioAltair.paginasDe(alb.id).size,
                        onClick = { onAbrir(alb.id) },
                    )
                    Filete(1.dp, t.linea)
                }
            }
        }
    }
}

@Composable
private fun CartelAlbumDestacado(
    album: Album,
    numPaginas: Int,
    onAbrir: () -> Unit,
    onEditar: () -> Unit,
    onExportar: () -> Unit,
) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val portadaFile = remember(album.portadaLocal, album.portadaDriveId) {
        DriveAltair.archivoLocalSiExiste(ctx, CapaFoto(driveId = album.portadaDriveId, rutaLocal = album.portadaLocal))
    }

    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(t.cabeceraFondo)
                .clickable(onClick = onAbrir)
        ) {
            if (portadaFile != null) {
                AsyncImage(
                    model = portadaFile,
                    contentDescription = album.titulo,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0x220E1612), Color(0x770E1612), Color(0xEE0E1612)))
                )
            )
            // Portada en paspartú crema fijo (#F4EBD6) centrada arriba
            MarcoPaspartu(
                Modifier.align(Alignment.TopCenter).padding(top = 24.dp).size(134.dp, 178.dp),
                grosor = 6.dp,
            ) {
                if (portadaFile != null) {
                    AsyncImage(model = portadaFile, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(t.acento), contentAlignment = Alignment.Center) {
                        VistaAssetDecoracion("estrella_altair", Modifier.size(56.dp), colorOverride = 0xFFF4EBD6)
                    }
                }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text(
                    "AHORA · $numPaginas PÁGS · ${album.formato.etiquetaCorta}",
                    fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp,
                    color = t.acentoBrillante, letterSpacing = 1.2.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    album.titulo.uppercase(),
                    fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 32.sp,
                    color = Color(0xFFF3F5F2), maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val sub = listOf(album.lugar, album.fechaTexto).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(sub, fontFamily = EditorialSerif, fontSize = 13.sp, color = Color(0xDDF3F5F2))
                }
            }
        }
        // Botón principal pegado debajo del cartel (igual que «SEGUIR LEYENDO →» en Lyra)
        BotonEditorial("Seguir con ${album.titulo}", flecha = "→", primario = true, onClick = onEditar)
        Filete(1.5.dp)
        Row(Modifier.fillMaxWidth().background(t.crudo).clickable(onClick = onExportar).padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("EXPORTAR ÁLBUM A PDF", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, letterSpacing = 1.2.sp, color = t.tinta)
            Text("↓", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 13.sp, color = t.acento)
        }
        Filete(1.dp, t.linea)
    }
}

@Composable
private fun ListaAlbumesPagina(
    tituloSeccion: String,
    albumes: List<Album>,
    onAbrir: (String) -> Unit,
    onCrear: () -> Unit,
) {
    val t = LocalTonos.current
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp).navigationBarsPadding(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
    ) {
        item {
            AntetituloEditorial("", tituloSeccion, accion = "+ Nuevo", onAccion = onCrear)
        }
        if (albumes.isEmpty()) {
            item {
                Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Aún no hay álbumes aquí.", fontFamily = EditorialSerif, fontSize = 18.sp, color = t.apagado)
                    BotonEditorial("Crear álbum", onClick = onCrear)
                }
            }
        } else {
            itemsIndexed(albumes) { idx, alb ->
                FilaAlbumEditorial(
                    numero = "%02d".format(idx + 1),
                    album = alb,
                    numPaginas = RepositorioAltair.paginasDe(alb.id).size,
                    onClick = { onAbrir(alb.id) },
                )
                Filete(1.dp, t.linea)
            }
        }
    }
}

/** Fila limpia estilo `marfil/Secciones.kt` (`FilaLibro`): portada 84×112 sin bordes de caja, solo Filete debajo. */
@Composable
fun FilaAlbumEditorial(numero: String, album: Album, numPaginas: Int, onClick: () -> Unit) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val portadaFile = remember(album.portadaLocal, album.portadaDriveId) {
        DriveAltair.archivoLocalSiExiste(ctx, CapaFoto(driveId = album.portadaDriveId, rutaLocal = album.portadaLocal))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .pulsable(onClick = onClick)
            .padding(vertical = 14.dp)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(80.dp, 108.dp).background(PASPARTU_CREMA).padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (portadaFile != null) {
                AsyncImage(model = portadaFile, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(t.acento), contentAlignment = Alignment.Center) {
                    VistaAssetDecoracion("estrella_altair", Modifier.size(32.dp), colorOverride = 0xFFF4EBD6)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 108.dp).padding(start = 14.dp)) {
            Text(numero, fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento, letterSpacing = 1.sp)
            Text(
                album.titulo,
                fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, lineHeight = 22.sp,
                color = t.tinta, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
            )
            val meta = listOf(album.tipo.nombre, album.lugar, album.fechaTexto).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    meta.uppercase(),
                    fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, letterSpacing = 0.8.sp,
                    color = t.apagado, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp),
                )
            }
            Spacer(Modifier.weight(1f).heightIn(min = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$numPaginas PÁGS", fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento, letterSpacing = 0.6.sp)
                Text(album.formato.etiquetaCorta, fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.tinta, letterSpacing = 0.6.sp)
            }
        }
    }
}

@Composable
private fun PaginaCarreteResumen(onAbrirDrive: () -> Unit) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val conectado = DriveAltair.disponible(ctx)
    val carpeta = remember(LaFamilia.cambios) { RepositorioAltair.carpetaRaizDriveNombre() }

    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AntetituloEditorial("DRIVE", "Carpeta de fotos y sincronización")
        Text(carpeta, fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = t.tinta)
        Text(
            if (conectado) "Google Drive está conectado. Las fotos que subas desde tu móvil a cualquier álbum se guardan automáticamente en su subcarpeta de Drive."
            else "Configura tus claves de Google Drive una sola vez en Polaris → Ajustes y Altair las heredará automáticamente.",
            fontFamily = Cuerpo, fontSize = 14.sp, lineHeight = 20.sp, color = t.apagado,
        )
        BotonEditorial("Explorar y elegir carpeta en Drive", onClick = onAbrirDrive)
    }
}

@Composable
fun DialogoNuevoAlbum(
    onCerrar: () -> Unit,
    onCrear: (titulo: String, lugar: String, fecha: String, tipo: TipoAlbum, formato: FormatoAlbum) -> Unit,
) {
    val t = LocalTonos.current
    var titulo by remember { mutableStateOf("") }
    var lugar by remember { mutableStateOf("") }
    var fecha by remember { mutableStateOf(LocalDate.now().format(DateTimeFormatter.ofPattern("MMM yyyy"))) }
    var tipo by remember { mutableStateOf(TipoAlbum.VIAJE) }
    var formato by remember { mutableStateOf(FormatoAlbum.VERTICAL) }

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = t.papel,
        title = {
            Text("NUEVO ÁLBUM.", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 24.sp, color = t.tinta)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = titulo, onValueChange = { titulo = it },
                    label = { Text("Título del álbum") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = lugar, onValueChange = { lugar = it },
                    label = { Text("Lugar (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = fecha, onValueChange = { fecha = it },
                    label = { Text("Fecha o temporada") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text("TIPO", fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = t.apagado)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TipoAlbum.entries.forEach { op ->
                        val sel = tipo == op
                        Box(
                            Modifier.weight(1f).background(if (sel) t.acento else t.crudo).border(1.dp, t.tinta)
                                .clickable { tipo = op }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(op.nombre, fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (sel) t.sobreAcento else t.tinta)
                        }
                    }
                }
                Text("FORMATO DE PÁGINA Y PDF", fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = t.apagado)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FormatoAlbum.entries.forEach { f ->
                        val sel = formato == f
                        Row(
                            Modifier.fillMaxWidth().background(if (sel) t.acento else t.crudo).border(1.dp, t.tinta)
                                .clickable { formato = f }.padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(f.nombre, fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (sel) t.sobreAcento else t.tinta)
                            if (sel) Text("✓", color = t.sobreAcento, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onCrear(titulo, lugar, fecha, tipo, formato) }) {
                Text("CREAR", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, color = t.acento)
            }
        },
        dismissButton = {
            TextButton(onClick = onCerrar) {
                Text("Cancelar", fontFamily = Cuerpo, color = t.apagado)
            }
        },
    )
}
