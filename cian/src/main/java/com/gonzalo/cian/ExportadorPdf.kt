package com.gonzalo.cian

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.gonzalo.familia.PortadasFamilia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * Exportador nativo a PDF de Altair (`android.graphics.pdf.PdfDocument`).
 * Respeta el `FormatoAlbum` elegido (Vertical 3:4, Horizontal 4:3 o Cuadrado 1:1),
 * descarga antes cualquier foto de Drive que falte en caché y dibuja papel, marcos,
 * fotos con recorte centrado, pegatinas vectoriales y textos con fidelidad 1:1.
 */
object ExportadorPdf {

    private fun archivoFotoParaExportar(ctx: Context, foto: CapaFoto): File? =
        DriveAltair.archivoLocalSiExiste(ctx, foto)
            ?: foto.famHash.takeIf { it.isNotBlank() }?.let { PortadasFamilia.archivo(ctx, it) }?.takeIf { it.isNotBlank() }?.let { File(it) }

    data class OpcionesPdf(
        val altaCalidad: Boolean = true, // true = escala 2x (impresión), false = escala 1x (ligero)
        val mostrarNumerosPagina: Boolean = true,
        val guardarCopiaEnDrive: Boolean = true,
    )

    data class ResultadoPdf(
        val archivo: File,
        val paginas: Int,
        val subidoADrive: Boolean,
    )

    suspend fun exportar(
        ctx: Context,
        album: Album,
        paginas: List<PaginaAlbum>,
        opciones: OpcionesPdf = OpcionesPdf(),
        onProgreso: (String) -> Unit = {},
    ): ResultadoPdf = withContext(Dispatchers.IO) {
        val escala = if (opciones.altaCalidad) 2 else 1
        val pageW = album.formato.pdfAnchoPt * escala
        val pageH = album.formato.pdfAltoPt * escala

        // 1. Asegurar que todas las fotos de Drive estén cacheadas en local antes de renderizar
        val totalFotos = paginas.sumOf { it.fotos.size }
        var bajadas = 0
        for (pag in paginas) {
            for (foto in pag.fotos) {
                if (DriveAltair.archivoLocalSiExiste(ctx, foto) == null && foto.driveId.isNotBlank()) {
                    onProgreso("Descargando fotos de Drive (${++bajadas}/$totalFotos)…")
                    DriveAltair.descargaFotoCache(ctx, foto.driveId, foto.miniaturaUrl)
                }
            }
        }

        // 2. Generar PDF página a página
        val doc = PdfDocument()
        try {
            paginas.forEachIndexed { idx, pag ->
                onProgreso("Maquetando página ${idx + 1} de ${paginas.size}…")
                val info = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                val pdfPage = doc.startPage(info)
                dibujaPaginaEnCanvas(
                    ctx = ctx,
                    canvas = pdfPage.canvas,
                    album = album,
                    pagina = pag,
                    numeroPagina = idx + 1,
                    totalPaginas = paginas.size,
                    w = pageW.toFloat(),
                    h = pageH.toFloat(),
                    mostrarNumero = opciones.mostrarNumerosPagina,
                )
                doc.finishPage(pdfPage)
            }

            val dir = File(ctx.filesDir, "pdfs").apply { mkdirs() }
            val slug = album.titulo.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { album.id }
            val salida = File(dir, "$slug.pdf")
            salida.outputStream().use { doc.writeTo(it) }

            var subido = false
            if (opciones.guardarCopiaEnDrive && DriveAltair.disponible(ctx)) {
                onProgreso("Guardando copia en Google Drive…")
                subido = runCatching { DriveAltair.subirPdfADrive(ctx, album, salida).isNotBlank() }.getOrDefault(false)
            }

            ResultadoPdf(salida, paginas.size, subido)
        } finally {
            doc.close()
        }
    }

    fun compartirPdf(ctx: Context, archivo: File, tituloAlbum: String) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.pdfs", archivo)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Álbum Altair: $tituloAlbum")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "Compartir PDF de $tituloAlbum"))
    }

    fun abrirPdf(ctx: Context, archivo: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.pdfs", archivo)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { ctx.startActivity(intent) }
    }

    internal fun dibujaPaginaEnCanvas(
        ctx: Context,
        canvas: Canvas,
        album: Album,
        pagina: PaginaAlbum,
        numeroPagina: Int,
        totalPaginas: Int,
        w: Float,
        h: Float,
        mostrarNumero: Boolean,
    ) {
        val fondo = pagina.fondo
        val bgColor = if (pagina.colorFondoPropio != 0L) pagina.colorFondoPropio.toInt() else fondo.colorFondo.toInt()
        val inkColor = fondo.colorTinta.toInt()
        val patColor = fondo.colorPatron.toInt()

        // Fondo de papel + patrón
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = bgColor
        canvas.drawRect(0f, 0f, w, h, paint)

        val patPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = patColor; strokeWidth = w * 0.002f }
        when (fondo.patron) {
            PatronPapel.CUADRICULA -> {
                val step = w * 0.045f
                var x = step; while (x < w) { canvas.drawLine(x, 0f, x, h, patPaint); x += step }
                var y = step; while (y < h) { canvas.drawLine(0f, y, w, y, patPaint); y += step }
            }
            PatronPapel.PUNTOS -> {
                val step = w * 0.045f
                var x = step; while (x < w) {
                    var y = step; while (y < h) { canvas.drawCircle(x, y, w * 0.003f, patPaint); y += step }
                    x += step
                }
            }
            PatronPapel.MARCO_EDITORIAL -> {
                patPaint.style = Paint.Style.STROKE
                patPaint.strokeWidth = w * 0.003f
                canvas.drawRect(w * 0.035f, h * 0.035f, w * 0.965f, h * 0.965f, patPaint)
            }
            else -> Unit
        }

        // Ornamentos de fondo según EspecialPagina
        when (pagina.disposicion.especial) {
            EspecialPagina.CARRETE_35MM -> {
                paint.color = 0xFF14181A.toInt()
                canvas.drawRect(w * 0.04f, h * 0.19f, w * 0.96f, h * 0.77f, paint)
                paint.color = 0xFFF3F5F2.toInt()
                var x = w * 0.06f
                while (x < w * 0.92f) {
                    canvas.drawRect(x, h * 0.205f, x + w * 0.025f, h * 0.228f, paint)
                    canvas.drawRect(x, h * 0.732f, x + w * 0.025f, h * 0.755f, paint)
                    x += w * 0.05f
                }
            }
            EspecialPagina.CARRETE_DOBLE -> {
                listOf(0.15f to 0.47f, 0.51f to 0.83f).forEach { (topF, botF) ->
                    paint.color = 0xFF14181A.toInt()
                    canvas.drawRect(w * 0.04f, h * topF, w * 0.96f, h * botF, paint)
                    paint.color = 0xFFF3F5F2.toInt()
                    var x = w * 0.06f
                    while (x < w * 0.92f) {
                        canvas.drawRect(x, h * (topF + 0.010f), x + w * 0.024f, h * (topF + 0.027f), paint)
                        canvas.drawRect(x, h * (botF - 0.027f), x + w * 0.024f, h * (botF - 0.010f), paint)
                        x += w * 0.05f
                    }
                }
            }
            EspecialPagina.POSTAL -> {
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkColor; alpha = 88; strokeWidth = w * 0.002f }
                canvas.drawLine(w * 0.07f, h * 0.64f, w * 0.93f, h * 0.64f, lp)
                canvas.drawLine(w * 0.56f, h * 0.67f, w * 0.56f, h * 0.92f, lp)
                lp.style = Paint.Style.STROKE
                lp.pathEffect = DashPathEffect(floatArrayOf(w * 0.01f, w * 0.008f), 0f)
                canvas.drawRect(w * 0.78f, h * 0.67f, w * 0.92f, h * 0.79f, lp)
                lp.pathEffect = null
                canvas.drawLine(w * 0.60f, h * 0.84f, w * 0.92f, h * 0.84f, lp)
                canvas.drawLine(w * 0.60f, h * 0.89f, w * 0.92f, h * 0.89f, lp)
            }
            EspecialPagina.PORTADA_REVISTA -> {
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkColor; strokeWidth = w * 0.004f }
                canvas.drawLine(w * 0.06f, h * 0.055f, w * 0.94f, h * 0.055f, lp)
                lp.strokeWidth = w * 0.0025f
                canvas.drawLine(w * 0.06f, h * 0.205f, w * 0.94f, h * 0.205f, lp)
            }
            EspecialPagina.PASAPORTE -> {
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkColor; alpha = 85; strokeWidth = w * 0.002f }
                canvas.drawLine(w * 0.08f, h * 0.12f, w * 0.92f, h * 0.12f, lp)
                lp.style = Paint.Style.STROKE
                lp.pathEffect = DashPathEffect(floatArrayOf(w * 0.01f, w * 0.008f), 0f)
                for (i in 0..2) {
                    val sx = w * (0.08f + i * 0.30f)
                    canvas.drawRect(sx, h * 0.63f, sx + w * 0.24f, h * 0.86f, lp)
                }
            }
            EspecialPagina.CUADERNO_CAMPO -> {
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkColor; alpha = 68; strokeWidth = w * 0.0018f }
                var y = h * 0.55f
                while (y <= h * 0.89f) {
                    canvas.drawLine(w * 0.07f, y, w * 0.93f, y, lp)
                    y += h * 0.055f
                }
            }
            EspecialPagina.TENDEDERO -> {
                val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = inkColor; alpha = 140; strokeWidth = w * 0.003f }
                canvas.drawLine(0f, h * 0.21f, w, h * 0.21f, lp)
            }
            EspecialPagina.MAPA_RUTA -> {
                val esDoble = pagina.disposicion == DisposicionPagina.MAPA_Y_DOS_FOTOS
                val mapRect = RectF(
                    w * 0.06f,
                    h * 0.13f,
                    w * 0.94f,
                    h * (if (esDoble) 0.52f else 0.86f),
                )
                dibujaMapaRutaAndroid(canvas, mapRect, pagina, album, inkColor)
            }
            EspecialPagina.NINGUNO -> Unit
        }

        // Fotos de los huecos de la disposición activa
        val huecos = pagina.disposicion.huecos
        huecos.forEachIndexed { idx, hRef ->
            val foto = pagina.fotos.firstOrNull { it.hueco == idx && it.x < 0f } ?: return@forEachIndexed
            val fx = hRef.x * w
            val fy = hRef.y * h
            val fw = hRef.ancho * w
            val fh = hRef.alto * h
            val rot = if (foto.rotacion != 0f) foto.rotacion else hRef.rotacion
            val marco = if (foto.marco.isNotBlank()) MarcoFoto.de(foto.marco) else pagina.marcoPorDefecto
            val filtro = filtroEfectivo(foto, album.filtroAlbum)

            val bmp = archivoFotoParaExportar(ctx, foto)?.let { decodificaConExif(it, fw.toInt(), fh.toInt()) }
            canvas.save()
            canvas.rotate(rot, fx + fw / 2f, fy + fh / 2f)
            dibujaFotoConMarco(
                canvas = canvas,
                bmp = bmp,
                rect = RectF(fx, fy, fx + fw, fy + fh),
                marco = marco,
                forma = foto.forma,
                filtro = filtro,
                selloFecha = foto.selloFechaTexto,
                inkColor = inkColor,
                encuadre = foto.encuadre,
            )
            canvas.restore()
            bmp?.recycle()
        }

        // Fotos libres si las hubiera (x >= 0f)
        pagina.fotos.filter { it.x >= 0f }.forEach { foto ->
            val fx = foto.x * w
            val fy = foto.y * h
            val fw = foto.ancho * w
            val fh = foto.alto * h
            val marco = if (foto.marco.isNotBlank()) MarcoFoto.de(foto.marco) else pagina.marcoPorDefecto
            val filtro = filtroEfectivo(foto, album.filtroAlbum)
            val bmp = archivoFotoParaExportar(ctx, foto)?.let { decodificaConExif(it, fw.toInt(), fh.toInt()) }
            canvas.save()
            canvas.rotate(foto.rotacion, fx + fw / 2f, fy + fh / 2f)
            dibujaFotoConMarco(
                canvas = canvas,
                bmp = bmp,
                rect = RectF(fx, fy, fx + fw, fy + fh),
                marco = marco,
                forma = foto.forma,
                filtro = filtro,
                selloFecha = foto.selloFechaTexto,
                inkColor = inkColor,
                encuadre = foto.encuadre,
            )
            canvas.restore()
            bmp?.recycle()
        }

        // Pinzas del tendedero y degradado inferior sobre foto
        if (pagina.disposicion.especial == EspecialPagina.TENDEDERO) {
            val pinW = w * 0.026f
            val pinH = h * 0.065f
            listOf(0.19f, 0.50f, 0.81f).forEach { cx ->
                paint.color = 0xFFC59B6D.toInt()
                canvas.drawRect(cx * w - pinW / 2f, h * 0.19f, cx * w + pinW / 2f, h * 0.19f + pinH, paint)
                paint.color = 0xFF8C6239.toInt()
                canvas.drawRect(cx * w - pinW / 2f, h * 0.215f, cx * w + pinW / 2f, h * 0.215f + pinH * 0.25f, paint)
            }
        }
        if (pagina.disposicion.posTitular == PosicionTitular.ABAJO_SOBRE_FOTO &&
            (pagina.titulo.isNotBlank() || pagina.pie.isNotBlank())
        ) {
            val scrim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, h * 0.68f, 0f, h, 0x000D1512, 0xCC0D1512.toInt(), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, h * 0.68f, w, h, scrim)
        }

        // Titular y pie según PosicionTitular
        val sobreFoto = pagina.disposicion.posTitular == PosicionTitular.ABAJO_SOBRE_FOTO
        val titularColor = if (sobreFoto) 0xFFF6F4EE.toInt() else inkColor
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = titularColor
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = if (pagina.disposicion == DisposicionPagina.TITULAR_CITA) w * 0.072f else w * 0.046f
        }
        val pp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = titularColor
            alpha = if (sobreFoto) 232 else 195
            typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            textSize = w * 0.028f
        }

        when (pagina.disposicion.posTitular) {
            PosicionTitular.CENTRO -> {
                tp.textAlign = Paint.Align.CENTER
                pp.textAlign = Paint.Align.CENTER
                if (pagina.titulo.isNotBlank()) canvas.drawText(pagina.titulo, w * 0.50f, h * 0.46f, tp)
                if (pagina.pie.isNotBlank()) canvas.drawText(pagina.pie, w * 0.50f, h * 0.54f, pp)
            }
            PosicionTitular.COLUMNA_DER -> {
                tp.textAlign = Paint.Align.LEFT
                pp.textAlign = Paint.Align.LEFT
                tp.textSize = w * 0.040f
                if (pagina.titulo.isNotBlank()) canvas.drawText(pagina.titulo, w * 0.61f, h * 0.16f, tp)
                if (pagina.pie.isNotBlank()) canvas.drawText(pagina.pie, w * 0.61f, h * 0.22f, pp)
            }
            PosicionTitular.POSTAL_DER -> {
                tp.textAlign = Paint.Align.LEFT
                pp.textAlign = Paint.Align.LEFT
                tp.textSize = w * 0.038f
                if (pagina.titulo.isNotBlank()) canvas.drawText(pagina.titulo, w * 0.07f, h * 0.72f, tp)
                if (pagina.pie.isNotBlank()) canvas.drawText(pagina.pie, w * 0.07f, h * 0.78f, pp)
            }
            PosicionTitular.ABAJO_CENTRO -> {
                tp.textAlign = Paint.Align.CENTER
                pp.textAlign = Paint.Align.CENTER
                if (pagina.titulo.isNotBlank()) canvas.drawText(pagina.titulo, w * 0.50f, h * 0.85f, tp)
                if (pagina.pie.isNotBlank()) canvas.drawText(pagina.pie, w * 0.50f, h * 0.90f, pp)
            }
            PosicionTitular.ABAJO_IZQ, PosicionTitular.ABAJO_SOBRE_FOTO -> {
                tp.textAlign = Paint.Align.LEFT
                pp.textAlign = Paint.Align.LEFT
                val ty = if (pagina.pie.isNotBlank()) h * 0.86f else h * 0.90f
                if (pagina.titulo.isNotBlank()) canvas.drawText(pagina.titulo, w * 0.07f, ty, tp)
                if (pagina.pie.isNotBlank()) canvas.drawText(pagina.pie, w * 0.07f, h * 0.91f, pp)
            }
            PosicionTitular.ARRIBA_CENTRO -> {
                tp.textAlign = Paint.Align.CENTER
                pp.textAlign = Paint.Align.CENTER
                if (pagina.titulo.isNotBlank()) canvas.drawText(pagina.titulo, w * 0.50f, h * 0.135f, tp)
                if (pagina.pie.isNotBlank()) canvas.drawText(pagina.pie, w * 0.50f, h * 0.92f, pp)
            }
            PosicionTitular.ARRIBA_IZQ -> {
                tp.textAlign = Paint.Align.LEFT
                pp.textAlign = Paint.Align.LEFT
                if (pagina.titulo.isNotBlank()) canvas.drawText(pagina.titulo, w * 0.07f, h * 0.095f, tp)
                if (pagina.pie.isNotBlank()) canvas.drawText(pagina.pie, w * 0.07f, h * 0.90f, pp)
            }
        }

        // Decoraciones / pegatinas vectoriales
        pagina.decoraciones.forEach { deco ->
            val asset = buscaAsset(deco.assetId)
            val dw = (asset.anchoBase / 400f) * w * deco.escala * deco.escalaX
            val dh = (asset.altoBase / 400f) * w * deco.escala * deco.escalaY
            val dx = deco.x * w - dw / 2f
            val dy = deco.y * h - dh / 2f
            canvas.save()
            canvas.translate(dx, dy)
            canvas.rotate(deco.rotacion, dw / 2f, dh / 2f)
            dibujaAssetEnCanvas(canvas, deco.assetId, dw, dh, deco.colorHex, deco.texto, ctx = ctx)
            canvas.restore()
        }

        // Capas de texto libre
        pagina.textos.forEach { ct ->
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (ct.colorHex != 0L) ct.colorHex.toInt() else inkColor
                textSize = (ct.tamanoSp / 360f) * w
                textAlign = Paint.Align.CENTER
                typeface = when (ct.estilo) {
                    EstiloTexto.GROTESCA -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    EstiloTexto.EDITORIAL -> Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                    EstiloTexto.CURSIVA -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                    EstiloTexto.MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
            }
            val cx = ct.x * w
            val cy = ct.y * h
            canvas.save()
            canvas.rotate(ct.rotacion, cx, cy)
            if (ct.fondoHex != 0L) {
                val tw = tp.measureText(ct.texto)
                val pad = tp.textSize * 0.4f
                val bgp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ct.fondoHex.toInt() }
                canvas.drawRect(cx - tw / 2f - pad, cy - tp.textSize - pad * 0.3f, cx + tw / 2f + pad, cy + pad * 0.5f, bgp)
            }
            canvas.drawText(ct.texto, cx, cy, tp)
            canvas.restore()
        }

        // Pie numérico discreto
        if (mostrarNumero) {
            val np = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColor; alpha = 120
                typeface = Typeface.MONOSPACE
                textSize = w * 0.020f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("ALTAIR · %02d/%02d".format(numeroPagina, totalPaginas), w * 0.94f, h * 0.965f, np)
        }
    }

    suspend fun exportarPaginaImagen(
        ctx: Context,
        album: Album,
        pagina: PaginaAlbum,
        numeroPagina: Int = 1,
        totalPaginas: Int = 1,
    ): File = withContext(Dispatchers.IO) {
        for (foto in pagina.fotos) {
            if (DriveAltair.archivoLocalSiExiste(ctx, foto) == null && foto.driveId.isNotBlank()) {
                DriveAltair.descargaFotoCache(ctx, foto.driveId, foto.miniaturaUrl)
            }
        }
        val escala = 2.5f
        val bmpW = (album.formato.pdfAnchoPt * escala).toInt().coerceAtLeast(100)
        val bmpH = (album.formato.pdfAltoPt * escala).toInt().coerceAtLeast(100)
        val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        dibujaPaginaEnCanvas(
            ctx = ctx,
            canvas = canvas,
            album = album,
            pagina = pagina,
            numeroPagina = numeroPagina,
            totalPaginas = totalPaginas,
            w = bmpW.toFloat(),
            h = bmpH.toFloat(),
            mostrarNumero = false,
        )
        val dir = File(ctx.filesDir, "laminas").apply { mkdirs() }
        val limpio = album.titulo.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "altair" }
        val outFile = File(dir, "${limpio}_p${numeroPagina}.png")
        outFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()
        outFile
    }

    fun compartirPaginaImagen(ctx: Context, archivo: File, titulo: String) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.pdfs", archivo)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, titulo)
            putExtra(Intent.EXTRA_TEXT, "$titulo · Lámina Altair")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Compartir lámina").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(chooser) }
    }

    private fun dibujaFotoConMarco(
        canvas: Canvas,
        bmp: Bitmap?,
        rect: RectF,
        marco: MarcoFoto,
        forma: FormaFoto = FormaFoto.RECTANGULO,
        filtro: FiltroFoto = FiltroFoto.ORIGINAL,
        selloFecha: String = "",
        inkColor: Int,
        encuadre: EncuadreFoto = EncuadreFoto(),
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val inner = when (marco) {
            MarcoFoto.PASPARTU -> {
                val pad = minOf(rect.width(), rect.height()) * 0.055f
                p.color = 0xFFF4EBD6.toInt()
                canvas.drawRect(rect, p)
                RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - pad)
            }
            MarcoFoto.POLAROID -> {
                val pad = minOf(rect.width(), rect.height()) * 0.05f
                val bottomPad = rect.height() * 0.17f
                p.color = 0xFFFAF8F2.toInt()
                canvas.drawRect(rect, p)
                val b = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x33152024; strokeWidth = 1.5f }
                canvas.drawRect(rect, b)
                RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - bottomPad)
            }
            MarcoFoto.FILM_35MM -> {
                val padY = rect.height() * 0.08f
                val padX = rect.width() * 0.03f
                p.color = 0xFF14181A.toInt()
                canvas.drawRect(rect, p)
                RectF(rect.left + padX, rect.top + padY, rect.right - padX, rect.bottom - padY)
            }
            MarcoFoto.BORDE_TINTA, MarcoFoto.SIN_MARCO -> rect
        }

        val clipPath = creaPathAndroid(forma, inner)
        canvas.save()
        canvas.clipPath(clipPath)
        if (bmp != null) {
            val src = calculaSrcRectEncuadre(bmp.width, bmp.height, inner.width(), inner.height(), encuadre)
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = colorFilterAndroid(filtro)
            }
            canvas.drawBitmap(bmp, src, inner, bmpPaint)
        } else {
            p.color = 0x221E6B75
            canvas.drawRect(inner, p)
        }

        if (selloFecha.isNotBlank()) {
            val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFF9E2C.toInt()
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textSize = (minOf(inner.width(), inner.height()) * 0.075f).coerceIn(8f, 22f)
                textAlign = Paint.Align.RIGHT
            }
            val padX = inner.width() * 0.045f
            val padY = inner.height() * 0.045f
            val tw = tp.measureText(selloFecha)
            val fm = tp.fontMetrics
            val boxW = tw + padX * 0.7f
            val boxH = (fm.descent - fm.ascent) + padY * 0.4f
            val rx = inner.right - padX * 0.5f
            val by = inner.bottom - padY * 0.5f
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66111315 }
            canvas.drawRoundRect(
                RectF(rx - boxW, by - boxH, rx + padX * 0.2f, by + padY * 0.1f),
                3f, 3f, bg,
            )
            canvas.drawText(selloFecha, rx - padX * 0.1f, by - fm.descent, tp)
        }
        canvas.restore()

        if (marco == MarcoFoto.BORDE_TINTA) {
            val b = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = inkColor
                strokeWidth = 3f
            }
            canvas.drawPath(creaPathAndroid(forma, rect), b)
        }
    }
}
