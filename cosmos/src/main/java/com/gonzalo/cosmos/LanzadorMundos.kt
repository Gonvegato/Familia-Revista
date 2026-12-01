package com.gonzalo.cosmos

import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Los 5 mundos de tu suite.
 *
 * Arquitectura preparada para Fase 2 (todo-en-uno): hoy cada mundo delega el «Abrir lector / Jugar /
 * Escribir / Ver» a su app hermana instalada ([MotorAppExterna]). En el futuro, basta sustituir el
 * motor de cualquier mundo por un lector/editor/reproductor integrado sin cambiar la interfaz de Cosmos.
 */
enum class Mundo(
    val id: String,
    val nombre: String,
    val subtitulo: String,
    val paquete: String,
    val accion: String,
    val iconoRes: Int,
) {
    LYRA("lyra", "Lyra", "Lectura", "com.gonzalo.marfil", "SEGUIR LEYENDO", R.drawable.ic_mundo_lyra),
    NOVA("nova", "Nova", "Escritura", "com.gonzalo.cobalto", "SEGUIR ESCRIBIENDO", R.drawable.ic_mundo_nova),
    ORION("orion", "Orion", "Juegos", "com.gonzalo.hiedra", "JUGAR", R.drawable.ic_mundo_orion),
    PULSAR("pulsar", "Pulsar", "Tele & Deportes", "com.gonzalo.cobre", "VER CANALES", R.drawable.ic_mundo_pulsar),
    SIRIUS("sirius", "Sirius", "Cine & Series", "com.gonzalo.mostaza", "VER AHORA", R.drawable.ic_mundo_sirius),
}

/** Los 5 menús transversales (lo que antes era Polaris, integrado en la fila 2 del menú Home). */
enum class MenuPolaris(
    val id: String,
    val nombre: String,
    val subtitulo: String,
    val iconoRes: Int,
) {
    EN_CURSO("en_curso", "En curso", "Todo activo", R.drawable.ic_pol_en_curso),
    SEMANA("semana", "Semana", "Actividad", R.drawable.ic_pol_semana),
    VALORADOS("valorados", "Valorados", "Mejores notas", R.drawable.ic_pol_valorados),
    CALENDARIO("calendario", "Calendario", "Diario del mes", R.drawable.ic_pol_calendario),
    RETO("reto", "Reto 2026", "Objetivos", R.drawable.ic_pol_reto),
}

/** Interfaz de ejecución de un mundo (Fase 1: app externa; Fase 2: motor integrado en Cosmos). */
interface MotorMundo {
    fun estaDisponible(c: Context, mundo: Mundo): Boolean
    fun abrirMundo(c: Context, mundo: Mundo, obraId: String? = null, jugarDirecto: Boolean = false): Boolean
}

object LanzadorMundos : MotorMundo {
    override fun estaDisponible(c: Context, mundo: Mundo): Boolean =
        c.packageManager.getLaunchIntentForPackage(mundo.paquete) != null

    override fun abrirMundo(c: Context, mundo: Mundo, obraId: String?, jugarDirecto: Boolean): Boolean {
        val intent = c.packageManager.getLaunchIntentForPackage(mundo.paquete)
        if (intent == null) {
            Toast.makeText(c, "${mundo.nombre} no está instalada en este dispositivo", Toast.LENGTH_SHORT).show()
            return false
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (!obraId.isNullOrBlank()) {
            // Orion y Lyra aceptan extras de ficha/id cuando se abren desde fuera
            intent.putExtra("ficha", obraId)
            intent.putExtra("id", obraId)
            if (jugarDirecto) intent.putExtra("jugar", true)
        }
        return runCatching {
            c.startActivity(intent)
            true
        }.getOrElse {
            Toast.makeText(c, "No se pudo abrir ${mundo.nombre}", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
