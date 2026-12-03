package com.gonzalo.cian

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.pulsable
import kotlin.math.roundToInt

/**
 * Motor visual y piezas editoriales de Altair — calco exacto de la Dirección C de La Familia (`marfil/Revista.kt`
 * y `marfil/Tema.kt`), con la paleta propia de Altair: **Eucalipto** (#EDF2EE · #16231D · #2D7A62; de noche #111B16 · #E4EFE9 · #58B598).
 */

val PASPARTU_CREMA = Color(0xFFF4EBD6)
val PASPARTU_OSCURO = Color(0xFF141210)

data class TonosAltair(
    val papel: Color,
    val crudo: Color,
    val arena: Color,
    val linea: Color,
    val tinta: Color,
    val apagado: Color,
    val acento: Color,
    val acentoBrillante: Color,
    val sobreAcento: Color,
    val cabeceraFondo: Color,
    val cabeceraTinta: Color,
    val oscuro: Boolean,
)

data class PaletaAltair(
    val id: String,
    val nombre: String,
    val descripcion: String,
    val dia: TonosAltair,
    val noche: TonosAltair,
)

val PALETAS_ALTAIR = listOf(
    PaletaAltair(
        id = "eucalipto",
        nombre = "Eucalipto",
        descripcion = "Papel menta suave, tinta pino y verde eucalipto",
        dia = TonosAltair(
            papel = Color(0xFFEDF2EE), crudo = Color(0xFFF6FAF7), arena = Color(0xFFE0EAE3),
            linea = Color(0xFFD0DDD4), tinta = Color(0xFF16231D), apagado = Color(0xFF5D7066),
            acento = Color(0xFF2D7A62), acentoBrillante = Color(0xFF58B598), sobreAcento = Color(0xFFF6FAF7),
            cabeceraFondo = Color(0xFF16231D), cabeceraTinta = Color(0xFFEDF2EE), oscuro = false,
        ),
        noche = TonosAltair(
            papel = Color(0xFF111B16), crudo = Color(0xFF182620), arena = Color(0xFF20322A),
            linea = Color(0xFF293D34), tinta = Color(0xFFE4EFE9), apagado = Color(0xFF8CA398),
            acento = Color(0xFF58B598), acentoBrillante = Color(0xFF72CCA9), sobreAcento = Color(0xFF111B16),
            cabeceraFondo = Color(0xFF0A110E), cabeceraTinta = Color(0xFFE4EFE9), oscuro = true,
        ),
    ),
    PaletaAltair(
        id = "familia",
        nombre = "Familia",
        descripcion = "El papel #F8F0D4 de toda la suite con acento eucalipto",
        dia = TonosAltair(
            papel = Color(0xFFF8F0D4), crudo = Color(0xFFFBF6E5), arena = Color(0xFFECE2C2),
            linea = Color(0xFFD4C8A3), tinta = Color(0xFF000000), apagado = Color(0xFF57544A),
            acento = Color(0xFF2D7A62), acentoBrillante = Color(0xFF58B598), sobreAcento = Color(0xFFF8F0D4),
            cabeceraFondo = Color(0xFF000000), cabeceraTinta = Color(0xFFF8F0D4), oscuro = false,
        ),
        noche = TonosAltair(
            papel = Color(0xFF000000), crudo = Color(0xFF0F0E0D), arena = Color(0xFF1A1916),
            linea = Color(0xFF2E2C26), tinta = Color(0xFFF8F0D4), apagado = Color(0xFFA19C8A),
            acento = Color(0xFF58B598), acentoBrillante = Color(0xFF72CCA9), sobreAcento = Color(0xFF000000),
            cabeceraFondo = Color(0xFF000000), cabeceraTinta = Color(0xFFF8F0D4), oscuro = true,
        ),
    ),
    PaletaAltair(
        id = "revista",
        nombre = "Revista",
        descripcion = "Papel impreso y tinta con rojo editorial (Polaris)",
        dia = TonosAltair(
            papel = Color(0xFFF3EEE4), crudo = Color(0xFFFAF6EE), arena = Color(0xFFE9E2D5),
            linea = Color(0xFFD9D0C1), tinta = Color(0xFF15120F), apagado = Color(0xFF7C746A),
            acento = Color(0xFFC8372D), acentoBrillante = Color(0xFFE0533F), sobreAcento = Color(0xFFFAF6EE),
            cabeceraFondo = Color(0xFF15120F), cabeceraTinta = Color(0xFFF3EEE4), oscuro = false,
        ),
        noche = TonosAltair(
            papel = Color(0xFF141210), crudo = Color(0xFF1C1916), arena = Color(0xFF221E1A),
            linea = Color(0xFF2E2924), tinta = Color(0xFFF1EBE0), apagado = Color(0xFF9C9387),
            acento = Color(0xFFE0533F), acentoBrillante = Color(0xFFF07361), sobreAcento = Color(0xFF141210),
            cabeceraFondo = Color(0xFF0E0C0A), cabeceraTinta = Color(0xFFF1EBE0), oscuro = true,
        ),
    ),
    PaletaAltair(
        id = "terracota",
        nombre = "Terracota",
        descripcion = "Papel lino cálido, tinta cacao y arcilla mediterránea",
        dia = TonosAltair(
            papel = Color(0xFFF5EDE3), crudo = Color(0xFFFBF7F2), arena = Color(0xFFEAE0D3),
            linea = Color(0xFFDED3C5), tinta = Color(0xFF221915), apagado = Color(0xFF7A6B62),
            acento = Color(0xFFC45335), acentoBrillante = Color(0xFFE37354), sobreAcento = Color(0xFFFBF7F2),
            cabeceraFondo = Color(0xFF221915), cabeceraTinta = Color(0xFFF5EDE3), oscuro = false,
        ),
        noche = TonosAltair(
            papel = Color(0xFF1A1412), crudo = Color(0xFF241C19), arena = Color(0xFF2E2420),
            linea = Color(0xFF362B27), tinta = Color(0xFFF0E6DA), apagado = Color(0xFFA3948A),
            acento = Color(0xFFE37354), acentoBrillante = Color(0xFFF08A6E), sobreAcento = Color(0xFF1A1412),
            cabeceraFondo = Color(0xFF120E0C), cabeceraTinta = Color(0xFFF0E6DA), oscuro = true,
        ),
    ),
    PaletaAltair(
        id = "ciruela",
        nombre = "Ciruela",
        descripcion = "Papel cálido, berenjena oscura y malva editorial",
        dia = TonosAltair(
            papel = Color(0xFFF4EEF2), crudo = Color(0xFFFAF6F8), arena = Color(0xFFE8DFE5),
            linea = Color(0xFFDDD1D9), tinta = Color(0xFF211620), apagado = Color(0xFF736170),
            acento = Color(0xFF803D6B), acentoBrillante = Color(0xFFC276A9), sobreAcento = Color(0xFFFAF6F8),
            cabeceraFondo = Color(0xFF211620), cabeceraTinta = Color(0xFFF4EEF2), oscuro = false,
        ),
        noche = TonosAltair(
            papel = Color(0xFF191119), crudo = Color(0xFF231823), arena = Color(0xFF2C1F2C),
            linea = Color(0xFF362736), tinta = Color(0xFFEFE6EC), apagado = Color(0xFFA3909F),
            acento = Color(0xFFC276A9), acentoBrillante = Color(0xFFD690BF), sobreAcento = Color(0xFF191119),
            cabeceraFondo = Color(0xFF110B11), cabeceraTinta = Color(0xFFEFE6EC), oscuro = true,
        ),
    ),
    PaletaAltair(
        id = "oled",
        nombre = "OLED",
        descripcion = "Blanco puro de día y negro absoluto de noche",
        dia = TonosAltair(
            papel = Color(0xFFFFFFFF), crudo = Color(0xFFF6F6F6), arena = Color(0xFFEFEFEF),
            linea = Color(0xFFDADADA), tinta = Color(0xFF0A0A0A), apagado = Color(0xFF666666),
            acento = Color(0xFF2D7A62), acentoBrillante = Color(0xFF58B598), sobreAcento = Color(0xFFFFFFFF),
            cabeceraFondo = Color(0xFF0A0A0A), cabeceraTinta = Color(0xFFFFFFFF), oscuro = false,
        ),
        noche = TonosAltair(
            papel = Color(0xFF000000), crudo = Color(0xFF0E0E10), arena = Color(0xFF161618),
            linea = Color(0xFF262629), tinta = Color(0xFFF2F2F2), apagado = Color(0xFF999999),
            acento = Color(0xFF58B598), acentoBrillante = Color(0xFF72CCA9), sobreAcento = Color(0xFF000000),
            cabeceraFondo = Color(0xFF000000), cabeceraTinta = Color(0xFFF2F2F2), oscuro = true,
        ),
    ),
)

object TemaEstado {
    var paletaId by mutableStateOf("eucalipto")
    var modoOscuro by mutableStateOf("sistema") // sistema | dia | noche

    fun cargar(ctx: Context) {
        val p = ctx.getSharedPreferences("altair_tema", Context.MODE_PRIVATE)
        val saved = p.getString("paleta", "eucalipto").orEmpty()
        paletaId = if (PALETAS_ALTAIR.any { it.id == saved }) saved else "eucalipto"
        modoOscuro = p.getString("modo", "sistema").orEmpty().ifBlank { "sistema" }
    }

    fun guardar(ctx: Context, paleta: String = paletaId, modo: String = modoOscuro) {
        paletaId = paleta
        modoOscuro = modo
        ctx.getSharedPreferences("altair_tema", Context.MODE_PRIVATE).edit()
            .putString("paleta", paleta)
            .putString("modo", modo)
            .apply()
    }
}

val LocalTonos = compositionLocalOf { PALETAS_ALTAIR.first().dia }

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val Grotesca: FontFamily by lazy {
    FontFamily(
        Font(R.font.bricolage, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.opticalSizing(48.sp))),
        Font(R.font.bricolage, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800), FontVariation.opticalSizing(48.sp))),
        Font(R.font.bricolage, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900), FontVariation.opticalSizing(48.sp))),
    )
}

val Cuerpo: FontFamily by lazy {
    FontFamily(
        Font(R.font.body_regular, FontWeight.Normal),
        Font(R.font.body_medium, FontWeight.Medium),
        Font(R.font.body_semibold, FontWeight.SemiBold),
        Font(R.font.body_bold, FontWeight.Bold),
        Font(R.font.body_italic, FontWeight.Normal, FontStyle.Italic),
    )
}

val EditorialSerif: FontFamily by lazy {
    FontFamily(
        Font(R.font.display_regular, FontWeight.Normal),
        Font(R.font.display_medium, FontWeight.Medium),
        Font(R.font.display_semibold, FontWeight.SemiBold),
        Font(R.font.display_italic, FontWeight.Normal, FontStyle.Italic),
    )
}

@Composable
fun AltairTheme(content: @Composable () -> Unit) {
    val sistemaOscuro = isSystemInDarkTheme()
    val oscuro = when (TemaEstado.modoOscuro) {
        "noche" -> true
        "dia" -> false
        else -> sistemaOscuro
    }
    val pal = PALETAS_ALTAIR.firstOrNull { it.id == TemaEstado.paletaId } ?: PALETAS_ALTAIR.first()
    val tonos = if (oscuro) pal.noche else pal.dia
    val scheme = if (oscuro) {
        darkColorScheme(
            primary = tonos.acento, onPrimary = tonos.sobreAcento,
            background = tonos.papel, onBackground = tonos.tinta,
            surface = tonos.crudo, onSurface = tonos.tinta,
            surfaceVariant = tonos.arena, onSurfaceVariant = tonos.apagado,
            outline = tonos.linea,
        )
    } else {
        lightColorScheme(
            primary = tonos.acento, onPrimary = tonos.sobreAcento,
            background = tonos.papel, onBackground = tonos.tinta,
            surface = tonos.crudo, onSurface = tonos.tinta,
            surfaceVariant = tonos.arena, onSurfaceVariant = tonos.apagado,
            outline = tonos.linea,
        )
    }

    CompositionLocalProvider(LocalTonos provides tonos) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/* ---------- PIEZAS EXACTAS DE LA REVISTA DE LA FAMILIA (calco de marfil/Revista.kt) ---------- */

@Composable
fun Filete(alto: Dp = 2.dp, color: Color? = null, modifier: Modifier = Modifier) {
    val t = LocalTonos.current
    Box(modifier.fillMaxWidth().height(alto).background(color ?: t.tinta))
}

@Composable
fun EnlaceRevista(texto: String, modifier: Modifier = Modifier, acento: Boolean = false, color: Color? = null, onClick: () -> Unit) {
    val t = LocalTonos.current
    Text(
        texto.uppercase(),
        color = color ?: if (acento) t.acento else t.tinta,
        fontFamily = Cuerpo, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp, maxLines = 1,
        modifier = modifier.semantics { role = Role.Button }.clickable(onClick = onClick).padding(vertical = 10.dp),
    )
}

/** «ALTAIR.»: el nombre en grotesca con el punto del acento (idéntico a `marfil/Revista.kt`). */
@Composable
fun NombreConPunto(nombre: String, tam: TextUnit, color: Color, modifier: Modifier = Modifier) {
    val t = LocalTonos.current
    Text(
        buildAnnotatedString {
            append(nombre.uppercase())
            withStyle(SpanStyle(color = t.acentoBrillante)) { append(".") }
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

/** Pestañas de páginas con scroll automático, degradado en bordes e igual altura (idéntico a `marfil/Revista.kt`). */
@Composable
fun PestanasPaginas(
    nombres: List<String>,
    contadores: List<Int?>,
    seleccionada: Int,
    onElegir: (Int) -> Unit,
) {
    val t = LocalTonos.current
    val desplazamiento = rememberScrollState()
    val sitios = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }
    var anchoFila by remember { mutableIntStateOf(0) }
    LaunchedEffect(seleccionada, sitios[seleccionada] != null, anchoFila) {
        val (x, w) = sitios[seleccionada] ?: return@LaunchedEffect
        if (anchoFila <= 0) return@LaunchedEffect
        if (x < desplazamiento.value || x + w > desplazamiento.value + anchoFila) {
            desplazamiento.animateScrollTo((x + w / 2 - anchoFila / 2).coerceIn(0, desplazamiento.maxValue))
        }
    }
    Column(Modifier.fillMaxWidth().background(t.papel)) {
        Row(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { anchoFila = it.size.width }
                .drawWithContent {
                    drawContent()
                    val f = 28.dp.toPx()
                    if (desplazamiento.value > 0) drawRect(Brush.horizontalGradient(listOf(t.papel, Color.Transparent), 0f, f), Offset.Zero, Size(f, size.height))
                    if (desplazamiento.value < desplazamiento.maxValue) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, t.papel), size.width - f, size.width), Offset(size.width - f, 0f), Size(f, size.height))
                }
                .horizontalScroll(desplazamiento)
                .height(IntrinsicSize.Max),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            nombres.forEachIndexed { idx, nombre ->
                val activa = idx == seleccionada
                Row(
                    Modifier
                        .fillMaxHeight()
                        .onGloballyPositioned { c -> sitios[idx] = c.positionInParent().x.roundToInt() to c.size.width }
                        .semantics { selected = activa; role = Role.Tab }
                        .background(if (activa) t.acento else Color.Transparent)
                        .clickable { onElegir(idx) }
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        nombre.uppercase(),
                        color = if (activa) t.sobreAcento else t.tinta,
                        fontFamily = Cuerpo, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp, maxLines = 1,
                    )
                    val c = contadores.getOrNull(idx)
                    if (c != null && c > 0) {
                        Text(
                            " $c",
                            color = if (activa) t.sobreAcento else t.apagado,
                            fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1,
                        )
                    }
                }
            }
        }
        Filete(2.dp)
    }
}

/** Botón recto de ancho completo Dirección C (`marfil/Revista.kt` `BotonC`). */
@Composable
fun BotonEditorial(
    texto: String,
    modifier: Modifier = Modifier,
    flecha: String = "→",
    primario: Boolean = true,
    habilitado: Boolean = true,
    onClick: () -> Unit,
) {
    val t = LocalTonos.current
    val fondo = when {
        !habilitado -> t.arena
        primario -> t.acento
        else -> t.tinta
    }
    val ink = when {
        !habilitado -> t.apagado
        primario -> t.sobreAcento
        else -> t.papel
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .pulsable(enabled = habilitado, hundido = 0.975f, onClick = onClick)
            .background(if (habilitado) fondo else fondo.copy(alpha = 0.45f))
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            texto.uppercase(),
            fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, lineHeight = 18.sp, letterSpacing = 1.sp,
            color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        if (flecha.isNotEmpty()) {
            Text(flecha, fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 18.sp, color = ink)
        }
    }
}

@Composable
fun AntetituloEditorial(numero: String, titulo: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    val t = LocalTonos.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                if (numero.isNotBlank()) "$numero · ${titulo.uppercase()}" else titulo.uppercase(),
                fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento, letterSpacing = 1.4.sp,
            )
            if (accion != null && onAccion != null) {
                Text(
                    accion.uppercase(),
                    fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento, letterSpacing = 1.sp,
                    modifier = Modifier.clickable(onClick = onAccion),
                )
            }
        }
        Filete(2.dp)
    }
}

/** Marco paspartú crema fijo (#F4EBD6) de La Familia con sombra exterior. */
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
    val t = LocalTonos.current
    Column(
        modifier
            .background(if (destacado) t.acento else t.crudo)
            .border(1.5.dp, t.tinta)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Text(
            cifra,
            fontFamily = Grotesca, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, lineHeight = 34.sp,
            color = if (destacado) t.sobreAcento else t.tinta,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            etiqueta.uppercase(),
            fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp,
            color = if (destacado) t.sobreAcento.copy(alpha = 0.85f) else t.apagado,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
