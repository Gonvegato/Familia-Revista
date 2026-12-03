package com.gonzalo.cian

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Apariencia → «A tu manera» (calco exacto de `marfil/ColoresPropios.kt` + `SelectorLetra`):
 * barras de tono, saturación y brillo, código `#RRGGBB` en vivo y selector de Google Fonts.
 */

private fun hexDe(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)
private fun largo(c: Color) = c.toArgb().toLong() and 0xFFFFFFFFL

@Composable
fun SelectorColor(nombre: String, valor: Long, actual: Color, onCambia: (Long) -> Unit, onGuarda: () -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { abierto = !abierto }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(actual).border(1.dp, Charcoal))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(nombre, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Charcoal)
            Text(if (valor == 0L) "Automático" else hexDe(Color(valor)), color = Muted, fontFamily = Body, fontSize = 12.sp)
        }
        if (valor != 0L) EnlaceRevista("Quitar", Modifier.padding(end = 12.dp)) { onCambia(0L); onGuarda(); abierto = false }
        Text(if (abierto) "▴" else "▾", color = Muted, fontSize = 16.sp)
    }
    if (!abierto) return
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(actual.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    var texto by remember { mutableStateOf(hexDe(actual)) }
    fun pon() { val c = Color.hsv(h, s, v); texto = hexDe(c); onCambia(largo(c)) }
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Barra("Tono", h / 360f, Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }), { h = it * 360f; pon() }, onGuarda)
        Barra("Saturación", s, Brush.horizontalGradient(listOf(Color.hsv(h, 0f, v), Color.hsv(h, 1f, v))), { s = it; pon() }, onGuarda)
        Barra("Brillo", v, Brush.horizontalGradient(listOf(Color.Black, Color.hsv(h, s, 1f))), { v = it; pon() }, onGuarda)
        Etiqueta("Código (#RRGGBB)", Modifier.padding(top = 6.dp))
        CampoCodigo(texto) { t, c ->
            texto = t
            if (c != null) {
                FloatArray(3).also { android.graphics.Color.colorToHSV(c.toArgb(), it) }.let { x -> h = x[0]; s = x[1]; v = x[2] }
                onCambia(largo(c)); onGuarda()
            }
        }
    }
}

@Composable
private fun Barra(nombre: String, valor: Float, fondo: Brush, onCambia: (Float) -> Unit, onSuelta: () -> Unit) {
    Column {
        Text(nombre.uppercase(), color = Muted, fontFamily = Body, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
        Box(contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(12.dp).background(fondo).border(1.dp, Line))
            Slider(
                valor, onCambia, onValueChangeFinished = onSuelta, modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(thumbColor = Charcoal, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
            )
        }
    }
}

fun colorDeCodigo(t: String): Color? {
    val limpio = t.trim().removePrefix("#").removePrefix("0x").removePrefix("0X").uppercase()
    if (limpio.isEmpty() || limpio.any { it !in "0123456789ABCDEF" }) return null
    val seis = when (limpio.length) {
        3 -> limpio.map { "$it$it" }.joinToString("")
        6 -> limpio
        8 -> limpio.drop(2)
        else -> return null
    }
    return Color(("FF$seis").toLong(16))
}

@Composable
fun CampoCodigo(valor: String, alCambiar: (String, Color?) -> Unit) {
    var campo by remember { mutableStateOf(TextFieldValue(valor)) }
    LaunchedEffect(valor) { if (valor != campo.text && colorDeCodigo(campo.text)?.let { hexDe(it) } != valor) campo = TextFieldValue(valor) }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            if (campo.text.isEmpty()) Text("#RRGGBB", color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 18.sp)
            BasicTextField(
                campo, { n -> campo = n; alCambiar(n.text, colorDeCodigo(n.text)) }, singleLine = true,
                textStyle = TextStyle(color = Charcoal, fontFamily = Display, fontSize = 18.sp),
                cursorBrush = SolidColor(Acento),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, autoCorrect = false),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Filete(1.5.dp)
        Text(if (colorDeCodigo(campo.text) != null) "Aplicado" else "Escribe o pega un código de 3, 6 u 8 cifras", color = Muted, fontFamily = Body, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun SelectorLetra(nombre: String, valor: String, opciones: List<String>, onCambia: (String) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { abierto = true }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Aa", fontFamily = valor.takeIf { it.isNotBlank() }?.let { Skin.family(it) } ?: Display, fontSize = 28.sp, color = Charcoal, modifier = Modifier.width(50.dp))
        Column(Modifier.weight(1f)) {
            Text(nombre, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Charcoal)
            Text(valor.ifEmpty { "La de Altair" }, color = Muted, fontFamily = Body, fontSize = 12.sp)
        }
        if (valor.isNotEmpty()) EnlaceRevista("Quitar", Modifier.padding(end = 12.dp)) { onCambia("") }
        Text("▾", color = Muted, fontSize = 16.sp)
    }
    if (abierto) AlertDialog(
        onDismissRequest = { abierto = false }, containerColor = Paper, shape = esquina(4.dp),
        title = { Text(nombre, color = Charcoal, fontFamily = Display, fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                item {
                    Text(
                        "La de Altair", fontSize = 18.sp, color = if (valor.isEmpty()) Acento else Charcoal,
                        modifier = Modifier.fillMaxWidth().clickable { onCambia(""); abierto = false }.padding(vertical = 10.dp),
                    )
                }
                items(opciones) { o ->
                    Text(
                        o, fontFamily = Skin.family(o), fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (o == valor) Acento else Charcoal,
                        modifier = Modifier.fillMaxWidth().clickable { onCambia(o); abierto = false }.padding(vertical = 10.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton({ abierto = false }) { Text("CERRAR", color = Acento, fontFamily = Body, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp) }
        },
    )
}
