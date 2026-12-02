package com.gonzalo.gamerate

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Las fichas de la interfaz Revista: sin imágenes, el titular enorme y la página dividida en casillas con filetes,
 * como una revista de verdad (Guías | Nota, Opinión, Horas | Enlaces…). Cada casilla lleva su antetítulo.
 */

/** Antetítulo de casilla (con una acción a la derecha, opcional). */
/** Una casilla de texto con el estilo de la revista (la misma que en Hiedra, Marfil y Cobalto): etiqueta en versalitas, texto en cursiva sobre un filete. */
@Composable
fun CampoRevista(etiqueta: String, valor: String, pista: String, secreto: Boolean = false, ascii: Boolean = false, alCambiar: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text(etiqueta.uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.width(96.dp).padding(bottom = 3.dp))
            Box(Modifier.weight(1f)) {
                if (valor.isEmpty()) Text(pista, color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 18.sp)
                androidx.compose.foundation.text.BasicTextField(valor, alCambiar, singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Charcoal, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 18.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(ColGeneral),
                    visualTransformation = if (secreto) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        capitalization = if (ascii || secreto) androidx.compose.ui.text.input.KeyboardCapitalization.None else androidx.compose.ui.text.input.KeyboardCapitalization.Words,
                        autoCorrect = false,
                        keyboardType = if (secreto) androidx.compose.ui.text.input.KeyboardType.Password else if (ascii) androidx.compose.ui.text.input.KeyboardType.Ascii else androidx.compose.ui.text.input.KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth())
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Charcoal))
    }
}

/** El interruptor de la revista (el mismo que en Hiedra, Marfil y Cobalto): un cuadrado que se enciende en el acento. */
@Composable
fun Interruptor(activo: Boolean, alCambiar: (Boolean) -> Unit) {
    val fondo by androidx.compose.animation.animateColorAsState(if (activo) ColGeneral else Sand, label = "sw")
    val forma = androidx.compose.foundation.shape.RoundedCornerShape(4.dp)
    Box(Modifier.width(48.dp).height(28.dp).clip(forma).background(fondo).border(1.dp, if (activo) ColGeneral else Line, forma)
        .clickable(role = androidx.compose.ui.semantics.Role.Switch) { alCambiar(!activo) }.padding(3.dp)) {
        Box(Modifier.align(if (activo) Alignment.CenterEnd else Alignment.CenterStart).size(22.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp)).background(if (activo) sobre(ColGeneral, Paper, Charcoal) else Muted))
    }
}

/** La casilla «Portada» de la ficha: la misma imagen que tiene en Hiedra o en Marfil (o la que pusiste aquí); sin ninguna, la inicial sobre arena. */
@Composable
fun MagPortada(cover: String, name: String, clave: String? = null) {
    // Ocupa el ancho de su casilla (como mucho 200 dp) en proporción 2:3. Mide lo mismo cuando la fila de dos casillas pregunta cuánto
    // ocupa (IntrinsicSize.Min) que cuando se pinta: con width + aspectRatio la fila se medía como si la portada llenara la casilla y
    // la portada salía pequeña con un hueco enorme debajo (en la tablet, sobre todo)
    // (en la tableta, hasta 260 dp: con 200 la casilla quedaba medio vacía y la nota de al lado, más alta que la portada)
    val tope = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 700) 260.dp else 200.dp
    val maxPx = with(androidx.compose.ui.platform.LocalDensity.current) { tope.roundToPx() }
    Box(Modifier.layout { m, c ->
            val w = if (c.hasBoundedWidth) minOf(c.maxWidth, maxPx) else maxPx
            val h = w * 3 / 2
            val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
            layout(w, h) { p.place(0, 0) }
        }.sharedCover(clave).then(if (cover.isBlank()) Modifier.background(fondoTela(name)) else Modifier.background(Sand)), contentAlignment = Alignment.Center) {
        if (cover.isNotBlank()) coil.compose.AsyncImage(cover, name, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, colorFilter = Ediciones.filtro)
        else Text(name.take(1).uppercase(), fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, color = PAPEL_TELA.copy(alpha = 0.88f))
    }
}

@Composable
fun MagLabel(text: String, action: String? = null, onAction: (() -> Unit)? = null, numero: Int? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = if (numero != null) Alignment.Bottom else Alignment.CenterVertically) {
        // (numerada, como las secciones de las fichas de las hermanas: «01» en el acento y el nombre en grotesca)
        if (numero != null) {
            Text("%02d".format(numero), color = Acento, fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, letterSpacing = 0.sp, modifier = Modifier.padding(end = 8.dp))
            Text(text, color = Charcoal, fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 20.sp, maxLines = 2, modifier = Modifier.weight(1f))
        } else Box(Modifier.weight(1f)) { Antetitulo(text, tam = 12.sp, conCuadro = false) }
        if (action != null && onAction != null) Text(action.uppercase(), color = ColGeneral, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp,
            modifier = Modifier.clickable(onClick = onAction).padding(4.dp))
    }
}

/** Casilla a todo lo ancho, con filete grueso arriba. */
@Composable
fun MagFull(label: String?, action: String? = null, onAction: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        // Sin antetítulo, lo de dentro (paneles de progreso, partes…) ya trae su propio filete
        if (label != null) Filete(2.dp)
        Column(Modifier.fillMaxWidth().padding(top = if (label != null) 12.dp else 0.dp, bottom = 18.dp)) {
            if (label != null) MagLabel(label, action, onAction)
            content()
        }
    }
}

/** Dos casillas lado a lado, separadas por un filete vertical que llega de arriba abajo. */
@Composable
fun MagSplit(
    left: String, right: String,
    leftContent: @Composable ColumnScope.() -> Unit, rightContent: @Composable ColumnScope.() -> Unit,
    leftWeight: Float = 1f, rightWeight: Float = 1f,
    leftAction: Pair<String, () -> Unit>? = null, rightAction: Pair<String, () -> Unit>? = null
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Filete(2.dp)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Column(Modifier.weight(leftWeight).padding(top = 12.dp, bottom = 18.dp, end = 12.dp)) {
                MagLabel(left, leftAction?.first, leftAction?.second); leftContent()
            }
            Box(Modifier.fillMaxHeight().width(1.5.dp).background(Charcoal))
            Column(Modifier.weight(rightWeight).padding(top = 12.dp, bottom = 18.dp, start = 12.dp)) {
                MagLabel(right, rightAction?.first, rightAction?.second); rightContent()
            }
        }
    }
}

/** Un enlace de texto de la casilla «Enlaces» (o cualquier acción): serif, con flecha. */
@Composable
fun MagLink(text: String, sub: String? = null, accent: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 5.dp)) {
        Text("$text\u00A0→", fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 21.sp, color = if (accent) ColGeneral else Charcoal)
        if (sub != null) Text(sub.uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

/** Elegir una de pocas opciones en una casilla: mayúsculas pequeñas, la elegida en acento y subrayada. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MagChoice(options: List<String>, selected: Int, label: String? = null, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (label != null) Text(label.uppercase(), color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Text(
                    o.uppercase(), color = if (on) ColGeneral else Charcoal, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp,
                    // (el subrayado se pinta con el aire de abajo incluido: dentro del texto salía tachado)
                    modifier = Modifier.clickable(enabled = !on) { onPick(i) }
                        .drawBehind { if (on) drawRect(ColGeneral, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - 6.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 1.5.dp.toPx())) }
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

/** Una línea dato · valor con puntos guía (como el índice de una revista). */
@Composable
fun MagFact(label: String, value: String) {
    // La cifra siempre pegada a la derecha y los puntos llenando lo que queda (con dos pesos en una fila, la fila no
    // llegaba al borde y cada cifra quedaba en un sitio). Sin BoxWithConstraints: las casillas se miden por intrínsecos.
    androidx.compose.ui.layout.Layout(
        content = {
            Text(label, fontSize = 14.sp, color = Muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Box(Modifier.drawBehind {
                drawLine(Muted.copy(alpha = 0.6f), Offset(0f, size.height - 2), Offset(size.width, size.height - 2), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 6f)))
            })
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
    ) { ms, c ->
        val v = ms[2].measure(androidx.compose.ui.unit.Constraints())
        val hueco = 6.dp.roundToPx()
        val ancho = if (c.hasBoundedWidth) c.maxWidth else null
        val anchoEtiqueta = ms[0].maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity)
        if (ancho == null || anchoEtiqueta + v.width + hueco * 2 <= ancho) {
            // Cabe en una línea: etiqueta, puntos y cifra
            val l = ms[0].measure(androidx.compose.ui.unit.Constraints(maxWidth = ancho?.let { (it - v.width - hueco * 2).coerceAtLeast(0) } ?: androidx.compose.ui.unit.Constraints.Infinity))
            val w = ancho ?: (l.width + v.width + hueco * 6)
            val puntos = (w - l.width - v.width - hueco * 2).coerceAtLeast(0)
            val h = maxOf(l.height, v.height)
            val d = ms[1].measure(androidx.compose.ui.unit.Constraints.fixed(puntos, 12.dp.roundToPx().coerceAtMost(h)))
            layout(w, h) {
                l.place(0, h - l.height)
                d.place(l.width + hueco, h - d.height - 3.dp.roundToPx())
                v.place(w - v.width, h - v.height)
            }
        } else {
            // En una casilla estrecha no cabe todo: la etiqueta entera arriba (nada de «Termin…») y, debajo, los puntos y la cifra a la derecha
            val l = ms[0].measure(androidx.compose.ui.unit.Constraints(maxWidth = ancho))
            val puntos = (ancho - v.width - hueco).coerceAtLeast(0)
            val d = ms[1].measure(androidx.compose.ui.unit.Constraints.fixed(puntos, 12.dp.roundToPx().coerceAtMost(v.height)))
            val h = l.height + v.height
            layout(ancho, h) {
                l.place(0, 0)
                d.place(0, h - d.height - 3.dp.roundToPx())
                v.place(ancho - v.width, h - v.height)
            }
        }
    }
}

/** La nota en cifras enormes y, debajo, los criterios con puntos guía. */
@Composable
fun MagScore(general: Int, scores: List<Int>, kind: Kind, big: Dp = 0.dp) {
    // En una casilla estrecha, la cifra encoge (nunca se parte en dos líneas)
    val k = (LocalCellFraction.current / 0.5f).coerceIn(0.55f, 1f)
    Row(verticalAlignment = Alignment.Bottom) {
        Text("$general", color = ColorCifras, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = (84 * k).sp, lineHeight = (80 * k).sp, letterSpacing = (-3 * k).sp, maxLines = 1, softWrap = false)
        Text("/100", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 12.dp))
    }
    if (kind.crit > 1) {
        Spacer(Modifier.height(6.dp))
        for (i in 1..kind.crit) MagFact(kind.labels.getOrElse(i) { "" }, "${scores.getOrElse(i) { 0 }}")
    }
}

/** El texto de la opinión con capitular (la primera letra grande y en rojo). */
@Composable
fun MagBody(text: String) {
    val t = text.trim()
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold, color = ColGeneral, fontFamily = Display)) { append(t.take(1)) }
            append(t.drop(1))
        },
        fontFamily = Display, fontSize = 19.sp, lineHeight = 29.sp
    )
}

/** Las notas de Rotten Tomatoes en grande (crítica y público). */
@Composable
fun MagCritics(kind: Kind, id: Long, name: String) {
    val rt = rememberRt(kind, id, name)
    if (rt == null || (rt.tomato < 0 && rt.popcorn < 0)) { Text("Sin notas en Rotten Tomatoes.", color = Muted, fontStyle = FontStyle.Italic, fontFamily = Display, fontSize = 15.sp); return }
    val ctx = LocalContext.current
    Column(Modifier.clickable { if (rt.url.isNotBlank()) openUrl(ctx, rt.url) }) {
        if (rt.tomato >= 0) {
            Row(verticalAlignment = Alignment.CenterVertically) { TomatoIcon(rt.fresh, 20.dp); Spacer(Modifier.width(6.dp)); Text("${rt.tomato}%", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 40.sp) }
            Text("CRÍTICA", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        if (rt.popcorn >= 0) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { PopcornIcon(20.dp); Spacer(Modifier.width(6.dp)); Text("${rt.popcorn}%", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 30.sp) }
            Text("PÚBLICO", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

/** Dónde verla en España: en qué plataformas está (suscripción, alquiler, compra o gratis), con sus logos. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MagDonde(kind: Kind, id: Long, name: String) {
    val ctx = LocalContext.current
    val key = remember { Store(ctx).tmdbKey }
    var cargando by remember(id) { mutableStateOf(DondeVer.guardado(kind, id) == null) }
    val d by produceState(DondeVer.guardado(kind, id), kind.id, id) { value = DondeVer.de(kind, id, name, key); cargando = false }
    val dd = d
    when {
        cargando && dd == null -> Text("Buscando dónde verla…", color = Muted, fontStyle = FontStyle.Italic, fontFamily = Display, fontSize = 15.sp)
        dd == null && key.isBlank() -> Text("Pon tu clave de TMDB en Ajustes\u00A0→ Claves para ver en qué plataformas está.", color = Muted, fontStyle = FontStyle.Italic, fontFamily = Display, fontSize = 15.sp)
        dd == null -> Text("No se ha podido mirar dónde verla (¿sin conexión?).", color = Muted, fontStyle = FontStyle.Italic, fontFamily = Display, fontSize = 15.sp)
        else -> Column(Modifier.fillMaxWidth().clickable(enabled = dd.link.isNotBlank()) { openUrl(ctx, dd.link) }) {
            if (dd.emision.isNotBlank()) Text("Se emite en ${dd.emision}", fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.padding(bottom = 6.dp))
            if (dd.vacio) {
                if (key.isBlank()) Text("Con tu clave de TMDB (Ajustes\u00A0→ Claves), también en qué plataformas está.", color = Muted, fontSize = 13.sp)
                else Text("Ahora mismo no está en ninguna plataforma en España.", color = Muted, fontStyle = FontStyle.Italic, fontFamily = Display, fontSize = 15.sp)
            }
            listOf("En suscripción" to dd.suscripcion, "Gratis" to dd.gratis, "Alquiler" to dd.alquiler, "Compra" to dd.compra).forEach { (t, l) ->
                if (l.isNotEmpty()) {
                    Text(t.uppercase(), color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        l.take(8).forEach { p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (p.logo.isNotBlank()) coil.compose.AsyncImage(p.logo, p.nombre, Modifier.size(28.dp).clip(shp(6.dp)))
                                Text(p.nombre, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                            }
                        }
                    }
                }
            }
            if (!dd.vacio) Text("DATOS DE JUSTWATCH" + if (dd.link.isNotBlank()) " · VER MÁS\u00A0→" else "", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Horas: las tuyas en grande y las habituales (historia, extras, completo) con puntos guía. */
@Composable
fun MagHours(mine: Int, main: Int, extra: Int, full: Int, msg: String = "", enCurso: Boolean = false) {
    if (mine > 0) {
        val k = (LocalCellFraction.current / 0.5f).coerceIn(0.6f, 1f)
        Text(shortHours(mine), fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = (40 * k).sp, lineHeight = (42 * k).sp, maxLines = 1, softWrap = false)
        Text("TUS HORAS", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        // Jugando: lo que llevas frente a lo que suele durar la historia
        if (enCurso && main > 0) {
            val pct = mine * 100 / main
            BarraAvance(mine.toFloat() / main, Modifier.padding(top = 10.dp))
            Text(if (pct < 100) "VAS POR EL $pct % DE LA HISTORIA" else "YA MÁS DE LO QUE SUELE DURAR", color = if (pct < 100) Muted else ColGeneral, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, lineHeight = 13.sp, modifier = Modifier.padding(top = 5.dp))
        }
        Spacer(Modifier.height(8.dp))
    }
    if (main > 0) MagFact("Historia", shortHours(main))
    if (extra > 0) MagFact("+ Extras", shortHours(extra))
    if (full > 0) MagFact("Completo", shortHours(full))
    if (mine <= 0 && main <= 0 && extra <= 0 && full <= 0) Text(msg.ifBlank { "Sin horas todavía." }, color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp)
}

/** Final de la ficha: «Editar» grande, como pie de página. */
@Composable
fun MagFooter(text: String = "Editar", onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(Charcoal))
        Text("${text.uppercase()}\u00A0→", color = ColGeneral, fontSize = 14.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp,
            modifier = Modifier.clickable(onClick = onClick).padding(vertical = 18.dp))
    }
}

/** Ficha de revista de algo ya valorado (modo lectura; «Editar» abre el diseño de la página). */
@Composable
fun RevistaGameRead(
    g: Game, kind: Kind, partnerName: String, theirs: String?, ttbMsg: String,
    onBack: () -> Unit, onFav: () -> Unit, onPartner: (() -> Unit)?,
    onExport: (Game, ExportMode) -> Unit, onRecommend: (() -> Unit)?,
    onDelete: (() -> Unit)? = null, onArt: ((hero: Boolean) -> Unit)? = null, onEdit: () -> Unit
) {
    val ctx = LocalContext.current
    var designing by remember(g.id) { mutableStateOf(false) }
    // ---- Jonsu 1.8: la ficha a doble página
    var encuadrando by remember { mutableStateOf(false) }
    val deck = listOfNotNull(
        g.creator.ifBlank { null }?.let { "de $it" }, kind.title,
        g.platform.ifBlank { null },
        if (g.end > 0L) "terminado el ${fmtDay(g.end)}" else null
    ).joinToString(" · ").replace(Regex("(\\d) (h|min|págs?\\.)"), "$1\u00A0$2")
    val sinNota = Hermanas.sinValorar(g)
    AperturaFicha(
        "${kind.id}:${g.id}", g.cover, g.hero, g.name,
        listOfNotNull(if (kind.isGame) "Pasado" else if (kind.isBook) "Leído" else kind.doneWord.removeSuffix("s"), if (sinNota) "sin valorar" else "${g.general}").joinToString(" · "),
        deck, onBack,
        acciones = listOfNotNull(
            if (onPartner != null && !designing) "Pareja" to onPartner else null,
            if (!designing) (if (g.fav) "★" else "☆") to onFav else null,
            if (onArt != null) "Imágenes" to { onArt(false) } else null,
            (if (designing) "Listo" else "Editar") to { designing = !designing },
        ),
        principal = if (sinNota) ("Valorar" to onEdit) else principalDe(ctx, kind, g.id), alEncuadrar = { encuadrando = true }
    )
    if (encuadrando) EditorEncuadreFondo(g.hero.ifBlank { g.cover }, "${kind.id}:${g.id}") { encuadrando = false }
    if (theirs != null) Box(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) { TheirReaction(partnerName, theirs) }
    if (designing) DesignHint(onData = onEdit, name = g.name, onDelete = onDelete, onArt = onArt, hasHero = kind.admiteFondo)
    Spacer(Modifier.height(14.dp))

    val defs = linkedMapOf<String, MagDef>()
    // (la portada ya está en la apertura, con su paspartú: no se repite en la página)
            if (false) defs["portada"] = MagDef("Portada") { MagPortada(g.cover, g.name, coverKey(kind.id, g.id)) }
    defs["nota"] = MagDef("Nota") {
        if (Hermanas.sinValorar(g)) {
            Text("Sin valorar", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 32.sp)
            Text(if (kind.isBook) "Lo diste por leído en Lyra." else if (kind.isGame) "Lo diste por pasado en Orion." else "Aún sin nota.", color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp)
            MagLink("Valorar", accent = true, onClick = onEdit)
        } else MagScore(g.general, g.scores(), kind)
    }
    if (kind.isMovie || kind.isTv) defs["critica"] = MagDef("Crítica") { MagCritics(kind, g.id, g.name) }
    if (kind.isMovie || kind.isTv) defs["donde"] = MagDef("Dónde verla") { MagDonde(kind, g.id, g.name) }
    if (kind.isBook) defs["lectura"] = MagDef("Lectura") { LecturaMarfil(g.id, g.name, g.pages, g.minutes) }
    defs["opinion"] = MagDef("Opinión", "Escribir" to onEdit) {
        if (g.review.isNotBlank()) MagBody(g.review)
        else Text("Aún no has escrito nada.", color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 17.sp)
    }
    if (kind.isGame) defs["horas"] = MagDef("Horas") { MagHours(g.minutes, g.ttbMain, g.ttbExtra, g.ttbFull, ttbMsg) }
    // Cómo lo jugaste o lo leíste, día a día (solo si Hiedra o Marfil han contado algo)
    val ses = if (Mode.viewP) null else rememberSesiones(kind, g.id, g.end)
    if (ses != null) defs["sesiones"] = MagDef("Sesiones") { MagSesiones(ses, kind, terminado = true) }
    // Lo que has escrito de esto en tu diario (solo si hay algo)
    if (!Mode.viewP && DiarioHub.de(kind.id, g.id).isNotEmpty()) defs["diario"] = MagDef("En tu diario", "Escribir" to { DiarioHub.escribirSobre?.invoke(kind, g.id) }) { DiarioDeFicha(kind, g.id) }
    defs["enlaces"] = MagDef("Enlaces") {
        if (!Mode.viewP && (kind.isMovie || kind.isTv)) VerEnMostaza(kind, g.id)
        if (!Mode.viewP) MagLink("Escribir en el diario") { DiarioHub.escribirSobre?.invoke(kind, g.id) }
        if (kind.hasSoundtrack) MagLink("Banda sonora", "YouTube Music") { openSoundtrack(ctx, g.name) }
        SagaLink(g.id, kind)
        PartnerFileLink(g.id, kind)
        MagLink("Compartir") { onExport(g, ExportMode.Share) }
        // Exportar la ficha: un solo enlace y debajo el formato
        Text("Exportar", fontFamily = Display, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 5.dp))
        MagChoice(listOf("JPG", "PDF"), -1) { onExport(g, if (it == 0) ExportMode.Jpg else ExportMode.Pdf) }
        if (onRecommend != null) MagLink("Recomendar", "a $partnerName", accent = true, onClick = onRecommend)
    }
    defs["datos"] = MagDef("Datos") { GameFacts(g, kind) }
    val defaults = when {
        kind.isGame -> magRows(listOf("nota", "portada"), listOf("opinion"), listOf("horas", "sesiones"), listOf("diario"), listOf("datos", "enlaces"))
        kind.isMovie || kind.isTv -> magRows(listOf("critica", "nota"), listOf("opinion"), listOf("diario"), listOf("datos", "enlaces"), listOf("donde"))
        kind.isBook -> magRows(listOf("nota", "portada"), listOf("opinion"), listOf("lectura", "sesiones"), listOf("diario"), listOf("datos", "enlaces"))
        else -> magRows(listOf("datos", "nota"), listOf("opinion"), listOf("diario"), listOf("enlaces"))
    }
    MagPage("v:${kind.id}:${g.id}", "tpl:v:${kind.id}", kind.title, defaults, defs, kind, g.id, g.name, designing)
    if (designing) MagFooter("Listo") { designing = false } else MagFooter { designing = true }
}

/** Aviso del modo edición: qué se puede hacer y el enlace a los datos (nota, horas, fechas…). */
@Composable
fun DesignHint(onData: () -> Unit, name: String = "", onDelete: (() -> Unit)? = null, onArt: ((hero: Boolean) -> Unit)? = null, hasHero: Boolean = true) {
    var sure by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp).background(Sand).padding(12.dp)) {
        // La portada y el fondo de la ficha (de internet, de tus archivos, de la galería o de otro dispositivo tuyo)
        if (onArt != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton({ onArt(false) }, shape = shp(4.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Image, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Cambiar portada")
                }
                if (hasHero) OutlinedButton({ onArt(true) }, shape = shp(4.dp), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Wallpaper, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Cambiar fondo")
                }
            }
        }
        Text("Toca una casilla para elegir qué va en ella (o texto libre, o una imagen). Arrastra el círculo de la línea para moverla." +
            // (en la tableta en horizontal se lee a dos columnas; se edita a una, para mover las filas)
            if (columnasDePagina() > 1) " Al leerla, las filas se reparten en dos columnas, en este orden." else "",
            fontSize = 13.sp, lineHeight = 18.sp)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("DATOS Y NOTA\u00A0→", color = ColGeneral, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp, modifier = Modifier.clickable(onClick = onData).padding(vertical = 4.dp))
            Spacer(Modifier.weight(1f))
            // Por si lo añadiste por error
            if (onDelete != null) Text("ELIMINAR DE LA APP", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp,
                modifier = Modifier.clickable { sure = true }.padding(vertical = 4.dp))
        }
    }
    if (sure && onDelete != null) AlertDialog(
        onDismissRequest = { sure = false },
        title = { Text(if (name.isNotBlank()) "¿Eliminar «$name»?" else "¿Eliminar esta ficha?", fontFamily = Display) },
        text = { Text("Se quita de tu colección con sus notas y apuntes, también en tus otros dispositivos y en la app donde lo tengas (Orion, Lyra o Sirius). Justo después puedes deshacerlo.") },
        confirmButton = { TextButton({ sure = false; onDelete() }) { Text("Eliminar", color = ColGeneral, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ sure = false }) { Text("Cancelar") } },
        containerColor = Paper, shape = shp(4.dp)
    )
}

/** Los datos de la ficha con puntos guía. */
@Composable
fun GameFacts(g: Game, kind: Kind) {
    var any = false
    if (g.creator.isNotBlank()) { MagFact(kind.creatorWord, g.creator); any = true }
    if (g.platform.isNotBlank()) { MagFact(kind.platformWord, g.platform); any = true }
    if (kind.isBook && g.pages > 0) { MagFact("Páginas", "${g.pages}"); any = true }
    if (g.start > 0L) { MagFact("Empezado", Formato.fechaTablaDia(g.start)); any = true }
    if (g.end > 0L) { MagFact("Terminado", Formato.fechaTablaDia(g.end)); any = true }
    // Lo que tardaste en leerlo (el tiempo que cuenta el lector de Atrio)
    if (kind.isBook) {
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val min = remember(g.id) { readMinutes(ctx, g.id) }
        if (min > 0) { MagFact("Lo leíste en", readTime(min)); any = true }
    }
    if (!any) Text("Sin datos.", color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp)
}
