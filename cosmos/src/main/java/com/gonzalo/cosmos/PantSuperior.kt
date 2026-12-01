package com.gonzalo.cosmos

import android.content.Context
import android.os.BatteryManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Pantalla superior de Cosmos (en móvil ocupa la mitad superior grande; en AYN Thor se proyecta
 * en la pantalla física superior). Muestra el diorama vivo del tile o la ficha viva de la obra.
 */
@Composable
fun PantSuperior(modifier: Modifier = Modifier) {
    val abierto = EstadoCosmos.abierto
    when {
        abierto is TileHome.DeMundo -> SuperiorMundo(abierto.mundo, modifier)
        abierto is TileHome.DePolaris -> SuperiorPolaris(abierto.menu, modifier)
        else -> SuperiorHome(modifier)
    }
}

@Composable
private fun BarraEstadoConsola(etiqueta: String, sobreOscuro: Boolean = false) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    val hora = remember { LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) }
    val bat = remember {
        runCatching {
            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(1, 100)
        }.getOrDefault(100)
    }
    val bg = if (sobreOscuro) Color.Black.copy(alpha = 0.28f) else p.barraArriba
    val fg = if (sobreOscuro) Color.White else p.tinta
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .border(1.dp, if (sobreOscuro) Color.White.copy(alpha = 0.22f) else p.barraBorde, RoundedCornerShape(99.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (DatosCosmos.conCuenta) Color(0xFF52E094) else Color(0xFFF2C96B)))
            Text(etiqueta, color = fg, fontSize = 10.5.sp, fontWeight = FontWeight.Black, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (DatosCosmos.rachaDias > 0) {
                Text("★ ${DatosCosmos.rachaDias}d", color = if (sobreOscuro) Color(0xFFFFE694) else Color(0xFF9C6916), fontSize = 10.sp, fontWeight = FontWeight.Black)
            }
            Text(hora, color = fg, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF52C98A))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text("$bat%", color = Color(0xFF0F3B24), fontSize = 9.5.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun SuperiorHome(modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    val tile = EstadoCosmos.tileActual
    val inf = rememberInfiniteTransition(label = "diorama")
    val dy by inf.animateFloat(
        initialValue = 0f,
        targetValue = -10f,
        animationSpec = infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "float",
    )

    EscenaCieloAC(modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BarraEstadoConsola("COSMOS")

            Row(
                Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Icono flotante 3D sin esquinas cortadas
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(tile.iconoRes),
                        contentDescription = tile.nombre,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(84.dp).graphicsLayer { translationY = dy },
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(52.dp).height(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.22f)))
                }

                // Tarjeta viva contextual según el tile enfocado
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(p.panel)
                        .border(2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .padding(12.dp)
                ) {
                    when (tile) {
                        is TileHome.DeMundo -> PreviewMundo(tile.mundo)
                        is TileHome.DePolaris -> PreviewPolaris(tile.menu)
                    }
                }
            }

            val pie = if (DatosCosmos.conCuenta) {
                "Hoy: ${DatosCosmos.formatoMinutos(DatosCosmos.minutosHoy)} · ${DatosCosmos.enCurso().size} en curso"
            } else {
                "Conecta tu cuenta desde Polaris, Lyra u Orion para ver tus datos"
            }
            Text(pie, color = if (p.oscura) Color(0xFFD9E8E0) else Color(0xFF25543A), fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PreviewMundo(mundo: Mundo) {
    val p = LocalPaleta.current
    val lista = DatosCosmos.obrasDe(mundo)
    val destacada = lista.firstOrNull { it.estado == EstadoObra.EN_CURSO } ?: lista.firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${mundo.nombre.uppercase()} · ${mundo.subtitulo.uppercase()}", color = p.acentoOscuro, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
        if (destacada != null) {
            Text(destacada.titulo, color = p.tinta, fontSize = 16.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
            Text(destacada.subtitulo, color = p.suave, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (destacada.progreso > 0f) {
                Spacer(Modifier.height(2.dp))
                BarraCapsulaGlossy(destacada.progreso, Modifier.fillMaxWidth())
            }
            val meta = buildList {
                if (destacada.msJugados >= 60_000L) add(DatosCosmos.formatoMs(destacada.msJugados))
                if (destacada.nota > 0) add("★ ${destacada.nota / 10.0}")
                add("${lista.size} en biblioteca")
            }.joinToString(" · ")
            Text(meta, color = p.suave, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        } else {
            Text(mundo.nombre, color = p.tinta, fontSize = 17.sp, fontWeight = FontWeight.Black)
            Text(
                if (mundo == Mundo.PULSAR) "Tus canales IPTV y deportes en directo"
                else "Sin obras aún en tu cuenta · Toca Abrir",
                color = p.suave, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun PreviewPolaris(menu: MenuPolaris) {
    val p = LocalPaleta.current
    when (menu) {
        MenuPolaris.SEMANA -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("ESTA SEMANA", color = p.acentoOscuro, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                    Text(DatosCosmos.formatoMinutos(DatosCosmos.minutosSemana), color = p.tinta, fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                GraficaSemanaMini(Modifier.fillMaxWidth().height(64.dp))
            }
        }
        MenuPolaris.EN_CURSO -> {
            val activos = DatosCosmos.enCurso().take(3)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("EN CURSO (${DatosCosmos.enCurso().size})", color = p.acentoOscuro, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                if (activos.isEmpty()) Text("Nada en curso ahora mismo", color = p.suave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                else activos.forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Image(painterResource(o.mundo.iconoRes), null, Modifier.size(18.dp))
                        Text(o.titulo, color = p.tinta, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        MenuPolaris.VALORADOS -> {
            val top = DatosCosmos.mejoresValorados().take(3)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("MEJORES VALORADOS", color = p.acentoOscuro, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                if (top.isEmpty()) Text("Aún sin notas registradas", color = p.suave, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                else top.forEachIndexed { idx, o ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("#${idx + 1} ${o.titulo}", color = p.tinta, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("★ ${o.nota / 10.0}", color = Color(0xFFC98A1C), fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
        MenuPolaris.CALENDARIO -> {
            val hoy = LocalDate.now()
            val sellos = DatosCosmos.sellosMes.toSet()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${hoy.month.name} ${hoy.year} · ${sellos.size} SELLOS", color = p.acentoOscuro, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                val dias = (1..minOf(21, hoy.lengthOfMonth())).chunked(7)
                dias.forEach { fila ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        fila.forEach { d ->
                            val on = d in sellos
                            Box(
                                Modifier.weight(1f).clip(CircleShape).background(if (on) p.acento else p.casillaVacia).padding(vertical = 2.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("$d", color = if (on) Color.White else p.suave, fontSize = 9.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
            }
        }
        MenuPolaris.RETO -> {
            val libDone = DatosCosmos.terminadosAno(Mundo.LYRA)
            val jueDone = DatosCosmos.terminadosAno(Mundo.ORION)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("RETO ${LocalDate.now().year}", color = p.acentoOscuro, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                Text("Libros: $libDone / ${DatosCosmos.metaLibros}", color = p.tinta, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                BarraCapsulaGlossy(if (DatosCosmos.metaLibros > 0) libDone.toFloat() / DatosCosmos.metaLibros else 0f, Modifier.fillMaxWidth())
                Text("Juegos: $jueDone / ${DatosCosmos.metaJuegos}", color = p.tinta, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                BarraCapsulaGlossy(if (DatosCosmos.metaJuegos > 0) jueDone.toFloat() / DatosCosmos.metaJuegos else 0f, Modifier.fillMaxWidth(), Color(0xFF74D8A3), Color(0xFF43B37A))
            }
        }
    }
}

@Composable
fun GraficaSemanaMini(modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    val dias = DatosCosmos.semana.toList()
    val maxM = (dias.maxOfOrNull { it.minutos } ?: 1).coerceAtLeast(1)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        dias.forEachIndexed { idx, d ->
            val frac = (d.minutos.toFloat() / maxM).coerceIn(0.08f, 1f)
            val hoy = idx == dias.lastIndex
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.75f)
                            .fillMaxHeight(if (d.minutos == 0) 0.10f else frac)
                            .clip(RoundedCornerShape(99.dp))
                            .background(
                                if (hoy) Brush.verticalGradient(listOf(Color(0xFFF7D36F), Color(0xFFD99738)))
                                else Brush.verticalGradient(listOf(Color(0xFF74D8A3), Color(0xFF43B37A)))
                            )
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(d.letra, color = p.suave, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun SuperiorMundo(mundo: Mundo, modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    val sub = EstadoCosmos.subMenu
    val obra = EstadoCosmos.obraActualDe(mundo)

    if (sub == SubMenuMundo.CIFRAS) {
        EscenaCieloAC(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                BarraEstadoConsola("${mundo.nombre.uppercase()} · CIFRAS")
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.panel).border(2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(20.dp)).padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Esta semana · ${DatosCosmos.formatoMinutos(DatosCosmos.minutosSemana)}", color = p.tinta, fontSize = 13.sp, fontWeight = FontWeight.Black)
                        GraficaSemanaMini(Modifier.fillMaxWidth().height(72.dp))
                    }
                }
                Text("Total en ${mundo.nombre}: ${DatosCosmos.obrasDe(mundo).size} obras", color = p.tinta, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    if (sub == SubMenuMundo.AJUSTES || obra == null) {
        EscenaCieloAC(modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                BarraEstadoConsola("${mundo.nombre.uppercase()} · ${sub.etiqueta.uppercase()}")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.panel).border(2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(20.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(painterResource(mundo.iconoRes), null, Modifier.size(60.dp))
                    Column {
                        Text(mundo.nombre, color = p.tinta, fontSize = 18.sp, fontWeight = FontWeight.Black)
                        Text(
                            if (obra == null) "Sin obras todavía en tu cuenta · Abre ${mundo.nombre} abajo"
                            else "Conectado a tu cuenta de la familia · ${DatosCosmos.obrasDe(mundo).size} obras",
                            color = p.suave, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text("Motor Fase 1: ${mundo.paquete}", color = p.suave, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    // Ficha viva de la obra seleccionada (Portada / Biblioteca)
    val fondoEscaparate = when (mundo) {
        Mundo.LYRA -> Brush.verticalGradient(listOf(Color(0xFF8F3824), Color(0xFFC46B39), Color(0xFFEBBF6C)))
        Mundo.ORION -> Brush.verticalGradient(listOf(Color(0xFF235C44), Color(0xFF3E946B), Color(0xFF9AD6A4)))
        Mundo.NOVA -> Brush.verticalGradient(listOf(Color(0xFF295270), Color(0xFF538FB8), Color(0xFFAAD4ED)))
        Mundo.PULSAR -> Brush.verticalGradient(listOf(Color(0xFF3B2B66), Color(0xFF6B53A8), Color(0xFFB5A4E0)))
        Mundo.SIRIUS -> Brush.verticalGradient(listOf(Color(0xFF7D2E25), Color(0xFFC46052), Color(0xFFF0B39E)))
    }
    EscenaCieloAC(modifier.fillMaxSize(), degradadoCustom = fondoEscaparate) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            BarraEstadoConsola("${mundo.nombre.uppercase()} · ${obra.estado.etiqueta.uppercase()}", sobreOscuro = true)
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                PortadaObra(obra, ancho = 76.dp, alto = 106.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(obra.titulo, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 21.sp)
                    Text(obra.subtitulo, color = Color.White.copy(alpha = 0.88f), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (obra.progreso > 0f) {
                        BarraCapsulaGlossy(obra.progreso, Modifier.fillMaxWidth())
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (obra.progreso > 0f) {
                            Text("${(obra.progreso * 100).toInt()}%", color = Color(0xFFFFE694), fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                        if (obra.msJugados >= 60_000L) {
                            Text(DatosCosmos.formatoMs(obra.msJugados), color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        if (obra.nota > 0) {
                            Text("★ ${obra.nota / 10.0}", color = Color(0xFFFFE694), fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
            Text("Toca otra obra abajo para cambiar esta ficha al instante", color = Color.White.copy(alpha = 0.82f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SuperiorPolaris(menu: MenuPolaris, modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    EscenaCieloAC(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            BarraEstadoConsola(menu.nombre.uppercase())
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.panel).border(2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(20.dp)).padding(14.dp)
            ) {
                PreviewPolaris(menu)
            }
            Text("Vista unificada de toda tu familia de apps", color = if (p.oscura) Color(0xFFD9E8E0) else Color(0xFF25543A), fontSize = 10.sp, fontWeight = FontWeight.Black)
        }
    }
}
