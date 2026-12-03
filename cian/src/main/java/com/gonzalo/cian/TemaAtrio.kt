package com.gonzalo.cian

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * Los colores que tienes puestos en Polaris (`content://com.gonzalo.gamerate.tema/colores`).
 */
object TemaAtrio {
    const val PAQUETE = "com.gonzalo.gamerate"
    val URI: Uri = Uri.parse("content://$PAQUETE.tema/colores")
    private val COLUMNAS = listOf("paper", "crudo", "ink", "acento", "sand", "line", "edge", "muted", "oro")

    var tonos by mutableStateOf<Tones?>(null)
    var aviso by mutableStateOf("")

    fun tonosDe(v: List<Int>): Tones {
        fun l(i: Int) = v[i].toLong() and 0xFFFFFFFFL
        return Tones(
            paper = l(0), crudo = l(1), ink = l(2), general = l(3), gfx = l(2),
            story = l(7), music = l(7), gameplay = l(3), gold = l(8),
            sand = l(4), line = l(5), edge = l(6), muted = l(7),
        )
    }

    private fun guardado(c: Context) = c.getSharedPreferences("cian_tema", Context.MODE_PRIVATE)

    fun cargarGuardado(c: Context) {
        val j = guardado(c).getString("atrio", null) ?: return
        runCatching { val o = JSONObject(j); tonos = tonosDe(COLUMNAS.map { o.getInt(it) }) }
    }

    fun refrescar(c: Context): Boolean {
        val v = try {
            c.contentResolver.query(URI, null, null, null, null)?.use { q ->
                if (!q.moveToFirst()) null else COLUMNAS.map { q.getInt(q.getColumnIndexOrThrow(it)) }
            }
        } catch (_: Exception) { null }
        if (v == null) {
            aviso = if (instalada(c)) "Polaris no ofrece sus colores todavía: instala una versión más nueva de Polaris." else "Polaris no está instalado en este móvil."
            return false
        }
        tonos = tonosDe(v); aviso = ""
        guardado(c).edit().putString("atrio", JSONObject().also { o -> COLUMNAS.forEachIndexed { i, k -> o.put(k, v[i]) } }.toString()).apply()
        return true
    }

    fun instalada(c: Context) = try { c.packageManager.getPackageInfo(PAQUETE, 0); true } catch (_: Exception) { false }
}
