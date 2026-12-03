package com.gonzalo.cian

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.nucleo.GoogleDrive
import kotlinx.coroutines.launch

/**
 * Explorador de Google Drive para Altair:
 *  - Permite elegir o crear la carpeta raíz de Altair en tu Google Drive (p. ej. `Familia/Altair` o cualquier otra).
 *  - Activar/desactivar la subida automática a Drive de las fotos importadas desde el móvil.
 *  - En modo selector (`onElegirFoto != null`), permite tocar cualquier foto de Drive para insertarla en una página.
 */
@Composable
fun PantDrive(
    onVolver: () -> Unit,
    onElegirFoto: ((driveId: String, nombre: String) -> Unit)? = null,
) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val conectado = DriveAltair.disponible(ctx)

    var pilaCarpetas by remember { mutableStateOf(listOf("root" to "Mi unidad")) }
    var archivos by remember { mutableStateOf<List<GoogleDrive.Archivo>>(emptyList()) }
    var cargando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var mostrarCrearCarpeta by remember { mutableStateOf(false) }
    var nombreNuevaCarpeta by remember { mutableStateOf("") }

    val actual = pilaCarpetas.last()
    val cambios = LaFamilia.cambios
    val carpetaElegidaNombre = remember(cambios) { RepositorioAltair.carpetaRaizDriveNombre() }
    val autoSubida = remember(cambios) { RepositorioAltair.subidaAutomaticaActiva() }

    fun recargar(id: String) {
        if (!conectado) return
        scope.launch {
            cargando = true; error = ""
            runCatching { DriveAltair.listarCarpeta(ctx, id) }
                .onSuccess { archivos = it }
                .onFailure { error = it.message ?: "Error leyendo Google Drive" }
            cargando = false
        }
    }

    LaunchedEffect(actual.first, conectado) { recargar(actual.first) }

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
            return
        }

        // Tarjeta de carpeta raíz elegida + toggle subida automática
        if (onElegirFoto == null) {
            Column(
                Modifier.fillMaxWidth().padding(16.dp).background(t.crudo).border(1.5.dp, t.tinta).padding(12.dp),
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
            Modifier.fillMaxWidth().background(t.arena).padding(horizontal = 16.dp, vertical = 8.dp),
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
                    modifier = Modifier.clickable { pilaCarpetas = pilaCarpetas.dropLast(1) }.padding(start = 8.dp),
                )
            }
        }

        if (error.isNotBlank()) {
            Text(error, fontFamily = Cuerpo, fontSize = 12.sp, color = androidx.compose.ui.graphics.Color(0xFFB9382C), modifier = Modifier.padding(16.dp))
        } else if (cargando) {
            Text("Cargando carpeta de Google Drive…", fontFamily = Cuerpo, fontSize = 13.sp, color = t.apagado, modifier = Modifier.padding(16.dp))
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (archivos.isEmpty()) {
                    item {
                        Text("Esta carpeta está vacía (sin subcarpetas ni fotos).", fontFamily = Cuerpo, fontSize = 13.sp, color = t.apagado)
                    }
                }
                items(archivos, key = { it.id }) { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(t.crudo)
                            .border(1.dp, t.linea)
                            .clickable {
                                if (item.carpeta) {
                                    pilaCarpetas = pilaCarpetas + (item.id to item.nombre)
                                } else if (onElegirFoto != null) {
                                    onElegirFoto(item.id, item.nombre)
                                    onVolver()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (item.carpeta) "CARPETA" else "FOTO",
                                fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 9.sp,
                                color = if (item.carpeta) t.acento else t.apagado, letterSpacing = 0.8.sp,
                            )
                            Text(
                                item.nombre,
                                fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = t.tinta,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            if (item.carpeta) "→" else if (onElegirFoto != null) "ELEGIR" else "✓",
                            fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = t.acento,
                        )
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
