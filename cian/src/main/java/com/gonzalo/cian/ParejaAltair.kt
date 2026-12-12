package com.gonzalo.cian

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.PortadasFamilia
import com.gonzalo.familia.nucleo.Json
import com.gonzalo.familia.nucleo.RedJava
import com.gonzalo.familia.nucleo.comoTexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Álbumes de tu pareja en solo lectura usando `/users/<uid>/partner` y `LaFamilia.ajena(partnerUid, col)`.
 * Si ya vinculaste a tu pareja en Polaris (o aquí en Ajustes → Cuenta), Altair descubre el UID automáticamente.
 */
object ParejaAltair {
    private const val PREFS = "altair_pareja"
    private const val K_UID = "uid"
    private const val K_USER = "user"

    var uid by mutableStateOf("")
        private set
    var usuario by mutableStateOf("")
        private set
    var version by mutableIntStateOf(0)
        private set

    fun cargar(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        uid = p.getString(K_UID, "").orEmpty()
        usuario = p.getString(K_USER, "").orEmpty()
    }

    private fun guardar(ctx: Context, nuevoUid: String, nuevoUser: String) {
        uid = nuevoUid
        usuario = nuevoUser
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(K_UID, nuevoUid)
            .putString(K_USER, nuevoUser)
            .apply()
        version++
    }

    /** Descubre desde Firebase el UID y nombre de usuario de tu pareja (`/users/<uid>/partner`). */
    suspend fun refrescar(ctx: Context) = withContext(Dispatchers.IO) {
        val ses = runCatching { LaFamilia.familia.sesion }.getOrNull() ?: return@withContext
        if (!ses.dentro) return@withContext
        val red = RedJava()
        val pResp = runCatching { red.pedir("GET", ses.url("/users/${ses.uid}/partner", conPase = true)) }.getOrNull()
        if (pResp == null || !pResp.ok) return@withContext
        val pUid = runCatching { Json.lee(pResp.cuerpo) }.getOrNull().comoTexto().trim()
        if (pUid.isBlank()) {
            if (uid.isNotBlank()) guardar(ctx, "", "")
            return@withContext
        }
        val nResp = runCatching { red.pedir("GET", ses.url("/users/$pUid/name", conPase = true)) }.getOrNull()
        val uResp = runCatching { red.pedir("GET", ses.url("/users/$pUid/user", conPase = true)) }.getOrNull()
        val nombre = (if (nResp?.ok == true) runCatching { Json.lee(nResp.cuerpo) }.getOrNull().comoTexto().trim() else "")
            .ifBlank { if (uResp?.ok == true) runCatching { Json.lee(uResp.cuerpo) }.getOrNull().comoTexto().trim() else "" }
        // Suscribir colecciones ajenas de álbumes y páginas
        runCatching {
            LaFamilia.ajena(pUid, "albumes")
            LaFamilia.ajena(pUid, "album_paginas")
            LaFamilia.familia.escucha()
        }
        if (pUid != uid || (nombre.isNotBlank() && nombre != usuario)) {
            guardar(ctx, pUid, nombre)
        }
        asegurarImagenesPareja(ctx, pUid)
    }

    /** Vincula a tu pareja por nombre de usuario (igual que Polaris → Ajustes → Cuenta). */
    suspend fun vincularPorUsuario(ctx: Context, userInput: String): String = withContext(Dispatchers.IO) {
        val ses = LaFamilia.familia.sesion
        require(ses.dentro) { "Primero inicia sesión en tu cuenta de La Familia" }
        val norm = ses.normUsuario(userInput)
        require(norm.isNotBlank()) { "Escribe el usuario de tu pareja" }
        if (norm == ses.usuario) throw IllegalStateException("Ese eres tú")
        val red = RedJava()
        val rUid = red.pedir("GET", ses.url("/usernames/$norm", conPase = true))
        val pUid = if (rUid.ok) runCatching { Json.lee(rUid.cuerpo) }.getOrNull().comoTexto().trim() else ""
        if (pUid.isBlank()) throw IllegalStateException("No hay nadie con el usuario «$norm»")
        if (pUid == ses.uid) throw IllegalStateException("Ese eres tú")
        val rPut = red.pedir("PUT", ses.url("/users/${ses.uid}/partner", conPase = true), Json.escribe(pUid))
        if (!rPut.ok) throw IllegalStateException("No se pudo guardar el vínculo (${rPut.codigo})")
        guardar(ctx, pUid, norm)
        runCatching {
            LaFamilia.ajena(pUid, "albumes")
            LaFamilia.ajena(pUid, "album_paginas")
            LaFamilia.familia.sincroniza()
            asegurarImagenesPareja(ctx, pUid)
        }
        norm
    }

    suspend fun desvincular(ctx: Context) = withContext(Dispatchers.IO) {
        val ses = runCatching { LaFamilia.familia.sesion }.getOrNull()
        if (ses != null && ses.dentro) {
            runCatching { RedJava().pedir("DELETE", ses.url("/users/${ses.uid}/partner", conPase = true)) }
        }
        guardar(ctx, "", "")
    }

    fun asegurarImagenesPareja(ctx: Context, pUid: String = uid) {
        if (pUid.isBlank()) return
        val faltan = LinkedHashSet<String>()
        runCatching {
            for (alb in albumesPareja()) {
                if (alb.portadaFam.isNotBlank() && PortadasFamilia.archivo(ctx, alb.portadaFam).isBlank()) {
                    faltan += alb.portadaFam
                }
                for (f in alb.fotosBandeja) {
                    if (f.famHash.isNotBlank() && PortadasFamilia.archivo(ctx, f.famHash).isBlank()) faltan += f.famHash
                }
                for (pag in paginasParejaDe(alb.id)) {
                    for (f in pag.fotos) {
                        if (f.famHash.isNotBlank() && PortadasFamilia.archivo(ctx, f.famHash).isBlank()) faltan += f.famHash
                    }
                }
            }
        }
        if (faltan.isNotEmpty()) {
            PortadasFamilia.baja(faltan, deUid = pUid) { version++ }
        }
    }

    private fun limpiaFotoPareja(f: CapaFoto): CapaFoto =
        f.copy(driveId = "", rutaLocal = "", miniaturaUrl = "")

    private fun limpiaAlbumPareja(a: Album): Album =
        a.copy(
            portadaDriveId = "",
            portadaLocal = "",
            fotosBandeja = a.fotosBandeja.map(::limpiaFotoPareja),
        )

    fun albumesPareja(): List<Album> {
        val pUid = uid
        if (pUid.isBlank()) return emptyList()
        return runCatching {
            LaFamilia.ajena(pUid, "albumes").vivos()
                .map { limpiaAlbumPareja(Album.desdeCamposCuenta(it.ref, it.campos)) }
                .filter { !it.archivado }
                .sortedByDescending { it.actualizadoEn }
        }.getOrDefault(emptyList())
    }

    fun albumPareja(albumId: String): Album? {
        val pUid = uid
        if (pUid.isBlank()) return null
        return runCatching {
            LaFamilia.ajena(pUid, "albumes").nodo(albumId)?.takeIf { !it.borrado }
                ?.let { limpiaAlbumPareja(Album.desdeCamposCuenta(it.ref, it.campos)) }
        }.getOrNull()
    }

    fun paginasParejaDe(albumId: String): List<PaginaAlbum> {
        val pUid = uid
        if (pUid.isBlank()) return emptyList()
        return runCatching {
            LaFamilia.ajena(pUid, "album_paginas").vivos()
                .map { pag ->
                    val p = PaginaAlbum.desdeCamposCuenta(pag.ref, pag.campos)
                    p.copy(fotos = p.fotos.map(::limpiaFotoPareja))
                }
                .filter { it.albumId == albumId }
                .sortedBy { it.orden }
        }.getOrDefault(emptyList())
    }
}
