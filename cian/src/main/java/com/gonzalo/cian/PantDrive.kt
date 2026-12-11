package com.gonzalo.cian

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.nucleo.GoogleDrive
import kotlinx.coroutines.launch

/**
 * Explorador visual de Google Drive para Altair:
 *  - Modo foto (`onElegirFoto != null`): elige cualquier foto con caché de índice y miniaturas 0 ms.
 *  - Modo carpeta (`onElegirCarpeta != null`): selecciona una carpeta de Drive para subida o para caché local.
 *  - Barra rápida de carpetas favoritas (Mi unidad, carpeta de subida y carpetas en caché).
 *  - Quick Look al mantener pulsada una foto.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantDrive(
    onVolver: () -> Unit,
    onElegirFoto: ((driveId: String, nombre: String, miniaturaUrl: String) -> Unit)? = null,
    onElegirMultiplesFotos: ((List<GoogleDrive.Archivo>) -> Unit)? = null,
    onElegirCarpeta: ((id: String, nombre: String, ruta: String) -> Unit)? = null,
    tituloPersonalizado: String? = null,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val conectado = DriveAltair.disponible(ctx)

    val cambios = LaFamilia.cambios
    val versionCache = CacheMiniaturasDrive.version
    val carpetaGuardadaId = remember(cambios) { RepositorioAltair.carpetaRaizDriveId() }
    val carpetaElegidaNombre = remember(cambios) { RepositorioAltair.carpetaRaizDriveNombre() }
    val autoSubida = remember(cambios) { RepositorioAltair.subidaAutomaticaActiva() }
    val carpetasCache = remember(cambios) { RepositorioAltair.carpetasCacheDrive() }

    val modoElegirFotos = onElegirFoto != null || onElegirMultiplesFotos != null
    val seleccionadas = remember { mutableStateMapOf<String, GoogleDrive.Archivo>() }

    // Si venimos a elegir foto(s) y ya hay carpeta favorita o raíz configurada, abrir directamente ahí
    var pilaCarpetas by remember {
        mutableStateOf(
            when {
                modoElegirFotos && carpetasCache.isNotEmpty() -> {
                    val primera = carpetasCache.first()
                    listOf("root" to "Mi unidad", primera.id to primera.nombre)
                }
                modoElegirFotos && carpetaGuardadaId.isNotBlank() -> {
                    listOf("root" to "Mi unidad", carpetaGuardadaId to carpetaElegidaNombre.substringAfterLast('/'))
                }
                else -> listOf("root" to "Mi unidad")
            }
        )
    }

    var archivos by remember { mutableStateOf<List<GoogleDrive.Archivo>>(emptyList()) }
    var tokenDrive by remember { mutableStateOf("") }
    var cargando by remember { mutableStateOf(false) }
    var refrescandoEnSegundoPlano by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var mostrarCrearCarpeta by remember { mutableStateOf(false) }
    var nombreNuevaCarpeta by remember { mutableStateOf("") }
    var fotoPreview by remember { mutableStateOf<GoogleDrive.Archivo?>(null) }

    BackHandler(enabled = fotoPreview != null) { fotoPreview = null }

    val actual = pilaCarpetas.last()

    fun recargar(id: String, forzarSoloRed: Boolean = false) {
        if (!conectado) return
        scope.launch {
            error = ""
            // 1. Índice instantáneo desde disco si existe
            val cacheado = if (forzarSoloRed) null else CacheMiniaturasDrive.leeIndiceCache(ctx, id)
            if (cacheado != null) {
                archivos = cacheado
                cargando = false
                refrescandoEnSegundoPlano = true
            } else {
                cargando = true
                refrescandoEnSegundoPlano = false
            }

            if (tokenDrive.isBlank()) {
                tokenDrive = DriveAltair.tokenValido(ctx)
            }

            runCatching { DriveAltair.listarCarpeta(ctx, id) }
                .onSuccess { lista ->
                    archivos = lista
                    CacheMiniaturasDrive.guardaIndiceCache(ctx, id, lista)
                    // Si es una carpeta marcada en caché, asegurar sus miniaturas en disco en segundo plano
                    val esMarcada = id == carpetaGuardadaId || carpetasCache.any { it.id == id }
                    if (esMarcada && tokenDrive.isNotBlank()) {
                        launch {
                            for (a in lista.filter { !it.carpeta }.take(60)) {
                                if (CacheMiniaturasDrive.miniaturaLocal(ctx, a.id) == null) {
                                    CacheMiniaturasDrive.cachearMiniatura(ctx, a, tokenDrive)
                                }
                            }
                        }
                    }
                }
                .onFailure {
                    if (cacheado == null) error = it.message ?: "Error leyendo Google Drive"
                }
            cargando = false
            refrescandoEnSegundoPlano = false
        }
    }

    LaunchedEffect(actual.first, conectado) { recargar(actual.first) }

    val carpetas = remember(archivos) { archivos.filter { it.carpeta } }
    val fotos = remember(archivos) { archivos.filter { !it.carpeta } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Paper)) {
            // Cabecera editorial oscura acorde con el resto de la familia
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(BarraOscuraFondo)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnlaceRevista(
                    texto = "← Volver",
                    color = BarraOscuraTinta.copy(alpha = 0.85f),
                    onClick = onVolver,
                )
                NombreConPunto(
                    nombre = tituloPersonalizado ?: when {
                        onElegirMultiplesFotos != null -> "Elegir fotos"
                        onElegirFoto != null -> "Elegir foto"
                        onElegirCarpeta != null -> "Elegir carpeta"
                        else -> "Google Drive"
                    },
                    tam = 20.sp,
                    color = BarraOscuraTinta,
                )
                if (conectado) {
                    EnlaceRevista(
                        texto = "+ Carpeta",
                        color = BarraOscuraAcento,
                        onClick = { mostrarCrearCarpeta = true },
                    )
                } else {
                    Spacer(Modifier.width(56.dp))
                }
            }

            if (!conectado) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Antetitulo("SIN CONEXIÓN", color = Charcoal)
                    Text("Google Drive no configurado", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Charcoal)
                    Text(
                        "Pon tus credenciales de Google Drive una sola vez en Polaris → Ajustes → Nube y todas las apps de La Familia (incluida Altair) quedarán conectadas.",
                        fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp, color = Muted,
                    )
                }
                return@Box
            }

            // Accesos rápidos a carpetas en caché / favoritas
            val atajos = remember(carpetaGuardadaId, carpetaElegidaNombre, carpetasCache) {
                buildList {
                    add(Triple("root", "Mi unidad", "Mi unidad"))
                    if (carpetaGuardadaId.isNotBlank()) {
                        add(Triple(carpetaGuardadaId, carpetaElegidaNombre.substringAfterLast('/'), carpetaElegidaNombre))
                    }
                    carpetasCache.forEach { c ->
                        if (none { it.first == c.id }) {
                            add(Triple(c.id, c.nombre, c.ruta))
                        }
                    }
                }
            }
            LazyRow(
                modifier = Modifier.fillMaxWidth().background(Crudo).padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(atajos, key = { it.first }) { (id, nombre, _) ->
                    val activo = actual.first == id
                    Box(
                        Modifier
                            .background(if (activo) Charcoal else Paper)
                            .border(1.dp, if (activo) Charcoal else Line)
                            .clickable {
                                pilaCarpetas = if (id == "root") {
                                    listOf("root" to "Mi unidad")
                                } else {
                                    listOf("root" to "Mi unidad", id to nombre)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            nombre,
                            fontFamily = Body, fontWeight = if (activo) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 11.sp, color = if (activo) Paper else Charcoal,
                            maxLines = 1,
                        )
                    }
                }
            }
            Filete(alto = 1.dp, color = Line)

            // Barra de acción cuando se elige carpeta para subida o caché
            if (onElegirCarpeta != null) {
                Row(
                    Modifier.fillMaxWidth().background(Sand.copy(alpha = 0.45f)).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Etiqueta("CARPETA ACTUAL", color = Acento)
                        Text(
                            pilaCarpetas.joinToString(" / ") { it.second },
                            fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Charcoal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BotonC(
                        texto = "Elegir esta",
                        flecha = "✓",
                        fondo = AcentoBloque,
                        letra = SobreAcento,
                        onClick = {
                            val ruta = pilaCarpetas.joinToString("/") { it.second }
                            onElegirCarpeta(actual.first, actual.second, ruta)
                            onVolver()
                        },
                    )
                }
                Filete(alto = 1.dp, color = Line)
            } else if (!modoElegirFotos) {
                // Modo gestión general desde Ajustes antiguos o vista directa
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).background(Crudo).border(1.dp, Line).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Etiqueta("CARPETA RAÍZ DE SUBIDA", color = Acento)
                    Text(carpetaElegidaNombre, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Charcoal)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Subir fotos del móvil automáticamente", fontFamily = Body, fontSize = 13.sp, color = Charcoal)
                        Interruptor(activo = autoSubida) { RepositorioAltair.ponSubidaAutomatica(it) }
                    }
                    BotonC(
                        texto = "Usar «${actual.second}» aquí",
                        flecha = "✓",
                        modifier = Modifier.fillMaxWidth(),
                        fondo = Charcoal,
                        letra = Paper,
                        onClick = {
                            val ruta = pilaCarpetas.joinToString("/") { it.second }
                            RepositorioAltair.guardaCarpetaRaizDrive(actual.first, ruta)
                        },
                    )
                }
            }

            // Migas de ruta y botón Subir / Refrescar
            Row(
                Modifier.fillMaxWidth().background(Sand.copy(alpha = 0.3f)).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    pilaCarpetas.joinToString(" / ") { it.second },
                    fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = Muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (refrescandoEnSegundoPlano) {
                        Text("Actualizando…", fontFamily = Body, fontSize = 11.sp, color = Acento)
                    } else {
                        Text(
                            "↻",
                            fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Charcoal,
                            modifier = Modifier.clickable { recargar(actual.first, forzarSoloRed = true) }.padding(horizontal = 4.dp),
                        )
                    }
                    if (pilaCarpetas.size > 1) {
                        Text(
                            "Subir ↑",
                            fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Acento,
                            modifier = Modifier.clickable { pilaCarpetas = pilaCarpetas.dropLast(1) },
                        )
                    }
                }
            }

            if (error.isNotBlank()) {
                Text(error, fontFamily = Body, fontSize = 13.sp, color = Peligro, modifier = Modifier.padding(16.dp))
            } else if (cargando && archivos.isEmpty()) {
                Text("Cargando carpeta de Google Drive…", fontFamily = Body, fontSize = 13.sp, color = Muted, modifier = Modifier.padding(16.dp))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (carpetas.isEmpty() && fotos.isEmpty()) {
                        item(span = { GridItemSpan(3) }) {
                            Text("Esta carpeta está vacía.", fontFamily = Body, fontSize = 13.sp, color = Muted, modifier = Modifier.padding(4.dp))
                        }
                    }

                    // Subcarpetas
                    items(carpetas, key = { "dir_${it.id}" }, span = { GridItemSpan(3) }) { dir ->
                        val enCache = carpetasCache.any { it.id == dir.id }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(Crudo)
                                .border(1.dp, Line)
                                .clickable { pilaCarpetas = pilaCarpetas + (dir.id to dir.nombre) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Etiqueta(if (enCache) "CARPETA · EN CACHÉ" else "CARPETA", color = if (enCache) Acento else Muted)
                                Text(dir.nombre, fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("→", fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Acento)
                        }
                    }

                    if (fotos.isNotEmpty() && onElegirCarpeta == null) {
                        item(span = { GridItemSpan(3) }) {
                            Etiqueta(
                                t = "${fotos.size} fotos · ${if (onElegirFoto != null) "Toca para elegir · Mantén para ampliar" else "Toca o mantén para ampliar"}",
                                modifier = Modifier.padding(top = if (carpetas.isNotEmpty()) 8.dp else 0.dp, bottom = 2.dp),
                            )
                        }
                    }

                    // Cuadrícula de fotos (priorizando miniatura cacheada en disco = 0 ms)
                    if (onElegirCarpeta == null) {
                        items(fotos, key = { "img_${it.id}" }) { foto ->
                            val archivoLocal = remember(foto.id, versionCache) { CacheMiniaturasDrive.miniaturaLocal(ctx, foto.id) }
                            val urlThumb = remember(foto.id, foto.miniatura) { DriveAltair.urlMiniatura(ctx, foto, 400) }
                            val req = remember(archivoLocal, urlThumb, tokenDrive) {
                                if (archivoLocal != null) {
                                    ImageRequest.Builder(ctx)
                                        .data(archivoLocal)
                                        .crossfade(false)
                                        .build()
                                } else {
                                    ImageRequest.Builder(ctx)
                                        .data(urlThumb)
                                        .apply {
                                            if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
                                        }
                                        .crossfade(true)
                                        .build()
                                }
                            }
                            val estaSel = onElegirMultiplesFotos != null && seleccionadas.containsKey(foto.id)
                            Box(
                                Modifier
                                    .aspectRatio(1f)
                                    .background(Crudo)
                                    .border(if (estaSel) 3.dp else 1.dp, if (estaSel) Acento else Line)
                                    .combinedClickable(
                                        onClick = {
                                            when {
                                                onElegirMultiplesFotos != null -> {
                                                    if (seleccionadas.containsKey(foto.id)) seleccionadas.remove(foto.id)
                                                    else seleccionadas[foto.id] = foto
                                                }
                                                onElegirFoto != null -> {
                                                    onElegirFoto(foto.id, foto.nombre, foto.miniatura)
                                                    onVolver()
                                                }
                                                else -> fotoPreview = foto
                                            }
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            fotoPreview = foto
                                        },
                                    )
                            ) {
                                AsyncImage(
                                    model = req,
                                    contentDescription = foto.nombre,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (onElegirMultiplesFotos != null) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(22.dp)
                                            .background(if (estaSel) Acento else Color(0x8816231D))
                                            .border(1.dp, Color.White),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (estaSel) {
                                            Text("✓", fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 12.sp, color = SobreAcento)
                                        }
                                    }
                                }
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB0B1215))))
                                        .padding(horizontal = 4.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        foto.nombre,
                                        fontFamily = Body, fontSize = 9.sp, color = Color(0xFFF3F5F2),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    } else if (fotos.isNotEmpty()) {
                        item(span = { GridItemSpan(3) }) {
                            Text(
                                "Contiene ${fotos.size} imágenes listas para usar o cachear.",
                                fontFamily = Body, fontSize = 12.sp, color = Muted,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
            }

            if (onElegirMultiplesFotos != null && conectado) {
                Filete(1.dp, Charcoal)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Paper)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (fotos.isNotEmpty()) {
                        val todasElegidas = fotos.all { seleccionadas.containsKey(it.id) }
                        BotonSuave(
                            texto = if (todasElegidas) "Quitar todas" else "Todas (${fotos.size})",
                        ) {
                            if (todasElegidas) {
                                fotos.forEach { seleccionadas.remove(it.id) }
                            } else {
                                fotos.forEach { seleccionadas[it.id] = it }
                            }
                        }
                    }
                    BotonC(
                        texto = if (seleccionadas.isEmpty()) "Toca fotos" else "Usar ${seleccionadas.size} fotos",
                        flecha = "✓",
                        fondo = AcentoBloque,
                        letra = SobreBloque,
                        enabled = seleccionadas.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) {
                        onElegirMultiplesFotos(seleccionadas.values.toList())
                        onVolver()
                    }
                }
            }
        }

        // Quick Look en grande al mantener pulsada una foto
        fotoPreview?.let { foto ->
            val archivoLocal = remember(foto.id, versionCache) { CacheMiniaturasDrive.miniaturaLocal(ctx, foto.id) }
            val urlGrande = remember(foto.id, foto.miniatura) { DriveAltair.urlMiniatura(ctx, foto, 1600) }
            val reqGrande = remember(urlGrande, tokenDrive, archivoLocal) {
                ImageRequest.Builder(ctx)
                    .data(if (foto.miniatura.isBlank() && archivoLocal != null) archivoLocal else urlGrande)
                    .apply { if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive") }
                    .crossfade(true)
                    .build()
            }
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
                            foto.nombre,
                            fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Charcoal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        EnlaceRevista("Cerrar ✕", acento = true) { fotoPreview = null }
                    }
                    MarcoPaspartu(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 440.dp),
                        grosor = 6.dp,
                    ) {
                        AsyncImage(
                            model = reqGrande,
                            contentDescription = foto.nombre,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().background(Color(0xFF0E1619)),
                        )
                    }
                    if (onElegirFoto != null) {
                        BotonC(
                            texto = "Usar esta foto en la página",
                            flecha = "→",
                            modifier = Modifier.fillMaxWidth(),
                            fondo = AcentoBloque,
                            letra = SobreBloque,
                        ) {
                            val f = foto
                            fotoPreview = null
                            onElegirFoto(f.id, f.nombre, f.miniatura)
                            onVolver()
                        }
                    }
                }
            }
        }
    }

    if (mostrarCrearCarpeta) {
        AlertDialog(
            onDismissRequest = { mostrarCrearCarpeta = false },
            containerColor = Paper,
            title = { Text("Nueva carpeta en Drive", fontFamily = Display, fontWeight = FontWeight.Bold, color = Charcoal) },
            text = {
                OutlinedTextField(
                    value = nombreNuevaCarpeta, onValueChange = { nombreNuevaCarpeta = it },
                    label = { Text("Nombre de la carpeta") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val nombre = nombreNuevaCarpeta.trim()
                    if (nombre.isNotBlank()) {
                        mostrarCrearCarpeta = false
                        nombreNuevaCarpeta = ""
                        scope.launch {
                            runCatching { DriveAltair.crearCarpeta(ctx, actual.first, nombre) }
                                .onSuccess { recargar(actual.first, forzarSoloRed = true) }
                                .onFailure { error = it.message ?: "No pude crear la carpeta" }
                        }
                    }
                }) { Text("Crear", fontWeight = FontWeight.Bold, color = Acento) }
            },
            dismissButton = {
                TextButton(onClick = { mostrarCrearCarpeta = false }) { Text("Cancelar", color = Muted) }
            },
        )
    }
}
