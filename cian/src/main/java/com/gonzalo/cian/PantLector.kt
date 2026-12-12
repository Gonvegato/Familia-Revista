package com.gonzalo.cian

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.MauFuera
import com.gonzalo.familia.Vibra
import com.gonzalo.familia.pasoDePagina
import kotlinx.coroutines.launch

/**
 * Modo lectura «libro» a pantalla completa (Step 6):
 *  - Fondo oscuro inmersivo (#0D1411).
 *  - Deslizar horizontal fluido (`HorizontalPager` + `pasoDePagina` + `Vibra.tic`).
 *  - En apaisado agrupa páginas en pliegos de doble página con sombra de lomo central.
 *  - Tocar el lienzo oculta/muestra los controles flotantes (HUD) e incluye «Compartir lámina ↗» como PNG.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PantLector(
    albumId: String,
    onVolver: () -> Unit,
    dePareja: Boolean = false,
) {
    MauFuera()
    val ctx = LocalContext.current
    val vista = LocalView.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios
    val parejaVer = ParejaAltair.version

    val album = remember(albumId, dePareja, cambios, parejaVer) {
        if (dePareja) ParejaAltair.albumPareja(albumId) else RepositorioAltair.album(albumId)
    }
    val paginas = remember(albumId, dePareja, cambios, parejaVer) {
        if (dePareja) ParejaAltair.paginasParejaDe(albumId) else RepositorioAltair.paginasDe(albumId)
    }

    var tokenDrive by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { tokenDrive = DriveAltair.tokenValido(ctx) }

    val tintaClara = Color(0xFFF4F1E8)
    val acentoClaro = Color(0xFF6DD4B0)

    if (album == null || paginas.isEmpty()) {
        Box(
            Modifier.fillMaxSize().background(Color(0xFF0D1411)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Álbum vacío", fontFamily = Grotesca, fontWeight = FontWeight.Bold, color = tintaClara)
                EnlaceRevista("← Volver", color = acentoClaro, onClick = onVolver)
            }
        }
        return
    }

    val cfg = LocalConfiguration.current
    val esApaisado = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE || cfg.screenWidthDp > cfg.screenHeightDp

    val pliegos = remember(paginas, esApaisado) {
        if (!esApaisado) {
            paginas.map { listOf(it) }
        } else if (paginas.size <= 1) {
            listOf(paginas)
        } else {
            listOf(listOf(paginas.first())) + paginas.drop(1).chunked(2)
        }
    }

    val pagerState = rememberPagerState { pliegos.size.coerceAtLeast(1) }
    var asentadoPrev by remember { mutableIntStateOf(0) }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != asentadoPrev) {
            asentadoPrev = pagerState.settledPage
            Vibra.tic(vista)
        }
    }
    LaunchedEffect(pliegos.size) {
        if (pagerState.currentPage >= pliegos.size) {
            pagerState.scrollToPage((pliegos.size - 1).coerceAtLeast(0))
        }
    }

    var mostrarHud by remember { mutableStateOf(true) }
    var exportandoLamina by remember { mutableStateOf(false) }
    var paseActivo by remember { mutableStateOf(false) }

    LaunchedEffect(paseActivo, pagerState.settledPage, pagerState.isScrollInProgress, pliegos.size) {
        if (paseActivo && pliegos.size > 1 && !pagerState.isScrollInProgress) {
            kotlinx.coroutines.delay(4_500L)
            if (paseActivo) {
                if (pagerState.currentPage < pliegos.lastIndex) {
                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                } else {
                    paseActivo = false
                }
            }
        }
    }

    val pliegoActual = pliegos.getOrNull(pagerState.currentPage.coerceIn(0, (pliegos.size - 1).coerceAtLeast(0)))
        ?: listOf(paginas.first())
    val paginaFocus = pliegoActual.first()
    val idxFocus = paginas.indexOfFirst { it.id == paginaFocus.id }.coerceAtLeast(0)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1411))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { mostrarHud = !mostrarHud },
    ) {
        HorizontalPager(
            state = pagerState,
            key = { pos -> pliegos.getOrNull(pos)?.joinToString("-") { it.id } ?: "pliego_$pos" },
            beyondViewportPageCount = 1,
            flingBehavior = pasoDePagina(pagerState),
            pageSpacing = 18.dp,
            modifier = Modifier.fillMaxSize(),
        ) { spreadIdx ->
            val spread = pliegos.getOrNull(spreadIdx).orEmpty()
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (esApaisado) 24.dp else 14.dp, vertical = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                val aspect = album.formato.ratio
                if (spread.size == 1) {
                    val pag = spread.first()
                    val ancho = min(maxWidth, maxHeight * aspect)
                    MiniaturaPagina(
                        pagina = pag,
                        formato = album.formato,
                        tokenDrive = tokenDrive,
                        filtroAlbum = album.filtroAlbum,
                        album = album,
                        modifier = Modifier
                            .width(ancho)
                            .shadow(16.dp),
                    )
                } else if (spread.size >= 2) {
                    val anchoIndividual = min((maxWidth - 4.dp) / 2f, maxHeight * aspect)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.shadow(18.dp),
                    ) {
                        MiniaturaPagina(
                            pagina = spread[0],
                            formato = album.formato,
                            tokenDrive = tokenDrive,
                            filtroAlbum = album.filtroAlbum,
                            album = album,
                            modifier = Modifier.width(anchoIndividual),
                        )
                        Box(
                            Modifier
                                .width(6.dp)
                                .height(anchoIndividual / aspect)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0x44000000),
                                            Color(0x99000000),
                                            Color(0x33000000),
                                        )
                                    )
                                )
                        )
                        MiniaturaPagina(
                            pagina = spread[1],
                            formato = album.formato,
                            tokenDrive = tokenDrive,
                            filtroAlbum = album.filtroAlbum,
                            album = album,
                            modifier = Modifier.width(anchoIndividual),
                        )
                    }
                }
            }
        }

        // Barra superior flotante
        AnimatedVisibility(
            visible = mostrarHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xD90D1411))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnlaceRevista("← Volver", color = tintaClara) {
                    Vibra.clic(vista)
                    onVolver()
                }
                Text(
                    album.titulo.uppercase(),
                    fontFamily = Grotesca,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = tintaClara,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pliegos.size > 1) {
                        EnlaceRevista(
                            texto = if (paseActivo) "❚❚ Pausa" else "▶ Pase",
                            color = if (paseActivo) acentoClaro else tintaClara.copy(alpha = 0.85f),
                        ) {
                            Vibra.clic(vista)
                            paseActivo = !paseActivo
                        }
                    }
                    EnlaceRevista(
                        texto = if (exportandoLamina) "Guardando…" else "Lámina ↗",
                        color = acentoClaro,
                    ) {
                        if (!exportandoLamina) {
                            exportandoLamina = true
                            scope.launch {
                                runCatching {
                                    val file = ExportadorPdf.exportarPaginaImagen(
                                        ctx = ctx,
                                        album = album,
                                        pagina = paginaFocus,
                                        numeroPagina = idxFocus + 1,
                                        totalPaginas = paginas.size,
                                    )
                                    ExportadorPdf.compartirPaginaImagen(ctx, file, album.titulo)
                                    MauAltair.laminaLista()
                                }
                                exportandoLamina = false
                            }
                        }
                    }
                }
            }
        }

        // Pie flotante con indicador de página / pliego
        AnimatedVisibility(
            visible = mostrarHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            val etiquetaPliego = if (pliegoActual.size >= 2) {
                val i1 = paginas.indexOfFirst { it.id == pliegoActual[0].id } + 1
                val i2 = paginas.indexOfFirst { it.id == pliegoActual[1].id } + 1
                "PLIEGO · PÁGS %02d–%02d / %02d".format(i1, i2, paginas.size)
            } else {
                val prefijo = if (idxFocus == 0) "PORTADA · " else ""
                "${prefijo}PÁG %02d / %02d".format(idxFocus + 1, paginas.size)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xD90D1411))
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "‹",
                        fontFamily = Grotesca,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = if (pagerState.currentPage > 0) tintaClara else tintaClara.copy(alpha = 0.28f),
                        modifier = Modifier
                            .clickable(enabled = pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) }
                            }
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                    Text(
                        etiquetaPliego,
                        fontFamily = Body,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.2.sp,
                        color = tintaClara.copy(alpha = 0.88f),
                    )
                    Text(
                        "›",
                        fontFamily = Grotesca,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        color = if (pagerState.currentPage < pliegos.lastIndex) tintaClara else tintaClara.copy(alpha = 0.28f),
                        modifier = Modifier
                            .clickable(enabled = pagerState.currentPage < pliegos.lastIndex) {
                                scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pliegos.lastIndex)) }
                            }
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }

                if (pliegos.size in 2..18) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        pliegos.forEachIndexed { i, _ ->
                            val act = i == pagerState.currentPage
                            Box(
                                Modifier
                                    .size(if (act) 18.dp else 6.dp, 6.dp)
                                    .clip(CircleShape)
                                    .background(if (act) acentoClaro else tintaClara.copy(alpha = 0.35f))
                                    .clickable { scope.launch { pagerState.animateScrollToPage(i) } }
                            )
                        }
                    }
                }
            }
        }
    }
}
