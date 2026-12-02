package com.gonzalo.cosmos

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var presentacion: PresentacionSuperior? = null
    private var doblePantallaActiva by mutableStateOf(false)

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = actualizarSegundaPantalla()
        override fun onDisplayRemoved(displayId: Int) = actualizarSegundaPantalla()
        override fun onDisplayChanged(displayId: Int) = actualizarSegundaPantalla()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        dm.registerDisplayListener(displayListener, null)
        actualizarSegundaPantalla()

        setContent {
            val oscura = DatosCosmos.temaNocheForzado ?: isSystemInDarkTheme()
            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (oscura) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = if (oscura) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                )
            }
            TemaCosmos(oscura = oscura) {
                BackHandler(enabled = EstadoCosmos.abierto != null) { EstadoCosmos.volverAHome() }
                val p = LocalPaleta.current
                if (doblePantallaActiva) {
                    // En AYN Thor: la pantalla física superior ya muestra PantSuperior; aquí va PantInferior a pantalla completa
                    Box(Modifier.fillMaxSize().background(p.fondoGrid).statusBarsPadding().navigationBarsPadding()) {
                        PantInferior()
                    }
                } else {
                    // En móvil: estética de 2 pantallas con pantalla superior GRANDE (~44%) + bisagra + pantalla inferior (~56%)
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(p.carcasaArriba, p.carcasaAbajo)))
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .weight(0.44f)
                                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                                .border(2.5.dp, Color(0xFF1E242B), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                        ) {
                            PantSuperior()
                        }
                        BisagraConsola()
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .weight(0.56f)
                                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 22.dp, bottomEnd = 22.dp))
                                .border(2.5.dp, Color(0xFF1E242B), RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 22.dp, bottomEnd = 22.dp))
                        ) {
                            PantInferior()
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        DatosCosmos.abrirYRefrescar(this)
        DatosCosmos.sincronizarYa(this)
        actualizarSegundaPantalla()
    }

    override fun onDestroy() {
        runCatching {
            val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            dm.unregisterDisplayListener(displayListener)
        }
        cerrarPresentacion()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT -> { EstadoCosmos.moverCursor(1); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { EstadoCosmos.moverCursor(-1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { EstadoCosmos.moverCursor(5); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { EstadoCosmos.moverCursor(-5); return true }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER -> {
                if (EstadoCosmos.abierto == null) { EstadoCosmos.abrirActual(); return true }
            }
            KeyEvent.KEYCODE_BUTTON_B -> {
                if (EstadoCosmos.volverAHome()) return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun actualizarSegundaPantalla() {
        val d = buscarSegundaPantalla(this)
        if (d != null) {
            if (presentacion == null || presentacion?.display?.displayId != d.displayId) {
                cerrarPresentacion()
                runCatching {
                    presentacion = PresentacionSuperior(this, d).also { it.show() }
                    doblePantallaActiva = true
                }.onFailure {
                    doblePantallaActiva = false
                }
            }
        } else {
            cerrarPresentacion()
            doblePantallaActiva = false
        }
    }

    private fun cerrarPresentacion() {
        runCatching { presentacion?.dismiss() }
        presentacion = null
    }
}
