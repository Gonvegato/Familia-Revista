package com.gonzalo.cian

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.NubeFamilia
import com.gonzalo.familia.nucleo.GoogleDrive
import com.gonzalo.familia.nucleo.comoLong
import com.gonzalo.familia.nucleo.comoTexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayDeque
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Sticker personalizado creado por el usuario:
 *  - Importado desde galería local o desde la subcarpeta `stickers/` de Google Drive.
 *  - Con eliminación de fondo local y borde troquelado (die-cut) personalizable.
 *  - Guardado en `filesDir/mis_stickers/` y sincronizado con la cuenta (`altair_stickers`) y Drive (`stickers/`).
 */
data class StickerPropio(
    val id: String,
    val nombre: String,
    val rutaLocal: String = "",
    val driveId: String = "",
    val creadoEn: Long = System.currentTimeMillis(),
) {
    fun aCamposCuenta(): Map<String, Any?> = mapOf(
        "nombre" to nombre,
        "local" to rutaLocal,
        "gd" to driveId,
        "creado" to creadoEn,
    )

    companion object {
        fun desdeCamposCuenta(id: String, m: Map<String, Any?>) = StickerPropio(
            id = id,
            nombre = m["nombre"].comoTexto().ifBlank { "Sticker" },
            rutaLocal = m["local"].comoTexto(),
            driveId = m["gd"].comoTexto(),
            creadoEn = m["creado"].comoLong(),
        )
    }
}

object CreadorStickers {
    private val colStickers get() = LaFamilia.coleccion("altair_stickers")

    fun dirStickersLocal(ctx: Context): File = File(ctx.filesDir, "mis_stickers").apply { mkdirs() }

    fun listarPropios(): List<StickerPropio> =
        colStickers.vivos()
            .map { StickerPropio.desdeCamposCuenta(it.ref, it.campos) }
            .sortedByDescending { it.creadoEn }

    fun archivoLocal(ctx: Context, sticker: StickerPropio): File? {
        if (sticker.rutaLocal.isNotBlank()) {
            val f = File(sticker.rutaLocal)
            if (f.exists() && f.length() > 0L) return f
        }
        val porId = File(dirStickersLocal(ctx), "${sticker.id}.png")
        if (porId.exists() && porId.length() > 0L) return porId
        return null
    }

    fun archivoLocalPorAssetId(ctx: Context, assetId: String): File? {
        if (!assetId.startsWith("custom:")) return null
        val id = assetId.removePrefix("custom:")
        val direct = File(dirStickersLocal(ctx), "$id.png")
        if (direct.exists() && direct.length() > 0L) return direct
        return listarPropios().firstOrNull { it.id == id }?.let { archivoLocal(ctx, it) }
    }

    fun borraStickerPropio(ctx: Context, id: String) {
        File(dirStickersLocal(ctx), "$id.png").delete()
        colStickers.borra(id)
    }

    /** Lista imágenes dentro de la subcarpeta `stickers` en la carpeta raíz de Altair en Drive (la crea si no existe). */
    suspend fun listarSubcarpetaStickersDrive(ctx: Context): List<GoogleDrive.Archivo> = withContext(Dispatchers.IO) {
        if (!DriveAltair.disponible(ctx)) return@withContext emptyList()
        val gd = NubeFamilia.gdrive(ctx)
        val (raizId, _) = DriveAltair.aseguraCarpetaRaizAltair(ctx)
        val dirId = gd.buscaHijo(raizId, "stickers", carpeta = true)?.id
            ?: gd.creaCarpeta(raizId, "stickers")
        gd.dentro(dirId).filter { !it.carpeta && (it.mime.startsWith("image/") || it.nombre.lowercase().endsWith(".png") || it.nombre.lowercase().endsWith(".jpg") || it.nombre.lowercase().endsWith(".webp")) }
    }

    /** Carga un Bitmap escalado a máx 512px desde un Uri local. */
    suspend fun cargarBitmapDeUri(ctx: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val raw = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@withContext null
        escalaMaxima(raw, 512)
    }

    /** Carga un Bitmap escalado a máx 512px desde un archivo de Drive (`driveId`). */
    suspend fun cargarBitmapDeDrive(ctx: Context, driveId: String): Bitmap? = withContext(Dispatchers.IO) {
        val f = DriveAltair.descargaFotoCache(ctx, driveId) ?: return@withContext null
        val raw = BitmapFactory.decodeFile(f.absolutePath) ?: return@withContext null
        escalaMaxima(raw, 512)
    }

    /**
     * Procesa una imagen para convertirla en sticker troquelado:
     *  1. Si [quitarFondo] está activo, elimina el fondo mediante flood-fill desde los bordes en color perceptual
     *     con suavizado alfa en los contornos (si el PNG ya tiene fondo transparente, lo respeta).
     *  2. Si [bordePx] > 0, aplica una dilatación morfológica radial de la silueta opaca y dibuja el contorno
     *     de [colorBorde] alrededor de todo el objeto (efecto pegatina troquelada).
     */
    fun procesarSticker(
        origen: Bitmap,
        quitarFondo: Boolean = true,
        tolerancia: Float = 0.24f, // 0f..1f
        bordePx: Int = 14,
        colorBorde: Int = 0xFFF4EBD6.toInt(),
    ): Bitmap {
        val w = origen.width
        val h = origen.height
        val pix = IntArray(w * h)
        origen.getPixels(pix, 0, w, 0, 0, w, h)

        val alphaOut = IntArray(w * h) { i -> (pix[i] ushr 24) and 0xFF }

        // 1. Quitar fondo por flood-fill desde los bordes (solo si no es ya mayormente transparente en las esquinas)
        if (quitarFondo) {
            val muestrasBorde = listOf(
                pix[0], pix[w - 1], pix[(h - 1) * w], pix[h * w - 1],
                pix[w / 2], pix[(h - 1) * w + w / 2], pix[(h / 2) * w], pix[(h / 2) * w + w - 1]
            ).filter { ((it ushr 24) and 0xFF) > 200 }

            if (muestrasBorde.isNotEmpty()) {
                val bgR = muestrasBorde.map { (it shr 16) and 0xFF }.average()
                val bgG = muestrasBorde.map { (it shr 8) and 0xFF }.average()
                val bgB = muestrasBorde.map { it and 0xFF }.average()

                // Distancia máxima perceptual (0..441)
                val umbral = (tolerancia * 240.0).coerceIn(12.0, 230.0)
                val umbralSuave = umbral * 1.28

                val visitado = BooleanArray(w * h)
                val cola = ArrayDeque<Int>()

                fun encolaSiFondo(idx: Int) {
                    if (visitado[idx]) return
                    val c = pix[idx]
                    val a = (c ushr 24) and 0xFF
                    if (a < 20) {
                        visitado[idx] = true
                        alphaOut[idx] = 0
                        cola.add(idx)
                        return
                    }
                    val d = distanciaColor(c, bgR, bgG, bgB)
                    if (d <= umbral) {
                        visitado[idx] = true
                        alphaOut[idx] = 0
                        cola.add(idx)
                    } else if (d <= umbralSuave) {
                        visitado[idx] = true
                        val factor = ((d - umbral) / (umbralSuave - umbral)).coerceIn(0.0, 1.0)
                        alphaOut[idx] = (a * factor).roundToInt()
                    }
                }

                for (x in 0 until w) { encolaSiFondo(x); encolaSiFondo((h - 1) * w + x) }
                for (y in 0 until h) { encolaSiFondo(y * w); encolaSiFondo(y * w + (w - 1)) }

                while (cola.isNotEmpty()) {
                    val idx = cola.removeFirst()
                    val x = idx % w
                    val y = idx / w
                    if (x > 0) encolaSiFondo(idx - 1)
                    if (x + 1 < w) encolaSiFondo(idx + 1)
                    if (y > 0) encolaSiFondo(idx - w)
                    if (y + 1 < h) encolaSiFondo(idx + w)
                }
            }
        }

        // 2. Recortar caja delimitadora ajustada al contenido opaco
        var minX = w; var minY = h; var maxX = 0; var maxY = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (alphaOut[y * w + x] > 24) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (minX > maxX || minY > maxY) {
            minX = 0; minY = 0; maxX = w - 1; maxY = h - 1
        }

        val cw = (maxX - minX + 1).coerceAtLeast(1)
        val ch = (maxY - minY + 1).coerceAtLeast(1)
        val pad = bordePx.coerceIn(0, 32) + 4
        val outW = cw + pad * 2
        val outH = ch + pad * 2

        val sujetoPix = IntArray(outW * outH)
        val mascara = BooleanArray(outW * outH)
        for (y in 0 until ch) {
            for (x in 0 until cw) {
                val srcIdx = (minY + y) * w + (minX + x)
                val a = alphaOut[srcIdx]
                val dstIdx = (y + pad) * outW + (x + pad)
                sujetoPix[dstIdx] = (a shl 24) or (pix[srcIdx] and 0x00FFFFFF)
                if (a > 80) mascara[dstIdx] = true
            }
        }

        val resultado = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(resultado)

        // 3. Borde troquelado (dilatación radial exacta sobre la máscara del objeto)
        if (bordePx > 0) {
            val r = bordePx.coerceIn(1, 28)
            val offsets = ArrayList<Pair<Int, Int>>()
            val r2 = r * r
            for (dy in -r..r) {
                for (dx in -r..r) {
                    if (dx * dx + dy * dy <= r2) offsets.add(dx to dy)
                }
            }
            val bordePix = IntArray(outW * outH)
            val bordeColorOpaco = (0xFF shl 24) or (colorBorde and 0x00FFFFFF)
            for (y in 0 until outH) {
                for (x in 0 until outW) {
                    if (!mascara[y * outW + x]) continue
                    // Solo expandir desde píxeles de borde de la máscara (muy rápido!)
                    val esInterior = x > 0 && x < outW - 1 && y > 0 && y < outH - 1 &&
                        mascara[y * outW + x - 1] && mascara[y * outW + x + 1] &&
                        mascara[(y - 1) * outW + x] && mascara[(y + 1) * outW + x]
                    if (esInterior) {
                        bordePix[y * outW + x] = bordeColorOpaco
                    } else {
                        for ((dx, dy) in offsets) {
                            val nx = x + dx
                            val ny = y + dy
                            if (nx in 0 until outW && ny in 0 until outH) {
                                bordePix[ny * outW + nx] = bordeColorOpaco
                            }
                        }
                    }
                }
            }
            val bmpBorde = Bitmap.createBitmap(bordePix, outW, outH, Bitmap.Config.ARGB_8888)
            canvas.drawBitmap(bmpBorde, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
            bmpBorde.recycle()
        }

        val bmpSujeto = Bitmap.createBitmap(sujetoPix, outW, outH, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(bmpSujeto, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        bmpSujeto.recycle()
        return resultado
    }

    /** Guarda el sticker PNG en local, lo sincroniza con la cuenta y lo sube a `<carpetaRaiz>/stickers/` en Drive. */
    suspend fun guardarYSubirSticker(
        ctx: Context,
        nombre: String,
        bitmap: Bitmap,
    ): StickerPropio = withContext(Dispatchers.IO) {
        val id = "stk_" + UUID.randomUUID().toString().replace("-", "").take(10)
        val archivo = File(dirStickersLocal(ctx), "$id.png")
        archivo.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }

        var driveId = ""
        if (DriveAltair.disponible(ctx)) {
            runCatching {
                val gd = NubeFamilia.gdrive(ctx)
                val (_, raizNombre) = DriveAltair.aseguraCarpetaRaizAltair(ctx)
                val rutaRel = raizNombre.removePrefix("Familia").trim('/')
                val rutaStickers = if (rutaRel.isBlank()) "Altair/stickers" else "$rutaRel/stickers"
                driveId = gd.sube(rutaStickers, "$id.png", archivo.length()) { archivo.inputStream() }
            }
        }

        val sticker = StickerPropio(
            id = id,
            nombre = nombre.trim().ifBlank { "Mi sticker" },
            rutaLocal = archivo.absolutePath,
            driveId = driveId,
        )
        colStickers.pon(sticker.id, sticker.aCamposCuenta())
        sticker
    }

    private fun distanciaColor(c: Int, bgR: Double, bgG: Double, bgB: Double): Double {
        val dr = ((c shr 16) and 0xFF) - bgR
        val dg = ((c shr 8) and 0xFF) - bgG
        val db = (c and 0xFF) - bgB
        return sqrt(dr * dr + dg * dg + db * db)
    }

    private fun escalaMaxima(bmp: Bitmap, maxLado: Int): Bitmap {
        val m = max(bmp.width, bmp.height)
        if (m <= maxLado) return bmp
        val f = maxLado.toFloat() / m
        return Bitmap.createScaledBitmap(bmp, (bmp.width * f).roundToInt().coerceAtLeast(1), (bmp.height * f).roundToInt().coerceAtLeast(1), true)
    }
}

private val COLORES_BORDE_STICKER = listOf(
    "Crema" to 0xFFF4EBD6,
    "Blanco" to 0xFFFFFFFF,
    "Pizarra" to 0xFF152024,
    "Petróleo" to 0xFF1E6B75,
    "Terracota" to 0xFFB85037,
    "Dorado" to 0xFFD99A26,
    "Rosa" to 0xFFD96B84,
)

/** Diálogo editorial para crear un sticker propio: elegir local o Drive/stickers, quitar fondo y añadir borde. */
@Composable
fun DialogoCrearSticker(
    onCerrar: () -> Unit,
    onStickerCreado: (StickerPropio) -> Unit,
) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var nombre by remember { mutableStateOf("Mi sticker") }
    var bmpOriginal by remember { mutableStateOf<Bitmap?>(null) }
    var bmpPreview by remember { mutableStateOf<Bitmap?>(null) }
    var quitarFondo by remember { mutableStateOf(true) }
    var tolerancia by remember { mutableFloatStateOf(0.24f) }
    var bordePx by remember { mutableFloatStateOf(14f) }
    var colorBorde by remember { mutableLongStateOf(0xFFF4EBD6) }
    var guardando by remember { mutableStateOf(false) }
    var mostrandoDrive by remember { mutableStateOf(false) }
    var archivosDrive by remember { mutableStateOf<List<GoogleDrive.Archivo>>(emptyList()) }
    var tokenDrive by remember { mutableStateOf("") }
    var cargandoDrive by remember { mutableStateOf(false) }

    val pickerLocal = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                bmpOriginal = CreadorStickers.cargarBitmapDeUri(ctx, uri)
            }
        }
    }

    LaunchedEffect(bmpOriginal, quitarFondo, tolerancia, bordePx, colorBorde) {
        val orig = bmpOriginal ?: return@LaunchedEffect
        bmpPreview = withContext(Dispatchers.Default) {
            CreadorStickers.procesarSticker(orig, quitarFondo, tolerancia, bordePx.roundToInt(), colorBorde.toInt())
        }
    }

    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = t.papel,
        title = {
            Text("CREAR MI STICKER.", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 22.sp, color = t.tinta)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Elegir origen: Local o Subcarpeta stickers/ en Drive
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier.weight(1f).background(t.acento).clickable { mostrandoDrive = false; pickerLocal.launch("image/*") }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("DESDE MÓVIL", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = t.sobreAcento)
                    }
                    Box(
                        Modifier.weight(1f).background(t.crudo).border(1.dp, t.tinta).clickable {
                            mostrandoDrive = true
                            scope.launch {
                                cargandoDrive = true
                                if (tokenDrive.isBlank()) tokenDrive = DriveAltair.tokenValido(ctx)
                                archivosDrive = CreadorStickers.listarSubcarpetaStickersDrive(ctx)
                                cargandoDrive = false
                            }
                        }.padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("DRIVE /stickers", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 10.sp, color = t.tinta)
                    }
                }

                if (mostrandoDrive) {
                    if (cargandoDrive) {
                        Text("Leyendo carpeta stickers/ en Drive…", fontSize = 12.sp, color = t.apagado)
                    } else if (archivosDrive.isEmpty()) {
                        Text("Sube imágenes a tu carpeta «stickers» en Google Drive o elige una desde tu móvil.", fontSize = 11.sp, color = t.apagado)
                    } else {
                        LazyColumn(Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(archivosDrive, key = { it.id }) { arch ->
                                val thumb = remember(arch.id, arch.miniatura) { DriveAltair.urlMiniatura(ctx, arch, 220) }
                                val req = remember(thumb, tokenDrive) {
                                    ImageRequest.Builder(ctx).data(thumb).apply {
                                        if (tokenDrive.isNotBlank()) addHeader("Authorization", "Bearer $tokenDrive")
                                    }.build()
                                }
                                Row(
                                    Modifier.fillMaxWidth().background(t.crudo).border(1.dp, t.linea)
                                        .clickable {
                                            mostrandoDrive = false
                                            nombre = arch.nombre.substringBeforeLast('.')
                                            scope.launch { bmpOriginal = CreadorStickers.cargarBitmapDeDrive(ctx, arch.id) }
                                        }.padding(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AsyncImage(
                                        model = req,
                                        contentDescription = arch.nombre,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(38.dp).background(t.arena).border(1.dp, t.linea),
                                    )
                                    Text(arch.nombre, fontSize = 12.sp, color = t.tinta, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("USAR", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = t.acento)
                                }
                            }
                        }
                    }
                }

                // Vista previa del sticker recortado con borde
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .background(t.arena)
                        .border(1.dp, t.tinta),
                    contentAlignment = Alignment.Center,
                ) {
                    val prev = bmpPreview
                    if (prev != null) {
                        Image(
                            bitmap = prev.asImageBitmap(),
                            contentDescription = "Vista previa del sticker",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                        )
                    } else {
                        Text("Elige una imagen para quitarle el fondo y ponerle borde", fontSize = 11.sp, color = t.apagado)
                    }
                }

                OutlinedTextField(
                    value = nombre, onValueChange = { nombre = it },
                    label = { Text("Nombre del sticker") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )

                // Quitar fondo + tolerancia
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Quitar fondo automáticamente", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = t.tinta)
                    Box(
                        Modifier.background(if (quitarFondo) t.acento else t.crudo).border(1.dp, t.tinta)
                            .clickable { quitarFondo = !quitarFondo }.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(if (quitarFondo) "SÍ" else "NO", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = if (quitarFondo) t.sobreAcento else t.tinta)
                    }
                }
                if (quitarFondo) {
                    Text("Tolerancia del recorte (${(tolerancia * 100).roundToInt()}%)", fontSize = 11.sp, color = t.apagado)
                    Slider(
                        value = tolerancia, onValueChange = { tolerancia = it }, valueRange = 0.05f..0.75f,
                        colors = SliderDefaults.colors(thumbColor = t.acento, activeTrackColor = t.acento),
                    )
                }

                // Borde troquelado
                Text("Grosor del borde (${bordePx.roundToInt()} px)", fontSize = 11.sp, color = t.apagado)
                Slider(
                    value = bordePx, onValueChange = { bordePx = it }, valueRange = 0f..26f,
                    colors = SliderDefaults.colors(thumbColor = t.acento, activeTrackColor = t.acento),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    COLORES_BORDE_STICKER.forEach { (_, hex) ->
                        val sel = colorBorde == hex
                        Box(
                            Modifier
                                .size(26.dp)
                                .background(Color(hex))
                                .border(if (sel) 2.5.dp else 1.dp, if (sel) t.acento else t.tinta)
                                .clickable { colorBorde = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = bmpPreview != null && !guardando,
                onClick = {
                    val bmp = bmpPreview ?: return@TextButton
                    scope.launch {
                        guardando = true
                        val creado = CreadorStickers.guardarYSubirSticker(ctx, nombre, bmp)
                        guardando = false
                        onStickerCreado(creado)
                    }
                },
            ) {
                Text(if (guardando) "GUARDANDO…" else "GUARDAR Y USAR", fontWeight = FontWeight.ExtraBold, color = t.acento)
            }
        },
        dismissButton = {
            TextButton(onClick = onCerrar) { Text("Cancelar", color = t.apagado) }
        },
    )
}
