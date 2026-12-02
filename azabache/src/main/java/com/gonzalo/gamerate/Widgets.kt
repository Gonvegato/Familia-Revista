package com.gonzalo.gamerate

import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance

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
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import com.gonzalo.familia.EstiloWidget
import com.gonzalo.familia.EstilosWidget
import com.gonzalo.familia.PreviasWidget
import com.gonzalo.familia.TonosWidget
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Widgets de la pantalla de inicio, con la estética de la revista: papel y tinta, titulares grandes en Fraunces,
 * portadas recortadas y esquinas redondas. Cada widget se dibuja entero (así la letra y las portadas quedan como en
 * la app) y encima lleva zonas transparentes para tocar. Los libros con archivo se abren directamente en el lector.
 */

/** Los widgets que hay. */
enum class WTipo { LEYENDO, ESTANTE, CALENDARIO, PORTADA, ANO, CITA, EFEMERIDE, MARCA, MARCA_PAPEL, SIGUIENTE, ACTIVIDAD }

abstract class WBase(private val tipo: WTipo) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = Widgets.pintar(ctx, tipo, ids, goAsync())
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, o: Bundle) =
        Widgets.pintar(ctx, tipo, intArrayOf(id), goAsync())
    override fun onDeleted(ctx: Context, ids: IntArray) = Widgets.olvidar(ctx, ids)
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action == Widgets.ACCION) {
            val id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
            Widgets.accion(ctx, id, i.getStringExtra("op").orEmpty())
            Widgets.pintar(ctx, tipo, intArrayOf(id), goAsync())
        } else super.onReceive(ctx, i)
    }
}

/**
 * Con Marfil en el móvil, «Leyendo» y «La cita» son los de Marfil (los mismos libros y subrayados): los de Azabache se apagan para no tener
 * dos iguales en el selector de widgets. Si quitas Marfil, vuelven. Se mira cada vez que se abre Azabache.
 */
fun ocultarWidgetsDeMarfil(ctx: Context) {
    val marfil = Hermanas.instalada(ctx, Hermanas.PAQ_MARFIL)
    val pm = ctx.packageManager
    for (c in listOf(WLeyendo::class.java, WCita::class.java)) runCatching {
        val cn = android.content.ComponentName(ctx, c)
        val quiero = if (marfil) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        if (pm.getComponentEnabledSetting(cn) != quiero) pm.setComponentEnabledSetting(cn, quiero, android.content.pm.PackageManager.DONT_KILL_APP)
    }
}

class WLeyendo : WBase(WTipo.LEYENDO)
class WEstante : WBase(WTipo.ESTANTE)
class WCalendario : WBase(WTipo.CALENDARIO)
class WPortada : WBase(WTipo.PORTADA)
class WAno : WBase(WTipo.ANO)
class WCita : WBase(WTipo.CITA)
class WEfemeride : WBase(WTipo.EFEMERIDE)
class WMarca : WBase(WTipo.MARCA)
class WMarcaPapel : WBase(WTipo.MARCA_PAPEL)
class WSiguiente : WBase(WTipo.SIGUIENTE)
class WActividad : WBase(WTipo.ACTIVIDAD)

/** Una zona que se puede tocar (en dp, desde la esquina de arriba a la izquierda); con [celdas], una rejilla. */
class Zona(
    val x: Float, val y: Float, val w: Float, val h: Float, val toque: PendingIntent?, val desc: String = "",
    val celdas: List<List<Pair<PendingIntent?, String>>>? = null
) {
    fun vista(ctx: Context, ancho: Float, alto: Float, d: Float): RemoteViews {
        fun px(v: Float) = (max(0f, v) * d).roundToInt()
        val (l, t, r, b) = listOf(px(x), px(y), px(ancho - x - w), px(alto - y - h))
        val rejilla = celdas
        if (rejilla == null) {
            val v = RemoteViews(ctx.packageName, R.layout.w_zona)
            v.setViewPadding(R.id.w_hueco, l, t, r, b)
            toque?.let { v.setOnClickPendingIntent(R.id.w_toque, it) }
            if (desc.isNotEmpty()) v.setContentDescription(R.id.w_toque, desc)
            return v
        }
        val v = RemoteViews(ctx.packageName, R.layout.w_rejilla)
        v.setViewPadding(R.id.w_hueco, l, t, r, b)
        rejilla.forEach { fila ->
            val f = RemoteViews(ctx.packageName, R.layout.w_fila)
            fila.forEach { (pi, ds) ->
                val c = RemoteViews(ctx.packageName, R.layout.w_celda)
                pi?.let { c.setOnClickPendingIntent(R.id.w_celda, it) }
                if (ds.isNotEmpty()) c.setContentDescription(R.id.w_celda, ds)
                f.addView(R.id.w_fila, c)
            }
            v.addView(R.id.w_filas, f)
        }
        return v
    }
}

/** Un widget listo para dibujar: sus zonas y cómo se pinta (igual en claro que en oscuro). */
class Pagina(val zonas: List<Zona>, val dibujo: Hoja.() -> Unit) {
    /** Sin papel ni esquinas: solo lo dibujado, sobre el fondo de pantalla. */
    var sinFondo = false
    fun transparente() = apply { sinFondo = true }
    fun bitmap(ctx: Context, w: Float, h: Float, noche: Boolean, s: Float, estilo: EstiloWidget = EstiloWidget.COMO_AHORA): Bitmap {
        // Sin papel (la cabecera sobre el fondo de pantalla) el estilo solo cambia el color del nombre
        val e = if (sinFondo) EstiloWidget.COMO_AHORA else estilo
        // Cabecera de color: primero se mide dónde caen las etiquetas de arriba (sin pintar de verdad) y luego se pinta la franja debajo
        val banda = if (e == EstiloWidget.CABECERA) Hoja(ctx, w, h, noche, 0.05f, e, midiendo = true).apply { dibujo() }.bandaMedida() else null
        return Hoja(ctx, w, h, noche, s, e, banda = banda, nombreEnColor = sinFondo && estilo == EstiloWidget.ACENTO).apply { dibujo(); if (!sinFondo) terminar() }.bm
    }
}

private val ES = Locale("es", "ES")

/** El lienzo de un widget: se dibuja en dp, con los colores y las letras de la revista. */
class Hoja(val ctx: Context, val w: Float, val h: Float, val noche: Boolean, s: Float, val estilo: EstiloWidget = EstiloWidget.COMO_AHORA, val midiendo: Boolean = false, val banda: RectF? = null, val nombreEnColor: Boolean = false) {
    val bm: Bitmap = Bitmap.createBitmap(max(1, (w * s).roundToInt()), max(1, (h * s).roundToInt()), Bitmap.Config.ARGB_8888)
    val c = Canvas(bm).apply { scale(bm.width / w, bm.height / h) }

    // El papel de la revista: el de la edición elegida (Ediciones.kt)
    val edicion = Ediciones.guardada(ctx)
    // Con un fondo de color elegido en Apariencia, los widgets lo llevan también (igual de día que de noche)
    // …y los colores elegidos a mano (Apariencia → A tu manera) por encima de todo
    private val propios = ctx.getSharedPreferences("gamerate", Context.MODE_PRIVATE).let { p ->
        Triple(p.getLong("skin_fondo_propio", 0L), p.getLong("skin_tinta_propia", 0L), p.getLong("skin_acento_propio", 0L)).let { t ->
            // Sin nada elegido en Apariencia: los colores de Jonsu de serie
            if (Skin.deSerieJonsu(p.getString("skin_fondo", ""), p.getString("skin_accent_id", "edicion"), t.first, t.second, t.third)) Triple(jonsuFondo(noche), jonsuTinta(noche), JONSU_ACENTO) else t } }
    private val tonos = Skin.conPropios(Widgets.fondo(ctx)?.tones ?: if (noche) edicion.paleta.dark else edicion.paleta.light,
        propios.first, propios.second, 0L)
    private val papel0 = tonos.cPaper.toArgb()
    private val crudo0 = tonos.cCrudo.toArgb()
    private val tinta0 = tonos.cInk.toArgb()
    private val gris0 = tonos.cMuted.toArgb()
    private val linea0 = tonos.cLine.toArgb()
    private val arena0 = tonos.cSand.toArgb()
    /** El acento tal cual (para los bloques de color) y, para las letras, aclarado lo justo para leerse sobre el papel (4,5:1). */
    private val acentoBloque0 = if (propios.third != 0L) propios.third.toInt() else Widgets.acento(ctx, noche)
    // El estilo elegido al poner el widget (familia/EstiloWidget.kt): «papel teñido» y «todo acento» cambian los colores; la cabecera y el marco se pintan aparte
    val est: EstiloWidget = estilo
    private val tonosEstilo = EstilosWidget.aplicar(est, noche, TonosWidget(papel0, tinta0, gris0, linea0, arena0, crudo0, acentoBloque0))
    val papel = tonosEstilo.papel
    val tinta = tonosEstilo.tinta
    val gris = tonosEstilo.gris
    val linea = tonosEstilo.linea
    val arena = tonosEstilo.arena
    val acentoBloque = tonosEstilo.bloque
    val crudo = tonosEstilo.crudo
    val acento: Int = acentoLegible(androidx.compose.ui.graphics.Color(acentoBloque), androidx.compose.ui.graphics.Color(papel), androidx.compose.ui.graphics.Color(tinta)).toArgb()
    /** El acento sobre una foto oscura (el claro se lee mejor). */
    val acentoFoto: Int = acentoLegible(androidx.compose.ui.graphics.Color(if (propios.third != 0L) propios.third.toInt() else Widgets.acento(ctx, true)), androidx.compose.ui.graphics.Color(0xFF050404), androidx.compose.ui.graphics.Color.White).toArgb()
    val radio = 22f
    /** El color del reborde (por defecto, el del texto; sobre una foto a sangre, blanco). */
    var reborde: Int? = null

    // (dirección C: los titulares, en la grotesca)
    val fTitular: Typeface get() = Widgets.grotesca(ctx, 800)
    val fCursiva: Typeface get() = Widgets.fuente(ctx, edicion.widget.cursiva)
    val fNegrita: Typeface get() = Widgets.fuente(ctx, edicion.widget.negrita)
    val fTexto: Typeface get() = Widgets.fuente(ctx, edicion.widget.texto)

    /** Recorta las esquinas (suaves, con antialias) y traza el reborde: una línea fina del color del texto, metida hacia dentro. */
    fun terminar() {
        // Dirección C: sin reborde (el papel llega al borde); solo se recortan las esquinas
        pintaMarco()
        val p = Path().apply { addRoundRect(RectF(0f, 0f, w, h), radio, radio, Path.Direction.CW); fillType = Path.FillType.INVERSE_WINDING }
        c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
    }

    fun fondo(color: Int = papel) { c.drawColor(color); pintaBanda() }
    fun lleno(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    fun tp(f: Typeface, size: Float, color: Int, track: Float = 0f) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = f; textSize = size; this.color = color; letterSpacing = track; textLocale = ES
        }

    fun capa(t: CharSequence, p: TextPaint, ancho: Float, lineas: Int = Int.MAX_VALUE, inter: Float = 1f, al: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
        StaticLayout.Builder.obtain(t, 0, t.length, p, max(1, ancho.toInt())).setAlignment(al).setMaxLines(lineas)
            .setEllipsize(TextUtils.TruncateAt.END).setLineSpacing(0f, inter).setIncludePad(false).build()

    /** Pinta un texto ya compuesto; devuelve su alto. */
    fun pon(l: Layout, x: Float, y: Float): Float { c.save(); c.translate(x, y); l.draw(c); c.restore(); return l.height.toFloat() }

    /** Un titular tan grande como quepa (sin partir palabras) en [lineas] y [alto]. */
    fun titular(
        t: String, ancho: Float, alto: Float, maxS: Float, minS: Float, lineas: Int, color: Int = tinta,
        f: Typeface = fTitular, inter: Float = 0.95f, al: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        var s = maxS
        while (true) {
            val p = tp(f, s, color, -0.01f)
            val palabra = t.split(' ').maxOfOrNull { p.measureText(it) } ?: 0f
            val l = capa(t, p, ancho, Int.MAX_VALUE, inter, al)
            if (l.lineCount <= lineas && l.height <= alto && palabra <= ancho) return l
            if (s <= minS) return capa(t, p, ancho, max(1, min(lineas, (alto / (s * 1.15f)).toInt())), inter, al)
            s = max(minS, s - max(0.5f, s * 0.06f))
        }
    }

    /** Antetítulo: mayúsculas pequeñas, negras y espaciadas. Devuelve el alto. */
    fun ante(t: String, x: Float, y: Float, ancho: Float, color: Int = tinta, size: Float = 9f, al: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): Float {
        val l = capa(t.uppercase(ES), tp(fNegrita, size, enBanda(x, y, color), 0.16f), ancho, 1, 1f, al)
        if (midiendo) apunta(l, x, y)
        return pon(l, x, y)
    }

    // ------------------------------------------------------------------ cabecera de color y marco (estilos del widget)

    private val etiquetas = ArrayList<RectF>()
    /** El color de la franja y del marco: el acento, visible sobre el papel (el granate de Nut, aclarado de noche). */
    val colorBanda: Int by lazy { EstilosWidget.colorBorde(TonosWidget(papel, tinta, gris, linea, arena, arena, acentoBloque)) }
    /** El texto sobre la franja: papel o negro, el que mejor se lea. */
    val textoBanda: Int by lazy { EstilosWidget.sobre(colorBanda, papel, tinta) }
    /** El nombre de la app en el color del acento (la cabecera sin papel, con «nombre en color»): legible sobre un fondo de pantalla claro u oscuro. */
    val acentoNombre: Int by lazy { EstilosWidget.bloqueVisible(acentoBloque, if (noche) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), if (noche) 0xFFFFFFFF.toInt() else 0xFF000000.toInt(), 2.4) }
    private var bandaPuesta = false

    /** Lo que se escribe sobre la franja va en su color de texto. */
    // (solo los colores de sobre el papel: lo que va sobre una foto, en blanco, se queda como está)
    fun enBanda(@Suppress("UNUSED_PARAMETER") x: Float, y: Float, color: Int): Int =
        banda?.let { if (y < it.bottom && color in setOf(tinta, gris, acento, acentoBloque, linea)) textoBanda else color } ?: color

    /** Al medir: dónde cae cada etiqueta de arriba del todo. */
    private fun apunta(l: Layout, x: Float, y: Float) {
        if (y > 30f || l.lineCount == 0) return
        etiquetas += RectF(x + l.getLineLeft(0), y, x + l.getLineRight(0), y + l.height)
    }

    /** La franja: de lado a lado, hasta debajo de las etiquetas de arriba (si no hay, una tira fina); una portada a la izquierda queda encima. */
    fun bandaMedida(): RectF {
        if (etiquetas.isEmpty()) return RectF(0f, 0f, w, 7f)
        return RectF(0f, 0f, w, etiquetas.maxOf { it.bottom } + 7f)
    }

    /** El bloque de tinta de la cabecera con papel (fondo, letra): teñido de acento, o el acento con la letra que mejor se lea. */
    fun bloqueMarca(): Pair<Int, Int> = when (est) {
        EstiloWidget.ACENTO -> papel to tinta
        EstiloWidget.TENIDO -> EstilosWidget.mezcla(tinta, acentoBloque, if (noche) 0.30f else 0.35f) to papel
        else -> tinta to papel
    }

    /** La etiqueta de acento sobre una foto (con letra blanca): con «todo acento», el acento de la app (el claro de ese estilo no se leería). */
    val chapa: Int get() = if (est == EstiloWidget.ACENTO) papel else acento

    /** La raya fina bajo la cabecera de un widget: con la franja de color (estilo «cabecera») no se pinta, la franja ya separa. */
    fun reglaCabecera(x1: Float, y1: Float, x2: Float, y2: Float) {
        val b = banda
        if (b != null && y1 < b.bottom + 2f) return
        c.drawRect(x1, y1, x2, y2, lleno(linea))
    }

    private fun pintaBanda() {
        val b = banda ?: return
        if (bandaPuesta) return
        bandaPuesta = true
        c.drawRect(b, lleno(colorBanda))
    }

    /** El marco de color (encima de todo, antes de recortar las esquinas). */
    private fun pintaMarco() {
        if (est != EstiloWidget.MARCO) return
        val m = 3f
        c.drawRoundRect(RectF(m, m, w - m, h - m), radio - m, radio - m, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 6f; color = colorBanda })
    }

    fun anchoAnte(t: String, size: Float = 9f) = tp(fNegrita, size, tinta, 0.16f).measureText(t.uppercase(ES))

    /** Cabecera de sección: el cuadradito de acento y el antetítulo (como «LA CITA» en la revista). */
    fun seccion(t: String, x: Float, y: Float, ancho: Float, color: Int = tinta, cuadro: Int = acento) {
        c.drawRect(x, y + 1.6f, x + 7.4f, y + 9f, lleno(enBanda(x + 12f, y, cuadro)))
        ante(t, x + 12f, y, ancho - 12f, color)
    }

    /** Una portada recortada (centrada) con esquinas redondas; sin imagen, una portada de letra. */
    fun portada(img: Bitmap?, r: RectF, nombre: String, @Suppress("UNUSED_PARAMETER") rad0: Float = 0f, filo: Boolean = true) {
        val rad = 0f   // (tapas rectas, como en la app)
        if (img == null || img.width <= 0) { tapa(r, nombre, rad); return }
        val s = max(r.width() / img.width, r.height() / img.height)
        val m = Matrix().apply { setScale(s, s); postTranslate(r.left + (r.width() - img.width * s) / 2, r.top + (r.height() - img.height * s) / 2) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = BitmapShader(img, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) } }
        c.drawRoundRect(r, rad, rad, p)
        if (filo) c.drawRect(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.6f; color = 0x26000000 })
    }

    /** Portada de letra (la de las fichas sin imagen): la inicial grande en acento y el nombre. */
    fun tapa(r: RectF, nombre: String, @Suppress("UNUSED_PARAMETER") rad: Float = 0f) {
        // Una tapa recta del acento, con la inicial y el nombre en la grotesca
        c.drawRect(r, lleno(acentoBloque))
        val sobreTapa = if (androidx.compose.ui.graphics.Color(acentoBloque).luminance() > 0.45f) 0xFF14151A.toInt() else 0xFFF4EBD6.toInt()
        val ini = nombre.trim().firstOrNull()?.uppercase() ?: "·"
        val big = capa(ini, tp(fTitular, r.height() * 0.42f, sobreTapa), r.width(), 1, 1f, Layout.Alignment.ALIGN_CENTER)
        val conNombre = r.width() >= 56f && r.height() >= 70f
        pon(big, r.left, r.top + (r.height() - big.height) / 2 - if (conNombre) r.height() * 0.1f else 0f)
        if (conNombre) {
            val n = capa(nombre, tp(fTitular, min(11f, r.width() / 6.5f), sobreTapa), r.width() - 12f, 2, 0.95f, Layout.Alignment.ALIGN_CENTER)
            pon(n, r.left + 6f, r.bottom - n.height - 8f)
        }
    }

    /** Barra de progreso fina. */
    fun barra(x: Float, y: Float, ancho: Float, f: Float, grosor: Float = 3f, fondo: Int = linea, color: Int = acento) {
        c.drawRect(x, y, x + ancho, y + grosor, lleno(fondo))
        val v = f.coerceIn(0f, 1f)
        if (v > 0f) c.drawRect(x, y, x + max(grosor, ancho * v), y + grosor, lleno(color))
    }

    /** Degradado vertical (para leer encima de una foto). */
    fun velo(top: Float, bottom: Float, de: Int, a: Int, medio: Int? = null) {
        val cs = if (medio != null) intArrayOf(de, medio, a) else intArrayOf(de, a)
        val p = Paint().apply { shader = LinearGradient(0f, top, 0f, bottom, cs, null, Shader.TileMode.CLAMP) }
        c.drawRect(0f, top, w, bottom, p)
    }

    /** «2/5 ›»: hay más, y tocando aquí se pasa al siguiente. */
    fun paginas(i: Int, n: Int, xDer: Float, y: Float, color: Int = gris) {
        if (n < 2) return
        ante("${i + 1}/$n  ›", xDer - 80f, y, 80f, color, 9f, Layout.Alignment.ALIGN_OPPOSITE)
    }
}

/** Lo que hay guardado en la app (lo de cada categoría, como lo ve la revista). */
class WDatos(val ctx: Context) {
    val store = Store(ctx)
    val kinds: List<Kind> = listOf(GAMES, BOOKS) + runCatching { store.kinds }.getOrDefault(emptyList())
    private val cache = HashMap<Int, List<ShellEntry>>()
    fun de(k: Kind): List<ShellEntry> = cache.getOrPut(k.id) {
        store.loadPlays(k.id).map { ShellEntry(k, it, null) } + store.load(k.id).map { ShellEntry(k, null, it) }
    }
    val todas: List<ShellEntry> get() = kinds.flatMap { de(it) }

    /** Cuándo se leyó por última vez (el lector lo apunta) o se tocó la ficha. */
    fun reciente(e: ShellEntry): Long = max(e.activity, if (e.kind.isBook) BookFiles.state(ctx, e.id).optLong("read", 0L) else 0L)
    fun enCurso(): List<ShellEntry> = todas.filter { it.play?.status == 1 }.sortedByDescending { reciente(it) }
    fun conArchivo(e: ShellEntry) = e.kind.isBook && BookFiles.get(ctx, e.id) != null
    /** Un libro que vino de Marfil, con Marfil en el móvil: se lee allí (y su avance es el que Marfil sube). */
    fun conMarfil(e: ShellEntry) = e.kind.isBook && marfil && Hermanas.enHermana(ctx, "marfil", e.id) != null
    val marfil: Boolean by lazy { Hermanas.instalada(ctx, Hermanas.PAQ_MARFIL) }

    /** Lo leído o jugado (0–1), si se sabe. */
    fun avance(e: ShellEntry): Float? {
        if (conArchivo(e)) return BookFiles.progress(ctx, e.id)
        if (e.kind.isBook) Hermanas.avanceMarfil(ctx, e.id)?.let { return it }
        return e.play?.percent()?.let { it / 100f }
    }

    /** «LEYENDO · 43 %», «JUGANDO · 12 H», «PASADO · NOTA 87»… */
    fun estado(e: ShellEntry): String {
        val extra = when {
            e.play == null -> e.score?.let { "nota $it" }
            avance(e) != null && (e.kind.isBook || e.play.parts.isNotEmpty()) -> "${((avance(e) ?: 0f) * 100).roundToInt()} %"
            e.kind.isGame && e.minutes >= 60 -> "${e.minutes / 60} h"
            else -> avance(e)?.let { "${(it * 100).roundToInt()} %" }
        }
        return listOfNotNull(e.status, extra).joinToString(" · ")
    }
}

object Widgets {
    const val ACCION = "com.gonzalo.gamerate.WIDGET"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + com.gonzalo.familia.Fallos.paraCorrutinas("widget"))
    @Volatile private var pendiente: Job? = null
    private val fuentes = HashMap<Int, Typeface>()

    fun clase(t: WTipo): Class<out AppWidgetProvider> = when (t) {
        WTipo.LEYENDO -> WLeyendo::class.java
        WTipo.ESTANTE -> WEstante::class.java
        WTipo.CALENDARIO -> WCalendario::class.java
        WTipo.PORTADA -> WPortada::class.java
        WTipo.ANO -> WAno::class.java
        WTipo.CITA -> WCita::class.java
        WTipo.EFEMERIDE -> WEfemeride::class.java
        WTipo.MARCA -> WMarca::class.java
        WTipo.MARCA_PAPEL -> WMarcaPapel::class.java
        WTipo.SIGUIENTE -> WSiguiente::class.java
        WTipo.ACTIVIDAD -> WActividad::class.java
    }

    @Synchronized fun fuente(ctx: Context, id: Int): Typeface =
        fuentes.getOrPut(id) { runCatching { ctx.resources.getFont(id) }.getOrDefault(Typeface.SERIF) }

    /** La grotesca de la dirección C (Bricolage con el tamaño óptico de titular, 48, y el ancho normal), con el grueso [peso]. */
    @Synchronized fun grotesca(ctx: Context, peso: Int = 800): Typeface = fuentes.getOrPut(-peso) {
        runCatching {
            val f = java.io.File(ctx.cacheDir, "bricolage.ttf")
            if (!f.exists()) ctx.resources.openRawResource(R.font.bricolage).use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            Typeface.Builder(f).setFontVariationSettings("'wght' $peso, 'wdth' 100, 'opsz' 48").build()
        }.getOrNull() ?: fuente(ctx, R.font.bricolage)
    }

    /** El acento elegido en Estilo (en oscuro, su versión clara). */
    /** El fondo de color elegido (o null: el papel de la edición). */
    fun fondo(ctx: Context): Fondo? {
        val id = ctx.getSharedPreferences("gamerate", Context.MODE_PRIVATE).getString("skin_fondo", "")
        return FONDOS.firstOrNull { it.id == id }
    }

    fun acento(ctx: Context, noche: Boolean): Int {
        val id = ctx.getSharedPreferences("gamerate", Context.MODE_PRIVATE).getString("skin_accent_id", "edicion")
        // Con un fondo de color, el acento por defecto (edición o rojo) es el suyo; el que elijas tú manda
        fondo(ctx)?.takeIf { id == "edicion" || id == "rojo" }?.let { return it.tones.general.toInt() }
        val (l, d) = acentoDe(Ediciones.guardada(ctx), id)
        return (if (noche) d else l).toInt()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    private fun estado(ctx: Context, id: Int, k: String, def: Int) = prefs(ctx).getInt("${id}_$k", def)

    /** Lo que se toca dentro del widget: el siguiente, otro mes, otra categoría. */
    fun accion(ctx: Context, id: Int, op: String) {
        val p = prefs(ctx)
        val ahora = mesDe(LocalDate.now())
        val ed = p.edit()
        when (op) {
            "sig" -> ed.putInt("${id}_i", p.getInt("${id}_i", 0) + 1)
            "cat" -> ed.putInt("${id}_k", p.getInt("${id}_k", 0) + 1)
            "mes-" -> ed.putInt("${id}_m", p.getInt("${id}_m", ahora) - 1)
            "mes+" -> ed.putInt("${id}_m", p.getInt("${id}_m", ahora) + 1)
            "hoy" -> ed.remove("${id}_m")
        }
        ed.apply()
    }

    fun olvidar(ctx: Context, ids: IntArray) {
        EstilosWidget.olvidar(ctx, ids)
        val ed = prefs(ctx).edit()
        ids.forEach { id -> listOf("i", "k", "m").forEach { ed.remove("${id}_$it") } }
        ed.apply()
    }

    private fun mesDe(d: LocalDate) = d.year * 12 + d.monthValue - 1

    /** Repinta esos widgets (en segundo plano: las portadas pueden venir de internet). */
    fun pintar(ctx: Context, tipo: WTipo, ids: IntArray, res: BroadcastReceiver.PendingResult?) {
        val app = ctx.applicationContext
        scope.launch {
            try {
                withTimeoutOrNull(9_000) { ids.forEach { id -> try { pintarUno(app, tipo, id) } catch (e: CancellationException) { throw e } catch (e: Exception) { com.gonzalo.familia.Fallos.apunta("widget", e) } } }
            } finally { res?.finish() }
        }
    }

    /** Todos los widgets que haya, ahora (desde un trabajo de fondo: sin la espera de [pedir]). */
    suspend fun pintarTodos(ctx: Context) {
        val app = ctx.applicationContext
        val mgr = runCatching { AppWidgetManager.getInstance(app) }.getOrNull() ?: return
        for (t in WTipo.entries) {
            val ids = runCatching { mgr.getAppWidgetIds(ComponentName(app, clase(t))) }.getOrNull() ?: continue
            for (id in ids) try { pintarUno(app, t, id) } catch (e: CancellationException) { throw e } catch (e: Exception) { com.gonzalo.familia.Fallos.apunta("widget", e) }
        }
    }

    @Volatile private var medianochePuesta = false
    /** Cuánto falta para que cambie el día (y 20 s más). */
    internal fun hastaMedianoche(ahora: java.time.ZonedDateTime = java.time.ZonedDateTime.now()): Long =
        java.time.Duration.between(ahora, ahora.toLocalDate().plusDays(1).atStartOfDay(ahora.zone).plusSeconds(20)).toMillis()

    /**
     * Al cambiar el día se repintan los widgets: el calendario, «La cita», «Tal día como hoy» y las cabeceras con fecha seguían en «ayer»
     * hasta que Android los refrescaba (cada 3 horas) o abrías la app. [otraVez]: lo pide el propio trabajo, para la noche siguiente.
     */
    fun programaMedianoche(ctx: Context, otraVez: Boolean = false) {
        if (medianochePuesta && !otraVez) return
        medianochePuesta = true
        runCatching {
            val req = androidx.work.OneTimeWorkRequestBuilder<MedianocheWorker>().setInitialDelay(hastaMedianoche(), java.util.concurrent.TimeUnit.MILLISECONDS).build()
            // (desde la app, solo si no hay ya uno puesto; el propio trabajo, al acabar, se sustituye por el de mañana)
            androidx.work.WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork("widgets_dia",
                if (otraVez) androidx.work.ExistingWorkPolicy.REPLACE else androidx.work.ExistingWorkPolicy.KEEP, req)
        }
    }

    /** Algo cambió en la app (una ficha, lo leído, el estilo): se repintan los widgets que haya, sin prisa. */
    fun pedir(ctx: Context) {
        val app = ctx.applicationContext
        val mgr = runCatching { AppWidgetManager.getInstance(app) }.getOrNull() ?: return
        val hay = WTipo.entries.mapNotNull { t ->
            runCatching { mgr.getAppWidgetIds(ComponentName(app, clase(t))) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { t to it }
        }
        if (hay.isEmpty()) return
        programaMedianoche(app)
        pendiente?.cancel()
        pendiente = scope.launch {
            delay(1_200)
            hay.forEach { (t, ids) -> ids.forEach { id -> try { pintarUno(app, t, id) } catch (e: CancellationException) { throw e } catch (e: Exception) { com.gonzalo.familia.Fallos.apunta("widget", e) } } }
        }
    }

    // ------------------------------------------------------------------ estilo (se elige al poner el widget: ConfigWidgetActivity)

    /** Qué widget es ese id (por su receiver). */
    fun tipoDe(ctx: Context, id: Int): WTipo? {
        val n = runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id)?.provider?.className }.getOrNull() ?: return null
        return WTipo.entries.firstOrNull { clase(it).name == n }
    }

    /** Para la pantalla de elegir el estilo: ese widget, dibujado con cada uno. */
    suspend fun previas(ctx: Context, id: Int): PreviasWidget? {
        val app = ctx.applicationContext
        val t = tipoDe(app, id) ?: return null
        val (w, h) = tamano(app, AppWidgetManager.getInstance(app).getAppWidgetOptions(id), t)
        val pag = componer(app, t, id, w, h)
        val s = escala(app, w, h, 1)
        return PreviasWidget(w, h, pag.sinFondo) { e, n -> pag.bitmap(app, w, h, n, s, estilo = e) }
    }

    /** Repinta ese widget (al elegir su estilo). */
    fun repintar(ctx: Context, id: Int) { val t = tipoDe(ctx, id) ?: return; pintar(ctx, t, intArrayOf(id), null) }

    suspend fun pintarUno(ctx: Context, tipo: WTipo, id: Int) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val (w, h) = tamano(ctx, mgr.getAppWidgetOptions(id), tipo)
        mgr.updateAppWidget(id, vistas(ctx, tipo, id, w, h))
    }

    /** Claro, oscuro, o null = como el sistema (se mandan los dos y el sistema elige). */
    fun noche(ctx: Context): Boolean? = when (Store(ctx).themeMode) { 1 -> false; 2 -> true; else -> null }

    /** El tamaño del widget en dp (en vertical: el ancho mínimo y el alto máximo, como hace Android). */
    fun tamano(ctx: Context, o: Bundle?, tipo: WTipo): Pair<Float, Float> {
        val vertical = ctx.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val w = o?.getInt(if (vertical) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) ?: 0
        val h = o?.getInt(if (vertical) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
        val (dw, dh) = porDefecto(tipo)
        return (if (w > 40) w.toFloat() else dw) to (if (h > 40) h.toFloat() else dh)
    }

    fun porDefecto(t: WTipo): Pair<Float, Float> = when (t) {
        WTipo.CALENDARIO -> 330f to 340f
        WTipo.ANO -> 165f to 165f
        WTipo.PORTADA -> 330f to 250f
        WTipo.MARCA -> 330f to 80f
        WTipo.MARCA_PAPEL -> 330f to 165f
        else -> 330f to 165f
    }

    /** Píxeles por dp del dibujo: los de la pantalla, sin pasarse de memoria (Android limita lo que pesa un widget). */
    fun escala(ctx: Context, w: Float, h: Float, copias: Int): Float {
        val d = ctx.resources.displayMetrics.density
        val tope = if (copias == 2) 1_100_000f else 1_800_000f
        return min(d, sqrt(tope / (w * h)))
    }

    suspend fun vistas(ctx: Context, tipo: WTipo, id: Int, w: Float, h: Float): RemoteViews {
        val pag = componer(ctx, tipo, id, w, h)
        val rv = RemoteViews(ctx.packageName, R.layout.w_marco)
        val e = EstilosWidget.de(ctx, id)
        when (val n = noche(ctx)) {
            null -> {
                val s = escala(ctx, w, h, 2)
                rv.setImageViewBitmap(R.id.w_dia, pag.bitmap(ctx, w, h, false, s, estilo = e))
                rv.setImageViewBitmap(R.id.w_noche, pag.bitmap(ctx, w, h, true, s, estilo = e))
            }
            else -> rv.setImageViewBitmap(R.id.w_img, pag.bitmap(ctx, w, h, n, escala(ctx, w, h, 1), estilo = e))
        }
        val d = ctx.resources.displayMetrics.density
        pag.zonas.forEach { rv.addView(R.id.w_zonas, it.vista(ctx, w, h, d)) }
        return rv
    }

    suspend fun componer(ctx: Context, tipo: WTipo, id: Int, w: Float, h: Float): Pagina {
        val d = WDatos(ctx)
        return when (tipo) {
            WTipo.LEYENDO -> leyendo(d, id, w, h)
            WTipo.ESTANTE -> estante(d, w, h)
            WTipo.CALENDARIO -> calendario(d, id, w, h)
            WTipo.PORTADA -> enPortada(d, id, w, h)
            WTipo.ANO -> ano(d, w, h)
            WTipo.CITA -> cita(d, id, w, h)
            WTipo.EFEMERIDE -> efemeride(d, id, w, h)
            WTipo.MARCA -> marca(d, w, h)
            WTipo.MARCA_PAPEL -> marcaPapel(d, w, h)
            WTipo.SIGUIENTE -> siguiente(d, id, w, h)
            WTipo.ACTIVIDAD -> actividad(d, w, h)
        }
    }

    // ------------------------------------------------------------------ toques

    private const val PI = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun op(ctx: Context, tipo: WTipo, id: Int, op: String): PendingIntent {
        val i = Intent(ctx, clase(tipo)).setAction(ACCION).setData(Uri.parse("atrio://w/$id/$op"))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("op", op)
        return PendingIntent.getBroadcast(ctx, id, i, PI)
    }

    /** Abre la app: "item:<categoría>:<id>" (una ficha), "diario:<categoría>", "add_book", "stats_game"… */
    fun abrir(ctx: Context, go: String): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("atrio://abrir/" + Uri.encode(go)))
            .putExtra("go", go).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(ctx, 0, i, PI)
    }

    /** Abre Marfil (el lector es suyo); si no está, la ficha del libro aquí. */
    fun leer(ctx: Context, id: Long, nombre: String, goto: String? = null): PendingIntent {
        val i = Hermanas.lanzador(ctx, Hermanas.PAQ_MARFIL)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.also { m -> if (id != 0L) Hermanas.enHermana(ctx, "marfil", id)?.let { m.putExtra("clave", it) } }
            ?: Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("atrio://ficha/$id")).putExtra("play_id", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(ctx, 0, i, PI)
    }

    /** Un libro con archivo se abre para leerlo; lo demás, en su ficha. */
    fun tocar(d: WDatos, e: ShellEntry): PendingIntent =
        if (d.conArchivo(e) || d.conMarfil(e)) leer(d.ctx, e.id, e.name) else abrir(d.ctx, "item:${e.kind.id}:${e.id}")

    // ------------------------------------------------------------------ imágenes

    /** Una portada a unos [lado] píxeles (de la app o de internet; si no llega a tiempo, null). */
    suspend fun imagen(ctx: Context, url: String, lado: Int): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        try {
            if (url.startsWith("file:") || url.startsWith("/")) {
                val path = (if (url.startsWith("/")) url else Uri.parse(url).path) ?: return@withContext null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, o)
                if (o.outWidth <= 0) return@withContext null
                var s = 1
                while (min(o.outWidth, o.outHeight) / (s * 2) >= lado) s *= 2
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s })
            } else withTimeoutOrNull(4_500) {
                val r = ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(url).allowHardware(false).size(lado).build())
                ((r as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    }

    private suspend fun imagenes(ctx: Context, urls: List<String>, lado: Int): List<Bitmap?> =
        coroutineScope { urls.map { u -> async { imagen(ctx, u, lado) } }.awaitAll() }

    private fun px(ctx: Context, dp: Float) = (dp * ctx.resources.displayMetrics.density).roundToInt().coerceIn(32, 1400)

    // ------------------------------------------------------------------ Leyendo

    private suspend fun leyendo(d: WDatos, id: Int, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val libros = d.kinds.filter { it.isBook }.flatMap { d.de(it) }.filter { it.play?.status == 1 }.sortedByDescending { d.reciente(it) }
        if (libros.isEmpty()) return vacio(ctx, "Leyendo", "Nada en la mesilla",
            if (d.marfil) "Empieza un libro en Lyra y lo tendrás aquí, a un toque de seguir leyendo." else "Los libros se leen en Lyra: empieza uno allí y lo tendrás aquí.",
            if (d.marfil) leer(ctx, 0L, "") else abrir(ctx, "home"), w, h)
        val i = Math.floorMod(estado(ctx, id, "i", 0), libros.size)
        val e = libros[i]
        val compacto = w < 200f && h < 200f
        val img = imagen(ctx, e.cover, px(ctx, if (compacto) max(w, h) else h * 0.9f))
        val av = d.avance(e)
        val archivo = d.conArchivo(e) || d.conMarfil(e)
        val accion = if (d.conMarfil(e)) "Leer en Lyra \u00A0→" else if (archivo) "Leer \u00A0→" else "Abrir ficha \u00A0→"
        val zonas = mutableListOf(Zona(0f, 0f, w, h, tocar(d, e), (if (archivo) "Seguir leyendo " else "Abrir ") + e.name))
        if (libros.size > 1) zonas += Zona(w - 72f, 0f, 72f, 42f, op(ctx, WTipo.LEYENDO, id, "sig"), "Otro libro")
        return Pagina(zonas) {
            // (en los de una fila de alto, el margen algo menor deja más sitio al título)
            val pad = if (h < 90f) 12f else 14f
            when {
                compacto -> {
                    // La portada a sangre y el título encima
                    portada(img, RectF(0f, 0f, w, h), e.name, 0f, false); reborde = 0xCCFFFFFF.toInt()
                    velo(h * 0.2f, h, 0x00000000, 0xF0000000.toInt(), 0x88000000.toInt())
                    velo(0f, 52f, 0xB0000000.toInt(), 0x00000000)
                    seccion("Leyendo", pad, pad, w - 2 * pad, 0xFFFFFFFF.toInt(), acentoFoto)
                    paginas(i, libros.size, w - pad, pad, 0xCCFFFFFF.toInt())
                    val bottom = h - pad - 4f
                    barra(pad, bottom, w - 2 * pad, av ?: 0f, 3f, 0x55FFFFFF, acentoFoto)
                    val l = titular(e.name, w - 2 * pad, h * 0.42f, 24f, 12f, 3, 0xFFFFFFFF.toInt())
                    pon(l, pad, bottom - 8f - l.height)
                }
                h > w * 1.15f -> {
                    // Alto: portada arriba a la izquierda y lo leído en grande al lado
                    fondo()
                    seccion("Leyendo", pad, pad, w - 2 * pad - 50f)
                    paginas(i, libros.size, w - pad, pad)
                    val top = pad + 20f
                    val ch = h * 0.5f - top
                    val cw = min(ch * 0.66f, w * 0.55f)
                    portada(img, RectF(pad, top, pad + cw, top + ch), e.name)
                    val x0 = pad + cw + 10f
                    if (av != null) {
                        val n = capa("${(av * 100).roundToInt()}%", tp(fTitular, min(40f, (w - x0 - pad) / 2.2f), acento), w - x0 - pad + 4f, 1)
                        pon(n, x0, top + ch - n.height)
                    }
                    var y = top + ch + 12f
                    val autor = if (e.creator.isNotBlank()) 16f else 0f
                    val l = titular(e.name, w - 2 * pad, h - y - pad - 26f - autor, 30f, 13f, 4)
                    y += pon(l, pad, y) + 3f
                    if (e.creator.isNotBlank()) pon(capa(e.creator, tp(fCursiva, 12f, gris), w - 2 * pad, 1), pad, y)
                    ante(accion, pad, h - pad - 18f, w - 2 * pad, acento)
                    barra(pad, h - pad - 3f, w - 2 * pad, av ?: 0f)
                }
                else -> {
                    // Ancho: portada a la izquierda; a la derecha, la sección arriba, el pie abajo y el titular entre los dos
                    fondo()
                    val ch = h - 2 * pad
                    val cw = min(ch * 0.66f, w * 0.36f)
                    portada(img, RectF(pad, pad, pad + cw, pad + ch), e.name)
                    val x0 = pad + cw + 14f
                    val rw = w - x0 - pad
                    seccion("Leyendo", x0, pad + 1f, rw)
                    paginas(i, libros.size, w - pad, pad + 1f)
                    val pct = av?.let { "${(it * 100).roundToInt()} %" }.orEmpty()
                    val altoAnte = capa("L", tp(fNegrita, 9f, tinta, 0.16f), 40f, 1).height.toFloat()
                    // De una fila de alto: «Leer →», la barra y el % en una sola línea, para dejarle sitio al titular
                    val bajo = h < 110f
                    val pieY = if (bajo) h - pad - altoAnte else h - pad - 17f
                    ante(accion, x0, pieY, rw, acento)
                    if (pct.isNotEmpty()) ante(pct, x0, pieY, rw, gris, 9f, Layout.Alignment.ALIGN_OPPOSITE)
                    if (bajo) {
                        val bx0 = x0 + anchoAnte(accion) + 10f
                        val bx1 = w - pad - if (pct.isNotEmpty()) anchoAnte(pct) + 10f else 0f
                        if (bx1 - bx0 >= 24f) barra(bx0, pieY + altoAnte / 2 - 1.5f, bx1 - bx0, av ?: 0f)
                    } else barra(x0, h - pad - 3f, rw, av ?: 0f)
                    // El titular (y el autor, si cabe) centrado entre la sección y el pie, con aire por arriba y por abajo
                    val arriba = pad + 1f + altoAnte
                    val aire = if (bajo) 7f else 10f
                    val hueco = pieY - arriba - 2 * aire
                    val autor = if (e.creator.isNotBlank() && h >= 130f) capa(e.creator, tp(fCursiva, 12.5f, gris), rw, 1) else null
                    val altoAutor = autor?.let { it.height + 4f } ?: 0f
                    val l = titular(e.name, rw, hueco - altoAutor, (h * 0.19f).coerceIn(30f, 46f), if (bajo) 12f else 13f, if (bajo) 1 else 3)
                    // (si ni con la letra más pequeña cabe con todo su aire, queda en el centro: el mismo hueco arriba y abajo)
                    val y = arriba + (pieY - arriba - l.height - altoAutor) / 2
                    pon(l, x0, y)
                    autor?.let { pon(it, x0, y + l.height + 4f) }
                }
            }
        }
    }

    /** Un widget sin nada que enseñar todavía: lo dice con la misma letra y lleva a donde empezar. */
    private fun vacio(ctx: Context, sec: String, titulo: String, texto: String, toque: PendingIntent, w: Float, h: Float): Pagina =
        Pagina(listOf(Zona(0f, 0f, w, h, toque, titulo))) {
            fondo()
            val pad = 16f
            seccion(sec, pad, pad, w - 2 * pad)
            val l = titular(titulo, w - 2 * pad, h * 0.42f, 28f, 13f, 3)
            pon(l, pad, pad + 22f)
            val t = capa(texto, tp(fTexto, 11.5f, gris), w - 2 * pad, max(1, ((h - pad * 2 - 30f - l.height) / 15f).toInt()), 1.05f)
            pon(t, pad, pad + 28f + l.height)
        }

    // ------------------------------------------------------------------ En curso (estantería)

    private suspend fun estante(d: WDatos, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val pad = 14f
        val todas = d.enCurso()
        if (todas.isEmpty()) return vacio(ctx, "En curso", "Nada empezado", "Lo que juegues, leas o veas aparecerá aquí en fila, como en una estantería.", abrir(ctx, "home"), w, h)
        val bajo = h < 150f
        val n = ((w - 2 * pad) / (if (bajo) 140f else 78f)).toInt().coerceIn(1, 6).coerceAtMost(todas.size)
        val items = todas.take(n)
        val slot = (w - 2 * pad) / n
        val top = pad + 22f
        val textos = if (bajo) 0f else 44f
        val ch = h - top - pad - textos
        val imgs = imagenes(ctx, items.map { it.cover }, px(ctx, ch))
        val zonas = listOf(
            Zona(0f, 0f, w, top, abrir(ctx, "home"), "Abrir Polaris"),
            Zona(pad, top, w - 2 * pad, h - top, null, "", listOf(items.map { tocar(d, it) to it.name }))
        )
        return Pagina(zonas) {
            fondo()
            seccion("En curso", pad, pad, w - 2 * pad)
            pon(capa(android.text.SpannableString("POLARIS.").apply { setSpan(android.text.style.ForegroundColorSpan(acento), 5, 6, 0) }, tp(fTitular, 13f, tinta), 80f, 1, 1f, Layout.Alignment.ALIGN_OPPOSITE), w - pad - 80f, pad - 3f)
            reglaCabecera(pad, pad + 14.5f, w - pad, pad + 15.2f)
            items.forEachIndexed { k, e ->
                val gap = 5f
                val x = pad + slot * k + gap
                val cw = min(slot - 2 * gap, ch * 0.68f)
                portada(imgs[k], RectF(x, top, x + cw, top + ch), e.name, 8f)
                if (bajo) {
                    val tx = x + cw + 8f
                    val tw = slot - 2 * gap - cw - 8f
                    val est = capa(d.estado(e).uppercase(ES), tp(fNegrita, 7.5f, acento, 0.16f), tw, 2)
                    val l = titular(e.name, tw, ch - est.height - 4f, 15f, 10f, 3)
                    pon(l, tx, top)
                    pon(est, tx, top + ch - est.height)
                } else {
                    val tw = slot - 2 * gap
                    val l = capa(e.name, tp(fTitular, 12f, tinta, -0.01f), tw, 2, 0.95f)
                    pon(l, x, top + ch + 5f)
                    ante(d.estado(e), x, top + ch + 7f + l.height, tw, acento, 7.5f)
                }
            }
        }
    }

    // ------------------------------------------------------------------ Calendario

    private class Dia(val kind: Kind, val item: CalItem)

    private suspend fun calendario(d: WDatos, id: Int, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val cats: List<Kind?> = listOf<Kind?>(null) + d.kinds
        val cat = cats[Math.floorMod(estado(ctx, id, "k", 0), cats.size)]
        val hoy = LocalDate.now()
        val m = estado(ctx, id, "m", mesDe(hoy))
        val primero = LocalDate.of(m / 12, m % 12 + 1, 1)
        val dias = primero.lengthOfMonth()
        val hueco = primero.dayOfWeek.value - 1 // lunes primero
        val filas = (hueco + dias + 6) / 7
        val ks = if (cat == null) d.kinds else listOf(cat)
        val items = ks.flatMap { k -> calItems(d.store.load(k.id), d.store.loadPlays(k.id)).map { Dia(k, it) } }
        val e0 = primero.toEpochDay()
        val e1 = e0 + dias - 1
        val terminados = items.filter { it.item.realEnd in e0..e1 }.groupBy { it.item.realEnd }
        val durante = items.filter { it.item.s <= e1 && it.item.e >= e0 }

        val pad = 12f
        val cab = 34f
        val sem = 16f
        val y0 = pad + cab + 6f + sem
        val cw = (w - 2 * pad) / 7
        val chh = (h - pad - y0) / filas
        val lado = px(ctx, max(cw, chh))
        val portadas = terminados.mapValues { (_, l) -> l.maxByOrNull { it.item.score }!! }
        val imgs = imagenes(ctx, portadas.values.map { it.item.cover }, lado).let { b -> portadas.keys.zip(b).toMap() }

        fun entrada(x: Dia): ShellEntry? = if (x.item.isPlay) d.store.loadPlays(x.kind.id).find { it.id == x.item.id }?.let { ShellEntry(x.kind, it, null) }
            else d.store.load(x.kind.id).find { it.id == x.item.id }?.let { ShellEntry(x.kind, null, it) }
        val diario = abrir(ctx, "diario:${cat?.id ?: 0}")
        val rejilla = (0 until filas).map { f ->
            (0 until 7).map { c ->
                val dia = f * 7 + c - hueco + 1
                if (dia !in 1..dias) null to ""
                else {
                    val ep = e0 + dia - 1
                    val top = portadas[ep]?.let { entrada(it) }
                    if (top != null) tocar(d, top) to "$dia: ${top.name}" else diario to ""
                }
            }
        }
        val mesNombre = primero.month.getDisplayName(TextStyle.FULL_STANDALONE, ES).replaceFirstChar { it.titlecase(ES) }
        val catNombre = (cat?.title ?: "Todo").uppercase(ES)
        val zonas = listOf(
            Zona(0f, 0f, w, h, diario, "Abrir el Diario"),
            Zona(0f, 0f, pad + 34f, pad + cab, op(ctx, WTipo.CALENDARIO, id, "mes-"), "Mes anterior"),
            Zona(pad + 34f, 0f, w * 0.5f - pad - 34f, pad + cab, op(ctx, WTipo.CALENDARIO, id, "hoy"), "Volver a este mes"),
            Zona(w * 0.5f, 0f, w * 0.5f - pad - 34f, pad + cab, op(ctx, WTipo.CALENDARIO, id, "cat"), "Cambiar de categoría ($catNombre)"),
            Zona(w - pad - 34f, 0f, pad + 34f, pad + cab, op(ctx, WTipo.CALENDARIO, id, "mes+"), "Mes siguiente"),
            Zona(pad, y0, w - 2 * pad, h - pad - y0, null, "", rejilla)
        )
        return Pagina(zonas) {
            fondo()
            // Cabecera: ‹ Octubre 2026 · [CATEGORÍA] ›
            fun flecha(cx: Float, t: String) {
                c.drawCircle(cx, pad + cab / 2, 12f, lleno(arena))
                val l = capa(t, tp(fTitular, 17f, tinta), 24f, 1, 1f, Layout.Alignment.ALIGN_CENTER)
                pon(l, cx - 12f, pad + cab / 2 - l.height / 2 - 1f)
            }
            flecha(pad + 12f, "‹")
            flecha(w - pad - 12f, "›")
            val pillW = min(w * 0.4f, anchoAnte(catNombre, 8.5f) + 22f)
            val px0 = w - pad - 32f - pillW
            val pr = RectF(px0, pad + cab / 2 - 11f, px0 + pillW, pad + cab / 2 + 11f)
            c.drawRoundRect(pr, 11f, 11f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = acento })
            val pl = capa(catNombre, tp(fNegrita, 8.5f, acento, 0.16f), pillW - 14f, 1, 1f, Layout.Alignment.ALIGN_CENTER)
            pon(pl, px0 + 7f, pr.centerY() - pl.height / 2)
            val tx = pad + 32f
            val tw = px0 - tx - 6f
            val t = titular("$mesNombre ${primero.year}", tw, cab, 24f, 13f, 1)
            pon(t, tx, pad + cab / 2 - t.height / 2)
            // Días de la semana
            listOf("L", "M", "X", "J", "V", "S", "D").forEachIndexed { k, s ->
                ante(s, pad + cw * k, pad + cab + 6f, cw, if (k >= 5) acento else gris, 8.5f, Layout.Alignment.ALIGN_CENTER)
            }
            val g = 1.6f
            for (f in 0 until filas) for (k in 0 until 7) {
                val dia = f * 7 + k - hueco + 1
                if (dia !in 1..dias) continue
                val ep = e0 + dia - 1
                val r = RectF(pad + cw * k + g, y0 + chh * f + g, pad + cw * (k + 1) - g, y0 + chh * (f + 1) - g)
                val esHoy = ep == hoy.toEpochDay()
                val p = portadas[ep]
                if (p != null) {
                    portada(imgs[ep], r, p.item.name, 6f, false)
                    // El número en una etiqueta de papel
                    val nl = capa("$dia", tp(fNegrita, 8f, if (esHoy) papel else tinta), 20f, 1, 1f, Layout.Alignment.ALIGN_CENTER)
                    val et = RectF(r.left + 2.5f, r.top + 2.5f, r.left + 2.5f + 15f, r.top + 2.5f + 11.5f)
                    c.drawRoundRect(et, 4f, 4f, lleno(if (esHoy) acento else papel))
                    pon(nl, et.left - 2.5f, et.centerY() - nl.height / 2)
                    val mas = (terminados[ep]?.size ?: 1) - 1
                    if (mas > 0) {
                        val ml = capa("+$mas", tp(fNegrita, 7.5f, 0xFFFFFFFF.toInt()), 20f, 1, 1f, Layout.Alignment.ALIGN_CENTER)
                        val mr = RectF(r.right - 19f, r.bottom - 13f, r.right - 2.5f, r.bottom - 2.5f)
                        c.drawRoundRect(mr, 4f, 4f, lleno(acento))
                        pon(ml, mr.left - 1.75f, mr.centerY() - ml.height / 2)
                    }
                    if (esHoy) c.drawRoundRect(r, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = acento })
                } else {
                    val n = durante.count { it.item.s <= ep && it.item.e >= ep }
                    if (esHoy) c.drawCircle(r.centerX(), r.top + min(r.height(), 26f) / 2 + 1f, min(11f, r.width() / 2.4f), lleno(acento))
                    val nl = capa("$dia", tp(fTitular, min(13f, r.height() * 0.42f), if (esHoy) papel else if (n > 0) tinta else gris), r.width(), 1, 1f, Layout.Alignment.ALIGN_CENTER)
                    pon(nl, r.left, r.top + min(r.height(), 26f) / 2 - nl.height / 2 + 1f)
                    // Lo que tenías empezado ese día: rayitas de acento
                    if (n > 0) {
                        val bw = min(r.width() * 0.5f, 14f)
                        repeat(min(n, 3)) { j ->
                            val y = min(r.bottom - 4f - j * 3.2f, r.top + 26f + j * 3.2f)
                            c.drawRoundRect(r.centerX() - bw / 2, y, r.centerX() + bw / 2, y + 1.8f, 1f, 1f, lleno(if (j == 0) acento else linea))
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Portada (la de la revista)

    private suspend fun enPortada(d: WDatos, id: Int, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val hace = LocalDate.now().toEpochDay() - 90
        val items = (d.enCurso() + d.todas.filter { (it.game?.end ?: 0L) >= hace }.sortedByDescending { it.game?.end ?: 0L }).distinctBy { it.kind.id to it.id }
        if (items.isEmpty()) return vacio(ctx, "En portada", "Tu revista empieza aquí", "Valora o empieza algo y saldrá en la portada.", abrir(ctx, "home"), w, h)
        val i = Math.floorMod(estado(ctx, id, "i", 0), items.size)
        val e = items[i]
        val img = imagen(ctx, e.hero.ifBlank { e.cover }, px(ctx, max(w, h)))
            ?: imagen(ctx, e.cover, px(ctx, max(w, h)))
        val zonas = mutableListOf(Zona(0f, 0f, w, h, tocar(d, e), e.name))
        if (items.size > 1) zonas += Zona(w - 80f, 0f, 80f, 52f, op(ctx, WTipo.PORTADA, id, "sig"), "Siguiente")
        val fecha = LocalDate.now().let { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, ES).trimEnd('.')} ${it.year}" }
        return Pagina(zonas) {
            val pad = 16f
            val blanco = 0xFFFFFFFF.toInt()
            if (img != null) {
                portada(img, RectF(0f, 0f, w, h), e.name, 0f, false); reborde = 0xCCFFFFFF.toInt()
                velo(0f, min(96f, h * 0.42f), 0xC8000000.toInt(), 0x00000000, 0x70000000)
                velo(h * 0.18f, h, 0x00000000, 0xF2000000.toInt(), 0x99000000.toInt())
            } else { fondo(0xFF15120F.toInt()) }
            // Cabecera de la revista
            val mast = capa(android.text.SpannableString("POLARIS.").apply { setSpan(android.text.style.ForegroundColorSpan(acentoFoto), 5, 6, 0) }, tp(fTitular, if (h < 180f) 22f else 28f, blanco, -0.02f), w * 0.6f, 1)
            pon(mast, pad, pad - 4f)
            val fw = w - 2 * pad - mast.getLineWidth(0) - 8f
            ante(if (fw < anchoAnte(fecha, 8.5f)) fecha.substringBeforeLast(' ') else fecha, w - pad - fw, pad, fw, 0xDDFFFFFF.toInt(), 8.5f, Layout.Alignment.ALIGN_OPPOSITE)
            paginas(i, items.size, w - pad, pad + 13f, 0xBBFFFFFF.toInt())
            c.drawRect(pad, pad + mast.height + 1f, w - pad, pad + mast.height + 1.8f, lleno(0x66FFFFFF))
            // El titular
            val meta = e.creator.takeIf { it.isNotBlank() && h >= 170f }
            var y = h - pad
            if (meta != null) { val ml = capa(meta, tp(fCursiva, 12.5f, 0xCCFFFFFF.toInt()), w - 2 * pad, 1); y -= ml.height; pon(ml, pad, y); y -= 4f }
            val l = titular(e.name, w - 2 * pad, h * 0.46f, if (w > 280f) 40f else 30f, 14f, 3, blanco, inter = 0.92f)
            y -= l.height
            pon(l, pad, y)
            // El estado, en una etiqueta de acento (se lee sobre cualquier foto)
            val est = d.estado(e)
            val ew = min(w - 2 * pad, anchoAnte(est, 8.5f) + 12f)
            c.drawRoundRect(pad, y - 19f, pad + ew, y - 4f, 4f, 4f, lleno(chapa))
            ante(est, pad + 6f, y - 16.5f, ew - 10f, 0xFFFFFFFF.toInt(), 8.5f)
        }
    }

    // ------------------------------------------------------------------ Tu año

    private suspend fun ano(d: WDatos, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val y = LocalDate.now().year
        fun delAno(k: Kind) = d.store.load(k.id).filter { it.end > 0L && LocalDate.ofEpochDay(it.end).year == y }
        val filas = d.kinds.map { k -> Triple(k, delAno(k).size, if (k.id <= 1) d.store.goal(k.id, y) else 0) }
            .filter { it.second > 0 || it.third > 0 || it.first.id <= 1 }
        val ancho = w >= 250f
        val ultimos = if (ancho) d.kinds.flatMap { k -> delAno(k).map { ShellEntry(k, null, it) } }.sortedByDescending { it.game!!.end }.take(3) else emptyList()
        val imgs = imagenes(ctx, ultimos.map { it.cover }, px(ctx, h * 0.7f))
        return Pagina(listOf(Zona(0f, 0f, w, h, abrir(ctx, "stats_game"), "Tus cifras de $y"))) {
            fondo()
            val pad = 14f
            val colW = if (ancho) w * 0.56f - pad else w - 2 * pad
            seccion("Tu año", pad, pad, colW)
            val big = capa("$y", tp(fTitular, if (h < 150f) 28f else 36f, acento, -0.02f), colW, 1)
            pon(big, pad, pad + 13f)
            var yy = pad + 15f + big.height + 6f
            val cabe = ((h - yy - pad + 4f) / 34f).toInt().coerceAtLeast(1)
            val muestra = filas.sortedByDescending { it.second + it.third }.take(cabe)
            muestra.forEach { (k, n, goal) ->
                val num = capa("$n", tp(fTitular, 24f, tinta), 60f, 1)
                pon(num, pad, yy)
                var x1 = pad + num.getLineWidth(0) + 2f
                if (goal > 0) { val g = capa("/$goal", tp(fTitular, 12f, gris), 50f, 1); pon(g, x1, yy + num.height - g.height - 3f); x1 += g.getLineWidth(0) }
                x1 = max(pad + 30f, x1 + 8f)
                ante(k.title, x1, yy + 3f, colW - (x1 - pad), gris, 8.5f)
                if (goal > 0) barra(x1, yy + 17f, colW - (x1 - pad), n / goal.toFloat(), 3f)
                else c.drawRect(x1, yy + 18f, pad + colW, yy + 18.6f, lleno(linea))
                yy += 34f
            }
            if (ancho) {
                val x0 = w * 0.56f + 6f
                val rw = w - pad - x0
                if (ultimos.isNotEmpty()) {
                    val ch = h - 2 * pad - 22f
                    val cw = min(ch * 0.68f, rw * 0.62f)
                    // Las tres últimas, una encima de otra, como revistas sobre la mesa
                    ultimos.indices.reversed().forEach { k ->
                        val off = (rw - cw) / 2f * k
                        val r = RectF(x0 + off, pad + k * 6f, x0 + off + cw, pad + k * 6f + ch - 12f)
                        c.drawRoundRect(RectF(r.left - 1.5f, r.top - 1.5f, r.right + 1.5f, r.bottom + 1.5f), 9f, 9f, lleno(papel))
                        portada(imgs[k], r, ultimos[k].name, 8f)
                    }
                }
                if (ultimos.isEmpty()) ante("Nada terminado aún", x0, h - pad - 11f, rw, gris, 8.5f, Layout.Alignment.ALIGN_OPPOSITE)
            }
        }
    }

    // ------------------------------------------------------------------ La cita

    private fun cita(d: WDatos, id: Int, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val todas = citas(ctx, d.kinds.filter { it.isBook }.flatMap { d.de(it) })
        if (todas.isEmpty()) return vacio(ctx, "La cita", "Subraya y saldrá aquí", "Las frases que subrayes en Lyra se irán turnando aquí, una cada día.", abrir(ctx, "diario:1"), w, h)
        // Una distinta cada día (y la que quieras tocando «Otra»)
        val i = Math.floorMod(LocalDate.now().toEpochDay() + estado(ctx, id, "i", 0), todas.size.toLong()).toInt()
        val q = todas[i]
        val zonas = mutableListOf(Zona(0f, 0f, w, h, leer(ctx, q.bookId, q.bookName, q.note.value), "Abrir ${q.bookName} en esta cita"))
        if (todas.size > 1) zonas += Zona(w - 84f, 0f, 84f, 44f, op(ctx, WTipo.CITA, id, "sig"), "Otra cita")
        return Pagina(zonas) {
            fondo(crudo)
            val pad = 16f
            seccion("La cita", pad, pad, w - 2 * pad)
            if (todas.size > 1) ante("Otra  ›", w - pad - 80f, pad, 80f, acento, 9f, Layout.Alignment.ALIGN_OPPOSITE)
            val comilla = capa("«", tp(fTitular, 46f, acento), 40f, 1)
            val firma = ("— " + listOf(q.bookName, q.author).filter { it.isNotBlank() }.joinToString(", ")).uppercase(ES)
            val fl = capa(firma, tp(fNegrita, 8.5f, gris, 0.14f), w - 2 * pad, 2)
            val y0 = pad + 18f
            val x0 = pad + 26f
            val hueco = h - y0 - pad - fl.height - 8f
            val l = titular(q.note.text, w - x0 - pad, hueco, 34f, 10.5f, 12, tinta, fCursiva, 1.02f)
            val yq = y0 + max(0f, (hueco - l.height) / 2.5f)
            pon(l, x0, yq)
            pon(comilla, pad - 2f, yq - 8f)
            pon(fl, x0, min(h - pad - fl.height, yq + l.height + 8f))
        }
    }

    // ------------------------------------------------------------------ Tal día como hoy

    private suspend fun efemeride(d: WDatos, id: Int, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val hoy = LocalDate.now()
        val todas = d.todas
        val exactas = efemerides(todas, hoy)
        val mes = hoy.month.getDisplayName(TextStyle.FULL_STANDALONE, ES)
        // Si hoy no hay, lo de este mes en otros años; y si tampoco, lo último que terminaste
        val (titulo, lista) = when {
            exactas.isNotEmpty() -> "Tal día como hoy" to exactas.map { it.first to "${it.second}" to if (it.second == 1) "año" else "años" }
            else -> {
                val mesAntes = todas.mapNotNull { e -> e.game?.end?.takeIf { it > 0L }?.let { LocalDate.ofEpochDay(it) }?.takeIf { it.monthValue == hoy.monthValue && it.year < hoy.year }?.let { e to hoy.year - it.year } }
                    .sortedBy { it.second }
                if (mesAntes.isNotEmpty()) "Un $mes como este" to mesAntes.map { it.first to "${it.second}" to if (it.second == 1) "año" else "años" }
                else todas.filter { (it.game?.end ?: 0L) > 0L }.sortedByDescending { it.game!!.end }.take(5).map { e ->
                    val dias = (hoy.toEpochDay() - e.game!!.end).toInt().coerceAtLeast(0)
                    e to "$dias" to if (dias == 1) "día" else "días"
                }.let { "Lo último que terminaste" to it }
            }
        }
        if (lista.isEmpty()) return vacio(ctx, "Tal día como hoy", "Aún sin recuerdos", "Cuando termines algo, aquí te recordaré qué pasabas, leías o veías tal día como hoy.", abrir(ctx, "home"), w, h)
        val i = Math.floorMod(estado(ctx, id, "i", 0), lista.size)
        val (par, unidad) = lista[i]
        val (e, num) = par
        val conPortada = w >= 220f
        val img = if (conPortada) imagen(ctx, e.cover, px(ctx, h)) else null
        val zonas = mutableListOf(Zona(0f, 0f, w, h, tocar(d, e), e.name))
        if (lista.size > 1) zonas += Zona(w - 72f, 0f, 72f, 42f, op(ctx, WTipo.EFEMERIDE, id, "sig"), "Otro recuerdo")
        val verbo = when { e.kind.isGame -> "Lo pasaste"; e.kind.isBook -> "Lo leíste"; e.kind.isMovie || e.kind.isTv -> "La viste"; else -> "Lo terminaste" }
        return Pagina(zonas) {
            fondo()
            val pad = 14f
            var x0 = pad
            if (conPortada) {
                val ch = h - 2 * pad
                val cw = min(ch * 0.68f, w * 0.34f)
                portada(img, RectF(pad, pad, pad + cw, pad + ch), e.name)
                x0 = pad + cw + 14f
            }
            val rw = w - x0 - pad
            val corto = when { titulo.startsWith("Tal") -> "Hoy, hace"; titulo.startsWith("Un ") -> "Este mes, hace"; else -> "Terminado hace" }
            seccion(if (anchoAnte(titulo) + 12f > rw - (if (lista.size > 1) 44f else 0f)) corto else titulo, x0, pad + 1f, rw - 34f)
            paginas(i, lista.size, w - pad, pad + 1f)
            val n = capa(num, tp(fTitular, if (h < 150f) 34f else 46f, acento, -0.02f), rw, 1)
            val yN = pad + 16f
            pon(n, x0, yN)
            val nw = n.getLineWidth(0)
            ante(if (unidad == "días") "días" else unidad, x0 + nw + 6f, yN + n.height - 15f, rw - nw - 6f, gris, 9f)
            val pie = 16f
            val yT = yN + n.height + 2f
            val l = titular(e.name, rw, h - yT - pad - pie, 24f, 12f, 3)
            pon(l, x0, yT)
            ante(listOfNotNull(verbo, e.score?.let { "nota $it" }).joinToString(" · "), x0, h - pad - 11f, rw, acento, 8.5f)
        }
    }

    // ------------------------------------------------------------------ ATRIO (la cabecera de la revista)

    private fun marca(d: WDatos, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val hoy = LocalDate.now()
        val fecha = "${hoy.dayOfWeek.getDisplayName(TextStyle.FULL, ES)} ${hoy.dayOfMonth} de ${hoy.month.getDisplayName(TextStyle.FULL, ES)}"
        val nombre = runCatching { d.store.myName }.getOrDefault("").trim()
        return Pagina(listOf(Zona(0f, 0f, w, h, abrir(ctx, "home"), "Abrir la revista"))) {
            // Solo la palabra, sobre el fondo de pantalla (con una sombra suave para que se lea en cualquiera)
            val color = if (nombreEnColor) acentoNombre else if (noche) 0xFFF6F1E7.toInt() else tinta
            val sombra = if (noche) 0x99000000.toInt() else 0x55FFFFFF
            val pie = if (h >= 84f) 16f else 0f
            val p = tp(fTitular, 10f, color, -0.03f)
            // El tamaño que llena el ancho (y cabe en alto)
            val ancho = p.measureText("POLARIS")
            val cuadro = 0.16f
            var s = min((w - 8f) / (ancho / 10f * (1f + cuadro)), (h - pie - 4f) / 0.95f)
            s = s.coerceAtLeast(10f)
            val tpa = tp(fTitular, s, color, -0.03f).apply { setShadowLayer(s * 0.06f, 0f, s * 0.02f, sombra) }
            val fm = tpa.fontMetrics
            val tw = tpa.measureText("POLARIS")
            val total = tw + s * cuadro
            val x = (w - total) / 2
            val capH = s * 0.72f
            val base = (h - pie) / 2 + capH / 2
            c.drawText("POLARIS", x, base, tpa)
            // El punto de «JONSU.», en el acento (como en el icono y la cabecera)
            c.drawText(".", x + tw, base, tp(fTitular, s, acentoFoto).apply { setShadowLayer(s * 0.06f, 0f, s * 0.02f, sombra) })
            if (pie > 0f) {
                val texto = (if (nombre.isNotEmpty()) "La revista de $nombre · " else "") + fecha
                val l = capa(texto.uppercase(ES), tp(fNegrita, 8.5f, color, 0.2f).apply { setShadowLayer(2f, 0f, 0.6f, sombra) }, w - 8f, 1, 1f, Layout.Alignment.ALIGN_CENTER)
                pon(l, 4f, min(h - l.height - 2f, base + fm.descent * 0.4f + 2f))
            }
        }.transparente()
    }

    /** ATRIO en papel: la cabecera de la portada de la revista (el nombre, el número del día y la fecha). */
    private fun marcaPapel(d: WDatos, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val hoy = LocalDate.now()
        val fecha = "${hoy.dayOfWeek.getDisplayName(TextStyle.FULL, ES)} ${hoy.dayOfMonth} de ${hoy.month.getDisplayName(TextStyle.FULL, ES)}"
        val nombre = runCatching { d.store.myName }.getOrDefault("").trim()
        return Pagina(listOf(Zona(0f, 0f, w, h, abrir(ctx, "home"), "Abrir la revista"))) {
            fondo()
            val pad = if (h < 90f) 12f else 16f
            // Lo de debajo del nombre, según el sitio: la línea del número y la fecha; y la entradilla si cabe
            val conLinea = h >= 70f
            val conEntradilla = h >= 140f && nombre.isNotEmpty()
            val bajo = (if (conLinea) 22f else 0f) + (if (conEntradilla) 24f else 0f)
            val alto = h - 2 * pad - bajo
            // Dirección C: «JONSU.» en un bloque de la tinta (crema), con letra del color del papel y el punto en el acento
            val p = tp(fTitular, 10f, papel, -0.015f)
            val s = min((w - 2 * pad) / (p.measureText("POLARIS.") / 10f), alto / 0.86f).coerceAtLeast(10f)
            val tpa = tp(fTitular, s, papel, -0.015f)
            val capH = s * 0.72f
            val base = pad + capH + (alto - capH * 1.1f).coerceAtLeast(0f) / 2
            c.drawRect(0f, 0f, w, base + s * 0.18f + 2f, lleno(tinta))
            val tw = tpa.measureText("POLARIS")
            c.drawText("POLARIS", pad, base, tpa)
            c.drawText(".", pad + tw, base, tp(fTitular, s, acentoLegible(androidx.compose.ui.graphics.Color(acentoBloque), androidx.compose.ui.graphics.Color(tinta), androidx.compose.ui.graphics.Color(papel)).toArgb(), -0.015f))
            var y = base + s * 0.18f + 8f
            if (conLinea) {
                val iz = "Nº ${hoy.dayOfYear}"
                ante(iz, pad, y, w / 2, tinta, 8.5f)
                val sitio = w - 2 * pad - anchoAnte(iz, 8.5f) - 12f
                val corta = "${hoy.dayOfWeek.getDisplayName(TextStyle.SHORT, ES).trimEnd('.')} ${hoy.dayOfMonth} ${hoy.month.getDisplayName(TextStyle.SHORT, ES).trimEnd('.')}"
                ante(if (anchoAnte(fecha, 8.5f) > sitio) corta else fecha, pad + anchoAnte(iz, 8.5f) + 12f, y, w - 2 * pad - anchoAnte(iz, 8.5f) - 12f, tinta, 8.5f, Layout.Alignment.ALIGN_OPPOSITE)
                y += 14f
                c.drawRect(pad, y, w - pad, y + 0.6f, lleno(tinta))
                y += 6f
            }
            if (conEntradilla) {
                val pe = tp(fCursiva, 13f, gris)
                val larga = "La colección de $nombre, al día"
                pon(capa(if (pe.measureText(larga) > w - 2 * pad) "La colección de $nombre" else larga, pe, w - 2 * pad, 1), pad, y)
            }
        }
    }

    // ------------------------------------------------------------------ ¿Y ahora qué? (algo de tu lista)

    private suspend fun siguiente(d: WDatos, id: Int, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val lista = d.todas.filter { it.play?.status == 0 }.sortedBy { (it.id * 2654435761L xor it.kind.id.toLong()) and 0xFFFFFF }
        if (lista.isEmpty()) return vacio(ctx, "¿Y ahora qué?", "Tu lista está vacía", "Apunta lo que quieras jugar, leer o ver y aquí te propondré qué empezar.", abrir(ctx, "home"), w, h)
        // Una propuesta distinta cada día (y la que quieras con «Otra»)
        val i = Math.floorMod(LocalDate.now().toEpochDay() + estado(ctx, id, "i", 0), lista.size.toLong()).toInt()
        val e = lista[i]
        val compacto = w < 200f && h < 200f
        val img = imagen(ctx, e.cover, px(ctx, if (compacto) max(w, h) else h))
        val pad = 14f
        val zonas = mutableListOf(
            Zona(0f, 0f, w, h, abrir(ctx, "item:${e.kind.id}:${e.id}"), e.name),
            Zona(0f, h - 40f, w * 0.55f, 40f, abrir(ctx, "empezar:${e.kind.id}:${e.id}"), "Empezar ${e.name}")
        )
        if (lista.size > 1) zonas += Zona(w - 86f, h - 40f, 86f, 40f, op(ctx, WTipo.SIGUIENTE, id, "sig"), "Otra propuesta")
        val empezar = when { e.kind.isBook -> "Empezar a leer"; e.kind.isGame -> "Empezar a jugar"; e.kind.isMovie || e.kind.isTv -> "Ver ahora"; else -> "Empezar" }
        return Pagina(zonas) {
            if (compacto) {
                portada(img, RectF(0f, 0f, w, h), e.name, 0f, false); reborde = 0xCCFFFFFF.toInt()
                velo(h * 0.15f, h, 0x00000000, 0xF0000000.toInt(), 0x99000000.toInt())
                velo(0f, 46f, 0xA0000000.toInt(), 0x00000000)
                seccion("¿Y ahora qué?", pad, pad, w - 2 * pad, 0xFFFFFFFF.toInt(), acentoFoto)
                val l = titular(e.name, w - 2 * pad, h * 0.42f, 24f, 12f, 3, 0xFFFFFFFF.toInt())
                pon(l, pad, h - pad - 22f - l.height)
                ante("Empezar \u00A0→", pad, h - pad - 11f, w * 0.6f, acentoFoto, 8.5f)
                if (lista.size > 1) ante("Otra  ›", w - pad - 60f, h - pad - 11f, 60f, 0xCCFFFFFF.toInt(), 8.5f, Layout.Alignment.ALIGN_OPPOSITE)
                return@Pagina
            }
            fondo()
            val ch = h - 2 * pad
            val cw = min(ch * 0.68f, w * 0.34f)
            portada(img, RectF(pad, pad, pad + cw, pad + ch), e.name)
            val x0 = pad + cw + 14f
            val rw = w - x0 - pad
            seccion("¿Y ahora qué?", x0, pad + 1f, rw)
            val meta = listOf(e.kind.title, e.creator).filter { it.isNotBlank() }.joinToString(" · ")
            val y0 = pad + 20f
            val l = titular(e.name, rw, h - y0 - pad - 30f - 16f, (h * 0.19f).coerceIn(30f, 46f), 13f, 3)
            pon(l, x0, y0)
            pon(capa(meta, tp(fCursiva, 12f, gris), rw, 1), x0, y0 + l.height + 4f)
            c.drawRect(x0, h - pad - 22f, w - pad, h - pad - 21.4f, lleno(linea))
            ante("$empezar \u00A0→", x0, h - pad - 12f, rw * 0.7f, acento)
            if (lista.size > 1) ante("Otra  ›", w - pad - 70f, h - pad - 12f, 70f, gris, 9f, Layout.Alignment.ALIGN_OPPOSITE)
        }
    }

    // ------------------------------------------------------------------ Tu actividad (racha y mapa de días)

    /**
     * Lo de cada día con la regla común de la racha ([Racha]): lo leído en Marfil (y en el lector que tenía Atrio), lo jugado en Hiedra
     * y lo escrito en Cobalto. Un día que no cuenta vale 0; uno que cuenta, sus minutos (leído + jugado, y unas 20 palabras por minuto
     * para lo escrito: solo para lo oscuro de su casilla), al menos 1.
     */
    fun minutosPorDia(d: WDatos): Map<LocalDate, Int> {
        val leido = HashMap<Long, Long>(); val jugado = HashMap<Long, Long>()
        Hermanas.leidoPorDia(d.ctx).forEach { (dia, m) -> leido.merge(dia, m.values.sum(), Long::plus) }
        Hermanas.jugadoPorDia(d.ctx).forEach { (dia, m) -> jugado.merge(dia, m.values.sum(), Long::plus) }
        val palabras = Hermanas.palabras(d.ctx)
        // Lo leído con el lector que tenía Atrio (libros de antes de Marfil)
        d.kinds.filter { it.isBook }.forEach { k -> d.de(k).forEach { e ->
            val st = BookFiles.state(d.ctx, e.id).optJSONObject("stats")?.optJSONObject("days")
            st?.keys()?.forEach { key -> runCatching { LocalDate.parse(key).toEpochDay() }.getOrNull()?.let { leido.merge(it, st.optLong(key), Long::plus) } }
        } }
        return minutosDe(leido, jugado, palabras)
    }

    /** La cuenta de [minutosPorDia], pura (se prueba). */
    fun minutosDe(leido: Map<Long, Long>, jugado: Map<Long, Long>, palabras: Map<Long, Int>): Map<LocalDate, Int> {
        val m = HashMap<LocalDate, Int>()
        for (dia in leido.keys + jugado.keys + palabras.keys) {
            val l = leido[dia] ?: 0L; val j = jugado[dia] ?: 0L; val p = palabras[dia] ?: 0
            if (!(Racha.cuentaTiempo(l) || Racha.cuentaTiempo(j) || Racha.cuentaPalabras(p))) continue
            m[LocalDate.ofEpochDay(dia)] = (((l + j) / 60_000L).toInt() + p / 20).coerceAtLeast(1)
        }
        return m
    }

    /** Días seguidos que cuentan (la regla común, [Racha]: si hoy aún no, desde ayer). */
    fun racha(m: Map<LocalDate, Int>, hoy: LocalDate = LocalDate.now()): Int = Racha.dias(hoy.toEpochDay()) { (m[LocalDate.ofEpochDay(it)] ?: 0) > 0 }

    private fun actividad(d: WDatos, w: Float, h: Float): Pagina {
        val ctx = d.ctx
        val m = minutosPorDia(d)
        val hoy = LocalDate.now()
        val r = racha(m, hoy)
        val lunes = hoy.minusDays((hoy.dayOfWeek.value - 1).toLong())
        val semana = (0..6).sumOf { m[lunes.plusDays(it.toLong())] ?: 0 }
        return Pagina(listOf(Zona(0f, 0f, w, h, abrir(ctx, "diario:0"), "Tu actividad: $r días seguidos"))) {
            fondo()
            val pad = 14f
            val ancho = w >= 250f
            val colW = if (ancho) 104f else w - 2 * pad
            seccion("Tu actividad", pad, pad, colW)
            val big = capa("$r", tp(fTitular, if (h < 150f) 40f else (h * 0.3f).coerceIn(52f, 80f), if (r > 0) acento else gris, -0.02f), colW, 1)
            pon(big, pad, pad + 14f)
            ante(if (r == 1) "día seguido" else "días seguidos", pad, pad + 16f + big.height, colW, tinta, 8.5f)
            val sem = if (semana >= 60) "${semana / 60} h esta semana" else "$semana min esta semana"
            if (ancho) ante(sem, pad, h - pad - 11f, colW, gris, 8f)
            fun color(v: Int) = when {
                v <= 0 -> linea
                v < 20 -> (acento and 0x00FFFFFF) or 0x55000000
                v < 60 -> (acento and 0x00FFFFFF) or 0x99000000.toInt()
                v < 120 -> (acento and 0x00FFFFFF) or 0xCC000000.toInt()
                else -> acento
            }
            if (!ancho) {
                // Pequeño: las dos últimas semanas, de lunes a domingo
                val cel = min((w - 2 * pad) / 7f, 16f)
                val y0 = h - pad - cel * 2
                for (f in 0..1) for (k in 0..6) {
                    val dia = lunes.minusWeeks((1 - f).toLong()).plusDays(k.toLong())
                    val x = pad + k * cel
                    val y = y0 + f * cel
                    val g = cel * 0.16f
                    if (dia.isAfter(hoy)) { c.drawRoundRect(x + g, y + g, x + cel - g, y + cel - g, cel * 0.22f, cel * 0.22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f; color = linea }); continue }
                    c.drawRoundRect(x + g, y + g, x + cel - g, y + cel - g, cel * 0.22f, cel * 0.22f, lleno(color(m[dia] ?: 0)))
                    if (dia == hoy) c.drawRoundRect(x + g, y + g, x + cel - g, y + cel - g, cel * 0.22f, cel * 0.22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; this.color = tinta })
                }
                return@Pagina
            }
            // El mapa: una columna por semana, de lunes a domingo, como un cuaderno de cuadrícula
            val gx = if (ancho) pad + colW + 12f else pad
            val gy = pad + 2f
            val gw = w - pad - gx
            val gh = h - pad - 14f - gy
            if (gh < 20f) return@Pagina
            val celda = min(gh / 7f, 26f)
            val semanas = (gw / celda).toInt().coerceIn(4, 53)
            val cel = min(celda, gw / semanas)
            val g = max(1.2f, cel * 0.16f)
            val x1 = w - pad - semanas * cel
            val inicio = lunes.minusWeeks((semanas - 1).toLong())
            for (sm in 0 until semanas) for (dd in 0 until 7) {
                val dia = inicio.plusDays((sm * 7 + dd).toLong())
                if (dia.isAfter(hoy)) continue
                val v = m[dia] ?: 0
                val tono = color(v)
                val x = x1 + sm * cel
                val y = gy + dd * cel
                c.drawRoundRect(x + g / 2, y + g / 2, x + cel - g / 2, y + cel - g / 2, cel * 0.22f, cel * 0.22f, lleno(tono))
                if (dia == hoy) c.drawRoundRect(x + g / 2, y + g / 2, x + cel - g / 2, y + cel - g / 2, cel * 0.22f, cel * 0.22f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = tinta })
            }
            if (ancho) {
                val mes = inicio.month.getDisplayName(TextStyle.SHORT, ES).trimEnd('.')
                ante(mes, x1, h - pad - 10f, 60f, gris, 7.5f)
                ante("hoy", w - pad - 40f, h - pad - 10f, 40f, gris, 7.5f, Layout.Alignment.ALIGN_OPPOSITE)
            }
        }
    }
}

/** El repintado de los widgets al cambiar el día ([Widgets.programaMedianoche]); al acabar deja puesto el de la noche siguiente. */
class MedianocheWorker(ctx: Context, p: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        runCatching { withTimeoutOrNull(60_000L) { Widgets.pintarTodos(applicationContext) } }
        Widgets.programaMedianoche(applicationContext, otraVez = true)
        return Result.success()
    }
}
