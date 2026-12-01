package com.gonzalo.cosmos

import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.view.Display
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Pantalla superior real en dispositivos de doble pantalla (p. ej. AYN Thor) mediante Android Presentation API.
 * Comparte [EstadoCosmos] y [DatosCosmos] con la pantalla inferior en tiempo real.
 */
class PresentacionSuperior(
    private val host: MainActivity,
    display: Display,
) : Presentation(host, display) {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cv = ComposeView(context).apply {
            setViewTreeLifecycleOwner(host as LifecycleOwner)
            setViewTreeSavedStateRegistryOwner(host as SavedStateRegistryOwner)
            setContent {
                val oscura = DatosCosmos.temaNocheForzado ?: isSystemInDarkTheme()
                TemaCosmos(oscura = oscura) {
                    PantSuperior()
                }
            }
        }
        setContentView(cv)
    }
}

/** Busca si hay una segunda pantalla física de presentación conectada (AYN Thor / monitor externo). */
fun buscarSegundaPantalla(c: Context): Display? = runCatching {
    val dm = c.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION).firstOrNull()
}.getOrNull()
