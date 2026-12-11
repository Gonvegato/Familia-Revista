package com.gonzalo.cian

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon

/**
 * Atajos dinámicos al mantener pulsado el icono de Altair en el launcher:
 *  - «+ Nuevo álbum» para ir directo al asistente de creación.
 *  - Los 2 álbumes editados más recientemente para abrirlos al instante.
 */
object AtajoAltair {
    fun pon(ctx: Context) = runCatching {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return@runCatching
        val lista = ArrayList<ShortcutInfo>()

        val nuevoIntent = Intent(ctx, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra("accion", "nuevo_album")
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        lista += ShortcutInfo.Builder(ctx, "nuevo_album")
            .setShortLabel("Nuevo álbum")
            .setLongLabel("+ Crear nuevo álbum en Altair")
            .setIcon(Icon.createWithResource(ctx, R.mipmap.ic_launcher))
            .setIntent(nuevoIntent)
            .setRank(0)
            .build()

        RepositorioAltair.albumes().take(2).forEachIndexed { idx, alb ->
            val corto = if (alb.titulo.length > 22) alb.titulo.take(21).trimEnd() + "…" else alb.titulo
            val albIntent = Intent(ctx, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .putExtra("abrir_album", alb.id)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            lista += ShortcutInfo.Builder(ctx, "alb_${alb.id}")
                .setShortLabel(corto)
                .setLongLabel("Abrir «${alb.titulo}»")
                .setIcon(Icon.createWithResource(ctx, R.mipmap.ic_launcher))
                .setIntent(albIntent)
                .setRank(idx + 1)
                .build()
        }

        sm.dynamicShortcuts = lista
    }
}
