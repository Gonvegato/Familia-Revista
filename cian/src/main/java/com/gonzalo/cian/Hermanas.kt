package com.gonzalo.cian

import android.content.Context
import android.content.Intent
import com.gonzalo.familia.LaFamilia

/** Las apps hermanas de La Familia instaladas en el dispositivo. */
object Hermanas {
    val TODAS = listOf(
        "Polaris" to "com.gonzalo.gamerate",
        "Orion" to "com.gonzalo.hiedra",
        "Lyra" to "com.gonzalo.marfil",
        "Nova" to "com.gonzalo.cobalto",
        "Sirius" to "com.gonzalo.mostaza",
        "Pulsar" to "com.gonzalo.cobre",
        "Eclipse" to "com.gonzalo.ammit",
    )

    fun lanzador(c: Context, paquete: String): Intent? =
        runCatching { c.packageManager.getLaunchIntentForPackage(LaFamilia.instalada(c, paquete)) }.getOrNull()

    fun instalada(c: Context, paquete: String): Boolean = lanzador(c, paquete) != null

    fun abre(c: Context, paquete: String): Boolean {
        val i = lanzador(c, paquete) ?: return false
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    fun abrirDiarioPolaris(c: Context): Boolean {
        val i = lanzador(c, "com.gonzalo.gamerate") ?: return false
        i.putExtra("go", "diario:todo")
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        return true
    }
}
