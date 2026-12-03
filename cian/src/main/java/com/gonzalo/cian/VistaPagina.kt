package com.gonzalo.cian

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Componentes visuales compartidos de página:
 *  - [MiniaturaPagina]: renderizado fiel a escala reducida (fondo, patrón, marcos, fotos encuadradas, textos y pegatinas)
 *    usado tanto en `PantFicha` como en el gestor de páginas del editor.
 *  - [DiagramaDisposicion]: diagrama vectorial esquemático de cualquiera de las 12 plantillas (`DisposicionPagina`)
 *    para elegir diseño de un vistazo.
 */
@Composable
fun MiniaturaPagina(
    pagina: PaginaAlbum,
    formato: FormatoAlbum,
    tokenDrive: String = "",
    modifier: Modifier = Modifier,
) {
    val bgColor = Color(if (pagina.colorFondoPropio != 0L) pagina.colorFondoPropio else pagina.fondo.colorFondo)
    val inkColor = Color(pagina.fondo.colorTinta)
    val patColor = Color(pagina.fondo.colorPatron)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .aspectRatio(formato.ratio)
            .background(bgColor)
            .border(1.dp, Line)
            .clipToBounds()
    ) {
        val factor = (maxWidth.value / 340f).coerceIn(0.22f, 1.2f)

        Canvas(Modifier.fillMaxSize()) {
            when (pagina.fondo.patron) {
                PatronPapel.CUADRICULA -> {
                    val step = size.width * 0.055f
                    var x = step
                    while (x < size.width) {
                        drawLine(patColor, Offset(x, 0f), Offset(x, size.height), 1f)
                        x += step
                    }
                    var y = step
                    while (y < size.height) {
                        drawLine(patColor, Offset(0f, y), Offset(size.width, y), 1f)
                        y += step
                    }
                }
                PatronPapel.PUNTOS -> {
                    val step = size.width * 0.055f
                    var x = step
                    while (x < size.width) {
                        var y = step
                        while (y < size.height) {
                            drawCircle(patColor, (1.5f * factor).coerceAtLeast(0.8f), Offset(x, y))
                            y += step
                        }
                        x += step
                    }
                }
                PatronPapel.MARCO_EDITORIAL -> {
                    val pad = size.width * 0.035f
                    drawRect(
                        patColor,
                        topLeft = Offset(pad, pad),
                        size = Size(size.width - pad * 2, size.height - pad * 2),
                        style = Stroke(1.5f),
                    )
                }
                else -> Unit
            }
        }

        if (pagina.disposicion.esCarrete35mm) {
            Box(
                Modifier
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight(0.58f)
                    .align(Alignment.Center)
                    .background(Color(0xFF14181A))
            )
        }

        pagina.disposicion.huecos.forEachIndexed { idx, hueco ->
            val foto = pagina.fotos.firstOrNull { it.hueco == idx }
            val marco = if (foto?.marco?.isNotBlank() == true) MarcoFoto.de(foto.marco) else pagina.marcoPorDefecto
            val ox = maxWidth * hueco.x
            val oy = maxHeight * hueco.y
            val sw = maxWidth * hueco.ancho
            val sh = maxHeight * hueco.alto

            val marcoMod = when (marco) {
                MarcoFoto.PASPARTU -> Modifier.fillMaxSize().background(PASPARTU_CREMA).padding((5f * factor).dp)
                MarcoFoto.POLAROID -> Modifier.fillMaxSize().background(Color(0xFFFAF8F2))
                    .border(0.75.dp, Color(0x2216231D))
                    .padding(start = (5f * factor).dp, end = (5f * factor).dp, top = (5f * factor).dp, bottom = (18f * factor).dp)
                MarcoFoto.FILM_35MM -> Modifier.fillMaxSize().background(Color(0xFF14181A))
                    .padding(horizontal = (3f * factor).dp, vertical = (9f * factor).dp)
                MarcoFoto.BORDE_TINTA -> Modifier.fillMaxSize().border((1.5f * factor).coerceAtLeast(0.75f).dp, inkColor)
                MarcoFoto.SIN_MARCO -> Modifier.fillMaxSize()
            }

            Box(
                Modifier
                    .offset(x = ox, y = oy)
                    .size(sw, sh)
                    .graphicsLayer { rotationZ = hueco.rotacion }
            ) {
                Box(marcoMod, contentAlignment = Alignment.Center) {
                    if (foto != null && (foto.driveId.isNotBlank() || foto.rutaLocal.isNotBlank() || foto.miniaturaUrl.isNotBlank())) {
                        ImagenFotoEncuadrada(
                            foto = foto,
                            modifier = Modifier.fillMaxSize(),
                            tokenDrive = tokenDrive,
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(inkColor.copy(alpha = 0.08f))
                                .border(0.75.dp, inkColor.copy(alpha = 0.22f))
                        )
                    }
                }
            }
        }

        if (pagina.titulo.isNotBlank()) {
            val align = when (pagina.disposicion) {
                DisposicionPagina.PORTADA_EDITORIAL -> Alignment.BottomStart
                DisposicionPagina.TITULAR_CITA -> Alignment.CenterStart
                else -> Alignment.TopStart
            }
            val pad = when (pagina.disposicion) {
                DisposicionPagina.PORTADA_EDITORIAL -> PaddingValues(start = (18f * factor).dp, bottom = (36f * factor).dp, end = (18f * factor).dp)
                else -> PaddingValues(start = (18f * factor).dp, top = (12f * factor).dp, end = (18f * factor).dp)
            }
            Text(
                pagina.titulo,
                fontFamily = Grotesca,
                fontWeight = FontWeight.Black,
                fontSize = ((if (pagina.disposicion == DisposicionPagina.TITULAR_CITA) 26f else 18f) * factor).coerceAtLeast(6f).sp,
                lineHeight = ((if (pagina.disposicion == DisposicionPagina.TITULAR_CITA) 28f else 20f) * factor).coerceAtLeast(7f).sp,
                color = inkColor,
                maxLines = 2,
                modifier = Modifier.align(align).padding(pad),
            )
        }

        if (pagina.pie.isNotBlank()) {
            Text(
                pagina.pie,
                fontFamily = EditorialSerif,
                fontStyle = FontStyle.Italic,
                fontSize = (11f * factor).coerceAtLeast(4.5f).sp,
                color = inkColor.copy(alpha = 0.78f),
                maxLines = 1,
                modifier = Modifier.align(Alignment.BottomStart).padding(
                    start = (18f * factor).dp,
                    bottom = (14f * factor).dp,
                    end = (18f * factor).dp,
                ),
            )
        }

        pagina.decoraciones.forEach { deco ->
            val asset = buscaAsset(deco.assetId)
            val wDp = maxWidth * (asset.anchoBase / 400f) * deco.escala * deco.escalaX
            val hDp = maxWidth * (asset.altoBase / 400f) * deco.escala * deco.escalaY
            Box(
                Modifier
                    .offset(x = maxWidth * deco.x - wDp / 2f, y = maxHeight * deco.y - hDp / 2f)
                    .size(wDp, hDp)
                    .graphicsLayer { rotationZ = deco.rotacion }
            ) {
                VistaAssetDecoracion(deco.assetId, Modifier.fillMaxSize(), deco.colorHex, deco.texto)
            }
        }

        pagina.textos.forEach { ct ->
            Box(
                Modifier
                    .offset(x = maxWidth * ct.x - (14f * factor).dp, y = maxHeight * ct.y - (6f * factor).dp)
                    .graphicsLayer { rotationZ = ct.rotacion }
                    .then(if (ct.fondoHex != 0L) Modifier.background(Color(ct.fondoHex)) else Modifier)
                    .padding(horizontal = (3f * factor).dp, vertical = (1.5f * factor).dp)
            ) {
                Text(
                    ct.texto,
                    fontFamily = when (ct.estilo) {
                        EstiloTexto.GROTESCA -> Grotesca
                        EstiloTexto.EDITORIAL, EstiloTexto.CURSIVA -> EditorialSerif
                        EstiloTexto.MONO -> FontFamily.Monospace
                    },
                    fontStyle = if (ct.estilo == EstiloTexto.CURSIVA) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (ct.estilo == EstiloTexto.GROTESCA) FontWeight.Black else FontWeight.Medium,
                    fontSize = (ct.tamanoSp * factor).coerceAtLeast(4.5f).sp,
                    color = if (ct.colorHex != 0L) Color(ct.colorHex) else inkColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Diagrama esquemático de cada disposición de página (12 plantillas) para el selector visual del editor. */
@Composable
fun DiagramaDisposicion(
    disp: DisposicionPagina,
    seleccionado: Boolean,
    modifier: Modifier = Modifier,
) {
    val tinta = if (seleccionado) SobreAcento else Charcoal
    val relleno = if (seleccionado) SobreAcento.copy(alpha = 0.24f) else Charcoal.copy(alpha = 0.12f)
    val borde = if (seleccionado) SobreAcento.copy(alpha = 0.9f) else Charcoal.copy(alpha = 0.55f)
    val acentoVisual = if (seleccionado) SobreAcento else Acento

    Canvas(modifier.aspectRatio(3f / 4f)) {
        val w = size.width
        val h = size.height

        if (disp.esCarrete35mm) {
            val stripTop = h * 0.20f
            val stripH = h * 0.56f
            drawRect(tinta.copy(alpha = 0.85f), Offset(w * 0.03f, stripTop), Size(w * 0.94f, stripH))
            val holeColor = if (seleccionado) Acento else Paper
            for (i in 0..5) {
                val hx = w * (0.08f + i * 0.155f)
                drawRect(holeColor, Offset(hx, stripTop + h * 0.02f), Size(w * 0.07f, h * 0.03f))
                drawRect(holeColor, Offset(hx, stripTop + stripH - h * 0.05f), Size(w * 0.07f, h * 0.03f))
            }
        }

        if (disp.huecos.isEmpty()) {
            // Capítulo / Cita sin fotos
            drawRect(acentoVisual, Offset(w * 0.15f, h * 0.28f), Size(w * 0.18f, h * 0.035f))
            drawRect(tinta, Offset(w * 0.15f, h * 0.38f), Size(w * 0.68f, h * 0.055f))
            drawRect(tinta.copy(alpha = 0.7f), Offset(w * 0.15f, h * 0.47f), Size(w * 0.52f, h * 0.045f))
            drawRect(tinta.copy(alpha = 0.35f), Offset(w * 0.15f, h * 0.60f), Size(w * 0.42f, h * 0.025f))
        } else {
            disp.huecos.forEach { hueco ->
                val left = hueco.x * w
                val top = hueco.y * h
                val sw = hueco.ancho * w
                val sh = hueco.alto * h
                val pivot = Offset(left + sw / 2f, top + sh / 2f)
                rotate(hueco.rotacion, pivot = pivot) {
                    drawRect(relleno, Offset(left, top), Size(sw, sh))
                    drawRect(borde, Offset(left, top), Size(sw, sh), style = Stroke(width = 1.6f))
                }
            }
            if (disp.esPostal) {
                drawRect(acentoVisual.copy(alpha = 0.55f), Offset(w * 0.72f, h * 0.68f), Size(w * 0.18f, h * 0.12f))
                drawLine(borde, Offset(w * 0.50f, h * 0.68f), Offset(w * 0.50f, h * 0.90f), strokeWidth = 1.5f)
                drawLine(borde, Offset(w * 0.56f, h * 0.85f), Offset(w * 0.90f, h * 0.85f), strokeWidth = 1.5f)
                drawLine(borde, Offset(w * 0.56f, h * 0.90f), Offset(w * 0.85f, h * 0.90f), strokeWidth = 1.5f)
            } else if (disp == DisposicionPagina.PORTADA_EDITORIAL) {
                drawRect(tinta.copy(alpha = 0.75f), Offset(w * 0.08f, h * 0.80f), Size(w * 0.64f, h * 0.05f))
                drawRect(tinta.copy(alpha = 0.35f), Offset(w * 0.08f, h * 0.88f), Size(w * 0.40f, h * 0.03f))
            } else {
                drawRect(tinta.copy(alpha = 0.55f), Offset(w * 0.06f, h * 0.06f), Size(w * 0.46f, h * 0.035f))
                drawRect(tinta.copy(alpha = 0.30f), Offset(w * 0.06f, h * 0.90f), Size(w * 0.52f, h * 0.025f))
            }
        }
    }
}
