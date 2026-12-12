package com.gonzalo.cian

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.gonzalo.familia.nucleo.GoogleDrive
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private sealed interface FotoElegidaPre {
    val clave: String
    val nombre: String

    data class DeDrive(val archivo: GoogleDrive.Archivo) : FotoElegidaPre {
        override val clave get() = "gd:${archivo.id}"
        override val nombre get() = archivo.nombre
    }

    data class DeMovil(val uri: Uri) : FotoElegidaPre {
        override val clave get() = "uri:$uri"
        override val nombre get() = uri.lastPathSegment ?: "Foto"
    }
}

/**
 * Asistente editorial de 2 pasos para crear un álbum nuevo:
 *  - Paso 1: Título, lugar, fecha, tipo y formato de página.
 *  - Paso 2: Elegir las fotos antes de empezar (Drive multiselección, carpeta entera de Drive o galería del móvil),
 *    con botón protagonista «✦ Hacer álbum automáticamente» o «Empezar a mano →» (y opción de saltar vacío).
 */
@Composable
fun CrearAlbumWizard(
    onCerrar: () -> Unit,
    onCreado: (albumId: String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val conectado = DriveAltair.disponible(ctx)

    var paso by remember { mutableIntStateOf(1) }
    var titulo by remember { mutableStateOf("") }
    var lugar by remember { mutableStateOf("") }
    var fecha by remember { mutableStateOf(LocalDate.now().format(DateTimeFormatter.ofPattern("MMM yyyy"))) }
    var tipo by remember { mutableStateOf(TipoAlbum.VIAJE) }
    var formato by remember { mutableStateOf(RepositorioAltair.formatoDefecto()) }

    val elegidas = remember { mutableStateListOf<FotoElegidaPre>() }
    var tokenDrive by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { tokenDrive = DriveAltair.tokenValido(ctx) }

    var abrirDriveMulti by remember { mutableStateOf(false) }
    var abrirDriveCarpeta by remember { mutableStateOf(false) }
    var trabajando by remember { mutableStateOf(false) }
    var progreso by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    fun agregaElegidas(nuevas: List<FotoElegidaPre>) {
        val claves = elegidas.map { it.clave }.toMutableSet()
        for (n in nuevas) {
            if (claves.add(n.clave)) elegidas.add(n)
        }
    }

    val pickerMovil = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) agregaElegidas(uris.map { FotoElegidaPre.DeMovil(it) })
    }

    BackHandler(enabled = !trabajando) {
        when {
            abrirDriveMulti -> abrirDriveMulti = false
            abrirDriveCarpeta -> abrirDriveCarpeta = false
            paso == 2 -> paso = 1
            else -> onCerrar()
        }
    }

    fun crearYFinalizar(automatico: Boolean) {
        if (trabajando) return
        scope.launch {
            trabajando = true
            error = ""
            progreso = "Creando álbum…"
            runCatching {
                val albumBase = RepositorioAltair.creaAlbum(
                    titulo = titulo,
                    lugar = lugar,
                    fechaTexto = fecha,
                    tipo = tipo,
                    formato = formato,
                )
                val capas = ArrayList<CapaFoto>(elegidas.size)
                elegidas.forEachIndexed { idx, item ->
                    progreso = "Preparando foto ${idx + 1} de ${elegidas.size}…"
                    when (item) {
                        is FotoElegidaPre.DeDrive -> {
                            val localPre = CacheMiniaturasDrive.miniaturaLocal(ctx, item.archivo.id)
                            capas += CapaFoto(
                                driveId = item.archivo.id,
                                nombreArchivo = item.archivo.nombre,
                                miniaturaUrl = item.archivo.miniatura,
                                famHash = DriveAltair.guardarEnFamiliaImg(localPre),
                            )
                        }
                        is FotoElegidaPre.DeMovil -> {
                            capas += DriveAltair.importarYSubirFotoMovil(ctx, item.uri, albumBase)
                        }
                    }
                }
                val albumConFotos = if (capas.isNotEmpty()) {
                    val primero = capas.first()
                    val act = albumBase.copy(
                        fotosBandeja = capas,
                        portadaDriveId = primero.driveId.ifBlank { albumBase.portadaDriveId },
                        portadaLocal = primero.rutaLocal.ifBlank { albumBase.portadaLocal },
                        portadaFam = primero.famHash.ifBlank { albumBase.portadaFam },
                    )
                    RepositorioAltair.guardaAlbum(act)
                    act
                } else {
                    albumBase
                }

                if (automatico && capas.isNotEmpty()) {
                    generarBorradorDesdeCapas(
                        ctx = ctx,
                        album = albumConFotos,
                        capas = capas,
                        reemplazarVacias = true,
                        fondo = FondoPapel.LINO,
                        filtroElegido = albumConFotos.filtroAlbum,
                    ) { progreso = it }
                }
                Triple(albumConFotos.id, albumConFotos.titulo, RepositorioAltair.paginasDe(albumConFotos.id).size)
            }.onSuccess { (albumId, titAlbum, numPags) ->
                trabajando = false
                if (automatico) MauAltair.autoAlbum(numPags, elegidas.size) else MauAltair.albumCreado(titAlbum)
                AtajoAltair.pon(ctx)
                Widgets.refrescarTodos(ctx)
                onCreado(albumId)
            }.onFailure {
                trabajando = false
                error = it.message ?: "No se pudo crear el álbum"
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Paper)) {
        Column(Modifier.fillMaxSize()) {
            // Cabecera editorial oscura
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(BarraOscuraFondo)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnlaceRevista(
                    texto = if (paso == 2) "← Datos" else "← Cancelar",
                    color = BarraOscuraTinta.copy(alpha = 0.85f),
                ) {
                    if (!trabajando) {
                        if (paso == 2) paso = 1 else onCerrar()
                    }
                }
                NombreConPunto(if (paso == 1) "Nuevo álbum" else "Elegir fotos", 20.sp, BarraOscuraTinta)
                Text(
                    "PASO $paso/2",
                    fontFamily = Body,
                    fontWeight = FontWeight.Black,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = BarraOscuraAcento,
                )
            }

            if (paso == 1) {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Antetitulo("01 · DATOS DEL ÁLBUM", color = Acento)
                    CampoRevista("Título", titulo, "Ej. Verano en Kioto") { titulo = it }
                    CampoRevista("Lugar", lugar, "Ciudad o escapada (opcional)") { lugar = it }
                    CampoRevista("Fecha", fecha, "Ej. Dic 2026") { fecha = it }
                    Spacer(Modifier.height(4.dp))
                    MagChoice(
                        options = TipoAlbum.entries.map { it.nombre },
                        selected = TipoAlbum.entries.indexOf(tipo).coerceAtLeast(0),
                        label = "Tipo de álbum",
                    ) { idx -> tipo = TipoAlbum.entries[idx] }
                    MagChoice(
                        options = FormatoAlbum.entries.map { it.etiquetaCorta },
                        selected = FormatoAlbum.entries.indexOf(formato).coerceAtLeast(0),
                        label = "Formato de página y PDF",
                    ) { idx -> formato = FormatoAlbum.entries[idx] }
                }

                Filete(1.dp, Line)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Paper)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BotonC(
                        texto = "Siguiente: Elegir fotos",
                        flecha = "→",
                        fondo = AcentoBloque,
                        letra = SobreBloque,
                    ) { paso = 2 }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        EnlaceRevista("Saltar y crear vacío", color = Muted) {
                            crearYFinalizar(automatico = false)
                        }
                    }
                }
            } else {
                // Paso 2: Selección previa de fotos + botón automático
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Antetitulo("02 · FOTOS DEL ÁLBUM (${elegidas.size})", color = Acento)
                    Text(
                        "Elige las fotos que quieres usar en este álbum. Luego podrás añadir más desde el editor en cualquier momento.",
                        fontFamily = Body,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = Muted,
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (conectado) {
                            BotonSuave("☁ Drive (fotos)", Modifier.weight(1f)) {
                                if (!trabajando) abrirDriveMulti = true
                            }
                            BotonSuave("📁 Carpeta", Modifier.weight(1f)) {
                                if (!trabajando) abrirDriveCarpeta = true
                            }
                        }
                        BotonSuave("📱 Móvil", Modifier.weight(1f)) {
                            if (!trabajando) pickerMovil.launch("image/*")
                        }
                    }

                    if (error.isNotBlank()) {
                        Text(error, fontFamily = Body, fontSize = 12.sp, color = Peligro)
                    }

                    if (trabajando) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("✦", fontSize = 28.sp, color = Acento)
                                Text(
                                    progreso.ifBlank { "Preparando álbum…" },
                                    fontFamily = Grotesca,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = Charcoal,
                                )
                            }
                        }
                    } else if (elegidas.isEmpty()) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(Crudo)
                                .border(1.dp, Line)
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Todavía no has elegido fotos",
                                    fontFamily = Display,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = Charcoal,
                                )
                                Text(
                                    "Toca Drive, Carpeta o Móvil arriba para cargar el carrete de este álbum.",
                                    fontFamily = Body,
                                    fontSize = 12.sp,
                                    color = Muted,
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(elegidas, key = { _, it -> it.clave }) { idx, item ->
                                val req = remember(item.clave, tokenDrive) {
                                    when (item) {
                                        is FotoElegidaPre.DeDrive -> {
                                            val local = CacheMiniaturasDrive.miniaturaLocal(ctx, item.archivo.id)
                                            if (local != null) {
                                                ImageRequest.Builder(ctx).data(local).crossfade(false).build()
                                            } else {
                                                val url = DriveAltair.urlMiniatura(ctx, item.archivo, 320)
                                                ImageRequest.Builder(ctx).data(url).apply {
                                                    if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
                                                }.crossfade(true).build()
                                            }
                                        }
                                        is FotoElegidaPre.DeMovil -> ImageRequest.Builder(ctx).data(item.uri).crossfade(true).build()
                                    }
                                }
                                Box(
                                    Modifier
                                        .aspectRatio(1f)
                                        .background(Crudo)
                                        .border(1.dp, Line)
                                ) {
                                    AsyncImage(
                                        model = req,
                                        contentDescription = item.nombre,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(3.dp)
                                            .size(20.dp)
                                            .background(Color(0xCC16231D))
                                            .clickable { elegidas.removeAt(idx) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("✕", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }

                Filete(1.dp, Line)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Paper)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (elegidas.isNotEmpty()) {
                        BotonC(
                            texto = "✦ Hacer álbum automáticamente (${elegidas.size})",
                            flecha = "→",
                            fondo = AcentoBloque,
                            letra = SobreBloque,
                            enabled = !trabajando,
                        ) { crearYFinalizar(automatico = true) }
                        BotonSuave(
                            texto = "Empezar a maquetar a mano →",
                            modifier = Modifier.fillMaxWidth(),
                        ) { crearYFinalizar(automatico = false) }
                    } else {
                        BotonC(
                            texto = "Saltar y crear álbum vacío",
                            flecha = "→",
                            fondo = Charcoal,
                            letra = Paper,
                            enabled = !trabajando,
                        ) { crearYFinalizar(automatico = false) }
                    }
                }
            }
        }

        if (abrirDriveMulti) {
            PantDrive(
                onVolver = { abrirDriveMulti = false },
                onElegirMultiplesFotos = { lista ->
                    agregaElegidas(lista.map { FotoElegidaPre.DeDrive(it) })
                },
                tituloPersonalizado = "Fotos del álbum",
            )
        }

        if (abrirDriveCarpeta) {
            PantDrive(
                onVolver = { abrirDriveCarpeta = false },
                onElegirCarpeta = { id, nombre, _ ->
                    scope.launch {
                        trabajando = true
                        progreso = "Cargando fotos de «$nombre»…"
                        error = ""
                        runCatching {
                            DriveAltair.listarCarpeta(ctx, id).filter { !it.carpeta }.take(60)
                        }.onSuccess { lista ->
                            agregaElegidas(lista.map { FotoElegidaPre.DeDrive(it) })
                        }.onFailure {
                            error = it.message ?: "No se pudo leer la carpeta"
                        }
                        trabajando = false
                    }
                },
                tituloPersonalizado = "Carpeta del álbum",
            )
        }
    }
}
