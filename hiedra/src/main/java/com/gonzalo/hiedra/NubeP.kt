package com.gonzalo.hiedra

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * Guardados, ROMs y portadas en tu kDrive, con el índice en tu cuenta (como los libros en Atrio: el archivo va a kDrive y
 * lo que dice qué hay y dónde viaja con la cuenta, en /users/<uid>/hiedra/nube/<tipo>/<id del juego>/f/<archivo>).
 *
 * GUARDADOS. Eliges, para cada sistema, la carpeta donde su emulador deja los guardados (solo ahí puede mirar Hiedra: Android no
 * deja a una app leer las carpetas privadas de otra, y la mayoría de emuladores guardan ahí por defecto; ver README).
 *  - Antes de jugar: si en la nube hay un guardado distinto del que tienes y que no es el que ya habías sincronizado, se baja
 *    (se comprueba que llega entero) y se pone en su sitio. Lo que sustituya se guarda antes en una copia.
 *  - Al volver a Hiedra: si el guardado de este móvil ha cambiado, se sube.
 * No hay vigilancia mientras juegas (Android no avisa de cuándo un emulador escribe un archivo): se mira al lanzar y al volver.
 */
object NubeP {
    /** Una carpeta con archivos (la de guardados o la de ROMs): la de verdad usa SAF; las pruebas, una carpeta normal. */
    interface Carpeta {
        /** Los archivos (en cualquier subcarpeta, hasta 4 niveles) cuyo nombre sin extensión es [base] y con una de las extensiones dadas. */
        fun buscar(base: String, ext: Set<String>): List<Arch>
        fun crear(nombre: String): Arch?
    }
    interface Arch {
        val nombre: String
        val uri: String
        val tamano: Long
        val modificado: Long
        fun leer(): InputStream
        fun escribir(): OutputStream
    }

    class Ficha(val n: String, val id: Long, val h: String, val s: Long, val dev: String, val t: Long, val gd: String = "")

    val EXT_GUARDADO = setOf("srm", "sav", "dsv", "eep", "fla", "mpk", "mcr", "sra")

    /** Carpeta de guardados de cada sistema (sistema → uri del árbol que diste). */
    val carpetas = mutableStateMapOf<String, String>()
    /**
     * Las carpetas de guardados y lo ya sincronizado son de este móvil; «subir mis ROMs solas» es tuyo y viaja con la cuenta
     * (`ajustes/hiedra_nube_p`).
     */
    val GRUPO: EspejoCuenta.Grupo = EspejoCuenta.Grupo("hiedra_nube_p", "hiedra_nube_p", { k -> if (k == "roms_solas") EspejoCuenta.Tipo.SI_NO else null },
        alLlegar = { c -> if (romsSolas(c) && KDrive.on(c)) runCatching { SubirRomsWorker.programar(c) } })
    private fun prefs(c: Context) = EspejoCuenta.prefs(c, GRUPO)

    fun cargar(c: Context) {
        carpetas.clear()
        runCatching { JSONObject(prefs(c).getString("carpetas", "{}")!!).let { o -> o.keys().forEach { carpetas[it] = o.getString(it) } } }
    }

    fun ponCarpeta(c: Context, sistema: String, uri: Uri?) {
        if (uri == null) carpetas.remove(sistema) else {
            runCatching { c.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            carpetas[sistema] = uri.toString()
        }
        prefs(c).edit().putString("carpetas", JSONObject(carpetas as Map<*, *>).toString()).apply()
    }

    /** ¿Se sincronizan los guardados de este juego? (ROM, con carpeta elegida, cuenta y nube conectadas) */
    fun activo(c: Context, j: Juego) = j.rom != null && Archivos.tiene(j.rom!!.clave) && carpetas[j.sistema] != null && Cuenta.vinculada && KDrive.on(c)

    fun carpetaReal(c: Context, uri: String): Carpeta? = DocumentFile.fromTreeUri(c, Uri.parse(uri))?.let { DocCarpeta(c, it) }

    // ---------------------------------------------------------------- utilidades

    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    /** En la cuenta, un juego se llama por su id (viaja con la cuenta y no tiene puntos ni barras). */
    fun kid(j: Juego) = j.id
    private fun fk(nombre: String) = hex(MessageDigest.getInstance("SHA-1").digest(nombre.lowercase().toByteArray())).take(12)
    fun hash(a: Arch): String = hashDe(a.leer())
    fun hashDe(i: InputStream): String = i.use { inp ->
        val md = MessageDigest.getInstance("SHA-256"); val buf = ByteArray(64 * 1024)
        while (true) { val n = inp.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        hex(md.digest())
    }

    private fun ultimo(c: Context, kid: String, fk: String) = prefs(c).getString("h:$kid:$fk", "").orEmpty()
    private fun anota(c: Context, kid: String, fk: String, h: String) = prefs(c).edit().putString("h:$kid:$fk", h).apply()

    // ---------------------------------------------------------------- el índice (en la cuenta)

    fun indice(tipo: String, kid: String): Map<String, Ficha> {
        val raw = Cuenta.db("GET", "${Cuenta.raiz}/nube/$tipo/$kid/f", null) ?: return emptyMap()
        return deJson(JSONObject(raw))
    }

    private fun deJson(o: JSONObject): Map<String, Ficha> = o.keys().asSequence().associateWith { k ->
        o.getJSONObject(k).let { Ficha(it.optString("n"), it.optLong("id"), it.optString("h"), it.optLong("s"), it.optString("dev"), it.optLong("t"), it.optString("gd")) }
    }

    private fun escribe(tipo: String, kid: String, fk: String, n: String, id: Long, h: String, s: Long, gd: String = "") {
        val o = JSONObject().put("n", n).put("id", id).put("h", h).put("s", s).put("dev", Cuenta.dispositivo).put("t", JSONObject().put(".sv", "timestamp"))
        if (gd.isNotBlank()) o.put("gd", gd)
        Cuenta.db("PUT", "${Cuenta.raiz}/nube/$tipo/$kid/f/$fk", o.toString(), "print=silent")
    }

    // ---------------------------------------------------------------- guardados

    private fun copiar(c: Context, kid: String, a: Arch) {
        val dir = File(c.filesDir, "copias_guardados/$kid").apply { mkdirs() }
        File(dir, "${a.nombre}.${System.currentTimeMillis()}").outputStream().use { o -> a.leer().use { it.copyTo(o) } }
        dir.listFiles { f -> f.name.startsWith(a.nombre + ".") }?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
    }

    /**
     * Antes de lanzar: baja el guardado de la nube si es distinto (y más nuevo) que el de aquí. Devuelve un aviso para enseñar, o null.
     * Sin conexión o sin nada en la nube: null (se juega con lo que hay).
     */
    fun antes(c: Context, j: Juego, car: Carpeta): String? {
        val kid = kid(j)
        val idx = try { indice("saves", kid) } catch (e: IOException) { return null } catch (e: Cuenta.Fail) { return null }
        if (idx.isEmpty()) return null
        val base = j.archivo.ifBlank { j.titulo }
        val locales = car.buscar(base, EXT_GUARDADO)
        var aviso: String? = null
        for ((k, f) in idx) {
            val loc = locales.firstOrNull { it.nombre.equals(f.n, true) }
            val ult = ultimo(c, kid, k)
            val hl = loc?.let { hash(it) }
            if (hl == f.h) { anota(c, kid, k, f.h); continue }
            if (f.h == ult) continue                                       // la nube no ha cambiado desde la última vez: lo de aquí es lo último
            if (loc != null && ult.isBlank() && loc.modificado > f.t) continue // nunca sincronizado y el de aquí es más reciente: se sube al volver
            val tmp = File(c.cacheDir, "guardado-$kid-$k.tmp")
            try {
                KDrive.bajaDual(c, f.gd, f.id, tmp)
                if (hashDe(tmp.inputStream()) != f.h) throw IOException("el guardado ha llegado incompleto")
                if (loc != null) copiar(c, kid, loc)
                val dest = loc ?: car.crear(f.n) ?: continue
                dest.escribir().use { o -> tmp.inputStream().use { it.copyTo(o) } }
                anota(c, kid, k, f.h)
                aviso = if (loc != null && hl != ult && ult.isNotBlank()) "Se ha cargado el guardado de la nube (el de este móvil también había cambiado: queda una copia)" else "Guardado cargado desde la nube"
            } catch (e: Exception) { aviso = "No se ha podido bajar el guardado: ${e.message ?: "sin conexión"}" } finally { tmp.delete() }
        }
        return aviso
    }

    /** Al volver de jugar: sube los guardados de este móvil que hayan cambiado. Devuelve cuántos se han subido. */
    fun despues(c: Context, j: Juego, car: Carpeta): Int {
        val kid = kid(j)
        val base = j.archivo.ifBlank { j.titulo }
        val locales = car.buscar(base, EXT_GUARDADO)
        if (locales.isEmpty()) return 0
        val idx = try { indice("saves", kid) } catch (e: Exception) { return 0 }
        var n = 0
        for (loc in locales) {
            val k = fk(loc.nombre)
            val h = hash(loc)
            if (h == ultimo(c, kid, k)) continue
            if (idx[k]?.h == h) { anota(c, kid, k, h); continue }
            try {
                val sub = KDrive.subeDual(c, "Orion/Guardados/${j.sistema}/$kid", loc.nombre, loc.tamano) { loc.leer() }
                escribe("saves", kid, k, loc.nombre, sub.kdId, h, loc.tamano, sub.gdId)
                anota(c, kid, k, h); n++
            } catch (e: Exception) { return n }
        }
        return n
    }

    // ---------------------------------------------------------------- ROMs

    fun romEnNube(j: Juego): Ficha? = try { indice("roms", kid(j))["rom"] } catch (e: Exception) { null }

    fun subirRom(c: Context, j: Juego, a: Arch, progreso: (Long) -> Unit = {}) {
        val h = hash(a)
        val sub = KDrive.subeDual(c, "Orion/ROMs/${j.sistema}", a.nombre, a.tamano, progreso) { a.leer() }
        escribe("roms", kid(j), "rom", a.nombre, sub.kdId, h, a.tamano, sub.gdId)
    }

    /** Baja la ROM a [destino] (se comprueba que llega entera). Devuelve el archivo creado. */
    fun bajarRom(c: Context, j: Juego, f: Ficha, destino: Carpeta): Arch {
        val tmp = temporalRom(c, j)
        try {
            KDrive.bajaDual(c, f.gd, f.id, tmp)
            if (tmp.length() != f.s || hashDe(tmp.inputStream()) != f.h) throw IOException("la ROM ha llegado incompleta")
            val a = destino.crear(f.n) ?: throw IOException("no se pudo crear el archivo en esa carpeta")
            a.escribir().use { o -> tmp.inputStream().use { it.copyTo(o) } }
            return a
        } finally { tmp.delete() }
    }

    /** El archivo a medio bajar de una ROM (para enseñar cuánto lleva). */
    fun temporalRom(c: Context, j: Juego) = File(c.cacheDir, "rom-${kid(j)}.tmp")

    /**
     * Dónde se dejan en este móvil las ROMs que bajas de tu nube: la primera carpeta de ROMs que Hiedra recorre (Sistemas →
     * Carpetas de ROMs) en la que se pueda escribir. Dentro, en la subcarpeta del sistema («gba», «snes»…), como las ordena ES-DE.
     */
    fun carpetaBajadas(c: Context): DocumentFile? = Biblioteca.carpetas.toList().firstNotNullOfOrNull { f ->
        runCatching { DocumentFile.fromTreeUri(c, Uri.parse(f.uri))?.takeIf { it.exists() && it.canWrite() } }.getOrNull()
    }

    /**
     * Baja la ROM de [j] de tu nube a la carpeta de bajadas (en la subcarpeta de su sistema) y la apunta en este móvil, como si la
     * hubieras añadido aquí: así la abre cualquier emulador. Si ya estaba allí entera, no se baja otra vez. Bloqueante (red).
     */
    fun bajarRomAqui(c: Context, j: Juego, f: Ficha, raiz: DocumentFile): Arch {
        val rom = j.rom ?: throw IOException("ese juego no tiene ROM")
        val sub = raiz.listFiles().firstOrNull { it.isDirectory && it.name.equals(j.sistema, true) } ?: raiz.createDirectory(j.sistema) ?: raiz
        val ya = sub.findFile(f.n)?.takeIf { it.isFile && it.length() == f.s }?.let { DocArch(c, it) }
        val a = ya ?: bajarRom(c, j, f, DocCarpeta(c, sub))
        val doc = runCatching { android.provider.DocumentsContract.getDocumentId(Uri.parse(a.uri)) }.getOrDefault("")
        Archivos.poner(rom.clave, a.uri, Comando.rutaDeDocId(doc, android.os.Environment.getExternalStorageDirectory().absolutePath).orEmpty())
        Biblioteca.guardar()
        return a
    }

    /** Baja la ROM a un archivo de Hiedra (el jugador interno, sin carpeta de ROMs). Se comprueba que llega entera. Bloqueante (red). */
    fun bajarRomAArchivo(c: Context, j: Juego, f: Ficha, dest: File) {
        val tmp = temporalRom(c, j)
        try {
            KDrive.bajaDual(c, f.gd, f.id, tmp)
            if (tmp.length() != f.s || hashDe(tmp.inputStream()) != f.h) throw IOException("la ROM ha llegado incompleta")
            dest.parentFile?.mkdirs()
            if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true) }
        } finally { tmp.delete() }
    }

    /** Las ROMs de tu biblioteca que están en tu kDrive pero no en este móvil. Bloqueante (red). */
    fun romsQueFaltan(): List<Pair<Juego, Ficha>> {
        val remoto = Cuenta.db("GET", "${Cuenta.raiz}/nube/roms", null)?.let { JSONObject(it) } ?: return emptyList()
        return Biblioteca.juegos.toList().filter { it.enOtroDispositivo }.mapNotNull { j ->
            remoto.optJSONObject(kid(j))?.optJSONObject("f")?.let { deJson(it)["rom"] }?.let { j to it }
        }
    }

    /** ¿Subir las ROMs solas? (con wifi; el interruptor está en Ajustes → Avanzado) */
    fun romsSolas(c: Context) = prefs(c).getBoolean("roms_solas", true)
    fun ponRomsSolas(c: Context, v: Boolean) { prefs(c).edit().putBoolean("roms_solas", v).apply() }

    /** Sube a tu kDrive las ROMs de este móvil que aún no están (una por una). Devuelve cuántas ha subido. */
    /** Cuántas ROMs no se pudieron subir en la última vuelta de [subirRoms] (para reintentarlo más tarde). */
    @Volatile var fallidas = 0
        private set

    fun subirRoms(c: Context, abre: (Juego) -> Arch? = { j -> androidx.documentfile.provider.DocumentFile.fromSingleUri(c, Uri.parse(j.uri))?.takeIf { it.exists() }?.let { DocArch(c, it) } }): Int {
        if (!Cuenta.vinculada || !KDrive.on(c) || !romsSolas(c)) return 0
        val remoto = Cuenta.db("GET", "${Cuenta.raiz}/nube/roms", null)?.let { JSONObject(it) }
        var n = 0
        fallidas = 0
        for (j in Biblioteca.juegos.toList()) {
            if (j.rom == null || j.uri.isBlank()) continue
            if (remoto?.optJSONObject(kid(j))?.optJSONObject("f")?.has("rom") == true) continue
            val a = abre(j) ?: continue
            // (una ROM que falla —un archivo que ya no se deja leer, uno que la nube rechaza— no para a las demás)
            if (runCatching { subirRom(c, j, a) }.isSuccess) n++ else fallidas++
        }
        return n
    }

}

/** Una carpeta de verdad (SAF). */
class DocCarpeta(private val c: Context, private val raiz: DocumentFile) : NubeP.Carpeta {
    override fun buscar(base: String, ext: Set<String>): List<NubeP.Arch> {
        val out = ArrayList<NubeP.Arch>()
        fun rec(d: DocumentFile, nivel: Int) {
            if (nivel > 4 || out.size >= 20) return
            for (f in d.listFiles()) {
                if (f.isDirectory) rec(f, nivel + 1) else {
                    val n = f.name ?: continue
                    if (n.substringBeforeLast('.').equals(base, true) && n.substringAfterLast('.', "").lowercase() in ext) out += DocArch(c, f)
                }
            }
        }
        rec(raiz, 0)
        return out
    }
    override fun crear(nombre: String): NubeP.Arch? {
        val f = raiz.createFile("application/octet-stream", nombre) ?: return null
        if (f.name != nombre) f.renameTo(nombre)
        return DocArch(c, f)
    }
}

class DocArch(private val c: Context, private val f: DocumentFile) : NubeP.Arch {
    override val nombre: String get() = f.name.orEmpty()
    override val uri: String get() = f.uri.toString()
    override val tamano: Long get() = f.length()
    override val modificado: Long get() = f.lastModified()
    override fun leer(): InputStream = c.contentResolver.openInputStream(f.uri) ?: throw IOException("no se puede leer $nombre")
    override fun escribir(): OutputStream = c.contentResolver.openOutputStream(f.uri, "wt") ?: throw IOException("no se puede escribir $nombre")
}
