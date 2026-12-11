package com.gonzalo.cian

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.gonzalo.mau.Accion
import com.gonzalo.mau.Frases
import com.gonzalo.mau.ui.AccionMenu
import com.gonzalo.mau.ui.Mau

/**
 * Integración de Mau (el gato de La Familia) en Altair:
 *  - Saludo diario tranquilo con `Frases.altairCasa` o aviso de recuerdos («Tal día como hoy»).
 *  - Acción propia en el menú de Mau: «Recuerdo al azar · hojear».
 *  - Celebraciones cuando creas un álbum, ejecutas Auto-álbum/Borrador Mágico o exportas PDF/lámina.
 */
object MauAltair {
    @Volatile private var onHojearAzar: ((String) -> Unit)? = null
    @Volatile private var accionRegistrada = false

    fun conecta(abrirLector: (String) -> Unit) {
        onHojearAzar = abrirLector
        if (!accionRegistrada && Mau.iniciado) {
            accionRegistrada = true
            Mau.acciones.addIfAbsent(
                AccionMenu(
                    texto = "Recuerdo al azar · hojear",
                    visible = { RepositorioAltair.albumes().isNotEmpty() },
                ) {
                    val lista = RepositorioAltair.albumes()
                    val elegido = lista.randomOrNull() ?: return@AccionMenu
                    Mau.responde("Abriendo «${elegido.titulo}» para hojearlo.")
                    onHojearAzar?.invoke(elegido.id)
                }
            )
        }
    }

    fun saludaAlEntrar(ctx: Context, recuerdaId: String? = null) {
        if (!Mau.iniciado || !Mau.cerebro.primeraVezHoy("cian_hola", Mau.ahora())) return
        Handler(Looper.getMainLooper()).postDelayed({
            if (!Mau.iniciado) return@postDelayed
            val recuerdos = RepositorioAltair.recuerdosParaHoy()
            val albRecuerdo = recuerdos.firstOrNull()?.album ?: recuerdaId?.let { RepositorioAltair.album(it) }
            if (recuerdos.isNotEmpty() && albRecuerdo != null) {
                Mau.di(
                    texto = Frases.recuerdoHoy,
                    accion = Accion("Hojear") { onHojearAzar?.invoke(albRecuerdo.id) },
                )
            } else {
                Mau.di(Mau.cerebro.elige(Frases.altairCasa))
            }
        }, 2_800)
    }

    fun albumCreado(titulo: String?) {
        if (Mau.iniciado) Mau.celebra(Frases.albumCreado(titulo))
    }

    fun autoAlbum(paginas: Int, fotos: Int) {
        if (Mau.iniciado) Mau.celebra(Frases.autoAlbumListo(paginas, fotos))
    }

    fun borradorMagico() {
        if (Mau.iniciado) Mau.celebra(Mau.cerebro.elige(Frases.borradorMagicoListo))
    }

    fun pdfListo(titulo: String?) {
        if (Mau.iniciado) Mau.celebra(Frases.pdfExportado(titulo))
    }

    fun laminaLista() {
        if (Mau.iniciado) Mau.di(Frases.laminaExportada, importante = true)
    }

    fun fotosCompartidas(n: Int) {
        if (Mau.iniciado) Mau.responde(Frases.fotosCompartidas(n))
    }
}
