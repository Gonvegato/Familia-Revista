package com.gonzalo.cian

import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.media.ExifInterface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Efectos fotográficos no destructivos para Compose y exportación PDF:
 *  - Filtros de color analógicos (`FiltroFoto`) con matrices 4×5 idénticas en UI y PDF.
 *  - Formas de recorte (`FormaFoto`: rectángulo, redondeado, arco, círculo, sello postal, papel rasgado).
 *  - Lectura de metadatos EXIF reales (fecha/hora, fechador retro 'YY MM DD y coordenadas GPS).
 *  - Contenedor compartido `CuadroFotoEstilizado`.
 */

fun matrizColorFiltro(filtro: FiltroFoto): FloatArray? = when (filtro) {
    FiltroFoto.ORIGINAL -> null
    FiltroFoto.KODAK_CALIDO -> floatArrayOf(
        1.14f, 0.04f, 0f, 0f, 8f,
        0.02f, 1.04f, 0f, 0f, 4f,
        0f, 0.02f, 0.86f, 0f, -6f,
        0f, 0f, 0f, 1f, 0f,
    )
    FiltroFoto.PORTRA -> floatArrayOf(
        1.03f, 0.06f, 0.03f, 0f, 10f,
        0.04f, 1.01f, 0.03f, 0f, 8f,
        0.02f, 0.05f, 0.94f, 0f, 6f,
        0f, 0f, 0f, 1f, 0f,
    )
    FiltroFoto.BLANCO_Y_NEGRO -> floatArrayOf(
        0.34f, 0.67f, 0.13f, 0f, -14f,
        0.34f, 0.67f, 0.13f, 0f, -14f,
        0.34f, 0.67f, 0.13f, 0f, -14f,
        0f, 0f, 0f, 1f, 0f,
    )
    FiltroFoto.SEPIA -> floatArrayOf(
        0.393f, 0.769f, 0.189f, 0f, 8f,
        0.349f, 0.686f, 0.168f, 0f, 2f,
        0.272f, 0.534f, 0.131f, 0f, -8f,
        0f, 0f, 0f, 1f, 0f,
    )
    FiltroFoto.CIANOTIPIA -> floatArrayOf(
        0.10f, 0.20f, 0.08f, 0f, 6f,
        0.24f, 0.44f, 0.16f, 0f, 16f,
        0.34f, 0.56f, 0.24f, 0f, 34f,
        0f, 0f, 0f, 1f, 0f,
    )
    FiltroFoto.PELICULA_MATE -> floatArrayOf(
        0.88f, 0.05f, 0.03f, 0f, 22f,
        0.04f, 0.87f, 0.04f, 0f, 20f,
        0.05f, 0.06f, 0.84f, 0f, 24f,
        0f, 0f, 0f, 1f, 0f,
    )
}

fun colorFilterCompose(filtro: FiltroFoto): ColorFilter? =
    matrizColorFiltro(filtro)?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }

fun colorFilterAndroid(filtro: FiltroFoto): ColorMatrixColorFilter? =
    matrizColorFiltro(filtro)?.let { ColorMatrixColorFilter(AndroidColorMatrix(it)) }

fun filtroEfectivo(foto: CapaFoto, filtroAlbum: FiltroFoto): FiltroFoto =
    if (foto.filtro != FiltroFoto.ORIGINAL) foto.filtro else filtroAlbum

fun creaPathCompose(forma: FormaFoto, w: Float, h: Float): Path {
    val p = Path()
    if (w <= 0f || h <= 0f) return p
    when (forma) {
        FormaFoto.RECTANGULO -> {
            p.addRect(Rect(0f, 0f, w, h))
        }
        FormaFoto.REDONDEADA -> {
            val r = min(w, h) * 0.10f
            p.addRoundRect(RoundRect(Rect(0f, 0f, w, h), r, r))
        }
        FormaFoto.ARCO -> {
            val ry = min(w * 0.48f, h * 0.44f)
            p.moveTo(0f, h)
            p.lineTo(0f, ry)
            p.arcTo(Rect(0f, 0f, w, ry * 2f), 180f, 180f, false)
            p.lineTo(w, h)
            p.close()
        }
        FormaFoto.CIRCULO -> {
            p.addOval(Rect(0f, 0f, w, h))
        }
        FormaFoto.SELLO -> {
            val m = min(w, h) * 0.042f
            val l = m; val t = m; val r = w - m; val b = h - m
            val iw = (r - l).coerceAtLeast(1f)
            val ih = (b - t).coerceAtLeast(1f)
            val nx = max(6, (iw / (m * 2.5f)).roundToInt())
            val ny = max(6, (ih / (m * 2.5f)).roundToInt())
            p.moveTo(l, t)
            for (i in 0 until nx) {
                val x0 = l + iw * i / nx
                val x1 = l + iw * (i + 1) / nx
                val xm = (x0 + x1) / 2f
                p.lineTo(x0 + (x1 - x0) * 0.18f, t)
                p.quadraticTo(xm, t + m * 0.95f, x1 - (x1 - x0) * 0.18f, t)
                p.lineTo(x1, t)
            }
            for (i in 0 until ny) {
                val y0 = t + ih * i / ny
                val y1 = t + ih * (i + 1) / ny
                val ym = (y0 + y1) / 2f
                p.lineTo(r, y0 + (y1 - y0) * 0.18f)
                p.quadraticTo(r - m * 0.95f, ym, r, y1 - (y1 - y0) * 0.18f)
                p.lineTo(r, y1)
            }
            for (i in 0 until nx) {
                val x0 = r - iw * i / nx
                val x1 = r - iw * (i + 1) / nx
                val xm = (x0 + x1) / 2f
                p.lineTo(x0 - (x0 - x1) * 0.18f, b)
                p.quadraticTo(xm, b - m * 0.95f, x1 + (x0 - x1) * 0.18f, b)
                p.lineTo(x1, b)
            }
            for (i in 0 until ny) {
                val y0 = b - ih * i / ny
                val y1 = b - ih * (i + 1) / ny
                val ym = (y0 + y1) / 2f
                p.lineTo(l, y0 - (y0 - y1) * 0.18f)
                p.quadraticTo(l + m * 0.95f, ym, l, y1 + (y0 - y1) * 0.18f)
                p.lineTo(l, y1)
            }
            p.close()
        }
        FormaFoto.PAPEL_RASGADO -> {
            val amp = min(w, h) * 0.026f
            val base = amp * 1.1f
            val segH = 18
            val segV = 18
            fun jitter(i: Int, seed: Float): Float =
                (sin(i * 1.85f + seed) * 0.6f + cos(i * 3.1f + seed * 1.7f) * 0.4f) * amp

            p.moveTo(base, base)
            for (i in 1..segH) {
                val x = base + (w - base * 2f) * i / segH
                val y = base + (if (i == segH) 0f else jitter(i, 0.3f))
                p.lineTo(x, y)
            }
            for (i in 1..segV) {
                val y = base + (h - base * 2f) * i / segV
                val x = w - base + (if (i == segV) 0f else jitter(i, 1.9f))
                p.lineTo(x, y)
            }
            for (i in 1..segH) {
                val x = (w - base) - (w - base * 2f) * i / segH
                val y = h - base + (if (i == segH) 0f else jitter(i, 3.4f))
                p.lineTo(x, y)
            }
            for (i in 1..segV) {
                val y = (h - base) - (h - base * 2f) * i / segV
                val x = base + (if (i == segV) 0f else jitter(i, 5.1f))
                p.lineTo(x, y)
            }
            p.close()
        }
    }
    return p
}

fun creaPathAndroid(forma: FormaFoto, rect: RectF): AndroidPath {
    val p = AndroidPath()
    val l = rect.left; val t = rect.top; val r = rect.right; val b = rect.bottom
    val w = rect.width(); val h = rect.height()
    if (w <= 0f || h <= 0f) return p
    when (forma) {
        FormaFoto.RECTANGULO -> p.addRect(rect, AndroidPath.Direction.CW)
        FormaFoto.REDONDEADA -> {
            val rad = min(w, h) * 0.10f
            p.addRoundRect(rect, rad, rad, AndroidPath.Direction.CW)
        }
        FormaFoto.ARCO -> {
            val ry = min(w * 0.48f, h * 0.44f)
            p.moveTo(l, b)
            p.lineTo(l, t + ry)
            p.arcTo(RectF(l, t, r, t + ry * 2f), 180f, 180f, false)
            p.lineTo(r, b)
            p.close()
        }
        FormaFoto.CIRCULO -> p.addOval(rect, AndroidPath.Direction.CW)
        FormaFoto.SELLO -> {
            val m = min(w, h) * 0.042f
            val sl = l + m; val st = t + m; val sr = r - m; val sb = b - m
            val iw = (sr - sl).coerceAtLeast(1f)
            val ih = (sb - st).coerceAtLeast(1f)
            val nx = max(6, (iw / (m * 2.5f)).roundToInt())
            val ny = max(6, (ih / (m * 2.5f)).roundToInt())
            p.moveTo(sl, st)
            for (i in 0 until nx) {
                val x0 = sl + iw * i / nx
                val x1 = sl + iw * (i + 1) / nx
                val xm = (x0 + x1) / 2f
                p.lineTo(x0 + (x1 - x0) * 0.18f, st)
                p.quadTo(xm, st + m * 0.95f, x1 - (x1 - x0) * 0.18f, st)
                p.lineTo(x1, st)
            }
            for (i in 0 until ny) {
                val y0 = st + ih * i / ny
                val y1 = st + ih * (i + 1) / ny
                val ym = (y0 + y1) / 2f
                p.lineTo(sr, y0 + (y1 - y0) * 0.18f)
                p.quadTo(sr - m * 0.95f, ym, sr, y1 - (y1 - y0) * 0.18f)
                p.lineTo(sr, y1)
            }
            for (i in 0 until nx) {
                val x0 = sr - iw * i / nx
                val x1 = sr - iw * (i + 1) / nx
                val xm = (x0 + x1) / 2f
                p.lineTo(x0 - (x0 - x1) * 0.18f, sb)
                p.quadTo(xm, sb - m * 0.95f, x1 + (x0 - x1) * 0.18f, sb)
                p.lineTo(x1, sb)
            }
            for (i in 0 until ny) {
                val y0 = sb - ih * i / ny
                val y1 = sb - ih * (i + 1) / ny
                val ym = (y0 + y1) / 2f
                p.lineTo(sl, y0 - (y0 - y1) * 0.18f)
                p.quadTo(sl + m * 0.95f, ym, sl, y1 + (y0 - y1) * 0.18f)
                p.lineTo(sl, y1)
            }
            p.close()
        }
        FormaFoto.PAPEL_RASGADO -> {
            val amp = min(w, h) * 0.026f
            val base = amp * 1.1f
            val segH = 18
            val segV = 18
            fun jitter(i: Int, seed: Float): Float =
                (sin(i * 1.85f + seed) * 0.6f + cos(i * 3.1f + seed * 1.7f) * 0.4f) * amp

            p.moveTo(l + base, t + base)
            for (i in 1..segH) {
                val x = l + base + (w - base * 2f) * i / segH
                val y = t + base + (if (i == segH) 0f else jitter(i, 0.3f))
                p.lineTo(x, y)
            }
            for (i in 1..segV) {
                val y = t + base + (h - base * 2f) * i / segV
                val x = r - base + (if (i == segV) 0f else jitter(i, 1.9f))
                p.lineTo(x, y)
            }
            for (i in 1..segH) {
                val x = (r - base) - (w - base * 2f) * i / segH
                val y = b - base + (if (i == segH) 0f else jitter(i, 3.4f))
                p.lineTo(x, y)
            }
            for (i in 1..segV) {
                val y = (b - base) - (h - base * 2f) * i / segV
                val x = l + base + (if (i == segV) 0f else jitter(i, 5.1f))
                p.lineTo(x, y)
            }
            p.close()
        }
    }
    return p
}

fun shapeDeForma(forma: FormaFoto): Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(creaPathCompose(forma, size.width, size.height))
}

data class MetadatosExifFoto(
    val fechaMs: Long = 0L,
    val fechaLegible: String = "",
    val selloRetro: String = "",
    val tieneGps: Boolean = false,
    val lat: Float = 0f,
    val lon: Float = 0f,
    val ancho: Int = 0,
    val alto: Int = 0,
)

fun formatearSelloRetro(fechaMs: Long): String {
    if (fechaMs <= 0L) return ""
    return SimpleDateFormat("''yy MM dd", Locale.US).format(Date(fechaMs))
}

fun formatearFechaLegible(fechaMs: Long): String {
    if (fechaMs <= 0L) return ""
    return SimpleDateFormat("d MMM yyyy", Locale("es", "ES")).format(Date(fechaMs))
        .replaceFirstChar { it.uppercase() }
}

fun leerMetadatosExif(archivo: File): MetadatosExifFoto {
    if (!archivo.exists() || archivo.length() <= 0L) return MetadatosExifFoto()
    val exif = runCatching { ExifInterface(archivo.absolutePath) }.getOrNull()
    val rawDate = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
        ?: exif?.getAttribute(ExifInterface.TAG_DATETIME)
    val parsedMs = rawDate?.let {
        runCatching { SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(it)?.time }.getOrNull()
    } ?: archivo.lastModified().takeIf { it > 0L } ?: 0L

    val latLong = FloatArray(2)
    val tieneGps = exif?.getLatLong(latLong) == true && latLong[0].isFinite() && latLong[1].isFinite()
    val dims = medidasFoto(archivo) ?: (0 to 0)
    return MetadatosExifFoto(
        fechaMs = parsedMs,
        fechaLegible = formatearFechaLegible(parsedMs),
        selloRetro = formatearSelloRetro(parsedMs),
        tieneGps = tieneGps,
        lat = if (tieneGps) latLong[0] else 0f,
        lon = if (tieneGps) latLong[1] else 0f,
        ancho = dims.first,
        alto = dims.second,
    )
}

@Composable
fun CuadroFotoEstilizado(
    foto: CapaFoto?,
    marcoDefecto: MarcoFoto,
    filtroAlbum: FiltroFoto,
    inkColor: Color,
    tokenDrive: String,
    factor: Float = 1f,
    modifier: Modifier = Modifier,
    vacioContent: @Composable () -> Unit = {},
) {
    val tieneFoto = foto != null && (foto.driveId.isNotBlank() || foto.rutaLocal.isNotBlank() || foto.miniaturaUrl.isNotBlank())
    val marco = if (foto?.marco?.isNotBlank() == true) MarcoFoto.de(foto.marco) else marcoDefecto
    val forma = foto?.forma ?: FormaFoto.RECTANGULO
    val shape = shapeDeForma(forma)

    val marcoMod = when (marco) {
        MarcoFoto.PASPARTU -> modifier.background(PASPARTU_CREMA).padding((5f * factor).dp)
        MarcoFoto.POLAROID -> modifier.background(Color(0xFFFAF8F2))
            .border((0.9f * factor).coerceAtLeast(0.6f).dp, Color(0x2216231D))
            .padding(start = (5f * factor).dp, end = (5f * factor).dp, top = (5f * factor).dp, bottom = (18f * factor).dp)
        MarcoFoto.FILM_35MM -> modifier.background(Color(0xFF14181A))
            .padding(horizontal = (3f * factor).dp, vertical = (9f * factor).dp)
        MarcoFoto.BORDE_TINTA -> modifier.border((1.5f * factor).coerceAtLeast(0.75f).dp, inkColor, shape)
        MarcoFoto.SIN_MARCO -> modifier
    }

    val containerMod = if (marco == MarcoFoto.PASPARTU || marco == MarcoFoto.POLAROID || marco == MarcoFoto.FILM_35MM) {
        marcoMod
    } else {
        marcoMod.clip(shape)
    }

    Box(containerMod, contentAlignment = Alignment.Center) {
        if (tieneFoto) {
            val f = foto!!
            Box(Modifier.fillMaxSize().clip(shape)) {
                ImagenFotoEncuadrada(
                    foto = f,
                    modifier = Modifier.fillMaxSize(),
                    tokenDrive = tokenDrive,
                    filtro = filtroEfectivo(f, filtroAlbum),
                )
                if (f.selloFechaTexto.isNotBlank()) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding((6f * factor).coerceAtLeast(2f).dp)
                            .background(Color(0x66111315), RoundedCornerShape(2.dp))
                            .padding(horizontal = (4f * factor).coerceAtLeast(1.5f).dp, vertical = (1.5f * factor).coerceAtLeast(0.5f).dp)
                    ) {
                        Text(
                            f.selloFechaTexto,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = (9f * factor).coerceAtLeast(4f).sp,
                            color = Color(0xFFFF9E2C),
                        )
                    }
                }
            }
        } else {
            vacioContent()
        }
    }
}
