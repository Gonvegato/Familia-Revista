package com.gonzalo.cian

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.gonzalo.familia.NubeFamilia
import com.gonzalo.familia.PortadasFamilia
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Encuadre de cada foto en su cuadro (idéntico en matemáticas y UI a `marfil/Encuadre.kt`):
 *  - Funciones puras [tamanoEncuadre], [colocarEncuadre], [calculaSrcRectEncuadre].
 *  - Lectura de orientación EXIF real ([medidasFoto] y [decodificaConExif]) para que fotos verticales de cámara
 *    salgan bien orientadas en pantalla y en el PDF exportado.
 *  - [ImagenFotoEncuadrada] para cualquier cuadro o portada.
 *  - [EditorEncuadreFoto] (`ENCUADRAR.`) a pantalla completa con zoom 1x–6x y arrastre libre.
 */

fun tamanoEncuadre(w: Float, h: Float, iw: Float, ih: Float, zoom: Float): Pair<Float, Float> {
    if (iw <= 0f || ih <= 0f || w <= 0f || h <= 0f) return w * zoom to h * zoom
    val ar = iw / ih
    val base = if (ar > w / h) (h * ar to h) else (w to w / ar)
    return base.first * zoom to base.second * zoom
}

fun colocarEncuadre(w: Float, h: Float, iw: Float, ih: Float, e: EncuadreFoto): FloatArray {
    val a = e.ajustado(w, h, iw, ih)
    val (dw, dh) = tamanoEncuadre(w, h, iw, ih, a.zoom)
    return floatArrayOf(w / 2f - a.cx * dw, h / 2f - a.cy * dh, dw, dh)
}

fun calculaSrcRectEncuadre(bw: Int, bh: Int, dw: Float, dh: Float, e: EncuadreFoto): Rect {
    if (bw <= 0 || bh <= 0 || dw <= 0f || dh <= 0f) return Rect(0, 0, max(1, bw), max(1, bh))
    val col = colocarEncuadre(dw, dh, bw.toFloat(), bh.toFloat(), e)
    val izq = col[0]
    val arr = col[1]
    val drawW = col[2].coerceAtLeast(1f)
    val esc = bw.toFloat() / drawW
    val x0 = (-izq * esc).roundToInt().coerceIn(0, max(0, bw - 1))
    val y0 = (-arr * esc).roundToInt().coerceIn(0, max(0, bh - 1))
    val cw = (dw * esc).roundToInt().coerceIn(1, max(1, bw - x0))
    val ch = (dh * esc).roundToInt().coerceIn(1, max(1, bh - y0))
    return Rect(x0, y0, x0 + cw, y0 + ch)
}

fun medidasFoto(f: File): Pair<Int, Int>? = runCatching {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, o)
    if (o.outWidth <= 0 || o.outHeight <= 0) return@runCatching null
    val giro = runCatching {
        ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    if (giro in setOf(
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_TRANSVERSE,
            ExifInterface.ORIENTATION_ROTATE_270,
        )
    ) o.outHeight to o.outWidth else o.outWidth to o.outHeight
}.getOrNull()

fun decodificaConExif(archivo: File, reqW: Int, reqH: Int): Bitmap? {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(archivo.absolutePath, opts)
    var sample = 1
    while (opts.outWidth / sample > max(400, reqW * 2) && opts.outHeight / sample > max(400, reqH * 2)) {
        sample *= 2
    }
    val raw = runCatching {
        BitmapFactory.decodeFile(archivo.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull() ?: return null

    val giro = runCatching {
        ExifInterface(archivo.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val m = Matrix()
    when (giro) {
        ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.preScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.preScale(-1f, 1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.preScale(-1f, 1f) }
        else -> return raw
    }
    return runCatching {
        val rotado = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (rotado !== raw) raw.recycle()
        rotado
    }.getOrElse { raw }
}

private fun archivoFamiliaSiExiste(ctx: android.content.Context, famHash: String): File? =
    famHash.takeIf { it.isNotBlank() }
        ?.let { PortadasFamilia.archivo(ctx, it) }
        ?.takeIf { it.isNotBlank() }
        ?.let { File(it) }

/** Resuelve el modelo de imagen para Coil priorizando local completo → miniatura cacheada → URL Drive autenticada → familia_img compartida. */
@Composable
fun modeloImagenFoto(foto: CapaFoto, tokenDrive: String, maxPx: Int = 1200): Any? {
    val ctx = LocalContext.current
    val thumbVer = CacheMiniaturasDrive.version
    val offVer = OfflineAltair.version
    val famVer = DriveAltair.famImgVersion
    val parVer = ParejaAltair.version
    val local = remember(foto.rutaLocal, foto.driveId, foto.famHash, thumbVer, offVer, famVer, parVer) {
        DriveAltair.archivoLocalSiExiste(ctx, foto)
            ?: CacheMiniaturasDrive.miniaturaLocal(ctx, foto.driveId)
            ?: if (foto.driveId.isBlank() || !DriveAltair.disponible(ctx)) archivoFamiliaSiExiste(ctx, foto.famHash) else null
    }
    if (local != null) return local
    if (foto.miniaturaUrl.isNotBlank()) {
        val url = foto.miniaturaUrl.replace(Regex("=s\\d+$"), "=s$maxPx")
        return remember(url, tokenDrive) {
            ImageRequest.Builder(ctx).data(url).apply {
                if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
            }.crossfade(true).build()
        }
    }
    if (foto.driveId.isNotBlank() && DriveAltair.disponible(ctx)) {
        val url = NubeFamilia.gdrive(ctx).urlDescarga(foto.driveId)
        return remember(url, tokenDrive) {
            ImageRequest.Builder(ctx).data(url).apply {
                if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
            }.crossfade(true).build()
        }
    }
    return remember(foto.famHash, famVer, parVer) { archivoFamiliaSiExiste(ctx, foto.famHash) }
}

@Composable
fun ImagenFotoEncuadrada(
    foto: CapaFoto,
    modifier: Modifier = Modifier,
    tokenDrive: String = "",
    descripcion: String? = null,
    filtro: FiltroFoto = foto.filtro,
    onMedidas: ((Float, Float) -> Unit)? = null,
) {
    val ctx = LocalContext.current
    val modelo = modeloImagenFoto(foto, tokenDrive)
    val cf = remember(filtro) { colorFilterCompose(filtro) }
    val thumbVer = CacheMiniaturasDrive.version
    val offVer = OfflineAltair.version
    val famVer = DriveAltair.famImgVersion
    val parVer = ParejaAltair.version
    var medidas by remember(foto.id, foto.rutaLocal, foto.driveId, foto.famHash, thumbVer, offVer, famVer, parVer) {
        val f = DriveAltair.archivoLocalSiExiste(ctx, foto)
            ?: CacheMiniaturasDrive.miniaturaLocal(ctx, foto.driveId)
            ?: archivoFamiliaSiExiste(ctx, foto.famHash)
        mutableStateOf(f?.let { medidasFoto(it) })
    }
    LaunchedEffect(medidas) {
        medidas?.let { onMedidas?.invoke(it.first.toFloat(), it.second.toFloat()) }
    }

    if (modelo == null) return

    if (medidas == null || foto.encuadre.neutro) {
        AsyncImage(
            model = modelo,
            contentDescription = descripcion,
            contentScale = ContentScale.Crop,
            colorFilter = cf,
            onSuccess = { res ->
                val d = res.result.drawable
                if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                    medidas = d.intrinsicWidth to d.intrinsicHeight
                }
            },
            modifier = modifier,
        )
        return
    }

    val iw = medidas!!.first.toFloat()
    val ih = medidas!!.second.toFloat()
    val d = LocalDensity.current
    val req = remember(modelo, foto.encuadre.zoom) {
        val lado = if (foto.encuadre.zoom > 1.5f) 2400 else 1600
        if (modelo is File) ImageRequest.Builder(ctx).data(modelo).size(lado).build() else modelo
    }

    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val col = colocarEncuadre(w, h, iw, ih, foto.encuadre)
        val izq = col[0]; val arr = col[1]; val dw = col[2]; val dh = col[3]
        AsyncImage(
            model = req,
            contentDescription = descripcion,
            contentScale = ContentScale.FillBounds,
            colorFilter = cf,
            modifier = Modifier
                .requiredSize(with(d) { dw.toDp() }, with(d) { dh.toDp() })
                .offset { IntOffset((izq + dw / 2f - w / 2f).roundToInt(), (arr + dh / 2f - h / 2f).roundToInt()) },
        )
    }
}

/** Editor de encuadre a pantalla completa (`ENCUADRAR.`) idéntico al de Lyra (`marfil/Encuadre.kt`). */
@Composable
fun EditorEncuadreFoto(
    foto: CapaFoto,
    ratioHueco: Float,
    tokenDrive: String = "",
    tituloContexto: String = "LA FOTO EN SU CUADRO",
    alGuardar: (EncuadreFoto) -> Unit,
    alCerrar: () -> Unit,
) {
    Dialog(
        onDismissRequest = alCerrar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        var e by remember(foto.id) { mutableStateOf(foto.encuadre) }
        var iw by remember { mutableFloatStateOf(1000f) }
        var ih by remember { mutableFloatStateOf(1000f) }
        val colores = SliderDefaults.colors(thumbColor = Acento, activeTrackColor = Acento, inactiveTrackColor = Sand)
        val ratio = ratioHueco.coerceIn(0.42f, 2.4f)

        Column(
            Modifier
                .fillMaxSize()
                .background(Paper)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(BarraOscuraFondo)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 14.dp)
            ) {
                EnlaceRevista("← Cancelar", Modifier.padding(top = 6.dp), color = BarraOscuraTinta.copy(alpha = 0.78f)) { alCerrar() }
                NombreConPunto("Encuadrar", 44.sp, BarraOscuraTinta, Modifier.padding(top = 2.dp))
            }

            Text(
                tituloContexto.uppercase(),
                color = Acento, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 11.sp, letterSpacing = 1.4.sp,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
            )

            Box(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1f)
                        .clipToBounds()
                        .background(Sand)
                        .border(2.dp, Charcoal)
                        .pointerInput(iw, ih) {
                            detectTransformGestures { _, pan, z, _ ->
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                val zoom = (e.zoom * z).coerceIn(EncuadreFoto.ZOOM_MIN, EncuadreFoto.ZOOM_MAX)
                                val (dw, dh) = tamanoEncuadre(w, h, iw, ih, zoom)
                                e = EncuadreFoto(zoom, e.cx - pan.x / dw.coerceAtLeast(1f), e.cy - pan.y / dh.coerceAtLeast(1f)).ajustado(w, h, iw, ih)
                            }
                        }
                ) {
                    ImagenFotoEncuadrada(
                        foto = foto.copy(encuadre = e),
                        tokenDrive = tokenDrive,
                        modifier = Modifier.fillMaxSize(),
                        onMedidas = { w0, h0 -> iw = w0; ih = h0 },
                    )
                    // Regla de tercios sutil para ayudar a encuadrar
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Color.White.copy(alpha = 0.28f)
                        drawLine(c, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1f)
                        drawLine(c, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1f)
                        drawLine(c, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1f)
                        drawLine(c, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1f)
                    }
                }
            }

            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text(
                    "ZOOM (${"%.2f".format(e.zoom)}×)",
                    color = Muted, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.2.sp,
                    modifier = Modifier.padding(top = 16.dp),
                )
                Slider(
                    value = e.zoom,
                    onValueChange = { e = e.copy(zoom = it) },
                    valueRange = EncuadreFoto.ZOOM_MIN..EncuadreFoto.ZOOM_MAX,
                    colors = colores,
                )
                Text(
                    "Arrastra con un dedo para mover y pellizca (o usa la barra) para acercar. El encuadre se guarda en el álbum y se respeta igual al exportar el PDF.",
                    color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp, lineHeight = 20.sp,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BotonSuave("Restablecer") { e = EncuadreFoto() }
                    Spacer(Modifier.weight(1f))
                    Text(
                        "LISTO →",
                        color = SobreAcento, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 13.sp, letterSpacing = 1.sp,
                        modifier = Modifier.background(Acento).clickable { alGuardar(e); alCerrar() }.padding(horizontal = 18.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
