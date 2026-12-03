package com.gonzalo.cian

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.AlertDialog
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

/**
 * Ficha «doble página» de un álbum (Dirección C):
 * apertura fotográfica a todo el ancho con paspartú, rejilla de 3 cifras, carpeta de Drive
 * vinculada y mapa completo de páginas para abrir en el editor o exportar a PDF.
 */
@Composable
fun PantFicha(
    albumId: String,
    onVolver: () -> Unit,
    onEditarPagina: (albumId: String, paginaId: String) -> Unit,
    onExportarPdf: (String) -> Unit,
    onAbrirDrive: () -> Unit,
) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val cambios = LaFamilia.cambios
    val album = remember(albumId, cambios) { RepositorioAltair.album(albumId) }
    val paginas = remember(albumId, cambios) { RepositorioAltair.paginasDe(albumId) }
    var confirmarBorrar by remember { mutableStateOf(false) }

    if (album == null) {
        Box(Modifier.fillMaxSize().background(t.papel), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Álbum no encontrado", fontFamily = Grotesca, fontWeight = FontWeight.Bold, color = t.tinta)
                BotonEditorial("Volver", onClick = onVolver, modifier = Modifier.width(180.dp))
            }
        }
        return
    }

    val totalFotos = paginas.sumOf { it.fotos.size }
    val portadaFile = remember(album.portadaLocal, album.portadaDriveId) {
        DriveAltair.archivoLocalSiExiste(ctx, CapaFoto(driveId = album.portadaDriveId, rutaLocal = album.portadaLocal))
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(t.papel),
        contentPadding = PaddingValues(bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Apertura editorial a todo el ancho
        item(span = { GridItemSpan(2) }) {
            Column {
                Box(Modifier.fillMaxWidth().height(250.dp).background(t.cabeceraFondo)) {
                    if (portadaFile != null) {
                        AsyncImage(model = portadaFile, contentDescription = album.titulo, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color(0xAA152024), Color(0x55152024), Color(0xEE152024)))
                        )
                    )
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "← VOLVER",
                            fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp,
                            color = Color(0xFFF3F5F2), letterSpacing = 0.8.sp,
                            modifier = Modifier.clickable(onClick = onVolver).padding(vertical = 4.dp),
                        )
                        Text(
                            "BORRAR",
                            fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                            color = Color(0xCCF3F5F2), letterSpacing = 0.8.sp,
                            modifier = Modifier.clickable { confirmarBorrar = true }.padding(vertical = 4.dp),
                        )
                    }

                    MarcoPaspartu(
                        Modifier.align(Alignment.BottomEnd).padding(16.dp).size(84.dp, 110.dp),
                        grosor = 5.dp,
                    ) {
                        if (portadaFile != null) {
                            AsyncImage(model = portadaFile, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Box(Modifier.fillMaxSize().background(t.acento), contentAlignment = Alignment.Center) {
                                VistaAssetDecoracion("estrella_altair", Modifier.size(36.dp), colorOverride = 0xFFF4EBD6)
                            }
                        }
                    }

                    Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 116.dp, bottom = 16.dp)) {
                        Box(Modifier.background(t.acento).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            Text(album.tipo.nombre.uppercase(), fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = t.sobreAcento, letterSpacing = 0.8.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            album.titulo.uppercase(),
                            fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 30.sp,
                            color = Color(0xFFF3F5F2), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOf(album.lugar, album.fechaTexto).filter { it.isNotBlank() }.joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(meta, fontFamily = EditorialSerif, fontSize = 13.sp, color = Color(0xDDF3F5F2))
                        }
                    }
                }

                // Rejilla de 3 cifras Dirección C
                Row(Modifier.fillMaxWidth().border(1.5.dp, t.tinta)) {
                    BloqueCifra(paginas.size.toString(), "Páginas", Modifier.weight(1f))
                    BloqueCifra(totalFotos.toString(), "Fotos", Modifier.weight(1f))
                    BloqueCifra(album.formato.etiquetaCorta.substringBefore(" "), album.formato.etiquetaCorta.substringAfter(" "), Modifier.weight(1f))
                }
            }
        }

        // Botones de acción principal + Carpeta Drive
        item(span = { GridItemSpan(2) }) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonEditorial(
                    texto = "Abrir editor de páginas",
                    primario = true,
                    onClick = {
                        val primera = paginas.firstOrNull() ?: RepositorioAltair.creaPagina(album.id)
                        onEditarPagina(album.id, primera.id)
                    },
                )
                BotonEditorial(
                    texto = "Exportar álbum a PDF",
                    flecha = "↓",
                    primario = false,
                    onClick = { onExportarPdf(album.id) },
                )

                Column(
                    Modifier.fillMaxWidth().background(t.crudo).border(1.dp, t.tinta)
                        .clickable(onClick = onAbrirDrive).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text("01 · CARPETA EN GOOGLE DRIVE", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = t.acento, letterSpacing = 1.sp)
                    Text(
                        album.carpetaDriveRuta.ifBlank { "${RepositorioAltair.carpetaRaizDriveNombre()}/${album.titulo}" },
                        fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = t.tinta,
                    )
                    Text(
                        if (DriveAltair.disponible(ctx)) "Toca para explorar fotos en Drive · Subida automática activa"
                        else "Drive no conectado todavía (las fotos se guardan en local)",
                        fontFamily = Cuerpo, fontSize = 11.sp, color = t.apagado,
                    )
                }

                Spacer(Modifier.height(4.dp))
                AntetituloEditorial(
                    numero = "02",
                    titulo = "Páginas del álbum",
                    accion = "+ Nueva página",
                    onAccion = {
                        val nueva = RepositorioAltair.creaPagina(album.id)
                        onEditarPagina(album.id, nueva.id)
                    },
                )
            }
        }

        // Miniaturas de páginas
        itemsIndexed(paginas) { idx, pag ->
            val padStart = if (idx % 2 == 0) 16.dp else 0.dp
            val padEnd = if (idx % 2 == 1) 16.dp else 0.dp
            Column(
                Modifier
                    .padding(start = padStart, end = padEnd)
                    .background(t.crudo)
                    .border(1.dp, t.tinta)
                    .clickable { onEditarPagina(album.id, pag.id) }
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(album.formato.ratio)
                        .background(Color(if (pag.colorFondoPropio != 0L) pag.colorFondoPropio else pag.fondo.colorFondo))
                        .border(1.dp, t.linea),
                    contentAlignment = Alignment.Center,
                ) {
                    val primeraFoto = pag.fotos.firstOrNull()
                    val file = primeraFoto?.let { DriveAltair.archivoLocalSiExiste(ctx, it) }
                    if (file != null) {
                        AsyncImage(model = file, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(6.dp))
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%02d".format(idx + 1), fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 24.sp, color = Color(pag.fondo.colorTinta).copy(alpha = 0.35f))
                            Text(pag.disposicion.nombre, fontFamily = Cuerpo, fontSize = 10.sp, color = Color(pag.fondo.colorTinta).copy(alpha = 0.6f))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PÁG %02d".format(idx + 1), fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 10.sp, color = t.acento)
                        Text(
                            pag.titulo.ifBlank { pag.disposicion.nombre },
                            fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = t.tinta,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("${pag.fotos.size}f · ${pag.decoraciones.size}p", fontFamily = Cuerpo, fontSize = 10.sp, color = t.apagado)
                }
            }
        }
    }

    if (confirmarBorrar) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            containerColor = t.papel,
            title = { Text("¿BORRAR ÁLBUM?", fontFamily = Grotesca, fontWeight = FontWeight.Black, color = t.tinta) },
            text = { Text("Se borrarán sus páginas de tu cuenta de La Familia. Las fotos originales en tu Google Drive no se borran.", fontFamily = Cuerpo, color = t.apagado) },
            confirmButton = {
                TextButton(onClick = {
                    RepositorioAltair.borraAlbum(album.id)
                    confirmarBorrar = false
                    onVolver()
                }) { Text("BORRAR", fontWeight = FontWeight.ExtraBold, color = Color(0xFFB9382C)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar", color = t.apagado) }
            },
        )
    }
}
