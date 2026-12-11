package com.gonzalo.cian

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Modo «Disponible sin conexión» para álbumes concretos:
 * guarda copias HD persistentes en `filesDir/offline_hd/` (no en caché temporal del sistema)
 * para poder enseñar o hojear el álbum en un avión o viaje sin cobertura.
 */
object OfflineAltair {
    private const val PREFS = "altair_offline"
    private const val K_IDS = "album_ids"

    var descargandoAlbumId by mutableStateOf<String?>(null)
        private set
    var progresoTexto by mutableStateOf("")
        private set
    var version by mutableIntStateOf(0)
        private set

    fun dirOffline(ctx: Context): File = File(ctx.filesDir, "offline_hd").apply { mkdirs() }

    fun archivoLocal(ctx: Context, driveId: String): File? {
        if (driveId.isBlank()) return null
        val f = File(dirOffline(ctx), "gd_$driveId.jpg")
        return f.takeIf { it.exists() && it.length() > 0L }
    }

    fun esOffline(ctx: Context, albumId: String): Boolean =
        albumId in (ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(K_IDS, emptySet()) ?: emptySet())

    fun albumesOffline(ctx: Context): Set<String> =
        HashSet(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(K_IDS, emptySet()) ?: emptySet())

    private fun ponMarca(ctx: Context, albumId: String, activar: Boolean) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val set = HashSet(p.getStringSet(K_IDS, emptySet()) ?: emptySet())
        if (activar) set += albumId else set -= albumId
        p.edit().putStringSet(K_IDS, set).apply()
        version++
    }

    suspend fun descargaAlbumOffline(ctx: Context, albumId: String): Boolean = withContext(Dispatchers.IO) {
        val alb = RepositorioAltair.album(albumId) ?: return@withContext false
        val pags = RepositorioAltair.paginasDe(albumId)
        val ids = LinkedHashMap<String, String>()
        if (alb.portadaDriveId.isNotBlank()) ids[alb.portadaDriveId] = ""
        for (p in pags) for (f in p.fotos) if (f.driveId.isNotBlank()) ids.putIfAbsent(f.driveId, f.miniaturaUrl)
        for (f in alb.fotosBandeja) if (f.driveId.isNotBlank()) ids.putIfAbsent(f.driveId, f.miniaturaUrl)

        descargandoAlbumId = albumId
        progresoTexto = "Preparando ${ids.size} fotos sin conexión…"
        var okCount = 0
        try {
            val total = ids.size.coerceAtLeast(1)
            ids.entries.forEachIndexed { i, (driveId, miniUrl) ->
                progresoTexto = "Descargando ${i + 1} / $total…"
                val dest = File(dirOffline(ctx), "gd_$driveId.jpg")
                if (dest.exists() && dest.length() > 0L) {
                    okCount++
                } else {
                    val src = DriveAltair.descargaFotoCache(ctx, driveId, miniUrl)
                    if (src != null && src.exists() && src.length() > 0L) {
                        runCatching { src.copyTo(dest, overwrite = true); okCount++ }
                    }
                }
            }
            ponMarca(ctx, albumId, true)
            progresoTexto = if (ids.isEmpty()) "✓ Guardado sin conexión" else "✓ $okCount / ${ids.size} fotos disponibles sin conexión"
            true
        } finally {
            descargandoAlbumId = null
        }
    }

    fun quitaAlbumOffline(ctx: Context, albumId: String) {
        ponMarca(ctx, albumId, false)
        // Limpiar fotos que no pertenezcan a ningún otro álbum marcado offline
        val restantes = albumesOffline(ctx)
        val necesarios = HashSet<String>()
        for (id in restantes) {
            RepositorioAltair.album(id)?.let { if (it.portadaDriveId.isNotBlank()) necesarios += "gd_${it.portadaDriveId}.jpg" }
            RepositorioAltair.paginasDe(id).forEach { p -> p.fotos.forEach { if (it.driveId.isNotBlank()) necesarios += "gd_${it.driveId}.jpg" } }
        }
        dirOffline(ctx).listFiles()?.forEach { f ->
            if (f.name !in necesarios) f.delete()
        }
        progresoTexto = ""
        version++
    }

    fun estadisticas(ctx: Context): Pair<Int, Long> {
        val archs = dirOffline(ctx).listFiles()?.filter { it.isFile }.orEmpty()
        return archs.size to archs.sumOf { it.length() }
    }
}
