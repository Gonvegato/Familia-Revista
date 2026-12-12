package com.gonzalo.cian

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.gonzalo.familia.Avisos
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
        "Vega" to "com.gonzalo.ptah",
    )

    fun lanzador(c: Context, paquete: String): Intent? =
        runCatching { c.packageManager.getLaunchIntentForPackage(LaFamilia.instalada(c, paquete)) }.getOrNull()

    fun instalada(c: Context, paquete: String): Boolean = lanzador(c, paquete) != null

    fun abre(c: Context, paquete: String): Boolean {
        val i = lanzador(c, paquete) ?: return false
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    fun abrirDiarioPolaris(c: Context, epochDay: Long? = null): Boolean {
        val i = lanzador(c, "com.gonzalo.gamerate") ?: return false
        i.putExtra("go", if (epochDay != null && epochDay > 0L) "diario:dia:$epochDay" else "diario:todo")
        c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        return true
    }

    fun llevarCronicaANova(c: Context, titulo: String, cronica: String) {
        val cm = c.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(titulo, cronica))
        if (abre(c, "com.gonzalo.cobalto")) {
            Avisos.di("Crónica copiada · Abriendo Nova")
        } else {
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, titulo)
                .putExtra(Intent.EXTRA_TEXT, cronica)
            c.startActivity(
                Intent.createChooser(send, "Compartir crónica de «$titulo»")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
