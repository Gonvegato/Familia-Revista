package com.gonzalo.cosmos

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Pantalla inferior táctil / mando de Cosmos:
 * - En Home: cuadrícula 3DS 5 + 5 con tus 10 iconos a juego y casillas vacías hundidas.
 * - Dentro de un mundo: los 4 submenús simplificados (Portada, Biblioteca, Cifras, Ajustes).
 * - Dentro de un menú Polaris: vista unificada de toda tu colección.
 */
@Composable
fun PantInferior(modifier: Modifier = Modifier) {
    val abierto = EstadoCosmos.abierto
    FondoRayas3DS(modifier.fillMaxSize()) {
        when {
            abierto is TileHome.DeMundo -> InferiorMundo(abierto.mundo)
            abierto is TileHome.DePolaris -> InferiorPolaris(abierto.menu)
            else -> InferiorHome()
        }
    }
}

@Composable
private fun InferiorHome() {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    val actual = EstadoCosmos.tileActual

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // FILA 1: TUS 5 MUNDOS
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("TUS 5 MUNDOS", color = p.suave, fontSize = 9.5.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    EstadoCosmos.fila1.forEachIndexed { idx, tile ->
                        TileIcono3DS(tile, idx, Modifier.weight(1f))
                    }
                }
            }

            // FILA 2: 5 MENÚS DE POLARIS
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("TU DIARIO Y COLECCIÓN", color = p.suave, fontSize = 9.5.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    EstadoCosmos.fila2.forEachIndexed { idx, tile ->
                        TileIcono3DS(tile, EstadoCosmos.fila1.size + idx, Modifier.weight(1f))
                    }
                }
            }

            // FILA 3: CASILLAS VACÍAS HUNDIDAS 3DS
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(5) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        CasillaVacia3DS(56.dp)
                    }
                }
            }
        }

        // Barra inferior fija estilo 3DS
        Row(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(p.barraArriba, p.barraAbajo)))
                .border(1.dp, p.barraBorde)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Boton3DS(
                texto = if (p.oscura) "☀" else "☾",
                onClick = {
                    SonidosCosmos.mover()
                    DatosCosmos.guardarTema(ctx, !p.oscura)
                },
            )
            Column(Modifier.weight(1f)) {
                Text(actual.nombre, color = p.tinta, fontSize = 12.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(actual.subtitulo, color = p.suave, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Boton3DS(
                texto = "ABRIR ▶",
                acento = true,
                onClick = { EstadoCosmos.abrirActual() },
            )
        }
    }
}

@Composable
private fun TileIcono3DS(tile: TileHome, idx: Int, modifier: Modifier = Modifier) {
    val p = LocalPaleta.current
    val sel = idx == EstadoCosmos.indiceSeleccionado
    Column(
        modifier.clickable { EstadoCosmos.seleccionarTile(idx) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CursorAnimado3DS(activo = sel) {
            Image(
                painter = painterResource(tile.iconoRes),
                contentDescription = tile.nombre,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(58.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            tile.nombre,
            color = if (sel) p.acentoOscuro else p.tinta,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

// ===================================== INTERIOR DE UN MUNDO =====================================

@Composable
private fun InferiorMundo(mundo: Mundo) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current
    val obraActual = EstadoCosmos.obraActualDe(mundo)
    var valorando by remember { mutableStateOf<Obra?>(null) }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        // Barra de los 4 submenús simplificados
        Row(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(p.barraArriba, p.barraAbajo)))
                .border(1.dp, p.barraBorde)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SubMenuMundo.entries.forEach { sub ->
                val on = EstadoCosmos.subMenu == sub
                Boton3DS(
                    texto = sub.etiqueta,
                    acento = on,
                    onClick = {
                        EstadoCosmos.subMenu = sub
                        SonidosCosmos.mover()
                    },
                )
            }
        }

        // Cuerpo del submenú activo
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (EstadoCosmos.subMenu) {
                SubMenuMundo.PORTADA -> {
                    Boton3DS(
                        texto = if (obraActual != null) "${mundo.accion} · ${obraActual.titulo.take(20)} ▶" else "ABRIR ${mundo.nombre.uppercase()} ▶",
                        acento = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            SonidosCosmos.abrir()
                            LanzadorMundos.abrirMundo(ctx, mundo, obraActual?.id, jugarDirecto = mundo == Mundo.ORION)
                        },
                    )

                    if (obraActual != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Boton3DS(
                                texto = if (obraActual.nota > 0) "★ ${obraActual.nota / 10.0}" else "★ Valorar",
                                modifier = Modifier.weight(1f),
                                onClick = { SonidosCosmos.mover(); valorando = obraActual },
                            )
                            val sigEstado = when (obraActual.estado) {
                                EstadoObra.EN_CURSO -> EstadoObra.TERMINADO
                                EstadoObra.PENDIENTE -> EstadoObra.EN_CURSO
                                else -> EstadoObra.EN_CURSO
                            }
                            Boton3DS(
                                texto = "→ ${sigEstado.etiqueta}",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    SonidosCosmos.abrir()
                                    DatosCosmos.cambiarEstado(ctx, obraActual, sigEstado)
                                },
                            )
                        }
                    }

                    val otras = DatosCosmos.obrasDe(mundo).filter { it.estado == EstadoObra.EN_CURSO && it.id != obraActual?.id }.take(6)
                    if (otras.isNotEmpty()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(p.panelSolido)
                                .border(1.5.dp, p.barraBorde, RoundedCornerShape(18.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("TAMBIÉN EN CURSO", color = p.suave, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                            otras.forEach { o ->
                                FilaObraTactil(o, seleccionada = o.id == EstadoCosmos.obraSeleccionadaId) {
                                    EstadoCosmos.obraSeleccionadaId = o.id
                                    SonidosCosmos.mover()
                                }
                            }
                        }
                    }
                }

                SubMenuMundo.BIBLIOTECA -> {
                    val filtros = listOf(EstadoObra.EN_CURSO, EstadoObra.PENDIENTE, EstadoObra.TERMINADO)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        filtros.forEach { est ->
                            val cnt = DatosCosmos.obrasDe(mundo).count { it.estado == est }
                            val on = EstadoCosmos.filtroEstado == est
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (on) p.acento else p.panelSolido)
                                    .border(1.5.dp, if (on) p.acento else p.barraBorde, RoundedCornerShape(99.dp))
                                    .clickable { EstadoCosmos.filtroEstado = est; SonidosCosmos.mover() }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("${est.etiqueta} ($cnt)", color = if (on) Color.White else p.suave, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }

                    val filtradas = DatosCosmos.obrasDe(mundo).filter { it.estado == EstadoCosmos.filtroEstado }
                    if (filtradas.isEmpty()) {
                        Text("No hay obras en «${EstadoCosmos.filtroEstado.etiqueta}»", color = p.suave, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp))
                    } else {
                        filtradas.forEach { o ->
                            FilaObraTactil(o, seleccionada = o.id == EstadoCosmos.obraSeleccionadaId) {
                                EstadoCosmos.obraSeleccionadaId = o.id
                                SonidosCosmos.mover()
                            }
                        }
                    }
                }

                SubMenuMundo.CIFRAS -> {
                    val todas = DatosCosmos.obrasDe(mundo)
                    val terminadas = todas.filter { it.estado == EstadoObra.TERMINADO }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(p.panelSolido)
                            .border(1.5.dp, p.barraBorde, RoundedCornerShape(18.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text("RESUMEN DE ${mundo.nombre.uppercase()}", color = p.acentoOscuro, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        Text("Total: ${todas.size} · En curso: ${todas.count { it.estado == EstadoObra.EN_CURSO }} · Terminadas: ${terminadas.size}", color = p.tinta, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Terminadas este año: ${DatosCosmos.terminadosAno(mundo)}", color = p.suave, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    terminadas.take(5).forEach { o ->
                        FilaObraTactil(o, seleccionada = o.id == EstadoCosmos.obraSeleccionadaId) {
                            EstadoCosmos.obraSeleccionadaId = o.id
                            SonidosCosmos.mover()
                        }
                    }
                }

                SubMenuMundo.AJUSTES -> {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Boton3DS(
                            texto = "Tema: " + when (DatosCosmos.temaNocheForzado) { null -> "Auto"; false -> "Día"; true -> "Noche" },
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val sig = when (DatosCosmos.temaNocheForzado) { null -> false; false -> true; true -> null }
                                DatosCosmos.guardarTema(ctx, sig)
                                SonidosCosmos.mover()
                            },
                        )
                        Boton3DS(
                            texto = if (DatosCosmos.sonidosActivos) "Sonidos: Sí" else "Sonidos: No",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                DatosCosmos.guardarSonidos(ctx, !DatosCosmos.sonidosActivos)
                                if (DatosCosmos.sonidosActivos) SonidosCosmos.mover()
                            },
                        )
                    }
                    Boton3DS(
                        texto = if (DatosCosmos.sincronizando) "Sincronizando…" else "Sincronizar cuenta ahora",
                        acento = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { DatosCosmos.sincronizarYa(ctx) },
                    )
                    if (DatosCosmos.ultimoAviso.isNotBlank()) {
                        Text(DatosCosmos.ultimoAviso, color = p.acentoOscuro, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Boton3DS(
                        texto = "Abrir app ${mundo.nombre} directamente",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { LanzadorMundos.abrirMundo(ctx, mundo) },
                    )
                }
            }
        }

        // Pie fijo con botón volver a la isla
        Row(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(p.barraArriba, p.barraAbajo)))
                .border(1.dp, p.barraBorde)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("${mundo.nombre} · ${EstadoCosmos.subMenu.etiqueta}", color = p.suave, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            Boton3DS(texto = "← ISLA", onClick = { EstadoCosmos.volverAHome() })
        }
    }

    valorando?.let { o ->
        DialogoValorar(
            obra = o,
            alCerrar = { valorando = null },
            alGuardar = { n ->
                DatosCosmos.ponerNota(ctx, o, n)
                valorando = null
                SonidosCosmos.abrir()
            },
        )
    }
}

// ===================================== INTERIOR DE UN MENÚ POLARIS =====================================

@Composable
private fun InferiorPolaris(menu: MenuPolaris) {
    val ctx = LocalContext.current
    val p = LocalPaleta.current

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val lista = when (menu) {
                MenuPolaris.EN_CURSO -> DatosCosmos.enCurso()
                MenuPolaris.VALORADOS -> DatosCosmos.mejoresValorados()
                MenuPolaris.SEMANA, MenuPolaris.CALENDARIO, MenuPolaris.RETO -> DatosCosmos.obras.take(15)
            }
            if (lista.isEmpty()) {
                Text("Todavía no hay datos en «${menu.nombre}». Sincroniza tu cuenta o abre una app.", color = p.suave, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else {
                lista.forEach { o ->
                    FilaObraTactil(o, seleccionada = o.id == EstadoCosmos.obraSeleccionadaId, mostrarMundo = true) {
                        EstadoCosmos.obraSeleccionadaId = o.id
                        SonidosCosmos.abrir()
                        LanzadorMundos.abrirMundo(ctx, o.mundo, o.id, jugarDirecto = o.mundo == Mundo.ORION)
                    }
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(p.barraArriba, p.barraAbajo)))
                .border(1.dp, p.barraBorde)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Boton3DS(texto = if (DatosCosmos.sincronizando) "Sincronizando…" else "↻ Sincronizar", onClick = { DatosCosmos.sincronizarYa(ctx) })
            Boton3DS(texto = "← ISLA", onClick = { EstadoCosmos.volverAHome() })
        }
    }
}

@Composable
private fun FilaObraTactil(obra: Obra, seleccionada: Boolean, mostrarMundo: Boolean = false, onClick: () -> Unit) {
    val p = LocalPaleta.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (seleccionada) p.acento.copy(alpha = 0.16f) else p.panelSolido)
            .border(if (seleccionada) 2.dp else 1.dp, if (seleccionada) p.acento else p.barraBorde, shape)
            .clickable { onClick() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PortadaObra(obra, ancho = 36.dp, alto = 48.dp)
        Column(Modifier.weight(1f)) {
            Text(obra.titulo, color = p.tinta, fontSize = 12.5.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = buildList {
                if (mostrarMundo) add(obra.mundo.nombre)
                if (obra.subtitulo.isNotBlank()) add(obra.subtitulo)
                if (obra.progreso > 0f && obra.estado != EstadoObra.TERMINADO) add("${(obra.progreso * 100).toInt()}%")
                if (obra.msJugados >= 60_000L) add(DatosCosmos.formatoMs(obra.msJugados))
            }.joinToString(" · ")
            Text(sub, color = p.suave, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (obra.nota > 0) {
            Text("★ ${obra.nota / 10.0}", color = Color(0xFFC98A1C), fontSize = 11.5.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun DialogoValorar(obra: Obra, alCerrar: () -> Unit, alGuardar: (Int) -> Unit) {
    val p = LocalPaleta.current
    var valor by remember { mutableFloatStateOf((if (obra.nota > 0) obra.nota else 80).toFloat()) }
    AlertDialog(
        onDismissRequest = alCerrar,
        containerColor = p.panelSolido,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Valorar ${obra.titulo}", color = p.tinta, fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("★ ${"%.1f".format(valor / 10f)}", color = Color(0xFFC98A1C), fontSize = 26.sp, fontWeight = FontWeight.Black)
                Slider(
                    value = valor,
                    onValueChange = { valor = it },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = p.acento, activeTrackColor = p.acento),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { alGuardar(valor.toInt()) }) {
                Text("GUARDAR", color = p.acentoOscuro, fontWeight = FontWeight.Black)
            }
        },
        dismissButton = {
            TextButton(onClick = alCerrar) {
                Text("CANCELAR", color = p.suave, fontWeight = FontWeight.Bold)
            }
        },
    )
}
