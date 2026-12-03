package com.gonzalo.cian

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
 *  - Muestra las subcarpetas arriba y las **fotos en cuadrícula visual de 3 columnas con miniaturas reales**
 *    (incluidos JPG, PNG, HEIC y DNG vía `thumbnailLink` autenticado de Drive).
 *  - Al elegir foto desde el editor abre directamente la carpeta raíz configurada (con botón para volver a Mi unidad).
 *  - Permite elegir o crear la carpeta raíz de Altair y activar/desactivar la subida automática desde el móvil.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantDrive(
    onVolver: () -> Unit,
    onElegirFoto: ((driveId: String, nombre: String, miniaturaUrl: String) -> Unit)? = null,
) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val conectado = DriveAltair.disponible(ctx)

    val cambios = LaFamilia.cambios
    val carpetaGuardadaId = remember(cambios) { RepositorioAltair.carpetaRaizDriveId() }
    val carpetaElegidaNombre = remember(cambios) { RepositorioAltair.carpetaRaizDriveNombre() }
    val autoSubida = remember(cambios) { RepositorioAltair.subidaAutomaticaActiva() }

    // Si venimos a elegir foto y ya hay carpeta raíz configurada, abrir directamente ahí
    var pilaCarpetas by remember {
        mutableStateOf(
            if (onElegirFoto != null && carpetaGuardadaId.isNotBlank()) {
                listOf("root" to "Mi unidad", carpetaGuardadaId to carpetaElegidaNombre.substringAfterLast('/'))
            } else {
                listOf("root" to "Mi unidad")
            }
        )
    }
    var archivos by remember { mutableStateOf<List<GoogleDrive.Archivo>>(emptyList()) }
    var tokenDrive by remember { mutableStateOf("") }
    var cargando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var mostrarCrearCarpeta by remember { mutableStateOf(false) }
    var nombreNuevaCarpeta by remember { mutableStateOf("") }
    var fotoPreview by remember { mutableStateOf<GoogleDrive.Archivo?>(null) }

    BackHandler(enabled = fotoPreview != null) { fotoPreview = null }

    val actual = pilaCarpetas.last()

    fun recargar(id: String) {
        if (!conectado) return
        scope.launch {
            cargando = true; error = ""
            if (tokenDrive.isBlank()) {
                tokenDrive = DriveAltair.tokenValido(ctx)
            }
            runCatching { DriveAltair.listarCarpeta(ctx, id) }
                .onSuccess { archivos = it }
                .onFailure { error = it.message ?: "Error leyendo Google Drive" }
            cargando = false
        }
    }

    LaunchedEffect(actual.first, conectado) { recargar(actual.first) }

    val carpetas = remember(archivos) { archivos.filter { it.carpeta } }
    val fotos = remember(archivos) { archivos.filter { !it.carpeta } }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(t.papel)) {
        // Cabecera Dirección C
        Row(
            Modifier
                .fillMaxWidth()
                .background(t.cabeceraFondo)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "← VOLVER",
                fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp,
                color = t.cabeceraTinta,
                modifier = Modifier.clickable(onClick = onVolver).padding(vertical = 4.dp),
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (onElegirFoto != null) "ELEGIR FOTO" else "GOOGLE DRIVE",
                    fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 18.sp, color = t.cabeceraTinta,
                )
                Text(".", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 18.sp, color = t.acentoBrillante)
            }
            if (conectado) {
                Text(
                    "+ CARPETA",
                    fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp,
                    color = t.acentoBrillante,
                    modifier = Modifier.clickable { mostrarCrearCarpeta = true }.padding(vertical = 4.dp),
                )
            } else {
                Spacer(Modifier.width(48.dp))
            }
        }

        if (!conectado) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("GOOGLE DRIVE NO CONFIGURADO", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 20.sp, color = t.tinta)
                Text(
                    "Pon tus credenciales de Google Drive una sola vez en Polaris → Ajustes → Nube y todas las apps de La Familia (incluida Altair) quedarán conectadas.",
                    fontFamily = Cuerpo, fontSize = 13.sp, color = t.apagado,
                )
            }
            return@Box
        }

        // Tarjeta de carpeta raíz elegida + toggle subida automática (en modo gestión)
        if (onElegirFoto == null) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).background(t.crudo).border(1.5.dp, t.tinta).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("CARPETA RAÍZ DE ALTAIR", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = t.acento, letterSpacing = 1.sp)
                Text(carpetaElegidaNombre, fontFamily = Grotesca, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = t.tinta)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Subir fotos del móvil automáticamente", fontFamily = Cuerpo, fontSize = 12.sp, color = t.tinta)
                    Box(
                        Modifier.background(if (autoSubida) t.acento else t.arena).border(1.dp, t.tinta)
                            .clickable { RepositorioAltair.ponSubidaAutomatica(!autoSubida) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            if (autoSubida) "ACTIVADO" else "MANUAL",
                            fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp,
                            color = if (autoSubida) t.sobreAcento else t.tinta,
                        )
                    }
                }
                BotonEditorial(
                    texto = "Usar «${actual.second}» como carpeta raíz",
                    flecha = "✓",
                    primario = true,
                    onClick = {
                        val ruta = pilaCarpetas.joinToString("/") { it.second }
                        RepositorioAltair.guardaCarpetaRaizDrive(actual.first, ruta)
                    },
                )
            }
        }

        // Migas de navegación
        Row(
            Modifier.fillMaxWidth().background(t.arena).padding(horizontal = 16.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                pilaCarpetas.joinToString(" / ") { it.second },
                fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = t.tinta,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (pilaCarpetas.size > 1) {
                Text(
                    "SUBIR ↑",
                    fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = t.acento,
                    modifier = Modifier.clickable { pilaCarpetas = pilaCarpetas.dropLast(1) }.padding(start = 10.dp),
                )
            }
        }

        if (error.isNotBlank()) {
            Text(error, fontFamily = Cuerpo, fontSize = 12.sp, color = Color(0xFFB9382C), modifier = Modifier.padding(16.dp))
        } else if (cargando) {
            Text("Cargando carpeta de Google Drive…", fontFamily = Cuerpo, fontSize = 13.sp, color = t.apagado, modifier = Modifier.padding(16.dp))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (carpetas.isEmpty() && fotos.isEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        Text("Esta carpeta está vacía (sin subcarpetas ni fotos).", fontFamily = Cuerpo, fontSize = 13.sp, color = t.apagado, modifier = Modifier.padding(4.dp))
                    }
                }

                // Subcarpetas arriba (ancho completo)
                items(carpetas, key = { "dir_${it.id}" }, span = { GridItemSpan(3) }) { dir ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(t.crudo)
                            .border(1.dp, t.linea)
                            .clickable { pilaCarpetas = pilaCarpetas + (dir.id to dir.nombre) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("CARPETA", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 9.sp, color = t.acento, letterSpacing = 0.8.sp)
                            Text(dir.nombre, fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = t.tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("→", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = t.acento)
                    }
                }

                if (fotos.isNotEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        Text(
                            "${fotos.size} FOTOS · ${if (onElegirFoto != null) "TOCA PARA ELEGIR · MANTÉN PARA AMPLIAR" else "TOCA O MANTÉN PARA AMPLIAR"}",
                            fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp,
                            color = t.apagado, letterSpacing = 0.6.sp,
                            modifier = Modifier.padding(top = if (carpetas.isNotEmpty()) 8.dp else 0.dp, bottom = 2.dp),
                        )
                    }
                }

                // Fotos en cuadrícula visual de 3 columnas con miniaturas reales de Google Drive
                items(fotos, key = { "img_${it.id}" }) { foto ->
                    val urlThumb = remember(foto.id, foto.miniatura) { DriveAltair.urlMiniatura(ctx, foto, 400) }
                    val req = remember(urlThumb, tokenDrive) {
                        ImageRequest.Builder(ctx)
                            .data(urlThumb)
                            .apply {
                                if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
                            }
                            .crossfade(true)
                            .build()
                    }
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .background(t.crudo)
                            .border(1.dp, t.linea)
                            .combinedClickable(
                                onClick = {
                                    if (onElegirFoto != null) {
                                        onElegirFoto(foto.id, foto.nombre, foto.miniatura)
                                        onVolver()
                                    } else {
                                        fotoPreview = foto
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
                        // Degradado sutil abajo con el nombre corto
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB0B1215))))
                                .padding(horizontal = 4.dp, vertical = 3.dp)
                        ) {
                            Text(
                                foto.nombre,
                                fontFamily = Cuerpo, fontSize = 9.sp, color = Color(0xFFF3F5F2),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }

    // Preview en grande tipo Quick Look / iPhone al mantener pulsada una foto
    fotoPreview?.let { foto ->
        val urlGrande = remember(foto.id, foto.miniatura) { DriveAltair.urlMiniatura(ctx, foto, 1600) }
        val reqGrande = remember(urlGrande, tokenDrive) {
            ImageRequest.Builder(ctx)
                .data(urlGrande)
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
                    .background(t.papel)
                    .border(1.5.dp, t.tinta)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        foto.nombre,
                        fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = t.tinta,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Text(
                        "CERRAR ✕",
                        fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = t.acento,
                        modifier = Modifier.clickable { fotoPreview = null }.padding(start = 10.dp),
                    )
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
                    BotonEditorial("Usar esta foto en la página", flecha = "→", primario = true) {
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
            containerColor = t.papel,
            title = { Text("NUEVA CARPETA EN DRIVE", fontFamily = Grotesca, fontWeight = FontWeight.Black, color = t.tinta) },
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
                                .onSuccess { recargar(actual.first) }
                                .onFailure { error = it.message ?: "No pude crear la carpeta" }
                        }
                    }
                }) { Text("CREAR", fontWeight = FontWeight.ExtraBold, color = t.acento) }
            },
            dismissButton = {
                TextButton(onClick = { mostrarCrearCarpeta = false }) { Text("Cancelar", color = t.apagado) }
            },
        )
    }
}
