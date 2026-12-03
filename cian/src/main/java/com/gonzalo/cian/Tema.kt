package com.gonzalo.cian

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.pulsable
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Piezas editoriales de Altair — calco exacto de `marfil/Revista.kt` y `marfil/UiBase.kt`:
 * `Filete`, `Antetitulo`, `EnlaceRevista`, `VolverRevista`, `PestanasRevista`, `PestanasPaginas`,
 * `NombreConPunto`, `FitTitle`, `MagLink`, `MagChoice`, `MagFact`, `MagFooter`, `BotonC`,
 * `BotonSuave`, `Fila`, `Interruptor`, `Etiqueta`, `CampoRevista`, `SeccionNumerada`, `DosCasillas`,
 * `MarcoPaspartu` y `BloqueCifra`.
 */

val PASPARTU_CREMA = Color(0xFFF4EBD6)
val PASPARTU_OSCURO = Color(0xFF141210)

fun esquina(r: Dp): Shape = RectangleShape

@Composable
fun Filete(alto: Dp = 2.dp, color: Color = Charcoal, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(alto).background(color))
}

@Composable
fun Antetitulo(texto: String, modifier: Modifier = Modifier, tam: TextUnit = 13.sp, color: Color = Charcoal, conCuadro: Boolean = true) {
    if (conCuadro) {
        Text(
            texto.uppercase(), modifier, color = color, fontFamily = Grotesca,
            fontSize = (tam.value * 1.35f).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.2.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    } else {
        Text(
            texto.uppercase(), modifier, color = color, fontFamily = Body,
            fontSize = (tam.value * 0.9f).sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun EnlaceRevista(texto: String, modifier: Modifier = Modifier, acento: Boolean = false, color: Color? = null, onClick: () -> Unit) {
    Text(
        texto.uppercase(),
        color = color ?: if (acento) Acento else Charcoal,
        fontFamily = Body, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp, maxLines = 1,
        modifier = modifier.semantics { role = Role.Button }.clickable(onClick = onClick).padding(vertical = 10.dp),
    )
}

@Composable
fun VolverRevista(onClick: () -> Unit, texto: String = "Volver") = EnlaceRevista("← $texto", onClick = onClick)

@Composable
fun PestanasRevista(nombres: List<String>, sel: Int, modifier: Modifier = Modifier, cuentas: List<Int?>? = null, onSel: (Int) -> Unit) {
    val desplazamiento = rememberScrollState()
    val sitios = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }
    var anchoFila by remember { mutableIntStateOf(0) }
    LaunchedEffect(sel, sitios[sel] != null, anchoFila) {
        val (x, w) = sitios[sel] ?: return@LaunchedEffect
        if (anchoFila <= 0) return@LaunchedEffect
        if (x < desplazamiento.value || x + w > desplazamiento.value + anchoFila) {
            desplazamiento.animateScrollTo((x + w / 2 - anchoFila / 2).coerceIn(0, desplazamiento.maxValue))
        }
    }
    Column(modifier.fillMaxWidth().background(Paper)) {
        Row(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { anchoFila = it.size.width }
                .drawWithContent {
                    drawContent()
                    val f = 28.dp.toPx()
                    if (desplazamiento.value > 0) drawRect(Brush.horizontalGradient(listOf(Paper, Color.Transparent), 0f, f), Offset.Zero, Size(f, size.height))
                    if (desplazamiento.value < desplazamiento.maxValue) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Paper), size.width - f, size.width), Offset(size.width - f, 0f), Size(f, size.height))
                }
                .horizontalScroll(desplazamiento)
                .height(IntrinsicSize.Max),
            verticalAlignment = Alignment.Bottom,
        ) {
            nombres.forEachIndexed { i, n ->
                val on = i == sel
                Row(
                    Modifier
                        .fillMaxHeight()
                        .onGloballyPositioned { c -> sitios[i] = c.positionInParent().x.roundToInt() to c.size.width }
                        .semantics { selected = on; role = Role.Tab }
                        .clickable { onSel(i) }
                        .background(if (on) Acento else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(n.uppercase(), color = if (on) SobreAcento else Charcoal, fontFamily = Body, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, maxLines = 1)
                    cuentas?.getOrNull(i)?.let { c ->
                        if (c > 0) Text(" $c", color = if (on) SobreAcento else Muted, fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
        Filete(2.dp)
    }
}

@Composable
fun PestanasPaginas(nombres: List<String>, contadores: List<Int?>, seleccionada: Int, onElegir: (Int) -> Unit) {
    PestanasRevista(nombres = nombres, sel = seleccionada, cuentas = contadores, onSel = onElegir)
}

@Composable
fun NombreConPunto(nombre: String, tam: TextUnit, color: Color = Charcoal, modifier: Modifier = Modifier) {
    val puntoColor = if (color == Paper) AcentoCabecera else Acento
    Text(
        buildAnnotatedString {
            append(nombre.uppercase())
            withStyle(SpanStyle(color = puntoColor)) { append(".") }
        },
        modifier = modifier,
        color = color,
        fontFamily = Grotesca,
        fontWeight = FontWeight.ExtraBold,
        fontSize = tam,
        lineHeight = tam * 1.0f,
        letterSpacing = (-0.015f * tam.value).sp,
        maxLines = 1,
        softWrap = false,
        style = TextStyle(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)),
    )
}

@Composable
fun FitTitle(
    text: String, fontSize: TextUnit, lineHeight: TextUnit,
    modifier: Modifier = Modifier, color: Color = Charcoal,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight = FontWeight.Bold, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
    fontStyle: FontStyle? = null, minSize: Float = 14f,
    family: FontFamily = Display, align: TextAlign? = null,
    unaLinea: Boolean = false,
) {
    val claveAncho = "$text|${fontSize.value}|$unaLinea"
    var maxPx by remember { mutableIntStateOf(anchosFit[claveAncho] ?: 0) }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val resolutor = androidx.compose.ui.platform.LocalFontFamilyResolver.current
    val letra = remember(resolutor, family, fontWeight, fontStyle) { resolutor.resolve(family, fontWeight, fontStyle ?: FontStyle.Normal) }
    fun estilo(s: Float) = TextStyle(fontFamily = family, fontWeight = fontWeight, fontSize = s.sp, letterSpacing = letterSpacing, fontStyle = fontStyle)
    fun ajusta(ancho: Int): Float {
        if (ancho <= 0 || ancho == Constraints.Infinity) return fontSize.value
        val words = if (unaLinea) listOf(text) else text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return fontSize.value
        var s = fontSize.value
        while (s > minSize) {
            val widest = words.maxOf { measurer.measure(it, estilo(s), softWrap = false, maxLines = 1).size.width }
            if (widest <= ancho * 0.97f) break
            s -= 1f
        }
        return s
    }
    val size = remember(text, fontSize, maxPx, family, fontWeight, letterSpacing, unaLinea, letra.value) { ajusta(maxPx) }
    fun alto(s: Float) = if (lineHeight.isSp) (lineHeight.value * s / fontSize.value).sp else lineHeight
    Text(
        text, color = color, fontFamily = family, fontWeight = fontWeight, fontStyle = fontStyle, fontSize = size.sp,
        lineHeight = alto(size), letterSpacing = letterSpacing, maxLines = maxLines, overflow = overflow, textAlign = align,
        modifier = modifier.then(AnchoDelTitulo { w ->
            if (w != maxPx) { maxPx = w; if (w > 0 && w != Constraints.Infinity) anchosFit[claveAncho] = w }
        }),
    )
}
private val anchosFit = ConcurrentHashMap<String, Int>()

private class AnchoDelTitulo(private val alMedir: (Int) -> Unit) : LayoutModifier {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        alMedir(constraints.maxWidth)
        val pl = measurable.measure(constraints)
        return layout(pl.width, pl.height) { pl.place(0, 0) }
    }
    override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicHeight(measurable: androidx.compose.ui.layout.IntrinsicMeasurable, width: Int) = measurable.minIntrinsicHeight(width)
    override fun androidx.compose.ui.layout.IntrinsicMeasureScope.maxIntrinsicHeight(measurable: androidx.compose.ui.layout.IntrinsicMeasurable, width: Int) = measurable.maxIntrinsicHeight(width)
    override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicWidth(measurable: androidx.compose.ui.layout.IntrinsicMeasurable, height: Int) = measurable.minIntrinsicWidth(height)
    override fun androidx.compose.ui.layout.IntrinsicMeasureScope.maxIntrinsicWidth(measurable: androidx.compose.ui.layout.IntrinsicMeasurable, height: Int) = measurable.maxIntrinsicWidth(height)
}

@Composable
fun MagLink(text: String, sub: String? = null, accent: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Text("$text\u00A0→", fontFamily = Grotesca, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 21.sp, color = if (accent) Acento else Charcoal)
        if (!sub.isNullOrBlank()) Text(sub.uppercase(), color = Muted, fontFamily = Body, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MagChoice(options: List<String>, selected: Int, label: String? = null, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        if (label != null) Text(label.uppercase(), color = Muted, fontFamily = Body, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            options.forEachIndexed { i, o ->
                val on = i == selected
                Text(
                    o.uppercase(), color = if (on) Acento else Charcoal, fontFamily = Body, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp,
                    modifier = Modifier.clickable(enabled = !on) { onPick(i) }.padding(vertical = 8.dp)
                        .drawBehind { if (on) drawRect(Acento, topLeft = Offset(0f, size.height - 6.dp.toPx()), size = Size(size.width, 1.5.dp.toPx())) },
                )
            }
        }
    }
}

@Composable
fun MagFact(label: String, value: String) {
    Layout(
        content = {
            Text(label, fontFamily = Body, fontSize = 14.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.drawBehind {
                drawLine(Muted.copy(alpha = 0.6f), Offset(0f, size.height - 2), Offset(size.width, size.height - 2), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 6f)))
            })
            Text(value, fontFamily = Body, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Charcoal, maxLines = 1, softWrap = false)
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    ) { ms, c ->
        val v = ms[2].measure(Constraints())
        val hueco = 6.dp.roundToPx()
        val ancho = if (c.hasBoundedWidth) c.maxWidth else null
        val anchoEtiqueta = ms[0].maxIntrinsicWidth(Constraints.Infinity)
        if (ancho == null || anchoEtiqueta + v.width + hueco * 2 <= ancho) {
            val l = ms[0].measure(Constraints(maxWidth = ancho?.let { (it - v.width - hueco * 2).coerceAtLeast(0) } ?: Constraints.Infinity))
            val w = ancho ?: (l.width + v.width + hueco * 6)
            val puntos = (w - l.width - v.width - hueco * 2).coerceAtLeast(0)
            val h = maxOf(l.height, v.height)
            val d = ms[1].measure(Constraints.fixed(puntos, 12.dp.roundToPx().coerceAtMost(h)))
            layout(w, h) {
                l.place(0, h - l.height)
                d.place(l.width + hueco, h - d.height - 3.dp.roundToPx())
                v.place(w - v.width, h - v.height)
            }
        } else {
            val l = ms[0].measure(Constraints(maxWidth = ancho))
            val puntos = (ancho - v.width - hueco).coerceAtLeast(0)
            val d = ms[1].measure(Constraints.fixed(puntos, 12.dp.roundToPx().coerceAtMost(v.height)))
            val h = l.height + v.height
            layout(ancho, h) {
                l.place(0, 0)
                d.place(0, h - d.height - 3.dp.roundToPx())
                v.place(ancho - v.width, h - v.height)
            }
        }
    }
}

@Composable
fun BotonC(texto: String, modifier: Modifier = Modifier, fondo: Color = Charcoal, letra: Color = Paper, flecha: String = "→", enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 54.dp).pulsable(enabled = enabled, hundido = 0.975f, onClick = onClick)
            .background(if (enabled) fondo else fondo.copy(alpha = 0.35f)).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            texto.uppercase(), color = letra, fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp, lineHeight = 18.sp, letterSpacing = 1.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        if (flecha.isNotEmpty()) Text(flecha, color = letra, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 18.sp)
    }
}

@Composable
fun BotonEditorial(
    texto: String,
    modifier: Modifier = Modifier,
    flecha: String = "→",
    primario: Boolean = true,
    habilitado: Boolean = true,
    onClick: () -> Unit,
) {
    BotonC(
        texto = texto,
        modifier = modifier,
        fondo = if (primario) Acento else Charcoal,
        letra = if (primario) SobreAcento else Paper,
        flecha = flecha,
        enabled = habilitado,
        onClick = onClick,
    )
}

@Composable
fun BotonSuave(texto: String, modifier: Modifier = Modifier, peligro: Boolean = false, alHacer: () -> Unit) {
    val col = if (peligro) Acento else Charcoal
    Row(
        modifier.heightIn(min = 44.dp).border(2.dp, col).clickable(onClick = alHacer).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        Text(texto.uppercase(), color = col, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.sp, maxLines = 1)
    }
}

@Composable
fun Etiqueta(t: String, modifier: Modifier = Modifier, color: Color = Muted) =
    Text(t.uppercase(), modifier, color = color, fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.sp)

@Composable
fun Fila(titulo: String, descripcion: String? = null, modifier: Modifier = Modifier, alHacer: (() -> Unit)? = null, final: @Composable (() -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().let { if (alHacer != null) it.clickable(onClick = alHacer) else it }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titulo, color = Charcoal, fontFamily = Grotesca, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (descripcion != null) Text(descripcion, color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp)
        }
        if (final != null) { Spacer(Modifier.width(12.dp)); final() }
    }
}

@Composable
fun Interruptor(activo: Boolean, alCambiar: (Boolean) -> Unit) {
    val fondo by animateColorAsState(if (activo) Acento else Sand, label = "sw")
    val forma = RoundedCornerShape(3.dp)
    Box(
        Modifier.width(48.dp).height(28.dp).clip(forma).background(fondo).border(1.dp, if (activo) Acento else Line, forma)
            .clickable(role = Role.Switch) { alCambiar(!activo) }.padding(3.dp)
    ) {
        Box(Modifier.align(if (activo) Alignment.CenterEnd else Alignment.CenterStart).size(22.dp).clip(RoundedCornerShape(2.dp)).background(if (activo) SobreAcento else Muted))
    }
}

@Composable
fun CampoRevista(etiqueta: String, valor: String, pista: String, secreto: Boolean = false, alCambiar: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text(etiqueta.uppercase(), color = Muted, fontFamily = Body, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.width(96.dp).padding(bottom = 3.dp))
            Box(Modifier.weight(1f)) {
                if (valor.isEmpty()) Text(pista, color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 18.sp)
                BasicTextField(
                    valor, alCambiar, singleLine = true,
                    textStyle = TextStyle(color = Charcoal, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 18.sp),
                    cursorBrush = SolidColor(Acento),
                    visualTransformation = if (secreto) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (secreto) KeyboardType.Password else KeyboardType.Text, autoCorrect = false),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Filete(2.dp)
    }
}

@Composable
fun SeccionNumerada(n: Int, texto: String, accion: Pair<String, () -> Unit>? = null, arriba: Dp = 26.dp) {
    Row(Modifier.fillMaxWidth().padding(top = arriba, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
        Text("%02d".format(n), color = Acento, fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, maxLines = 1)
        Text(texto, color = Charcoal, fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 10.dp, bottom = 1.dp))
        accion?.let { (t, f) ->
            Text(
                t.uppercase(), color = Acento, fontFamily = Body, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, maxLines = 1,
                modifier = Modifier.clickable(onClick = f).padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
fun DosCasillas(izq: @Composable ColumnScope.() -> Unit, der: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(Modifier.weight(1f).padding(top = 16.dp, bottom = 18.dp, end = 14.dp), content = izq)
        Box(Modifier.fillMaxHeight().width(2.dp).background(Charcoal))
        Column(Modifier.weight(1f).padding(top = 16.dp, bottom = 18.dp, start = 16.dp), content = der)
    }
}

@Composable
fun AntetituloEditorial(numero: String, titulo: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                if (numero.isNotBlank()) "$numero · ${titulo.uppercase()}" else titulo.uppercase(),
                fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 11.sp, color = Acento, letterSpacing = 1.4.sp,
            )
            if (accion != null && onAccion != null) {
                Text(
                    accion.uppercase(),
                    fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = Acento, letterSpacing = 1.sp,
                    modifier = Modifier.clickable(onClick = onAccion),
                )
            }
        }
        Filete(2.dp)
    }
}

@Composable
fun MarcoPaspartu(
    modifier: Modifier = Modifier,
    grosor: Dp = 6.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .shadow(8.dp)
            .background(PASPARTU_CREMA)
            .padding(grosor),
        content = content,
    )
}

@Composable
fun BloqueCifra(
    cifra: String,
    etiqueta: String,
    modifier: Modifier = Modifier,
    destacado: Boolean = false,
) {
    Column(
        modifier
            .background(if (destacado) Acento else Crudo)
            .border(1.5.dp, Charcoal)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Text(
            cifra,
            fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 34.sp,
            color = if (destacado) SobreAcento else Charcoal,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            etiqueta.uppercase(),
            fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp,
            color = if (destacado) SobreAcento.copy(alpha = 0.85f) else Muted,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
