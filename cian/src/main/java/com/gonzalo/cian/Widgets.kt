package com.gonzalo.cian

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.gonzalo.familia.EstiloWidget
import com.gonzalo.familia.EstilosWidget
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.PreviasWidget
import com.gonzalo.familia.TonosWidget
import com.gonzalo.familia.nucleo.GoogleDrive
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Widgets de pantalla de inicio de Altair — idénticos al sistema editorial del resto de La Familia:
 *  - Los 4 estilos de acento (`Cabecera de color`, `Papel teñido`, `Marco de color`, `Todo acento` + `Como ahora`)
 *    compartidos con `familia/EstiloWidget.kt` y `EstiloWidgetActivity`.
 *  - Redimensionables en muchos tamaños (desde 2×1 / 2×2 hasta 4×4 / 5×4) con maquetación adaptativa.
 *  - Incluye `WFotosAlbum` para ver y recorrer directamente las fotos de dentro de un álbum desde el escritorio.
 */
enum class WTipo { SOLO_FOTO, FOTOS_ALBUM, PORTADA, ESTANTERIA, RECUERDO, MARCA, MARCA_PAPEL }

abstract class WBase(private val tipo: WTipo) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) =
        Widgets.pintar(ctx, tipo, ids, goAsync())

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: Bundle) =
        Widgets.pintar(ctx, tipo, intArrayOf(id), goAsync())

    override fun onDeleted(ctx: Context, ids: IntArray) = Widgets.olvidar(ctx, ids)

    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action == Widgets.ACCION) {
            val id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
            Widgets.accion(ctx, id, i.getStringExtra("op").orEmpty(), i.getIntExtra("arg", -1))
            Widgets.pintar(ctx, tipo, intArrayOf(id), goAsync())
        } else {
            super.onReceive(ctx, i)
        }
    }
}

class WSoloFoto : WBase(WTipo.SOLO_FOTO)
class WFotosAlbum : WBase(WTipo.FOTOS_ALBUM)
class WPortadaAlbum : WBase(WTipo.PORTADA)
class WEstanteria : WBase(WTipo.ESTANTERIA)
class WRecuerdo : WBase(WTipo.RECUERDO)
class WMarca : WBase(WTipo.MARCA)
class WMarcaPapel : WBase(WTipo.MARCA_PAPEL)

class ZonaWidget(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val toque: PendingIntent?,
    val desc: String = "",
) {
    fun vista(ctx: Context, ancho: Float, alto: Float, d: Float): RemoteViews {
        fun px(v: Float) = (max(0f, v) * d).roundToInt()
        val l = px(x)
        val t = px(y)
        val r = px(ancho - x - w)
        val b = px(alto - y - h)
        val v = RemoteViews(ctx.packageName, R.layout.w_zona)
        v.setViewPadding(R.id.w_hueco, l, t, r, b)
        toque?.let { v.setOnClickPendingIntent(R.id.w_toque, it) }
        if (desc.isNotEmpty()) v.setContentDescription(R.id.w_toque, desc)
        return v
    }
}

class PaginaWidget(val zonas: List<ZonaWidget>, val dibujo: HojaWidget.() -> Unit) {
    var sinFondo = false
    fun transparente() = apply { sinFondo = true }

    fun bitmap(
        ctx: Context,
        w: Float,
        h: Float,
        noche: Boolean,
        s: Float,
        estilo: EstiloWidget = EstiloWidget.COMO_AHORA,
    ): Bitmap {
        val e = if (sinFondo) EstiloWidget.COMO_AHORA else estilo
        val banda = if (e == EstiloWidget.CABECERA) {
            HojaWidget(ctx, w, h, noche, 0.05f, e, midiendo = true).apply { dibujo() }.bandaMedida()
        } else null
        return HojaWidget(
            ctx = ctx, w = w, h = h, noche = noche, s = s,
            estilo = e, banda = banda, nombreEnColor = sinFondo && estilo == EstiloWidget.ACENTO,
        ).apply {
            dibujo()
            if (!sinFondo) terminar()
        }.bm
    }
}

private val ES_W = Locale("es", "ES")

class HojaWidget(
    val ctx: Context,
    val w: Float,
    val h: Float,
    val noche: Boolean,
    s: Float,
    val estilo: EstiloWidget = EstiloWidget.COMO_AHORA,
    val midiendo: Boolean = false,
    val banda: RectF? = null,
    val nombreEnColor: Boolean = false,
) {
    val bm: Bitmap = Bitmap.createBitmap(max(1, (w * s).roundToInt()), max(1, (h * s).roundToInt()), Bitmap.Config.ARGB_8888)
    val c = Canvas(bm).apply { scale(bm.width / w, bm.height / h) }

    private val tonos = Skin.tonosPara(noche)
    private val papel0 = tonos.cPaper.toArgb()
    private val tinta0 = tonos.cInk.toArgb()
    private val gris0 = tonos.cMuted.toArgb()
    private val linea0 = tonos.cLine.toArgb()
    private val arena0 = tonos.cSand.toArgb()
    private val crudo0 = tonos.cCrudo.toArgb()
    private val acento0 = tonos.general.toInt()

    private val tonosEstilo = EstilosWidget.aplicar(estilo, noche, TonosWidget(papel0, tinta0, gris0, linea0, arena0, crudo0, acento0))
    val papel = tonosEstilo.papel
    val tinta = tonosEstilo.tinta
    val gris = tonosEstilo.gris
    val linea = tonosEstilo.linea
    val arena = tonosEstilo.arena
    val crudo = tonosEstilo.crudo
    val acento = tonosEstilo.bloque
    val acentoFoto = Skin.tonosPara(true).general.toInt()
    val radio = 22f

    private val letras = Widgets.letras(ctx)
    val fTitular: Typeface get() = letras.titular
    val fGrotesca: Typeface get() = letras.grotesca
    val fNegrita: Typeface get() = letras.negrita
    val fTexto: Typeface get() = letras.texto

    private val etiquetas = ArrayList<RectF>()
    val colorBanda: Int by lazy { EstilosWidget.colorBorde(TonosWidget(papel, tinta, gris, linea, arena, crudo, acento)) }
    val textoBanda: Int by lazy { EstilosWidget.sobre(colorBanda, papel, tinta) }
    val acentoNombre: Int by lazy {
        EstilosWidget.bloqueVisible(
            acento,
            if (noche) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(),
            if (noche) 0xFFFFFFFF.toInt() else 0xFF000000.toInt(),
            2.4,
        )
    }
    private var bandaPuesta = false

    fun fondo(color: Int = papel) {
        c.drawColor(color)
        pintaBanda()
    }

    fun terminar() {
        pintaMarco()
        val p = Path().apply {
            addRoundRect(RectF(0f, 0f, w, h), radio, radio, Path.Direction.CW)
            fillType = Path.FillType.INVERSE_WINDING
        }
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }

    private fun pintaBanda() {
        val b = banda ?: return
        if (bandaPuesta) return
        bandaPuesta = true
        c.drawRect(b, lleno(colorBanda))
    }

    private fun pintaMarco() {
        if (estilo != EstiloWidget.MARCO) return
        val m = 3f
        c.drawRoundRect(
            RectF(m, m, w - m, h - m),
            radio - m, radio - m,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = colorBanda
            },
        )
    }

    fun enBanda(y: Float, color: Int): Int =
        banda?.let { if (y < it.bottom && color in setOf(tinta, gris, acento, linea)) textoBanda else color } ?: color

    private fun apunta(l: Layout, x: Float, y: Float) {
        if (y > 32f || l.lineCount == 0) return
        etiquetas += RectF(x + l.getLineLeft(0), y, x + l.getLineRight(0), y + l.height)
    }

    fun bandaMedida(): RectF {
        if (etiquetas.isEmpty()) return RectF(0f, 0f, w, 7f)
        return RectF(0f, 0f, w, etiquetas.maxOf { it.bottom } + 7f)
    }

    fun reglaCabecera(x1: Float, y1: Float, x2: Float, y2: Float) {
        val b = banda
        if (b != null && y1 < b.bottom + 2f) return
        c.drawRect(x1, y1, x2, y2, lleno(linea))
    }

    fun lleno(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    fun tp(f: Typeface, size: Float, color: Int, track: Float = 0f) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = f
            textSize = size
            this.color = color
            letterSpacing = track
            textLocale = ES_W
        }

    fun capa(
        t: CharSequence,
        p: TextPaint,
        ancho: Float,
        lineas: Int = Int.MAX_VALUE,
        inter: Float = 1f,
        al: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): StaticLayout = StaticLayout.Builder.obtain(t, 0, t.length, p, max(1, ancho.toInt()))
        .setAlignment(al)
        .setMaxLines(lineas)
        .setEllipsize(TextUtils.TruncateAt.END)
        .setLineSpacing(0f, inter)
        .setIncludePad(false)
        .build()

    fun pon(l: Layout, x: Float, y: Float): Float {
        c.save()
        c.translate(x, y)
        l.draw(c)
        c.restore()
        return l.height.toFloat()
    }

    fun ante(
        t: String,
        x: Float,
        y: Float,
        ancho: Float,
        color: Int = acento,
        size: Float = 9f,
        al: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): Float {
        val l = capa(t.uppercase(ES_W), tp(fNegrita, size, enBanda(y, color), 0.14f), ancho, 1, 1f, al)
        if (midiendo) apunta(l, x, y)
        return pon(l, x, y)
    }

    fun titular(
        t: String,
        ancho: Float,
        alto: Float,
        maxS: Float,
        minS: Float,
        lineas: Int,
        color: Int = tinta,
        f: Typeface = fTitular,
    ): StaticLayout {
        var s = maxS
        while (true) {
            val p = tp(f, s, color, -0.01f)
            val l = capa(t, p, ancho, Int.MAX_VALUE, 0.96f)
            if (l.lineCount <= lineas && l.height <= alto) return l
            if (s <= minS) return capa(t, p, ancho, max(1, lineas), 0.96f)
            s = max(minS, s - max(0.5f, s * 0.08f))
        }
    }

    fun foto(
        img: Bitmap?,
        r: RectF,
        rad: Float = 8f,
        fallbackTexto: String = "ALTAIR",
        borde: Boolean = true,
        filtro: FiltroFoto = FiltroFoto.ORIGINAL,
    ) {
        if (img != null && img.width > 0 && img.height > 0) {
            val s = max(r.width() / img.width, r.height() / img.height)
            val m = Matrix().apply {
                setScale(s, s)
                postTranslate(r.left + (r.width() - img.width * s) / 2f, r.top + (r.height() - img.height * s) / 2f)
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                isDither = true
                shader = BitmapShader(img, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
                colorFilter = colorFilterAndroid(filtro)
            }
            c.drawRoundRect(r, rad, rad, p)
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    r.left, r.top, r.right, r.bottom,
                    0xFF2D7A62.toInt(), 0xFF16231D.toInt(),
                    Shader.TileMode.CLAMP,
                )
            }
            c.drawRoundRect(r, rad, rad, bg)
            val ini = fallbackTexto.trim().firstOrNull()?.uppercase() ?: "A"
            val l = capa(ini, tp(fGrotesca, min(r.width(), r.height()) * 0.38f, 0xFFF4EBD6.toInt()), r.width(), 1, 1f, Layout.Alignment.ALIGN_CENTER)
            pon(l, r.left, r.top + (r.height() - l.height) / 2f)
        }
        if (borde) {
            c.drawRoundRect(
                r, rad, rad,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 0.8f
                    color = 0x2A000000
                },
            )
        }
    }

    fun velo(top: Float, bottom: Float, de: Int, a: Int) {
        val p = Paint().apply { shader = LinearGradient(0f, top, 0f, bottom, intArrayOf(de, a), null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, top, w, bottom, p)
    }

    fun pastilla(texto: String, r: RectF, bg: Int, fg: Int, size: Float = 10f) {
        c.drawRoundRect(r, 6f, 6f, lleno(bg))
        val p = tp(fNegrita, size, fg, 0.06f)
        val tw = p.measureText(texto)
        val fm = p.fontMetrics
        c.drawText(texto, r.centerX() - tw / 2f, r.centerY() - (fm.ascent + fm.descent) / 2f, p)
    }

    fun bloqueMarca(): Pair<Int, Int> = when (estilo) {
        EstiloWidget.ACENTO -> papel to tinta
        EstiloWidget.TENIDO -> EstilosWidget.mezcla(tinta, acento, if (noche) 0.30f else 0.35f) to papel
        else -> tinta to papel
    }
}

object Widgets {
    const val ACCION = "com.gonzalo.cian.W_ACCION"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class LetrasW(val titular: Typeface, val grotesca: Typeface, val negrita: Typeface, val texto: Typeface)
    private var cacheLetras: LetrasW? = null

    fun letras(ctx: Context): LetrasW = cacheLetras ?: LetrasW(
        titular = runCatching { ResourcesCompat.getFont(ctx, R.font.display_semibold) }.getOrNull() ?: Typeface.SERIF,
        grotesca = runCatching { ResourcesCompat.getFont(ctx, R.font.bricolage) }.getOrNull() ?: Typeface.DEFAULT_BOLD,
        negrita = runCatching { ResourcesCompat.getFont(ctx, R.font.body_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD,
        texto = runCatching { ResourcesCompat.getFont(ctx, R.font.body_regular) }.getOrNull() ?: Typeface.SANS_SERIF,
    ).also { cacheLetras = it }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("altair_widgets", Context.MODE_PRIVATE)

    fun fijoDe(ctx: Context, id: Int): String? = prefs(ctx).getString("fijo_$id", null)?.takeIf { it.isNotBlank() }
    fun ponFijo(ctx: Context, id: Int, albumId: String?) {
        val ed = prefs(ctx).edit()
        if (albumId.isNullOrBlank()) ed.remove("fijo_$id") else ed.putString("fijo_$id", albumId)
        ed.remove("idx_$id")
        ed.apply()
    }

    private fun indiceDe(ctx: Context, id: Int): Int = prefs(ctx).getInt("idx_$id", 0)
    private fun ponIndice(ctx: Context, id: Int, idx: Int) {
        prefs(ctx).edit().putInt("idx_$id", idx.coerceAtLeast(0)).apply()
    }

    fun olvidar(ctx: Context, ids: IntArray) {
        EstilosWidget.olvidar(ctx, ids)
        val ed = prefs(ctx).edit()
        ids.forEach { id -> ed.remove("fijo_$id"); ed.remove("idx_$id") }
        ed.apply()
    }

    fun tipoDe(ctx: Context, id: Int): WTipo {
        val cn = AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id)?.provider?.className.orEmpty()
        return when {
            cn.endsWith("WSoloFoto") -> WTipo.SOLO_FOTO
            cn.endsWith("WFotosAlbum") -> WTipo.FOTOS_ALBUM
            cn.endsWith("WPortadaAlbum") -> WTipo.PORTADA
            cn.endsWith("WEstanteria") -> WTipo.ESTANTERIA
            cn.endsWith("WRecuerdo") -> WTipo.RECUERDO
            cn.endsWith("WMarcaPapel") -> WTipo.MARCA_PAPEL
            cn.endsWith("WMarca") -> WTipo.MARCA
            else -> WTipo.FOTOS_ALBUM
        }
    }

    internal fun claseDe(tipo: WTipo): Class<out WBase> = when (tipo) {
        WTipo.SOLO_FOTO -> WSoloFoto::class.java
        WTipo.FOTOS_ALBUM -> WFotosAlbum::class.java
        WTipo.PORTADA -> WPortadaAlbum::class.java
        WTipo.ESTANTERIA -> WEstanteria::class.java
        WTipo.RECUERDO -> WRecuerdo::class.java
        WTipo.MARCA -> WMarca::class.java
        WTipo.MARCA_PAPEL -> WMarcaPapel::class.java
    }

    fun accion(ctx: Context, id: Int, op: String, arg: Int) {
        val cur = indiceDe(ctx, id)
        when (op) {
            "sig" -> ponIndice(ctx, id, cur + 1)
            "ant" -> ponIndice(ctx, id, if (cur <= 0) 9999 else cur - 1)
            "ir" -> if (arg >= 0) ponIndice(ctx, id, arg)
            "otro" -> ponIndice(ctx, id, cur + 1)
        }
    }

    fun refrescarTodos(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        WTipo.entries.forEach { tipo ->
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, claseDe(tipo)))
            if (ids.isNotEmpty()) pintar(ctx, tipo, ids, null)
        }
    }

    fun repintar(ctx: Context, id: Int) {
        pintar(ctx, tipoDe(ctx, id), intArrayOf(id), null)
    }

    fun preparar(ctx: Context) {
        LaFamilia.inicia(ctx)
        Skin.cargar(ctx)
        TemaAtrio.cargarGuardado(ctx)
    }

    /** Recoge todas las fotos reales de un álbum (páginas + bandeja, sin duplicar). */
    internal fun fotosDeAlbum(album: Album, paginas: List<PaginaAlbum>): List<CapaFoto> {
        val vistos = HashSet<String>()
        val out = ArrayList<CapaFoto>()
        fun agrega(f: CapaFoto) {
            val k = when {
                f.driveId.isNotBlank() -> "gd:${f.driveId}"
                f.rutaLocal.isNotBlank() -> "loc:${f.rutaLocal}"
                f.famHash.isNotBlank() -> "fam:${f.famHash}"
                else -> ""
            }
            if (k.isNotBlank() && vistos.add(k)) out += f
        }
        paginas.forEach { p -> p.fotos.forEach(::agrega) }
        album.fotosBandeja.forEach(::agrega)
        return out
    }

    private suspend fun cargarBitmapFoto(
        ctx: Context,
        foto: CapaFoto?,
        maxPx: Int = 1280,
        preferirHd: Boolean = true,
    ): Bitmap? {
        if (foto == null) return null
        var archivo = DriveAltair.archivoLocalSiExiste(ctx, foto)
        if (archivo == null && foto.driveId.isNotBlank() && DriveAltair.disponible(ctx)) {
            if (preferirHd) {
                archivo = DriveAltair.descargaFotoCache(ctx, foto.driveId, foto.miniaturaUrl)
            }
            if (archivo == null) {
                archivo = CacheMiniaturasDrive.miniaturaLocal(ctx, foto.driveId) ?: run {
                    val tok = DriveAltair.tokenValido(ctx)
                    if (tok.isNotBlank()) {
                        CacheMiniaturasDrive.cachearMiniatura(
                            ctx,
                            GoogleDrive.Archivo(foto.driveId, foto.nombreArchivo.ifBlank { "f.jpg" }, false, miniatura = foto.miniaturaUrl),
                            tok,
                        )
                    } else null
                }
            }
        } else if (archivo == null && foto.driveId.isNotBlank()) {
            archivo = CacheMiniaturasDrive.miniaturaLocal(ctx, foto.driveId)
        }
        if (archivo == null && foto.famHash.isNotBlank()) {
            val pFam = com.gonzalo.familia.PortadasFamilia.archivo(ctx, foto.famHash)
            if (pFam.isNotBlank()) archivo = File(pFam)
        }
        if (archivo == null || !archivo.exists()) return null
        return decodificaConExif(archivo, maxPx, maxPx)
    }

    private suspend fun cargarBitmapPortada(ctx: Context, album: Album, maxPx: Int = 1280, preferirHd: Boolean = true): Bitmap? {
        if (album.portadaLocal.isNotBlank() || album.portadaDriveId.isNotBlank() || album.portadaFam.isNotBlank()) {
            cargarBitmapFoto(
                ctx,
                CapaFoto(driveId = album.portadaDriveId, rutaLocal = album.portadaLocal, famHash = album.portadaFam),
                maxPx,
                preferirHd,
            )?.let { return it }
        }
        val primera = fotosDeAlbum(album, RepositorioAltair.paginasDe(album.id)).firstOrNull()
        return cargarBitmapFoto(ctx, primera, maxPx, preferirHd)
    }

    /** Claro, oscuro o null (= como el sistema, con ambos bitmaps). */
    internal fun nocheFija(): Boolean? = when (Modo.eleccion) {
        1 -> false
        2 -> true
        else -> null
    }

    /** Píxeles por dp: densidad real de la pantalla sin superar el límite de memoria de RemoteViews. */
    internal fun escala(ctx: Context, w: Float, h: Float, copias: Int): Float {
        val d = ctx.resources.displayMetrics.density.coerceAtLeast(1f)
        val tope = if (copias == 2) 1_400_000f else 2_200_000f
        return min(d, kotlin.math.sqrt(tope / (w * h).coerceAtLeast(1f)))
    }

    private fun tamanoDp(ctx: Context, mgr: AppWidgetManager, id: Int, tipo: WTipo): Pair<Float, Float> {
        val opt = mgr.getAppWidgetOptions(id)
        val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val w = opt.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = opt.getInt(if (land) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        if (w > 40 && h > 40) return w.toFloat() to h.toFloat()
        return when (tipo) {
            WTipo.SOLO_FOTO -> 240f to 240f
            WTipo.FOTOS_ALBUM -> 320f to 250f
            WTipo.PORTADA -> 240f to 240f
            WTipo.ESTANTERIA -> 320f to 165f
            WTipo.RECUERDO -> 320f to 165f
            WTipo.MARCA, WTipo.MARCA_PAPEL -> 280f to 80f
        }
    }

    private fun piAbrirApp(ctx: Context, req: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun piAbrirAlbum(ctx: Context, albumId: String, lector: Boolean, req: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(if (lector) "abrir_lector" else "abrir_album", albumId)
        }
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun piAccion(ctx: Context, tipo: WTipo, id: Int, op: String, arg: Int = -1, req: Int): PendingIntent {
        val i = Intent(ctx, claseDe(tipo)).apply {
            action = ACCION
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putExtra("op", op)
            putExtra("arg", arg)
        }
        return PendingIntent.getBroadcast(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    suspend fun previas(ctx: Context, id: Int): PreviasWidget = withContext(Dispatchers.IO) {
        preparar(ctx)
        val mgr = AppWidgetManager.getInstance(ctx)
        val tipo = tipoDe(ctx, id)
        val (w, h) = tamanoDp(ctx, mgr, id, tipo)
        val pagina = construirPagina(ctx, tipo, id, w, h)
        val s = escala(ctx, w, h, 1)
        PreviasWidget(w, h, pagina.sinFondo) { estilo, noche ->
            pagina.bitmap(ctx, w, h, noche, s, estilo)
        }
    }

    suspend fun previaParaTipo(ctx: Context, tipo: WTipo): PreviasWidget = withContext(Dispatchers.IO) {
        preparar(ctx)
        val mgr = AppWidgetManager.getInstance(ctx)
        val (w, h) = tamanoDp(ctx, mgr, -1, tipo)
        val pagina = construirPagina(ctx, tipo, -1, w, h)
        val s = escala(ctx, w, h, 1)
        PreviasWidget(w, h, pagina.sinFondo) { estilo, noche ->
            pagina.bitmap(ctx, w, h, noche, s, estilo)
        }
    }

    fun pintar(ctx: Context, tipo: WTipo, ids: IntArray, pending: BroadcastReceiver.PendingResult?) {
        scope.launch {
            try {
                preparar(ctx)
                val mgr = AppWidgetManager.getInstance(ctx)
                val d = ctx.resources.displayMetrics.density.coerceAtLeast(1f)
                for (id in ids) {
                    val (w, h) = tamanoDp(ctx, mgr, id, tipo)
                    val estilo = EstilosWidget.de(ctx, id)
                    val pagina = construirPagina(ctx, tipo, id, w, h)
                    val rv = RemoteViews(ctx.packageName, R.layout.w_marco)
                    when (val fija = nocheFija()) {
                        null -> {
                            val s = escala(ctx, w, h, 2)
                            rv.setImageViewBitmap(R.id.w_dia, pagina.bitmap(ctx, w, h, noche = false, s = s, estilo = estilo))
                            rv.setImageViewBitmap(R.id.w_noche, pagina.bitmap(ctx, w, h, noche = true, s = s, estilo = estilo))
                        }
                        else -> {
                            val s = escala(ctx, w, h, 1)
                            rv.setImageViewBitmap(R.id.w_img, pagina.bitmap(ctx, w, h, noche = fija, s = s, estilo = estilo))
                        }
                    }
                    rv.removeAllViews(R.id.w_zonas)
                    pagina.zonas.forEach { z -> rv.addView(R.id.w_zonas, z.vista(ctx, w, h, d)) }
                    mgr.updateAppWidget(id, rv)
                }
            } catch (_: Throwable) {
            } finally {
                pending?.finish()
            }
        }
    }

    private suspend fun construirPagina(ctx: Context, tipo: WTipo, id: Int, w: Float, h: Float): PaginaWidget = when (tipo) {
        WTipo.SOLO_FOTO -> widgetSoloFoto(ctx, id, w, h)
        WTipo.FOTOS_ALBUM -> widgetFotosAlbum(ctx, id, w, h)
        WTipo.PORTADA -> widgetPortada(ctx, id, w, h)
        WTipo.ESTANTERIA -> widgetEstanteria(ctx, id, w, h)
        WTipo.RECUERDO -> widgetRecuerdo(ctx, id, w, h)
        WTipo.MARCA -> widgetMarca(ctx, id, w, h)
        WTipo.MARCA_PAPEL -> widgetMarcaPapel(ctx, id, w, h)
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // 0. SOLO FOTO (solo la foto a sangre, con marco de color o con barra superior)
    // ─────────────────────────────────────────────────────────────────────────────
    private suspend fun widgetSoloFoto(ctx: Context, id: Int, w: Float, h: Float): PaginaWidget {
        val albumes = RepositorioAltair.albumes()
        val album = fijoDe(ctx, id)?.let { RepositorioAltair.album(it) } ?: albumes.firstOrNull()
        if (album == null) {
            return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, piAbrirApp(ctx, id * 70)))) {
                fondo()
                ante("ALTAIR", 14f, 12f, w - 28f)
                pon(titular("Añade un álbum para ver su foto aquí", w - 28f, h - 42f, 16f, 11f, 3), 14f, 36f)
            }
        }
        val paginas = RepositorioAltair.paginasDe(album.id)
        val fotos = fotosDeAlbum(album, paginas)
        val total = fotos.size
        val idx = if (total > 0) ((indiceDe(ctx, id) % total) + total) % total else 0
        val fotoAct = fotos.getOrNull(idx)
        val bmp = if (fotoAct != null) {
            cargarBitmapFoto(ctx, fotoAct, maxPx = 1400, preferirHd = true)
        } else {
            cargarBitmapPortada(ctx, album, maxPx = 1400, preferirHd = true)
        }
        val filtroAct = fotoAct?.let { filtroEfectivo(it, album.filtroAlbum) } ?: album.filtroAlbum
        val piAbrir = piAbrirAlbum(ctx, album.id, lector = true, req = id * 70 + 1)

        return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, piAbrir, album.titulo))) {
            fondo()
            when (estilo) {
                EstiloWidget.CABECERA -> {
                    val barH = 26f
                    c.drawRect(0f, 0f, w, barH, lleno(colorBanda))
                    val tit = capa(album.titulo.uppercase(ES_W), tp(fNegrita, 9.5f, textoBanda, 0.14f), w - 24f, 1)
                    pon(tit, 12f, (barH - tit.height) / 2f)
                    foto(bmp, RectF(0f, barH, w, h), rad = 0f, fallbackTexto = album.titulo, borde = false, filtro = filtroAct)
                }
                EstiloWidget.TENIDO, EstiloWidget.ACENTO -> {
                    val m = 7f
                    foto(bmp, RectF(m, m, w - m, h - m), rad = (radio - m).coerceAtLeast(8f), fallbackTexto = album.titulo, borde = false, filtro = filtroAct)
                }
                else -> {
                    // COMO_AHORA (solo la foto a sangre) y MARCO (solo la foto con el borde grueso del acento encima en terminar())
                    foto(bmp, RectF(0f, 0f, w, h), rad = 0f, fallbackTexto = album.titulo, borde = false, filtro = filtroAct)
                }
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // 1. FOTOS DEL ÁLBUM (visor interactivo directo de las fotos de dentro del álbum)
    // ─────────────────────────────────────────────────────────────────────────────
    private suspend fun widgetFotosAlbum(ctx: Context, id: Int, w: Float, h: Float): PaginaWidget {
        val albumes = RepositorioAltair.albumes()
        val album = fijoDe(ctx, id)?.let { RepositorioAltair.album(it) } ?: albumes.firstOrNull()
        if (album == null) {
            return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, piAbrirApp(ctx, id * 100)))) {
                fondo()
                ante("ALTAIR · FOTOS", 14f, 12f, w - 28f)
                val t = titular("Crea tu primer álbum para ver tus fotos aquí", w - 28f, h - 42f, 16f, 11f, 3)
                pon(t, 14f, 34f)
            }
        }

        val paginas = RepositorioAltair.paginasDe(album.id)
        val fotos = fotosDeAlbum(album, paginas)
        val total = fotos.size
        val idx = if (total > 0) ((indiceDe(ctx, id) % total) + total) % total else 0
        val fotoAct = fotos.getOrNull(idx)
        val bmpAct = cargarBitmapFoto(ctx, fotoAct, maxPx = 1400, preferirHd = true)
        val filtroAct = fotoAct?.let { filtroEfectivo(it, album.filtroAlbum) } ?: album.filtroAlbum

        val esGrande = h >= 210f && w >= 210f && total > 1
        val esCompacto = h < 130f || w < 165f
        val thumbCount = if (esGrande) min(total, if (w >= 310f) 5 else 4) else 0
        val thumbStart = if (thumbCount > 0) (idx / thumbCount) * thumbCount else 0
        val thumbs = if (thumbCount > 0) {
            (0 until thumbCount).mapNotNull { k ->
                val realIdx = (thumbStart + k) % total
                realIdx to cargarBitmapFoto(ctx, fotos[realIdx], maxPx = 360, preferirHd = false)
            }
        } else emptyList()

        val zonas = ArrayList<ZonaWidget>()
        val pad = 12f
        val topBarH = if (esCompacto) 22f else 28f

        if (esCompacto) {
            zonas += ZonaWidget(0f, 0f, w * 0.65f, h, piAbrirAlbum(ctx, album.id, lector = true, req = id * 100 + 1), "Abrir álbum")
            if (total > 1) {
                zonas += ZonaWidget(w * 0.65f, 0f, w * 0.35f, h, piAccion(ctx, WTipo.FOTOS_ALBUM, id, "sig", req = id * 100 + 2), "Siguiente foto")
            }
        } else {
            val stripH = if (esGrande) 48f else 0f
            val footerH = 26f
            val fotoTop = topBarH + 4f
            val fotoBot = (h - pad - stripH - footerH - (if (esGrande) 6f else 0f)).coerceAtLeast(fotoTop + 40f)

            // Tocar la foto principal abre el álbum en modo libro
            zonas += ZonaWidget(pad, fotoTop, w - pad * 2f, fotoBot - fotoTop, piAbrirAlbum(ctx, album.id, lector = true, req = id * 100 + 1), "Ver álbum")
            // Flechas ‹ y › en el pie junto al título
            if (total > 1) {
                val btnW = 34f
                val yBtn = fotoBot + 2f
                zonas += ZonaWidget(w - pad - btnW * 2f - 4f, yBtn, btnW, footerH, piAccion(ctx, WTipo.FOTOS_ALBUM, id, "ant", req = id * 100 + 2), "Foto anterior")
                zonas += ZonaWidget(w - pad - btnW, yBtn, btnW, footerH, piAccion(ctx, WTipo.FOTOS_ALBUM, id, "sig", req = id * 100 + 3), "Foto siguiente")
            }
            // Miniaturas tocables en tamaño grande
            if (esGrande && thumbs.isNotEmpty()) {
                val gap = 5f
                val tw = (w - pad * 2f - gap * (thumbs.size - 1)) / thumbs.size
                val ty = h - pad - stripH
                thumbs.forEachIndexed { i, (realIdx, _) ->
                    val tx = pad + i * (tw + gap)
                    zonas += ZonaWidget(tx, ty, tw, stripH, piAccion(ctx, WTipo.FOTOS_ALBUM, id, "ir", arg = realIdx, req = id * 100 + 10 + i), "Foto ${realIdx + 1}")
                }
            }
        }

        return PaginaWidget(zonas) {
            fondo()
            if (esCompacto) {
                foto(bmpAct, RectF(0f, 0f, w, h), rad = 0f, fallbackTexto = album.titulo, borde = false, filtro = filtroAct)
                velo(h * 0.45f, h, 0x00000000, 0xCC0D1411.toInt())
                val t = titular(album.titulo, w - 18f, 28f, 13f, 9.5f, 1, 0xFFF4EBD6.toInt())
                pon(t, 10f, h - t.height - 8f)
                if (total > 0) {
                    val badge = "${idx + 1}/$total ›"
                    pastilla(badge, RectF(w - 50f, 8f, w - 8f, 24f), 0xB80D1411.toInt(), 0xFFF4EBD6.toInt(), 8.5f)
                }
            } else {
                ante(album.titulo, pad, 10f, w - pad * 2f - 54f, acento, 9.5f)
                if (total > 0) {
                    ante("${idx + 1}/$total", w - pad - 54f, 10f, 54f, gris, 9.5f, Layout.Alignment.ALIGN_OPPOSITE)
                }
                reglaCabecera(pad, topBarH, w - pad, topBarH + 0.8f)

                val stripH = if (esGrande) 48f else 0f
                val footerH = 24f
                val fotoTop = topBarH + 6f
                val fotoBot = (h - pad - stripH - footerH - (if (esGrande) 8f else 2f)).coerceAtLeast(fotoTop + 44f)
                foto(bmpAct, RectF(pad, fotoTop, w - pad, fotoBot), rad = 8f, fallbackTexto = album.titulo, filtro = filtroAct)

                val yPie = fotoBot + 5f
                val meta = buildString {
                    if (fotoAct?.fechaExifMs != null && fotoAct.fechaExifMs > 0L) append(formatearFechaLegible(fotoAct.fechaExifMs))
                    else if (album.fechaTexto.isNotBlank()) append(album.fechaTexto)
                    if (album.lugar.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(album.lugar)
                    }
                    if (isEmpty()) append("${paginas.size} páginas")
                }
                val pieL = capa(meta, tp(fTexto, 10.5f, gris), w - pad * 2f - if (total > 1) 74f else 0f, 1)
                pon(pieL, pad, yPie + (footerH - pieL.height) / 2f)

                if (total > 1) {
                    val btnW = 30f
                    pastilla("‹", RectF(w - pad - btnW * 2f - 4f, yPie + 1f, w - pad - btnW - 4f, yPie + footerH - 1f), crudo, tinta, 12f)
                    pastilla("›", RectF(w - pad - btnW, yPie + 1f, w - pad, yPie + footerH - 1f), acento, EstilosWidget.sobre(acento, papel, tinta), 12f)
                }

                if (esGrande && thumbs.isNotEmpty()) {
                    val gap = 5f
                    val tw = (w - pad * 2f - gap * (thumbs.size - 1)) / thumbs.size
                    val ty = h - pad - stripH
                    thumbs.forEachIndexed { i, (realIdx, bmp) ->
                        val r = RectF(pad + i * (tw + gap), ty, pad + i * (tw + gap) + tw, ty + stripH)
                        val flThumb = filtroEfectivo(fotos[realIdx], album.filtroAlbum)
                        foto(bmp, r, rad = 5f, fallbackTexto = "${realIdx + 1}", borde = false, filtro = flThumb)
                        if (realIdx == idx) {
                            c.drawRoundRect(
                                r, 5f, 5f,
                                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    style = Paint.Style.STROKE
                                    strokeWidth = 2.4f
                                    color = acento
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // 2. PORTADA DE ÁLBUM
    // ─────────────────────────────────────────────────────────────────────────────
    private suspend fun widgetPortada(ctx: Context, id: Int, w: Float, h: Float): PaginaWidget {
        val albumes = RepositorioAltair.albumes()
        val album = fijoDe(ctx, id)?.let { RepositorioAltair.album(it) } ?: albumes.firstOrNull()
        if (album == null) {
            return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, piAbrirApp(ctx, id * 200)))) {
                fondo()
                ante("ALTAIR · PORTADA", 14f, 12f, w - 28f)
                pon(titular("Sin álbumes todavía", w - 28f, h - 40f, 18f, 12f, 2), 14f, 36f)
            }
        }
        val bmp = cargarBitmapPortada(ctx, album, maxPx = 1400, preferirHd = true)
        val pags = RepositorioAltair.paginasDe(album.id).size
        val pi = piAbrirAlbum(ctx, album.id, lector = false, req = id * 200 + 1)

        return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, pi, album.titulo))) {
            fondo()
            val pad = 12f
            val esAncho = w > h * 1.35f && w >= 220f
            if (esAncho) {
                val imgW = (h - pad * 2f) * 0.78f
                foto(bmp, RectF(pad, pad, pad + imgW, h - pad), rad = 8f, fallbackTexto = album.titulo, filtro = album.filtroAlbum)
                val tx = pad + imgW + 12f
                val tw = (w - tx - pad).coerceAtLeast(40f)
                ante(album.tipo.nombre, tx, pad + 2f, tw, acento, 9f)
                val t = titular(album.titulo, tw, h - pad * 2f - 36f, 20f, 12f, 3)
                pon(t, tx, pad + 18f)
                val sub = listOf(album.lugar, album.fechaTexto, "$pags págs").filter { it.isNotBlank() }.joinToString(" · ")
                pon(capa(sub, tp(fTexto, 10f, gris), tw, 1), tx, h - pad - 14f)
            } else {
                val topH = 26f
                ante("ALTAIR · ${album.tipo.nombre}", pad, 10f, w - pad * 2f, acento, 9f)
                reglaCabecera(pad, topH, w - pad, topH + 0.8f)
                val rImg = RectF(pad, topH + 6f, w - pad, h - pad)
                foto(bmp, rImg, rad = 8f, fallbackTexto = album.titulo, filtro = album.filtroAlbum)
                velo(rImg.top + rImg.height() * 0.42f, rImg.bottom, 0x00000000, 0xD90D1411.toInt())
                val t = titular(album.titulo, rImg.width() - 18f, rImg.height() * 0.40f, 20f, 11f, 2, 0xFFF4EBD6.toInt())
                val sub = listOf(album.lugar, album.fechaTexto, "$pags págs").filter { it.isNotBlank() }.joinToString(" · ")
                val subL = capa(sub.uppercase(ES_W), tp(fNegrita, 8.5f, 0xCCEDF2EE.toInt(), 0.1f), rImg.width() - 18f, 1)
                pon(subL, rImg.left + 9f, rImg.bottom - subL.height - 8f)
                pon(t, rImg.left + 9f, rImg.bottom - subL.height - t.height - 11f)
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // 3. ESTANTERÍA DE ÁLBUMES
    // ─────────────────────────────────────────────────────────────────────────────
    private suspend fun widgetEstanteria(ctx: Context, id: Int, w: Float, h: Float): PaginaWidget {
        val albumes = RepositorioAltair.albumes()
        if (albumes.isEmpty()) {
            return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, piAbrirApp(ctx, id * 300)))) {
                fondo()
                ante("MIS ÁLBUMES", 14f, 12f, w - 28f)
                pon(titular("Añade tu primer álbum en Altair", w - 28f, h - 40f, 16f, 11f, 2), 14f, 34f)
            }
        }
        val pad = 12f
        val topH = 26f
        val cols = when {
            w >= 310f -> 4
            w >= 210f -> 3
            else -> 2
        }
        val rows = if (h >= 220f) 2 else 1
        val visibles = albumes.take(cols * rows)
        val portadas = visibles.map { it to cargarBitmapPortada(ctx, it, maxPx = 540, preferirHd = false) }

        val gapX = 8f
        val gapY = 8f
        val areaW = w - pad * 2f
        val areaH = (h - topH - pad - 6f).coerceAtLeast(40f)
        val cellW = (areaW - gapX * (cols - 1)) / cols
        val cellH = (areaH - gapY * (rows - 1)) / rows

        val zonas = portadas.mapIndexed { i, (alb, _) ->
            val col = i % cols
            val row = i / cols
            val cx = pad + col * (cellW + gapX)
            val cy = topH + 6f + row * (cellH + gapY)
            ZonaWidget(cx, cy, cellW, cellH, piAbrirAlbum(ctx, alb.id, lector = false, req = id * 300 + i), alb.titulo)
        }

        return PaginaWidget(zonas) {
            fondo()
            ante("MIS ÁLBUMES", pad, 10f, w - pad * 2f - 48f, acento, 9f)
            ante("${albumes.size}", w - pad - 44f, 10f, 44f, gris, 9f, Layout.Alignment.ALIGN_OPPOSITE)
            reglaCabecera(pad, topH, w - pad, topH + 0.8f)

            portadas.forEachIndexed { i, (alb, bmp) ->
                val col = i % cols
                val row = i / cols
                val cx = pad + col * (cellW + gapX)
                val cy = topH + 6f + row * (cellH + gapY)
                val titH = 16f
                val rImg = RectF(cx, cy, cx + cellW, (cy + cellH - titH).coerceAtLeast(cy + 24f))
                foto(bmp, rImg, rad = 6f, fallbackTexto = alb.titulo, filtro = alb.filtroAlbum)
                val t = capa(alb.titulo, tp(fNegrita, 9.5f, tinta), cellW, 1)
                pon(t, cx, rImg.bottom + 3f)
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // 4. RECUERDO DEL DÍA
    // ─────────────────────────────────────────────────────────────────────────────
    private suspend fun widgetRecuerdo(ctx: Context, id: Int, w: Float, h: Float): PaginaWidget {
        val albumes = RepositorioAltair.albumes()
        val pares = albumes.flatMap { alb ->
            fotosDeAlbum(alb, RepositorioAltair.paginasDe(alb.id)).map { alb to it }
        }
        if (pares.isEmpty()) {
            return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, piAbrirApp(ctx, id * 400)))) {
                fondo()
                ante("RECUERDO DEL DÍA", 14f, 12f, w - 28f)
                pon(titular("Añade fotos a tus álbumes para revivir recuerdos", w - 28f, h - 40f, 15f, 11f, 3), 14f, 34f)
            }
        }
        val diaOffset = (System.currentTimeMillis() / 86_400_000L).toInt()
        val idx = (((diaOffset + indiceDe(ctx, id)) % pares.size) + pares.size) % pares.size
        val (alb, capaFoto) = pares[idx]
        val bmp = cargarBitmapFoto(ctx, capaFoto, maxPx = 1400, preferirHd = true)
        val fl = filtroEfectivo(capaFoto, alb.filtroAlbum)
        val pad = 12f
        val zonas = listOf(
            ZonaWidget(0f, 0f, w - 70f, h, piAbrirAlbum(ctx, alb.id, lector = true, req = id * 400 + 1), alb.titulo),
            ZonaWidget(w - 70f, 0f, 70f, 44f, piAccion(ctx, WTipo.RECUERDO, id, "otro", req = id * 400 + 2), "Otro recuerdo"),
            ZonaWidget(w - 70f, 44f, 70f, (h - 44f).coerceAtLeast(1f), piAbrirAlbum(ctx, alb.id, lector = true, req = id * 400 + 3), alb.titulo),
        )

        return PaginaWidget(zonas) {
            fondo()
            val topH = 26f
            ante("RECUERDO", pad, 10f, w - pad * 2f - 60f, acento, 9f)
            ante("OTRO ↻", w - pad - 58f, 10f, 58f, gris, 9f, Layout.Alignment.ALIGN_OPPOSITE)
            reglaCabecera(pad, topH, w - pad, topH + 0.8f)

            val esAncho = w > h * 1.45f
            if (esAncho) {
                val imgW = (h - topH - pad - 6f) * 1.15f
                foto(bmp, RectF(pad, topH + 6f, pad + imgW, h - pad), rad = 7f, fallbackTexto = alb.titulo, filtro = fl)
                val tx = pad + imgW + 10f
                val tw = (w - tx - pad).coerceAtLeast(40f)
                val t = titular(alb.titulo, tw, h - topH - pad - 24f, 17f, 11f, 2)
                pon(t, tx, topH + 8f)
                val fecha = if (capaFoto.fechaExifMs > 0L) formatearFechaLegible(capaFoto.fechaExifMs) else alb.fechaTexto
                val sub = listOf(fecha, alb.lugar).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotBlank()) pon(capa(sub, tp(fTexto, 10f, gris), tw, 1), tx, h - pad - 14f)
            } else {
                val rImg = RectF(pad, topH + 6f, w - pad, h - pad - 22f)
                foto(bmp, rImg, rad = 7f, fallbackTexto = alb.titulo, filtro = fl)
                val fecha = if (capaFoto.fechaExifMs > 0L) formatearFechaLegible(capaFoto.fechaExifMs) else alb.fechaTexto
                val pie = listOf(alb.titulo, fecha).filter { it.isNotBlank() }.joinToString(" · ")
                pon(capa(pie, tp(fNegrita, 10.5f, tinta), w - pad * 2f, 1), pad, rImg.bottom + 5f)
            }
        }
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // 5. MARCA TRANSPARENTE (ALTAIR.)
    // ─────────────────────────────────────────────────────────────────────────────
    private fun widgetMarca(ctx: Context, id: Int, w: Float, h: Float): PaginaWidget {
        val pi = piAbrirApp(ctx, id * 500)
        return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, pi, "Abrir Altair"))) {
            val col = if (nombreEnColor) acentoNombre else if (noche) 0xFFF8F0D4.toInt() else 0xFF16231D.toInt()
            val ptCol = acentoNombre
            val s = min(h * 0.62f, w * 0.22f).coerceIn(18f, 64f)
            val pTxt = tp(fGrotesca, s, col, -0.02f)
            val pPt = tp(fGrotesca, s, ptCol)
            val tw = pTxt.measureText("ALTAIR")
            val pw = pPt.measureText(".")
            val x0 = (w - tw - pw) / 2f
            val fm = pTxt.fontMetrics
            val yBase = h / 2f - (fm.ascent + fm.descent) / 2f
            c.drawText("ALTAIR", x0, yBase, pTxt)
            c.drawText(".", x0 + tw, yBase, pPt)
        }.transparente()
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // 6. MARCA EN PAPEL (ALTAIR. + fecha + álbumes)
    // ─────────────────────────────────────────────────────────────────────────────
    private fun widgetMarcaPapel(ctx: Context, id: Int, w: Float, h: Float): PaginaWidget {
        val nAlbumes = RepositorioAltair.albumes().size
        val fecha = SimpleDateFormat("dd.MM.yy", ES_W).format(Date())
        val pi = piAbrirApp(ctx, id * 600)
        return PaginaWidget(listOf(ZonaWidget(0f, 0f, w, h, pi, "Abrir Altair"))) {
            fondo()
            val pad = 14f
            ante("ÁLBUMES · $nAlbumes", pad, 10f, w * 0.55f, acento, 9f)
            ante(fecha, w - pad - 74f, 10f, 74f, gris, 9f, Layout.Alignment.ALIGN_OPPOSITE)
            val topY = if (banda != null) banda.bottom + 4f else 24f
            val availH = (h - topY - 10f).coerceAtLeast(18f)
            val s = min(availH * 0.78f, w * 0.21f).coerceIn(16f, 52f)
            val pTxt = tp(fGrotesca, s, tinta, -0.02f)
            val pPt = tp(fGrotesca, s, acento)
            val tw = pTxt.measureText("ALTAIR")
            val fm = pTxt.fontMetrics
            val yBase = topY + availH / 2f - (fm.ascent + fm.descent) / 2f
            c.drawText("ALTAIR", pad, yBase, pTxt)
            c.drawText(".", pad + tw, yBase, pPt)
        }
    }
}
