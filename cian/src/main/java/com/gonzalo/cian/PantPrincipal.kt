package com.gonzalo.cian

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.BusquedasRecientes
import com.gonzalo.familia.CapaBuscar
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.Origen
import com.gonzalo.familia.PestanasPager
import com.gonzalo.familia.Vibra
import com.gonzalo.familia.apareceSegun
import com.gonzalo.familia.filaDe
import com.gonzalo.familia.pasoDePagina
import com.gonzalo.familia.pulsable
import com.gonzalo.familia.tapaDe
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * Pantalla principal de Altair — calco exacto de `marfil/Secciones.kt` y `marfil/PantInicio.kt`:
 *  - Cabecera plegable con `NestedScrollConnection` (`BUSCAR · + AÑADIR · fecha · ⚙` y `ALTAIR.` a 64 sp).
 *  - Una sola fila de pestañas (`PestanasPager`) + `HorizontalPager` con `pasoDePagina` y `Vibra.tic`.
 *  - Búsqueda profunda (`CapaBuscar`), ordenación persistente, recuerdos de hoy y álbumes de tu pareja.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantPrincipal(
    onAbrirAlbum: (String) -> Unit,
    onEditarAlbum: (String) -> Unit,
    onExportarAlbum: (String) -> Unit,
    onAbrirDrive: () -> Unit,
    onAbrirAjustes: () -> Unit,
    onAbrirPagina: (albumId: String, paginaId: String) -> Unit = { id, _ -> onAbrirAlbum(id) },
    onHojearAlbum: (String) -> Unit = onAbrirAlbum,
    onHojearPareja: (String) -> Unit = {},
    fichaAbierta: Boolean = false,
    abrirCrearInicial: Boolean = false,
    onCrearInicialConsumido: () -> Unit = {},
) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val vista = LocalView.current
    val cambios = LaFamilia.cambios
    val parejaVer = ParejaAltair.version
    val todos = remember(cambios) { RepositorioAltair.albumes() }
    val archivados = remember(cambios) { RepositorioAltair.albumesArchivados() }
    val viajes = remember(todos) { todos.filter { it.tipo == TipoAlbum.VIAJE } }
    val dias = remember(todos) { todos.filter { it.tipo == TipoAlbum.DIA || it.tipo == TipoAlbum.ESPECIAL } }

    var tokenDrive by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { tokenDrive = DriveAltair.tokenValido(ctx) }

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
    var aperturaBusca by remember { mutableIntStateOf(0) }
    val sitioBuscar = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var mostrarArchivados by remember { mutableStateOf(false) }
    val prefsUi = remember(ctx) { ctx.getSharedPreferences("altair_ui", Context.MODE_PRIVATE) }
    var ordenAlbum by remember {
        mutableStateOf(OrdenAlbum.de(prefsUi.getString("orden_albumes", OrdenAlbum.RECIENTES.id).orEmpty()))
    }

    BackHandler(enabled = mostrarCrear && !fichaAbierta) { mostrarCrear = false }

    LaunchedEffect(abrirCrearInicial) {
        if (abrirCrearInicial) {
            mostrarCrear = true
            onCrearInicialConsumido()
        }
    }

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

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(t.papel).nestedScroll(conexion)) {
        // ---- Cabecera Dirección C exacta (idéntica a Lyra / Orion / Sirius)
        Column(Modifier.fillMaxWidth().background(t.cabeceraFondo).statusBarsPadding().padding(horizontal = 20.dp)) {
            val plegado = if (altoNombre > 0) ((recogido / altoNombre - 0.6f) / 0.4f).coerceIn(0f, 1f) else 0f
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp * plegado), verticalAlignment = Alignment.CenterVertically) {
                if (plegado > 0f) {
                    NombreConPunto("Altair", 22.sp, t.cabeceraTinta, Modifier.apareceSegun(plegado).padding(end = 14.dp))
                }
                EnlaceRevista(
                    "Buscar",
                    modifier = Modifier.onGloballyPositioned { sitioBuscar[0] = it },
                    color = t.cabeceraTinta.copy(alpha = 0.78f),
                ) {
                    Vibra.clic(vista)
                    aperturaBusca++
                    mostrarBuscar = true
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

        PestanasPager(
            nombres = listOf("Portada", "Álbumes", "Viajes", "Días", "Carrete"),
            pager = pagerState,
            cuentas = listOf(null, todos.size, viajes.size, dias.size, null),
            fondo = t.papel,
            tinta = t.tinta,
            acento = t.acento,
            sobreAcento = t.sobreAcento,
            letra = Cuerpo,
            cifras = Grotesca,
            filete = t.tinta,
            onSel = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
        )

        // Banner si hay actualización nueva lista en Google Drive
        val nuevaVer = Actualizador.nueva
        if (nuevaVer != null) {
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

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            flingBehavior = pasoDePagina(pagerState),
        ) { page ->
            when (page) {
                0 -> PaginaPortada(
                    albumes = todos,
                    archivadosCount = archivados.size,
                    parejaVer = parejaVer,
                    tokenDrive = tokenDrive,
                    onCrear = { mostrarCrear = true },
                    onAbrir = onAbrirAlbum,
                    onEditar = onEditarAlbum,
                    onExportar = onExportarAlbum,
                    onHojear = onHojearAlbum,
                    onHojearPareja = onHojearPareja,
                    onVerTodos = { scope.launch { pagerState.animateScrollToPage(1) } },
                    onVerArchivados = { mostrarArchivados = true },
                )
                1 -> ListaAlbumesPagina(
                    tituloSeccion = "Álbumes · ${todos.size}",
                    albumes = todos,
                    archivadosCount = archivados.size,
                    tokenDrive = tokenDrive,
                    orden = ordenAlbum,
                    onCambiarOrden = { nuevo ->
                        ordenAlbum = nuevo
                        prefsUi.edit().putString("orden_albumes", nuevo.id).apply()
                    },
                    onAbrir = onAbrirAlbum,
                    onCrear = { mostrarCrear = true },
                    onVerArchivados = { mostrarArchivados = true },
                )
                2 -> ListaAlbumesPagina(
                    tituloSeccion = "Viajes · ${viajes.size}",
                    albumes = viajes,
                    archivadosCount = 0,
                    tokenDrive = tokenDrive,
                    orden = ordenAlbum,
                    onCambiarOrden = { nuevo ->
                        ordenAlbum = nuevo
                        prefsUi.edit().putString("orden_albumes", nuevo.id).apply()
                    },
                    onAbrir = onAbrirAlbum,
                    onCrear = { mostrarCrear = true },
                )
                3 -> ListaAlbumesPagina(
                    tituloSeccion = "Días chulos · ${dias.size}",
                    albumes = dias,
                    archivadosCount = 0,
                    tokenDrive = tokenDrive,
                    orden = ordenAlbum,
                    onCambiarOrden = { nuevo ->
                        ordenAlbum = nuevo
                        prefsUi.edit().putString("orden_albumes", nuevo.id).apply()
                    },
                    onAbrir = onAbrirAlbum,
                    onCrear = { mostrarCrear = true },
                )
                4 -> PaginaCarreteResumen(onAbrirDrive = onAbrirDrive)
            }
        }
    }

        if (mostrarBuscar) {
            CapaBuscar(
                desde = { sitioBuscar[0]?.boundsInRoot() },
                apertura = aperturaBusca,
                pista = "Título, lugar, notas, etiquetas o ruta…",
                papel = t.papel,
                tinta = t.tinta,
                acento = t.acento,
                gris = t.apagado,
                letra = Cuerpo,
                bloqueado = fichaAbierta,
                alCerrado = { mostrarBuscar = false },
            ) { q ->
                val resultadosBusqueda = remember(todos, q, cambios) { RepositorioAltair.buscar(q) }
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp).navigationBarsPadding(),
                    contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
                ) {
                    item {
                        AntetituloEditorial("BÚSQUEDA", "${resultadosBusqueda.size} resultados para «${q.trim()}»")
                    }
                    if (resultadosBusqueda.isEmpty()) {
                        item {
                            Text(
                                "No hay coincidencias en álbumes, notas, etiquetas, fotos ni rutas.",
                                fontFamily = EditorialSerif, fontSize = 17.sp, color = t.apagado,
                                modifier = Modifier.padding(top = 18.dp),
                            )
                        }
                    } else {
                        itemsIndexed(resultadosBusqueda, key = { idx, r -> "${r.album.id}_${r.paginaId}_$idx" }) { idx, res ->
                            FilaAlbumEditorial(
                                numero = "%02d".format(idx + 1),
                                album = res.album,
                                numPaginas = RepositorioAltair.paginasDe(res.album.id).size,
                                tokenDrive = tokenDrive,
                                detalleExtra = res.detalleCoincidencia,
                                onClick = {
                                    BusquedasRecientes.apunta(ctx, q)
                                    if (res.paginaId != null) onAbrirPagina(res.album.id, res.paginaId)
                                    else onAbrirAlbum(res.album.id)
                                },
                            )
                            Filete(1.dp, t.linea)
                        }
                    }
                }
            }
        }

        if (mostrarCrear) {
            CrearAlbumWizard(
                onCerrar = { mostrarCrear = false },
                onCreado = { albumId ->
                    mostrarCrear = false
                    onEditarAlbum(albumId)
                },
            )
        }

        if (mostrarArchivados) {
            DialogoArchivados(
                archivados = archivados,
                onRestaurar = { albId ->
                    RepositorioAltair.archivaAlbum(albId, archivar = false)
                    Widgets.refrescarTodos(ctx)
                    AtajoAltair.pon(ctx)
                },
                onBorrarDefinitivo = { albId ->
                    RepositorioAltair.borraAlbum(albId)
                    Widgets.refrescarTodos(ctx)
                    AtajoAltair.pon(ctx)
                },
                onCerrar = { mostrarArchivados = false },
            )
        }
    }
}

@Composable
private fun PaginaPortada(
    albumes: List<Album>,
    archivadosCount: Int,
    parejaVer: Int,
    tokenDrive: String,
    onCrear: () -> Unit,
    onAbrir: (String) -> Unit,
    onEditar: (String) -> Unit,
    onExportar: (String) -> Unit,
    onHojear: (String) -> Unit,
    onHojearPareja: (String) -> Unit,
    onVerTodos: () -> Unit,
    onVerArchivados: () -> Unit,
) {
    val t = LocalTonos.current
    val cambios = LaFamilia.cambios
    val destacado = albumes.firstOrNull()
    val totalFotos = remember(cambios) { RepositorioAltair.totalFotosEnAlbumes() }
    val recuerdos = remember(cambios) { RepositorioAltair.recuerdosParaHoy() }
    val albumesPareja = remember(cambios, parejaVer) { ParejaAltair.albumesPareja() }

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
                    tokenDrive = tokenDrive,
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

        // ---- TAL DÍA COMO HOY / RECUERDOS
        if (recuerdos.isNotEmpty()) {
            val recHoy = recuerdos.first()
            item {
                TarjetaRecuerdoHoy(
                    recuerdo = recHoy,
                    masCount = recuerdos.size - 1,
                    tokenDrive = tokenDrive,
                    onHojear = { onHojear(recHoy.album.id) },
                    onAbrir = { onAbrir(recHoy.album.id) },
                )
                Spacer(Modifier.height(16.dp))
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
                        tokenDrive = tokenDrive,
                        onClick = { onAbrir(alb.id) },
                    )
                    Filete(1.dp, t.linea)
                }
            }
        }

        // ---- DE TU PAREJA (solo lectura)
        if (albumesPareja.isNotEmpty()) {
            val nombrePareja = ParejaAltair.usuario.ifBlank { "tu pareja" }
            item {
                Spacer(Modifier.height(16.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    AntetituloEditorial("02", "De $nombrePareja · solo lectura")
                }
            }
            itemsIndexed(albumesPareja.take(6)) { idx, alb ->
                Column(Modifier.padding(horizontal = 20.dp)) {
                    FilaAlbumEditorial(
                        numero = "%02d".format(idx + 1),
                        album = alb,
                        numPaginas = ParejaAltair.paginasParejaDe(alb.id).size,
                        tokenDrive = tokenDrive,
                        detalleExtra = "Solo lectura · de $nombrePareja",
                        claveVuelo = null,
                        onClick = { onHojearPareja(alb.id) },
                    )
                    Filete(1.dp, t.linea)
                }
            }
        }

        if (archivadosCount > 0) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onVerArchivados)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Álbumes archivados ($archivadosCount)", fontFamily = Cuerpo, fontSize = 13.sp, color = t.apagado)
                    EnlaceRevista("Ver archivo →", acento = true, onClick = onVerArchivados)
                }
            }
        }
    }
}

@Composable
private fun TarjetaRecuerdoHoy(
    recuerdo: RecuerdoAlbum,
    masCount: Int,
    tokenDrive: String,
    onHojear: () -> Unit,
    onAbrir: () -> Unit,
) {
    val t = LocalTonos.current
    val foto = recuerdo.foto ?: CapaFoto(
        id = "rec_${recuerdo.album.id}",
        driveId = recuerdo.album.portadaDriveId,
        rutaLocal = recuerdo.album.portadaLocal,
        famHash = recuerdo.album.portadaFam,
        encuadre = recuerdo.album.encuadrePortada,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .background(t.crudo)
            .border(1.dp, t.acento)
            .clickable(onClick = onAbrir)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MarcoPaspartu(Modifier.size(72.dp, 94.dp), grosor = 4.dp) {
            if (foto.driveId.isNotBlank() || foto.rutaLocal.isNotBlank() || foto.famHash.isNotBlank()) {
                ImagenFotoEncuadrada(foto = foto, tokenDrive = tokenDrive, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(t.acento), contentAlignment = Alignment.Center) {
                    VistaAssetDecoracion("estrella_altair", Modifier.size(26.dp), colorOverride = 0xFFF4EBD6)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                recuerdo.etiqueta + if (masCount > 0) " · +$masCount MÁS" else "",
                fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 10.sp,
                color = t.acento, letterSpacing = 0.9.sp,
            )
            Text(
                recuerdo.album.titulo,
                fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp,
                color = t.tinta, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EnlaceRevista("Hojear recuerdo →", acento = true, onClick = onHojear)
            }
        }
    }
}

@Composable
private fun CartelAlbumDestacado(
    album: Album,
    numPaginas: Int,
    tokenDrive: String,
    onAbrir: () -> Unit,
    onEditar: () -> Unit,
    onExportar: () -> Unit,
) {
    val t = LocalTonos.current
    val tienePortada = album.portadaDriveId.isNotBlank() || album.portadaLocal.isNotBlank() || album.portadaFam.isNotBlank()
    val capaPortada = remember(album.id, album.portadaDriveId, album.portadaLocal, album.portadaFam, album.encuadrePortada) {
        CapaFoto(
            id = "home_${album.id}",
            driveId = album.portadaDriveId,
            rutaLocal = album.portadaLocal,
            famHash = album.portadaFam,
            encuadre = album.encuadrePortada,
        )
    }
    var coordsFila by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var coordsTapa by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(340.dp)
                .filaDe("alb_${album.id}")
                .onGloballyPositioned { coordsFila = it }
                .background(t.cabeceraFondo)
                .clickable {
                    Origen.apunta("alb_${album.id}", coordsFila, coordsTapa)
                    onAbrir()
                }
        ) {
            if (tienePortada) {
                ImagenFotoEncuadrada(
                    foto = capaPortada,
                    tokenDrive = tokenDrive,
                    descripcion = album.titulo,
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
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .size(134.dp, 178.dp)
                    .tapaDe("alb_${album.id}")
                    .onGloballyPositioned { coordsTapa = it },
                grosor = 6.dp,
            ) {
                if (tienePortada) {
                    ImagenFotoEncuadrada(
                        foto = capaPortada,
                        tokenDrive = tokenDrive,
                        modifier = Modifier.fillMaxSize(),
                    )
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
    archivadosCount: Int,
    tokenDrive: String,
    orden: OrdenAlbum = OrdenAlbum.RECIENTES,
    onCambiarOrden: (OrdenAlbum) -> Unit = {},
    onAbrir: (String) -> Unit,
    onCrear: () -> Unit,
    onVerArchivados: () -> Unit = {},
) {
    val t = LocalTonos.current
    val cambios = LaFamilia.cambios
    val ordenados = remember(albumes, orden, cambios) {
        RepositorioAltair.ordenarAlbumes(albumes, orden)
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp).navigationBarsPadding(),
        contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
    ) {
        item {
            AntetituloEditorial("", tituloSeccion, accion = "+ Nuevo", onAccion = onCrear)
            if (albumes.size > 1) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 8.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OrdenAlbum.entries.forEach { op ->
                        val sel = op == orden
                        Box(
                            Modifier
                                .background(if (sel) t.acento else t.crudo)
                                .border(1.dp, if (sel) t.acento else t.linea)
                                .clickable { onCambiarOrden(op) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                op.etiqueta.uppercase(),
                                fontFamily = Cuerpo,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                color = if (sel) t.sobreAcento else t.tinta,
                            )
                        }
                    }
                }
            }
        }
        if (ordenados.isEmpty()) {
            item {
                Column(Modifier.padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Aún no hay álbumes aquí.", fontFamily = EditorialSerif, fontSize = 18.sp, color = t.apagado)
                    BotonEditorial("Crear álbum", onClick = onCrear)
                }
            }
        } else {
            itemsIndexed(ordenados, key = { _, a -> a.id }) { idx, alb ->
                FilaAlbumEditorial(
                    numero = "%02d".format(idx + 1),
                    album = alb,
                    numPaginas = RepositorioAltair.paginasDe(alb.id).size,
                    tokenDrive = tokenDrive,
                    onClick = { onAbrir(alb.id) },
                )
                Filete(1.dp, t.linea)
            }
        }
        if (archivadosCount > 0) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onVerArchivados)
                        .padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Álbumes archivados ($archivadosCount)", fontFamily = Cuerpo, fontSize = 13.sp, color = t.apagado)
                    EnlaceRevista("Ver archivo →", acento = true, onClick = onVerArchivados)
                }
            }
        }
    }
}

/** Fila limpia estilo `marfil/Secciones.kt` (`FilaLibro`): portada 84×112 sin bordes de caja, solo Filete debajo. */
@Composable
fun FilaAlbumEditorial(
    numero: String,
    album: Album,
    numPaginas: Int,
    tokenDrive: String = "",
    detalleExtra: String = "",
    claveVuelo: String? = "alb_${album.id}",
    onClick: () -> Unit,
) {
    val t = LocalTonos.current
    val tienePortada = album.portadaDriveId.isNotBlank() || album.portadaLocal.isNotBlank() || album.portadaFam.isNotBlank()
    val capaPortada = remember(album.id, album.portadaDriveId, album.portadaLocal, album.portadaFam, album.encuadrePortada) {
        CapaFoto(
            id = "fila_${album.id}",
            driveId = album.portadaDriveId,
            rutaLocal = album.portadaLocal,
            famHash = album.portadaFam,
            encuadre = album.encuadrePortada,
        )
    }
    var coordsFila by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var coordsTapa by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Row(
        Modifier
            .fillMaxWidth()
            .let { if (claveVuelo != null) it.filaDe(claveVuelo) else it }
            .onGloballyPositioned { coordsFila = it }
            .pulsable(onClick = {
                if (claveVuelo != null) Origen.apunta(claveVuelo, coordsFila, coordsTapa)
                onClick()
            })
            .padding(vertical = 14.dp)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(80.dp, 108.dp)
                .let { if (claveVuelo != null) it.tapaDe(claveVuelo) else it }
                .onGloballyPositioned { coordsTapa = it }
                .background(PASPARTU_CREMA)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (tienePortada) {
                ImagenFotoEncuadrada(foto = capaPortada, tokenDrive = tokenDrive, modifier = Modifier.fillMaxSize())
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
            if (detalleExtra.isNotBlank()) {
                Text(
                    detalleExtra,
                    fontFamily = EditorialSerif, fontStyle = FontStyle.Italic, fontSize = 12.sp,
                    color = t.acento, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp),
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
private fun DialogoArchivados(
    archivados: List<Album>,
    onRestaurar: (String) -> Unit,
    onBorrarDefinitivo: (String) -> Unit,
    onCerrar: () -> Unit,
) {
    val t = LocalTonos.current
    var confirmarBorrarId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = t.papel,
        shape = esquina(4.dp),
        title = { NombreConPunto("Archivados", 26.sp, t.tinta) },
        text = {
            if (archivados.isEmpty()) {
                Text("No tienes álbumes archivados.", fontFamily = Cuerpo, fontSize = 14.sp, color = t.apagado)
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(archivados, key = { _, a -> a.id }) { _, alb ->
                        Column(
                            Modifier.fillMaxWidth().background(t.crudo).border(1.dp, t.linea).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(alb.titulo, fontFamily = Grotesca, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = t.tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val meta = listOf(alb.lugar, alb.fechaTexto).filter { it.isNotBlank() }.joinToString(" · ")
                            if (meta.isNotBlank()) Text(meta, fontFamily = Cuerpo, fontSize = 11.sp, color = t.apagado)
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                EnlaceRevista("Restaurar", acento = true) { onRestaurar(alb.id) }
                                if (confirmarBorrarId == alb.id) {
                                    EnlaceRevista("Confirmar borrado", color = Peligro) {
                                        confirmarBorrarId = null
                                        onBorrarDefinitivo(alb.id)
                                    }
                                } else {
                                    EnlaceRevista("Borrar definitivo", color = Peligro) { confirmarBorrarId = alb.id }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCerrar) {
                Text("CERRAR", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, color = t.acento)
            }
        },
    )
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
    var formato by remember { mutableStateOf(RepositorioAltair.formatoDefecto()) }

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = t.papel,
        shape = esquina(4.dp),
        title = {
            NombreConPunto("Nuevo álbum", 28.sp, t.tinta)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CampoRevista("Título", titulo, "Nombre del álbum") { titulo = it }
                CampoRevista("Lugar", lugar, "Ciudad o escapada (opcional)") { lugar = it }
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
