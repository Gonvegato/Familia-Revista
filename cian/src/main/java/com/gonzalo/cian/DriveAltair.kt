package com.gonzalo.cian

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gonzalo.familia.NubeFamilia
import com.gonzalo.familia.PortadasFamilia
import com.gonzalo.familia.nucleo.GoogleDrive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID

/**
 * Integración de Altair con Google Drive (usando las credenciales compartidas de `NubeFamilia`):
 *  - Explorar y elegir cualquier carpeta de tu Google Drive (o crear «Familia/Altair»).
 *  - Crear automáticamente una subcarpeta por álbum dentro de la carpeta elegida.
 *  - Listar fotos directamente desde Drive y cachearlas en local para el editor y la exportación a PDF.
 *  - Subir automáticamente a Drive cualquier foto que elijas desde la galería de tu móvil.
 */
object DriveAltair {

    var estadoSubida by mutableStateOf("")
        private set
    var subiendoAhora by mutableStateOf(false)
        private set
    var famImgVersion by mutableIntStateOf(0)
        private set

    fun guardarEnFamiliaImg(archivo: File?): String =
        if (archivo != null && archivo.isFile && archivo.length() > 0L) {
            runCatching { PortadasFamilia.guardar(archivo.readBytes()).orEmpty() }.getOrDefault("")
        } else ""

    fun disponible(ctx: Context): Boolean = NubeFamilia.gdriveOn(ctx)

    fun dirCacheFotos(ctx: Context): File = File(ctx.cacheDir, "altair_fotos").apply { mkdirs() }

    /** Devuelve la carpeta raíz de Altair en Drive (la elegida por el usuario o crea `Familia/Altair`). */
    suspend fun aseguraCarpetaRaizAltair(ctx: Context): Pair<String, String> = withContext(Dispatchers.IO) {
        val gd = NubeFamilia.gdrive(ctx)
        val guardadaId = RepositorioAltair.carpetaRaizDriveId()
        val guardadaNombre = RepositorioAltair.carpetaRaizDriveNombre()
        if (guardadaId.isNotBlank()) return@withContext guardadaId to guardadaNombre
        val id = gd.aseguraCarpeta("Altair")
        RepositorioAltair.guardaCarpetaRaizDrive(id, "Familia/Altair")
        id to "Familia/Altair"
    }

    /** Lista subcarpetas e imágenes dentro de [carpetaId] (o `"root"` para Mi unidad). */
    suspend fun listarCarpeta(ctx: Context, carpetaId: String): List<GoogleDrive.Archivo> = withContext(Dispatchers.IO) {
        val gd = NubeFamilia.gdrive(ctx)
        val id = if (carpetaId.isBlank()) gd.carpetaRaiz() else carpetaId
        gd.dentro(id)
            .filter { it.carpeta || it.mime.startsWith("image/") || esImagenPorNombre(it.nombre) }
            .sortedWith(compareByDescending<GoogleDrive.Archivo> { it.carpeta }.thenBy { it.nombre.lowercase() })
    }

    /** Crea una carpeta nueva en Drive dentro de [padreId] y devuelve su ID. */
    suspend fun crearCarpeta(ctx: Context, padreId: String, nombre: String): String = withContext(Dispatchers.IO) {
        val gd = NubeFamilia.gdrive(ctx)
        val pid = if (padreId.isBlank()) gd.carpetaRaiz() else padreId
        gd.creaCarpeta(pid, nombre.trim())
    }

    /** Asegura que el álbum tenga su propia subcarpeta dentro de la carpeta raíz elegida de Altair. */
    suspend fun aseguraCarpetaAlbum(ctx: Context, album: Album): Pair<String, String> = withContext(Dispatchers.IO) {
        if (album.carpetaDriveId.isNotBlank()) return@withContext album.carpetaDriveId to album.carpetaDriveRuta
        val gd = NubeFamilia.gdrive(ctx)
        val (raizId, raizNombre) = aseguraCarpetaRaizAltair(ctx)
        val limpio = album.titulo.replace(Regex("[/\\\\:*?\"<>|]"), "_").trim().ifBlank { album.id }
        val existente = gd.buscaHijo(raizId, limpio, carpeta = true)
        val id = existente?.id ?: gd.creaCarpeta(raizId, limpio)
        val ruta = "$raizNombre/$limpio"
        RepositorioAltair.guardaAlbum(album.copy(carpetaDriveId = id, carpetaDriveRuta = ruta))
        id to ruta
    }

    /**
     * Importa una foto desde la galería del móvil:
     * 1. La copia a la caché local para que aparezca instantáneamente en el editor.
     * 2. Si Google Drive está configurado y la subida automática está activa, la sube automáticamente
     *    a la carpeta del álbum en Drive y devuelve el `driveId` resultante.
     */
    suspend fun importarYSubirFotoMovil(
        ctx: Context,
        uri: Uri,
        album: Album,
    ): CapaFoto = withContext(Dispatchers.IO) {
        val nombreOriginal = nombreDeUri(ctx, uri)
            ?: "foto_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}.jpg"
        val archivoLocal = File(dirCacheFotos(ctx), "${System.currentTimeMillis()}_$nombreOriginal")
        ctx.contentResolver.openInputStream(uri)?.use { inp ->
            archivoLocal.outputStream().use { out -> inp.copyTo(out) }
        } ?: error("No pude leer la foto seleccionada")

        val famHash = guardarEnFamiliaImg(archivoLocal)
        var driveId = ""
        if (disponible(ctx) && RepositorioAltair.subidaAutomaticaActiva()) {
            subiendoAhora = true
            estadoSubida = "Subiendo $nombreOriginal a Drive…"
            try {
                val (carpetaId, _) = aseguraCarpetaAlbum(ctx, album)
                val gd = NubeFamilia.gdrive(ctx)
                driveId = subeArchivoACarpetaPorId(gd, carpetaId, nombreOriginal, archivoLocal)
                // También guardar en caché indexada por driveId para evitar re-descargarla
                if (driveId.isNotBlank()) {
                    val copiaId = File(dirCacheFotos(ctx), "gd_$driveId.jpg")
                    runCatching { archivoLocal.copyTo(copiaId, overwrite = true) }
                }
                estadoSubida = "Subida a Drive: $nombreOriginal"
            } catch (e: Exception) {
                estadoSubida = "Guardada en local (Drive pendiente: ${e.message?.take(40) ?: "sin red"})"
            } finally {
                subiendoAhora = false
            }
        }

        val meta = leerMetadatosExif(archivoLocal)
        CapaFoto(
            driveId = driveId,
            nombreArchivo = nombreOriginal,
            rutaLocal = archivoLocal.absolutePath,
            famHash = famHash,
            fechaExifMs = meta.fechaMs,
            tieneGps = meta.tieneGps,
            lat = meta.lat,
            lon = meta.lon,
        )
    }

    /** Obtiene un token Bearer válido en IO para cargar miniaturas de Drive con Coil sin bloquear la UI. */
    suspend fun tokenValido(ctx: Context): String = withContext(Dispatchers.IO) {
        if (!disponible(ctx)) "" else runCatching { NubeFamilia.gdrive(ctx).paseValido() }.getOrDefault("")
    }

    /** URL de miniatura rápida de Drive (subida a [tamanoPx] px, o descarga directa si Drive no dio miniatura). */
    fun urlMiniatura(ctx: Context, archivo: GoogleDrive.Archivo, tamanoPx: Int = 400): String {
        val m = archivo.miniatura
        if (m.isNotBlank()) {
            return m.replace(Regex("=s\\d+$"), "=s$tamanoPx")
        }
        return NubeFamilia.gdrive(ctx).urlDescarga(archivo.id)
    }

    /** Descarga (o devuelve de caché local) una foto de Drive por su `driveId`. */
    suspend fun descargaFotoCache(ctx: Context, driveId: String, miniaturaUrl: String = ""): File? = withContext(Dispatchers.IO) {
        if (driveId.isBlank()) return@withContext null
        OfflineAltair.archivoLocal(ctx, driveId)?.let { return@withContext it }
        val destino = File(dirCacheFotos(ctx), "gd_$driveId.jpg")
        if (destino.exists() && destino.length() > 0L) return@withContext destino
        if (!disponible(ctx)) return@withContext null
        val gd = NubeFamilia.gdrive(ctx)
        val headers = runCatching { gd.cabeceras() }.getOrDefault(emptyMap())

        fun bajaUrl(url: String): File? {
            val tmp = File(dirCacheFotos(ctx), "gd_${driveId}.tmp")
            return runCatching {
                val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 45_000
                    headers.forEach { (k, v) -> setRequestProperty(k, v) }
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    conn.inputStream.use { inp -> tmp.outputStream().use { out -> inp.copyTo(out) } }
                    if (tmp.length() > 0L) {
                        tmp.renameTo(destino)
                        destino
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }

        // Si es un RAW (DNG) o si el original falla al decodificar en Android, preferir miniatura de alta resolución (=s1600)
        val descargado = bajaUrl(gd.urlDescarga(driveId))
        if (descargado != null) {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(descargado.absolutePath, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) return@withContext descargado
            descargado.delete()
        }
        if (miniaturaUrl.isNotBlank()) {
            val hiRes = miniaturaUrl.replace(Regex("=s\\d+$"), "=s1600")
            return@withContext bajaUrl(hiRes)
        }
        null
    }

    /** Sube un PDF exportado a la carpeta del álbum en Drive (subcarpeta PDFs). */
    suspend fun subirPdfADrive(ctx: Context, album: Album, pdf: File): String = withContext(Dispatchers.IO) {
        val gd = NubeFamilia.gdrive(ctx)
        val (albumDirId, _) = aseguraCarpetaAlbum(ctx, album)
        val pdfsDirId = gd.buscaHijo(albumDirId, "PDFs", carpeta = true)?.id
            ?: gd.creaCarpeta(albumDirId, "PDFs")
        subeArchivoACarpetaPorId(gd, pdfsDirId, pdf.name, pdf)
    }

    /** Resuelve el archivo local disponible de una `CapaFoto` (local o caché de Drive). */
    fun archivoLocalSiExiste(ctx: Context, foto: CapaFoto): File? {
        if (foto.rutaLocal.isNotBlank()) {
            val f = File(foto.rutaLocal)
            if (f.exists() && f.length() > 0L) return f
        }
        if (foto.driveId.isNotBlank()) {
            OfflineAltair.archivoLocal(ctx, foto.driveId)?.let { return it }
            val gdFile = File(dirCacheFotos(ctx), "gd_${foto.driveId}.jpg")
            if (gdFile.exists() && gdFile.length() > 0L) return gdFile
        }
        return null
    }

    /** Sube un archivo directamente a un `carpetaId` de Google Drive usando subida resumible API v3. */
    private fun subeArchivoACarpetaPorId(gd: GoogleDrive, carpetaId: String, nombre: String, archivo: File): String {
        val existente = gd.buscaHijo(carpetaId, nombre, carpeta = false)?.id
        val meta = if (existente == null) {
            """{"name":${com.gonzalo.familia.nucleo.Json.escribe(nombre)},"parents":[${com.gonzalo.familia.nucleo.Json.escribe(carpetaId)}]}"""
        } else {
            """{"name":${com.gonzalo.familia.nucleo.Json.escribe(nombre)}}"""
        }
        val base = gd.uploadApi.trimEnd('/')
        val url = if (existente == null) "$base/upload/drive/v3/files?uploadType=resumable&fields=id"
        else "$base/upload/drive/v3/files/$existente?uploadType=resumable&fields=id"

        val initConn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000; readTimeout = 60_000
            requestMethod = "POST"
            if (existente != null) setRequestProperty("X-HTTP-Method-Override", "PATCH")
            doOutput = true
            setRequestProperty("Authorization", "Bearer ${gd.paseValido()}")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("X-Upload-Content-Length", archivo.length().toString())
        }
        val location = try {
            initConn.outputStream.use { it.write(meta.toByteArray(Charsets.UTF_8)) }
            if (initConn.responseCode !in 200..299) throw GoogleDrive.Fallo("Drive init (${initConn.responseCode})")
            initConn.getHeaderField("Location") ?: throw GoogleDrive.Fallo("Drive no devolvió Location")
        } finally {
            initConn.disconnect()
        }

        val putConn = (URI(location).toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000; readTimeout = 120_000
            requestMethod = "PUT"
            doOutput = true
            setFixedLengthStreamingMode(archivo.length())
            setRequestProperty("Content-Type", "application/octet-stream")
        }
        return try {
            archivo.inputStream().use { inp -> putConn.outputStream.use { out -> inp.copyTo(out) } }
            val code = putConn.responseCode
            val txt = (if (code in 200..299) putConn.inputStream else putConn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw GoogleDrive.Fallo("Drive PUT ($code)")
            val m = runCatching { com.gonzalo.familia.nucleo.Json.lee(txt) }.getOrNull() as? Map<*, *>
            (m?.get("id") as? String).orEmpty().ifBlank { existente.orEmpty() }
        } finally {
            putConn.disconnect()
        }
    }

    /** Descarga en segundo plano las portadas/fotos `familia_img` faltantes y completa hashes pendientes desde caché local. */
    suspend fun sincronizarImagenesFamilia(ctx: Context) = withContext(Dispatchers.IO) {
        val albumes = RepositorioAltair.albumes()
        val faltan = LinkedHashSet<String>()
        for (alb in albumes) {
            if (alb.portadaFam.isNotBlank() && PortadasFamilia.archivo(ctx, alb.portadaFam).isBlank()) {
                faltan += alb.portadaFam
            }
            for (f in alb.fotosBandeja) {
                if (f.famHash.isNotBlank() && PortadasFamilia.archivo(ctx, f.famHash).isBlank()) faltan += f.famHash
            }
            for (p in RepositorioAltair.paginasDe(alb.id)) {
                for (f in p.fotos) {
                    if (f.famHash.isNotBlank() && PortadasFamilia.archivo(ctx, f.famHash).isBlank()) faltan += f.famHash
                }
            }
        }
        if (faltan.isNotEmpty()) {
            PortadasFamilia.baja(faltan) { famImgVersion++ }
        }

        val sesActiva = runCatching { com.gonzalo.familia.LaFamilia.familia.sesion.dentro }.getOrDefault(false)
        if (!sesActiva) return@withContext
        for (alb in albumes) {
            var cambiosBandeja = false
            val nuevaBandeja = alb.fotosBandeja.map { f ->
                if (f.famHash.isNotBlank()) f else {
                    val src = archivoLocalSiExiste(ctx, f) ?: CacheMiniaturasDrive.miniaturaLocal(ctx, f.driveId)
                    val h = guardarEnFamiliaImg(src)
                    if (h.isNotBlank()) { cambiosBandeja = true; f.copy(famHash = h) } else f
                }
            }
            var nuevaPortadaFam = alb.portadaFam
            if (nuevaPortadaFam.isBlank()) {
                val srcCov = archivoLocalSiExiste(ctx, CapaFoto(driveId = alb.portadaDriveId, rutaLocal = alb.portadaLocal))
                    ?: CacheMiniaturasDrive.miniaturaLocal(ctx, alb.portadaDriveId)
                nuevaPortadaFam = guardarEnFamiliaImg(srcCov)
                    .ifBlank { nuevaBandeja.firstOrNull { it.famHash.isNotBlank() }?.famHash.orEmpty() }
            }
            val pags = RepositorioAltair.paginasDe(alb.id)
            for (p in pags) {
                var cambioPag = false
                val nf = p.fotos.map { f ->
                    if (f.famHash.isNotBlank()) f else {
                        val src = archivoLocalSiExiste(ctx, f) ?: CacheMiniaturasDrive.miniaturaLocal(ctx, f.driveId)
                        val h = guardarEnFamiliaImg(src)
                        if (h.isNotBlank()) { cambioPag = true; f.copy(famHash = h) } else f
                    }
                }
                if (cambioPag) {
                    if (nuevaPortadaFam.isBlank()) {
                        nuevaPortadaFam = nf.firstOrNull { it.famHash.isNotBlank() }?.famHash.orEmpty()
                    }
                    RepositorioAltair.guardaPagina(p.copy(fotos = nf))
                }
            }
            if (cambiosBandeja || nuevaPortadaFam != alb.portadaFam) {
                RepositorioAltair.guardaAlbum(alb.copy(fotosBandeja = nuevaBandeja, portadaFam = nuevaPortadaFam))
            }
        }
    }

    private fun nombreDeUri(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun esImagenPorNombre(nombre: String): Boolean {
        val ext = nombre.substringAfterLast('.', "").lowercase()
        return ext in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "dng")
    }
}
