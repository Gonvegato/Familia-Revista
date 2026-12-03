package com.gonzalo.cian

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gonzalo.familia.LaFamilia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ajustes de Altair:
 *  - Cuenta de La Familia (entra sola desde Polaris/hermanas o con usuario y contraseña).
 *  - Paleta de colores (Cianotipia por defecto, Familia, Revista) y modo Día/Noche/Sistema.
 *  - Acceso a la carpeta de Google Drive y comprobación de actualizaciones (`Altair-*.apk`).
 */
@Composable
fun PantAjustes(
    onVolver: () -> Unit,
    onAbrirDrive: () -> Unit,
) {
    val t = LocalTonos.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cambios = LaFamilia.cambios

    val dentro = remember(cambios) { LaFamilia.familia.sesion.dentro }
    val usuarioActual = remember(cambios) { LaFamilia.familia.sesion.usuario }

    var usuario by remember { mutableStateOf("") }
    var contrasena by remember { mutableStateOf("") }
    var mensajeCuenta by remember { mutableStateOf("") }
    var entrando by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(t.papel)) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(t.cabeceraFondo)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "← VOLVER",
                fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = t.cabeceraTinta,
                modifier = Modifier.clickable(onClick = onVolver).padding(vertical = 4.dp),
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text("AJUSTES", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 18.sp, color = t.cabeceraTinta)
                Text(".", fontFamily = Grotesca, fontWeight = FontWeight.Black, fontSize = 18.sp, color = t.acentoBrillante)
            }
            Text("v0.2.0", fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = t.acentoBrillante)
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 01 · CUENTA DE LA FAMILIA
            AntetituloEditorial("01", "Cuenta de La Familia")
            Column(
                Modifier.fillMaxWidth().background(t.crudo).border(1.dp, t.tinta).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (dentro) {
                    Text("CONECTADO COMO $usuarioActual", fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = t.acento)
                    Text(
                        LaFamilia.estado.ifBlank { "Sincronización completa activa con todas tus apps de La Familia." },
                        fontFamily = Cuerpo, fontSize = 12.sp, color = t.apagado,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            BotonEditorial("Sincronizar ya", flecha = "↻", primario = true) {
                                scope.launch(Dispatchers.IO) { runCatching { LaFamilia.sincronizaYa() } }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            BotonEditorial("Salir", flecha = "", primario = false) { LaFamilia.salir() }
                        }
                    }
                } else {
                    Text(
                        "Si ya tienes sesión abierta en Polaris u otra app de La Familia, Altair entra sola. También puedes entrar aquí:",
                        fontFamily = Cuerpo, fontSize = 12.sp, color = t.apagado,
                    )
                    OutlinedTextField(value = usuario, onValueChange = { usuario = it }, label = { Text("Usuario") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = contrasena, onValueChange = { contrasena = it },
                        label = { Text("Contraseña") }, visualTransformation = PasswordVisualTransformation(),
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    BotonEditorial(if (entrando) "Entrando…" else "Entrar en la cuenta", habilitado = !entrando) {
                        scope.launch {
                            entrando = true; mensajeCuenta = ""
                            runCatching { withContext(Dispatchers.IO) { LaFamilia.entrar(usuario.trim(), contrasena) } }
                                .onFailure { mensajeCuenta = it.message ?: "No se pudo entrar" }
                            entrando = false
                        }
                    }
                    if (mensajeCuenta.isNotBlank()) {
                        Text(mensajeCuenta, fontSize = 12.sp, color = Color(0xFFB9382C))
                    }
                }
            }

            // 02 · APARIENCIA Y PALETA
            AntetituloEditorial("02", "Apariencia")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PALETAS_ALTAIR.forEach { pal ->
                    val sel = TemaEstado.paletaId == pal.id
                    Row(
                        Modifier.fillMaxWidth().background(if (sel) t.acento else t.crudo).border(1.dp, t.tinta)
                            .clickable { TemaEstado.guardar(ctx, paleta = pal.id) }.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(pal.nombre.uppercase(), fontFamily = Cuerpo, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = if (sel) t.sobreAcento else t.tinta)
                            Text(pal.descripcion, fontFamily = Cuerpo, fontSize = 11.sp, color = if (sel) t.sobreAcento.copy(alpha = 0.85f) else t.apagado)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(16.dp).background(pal.dia.papel).border(1.dp, t.tinta))
                            Box(Modifier.size(16.dp).background(pal.dia.acento).border(1.dp, t.tinta))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("sistema" to "Sistema", "dia" to "Día", "noche" to "Noche").forEach { (id, lbl) ->
                        val sel = TemaEstado.modoOscuro == id
                        Box(
                            Modifier.weight(1f).background(if (sel) t.acento else t.crudo).border(1.dp, t.tinta)
                                .clickable { TemaEstado.guardar(ctx, modo = id) }.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(lbl.uppercase(), fontFamily = Cuerpo, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = if (sel) t.sobreAcento else t.tinta)
                        }
                    }
                }
            }

            // 03 · GOOGLE DRIVE Y ACTUALIZACIONES
            AntetituloEditorial("03", "Google Drive y Actualizaciones")
            Column(
                Modifier.fillMaxWidth().background(t.crudo).border(1.dp, t.tinta).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BotonEditorial("Gestionar carpeta de fotos en Drive", flecha = "→", primario = false, onClick = onAbrirDrive)
                BotonEditorial("Buscar actualización en Drive/versiones", flecha = "↻", primario = true) {
                    scope.launch { Actualizador.comprobar(ctx) }
                }
                if (Actualizador.estado.isNotBlank()) {
                    Text(Actualizador.estado, fontFamily = Cuerpo, fontSize = 12.sp, color = t.apagado)
                }
                Actualizador.nueva?.let { n ->
                    BotonEditorial("Instalar ${n.nombre}", flecha = "↓", primario = true) {
                        Actualizador.instalarAhora(ctx)
                    }
                }
            }
        }
    }
}
