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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Estética editorial de La Familia (Dirección C) con la paleta propia de Altair: **Cianotipia**.
 * Papel claro (#F3F5F2), tinta pizarra (#152024) y azul petróleo fotográfico (#1E6B75);
 * de noche, petróleo profundo (#111C20) con acento cian luminoso (#4FA8B5).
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
        id = "cianotipia",
        nombre = "Cianotipia",
        descripcion = "Papel claro, pizarra y azul petróleo fotográfico",
        dia = TonosAltair(
            papel = Color(0xFFF3F5F2), crudo = Color(0xFFFAFBF9), arena = Color(0xFFE4ECE9),
            linea = Color(0xFFCDD9D5), tinta = Color(0xFF152024), apagado = Color(0xFF586A70),
            acento = Color(0xFF1E6B75), acentoBrillante = Color(0xFF4FA8B5), sobreAcento = Color(0xFFF3F5F2),
            cabeceraFondo = Color(0xFF152024), cabeceraTinta = Color(0xFFF3F5F2), oscuro = false,
        ),
        noche = TonosAltair(
            papel = Color(0xFF111C20), crudo = Color(0xFF18272C), arena = Color(0xFF1F3137),
            linea = Color(0xFF2C434A), tinta = Color(0xFFE8F0EE), apagado = Color(0xFF8BA4AB),
            acento = Color(0xFF4FA8B5), acentoBrillante = Color(0xFF6AC2CE), sobreAcento = Color(0xFF111C20),
            cabeceraFondo = Color(0xFF0B1215), cabeceraTinta = Color(0xFFE8F0EE), oscuro = true,
        ),
    ),
    PaletaAltair(
        id = "familia",
        nombre = "Familia",
        descripcion = "El papel #F8F0D4 de toda la suite con acento petróleo",
        dia = TonosAltair(
            papel = Color(0xFFF8F0D4), crudo = Color(0xFFFBF6E5), arena = Color(0xFFECE2C2),
            linea = Color(0xFFD4C8A3), tinta = Color(0xFF000000), apagado = Color(0xFF57544A),
            acento = Color(0xFF1E6B75), acentoBrillante = Color(0xFF4FA8B5), sobreAcento = Color(0xFFF8F0D4),
            cabeceraFondo = Color(0xFF000000), cabeceraTinta = Color(0xFFF8F0D4), oscuro = false,
        ),
        noche = TonosAltair(
            papel = Color(0xFF000000), crudo = Color(0xFF0F0E0D), arena = Color(0xFF1A1916),
            linea = Color(0xFF2E2C26), tinta = Color(0xFFF8F0D4), apagado = Color(0xFFA19C8A),
            acento = Color(0xFF4FA8B5), acentoBrillante = Color(0xFF6AC2CE), sobreAcento = Color(0xFF000000),
            cabeceraFondo = Color(0xFF000000), cabeceraTinta = Color(0xFFF8F0D4), oscuro = true,
        ),
    ),
    PaletaAltair(
        id = "revista",
        nombre = "Revista",
        descripcion = "Papel impreso con rojo editorial",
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
)

object TemaEstado {
    var paletaId by mutableStateOf("cianotipia")
    var modoOscuro by mutableStateOf("sistema") // sistema | dia | noche

    fun cargar(ctx: Context) {
        val p = ctx.getSharedPreferences("altair_tema", Context.MODE_PRIVATE)
        paletaId = p.getString("paleta", "cianotipia").orEmpty().ifBlank { "cianotipia" }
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

/** Cabecera fija Dirección C: fila superior con acciones y «ALTAIR.» en grotesca gigante. */
@Composable
fun CabeceraAltair(
    onBuscar: () -> Unit,
    onNuevo: () -> Unit,
    onAjustes: () -> Unit,
    compacta: Boolean = false,
) {
    val t = LocalTonos.current
    val fecha = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM.yy")) }
    Column(
        Modifier
            .fillMaxWidth()
            .background(t.cabeceraFondo)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = if (compacta) 8.dp else 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (compacta) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("ALTAIR", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 20.sp, color = t.cabeceraTinta, letterSpacing = (-0.3).sp)
                        Text(".", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 20.sp, color = t.acentoBrillante)
                    }
                }
                Text(
                    "BUSCAR",
                    fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.sp,
                    color = t.cabeceraTinta.copy(alpha = 0.85f),
                    modifier = Modifier.clickable(onClick = onBuscar).padding(vertical = 4.dp),
                )
                Text(
                    "+ NUEVO",
                    fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 1.sp,
                    color = t.acentoBrillante,
                    modifier = Modifier.clickable(onClick = onNuevo).padding(vertical = 4.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!compacta) {
                    Text(fecha, fontFamily = Cuerpo, fontWeight = FontWeight.Medium, fontSize = 11.sp, color = t.cabeceraTinta.copy(alpha = 0.72f))
                }
                Text(
                    "⚙",
                    fontSize = 16.sp, color = t.cabeceraTinta,
                    modifier = Modifier.clickable(onClick = onAjustes).padding(4.dp),
                )
            }
        }
        if (!compacta) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "ALTAIR",
                    fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 44.sp,
                    color = t.cabeceraTinta, letterSpacing = (-0.6).sp,
                )
                Text(
                    ".",
                    fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 44.sp,
                    color = t.acentoBrillante,
                )
            }
        }
    }
}

/** Fila de pestañas horizontales en bloque de acento, igual altura (Dirección C). */
@Composable
fun PestanasPaginas(
    nombres: List<String>,
    contadores: List<Int?>,
    seleccionada: Int,
    onElegir: (Int) -> Unit,
) {
    val t = LocalTonos.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(t.papel)
            .horizontalScroll(rememberScrollState())
            .height(IntrinsicSize.Max)
    ) {
        nombres.forEachIndexed { idx, nombre ->
            val activa = idx == seleccionada
            Row(
                Modifier
                    .fillMaxHeight()
                    .background(if (activa) t.acento else t.papel)
                    .clickable { onElegir(idx) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    nombre.uppercase(),
                    fontFamily = Cuerpo,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    color = if (activa) t.sobreAcento else t.tinta,
                    maxLines = 1,
                )
                val c = contadores.getOrNull(idx)
                if (c != null && c > 0) {
                    Text(
                        c.toString(),
                        fontFamily = Cuerpo,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (activa) t.sobreAcento.copy(alpha = 0.8f) else t.apagado,
                    )
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.5.dp).background(t.tinta))
}

/** Botón rectangular editorial (0dp radius) con texto a la izquierda y flecha a la derecha. */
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
            .background(fondo)
            .clickable(enabled = habilitado, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            texto.uppercase(),
            fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, letterSpacing = 1.sp,
            color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (flecha.isNotEmpty()) {
            Text(flecha, fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 14.sp, color = ink)
        }
    }
}

@Composable
fun AntetituloEditorial(numero: String, titulo: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    val t = LocalTonos.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(numero, fontFamily = Cuerpo, fontWeight = FontWeight.Black, fontSize = 11.sp, color = t.acento, letterSpacing = 0.8.sp)
                Text("·", color = t.apagado, fontSize = 11.sp)
                Text(titulo.uppercase(), fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = t.tinta, letterSpacing = 1.sp)
            }
            if (accion != null && onAccion != null) {
                Text(
                    accion,
                    fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = t.acento,
                    modifier = Modifier.clickable(onClick = onAccion),
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(t.tinta))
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
            .border(1.dp, t.tinta)
            .padding(12.dp)
    ) {
        Text(
            cifra,
            fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 28.sp, lineHeight = 30.sp,
            color = if (destacado) t.sobreAcento else t.tinta,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            etiqueta.uppercase(),
            fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.8.sp,
            color = if (destacado) t.sobreAcento.copy(alpha = 0.85f) else t.apagado,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
