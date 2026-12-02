package com.gonzalo.marfil

import kotlinx.coroutines.launch
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Bundle
import android.view.ActionMode
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.io.ByteArrayInputStream

/** El lector: una página web propia (assets/lector) que pinta el libro a pantalla completa. */
class LectorActivity : ComponentActivity() {
    companion object {
        /** Cuándo se ha cerrado sola la página del lector en el último minuto (para no reabrirla sin fin). */
        private val caidas = mutableListOf<Long>()
        /** [goto]: abrir directamente en ese punto (el de un subrayado). */
        fun abrir(ctx: Context, id: String, goto: String? = null) {
            ctx.startActivity(Intent(ctx, LectorActivity::class.java).putExtra("id", id).putExtra("goto", goto)
                .addFlags(if (ctx is Activity) 0 else Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        /** Tipo de archivo por la extensión (el WebView es estricto con los módulos de JavaScript). */
        fun mime(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
            "html" -> "text/html"
            "js", "mjs" -> "text/javascript"
            "css" -> "text/css"
            "json" -> "application/json"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "pdf" -> "application/pdf"
            "epub" -> "application/epub+zip"
            else -> "application/octet-stream"
        }
    }

    private lateinit var web: WebView
    /** La página del lector se ha cerrado por su cuenta (ver onRenderProcessGone): ese WebView ya no sirve. */
    private var webMuerta = false
    private var id = ""
    private var uri: Uri? = null

    // Leer en voz alta: la voz de Android. Lo que se pide antes de que esté lista, espera en [pending].
    private var tts: android.speech.tts.TextToSpeech? = null
    private var ttsReady = false
    private var pending: (() -> Unit)? = null
    // La última frase pedida mientras la voz arrancaba (si no arranca, se le contesta con error a esa)
    private var pendingUid: String? = null

    // El «foco de audio»: al leer en voz alta se pide (la música de otra app se calla) y, si otra lo toma (una llamada, el navegador
    // del coche, otra app que suena), la lectura se pausa en vez de seguir sonando por encima.
    private var foco: android.media.AudioFocusRequest? = null
    private val alCambiarFoco = android.media.AudioManager.OnAudioFocusChangeListener { c ->
        if (c == android.media.AudioManager.AUDIOFOCUS_LOSS || c == android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT || c == android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
            runOnUiThread { if (::web.isInitialized && !webMuerta) web.evaluateJavascript("window.atrioVozPausa && atrioVozPausa()", null) }
    }
    // (se suelta un momento después de callar: saltar de frase calla y vuelve a hablar, y soltarlo ahí dejaría sonar la música un instante)
    private val soltarFoco = Runnable { sueltaFoco() }
    private fun pideFoco() {
        handler.removeCallbacks(soltarFoco)
        if (foco != null) return
        val am = getSystemService(AUDIO_SERVICE) as? android.media.AudioManager ?: return
        val r = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setOnAudioFocusChangeListener(alCambiarFoco, android.os.Handler(mainLooper)).build()
        if (runCatching { am.requestAudioFocus(r) }.getOrNull() == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED) foco = r
    }
    private fun sueltaFoco() {
        val r = foco ?: return; foco = null
        runCatching { (getSystemService(AUDIO_SERVICE) as? android.media.AudioManager)?.abandonAudioFocusRequest(r) }
    }

    private fun speakNow(text: String, uid: String, rate: Float, lang: String) {
        val t = tts
        if (t == null || !ttsReady) {
            pending = { speakNow(text, uid, rate, lang) }
            pendingUid = uid
            // El aviso de «lista» se atiende en el siguiente paso del hilo principal: si no hay motor de voz llega
            // dentro del propio constructor, antes de que [tts] tenga la voz nueva
            if (t == null) tts = android.speech.tts.TextToSpeech(this) { status -> android.os.Handler(mainLooper).post { ttsInit(status) } }
            return
        }
        // El idioma del libro, si el móvil tiene esa voz (si no, la que tenga por defecto)
        val loc = java.util.Locale.forLanguageTag(lang.ifBlank { "es" })
        if (t.isLanguageAvailable(loc) >= android.speech.tts.TextToSpeech.LANG_AVAILABLE && t.voice?.locale?.language != loc.language) t.language = loc
        t.setSpeechRate(rate.coerceIn(0.5f, 2.5f))
        pideFoco()
        // Android no lee de una vez más de getMaxSpeechInputLength() letras: una frase larguísima va en trozos
        // (solo el último lleva el id que espera el lector; los de antes no los mira)
        val max = (android.speech.tts.TextToSpeech.getMaxSpeechInputLength() - 1).coerceAtLeast(100)
        val parts = if (text.length <= max) listOf(text) else text.chunked(max)
        var ok = true
        parts.forEachIndexed { i, part ->
            val last = i == parts.lastIndex
            val r = t.speak(part, if (i == 0) android.speech.tts.TextToSpeech.QUEUE_FLUSH else android.speech.tts.TextToSpeech.QUEUE_ADD,
                null, if (last) uid else "$uid.$i")
            if (r != android.speech.tts.TextToSpeech.SUCCESS) ok = false
        }
        // Si no se ha podido ni poner en cola, no llegará ningún aviso: se contesta ya con error
        if (!ok) spoken(uid, true)
    }

    private fun ttsInit(status: Int) {
        if (tts == null) return // ya se ha cerrado el lector
        ttsReady = status == android.speech.tts.TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { spoken(utteranceId, false) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { spoken(utteranceId, true) }
                override fun onError(utteranceId: String?, errorCode: Int) { spoken(utteranceId, true) }
            })
            val p = pending; pending = null; pendingUid = null
            p?.invoke()
        } else {
            // No hay motor de voz (o no arranca): se suelta para volver a intentarlo la próxima vez
            val u = pendingUid
            pending = null; pendingUid = null
            tts?.shutdown(); tts = null
            spoken(u, true)
        }
    }

    private fun spoken(uid: String?, error: Boolean) = runOnUiThread {
        if (::web.isInitialized && uid != null) web.evaluateJavascript("window.atrioSpoken && atrioSpoken(${JSONObject.quote(uid)}, $error)", null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private val ambito = kotlinx.coroutines.MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Si Android cerró la app por detrás y la restaura, el libro se abre donde ibas, no otra vez en el subrayado desde el que se abrió
        if (savedInstanceState != null) intent.removeExtra("goto")
        // Con un libro abierto, la versión nueva no se instala (Android cerraría la app y te sacaría del libro)
        Actualizador.ocupada++
        id = intent.getStringExtra("id").orEmpty()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // La página también bajo la cámara / la franja de la barra de estado: con las barras ocultas, Android deja por
        // defecto esa zona en negro (ahí van ahora la hora y la batería)
        window.attributes = window.attributes.also {
            it.layoutInDisplayCutoutMode = if (android.os.Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        window.statusBarColor = AColor.TRANSPARENT
        window.navigationBarColor = AColor.TRANSPARENT
        // Desde el primer fotograma, el fondo del tema que usas (si no, al abrir con Negro se veía un destello claro). Ese primer fotograma
        // es solo ese color y sale enseguida: al tocar el widget, el lector se abre al momento con su animación, en vez de quedarse un rato
        // la pantalla de inicio y cambiar de golpe. El libro, el WebView y la biblioteca se montan justo después y el libro aparece
        // fundiéndose cuando ya está en su sitio.
        Skin.cargar(applicationContext)
        val tema0 = (EstadoLectura.estado(this, id).optJSONObject("settings")
            ?: runCatching { JSONObject(getSharedPreferences("lector", MODE_PRIVATE).getString("ajustes", "{}") ?: "{}") }.getOrNull())?.optString("theme").orEmpty()
        bg0 = AColor.parseColor(themeBg(tema0))
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg0))
        marco = android.widget.FrameLayout(this).also { it.setBackgroundColor(bg0) }
        setContentView(marco)
        // Mau, leyendo contigo: abajo, encima de la línea de estado del lector (que va sobre el hueco de la barra de Android, aunque
        // esté oculta, más 10 px y su letra), para no tapar lo que queda del capítulo ni el porcentaje
        com.gonzalo.familia.MauMovil.pon(this, "marfil", com.gonzalo.mau.Lugar.LEYENDO, margenAbajo = (abajoDelSistema() + 30f).dp)
        bars(false)
        window.decorView.viewTreeObserver.registerFrameCommitCallback { montar() }
        // (por si ese fotograma tarda: no se espera más de medio segundo)
        handler.postDelayed({ montar() }, 500)
    }

    /** Lo que ocupa abajo la barra de Android aunque esté oculta (en dp), como `--safe-bottom` del lector; sin saberlo, la de tres botones. */
    private fun abajoDelSistema(): Float {
        if (android.os.Build.VERSION.SDK_INT < 30) return 48f
        val t = android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()
        return runCatching { windowManager.currentWindowMetrics.windowInsets.getInsetsIgnoringVisibility(t).bottom / resources.displayMetrics.density }.getOrDefault(48f)
    }

    // ---- Mau: lo que le cuenta el lector (las páginas que quedan del capítulo, el rato seguido leyendo, el objetivo del día, la hora)
    private val mau = MauLectura()
    /** El día de la última vez que se miró si es tarde (para no preguntarlo en cada página). */
    @Volatile private var tardeMirada = ""
    /** Lo leído hoy en los demás libros (se mira una vez al día: mientras lees aquí, solo cambia este) y de qué día es. */
    @Volatile private var otrosHoy = 0L
    @Volatile private var otrosDia = ""
    /** Si el objetivo de hoy ya estaba cumplido la última vez que se miró (null: aún no se ha mirado: lo de antes de abrir no avisa). */
    @Volatile private var objetivoCumplido: Boolean? = null
    /** Si Mau se ha apartado porque hay algo abierto abajo (el menú, un panel). */
    private var mauFuera = false

    /** ¿Has llegado hoy a tu objetivo de lectura (todos tus libros, como la portada), con [o] el estado de este libro? Al pasarlo, Mau lo celebra. */
    private fun miraObjetivo(o: JSONObject) {
        val meta = runCatching { Ajustes.metaLectura(this) }.getOrDefault(0)
        if (meta <= 0) { objetivoCumplido = null; return }
        val hoy = java.time.LocalDate.now().toString()
        if (otrosDia != hoy) {
            otrosHoy = Biblioteca.libros.toList().filter { it.id != id }.sumOf { EstadoLectura.estado(this, it.id).optJSONObject("stats")?.optJSONObject("days")?.optLong(hoy) ?: 0L }
            otrosDia = hoy; objetivoCumplido = null
        }
        val cumplido = otrosHoy + (o.optJSONObject("stats")?.optJSONObject("days")?.optLong(hoy) ?: 0L) >= meta * 60_000L
        val antes = objetivoCumplido
        objetivoCumplido = cumplido
        if (antes == false && cumplido) MauLector.objetivo()
    }

    private var bg0 = AColor.BLACK
    private lateinit var marco: android.widget.FrameLayout
    private var montado = false
    private var libroVisible = false
    /** El libro, a la vista: se funde sobre el fondo en cuanto está colocado en tu página (o, por si acaso, a los 4,5 s). */
    private fun mostrarLibro() {
        if (libroVisible || !::web.isInitialized) return
        libroVisible = true
        web.animate().alpha(1f).setDuration(240).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
    }

    /** Todo lo que pesa (la biblioteca y la cuenta, el WebView y el libro), una vez, tras el primer fotograma. */
    private fun montar() {
        if (montado || isFinishing || isDestroyed) return
        montado = true
        // El actualizador se pone en marcha también si se entra directamente aquí (desde el widget), sin pasar por la portada
        Actualizador.init(applicationContext)
        // (si se abre desde un widget con la app cerrada, hay que cargar la biblioteca y la cuenta antes)
        iniciar(applicationContext)
        uri = EstadoLectura.archivo(this, id)?.let { Uri.parse(it) }
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/") { path ->
                try { WebResourceResponse(mime(path), "utf-8", assets.open(path)) } catch (e: Exception) { null }
            }
            .addPathHandler("/libro/") { path ->
                val u = uri ?: return@addPathHandler WebResourceResponse("text/plain", "utf-8", 404, "No hay libro", null, ByteArrayInputStream(ByteArray(0)))
                try {
                    val input = contentResolver.openInputStream(u) ?: throw IllegalStateException()
                    WebResourceResponse(mime(path), null, 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), input)
                } catch (e: Exception) {
                    WebResourceResponse("text/plain", "utf-8", 404, "No se puede leer", null, ByteArrayInputStream(ByteArray(0)))
                }
            }
            .build()
        web = object : WebView(this) {
            // El menú de copiar/compartir de Android se abre vacío: el lector tiene el suyo (subrayar, nota, copiar…).
            // Ojo: devolver null aquí hace que el WebView cancele la selección al momento; hay que dejarlo abrir.
            override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? =
                super.startActionMode(emptyMenu(callback), type)
            override fun startActionMode(callback: ActionMode.Callback?): ActionMode? =
                super.startActionMode(emptyMenu(callback))
        }
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.setBackgroundColor(bg0)
        // El brillo se cambia deslizando por el borde izquierdo: ahí, en el centro, que no salte el gesto de «atrás» de
        // Android (Android deja apartar como mucho 200 dp de alto por borde; arriba y abajo, «atrás» sigue funcionando)
        if (android.os.Build.VERSION.SDK_INT >= 29) web.addOnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ ->
            val d = v.resources.displayMetrics.density
            val cy = (bottom - top) / 2; val medio = (100 * d).toInt()
            v.systemGestureExclusionRects = listOf(android.graphics.Rect(0, cy - medio, (56 * d).toInt(), cy + medio))
        }
        // (invisible hasta que el libro está en su sitio: así no se ve cómo se monta)
        web.alpha = 0f
        handler.postDelayed({ mostrarLibro() }, 4500)
        web.webChromeClient = object : WebChromeClient() {
            // La consola del lector va al registro de Android (adb logcat -s MarfilLector)
            override fun onConsoleMessage(m: android.webkit.ConsoleMessage): Boolean {
                android.util.Log.i("MarfilLector", "${m.messageLevel()} ${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                return true
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = loader.shouldInterceptRequest(request.url)
            override fun onPageFinished(view: WebView, url: String) { pushInsets(); pushBattery() }
            // Android puede cerrar lo que dibuja la página del lector (con un libro grande o el móvil justo de memoria), o se le puede caer.
            // Sin atenderlo, Android cierra la app entera: te sacaba del libro sin tocar nada. Ahora se vuelve a abrir el libro donde ibas.
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                android.util.Log.w("MarfilLector", "se ha cerrado la página del lector (" + (if (detail.didCrash()) "fallo" else "Android, por memoria") + ")")
                webMuerta = true
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                runCatching { view.destroy() }
                if (isFinishing || isDestroyed) return true
                val ahora = android.os.SystemClock.uptimeMillis()
                caidas.removeAll { ahora - it > 60_000L }; caidas.add(ahora)
                if (caidas.size > 2) {
                    // (si se cae una y otra vez al abrirlo, no se reintenta sin fin)
                    caidas.clear()
                    android.widget.Toast.makeText(applicationContext, "El lector se ha cerrado varias veces seguidas con este libro. Vuelve a abrirlo en un momento.", android.widget.Toast.LENGTH_LONG).show()
                    finish()
                } else {
                    intent.removeExtra("goto")   // (a donde ibas, no al sitio al que te llevó el enlace al abrirlo)
                    recreate()
                }
                return true
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                // Los capítulos se cargan en iframes con direcciones blob:/data:/about: — eso no se toca.
                // Solo los enlaces web de verdad, en la página principal, se abren fuera (en el navegador).
                if (!request.isForMainFrame || u.scheme !in setOf("http", "https") || u.host == "appassets.androidplatform.net") return false
                fuera(Intent(Intent.ACTION_VIEW, u))
                return true
            }
        }
        web.addJavascriptInterface(Bridge(), "Atrio")
        marco.addView(web, android.widget.FrameLayout.LayoutParams(-1, -1))
        // El lector necesita un WebView reciente (se actualiza solo desde Google Play)
        val wv = androidx.webkit.WebViewCompat.getCurrentWebViewPackage(this)
        val major = wv?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0
        if (major in 1..99) android.widget.Toast.makeText(
            this, "Tu WebView es antiguo (versión $major): actualiza «Android System WebView» en Google Play si el libro no se abre.",
            android.widget.Toast.LENGTH_LONG
        ).show()
        // Antes de abrir: lo último que leíste, subrayaste o marcaste en otro dispositivo (como mucho 2,5 s de espera)
        ambito.launch {
            SincroP.alAbrir(applicationContext, id)
            web.loadUrl("https://appassets.androidplatform.net/assets/lector/index.html")
        }
        // Atrás cierra primero lo que haya abierto encima (una nota, un panel, el menú); con nada encima, pulsado dos
        // veces seguidas sale del libro (una sola vez no, para no salir sin querer)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!::web.isInitialized) { salir(); return }
                web.evaluateJavascript("window.atrioBack ? atrioBack() : false") { r ->
                    if (r == "true") return@evaluateJavascript
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - atrasEn < 2200) web.evaluateJavascript("window.atrioPausa && atrioPausa(true)") { salir() }
                    else { atrasEn = now; android.widget.Toast.makeText(this@LectorActivity, "Pulsa atrás otra vez para salir del libro", android.widget.Toast.LENGTH_SHORT).show() }
                }
            }
        })
        // El WebView no le dice al CSS cuánto ocupan la barra de estado y la de navegación: se lo decimos nosotros,
        // para que las barras del lector no queden debajo de la hora ni de los botones de Android.
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(web) { _, ins ->
            val d = resources.displayMetrics.density
            val sys = ins.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            // (solo si cambian: volver a aplicarlos recoloca el texto)
            if (sys.top / d != safeTop || sys.bottom / d != safeBottom) {
                safeTop = sys.top / d; safeBottom = sys.bottom / d
                pushInsets()
            }
            ins
        }
    }

    /** El menú de selección de Android, pero sin opciones (y sin barra visible): la selección se mantiene. */
    private fun emptyMenu(cb: ActionMode.Callback?): ActionMode.Callback = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: android.view.Menu): Boolean { cb?.onCreateActionMode(mode, menu); menu.clear(); return true }
        override fun onPrepareActionMode(mode: ActionMode, menu: android.view.Menu): Boolean { cb?.onPrepareActionMode(mode, menu); menu.clear(); return true }
        override fun onActionItemClicked(mode: ActionMode, item: android.view.MenuItem): Boolean = false
        override fun onDestroyActionMode(mode: ActionMode) { cb?.onDestroyActionMode(mode) }
        override fun onGetContentRect(mode: ActionMode, view: View, outRect: android.graphics.Rect) {
            if (cb is ActionMode.Callback2) cb.onGetContentRect(mode, view, outRect) else super.onGetContentRect(mode, view, outRect)
        }
    }

    private var safeTop = 0f
    private var safeBottom = 0f

    private fun pushInsets() {
        if (!::web.isInitialized) return
        // (antes de que cargue la página aún no hay documento: entonces no se hace nada y llega en onPageFinished)
        web.evaluateJavascript(
            "if (document.documentElement) {" +
                "document.documentElement.style.setProperty('--safe-top','${safeTop}px');" +
                "document.documentElement.style.setProperty('--safe-bottom','${safeBottom}px');" +
                "window.atrioInsets && atrioInsets() }", null
        )
    }

    /**
     * Los ajustes con los que se abre un libro: los suyos (que viajan con él a tus otros dispositivos) encima de los
     * de este dispositivo; así, un libro que llega de otro sin tamaño de letra ni brillo usa los de aquí.
     */
    private fun ajustesDe(o: JSONObject): JSONObject {
        val base = runCatching { JSONObject(getSharedPreferences("lector", MODE_PRIVATE).getString("ajustes", "{}") ?: "{}") }.getOrElse { JSONObject() }
        return AjustesLector.paraAbrir(base, o.optJSONObject("settings"))
    }

    /** Dónde se abre el libro: lo más lejos que has llegado en cualquier dispositivo (o, si no hay, donde lo dejaste aquí). */
    private fun empiezaEn(o: JSONObject): Pair<String?, Double> {
        val best = o.optDouble("bestFrac", 0.0)
        return if (best > 0.0 && best >= o.optDouble("fraction", 0.0) && o.optString("bestCfi").isNotBlank()) o.optString("bestCfi") to best
        else o.optString("cfi") to o.optDouble("fraction", 0.0)
    }

    /** El fondo de cada tema del lector (el mismo que en lector.css). */
    private fun themeBg(t: String) = when (t) {
        "sepia" -> "#F1E6CF"; "gris" -> "#2B2D31"; "noche" -> "#121317"; "negro" -> "#000000"
        // El tema de la app (granate…): el fondo de color que hayas elegido
        "app" -> String.format("#%06X", Skin.tones.paper and 0xFFFFFF)
        else -> "#FBF8F1"
    }


    /** «Bajar volumen» pasa página (no leyendo PDF/cómics hacia abajo: ahí baja el volumen). */
    @Volatile private var volumeTurns = true

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // (el WebView se monta después del primer fotograma: una tecla de volumen en ese medio segundo cerraba la app)
        if (!volumeTurns || !::web.isInitialized) return super.onKeyDown(keyCode, event)
        // Volumen para pasar página
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) { web.evaluateJavascript("window.atrioPage && atrioPage(1)", null); return true }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) { web.evaluateJavascript("window.atrioPage && atrioPage(-1)", null); return true }
        return super.onKeyDown(keyCode, event)
    }

    // (Sin «Fijar pantalla»: Android obliga a confirmarlo con su aviso cada vez. Atrás no saca del libro y las
    // barras del sistema siguen ocultas; de él se sale con ✕ en el menú, que se abre tocando el centro.)

    /** Abrir otra app (compartir, el navegador). */
    private fun fuera(i: Intent) { try { startActivity(i) } catch (e: Exception) { } }

    private var atrasEn = 0L

    /** Al cerrar el libro, lo que llevas hoy: «Hoy has leído 25 min · vas por el 34 %». */
    private fun salir() {
        resumenDeHoy()?.let { android.widget.Toast.makeText(applicationContext, it, android.widget.Toast.LENGTH_SHORT).show() }
        finish()
    }

    private fun resumenDeHoy(): String? {
        val o = EstadoLectura.estado(this, id)
        val ms = o.optJSONObject("stats")?.optJSONObject("days")?.optLong(java.time.LocalDate.now().toString()) ?: 0L
        val min = ms / 60000L
        if (min < 1) return null
        val pct = (o.optDouble("fraction", 0.0) * 100).toInt()
        return "Hoy has leído ${readTime(min)}" + if (pct in 1..99) " · vas por el $pct %" else ""
    }

    // El tiempo leído se para al salir a otra app o apagar la pantalla (salvo si te lo está leyendo en voz alta)
    override fun onPause() {
        super.onPause()
        if (::web.isInitialized && tts?.isSpeaking != true) web.evaluateJavascript("window.atrioPausa && atrioPausa(true)", null)
        if (BuildConfig.SESKOBO) subePosicion()
    }

    // ---- SesKobo: la posición en el servidor KOSync (la del Kobo con NickelInkSync)
    @Volatile private var kosyncMirado = false
    @Volatile private var documento: String? = null
    /** Cuántas veces ha dicho el lector dónde estás (la primera es la llegada al abrir: eso no es leer). */
    @Volatile private var avisos = 0
    /**
     * Si has leído aquí de verdad (pasado página tú) desde que abriste el libro. Si no, al salir no se le manda nada al Kobo: abrir el
     * libro y cerrarlo, mirar un subrayado o asomarte con la barra no tiene que mover el Kobo a ese sitio.
     */
    @Volatile private var movido = false
    /**
     * Hasta cuándo la próxima posición es la llegada a donde ibas en el Kobo: no es «un salto largo» (no se pregunta «¿vas por aquí de
     * verdad?»). Caduca sola a los pocos segundos (si el salto no llega a hacerse, no se queda puesta para el siguiente salto de verdad).
     */
    @Volatile private var llegadaHasta = 0L
    private fun esperaLlegada() { llegadaHasta = System.currentTimeMillis() + 5000 }

    /**
     * Al abrir el libro: si en el Kobo (u otro) vas por otro sitio, más reciente que lo leído aquí, se salta allí (con «Volver»). Dos
     * fuentes: la posición de KOSync (EPUB normal, con NickelInkSync en el Kobo) y, en un kepub, la marca que manda el propio Kobo
     * (`kc`, solo si `kh` dice que es este mismo archivo). Gana la más reciente.
     */
    private fun posicionDeOtros(leidoAqui: Long) {
        val u = uri ?: return
        // Abierto en un sitio concreto (un subrayado, un marcador, «lee esta obra»): ahí se queda
        if (!intent.getStringExtra("goto").isNullOrBlank()) { kotlin.concurrent.thread(name = "kosync") { documento = KoSync.huella(applicationContext, u) }; return }
        // (lo que se apunte desde aquí lo has hecho tú mientras se preguntaba: la llegada al abrir ya está apuntada)
        val base = EstadoLectura.estado(this, id).optLong("read", 0L)
        val nodo = runCatching { com.gonzalo.familia.LaFamilia.coleccion("libros").nodo(id) }.getOrNull()
        val conKosync = KoSync.activo(this)
        if (!conKosync && nodo?.texto("kc").isNullOrBlank()) return
        kotlin.concurrent.thread(name = "kosync") {
            val app = applicationContext
            val h = KoSync.huella(app, u) ?: return@thread
            documento = h
            val (subido, miXp) = KoSync.ultimaSubida(app, h)
            val desde = maxOf(subido, leidoAqui)
            // 1. KOSync
            val p = if (conKosync) runCatching { KoSync.baja(app, h) }.getOrNull()
                ?.takeIf { it.idDispositivo != KoSync.idDispositivo(app) && it.hora > desde && it.xp != miXp } else null
            // 2. La marca del Kobo en un kepub (la misma solo una vez)
            val prefs = app.getSharedPreferences("kosync", MODE_PRIVATE)
            val kc = nodo?.texto("kc").orEmpty(); val horaKc = nodo?.m?.get("kc") ?: 0L
            val marca = kc.takeIf { it.isNotBlank() && nodo?.texto("kh") == h && horaKc > desde && prefs.getLong("kc_$h", 0L) < horaKc }
            if (p == null && marca == null) return@thread
            runOnUiThread {
                if (!::web.isInitialized) return@runOnUiThread
                // Si mientras se preguntaba al servidor ya has pasado página aquí, lo de aquí es lo más reciente: no se salta
                if (movido || EstadoLectura.estado(this, id).optLong("read", 0L) > base) return@runOnUiThread
                if (marca != null && (p == null || horaKc >= p.hora)) {
                    prefs.edit().putLong("kc_$h", horaKc).apply()
                    esperaLlegada(); preguntado = false
                    web.evaluateJavascript("window.atrioIrKobo && atrioIrKobo(${JSONObject.quote(marca)}, 'el Kobo')", null)
                } else if (p != null) {
                    val quien = if (p.dispositivo.contains("kobo", true) || p.dispositivo.isBlank()) "el Kobo" else p.dispositivo
                    // Ir a donde ibas en el Kobo no es «un salto largo» (no se pregunta «¿vas por aquí de verdad?»)
                    esperaLlegada(); preguntado = false
                    web.evaluateJavascript("window.atrioIrXPointer && atrioIrXPointer(${JSONObject.quote(p.xp)}, ${p.fraccion}, ${JSONObject.quote(quien)})", null)
                }
            }
        }
    }

    /** Al dejar de leer: la posición de esta página al servidor (si ha cambiado), para seguir en el Kobo. */
    private fun subePosicion() {
        val u = uri ?: return
        if (!::web.isInitialized || !KoSync.activo(this)) return
        web.evaluateJavascript("JSON.stringify(window.atrioXPointer ? atrioXPointer() : null)") { r ->
            val txt = runCatching { org.json.JSONArray("[$r]").optString(0) }.getOrNull() ?: return@evaluateJavascript
            val o = runCatching { JSONObject(txt) }.getOrNull() ?: return@evaluateJavascript
            val xp = o.optString("xp"); val fr = o.optDouble("fraction", 0.0)
            // (sin moverte de donde te trajo el Kobo no hay nada que contarle: le devolverías su propia posición; sin haber leído aquí, o
            // en un salto largo sin confirmar —la barra, el índice, una nota—, tampoco)
            if (xp.isBlank() || o.optBoolean("llegada") || !movido || EstadoLectura.estado(this, id).optBoolean("enSalto")) return@evaluateJavascript
            val app = applicationContext
            kotlin.concurrent.thread(name = "kosync") {
                // (la huella, si aún no estaba: saliste antes de que se calculara)
                val h = documento ?: KoSync.huella(app, u)?.also { documento = it } ?: return@thread
                if (xp != KoSync.ultimaSubida(app, h).second) runCatching { KoSync.sube(app, h, xp, fr) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) web.evaluateJavascript("window.atrioPausa && atrioPausa(false)", null)
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var candidata: Triple<String, Double, String>? = null
    /** Por dónde ibas leyendo antes de un salto largo (y si ya se preguntó por ese salto). */
    @Volatile private var ancla: Double? = null
    @Volatile private var preguntado = false
    private val confirmar = Runnable { confirmarMasLejos() }
    /** Lo más lejos que has llegado en este libro (en cualquiera de tus dispositivos): todos se ponen ahí. */
    private fun confirmarMasLejos() {
        val c = candidata ?: return
        candidata = null
        val o = EstadoLectura.estado(this, id)
        if (c.second <= o.optDouble("bestFrac", 0.0)) return
        o.put("bestCfi", c.first).put("bestFrac", c.second).put("bestLabel", c.third)
        EstadoLectura.poner(this, id, o)
        subirEnSeguida()
    }
    /** Por dónde vas sube a tu cuenta unos segundos después de llegar más lejos: tu otro dispositivo la ve casi al momento. */
    private fun subirEnSeguida() = SincroP.cambio(applicationContext, 4000)

    // Al dejar de leer (cerrar el libro, apagar la pantalla, cambiar de app), lo leído sube a tu cuenta: en la tablet
    // sigues por la misma página sin tener que tocar nada más
    // La batería, para la línea de arriba (solo mientras el lector se ve; Android avisa cada vez que cambia 1 %)
    private var batteryOn = false
    private val battery = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { pushBattery(i) }
    }
    private fun pushBattery(i: Intent? = null) {
        if (!::web.isInitialized) return
        val b = i ?: registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val level = b.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
        val scale = b.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val st = b.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
        val charging = st == android.os.BatteryManager.BATTERY_STATUS_CHARGING || st == android.os.BatteryManager.BATTERY_STATUS_FULL
        web.evaluateJavascript("window.atrioBateria && atrioBateria(${level * 100 / scale}, $charging)", null)
    }

    override fun onStart() {
        super.onStart()
        Widgets.lectorAbierto = true
        if (!batteryOn) { batteryOn = true; registerReceiver(battery, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    }

    override fun onStop() {
        super.onStop()
        if (batteryOn) { batteryOn = false; runCatching { unregisterReceiver(battery) } }
        confirmarMasLejos()
        // La ficha al día y, ahora sí, los widgets (con el libro abierto no se repintan, para no quitar fluidez)
        runCatching { EstadoLectura.alCerrar(applicationContext, id) }
        Widgets.lectorCerrado(applicationContext)
        // Al dejar de leer, lo leído sube ya: en la tablet sigues por la misma página sin tocar nada
        SincroP.cambio(applicationContext, 0)
        SincroP.cambioLectura(applicationContext, id, 0)
        // Y, por si Android congela la app antes de que acabe de subir (o no hay red), un trabajo de fondo que lo sube en cuanto pueda
        if (Cuenta.vinculada) SubidaWorker.encolar(applicationContext)
        AtajoLectura.pon(applicationContext)
    }

    override fun onDestroy() {
        ambito.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        tts?.stop(); tts?.shutdown(); tts = null
        sueltaFoco()
        handler.removeCallbacksAndMessages(null)
        if (!webMuerta && ::web.isInitialized) { (web.parent as? android.view.ViewGroup)?.removeView(web); web.destroy() }
        Actualizador.ocupada = (Actualizador.ocupada - 1).coerceAtLeast(0)
        super.onDestroy()
    }

    private fun bars(show: Boolean) {
        val c = WindowInsetsControllerCompat(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun edit(f: (JSONObject) -> Unit) {
        val o = EstadoLectura.estado(this, id)
        f(o)
        EstadoLectura.poner(this, id, o)
    }

    /** Lo que la página del lector puede pedirle a la app. */
    inner class Bridge {
        /** Los subrayados y marcadores que conoce la página (lo que se le dio al abrir o lo último que guardó): ver [MezclaLectura.actualizar]. */
        private val conoce = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
        private fun guardaLista(campo: String, json: String) {
            val lista = org.json.JSONArray(json)
            edit { MezclaLectura.actualizar(it, campo, lista, conocidas = conoce[campo]) }
            conoce[campo] = MezclaLectura.conocidas(lista)
        }

        @JavascriptInterface
        fun state(): String {
            val o = EstadoLectura.estado(this@LectorActivity, id)
            conoce["notes"] = MezclaLectura.conocidas(o.optJSONArray("notes")); conoce["marks"] = MezclaLectura.conocidas(o.optJSONArray("marks"))
            // Donde se abre el libro es el sitio de referencia para saber si luego das un salto largo
            ancla = empiezaEn(o).second; preguntado = false
            // (cómo va el objetivo de hoy al abrir: si ya estaba cumplido, Mau no lo celebra otra vez)
            runCatching { miraObjetivo(o) }
            val name = o.optString("name").ifBlank { "libro" }
            return JSONObject()
                .put("title", Biblioteca.por(id)?.titulo.orEmpty())
                .put("file", Biblioteca.por(id)?.archivo?.ifBlank { null } ?: name)
                .put("location", empiezaEn(o).first?.ifBlank { null } ?: JSONObject.NULL)
                .put("fraction", empiezaEn(o).second)
                .put("goto", intent.getStringExtra("goto") ?: JSONObject.NULL)
                // Cerraste el libro en mitad de un salto sin confirmar: se abre donde ibas de verdad, y se ofrece ir a donde lo dejaste
                .put("dejado", o.takeIf { it.optBoolean("enSalto") && it.optString("cfi").isNotBlank() && it.optString("cfi") != empiezaEn(it).first }
                    ?.let { JSONObject().put("cfi", it.optString("cfi")).put("fraction", it.optDouble("fraction", 0.0)) } ?: JSONObject.NULL)
                .put("stats", o.optJSONObject("stats") ?: JSONObject())
                .put("device", Cuenta.dispositivo)
                .put("accent", accentJson())
                .put("fondo", fondoJson())
                .put("meta", Ajustes.metaLectura(this@LectorActivity))
                // (lo leído hoy en los demás libros: el objetivo del día es de todos)
                .put("otrosHoy", runCatching { java.time.LocalDate.now().toString().let { hoy -> Biblioteca.libros.toList().filter { it.id != id }.sumOf { l -> EstadoLectura.estado(this@LectorActivity, l.id).optJSONObject("stats")?.optJSONObject("days")?.optLong(hoy) ?: 0L } } }.getOrDefault(0L))
                .put("autor", Biblioteca.por(id)?.autor.orEmpty())
                .put("settings", ajustesDe(o))
                .put("annotations", o.optJSONArray("notes") ?: org.json.JSONArray())
                .put("bookmarks", o.optJSONArray("marks") ?: org.json.JSONArray())
                .toString()
        }

        @JavascriptInterface
        fun saveProgress(cfi: String, fraction: Double, label: String) {
            runOnUiThread { mostrarLibro() }
            val primera = ++avisos == 1
            // (la llegada a donde ibas en el Kobo se consume aquí, antes de nada: así no se queda puesta)
            val llegada = System.currentTimeMillis() < llegadaHasta
            if (llegada) llegadaHasta = 0L
            val o = EstadoLectura.estado(this@LectorActivity, id)
            // SesKobo: dónde vas en el Kobo, al abrir (después de apuntar la llegada: lo leído aquí de antes es lo que había)
            if (BuildConfig.SESKOBO && !kosyncMirado) { kosyncMirado = true; val leidoAntes = o.optLong("read", 0L); try { guardaProgreso(o, cfi, fraction, label, primera, llegada) } finally { posicionDeOtros(leidoAntes) }; return }
            guardaProgreso(o, cfi, fraction, label, primera, llegada)
        }

        private fun guardaProgreso(o: JSONObject, cfi: String, fraction: Double, label: String, primera: Boolean, llegada: Boolean) {
            // Al abrir el libro el lector «llega» a la posición guardada y avisa igualmente: eso no es leer
            if (o.has("cfi") && kotlin.math.abs(o.optDouble("fraction", -1.0) - fraction) < 0.0005) return
            val antes = ancla ?: o.optDouble("fraction", fraction).also { ancla = it }
            o.put("cfi", cfi).put("fraction", fraction).put("label", label).put("read", System.currentTimeMillis())
            // Un salto largo (del 98 % al 2 %, o al revés: la barra, el índice…): no cuenta como «lo más lejos» hasta que digas que vas por ahí
            val salto = !llegada && Salto.hay(antes, fraction)
            if (!primera && !llegada && !salto) movido = true
            // (mientras estás en un salto sin confirmar, lo leído de la ficha no se mueve)
            if (salto) o.put("enSalto", true) else o.remove("enSalto")
            EstadoLectura.poner(this@LectorActivity, id, o)
            if (salto) {
                candidata = null; handler.removeCallbacks(confirmar)
                // La pregunta se queda en pantalla mientras sigas en el salto, con el sitio por el que vas (antes: un aviso de 12 s, una vez)
                preguntado = true
                val de = (antes * 100).toInt(); val a = (fraction * 100).toInt()
                runOnUiThread { web.evaluateJavascript("window.atrioSalto && atrioSalto($de, $a)", null) }
                return
            }
            // Leyendo normal (o de vuelta cerca de donde ibas): el sitio de referencia avanza contigo, y la pregunta, si estaba, se quita
            if (preguntado) runOnUiThread { web.evaluateJavascript("window.atrioSaltoFin && atrioSaltoFin()", null) }
            ancla = fraction; preguntado = false
            // Si es lo más lejos que has llegado, se apunta como candidata: cuenta si te quedas ahí unos segundos o
            // al salir (un salto sin querer por la barra no cuenta si sigues leyendo desde otro sitio)
            if (fraction > o.optDouble("bestFrac", 0.0)) { candidata = Triple(cfi, fraction, label); handler.removeCallbacks(confirmar); handler.postDelayed(confirmar, 6000) }
            else { candidata = null; handler.removeCallbacks(confirmar) }
        }

        /** «Voy por aquí» (tras un salto largo): esta es tu posición de verdad, aunque sea menos de lo que llegaste. Viaja a tus otros dispositivos. */
        @JavascriptInterface
        fun fijarPosicion(cfi: String, fraction: Double, label: String) {
            runOnUiThread { mostrarLibro() }
            val o = EstadoLectura.estado(this@LectorActivity, id)
            val ahora = System.currentTimeMillis()
            o.put("cfi", cfi).put("fraction", fraction).put("label", label).put("read", ahora)
                .put("bestCfi", cfi).put("bestFrac", fraction).put("bestLabel", label).put("bestSet", ahora)
            o.remove("enSalto")
            movido = true
            candidata = null; handler.removeCallbacks(confirmar)
            ancla = fraction; preguntado = false
            EstadoLectura.poner(this@LectorActivity, id, o)
            SincroP.cambioLectura(applicationContext, id, 0)
            subirEnSeguida()
        }

        /**
         * Los ajustes valen para este libro y como punto de partida para los siguientes. El brillo no: es de este dispositivo (ni se guarda
         * con el libro ni viaja). Y solo se sube algo cuando ha cambiado algo que viaja: mover el brillo no vuelve a subir los ajustes ni
         * les pone hora nueva (ganarían a un cambio más reciente hecho en otro dispositivo).
         */
        @JavascriptInterface
        fun saveSettings(json: String) {
            val todos = runCatching { JSONObject(json) }.getOrNull() ?: return
            val ahora = System.currentTimeMillis()
            val delLibro = AjustesLector.delLibro(todos)
            var cambiaLibro = false
            edit { if (!AjustesLector.iguales(it.optJSONObject("settings"), delLibro)) { cambiaLibro = true; it.put("settings", delLibro).put("settingsAt", ahora) } }
            val p = getSharedPreferences("lector", MODE_PRIVATE)
            val antes = runCatching { JSONObject(p.getString("ajustes", "{}") ?: "{}") }.getOrNull()
            val nuevos = JSONObject(json).apply { remove("pdfTexto"); remove("pdfForzar") }
            val cambiaViaja = !AjustesLector.iguales(antes, nuevos, AjustesLector.PROPIOS)
            p.edit().putString("ajustes", nuevos.toString()).apply { if (cambiaViaja) putLong("ajustesAt", ahora) }.apply()
            // Lo que eliges aquí llega también a tus otros dispositivos
            if (cambiaLibro || cambiaViaja) SincroP.cambio(applicationContext)
        }

        @JavascriptInterface
        fun saveAnnotations(json: String) = guardaLista("notes", json)

        /** Lo que llevas leído de este libro (tiempo total y por día). */
        @JavascriptInterface
        fun saveStats(json: String) = edit {
            // Mezclado con lo guardado: si mientras leías llegó el tiempo de otro dispositivo, no se pierde
            it.put("stats", ReadStats.merge(it.optJSONObject("stats"), JSONObject(json), Cuenta.dispositivo, Cuenta.dispositivo))
            EstadoLectura.pasaALeyendo(this@LectorActivity, id, it)
            runCatching { miraObjetivo(it) }
        }

        /**
         * En cada página: el capítulo [cap] y las páginas que quedan para acabarlo [quedan] (las de la línea de abajo; -1 si no se sabe,
         * como en un PDF). Mau avisa cuando quedan 3 o menos (una vez por capítulo) y, si es tarde, que es hora de dormir.
         */
        @JavascriptInterface
        fun mauPagina(cap: Int, quedan: Int) {
            if (cap >= 0 && quedan >= 0) mau.pagina(cap, quedan)?.let { MauLector.quedan(it) }
            val ahora = java.time.LocalDateTime.now()
            if (MauLectura.deNoche(ahora.hour) && tardeMirada != ahora.toLocalDate().toString()) { tardeMirada = ahora.toLocalDate().toString(); MauLector.tarde() }
        }

        /** Los minutos que llevas leyendo seguidos (el lector avisa cuando cambian). A la media hora, la hora y las dos horas, Mau lo dice. */
        @JavascriptInterface
        fun mauRacha(min: Int) { mau.racha(min)?.let { MauLector.llevas(it) } }

        /** Hay algo abierto abajo (el menú, un panel, una nota al pie…): mientras, Mau no sale, para no taparlo. */
        @JavascriptInterface
        fun mauTapado(si: Boolean) = runOnUiThread {
            if (si == mauFuera || isDestroyed) return@runOnUiThread
            mauFuera = si
            if (si) com.gonzalo.mau.ui.Mau.sal(this@LectorActivity) else com.gonzalo.mau.ui.Mau.vuelveA(this@LectorActivity)
        }

        /** Lee una frase en voz alta; al acabar contesta en window.atrioSpoken(id, error). */
        @JavascriptInterface
        fun speak(text: String, id: String, rate: Double, lang: String) = runOnUiThread { speakNow(text, id, rate.toFloat(), lang) }

        @JavascriptInterface
        fun stopSpeaking() = runOnUiThread { pending = null; tts?.stop(); handler.removeCallbacks(soltarFoco); handler.postDelayed(soltarFoco, 1500) }

        @JavascriptInterface
        fun saveBookmarks(json: String) = guardaLista("marks", json)

        /** El brillo del lector (en la escala de la barra, 0–1), puesto en su ventana mientras lees; -1: el del móvil. */
        @JavascriptInterface
        fun setBrightness(v: Double) = runOnUiThread {
            window.attributes = window.attributes.apply { screenBrightness = if (v < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else brilloLineal(v.toFloat()) }
        }

        /**
         * Con «También en el móvil», al soltar: el mismo brillo en el móvil (el de sus ajustes), en la escala de la barra
         * (0–1). Contesta «ok», «auto» (ok, y el brillo automático se ha apagado para que se quede donde lo pusiste) o
         * «permiso» (Android no deja: falta «Modificar ajustes del sistema»). El lector sigue con el suyo.
         */
        @JavascriptInterface
        fun brilloMovil(v: Double): String {
            if (!android.provider.Settings.System.canWrite(this@LectorActivity)) return "permiso"
            val r = runCatching { BrilloMovil.pon(this@LectorActivity, brilloLineal(v.toFloat())) }.getOrNull() ?: return "permiso"
            // (la ventana sigue con el suyo, el mismo: si el móvil lo traduce un poco distinto, en el lector no se nota ningún salto)
            return if (r) "auto" else "ok"
        }

        /** Los ajustes de Android para dar el permiso de cambiar el brillo del móvil. */
        @JavascriptInterface
        fun pedirPermisoBrillo() = runOnUiThread {
            fuera(Intent(android.provider.Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }

        /** El brillo que hay ahora (el del lector o, en automático, el del móvil), en la escala de la barra (0–1). */
        @JavascriptInterface
        fun brilloActual(): Double {
            val o = window.attributes.screenBrightness
            if (o >= 0f) return brilloBarra(o).toDouble()
            return (brilloSistema(contentResolver)?.let { brilloBarra(it) } ?: 0.5f).toDouble()
        }

        @JavascriptInterface
        fun volumeKeys(on: Boolean) { volumeTurns = on }

        @JavascriptInterface
        fun keepScreenOn(on: Boolean) = runOnUiThread {
            if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        @JavascriptInterface
        fun setTheme(t: String) = runOnUiThread {
            val bg = AColor.parseColor(themeBg(t))
            web.setBackgroundColor(bg)
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg))
            WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = t == "papel" || t == "sepia" || (t == "app" && !Skin.tones.darkBg)
        }

        @JavascriptInterface
        fun systemBars(show: Boolean) = runOnUiThread { bars(show) }

        @JavascriptInterface
        fun copy(text: String) = runOnUiThread {
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Polaris", text))
        }

        @JavascriptInterface
        fun share(text: String) = runOnUiThread {
            fuera(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Compartir"))
        }

        /** Compartir una imagen (la lámina de una cita, en PNG y base64). */
        @JavascriptInterface
        fun shareImage(b64: String) {
            val dir = java.io.File(cacheDir, "compartir").apply { mkdirs() }
            val f = java.io.File(dir, "cita.png")
            f.writeBytes(android.util.Base64.decode(b64, android.util.Base64.DEFAULT))
            val uri = androidx.core.content.FileProvider.getUriForFile(this@LectorActivity, "$packageName.archivos", f)
            runOnUiThread {
                fuera(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartir la cita"))
            }
        }

        @JavascriptInterface
        fun openUrl(url: String) = runOnUiThread { fuera(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

        @JavascriptInterface
        fun close() = runOnUiThread { salir() }

        /** Un toque de vibración al coger una palabra. */
        @JavascriptInterface
        fun buzz() = runOnUiThread { web.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }

        /** Significado de una palabra (y en qué idioma está su frase). Contesta en window.atrioResult(id, …). */
        @JavascriptInterface
        fun lookup(word: String, sentence: String, id: String) {
            Thread {
                val o = JSONObject()
                val lang = Diccionario.identify(sentence.ifBlank { word })
                o.put("lang", lang)
                if (lang != "und") o.put("langName", Diccionario.langName(lang))
                try {
                    val d = Diccionario.define(word, if (lang == "es" || lang == "und") "Español" else Diccionario.langName(lang))
                    val (found, defs) = d.palabra to d.defs
                    o.put("defs", org.json.JSONArray(defs))
                    if (defs.isNotEmpty() && found.lowercase() != word.lowercase()) o.put("lemma", found)
                    if (d.nota.isNotBlank()) o.put("nota", d.nota.trimEnd('.'))
                    if (defs.isEmpty()) o.put("msg", "El Wikcionario no tiene esta palabra. Prueba con la RAE.")
                } catch (e: Exception) {
                    o.put("msg", "No se ha podido consultar el Wikcionario (¿sin conexión?).")
                }
                answer(id, o)
            }.start()
        }

        /** Traduce la palabra y su frase al español (el idioma se baja la primera vez, unos 30 MB). */
        @JavascriptInterface
        fun translate(word: String, sentence: String, lang: String, id: String) {
            Thread {
                val o = JSONObject()
                try {
                    val from = if (lang == "und") Diccionario.identify(sentence.ifBlank { word }) else lang
                    o.put("word", Diccionario.translate(word, from))
                    if (sentence.isNotBlank() && sentence != word) o.put("sentence", Diccionario.translate(sentence, from))
                } catch (e: Exception) {
                    o.put("msg", "No se ha podido traducir: ${e.message ?: "sin conexión para bajar el idioma"}")
                }
                answer(id, o)
            }.start()
        }
    }

    /** El tema de la app (sus colores: fondo, texto, acento…), para que el lector sea un tema más igual que la app. */
    private fun fondoJson(): JSONObject {
        fun hex(c: Long) = String.format("#%06X", (c and 0xFFFFFF))
        val t = Skin.tones
        return JSONObject().put("id", "app").put("name", "Como la app").put("dark", t.darkBg)
            .put("bg", hex(t.paper)).put("surface", hex(t.crudo)).put("fg", hex(t.ink)).put("muted", hex(t.cMuted.toArgb().toLong())).put("line", hex(t.cLine.toArgb().toLong())).put("accent", hex(t.general))
    }

    /** El acento de la app (claro y oscuro), para que el lector vaya a juego. */
    private fun accentJson(): JSONObject {
        fun hex(c: Long) = String.format("#%06X", (c and 0xFFFFFF))
        return JSONObject().put("light", hex(Skin.tonosPara(false).general)).put("dark", hex(Skin.tonosPara(true).general))
    }

    private fun answer(id: String, o: JSONObject) = runOnUiThread {
        if (::web.isInitialized) web.evaluateJavascript("window.atrioResult && atrioResult(${JSONObject.quote(id)}, $o)", null)
    }
}
