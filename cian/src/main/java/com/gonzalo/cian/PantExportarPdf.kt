package com.gonzalo.cian

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.LaFamilia
import kotlinx.coroutines.launch

/**
 * Pantalla de exportación a PDF de un álbum de Altair.
 * Respeta el formato del álbum (Vertical 3:4, Horizontal 4:3 o Cuadrado 1:1), permite elegir
 * calidad de impresión (300 DPI) o web, números de página y copia automática en Google Drive.
 */
@Composable
fun PantExportarPdf(
    albumId: String,
    onVolver: () -> Unit,
) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios

    val album = remember(albumId, cambios) { RepositorioAltair.album(albumId) }
    val paginas = remember(albumId, cambios) { RepositorioAltair.paginasDe(albumId) }

    var altaCalidad by remember { mutableStateOf(true) }
    var mostrarNumeros by remember { mutableStateOf(true) }
    var guardarEnDrive by remember { mutableStateOf(DriveAltair.disponible(ctx)) }
    var exportando by remember { mutableStateOf(false) }
    var progreso by remember { mutableStateOf("") }
    var resultado by remember { mutableStateOf<ExportadorPdf.ResultadoPdf?>(null) }
    var error by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(t.papel)) {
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
                Text("EXPORTAR PDF", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 18.sp, color = t.cabeceraTinta)
                Text(".", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 18.sp, color = t.acentoBrillante)
            }
            Text("${paginas.size} PÁGS", fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = t.acentoBrillante)
        }

        if (album == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Álbum no encontrado", color = t.tinta)
            }
            return
        }

        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Resumen del álbum a exportar
            Column(
                Modifier.fillMaxWidth().background(t.crudo).border(1.5.dp, t.tinta).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("ÁLBUM LISTO PARA IMPRENTA", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = t.acento, letterSpacing = 1.sp)
                Text(album.titulo.uppercase(), fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 24.sp, color = t.tinta)
                Text(
                    "${paginas.size} páginas · Formato ${album.formato.nombre} (${album.formato.pdfAnchoPt}×${album.formato.pdfAltoPt} pt)",
                    fontFamily = Cuerpo, fontSize = 12.sp, color = t.apagado,
                )
            }

            // Opciones editoriales
            Column(Modifier.fillMaxWidth().background(t.crudo).border(1.dp, t.tinta)) {
                FilaOpcionPdf("Calidad de exportación", if (altaCalidad) "IMPRESIÓN (2x)" else "LIGERO (1x)") {
                    altaCalidad = !altaCalidad
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(t.linea))
                FilaOpcionPdf("Numerar páginas (ALTAIR · 01/N)", if (mostrarNumeros) "SÍ" else "NO") {
                    mostrarNumeros = !mostrarNumeros
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(t.linea))
                FilaOpcionPdf(
                    "Guardar copia en Drive (/PDFs)",
                    if (!DriveAltair.disponible(ctx)) "DRIVE OFF" else if (guardarEnDrive) "SÍ" else "NO",
                ) {
                    if (DriveAltair.disponible(ctx)) guardarEnDrive = !guardarEnDrive
                }
            }

            BotonEditorial(
                texto = if (exportando) progreso.ifBlank { "Generando PDF…" } else "Generar PDF ahora",
                flecha = if (exportando) "…" else "↓",
                primario = true,
                habilitado = !exportando && paginas.isNotEmpty(),
                onClick = {
                    scope.launch {
                        exportando = true; error = ""; resultado = null
                        runCatching {
                            ExportadorPdf.exportar(
                                ctx = ctx,
                                album = album,
                                paginas = paginas,
                                opciones = ExportadorPdf.OpcionesPdf(altaCalidad, mostrarNumeros, guardarEnDrive),
                                onProgreso = { progreso = it },
                            )
                        }.onSuccess {
                            resultado = it
                        }.onFailure {
                            error = it.message ?: "Error al generar el PDF"
                        }
                        exportando = false
                    }
                },
            )

            if (error.isNotBlank()) {
                Text(error, fontFamily = Cuerpo, fontSize = 12.sp, color = Color(0xFFB9382C))
            }

            resultado?.let { res ->
                Column(
                    Modifier.fillMaxWidth().background(t.arena).border(1.5.dp, t.tinta).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("PDF GENERADO CON ÉXITO", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = t.acento)
                    Text(
                        "${res.archivo.name} (${res.paginas} págs · ${res.archivo.length() / 1024} KB)" +
                            if (res.subidoADrive) "\n✓ Copia subida a tu carpeta de Google Drive." else "",
                        fontFamily = Cuerpo, fontSize = 13.sp, color = t.tinta,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            BotonEditorial("Abrir", flecha = "↗", primario = false) {
                                ExportadorPdf.abrirPdf(ctx, res.archivo)
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            BotonEditorial("Compartir", flecha = "→", primario = true) {
                                ExportadorPdf.compartirPdf(ctx, res.archivo, album.titulo)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilaOpcionPdf(titulo: String, valor: String, onClick: () -> Unit) {
    val t = LocalTonos.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titulo, fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = t.tinta)
        Box(Modifier.background(t.arena).border(1.dp, t.tinta).padding(horizontal = 8.dp, vertical = 4.dp)) {
            Text(valor, fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = t.acento)
        }
    }
}
