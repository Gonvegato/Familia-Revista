package com.gonzalo.cosmos

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.PortadasFamilia
import com.gonzalo.familia.nucleo.Fechas
import com.gonzalo.familia.nucleo.Nodo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.concurrent.thread

/** Estado unificado de cualquier obra en la cuenta de la familia. */
enum class EstadoObra(val clave: String, val etiqueta: String) {
    EN_CURSO("en_curso", "En curso"),
    PENDIENTE("pendiente", "Pendiente"),
    TERMINADO("terminado", "Terminado"),
    ABANDONADO("abandonado", "Abandonado");

    companion object {
        fun de(s: String): EstadoObra = entries.firstOrNull { it.clave == s } ?: PENDIENTE
    }
}

/** Una obra (libro de Lyra, juego de Orion, escrito de Nova, peli/serie de Sirius) en tu cuenta real. */
data class Obra(
    val id: String,
    val mundo: Mundo,
    val coleccion: String,
    val titulo: String,
    val subtitulo: String = "",
    val estado: EstadoObra = EstadoObra.PENDIENTE,
    val progreso: Float = 0f,       // 0f..1f
    val nota: Int = 0,              // 0..100 (0 = sin valorar)
    val resena: String = "",
    val msJugados: Long = 0L,
    val ultima: Long = 0L,
    val finalizado: Long = 0L,
    val portadaArchivo: String = "",
)

data class DiaSemana(val letra: String, val fecha: LocalDate, val minutos: Int)

/**
 * Repositorio reactivo de Cosmos conectado en vivo a [LaFamilia].
 * Lee las mismas colecciones que Polaris, Lyra, Orion, Nova y Sirius sin duplicar datos.
 */
object DatosCosmos {
    private val COLECCIONES = listOf("libros", "juegos", "obras", "titulos", "tiempo", "lectura", "palabras", "ajustes")
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private var appCtx: Context? = null

    val obras = mutableStateListOf<Obra>()
    val semana = mutableStateListOf<DiaSemana>()
    val sellosMes = mutableStateListOf<Int>()
    var rachaDias by mutableIntStateOf(0)
    var minutosSemana by mutableIntStateOf(0)
    var minutosHoy by mutableIntStateOf(0)
    var palabrasHoy by mutableIntStateOf(0)
    var metaLibros by mutableIntStateOf(12)
    var metaJuegos by mutableIntStateOf(20)
    var conCuenta by mutableStateOf(false)
    var sincronizando by mutableStateOf(false)
    var ultimoAviso by mutableStateOf("")

    // Preferencias locales de Cosmos
    private const val PREFS = "cosmos_prefs"
    var temaNocheForzado by mutableStateOf<Boolean?>(null) // null = automático sistema
    var sonidosActivos by mutableStateOf(true)

    fun iniciar(c: Context) {
        appCtx = c.applicationContext
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        temaNocheForzado = when (p.getInt("tema", 0)) { 1 -> false; 2 -> true; else -> null }
        sonidosActivos = p.getBoolean("sonidos", true)
        SonidosCosmos.activos = sonidosActivos
        abrirYRefrescar(c)
    }

    fun guardarTema(c: Context, noche: Boolean?) {
        temaNocheForzado = noche
        val v = when (noche) { false -> 1; true -> 2; null -> 0 }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("tema", v).apply()
    }

    fun guardarSonidos(c: Context, on: Boolean) {
        sonidosActivos = on
        SonidosCosmos.activos = on
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("sonidos", on).apply()
    }

    fun abrirYRefrescar(c: Context) {
        val dentro = runCatching { LaFamilia.familia.sesion.dentro }.getOrDefault(false)
        if (dentro) COLECCIONES.forEach { runCatching { LaFamilia.coleccion(it) } }
        refrescar(c)
    }

    fun sincronizarYa(c: Context, alTerminar: (String) -> Unit = {}) {
        if (sincronizando) return
        sincronizando = true
        thread(isDaemon = true) {
            val msg = runCatching {
                val dentro = LaFamilia.familia.sesion.dentro
                if (!dentro) {
                    LaFamilia.pideSesion()
                    "Inicia sesión en Polaris, Lyra u Orion para conectar la cuenta"
                } else {
                    COLECCIONES.forEach { runCatching { LaFamilia.coleccion(it) } }
                    val r = LaFamilia.sincronizaYa()
                    if (r.ok) "Sincronizado con tu cuenta ✓" else "Sin conexión ahora mismo"
                }
            }.getOrElse { "No se pudo sincronizar" }
            mainHandler.post {
                sincronizando = false
                ultimoAviso = msg
                refrescar(c)
                alTerminar(msg)
            }
        }
    }

    fun refrescar(c: Context) {
        val ctx = c.applicationContext
        val dentro = runCatching { LaFamilia.familia.sesion.dentro }.getOrDefault(false)
        val nodosTiempo = col("tiempo")
        val msPorRef = HashMap<String, Long>()
        val msPorDia = HashMap<String, Long>()

        for (n in nodosTiempo) {
            val ref = n.texto("ref")
            val tot = n.entero("total")
            if (ref.isNotBlank() && tot > 0L) msPorRef[ref] = (msPorRef[ref] ?: 0L) + tot
            n.campos.forEach { (k, v) ->
                if (k.length == 11 && k[0] == 'd' && k[5] == '-') {
                    val d = k.substring(1)
                    val ms = (v as? Number)?.toLong() ?: 0L
                    if (ms > 0L) msPorDia[d] = (msPorDia[d] ?: 0L) + ms
                }
            }
        }

        // Progreso real de lectura de Lyra
        val lecturaPorId = col("lectura").associateBy { it.ref }

        // Palabras por día de Nova
        val palPorDia = HashMap<String, Int>()
        for (n in col("palabras")) {
            n.campos.forEach { (k, v) ->
                if (k.length == 11 && k[0] == 'd' && k[5] == '-') {
                    val d = k.substring(1)
                    val cnt = (v as? Number)?.toInt() ?: 0
                    if (cnt > 0) palPorDia[d] = (palPorDia[d] ?: 0) + cnt
                }
            }
        }

        val lista = ArrayList<Obra>()

        // 1) Lyra (libros)
        for (n in col("libros")) {
            val t = n.texto("t").trim()
            if (t.isBlank()) continue
            val lec = lecturaPorId[n.ref]
            val frac = lec?.decimal("bestFrac")?.toFloat()?.takeIf { it > 0f }
                ?: n.decimal("pct").toFloat().let { if (it > 1f) it / 100f else it }
            val estado = EstadoObra.de(n.texto("estado"))
            lista += Obra(
                id = n.ref,
                mundo = Mundo.LYRA,
                coleccion = "libros",
                titulo = t,
                subtitulo = n.texto("au").ifBlank { "Libro" },
                estado = estado,
                progreso = if (estado == EstadoObra.TERMINADO) 1f else frac.coerceIn(0f, 1f),
                nota = n.entero("nota").toInt().coerceIn(0, 100),
                resena = n.texto("resena"),
                msJugados = msPorRef[n.ref] ?: 0L,
                ultima = Fechas.ms(n.entero("ul")),
                finalizado = Fechas.ms(n.entero("fin")),
                portadaArchivo = portadaDe(ctx, n.texto("portada")),
            )
        }

        // 2) Orion (juegos)
        for (n in col("juegos")) {
            val t = n.texto("t").trim()
            if (t.isBlank()) continue
            val estado = EstadoObra.de(n.texto("estado"))
            val ms = msPorRef[n.ref] ?: 0L
            val durH = n.entero("dh").toInt()
            val prog = when {
                estado == EstadoObra.TERMINADO -> 1f
                durH > 0 && ms > 0L -> (ms / 60_000f / durH).coerceIn(0f, 1f)
                else -> 0f
            }
            lista += Obra(
                id = n.ref,
                mundo = Mundo.ORION,
                coleccion = "juegos",
                titulo = t,
                subtitulo = n.texto("pl").ifBlank { "Juego" },
                estado = estado,
                progreso = prog,
                nota = n.entero("nota").toInt().coerceIn(0, 100),
                resena = n.texto("resena"),
                msJugados = ms,
                ultima = Fechas.ms(n.entero("ul")),
                finalizado = Fechas.ms(n.entero("fin")),
                portadaArchivo = portadaDe(ctx, n.texto("portada")),
            )
        }

        // 3) Nova (obras escritas)
        for (n in col("obras")) {
            val t = n.texto("t").trim()
            if (t.isBlank()) continue
            val estado = EstadoObra.de(n.texto("estado").ifBlank { "en_curso" })
            lista += Obra(
                id = n.ref,
                mundo = Mundo.NOVA,
                coleccion = "obras",
                titulo = t,
                subtitulo = "Manuscrito",
                estado = estado,
                progreso = if (estado == EstadoObra.TERMINADO) 1f else 0.5f,
                nota = n.entero("nota").toInt().coerceIn(0, 100),
                ultima = Fechas.ms(n.entero("ul")),
                finalizado = Fechas.ms(n.entero("fin")),
            )
        }

        // 4) Sirius (películas y series en "titulos")
        for (n in col("titulos")) {
            val t = n.texto("t").trim()
            if (t.isBlank()) continue
            val tipo = if (n.texto("tipo") == "tv") "Serie" else "Película"
            val estado = EstadoObra.de(n.texto("estado"))
            lista += Obra(
                id = n.ref,
                mundo = Mundo.SIRIUS,
                coleccion = "titulos",
                titulo = t,
                subtitulo = tipo,
                estado = estado,
                progreso = if (estado == EstadoObra.TERMINADO) 1f else 0f,
                nota = n.entero("nota").toInt().coerceIn(0, 100),
                resena = n.texto("resena"),
                msJugados = msPorRef[n.ref] ?: 0L,
                ultima = Fechas.ms(n.entero("ul")),
                finalizado = Fechas.ms(n.entero("fin")),
                portadaArchivo = portadaDe(ctx, n.texto("portada")),
            )
        }

        // Estadísticas de los últimos 7 días, racha y sellos del mes actual
        val hoy = LocalDate.now()
        val letras = arrayOf("L", "M", "X", "J", "V", "S", "D")
        val dias7 = (6 downTo 0).map { offset ->
            val f = hoy.minusDays(offset.toLong())
            val key = f.toString()
            val minTiempo = ((msPorDia[key] ?: 0L) / 60_000L).toInt()
            val minEsc = ((palPorDia[key] ?: 0) / 25).coerceAtMost(120)
            DiaSemana(letras[f.dayOfWeek.value - 1], f, minTiempo + minEsc)
        }
        val racha = calcularRacha(hoy, msPorDia, palPorDia)
        val sellos = (1..hoy.lengthOfMonth()).filter { d ->
            val key = hoy.withDayOfMonth(d).toString()
            (msPorDia[key] ?: 0L) >= 60_000L || (palPorDia[key] ?: 0) > 0
        }

        // Metas anuales desde "ajustes"
        val aj = col("ajustes").associateBy { it.ref }
        val mLib = aj["lectura"]?.entero("ano")?.toInt()?.takeIf { it > 0 } ?: 12
        val mJue = aj["reto_juegos"]?.entero("meta")?.toInt()?.takeIf { it > 0 } ?: 20

        mainHandler.post {
            conCuenta = dentro
            obras.clear()
            obras.addAll(lista.sortedByDescending { it.ultima })
            semana.clear()
            semana.addAll(dias7)
            sellosMes.clear()
            sellosMes.addAll(sellos)
            rachaDias = racha
            minutosSemana = dias7.sumOf { it.minutos }
            minutosHoy = dias7.lastOrNull()?.minutos ?: 0
            palabrasHoy = palPorDia[hoy.toString()] ?: 0
            metaLibros = mLib
            metaJuegos = mJue
        }
    }

    /** Cambia el estado de una obra directamente en [LaFamilia] (viaja a Polaris y a la app hermana). */
    fun cambiarEstado(c: Context, obra: Obra, nuevo: EstadoObra) {
        val ahora = System.currentTimeMillis()
        val campos = LinkedHashMap<String, Any?>()
        campos["estado"] = nuevo.clave
        campos["ul"] = ahora
        if (nuevo == EstadoObra.TERMINADO) campos["fin"] = ahora
        runCatching { LaFamilia.coleccion(obra.coleccion).cambia(obra.id, campos) }
        refrescar(c)
    }

    /** Guarda o actualiza la nota (0..100) directamente en [LaFamilia]. */
    fun ponerNota(c: Context, obra: Obra, nota: Int) {
        val n = nota.coerceIn(0, 100)
        runCatching { LaFamilia.coleccion(obra.coleccion).cambia(obra.id, mapOf("nota" to n.toLong())) }
        refrescar(c)
    }

    // ---------- Consultas derivadas ----------

    fun obrasDe(mundo: Mundo): List<Obra> = obras.filter { it.mundo == mundo }
    fun enCurso(): List<Obra> = obras.filter { it.estado == EstadoObra.EN_CURSO }
    fun mejoresValorados(): List<Obra> = obras.filter { it.nota > 0 }.sortedByDescending { it.nota }
    fun terminadosAno(mundo: Mundo, ano: Int = LocalDate.now().year): Int = obras.count { o ->
        o.mundo == mundo && o.estado == EstadoObra.TERMINADO && o.finalizado > 0L &&
            Instant.ofEpochMilli(o.finalizado).atZone(ZoneId.systemDefault()).year == ano
    }

    private fun col(nombre: String): List<Nodo> =
        runCatching { LaFamilia.coleccion(nombre).vivos() }.getOrDefault(emptyList())

    private fun portadaDe(c: Context, hash: String): String =
        if (hash.isBlank()) "" else runCatching { PortadasFamilia.archivo(c, hash) }.getOrDefault("")

    /** Calcula los días seguidos con actividad hasta [hoy] (o hasta ayer si hoy aún no empezaste). Pura y testeable. */
    fun calcularRacha(hoy: LocalDate, msPorDia: Map<String, Long>, palPorDia: Map<String, Int>): Int {
        fun activo(d: LocalDate): Boolean {
            val k = d.toString()
            return (msPorDia[k] ?: 0L) >= 60_000L || (palPorDia[k] ?: 0) > 0
        }
        var cur = if (activo(hoy)) hoy else hoy.minusDays(1)
        var n = 0
        while (activo(cur) && n < 3650) {
            n++
            cur = cur.minusDays(1)
        }
        return n
    }

    fun formatoMinutos(min: Int): String = when {
        min <= 0 -> "0 min"
        min < 60 -> "$min min"
        min % 60 == 0 -> "${min / 60} h"
        else -> "${min / 60} h ${min % 60} m"
    }

    fun formatoMs(ms: Long): String = formatoMinutos((ms / 60_000L).toInt())
}
