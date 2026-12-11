package com.gonzalo.cian

import android.content.Context
import android.graphics.Canvas as AndroidCanvas
import android.graphics.DashPathEffect as AndroidDash
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mapa de Ruta estilo atlas editorial (inspirado en Polarsteps / Journi):
 *  - Extrae paradas GPS de las fotos EXIF o permite editar etapas a mano.
 *  - Dibuja exactamente igual en Compose (`MapaRutaCompose`, escalable a miniaturas) y en PDF/PNG (`dibujaMapaRutaAndroid`).
 */

fun distanciaKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
    return r * c
}

fun distanciaTotalKm(paradas: List<ParadaRuta>): Int {
    val conGps = paradas.filter { it.tieneCoords }
    if (conGps.size < 2) return 0
    var total = 0.0
    for (i in 0 until conGps.lastIndex) {
        total += distanciaKm(
            conGps[i].lat.toDouble(), conGps[i].lon.toDouble(),
            conGps[i + 1].lat.toDouble(), conGps[i + 1].lon.toDouble(),
        )
    }
    return total.roundToInt()
}

fun agruparParadasGps(fotos: List<CapaFoto>): List<ParadaRuta> {
    val conGps = fotos.filter { it.tieneGps && it.lat.isFinite() && it.lon.isFinite() }
        .sortedBy { if (it.fechaExifMs > 0L) it.fechaExifMs else Long.MAX_VALUE }
    if (conGps.isEmpty()) return emptyList()

    val out = ArrayList<ParadaRuta>()
    for (foto in conGps) {
        val prev = out.lastOrNull()
        val lejos = prev == null || distanciaKm(
            prev.lat.toDouble(), prev.lon.toDouble(),
            foto.lat.toDouble(), foto.lon.toDouble(),
        ) >= 2.0
        if (lejos) {
            out += ParadaRuta(
                nombre = "Etapa ${out.size + 1}",
                lat = foto.lat,
                lon = foto.lon,
                tieneCoords = true,
                fecha = formatearFechaLegible(foto.fechaExifMs),
            )
        }
    }
    return out
}

fun extraerParadasDeAlbum(ctx: Context, paginas: List<PaginaAlbum>): List<ParadaRuta> {
    val enriquecidas = paginas.flatMap { it.fotos }.map { foto ->
        if (foto.tieneGps && foto.fechaExifMs > 0L) {
            foto
        } else {
            val local = DriveAltair.archivoLocalSiExiste(ctx, foto)
            val meta = local?.let { leerMetadatosExif(it) }
            if (meta != null) {
                foto.copy(
                    fechaExifMs = if (foto.fechaExifMs > 0L) foto.fechaExifMs else meta.fechaMs,
                    tieneGps = foto.tieneGps || meta.tieneGps,
                    lat = if (foto.tieneGps) foto.lat else meta.lat,
                    lon = if (foto.tieneGps) foto.lon else meta.lon,
                )
            } else {
                foto
            }
        }
    }
    return agruparParadasGps(enriquecidas)
}

fun proyectarParadas(paradas: List<ParadaRuta>): List<Pair<Float, Float>> {
    if (paradas.isEmpty()) return emptyList()
    if (paradas.size == 1) return listOf(0.50f to 0.50f)

    val gpsIdx = paradas.indices.filter { paradas[it].tieneCoords }
    if (gpsIdx.size >= 2) {
        val meanLat = gpsIdx.map { paradas[it].lat.toDouble() }.average()
        val cosLat = cos(Math.toRadians(meanLat)).coerceAtLeast(0.2)
        val rawPts = gpsIdx.map { idx ->
            val p = paradas[idx]
            (p.lon * cosLat).toFloat() to (-p.lat)
        }
        val minX = rawPts.minOf { it.first }
        val maxX = rawPts.maxOf { it.first }
        val minY = rawPts.minOf { it.second }
        val maxY = rawPts.maxOf { it.second }
        val dx = (maxX - minX).coerceAtLeast(0.0005f)
        val dy = (maxY - minY).coerceAtLeast(0.0005f)
        val span = max(dx, dy)
        val offX = (1f - dx / span) * 0.5f
        val offY = (1f - dy / span) * 0.5f

        val gpsMap = HashMap<Int, Pair<Float, Float>>()
        gpsIdx.forEachIndexed { k, origIdx ->
            val (rx, ry) = rawPts[k]
            val nx = 0.16f + (offX + (rx - minX) / span) * 0.68f
            val ny = 0.22f + (offY + (ry - minY) / span) * 0.54f
            gpsMap[origIdx] = nx.coerceIn(0.12f, 0.88f) to ny.coerceIn(0.18f, 0.80f)
        }
        return paradas.indices.map { i ->
            gpsMap[i] ?: run {
                val t = i.toFloat() / paradas.lastIndex.coerceAtLeast(1)
                (0.18f + t * 0.64f) to (0.50f + 0.18f * sin(t * Math.PI.toFloat() * 1.4f))
            }
        }
    }

    // Curva panorámica en S cuando no hay coordenadas GPS
    return paradas.indices.map { i ->
        val t = i.toFloat() / paradas.lastIndex.coerceAtLeast(1)
        val x = 0.16f + t * 0.68f
        val y = 0.52f - 0.19f * sin(t * Math.PI.toFloat() * 1.35f)
        x to y
    }
}

private fun paradasVisibles(pagina: PaginaAlbum, album: Album?): List<ParadaRuta> {
    if (pagina.paradasRuta.isNotEmpty()) return pagina.paradasRuta
    val lugar = album?.lugar?.trim().orEmpty()
    if (lugar.isNotBlank()) {
        val partes = lugar.split(",", "·", "→", "-").map { it.trim() }.filter { it.isNotBlank() }
        if (partes.size >= 2) {
            return partes.take(6).map { ParadaRuta(nombre = it, fecha = album?.fechaTexto.orEmpty()) }
        }
        return listOf(
            ParadaRuta(nombre = "Salida"),
            ParadaRuta(nombre = lugar, fecha = album?.fechaTexto.orEmpty()),
        )
    }
    return listOf(
        ParadaRuta(nombre = "Inicio"),
        ParadaRuta(nombre = "Destino"),
    )
}

@Composable
fun MapaRutaCompose(
    pagina: PaginaAlbum,
    album: Album?,
    factor: Float = 1f,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val paradas = remember(pagina.paradasRuta, album?.lugar, album?.fechaTexto) { paradasVisibles(pagina, album) }
    val puntos = remember(paradas) { proyectarParadas(paradas) }
    val km = remember(paradas) { distanciaTotalKm(paradas) }
    val acentoColor = Acento
    val inkColor = Color(pagina.fondo.colorTinta)
    val fondoMapa = Color(0xFFF6F1E4)

    BoxWithConstraints(
        modifier
            .background(fondoMapa)
            .border((1.2f * factor).coerceAtLeast(0.75f).dp, inkColor.copy(alpha = 0.45f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        val bw = maxWidth
        val bh = maxHeight

        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val sw = (1f * factor).coerceAtLeast(0.6f)

            // Cuadrícula cartográfica
            val gridColor = Color(0x1C2D7A62)
            for (i in 1..4) {
                val gx = w * i / 5f
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = sw)
                val gy = h * i / 4f
                drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = sw)
            }
            // Doble marco interior del atlas
            val m = w * 0.025f
            drawRect(inkColor.copy(alpha = 0.25f), Offset(m, m), Size(w - m * 2, h - m * 2), style = Stroke(sw))

            // Rosa de los vientos N↑ arriba derecha
            val cx = w * 0.90f
            val cy = h * 0.13f
            val cr = (w * 0.036f).coerceAtLeast(6f * factor)
            drawCircle(inkColor.copy(alpha = 0.45f), cr, Offset(cx, cy), style = Stroke(sw))
            drawLine(acentoColor, Offset(cx, cy + cr * 0.55f), Offset(cx, cy - cr * 0.65f), strokeWidth = sw * 1.4f)
            drawLine(acentoColor, Offset(cx - cr * 0.25f, cy - cr * 0.25f), Offset(cx, cy - cr * 0.65f), strokeWidth = sw * 1.2f)
            drawLine(acentoColor, Offset(cx + cr * 0.25f, cy - cr * 0.25f), Offset(cx, cy - cr * 0.65f), strokeWidth = sw * 1.2f)

            // Anillos topográficos alrededor de cada parada y trazado de ruta
            if (puntos.isNotEmpty()) {
                puntos.forEach { (nx, ny) ->
                    val px = nx * w
                    val py = ny * h
                    drawCircle(acentoColor.copy(alpha = 0.10f), w * 0.075f, Offset(px, py))
                    drawCircle(acentoColor.copy(alpha = 0.18f), w * 0.048f, Offset(px, py), style = Stroke(sw * 0.8f))
                }
                if (puntos.size >= 2) {
                    val path = Path().apply {
                        moveTo(puntos[0].first * w, puntos[0].second * h)
                        for (i in 1 until puntos.size) {
                            val x0 = puntos[i - 1].first * w
                            val y0 = puntos[i - 1].second * h
                            val x1 = puntos[i].first * w
                            val y1 = puntos[i].second * h
                            val mx = (x0 + x1) / 2f
                            val my = (y0 + y1) / 2f - h * 0.04f
                            quadraticTo(mx, my, x1, y1)
                        }
                    }
                    drawPath(
                        path = path,
                        color = acentoColor,
                        style = Stroke(
                            width = (2.2f * factor).coerceAtLeast(1f),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f * factor, 7f * factor), 0f),
                        ),
                    )
                }
            }
        }

        // Pines numerados + nombres de cada parada
        puntos.forEachIndexed { idx, (nx, ny) ->
            val pinSize = (18f * factor).coerceAtLeast(8f).dp
            val parada = paradas[idx]
            Box(
                Modifier
                    .offset(x = bw * nx - pinSize / 2f, y = bh * ny - pinSize / 2f)
                    .size(pinSize)
                    .clip(CircleShape)
                    .background(if (idx == 0 || idx == puntos.lastIndex) AcentoBloque else Charcoal)
                    .border(1.dp, Paper, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "${idx + 1}",
                    fontFamily = Body,
                    fontWeight = FontWeight.Black,
                    fontSize = (9f * factor).coerceAtLeast(4.5f).sp,
                    color = Paper,
                )
            }
            if (factor >= 0.45f) {
                val offsetLabelY = if (idx % 2 == 0) pinSize * 0.72f else -(pinSize * 1.35f)
                Box(
                    Modifier
                        .offset(
                            x = (bw * nx - 38.dp * factor).coerceIn(6.dp, (bw - 76.dp * factor).coerceAtLeast(6.dp)),
                            y = (bh * ny + offsetLabelY).coerceIn(6.dp, (bh - 26.dp).coerceAtLeast(6.dp)),
                        )
                        .background(Paper.copy(alpha = 0.88f))
                        .padding(horizontal = (4f * factor).dp, vertical = (1.5f * factor).dp)
                ) {
                    Text(
                        parada.nombre,
                        fontFamily = Body, fontWeight = FontWeight.Bold,
                        fontSize = (9f * factor).coerceAtLeast(5f).sp,
                        color = Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Cartela inferior derecha con resumen
        val pieMapa = buildString {
            append("${paradas.size} ETAPAS")
            if (km > 0) append(" · $km KM")
            if (pagina.paradasRuta.isEmpty() && onClick != null) append(" · TOCA PARA EDITAR")
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding((8f * factor).coerceAtLeast(3f).dp)
                .background(BarraOscuraFondo)
                .padding(horizontal = (7f * factor).coerceAtLeast(3f).dp, vertical = (3f * factor).coerceAtLeast(1.5f).dp)
        ) {
            Text(
                pieMapa,
                fontFamily = Body, fontWeight = FontWeight.Black,
                fontSize = (8.5f * factor).coerceAtLeast(4f).sp,
                letterSpacing = (0.8f * factor).sp,
                color = BarraOscuraTinta,
            )
        }
    }
}

fun dibujaMapaRutaAndroid(
    canvas: AndroidCanvas,
    rect: RectF,
    pagina: PaginaAlbum,
    album: Album,
    inkColor: Int,
) {
    val paradas = paradasVisibles(pagina, album)
    val puntos = proyectarParadas(paradas)
    val km = distanciaTotalKm(paradas)
    val w = rect.width()
    val h = rect.height()
    val acentoInt = 0xFF2D7A62.toInt()
    val oscuroInt = 0xFF16231D.toInt()
    val papelInt = 0xFFF6F1E4.toInt()

    val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = papelInt }
    canvas.drawRect(rect, bgP)

    val gridP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1C2D7A62; strokeWidth = w * 0.002f }
    for (i in 1..4) {
        val gx = rect.left + w * i / 5f
        canvas.drawLine(gx, rect.top, gx, rect.bottom, gridP)
        val gy = rect.top + h * i / 4f
        canvas.drawLine(rect.left, gy, rect.right, gy, gridP)
    }

    val m = w * 0.025f
    val borderP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = inkColor
        alpha = 90
        strokeWidth = w * 0.0025f
    }
    canvas.drawRect(rect.left + m, rect.top + m, rect.right - m, rect.bottom - m, borderP)

    // Rosa de los vientos N↑
    val cx = rect.left + w * 0.90f
    val cy = rect.top + h * 0.13f
    val cr = w * 0.034f
    canvas.drawCircle(cx, cy, cr, borderP)
    val compP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = acentoInt; strokeWidth = w * 0.003f }
    canvas.drawLine(cx, cy + cr * 0.55f, cx, cy - cr * 0.65f, compP)

    // Anillos topográficos
    val ringFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1A2D7A62 }
    puntos.forEach { (nx, ny) ->
        canvas.drawCircle(rect.left + nx * w, rect.top + ny * h, w * 0.072f, ringFill)
    }

    // Ruta discontinua
    if (puntos.size >= 2) {
        val path = AndroidPath().apply {
            moveTo(rect.left + puntos[0].first * w, rect.top + puntos[0].second * h)
            for (i in 1 until puntos.size) {
                val x0 = rect.left + puntos[i - 1].first * w
                val y0 = rect.top + puntos[i - 1].second * h
                val x1 = rect.left + puntos[i].first * w
                val y1 = rect.top + puntos[i].second * h
                val mx = (x0 + x1) / 2f
                val my = (y0 + y1) / 2f - h * 0.04f
                quadTo(mx, my, x1, y1)
            }
        }
        val routeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = acentoInt
            strokeWidth = w * 0.005f
            pathEffect = AndroidDash(floatArrayOf(w * 0.020f, w * 0.014f), 0f)
        }
        canvas.drawPath(path, routeP)
    }

    // Pines y etiquetas
    val pinR = w * 0.024f
    val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6FFFFFF.toInt() }
    val labelTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = oscuroInt
        textSize = w * 0.023f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val numTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = w * 0.022f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }

    puntos.forEachIndexed { idx, (nx, ny) ->
        val px = rect.left + nx * w
        val py = rect.top + ny * h
        val pinP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (idx == 0 || idx == puntos.lastIndex) acentoInt else oscuroInt
        }
        canvas.drawCircle(px, py, pinR, pinP)
        canvas.drawText("${idx + 1}", px, py + numTxt.textSize * 0.35f, numTxt)

        val nombre = paradas[idx].nombre
        val tw = labelTxt.measureText(nombre)
        val ly = if (idx % 2 == 0) py + pinR + labelTxt.textSize * 1.2f else py - pinR - labelTxt.textSize * 0.4f
        canvas.drawRect(px - tw / 2f - w * 0.01f, ly - labelTxt.textSize, px + tw / 2f + w * 0.01f, ly + labelTxt.textSize * 0.3f, labelBg)
        canvas.drawText(nombre, px, ly, labelTxt)
    }

    // Cartela inferior
    val resumen = if (km > 0) "${paradas.size} ETAPAS · $km KM" else "${paradas.size} ETAPAS"
    val badgeTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = w * 0.021f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val bw = badgeTxt.measureText(resumen) + w * 0.04f
    val bh = badgeTxt.textSize * 1.9f
    val bx = rect.left + w * 0.025f
    val by = rect.bottom - h * 0.03f - bh
    bgP.color = oscuroInt
    canvas.drawRect(bx, by, bx + bw, by + bh, bgP)
    canvas.drawText(resumen, bx + w * 0.02f, by + bh * 0.68f, badgeTxt)
}

@Composable
fun DialogoEditarRuta(
    album: Album,
    pagina: PaginaAlbum,
    paginasAlbum: List<PaginaAlbum>,
    onGuardar: (List<ParadaRuta>) -> Unit,
    onCerrar: () -> Unit,
) {
    val ctx = LocalContext.current
    var lista by remember(pagina.id) {
        mutableStateOf(pagina.paradasRuta.ifEmpty { paradasVisibles(pagina, album) })
    }
    var nuevoNombre by remember { mutableStateOf("") }
    var nuevaFecha by remember { mutableStateOf("") }
    var coordsTexto by remember { mutableStateOf("") }
    var avisoGps by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = Paper,
        shape = esquina(4.dp),
        title = { NombreConPunto("Mapa de ruta", 26.sp, Charcoal) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonC(
                    texto = "Detectar paradas GPS de las fotos",
                    flecha = "⌖",
                    fondo = Charcoal,
                    letra = Paper,
                ) {
                    val detectadas = extraerParadasDeAlbum(ctx, paginasAlbum)
                    if (detectadas.isEmpty()) {
                        avisoGps = "Ninguna foto del álbum tiene coordenadas GPS EXIF todavía. Añade paradas abajo."
                    } else {
                        lista = detectadas
                        avisoGps = "Detectadas ${detectadas.size} paradas GPS (${distanciaTotalKm(detectadas)} km)."
                    }
                }
                if (avisoGps.isNotBlank()) {
                    Text(avisoGps, fontFamily = Body, fontSize = 11.sp, color = Acento)
                }

                Filete(1.dp, Line)
                lista.forEachIndexed { idx, p ->
                    Row(
                        Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${idx + 1}. ${p.nombre}", fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Charcoal)
                            val meta = buildString {
                                if (p.fecha.isNotBlank()) append(p.fecha)
                                if (p.tieneCoords) {
                                    if (isNotEmpty()) append(" · ")
                                    append("%.2f, %.2f".format(p.lat, p.lon))
                                }
                            }
                            if (meta.isNotBlank()) Text(meta, fontFamily = Body, fontSize = 10.sp, color = Muted)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (idx > 0) {
                                Text("↑", fontWeight = FontWeight.Black, color = Charcoal, modifier = Modifier.clickable {
                                    val copy = lista.toMutableList()
                                    val item = copy.removeAt(idx)
                                    copy.add(idx - 1, item)
                                    lista = copy
                                }.padding(4.dp))
                            }
                            if (idx < lista.lastIndex) {
                                Text("↓", fontWeight = FontWeight.Black, color = Charcoal, modifier = Modifier.clickable {
                                    val copy = lista.toMutableList()
                                    val item = copy.removeAt(idx)
                                    copy.add(idx + 1, item)
                                    lista = copy
                                }.padding(4.dp))
                            }
                            Text("✕", fontWeight = FontWeight.Black, color = Peligro, modifier = Modifier.clickable {
                                lista = lista.filterIndexed { i, _ -> i != idx }
                            }.padding(4.dp))
                        }
                    }
                }

                CampoRevista("Parada", nuevoNombre, "Ciudad o etapa…") { nuevoNombre = it }
                CampoRevista("Fecha", nuevaFecha, "Ej. Día 2 (opcional)") { nuevaFecha = it }
                CampoRevista("GPS", coordsTexto, "lat, lon (opcional)") { coordsTexto = it }
                BotonEditorial("Añadir parada a la ruta", flecha = "+", primario = false) {
                    val nom = nuevoNombre.trim()
                    if (nom.isNotBlank()) {
                        val parts = coordsTexto.split(",").mapNotNull { it.trim().toFloatOrNull() }
                        val tiene = parts.size == 2 && parts[0].isFinite() && parts[1].isFinite()
                        lista = lista + ParadaRuta(
                            nombre = nom,
                            lat = if (tiene) parts[0] else 0f,
                            lon = if (tiene) parts[1] else 0f,
                            tieneCoords = tiene,
                            fecha = nuevaFecha.trim(),
                        )
                        nuevoNombre = ""; nuevaFecha = ""; coordsTexto = ""
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onGuardar(lista); onCerrar() }) {
                Text("GUARDAR RUTA", fontFamily = Body, fontWeight = FontWeight.Black, color = Acento)
            }
        },
        dismissButton = {
            TextButton(onClick = onCerrar) { Text("Cancelar", fontFamily = Body, color = Muted) }
        },
    )
}
