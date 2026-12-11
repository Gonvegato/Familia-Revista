package com.gonzalo.cian

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gonzalo.familia.Avisos
import com.gonzalo.familia.EstiloWidget
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.UltimoFallo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ajustes de Altair — calco editorial de Lyra (`marfil/PantEstilo.kt`) y Pulsar (`cobre/PantAjustes.kt`):
 * 4 pestañas limpias: Apariencia · Álbumes y Drive · Cuenta · Avanzado.
 */
@Composable
fun PantAjustes(
    onVolver: () -> Unit,
    onElegirCarpetaRaiz: () -> Unit,
    onAnadirCarpetaCache: () -> Unit,
    onExplorarDrive: () -> Unit,
) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var mostrarGaleriaWidgets by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Paper)) {
        // Cabecera editorial oscura idéntica al resto de apps hermanas
        Column(
            Modifier
                .fillMaxWidth()
                .background(BarraOscuraFondo)
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EnlaceRevista(
                texto = "← Altair",
                color = BarraOscuraTinta.copy(alpha = 0.85f),
                onClick = onVolver,
            )
            NombreConPunto("Ajustes", 46.sp, BarraOscuraTinta)
        }

        PestanasRevista(
            nombres = listOf("Apariencia", "Álbumes y Drive", "Cuenta", "Avanzado"),
            sel = tab,
        ) { tab = it }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            when (tab) {
                0 -> {
                    SeccionApariencia()
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Filete(1.dp, Line)
                        Spacer(Modifier.height(4.dp))
                        Antetitulo("WIDGETS DE INICIO")
                        Text(
                            "Previsualiza los 7 widgets de Altair con los 4 estilos de la familia y fíjalos directo a tu pantalla de inicio.",
                            fontFamily = Body, fontSize = 12.sp, color = Muted,
                        )
                        BotonEditorial("Abrir galería de widgets", flecha = "⊞", primario = false) {
                            mostrarGaleriaWidgets = true
                        }
                    }
                }
                1 -> SeccionAlbumesYDrive(
                    onElegirCarpetaRaiz = onElegirCarpetaRaiz,
                    onAnadirCarpetaCache = onAnadirCarpetaCache,
                    onExplorarDrive = onExplorarDrive,
                )
                2 -> SeccionCuenta()
                3 -> SeccionAvanzado()
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (mostrarGaleriaWidgets) {
        GaleriaWidgetsDialog(onCerrar = { mostrarGaleriaWidgets = false })
    }
}

@Composable
private fun SeccionAlbumesYDrive(
    onElegirCarpetaRaiz: () -> Unit,
    onAnadirCarpetaCache: () -> Unit,
    onExplorarDrive: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios

    val conectado = DriveAltair.disponible(ctx)
    val carpetaNombre = remember(cambios) { RepositorioAltair.carpetaRaizDriveNombre() }
    val autoSubida = remember(cambios) { RepositorioAltair.subidaAutomaticaActiva() }
    val carpetasCache = remember(cambios) { RepositorioAltair.carpetasCacheDrive() }
    val cacheAuto = remember(cambios) { RepositorioAltair.cacheMiniaturasAuto() }
    val formatoDef = remember(cambios) { RepositorioAltair.formatoDefecto() }
    val marcoDef = remember(cambios) { RepositorioAltair.marcoDefecto() }
    val pdfAlta = remember(cambios) { RepositorioAltair.pdfAltaCalidadDefecto() }
    val pdfDrive = remember(cambios) { RepositorioAltair.pdfGuardarDriveDefecto() }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Spacer(Modifier.height(6.dp))
        Antetitulo("GOOGLE DRIVE Y SUBIDA")

        Column(
            Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Etiqueta("CARPETA PARA SUBIR ÁLBUMES Y FOTOS", color = Acento)
            Text(
                carpetaNombre,
                fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Charcoal,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (!conectado) {
                Text(
                    "Conecta Google Drive una sola vez en Polaris → Ajustes → Nube para sincronizar todas tus apps.",
                    fontFamily = Body, fontSize = 12.sp, color = Muted,
                )
            } else {
                Spacer(Modifier.height(2.dp))
                MagLink("Elegir carpeta de subida", "CARPETA RAÍZ DE ALTAIR") { onElegirCarpetaRaiz() }
                MagLink("Explorar fotos en Drive", "VER Y PREVISUALIZAR") { onExplorarDrive() }
            }
        }

        Fila(
            titulo = "Subir fotos del móvil automáticamente",
            descripcion = "Las fotos de tu galería se copian a la carpeta del álbum en Google Drive.",
        ) {
            Interruptor(autoSubida) { RepositorioAltair.ponSubidaAutomatica(it) }
        }

        Filete(1.dp, Line, Modifier.padding(top = 6.dp))
        Antetitulo("CARPETAS CON CACHÉ DE MINIATURAS")
        Text(
            "Las carpetas que añadas aquí guardan en caché su listado y las miniaturas en este dispositivo para abrir tus fotos al instante.",
            fontFamily = Body, fontSize = 13.sp, lineHeight = 19.sp, color = Muted,
        )

        if (carpetasCache.isEmpty()) {
            Box(Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(14.dp)) {
                Text(
                    "Ninguna carpeta fijada todavía. Añade tu carpeta de viajes o fotos para acelerar la carga.",
                    fontFamily = Body, fontSize = 12.sp, color = Muted,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                carpetasCache.forEach { carpeta ->
                    Row(
                        Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(carpeta.nombre, fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Charcoal)
                            Text(carpeta.ruta, fontFamily = Body, fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        EnlaceRevista("Quitar") { RepositorioAltair.quitaCarpetaCacheDrive(carpeta.id) }
                    }
                }
            }
        }

        BotonC(
            texto = "Añadir carpeta de Drive al caché",
            flecha = "+",
            fondo = Charcoal,
            letra = Paper,
            enabled = conectado,
            onClick = onAnadirCarpetaCache,
        )

        Fila(
            titulo = "Actualizar miniaturas al abrir Altair",
            descripcion = "Refresca en segundo plano las carpetas seleccionadas cuando haya red.",
        ) {
            Interruptor(cacheAuto) { RepositorioAltair.ponCacheMiniaturasAuto(it) }
        }

        BotonEditorial(
            texto = if (CacheMiniaturasDrive.sincronizando) CacheMiniaturasDrive.estadoTexto.ifBlank { "Sincronizando…" } else "Sincronizar miniaturas ahora",
            flecha = "↻",
            primario = false,
            habilitado = conectado && !CacheMiniaturasDrive.sincronizando,
        ) {
            scope.launch { CacheMiniaturasDrive.sincronizarCarpetasElegidas(ctx) }
        }
        if (CacheMiniaturasDrive.estadoTexto.isNotBlank()) {
            Text(CacheMiniaturasDrive.estadoTexto, fontFamily = Body, fontSize = 12.sp, color = Acento)
        }

        Filete(1.dp, Line, Modifier.padding(top = 6.dp))
        Antetitulo("ÁLBUMES Y EXPORTACIÓN PDF")

        val formatos = FormatoAlbum.entries
        MagChoice(
            options = formatos.map { it.etiquetaCorta },
            selected = formatos.indexOf(formatoDef).coerceAtLeast(0),
            label = "Formato por defecto al crear álbum",
        ) { i -> RepositorioAltair.ponFormatoDefecto(formatos[i]) }

        val marcos = MarcoFoto.entries
        MagChoice(
            options = marcos.map { it.nombre },
            selected = marcos.indexOf(marcoDef).coerceAtLeast(0),
            label = "Marco por defecto de las fotos",
        ) { i -> RepositorioAltair.ponMarcoDefecto(marcos[i]) }

        Fila(
            titulo = "PDF en alta calidad (300 ppp)",
            descripcion = "Listo para imprimir en papel sin pérdida de detalle.",
        ) {
            Interruptor(pdfAlta) { RepositorioAltair.ponPdfAltaCalidadDefecto(it) }
        }

        Fila(
            titulo = "Subir copia del PDF a Google Drive",
            descripcion = "Guarda el PDF generado en la subcarpeta PDFs del álbum.",
        ) {
            Interruptor(pdfDrive) { RepositorioAltair.ponPdfGuardarDriveDefecto(it) }
        }
    }
}

@Composable
private fun SeccionCuenta() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios

    val dentro = remember(cambios) { LaFamilia.familia.sesion.dentro }
    val usuarioActual = remember(cambios) { LaFamilia.familia.sesion.usuario }
    val parejaVer = ParejaAltair.version
    val parejaUid = remember(parejaVer) { ParejaAltair.uid }
    val parejaUser = remember(parejaVer) { ParejaAltair.usuario }

    var usuario by remember { mutableStateOf("") }
    var contrasena by remember { mutableStateOf("") }
    var mensajeCuenta by remember { mutableStateOf("") }
    var entrando by remember { mutableStateOf(false) }

    var parejaInput by remember { mutableStateOf("") }
    var parejaEstado by remember { mutableStateOf("") }
    var vinculandoPareja by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(6.dp))
        if (dentro) {
            Antetitulo("SESIÓN INICIADA")
            Column(
                Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Etiqueta("CUENTA DE LA FAMILIA", color = Acento)
                Text(usuarioActual.ifBlank { "Familia" }, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Charcoal)
                Text(
                    LaFamilia.estado.ifBlank { "Sincronización completa activa en Altair y todas las apps hermanas." },
                    fontFamily = Body, fontSize = 13.sp, color = Muted,
                )
            }
            BotonC(
                texto = "Sincronizar ahora",
                flecha = "↻",
                fondo = Charcoal,
                letra = Paper,
            ) {
                scope.launch(Dispatchers.IO) {
                    runCatching { LaFamilia.sincronizaYa() }
                    runCatching { ParejaAltair.refrescar(ctx) }
                }
            }
            BotonSuave("Salir de la cuenta", peligro = true) {
                LaFamilia.salir()
            }
            Text(
                LaFamilia.avisoSalir("Altair"),
                fontFamily = Body, fontSize = 12.sp, color = Muted,
            )

            Filete(1.dp, Line, Modifier.padding(top = 6.dp))
            Antetitulo("ÁLBUMES EN PAREJA (SOLO LECTURA)")
            if (parejaUid.isNotBlank()) {
                val albsPareja = remember(cambios, parejaVer) { ParejaAltair.albumesPareja() }
                Column(
                    Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Etiqueta("PAREJA VINCULADA", color = Acento)
                    Text(parejaUser.ifBlank { parejaUid.take(10) }, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Charcoal)
                    Text(
                        "${albsPareja.size} álbumes suyos visibles en tu Portada en modo lectura.",
                        fontFamily = Body, fontSize = 12.sp, color = Muted,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BotonEditorial("Actualizar", flecha = "↻", primario = false, modifier = Modifier.weight(1f)) {
                        scope.launch {
                            vinculandoPareja = true
                            runCatching { ParejaAltair.refrescar(ctx) }
                            vinculandoPareja = false
                        }
                    }
                    BotonSuave("Desvincular", modifier = Modifier.weight(1f), peligro = true) {
                        scope.launch { ParejaAltair.desvincular(ctx) }
                    }
                }
            } else {
                Text(
                    "Si ya vinculaste a tu pareja en Polaris aparecerá automáticamente aquí, o introduce su usuario de La Familia:",
                    fontFamily = Body, fontSize = 12.sp, color = Muted,
                )
                CampoRevista("Usuario de tu pareja", parejaInput, "Su usuario de La Familia") { parejaInput = it }
                BotonEditorial(
                    texto = if (vinculandoPareja) "Buscando pareja…" else "Ver álbumes de mi pareja",
                    flecha = "→",
                    primario = false,
                    habilitado = !vinculandoPareja && parejaInput.isNotBlank(),
                ) {
                    scope.launch {
                        vinculandoPareja = true
                        parejaEstado = ""
                        runCatching { ParejaAltair.vincularPorUsuario(ctx, parejaInput) }
                            .onSuccess {
                                parejaInput = ""
                                parejaEstado = "Vinculado con $it. Si tiene álbumes aparecerán en Portada."
                            }
                            .onFailure {
                                parejaEstado = it.message ?: "No se pudo vincular"
                            }
                        vinculandoPareja = false
                    }
                }
            }
            if (parejaEstado.isNotBlank()) {
                Text(parejaEstado, fontFamily = Body, fontSize = 12.sp, color = if (parejaEstado.startsWith("Vinculado")) Acento else Peligro)
            }
        } else {
            Antetitulo("CUENTA DE LA FAMILIA")
            Text(
                "Si ya iniciaste sesión en Polaris u otra app de La Familia, Altair entra automáticamente. También puedes entrar aquí:",
                fontFamily = Body, fontSize = 13.sp, lineHeight = 19.sp, color = Muted,
            )
            CampoRevista("Usuario", usuario, "Nombre de usuario") { usuario = it }
            CampoRevista("Contraseña", contrasena, "••••••••", secreto = true) { contrasena = it }
            BotonC(
                texto = if (entrando) "Entrando…" else "Entrar en la cuenta",
                flecha = "→",
                fondo = AcentoBloque,
                letra = SobreBloque,
                enabled = !entrando && usuario.isNotBlank() && contrasena.isNotBlank(),
            ) {
                scope.launch {
                    entrando = true
                    mensajeCuenta = ""
                    runCatching { withContext(Dispatchers.IO) { LaFamilia.entrar(usuario.trim(), contrasena) } }
                        .onFailure { mensajeCuenta = it.message ?: "No se pudo entrar en la cuenta" }
                    entrando = false
                }
            }
            if (mensajeCuenta.isNotBlank()) {
                Text(mensajeCuenta, fontFamily = Body, fontSize = 12.sp, color = Peligro)
            }
        }

        Filete(1.dp, Line, Modifier.padding(top = 8.dp))
        Antetitulo("APPS DE LA FAMILIA")
        Hermanas.TODAS.forEach { (nombre, paquete) ->
            val instalada = remember(paquete) { Hermanas.instalada(ctx, paquete) }
            MagLink(
                text = nombre,
                sub = if (instalada) "ABRIR APP HERMANA" else "NO INSTALADA EN ESTE MÓVIL",
                accent = instalada && nombre == "Polaris",
            ) {
                if (instalada) Hermanas.abre(ctx, paquete)
            }
        }
    }
}

@Composable
private fun SeccionAvanzado() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios
    val versionCache = CacheMiniaturasDrive.version
    val offVer = OfflineAltair.version
    var statsCache by remember(versionCache) { mutableStateOf(CacheMiniaturasDrive.estadisticas(ctx)) }
    val statsOffline = remember(offVer) { OfflineAltair.estadisticas(ctx) }
    val offlineAlbumCount = remember(offVer) { OfflineAltair.albumesOffline(ctx).size }
    val archivadosCount = remember(cambios) { RepositorioAltair.albumesArchivados().size }
    val versionNombre = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() }
            .getOrDefault("0.6.0").ifBlank { "0.6.0" }
    }

    LaunchedEffect(Unit) {
        Actualizador.cargarEstado(ctx)
        statsCache = CacheMiniaturasDrive.estadisticas(ctx)
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Spacer(Modifier.height(6.dp))
        UltimoFallo("Altair", Charcoal, Muted, Body) {
            Antetitulo("ÚLTIMO ERROR REGISTRADO")
        }

        Antetitulo("ACTUALIZACIONES")
        Text(
            "Busca nuevas versiones de Altair en tu carpeta Drive/versiones (Altair-x.y.z.apk).",
            fontFamily = Body, fontSize = 13.sp, color = Muted,
        )
        BotonC(
            texto = "Buscar actualización en Drive",
            flecha = "↻",
            fondo = Charcoal,
            letra = Paper,
        ) {
            scope.launch { Actualizador.comprobar(ctx) }
        }
        if (Actualizador.estado.isNotBlank()) {
            Text(Actualizador.estado, fontFamily = Body, fontSize = 12.sp, color = Muted)
        }
        Actualizador.nueva?.let { n ->
            BotonC(
                texto = "Instalar ${n.nombre}",
                flecha = "↓",
                fondo = AcentoBloque,
                letra = SobreBloque,
            ) {
                Actualizador.instalarAhora(ctx)
            }
        }

        Filete(1.dp, Line, Modifier.padding(top = 6.dp))
        Antetitulo("CACHÉ, OFFLINE Y ARCHIVO")
        val (cuenta, bytes) = statsCache
        val textoTamano = when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024} KB"
            else -> "%.1f MB".format(bytes / (1024f * 1024f))
        }
        val (offCuenta, offBytes) = statsOffline
        val offTamano = when {
            offBytes < 1024L -> "$offBytes B"
            offBytes < 1024L * 1024L -> "${offBytes / 1024} KB"
            else -> "%.1f MB".format(offBytes / (1024f * 1024f))
        }
        MagFact("Miniaturas cacheadas", "$cuenta archivos · $textoTamano")
        MagFact("Sin conexión (HD)", "$offlineAlbumCount álbumes · $offCuenta fotos · $offTamano")
        MagFact("Álbumes archivados", "$archivadosCount")
        BotonSuave("Vaciar caché de miniaturas", peligro = true) {
            CacheMiniaturasDrive.vaciar(ctx)
            statsCache = CacheMiniaturasDrive.estadisticas(ctx)
        }

        Filete(1.dp, Line, Modifier.padding(top = 6.dp))
        Text(
            "Altair · Versión $versionNombre · La Familia",
            fontFamily = Body, fontSize = 12.sp, color = Muted,
        )
    }
}

@Composable
private fun GaleriaWidgetsDialog(onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    var estiloSel by remember { mutableStateOf(EstiloWidget.COMO_AHORA) }
    var previewNoche by remember { mutableStateOf(Modo.oscuro) }

    val fichas = remember {
        listOf(
            Triple(WTipo.SOLO_FOTO, "Solo foto", "Una foto protagonista a sangre o enmarcada"),
            Triple(WTipo.FOTOS_ALBUM, "Fotos del álbum", "Explora las fotos de dentro de tu álbum"),
            Triple(WTipo.PORTADA, "Portada de álbum", "Paspartú editorial, título y páginas"),
            Triple(WTipo.ESTANTERIA, "Estantería", "Tus últimos álbumes lado a lado"),
            Triple(WTipo.RECUERDO, "Recuerdo del día", "Redescubre una foto al día"),
            Triple(WTipo.MARCA, "Marca transparente", "Logotipo tipográfico sin fondo"),
            Triple(WTipo.MARCA_PAPEL, "Marca en papel", "Pastilla de marca con fecha y contador"),
        )
    }

    Dialog(
        onDismissRequest = onCerrar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(Paper)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(BarraOscuraFondo)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EnlaceRevista("← Ajustes", color = BarraOscuraTinta.copy(alpha = 0.85f), onClick = onCerrar)
                NombreConPunto("Widgets", 26.sp, BarraOscuraTinta)
                EnlaceRevista(
                    texto = if (previewNoche) "Modo claro" else "Modo noche",
                    color = BarraOscuraAcento,
                ) { previewNoche = !previewNoche }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Crudo)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EstiloWidget.entries.forEach { est ->
                    val act = estiloSel == est
                    Box(
                        Modifier
                            .background(if (act) AcentoBloque else Paper)
                            .border(1.dp, if (act) AcentoBloque else Line)
                            .clickable { estiloSel = est }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            est.nombre,
                            fontFamily = Body, fontWeight = FontWeight.Bold, fontSize = 11.sp,
                            color = if (act) SobreBloque else Charcoal,
                        )
                    }
                }
            }
            Filete(1.dp, Line)

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                fichas.forEach { (tipo, titulo, desc) ->
                    val previa by produceState<com.gonzalo.familia.PreviasWidget?>(null, tipo) {
                        value = runCatching { Widgets.previaParaTipo(ctx, tipo) }.getOrNull()
                    }
                    val estiloReal = remember(estiloSel, previa) {
                        val p = previa
                        if (p != null && p.transparente && estiloSel !in p.estilos) EstiloWidget.COMO_AHORA else estiloSel
                    }
                    val bmp = remember(previa, estiloReal, previewNoche) {
                        previa?.dibujo?.invoke(estiloReal, previewNoche)
                    }
                    Column(
                        Modifier.fillMaxWidth().background(Crudo).border(1.dp, Line).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(titulo, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Charcoal)
                                Text(desc, fontFamily = Body, fontSize = 12.sp, color = Muted)
                            }
                            Text(
                                "+ AÑADIR",
                                fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 11.sp,
                                letterSpacing = 0.8.sp, color = SobreAcento,
                                modifier = Modifier
                                    .background(Acento)
                                    .clickable {
                                        val mgr = AppWidgetManager.getInstance(ctx)
                                        val provider = ComponentName(ctx, Widgets.claseDe(tipo))
                                        if (mgr.isRequestPinAppWidgetSupported) {
                                            mgr.requestPinAppWidget(provider, null, null)
                                        } else {
                                            Avisos.di("Mantén pulsado el escritorio para añadir el widget")
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                        if (bmp != null) {
                            val ratio = (previa?.ancho ?: 240f) / (previa?.alto ?: 160f).coerceAtLeast(1f)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .background(if (previewNoche) Color(0xFF101815) else Sand)
                                    .padding(14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = titulo,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth(if (ratio < 1.3f) 0.72f else 1f)
                                        .aspectRatio(ratio.coerceIn(0.6f, 4.5f)),
                                )
                            }
                        } else {
                            Box(Modifier.fillMaxWidth().height(90.dp).background(Sand), contentAlignment = Alignment.Center) {
                                Text("Preparando vista previa…", fontFamily = Body, fontSize = 12.sp, color = Muted)
                            }
                        }
                    }
                }
            }
        }
    }
}
