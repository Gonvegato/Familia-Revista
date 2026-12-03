package com.gonzalo.cian

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Catálogo completo de decoraciones de Altair (64 assets integrados + stickers propios del usuario):
 *  - 29 cintas washi, sellos de viaje y adornos vectoriales.
 *  - 24 stickers ilustrados OpenMoji (CC BY-SA 4.0) en `assets/stickers/om_*.png`.
 *  - 11 stickers 3D de Microsoft Fluent Emoji (MIT) en `assets/stickers/fl_*.png`.
 *  - Stickers propios creados por el usuario (`custom:<id>`) con fondo recortado y borde troquelado.
 *
 * Todos se dibujan sobre `android.graphics.Canvas`, así que se ven idénticos en el editor Compose
 * y a 300 DPI en el PDF exportado.
 */

enum class CategoriaAsset(val id: String, val nombre: String) {
    MIS_STICKERS("mis_stickers", "Mis stickers"),
    ILUSTRADOS("openmoji", "OpenMoji"),
    STICKERS_3D("fluent3d", "3D Fluent"),
    WASHI("washi", "Cintas Washi"),
    SELLOS("sellos", "Sellos"),
    VIAJE("viaje", "Viajes"),
    DIARIO("diario", "Días chulos"),
    BOTANICA("botanica", "Botánica y cielo"),
}

data class AssetDecoracion(
    val id: String,
    val nombre: String,
    val categoria: CategoriaAsset,
    val anchoBase: Float = 110f,
    val altoBase: Float = 110f,
    val colorDefecto: Int = 0xFF1E6B75.toInt(),
    val textoDefecto: String = "",
    val archivoAsset: String = "", // si no está vacío, carga `assets/stickers/<archivoAsset>`
)

val CATALOGO_ASSETS: List<AssetDecoracion> = listOf(
    // Stickers ilustrados de internet: OpenMoji (CC BY-SA 4.0)
    AssetDecoracion("om_camara", "Cámara", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_camara.png"),
    AssetDecoracion("om_avion", "Avión", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_avion.png"),
    AssetDecoracion("om_maleta", "Maleta", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_maleta.png"),
    AssetDecoracion("om_mapa", "Mapa", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_mapa.png"),
    AssetDecoracion("om_brujula", "Brújula", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_brujula.png"),
    AssetDecoracion("om_ticket", "Entrada", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_ticket.png"),
    AssetDecoracion("om_pasaporte", "Pasaporte", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_pasaporte.png"),
    AssetDecoracion("om_torii", "Torii", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_torii.png"),
    AssetDecoracion("om_montana", "Montaña", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_montana.png"),
    AssetDecoracion("om_playa", "Playa", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_playa.png"),
    AssetDecoracion("om_palmera", "Palmera", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_palmera.png"),
    AssetDecoracion("om_ola", "Ola", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_ola.png"),
    AssetDecoracion("om_tren", "Tren Bala", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_tren.png"),
    AssetDecoracion("om_barco", "Velero", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_barco.png"),
    AssetDecoracion("om_cafe", "Café", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_cafe.png"),
    AssetDecoracion("om_ramen", "Ramen", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_ramen.png"),
    AssetDecoracion("om_helado", "Helado", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_helado.png"),
    AssetDecoracion("om_pizza", "Pizza", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_pizza.png"),
    AssetDecoracion("om_flor_cerezo", "Sakura", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_flor_cerezo.png"),
    AssetDecoracion("om_girasol", "Girasol", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_girasol.png"),
    AssetDecoracion("om_hoja_otono", "Hoja Otoño", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_hoja_otono.png"),
    AssetDecoracion("om_estrella", "Destellos", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_estrella.png"),
    AssetDecoracion("om_luna", "Luna", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_luna.png"),
    AssetDecoracion("om_corazon", "Corazón", CategoriaAsset.ILUSTRADOS, 108f, 108f, archivoAsset = "om_corazon.png"),

    // Stickers 3D de internet: Microsoft Fluent Emoji 3D (MIT)
    AssetDecoracion("fl_camara", "Cámara 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_camara.png"),
    AssetDecoracion("fl_avion", "Avión 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_avion.png"),
    AssetDecoracion("fl_maleta", "Maleta 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_maleta.png"),
    AssetDecoracion("fl_brujula", "Brújula 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_brujula.png"),
    AssetDecoracion("fl_ticket", "Tickets 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_ticket.png"),
    AssetDecoracion("fl_cafe", "Café 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_cafe.png"),
    AssetDecoracion("fl_helado", "Helado 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_helado.png"),
    AssetDecoracion("fl_cerezo", "Sakura 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_cerezo.png"),
    AssetDecoracion("fl_sol", "Sol 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_sol.png"),
    AssetDecoracion("fl_destellos", "Brillos 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_destellos.png"),
    AssetDecoracion("fl_regalo", "Regalo 3D", CategoriaAsset.STICKERS_3D, 112f, 112f, archivoAsset = "fl_regalo.png"),

    // Cintas Washi
    AssetDecoracion("washi_petroleo", "Washi Petróleo", CategoriaAsset.WASHI, 150f, 36f, 0xCC1E6B75.toInt()),
    AssetDecoracion("washi_terracota", "Washi Terracota", CategoriaAsset.WASHI, 150f, 36f, 0xCCB85037.toInt()),
    AssetDecoracion("washi_kraft", "Washi Kraft", CategoriaAsset.WASHI, 150f, 36f, 0xDDD2B48C.toInt()),
    AssetDecoracion("washi_rayas", "Washi Rayas", CategoriaAsset.WASHI, 150f, 36f, 0xCC2A7561.toInt()),
    AssetDecoracion("washi_puntos", "Washi Puntos", CategoriaAsset.WASHI, 150f, 36f, 0xCC4FA8B5.toInt()),
    AssetDecoracion("washi_crema", "Washi Crema", CategoriaAsset.WASHI, 150f, 36f, 0xE6F4EBD6.toInt()),

    // Sellos
    AssetDecoracion("sello_pasaporte", "Sello Pasaporte", CategoriaAsset.SELLOS, 118f, 118f, 0xFFB9382C.toInt(), "VIAJE · 2026"),
    AssetDecoracion("sello_airmail", "Sello Airmail", CategoriaAsset.SELLOS, 146f, 64f, 0xFF1E6B75.toInt(), "PAR AVION"),
    AssetDecoracion("sello_recuerdo", "Sello Recuerdo", CategoriaAsset.SELLOS, 134f, 68f, 0xFF7A3E65.toInt(), "INOLVIDABLE"),
    AssetDecoracion("sello_postal", "Sello Postal", CategoriaAsset.SELLOS, 96f, 112f, 0xFF1E6B75.toInt(), "ALTAIR"),
    AssetDecoracion("sello_coords", "Coordenadas", CategoriaAsset.SELLOS, 154f, 44f, 0xFF152024.toInt(), "40.41° N · 3.70° W"),

    // Viajes
    AssetDecoracion("billete_tren", "Billete Tren", CategoriaAsset.VIAJE, 154f, 70f, 0xFFF4EBD6.toInt(), "EXPRESO 07A"),
    AssetDecoracion("avion", "Avión", CategoriaAsset.VIAJE, 96f, 96f, 0xFF1E6B75.toInt()),
    AssetDecoracion("brujula", "Brújula", CategoriaAsset.VIAJE, 100f, 100f, 0xFF1E6B75.toInt()),
    AssetDecoracion("camara_35mm", "Cámara 35mm", CategoriaAsset.VIAJE, 112f, 86f, 0xFF152024.toInt()),
    AssetDecoracion("maleta", "Maleta", CategoriaAsset.VIAJE, 108f, 92f, 0xFFB85037.toInt()),
    AssetDecoracion("montana", "Montaña", CategoriaAsset.VIAJE, 124f, 84f, 0xFF2A5E58.toInt()),
    AssetDecoracion("ola_mar", "Olas de Mar", CategoriaAsset.VIAJE, 130f, 68f, 0xFF1E6B75.toInt()),

    // Días chulos & Diario
    AssetDecoracion("estrella_altair", "Estrella Altair", CategoriaAsset.DIARIO, 84f, 84f, 0xFF1E6B75.toInt()),
    AssetDecoracion("nota_adhesiva", "Nota Adhesiva", CategoriaAsset.DIARIO, 128f, 102f, 0xFFF7E7B4.toInt(), "¡Qué día!"),
    AssetDecoracion("etiqueta_papel", "Etiqueta", CategoriaAsset.DIARIO, 140f, 54f, 0xFFF4EBD6.toInt(), "RECUERDO"),
    AssetDecoracion("taza_cafe", "Taza de Café", CategoriaAsset.DIARIO, 92f, 92f, 0xFF6B4226.toInt()),
    AssetDecoracion("corazon", "Corazón", CategoriaAsset.DIARIO, 82f, 82f, 0xFFC8372D.toInt()),
    AssetDecoracion("chincheta", "Chincheta", CategoriaAsset.DIARIO, 56f, 68f, 0xFFB9382C.toInt()),
    AssetDecoracion("clip", "Clip Metálico", CategoriaAsset.DIARIO, 52f, 96f, 0xFF586A70.toInt()),

    // Botánica y cielo
    AssetDecoracion("rama_hojas", "Rama Botánica", CategoriaAsset.BOTANICA, 110f, 110f, 0xFF2A7561.toInt()),
    AssetDecoracion("sol_editorial", "Sol Radiante", CategoriaAsset.BOTANICA, 96f, 96f, 0xFFD99A26.toInt()),
    AssetDecoracion("luna_creciente", "Luna Creciente", CategoriaAsset.BOTANICA, 88f, 88f, 0xFF1E6B75.toInt()),
    AssetDecoracion("destellos", "Destellos", CategoriaAsset.BOTANICA, 96f, 96f, 0xFF4FA8B5.toInt()),
)

private val cacheBitmapsAssets = ConcurrentHashMap<String, Bitmap>()

private fun cargaBitmapSticker(ctx: Context, clave: String, assetFile: String): Bitmap? {
    cacheBitmapsAssets[clave]?.let { if (!it.isRecycled) return it }
    val bmp = runCatching {
        if (clave.startsWith("custom:")) {
            CreadorStickers.archivoLocalPorAssetId(ctx, clave)?.let { BitmapFactory.decodeFile(it.absolutePath) }
        } else if (assetFile.isNotBlank()) {
            ctx.assets.open("stickers/$assetFile").use { BitmapFactory.decodeStream(it) }
        } else null
    }.getOrNull()
    if (bmp != null) cacheBitmapsAssets[clave] = bmp
    return bmp
}

fun buscaAsset(id: String): AssetDecoracion {
    if (id.startsWith("custom:")) {
        return AssetDecoracion(id, "Mi sticker", CategoriaAsset.MIS_STICKERS, 118f, 118f)
    }
    return CATALOGO_ASSETS.firstOrNull { it.id == id } ?: CATALOGO_ASSETS.first()
}

@Composable
fun VistaAssetDecoracion(
    assetId: String,
    modifier: Modifier = Modifier,
    colorOverride: Long = 0L,
    textoOverride: String = "",
) {
    val ctx = LocalContext.current
    Canvas(modifier) {
        dibujaAssetEnCanvas(
            canvas = drawContext.canvas.nativeCanvas,
            assetId = assetId,
            w = size.width,
            h = size.height,
            colorOverride = colorOverride,
            textoOverride = textoOverride,
            ctx = ctx,
        )
    }
}

/**
 * Dibuja cualquier decoración (vectorial, OpenMoji, Fluent 3D o sticker propio `custom:<id>`)
 * en un `android.graphics.Canvas` dentro de (0, 0, w, h). Sirve tanto para Compose como para `PdfDocument`.
 */
fun dibujaAssetEnCanvas(
    canvas: AndroidCanvas,
    assetId: String,
    w: Float,
    h: Float,
    colorOverride: Long = 0L,
    textoOverride: String = "",
    ctx: Context? = null,
) {
    val asset = buscaAsset(assetId)
    if (ctx != null && (assetId.startsWith("custom:") || asset.archivoAsset.isNotBlank())) {
        val bmp = cargaBitmapSticker(ctx, assetId, asset.archivoAsset)
        if (bmp != null) {
            val ratio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
            val dst = if (w / h > ratio) {
                val nw = h * ratio
                RectF((w - nw) / 2f, 0f, (w + nw) / 2f, h)
            } else {
                val nh = w / ratio
                RectF(0f, (h - nh) / 2f, w, (h + nh) / 2f)
            }
            canvas.drawBitmap(bmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            return
        }
    }
    val color = if (colorOverride != 0L) colorOverride.toInt() else asset.colorDefecto
    val texto = textoOverride.ifBlank { asset.textoDefecto }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; this.color = 0xFF152024.toInt(); strokeWidth = (minOf(w, h) * 0.035f).coerceAtLeast(1.5f)
    }
    val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    when (asset.id) {
        "washi_petroleo", "washi_terracota", "washi_kraft", "washi_rayas", "washi_puntos", "washi_crema" -> {
            val p = AndroidPath().apply {
                moveTo(w * 0.03f, h * 0.08f)
                lineTo(w * 0.97f, h * 0.05f)
                lineTo(w * 0.94f, h * 0.28f)
                lineTo(w * 0.99f, h * 0.50f)
                lineTo(w * 0.95f, h * 0.74f)
                lineTo(w * 0.98f, h * 0.95f)
                lineTo(w * 0.02f, h * 0.92f)
                lineTo(w * 0.05f, h * 0.70f)
                lineTo(w * 0.01f, h * 0.48f)
                lineTo(w * 0.05f, h * 0.26f)
                close()
            }
            canvas.drawPath(p, fill)
            val decor = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = if (asset.id == "washi_crema") 0x881E6B75.toInt() else 0xAAFAF8F2.toInt()
                strokeWidth = h * 0.06f
            }
            when (asset.id) {
                "washi_rayas" -> {
                    var x = w * 0.10f
                    while (x < w * 0.92f) {
                        canvas.drawLine(x, h * 0.14f, x + h * 0.4f, h * 0.86f, decor)
                        x += w * 0.11f
                    }
                }
                "washi_puntos" -> {
                    decor.style = Paint.Style.FILL
                    var x = w * 0.12f
                    while (x < w * 0.90f) {
                        canvas.drawCircle(x, h * 0.50f, h * 0.14f, decor)
                        x += w * 0.14f
                    }
                }
                else -> {
                    decor.pathEffect = DashPathEffect(floatArrayOf(w * 0.05f, w * 0.04f), 0f)
                    canvas.drawLine(w * 0.10f, h * 0.50f, w * 0.90f, h * 0.50f, decor)
                }
            }
        }

        "sello_pasaporte" -> {
            val r = minOf(w, h) * 0.44f
            val cx = w / 2f; val cy = h / 2f
            stroke.color = color
            stroke.strokeWidth = r * 0.08f
            stroke.pathEffect = DashPathEffect(floatArrayOf(r * 0.18f, r * 0.08f), 0f)
            canvas.drawCircle(cx, cy, r, stroke)
            stroke.pathEffect = null
            stroke.strokeWidth = r * 0.04f
            canvas.drawCircle(cx, cy, r * 0.80f, stroke)
            txt.color = color
            txt.textSize = r * 0.30f
            canvas.drawText(texto.take(12).uppercase(), cx, cy + txt.textSize * 0.35f, txt)
            txt.textSize = r * 0.18f
            canvas.drawText("★ ALTAIR ★", cx, cy - r * 0.36f, txt)
        }

        "sello_airmail", "sello_recuerdo" -> {
            val pad = minOf(w, h) * 0.08f
            stroke.color = color
            stroke.strokeWidth = minOf(w, h) * 0.06f
            canvas.drawRect(pad, pad, w - pad, h - pad, stroke)
            stroke.strokeWidth = minOf(w, h) * 0.025f
            canvas.drawRect(pad * 2f, pad * 2f, w - pad * 2f, h - pad * 2f, stroke)
            txt.color = color
            txt.textSize = h * 0.28f
            canvas.drawText(texto.take(14).uppercase(), w / 2f, h * 0.60f, txt)
        }

        "sello_postal" -> {
            fill.color = 0xFFF4EBD6.toInt()
            canvas.drawRect(w * 0.06f, h * 0.06f, w * 0.94f, h * 0.94f, fill)
            stroke.color = color
            stroke.pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
            canvas.drawRect(w * 0.06f, h * 0.06f, w * 0.94f, h * 0.94f, stroke)
            stroke.pathEffect = null
            fill.color = color
            canvas.drawRect(w * 0.16f, h * 0.16f, w * 0.84f, h * 0.66f, fill)
            // Estrella interior
            dibujaEstrella4(canvas, w / 2f, h * 0.41f, minOf(w, h) * 0.18f, 0xFFF4EBD6.toInt())
            txt.color = 0xFF152024.toInt()
            txt.textSize = h * 0.12f
            canvas.drawText(texto.take(10).uppercase(), w / 2f, h * 0.84f, txt)
        }

        "sello_coords" -> {
            fill.color = 0xFF152024.toInt()
            canvas.drawRect(w * 0.02f, h * 0.10f, w * 0.98f, h * 0.90f, fill)
            txt.color = 0xFFF4EBD6.toInt()
            txt.typeface = Typeface.MONOSPACE
            txt.textSize = h * 0.36f
            canvas.drawText(texto.take(20), w / 2f, h * 0.63f, txt)
        }

        "billete_tren" -> {
            fill.color = color
            canvas.drawRect(w * 0.04f, h * 0.08f, w * 0.96f, h * 0.92f, fill)
            canvas.drawRect(w * 0.04f, h * 0.08f, w * 0.96f, h * 0.92f, stroke)
            stroke.pathEffect = DashPathEffect(floatArrayOf(6f, 5f), 0f)
            canvas.drawLine(w * 0.68f, h * 0.10f, w * 0.68f, h * 0.90f, stroke)
            stroke.pathEffect = null
            txt.color = 0xFF1E6B75.toInt()
            txt.textSize = h * 0.22f
            txt.textAlign = Paint.Align.LEFT
            canvas.drawText("BOARDING PASS", w * 0.10f, h * 0.38f, txt)
            txt.color = 0xFF152024.toInt()
            txt.textSize = h * 0.26f
            canvas.drawText(texto.take(12).uppercase(), w * 0.10f, h * 0.72f, txt)
            txt.textAlign = Paint.Align.CENTER
            txt.textSize = h * 0.22f
            canvas.drawText("★", w * 0.82f, h * 0.60f, txt)
        }

        "avion" -> {
            val p = AndroidPath().apply {
                moveTo(w * 0.50f, h * 0.08f)
                lineTo(w * 0.60f, h * 0.38f)
                lineTo(w * 0.92f, h * 0.54f)
                lineTo(w * 0.92f, h * 0.64f)
                lineTo(w * 0.59f, h * 0.56f)
                lineTo(w * 0.57f, h * 0.78f)
                lineTo(w * 0.72f, h * 0.88f)
                lineTo(w * 0.72f, h * 0.94f)
                lineTo(w * 0.50f, h * 0.88f)
                lineTo(w * 0.28f, h * 0.94f)
                lineTo(w * 0.28f, h * 0.88f)
                lineTo(w * 0.43f, h * 0.78f)
                lineTo(w * 0.41f, h * 0.56f)
                lineTo(w * 0.08f, h * 0.64f)
                lineTo(w * 0.08f, h * 0.54f)
                lineTo(w * 0.40f, h * 0.38f)
                close()
            }
            canvas.drawPath(p, fill)
        }

        "brujula" -> {
            val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.44f
            fill.color = 0xFFF4EBD6.toInt()
            canvas.drawCircle(cx, cy, r, fill)
            canvas.drawCircle(cx, cy, r, stroke)
            val north = AndroidPath().apply {
                moveTo(cx, cy - r * 0.75f); lineTo(cx + r * 0.18f, cy); lineTo(cx - r * 0.18f, cy); close()
            }
            val south = AndroidPath().apply {
                moveTo(cx, cy + r * 0.75f); lineTo(cx + r * 0.18f, cy); lineTo(cx - r * 0.18f, cy); close()
            }
            fill.color = 0xFFB9382C.toInt(); canvas.drawPath(north, fill)
            fill.color = color; canvas.drawPath(south, fill)
            fill.color = 0xFF152024.toInt(); canvas.drawCircle(cx, cy, r * 0.10f, fill)
        }

        "camara_35mm" -> {
            fill.color = color
            canvas.drawRect(w * 0.08f, h * 0.26f, w * 0.92f, h * 0.88f, fill)
            fill.color = 0xFF1E6B75.toInt()
            canvas.drawRect(w * 0.30f, h * 0.12f, w * 0.62f, h * 0.26f, fill)
            fill.color = 0xFF4FA8B5.toInt()
            canvas.drawCircle(w * 0.50f, h * 0.57f, h * 0.22f, fill)
            stroke.color = 0xFFF4EBD6.toInt()
            canvas.drawCircle(w * 0.50f, h * 0.57f, h * 0.22f, stroke)
            fill.color = 0xFF152024.toInt()
            canvas.drawCircle(w * 0.50f, h * 0.57f, h * 0.10f, fill)
            fill.color = 0xFFF4EBD6.toInt()
            canvas.drawRect(w * 0.72f, h * 0.34f, w * 0.84f, h * 0.42f, fill)
        }

        "maleta" -> {
            stroke.color = 0xFF152024.toInt()
            canvas.drawRect(w * 0.36f, h * 0.10f, w * 0.64f, h * 0.28f, stroke)
            fill.color = color
            canvas.drawRect(w * 0.10f, h * 0.26f, w * 0.90f, h * 0.88f, fill)
            canvas.drawRect(w * 0.10f, h * 0.26f, w * 0.90f, h * 0.88f, stroke)
            fill.color = 0xFFF4EBD6.toInt()
            canvas.drawRect(w * 0.24f, h * 0.26f, w * 0.32f, h * 0.88f, fill)
            canvas.drawRect(w * 0.68f, h * 0.26f, w * 0.76f, h * 0.88f, fill)
        }

        "montana" -> {
            val m1 = AndroidPath().apply { moveTo(w * 0.06f, h * 0.88f); lineTo(w * 0.44f, h * 0.16f); lineTo(w * 0.82f, h * 0.88f); close() }
            val m2 = AndroidPath().apply { moveTo(w * 0.44f, h * 0.88f); lineTo(w * 0.72f, h * 0.32f); lineTo(w * 0.96f, h * 0.88f); close() }
            canvas.drawPath(m1, fill)
            fill.color = 0xFF152024.toInt(); canvas.drawPath(m2, fill)
            val nieve = AndroidPath().apply { moveTo(w * 0.44f, h * 0.16f); lineTo(w * 0.34f, h * 0.36f); lineTo(w * 0.44f, h * 0.32f); lineTo(w * 0.54f, h * 0.36f); close() }
            fill.color = 0xFFF4EBD6.toInt(); canvas.drawPath(nieve, fill)
        }

        "ola_mar" -> {
            stroke.color = color
            stroke.strokeWidth = h * 0.10f
            stroke.strokeCap = Paint.Cap.ROUND
            for (row in 0..2) {
                val y = h * (0.28f + row * 0.24f)
                val p = AndroidPath().apply {
                    moveTo(w * 0.08f, y)
                    quadTo(w * 0.28f, y - h * 0.18f, w * 0.50f, y)
                    quadTo(w * 0.72f, y + h * 0.18f, w * 0.92f, y)
                }
                canvas.drawPath(p, stroke)
            }
        }

        "estrella_altair" -> {
            dibujaEstrella4(canvas, w / 2f, h / 2f, minOf(w, h) * 0.45f, color)
            fill.color = 0xFFF4EBD6.toInt()
            canvas.drawCircle(w / 2f, h / 2f, minOf(w, h) * 0.08f, fill)
        }

        "nota_adhesiva" -> {
            fill.color = color
            canvas.drawRect(w * 0.05f, h * 0.12f, w * 0.95f, h * 0.94f, fill)
            canvas.drawRect(w * 0.05f, h * 0.12f, w * 0.95f, h * 0.94f, stroke)
            fill.color = 0xCC1E6B75.toInt()
            canvas.drawRect(w * 0.32f, h * 0.02f, w * 0.68f, h * 0.20f, fill)
            txt.color = 0xFF152024.toInt()
            txt.textSize = h * 0.20f
            canvas.drawText(texto.take(14), w / 2f, h * 0.58f, txt)
        }

        "etiqueta_papel" -> {
            val p = AndroidPath().apply {
                moveTo(w * 0.06f, h * 0.14f); lineTo(w * 0.82f, h * 0.14f); lineTo(w * 0.96f, h * 0.50f)
                lineTo(w * 0.82f, h * 0.86f); lineTo(w * 0.06f, h * 0.86f); close()
            }
            fill.color = color
            canvas.drawPath(p, fill)
            canvas.drawPath(p, stroke)
            canvas.drawCircle(w * 0.82f, h * 0.50f, h * 0.10f, stroke)
            txt.color = 0xFF152024.toInt()
            txt.textSize = h * 0.34f
            canvas.drawText(texto.take(12).uppercase(), w * 0.44f, h * 0.62f, txt)
        }

        "taza_cafe" -> {
            fill.color = 0xFFFAF6EE.toInt()
            canvas.drawRect(w * 0.20f, h * 0.36f, w * 0.72f, h * 0.84f, fill)
            canvas.drawRect(w * 0.20f, h * 0.36f, w * 0.72f, h * 0.84f, stroke)
            canvas.drawArc(RectF(w * 0.60f, h * 0.44f, w * 0.86f, h * 0.74f), -90f, 180f, false, stroke)
            fill.color = color
            canvas.drawRect(w * 0.22f, h * 0.38f, w * 0.70f, h * 0.48f, fill)
            // Vapor
            stroke.color = color
            canvas.drawLine(w * 0.36f, h * 0.28f, w * 0.36f, h * 0.14f, stroke)
            canvas.drawLine(w * 0.54f, h * 0.28f, w * 0.54f, h * 0.12f, stroke)
        }

        "corazon" -> {
            val p = AndroidPath().apply {
                moveTo(w * 0.50f, h * 0.86f)
                cubicTo(w * 0.08f, h * 0.56f, w * 0.08f, h * 0.18f, w * 0.32f, h * 0.18f)
                cubicTo(w * 0.44f, h * 0.18f, w * 0.50f, h * 0.30f, w * 0.50f, h * 0.34f)
                cubicTo(w * 0.50f, h * 0.30f, w * 0.56f, h * 0.18f, w * 0.68f, h * 0.18f)
                cubicTo(w * 0.92f, h * 0.18f, w * 0.92f, h * 0.56f, w * 0.50f, h * 0.86f)
                close()
            }
            canvas.drawPath(p, fill)
        }

        "chincheta" -> {
            stroke.color = 0xFF586A70.toInt()
            stroke.strokeWidth = w * 0.08f
            canvas.drawLine(w * 0.50f, h * 0.54f, w * 0.50f, h * 0.92f, stroke)
            canvas.drawCircle(w * 0.50f, h * 0.34f, minOf(w, h) * 0.26f, fill)
            stroke.color = 0xFF152024.toInt()
            stroke.strokeWidth = w * 0.04f
            canvas.drawCircle(w * 0.50f, h * 0.34f, minOf(w, h) * 0.26f, stroke)
        }

        "clip" -> {
            stroke.color = color
            stroke.strokeWidth = w * 0.10f
            val r = RectF(w * 0.22f, h * 0.08f, w * 0.78f, h * 0.92f)
            canvas.drawRoundRect(r, w * 0.28f, w * 0.28f, stroke)
            val r2 = RectF(w * 0.34f, h * 0.24f, w * 0.66f, h * 0.78f)
            canvas.drawRoundRect(r2, w * 0.16f, w * 0.16f, stroke)
        }

        "rama_hojas" -> {
            stroke.color = color
            stroke.strokeWidth = minOf(w, h) * 0.05f
            canvas.drawLine(w * 0.22f, h * 0.88f, w * 0.78f, h * 0.14f, stroke)
            val pts = listOf(0.32f to 0.72f, 0.48f to 0.54f, 0.64f to 0.34f)
            pts.forEach { (px, py) ->
                canvas.drawOval(RectF(w * (px - 0.18f), h * (py - 0.08f), w * px, h * (py + 0.04f)), fill)
                canvas.drawOval(RectF(w * px, h * (py - 0.12f), w * (px + 0.18f), h * py), fill)
            }
        }

        "sol_editorial" -> {
            val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.22f
            canvas.drawCircle(cx, cy, r, fill)
            stroke.color = color
            stroke.strokeWidth = r * 0.20f
            for (i in 0 until 12) {
                val ang = Math.toRadians(i * 30.0)
                val x1 = cx + (r * 1.35f * kotlin.math.cos(ang)).toFloat()
                val y1 = cy + (r * 1.35f * kotlin.math.sin(ang)).toFloat()
                val x2 = cx + (r * 1.95f * kotlin.math.cos(ang)).toFloat()
                val y2 = cy + (r * 1.95f * kotlin.math.sin(ang)).toFloat()
                canvas.drawLine(x1, y1, x2, y2, stroke)
            }
        }

        "luna_creciente" -> {
            val cx = w / 2f; val cy = h / 2f; val r = minOf(w, h) * 0.38f
            val p = AndroidPath().apply {
                addCircle(cx, cy, r, AndroidPath.Direction.CW)
            }
            val cut = AndroidPath().apply {
                addCircle(cx + r * 0.42f, cy - r * 0.18f, r * 0.82f, AndroidPath.Direction.CW)
            }
            p.op(cut, AndroidPath.Op.DIFFERENCE)
            canvas.drawPath(p, fill)
        }

        "destellos" -> {
            dibujaEstrella4(canvas, w * 0.36f, h * 0.40f, minOf(w, h) * 0.28f, color)
            dibujaEstrella4(canvas, w * 0.74f, h * 0.28f, minOf(w, h) * 0.16f, color)
            dibujaEstrella4(canvas, w * 0.66f, h * 0.72f, minOf(w, h) * 0.20f, color)
        }
    }
}

private fun dibujaEstrella4(canvas: AndroidCanvas, cx: Float, cy: Float, r: Float, color: Int) {
    val p = AndroidPath().apply {
        val m = r * 0.26f
        moveTo(cx, cy - r)
        lineTo(cx + m, cy - m)
        lineTo(cx + r, cy)
        lineTo(cx + m, cy + m)
        lineTo(cx, cy + r)
        lineTo(cx - m, cy + m)
        lineTo(cx - r, cy)
        lineTo(cx - m, cy - m)
        close()
    }
    canvas.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color })
}
