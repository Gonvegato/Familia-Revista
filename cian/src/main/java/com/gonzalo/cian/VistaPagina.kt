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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Componentes visuales compartidos de página:
 *  - [FondoYEspecialPagina] y [SobrecapaEspecialPagina]: patrones de papel + ornamentos para los 47 diseños.
 *  - [TitularYPiePagina]: posiciona titular y pie según `PosicionTitular` tanto en miniaturas como en el editor.
 *  - [MiniaturaPagina]: renderizado fiel a escala reducida (fondo, marcos, fotos encuadradas, textos y pegatinas).
 *  - [DiagramaDisposicion]: diagrama vectorial esquemático de las 47 plantillas (`DisposicionPagina`).
 */

@Composable
fun FondoYEspecialPagina(
    pagina: PaginaAlbum,
    factor: Float = 1f,
    album: Album? = null,
) {
    val inkColor = Color(pagina.fondo.colorTinta)
    val patColor = Color(pagina.fondo.colorPatron)

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        // 1. Patrón del papel
        when (pagina.fondo.patron) {
            PatronPapel.CUADRICULA -> {
                val step = w * 0.055f
                var x = step
                while (x < w) {
                    drawLine(patColor, Offset(x, 0f), Offset(x, h), 1f)
                    x += step
                }
                var y = step
                while (y < h) {
                    drawLine(patColor, Offset(0f, y), Offset(w, y), 1f)
                    y += step
                }
            }
            PatronPapel.PUNTOS -> {
                val step = w * 0.055f
                var x = step
                while (x < w) {
                    var y = step
                    while (y < h) {
                        drawCircle(patColor, (1.8f * factor).coerceAtLeast(0.8f), Offset(x, y))
                        y += step
                    }
                    x += step
                }
            }
            PatronPapel.MARCO_EDITORIAL -> {
                val pad = w * 0.035f
                drawRect(
                    patColor,
                    topLeft = Offset(pad, pad),
                    size = Size(w - pad * 2, h - pad * 2),
                    style = Stroke(1.8f * factor.coerceAtLeast(0.5f)),
                )
            }
            else -> Unit
        }

        // 2. Elementos de fondo propios del diseño especial
        when (pagina.disposicion.especial) {
            EspecialPagina.CARRETE_35MM -> {
                val filmTop = h * 0.19f
                val filmBottom = h * 0.77f
                val filmH = filmBottom - filmTop
                drawRect(Color(0xFF14181A), Offset(w * 0.04f, filmTop), Size(w * 0.92f, filmH))
                var x = w * 0.06f
                val holeW = w * 0.025f
                val holeH = h * 0.022f
                while (x < w * 0.92f) {
                    drawRect(Color(0xFFF3F5F2), Offset(x, filmTop + h * 0.015f), Size(holeW, holeH))
                    drawRect(Color(0xFFF3F5F2), Offset(x, filmBottom - h * 0.015f - holeH), Size(holeW, holeH))
                    x += w * 0.05f
                }
            }
            EspecialPagina.CARRETE_DOBLE -> {
                val bandas = listOf(0.15f to 0.47f, 0.51f to 0.83f)
                val holeW = w * 0.024f
                val holeH = h * 0.017f
                bandas.forEach { (topF, botF) ->
                    val topY = h * topF
                    val botY = h * botF
                    drawRect(Color(0xFF14181A), Offset(w * 0.04f, topY), Size(w * 0.92f, botY - topY))
                    var x = w * 0.06f
                    while (x < w * 0.92f) {
                        drawRect(Color(0xFFF3F5F2), Offset(x, topY + h * 0.010f), Size(holeW, holeH))
                        drawRect(Color(0xFFF3F5F2), Offset(x, botY - h * 0.010f - holeH), Size(holeW, holeH))
                        x += w * 0.05f
                    }
                }
            }
            EspecialPagina.POSTAL -> {
                val lp = inkColor.copy(alpha = 0.35f)
                val sw = (1.5f * factor).coerceAtLeast(0.8f)
                drawLine(lp, Offset(w * 0.07f, h * 0.64f), Offset(w * 0.93f, h * 0.64f), strokeWidth = sw)
                drawLine(lp, Offset(w * 0.56f, h * 0.67f), Offset(w * 0.56f, h * 0.92f), strokeWidth = sw)
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f * factor, 4f * factor), 0f)
                drawRect(
                    lp,
                    topLeft = Offset(w * 0.78f, h * 0.67f),
                    size = Size(w * 0.14f, h * 0.12f),
                    style = Stroke(width = sw, pathEffect = dash),
                )
                drawLine(lp, Offset(w * 0.60f, h * 0.84f), Offset(w * 0.92f, h * 0.84f), strokeWidth = sw * 0.8f)
                drawLine(lp, Offset(w * 0.60f, h * 0.89f), Offset(w * 0.92f, h * 0.89f), strokeWidth = sw * 0.8f)
            }
            EspecialPagina.PORTADA_REVISTA -> {
                val sw = (2.2f * factor).coerceAtLeast(1f)
                drawLine(inkColor, Offset(w * 0.06f, h * 0.055f), Offset(w * 0.94f, h * 0.055f), strokeWidth = sw)
                drawLine(inkColor, Offset(w * 0.06f, h * 0.205f), Offset(w * 0.94f, h * 0.205f), strokeWidth = sw * 0.65f)
            }
            EspecialPagina.PASAPORTE -> {
                val lp = inkColor.copy(alpha = 0.34f)
                val sw = (1.4f * factor).coerceAtLeast(0.8f)
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f * factor, 4f * factor), 0f)
                drawLine(lp, Offset(w * 0.08f, h * 0.12f), Offset(w * 0.92f, h * 0.12f), strokeWidth = sw)
                for (i in 0..2) {
                    val sx = w * (0.08f + i * 0.30f)
                    drawRect(
                        lp,
                        topLeft = Offset(sx, h * 0.63f),
                        size = Size(w * 0.24f, h * 0.23f),
                        style = Stroke(width = sw, pathEffect = dash),
                    )
                }
            }
            EspecialPagina.CUADERNO_CAMPO -> {
                val lp = inkColor.copy(alpha = 0.26f)
                val sw = (1.1f * factor).coerceAtLeast(0.7f)
                var y = h * 0.55f
                while (y <= h * 0.89f) {
                    drawLine(lp, Offset(w * 0.07f, y), Offset(w * 0.93f, y), strokeWidth = sw)
                    y += h * 0.055f
                }
            }
            EspecialPagina.TENDEDERO -> {
                val cord = inkColor.copy(alpha = 0.55f)
                drawLine(cord, Offset(0f, h * 0.21f), Offset(w, h * 0.21f), strokeWidth = (2.0f * factor).coerceAtLeast(0.9f))
            }
            EspecialPagina.MAPA_RUTA, EspecialPagina.NINGUNO -> Unit
        }
        }
        if (pagina.disposicion.especial == EspecialPagina.MAPA_RUTA) {
            val esDoble = pagina.disposicion == DisposicionPagina.MAPA_Y_DOS_FOTOS
            val topFrac = 0.13f
            val botFrac = if (esDoble) 0.52f else 0.86f
            BoxWithConstraints(Modifier.fillMaxSize()) {
                MapaRutaCompose(
                    pagina = pagina,
                    album = album,
                    factor = factor,
                    modifier = Modifier
                        .offset(x = maxWidth * 0.06f, y = maxHeight * topFrac)
                        .size(maxWidth * 0.88f, maxHeight * (botFrac - topFrac)),
                )
            }
        }
    }
}

@Composable
fun SobrecapaEspecialPagina(pagina: PaginaAlbum) {
    if (pagina.disposicion.posTitular == PosicionTitular.ABAJO_SOBRE_FOTO &&
        (pagina.titulo.isNotBlank() || pagina.pie.isNotBlank())
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.32f)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC0D1512))))
            )
        }
    }

    if (pagina.disposicion.especial == EspecialPagina.TENDEDERO) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pinW = w * 0.026f
            val pinH = h * 0.065f
            listOf(0.19f, 0.50f, 0.81f).forEach { cx ->
                drawRect(Color(0xFFC59B6D), Offset(cx * w - pinW / 2f, h * 0.19f), Size(pinW, pinH))
                drawRect(Color(0xFF8C6239), Offset(cx * w - pinW / 2f, h * 0.215f), Size(pinW, pinH * 0.25f))
            }
        }
    }
}

@Composable
fun BoxScope.TitularYPiePagina(
    pagina: PaginaAlbum,
    factor: Float = 1f,
) {
    val sobreFoto = pagina.disposicion.posTitular == PosicionTitular.ABAJO_SOBRE_FOTO
    val inkColor = if (sobreFoto) Color(0xFFF6F4EE) else Color(pagina.fondo.colorTinta)
    val pieColor = if (sobreFoto) Color(0xE8F6F4EE) else inkColor.copy(alpha = 0.78f)

    val padX = (18f * factor).dp
    val padTop = (12f * factor).dp
    val padBot = (14f * factor).dp
    val titleSize = ((if (pagina.disposicion == DisposicionPagina.TITULAR_CITA) 26f else 18f) * factor).coerceAtLeast(6f).sp
    val titleLineH = ((if (pagina.disposicion == DisposicionPagina.TITULAR_CITA) 28f else 20f) * factor).coerceAtLeast(7f).sp
    val pieSize = (11f * factor).coerceAtLeast(4.5f).sp

    when (pagina.disposicion.posTitular) {
        PosicionTitular.CENTRO -> {
            Column(
                Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = padX * 1.2f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((6f * factor).dp),
            ) {
                if (pagina.titulo.isNotBlank()) {
                    Text(
                        pagina.titulo,
                        fontFamily = Grotesca, fontWeight = FontWeight.Black,
                        fontSize = titleSize, lineHeight = titleLineH, color = inkColor,
                        textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (pagina.pie.isNotBlank()) {
                    Text(
                        pagina.pie,
                        fontFamily = EditorialSerif, fontStyle = FontStyle.Italic,
                        fontSize = pieSize, color = pieColor,
                        textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        PosicionTitular.COLUMNA_DER -> {
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth(0.38f)
                    .padding(top = (28f * factor).dp, end = padX, start = (6f * factor).dp),
                verticalArrangement = Arrangement.spacedBy((8f * factor).dp),
            ) {
                if (pagina.titulo.isNotBlank()) {
                    Text(
                        pagina.titulo,
                        fontFamily = Grotesca, fontWeight = FontWeight.Black,
                        fontSize = (16f * factor).coerceAtLeast(5.5f).sp,
                        lineHeight = (18f * factor).coerceAtLeast(6.5f).sp,
                        color = inkColor, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (pagina.pie.isNotBlank()) {
                    Text(
                        pagina.pie,
                        fontFamily = EditorialSerif, fontStyle = FontStyle.Italic,
                        fontSize = pieSize, color = pieColor,
                        maxLines = 5, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        PosicionTitular.POSTAL_DER -> {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(0.54f)
                    .padding(start = padX, bottom = (20f * factor).dp, end = (8f * factor).dp),
                verticalArrangement = Arrangement.spacedBy((4f * factor).dp),
            ) {
                if (pagina.titulo.isNotBlank()) {
                    Text(
                        pagina.titulo,
                        fontFamily = Grotesca, fontWeight = FontWeight.Black,
                        fontSize = (15f * factor).coerceAtLeast(5.5f).sp,
                        lineHeight = (17f * factor).coerceAtLeast(6.5f).sp,
                        color = inkColor, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (pagina.pie.isNotBlank()) {
                    Text(
                        pagina.pie,
                        fontFamily = EditorialSerif, fontStyle = FontStyle.Italic,
                        fontSize = pieSize, color = pieColor,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        PosicionTitular.ABAJO_IZQ, PosicionTitular.ABAJO_CENTRO, PosicionTitular.ABAJO_SOBRE_FOTO -> {
            val align = if (pagina.disposicion.posTitular == PosicionTitular.ABAJO_CENTRO) Alignment.BottomCenter else Alignment.BottomStart
            val textAlign = if (pagina.disposicion.posTitular == PosicionTitular.ABAJO_CENTRO) TextAlign.Center else TextAlign.Start
            Column(
                Modifier.align(align).fillMaxWidth().padding(horizontal = padX, vertical = padBot),
                horizontalAlignment = if (textAlign == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy((3f * factor).dp),
            ) {
                if (pagina.titulo.isNotBlank()) {
                    Text(
                        pagina.titulo,
                        fontFamily = Grotesca, fontWeight = FontWeight.Black,
                        fontSize = titleSize, lineHeight = titleLineH, color = inkColor,
                        textAlign = textAlign, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (pagina.pie.isNotBlank()) {
                    Text(
                        pagina.pie,
                        fontFamily = EditorialSerif, fontStyle = FontStyle.Italic,
                        fontSize = pieSize, color = pieColor,
                        textAlign = textAlign, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        PosicionTitular.ARRIBA_CENTRO -> {
            if (pagina.titulo.isNotBlank()) {
                Text(
                    pagina.titulo,
                    fontFamily = Grotesca, fontWeight = FontWeight.Black,
                    fontSize = titleSize, lineHeight = titleLineH, color = inkColor,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = padX, vertical = padTop + (8f * factor).dp),
                )
            }
            if (pagina.pie.isNotBlank()) {
                Text(
                    pagina.pie,
                    fontFamily = EditorialSerif, fontStyle = FontStyle.Italic,
                    fontSize = pieSize, color = pieColor,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = padX, vertical = padBot),
                )
            }
        }
        PosicionTitular.ARRIBA_IZQ -> {
            if (pagina.titulo.isNotBlank()) {
                Text(
                    pagina.titulo,
                    fontFamily = Grotesca, fontWeight = FontWeight.Black,
                    fontSize = titleSize, lineHeight = titleLineH, color = inkColor,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopStart).padding(start = padX, top = padTop, end = padX),
                )
            }
            if (pagina.pie.isNotBlank()) {
                Text(
                    pagina.pie,
                    fontFamily = EditorialSerif, fontStyle = FontStyle.Italic,
                    fontSize = pieSize, color = pieColor,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = padX, bottom = padBot, end = padX),
                )
            }
        }
    }
}

@Composable
fun MiniaturaPagina(
    pagina: PaginaAlbum,
    formato: FormatoAlbum,
    tokenDrive: String = "",
    filtroAlbum: FiltroFoto = FiltroFoto.ORIGINAL,
    album: Album? = null,
    modifier: Modifier = Modifier,
) {
    val bgColor = Color(if (pagina.colorFondoPropio != 0L) pagina.colorFondoPropio else pagina.fondo.colorFondo)
    val inkColor = Color(pagina.fondo.colorTinta)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .aspectRatio(formato.ratio)
            .background(bgColor)
            .border(1.dp, Line)
            .clipToBounds()
    ) {
        val factor = (maxWidth.value / 340f).coerceIn(0.22f, 1.2f)

        FondoYEspecialPagina(pagina = pagina, factor = factor, album = album)

        pagina.disposicion.huecos.forEachIndexed { idx, hueco ->
            val foto = pagina.fotos.firstOrNull { it.hueco == idx }
            val ox = maxWidth * hueco.x
            val oy = maxHeight * hueco.y
            val sw = maxWidth * hueco.ancho
            val sh = maxHeight * hueco.alto

            Box(
                Modifier
                    .offset(x = ox, y = oy)
                    .size(sw, sh)
                    .graphicsLayer { rotationZ = hueco.rotacion }
            ) {
                CuadroFotoEstilizado(
                    foto = foto,
                    marcoDefecto = pagina.marcoPorDefecto,
                    filtroAlbum = filtroAlbum,
                    inkColor = inkColor,
                    tokenDrive = tokenDrive,
                    factor = factor,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(inkColor.copy(alpha = 0.08f))
                            .border(0.75.dp, inkColor.copy(alpha = 0.22f))
                    )
                }
            }
        }

        SobrecapaEspecialPagina(pagina = pagina)
        TitularYPiePagina(pagina = pagina, factor = factor)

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

/** Diagrama esquemático de cualquiera de las 47 disposiciones de página para el selector del editor. */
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
    val fondoHueco = if (seleccionado) Acento else Paper

    Canvas(modifier.aspectRatio(3f / 4f)) {
        val w = size.width
        val h = size.height

        when (disp.especial) {
            EspecialPagina.CARRETE_35MM -> {
                val stripTop = h * 0.20f
                val stripH = h * 0.56f
                drawRect(tinta.copy(alpha = 0.85f), Offset(w * 0.03f, stripTop), Size(w * 0.94f, stripH))
                for (i in 0..5) {
                    val hx = w * (0.08f + i * 0.155f)
                    drawRect(fondoHueco, Offset(hx, stripTop + h * 0.02f), Size(w * 0.07f, h * 0.03f))
                    drawRect(fondoHueco, Offset(hx, stripTop + stripH - h * 0.05f), Size(w * 0.07f, h * 0.03f))
                }
            }
            EspecialPagina.CARRETE_DOBLE -> {
                listOf(0.15f to 0.32f, 0.51f to 0.32f).forEach { (topF, hF) ->
                    val topY = h * topF
                    val bandH = h * hF
                    drawRect(tinta.copy(alpha = 0.85f), Offset(w * 0.03f, topY), Size(w * 0.94f, bandH))
                    for (i in 0..5) {
                        val hx = w * (0.08f + i * 0.155f)
                        drawRect(fondoHueco, Offset(hx, topY + h * 0.012f), Size(w * 0.07f, h * 0.022f))
                        drawRect(fondoHueco, Offset(hx, topY + bandH - h * 0.034f), Size(w * 0.07f, h * 0.022f))
                    }
                }
            }
            EspecialPagina.PORTADA_REVISTA -> {
                drawLine(tinta, Offset(w * 0.06f, h * 0.06f), Offset(w * 0.94f, h * 0.06f), strokeWidth = 2f)
                drawLine(tinta.copy(alpha = 0.7f), Offset(w * 0.06f, h * 0.20f), Offset(w * 0.94f, h * 0.20f), strokeWidth = 1.4f)
            }
            EspecialPagina.PASAPORTE -> {
                for (i in 0..2) {
                    drawRect(borde, Offset(w * (0.08f + i * 0.30f), h * 0.63f), Size(w * 0.24f, h * 0.22f), style = Stroke(1.3f))
                }
            }
            EspecialPagina.CUADERNO_CAMPO -> {
                for (i in 0..4) {
                    val y = h * (0.56f + i * 0.07f)
                    drawLine(borde.copy(alpha = 0.55f), Offset(w * 0.08f, y), Offset(w * 0.92f, y), strokeWidth = 1f)
                }
            }
            EspecialPagina.TENDEDERO -> {
                drawLine(tinta.copy(alpha = 0.7f), Offset(0f, h * 0.21f), Offset(w, h * 0.21f), strokeWidth = 1.6f)
            }
            EspecialPagina.MAPA_RUTA -> {
                val mapTop = h * 0.14f
                val mapH = h * 0.40f
                val mapLeft = w * 0.08f
                val mapW = w * 0.84f
                drawRect(
                    color = tinta.copy(alpha = 0.38f),
                    topLeft = Offset(mapLeft, mapTop),
                    size = Size(mapW, mapH),
                    style = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)),
                )
                val p1 = Offset(mapLeft + mapW * 0.18f, mapTop + mapH * 0.68f)
                val p2 = Offset(mapLeft + mapW * 0.52f, mapTop + mapH * 0.30f)
                val p3 = Offset(mapLeft + mapW * 0.82f, mapTop + mapH * 0.56f)
                drawLine(tinta.copy(alpha = 0.75f), p1, p2, strokeWidth = 1.5f)
                drawLine(tinta.copy(alpha = 0.75f), p2, p3, strokeWidth = 1.5f)
                drawCircle(tinta, radius = 2.6f, center = p1)
                drawCircle(tinta, radius = 2.6f, center = p2)
                drawCircle(tinta, radius = 2.6f, center = p3)
            }
            else -> Unit
        }

        if (disp.huecos.isEmpty()) {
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
                    drawRect(borde, Offset(left, top), Size(sw, sh), style = Stroke(width = 1.5f))
                }
            }
            when {
                disp.especial == EspecialPagina.POSTAL -> {
                    drawRect(acentoVisual.copy(alpha = 0.55f), Offset(w * 0.72f, h * 0.68f), Size(w * 0.18f, h * 0.12f))
                    drawLine(borde, Offset(w * 0.50f, h * 0.68f), Offset(w * 0.50f, h * 0.90f), strokeWidth = 1.4f)
                    drawLine(borde, Offset(w * 0.56f, h * 0.85f), Offset(w * 0.90f, h * 0.85f), strokeWidth = 1.4f)
                    drawLine(borde, Offset(w * 0.56f, h * 0.90f), Offset(w * 0.85f, h * 0.90f), strokeWidth = 1.4f)
                }
                disp.posTitular == PosicionTitular.COLUMNA_DER -> {
                    drawRect(tinta.copy(alpha = 0.75f), Offset(w * 0.63f, h * 0.14f), Size(w * 0.28f, h * 0.045f))
                    drawRect(tinta.copy(alpha = 0.35f), Offset(w * 0.63f, h * 0.22f), Size(w * 0.24f, h * 0.025f))
                    drawRect(tinta.copy(alpha = 0.35f), Offset(w * 0.63f, h * 0.27f), Size(w * 0.20f, h * 0.025f))
                }
                disp.posTitular == PosicionTitular.ABAJO_IZQ || disp.posTitular == PosicionTitular.ABAJO_CENTRO -> {
                    val tx = if (disp.posTitular == PosicionTitular.ABAJO_CENTRO) w * 0.22f else w * 0.08f
                    val tw = if (disp.posTitular == PosicionTitular.ABAJO_CENTRO) w * 0.56f else w * 0.62f
                    drawRect(tinta.copy(alpha = 0.75f), Offset(tx, h * 0.82f), Size(tw, h * 0.045f))
                    drawRect(tinta.copy(alpha = 0.35f), Offset(tx, h * 0.89f), Size(tw * 0.65f, h * 0.025f))
                }
                disp.posTitular == PosicionTitular.ARRIBA_CENTRO -> {
                    drawRect(tinta.copy(alpha = 0.70f), Offset(w * 0.22f, h * 0.10f), Size(w * 0.56f, h * 0.04f))
                    drawRect(tinta.copy(alpha = 0.32f), Offset(w * 0.28f, h * 0.90f), Size(w * 0.44f, h * 0.025f))
                }
                disp.posTitular == PosicionTitular.ABAJO_SOBRE_FOTO -> {
                    drawRect(acentoVisual.copy(alpha = 0.75f), Offset(w * 0.07f, h * 0.87f), Size(w * 0.54f, h * 0.04f))
                }
                else -> {
                    drawRect(tinta.copy(alpha = 0.55f), Offset(w * 0.06f, h * 0.06f), Size(w * 0.46f, h * 0.035f))
                    drawRect(tinta.copy(alpha = 0.30f), Offset(w * 0.06f, h * 0.90f), Size(w * 0.52f, h * 0.025f))
                }
            }
        }
    }
}
