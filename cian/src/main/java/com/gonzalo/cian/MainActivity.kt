package com.gonzalo.cian

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.CapaAvisos
import com.gonzalo.familia.FormaEntre
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.MauMovil
import com.gonzalo.familia.Origen
import com.gonzalo.mau.Lugar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Altair (`com.gonzalo.cian`) — App de álbumes de viajes y días chulos de La Familia.
 */
class MainActivity : ComponentActivity() {
    private var destinoIntent by mutableStateOf<Pair<String, Boolean>?>(null)
    private var accionIntent by mutableStateOf("")
    private var fotosCompartidas by mutableStateOf<List<Uri>>(emptyList())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LaFamilia.inicia(this)
        Skin.cargar(this)
        TemaAtrio.cargarGuardado(this)
        Actualizador.cargarEstado(this)
        ParejaAltair.cargar(this)
        LaFamilia.alCambiar {
            Widgets.refrescarTodos(applicationContext)
            AtajoAltair.pon(applicationContext)
        }
        leeIntent(intent)

        setContent {
            AltairTheme {
                AltairApp(
                    destinoPendiente = destinoIntent,
                    onDestinoConsumido = { destinoIntent = null },
                    accionPendiente = accionIntent,
                    onAccionConsumida = { accionIntent = "" },
                    fotosCompartidas = fotosCompartidas,
                    onLimpiarCompartidas = { fotosCompartidas = emptyList() },
                )
            }
        }
        MauMovil.pon(this, "cian", Lugar.CASA)
        MauAltair.saludaAlEntrar(this)
    }

    override fun onStart() {
        super.onStart()
        if (Skin.origenAtrio) TemaAtrio.refrescar(this)
        AtajoAltair.pon(this)
        ioScope.launch { ParejaAltair.refrescar(applicationContext) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        MauMovil.miraSiLlega(intent)
        leeIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        Widgets.refrescarTodos(this)
    }

    @Suppress("DEPRECATION")
    private fun leeIntent(i: Intent?) {
        if (i == null) return
        val lector = i.getStringExtra("abrir_lector").orEmpty()
        val album = i.getStringExtra("abrir_album").orEmpty()
        val accion = i.getStringExtra("accion").orEmpty()
        when {
            lector.isNotBlank() -> destinoIntent = lector to true
            album.isNotBlank() -> destinoIntent = album to false
            accion == "nuevo_album" -> accionIntent = "nuevo_album"
        }

        if (i.action == Intent.ACTION_SEND || i.action == Intent.ACTION_SEND_MULTIPLE) {
            val uris = LinkedHashSet<Uri>()
            if (i.action == Intent.ACTION_SEND) {
                val u = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    i.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (u != null) uris += u
            } else {
                val lista = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                lista?.forEach { uris += it }
            }
            i.clipData?.let { clip ->
                for (idx in 0 until clip.itemCount) {
                    clip.getItemAt(idx)?.uri?.let { uris += it }
                }
            }
            i.action = Intent.ACTION_MAIN
            if (uris.isNotEmpty()) {
                fotosCompartidas = uris.toList()
                MauAltair.fotosCompartidas(uris.size)
            }
        }
    }
}

private sealed interface Pantalla {
    data object Principal : Pantalla
    data class Ficha(val albumId: String) : Pantalla
    data class Editor(val albumId: String, val paginaId: String) : Pantalla
    data class Lector(val albumId: String, val dePareja: Boolean = false) : Pantalla
    data class ExportarPdf(val albumId: String) : Pantalla
    data class Drive(
        val onElegirFoto: ((String, String, String) -> Unit)? = null,
        val onElegirCarpeta: ((String, String, String) -> Unit)? = null,
        val tituloPersonalizado: String? = null,
    ) : Pantalla
    data object Ajustes : Pantalla
}

@Composable
private fun AltairApp(
    destinoPendiente: Pair<String, Boolean>? = null,
    onDestinoConsumido: () -> Unit = {},
    accionPendiente: String = "",
    onAccionConsumida: () -> Unit = {},
    fotosCompartidas: List<Uri> = emptyList(),
    onLimpiarCompartidas: () -> Unit = {},
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val pila = remember { mutableStateListOf<Pantalla>(Pantalla.Principal) }
    val actual = pila.last()

    fun irA(p: Pantalla) { pila.add(p) }
    fun volver() { if (pila.size > 1) pila.removeAt(pila.lastIndex) }

    val fondoTop = BarraOscuraFondo
    val fondoNav = Paper
    val esOscuroGlobal = Modo.oscuro
    SideEffect {
        val act = ctx as? ComponentActivity ?: return@SideEffect
        val topOscura = (actual is Pantalla.Lector) || (fondoTop.luminance() < 0.5f)
        val navOscura = (actual is Pantalla.Lector) || (fondoNav.luminance() < 0.5f)
        val t = android.graphics.Color.TRANSPARENT
        act.enableEdgeToEdge(
            statusBarStyle = if (topOscura) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
            navigationBarStyle = if (navOscura) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
        )
    }

    LaunchedEffect(destinoPendiente) {
        val d = destinoPendiente ?: return@LaunchedEffect
        val (albumId, abrirLector) = d
        pila.clear()
        pila.add(Pantalla.Principal)
        pila.add(Pantalla.Ficha(albumId))
        if (abrirLector) pila.add(Pantalla.Lector(albumId))
        onDestinoConsumido()
    }

    LaunchedEffect(Unit) {
        MauAltair.conecta { albId ->
            pila.clear()
            pila.add(Pantalla.Principal)
            pila.add(Pantalla.Lector(albId))
        }
        launch(Dispatchers.IO) {
            if (Skin.origenAtrio) TemaAtrio.refrescar(ctx)
            Skin.sincronizarDesdeCuenta(ctx)
            ParejaAltair.refrescar(ctx)
        }
        launch { Actualizador.comprobar(ctx) }
        launch {
            if (RepositorioAltair.cacheMiniaturasAuto()) {
                CacheMiniaturasDrive.sincronizarCarpetasElegidas(ctx)
            }
        }
    }

    BackHandler(enabled = pila.size > 1) { volver() }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = actual,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
            label = "altair_nav",
        ) { pant ->
            when (pant) {
                Pantalla.Principal -> PantPrincipal(
                    onAbrirAlbum = { id -> irA(Pantalla.Ficha(id)) },
                    onEditarAlbum = { id ->
                        val primera = RepositorioAltair.paginasDe(id).firstOrNull() ?: RepositorioAltair.creaPagina(id)
                        irA(Pantalla.Editor(id, primera.id))
                    },
                    onExportarAlbum = { id -> irA(Pantalla.ExportarPdf(id)) },
                    onAbrirDrive = { irA(Pantalla.Drive()) },
                    onAbrirAjustes = { irA(Pantalla.Ajustes) },
                    onAbrirPagina = { albId, pagId ->
                        irA(Pantalla.Ficha(albId))
                        irA(Pantalla.Editor(albId, pagId))
                    },
                    onHojearAlbum = { albId -> irA(Pantalla.Lector(albId)) },
                    onHojearPareja = { albId -> irA(Pantalla.Lector(albId, dePareja = true)) },
                    abrirCrearInicial = accionPendiente == "nuevo_album",
                    onCrearInicialConsumido = onAccionConsumida,
                )

                is Pantalla.Ficha -> {
                    val origen = remember(pant.albumId) { Origen.toma("alb_${pant.albumId}") }
                    val progreso = remember(pant.albumId) { Animatable(if (origen?.fila != null) 0f else 1f) }
                    LaunchedEffect(pant.albumId) {
                        if (origen?.fila != null) {
                            progreso.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 420f))
                        }
                    }
                    Box(Modifier.fillMaxSize().clip(FormaEntre(origen?.fila, progreso.value))) {
                        PantFicha(
                            albumId = pant.albumId,
                            onVolver = ::volver,
                            onEditarPagina = { albId, pagId -> irA(Pantalla.Editor(albId, pagId)) },
                            onHojearAlbum = { albId -> irA(Pantalla.Lector(albId)) },
                            onExportarPdf = { albId -> irA(Pantalla.ExportarPdf(albId)) },
                            onAbrirDrive = { irA(Pantalla.Drive()) },
                        )
                    }
                }

                is Pantalla.Editor -> PantEditor(
                    albumId = pant.albumId,
                    paginaIdInicial = pant.paginaId,
                    onVolver = ::volver,
                    onExportarPdf = { albId -> irA(Pantalla.ExportarPdf(albId)) },
                )

                is Pantalla.Lector -> PantLector(
                    albumId = pant.albumId,
                    onVolver = ::volver,
                    dePareja = pant.dePareja,
                )

                is Pantalla.ExportarPdf -> PantExportarPdf(
                    albumId = pant.albumId,
                    onVolver = ::volver,
                )

                is Pantalla.Drive -> PantDrive(
                    onVolver = ::volver,
                    onElegirFoto = pant.onElegirFoto,
                    onElegirCarpeta = pant.onElegirCarpeta,
                    tituloPersonalizado = pant.tituloPersonalizado,
                )

                Pantalla.Ajustes -> PantAjustes(
                    onVolver = ::volver,
                    onElegirCarpetaRaiz = {
                        irA(
                            Pantalla.Drive(
                                onElegirCarpeta = { id, _, ruta ->
                                    RepositorioAltair.guardaCarpetaRaizDrive(id, ruta)
                                },
                                tituloPersonalizado = "Carpeta de subida",
                            )
                        )
                    },
                    onAnadirCarpetaCache = {
                        irA(
                            Pantalla.Drive(
                                onElegirCarpeta = { id, nombre, ruta ->
                                    RepositorioAltair.anadeCarpetaCacheDrive(CarpetaCacheDrive(id, nombre, ruta))
                                    scope.launch { CacheMiniaturasDrive.sincronizarCarpetasElegidas(ctx) }
                                },
                                tituloPersonalizado = "Añadir al caché",
                            )
                        )
                    },
                    onExplorarDrive = { irA(Pantalla.Drive()) },
                )
            }
        }

        if (fotosCompartidas.isNotEmpty()) {
            DialogoFotosCompartidas(
                uris = fotosCompartidas,
                onCerrar = onLimpiarCompartidas,
                onAbierto = { albId, pagId ->
                    onLimpiarCompartidas()
                    pila.clear()
                    pila.add(Pantalla.Principal)
                    pila.add(Pantalla.Ficha(albId))
                    if (pagId != null) pila.add(Pantalla.Editor(albId, pagId))
                },
            )
        }

        val _unused = esOscuroGlobal
        CapaAvisos(BarraOscuraFondo, BarraOscuraTinta, BarraOscuraAcento, Body)
    }
}

@Composable
private fun DialogoFotosCompartidas(
    uris: List<Uri>,
    onCerrar: () -> Unit,
    onAbierto: (albumId: String, paginaId: String?) -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val albumes = remember(LaFamilia.cambios) { RepositorioAltair.albumes() }
    var tituloNuevo by remember { mutableStateOf("") }
    var trabajando by remember { mutableStateOf(false) }
    var progreso by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!trabajando) onCerrar() },
        containerColor = Paper,
        shape = esquina(4.dp),
        title = { NombreConPunto("Guardar ${uris.size} fotos", 24.sp, Charcoal) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Elige si quieres maquetar un álbum nuevo al instante o añadirlas a uno que ya tienes:",
                    fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, color = Muted,
                )
                if (trabajando) {
                    Text(progreso.ifBlank { "Importando fotos…" }, fontFamily = Grotesca, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Acento)
                } else {
                    CampoRevista("Álbum nuevo", tituloNuevo, "Ej. Escapada de hoy") { tituloNuevo = it }
                    BotonC(
                        texto = "✦ Crear álbum automático (${uris.size})",
                        flecha = "→",
                        fondo = AcentoBloque,
                        letra = SobreBloque,
                    ) {
                        scope.launch {
                            trabajando = true; error = ""
                            runCatching {
                                val fecha = LocalDate.now().format(DateTimeFormatter.ofPattern("MMM yyyy"))
                                val base = RepositorioAltair.creaAlbum(
                                    titulo = tituloNuevo.trim().ifBlank { "Recuerdos · $fecha" },
                                    lugar = "",
                                    fechaTexto = fecha,
                                    tipo = TipoAlbum.DIA,
                                    formato = RepositorioAltair.formatoDefecto(),
                                )
                                val capas = uris.mapIndexed { idx, uri ->
                                    progreso = "Importando foto ${idx + 1} de ${uris.size}…"
                                    DriveAltair.importarYSubirFotoMovil(ctx, uri, base)
                                }
                                val conFotos = if (capas.isNotEmpty()) {
                                    val prim = capas.first()
                                    val act = base.copy(
                                        fotosBandeja = capas,
                                        portadaDriveId = prim.driveId.ifBlank { base.portadaDriveId },
                                        portadaLocal = prim.rutaLocal.ifBlank { base.portadaLocal },
                                    )
                                    RepositorioAltair.guardaAlbum(act)
                                    act
                                } else base
                                val generadas = generarBorradorDesdeCapas(
                                    ctx = ctx,
                                    album = conFotos,
                                    capas = capas,
                                    reemplazarVacias = true,
                                    fondo = FondoPapel.LINO,
                                    filtroElegido = conFotos.filtroAlbum,
                                ) { progreso = it }
                                MauAltair.autoAlbum(generadas.size, capas.size)
                                AtajoAltair.pon(ctx)
                                Widgets.refrescarTodos(ctx)
                                conFotos.id to generadas.firstOrNull()?.id
                            }.onSuccess { (albId, pagId) ->
                                trabajando = false
                                onAbierto(albId, pagId)
                            }.onFailure {
                                trabajando = false
                                error = it.message ?: "No se pudieron importar las fotos"
                            }
                        }
                    }

                    if (albumes.isNotEmpty()) {
                        Filete(1.dp, Line, Modifier.padding(top = 4.dp))
                        Etiqueta("O AÑADIR A UN ÁLBUM EXISTENTE", color = Acento)
                        albumes.take(6).forEach { alb ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(Crudo)
                                    .border(1.dp, Line)
                                    .clickable {
                                        scope.launch {
                                            trabajando = true; error = ""
                                            runCatching {
                                                val capas = uris.mapIndexed { idx, uri ->
                                                    progreso = "Añadiendo ${idx + 1} de ${uris.size}…"
                                                    DriveAltair.importarYSubirFotoMovil(ctx, uri, alb)
                                                }
                                                RepositorioAltair.anadirFotosABandeja(alb.id, capas)
                                                Widgets.refrescarTodos(ctx)
                                                capas.size
                                            }.onSuccess { n ->
                                                trabajando = false
                                                onAbierto(alb.id, null)
                                            }.onFailure {
                                                trabajando = false
                                                error = it.message ?: "No se pudieron añadir las fotos"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(alb.titulo, fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Charcoal, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("Añadir →", fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 11.sp, color = Acento)
                            }
                        }
                    }
                }
                if (error.isNotBlank()) {
                    Text(error, fontFamily = Body, fontSize = 12.sp, color = Peligro)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !trabajando, onClick = onCerrar) {
                Text("CANCELAR", fontFamily = Body, fontWeight = FontWeight.Black, color = if (trabajando) Muted else Acento)
            }
        },
    )
}
