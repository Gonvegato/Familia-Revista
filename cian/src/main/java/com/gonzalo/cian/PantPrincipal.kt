package com.gonzalo.cian

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.gonzalo.familia.LaFamilia
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Pantalla principal de Altair (patrón de navegación por páginas de La Familia):
 * cabecera fija Dirección C (`ALTAIR.`), pestañas en bloque de acento y `HorizontalPager`
 * con Portada, Álbumes, Viajes, Días y Carrete (Google Drive).
 */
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
    // Leer LaFamilia.cambios repinta Compose al sincronizarse la cuenta
    val cambios = LaFamilia.cambios
    val todos = remember(cambios) { RepositorioAltair.albumes() }
    val viajes = remember(todos) { todos.filter { it.tipo == TipoAlbum.VIAJE } }
    val dias = remember(todos) { todos.filter { it.tipo == TipoAlbum.DIA || it.tipo == TipoAlbum.ESPECIAL } }

    val pagerState = rememberPagerState(initialPage = 0) { 5 }
    var mostrarCrear by remember { mutableStateOf(false) }
    var mostrarBuscar by remember { mutableStateOf(false) }
    var consulta by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(t.papel)) {
        CabeceraAltair(
            onBuscar = { mostrarBuscar = !mostrarBuscar },
            onNuevo = { mostrarCrear = true },
            onAjustes = onAbrirAjustes,
        )

        if (mostrarBuscar) {
            Row(
                Modifier.fillMaxWidth().background(t.crudo).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = consulta,
                    onValueChange = { consulta = it },
                    placeholder = { Text("Buscar álbum o lugar…", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "CERRAR",
                    fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = t.acento,
                    modifier = Modifier.clickable { consulta = ""; mostrarBuscar = false }.padding(6.dp),
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(t.tinta))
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
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("NUEVA VERSIÓN LISTA: ${nuevaVer.nombre}", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = t.sobreAcento)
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

        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { page ->
            when (page) {
                0 -> PaginaPortada(
                    albumes = filtrados,
                    onCrear = { mostrarCrear = true },
                    onAbrir = onAbrirAlbum,
                    onEditar = onEditarAlbum,
                    onExportar = onExportarAlbum,
                    onVerTodos = { scope.launch { pagerState.animateScrollToPage(1) } },
                )
                1 -> ListaAlbumesPagina("Todos tus álbumes", filtrados, onAbrirAlbum, onCrear = { mostrarCrear = true })
                2 -> ListaAlbumesPagina("Viajes", viajes, onAbrirAlbum, onCrear = { mostrarCrear = true })
                3 -> ListaAlbumesPagina("Días chulos", dias, onAbrirAlbum, onCrear = { mostrarCrear = true })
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
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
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
                // Cartel editorial vacío cuando todavía no hay álbumes
                Column(
                    Modifier.fillMaxWidth().background(t.cabeceraFondo).border(1.5.dp, t.tinta).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("TU PRIMER ÁLBUM", fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = t.acentoBrillante, letterSpacing = 1.2.sp)
                    Text(
                        "GUARDA TUS VIAJES Y DÍAS CHULOS.",
                        fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 30.sp,
                        color = t.cabeceraTinta,
                    )
                    Text(
                        "Elige tu carpeta de Google Drive, combina plantillas editoriales con pegatinas y exporta el resultado en PDF.",
                        fontFamily = Cuerpo, fontSize = 13.sp, color = t.cabeceraTinta.copy(alpha = 0.78f),
                    )
                    Spacer(Modifier.height(4.dp))
                    BotonEditorial("Crear primer álbum", onClick = onCrear)
                }
            }
        }

        // Rejilla dura de cifras Dirección C
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                BloqueCifra(albumes.size.toString(), "Álbumes", Modifier.weight(1f), destacado = true)
                BloqueCifra(totalFotos.toString(), "Fotos colocadas", Modifier.weight(1f), destacado = false)
            }
        }

        if (albumes.isNotEmpty()) {
            item {
                AntetituloEditorial("01", "Recientes", accion = "Ver todos", onAccion = onVerTodos)
            }
            itemsIndexed(albumes.take(6)) { idx, alb ->
                FilaAlbumEditorial(
                    numero = "%02d".format(idx + 1),
                    album = alb,
                    numPaginas = RepositorioAltair.paginasDe(alb.id).size,
                    onClick = { onAbrir(alb.id) },
                )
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

    Column(Modifier.fillMaxWidth().border(1.5.dp, t.tinta)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(270.dp)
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
            // Velo degradado inferior
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color(0x33152024), Color(0x88152024), Color(0xE6152024))
                    )
                )
            )
            // Portada con paspartú crema fijo (#F4EBD6) arriba a la derecha
            MarcoPaspartu(
                Modifier.align(Alignment.TopEnd).padding(16.dp).size(92.dp, 122.dp),
                grosor = 5.dp,
            ) {
                if (portadaFile != null) {
                    AsyncImage(model = portadaFile, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(t.acento), contentAlignment = Alignment.Center) {
                        VistaAssetDecoracion("estrella_altair", Modifier.size(44.dp), colorOverride = 0xFFF4EBD6)
                    }
                }
            }
            // Información editorial abajo
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                Text(
                    "EN CURSO · $numPaginas PÁGS · ${album.formato.etiquetaCorta}",
                    fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                    color = t.acentoBrillante, letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    album.titulo.uppercase(),
                    fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 30.sp,
                    color = Color(0xFFF3F5F2), maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                val sub = listOf(album.lugar, album.fechaTexto).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(sub, fontFamily = Cuerpo, fontSize = 12.sp, color = Color(0xCCF3F5F2))
                }
            }
        }
        Row(Modifier.fillMaxWidth().border(1.dp, t.tinta)) {
            Box(Modifier.weight(2f)) {
                BotonEditorial("Seguir editando", flecha = "→", primario = true, onClick = onEditar)
            }
            Box(Modifier.width(1.5.dp).height(46.dp).background(t.tinta))
            Box(Modifier.weight(1f)) {
                BotonEditorial("PDF", flecha = "↓", primario = false, onClick = onExportar)
            }
        }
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
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            AntetituloEditorial("%02d".format(albumes.size), tituloSeccion, accion = "+ Nuevo", onAccion = onCrear)
        }
        if (albumes.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().background(t.crudo).border(1.dp, t.linea).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Aún no hay álbumes aquí.", fontFamily = Cuerpo, fontSize = 14.sp, color = t.apagado)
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
            }
        }
    }
}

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
            .background(t.crudo)
            .border(1.dp, t.linea)
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(64.dp, 82.dp).background(PASPARTU_CREMA).border(1.dp, t.linea).padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (portadaFile != null) {
                AsyncImage(model = portadaFile, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(t.acento), contentAlignment = Alignment.Center) {
                    VistaAssetDecoracion("estrella_altair", Modifier.size(28.dp), colorOverride = 0xFFF4EBD6)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(numero, fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento)
            Text(
                album.titulo.uppercase(),
                fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, lineHeight = 20.sp,
                color = t.tinta, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${album.tipo.nombre.uppercase()} · $numPaginas PÁGS · ${album.formato.etiquetaCorta}",
                fontFamily = Cuerpo, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = t.apagado,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (album.lugar.isNotBlank() || album.fechaTexto.isNotBlank()) {
                Text(
                    listOf(album.lugar, album.fechaTexto).filter { it.isNotBlank() }.joinToString(" · "),
                    fontFamily = EditorialSerif, fontSize = 12.sp, color = t.apagado,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text("→", fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = t.apagado)
    }
}

@Composable
private fun PaginaCarreteResumen(onAbrirDrive: () -> Unit) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val conectado = DriveAltair.disponible(ctx)
    val carpeta = remember(LaFamilia.cambios) { RepositorioAltair.carpetaRaizDriveNombre() }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AntetituloEditorial("DRIVE", "Carpeta de fotos y sincronización")
        Column(
            Modifier.fillMaxWidth().background(t.crudo).border(1.5.dp, t.tinta).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (conectado) "GOOGLE DRIVE CONECTADO" else "GOOGLE DRIVE NO CONFIGURADO",
                fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = t.acento, letterSpacing = 1.sp,
            )
            Text(carpeta, fontFamily = Grotesca, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = t.tinta)
            Text(
                if (conectado) "Las fotos que subas desde tu móvil a cualquier álbum se guardan automáticamente en su subcarpeta de Drive."
                else "Configura tus claves de Google Drive una sola vez en Polaris → Ajustes y Altair las heredará automáticamente.",
                fontFamily = Cuerpo, fontSize = 13.sp, color = t.apagado,
            )
            Spacer(Modifier.height(4.dp))
            BotonEditorial("Explorar y elegir carpeta en Drive", onClick = onAbrirDrive)
        }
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
