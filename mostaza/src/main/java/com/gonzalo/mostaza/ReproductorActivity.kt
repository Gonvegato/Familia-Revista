package com.gonzalo.mostaza

import android.content.Context
import android.annotation.SuppressLint
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.gonzalo.familia.MauFuera
import com.gonzalo.familia.MauMargenAbajo
import com.gonzalo.familia.MauMovil
import com.gonzalo.mau.Lugar
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Lo que enseñan los controles del reproductor (Compose encima del vídeo). */
class EstadoReproductor {
    var titulo by mutableStateOf(""); var subtitulo by mutableStateOf("")
    var reproduciendo by mutableStateOf(false); var cargando by mutableStateOf(true)
    var pos by mutableStateOf(0L); var dur by mutableStateOf(0L)
    var visibles by mutableStateOf(true)
    /** Un aviso que no se va solo (no se puede reproducir…). */
    var aviso by mutableStateOf<String?>(null)
    /** Un mensaje que se va solo («Ha entrado en Viendo»). */
    var mensaje by mutableStateOf<String?>(null)
    /** Se corta: se propone la siguiente fuente. */
    var corte by mutableStateOf<String?>(null)
    /** El episodio siguiente, y en cuántos segundos empieza (−1: sin cuenta atrás). */
    var siguiente by mutableStateOf<String?>(null); var cuentaAtras by mutableStateOf(-1)
    /** Para elegir audio o subtítulos: (título, opciones (texto, elegida), al elegir). */
    var eleccion by mutableStateOf<Triple<String, List<Pair<String, Boolean>>, (Int) -> Unit>?>(null)
    var fuente by mutableStateOf("")
    /** Qué es el vídeo y quién lo decodifica («H.264 · 720×404 · decodificador del aparato»). */
    var video by mutableStateOf("")
}

/**
 * Qué decodificador de vídeo usar, por formato, en ESTE dispositivo (no viaja con la cuenta: depende del aparato). Por defecto, el del
 * aparato (el de su chip, rápido); algunos se equivocan con ciertos archivos (sale la imagen rota en bloques grises): para esos formatos se
 * puede pasar al de Android, por programa (más lento, pero lee bien casi todo lo que no es 4K).
 */
object Decodificadores {
    private fun p(c: Context) = c.getSharedPreferences("mostaza_decodificadores", Context.MODE_PRIVATE)
    /** Los formatos (tipo MIME) para los que se usa el decodificador de Android en este dispositivo. */
    fun deAndroid(c: Context): Set<String> = p(c).getStringSet("android", emptySet()).orEmpty()
    fun cambia(c: Context, mime: String): Boolean {
        val ahora = deAndroid(c).toMutableSet()
        val usar = mime !in ahora
        if (usar) ahora += mime else ahora -= mime
        p(c).edit().putStringSet("android", ahora).apply()
        return usar
    }
    /**
     * ¿Es de 10 bits? En H.264 lo dice el perfil (`avc1.6E…` High 10, `7A` 4:2:2, `F4` 4:4:4): casi ningún decodificador de Android lo
     * lee (ni el del aparato ni el de Android). En HEVC, el perfil 2 (Main 10), que la mayoría sí lee.
     */
    fun diezBits(f: androidx.media3.common.Format): Boolean {
        val c = f.codecs.orEmpty().lowercase()
        return when {
            c.startsWith("avc1.") || c.startsWith("avc3.") -> c.substring(5).take(2) in setOf("6e", "7a", "f4")
            c.startsWith("hvc1.2") || c.startsWith("hev1.2") -> true
            else -> false
        }
    }

    /** El tipo de vídeo (formato y, si es de 10 bits, «10»): para recordar en este dispositivo cuáles van con el motor de VLC. */
    fun claveVlc(f: androidx.media3.common.Format): String = (f.sampleMimeType ?: "?") + if (diezBits(f)) "·10" else ""
    fun conVlc(c: Context, clave: String) = clave in p(c).getStringSet("vlc", emptySet()).orEmpty()
    fun recuerdaVlc(c: Context, clave: String) { p(c).edit().putStringSet("vlc", p(c).getStringSet("vlc", emptySet()).orEmpty() + clave).apply() }
    fun olvidaVlc(c: Context, clave: String) { p(c).edit().putStringSet("vlc", p(c).getStringSet("vlc", emptySet()).orEmpty() - clave).apply() }

    /** Las fuentes que este dispositivo no sabe decodificar (H.264 de 10 bits sin decodificador que lo lea): no se eligen solas. */
    fun noSabe(c: Context): (String) -> Boolean { val s = p(c).getStringSet("nosabe", emptySet()).orEmpty(); return { it in s } }
    fun apuntaNoSabe(c: Context, clave: String) {
        val s = p(c).getStringSet("nosabe", emptySet()).orEmpty().toMutableSet()
        if (s.add(clave)) p(c).edit().putStringSet("nosabe", s.toList().takeLast(300).toSet()).apply()
    }
    /** Lo de antes junto con las fuentes rotas de tu cuenta. */
    fun yRotas(c: Context): (String) -> Boolean { val r = FuentesRotas.busca(c); val n = noSabe(c); return { r(it) || n(it) } }

    fun nombre(mime: String?): String = when (mime) {
        "video/avc" -> "H.264"; "video/hevc" -> "HEVC (H.265)"; "video/mp4v-es" -> "MPEG-4 (XviD/DivX)"; "video/x-vnd.on2.vp9" -> "VP9"
        "video/av01" -> "AV1"; "video/mpeg2" -> "MPEG-2"; "video/3gpp" -> "H.263"; "video/dolby-vision" -> "Dolby Vision"
        else -> mime?.substringAfter('/')?.uppercase().orEmpty()
    }
}

/**
 * El reproductor de Mostaza (AndroidX Media3, ExoPlayer): las fuentes con `url` (http/https, también HLS y DASH; con las cabeceras de
 * `proxyHeaders` si las pide) y, con el motor de torrents, los torrents (por una dirección local). Subtítulos de tus addons y los que trae
 * el vídeo, elegir audio y subtítulos, seguir donde lo dejaste (aquí o en otro dispositivo), el episodio siguiente y «Abrir con otro
 * reproductor» para lo que este dispositivo no sabe decodificar. Mientras está abierto, la app no se actualiza (`Actualizador.ocupada`).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ReproductorActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    /** El motor de VLC, cuando lo usa este vídeo en lugar de Media3 ([MotorVlc]). */
    private var vlc: MotorVlc? = null
    private val conVlc = androidx.compose.runtime.mutableStateOf(false)
    private val capaVlc by lazy { org.videolan.libvlc.util.VLCVideoLayout(this) }
    /** Lo de ahora, venga del motor que venga. */
    private val posAhora: Long get() = vlc?.posicion ?: player?.currentPosition ?: estado.pos
    private val reproduceAhora: Boolean get() = vlc?.reproduce ?: player?.isPlaying ?: false
    private var vista: PlayerView? = null
    private lateinit var encargo: Encargo
    private var visionado: Visionado? = null
    private val estado = EstadoReproductor()
    private val ambito = MainScope()
    private val principal = Handler(Looper.getMainLooper())
    private var url = ""
    /** Lo último que se empezó (para volver a abrirlo en el mismo punto con otro decodificador). */
    private var ultimoEmpiece: Pair<String, List<Subtitulo>>? = null
    /** El formato del vídeo de ahora (tipo MIME). */
    private var mimeVideo: String? = null
    private var cabeceras: Map<String, String> = emptyMap()
    private var torrentAbierto = ""
    private var listo = false
    private val cortes = ArrayList<Long>()
    private var cargandoDesde = 0L
    /** Le has dicho que no a cambiar de fuente: con esta no se vuelve a proponer (hasta que cambies tú de fuente). */
    private var noCambiar = false
    /** Cuándo se empezó a abrir esta fuente (para el tope de un torrent que no arranca). */
    private var arrancaDesde = 0L
    /** Desde cuándo el torrent que se está abriendo casi no baja nada. */
    private var lentoDesde = 0L
    private var subsDecididos = false
    /** Lo abierto es un vídeo de aviso de tu debrid ([esAvisoDelDebrid]): ya se ha pasado a otra. */
    private var avisoDelDebrid = false
    /** Probando fuentes hasta dar con una en tu idioma (solo si la eligió el elector solo). */
    private var tanteo: Tanteo? = null
    private val tanteando: Boolean get() = tanteo?.terminado == false
    private var ultimaInteraccion = SystemClock.elapsedRealtime()
    private var parado = false
    /** En la tele (o en la sala de una tablet): los controles, más grandes y a salvo del borde. */
    private val tele: Boolean by lazy { Sala.esTele(this) || Sala.enTablet }

    private val pulso = object : Runnable {
        override fun run() {
            if (player == null && vlc == null) return
            estado.pos = posAhora.coerceAtLeast(0L); estado.dur = (vlc?.duracion ?: player?.duration)?.takeIf { it > 0 } ?: estado.dur
            if (reproduceAhora) visionado?.tick(estado.pos, estado.dur)
            visionado?.let { v -> if (v.entro && estado.mensaje == null && !avisadoEntrada) { avisadoEntrada = true; muestra("Ha entrado en «Viendo»") } }
            // Los controles se esconden solos mientras se reproduce
            if (estado.visibles && reproduceAhora && estado.eleccion == null && SystemClock.elapsedRealtime() - ultimaInteraccion > 4_000L) estado.visibles = false
            // Un torrent que aún no ha empezado: cómo va y, si tarda demasiado, otra fuente
            if (torrentAbierto.isNotBlank() && !listo) {
                val m = estado.mensaje
                if (m == null || m.startsWith("Cargando el torrent")) estado.mensaje = "Cargando el torrent…" + (runCatching { Torrents.fuente.estado(torrentAbierto) }.getOrNull()?.let { " · $it" } ?: "")
                // Sin bajar nada (o casi) durante 45 s: así no va a empezar
                val bajada = runCatching { Torrents.fuente.bajada(torrentAbierto) }.getOrNull()
                val ahora = SystemClock.elapsedRealtime()
                if (bajada != null && bajada < 8_000L) { if (lentoDesde == 0L) lentoDesde = ahora } else lentoDesde = 0L
                val parado = lentoDesde > 0 && ahora - lentoDesde > 45_000L
                if (arrancaDesde > 0 && (parado || ahora - arrancaDesde > TORRENT_MAX_ARRANQUE_MS + 60_000L) && estado.corte == null && !noCambiar) {
                    arrancaDesde = 0L
                    if (!fallaEnTanteo()) siguienteCandidata()?.let { sig -> estado.corte = "Este torrent casi no baja (hay muy poca gente compartiéndolo). ¿Probar con ${sig.analisis.resumen().ifBlank { sig.addon }}?" }
                }
            } else if (listo && estado.mensaje?.startsWith("Cargando el torrent") == true) estado.mensaje = null
            // Cargando demasiado tiempo: se corta
            if (cargandoDesde > 0 && listo && SystemClock.elapsedRealtime() - cargandoDesde > 15_000L && estado.corte == null) seCorta()
            // Probando fuentes y se acaba el tiempo sin ver las pistas de esta: a la mejor comprobada, o se queda con esta
            if (tanteando && !subsDecididos) tanteo?.let { t -> val d = t.trasTiempo(encargo.elegida, SystemClock.elapsedRealtime()); if (t.terminado) haz(d) }
            principal.postDelayed(this, 1_000L)
        }
    }
    private var avisadoEntrada = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Con algo en marcha, la versión nueva no se instala (Android cerraría la app y te sacaría de la película); y el actualizador se
        // pone en marcha también si se entra directamente aquí
        Actualizador.ocupada++; Actualizador.init(applicationContext)
        iniciar(applicationContext)
        val e = Reproducir.toma()
        if (e == null) { finish(); return }
        encargo = e
        if (e.automatica) tanteo = nuevoTanteo(e)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply { hide(WindowInsetsCompat.Type.systemBars()); systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
        setContent { MostazaTheme { PantallaReproductor() } }
        // Mau, de espaldas, mirando contigo (no habla ni se duerme). Abajo; con los controles a la vista, encima de su barra (ver PantallaReproductor)
        MauMovil.pon(this, "mostaza", Lugar.VIENDO)
        abre(e)
    }

    @SuppressLint("ClickableViewAccessibility")
    @Composable
    private fun PantallaReproductor() {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            // Con el motor de VLC, su propia capa de vídeo; si no, la de Media3
            if (conVlc.value) AndroidView({ _ -> capaVlc.also { (it.parent as? android.view.ViewGroup)?.removeView(it) } }, Modifier.fillMaxSize())
            else AndroidView({ c ->
                PlayerView(c).apply {
                    useController = false
                    // (la cruceta no se para en el vídeo: con los controles escondidos, las teclas llegan a onKeyDown para saltar)
                    isFocusable = false; isFocusableInTouchMode = false; descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    setKeepContentOnPlayerReset(true)
                    estiloSubtitulos(subtitleView)
                    vista = this
                    player = this@ReproductorActivity.player
                }
            }, Modifier.fillMaxSize(), update = { it.player = player })
            // Atrás (el del mando a distancia también): primero cierra lo que esté abierto encima (audio, subtítulos, fuente); si no, sale
            androidx.activity.compose.BackHandler(enabled = estado.eleccion != null) { estado.eleccion = null }
            // Mau no sale con el mando (en la tele o la sala de una tablet: se maneja con el dedo) ni cuando taparía lo que se abre a la
            // derecha (audio, subtítulos, fuente; el episodio siguiente)
            if (tele || estado.eleccion != null || estado.siguiente != null) MauFuera()
            // Con la barra de abajo a la vista (la del tiempo, audio, subtítulos…), Mau se sube encima: no tapa sus botones ni el tiempo que
            // falta. Escondidos los controles, vuelve a sentarse abajo del todo
            else if (estado.visibles || estado.aviso != null) MauMargenAbajo(MARGEN_MAU)
            ControlesReproductor(estado, alTocar = { tocado() }, alPlay = { alternar() }, alSaltar = { s -> salta(s) }, alIr = { p -> vlc?.ve(p) ?: player?.seekTo(p); visionado?.sesion?.salto() },
                alVolver = { finish() }, alAudio = { eligeAudio() }, alSubs = { eligeSubs() }, alFuente = { eligeFuente() }, alOtro = { conOtro() }, alDecodificador = { otroDecodificador() },
                alSiguiente = { siguienteYa() }, alCancelarSiguiente = { estado.cuentaAtras = -1; estado.siguiente = null }, alCorte = { siguienteFuente() }, alNoCambiar = { seguirConEsta() },
                tele = tele, salto = AjustesReproductor.salto(this@ReproductorActivity))
        }
    }

    private fun estiloSubtitulos(s: SubtitleView?) {
        s ?: return
        val tam = AjustesReproductor.subTam(this) / 100f
        s.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * tam)
        s.setStyle(if (AjustesReproductor.subFondo(this)) CaptionStyleCompat(AColor.WHITE, 0xB0000000.toInt(), AColor.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_NONE, AColor.BLACK, null)
            else CaptionStyleCompat(AColor.WHITE, AColor.TRANSPARENT, AColor.TRANSPARENT, CaptionStyleCompat.EDGE_TYPE_OUTLINE, AColor.BLACK, null))
    }

    private fun nombreDe(e: Encargo): Pair<String, String> {
        val v = e.video
        return e.breve.nombre to (if (v != null && v.temporada > 0) "T${v.temporada} · E${v.episodio}" + (if (v.titulo.isNotBlank()) " · ${v.titulo}" else "") else e.breve.ano)
    }

    /** Pone el encargo: la dirección (o el torrent), los subtítulos de tus addons y por dónde ibas. */
    private fun abre(e: Encargo) {
        encargo = e
        val (t, s) = nombreDe(e); estado.titulo = t; estado.subtitulo = s
        estado.fuente = e.elegida.analisis.resumen().ifBlank { e.elegida.addon }
        estado.cargando = true; estado.aviso = null; estado.corte = null; estado.siguiente = null; estado.cuentaAtras = -1
        listo = false; noCambiar = false; cortes.clear(); cargandoDesde = 0L; arrancaDesde = SystemClock.elapsedRealtime(); lentoDesde = 0L; subsDecididos = false; avisadoEntrada = false; avisoDelDebrid = false
        // Lo de antes se suelta YA (otra fuente, el episodio anterior): seguía sonando hasta que arrancaba lo nuevo, y su posición (el final
        // del episodio anterior) era la que se apuntaba para el NUEVO si salías mientras cargaba: quedaba «visto» sin haberlo visto.
        player?.let { viejo -> viejo.removeListener(oyente); viejo.release() }; player = null; vista?.player = null
        vlc?.libera(); vlc = null; conVlc.value = false
        principal.removeCallbacks(pulso)
        estado.pos = 0L; estado.dur = 0L
        // (la pantalla, encendida desde ya: preparando un torrent o cargando, el móvil se bloqueaba solo y eso es «salir»)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val v = visionado
        visionado = if (v != null && v.breve.id == e.breve.id && e.video != null && v.videoId != e.video.id) v.siguiente(e.video, e.meta)
            else Visionado(applicationContext, e.breve, e.meta, e.video, previo = e.previo, pendiente = e.pendiente)
        val f = e.elegida.fuente
        ambito.launch {
            try {
                url = if (f.tipo == TipoFuente.TORRENT) {
                    // Lo que va pasando, cada segundo (para que no parezca colgado), y un tope: si no arranca, a otra fuente
                    val ini = SystemClock.elapsedRealtime()
                    val tic = ambito.launch {
                        while (true) {
                            val como = withContext(Dispatchers.IO) { runCatching { Torrents.fuente.estado(f.infoHash) }.getOrNull() }
                            estado.mensaje = "Preparando el torrent… ${(SystemClock.elapsedRealtime() - ini) / 1000} s" + (como?.let { " · $it" } ?: "")
                            delay(1_000)
                        }
                    }
                    try {
                        withTimeoutOrNull(TORRENT_MAX_ARRANQUE_MS) { Torrents.fuente.prepara(f.infoHash, f.fileIdx, f.trackers, f.archivo.ifBlank { e.breve.nombre }) }
                            ?.also { torrentAbierto = f.infoHash; estado.mensaje = null }
                            ?: run {
                                runCatching { Torrents.fuente.para(f.infoHash) }
                                throw SinTorrent("Este torrent no arranca: en ${TORRENT_MAX_ARRANQUE_MS / 60_000} minutos y medio no ha llegado nada. Prueba con otra fuente.")
                            }
                    } finally { tic.cancel() }
                } else f.url
                cabeceras = f.cabeceras
                val tipo = e.breve.tipo.ifBlank { if (e.video != null) "series" else "movie" }
                val subs = withTimeoutOrNull(4_000) { runCatching { Addons.subtitulos(tipo, e.video?.id ?: e.breve.id, f) }.getOrDefault(emptyList()) }.orEmpty() + f.subtitulos
                empieza(url, subs, Reanudar.desde(applicationContext, visionado!!.videoId))
            } catch (x: SinTorrent) { if (!fallaEnTanteo()) { estado.cargando = false; estado.aviso = x.message } }
            catch (x: kotlinx.coroutines.CancellationException) { throw x }
            catch (x: Exception) { if (!fallaEnTanteo()) { estado.cargando = false; estado.aviso = "No se ha podido abrir esta fuente: ${x.message ?: "sin respuesta"}." } }
        }
    }

    private fun mimeSubtitulo(u: String): String {
        val p = Uri.parse(u).lastPathSegment.orEmpty().lowercase()
        return when { p.endsWith(".vtt") -> MimeTypes.TEXT_VTT; p.endsWith(".ass") || p.endsWith(".ssa") -> MimeTypes.TEXT_SSA; p.endsWith(".ttml") || p.endsWith(".dfxp") -> MimeTypes.APPLICATION_TTML; else -> MimeTypes.APPLICATION_SUBRIP }
    }

    private fun empieza(u: String, subs: List<Subtitulo>, desde: Long) {
        // (un torrent que empieza puede tardar en tener el trozo que se pide: el motor espera, y el reproductor tiene que esperarle)
        val espera = if (torrentAbierto.isNotBlank()) com.gonzalo.torrent.MotorTorrent.ESPERA_LECTURA_MS else 30_000
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("Sirius/$VERSION")
            .setConnectTimeoutMs(20_000).setReadTimeoutMs(espera)
        // Las cabeceras de la fuente (las de tu debrid, o tu token de kDrive) van solo a su servidor, no a los de los subtítulos de fuera
        val host = Uri.parse(u).host.orEmpty()
        val cab = cabeceras
        val conCabeceras = androidx.media3.datasource.ResolvingDataSource.Factory(http) { ds ->
            if (cab.isNotEmpty() && ds.uri.host == host) ds.withAdditionalHeaders(cab) else ds
        }
        val datos = DefaultDataSource.Factory(this, conCabeceras)
        // Un reproductor nuevo para cada fuente (cada una con sus cabeceras)
        player?.let { viejo -> viejo.removeListener(oyente); viejo.release() }
        vlc?.libera(); vlc = null; conVlc.value = false
        principal.removeCallbacks(pulso)
        // (con FFmpeg detrás de los decodificadores del aparato: el AC3 o el DTS que este no sepa, lo decodifica la app)
        ultimoEmpiece = u to subs
        // El decodificador de vídeo: el del aparato; para los formatos que hayas pasado al de Android ([Decodificadores]), primero ese
        val deAndroid = Decodificadores.deAndroid(this)
        val selector = androidx.media3.exoplayer.mediacodec.MediaCodecSelector { mime, seguro, tunel ->
            val l = androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(mime, seguro, tunel)
            if (mime in deAndroid) l.sortedBy { if (it.softwareOnly) 0 else 1 } else l
        }
        val renderers = androidx.media3.exoplayer.DefaultRenderersFactory(this).setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            .setMediaCodecSelector(selector).setEnableDecoderFallback(true)
        val p = ExoPlayer.Builder(this, renderers).setMediaSourceFactory(DefaultMediaSourceFactory(datos))
            .setBandwidthMeter(DefaultBandwidthMeter.getSingletonInstance(this))
            // El sonido es «una película»: pide el foco (una llamada o la música de otra app lo pausan, y vuelve solo si era un momento)
            // y se pausa al quitar los auriculares en vez de seguir por el altavoz
            .setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true).build().also { nuevo ->
                player = nuevo; vista?.player = nuevo
                nuevo.addListener(oyente)
                nuevo.addAnalyticsListener(analitica)
                principal.post(pulso)
            }
        val audio = AjustesReproductor.audio(this); val texto = AjustesReproductor.subs(this)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().clearOverrides()
            .setPreferredAudioLanguage(audio.ifBlank { null }).setPreferredTextLanguage(texto.ifBlank { null }).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
        val item = MediaItem.Builder().setUri(u).setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setTitle(estado.titulo).build())
            .setSubtitleConfigurations(subs.distinctBy { it.url }.take(40).map { s ->
                MediaItem.SubtitleConfiguration.Builder(Uri.parse(s.url)).setMimeType(mimeSubtitulo(s.url)).setLanguage(s.idioma.ifBlank { null })
                    .setLabel(s.etiqueta.ifBlank { idiomaBonito(s.idioma) }).setId(s.id).build()
            })
        val lower = u.substringBefore('?').lowercase()
        if (lower.endsWith(".m3u8")) item.setMimeType(MimeTypes.APPLICATION_M3U8) else if (lower.endsWith(".mpd")) item.setMimeType(MimeTypes.APPLICATION_MPD)
        p.setMediaItem(item.build(), desde)
        // (probando fuentes: no empieza hasta ver sus pistas, para no ver un trozo en otro idioma)
        // (si saliste de la app mientras se preparaba, no empieza a sonar por detrás: se queda en pausa hasta que vuelvas)
        p.prepare(); p.playWhenReady = !tanteando && !parado
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    /** Qué vídeo es y qué decodificador lo lee (se enseña arriba, con la fuente). */
    private var formatoVideo = ""
    private var claveVideo: String? = null

    /** Pasa este vídeo al motor de VLC, en el mismo punto (no con las fuentes que necesitan cabeceras: VLC no se las puede mandar). */
    private fun aVlc(mensaje: String) {
        if (cabeceras.isNotEmpty() || vlc != null) return
        val (u, subs) = ultimoEmpiece ?: return
        val pos = posAhora
        player?.let { it.removeListener(oyente); it.release() }; player = null; vista?.player = null
        conVlc.value = true
        estado.cargando = true; estado.aviso = null
        formatoVideo = formatoVideo.ifBlank { "" }; decodificador = "motor de VLC"; pintaVideo()
        muestra(mensaje, 7_000L)
        val m = MotorVlc(this, oyenteVlc)
        vlc = m
        // (la capa de VLC tiene que estar en la pantalla antes de ponerle el vídeo)
        val arranca = { if (vlc === m) m.empieza(u, capaVlc, pos, subs.map { it.url }, "Sirius/$VERSION") }
        if (capaVlc.isAttachedToWindow) arranca() else capaVlc.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) { capaVlc.removeOnAttachStateChangeListener(this); arranca() }
            override fun onViewDetachedFromWindow(v: android.view.View) {}
        })
        principal.removeCallbacks(pulso); principal.post(pulso)
    }

    private val oyenteVlc = object : MotorVlc.Oyente {
        override fun listo(dur: Long) {
            listo = true; cargandoDesde = 0L; estado.cargando = false
            if (dur > 0) estado.dur = dur
            if (!subsDecididos) { subsDecididos = true; pistasVlc() }
        }
        override fun reproduciendo(si: Boolean) {
            estado.reproduciendo = si
            visionado?.sesion?.reproduciendo(si)
            if (!si) visionado?.guarda(estado.pos, estado.dur)
            if (si) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        override fun cargando(si: Boolean) { estado.cargando = si }
        override fun terminado() { visionado?.guarda(estado.dur, estado.dur, forzar = true); alTerminar() }
        override fun error() {
            estado.cargando = false
            estado.aviso = "Esta fuente no se puede ver tampoco con el motor de VLC (no responde, o el archivo está mal). Prueba con otra."
        }
    }

    /** Con VLC: el audio en tu idioma si lo hay; sin subtítulos si el audio ya es tuyo (salvo que los quieras siempre). */
    private fun pistasVlc() {
        val v = vlc ?: return
        val espanol = Regex("(?i)spa|esp|castell|español|lat")
        val audioPref = AjustesReproductor.audio(this)
        if (audioPref.isBlank() || normal(audioPref) == "es") v.audios().firstOrNull { espanol.containsMatchIn(it.second) }?.let { if (it.first != v.audio) v.ponAudio(it.first) }
        val audioEsp = v.audios().firstOrNull { it.first == v.audio }?.second?.let { espanol.containsMatchIn(it) } ?: true
        if (audioEsp && !AjustesReproductor.subsSiempre(this)) v.ponSubtitulo(-1)
    }
    /** El vídeo es de 10 bits (H.264 «Hi10», HEVC Main 10…): muchos decodificadores no pueden, o lo rompen. */
    private var diezBits = false
    private var decodificador = ""
    private val analitica = object : androidx.media3.exoplayer.analytics.AnalyticsListener {
        override fun onVideoInputFormatChanged(t: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, f: androidx.media3.common.Format,
            r: androidx.media3.exoplayer.DecoderReuseEvaluation?) {
            mimeVideo = f.sampleMimeType
            diezBits = Decodificadores.diezBits(f)
            claveVideo = Decodificadores.claveVlc(f)
            // H.264 de 10 bits y ningún decodificador de este dispositivo dice leerlo: saldría roto (bloques grises). Se para, se avisa y
            // esta fuente no se vuelve a elegir sola en este dispositivo.
            val clave = Decodificadores.claveVlc(f)
            val sinDecodificador = diezBits && f.sampleMimeType == "video/avc" && !Conexion.capacidades(applicationContext).avc10
            if (sinDecodificador || Decodificadores.conVlc(applicationContext, clave)) {
                // Con el motor de VLC (decodifica él, por programa), en el mismo punto
                principal.post { aVlc(if (sinDecodificador) "Este vídeo es H.264 de 10 bits, que este dispositivo no sabe decodificar: lo reproduce el motor de VLC." else "Con el motor de VLC (como elegiste para este tipo de vídeo en este dispositivo).") }
                return
            }
            formatoVideo = listOfNotNull(Decodificadores.nombre(f.sampleMimeType).ifBlank { null }, if (diezBits) "10 bits" else null,
                if (f.width > 0) "${f.width}×${f.height}" else null).joinToString(" · ")
            pintaVideo()
        }
        override fun onVideoDecoderInitialized(t: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, nombre: String, ini: Long, dur: Long) {
            val deAndroid = nombre.startsWith("c2.android.") || nombre.startsWith("OMX.google.")
            decodificador = if (deAndroid) "decodificador de Android" else "decodificador del aparato"
            pintaVideo()
        }
    }
    private fun pintaVideo() { estado.video = listOf(formatoVideo, decodificador).filter { it.isNotBlank() }.joinToString(" · ") }

    /** «¿Se ve mal?»: el mismo vídeo, en el mismo punto, con el otro decodificador (y se recuerda para este formato en este dispositivo). */
    private fun otroDecodificador() {
        // Con el motor de VLC: de vuelta al de siempre (y se olvida para este tipo de vídeo)
        if (vlc != null) {
            claveVideo?.let { Decodificadores.olvidaVlc(this, it) }
            val (u, subs) = ultimoEmpiece ?: return
            val pos = posAhora
            muestra("De vuelta al reproductor de siempre.", 5_000L)
            empieza(u, subs, pos)
            return
        }
        // Lo normal: el motor de VLC (lee bien lo que el decodificador del aparato rompe), recordado para este tipo de vídeo aquí
        if (cabeceras.isEmpty()) {
            claveVideo?.let { Decodificadores.recuerdaVlc(this, it) }
            aVlc("Con el motor de VLC para este tipo de vídeo en este dispositivo (otra vez «¿Se ve mal?» para volver).")
            return
        }
        val mime = mimeVideo ?: run { estado.mensaje = "Aún no se sabe qué vídeo es: espera a que empiece."; return }
        val (u, subs) = ultimoEmpiece ?: return
        val pos = player?.currentPosition ?: 0L
        val deAndroid = Decodificadores.cambia(this, mime)
        estado.mensaje = if (deAndroid) "Con el decodificador de Android para ${Decodificadores.nombre(mime)} en este dispositivo (si sigue mal, «Abrir con otro reproductor»)."
            else "De vuelta al decodificador del aparato para ${Decodificadores.nombre(mime)}."
        principal.postDelayed({ if (estado.mensaje?.startsWith("Con el decodificador") == true || estado.mensaje?.startsWith("De vuelta") == true) estado.mensaje = null }, 6_000)
        decodificador = ""
        empieza(u, subs, pos)
    }

    private val oyente = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            estado.reproduciendo = isPlaying
            visionado?.sesion?.reproduciendo(isPlaying)
            if (!isPlaying) visionado?.guarda(estado.pos, estado.dur)
            if (isPlaying) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) visionado?.sesion?.salto()
        }

        override fun onPlaybackStateChanged(s: Int) {
            val p = player ?: return
            estado.cargando = s == Player.STATE_BUFFERING || s == Player.STATE_IDLE
            when (s) {
                Player.STATE_READY -> {
                    if (esAvisoDelDebrid(p)) return
                    listo = true; cargandoDesde = 0L; estado.dur = p.duration.coerceAtLeast(0L)
                    if (!subsDecididos) { subsDecididos = true; alVerPistas(p.currentTracks) }
                }
                Player.STATE_BUFFERING -> if (listo && p.playWhenReady) {
                    val ahora = SystemClock.elapsedRealtime()
                    cargandoDesde = ahora; cortes += ahora; cortes.removeAll { ahora - it > 120_000L }
                    if (cortes.size >= 3 && estado.corte == null) seCorta()
                }
                Player.STATE_ENDED -> { if (esAvisoDelDebrid(p)) return; visionado?.guarda(estado.dur, estado.dur, forzar = true); alTerminar() }
                else -> {}
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            // El audio que no se puede decodificar aquí (DTS, TrueHD… según el dispositivo): se avisa, con la salida de otro reproductor
            val audios = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
            if (audios.isNotEmpty() && audios.none { g -> (0 until g.length).any { g.isTrackSupported(it) } })
                estado.aviso = "Este dispositivo no sabe reproducir el sonido de esta fuente (${audios.first().getTrackFormat(0).sampleMimeType?.substringAfter('/')?.uppercase().orEmpty()}). Prueba con otro reproductor o con otra fuente."
            if (!subsDecididos && tracks.groups.any { it.type == C.TRACK_TYPE_AUDIO }) { subsDecididos = true; alVerPistas(tracks) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val codec = error.errorCode in setOf(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED, PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED)
            // Con el decodificador de Android elegido para este formato y no puede con este vídeo: se olvida y se vuelve al del aparato
            // (si no, ese formato no se abriría nunca más en este dispositivo)
            val mime = mimeVideo
            if (codec && mime != null && mime in Decodificadores.deAndroid(this@ReproductorActivity)) {
                Decodificadores.cambia(this@ReproductorActivity, mime)
                val (u, subs) = ultimoEmpiece ?: return
                estado.mensaje = "El decodificador de Android no puede con este vídeo${if (diezBits) " (es de 10 bits)" else ""}: de vuelta al del aparato."
                principal.postDelayed({ if (estado.mensaje?.startsWith("El decodificador de Android no puede") == true) estado.mensaje = null }, 7_000)
                decodificador = ""
                empieza(u, subs, player?.currentPosition ?: 0L)
                return
            }
            if (fallaEnTanteo()) return
            estado.cargando = false
            estado.aviso = if (codec && diezBits) "Este vídeo es de 10 bits (${Decodificadores.nombre(mimeVideo)}), y este dispositivo no sabe decodificarlo bien. Ábrelo con VLC con la aceleración por hardware desactivada (en VLC: Ajustes → Vídeo), o prueba otra fuente."
                else if (codec) "Este dispositivo no sabe reproducir este vídeo (su formato o su calidad). «Abrir con otro reproductor» suele poder (VLC, Just Player…), o prueba otra fuente."
                else "No se puede ver esta fuente ahora (no responde, o el enlace ha caducado). Prueba con otra."
        }
    }

    private fun nuevoTanteo(e: Encargo): Tanteo {
        val rotas = Decodificadores.yRotas(applicationContext)
        return Tanteo(AjustesElector.prefs(applicationContext), e.candidatas.filter { Reproducir.accion(it.fuente) is Accion.Reproductor && (it === e.elegida || !rotas(Elector.clave(it.fuente))) },
            SystemClock.elapsedRealtime())
    }

    /**
     * ¿Lo que se ha abierto es un vídeo de aviso de tu debrid ([FuentesRotas]) y no lo que querías ver? Entonces no cuenta para nada (ni
     * la posición, ni el tiempo, ni «Visto»): se apunta en tu cuenta que esta fuente no vale y se pasa sola a la siguiente.
     */
    private fun esAvisoDelDebrid(p: Player): Boolean {
        if (avisoDelDebrid) return true
        val dur = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        val f = encargo.elegida.fuente
        val especial = encargo.meta?.esSerie == true && encargo.video?.temporada == 0
        if (!FuentesRotas.puedeSerAviso(f.tipo, f.privada, especial) || !FuentesRotas.esAviso(dur, encargo.meta?.minutos ?: 0)) return false
        avisoDelDebrid = true
        FuentesRotas.apunta(applicationContext, Elector.clave(encargo.elegida.fuente))
        // (lo de esta sesión sigue con la otra fuente; de este vídeo, nada)
        val v = visionado
        visionado = null
        p.playWhenReady = false
        estado.reproduciendo = false
        val previo = v?.sesion?.vistoMs ?: encargo.previo
        val pendiente = v?.takeIf { !it.enCuenta }?.pendiente() ?: encargo.pendiente
        val t = tanteo
        val otra = if (t != null && !t.terminado) {
            when (val d = t.trasFallo(encargo.elegida, SystemClock.elapsedRealtime())) { is Decision.Prueba -> d.candidata; is Decision.Vuelve -> d.candidata; else -> null }
        } else null
        val sig = otra ?: siguienteCandidata()
        if (sig == null) {
            tanteo?.cancela()
            estado.cargando = false; estado.mensaje = null
            estado.aviso = "Tu debrid no da este archivo: en vez de la película, el addon manda un vídeo de aviso. No queda otra fuente que probar sola; mira en «Fuente»."
            return true
        }
        estado.mensaje = "Tu debrid no da este archivo: probando otra…"
        principal.post {
            cierraTorrent()
            abre(Encargo(encargo.breve, encargo.meta, encargo.video, sig, encargo.candidatas, previo, pendiente, encargo.automatica))
        }
        return true
    }

    private fun pistasDe(tracks: Tracks, tipo: Int) = tracks.groups.filter { it.type == tipo }.flatMap { g -> (0 until g.length).map { g to it } }

    /**
     * Ya se ven las pistas de verdad del archivo: se recuerda lo que trae (en este dispositivo), se pone su mejor audio según tu orden (y
     * subtítulos en español si el audio no lo es y aceptas la original con subtítulos) y, si se están probando fuentes, se decide si esta vale.
     */
    private fun alVerPistas(tracks: Tracks) {
        // (las pistas de un vídeo de aviso no dicen nada de la fuente)
        player?.let { if (esAvisoDelDebrid(it)) return }
        val prefs = AjustesElector.prefs(applicationContext)
        val audios = pistasDe(tracks, C.TRACK_TYPE_AUDIO)
        val textos = pistasDe(tracks, C.TRACK_TYPE_TEXT)
        val v = Pistas.verifica(audios.map { (g, i) -> g.getTrackFormat(i).let { it.language to it.label } }, textos.map { (g, i) -> g.getTrackFormat(i).let { it.language to it.label } }, prefs)
        if (audios.isNotEmpty()) MemoriaPistas.apunta(applicationContext, Elector.clave(encargo.elegida.fuente), v)
        decidePistas(tracks, prefs)
        val t = tanteo
        if (t == null || t.terminado || audios.isEmpty()) { player?.playWhenReady = !parado; return }
        haz(t.tras(encargo.elegida, v, SystemClock.elapsedRealtime()))
    }

    /** Lo que ha decidido el [Tanteo]. */
    private fun haz(d: Decision) {
        when (d) {
            is Decision.SeQueda -> { estado.mensaje = null; player?.playWhenReady = !parado; d.mensaje?.let { muestra(it, 7_000L) } }
            is Decision.Prueba -> { estado.mensaje = d.mensaje; pruebaOtra(d.candidata) }
            is Decision.Vuelve -> { pruebaOtra(d.candidata); muestra(d.mensaje, 8_000L) }
            Decision.Nada -> { estado.mensaje = null; player?.playWhenReady = !parado }
        }
    }

    /** Falla la fuente que se está probando: ¿hay otra? (true si se encarga el tanteo y no hay que avisar) */
    private fun fallaEnTanteo(): Boolean {
        val t = tanteo ?: return false
        if (t.terminado) return false
        val d = t.trasFallo(encargo.elegida, SystemClock.elapsedRealtime())
        if (d is Decision.Nada) { estado.mensaje = null; return false }
        principal.post { haz(d) }
        return true
    }

    /** Otra fuente mientras se prueba: sin apuntar nada de esta (no se ha visto) y desde el mismo sitio. */
    private fun pruebaOtra(c: Candidata) {
        cierraTorrent()
        val v = visionado
        visionado = null
        abre(Encargo(encargo.breve, encargo.meta, encargo.video, c, encargo.candidatas, v?.sesion?.vistoMs ?: 0L, v?.takeIf { !it.enCuenta }?.pendiente().orEmpty(), encargo.automatica))
    }

    /**
     * El audio y los subtítulos. Audio: si tu idioma de audio es el español (el de serie), el mejor de este archivo según el orden del
     * elector (castellano antes que latino, o al revés). Subtítulos: si el audio ya está en tu idioma, sin ellos (salvo que los quieras
     * siempre); si no lo está y tu orden acepta la original con subtítulos, unos en español, si los hay.
     */
    private fun decidePistas(tracks: Tracks, prefs: PrefsElector) {
        val p = player ?: return
        val audioPref = AjustesReproductor.audio(this)
        val prefEspanol = audioPref.isBlank() || normal(audioPref) == "es"
        val audios = pistasDe(tracks, C.TRACK_TYPE_AUDIO)
        val pistas = audios.map { (g, i) -> val f = g.getTrackFormat(i); PistaAudio(Pistas.clasifica(f.language, f.label), g.isTrackSupported(i), g.isTrackSelected(i)) }
        var audio: Idioma? = pistas.firstOrNull { it.elegida }?.idioma
        if (prefEspanol) Pistas.mejorAudio(pistas, prefs)?.let { k ->
            val (g, i) = audios[k]
            audio = pistas[k].idioma
            if (!g.isTrackSelected(i)) p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
        }
        val audioSel = audios.firstOrNull { (g, i) -> g.isTrackSelected(i) }?.let { (g, i) -> g.getTrackFormat(i).language }
        val enMiIdioma = if (prefEspanol) audio?.espanol == true else audioSel != null && normal(audioSel) == normal(audioPref)
        if (enMiIdioma) {
            if (!AjustesReproductor.subsSiempre(this)) p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            return
        }
        if (Pistas.quiereSubtitulos(audio, prefs)) {
            val esp = pistasDe(tracks, C.TRACK_TYPE_TEXT).filter { (g, i) -> g.isTrackSupported(i) && g.getTrackFormat(i).let { Pistas.subtituloEspanol(it.language, it.label) } }
            if (esp.isEmpty() || esp.any { (g, i) -> g.isTrackSelected(i) }) return
            // (los de latino, después, salvo que en tu orden vaya el latino antes que el castellano)
            val latinoPrimero = prefs.idiomas.indexOf("latino").let { l -> l >= 0 && (prefs.idiomas.indexOf("castellano").let { c -> c < 0 || l < c }) }
            val (g, i) = esp.sortedBy { (g, i) -> g.getTrackFormat(i).let { (Pistas.clasifica(it.language, it.label) == Idioma.LATINO) != latinoPrimero } }.first()
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)).build()
        }
    }

    private fun normal(l: String) = when (val x = l.lowercase().take(3)) { "spa", "esp", "es-", "es" -> "es"; "eng", "en-", "en" -> "en"; else -> x.take(2) }

    private fun idiomaBonito(l: String): String = when (normal(l)) { "es" -> "Español"; "en" -> "Inglés"; "fr" -> "Francés"; "it" -> "Italiano"; "de" -> "Alemán"; "pt" -> "Portugués"; else -> l.ifBlank { "Subtítulos" } }

    private fun muestra(m: String, ms: Long = 4_000L) {
        estado.mensaje = m
        principal.postDelayed({ if (estado.mensaje == m) estado.mensaje = null }, ms)
    }

    private fun tocado() { ultimaInteraccion = SystemClock.elapsedRealtime(); estado.visibles = !estado.visibles || estado.eleccion != null }
    private fun alternar() { ultimaInteraccion = SystemClock.elapsedRealtime(); vlc?.let { it.alterna(); return }; player?.let { if (it.isPlaying) it.pause() else it.play() } }
    private fun salta(seg: Int) {
        ultimaInteraccion = SystemClock.elapsedRealtime()
        vlc?.let { v -> v.ve((v.posicion + seg * 1000L).coerceIn(0L, v.duracion.takeIf { it > 0 } ?: Long.MAX_VALUE)); visionado?.sesion?.salto(); return }
        // (con la duración aún sin saber —cargando—, no se salta: antes el tope era 0 y el salto volvía al principio)
        player?.let { if (it.duration > 0) it.seekTo((it.currentPosition + seg * 1000L).coerceIn(0L, it.duration)) }
    }

    private fun eligeAudio() {
        vlc?.let { v ->
            val ops = v.audios()
            if (ops.size <= 1) { muestra("Esta fuente solo tiene un audio"); return }
            estado.eleccion = Triple("Audio", ops.map { (id, n) -> n.ifBlank { "Pista $id" } to (id == v.audio) }) { k -> v.ponAudio(ops[k].first); estado.eleccion = null }
            return
        }
        val p = player ?: return
        val g = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
        val ops = g.flatMap { gr -> (0 until gr.length).map { i -> gr to i } }
        if (ops.isEmpty()) { muestra("Esta fuente solo tiene un audio"); return }
        estado.eleccion = Triple("Audio", ops.map { (gr, i) -> val f = gr.getTrackFormat(i); listOfNotNull(f.label, f.language?.let { idiomaBonito(it) }, f.sampleMimeType?.substringAfter('/')?.uppercase(), if (f.channelCount > 0) "${f.channelCount} canales" else null).distinct().joinToString(" · ") + (if (!gr.isTrackSupported(i)) " (no se puede aquí)" else "") to gr.isTrackSelected(i) }) { k ->
            val (gr, i) = ops[k]
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(gr.mediaTrackGroup, i)).build()
            estado.eleccion = null
        }
    }

    private fun eligeSubs() {
        vlc?.let { v ->
            val ops = v.subtitulos(); val ahora = v.subtitulo
            estado.eleccion = Triple("Subtítulos", listOf("Sin subtítulos" to (ahora < 0)) + ops.map { (id, n) -> n.ifBlank { "Pista $id" } to (id == ahora) }) { k ->
                v.ponSubtitulo(if (k == 0) -1 else ops[k - 1].first); estado.eleccion = null
            }
            return
        }
        val p = player ?: return
        val g = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
        val ops = g.flatMap { gr -> (0 until gr.length).map { i -> gr to i } }
        val ninguno = p.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT) || ops.none { (gr, i) -> gr.isTrackSelected(i) }
        estado.eleccion = Triple("Subtítulos", listOf("Sin subtítulos" to ninguno) + ops.map { (gr, i) -> val f = gr.getTrackFormat(i); (f.label ?: f.language?.let { idiomaBonito(it) } ?: "Pista ${i + 1}") to (!ninguno && gr.isTrackSelected(i)) }) { k ->
            p.trackSelectionParameters = if (k == 0) p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
                else { val (gr, i) = ops[k - 1]; p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(gr.mediaTrackGroup, i)).build() }
            estado.eleccion = null
        }
    }

    /** Otra fuente de las que había (en el orden del elector). */
    private fun eligeFuente() {
        val cs = encargo.candidatas.filter { Reproducir.accion(it.fuente) is Accion.Reproductor }
        if (cs.size <= 1) { muestra("No hay otra fuente que se pueda poner aquí"); return }
        estado.eleccion = Triple("Fuente", cs.map { c -> (c.analisis.resumen().ifBlank { c.fuente.nombre.lineSequence().firstOrNull().orEmpty() } + " · " + c.addon) to (c === encargo.elegida) }) { k ->
            estado.eleccion = null
            cambiaA(cs[k])
        }
    }

    private fun cambiaA(c: Candidata) {
        // La eliges tú: se acabó probar solas
        tanteo?.cancela(); tanteo = null; estado.mensaje = null
        val pos = posAhora
        // (solo si la fuente de ahora llegó a cargarse: si falló antes, no hay posición que apuntar y un 0 borraría por dónde ibas)
        if (listo) {
            visionado?.guarda(pos, estado.dur, forzar = true)
            Reanudar.pon(applicationContext, visionado?.videoId ?: encargo.breve.id, pos, estado.dur)
        }
        cierraTorrent()
        val v = visionado
        visionado = null   // (la misma sesión sigue con la otra fuente: lo visto y lo que falta por apuntar pasan al nuevo)
        abre(Encargo(encargo.breve, encargo.meta, encargo.video, c, encargo.candidatas, v?.sesion?.vistoMs ?: 0L, v?.takeIf { !it.enCuenta }?.pendiente().orEmpty()))
    }

    /** Se corta una y otra vez: se apunta que la conexión da menos y se propone la siguiente. */
    private fun seCorta() {
        if (noCambiar) return
        val kbps = DefaultBandwidthMeter.getSingletonInstance(this).bitrateEstimate / 1000L
        Conexion.apunta(applicationContext, kbps, corte = true)
        val sig = siguienteCandidata() ?: return
        estado.corte = "Se corta. ¿Probar con ${sig.analisis.resumen().ifBlank { sig.addon }}?"
    }

    private fun siguienteCandidata(): Candidata? {
        val cs = encargo.candidatas.filter { Reproducir.accion(it.fuente) is Accion.Reproductor }
        val i = cs.indexOfFirst { it === encargo.elegida }
        val rotas = FuentesRotas.busca(applicationContext)
        return cs.drop(i + 1).firstOrNull { !rotas(Elector.clave(it.fuente)) }
    }

    private fun siguienteFuente() { estado.corte = null; siguienteCandidata()?.let { cambiaA(it) } }

    /** «No, seguir con esta»: se queda con la fuente de ahora y no vuelve a preguntar mientras siga con ella. */
    private fun seguirConEsta() { estado.corte = null; noCambiar = true; cortes.clear() }

    private fun conOtro() {
        val pos = posAhora
        player?.pause(); vlc?.pausa()
        if (encargo.elegida.fuente.privada) { muestra("Esta es de tu kDrive: no se abre en otra app (le darías tu token). Se ve aquí."); return }
        val r = Reproducir.conOtro(this, url, estado.titulo, pos, cabeceras)
        if (r != null) muestra(r) else finish()
    }

    // ---------------------------------------------------------------- el episodio siguiente

    private fun videoSiguiente(): Video? {
        val m = encargo.meta ?: return null
        val v = encargo.video ?: return null
        val eps = m.videos.filter { it.temporada > 0 }.sortedWith(compareBy({ it.temporada }, { it.episodio }))
        val i = eps.indexOfFirst { it.id == v.id }
        // (un especial —temporada 0— no está en la lista: antes «Siguiente» ponía el T1·E1 y la serie empezaba desde el principio)
        if (i < 0) return null
        return eps.getOrNull(i + 1)?.takeIf { it.estrenado() }
    }

    private fun alTerminar() {
        val sig = videoSiguiente()
        if (sig == null || !AjustesReproductor.siguiente(this)) { estado.visibles = true; return }
        estado.siguiente = "T${sig.temporada} · E${sig.episodio}" + if (sig.titulo.isNotBlank()) " · ${sig.titulo}" else ""
        estado.cuentaAtras = 8
        val cuenta = object : Runnable {
            override fun run() {
                if (estado.cuentaAtras < 0) return
                // (con la app detrás o la pantalla apagada, la cuenta atrás espera: el episodio siguiente no empieza a sonar solo)
                if (parado) { principal.postDelayed(this, 1_000L); return }
                if (estado.cuentaAtras == 0) { siguienteYa(); return }
                estado.cuentaAtras--; principal.postDelayed(this, 1_000L)
            }
        }
        principal.postDelayed(cuenta, 1_000L)
    }

    /** El siguiente episodio: sus fuentes, y la que toca (la del mismo grupo que esta, si la hay). */
    private fun siguienteYa(visto: Boolean = true) {
        val sig = videoSiguiente() ?: return
        estado.cuentaAtras = -1; estado.siguiente = null; estado.cargando = true
        val grupo = encargo.elegida.fuente.grupo
        ambito.launch {
            val cs = Addons.fuentes("series", sig.id)
            val m = encargo.meta
            val red = Conexion.red(applicationContext)
            val e = Elector.elige(cs, AjustesElector.prefs(applicationContext), red, Conexion.capacidades(applicationContext), m?.minutos ?: 0, Torrents.usables(applicationContext, red), grupo,
                MemoriaPistas.busca(applicationContext), Decodificadores.yRotas(applicationContext))
            val c = e.elegida ?: run { estado.cargando = false; estado.aviso = "No hay fuentes para el episodio siguiente."; return@launch }
            // ([visto] falso: saltaste con la tecla a mitad de capítulo. Se apunta por dónde ibas, no «visto»: antes quedaba con su ✓ y
            // sin punto para seguir.)
            if (visto) visionado?.termina(estado.dur, estado.dur) else visionado?.termina(posAhora, estado.dur)
            cierraTorrent()
            val nuevo = Encargo(encargo.breve, m, sig, c, e.ordenadas, automatica = true)
            tanteo = nuevoTanteo(nuevo)
            abre(nuevo)
        }
    }

    private fun cierraTorrent() { if (torrentAbierto.isNotBlank()) { runCatching { Torrents.fuente.para(torrentAbierto) }; torrentAbierto = "" } }

    // ---------------------------------------------------------------- el mando (cruceta, OK, reproducir/pausa)

    /** Cualquier tecla (también las que se quedan los botones al moverse el foco entre ellos) cuenta como que estás ahí: los controles no se esconden. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        ultimaInteraccion = SystemClock.elapsedRealtime()
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        ultimaInteraccion = SystemClock.elapsedRealtime()
        // Con los controles escondidos, la cruceta salta y OK (o arriba, abajo) los enseña; con ellos a la vista, la cruceta va de botón en botón
        if (!estado.visibles && estado.eleccion == null) when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { salta(-AjustesReproductor.salto(this)); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { salta(AjustesReproductor.salto(this)); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> { estado.visibles = true; return true }
        }
        // Las teclas de los mandos a distancia (las de reproducir, la de subtítulos, la de audio, la de información…), siempre
        when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_HEADSETHOOK -> { alternar(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { vlc?.play() ?: player?.play(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { vlc?.pausa() ?: player?.pause(); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD, KeyEvent.KEYCODE_MEDIA_STEP_BACKWARD -> { salta(-AjustesReproductor.salto(this)); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, KeyEvent.KEYCODE_MEDIA_STEP_FORWARD -> { salta(AjustesReproductor.salto(this)); return true }
            KeyEvent.KEYCODE_MEDIA_STOP -> { finish(); return true }
            // (con «Siguiente episodio» ya en pantalla —los créditos— es darlo por visto; a mitad de capítulo, no)
            KeyEvent.KEYCODE_MEDIA_NEXT -> { if (videoSiguiente() != null) siguienteYa(visto = estado.siguiente != null || estado.cuentaAtras >= 0) else muestra("Es el último episodio"); return true }
            KeyEvent.KEYCODE_CAPTIONS -> { estado.visibles = true; eligeSubs(); return true }
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK -> { estado.visibles = true; eligeAudio(); return true }
            KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BUTTON_Y -> { estado.visibles = true; return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStart() {
        super.onStart()
        // Mientras se ve, los widgets no se repintan (ver Widgets.reproductorAbierto)
        Widgets.reproductorAbierto = true
        // Volver al reproductor después de salir es otra sesión (la de antes terminó al irte)
        if (parado) { parado = false; visionado = visionado?.let { v -> Visionado(applicationContext, v.breve, v.meta, v.video) } }
    }

    override fun onStop() {
        super.onStop()
        // Salir del reproductor termina la sesión (regla 1): lo de antes no se junta con lo de cuando vuelvas
        player?.pause(); vlc?.pausa()
        visionado?.termina(posAhora, estado.dur)
        parado = true
        val kbps = DefaultBandwidthMeter.getSingletonInstance(this).bitrateEstimate / 1000L
        if (listo && cortes.isEmpty()) Conexion.apunta(applicationContext, kbps)
        // Y ahora sí, los widgets: «Seguir viendo» con lo que acabas de ver
        Widgets.reproductorCerrado(applicationContext)
    }

    override fun onDestroy() {
        principal.removeCallbacksAndMessages(null)
        ambito.cancel()
        if (::encargo.isInitialized && !parado) visionado?.termina(posAhora, estado.dur)
        cierraTorrent()
        player?.release(); player = null
        vlc?.libera(); vlc = null
        Actualizador.ocupada = (Actualizador.ocupada - 1).coerceAtLeast(0)
        super.onDestroy()
    }
}

/**
 * Los controles: arriba el título, en medio reproducir y saltar, abajo la barra y lo de audio, subtítulos, fuente y otro reproductor.
 * Todo se alcanza con el mando a distancia: al aparecer, el foco va a reproducir/pausa; en la barra, la cruceta salta [salto] segundos;
 * lo que se abre encima (audio, subtítulos, fuente; el aviso; el episodio siguiente; «se corta») se lleva el foco a lo suyo. En la tele
 * ([tele]), con los márgenes a salvo del borde y más grande.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun ControlesReproductor(
    e: EstadoReproductor, alTocar: () -> Unit, alPlay: () -> Unit, alSaltar: (Int) -> Unit, alIr: (Long) -> Unit, alVolver: () -> Unit,
    alAudio: () -> Unit, alSubs: () -> Unit, alFuente: () -> Unit, alOtro: () -> Unit, alSiguiente: () -> Unit, alCancelarSiguiente: () -> Unit, alCorte: () -> Unit, alNoCambiar: () -> Unit = {},
    tele: Boolean = false, salto: Int = 10, alDecodificador: () -> Unit = {},
) {
    val blanco = Color(0xFFF7F2E8)
    val k = if (tele) 1.35f else 1f
    val mh = if (tele) 48.dp else 24.dp
    val mv = if (tele) 27.dp else 16.dp
    val fPlay = remember { FocusRequester() }
    val fEleccion = remember { FocusRequester() }
    val fAviso = remember { FocusRequester() }
    val fSiguiente = remember { FocusRequester() }
    val fCorte = remember { FocusRequester() }
    val teclado = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    // Al aparecer algo, el foco a lo suyo (con el dedo no hace falta: nada se enfoca en modo táctil)
    val botones = e.visibles && e.aviso == null && !e.cargando
    // (también al pasar del dedo al mando: la primera tecla pone el foco donde toca)
    LaunchedEffect(botones, e.eleccion != null, e.aviso != null, e.siguiente != null, e.corte != null, teclado) {
        if (!(teclado || tele)) return@LaunchedEffect
        withFrameNanos { }
        runCatching {
            when {
                e.eleccion != null -> fEleccion.requestFocus()
                e.aviso != null -> fAviso.requestFocus()
                e.siguiente != null -> fSiguiente.requestFocus()
                e.corte != null -> fCorte.requestFocus()
                botones -> fPlay.requestFocus()
            }
        }
    }
    // (un toque, no un botón: así la cruceta no se para en todo el vídeo, y con los controles escondidos llega al reproductor para saltar)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onTap = { alTocar() }) }) {
        if (e.cargando && e.aviso == null) Text("Cargando…", color = blanco, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 20.sp * k, modifier = Modifier.align(Alignment.Center))
        if (e.visibles || e.aviso != null) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent, Color.Transparent, Color(0xCC000000)))))
            Column(Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding().padding(horizontal = mh, vertical = mv)) {
                Text("← VOLVER", color = blanco, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 12.sp * k, letterSpacing = 1.4.sp, modifier = Modifier.tocable { alVolver() }.padding(vertical = 8.dp))
                Text(e.titulo, color = blanco, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 26.sp * k, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (e.subtitulo.isNotBlank()) Text(e.subtitulo.uppercase(), color = blanco.copy(alpha = 0.8f), fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 11.sp * k, letterSpacing = 1.sp, maxLines = 1)
                if (e.fuente.isNotBlank()) Text(e.fuente, color = blanco.copy(alpha = 0.7f), fontFamily = Body, fontSize = 12.sp * k, maxLines = 1)
                if (e.video.isNotBlank()) Text(e.video, color = blanco.copy(alpha = 0.6f), fontFamily = Body, fontSize = 11.sp * k, maxLines = 1)
            }
            if (botones) Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonReproductor(Icons.Rounded.Replay10, "Atrás", blanco, 52.dp * k) { alSaltar(-salto) }
                BotonReproductor(if (e.reproduciendo) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (e.reproduciendo) "Pausa" else "Reproducir", blanco, 76.dp * k, Modifier.focusRequester(fPlay)) { alPlay() }
                BotonReproductor(Icons.Rounded.Forward10, "Adelante", blanco, 52.dp * k) { alSaltar(salto) }
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().navigationBarsPadding().padding(horizontal = mh, vertical = if (tele) mv else 12.dp)) {
                if (e.dur > 0) {
                    // La barra: con el dedo se arrastra; con la cruceta, izquierda y derecha saltan (de [salto] en [salto] segundos)
                    val src = remember { MutableInteractionSource() }
                    Slider(e.pos.toFloat().coerceIn(0f, e.dur.toFloat()), { alIr(it.toLong()) }, valueRange = 0f..e.dur.toFloat(), interactionSource = src,
                        colors = SliderDefaults.colors(thumbColor = Acento, activeTrackColor = Acento, inactiveTrackColor = blanco.copy(alpha = 0.3f)),
                        modifier = Modifier.marcoFoco(src, 2.dp).onPreviewKeyEvent { ev ->
                            val izq = ev.key == Key.DirectionLeft; val der = ev.key == Key.DirectionRight
                            if (!izq && !der) return@onPreviewKeyEvent false
                            if (ev.type == KeyEventType.KeyDown) alSaltar(if (der) salto else -salto)
                            true
                        }.semantics { contentDescription = "Barra de tiempo" })
                    Row(Modifier.fillMaxWidth()) {
                        Text(tiempo(e.pos), color = blanco, fontFamily = Body, fontSize = 12.sp * k); Spacer(Modifier.weight(1f))
                        Text("−" + tiempo((e.dur - e.pos).coerceAtLeast(0L)), color = blanco, fontFamily = Body, fontSize = 12.sp * k)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp * k), verticalAlignment = Alignment.CenterVertically) {
                    EnlaceClaro("Audio", blanco, k, alAudio); EnlaceClaro("Subtítulos", blanco, k, alSubs); EnlaceClaro("Fuente", blanco, k, alFuente)
                    Spacer(Modifier.weight(1f))
                    EnlaceClaro("¿Se ve mal?", blanco, k, alDecodificador)
                    EnlaceClaro("Abrir con otro reproductor", blanco, k, alOtro)
                }
            }
        }
        // (debajo de «Cargando…», en el centro: arriba tapaba el título)
        e.mensaje?.let { m -> Text(m, color = blanco, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 17.sp * k, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).offset(y = 64.dp * k).widthIn(max = 560.dp * k).padding(horizontal = 24.dp).background(Color(0x99000000)).padding(horizontal = 16.dp, vertical = 8.dp)) }
        e.aviso?.let { a ->
            Column(Modifier.align(Alignment.Center).widthIn(max = 520.dp * k).padding(24.dp).background(Paper).padding(22.dp).atrapaFoco()) {
                Antetitulo("No se puede", Modifier.padding(bottom = 8.dp))
                Text(a, color = Charcoal, fontFamily = Body, fontSize = 15.sp * k, lineHeight = 21.sp * k)
                Spacer(Modifier.height(10.dp))
                Box(Modifier.focusRequester(fAviso)) { MagLink("Abrir con otro reproductor", accent = true) { alOtro() } }
                MagLink("Probar otra fuente") { alFuente() }
                MagLink("Volver") { alVolver() }
            }
        }
        e.corte?.let { c ->
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 110.dp * k).padding(horizontal = mh).background(Paper).padding(horizontal = 18.dp, vertical = 10.dp)) {
                Text(c, color = Charcoal, fontFamily = Body, fontSize = 14.sp * k)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    EnlaceRevista("Sí, cambiar", Modifier.focusRequester(fCorte), acento = true) { alCorte() }
                    EnlaceRevista("No, seguir con esta") { alNoCambiar() }
                }
            }
        }
        e.siguiente?.let { s ->
            Column(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(horizontal = mh, vertical = mv + 8.dp).background(Paper).padding(18.dp)) {
                Antetitulo("Siguiente", Modifier.padding(bottom = 4.dp))
                Text(s, color = Charcoal, fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp * k, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    EnlaceRevista(if (e.cuentaAtras >= 0) "Ver ya (${e.cuentaAtras})" else "Ver ya", Modifier.focusRequester(fSiguiente), acento = true) { alSiguiente() }
                    EnlaceRevista("Cancelar") { alCancelarSiguiente() }
                }
            }
        }
        e.eleccion?.let { (titulo, ops, elegir) ->
            val marcada = ops.indexOfFirst { it.second }.coerceAtLeast(0)
            Column(Modifier.align(Alignment.CenterEnd).fillMaxHeight().widthIn(max = 420.dp * k).fillMaxWidth(0.9f).background(Paper).statusBarsPadding()
                .padding(horizontal = if (tele) mh else 20.dp, vertical = if (tele) mv else 20.dp).verticalScroll(rememberScrollState()).atrapaFoco()) {
                Antetitulo(titulo, Modifier.padding(bottom = 6.dp))
                ops.forEachIndexed { i, (t, sel) ->
                    Text((if (sel) "✓ " else "   ") + t, color = if (sel) Acento else Charcoal, fontFamily = Body, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp * k,
                        modifier = Modifier.fillMaxWidth().then(if (i == marcada) Modifier.focusRequester(fEleccion) else Modifier).tocable { elegir(i) }.padding(vertical = 10.dp))
                    Filete(1.dp, Line)
                }
                EnlaceRevista("Cerrar") { e.eleccion = null }
            }
        }
    }
}

/** Un botón del reproductor: el icono a buen tamaño (se ve desde el sofá), con el marco de foco del mando. */
@Composable
private fun BotonReproductor(icono: androidx.compose.ui.graphics.vector.ImageVector, descripcion: String, color: Color, tam: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, alHacer: () -> Unit) {
    Box(modifier.size(tam + 20.dp).tocable(fuera = 2.dp) { alHacer() }.semantics { contentDescription = descripcion }, contentAlignment = Alignment.Center) {
        Icon(icono, null, tint = color, modifier = Modifier.size(tam))
    }
}

@Composable
private fun EnlaceClaro(t: String, color: Color, k: Float, alHacer: () -> Unit) =
    Text(t.uppercase(), color = color, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 12.sp * k, letterSpacing = 1.3.sp, maxLines = 1, modifier = Modifier.tocable { alHacer() }.padding(vertical = 10.dp, horizontal = 4.dp))

/** «1:23:45» o «23:45». */
fun tiempo(ms: Long): String {
    val s = ms / 1000; val h = s / 3600; val m = (s % 3600) / 60; val x = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, x) else "%d:%02d".format(m, x)
}

/**
 * Lo que ocupa abajo la barra del reproductor en el móvil (la del tiempo, más la fila de Audio, Subtítulos, Fuente…: unos 130 dp): con los
 * controles a la vista, Mau se sienta encima, sin tapar sus botones (en la tele no sale: se maneja con el dedo).
 */
val MARGEN_MAU = 140.dp
