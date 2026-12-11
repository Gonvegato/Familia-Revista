package com.gonzalo.cian

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
 * Pantalla editorial de exportación a PDF de un álbum de Altair.
 * Respeta el formato y el encuadre exacto de cada foto (Vertical 3:4, Horizontal 4:3 o Cuadrado 1:1),
 * usa los valores por defecto de Ajustes y permite guardar una copia en Google Drive.
 */
@Composable
fun PantExportarPdf(
    albumId: String,
    onVolver: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios

    val album = remember(albumId, cambios) { RepositorioAltair.album(albumId) }
    val paginas = remember(albumId, cambios) { RepositorioAltair.paginasDe(albumId) }
    val driveDisponible = DriveAltair.disponible(ctx)

    var altaCalidad by remember { mutableStateOf(RepositorioAltair.pdfAltaCalidadDefecto()) }
    var mostrarNumeros by remember { mutableStateOf(true) }
    var guardarEnDrive by remember { mutableStateOf(driveDisponible && RepositorioAltair.pdfGuardarDriveDefecto()) }
    var exportando by remember { mutableStateOf(false) }
    var progreso by remember { mutableStateOf("") }
    var resultado by remember { mutableStateOf<ExportadorPdf.ResultadoPdf?>(null) }
    var error by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(Paper)) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(BarraOscuraFondo)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EnlaceRevista("← Volver", color = BarraOscuraTinta.copy(alpha = 0.85f), onClick = onVolver)
            NombreConPunto("Exportar PDF", 22.sp, BarraOscuraTinta)
            Etiqueta("${paginas.size} PÁGS", color = BarraOscuraAcento)
        }

        if (album == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Álbum no encontrado", fontFamily = Body, color = Charcoal)
            }
            return
        }

        Column(Modifier.fillMaxSize().padding(20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Etiqueta("ÁLBUM LISTO PARA IMPRENTA", color = Acento)
                Text(album.titulo, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Charcoal)
                Text(
                    "${paginas.size} páginas · ${album.formato.nombre} (${album.formato.pdfAnchoPt}×${album.formato.pdfAltoPt} pt)",
                    fontFamily = Body, fontSize = 13.sp, color = Muted,
                )
            }

            Column(Modifier.fillMaxWidth()) {
                Fila(
                    titulo = "Alta calidad (300 ppp)",
                    descripcion = if (altaCalidad) "Resolución completa de impresión (2×)." else "PDF más ligero (1×) para enviar rápido.",
                ) {
                    Interruptor(altaCalidad) { altaCalidad = it }
                }
                Filete(0.75.dp, Line)
                Fila(
                    titulo = "Numerar páginas",
                    descripcion = "Incluye el pie «ALTAIR · 01/${paginas.size}» en cada hoja.",
                ) {
                    Interruptor(mostrarNumeros) { mostrarNumeros = it }
                }
                Filete(0.75.dp, Line)
                Fila(
                    titulo = "Subir copia a Google Drive",
                    descripcion = if (driveDisponible) "Se guardará en /PDFs dentro de la carpeta del álbum." else "Conecta Drive en Polaris → Ajustes para activar.",
                ) {
                    Interruptor(guardarEnDrive && driveDisponible) {
                        if (driveDisponible) guardarEnDrive = it
                    }
                }
            }

            BotonC(
                texto = if (exportando) progreso.ifBlank { "Generando PDF…" } else "Generar PDF ahora",
                flecha = if (exportando) "…" else "↓",
                fondo = AcentoBloque,
                letra = SobreBloque,
                enabled = !exportando && paginas.isNotEmpty(),
                onClick = {
                    scope.launch {
                        exportando = true; error = ""; resultado = null
                        runCatching {
                            ExportadorPdf.exportar(
                                ctx = ctx,
                                album = album,
                                paginas = paginas,
                                opciones = ExportadorPdf.OpcionesPdf(altaCalidad, mostrarNumeros, guardarEnDrive && driveDisponible),
                                onProgreso = { progreso = it },
                            )
                        }.onSuccess {
                            resultado = it
                            MauAltair.pdfListo(album.titulo)
                        }.onFailure {
                            error = it.message ?: "Error al generar el PDF"
                        }
                        exportando = false
                    }
                },
            )

            if (error.isNotBlank()) {
                Text(error, fontFamily = Body, fontSize = 12.sp, color = Peligro)
            }

            resultado?.let { res ->
                Column(
                    Modifier.fillMaxWidth().background(Crudo).border(1.5.dp, Charcoal).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Etiqueta("PDF GENERADO CON ÉXITO", color = Acento)
                    Text(
                        "${res.archivo.name} (${res.paginas} págs · ${res.archivo.length() / 1024} KB)" +
                            if (res.subidoADrive) "\n✓ Copia subida a tu carpeta de Google Drive." else "",
                        fontFamily = Body, fontSize = 13.sp, color = Charcoal,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            BotonC("Abrir", flecha = "↗", fondo = Charcoal, letra = Paper) {
                                ExportadorPdf.abrirPdf(ctx, res.archivo)
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            BotonC("Compartir", flecha = "→", fondo = AcentoBloque, letra = SobreBloque) {
                                ExportadorPdf.compartirPdf(ctx, res.archivo, album.titulo)
                            }
                        }
                    }
                }
            }
        }
    }
}
