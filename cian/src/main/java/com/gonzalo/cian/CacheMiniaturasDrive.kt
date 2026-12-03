package com.gonzalo.cian

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gonzalo.familia.nucleo.GoogleDrive
import com.gonzalo.familia.nucleo.Json
import com.gonzalo.familia.nucleo.comoBool
import com.gonzalo.familia.nucleo.comoLista
import com.gonzalo.familia.nucleo.comoLong
import com.gonzalo.familia.nucleo.comoMapa
import com.gonzalo.familia.nucleo.comoTexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Caché local persistente de índices y miniaturas de Google Drive para Altair:
 *  - Los índices de carpetas viven en `filesDir/altair_indices/idx_<carpetaId>.json` para abrir carpetas en 0 ms.
 *  - Las miniaturas de fotos viven en `filesDir/altair_thumbs/th_<driveId>.jpg` para ver las fotos al instante
 *    sin esperar cada vez a Google Drive.
 *  - Se sincronizan automáticamente al abrir Altair y desde Ajustes → Álbumes y Drive para todas las carpetas elegidas.
 */
object CacheMiniaturasDrive {

    var sincronizando by mutableStateOf(false)
        private set
    var estadoTexto by mutableStateOf("")
        private set
    var version by mutableIntStateOf(0)
        private set

    private val ocupado = AtomicBoolean(false)

    fun dirThumbs(ctx: Context): File = File(ctx.filesDir, "altair_thumbs").apply { mkdirs() }
    fun dirIndices(ctx: Context): File = File(ctx.filesDir, "altair_indices").apply { mkdirs() }

    /** Devuelve el archivo local de la miniatura (o la foto completa si ya se bajó para el editor/PDF). */
    fun miniaturaLocal(ctx: Context, driveId: String): File? {
        if (driveId.isBlank()) return null
        val th = File(dirThumbs(ctx), "th_${sanitiza(driveId)}.jpg")
        if (th.exists() && th.length() > 0L) return th
        val full = File(DriveAltair.dirCacheFotos(ctx), "gd_$driveId.jpg")
        if (full.exists() && full.length() > 0L) return full
        return null
    }

    fun guardaIndiceCache(ctx: Context, carpetaId: String, archivos: List<GoogleDrive.Archivo>) {
        guardaIndiceEnArchivo(File(dirIndices(ctx), "idx_${sanitiza(carpetaId.ifBlank { "root" })}.json"), archivos)
    }

    fun leeIndiceCache(ctx: Context, carpetaId: String): List<GoogleDrive.Archivo>? =
        leeIndiceDeArchivo(File(dirIndices(ctx), "idx_${sanitiza(carpetaId.ifBlank { "root" })}.json"))

    fun guardaIndiceEnArchivo(archivo: File, archivos: List<GoogleDrive.Archivo>) {
        val lista = archivos.map { a ->
            mapOf(
                "id" to a.id,
                "n" to a.nombre,
                "d" to a.carpeta,
                "s" to a.tamano,
                "m" to a.mime,
                "th" to a.miniatura,
            )
        }
        runCatching {
            archivo.parentFile?.mkdirs()
            archivo.writeText(Json.escribe(lista), Charsets.UTF_8)
        }
    }

    fun leeIndiceDeArchivo(archivo: File): List<GoogleDrive.Archivo>? {
        if (!archivo.exists() || archivo.length() == 0L) return null
        return runCatching {
            val txt = archivo.readText(Charsets.UTF_8)
            Json.lee(txt).comoLista().map { item ->
                val m = item.comoMapa()
                GoogleDrive.Archivo(
                    id = m["id"].comoTexto(),
                    nombre = m["n"].comoTexto(),
                    carpeta = m["d"].comoBool(),
                    tamano = m["s"].comoLong(),
                    mime = m["m"].comoTexto(),
                    miniatura = m["th"].comoTexto(),
                )
            }
        }.getOrNull()
    }

    /** Descarga y guarda en caché persistente la miniatura de [archivo] si todavía no estaba en disco. */
    suspend fun cachearMiniatura(ctx: Context, archivo: GoogleDrive.Archivo, token: String): File? = withContext(Dispatchers.IO) {
        if (archivo.carpeta || archivo.id.isBlank()) return@withContext null
        val destino = File(dirThumbs(ctx), "th_${sanitiza(archivo.id)}.jpg")
        if (destino.exists() && destino.length() > 0L) return@withContext destino
        if (!DriveAltair.disponible(ctx)) return@withContext null

        val url = DriveAltair.urlMiniatura(ctx, archivo, 440)
        val tmp = File(dirThumbs(ctx), "th_${sanitiza(archivo.id)}.tmp")
        val ok = runCatching {
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching false
                conn.inputStream.use { inp -> tmp.outputStream().use { out -> inp.copyTo(out) } }
                if (tmp.length() > 0L) {
                    tmp.renameTo(destino)
                    true
                } else {
                    tmp.delete()
                    false
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)

        if (ok) {
            withContext(Dispatchers.Main) { version++ }
            destino
        } else null
    }

    /**
     * Sincroniza en segundo plano todas las carpetas configuradas (la carpeta raíz de Altair, sus subcarpetas
     * y las carpetas añadidas explícitamente al caché en Ajustes), guardando sus índices y descargando las
     * miniaturas que falten con concurrencia limitada a 4 hilos.
     */
    suspend fun sincronizarCarpetasElegidas(ctx: Context) = withContext(Dispatchers.IO) {
        if (!DriveAltair.disponible(ctx)) return@withContext
        if (!ocupado.compareAndSet(false, true)) return@withContext
        withContext(Dispatchers.Main) {
            sincronizando = true
            estadoTexto = "Comprobando carpetas de Drive…"
        }
        try {
            val token = DriveAltair.tokenValido(ctx)
            val dirs = LinkedHashSet<String>()
            val raiz = RepositorioAltair.carpetaRaizDriveId()
            if (raiz.isNotBlank()) dirs += raiz
            RepositorioAltair.carpetasCacheDrive().forEach { dirs += it.id }

            if (dirs.isEmpty()) {
                withContext(Dispatchers.Main) { estadoTexto = "Elige carpetas de Drive en Ajustes para cachear sus miniaturas." }
                return@withContext
            }

            // Añadir también las subcarpetas directas de la raíz de Altair
            val fotosPorCachear = ArrayList<GoogleDrive.Archivo>()
            val procesadas = HashSet<String>()
            val cola = ArrayDeque(dirs)
            var paso = 0
            while (cola.isNotEmpty() && paso < 24) {
                val id = cola.removeFirst()
                if (!procesadas.add(id)) continue
                paso++
                val lista = runCatching { DriveAltair.listarCarpeta(ctx, id) }.getOrNull() ?: continue
                guardaIndiceCache(ctx, id, lista)
                if (id == raiz) {
                    lista.filter { it.carpeta }.take(12).forEach { sub -> cola.add(sub.id) }
                }
                lista.filter { !it.carpeta }.forEach { fotosPorCachear += it }
            }

            val faltan = fotosPorCachear.distinctBy { it.id }.filter { miniaturaLocal(ctx, it.id) == null }
            val totalFotos = fotosPorCachear.distinctBy { it.id }.size
            if (faltan.isNotEmpty()) {
                val sem = Semaphore(4)
                var hechas = 0
                coroutineScope {
                    faltan.map { foto ->
                        async {
                            sem.withPermit {
                                cachearMiniatura(ctx, foto, token)
                                val n = ++hechas
                                if (n % 5 == 0 || n == faltan.size) {
                                    withContext(Dispatchers.Main) {
                                        estadoTexto = "Guardando miniaturas en caché: $n / ${faltan.size}…"
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
            }
            val (num, bytes) = estadisticas(ctx)
            val mb = "%.1f MB".format(bytes / 1_048_576.0)
            withContext(Dispatchers.Main) {
                estadoTexto = "✓ $num miniaturas listas en caché ($mb · $totalFotos fotos indexadas)"
                version++
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                estadoTexto = "Caché parcial (${e.message?.take(40) ?: "sin red"})"
            }
        } finally {
            withContext(Dispatchers.Main) { sincronizando = false }
            ocupado.set(false)
        }
    }

    /** Devuelve (número de archivos en caché, bytes totales entre miniaturas, fotos e índices). */
    fun estadisticas(ctx: Context): Pair<Int, Long> {
        val thFiles = dirThumbs(ctx).listFiles().orEmpty().filter { it.isFile && !it.name.endsWith(".tmp") }
        val idxFiles = dirIndices(ctx).listFiles().orEmpty().filter { it.isFile }
        val fullFiles = DriveAltair.dirCacheFotos(ctx).listFiles().orEmpty().filter { it.isFile && !it.name.endsWith(".tmp") }
        val totalBytes = thFiles.sumOf { it.length() } + idxFiles.sumOf { it.length() } + fullFiles.sumOf { it.length() }
        return thFiles.size to totalBytes
    }

    fun vaciar(ctx: Context) {
        dirThumbs(ctx).listFiles().orEmpty().forEach { it.delete() }
        dirIndices(ctx).listFiles().orEmpty().forEach { it.delete() }
        DriveAltair.dirCacheFotos(ctx).listFiles().orEmpty().forEach { it.delete() }
        estadoTexto = "Caché vaciada"
        version++
    }

    private fun sanitiza(s: String): String = s.replace(Regex("[^a-zA-Z0-9_-]"), "_")
}
