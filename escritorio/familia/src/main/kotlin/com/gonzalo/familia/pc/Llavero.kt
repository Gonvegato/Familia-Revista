package com.gonzalo.familia.pc

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * El llavero del sistema: lo delicado de la familia en este ordenador (la sesión que comparten las apps de la familia y la clave con la
 * que se cifra lo de cada una). Se guarda como texto; nunca la contraseña.
 *
 *  - Mac: el Llavero (Keychain), con la orden `security` del sistema. Los elementos son de servicio «Familia».
 *  - Linux: el Secret Service (GNOME Keyring, KWallet…), con `secret-tool` (paquete `libsecret-tools`).
 *  - Windows: un archivo de la carpeta común cifrado con la protección de datos de Windows (DPAPI) para tu usuario: solo se puede
 *    abrir con tu sesión de Windows en este equipo.
 *  - Si no hay ninguno: un archivo que solo puede leer tu usuario (como `~/.ssh`), en la carpeta común de la familia.
 */
interface Llavero {
    fun lee(nombre: String): String?
    fun guarda(nombre: String, valor: String): Boolean
    fun borra(nombre: String)
    /** Qué llavero es (para Ajustes). */
    val nombre: String

    companion object {
        const val SERVICIO = "Familia"

        /** El de este sistema (si responde), o el archivo de repuesto. */
        val delSistema: Llavero by lazy {
            System.getProperty("familia.llavero")?.let { if (it == "archivo") return@lazy LlaveroArchivo(File(Sitio.comun, "llavero.json")) }
            val candidato: Llavero? = when (Sitio.sistema) {
                Sitio.Sistema.MAC -> LlaveroMac().takeIf { it.funciona() }
                Sitio.Sistema.LINUX -> LlaveroLinux().takeIf { it.funciona() }
                Sitio.Sistema.WINDOWS -> LlaveroWindows(File(Sitio.comun, "llavero.dpapi")).takeIf { it.funciona() }
                else -> null
            }
            candidato ?: LlaveroArchivo(File(Sitio.comun, "llavero.json"))
        }

        /** Para guardar cualquier texto como algo sin espacios ni comillas (lo que piden las órdenes del sistema). */
        fun codifica(s: String): String = Base64.getEncoder().encodeToString(s.toByteArray(Charsets.UTF_8))
        fun decodifica(s: String): String? = runCatching { String(Base64.getDecoder().decode(s.trim()), Charsets.UTF_8) }.getOrNull()
    }
}

/** Ejecuta una orden del sistema y devuelve (código, salida). [entrada] va por la entrada estándar (no se ve en la lista de procesos). */
internal fun orden(cmd: List<String>, entrada: String? = null, espera: Long = 15): Pair<Int, String> = runCatching {
    val p = ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    val salida = java.util.concurrent.atomic.AtomicReference("")
    val lector = Thread { salida.set(runCatching { p.inputStream.bufferedReader().use { it.readText() } }.getOrDefault("")) }.apply { isDaemon = true; start() }
    if (entrada != null) runCatching { p.outputStream.use { o -> o.write(entrada.toByteArray(Charsets.UTF_8)) } } else runCatching { p.outputStream.close() }
    if (!p.waitFor(espera, TimeUnit.SECONDS)) { p.destroyForcibly(); lector.join(500); -1 to "" }
    else { lector.join(2_000); p.exitValue() to salida.get() }
}.getOrDefault(-1 to "")

/** El Llavero del Mac (orden `security`). */
class LlaveroMac(private val servicio: String = Llavero.SERVICIO) : Llavero {
    override val nombre = "el Llavero del Mac"
    private fun comillas(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "").replace("\r", "") + "\""

    fun funciona(): Boolean = File("/usr/bin/security").canExecute() &&
        guarda("prueba", "ok") && lee("prueba") == "ok" && run { borra("prueba"); true }

    override fun lee(nombre: String): String? {
        val (c, s) = orden(listOf("/usr/bin/security", "find-generic-password", "-s", servicio, "-a", nombre, "-w"))
        return if (c == 0) Llavero.decodifica(s) else null
    }

    override fun guarda(nombre: String, valor: String): Boolean {
        // Por la entrada estándar (modo interactivo de `security`): el valor no aparece en la lista de procesos
        val (c, _) = orden(listOf("/usr/bin/security", "-i"), "add-generic-password -U -s ${comillas(servicio)} -a ${comillas(nombre)} -l ${comillas(servicio)} -w ${comillas(Llavero.codifica(valor))}\n")
        return c == 0 && lee(nombre) == valor
    }

    override fun borra(nombre: String) { orden(listOf("/usr/bin/security", "delete-generic-password", "-s", servicio, "-a", nombre)) }
}

/** El Secret Service de Linux (orden `secret-tool`). */
class LlaveroLinux(private val servicio: String = Llavero.SERVICIO.lowercase()) : Llavero {
    override val nombre = "el llavero del sistema (Secret Service)"

    fun funciona(): Boolean = orden(listOf("sh", "-c", "command -v secret-tool")).first == 0 &&
        guarda("prueba", "ok") && lee("prueba") == "ok" && run { borra("prueba"); true }

    override fun lee(nombre: String): String? {
        val (c, s) = orden(listOf("secret-tool", "lookup", "servicio", servicio, "nombre", nombre))
        return if (c == 0 && s.isNotBlank()) Llavero.decodifica(s) else null
    }

    override fun guarda(nombre: String, valor: String): Boolean {
        val (c, _) = orden(listOf("secret-tool", "store", "--label=Familia ($nombre)", "servicio", servicio, "nombre", nombre), Llavero.codifica(valor))
        return c == 0
    }

    override fun borra(nombre: String) { orden(listOf("secret-tool", "clear", "servicio", servicio, "nombre", nombre)) }
}

/**
 * El de Windows: un archivo cifrado con DPAPI (la protección de datos de Windows) para tu usuario. Todo lo guardado va en un solo
 * archivo: un mapa nombre → valor, en JSON, cifrado entero. Windows lo cifra con una clave atada a tu sesión: otro usuario del equipo, o
 * alguien que copie el archivo a otro ordenador, no puede abrirlo.
 *
 * DPAPI se usa a través de PowerShell (viene con Windows): lo que se cifra o descifra va por la entrada estándar, en Base64, nunca en la
 * línea de órdenes. Arrancar PowerShell tarda medio segundo, así que lo descifrado se recuerda mientras el archivo no cambie (una app
 * hermana puede escribirlo: se mira su fecha y su tamaño).
 *
 * [cifra] y [descifra] se pueden cambiar en las pruebas (fuera de Windows no hay DPAPI).
 */
class LlaveroWindows(
    private val archivo: File,
    private val cifra: (ByteArray) -> ByteArray? = { dpapi(it, proteger = true) },
    private val descifra: (ByteArray) -> ByteArray? = { dpapi(it, proteger = false) },
) : Llavero {
    override val nombre = "la protección de datos de Windows (para tu usuario)"
    private val cerrojo = Any()
    private var visto: Triple<Long, Long, Map<String, String>>? = null   // (fecha, tamaño, lo descifrado)

    fun funciona(): Boolean = runCatching {
        val prueba = "ok-" + System.nanoTime()
        val c = cifra(prueba.toByteArray(Charsets.UTF_8)) ?: return false
        descifra(c)?.toString(Charsets.UTF_8) == prueba
    }.getOrDefault(false)

    private fun todo(): Map<String, String> = synchronized(cerrojo) {
        if (!archivo.isFile) return emptyMap()
        val fecha = archivo.lastModified(); val tam = archivo.length()
        visto?.let { if (it.first == fecha && it.second == tam) return it.third }
        val claro = runCatching { descifra(Base64.getDecoder().decode(archivo.readText().trim())) }.getOrNull() ?: return emptyMap()
        val m = (com.gonzalo.familia.nucleo.Json.lee(claro.toString(Charsets.UTF_8)) as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value.toString() } ?: emptyMap()
        visto = Triple(fecha, tam, m)
        m
    }

    private fun escribe(m: Map<String, String>): Boolean = synchronized(cerrojo) {
        val cifrado = cifra(com.gonzalo.familia.nucleo.Json.escribe(m).toByteArray(Charsets.UTF_8)) ?: return false
        archivo.parentFile?.mkdirs()
        val tmp = File(archivo.parentFile, "${archivo.name}.${ProcessHandle.current().pid()}.${System.nanoTime()}.tmp")
        try {
            tmp.writeText(Base64.getEncoder().encodeToString(cifrado))
            if (!Sitio.sustituye(tmp, archivo)) return false
        } finally { tmp.delete() }
        visto = Triple(archivo.lastModified(), archivo.length(), m)
        true
    }

    override fun lee(nombre: String): String? = todo()[nombre]
    override fun guarda(nombre: String, valor: String): Boolean = synchronized(cerrojo) { escribe(todo() + (nombre to valor)) }
    override fun borra(nombre: String) { synchronized(cerrojo) { val m = todo(); if (nombre in m) escribe(m - nombre) } }

    companion object {
        private const val GUION = "\$ErrorActionPreference='Stop'; Add-Type -AssemblyName System.Security; " +
            "\$e=[Console]::In.ReadToEnd().Trim(); \$b=[Convert]::FromBase64String(\$e); " +
            "\$r=[Security.Cryptography.ProtectedData]::%s(\$b,\$null,[Security.Cryptography.DataProtectionScope]::CurrentUser); " +
            "[Console]::Out.Write([Convert]::ToBase64String(\$r))"

        /** Cifra o descifra con DPAPI para el usuario de la sesión. null si no se puede (no es Windows, PowerShell bloqueado…). */
        fun dpapi(datos: ByteArray, proteger: Boolean): ByteArray? {
            val (c, s) = orden(
                listOf("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", GUION.format(if (proteger) "Protect" else "Unprotect")),
                Base64.getEncoder().encodeToString(datos), espera = 30
            )
            if (c != 0 || s.isBlank()) return null
            return runCatching { Base64.getDecoder().decode(s.trim()) }.getOrNull()
        }
    }
}

/** El de repuesto: un archivo que solo puede leer tu usuario (permisos 600). */
class LlaveroArchivo(private val archivo: File) : Llavero {
    override val nombre = "un archivo privado de tu usuario (no hay llavero del sistema)"
    private val cerrojo = Any()

    private fun todo(): MutableMap<String, String> = synchronized(cerrojo) {
        val t = archivo.takeIf { it.isFile }?.readText() ?: return HashMap()
        com.gonzalo.familia.nucleo.Json.lee(t).let { m -> (m as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value.toString() }?.toMutableMap() } ?: HashMap()
    }

    private fun escribe(m: Map<String, String>) = synchronized(cerrojo) {
        archivo.parentFile?.mkdirs()
        val tmp = File(archivo.parentFile, "${archivo.name}.${ProcessHandle.current().pid()}.${Thread.currentThread().id}.${System.nanoTime()}.tmp")
        try {
            tmp.writeText("")
            runCatching { Files.setPosixFilePermissions(tmp.toPath(), setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)) }
            tmp.writeText(com.gonzalo.familia.nucleo.Json.escribe(m))
            Sitio.sustituye(tmp, archivo)
        } finally { tmp.delete() }
    }

    override fun lee(nombre: String): String? = todo()[nombre]?.let { Llavero.decodifica(it) }
    override fun guarda(nombre: String, valor: String): Boolean { synchronized(cerrojo) { escribe(todo().also { it[nombre] = Llavero.codifica(valor) }) }; return true }
    override fun borra(nombre: String) { synchronized(cerrojo) { val m = todo(); if (m.remove(nombre) != null) escribe(m) } }
}

/** En memoria (para las pruebas). */
class LlaveroMemoria : Llavero {
    override val nombre = "Memoria"
    val cosas = java.util.concurrent.ConcurrentHashMap<String, String>()
    override fun lee(nombre: String) = cosas[nombre]
    override fun guarda(nombre: String, valor: String): Boolean { cosas[nombre] = valor; return true }
    override fun borra(nombre: String) { cosas.remove(nombre) }
}
