package com.gonzalo.marfil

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

const val VERSION = "0.24.1"

/** «Ajustes» en pestañas, como Atrio: Apariencia · Lectura · Cuenta (Atrio y libros en la nube) · Avanzado (actualizaciones y copias). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantEstilo(alVolver: () -> Unit) {
    val ctx = LocalContext.current
    var mensaje by remember { mutableStateOf<String?>(null) }
    fun cambia(f: () -> Unit) { f(); Skin.guardar(ctx) }
    val exportar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) mensaje = runCatching { ctx.contentResolver.openOutputStream(u)!!.use { it.write(Biblioteca.aTexto().toByteArray()) }; "Copia guardada" }.getOrElse { "No se pudo guardar la copia" }
    }
    val importar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) mensaje = runCatching { Biblioteca.leer(ctx.contentResolver.openInputStream(u)!!.use { it.readBytes().decodeToString() }, reemplazar = false); Biblioteca.guardar(); "Copia importada" }.getOrElse { "Ese archivo no es una copia de Lyra" }
    }
    var pestana by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(Paper).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        // Dirección C: la cabecera en un bloque de tinta con «AJUSTES.» en grotesca y las pestañas en bloques
        Column(Modifier.fillMaxWidth().background(Charcoal).statusBarsPadding().padding(horizontal = 20.dp).padding(bottom = 14.dp)) {
            EnlaceRevista("← Lyra", Modifier.padding(top = 6.dp), color = Paper.copy(alpha = 0.75f)) { alVolver() }
            NombreConPunto("Ajustes", 52.sp, Paper, Modifier.padding(top = 2.dp))
        }
        PestanasRevista(listOf("Apariencia", "Lectura", "Cuenta", "Avanzado"), pestana) { pestana = it }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))

        when (pestana) {
            0 -> SeccionApariencia()
            1 -> {
                Antetitulo("Objetivos", Modifier.padding(bottom = 4.dp))
                var meta by remember { mutableIntStateOf(Ajustes.metaLectura(ctx)) }
                // Si el objetivo vino de Azabache con otra cifra, también sale como opción
                val metas = remember { (listOf(0, 10, 15, 20, 30, 45, 60) + Ajustes.metaLectura(ctx)).distinct().sorted() }
                MagChoice(metas.map { if (it == 0) "Sin objetivo" else "$it min" }, metas.indexOf(meta).coerceAtLeast(0), "Objetivo diario") { i -> meta = metas[i]; Ajustes.ponMetaLectura(ctx, meta) }
                Text("Las barras de la portada marcan los días que lo cumples.", color = Muted, fontFamily = Body, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                var reto by remember { mutableIntStateOf(Ajustes.metaAnual(ctx)) }
                val retos = remember { (listOf(0, 6, 12, 20, 24, 30, 40, 52) + Ajustes.metaAnual(ctx)).distinct().sorted() }
                MagChoice(retos.map { if (it == 0) "Sin reto" else "$it" }, retos.indexOf(reto).coerceAtLeast(0), "Libros al año") { i -> reto = retos[i]; Ajustes.ponMetaAnual(ctx, reto) }
                Text("Tu reto del año sale en la portada y en el widget de la semana. Los dos objetivos viajan con tu cuenta a tus otros Lyra y a Polaris, que los enseña tal cual.", color = Muted, fontFamily = Body, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                if (BuildConfig.SESKOBO) {
                    Spacer(Modifier.height(14.dp))
                    Filete(2.dp)
                    Spacer(Modifier.height(12.dp))
                    Antetitulo("Kobo", Modifier.padding(bottom = 4.dp))
                    SeccionKobo()
                }
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Lector", Modifier.padding(bottom = 4.dp))
                Text("La letra, el fondo y el paso de página se cambian desde el propio lector (toca el centro de la página y pulsa «Letra»). Lo que elijas vale para todos los libros.", color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 6.dp))
            }
            2 -> {
                Antetitulo("Cuenta de Polaris", Modifier.padding(bottom = 4.dp))
                SeccionCuenta()
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Libros", Modifier.padding(bottom = 4.dp))
                SeccionLibros()
            }
            else -> {
                com.gonzalo.familia.UltimoFallo("Lyra", Charcoal, Muted, Body) { Antetitulo("Último fallo", Modifier.padding(bottom = 4.dp)) }
                Antetitulo("Tu nube y actualizaciones", Modifier.padding(bottom = 4.dp))
                SeccionActualizaciones()
                Spacer(Modifier.height(14.dp))
                Filete(2.dp)
                Spacer(Modifier.height(12.dp))
                Antetitulo("Copias", Modifier.padding(bottom = 4.dp))
                MagLink("Guardar copia de la biblioteca", "Un archivo con tus libros y estantes (no incluye los archivos de los libros)") { exportar.launch("marfil-biblioteca.json") }
                Filete(1.dp, Line)
                MagLink("Importar copia", "Suma los libros de una copia a los que ya tienes") { importar.launch(arrayOf("application/json", "*/*")) }
                mensaje?.let { Text(it, color = Acento, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
            }
        }

        Spacer(Modifier.height(26.dp))
        Filete(2.dp)
        Spacer(Modifier.height(10.dp))
        Etiqueta(if (BuildConfig.SESKOBO) "LyraKobo $VERSION" else "Lyra $VERSION")
        Text("Lyra es hermana de Polaris, Orion y Nova. El lector usa foliate-js (MIT) y pdf.js (Apache 2.0); sus licencias van en la app.", color = Muted, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 13.sp, lineHeight = 18.sp)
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
        Text("Entra con la misma cuenta que usas en Polaris y tus libros, lo que llevas leído, tus subrayados, tus portadas y tus ajustes se sincronizan entre tus dispositivos. Los archivos de los libros viajan por tu kDrive (se conecta en «Avanzado»).",
            color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
        CampoRevista("Usuario", usuario, "tu usuario de Polaris") { usuario = it }
        CampoRevista("Contraseña", clave, "••••••••", secreto = true) { clave = it }
        MagLink(if (ocupado) "Entrando…" else "Vincular cuenta", "Se guarda un pase de acceso, no tu contraseña") {
            if (!ocupado) {
                ocupado = true; aviso = null
                ambito.launch {
                    aviso = try { Cuenta.entrar(usuario, clave); clave = ""; SincroP.sincronizar(ctx, desdeCero = true); SincroP.escuchar(ctx); null }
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
        MagLink(if (ocupado) "Sincronizando…" else "Sincronizar ahora", "Baja lo de tus otros dispositivos y sube lo de este") {
            if (!ocupado) { ocupado = true; ambito.launch { SincroP.sincronizar(ctx, desdeCero = true); ocupado = false } }
        }
        Filete(1.dp, Line)
        // (dos toques: salir vacía lo de la cuenta en esta app; y el texto dice lo que pasa de verdad, con lo que haya sin subir)
        var seguroSalir by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(seguroSalir) { if (seguroSalir) { kotlinx.coroutines.delay(5_000); seguroSalir = false } }
        MagLink(if (seguroSalir) "Toca otra vez para salir" else "Salir de la cuenta", com.gonzalo.familia.LaFamilia.avisoSalir("Lyra")) {
            if (!seguroSalir) seguroSalir = true else { seguroSalir = false; SincroP.parar(); Cuenta.salir() }
        }
    }
    aviso?.let { Text(it, color = Acento, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
}


/** «Actualizaciones»: Marfil se actualiza sola desde la carpeta «versiones» de tu kDrive (la de Atrio), con tu token de kDrive. */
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
    Fila("Actualizar sola", if (BuildConfig.SESKOBO) "Mira la carpeta «versiones» de tu nube (solo las de LyraKobo: LyraKobo-<versión>.apk) y se instala sin preguntar cuando no la usas."
        else "Mira la carpeta «versiones» de tu nube (Lyra-<versión>.apk) y se instala sin preguntar cuando no la usas.") {
        Interruptor(auto) { auto = it; Actualizador.ponActivo(ctx, it) }
    }
    // Android 13 o más: sin el permiso de avisos, «tienes una versión nueva» y «se ha actualizado, toca para abrirla» no se ven nunca
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        var avisos by remember { mutableStateOf(ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
        val pedirAvisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { avisos = it }
        if (!avisos) MagLink("Avisos de actualización: dar permiso", "Para avisarte cuando hay una versión nueva que Android no deja instalar sola, y para volver a abrir $NOMBRE_APP al terminar de actualizarla.") { pedirAvisos.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
    }
    if (!conectado) {
        Text("Tu nube (Google Drive o kDrive) es de tu cuenta: se configura una vez en Polaris (Ajustes → Avanzado → Tu nube) y la tienen todas las apps. Si aún usas kDrive, puedes pegar el token aquí.", color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
        CampoRevista("Token", token, "token de kDrive", secreto = true) { token = it }
        CampoRevista("kDrive", unidad, "número o dirección") { unidad = it }
        MagLink(if (ocupado) "Comprobando…" else "Conectar", "Comprueba el token y busca tu «Mi carpeta»") {
            if (!ocupado) {
                ocupado = true; aviso = null
                ambito.launch {
                    aviso = try { KDrive.save(ctx, token, unidad); KDrive.test(ctx); KDrive.confirma(ctx); conectado = true; token = ""; withContext(Dispatchers.IO) { runCatching { Actualizador.comprueba(ctx, manual = true) } }; null }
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
        MagLink(if (sobre) "Tras actualizar, $NOMBRE_APP se vuelve a abrir sola" else "Permitir que se reabra sola tras actualizar", if (sobre) null else "Hace falta el permiso «Mostrar sobre otras apps»; si no, te avisa para abrirla") {
            if (!sobre) runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))) }
        }
        Filete(1.dp, Line)
        Text("Para cambiar o quitar la nube: Polaris → Ajustes → Avanzado → Tu nube (vale para todas las apps de la familia).", color = Muted, fontFamily = Body, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 4.dp))
    }
    aviso?.let { Text(it, color = Acento, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
}

/** El nombre de esta app (SesKobo es Seshat con lo del Kobo). */
private val NOMBRE_APP = if (BuildConfig.SESKOBO) "LyraKobo" else "Lyra"

/** Si hay una versión nueva ya bajada que Android no deja instalar en silencio, se pregunta (o se lleva al ajuste de «instalar apps»). */
@Composable
fun AvisoActualizacion() {
    val ctx = LocalContext.current
    val n = Actualizador.nueva?.takeIf { !it.silenciosa } ?: return
    var luego by remember(n.nombre) { mutableStateOf(false) }
    if (luego) return
    AlertDialog(
        onDismissRequest = { luego = true }, containerColor = Paper, shape = esquina(4.dp),
        title = { Text("$NOMBRE_APP tiene una versión nueva", color = Charcoal, fontFamily = Display, fontWeight = FontWeight.Bold) },
        text = { Text(if (Actualizador.faltaPermiso) "Hay una versión nueva en tu nube. Para instalarla, Android tiene que dejar a $NOMBRE_APP instalar apps: te llevo a ese ajuste." else "Hay una versión nueva en tu kDrive, ya descargada. Android te pedirá confirmar la instalación.", color = Muted, fontFamily = Body) },
        confirmButton = { TextButton({
            if (Actualizador.faltaPermiso) { Actualizador.faltaPermiso = false; ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, android.net.Uri.parse("package:${ctx.packageName}"))) }
            else runCatching { Actualizador.instala(ctx, n) }.onFailure { android.widget.Toast.makeText(ctx, "No se pudo instalar: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
        }) { Text(if (Actualizador.faltaPermiso) "PERMITIR" else "ACTUALIZAR AHORA", color = Acento, fontFamily = Body, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp) } },
        dismissButton = { TextButton({ luego = true }) { Text("LUEGO", color = Charcoal, fontFamily = Body, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp) } }
    )
}


/** «Libros»: traer los de Atrio y tenerlos en tu kDrive (se suben solos al añadirlos; aquí, a mano). */
@Composable
fun SeccionLibros() {
    val ctx = LocalContext.current
    val ambito = rememberCoroutineScope()
    var estado by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var hallados by remember { mutableStateOf<ImportarAtrio.Hallazgo?>(null) }
    val enNube = NubeLibros.indice(ctx).size
    val sinArchivo = Biblioteca.libros.count { it.enOtroDispositivo }
    Text(
        if (!KDrive.on(ctx)) "Nube sin conectar (Polaris → Ajustes → Avanzado → Tu nube): los libros no se suben ni se bajan."
        else "$enNube libros en tu nube (${KDrive.nombreNube(ctx)})" + if (sinArchivo > 0) " · $sinArchivo sin archivo en este dispositivo (se bajan al abrirlos)" else "",
        color = Muted, fontFamily = Body, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(bottom = 4.dp)
    )
    var auto by remember { mutableStateOf(NubeLibros.autoBajar(ctx)) }
    Fila("Tener todos mis libros aquí", "Con Wi-Fi, Lyra baja en segundo plano los libros de tu nube que falten en este dispositivo. Si prefieres bajarlos uno a uno al abrirlos, apágalo.", final = { Interruptor(auto) { auto = it; NubeLibros.ponAutoBajar(ctx, it) } })
    Filete(1.dp, Line)
    MagLink(if (ocupado) "Un momento…" else "Traer mis libros de Polaris", "Solo lee tu cuenta: no cambia nada en Polaris. Trae fichas, lo leído, subrayados y dónde están los archivos") {
        if (ocupado) return@MagLink
        if (!Cuenta.vinculada) { estado = "Primero vincula tu cuenta (Cuenta de Polaris)."; return@MagLink }
        ocupado = true; estado = "Leyendo lo que Polaris tiene en tu cuenta…"
        ambito.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ImportarAtrio.leer() } }
            ocupado = false
            r.onSuccess { l -> if (l == null || l.candidatos.isEmpty()) estado = "No he encontrado libros de Polaris en tu cuenta." else { hallados = l; estado = "" } }
                .onFailure { estado = it.message ?: "No he podido leer tu cuenta." }
        }
    }
    Filete(1.dp, Line)
    MagLink(if (ocupado) "Un momento…" else "Subir mis libros a tu nube ahora", "Normalmente se suben solos en cuanto los añades") {
        if (ocupado) return@MagLink
        if (!KDrive.on(ctx)) { estado = "Conecta antes tu nube en Polaris (Ajustes → Avanzado → Tu nube)."; return@MagLink }
        ocupado = true; estado = "Subiendo…"
        ambito.launch {
            val n = withContext(Dispatchers.IO) { runCatching { NubeLibros.subirPendientes(ctx, aMano = true) { m -> estado = m } } }
            ocupado = false
            estado = n.fold({ if (it == 0) "Todos tus libros ya están en tu nube." else "Subidos $it libros." }, { it.message ?: "No he podido subirlos." })
        }
    }
    if (estado.isNotBlank()) Text(estado, color = Acento, fontFamily = Display, fontStyle = FontStyle.Italic, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
    hallados?.let { h ->
        val l = h.candidatos
        val n = { e: Estado -> l.count { it.libro.estado == e } }
        AlertDialog(
            onDismissRequest = { hallados = null },
            title = { Text("${l.size} libros en Polaris", color = Charcoal, fontFamily = Display, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${n(Estado.LEIDO)} leídos, ${n(Estado.LEYENDO)} leyendo, ${n(Estado.PENDIENTE)} pendientes, ${n(Estado.ABANDONADO)} abandonados. ${l.count { it.nube != null }} tienen su archivo en tu kDrive." +
                        "" +
                        (if (h.sagas.isNotEmpty()) " Y ${h.sagas.size} ${if (h.sagas.size == 1) "saga" else "sagas"}." else "") + " Los que ya tengas aquí no se duplican; lo leído se mezcla.", color = Charcoal, fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cands = l; val sagasAImportar = h.sagas; hallados = null; ocupado = true; estado = "Importando…"
                    ambito.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { ImportarAtrio.importar(ctx, cands, { i, t -> estado = "Importando $i de $t…" }, sagasAImportar) } }
                        ocupado = false
                        estado = r.fold({ "Hecho: ${it.nuevos} libros nuevos, ${it.yaEstaban} que ya tenías, ${it.conArchivo} con archivo en tu nube" + (if (it.sagas > 0) " y ${it.sagas} sagas." else ".") }, { e -> e.message ?: "No he podido importar." })
                    }
                }) { Text("Importar", color = Acento, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { hallados = null }) { Text("Cancelar", color = Muted) } },
            containerColor = Paper
        )
    }
}
