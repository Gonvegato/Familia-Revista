package com.gonzalo.cian

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.gonzalo.familia.LaFamilia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Altair (`com.gonzalo.cian`) — App de álbumes de viajes y días chulos de La Familia.
 */
class MainActivity : ComponentActivity() {
    private var destinoIntent by mutableStateOf<Pair<String, Boolean>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LaFamilia.inicia(this)
        Skin.cargar(this)
        TemaAtrio.cargarGuardado(this)
        Actualizador.cargarEstado(this)
        leeIntent(intent)

        setContent {
            AltairTheme {
                AltairApp(
                    destinoPendiente = destinoIntent,
                    onDestinoConsumido = { destinoIntent = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        leeIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        Widgets.refrescarTodos(this)
    }

    private fun leeIntent(i: Intent?) {
        val lector = i?.getStringExtra("abrir_lector").orEmpty()
        val album = i?.getStringExtra("abrir_album").orEmpty()
        when {
            lector.isNotBlank() -> destinoIntent = lector to true
            album.isNotBlank() -> destinoIntent = album to false
        }
    }
}

private sealed interface Pantalla {
    data object Principal : Pantalla
    data class Ficha(val albumId: String) : Pantalla
    data class Editor(val albumId: String, val paginaId: String) : Pantalla
    data class Lector(val albumId: String) : Pantalla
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
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val pila = remember { mutableStateListOf<Pantalla>(Pantalla.Principal) }
    val actual = pila.last()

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
        launch(Dispatchers.IO) {
            if (Skin.origenAtrio) TemaAtrio.refrescar(ctx)
            Skin.sincronizarDesdeCuenta(ctx)
        }
        launch { Actualizador.comprobar(ctx) }
        launch {
            if (RepositorioAltair.cacheMiniaturasAuto()) {
                CacheMiniaturasDrive.sincronizarCarpetasElegidas(ctx)
            }
        }
    }

    fun irA(p: Pantalla) { pila.add(p) }
    fun volver() { if (pila.size > 1) pila.removeAt(pila.lastIndex) }

    BackHandler(enabled = pila.size > 1) { volver() }

    when (actual) {
        Pantalla.Principal -> PantPrincipal(
            onAbrirAlbum = { id -> irA(Pantalla.Ficha(id)) },
            onEditarAlbum = { id ->
                val primera = RepositorioAltair.paginasDe(id).firstOrNull() ?: RepositorioAltair.creaPagina(id)
                irA(Pantalla.Editor(id, primera.id))
            },
            onExportarAlbum = { id -> irA(Pantalla.ExportarPdf(id)) },
            onAbrirDrive = { irA(Pantalla.Drive()) },
            onAbrirAjustes = { irA(Pantalla.Ajustes) },
        )

        is Pantalla.Ficha -> PantFicha(
            albumId = actual.albumId,
            onVolver = ::volver,
            onEditarPagina = { albId, pagId -> irA(Pantalla.Editor(albId, pagId)) },
            onHojearAlbum = { albId -> irA(Pantalla.Lector(albId)) },
            onExportarPdf = { albId -> irA(Pantalla.ExportarPdf(albId)) },
            onAbrirDrive = { irA(Pantalla.Drive()) },
        )

        is Pantalla.Editor -> PantEditor(
            albumId = actual.albumId,
            paginaIdInicial = actual.paginaId,
            onVolver = ::volver,
            onExportarPdf = { albId -> irA(Pantalla.ExportarPdf(albId)) },
        )

        is Pantalla.Lector -> PantLector(
            albumId = actual.albumId,
            onVolver = ::volver,
        )

        is Pantalla.ExportarPdf -> PantExportarPdf(
            albumId = actual.albumId,
            onVolver = ::volver,
        )

        is Pantalla.Drive -> PantDrive(
            onVolver = ::volver,
            onElegirFoto = actual.onElegirFoto,
            onElegirCarpeta = actual.onElegirCarpeta,
            tituloPersonalizado = actual.tituloPersonalizado,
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
