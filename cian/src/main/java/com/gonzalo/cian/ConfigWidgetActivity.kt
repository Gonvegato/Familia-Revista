package com.gonzalo.cian

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.EstiloWidgetActivity

/**
 * Configuración de widgets de Altair:
 *  - Primero muestra el selector compartido de los 4 estilos de La Familia (`EstiloWidgetActivity`):
 *    Cabecera de color, Papel teñido, Marco de color, Todo acento (y Como ahora).
 *  - Después, en los widgets «Fotos del álbum» y «Portada de álbum», deja elegir si mostrar siempre el último
 *    álbum o fijar un álbum concreto.
 */
class ConfigWidgetActivity : EstiloWidgetActivity() {
    override val nombreApp = "Altair"
    override val papelApp = 0xFFEDF2EE.toInt()
    override val tintaApp = 0xFF16231D.toInt()
    override val acentoApp = 0xFF2D7A62.toInt()

    override fun preparar() = Widgets.preparar(this)
    override suspend fun previas(id: Int) = Widgets.previas(this, id)
    override fun repintar(id: Int) = Widgets.repintar(this, id)

    override fun despues(id: Int): Boolean {
        if (Widgets.tipoDe(this, id) !in setOf(WTipo.SOLO_FOTO, WTipo.FOTOS_ALBUM, WTipo.PORTADA)) return false
        setContent {
            AltairTheme {
                ElegirAlbumWidget { albumId ->
                    Widgets.ponFijo(this, id, albumId)
                    listo()
                }
            }
        }
        return true
    }
}

@Composable
private fun ElegirAlbumWidget(alElegir: (String?) -> Unit) {
    var busca by remember { mutableStateOf("") }
    val todos = remember { RepositorioAltair.albumes() }
    val lista = remember(todos, busca) {
        val q = busca.trim()
        if (q.isEmpty()) todos
        else todos.filter {
            it.titulo.contains(q, ignoreCase = true) || it.lugar.contains(q, ignoreCase = true)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Paper)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Antetitulo("Widget", Modifier.padding(top = 14.dp), color = Acento, conCuadro = false)
        FitTitle("¿De qué álbum?", 36.sp, 38.sp, letterSpacing = (-1).sp, maxLines = 2)
        Filete(3.dp)

        Column(
            Modifier
                .fillMaxWidth()
                .clickable { alElegir(null) }
                .padding(vertical = 12.dp),
        ) {
            Text("El último álbum", color = Charcoal, fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
            Text(
                "SE ACTUALIZA SOLO CON TU ÁLBUM MÁS RECIENTE",
                color = Muted, fontFamily = Body, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
            )
        }
        Filete(2.dp)
        CampoRevista("Buscar", busca, "un álbum fijo") { busca = it }

        LazyColumn(Modifier.fillMaxSize()) {
            if (lista.isEmpty()) {
                item {
                    Text(
                        "Todavía no hay álbumes en Altair.",
                        color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 17.sp,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                }
            }
            items(lista, key = { it.id }) { alb ->
                val pags = remember(alb.id) { RepositorioAltair.paginasDe(alb.id) }
                val nFotos = remember(alb.id) { Widgets.fotosDeAlbum(alb, pags).size }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { alElegir(alb.id) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(alb.titulo, color = Charcoal, fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, maxLines = 2)
                        val meta = listOf(alb.tipo.nombre, alb.lugar, alb.fechaTexto, "$nFotos fotos")
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                        Text(
                            meta.uppercase(),
                            color = Muted, fontFamily = Body, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                        )
                    }
                    Text("→", color = Acento, fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
                Filete(1.dp, Line)
            }
        }
    }
}
