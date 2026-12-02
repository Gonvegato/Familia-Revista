package com.gonzalo.hiedra

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val VERSION = "0.11.2"

private fun aliasInicio(c: Context) = ComponentName(c, "com.gonzalo.hiedra.InicioAlias")
private fun esInicio(c: Context) = c.packageManager.getComponentEnabledSetting(aliasInicio(c)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

/** «Ajustes»: Apariencia (modo, acento, tamaño, estilo), Portadas, Pantalla de inicio y copias. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantEstilo(alVolver: () -> Unit, alSistemas: () -> Unit = {}, pestanaInicial: Int = 0) {
    val ctx = LocalContext.current
    var inicio by remember { mutableStateOf(esInicio(ctx)) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    fun cambia(f: () -> Unit) { f(); Skin.guardar(ctx) }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) mensaje = runCatching { ctx.contentResolver.openOutputStream(u)!!.use { it.write(Biblioteca.aTexto().toByteArray()) }; "Copia guardada" }.getOrElse { "No se pudo guardar la copia" }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) mensaje = runCatching { Biblioteca.leer(ctx.contentResolver.openInputStream(u)!!.use { it.readBytes().decodeToString() }, reemplazar = false); Biblioteca.guardar(); "Copia importada" }.getOrElse { "Ese archivo no es una copia de Orion" }
    }
    var pestana by rememberSaveable { mutableIntStateOf(pestanaInicial) }
    Column(Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        // Dirección C: la cabecera en un bloque de tinta con «AJUSTES.» en grotesca y las pestañas en bloques
        Column(Modifier.fillMaxWidth().background(Charcoal).statusBarsPadding().padding(horizontal = 20.dp).padding(bottom = 14.dp)) {
            EnlaceRevista("← Orion", Modifier.padding(top = 6.dp), color = Paper.copy(alpha = 0.75f)) { alVolver() }
            NombreConPunto("Ajustes", 52.sp, Paper, Modifier.padding(top = 2.dp))
        }
        PestanasRevista(listOf("Apariencia", "Juegos", "Cuenta", "Avanzado"), pestana) { pestana = it }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))

        when (pestana) {
            0 -> SeccionApariencia()
            1 -> {
                Antetitulo("Reto del año", Modifier.padding(bottom = 4.dp))
                var reto by remember { mutableIntStateOf(RetoJuegos.meta(ctx)) }
                val retos = remember { (listOf(0, 6, 12, 20, 24, 30, 40, 52) + RetoJuegos.meta(ctx)).distinct().sorted() }
                MagChoice(retos.map { if (it == 0) "Sin reto" else "$it" }, retos.indexOf(reto).coerceAtLeast(0), "Juegos terminados al año") { i -> reto = retos[i]; RetoJuegos.poner(ctx, reto) }
                Text("Cuentan los que pasas a «Pasados» este año. Sale en la portada (cómo vas) y viaja con tu cuenta a tus otros Orion.", color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 6.dp))
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Sistemas", Modifier.padding(bottom = 4.dp))
                MagLink("Sistemas y emuladores", "Las ${Nucleos.principales.size} consolas que juega Orion, el emulador de cada una, sus BIOS y las carpetas de ROMs", onClick = alSistemas)
                Spacer(Modifier.height(26.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Portadas", Modifier.padding(bottom = 4.dp))
                Fila("Portadas automáticas", "Busca la caja de cada ROM en thumbnails.libretro.com (se envía el nombre del archivo). Si lo desactivas no sale nada a internet. Polaris enseña esa misma caja mientras no pongas otra portada.") {
                    Interruptor(Ajustes.portadasLibretro) { Ajustes.portadasLibretro = it; Ajustes.guardar(ctx) }
                }
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Tiempo de juego", Modifier.padding(bottom = 4.dp))
                var uso by remember { mutableStateOf(Uso.permitido(ctx)) }
                val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                DisposableEffect(owner) {
                    val ob = androidx.lifecycle.LifecycleEventObserver { _, ev -> if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) uso = Uso.permitido(ctx) }
                    owner.lifecycle.addObserver(ob); onDispose { owner.lifecycle.removeObserver(ob) }
                }
                MagLink(if (uso) "Tiempo exacto: activado" else "Tiempo exacto: dar permiso",
                    if (uso) "Orion mira cuánto estuvo delante el emulador o el juego (permiso «acceso al uso» de Android). Lo demás no se mira. Al dejar de jugar, las horas se apuntan y suben solas, aunque no vuelvas a Orion." else "Sin él, se cuenta todo el rato desde que abres el juego hasta que vuelves a Orion (como mucho 12 horas). Con el permiso «acceso al uso» de Android se cuenta solo lo que el emulador o el juego estuvo delante.") { Uso.pedir(ctx) }
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Cocoon", Modifier.padding(bottom = 4.dp))
                SeccionCocoon(uso)
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Pantalla de inicio", Modifier.padding(bottom = 4.dp))
                Fila("Usar Orion como launcher", if (inicio) "Orion ya puede elegirse como pantalla de inicio del móvil." else "Permite elegir Orion como pantalla de inicio (Android te lo pregunta).") {
                    Interruptor(inicio) { on ->
                        ctx.packageManager.setComponentEnabledSetting(aliasInicio(ctx), if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
                        inicio = on
                        if (on) runCatching { ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Tu PC", Modifier.padding(bottom = 4.dp))
                var galeria by remember { mutableStateOf(Suite.aGaleria()) }
                Fila("Capturas del PC en la galería", "Las capturas que pides al PC se guardan también en Imágenes/Orion (si no, solo dentro de la app).") {
                    Interruptor(galeria) { galeria = it; Suite.ponAGaleria(it) }
                }
            }
            2 -> {
                Antetitulo("Cuenta de Polaris", Modifier.padding(bottom = 4.dp))
                SeccionCuenta()
                Filete(1.dp, Line)
                SeccionImportarCarmesi()
                Filete(1.dp, Line)
                SeccionImportarAtrio()
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Servicios", Modifier.padding(bottom = 4.dp))
                SeccionServicios()
            }
            else -> {
                com.gonzalo.familia.UltimoFallo("Orion", Charcoal, Muted, Body) { Antetitulo("Último fallo", Modifier.padding(bottom = 4.dp)) }
                Antetitulo("kDrive y actualizaciones", Modifier.padding(bottom = 4.dp))
                SeccionActualizaciones()
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Copias", Modifier.padding(bottom = 4.dp))
                MagLink("Guardar copia de la biblioteca", "Un archivo con tus juegos y carpetas (no incluye las ROMs)") { exportar.launch("hiedra-biblioteca.json") }
                Filete(1.dp, Line)
                MagLink("Importar copia", "Suma los juegos de una copia a los que ya tienes") { importar.launch(arrayOf("application/json", "*/*")) }
                mensaje?.let { Text(it, color = Acento, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }

        Spacer(Modifier.height(26.dp))
        Filete(3.dp)
        Spacer(Modifier.height(10.dp))
        Etiqueta("Orion $VERSION")
        Text("Orion es hermana de Polaris, Lyra y Nova. Los comandos para abrir emuladores salen de ES-DE Frontend (licencia MIT, © Northwestern Software AB, Leon Styhre y Alec Lofquist). Las portadas, de libretro. El jugador interno usa LibretroDroid y RadialGamePad (GPL-3.0, Filippo Scognamiglio) y los núcleos de libretro (mGBA, Gambatte, FCEUmm, Snes9x, Genesis Plus GX, Beetle, Handy, Stella, ProSystem, FinalBurn Neo, Mupen64Plus-Next, PCSX ReARMed, PPSSPP y melonDS, cada uno con su licencia), que no van dentro de la app: se descargan del buildbot de libretro, como en RetroArch. Las consolas y sus mandos son los de Lemuroid. Por eso Orion es software libre (GPL-3.0).", color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(30.dp))
        }
    }
}


/** Una casilla de texto con el estilo de la revista: etiqueta en versalitas, texto en cursiva sobre un filete. */
@Composable
fun CampoRevista(etiqueta: String, valor: String, pista: String, secreto: Boolean = false, alCambiar: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text(etiqueta.uppercase(), color = Muted, fontFamily = Body, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.width(96.dp).padding(bottom = 3.dp))
            Box(Modifier.weight(1f)) {
                if (valor.isEmpty()) Text(pista, color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 18.sp)
                BasicTextField(valor, alCambiar, singleLine = true, textStyle = TextStyle(color = Charcoal, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 18.sp),
                    cursorBrush = SolidColor(Acento), visualTransformation = if (secreto) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (secreto) KeyboardType.Password else KeyboardType.Text, autoCorrect = false), modifier = Modifier.fillMaxWidth())
            }
        }
        Filete(2.dp)
    }
}

/** «Cuenta de Atrio»: entrar con tu usuario y contraseña de Atrio, ver cómo va la sincronización, sincronizar ahora o salir. */
@Composable
private fun SeccionCuenta() {
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    var usuario by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    if (!Cuenta.vinculada) {
        Text("Entra con la misma cuenta que usas en Polaris y tus juegos, horas, notas y diseños de ficha se sincronizan entre tus Orions. Las ROMs, los guardados y las portadas van por tu kDrive (se conecta en «Avanzado»).",
            color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
        CampoRevista("Usuario", usuario, "tu usuario de Polaris") { usuario = it }
        CampoRevista("Contraseña", clave, "••••••••", secreto = true) { clave = it }
        MagLink(if (ocupado) "Entrando…" else "Vincular cuenta", "Se guarda un pase de acceso, no tu contraseña") {
            if (!ocupado) {
                ocupado = true; aviso = null
                ambito.launch {
                    aviso = try { Cuenta.entrar(ctx, usuario, clave); clave = ""; SincroP.sincronizar(ctx, desdeCero = true); SincroP.escuchar(ctx); null }
                    catch (e: Cuenta.Fail) { e.message } catch (e: Exception) { "No se pudo entrar: ${e.message ?: "sin conexión"}" }
                    ocupado = false
                }
            }
        }
    } else {
        Etiqueta("Vinculada a", Modifier.padding(top = 8.dp))
        Text(Cuenta.usuario, color = Charcoal, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 22.sp)
        val cuando = SincroP.ultima.takeIf { it > 0 }?.let { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(it)) }
        Text(listOf(SincroP.estado.ifBlank { "Sin sincronizar todavía" }, cuando?.let { "última vez $it" }).filterNotNull().joinToString(" · "),
            color = Muted, fontFamily = Body, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(6.dp))
        MagLink(if (ocupado) "Sincronizando…" else "Sincronizar ahora", "Baja lo de tus otros Orions y sube lo de este") {
            if (!ocupado) { ocupado = true; ambito.launch { SincroP.sincronizar(ctx, desdeCero = true); ocupado = false } }
        }
        Filete(1.dp, Line)
        // (dos toques: salir vacía lo de la cuenta en esta app; y el texto dice lo que pasa de verdad, con lo que haya sin subir)
        var seguroSalir by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(seguroSalir) { if (seguroSalir) { kotlinx.coroutines.delay(5_000); seguroSalir = false } }
        MagLink(if (seguroSalir) "Toca otra vez para salir" else "Salir de la cuenta", com.gonzalo.familia.LaFamilia.avisoSalir("Orion")) {
            if (!seguroSalir) seguroSalir = true else { seguroSalir = false; SincroP.parar(); Cuenta.salir() }
        }
    }
    aviso?.let { Text(it, color = Acento, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
}


/** «Actualizaciones»: Hiedra se actualiza sola desde la carpeta «versiones» de tu kDrive (la de Atrio), con tu token de kDrive. */
@Composable
private fun SeccionActualizaciones() {
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    var conectado by remember { mutableStateOf(KDrive.on(ctx)) }
    var token by remember { mutableStateOf("") }
    var unidad by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var auto by remember { mutableStateOf(Actualizador.activo(ctx)) }
    var sobre by remember { mutableStateOf(Actualizador.puedeReabrirSola(ctx)) }
    val estado = Actualizador.estado.ifBlank { Actualizador.estadoGuardado(ctx) }
    DisposableEffect(Unit) {
        val owner = androidx.lifecycle.ProcessLifecycleOwner.get()
        val ob = androidx.lifecycle.LifecycleEventObserver { _, ev -> if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) sobre = Actualizador.puedeReabrirSola(ctx) }
        owner.lifecycle.addObserver(ob); onDispose { owner.lifecycle.removeObserver(ob) }
    }
    Fila("Actualizar sola", "Mira la carpeta «versiones» de tu nube (Orion-<versión>.apk) y se instala sin preguntar cuando no la usas.") {
        Interruptor(auto) { auto = it; Actualizador.ponActivo(ctx, it) }
    }
    // Android 13 o más: sin el permiso de avisos, «tienes una versión nueva» y «se ha actualizado, toca para abrirla» no se ven nunca
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        var avisos by remember { mutableStateOf(ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
        val pedirAvisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { avisos = it }
        if (!avisos) MagLink("Avisos de actualización: dar permiso", "Para avisarte cuando hay una versión nueva que Android no deja instalar sola, y para volver a abrir Orion al terminar de actualizarla.") { pedirAvisos.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
    }
    if (conectado) {
        var solas by remember { mutableStateOf(NubeP.romsSolas(ctx)) }
        Fila("Subir mis ROMs a mi nube", "Solas y solo con wifi, en cuanto las añades, para tenerlas en tus otros móviles junto a sus guardados. Van a tu nube (${KDrive.nombreNube(ctx)}), no a ningún sitio público.") {
            Interruptor(solas) { solas = it; NubeP.ponRomsSolas(ctx, it); if (it) SubirRomsWorker.programar(ctx) }
        }
        // En este móvil, las que subiste desde otro
        var faltan by remember { mutableStateOf<Int?>(null) }
        var pedido by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { faltan = withContext(Dispatchers.IO) { runCatching { NubeP.romsQueFaltan().size }.getOrNull() } }
        val carpetaRoms = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
            if (u != null) {
                Escaneo.recordar(ctx, u)
                if (Biblioteca.carpetas.none { it.uri == u.toString() }) { Biblioteca.carpetas.add(Carpeta(u.toString(), androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx, u)?.name ?: "ROMs")); Biblioteca.guardar() }
                if (NubeP.carpetaBajadas(ctx) != null) { BajarRomsWorker.programar(ctx); pedido = true }
            }
        }
        val n = faltan
        if (n != null && n > 0) MagLink(if (pedido) "Bajando ${if (n == 1) "la ROM que falta" else "las $n ROMs que faltan"} (con wifi)…" else "Bajar ${if (n == 1) "la ROM que falta" else "las $n ROMs que faltan"} en este móvil",
            "Las que tienes en tu nube y aquí no. A tu carpeta de ROMs, cada una en la de su sistema; solo con wifi, y sigue sola aunque cierres Orion.") {
            if (!pedido) { if (NubeP.carpetaBajadas(ctx) != null) { BajarRomsWorker.programar(ctx); pedido = true } else carpetaRoms.launch(null) }
        }
    }
    if (!conectado) {
        Text("Tu nube (Google Drive o kDrive) es de tu cuenta: se configura una vez en Polaris (Ajustes → Avanzado → Tu nube) y la tienen todas las apps. Si aún usas kDrive, puedes pegar el token aquí.", color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
        CampoRevista("Token", token, "token de kDrive", secreto = true) { token = it }
        CampoRevista("kDrive", unidad, "número o dirección") { unidad = it }
        MagLink(if (ocupado) "Comprobando…" else "Conectar", "Comprueba el token y busca tu «Mi carpeta»") {
            if (!ocupado) {
                ocupado = true; aviso = null
                ambito.launch {
                    aviso = try { KDrive.save(ctx, token, unidad); KDrive.test(ctx); KDrive.confirma(ctx); conectado = true; token = ""; SubirRomsWorker.programar(ctx); withContext(Dispatchers.IO) { runCatching { Actualizador.comprueba(ctx, manual = true) } }; null }
                    catch (e: Exception) { KDrive.descarta(ctx); e.message ?: "No se pudo conectar" }
                    ocupado = false
                }
            }
        }
    } else {
        val vers = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
        Text("Versión instalada: $vers · nube: ${KDrive.nombreNube(ctx)}" + if (estado.isNotBlank()) " · última comprobación: $estado" else "", color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
        // Actualizar ya: mira, baja y instala sin esperar a que cierres la app (para cuando lo automático falla)
        MagLink(if (ocupado) "Actualizando…" else "Actualizar ahora", "Busca la última versión en ${KDrive.nombreNube(ctx)} y la instala ahora", accent = true) {
            if (!ocupado) { ocupado = true; aviso = null; ambito.launch { aviso = withContext(Dispatchers.IO) { Actualizador.actualizarAhora(ctx) }; ocupado = false } }
        }
        Filete(1.dp, Line)
        MagLink("Solo comprobar") {
            if (!ocupado) { ocupado = true; ambito.launch { withContext(Dispatchers.IO) { Actualizador.comprueba(ctx, manual = true) }; ocupado = false } }
        }
        Filete(1.dp, Line)
        MagLink(if (sobre) "Tras actualizar, Orion se vuelve a abrir sola" else "Permitir que se reabra sola tras actualizar", if (sobre) null else "Hace falta el permiso «Mostrar sobre otras apps»; si no, te avisa para abrirla") {
            if (!sobre) runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))) }
        }
        Filete(1.dp, Line)
        Text("Para cambiar o quitar el token: Polaris → Ajustes → Avanzado → Tu nube (vale para las cuatro apps).", color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
    }
    aviso?.let { Text(it, color = Acento, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
}

/** Si hay una versión nueva ya bajada que Android no deja instalar en silencio, se pregunta (o se lleva al ajuste de «instalar apps»). */
@Composable
fun AvisoActualizacion() {
    val ctx = LocalContext.current
    val n = Actualizador.nueva?.takeIf { !it.silenciosa } ?: return
    var luego by remember(n.nombre) { mutableStateOf(false) }
    if (luego) return
    AlertDialog(
        onDismissRequest = { luego = true }, containerColor = Paper, shape = esquina(4.dp),
        title = { Text("Orion tiene una versión nueva", color = Charcoal, fontFamily = Display, fontWeight = FontWeight.Bold) },
        text = { Text(if (Actualizador.faltaPermiso) "Hay una versión nueva en tu kDrive. Para instalarla, Android tiene que dejar a Orion instalar apps: te llevo a ese ajuste." else "Hay una versión nueva en tu kDrive, ya descargada. Android te pedirá confirmar la instalación.", color = Muted, fontFamily = Body) },
        confirmButton = { TextButton({
            if (Actualizador.faltaPermiso) { Actualizador.faltaPermiso = false; ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${ctx.packageName}"))) }
            else runCatching { Actualizador.instala(ctx, n) }.onFailure { Lanzar.aviso(ctx, "No se pudo instalar: ${it.message}") }
        }) { Text(if (Actualizador.faltaPermiso) "PERMITIR" else "ACTUALIZAR AHORA", color = Acento, fontFamily = Body, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp) } },
        dismissButton = { TextButton({ luego = true }) { Text("LUEGO", color = Charcoal, fontFamily = Body, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp) } }
    )
}

/** Seguimiento silencioso de Cocoon: carpeta Cocoon/, sincronización en segundo plano, alias de apps (Banana Native…) e historial. */
@Composable
private fun SeccionCocoon(usoPermitido: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var uri by remember { mutableStateOf(Cocoon.carpetaUri(ctx)) }
    var nombre by remember { mutableStateOf(Cocoon.carpetaNombre(ctx)) }
    var activo by remember { mutableStateOf(Cocoon.activoCarpeta(ctx)) }
    var resumen by remember { mutableStateOf(Cocoon.ultimoResumen(ctx)) }
    var aliases by remember { mutableStateOf(Cocoon.aliases(ctx)) }
    var ocupado by remember { mutableStateOf(false) }
    var editandoAlias by remember { mutableStateOf<Cocoon.AliasApp?>(null) }
    var anadiendoAlias by remember { mutableStateOf(false) }

    fun refrescarEstado() {
        uri = Cocoon.carpetaUri(ctx)
        nombre = Cocoon.carpetaNombre(ctx)
        activo = Cocoon.activoCarpeta(ctx)
        resumen = Cocoon.ultimoResumen(ctx)
        aliases = Cocoon.aliases(ctx)
    }

    val elegirCarpeta = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val nom = runCatching {
                android.provider.DocumentsContract.getTreeDocumentId(u).substringAfterLast('/').substringAfterLast(':')
            }.getOrDefault("Cocoon").ifBlank { "Cocoon" }
            Cocoon.vincularCarpeta(ctx, u, nom)
            refrescarEstado()
            if (usoPermitido) {
                ocupado = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { Cocoon.sincronizar(ctx) }
                    resumen = r.mensaje
                    ocupado = false
                }
            } else {
                resumen = "Carpeta vinculada. Activa «Tiempo exacto» arriba para contar las horas."
            }
        }
    }

    val importarHist = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            ocupado = true
            scope.launch {
                val r = withContext(Dispatchers.IO) { Cocoon.importarHistorial(ctx, u) }
                resumen = r.mensaje
                ocupado = false
            }
        }
    }

    if (uri.isBlank()) {
        MagLink(
            "Vincular carpeta de Cocoon",
            "Elige tu carpeta Cocoon/ (la que contiene launch_debug.log). Orion detectará en segundo plano lo que juegas en Cocoon y lo subirá a Polaris sin que tengas que abrir Orion."
        ) { elegirCarpeta.launch(null) }
    } else {
        Fila(
            "Detectar juegos de Cocoon",
            if (activo) "Activo sobre la carpeta «$nombre». Se sincroniza cada hora en segundo plano y al abrir Orion."
            else "Pausado (carpeta «$nombre»)."
        ) {
            Interruptor(activo) { on ->
                Cocoon.ponerActivo(ctx, on)
                activo = Cocoon.activoCarpeta(ctx)
            }
        }
        if (!usoPermitido) {
            Filete(1.dp, Line)
            MagLink("Falta el permiso de tiempo exacto", "Toca aquí para dar permiso de «acceso al uso» y que Orion pueda contar los minutos jugados en Cocoon.") {
                Uso.pedir(ctx)
            }
        }
        Filete(1.dp, Line)
        MagLink(
            if (ocupado) "Sincronizando con Cocoon…" else "Sincronizar ahora",
            resumen.ifBlank { "Lee Cocoon/launch_debug.log y actualiza tu biblioteca y Polaris" }
        ) {
            if (!ocupado) {
                ocupado = true
                scope.launch {
                    val r = withContext(Dispatchers.IO) { Cocoon.sincronizar(ctx) }
                    resumen = r.mensaje
                    ocupado = false
                }
            }
        }
        Filete(1.dp, Line)
        MagLink("Importar historial anterior", "Suma tus horas previas desde un archivo JSON o SQLite de historial de Cocoon") {
            if (!ocupado) importarHist.launch(arrayOf("*/*"))
        }
        Filete(1.dp, Line)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            EnlaceRevista("Cambiar carpeta") { elegirCarpeta.launch(null) }
            EnlaceRevista("Desvincular", color = Muted) {
                Cocoon.desvincular(ctx)
                refrescarEstado()
            }
        }
    }

    // Apps que cuentan como un juego concreto (p. ej. Banana Native → Donkey Kong Bananza)
    Filete(1.dp, Line)
    Spacer(Modifier.height(6.dp))
    Text("APPS QUE CUENTAN COMO UN JUEGO", color = Muted, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.5.sp, letterSpacing = 1.1.sp)
    Text(
        "Para apps como Banana Native o Peanuts Native: en vez de aparecer como «Banana Native», sus horas se suman al juego que elijas (si en Cocoon usas accesos directos por juego, Orion también detecta el juego automáticamente).",
        color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 3.dp, bottom = 6.dp)
    )
    aliases.forEach { a ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${a.nombreApp} → ${a.tituloJuego}", color = Charcoal, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(a.plataforma.ifBlank { "Switch 2" }, color = Muted, fontFamily = Body, fontSize = 12.sp)
            }
            EnlaceRevista("Cambiar", Modifier.padding(end = 12.dp)) { editandoAlias = a }
            EnlaceRevista("Quitar", color = Muted) {
                Cocoon.quitarAlias(ctx, a.paquete)
                refrescarEstado()
            }
        }
        Filete(1.dp, Line)
    }
    MagLink("+ Asociar una app a un juego", "Por ejemplo: Banana Native → el juego que estés jugando ahora") {
        anadiendoAlias = true
    }

    val dialogoAlias = editandoAlias ?: if (anadiendoAlias) Cocoon.AliasApp("", "", "", "Switch 2", 0L) else null
    if (dialogoAlias != null) {
        DialogoAliasCocoon(
            inicial = dialogoAlias,
            alCerrar = { editandoAlias = null; anadiendoAlias = false },
            alGuardar = { nuevo ->
                val esCambioJuego = editandoAlias != null && Catalogo.norm(editandoAlias!!.tituloJuego) != Catalogo.norm(nuevo.tituloJuego)
                val finalAlias = if (esCambioJuego) nuevo.copy(desde = System.currentTimeMillis()) else nuevo
                Cocoon.guardarAlias(ctx, finalAlias)
                editandoAlias = null; anadiendoAlias = false
                refrescarEstado()
                if (usoPermitido && !ocupado) {
                    ocupado = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { Cocoon.sincronizar(ctx) }
                        resumen = r.mensaje
                        ocupado = false
                    }
                }
            }
        )
    }
}

@Composable
private fun DialogoAliasCocoon(inicial: Cocoon.AliasApp, alCerrar: () -> Unit, alGuardar: (Cocoon.AliasApp) -> Unit) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val apps = remember {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val destacadas = listOf("banana", "peanut", "swap2", "hokkaido", "gamenative", "gamehub", "switch", "eden", "citron", "yuzu")
        runCatching {
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { ri ->
                    val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == ctx.packageName) return@mapNotNull null
                    val nom = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                    pkg to nom
                }
                .distinctBy { it.first }
                .sortedWith(compareByDescending<Pair<String, String>> { (p, n) ->
                    val s = (p + " " + n).lowercase()
                    destacadas.any { it in s }
                }.thenBy { it.second.lowercase() })
        }.getOrDefault(emptyList())
    }
    var pkg by remember { mutableStateOf(inicial.paquete) }
    var appNom by remember { mutableStateOf(inicial.nombreApp) }
    var juego by remember { mutableStateOf(inicial.tituloJuego) }
    var plat by remember { mutableStateOf(inicial.plataforma.ifBlank { "Switch 2" }) }
    var filtro by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = alCerrar, containerColor = Paper, shape = esquina(4.dp),
        title = {
            Text(
                if (inicial.paquete.isBlank()) "Asociar app a un juego" else "Juego en ${inicial.nombreApp}",
                color = Charcoal, fontFamily = Display, fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (inicial.paquete.isBlank()) {
                    Text("ELIGE LA APP", color = Muted, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp)
                    BasicTextField(
                        value = filtro, onValueChange = { filtro = it }, singleLine = true,
                        textStyle = TextStyle(color = Charcoal, fontFamily = Body, fontSize = 14.sp),
                        cursorBrush = SolidColor(Acento),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Line).padding(8.dp),
                        decorationBox = { inner -> if (filtro.isEmpty()) Text("Buscar (p. ej. Banana Native)…", color = Muted, fontSize = 14.sp); inner() }
                    )
                    val filtradas = remember(apps, filtro) {
                        val f = filtro.trim().lowercase()
                        if (f.isBlank()) apps.take(12) else apps.filter { it.second.lowercase().contains(f) || it.first.lowercase().contains(f) }.take(12)
                    }
                    Column(Modifier.fillMaxWidth().border(1.dp, Line)) {
                        filtradas.forEach { (p, n) ->
                            val sel = p == pkg
                            Row(
                                Modifier.fillMaxWidth().background(if (sel) Acento.copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable {
                                        pkg = p; appNom = n
                                        val low = (p + " " + n).lowercase()
                                        if (listOf("banana", "peanut", "swap2", "hokkaido").any { it in low }) plat = "Switch 2"
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(n, color = if (sel) Acento else Charcoal, fontFamily = Body, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                if (sel) Text("✓", color = Acento, fontWeight = FontWeight.Black, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Text("NOMBRE DEL JUEGO", color = Muted, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp)
                BasicTextField(
                    value = juego, onValueChange = { juego = it }, singleLine = true,
                    textStyle = TextStyle(color = Charcoal, fontFamily = Display, fontSize = 16.sp),
                    cursorBrush = SolidColor(Acento),
                    modifier = Modifier.fillMaxWidth().border(1.dp, Charcoal).padding(8.dp),
                    decorationBox = { inner -> if (juego.isEmpty()) Text("Ej. Donkey Kong Bananza", color = Muted, fontSize = 15.sp); inner() }
                )
                Text("PLATAFORMA", color = Muted, fontFamily = Body, fontWeight = FontWeight.Black, fontSize = 10.sp, letterSpacing = 1.sp)
                BasicTextField(
                    value = plat, onValueChange = { plat = it }, singleLine = true,
                    textStyle = TextStyle(color = Charcoal, fontFamily = Body, fontSize = 14.sp),
                    cursorBrush = SolidColor(Acento),
                    modifier = Modifier.fillMaxWidth().border(1.dp, Line).padding(8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (pkg.isNotBlank() && juego.isNotBlank()) {
                        alGuardar(Cocoon.AliasApp(pkg, appNom.ifBlank { pkg }, juego.trim(), plat.trim().ifBlank { "Switch 2" }, inicial.desde))
                    }
                },
                enabled = pkg.isNotBlank() && juego.isNotBlank()
            ) { Text("GUARDAR", color = Acento, fontFamily = Body, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp) }
        },
        dismissButton = { TextButton(alCerrar) { Text("CANCELAR", color = Charcoal, fontFamily = Body, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp) } }
    )
}


