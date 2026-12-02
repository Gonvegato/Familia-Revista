package com.gonzalo.hiedra.pc

import com.gonzalo.familia.nucleo.Json
import com.gonzalo.familia.nucleo.comoBool
import com.gonzalo.familia.nucleo.comoLista
import com.gonzalo.familia.nucleo.comoMapa
import com.gonzalo.familia.nucleo.comoTexto
import com.gonzalo.familia.pc.Actualizador
import com.gonzalo.familia.pc.Sitio
import java.io.File

/**
 * El registro de Windows, leído con su orden `reg query` (viene con Windows). De ahí salen la carpeta de Steam, los juegos de GOG y si
 * Orion se abre al iniciar sesión. Lo que escribe `reg` va en la página de códigos de la consola: se le pide UTF-8 (`chcp 65001`) para
 * que los nombres con tildes lleguen bien.
 */
object Registro {
    /** (En las pruebas: lo que «escribe» `reg query` para una clave; null: no existe.) */
    @Volatile var salidaPruebas: ((clave: String, recursivo: Boolean) -> String?)? = null

    private val LINEA = Regex("^\\s{4}(.+?)\\s{4}(REG_[A-Z_]+)(?:\\s{4}(.*))?$")

    /** Lo que escribe `reg query`: cada clave (una línea sin sangrar) con sus valores (`    nombre    REG_TIPO    valor`). */
    fun analiza(texto: String): Map<String, Map<String, String>> {
        val out = LinkedHashMap<String, MutableMap<String, String>>()
        var actual: MutableMap<String, String>? = null
        for (l in texto.lines()) {
            if (l.isBlank()) continue
            if (!l.startsWith(" ")) { actual = out.getOrPut(l.trim()) { LinkedHashMap() }; continue }
            val m = LINEA.find(l) ?: continue
            actual?.put(m.groupValues[1].trim(), m.groupValues[3].trim())
        }
        return out
    }

    /** Los valores de [clave] (y, si [recursivo], los de las que cuelgan de ella): clave → (nombre → valor). Vacío si no existe. */
    fun consulta(clave: String, recursivo: Boolean = false): Map<String, Map<String, String>> {
        salidaPruebas?.let { return analiza(it(clave, recursivo).orEmpty()) }
        if (Sitio.sistema != Sitio.Sistema.WINDOWS) return emptyMap()
        val orden = "chcp 65001>NUL & reg query \"$clave\"" + if (recursivo) " /s" else ""
        return analiza(Programas.salida(listOf("cmd.exe", "/c", orden), 15).orEmpty())
    }

    /** Un valor de una clave, o null (los nombres no distinguen mayúsculas). */
    fun valor(clave: String, nombre: String): String? =
        consulta(clave).values.firstOrNull()?.entries?.firstOrNull { it.key.equals(nombre, ignoreCase = true) }?.value?.takeIf { it.isNotBlank() }

    /** Un número del registro (`0x1a` o decimal). */
    fun numero(v: String?): Long? = v?.trim()?.let { if (it.startsWith("0x", true)) it.drop(2).toLongOrNull(16) else it.toLongOrNull() }
}

/** Lo de Windows que Orion necesita saber del sistema: las carpetas de siempre y abrir direcciones de las tiendas. */
object Windows {
    val es: Boolean get() = Sitio.sistema == Sitio.Sistema.WINDOWS

    private fun env(n: String): File? = System.getenv(n)?.takeIf { it.isNotBlank() }?.let(::File)
    val programas: List<File> get() = listOfNotNull(env("ProgramFiles"), env("ProgramFiles(x86)"), env("ProgramW6432")).distinct()
    val datosDeTodos: File get() = env("ProgramData") ?: File("C:\\ProgramData")
    val local: File get() = env("LOCALAPPDATA") ?: File(System.getProperty("user.home"), "AppData\\Local")
    val itinerante: File get() = env("APPDATA") ?: File(System.getProperty("user.home"), "AppData\\Roaming")

    /** La orden que abre una dirección de una tienda (`steam://…`, `com.epicgames.launcher://…`, `heroic://…`) con el programa que la atiende. */
    fun abreUrl(url: String): List<String> = listOf("rundll32", "url.dll,FileProtocolHandler", url)
}

/**
 * Los juegos del lanzador de Epic Games instalados en este PC: un archivo `.item` (JSON) por juego en
 * `%ProgramData%\Epic\EpicGamesLauncher\Data\Manifests`. Se abren con el lanzador de Epic
 * (`com.epicgames.launcher://apps/<espacio>%3A<artículo>%3A<app>?action=launch&silent=true`). Su clave es la misma que les da Heroic en
 * Linux (`heroic:legendary:<app>`): así el juego de la cuenta es el mismo en los dos ordenadores.
 */
object Epic {
    @Volatile var carpetaPruebas: File? = null

    fun carpeta(): File = carpetaPruebas ?: File(Windows.datosDeTodos, "Epic\\EpicGamesLauncher\\Data\\Manifests")

    fun url(espacio: String, articulo: String, app: String) =
        "com.epicgames.launcher://apps/" + listOf(espacio, articulo, app).filter { it.isNotBlank() }.joinToString("%3A") + "?action=launch&silent=true"

    /** El juego de un `.item` (null si no es un juego instalado entero: un complemento, el motor, una instalación a medias). */
    fun deItem(texto: String): JuegoPc? {
        val g = runCatching { Json.lee(texto) }.getOrNull().comoMapa()
        val app = g["AppName"].comoTexto().ifBlank { return null }
        val nombre = g["DisplayName"].comoTexto().ifBlank { return null }
        if (g["bIsIncompleteInstall"].comoBool()) return null
        // (un complemento cuelga de su juego; el motor y los proyectos no son «games»)
        val principal = g["MainGameAppName"].comoTexto()
        if (principal.isNotBlank() && principal != app) return null
        val categorias = g["AppCategories"].comoLista().map { it.comoTexto() }
        if (categorias.isNotEmpty() && "games" !in categorias) return null
        val carpeta = g["InstallLocation"].comoTexto()
        return JuegoPc("heroic:legendary:$app", nombre, "", fuente = Fuente.HEROIC, etiqueta = "Epic", carpeta = carpeta,
            extra = mapOf("runner" to "legendary", "app" to app, "url" to url(g["CatalogNamespace"].comoTexto(), g["CatalogItemId"].comoTexto(), app)))
    }

    fun juegos(): List<JuegoPc> {
        if (carpetaPruebas == null && !Windows.es) return emptyList()
        return carpeta().listFiles { f -> f.isFile && f.name.endsWith(".item", true) }.orEmpty()
            .mapNotNull { f -> runCatching { deItem(f.readText()) }.getOrNull() }.distinctBy { it.clave }.sortedBy { it.nombre.lowercase() }
    }
}

/**
 * Los juegos de GOG instalados en este PC (con GOG Galaxy o con su instalador suelto): GOG los apunta en el registro, en
 * `HKLM\SOFTWARE\WOW6432Node\GOG.com\Games\<id>` (`gameName`, `path`, `exe`, `workingDir`; `dependsOn` en los complementos). Se abren
 * directamente (no llevan protección): así Orion sabe cuándo se cierran y cuenta el tiempo. Su clave es la que les da Heroic en Linux
 * (`heroic:gog:<id>`).
 */
object Gog {
    private val CLAVES = listOf("HKLM\\SOFTWARE\\WOW6432Node\\GOG.com\\Games", "HKLM\\SOFTWARE\\GOG.com\\Games")

    fun deRegistro(claves: Map<String, Map<String, String>>): List<JuegoPc> = claves.values.mapNotNull { v ->
        fun de(n: String) = v.entries.firstOrNull { it.key.equals(n, true) }?.value.orEmpty()
        val id = de("gameID").ifBlank { return@mapNotNull null }
        val nombre = de("gameName").ifBlank { return@mapNotNull null }
        if (de("dependsOn").isNotBlank()) return@mapNotNull null   // un complemento
        val carpeta = de("path"); val exe = de("exe")
        JuegoPc("heroic:gog:$id", nombre, "", ruta = exe, fuente = Fuente.HEROIC, etiqueta = "GOG", carpeta = carpeta,
            extra = mapOf("runner" to "gog", "app" to id, "exe" to exe, "dir" to de("workingDir").ifBlank { carpeta }))
    }

    fun juegos(): List<JuegoPc> {
        if (Registro.salidaPruebas == null && !Windows.es) return emptyList()
        return CLAVES.flatMap { deRegistro(Registro.consulta(it, recursivo = true)) }.distinctBy { it.clave }.sortedBy { it.nombre.lowercase() }
    }
}

/**
 * Que Orion se abra sola al iniciar sesión (en la sala, a pantalla completa: para el PC de jugar conectado a la tele). En Windows, un
 * valor en `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`; en Linux, un `.desktop` en `~/.config/autostart` (lo mismo que hace
 * `instalar.sh --al-iniciar`). Es de tu usuario: no hace falta ser administrador.
 */
object AlIniciarSesion {
    private const val CLAVE = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    private const val NOMBRE = "Orion"
    private fun escritorio(): File = File(System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() } ?: File(System.getProperty("user.home"), ".config").path, "autostart/orion-sala.desktop")

    /** El programa de esta Orion instalada (null en desarrollo, o en el Mac: allí se pone en Ajustes del Sistema → Ítems de inicio). */
    fun programa(sitio: File? = Actualizador.instalada(), sistema: Sitio.Sistema = Sitio.sistema): File? = when (sistema) {
        Sitio.Sistema.WINDOWS -> sitio?.let { File(it, "Orion.exe") }
        Sitio.Sistema.LINUX -> sitio?.let { File(it, "bin/Orion") }
        else -> null
    }?.takeIf { it.isFile }

    /** ¿Se puede poner y quitar desde aquí? */
    val disponible: Boolean get() = programa() != null

    /** Lo que se apunta en Windows: el programa entre comillas y `--sala`. */
    fun ordenWindows(programa: File) = "\"${programa.absolutePath}\" --sala"
    /** El `.desktop` de Linux. */
    fun desktopLinux(programa: File) = "[Desktop Entry]\nType=Application\nName=Orion (sala)\nExec=\"${programa.absolutePath}\" --sala\nX-GNOME-Autostart-enabled=true\n"

    val activo: Boolean get() = when (Sitio.sistema) {
        Sitio.Sistema.WINDOWS -> Registro.valor(CLAVE, NOMBRE) != null
        Sitio.Sistema.LINUX -> escritorio().isFile || File(escritorio().parentFile, "orion.desktop").isFile
        else -> false
    }

    /** Lo pone o lo quita. Devuelve si quedó como se pidió. */
    fun pon(si: Boolean): Boolean = runCatching {
        when (Sitio.sistema) {
            Sitio.Sistema.WINDOWS -> {
                val orden = if (si) listOf("reg", "add", CLAVE, "/v", NOMBRE, "/t", "REG_SZ", "/d", ordenWindows(programa() ?: return false), "/f")
                            else listOf("reg", "delete", CLAVE, "/v", NOMBRE, "/f")
                Programas.salida(orden, 10)
            }
            Sitio.Sistema.LINUX -> {
                val f = escritorio()
                if (si) { f.parentFile.mkdirs(); f.writeText(desktopLinux(programa() ?: return false)) } else { f.delete(); File(f.parentFile, "orion.desktop").delete() }
            }
            else -> return false
        }
        activo == si
    }.getOrDefault(false)
}
