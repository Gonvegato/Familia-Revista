package com.gonzalo.gamerate

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import kotlin.math.roundToInt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/*
 * Las piezas comunes de la revista en el móvil, las mismas que en el PC (revista.css): el enlace en versalitas, el
 * «← Volver», las pestañas (versalitas, la elegida en tinta con el subrayado de acento y el número en acento) y los
 * filtros (versalitas, el elegido en acento y subrayado). Todas las pantallas usan estas, para que se vean igual.
 */

/** Un enlace de acción en versalitas («BUSCAR», «EDITAR», «+ AÑADIR»…). */
@Composable
fun EnlaceRevista(texto: String, modifier: Modifier = Modifier, acento: Boolean = false, onClick: () -> Unit) {
    Text(texto.uppercase(), color = if (acento) ColGeneral else Charcoal, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp, maxLines = 1,
        modifier = modifier.semantics { role = Role.Button }.press(haptic = false, onClick = onClick).padding(vertical = 10.dp))
}

/** «← VOLVER» (o «← AZABACHE» en lo que cuelga de la portada): siempre el mismo, arriba a la izquierda. */
@Composable
fun VolverRevista(onClick: () -> Unit, texto: String = "Volver") = EnlaceRevista("← $texto", onClick = onClick)

/** Las pestañas de una página: versalitas; la elegida en tinta con el subrayado de acento; su número, en acento. */
@Composable
fun PestanasRevista(nombres: List<String>, sel: Int, modifier: Modifier = Modifier, cuentas: List<Int?>? = null, onSel: (Int) -> Unit) {
    // La fila se desplaza sola hasta la pestaña elegida si no se ve entera (al entrar en «Sagas» desde la portada, por ejemplo)
    val desplazamiento = rememberScrollState()
    val sitios = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }   // pestaña → (x, ancho), en coordenadas del contenido
    var anchoFila by remember { mutableIntStateOf(0) }
    LaunchedEffect(sel, sitios[sel] != null, anchoFila) {
        val (x, w) = sitios[sel] ?: return@LaunchedEffect
        if (anchoFila <= 0) return@LaunchedEffect
        if (x < desplazamiento.value || x + w > desplazamiento.value + anchoFila) desplazamiento.animateScrollTo((x + w / 2 - anchoFila / 2).coerceIn(0, desplazamiento.maxValue))
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().onGloballyPositioned { anchoFila = it.size.width }.drawWithContent {
                // Un degradado en los bordes cuando hay más pestañas por un lado o por otro (para que no parezcan cortadas)
                drawContent()
                val f = 28.dp.toPx()
                if (desplazamiento.value > 0) drawRect(Brush.horizontalGradient(listOf(Paper, Color.Transparent), 0f, f), Offset.Zero, Size(f, size.height))
                if (desplazamiento.value < desplazamiento.maxValue) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Paper), size.width - f, size.width), Offset(size.width - f, 0f), Size(f, size.height))
            }.horizontalScroll(desplazamiento), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Bottom) {
            nombres.forEachIndexed { i, n ->
                val on = i == sel
                Row(Modifier.onGloballyPositioned { c -> sitios[i] = (c.positionInParent().x).roundToInt() to c.size.width }
                    .semantics { selected = on; role = Role.Tab }.press(haptic = false) { onSel(i) }
                    .drawBehind { if (on) drawRect(ColGeneral, topLeft = Offset(0f, size.height - 3.dp.toPx()), size = Size(size.width, 3.dp.toPx())) }
                    .padding(top = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text(n.uppercase(), color = if (on) Charcoal else Muted, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp, maxLines = 1)
                    cuentas?.getOrNull(i)?.let { c -> Text(" $c", color = if (on) Charcoal else Muted,  // (el rojo, solo para lo que se toca: la pestaña activa y los enlaces)
                         fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1) }
                }
            }
        }
        Filete(1.dp, Line)
    }
}

/** Filtros u opciones de una sola elección, todas a la vista (en una línea o en varias): versalitas; el elegido en acento y subrayado. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun FiltrosRevista(opciones: List<String>, sel: Int, modifier: Modifier = Modifier, onSel: (Int) -> Unit) {
    // Todas a la vista: si no caben en una línea, siguen en la siguiente (una fila que se desliza dentro de una página que también
    // se desliza no se dejaba mover: el gesto se lo llevaba la página, y la última opción se veía cortada)
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        opciones.forEachIndexed { i, o -> FiltroRevista(o, i == sel) { onSel(i) } }
    }
}

/** Un filtro suelto (que se enciende y se apaga): versalitas, encendido en acento y subrayado. */
@Composable
fun FiltroRevista(texto: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(texto.uppercase(), color = if (on) ColGeneral else Charcoal, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, maxLines = 1,
        // (el subrayado, por debajo de la letra y con el aire incluido, como en el ordenador: dentro del texto cortaba las letras)
        modifier = modifier.semantics { selected = on }.press(haptic = false, onClick = onClick)
            .drawBehind { if (on) drawRect(ColGeneral, topLeft = Offset(0f, size.height - 9.dp.toPx()), size = Size(size.width, 1.5.dp.toPx())) }
            .padding(top = 8.dp, bottom = 13.dp))
}

/** Las pestañas de Ajustes: las de las hermanas (Apariencia · Jonsu · Cuenta · Avanzado) y una más para las claves. */
val PESTANAS_AJUSTES = listOf("Apariencia", "Polaris", "Cuenta", "Claves", "Avanzado")

/**
 * Ir a una pestaña de Ajustes. 0 Apariencia (la pantalla de estilo, que se pinta por encima); 1 Jonsu (objetivos, categorías, notas);
 * 2 Cuenta, 3 Claves y 4 Avanzado (las tres, en [SettingsScreen], según [AjustesNav.pestana]).
 */
fun irAAjustes(i: Int, ir: (Screen) -> Unit) {
    when (i) {
        0 -> Skin.open = true
        1 -> { Skin.open = false; ir(Screen.Profile) }
        else -> { Skin.open = false; AjustesNav.pestana = i; ir(Screen.Settings) }
    }
}

/** Ir a una pestaña de Ajustes desde la de Apariencia (que se pinta por encima, fuera de la navegación de la app); y cuál de Cuenta, Claves o Avanzado. */
object AjustesNav {
    var ir by androidx.compose.runtime.mutableStateOf<Screen?>(null)
    var pestana by androidx.compose.runtime.mutableIntStateOf(2)
    /** Se ha cerrado Apariencia con «← POLARIS» o Atrás: si debajo quedaba otra pestaña de Ajustes, se va a la portada. */
    var alCerrarApariencia by androidx.compose.runtime.mutableStateOf(false)
}

/**
 * La cabecera de Ajustes, como en Bastet, Seshat y Thot: un bloque de tinta (de lado a lado y bajo la barra de arriba) con «← JONSU» y
 * «AJUSTES.» en grotesca, y debajo las pestañas en bloques (la elegida, en un bloque del acento). Va fuera del margen de la página.
 */
@Composable
fun CabeceraAjustes(sel: Int, onBack: () -> Unit, ir: (Screen) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(Charcoal).statusBarsPadding().padding(horizontal = 20.dp).padding(bottom = 14.dp)) {
            Text("← POLARIS", color = Paper.copy(alpha = 0.75f), fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp, maxLines = 1,
                modifier = Modifier.padding(top = 6.dp).semantics { role = Role.Button }.press(haptic = false, onClick = onBack).padding(vertical = 10.dp))
            NombreConPunto("Ajustes", 52.sp, Paper, Modifier.padding(top = 2.dp), punto = acentoLegible(AcentoBloque, Charcoal, Paper))
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.Bottom) {
            PESTANAS_AJUSTES.forEachIndexed { i, n ->
                val on = i == sel
                // (cinco pestañas: un poco más juntas que en las hermanas, para que quepan en el móvil)
                Text(n.uppercase(), color = if (on) SobreAcento else Charcoal, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.semantics { selected = on; role = Role.Tab }.press(haptic = false) { if (!on) irAAjustes(i, ir) }
                        .background(if (on) Acento else Color.Transparent).padding(horizontal = 9.dp, vertical = 12.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Charcoal))
    }
}

/** Una sección de Ajustes, como en las hermanas: el filete de tinta y el título en grotesca, en mayúsculas. */
@Composable
fun SeccionAjustes(titulo: String, primera: Boolean = false) {
    if (!primera) Box(Modifier.padding(top = 22.dp).fillMaxWidth().height(2.dp).background(Charcoal))
    Text(titulo.uppercase(), color = Charcoal, fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, letterSpacing = 0.sp,
        modifier = Modifier.padding(top = if (primera) 18.dp else 14.dp, bottom = 6.dp))
}


/**
 * La cabecera plegada de la portada: al bajar, el nombre y lo de arriba (buscar, ajustes) se quedan fijos en una barra fina, y el resto de
 * la cabecera se va con la página. Igual en Hiedra, Marfil y Cobalto.
 */
@Composable
fun BarraPlegada(nombre: String, visible: Boolean, fondo: androidx.compose.ui.graphics.Color, acciones: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    androidx.compose.animation.AnimatedVisibility(visible, enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut()) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().background(fondo).statusBarsPadding().padding(horizontal = 28.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(nombre.uppercase(), color = Charcoal, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 1.sp, maxLines = 1, modifier = Modifier.weight(1f))
                acciones()
            }
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(2.dp).background(Charcoal))
        }
    }
}

/** ¿Cuántas columnas caben en la página? Dos en la tableta en horizontal (la página de 1080 dp), una en el móvil y en vertical. */
@Composable
fun columnasDePagina(): Int = if (minOf(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp, 1080) >= 960) 2 else 1

/** Lo que crecen los titulares con sitio de sobra: en la tableta (en vertical y, más, en horizontal). */
@Composable
fun escalaTitular(): Float = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.let { if (it >= 960) 1.45f else if (it >= 700) 1.25f else 1f }

/**
 * Dos columnas, como una revista abierta sobre la mesa: lo de dentro (las filas de una ficha, los bloques de Cifras…) va en su orden,
 * primero la columna de la izquierda y luego la de la derecha, partido donde las dos quedan más iguales, con un filete fino entre ellas.
 * Con [columnas] = 1, uno debajo de otro. Cada pieza se mide una vez, con el ancho de su columna (sin tocar estado al medir).
 */
@Composable
fun ColumnasRevista(columnas: Int, modifier: Modifier = Modifier, hueco: androidx.compose.ui.unit.Dp = 0.dp, content: @Composable () -> Unit) {
    if (columnas <= 1) { Column(modifier.fillMaxWidth()) { content() }; return }
    val filete = Line
    androidx.compose.ui.layout.Layout(content, modifier.fillMaxWidth().drawBehind {
        if (size.height > 0f) drawRect(filete, Offset(size.width / 2f - 0.5.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
    }) { ms, c ->
        val ancho = if (c.hasBoundedWidth) c.maxWidth else 0
        // (las filas de la ficha ya llevan su margen; los bloques de Cifras, no: entre columnas, [hueco])
        val g = hueco.roundToPx()
        val w = ((ancho - g) / 2).coerceAtLeast(0)
        val ps = ms.map { it.measure(androidx.compose.ui.unit.Constraints(minWidth = w, maxWidth = w)) }
        val total = ps.sumOf { it.height }
        // El corte que deja las dos columnas más iguales (sin cambiar el orden)
        var corte = ps.size; var peor = Int.MAX_VALUE; var acc = 0
        for (k in 0..ps.size) {
            val alto = maxOf(acc, total - acc)
            if (alto <= peor) { peor = alto; corte = k }
            if (k < ps.size) acc += ps[k].height
        }
        layout(ancho, peor.coerceAtLeast(0)) {
            var y = 0
            ps.forEachIndexed { i, p ->
                if (i == corte) y = 0
                p.place(if (i < corte) 0 else w + g, y); y += p.height
            }
        }
    }
}
