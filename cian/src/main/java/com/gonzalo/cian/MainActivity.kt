package com.gonzalo.cian

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import com.gonzalo.familia.LaFamilia
import kotlinx.coroutines.launch

/**
 * Altair (`com.gonzalo.cian`) — App de álbumes de viajes y días chulos de La Familia.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LaFamilia.inicia(this)
        TemaEstado.cargar(this)
        Actualizador.cargarEstado(this)

        setContent {
            AltairTheme {
                AltairApp()
            }
        }
    }
}

private sealed interface Pantalla {
    data object Principal : Pantalla
    data class Ficha(val albumId: String) : Pantalla
    data class Editor(val albumId: String, val paginaId: String) : Pantalla
    data class ExportarPdf(val albumId: String) : Pantalla
    data class Drive(val onElegirFoto: ((String, String, String) -> Unit)? = null) : Pantalla
    data object Ajustes : Pantalla
}

@Composable
private fun AltairApp() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val pila = remember { mutableStateListOf<Pantalla>(Pantalla.Principal) }
    val actual = pila.last()

    LaunchedEffect(Unit) {
        scope.launch { Actualizador.comprobar(ctx) }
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
            onAbrirDrive = { irA(Pantalla.Drive(null)) },
            onAbrirAjustes = { irA(Pantalla.Ajustes) },
        )

        is Pantalla.Ficha -> PantFicha(
            albumId = actual.albumId,
            onVolver = ::volver,
            onEditarPagina = { albId, pagId -> irA(Pantalla.Editor(albId, pagId)) },
            onExportarPdf = { albId -> irA(Pantalla.ExportarPdf(albId)) },
            onAbrirDrive = { irA(Pantalla.Drive(null)) },
        )

        is Pantalla.Editor -> PantEditor(
            albumId = actual.albumId,
            paginaIdInicial = actual.paginaId,
            onVolver = ::volver,
            onExportarPdf = { albId -> irA(Pantalla.ExportarPdf(albId)) },
            onAbrirDrivePicker = { cb -> irA(Pantalla.Drive(cb)) },
        )

        is Pantalla.ExportarPdf -> PantExportarPdf(
            albumId = actual.albumId,
            onVolver = ::volver,
        )

        is Pantalla.Drive -> PantDrive(
            onVolver = ::volver,
            onElegirFoto = actual.onElegirFoto,
        )

        Pantalla.Ajustes -> PantAjustes(
            onVolver = ::volver,
            onAbrirDrive = { irA(Pantalla.Drive(null)) },
        )
    }
}
