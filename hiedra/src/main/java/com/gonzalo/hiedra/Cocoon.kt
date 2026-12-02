package com.gonzalo.hiedra

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Integración silenciosa con Cocoon (CocoonFE / Cocoon Shell) para consolas portátiles Android (p. ej. AYN Thor).
 *
 * Cocoon escribe cada lanzamiento en `Cocoon/launch_debug.log`:
 *   [2026-09-09 20:57:27.909] [----] ══════ Launch: Loco Roco USA PSP-pSyPSP ══════
 *   [2026-09-09 20:57:27.914] [INFO] Game: … | File: Loco_Roco_USA_PSP-pSyPSP.iso
 *   [2026-09-09 20:57:27.915] [INFO] ROM URI: content://…/primary%3AROMs%2Fpsp%2F…
 *   [2026-09-09 20:57:27.916] [INFO] Player: PPSSPP (org.ppsspp.ppsspp/.PpssppActivity)
 *
 * Cruzando ese registro con el permiso «acceso al uso» de Android ([Uso]), Orion mide cuánto estuvo
 * delante cada emulador (o app) y acredita esos minutos al juego correspondiente en [Biblioteca],
 * usando una fuente externa idempotente (`cocoon:<dispositivo>`) para no sumar nunca tiempo doble
 * y sincronizarlo automáticamente con Polaris.
 */
object Cocoon {
    private const val PREFS = "hiedra_cocoon"
    private const val K_URI = "tree_uri"
    private const val K_NOMBRE = "tree_nombre"
    private const val K_ACTIVO = "activo"
    private const val K_ULTIMA = "ultima_sincro"
    private const val K_RESUMEN = "ultimo_resumen"
    private const val K_ALIASES = "alias_apps"
    private const val K_DE_ORION = "lanzados_por_orion"

    /** Margen generoso: un emulador puede quedar suspendido en Recientes varios días antes de retomarse. */
    const val MAX_SESION_MS = 21L * 24L * 3_600_000L

    /** Un lanzamiento leído de `Cocoon/launch_debug.log`. */
    data class Lanzamiento(
        val at: Long,
        val titulo: String,
        val sistema: String,
        val plataforma: String,
        val paquete: String,
        val archivo: String = "",
    )

    /** Un tramo continuo en el que un emulador o app estuvo en primer plano. */
    data class Tramo(val inicio: Long, val fin: Long)

    /**
     * Una app que ejecuta un juego concreto (p. ej. Banana Native, Peanuts Native, Ship of Harkinian)
     * y cuyo tiempo debe acreditarse a ese juego en lugar del nombre de la app.
     * [desde] marca desde cuándo se acredita a [tituloJuego] (al cambiar de juego, lo anterior queda intacto).
     */
    data class AliasApp(
        val paquete: String,
        val nombreApp: String,
        val tituloJuego: String,
        val plataforma: String = "Switch 2",
        val desde: Long = 0L,
    )

    /** Tiempo acreditado a un juego por Cocoon (días «AAAA-MM-DD» → ms). */
    data class Registro(
        val titulo: String,
        val sistema: String,
        val plataforma: String,
        val archivo: String = "",
        val paquete: String = "",
        val dias: Map<String, Long> = emptyMap(),
        val totalMs: Long = 0L,
        val ultima: Long = 0L,
        val esAliasApp: Boolean = false,
    )

    data class ResultadoSincro(val juegosActualizados: Int, val juegosNuevos: Int, val minutosDetectados: Int, val mensaje: String)

    // ---------------------------------------------------------------- preferencias locales

    private fun p(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun carpetaUri(c: Context): String = p(c).getString(K_URI, "").orEmpty()
    fun carpetaNombre(c: Context): String = p(c).getString(K_NOMBRE, "").orEmpty()
    fun activo(c: Context): Boolean = (carpetaUri(c).isNotBlank() && p(c).getBoolean(K_ACTIVO, true)) || aliases(c).isNotEmpty()
    fun activoCarpeta(c: Context): Boolean = carpetaUri(c).isNotBlank() && p(c).getBoolean(K_ACTIVO, true)
    fun ultimaSincro(c: Context): Long = p(c).getLong(K_ULTIMA, 0L)
    fun ultimoResumen(c: Context): String = p(c).getString(K_RESUMEN, "").orEmpty()

    fun aliases(c: Context): List<AliasApp> = runCatching {
        val raw = p(c).getString(K_ALIASES, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val pkg = o.optString("pkg").trim()
            val juego = o.optString("juego").trim()
            if (pkg.isBlank() || juego.isBlank()) null
            else AliasApp(pkg, o.optString("app", pkg), juego, o.optString("plat", "Switch 2"), o.optLong("desde", 0L))
        }
    }.getOrDefault(emptyList())

    fun guardarAlias(c: Context, alias: AliasApp) {
        val lista = aliases(c).filterNot { it.paquete == alias.paquete } + alias
        val arr = JSONArray()
        lista.forEach { a ->
            arr.put(JSONObject().put("pkg", a.paquete).put("app", a.nombreApp).put("juego", a.tituloJuego).put("plat", a.plataforma).put("desde", a.desde))
        }
        p(c).edit().putString(K_ALIASES, arr.toString()).apply()
        CocoonWorker.programar(c)
    }

    fun quitarAlias(c: Context, paquete: String) {
        val lista = aliases(c).filterNot { it.paquete == paquete }
        val arr = JSONArray()
        lista.forEach { a ->
            arr.put(JSONObject().put("pkg", a.paquete).put("app", a.nombreApp).put("juego", a.tituloJuego).put("plat", a.plataforma).put("desde", a.desde))
        }
        p(c).edit().putString(K_ALIASES, arr.toString()).apply()
        if (!activo(c)) CocoonWorker.cancelar(c)
    }

    /**
     * Lo que lanza el propio Orion (paquete → cuándo): esas sesiones ya las cuenta Orion con su reloj. Sin apuntarlas, si un emulador
     * lo había usado antes Cocoon, el rato de un juego abierto DESDE ORION en ese mismo emulador se le sumaba además al último juego que
     * lanzó Cocoon en él (hasta tres semanas después): horas de más en un juego que no se estaba jugando.
     */
    fun apuntaLanzadoPorOrion(c: Context, paquete: String, cuando: Long = System.currentTimeMillis()) {
        if (paquete.isBlank() || !activo(c)) return
        runCatching {
            val o = JSONObject(p(c).getString(K_DE_ORION, "").orEmpty().ifBlank { "{}" })
            val a = (o.optJSONArray(paquete) ?: JSONArray()).let { v -> (0 until v.length()).map { v.optLong(it) } } + cuando
            o.put(paquete, JSONArray(a.filter { cuando - it <= MAX_SESION_MS }.takeLast(40)))
            p(c).edit().putString(K_DE_ORION, o.toString()).apply()
        }
    }

    fun lanzadosPorOrion(c: Context): Map<String, List<Long>> = runCatching {
        val o = JSONObject(p(c).getString(K_DE_ORION, "").orEmpty().ifBlank { "{}" })
        o.keys().asSequence().associateWith { k -> o.optJSONArray(k)?.let { v -> (0 until v.length()).map { v.optLong(it) } }.orEmpty() }
    }.getOrDefault(emptyMap())

    fun vincularCarpeta(c: Context, uri: Uri, nombre: String) {
        p(c).edit()
            .putString(K_URI, uri.toString())
            .putString(K_NOMBRE, nombre.ifBlank { "Cocoon" })
            .putBoolean(K_ACTIVO, true)
            .apply()
        CocoonWorker.programar(c)
    }

    fun ponerActivo(c: Context, on: Boolean) {
        p(c).edit().putBoolean(K_ACTIVO, on).apply()
        if (activo(c)) CocoonWorker.programar(c) else CocoonWorker.cancelar(c)
    }

    fun desvincular(c: Context) {
        p(c).edit().remove(K_URI).remove(K_NOMBRE).putBoolean(K_ACTIVO, false).remove(K_RESUMEN).apply()
        if (!activo(c)) CocoonWorker.cancelar(c)
    }

    private fun guardarEstado(c: Context, resumen: String) {
        p(c).edit().putLong(K_ULTIMA, System.currentTimeMillis()).putString(K_RESUMEN, resumen).apply()
    }

    // ---------------------------------------------------------------- parser de launch_debug.log (puro, testeable)

    private val RE_TS = Regex("""^\[(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})(?:\.\d+)?]""")
    private val RE_LAUNCH = Regex("""(?:Launch|Swap):\s*(.+?)\s*═+\s*$""")
    private val RE_FILE = Regex("""File:\s*(.+?)\s*$""")
    private val RE_ROM_ENC = Regex("""ROMs%2F([^%/]+)%2F""", RegexOption.IGNORE_CASE)
    private val RE_ROM_RAW = Regex("""ROMs/([^/]+)/""", RegexOption.IGNORE_CASE)
    private val RE_PLAYER = Regex("""Player:.*\(([a-zA-Z0-9_.]+)/""")
    private val RE_EXT = Regex("""\.(iso|nsp|xci|nds|3ds|cia|cci|cxi|zcci|zcxi|zcia|3dsx|z3dsx|bcci|bcxi|bcia|chd|cso|rvz|wbfs|gba|gbc|gb|nes|sfc|smc|z64|n64|v64|md|bin|cue|pbp|zip|7z|rar|pcgame)$""", RegexOption.IGNORE_CASE)

    private val RE_EXT_CUALQUIERA = Regex("""\.[A-Za-z0-9]{1,5}$""")
    private val RE_URI = Regex("""ROM URI:\s*(\S+)""")

    /** De la dirección de una ROM, la carpeta (de la más cercana al archivo hacia arriba) que es un sistema conocido; null si ninguna. */
    internal fun carpetaConocida(uri: String): String? {
        val ruta = runCatching { java.net.URLDecoder.decode(uri, "UTF-8") }.getOrDefault(uri).substringAfterLast(':')
        return ruta.split('/').filter { it.isNotBlank() }.dropLast(1).asReversed().firstOrNull { mapearSistema(it).first.isNotBlank() }
    }

    /** Analiza `Cocoon/launch_debug.log` y devuelve los lanzamientos ordenados cronológicamente. */
    fun analizarLog(texto: String): List<Lanzamiento> {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val out = ArrayList<Lanzamiento>()
        var at = 0L
        var titulo: String? = null
        var archivo = ""
        var carpetaSistema = ""
        var paquete: String? = null

        fun volcar() {
            val t = titulo
            val pkg = paquete
            if (t != null && pkg != null && at > 0L) {
                val (sisId, platNombre) = mapearSistema(carpetaSistema)
                out += Lanzamiento(
                    at = at,
                    titulo = limpiarTitulo(t),
                    sistema = sisId,
                    plataforma = platNombre,
                    paquete = pkg,
                    // (sin la extensión, sea la que sea: así la clave de la ROM es la misma que le pone Orion al añadirla. Con la lista
                    // cerrada de extensiones, un «Juego.cci» o «.zcci» —los formatos de 3DS que usa Azahar ahora— se quedaba con ella
                    // y no casaba con la ROM que ya tenías en Orion)
                    archivo = archivo.replace(RE_EXT_CUALQUIERA, "").trim(),
                )
            }
            titulo = null; archivo = ""; carpetaSistema = ""; paquete = null
        }

        for (linea in texto.lineSequence()) {
            val l = RE_LAUNCH.find(linea)
            if (l != null) {
                volcar()
                at = RE_TS.find(linea)?.groupValues?.get(1)?.let { runCatching { fmt.parse(it)?.time }.getOrNull() } ?: 0L
                titulo = l.groupValues[1].trim()
                continue
            }
            if (titulo == null) continue
            if (archivo.isEmpty()) RE_FILE.find(linea)?.let { archivo = it.groupValues[1].trim() }
            if (carpetaSistema.isEmpty()) {
                RE_ROM_ENC.find(linea)?.let { carpetaSistema = runCatching { java.net.URLDecoder.decode(it.groupValues[1], "UTF-8") }.getOrDefault(it.groupValues[1]) }
                    ?: RE_ROM_RAW.find(linea)?.let { carpetaSistema = it.groupValues[1] }
            }
            // Si tus ROMs no cuelgan de una carpeta «ROMs» (p. ej. «Juegos/psp/…»), el sistema es la carpeta más cercana al archivo que
            // Orion reconozca como sistema. Antes esos juegos quedaban sin sistema («Emulación») y sin su ROM enlazada.
            if (carpetaSistema.isEmpty()) RE_URI.find(linea)?.let { m -> carpetaConocida(m.groupValues[1])?.let { carpetaSistema = it } }
            if (paquete == null) RE_PLAYER.find(linea)?.let { paquete = it.groupValues[1] }
        }
        volcar()
        return out.sortedBy { it.at }
    }

    /** Limpia etiquetas de escena, región y extensión: `"Loco Roco (USA) [PSP-pSyPSP].iso"` → `"Loco Roco"`. */
    fun limpiarTitulo(raw: String): String {
        var s = raw.replace('_', ' ')
        s = s.replace(Regex("""\s*[\[(][^\])]*[\])]"""), "")
        s = s.replace(RE_EXT, "")
        s = s.replace(Regex("""\s+(USA|EUR|JPN|PAL|NTSC-?[UJ]?|US|EU|JP)(\s+.*)?$"""), "")
        s = s.replace(Regex("""\s+[A-Z0-9]{2,5}-[A-Za-z0-9]+$"""), "")
        s = s.replace(" - ", ": ")
        return s.replace(Regex("""\s{2,}"""), " ").trim().ifEmpty { raw.trim() }
    }

    /** Convierte el nombre de carpeta de Cocoon al id de [Catalogo] (si existe) y a un nombre legible de plataforma. */
    fun mapearSistema(carpeta: String): Pair<String, String> {
        val k = carpeta.trim().lowercase()
        return when {
            k.isBlank() -> "" to "Emulación"
            k in setOf("steam", "gamenative", "windows", "pc") -> "" to "PC"
            k == "android" -> "" to "Android"
            k in setOf("n3ds", "3ds", "nintendo 3ds") -> "n3ds" to "3DS"
            k in setOf("nds", "ds", "nintendo ds") -> "nds" to "NDS"
            k in setOf("gba", "game boy advance", "gameboyadvance") -> "gba" to "GBA"
            k in setOf("gbc", "game boy color") -> "gbc" to "GBC"
            k in setOf("gb", "game boy") -> "gb" to "GB"
            k in setOf("ps2", "playstation 2") -> "ps2" to "PS2"
            k in setOf("psx", "ps1", "psone", "playstation") -> "psx" to "PS1"
            k in setOf("psp", "playstation portable") -> "psp" to "PSP"
            k in setOf("psvita", "vita", "playstation vita") -> "psvita" to "PS Vita"
            k in setOf("gc", "ngc", "gamecube") -> "gc" to "GameCube"
            k in setOf("wii") -> "wii" to "Wii"
            k in setOf("wiiu", "wii u") -> "wiiu" to "Wii U"
            k in setOf("switch", "nswitch", "nintendo switch") -> "switch" to "Switch"
            k in setOf("switch2", "switch 2", "ns2", "nintendo switch 2", "banananative", "banana native", "peanutsnative", "peanuts native", "swap2", "swap2native", "hokkaido") -> "switch2" to "Switch 2"
            k in setOf("n64", "nintendo 64") -> "n64" to "N64"
            k in setOf("snes", "sfc", "super nintendo") -> "snes" to "SNES"
            k in setOf("nes", "fc", "famicom") -> "nes" to "NES"
            k in setOf("dc", "dreamcast") -> "dreamcast" to "Dreamcast"
            k in setOf("saturn") -> "saturn" to "Saturn"
            k in setOf("megadrive", "genesis", "md") -> "megadrive" to "Mega Drive"
            k in setOf("mastersystem", "sms") -> "mastersystem" to "Master System"
            k in setOf("gamegear", "gg") -> "gamegear" to "Game Gear"
            k in setOf("pcengine", "pce", "tg16") -> "pcengine" to "PC Engine"
            k in setOf("neogeo", "neo geo") -> "neogeo" to "Neo Geo"
            k in setOf("arcade", "mame") -> "arcade" to "Arcade"
            k in setOf("fbneo", "fba") -> "fbneo" to "FBNeo"
            else -> {
                val norm = Catalogo.norm(carpeta)
                val cat = Catalogo.sistemas.firstOrNull { it.id == norm || norm in it.alias }
                if (cat != null) cat.id to cat.corto else "" to carpeta.trim().take(32)
            }
        }
    }

    /** Nombres de apps lanzadoras/contenedoras que nunca deberían aparecer como título de un juego. */
    private val CONTENEDORES = setOf(
        "banananative", "peanutsnative", "peanutnative", "swap2native", "hokkaido",
        "gamenative", "gamehub", "gamehublite", "winlator", "droiddeck", "cocoon", "cocoonshell"
    )

    /** ¿Es [titulo] el nombre genérico de un contenedor (p. ej. «Banana Native») y no un juego real? */
    fun esNombreContenedor(titulo: String): Boolean {
        val n = Catalogo.norm(titulo)
        return n.isEmpty() || n in CONTENEDORES
    }

    /**
     * Clave estable que identifica a este juego en [Juego.otrasClaves] aunque el usuario le cambie el nombre en Orion.
     * Viaja con la cuenta, así que renombrar un juego en el móvil o en la consola nunca rompe el seguimiento.
     */
    fun claveCocoon(reg: Registro): String {
        val base = Catalogo.norm(if (reg.esAliasApp) reg.titulo else reg.archivo.ifBlank { reg.titulo })
        val prefijo = if (reg.esAliasApp) "alias" else reg.sistema.ifBlank { Catalogo.norm(reg.plataforma).ifBlank { "emu" } }
        return "cocoon:$prefijo:$base"
    }

    // ---------------------------------------------------------------- atribución de tramos a juegos (pura, testeable)

    private val DIA_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    /** Divide un tramo `[inicio, fin]` por días locales (`AAAA-MM-DD`) y suma milisegundos en [dest]. */
    fun sumarTramoPorDias(dest: MutableMap<String, Long>, inicio: Long, fin: Long, zona: ZoneId = ZoneId.systemDefault()) {
        if (fin <= inicio) return
        var cur = inicio
        while (cur < fin) {
            val zdt = Instant.ofEpochMilli(cur).atZone(zona)
            val dia = zdt.toLocalDate()
            val finDia = dia.plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli()
            val hasta = minOf(fin, finDia)
            val clave = dia.format(DIA_FMT)
            dest[clave] = (dest[clave] ?: 0L) + (hasta - cur)
            cur = hasta
        }
    }

    /**
     * Atribuye cada tramo en primer plano de un paquete (emulador o app) al último juego
     * lanzado por Cocoon en ese paquete. Si hay un `Swap:` o nuevo `Launch:` en medio del tramo,
     * lo parte en ese instante para repartir bien el tiempo entre ambos juegos.
     *
     * Para apps contenedoras (como Banana Native):
     * - Si Cocoon registró un lanzamiento con título real de juego (acceso directo por juego), se usa ese juego.
     * - Si el lanzamiento era solo el nombre genérico de la app («Banana Native») o se abrió sin pasar por Cocoon,
     *   se acredita al juego configurado en [aliases] para ese paquete (si lo hay) y nunca se crea una ficha «Banana Native».
     */
    fun atribuir(
        lanzamientos: List<Lanzamiento>,
        tramosPorPaquete: Map<String, List<Tramo>>,
        zona: ZoneId = ZoneId.systemDefault(),
        aliases: List<AliasApp> = emptyList(),
        /** Cuándo abrió el propio Orion cada paquete ([lanzadosPorOrion]): desde ahí y hasta el siguiente lanzamiento de Cocoon, no es de Cocoon. */
        deOrion: Map<String, List<Long>> = emptyMap(),
    ): List<Registro> {
        val porPkg = lanzamientos.groupBy { it.paquete }
        val aliasPorPkg = aliases.associateBy { it.paquete }
        data class Clave(val titulo: String, val sistema: String, val plataforma: String, val esAlias: Boolean)
        val diasPorJuego = LinkedHashMap<Clave, HashMap<String, Long>>()
        val ultimaPorJuego = HashMap<Clave, Long>()
        val metaPorJuego = HashMap<Clave, Pair<String, String>>() // archivo, paquete

        for ((pkg, lista) in tramosPorPaquete) {
            val ls = porPkg[pkg].orEmpty()
            val alias = aliasPorPkg[pkg]
            if (ls.isEmpty() && alias == null) continue
            val propios = deOrion[pkg].orEmpty()

            for (tramo in lista) {
                if (tramo.fin <= tramo.inicio) continue
                val cortes = (ls.map { it.at } + propios).filter { it > tramo.inicio + 60_000L && it < tramo.fin }.distinct().sorted()
                val limites = listOf(tramo.inicio) + cortes + tramo.fin
                for (i in 0 until limites.size - 1) {
                    val a = limites[i]; val b = limites[i + 1]
                    if (b <= a) continue
                    val l = ls.lastOrNull { it.at <= a + 60_000L && (a - it.at) <= MAX_SESION_MS }
                    // Lo último que abrió este paquete fue Orion (después que Cocoon): ese rato ya lo cuenta Orion en su juego
                    val deOrionAqui = propios.lastOrNull { it <= a + 60_000L }
                    if (deOrionAqui != null && (l == null || deOrionAqui > l.at)) continue

                    if (l != null && !esNombreContenedor(l.titulo)) {
                        val clave = Clave(l.titulo, l.sistema, l.plataforma, esAlias = false)
                        sumarTramoPorDias(diasPorJuego.getOrPut(clave) { HashMap() }, a, b, zona)
                        ultimaPorJuego[clave] = maxOf(ultimaPorJuego[clave] ?: 0L, b)
                        if (clave !in metaPorJuego) metaPorJuego[clave] = l.archivo to l.paquete
                    } else if (alias != null) {
                        val inicioEfectivo = maxOf(a, alias.desde)
                        if (b <= inicioEfectivo) continue
                        val (sisAlias, platAlias) = mapearSistema(alias.plataforma)
                        val clave = Clave(alias.tituloJuego, sisAlias, alias.plataforma.ifBlank { platAlias }, esAlias = true)
                        sumarTramoPorDias(diasPorJuego.getOrPut(clave) { HashMap() }, inicioEfectivo, b, zona)
                        ultimaPorJuego[clave] = maxOf(ultimaPorJuego[clave] ?: 0L, b)
                        if (clave !in metaPorJuego) metaPorJuego[clave] = "" to pkg
                    }
                }
            }
        }

        return diasPorJuego.mapNotNull { (clave, dias) ->
            // Filtrar días con menos de 30 segundos para evitar ruido de aperturas accidentales
            val filtrados = dias.filterValues { it >= 30_000L }
            if (filtrados.isEmpty()) null
            else {
                val meta = metaPorJuego[clave]
                Registro(
                    titulo = clave.titulo,
                    sistema = clave.sistema,
                    plataforma = clave.plataforma,
                    archivo = meta?.first.orEmpty(),
                    paquete = meta?.second.orEmpty(),
                    dias = filtrados,
                    totalMs = filtrados.values.sum(),
                    ultima = ultimaPorJuego[clave] ?: 0L,
                    esAliasApp = clave.esAlias,
                )
            }
        }
    }

    // ---------------------------------------------------------------- lectura de UsageStats y SAF

    /** Construye los tramos en primer plano de los paquetes pedidos durante los últimos [dias]. */
    fun tramosDeUso(c: Context, paquetes: Set<String>, dias: Int = 7, ahora: Long = System.currentTimeMillis()): Map<String, List<Tramo>> {
        if (paquetes.isEmpty() || !Uso.permitido(c)) return emptyMap()
        val desde = ahora - dias.toLong() * 86_400_000L
        val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val ev = runCatching { usm.queryEvents(desde - 60_000L, ahora) }.getOrNull() ?: return emptyMap()

        val pasosPorPkg = HashMap<String, ArrayList<Uso.Paso>>()
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            val pkg = e.packageName ?: continue
            if (pkg !in paquetes) continue
            val clase = e.className ?: ""
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> pasosPorPkg.getOrPut(pkg) { ArrayList() }.add(Uso.Paso(e.timeStamp, true, clase))
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> pasosPorPkg.getOrPut(pkg) { ArrayList() }.add(Uso.Paso(e.timeStamp, false, clase))
            }
        }

        return pasosPorPkg.mapValues { (_, pasos) -> tramosDesdePasos(pasos, desde, ahora) }.filterValues { it.isNotEmpty() }
    }

    /** Convierte pasos `ACTIVITY_RESUMED` / `PAUSED` en tramos continuos (múltiples actividades del mismo paquete no cortan el tramo). */
    fun tramosDesdePasos(pasos: List<Uso.Paso>, desde: Long, hasta: Long): List<Tramo> {
        if (pasos.isEmpty() || hasta <= desde) return emptyList()
        val out = ArrayList<Tramo>()
        val activas = HashSet<String>()
        var inicio: Long? = null
        var algunDelante = false
        for (p in pasos.sortedBy { it.t }) {
            val t = p.t.coerceIn(desde, hasta)
            if (p.delante) {
                algunDelante = true
                if (activas.add(p.clase) && inicio == null) inicio = t
            } else {
                if (!algunDelante && inicio == null && out.isEmpty() && t > desde) {
                    out += Tramo(desde, t)
                    continue
                }
                activas.remove(p.clase)
                if (activas.isEmpty()) {
                    inicio?.let { if (t > it) out += Tramo(it, t) }
                    inicio = null
                }
            }
        }
        inicio?.let { if (hasta > it) out += Tramo(it, hasta) }
        return out
    }

    /** Lee `launch_debug.log` dentro de la carpeta `Cocoon/` concedida por el usuario (SAF). */
    fun leerLog(c: Context, tree: Uri): String? = runCatching {
        val docId = DocumentsContract.getTreeDocumentId(tree)
        val hijos = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        c.contentResolver.query(hijos, cols, null, null, null)?.use { cur ->
            while (cur.moveToNext()) {
                if (cur.getString(1).equals("launch_debug.log", ignoreCase = true)) {
                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(tree, cur.getString(0))
                    return c.contentResolver.openInputStream(fileUri)?.use { it.bufferedReader().readText() }
                }
            }
        }
        null
    }.getOrNull()

    // ---------------------------------------------------------------- aplicar en Biblioteca + sincronizar con Polaris

    /**
     * Sincroniza los lanzamientos recientes de Cocoon con [Biblioteca] y sube a Polaris si hubo cambios.
     * Seguro para llamarse desde un hilo en segundo plano (`CocoonWorker` o `MainActivity.onStart`).
     */
    fun sincronizar(c: Context): ResultadoSincro {
        if (!activo(c)) return ResultadoSincro(0, 0, 0, "Cocoon desactivado")
        if (!Uso.permitido(c)) {
            val r = ResultadoSincro(0, 0, 0, "Falta el permiso «acceso al uso» de Android")
            guardarEstado(c, r.mensaje)
            return r
        }
        val listaAliases = aliases(c)
        val lanzamientos = if (activoCarpeta(c)) {
            val texto = leerLog(c, Uri.parse(carpetaUri(c)))
            if (texto == null && listaAliases.isEmpty()) {
                val r = ResultadoSincro(0, 0, 0, "No se encontró launch_debug.log en la carpeta elegida")
                guardarEstado(c, r.mensaje)
                return r
            }
            texto?.let { analizarLog(it) }.orEmpty()
        } else {
            emptyList()
        }
        if (lanzamientos.isEmpty() && listaAliases.isEmpty()) {
            val r = ResultadoSincro(0, 0, 0, "Sin lanzamientos registrados en Cocoon todavía")
            guardarEstado(c, r.mensaje)
            return r
        }
        val paquetes = (lanzamientos.map { it.paquete } + listaAliases.map { it.paquete }).toSet()
        val tramos = tramosDeUso(c, paquetes, dias = 7)
        val registros = atribuir(lanzamientos, tramos, aliases = listaAliases, deOrion = lanzadosPorOrion(c))
        val res = aplicarRegistros(c, registros)
        guardarEstado(c, res.mensaje)
        return res
    }

    /** Aplica una lista de [Registro] en [Biblioteca] usando la fuente idempotente `cocoon:<dispositivo>`. */
    fun aplicarRegistros(c: Context, registros: List<Registro>): ResultadoSincro {
        if (registros.isEmpty()) return ResultadoSincro(0, 0, 0, "Sin sesiones nuevas")
        if (!Biblioteca.cargada) iniciar(c)
        val fuente = Fuentes.cocoon(Cuenta.dispositivo)
        var actualizados = 0
        var nuevos = 0
        var msTotales = 0L

        for (reg in registros) {
            if (esNombreContenedor(reg.titulo)) continue
            val msReg = maxOf(reg.totalMs, reg.dias.values.sum())
            if (msReg < 30_000L) continue
            msTotales += msReg

            val lanzadorRom = if (!reg.esAliasApp && reg.sistema.isNotBlank() && reg.archivo.isNotBlank()) Lanzador.rom(reg.sistema, reg.archivo) else null
            val lanzadorApp = if (!reg.esAliasApp && reg.plataforma == "Android" && reg.paquete.isNotBlank()) Lanzador.app(reg.paquete) else null
            val claveEstable = claveCocoon(reg)
            val claveTit = claveFicha(reg.titulo)
            val clavePrincipal = lanzadorRom?.clave ?: lanzadorApp?.clave ?: claveEstable

            // Buscar por clave estable primero: así aunque el usuario renombre el juego en Orion, sigue siendo el mismo juego
            var juego = Biblioteca.porClave(claveEstable)
                ?: lanzadorRom?.let { Biblioteca.porClave(it.clave) }
                ?: lanzadorApp?.let { Biblioteca.porClave(it.clave) }
                ?: Biblioteca.porClave(claveTit)
                ?: Biblioteca.porTitulo(reg.titulo)

            val esNuevo = juego == null
            if (juego == null) {
                if (Biblioteca.loBorraste(clavePrincipal, reg.titulo) || Biblioteca.loBorraste(claveEstable, reg.titulo)) continue
                juego = nuevoJuego(
                    titulo = reg.titulo,
                    plataforma = reg.plataforma,
                    lanzador = lanzadorRom ?: lanzadorApp,
                    anadido = if (reg.ultima > 0L) reg.ultima else System.currentTimeMillis(),
                ).copy(estado = Estado.JUGANDO)
                nuevos++
            }

            val prev = juego.externa(fuente)
            val diasNuevos = (prev.dias.keys + reg.dias.keys).associateWith { d ->
                maxOf(prev.dias[d] ?: 0L, reg.dias[d] ?: 0L)
            }
            val totalNuevo = maxOf(prev.ms, reg.totalMs, diasNuevos.values.sum())
            val vecesNuevo = maxOf(prev.veces, diasNuevos.size.coerceAtLeast(1))
            val horasNuevas = Horas(ms = totalNuevo, veces = vecesNuevo, dias = diasNuevos)

            val cambioHoras = horasNuevas != prev
            val nuevaUltima = maxOf(juego.ultima, reg.ultima)
            val nuevoEstado = if (juego.estado == Estado.PENDIENTE) Estado.JUGANDO else juego.estado
            var actualizado = juego
            if (lanzadorRom != null && actualizado.lanzadores.none { it.clave == lanzadorRom.clave }) {
                actualizado = actualizado.conLanzador(lanzadorRom)
            } else if (lanzadorApp != null && actualizado.lanzadores.none { it.clave == lanzadorApp.clave }) {
                actualizado = actualizado.conLanzador(lanzadorApp)
            }
            // Guardar siempre claveEstable y claveTit en otrasClaves para blindar el seguimiento frente a cambios de nombre
            val clavesLanzadores = actualizado.lanzadores.map { it.clave }.toSet()
            val nuevasOtrasClaves = (actualizado.otrasClaves + listOf(claveEstable, claveTit))
                .filter { it.isNotBlank() && it !in clavesLanzadores }
                .distinct()
            val cambioClaves = nuevasOtrasClaves != actualizado.otrasClaves

            if (cambioHoras || nuevaUltima != juego.ultima || nuevoEstado != juego.estado || actualizado.lanzadores != juego.lanzadores || cambioClaves || esNuevo) {
                val externas = actualizado.externas.toMutableMap().apply { put(fuente, horasNuevas) }
                val finalJuego = actualizado.copy(
                    estado = nuevoEstado,
                    ultima = nuevaUltima,
                    otrasClaves = nuevasOtrasClaves,
                    externas = externas,
                )
                Biblioteca.poner(finalJuego)
                actualizados++
            }
        }

        if (actualizados > 0) {
            Widgets.pedir(c)
            if (Cuenta.vinculada) runCatching { kotlinx.coroutines.runBlocking { SincroP.subir(c, forzar = true) } }
        }

        val mins = (msTotales / 60_000L).toInt()
        val msg = when {
            actualizados == 0 -> "Todo al día (${registros.size} ${if (registros.size == 1) "juego" else "juegos"} revisados)"
            nuevos > 0 -> "$actualizados ${if (actualizados == 1) "juego actualizado" else "juegos actualizados"} ($nuevos nuevos · $mins min)"
            else -> "$actualizados ${if (actualizados == 1) "juego actualizado" else "juegos actualizados"} ($mins min)"
        }
        return ResultadoSincro(actualizados, nuevos, mins, msg)
    }

    // ---------------------------------------------------------------- importación de historial previo (JSON / SQLite)

    private val TITLE_KEYS = listOf("title", "name", "gameName", "game_name", "romName", "rom_name")
    private val PLATFORM_KEYS = listOf("platform", "system", "console", "systemName", "system_name", "platformName", "platform_name")
    private val START_KEYS = listOf("start", "startTime", "start_time", "startedAt", "started_at", "timestamp", "date")
    private val END_KEYS = listOf("end", "endTime", "end_time", "endedAt", "ended_at")
    private val TOTAL_KEYS = listOf("totalPlayTimeMs", "playTimeMs", "playtime_ms", "durationMs", "duration_ms", "totalPlayTime", "playTime", "playtime", "duration", "totalSeconds", "seconds")
    private val GAME_REF_KEYS = listOf("game", "gameId", "game_id", "romId", "rom_id")

    /** Importa un archivo de historial de Cocoon (JSON o base de datos SQLite) y lo aplica en [Biblioteca]. */
    fun importarHistorial(c: Context, uri: Uri): ResultadoSincro = runCatching {
        val bytes = c.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return ResultadoSincro(0, 0, 0, "No se pudo leer el archivo")
        val registros = if (bytes.size >= 16 && String(bytes, 0, 15, Charsets.US_ASCII) == "SQLite format 3") {
            analizarSqlite(c, bytes)
        } else {
            analizarHistorialJson(bytes.decodeToString())
        }
        if (registros.isEmpty()) ResultadoSincro(0, 0, 0, "No se encontraron horas de juego en ese archivo")
        else aplicarRegistros(c, registros)
    }.getOrElse { ResultadoSincro(0, 0, 0, "No se pudo importar: ${it.message ?: "formato no reconocido"}") }

    fun analizarHistorialJson(texto: String): List<Registro> {
        val trim = texto.trim()
        val raiz: Any = when {
            trim.startsWith("[") -> JSONArray(trim)
            trim.startsWith("{") -> JSONObject(trim)
            else -> return emptyList()
        }
        return extraerDeJson(raiz)
    }

    private fun analizarSqlite(c: Context, bytes: ByteArray): List<Registro> {
        val tmp = File(c.cacheDir, "cocoon_hist_import.db").apply { writeBytes(bytes) }
        return try {
            val arr = JSONArray()
            SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val tablas = ArrayList<String>()
                db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cur ->
                    while (cur.moveToNext()) {
                        val t = cur.getString(0)
                        if (!t.startsWith("sqlite_") && t != "android_metadata") tablas += t
                    }
                }
                for (t in tablas) {
                    db.rawQuery("SELECT * FROM \"$t\" LIMIT 20000", null).use { cur ->
                        while (cur.moveToNext()) {
                            val o = JSONObject()
                            for (i in 0 until cur.columnCount) {
                                when (cur.getType(i)) {
                                    android.database.Cursor.FIELD_TYPE_INTEGER -> o.put(cur.getColumnName(i), cur.getLong(i))
                                    android.database.Cursor.FIELD_TYPE_FLOAT -> o.put(cur.getColumnName(i), cur.getDouble(i))
                                    android.database.Cursor.FIELD_TYPE_STRING -> o.put(cur.getColumnName(i), cur.getString(i))
                                }
                            }
                            arr.put(o)
                        }
                    }
                }
            }
            extraerDeJson(arr)
        } finally {
            tmp.delete()
        }
    }

    private fun extraerDeJson(raiz: Any): List<Registro> {
        val objetos = ArrayList<JSONObject>()
        fun recorrer(n: Any?) {
            when (n) {
                is JSONObject -> { objetos += n; n.keys().forEach { recorrer(n.opt(it)) } }
                is JSONArray -> for (i in 0 until n.length()) recorrer(n.opt(i))
            }
        }
        recorrer(raiz)

        val porId = HashMap<String, Pair<String, String>>()
        for (o in objetos) {
            val t = strDe(o, TITLE_KEYS) ?: continue
            val id = o.opt("id")?.toString() ?: o.opt("_id")?.toString() ?: o.opt("uuid")?.toString()
            if (id != null) porId[id] = t to (strDe(o, PLATFORM_KEYS) ?: "")
        }

        val zona = ZoneId.systemDefault()
        val parciales = ArrayList<Registro>()
        for (o in objetos) {
            var titulo = strDe(o, TITLE_KEYS)
            var platRaw = strDe(o, PLATFORM_KEYS) ?: ""
            if (titulo == null) {
                val nested = GAME_REF_KEYS.firstNotNullOfOrNull { o.optJSONObject(it) }
                val ref = GAME_REF_KEYS.firstNotNullOfOrNull { k -> o.opt(k)?.takeIf { it !is JSONObject }?.toString() }
                if (nested != null) {
                    titulo = strDe(nested, TITLE_KEYS)
                    platRaw = strDe(nested, PLATFORM_KEYS) ?: platRaw
                } else if (ref != null) {
                    porId[ref]?.let { titulo = it.first; if (platRaw.isBlank()) platRaw = it.second }
                }
            }
            if (titulo == null) continue
            val (sis, plat) = mapearSistema(platRaw)
            val inicio = tiempoDe(o, START_KEYS)
            if (inicio != null) {
                val fin = tiempoDe(o, END_KEYS)
                val ms = when {
                    fin != null && fin > inicio -> fin - inicio
                    else -> duracionMsDe(o) ?: 0L
                }
                if (ms >= 60_000L) {
                    val dia = Instant.ofEpochMilli(inicio).atZone(zona).toLocalDate().format(DIA_FMT)
                    parciales += Registro(limpiarTitulo(titulo!!), sis, plat, dias = mapOf(dia to ms), totalMs = ms, ultima = inicio + ms)
                }
            } else {
                val ms = duracionMsDe(o) ?: continue
                if (ms >= 60_000L) parciales += Registro(limpiarTitulo(titulo!!), sis, plat, totalMs = ms)
            }
        }

        // Agrupar por juego normalizado
        return parciales.groupBy { Catalogo.norm(it.titulo) to it.sistema }.values.map { grupo ->
            val dias = HashMap<String, Long>()
            grupo.forEach { r -> r.dias.forEach { (d, ms) -> dias[d] = (dias[d] ?: 0L) + ms } }
            val total = maxOf(grupo.maxOf { it.totalMs }, dias.values.sum())
            val primero = grupo.first()
            primero.copy(dias = dias, totalMs = total, ultima = grupo.maxOf { it.ultima })
        }
    }

    private fun strDe(o: JSONObject, claves: List<String>): String? =
        claves.firstNotNullOfOrNull { k -> (o.opt(k) as? String)?.trim()?.takeIf { it.isNotEmpty() } }

    private fun tiempoDe(o: JSONObject, claves: List<String>): Long? {
        for (k in claves) {
            val v = o.opt(k) ?: continue
            aMs(v)?.let { return it }
        }
        return null
    }

    private fun aMs(v: Any): Long? = when (v) {
        is Number -> v.toLong().let { if (it in 1_000_000_000L..9_999_999_999L) it * 1000L else if (it > 100_000_000_000L) it else null }
        is String -> v.toLongOrNull()?.let { aMs(it) }
            ?: runCatching { OffsetDateTime.parse(v).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { Instant.parse(v).toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDate.parse(v).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
        else -> null
    }

    private fun duracionMsDe(o: JSONObject): Long? {
        for (k in TOTAL_KEYS) {
            val n = o.opt(k)?.let { if (it is Number) it.toDouble() else (it as? String)?.toDoubleOrNull() } ?: continue
            if (n <= 0) continue
            val lk = k.lowercase()
            return when {
                lk.endsWith("ms") -> n.toLong()
                lk.contains("second") || lk == "seconds" -> (n * 1000.0).toLong()
                n > 10_000_000 -> n.toLong()
                else -> (n * 1000.0).toLong()
            }
        }
        return null
    }
}
