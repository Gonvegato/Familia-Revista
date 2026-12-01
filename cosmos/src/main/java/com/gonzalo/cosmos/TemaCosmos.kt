package com.gonzalo.cosmos

import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/** Paleta Animal Crossing × Nintendo 3DS × Cocoon (Día Primavera / Noche Estrellada). */
data class PaletaCosmos(
    val oscura: Boolean,
    val cieloArriba: Color,
    val cieloMedio: Color,
    val cieloAbajo: Color,
    val colina1: Color,
    val colina2: Color,
    val fondoGrid: Color,
    val rayaGrid: Color,
    val casillaVacia: Color,
    val bordeCasilla: Color,
    val panel: Color,
    val panelSolido: Color,
    val tinta: Color,
    val suave: Color,
    val acento: Color,
    val acentoOscuro: Color,
    val cursor: Color,
    val barraArriba: Color,
    val barraAbajo: Color,
    val barraBorde: Color,
    val carcasaArriba: Color,
    val carcasaAbajo: Color,
    val carcasaBorde: Color,
    val botonArriba: Color,
    val botonAbajo: Color,
    val botonBorde: Color,
)

val PaletaDia = PaletaCosmos(
    oscura = false,
    cieloArriba = Color(0xFFA9E4F5),
    cieloMedio = Color(0xFFD9F5EC),
    cieloAbajo = Color(0xFFEEF8D6),
    colina1 = Color(0xFF8AD49E),
    colina2 = Color(0xFF6CC287),
    fondoGrid = Color(0xFFF5EFE0),
    rayaGrid = Color(0x229ABD8A),
    casillaVacia = Color(0x26A8987A),
    bordeCasilla = Color(0x4DA8987A),
    panel = Color(0xEBFFFDF6),
    panelSolido = Color(0xFFFFFDF6),
    tinta = Color(0xFF463A2E),
    suave = Color(0xFF847563),
    acento = Color(0xFF4BB57F),
    acentoOscuro = Color(0xFF2F875A),
    cursor = Color(0xFF3EC98A),
    barraArriba = Color(0xEBFFFFFF),
    barraAbajo = Color(0xF2F2EDDE),
    barraBorde = Color(0x38827258),
    carcasaArriba = Color(0xFFFAF6EB),
    carcasaAbajo = Color(0xFFE7DFC9),
    carcasaBorde = Color(0xFFCBBFA2),
    botonArriba = Color(0xFFFFFFFF),
    botonAbajo = Color(0xFFEFE8D6),
    botonBorde = Color(0xFFC9BFA5),
)

val PaletaNoche = PaletaCosmos(
    oscura = true,
    cieloArriba = Color(0xFF162238),
    cieloMedio = Color(0xFF223454),
    cieloAbajo = Color(0xFF2B425E),
    colina1 = Color(0xFF1E3A36),
    colina2 = Color(0xFF162C2A),
    fondoGrid = Color(0xFF192436),
    rayaGrid = Color(0x147CB2E0),
    casillaVacia = Color(0x1491B0D6),
    bordeCasilla = Color(0x2B91B0D6),
    panel = Color(0xE61F2C42),
    panelSolido = Color(0xFF202E45),
    tinta = Color(0xFFF7F1DF),
    suave = Color(0xFF9FB2CC),
    acento = Color(0xFF67D9A2),
    acentoOscuro = Color(0xFF3B9C6E),
    cursor = Color(0xFF6CE6AD),
    barraArriba = Color(0xF2263650),
    barraAbajo = Color(0xF5192436),
    barraBorde = Color(0x2EA0BEE6),
    carcasaArriba = Color(0xFF273347),
    carcasaAbajo = Color(0xFF172030),
    carcasaBorde = Color(0xFF3B4C69),
    botonArriba = Color(0xFF324461),
    botonAbajo = Color(0xFF233147),
    botonBorde = Color(0xFF465B7D),
)

val LocalPaleta = staticCompositionLocalOf { PaletaDia }

@Composable
fun TemaCosmos(oscura: Boolean, contenido: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPaleta provides if (oscura) PaletaNoche else PaletaDia) {
        contenido()
    }
}

/** Fondo de pantalla inferior con rayas diagonales retro-cozy estilo 3DS / Animal Crossing. */
@Composable
fun FondoRayas3DS(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPaleta.current
    Box(modifier.background(p.fondoGrid)) {
        Canvas(Modifier.fillMaxSize()) {
            val paso = 28.dp.toPx()
            val grosor = 12.dp.toPx()
            var x = -size.height
            while (x < size.width + size.height) {
                drawLine(
                    color = p.rayaGrid,
                    start = Offset(x, 0f),
                    end = Offset(x + size.height, size.height),
                    strokeWidth = grosor,
                )
                x += paso
            }
        }
        content()
    }
}

/** Escenario superior de cielo + nubes/estrellas + colinas verdes Animal Crossing. */
@Composable
fun EscenaCieloAC(modifier: Modifier = Modifier, degradadoCustom: Brush? = null, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPaleta.current
    val fondo = degradadoCustom ?: Brush.verticalGradient(listOf(p.cieloArriba, p.cieloMedio, p.cieloAbajo))
    Box(modifier.background(fondo)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            if (degradadoCustom == null) {
                if (p.oscura) {
                    val estrellas = listOf(0.14f to 0.22f, 0.78f to 0.18f, 0.36f to 0.30f, 0.64f to 0.25f, 0.88f to 0.38f)
                    estrellas.forEachIndexed { idx, (fx, fy) ->
                        drawCircle(Color(0xFFF7E5A8).copy(alpha = if (idx % 2 == 0) 0.85f else 0.55f), radius = (2.5f + idx % 2).dp.toPx(), center = Offset(w * fx, h * fy))
                    }
                } else {
                    drawCircle(Color.White.copy(alpha = 0.52f), radius = 26.dp.toPx(), center = Offset(w * 0.18f, h * 0.22f))
                    drawCircle(Color.White.copy(alpha = 0.45f), radius = 18.dp.toPx(), center = Offset(w * 0.25f, h * 0.24f))
                    drawCircle(Color.White.copy(alpha = 0.45f), radius = 28.dp.toPx(), center = Offset(w * 0.82f, h * 0.26f))
                }
            }
            // Colinas suaves inferiores
            val c1 = if (degradadoCustom != null) Color.Black.copy(alpha = 0.22f) else p.colina1.copy(alpha = 0.58f)
            val c2 = if (degradadoCustom != null) Color.Black.copy(alpha = 0.30f) else p.colina2.copy(alpha = 0.68f)
            val path1 = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.78f)
                quadraticTo(w * 0.28f, h * 0.58f, w * 0.56f, h * 0.76f)
                quadraticTo(w * 0.82f, h * 0.90f, w, h * 0.70f)
                lineTo(w, h)
                close()
            }
            val path2 = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.85f)
                quadraticTo(w * 0.36f, h * 0.70f, w * 0.68f, h * 0.86f)
                quadraticTo(w * 0.86f, h * 0.94f, w, h * 0.80f)
                lineTo(w, h)
                close()
            }
            drawPath(path1, c1)
            drawPath(path2, c2)
        }
        content()
    }
}

/** Bisagra consola separando pantalla superior e inferior (en móvil 2 pantallas). */
@Composable
fun BisagraConsola(etiqueta: String = "COSMOS · 2 PANTALLAS", modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 3.dp)
            .height(16.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.16f), Color.White.copy(alpha = 0.22f), Color.Black.copy(alpha = 0.22f))
                )
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF52E094)))
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(etiqueta, fontSize = 8.5.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp, color = p.tinta.copy(alpha = 0.65f))
        }
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFF5D57C)))
    }
}

/** Botón físico biselado estilo 3DS / Wii U. */
@Composable
fun Boton3DS(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    acento: Boolean = false,
) {
    val p = LocalPaleta.current
    val shape = RoundedCornerShape(99.dp)
    val fondo = if (acento) {
        Brush.verticalGradient(listOf(Color(0xFF6CE0A3), Color(0xFF43B37A)))
    } else {
        Brush.verticalGradient(listOf(p.botonArriba, p.botonAbajo))
    }
    val borde = if (acento) Color.White.copy(alpha = 0.48f) else p.botonBorde
    val colorTexto = if (acento) Color.White else p.tinta
    Box(
        modifier
            .shadow(if (acento) 4.dp else 2.dp, shape)
            .clip(shape)
            .background(fondo)
            .border(1.5.dp, borde, shape)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = colorTexto, fontSize = 11.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Barra de progreso en cápsula glossy 3DS. */
@Composable
fun BarraCapsulaGlossy(progreso: Float, modifier: Modifier = Modifier, colorInicio: Color = Color(0xFFFFE694), colorFin: Color = Color(0xFFE6A93B)) {
    val pct = progreso.coerceIn(0f, 1f)
    Box(
        modifier
            .height(12.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(Color.Black.copy(alpha = 0.25f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(99.dp))
    ) {
        if (pct > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(pct.coerceAtLeast(0.05f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(99.dp))
                    .background(Brush.verticalGradient(listOf(colorInicio, colorFin)))
            )
        }
    }
}

/** Casilla vacía hundida 3DS con borde discontinuo. */
@Composable
fun CasillaVacia3DS(tamano: Dp) {
    val p = LocalPaleta.current
    Canvas(Modifier.size(tamano)) {
        val r = 16.dp.toPx()
        drawRoundRect(
            color = p.casillaVacia,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
        )
        drawRoundRect(
            color = p.bordeCasilla,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
            style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))),
        )
    }
}

/** Cursor menta animado pulsante alrededor del icono seleccionado. */
@Composable
fun CursorAnimado3DS(activo: Boolean, content: @Composable () -> Unit) {
    val p = LocalPaleta.current
    val inf = rememberInfiniteTransition(label = "cursor")
    val escala by inf.animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "escala",
    )
    Box(contentAlignment = Alignment.Center) {
        if (activo) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { scaleX = escala; scaleY = escala }
                    .border(3.dp, p.cursor, RoundedCornerShape(18.dp))
            )
        }
        Box(Modifier.padding(4.dp)) { content() }
    }
}

/** Portada real de una obra (si existe en PortadasFamilia) o portada estilizada de color. */
@Composable
fun PortadaObra(obra: Obra, ancho: Dp, alto: Dp, modifier: Modifier = Modifier) {
    val bmp = remember(obra.portadaArchivo) {
        obra.portadaArchivo.takeIf { it.isNotBlank() && File(it).isFile }?.let {
            runCatching { BitmapFactory.decodeFile(it)?.asImageBitmap() }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(12.dp)
    val grad = when (obra.mundo) {
        Mundo.LYRA -> Brush.linearGradient(listOf(Color(0xFF8E2320), Color(0xFF4A1012)))
        Mundo.ORION -> Brush.linearGradient(listOf(Color(0xFF2D6A4F), Color(0xFF1B4332)))
        Mundo.NOVA -> Brush.linearGradient(listOf(Color(0xFF33678A), Color(0xFF1D3F59)))
        Mundo.PULSAR -> Brush.linearGradient(listOf(Color(0xFF4B387A), Color(0xFF2A1E47)))
        Mundo.SIRIUS -> Brush.linearGradient(listOf(Color(0xFF8F392E), Color(0xFF4A1914)))
    }
    Box(
        modifier
            .size(ancho, alto)
            .shadow(4.dp, shape)
            .clip(shape)
            .background(grad)
            .border(2.5.dp, Color(0xFFFFFDF5), shape),
        contentAlignment = Alignment.BottomStart,
    ) {
        if (bmp != null) {
            Image(bmp, contentDescription = obra.titulo, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                obra.titulo.take(16),
                color = Color(0xFFFFF3D6),
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 12.sp,
                modifier = Modifier.padding(6.dp),
            )
        }
    }
}
