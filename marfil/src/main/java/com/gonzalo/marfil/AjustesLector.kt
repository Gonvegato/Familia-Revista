package com.gonzalo.marfil

import android.content.Context
import org.json.JSONObject

/**
 * Los ajustes por defecto del lector (letra, tamaño, tema, márgenes…): lo que eliges en un dispositivo se pone también en los demás.
 * Lo de cada dispositivo (el brillo y lo propio de los PDF) no viaja. Los ajustes de cada libro ya viajaban con su estado de lectura.
 * Viajan como `{"at": ms, "s": {…}}`; gana el cambio más reciente.
 */
object AjustesLector {
    /** Lo que es de cada dispositivo y no se sincroniza. */
    val PROPIOS = listOf("brightness", "brilloMovil", "pdfTexto", "pdfForzar")
    /** De [PROPIOS], lo que tampoco es del libro: el brillo es de la pantalla que tienes delante, no del libro ni de la cuenta. */
    val DEL_DISPOSITIVO = listOf("brightness", "brilloMovil")

    /** Los ajustes que se guardan con el libro (y viajan con él): todos menos los del dispositivo. */
    fun delLibro(todos: JSONObject): JSONObject = JSONObject(todos.toString()).apply { DEL_DISPOSITIVO.forEach { remove(it) } }

    /**
     * Los ajustes con los que se abre un libro: los suyos encima de los de este dispositivo, salvo lo que es del dispositivo (el brillo),
     * que es siempre el de aquí aunque el libro traiga otro guardado por una versión anterior o por otro dispositivo.
     */
    fun paraAbrir(delDispositivo: JSONObject, delLibro: JSONObject?): JSONObject {
        val base = JSONObject(delDispositivo.toString())
        base.remove("pdfTexto"); base.remove("pdfForzar")   // el formato del PDF (texto adaptable o página) es de cada libro, no un punto de partida para los demás
        delLibro?.let { b -> for (k in b.keys()) if (k !in DEL_DISPOSITIVO) base.put(k, b.get(k)) }
        return base
    }

    /** Si dos ajustes dicen lo mismo sin contar [sin] (el orden de las claves no importa). */
    fun iguales(a: JSONObject?, b: JSONObject?, sin: List<String> = emptyList()): Boolean {
        val ka = a?.keys()?.asSequence()?.filter { it !in sin }?.toSet().orEmpty(); val kb = b?.keys()?.asSequence()?.filter { it !in sin }?.toSet().orEmpty()
        return ka == kb && ka.all { a!!.get(it).toString() == b!!.get(it).toString() }
    }

    private fun p(c: Context) = c.getSharedPreferences("lector", Context.MODE_PRIVATE)

    /** Los ajustes de este dispositivo para subirlos («» si nunca se han cambiado aquí). */
    fun paraSubir(c: Context): String {
        val at = p(c).getLong("ajustesAt", 0L)
        if (at <= 0L) return ""
        val s = runCatching { JSONObject(p(c).getString("ajustes", "{}") ?: "{}") }.getOrNull() ?: return ""
        PROPIOS.forEach { s.remove(it) }
        return JSONObject().put("at", at).put("s", s).toString()
    }

    /** Pone los ajustes que llegan de otro dispositivo si son más recientes que los de aquí (conservando lo propio de este). Devuelve true si los cambió. */
    fun aplicar(c: Context, remoto: String): Boolean {
        val o = runCatching { JSONObject(remoto) }.getOrNull() ?: return false
        val at = o.optLong("at"); val s = o.optJSONObject("s") ?: return false
        if (at <= p(c).getLong("ajustesAt", 0L)) return false
        val local = runCatching { JSONObject(p(c).getString("ajustes", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val nuevo = JSONObject(s.toString())
        PROPIOS.forEach { k -> if (local.has(k)) nuevo.put(k, local.get(k)) else nuevo.remove(k) }
        p(c).edit().putString("ajustes", nuevo.toString()).putLong("ajustesAt", at).apply()
        return true
    }
}
