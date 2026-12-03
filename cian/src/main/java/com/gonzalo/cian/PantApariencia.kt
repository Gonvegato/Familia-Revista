package com.gonzalo.cian

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sección **Apariencia** de Ajustes — calco de `marfil/PantApariencia.kt` adaptado a Altair.
 * Todo se guarda al instante y se sincroniza en `ajustes/altair`.
 */
@Composable
fun SeccionApariencia(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var copiaAtrio by remember { mutableStateOf<CopiaAtrio.Ajustes?>(null) }
    var estadoCopia by remember { mutableStateOf("") }
    var leyendoCopia by remember { mutableStateOf(false) }
    val seleccionadosCopia = remember { mutableStateMapOf<String, Boolean>() }

    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Colores rápidos de Altair / La Familia
        Spacer(Modifier.height(6.dp))
        Antetitulo("COLORES DE ALTAIR")
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val esEucalipto = !Skin.origenAtrio && Skin.fondoId.isEmpty() && Skin.palette.id == "eucalipto" &&
                Skin.fondoPropio == 0L && Skin.tintaPropia == 0L && Skin.acentoPropio == 0L && Skin.accentId == "paleta"
            BotonC(
                texto = if (esEucalipto) "Eucalipto activo ✓" else "Restaurar Eucalipto",
                flecha = if (esEucalipto) "" else "↺",
                modifier = Modifier.weight(1f),
                fondo = if (esEucalipto) AcentoBloque else Charcoal,
                letra = if (esEucalipto) SobreBloque else Paper,
            ) {
                Skin.aColoresDeSerie()
                Skin.guardar(ctx)
            }
            EnlaceRevista(
                texto = "Papel Familia",
                acento = Skin.palette.id == "familia" && Skin.fondoId.isEmpty() && !Skin.origenAtrio,
            ) {
                Skin.aColoresFamilia()
                Skin.guardar(ctx)
            }
        }

        // Selector compacto de paletas de estudio/revista
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (pal in PALETTES.take(4)) {
                val activa = !Skin.origenAtrio && Skin.fondoId.isEmpty() && Skin.palette.id == pal.id
                val vista = if (Modo.oscuro) pal.dark else pal.light
                Column(
                    Modifier
                        .weight(1f)
                        .background(if (activa) Crudo else Paper)
                        .border(if (activa) 1.5.dp else 1.dp, if (activa) Acento else Line)
                        .clickable {
                            Skin.palette = pal
                            Skin.fondoId = ""
                            Skin.origenAtrio = false
                            Skin.guardar(ctx)
                        }
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(vista.cPaper).border(0.75.dp, vista.cInk))
                        Box(Modifier.size(12.dp).background(Color(vista.general)))
                    }
                    Text(
                        pal.name,
                        fontFamily = Body,
                        fontWeight = if (activa) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.sp,
                        color = Charcoal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Filete(1.dp, Line, Modifier.padding(top = 8.dp))

        // 2. Tema (Claro / Oscuro / Como el móvil)
        Antetitulo("TEMA")
        MagChoice(
            options = listOf("Como el móvil", "Claro", "Oscuro"),
            selected = Modo.eleccion.coerceIn(0, 2),
        ) { idx ->
            Modo.eleccion = idx
            if (Skin.fondoId.isNotEmpty()) {
                val f = FONDOS.firstOrNull { it.id == Skin.fondoId }
                if (f != null && ((idx == 1 && f.oscuro) || (idx == 2 && !f.oscuro))) {
                    Skin.fondoId = ""
                }
            }
            Skin.guardar(ctx)
        }

        // 3. Tamaño del texto
        Spacer(Modifier.height(6.dp))
        Antetitulo("TAMAÑO DEL TEXTO")
        val escalas = listOf(90, 100, 112, 125)
        val idxEscala = escalas.indexOfFirst { it == Skin.escala }.let { if (it < 0) 1 else it }
        MagChoice(
            options = escalas.map { Skin.ESCALAS_NOMBRES[it] ?: "$it%" },
            selected = idxEscala,
        ) { i ->
            Skin.escala = escalas[i]
            Skin.guardar(ctx)
        }

        Filete(1.dp, Line, Modifier.padding(top = 8.dp))

        // 4. Cuadrícula 4x4 de Fondos
        Antetitulo("FONDO")
        Text(
            "Fondos de archivo en alta legibilidad (anulan el modo claro/oscuro mientras estén activos).",
            fontFamily = Body, fontSize = 12.sp, color = Muted,
        )
        val opcionesFondo = remember { listOf<Fondo?>(null) + FONDOS }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            opcionesFondo.chunked(4).forEach { fila ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fila.forEach { fondo ->
                        val activo = !Skin.origenAtrio && Skin.fondoId == (fondo?.id ?: "")
                        val muestra = fondo?.tones ?: Skin.palette.let { if (Modo.oscuro) it.dark else it.light }
                        Column(
                            Modifier
                                .weight(1f)
                                .background(if (activo) Crudo else Paper)
                                .border(if (activo) 2.dp else 1.dp, if (activo) Acento else Line)
                                .clickable {
                                    Skin.origenAtrio = false
                                    Skin.fondoId = fondo?.id ?: ""
                                    Skin.fondoPropio = 0L
                                    Skin.tintaPropia = 0L
                                    Skin.guardar(ctx)
                                }
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .background(muestra.cPaper)
                                    .border(0.75.dp, muestra.cInk.copy(alpha = 0.4f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("Aa", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = muestra.cInk)
                            }
                            Text(
                                fondo?.name ?: Skin.palette.name,
                                fontFamily = Body,
                                fontWeight = if (activo) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.sp,
                                color = Charcoal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    repeat(4 - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Filete(1.dp, Line, Modifier.padding(top = 8.dp))

        // 5. Cuadrícula 4x4 de Acentos
        Antetitulo("ACENTO")
        val acentosMostrados = remember { ACCENT_COLORS.take(16) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            acentosMostrados.chunked(4).forEach { fila ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fila.forEach { ac ->
                        val seleccionado = Skin.accentId == ac.id && Skin.acentoPropio == 0L
                        val colorMuestra = Color(if (Skin.tones.darkBg) ac.dark else ac.light)
                        Column(
                            Modifier
                                .weight(1f)
                                .background(if (seleccionado) Crudo else Paper)
                                .border(if (seleccionado) 2.dp else 1.dp, if (seleccionado) Charcoal else Line)
                                .clickable {
                                    Skin.accentId = ac.id
                                    Skin.acentoPropio = 0L
                                    Skin.guardar(ctx)
                                }
                                .padding(7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(20.dp)
                                    .background(colorMuestra),
                            )
                            Text(
                                ac.name,
                                fontFamily = Body,
                                fontWeight = if (seleccionado) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 10.sp,
                                color = Charcoal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    repeat(4 - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Filete(1.dp, Line, Modifier.padding(top = 8.dp))

        // 6. «A tu manera»: Colores propios + Google Fonts
        Antetitulo("A TU MANERA")
        SelectorColor(
            nombre = "Color del fondo",
            valor = Skin.fondoPropio,
            actual = if (Skin.fondoPropio != 0L) Color(Skin.fondoPropio) else Paper,
            onCambia = { Skin.fondoPropio = it },
            onGuarda = { Skin.guardar(ctx) },
        )
        Filete(0.75.dp, Line)
        SelectorColor(
            nombre = "Color del texto",
            valor = Skin.tintaPropia,
            actual = if (Skin.tintaPropia != 0L) Color(Skin.tintaPropia) else Charcoal,
            onCambia = { Skin.tintaPropia = it },
            onGuarda = { Skin.guardar(ctx) },
        )
        Filete(0.75.dp, Line)
        SelectorColor(
            nombre = "Color del acento",
            valor = Skin.acentoPropio,
            actual = if (Skin.acentoPropio != 0L) Color(Skin.acentoPropio) else AcentoBloque,
            onCambia = { Skin.acentoPropio = it },
            onGuarda = { Skin.guardar(ctx) },
        )
        Filete(0.75.dp, Line)
        SelectorLetra(
            nombre = "Letra de títulos",
            valor = if (Skin.display == "Atrio") "" else Skin.display,
            opciones = DISPLAY_FONTS.map { it.name },
        ) {
            Skin.display = it.ifBlank { "Atrio" }
            Skin.guardar(ctx)
        }
        Filete(0.75.dp, Line)
        SelectorLetra(
            nombre = "Letra del texto",
            valor = if (Skin.body == "Atrio") "" else Skin.body,
            opciones = BODY_FONTS.map { it.name },
        ) {
            Skin.body = it.ifBlank { "Atrio" }
            Skin.guardar(ctx)
        }

        Filete(1.dp, Line, Modifier.padding(top = 8.dp))

        // 7. Colores de Polaris en directo
        Antetitulo("COLORES DE POLARIS, EN DIRECTO")
        Text(
            "Lee al momento la paleta que tienes puesta en Polaris y úsala como tema de Altair.",
            fontFamily = Body, fontSize = 12.sp, color = Muted,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BotonC(
                texto = if (Skin.origenAtrio) "Actualizando de Polaris ✓" else "Usar colores de Polaris",
                flecha = "→",
                modifier = Modifier.weight(1f),
                fondo = if (Skin.origenAtrio) AcentoBloque else Charcoal,
                letra = if (Skin.origenAtrio) SobreBloque else Paper,
            ) {
                if (TemaAtrio.refrescar(ctx)) {
                    Skin.origenAtrio = true
                    Skin.fondoId = ""
                    Skin.fondoPropio = 0L
                    Skin.tintaPropia = 0L
                    Skin.acentoPropio = 0L
                    Skin.invertido = false
                    Skin.guardar(ctx)
                }
            }
            if (Skin.origenAtrio) {
                EnlaceRevista("Desactivar") {
                    Skin.origenAtrio = false
                    Skin.guardar(ctx)
                }
            }
        }
        if (TemaAtrio.aviso.isNotBlank()) {
            Text(TemaAtrio.aviso, fontFamily = Body, fontSize = 12.sp, color = Acento)
        }

        Filete(1.dp, Line, Modifier.padding(top = 8.dp))

        // 8. Copiar de Polaris desde la cuenta compartida
        Antetitulo("COPIAR DE POLARIS")
        Text(
            "Trae los ajustes de apariencia guardados en tu cuenta familiar (tema, acento, colores o tipografías).",
            fontFamily = Body, fontSize = 12.sp, color = Muted,
        )
        BotonEditorial(
            texto = if (leyendoCopia) "Leyendo de tu cuenta…" else "Mirar los colores de Polaris",
            flecha = "→",
            primario = false,
            habilitado = !leyendoCopia,
        ) {
            leyendoCopia = true
            estadoCopia = ""
            scope.launch {
                val res = withContext(Dispatchers.IO) { CopiaAtrio.leer() }
                leyendoCopia = false
                if (res == null) {
                    estadoCopia = "Polaris aún no ha guardado apariencia en tu cuenta familiar."
                } else {
                    copiaAtrio = res
                    seleccionadosCopia.clear()
                    CopiaAtrio.filas(res).forEach { seleccionadosCopia[it.id] = true }
                }
            }
        }
        if (estadoCopia.isNotBlank()) {
            Text(estadoCopia, fontFamily = Body, fontSize = 12.sp, color = Muted)
        }
        copiaAtrio?.let { aj ->
            val filas = remember(aj) { CopiaAtrio.filas(aj) }
            Column(
                Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filas.forEach { fila ->
                    val marcada = seleccionadosCopia[fila.id] == true
                    Row(
                        Modifier.fillMaxWidth().clickable { seleccionadosCopia[fila.id] = !marcada }.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(fila.titulo, fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Charcoal)
                            Text(fila.valor, fontFamily = Body, fontSize = 12.sp, color = Muted)
                        }
                        Interruptor(marcada) { seleccionadosCopia[fila.id] = it }
                    }
                }
                BotonC(
                    texto = "Aplicar seleccionados",
                    flecha = "✓",
                    modifier = Modifier.fillMaxWidth(),
                    fondo = AcentoBloque,
                    letra = SobreBloque,
                ) {
                    val ids = seleccionadosCopia.filterValues { it }.keys.toSet()
                    if (ids.isNotEmpty()) {
                        CopiaAtrio.aplicar(ctx, aj, ids)
                        estadoCopia = "Aplicados ${ids.size} ajustes de Polaris."
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
