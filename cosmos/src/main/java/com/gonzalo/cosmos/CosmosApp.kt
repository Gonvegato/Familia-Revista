package com.gonzalo.cosmos

import android.app.Application
import com.gonzalo.familia.LaFamilia

/**
 * Arranque de Cosmos: conecta automáticamente con la cuenta de la familia (si cualquiera de las
 * otras apps tiene sesión iniciada, entra sola) y mantiene las colecciones al día.
 */
class CosmosApp : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching {
            LaFamilia.inicia(this)
            LaFamilia.pideSesion()
        }
        DatosCosmos.iniciar(this)
        runCatching {
            LaFamilia.alEntrar { DatosCosmos.abrirYRefrescar(this) }
            LaFamilia.alCambiar { DatosCosmos.refrescar(this) }
        }
    }
}
