package com.gonzalo.ptah

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/**
 * Al poner un widget de Widgets en la pantalla de inicio (y al tocar uno que no tiene diseño, o al reconfigurarlo desde el lanzador): eliges
 * cuál de tus diseños va en él, o haces uno (de una plantilla o desde cero). Hasta que eliges, el widget no se pone.
 */
class ConfigWidgetActivity : ComponentActivity() {
    companion object { const val EXTRA_CAMBIAR = "cambiar" }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Si se sale sin elegir, el lanzador no pone el widget
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        iniciar(this)
        // Si viene de «Ponerlo en la pantalla de inicio» (y el lanzador abre esto igualmente), ya se sabe qué diseño va
        // Solo para un widget que aún no tiene diseño: si cancelabas el cuadro del lanzador, la orden se quedaba viva y el siguiente widget
        // que reconfigurases (tu widget del tiempo, por ejemplo) pasaba a ser ese diseño sin enseñar ninguna lista.
        val nuevo = Widgets.disenoDe(this, id) == null && intent?.getBooleanExtra(EXTRA_CAMBIAR, false) != true
        AlFijar.pendiente(this)?.let { d -> if (nuevo) Disenos.de(this, d)?.let { AlFijar.pendiente(this, null); elige(id, it); return } else AlFijar.pendiente(this, null) }
        setContent {
            WidgetsTheme {
                BarrasDelSistema(this)
                WidgetsApp(eligiendo = true, alElegir = { d -> elige(id, d) })
            }
        }
    }

    private fun elige(id: Int, d: Diseno) {
        Widgets.asigna(this, id, d.id)
        Widgets.pintar(this, intArrayOf(id), null)
        Refresco.programa(this)
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        finish()
    }
}
