package com.gonzalo.familia.pc

import java.io.File
import java.util.Locale

/**
 * Dónde vive cada cosa en el ordenador. En la cuenta está todo; aquí solo hay la caché para funcionar sin conexión, lo pendiente
 * de subir y lo que es de este ordenador (dónde está un archivo, la ventana…).
 *
 *  - Mac: `~/Library/Application Support/Familia/<App>`
 *  - Linux: `$XDG_DATA_HOME/familia/<app>` (o `~/.local/share/familia/<app>`)
 *  - Windows: `%LOCALAPPDATA%\Familia\<App>` (lo de este ordenador y de tu usuario; no viaja con el perfil a otros equipos)
 *
 * En las pruebas, la propiedad `familia.dir` (o la variable `FAMILIA_DIR`) lo cambia todo de sitio.
 */
object Sitio {
    enum class Sistema { MAC, LINUX, WINDOWS, OTRO }

    val sistema: Sistema = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).let {
        when {
            it.contains("mac") || it.contains("darwin") -> Sistema.MAC
            it.contains("linux") -> Sistema.LINUX
            it.contains("windows") -> Sistema.WINDOWS
            else -> Sistema.OTRO
        }
    }

    private val casa = File(System.getProperty("user.home"))

    /** La carpeta de toda la familia en este ordenador (la de cada app cuelga de aquí). */
    val raiz: File get() {
        (System.getProperty("familia.dir") ?: System.getenv("FAMILIA_DIR"))?.takeIf { it.isNotBlank() }?.let { return File(it) }
        return when (sistema) {
            Sistema.MAC -> File(casa, "Library/Application Support/Familia")
            Sistema.WINDOWS -> File(System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() } ?: File(File(casa, "AppData"), "Local").path, "Familia")
            else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: File(casa, ".local/share").path, "familia")
        }
    }

    /** La carpeta de una app («azabache», «cobalto», «hiedra», «marfil»). */
    fun de(app: String): File = File(raiz, if (mayusculas) app.replaceFirstChar { it.uppercase() } else app).also { it.mkdirs() }

    /** En el Mac y en Windows las carpetas van con mayúscula («Familia/Hiedra»), como es costumbre allí; en Linux, en minúsculas. */
    private val mayusculas get() = sistema == Sistema.MAC || sistema == Sistema.WINDOWS

    /** Lo común a las apps de la familia de este ordenador (el llavero de repuesto). */
    val comun: File get() = File(raiz, if (mayusculas) "Comun" else "comun").also { it.mkdirs() }

    /** El nombre del equipo, para enseñarlo («portátil de Gonzalo»). */
    val nombreEquipo: String by lazy {
        runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull().orEmpty().substringBefore('.').ifBlank {
            System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() } ?: when (sistema) { Sistema.MAC -> "Mac"; Sistema.WINDOWS -> "PC"; else -> "Linux" }
        }
    }

    /**
     * El número de esta app en este ordenador para lo que se apunta por dispositivo (`tiempo/<cosa>~<dispositivo>`,
     * `palabras/<dispositivo>`), como en Android («marfil-1a2b3c4d»): se crea una vez y no cambia aunque cambie el nombre del equipo.
     */
    fun dispositivo(app: String): String {
        val f = File(de(app), "dispositivo.txt")
        f.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        val so = when (sistema) { Sistema.MAC -> "mac"; Sistema.WINDOWS -> "win"; else -> "linux" }
        val id = "$app-$so-" + java.util.UUID.randomUUID().toString().replace("-", "").take(8)
        runCatching { f.writeText(id) }
        return id
    }

    /** Abre un archivo o una dirección con el programa que toque en este sistema. */
    /** El nombre del sistema, para enseñarlo (Ajustes → Versión). */
    val nombreSistema: String get() = when (sistema) { Sistema.MAC -> "macOS"; Sistema.WINDOWS -> "Windows"; Sistema.LINUX -> "Linux"; else -> System.getProperty("os.name").orEmpty() }

    /**
     * Pone [tmp] en el sitio de [destino] de una vez (lo que había se sustituye entero o no se toca). En Windows `File.renameTo` falla
     * si el destino existe, así que se usa `Files.move` con sustitución; si el sistema de archivos no sabe hacerlo de golpe, sin ello.
     */
    fun sustituye(tmp: File, destino: File): Boolean = runCatching {
        try { java.nio.file.Files.move(tmp.toPath(), destino.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE) }
        catch (e: java.nio.file.AtomicMoveNotSupportedException) { java.nio.file.Files.move(tmp.toPath(), destino.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
        true
    }.getOrDefault(false)

    fun abre(que: String): Boolean = runCatching {
        val orden = when (sistema) {
            Sistema.MAC -> listOf("open", que)
            // (rundll32 y no «cmd /c start»: a cmd habría que escaparle los &, ^ y % de una dirección)
            Sistema.WINDOWS -> listOf("rundll32", "url.dll,FileProtocolHandler", que)
            else -> listOf("xdg-open", que)
        }
        // (su salida se descarta: sin leerla, un navegador o un reproductor que escribe mucho se quedaba parado al llenar la tubería)
        ProcessBuilder(orden).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); true
    }.getOrDefault(false)
}
