package com.gonzalo.familia.pc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Lo propio de Windows que se puede comprobar en cualquier sistema (dónde está cada cosa, qué versión se coge, el guion que instala la
 * versión nueva, el llavero cifrado), y, solo en Windows de verdad (el trabajo de GitHub que hace los instaladores), la protección de
 * datos de Windows y el guion.
 */
class WindowsTest {
    private fun tmp(n: String) = Files.createTempDirectory(n).toFile()

    @Test fun enWindowsSeCogeElMsiYNoElPaqueteDeLinux() {
        val p = Actualizador.patron("hiedra", Sitio.Sistema.WINDOWS, deb = false)
        assertEquals("1.5.0", p.find("Orion-1.5.0-windows.msi")!!.groupValues[1])
        assertNull(p.find("Orion-1.5.0-linux.tar.gz")); assertNull(p.find("Orion-1.5.0-mac.dmg")); assertNull(p.find("Orion-1.5.0.apk"))
        assertNull("no la de otra app", p.find("Lyra-1.5.0-windows.msi"))
        assertNotNull("ni Linux coge la de Windows", Actualizador.patron("hiedra", Sitio.Sistema.LINUX, deb = false).find("Orion-1.5.0-linux.tar.gz"))
        assertNull(Actualizador.patron("hiedra", Sitio.Sistema.LINUX, deb = false).find("Orion-1.5.0-windows.msi"))
    }

    @Test fun laAppSabeDondeEstaInstaladaEnWindows() {
        // `<App>\app\resources` (un nivel menos que en Linux y en el Mac)
        val raiz = tmp("win"); val orion = File(raiz, "Orion"); File(orion, "app/resources").mkdirs()
        assertEquals(orion.absoluteFile, Actualizador.instalada(File(orion, "app/resources").path, Sitio.Sistema.WINDOWS))
        assertFalse("la de Linux sube tres", Actualizador.instalada(File(orion, "app/resources").path, Sitio.Sistema.LINUX) == orion.absoluteFile)
        // Las hermanas, al lado: `<App>\<App>.exe`
        File(raiz, "Lyra").mkdirs(); File(raiz, "Lyra/Lyra.exe").writeText("x")
        assertEquals(File(raiz, "Lyra/Lyra.exe"), HermanasPc.donde("marfil", orion, Sitio.Sistema.WINDOWS, tmp("casa")))
        assertNull(HermanasPc.donde("cobalto", orion, Sitio.Sistema.WINDOWS, tmp("casa")))
    }

    @Test fun elGuionQueInstalaEsperaAlProcesoYLasRutasVanComoArgumentos() {
        val g = Actualizador.GUION_WINDOWS
        assertTrue("solo ASCII: un .cmd no se lee en Unicode", g.all { it.code < 128 })
        assertTrue(g.contains("tasklist /FI \"PID eq %~3\"")); assertTrue(g.contains("msiexec /i \"%~1\" /qn /norestart"))
        assertTrue("abre la app solo si se pidió", g.contains("if /i \"%~4\"==\"abrir\" start \"\" \"%~2\""))
        assertTrue("líneas de Windows", g.contains("\r\n") && !g.replace("\r\n", "").contains("\n"))
        // Lo que se lanza: suelto (start), con las rutas (con espacios) como argumentos
        val dir = tmp("act"); val msi = File(dir, "Orion-1.5.0-windows.msi").also { it.writeText("x") }
        val donde = File(tmp("Jose Perez "), "Orion")
        var lanzado: List<String> = emptyList()
        val programa = Actualizador.ponWindows(msi, "hiedra", donde, reabrir = true) { lanzado = it }
        assertEquals(File(donde, "Orion.exe"), programa)
        assertEquals(listOf("cmd.exe", "/c", "start", "\"\"", "/min", "cmd.exe", "/c"), lanzado.take(7))
        assertEquals(File(dir, "poner.cmd").absolutePath, lanzado[7]); assertEquals(msi.absolutePath, lanzado[8]); assertEquals(programa.absolutePath, lanzado[9])
        assertEquals(ProcessHandle.current().pid().toString(), lanzado[10]); assertEquals("abrir", lanzado[11])
        assertEquals(g, File(dir, "poner.cmd").readText(Charsets.US_ASCII))
    }

    @Test fun elLlaveroDeWindowsGuardaTodoCifradoEnUnArchivo() {
        // (fuera de Windows no hay DPAPI: un cifrado de mentira que se nota, para ver que al disco no va nada en claro)
        val cifra: (ByteArray) -> ByteArray? = { b -> ByteArray(b.size) { i -> (b[i].toInt() xor 0x5A).toByte() } }
        var descifrados = 0
        val archivo = File(tmp("llavero"), "llavero.dpapi")
        val l = LlaveroWindows(archivo, cifra) { descifrados++; cifra(it) }
        assertTrue(l.funciona())
        assertNull(l.lee("sesion"))
        assertTrue(l.guarda("sesion", "el pase de la cuenta")); assertTrue(l.guarda("clave-disco", "abc"))
        assertEquals("el pase de la cuenta", l.lee("sesion")); assertEquals("abc", l.lee("clave-disco"))
        assertFalse("en el disco no se lee", archivo.readText().contains("pase") || String(java.util.Base64.getDecoder().decode(archivo.readText())).contains("pase"))
        // Otra app (otro objeto) lo lee; y lo descifrado se recuerda mientras el archivo no cambie
        val otra = LlaveroWindows(archivo, cifra) { descifrados++; cifra(it) }
        val antes = descifrados
        assertEquals("abc", otra.lee("clave-disco")); assertEquals("el pase de la cuenta", otra.lee("sesion")); assertEquals("abc", otra.lee("clave-disco"))
        assertEquals("una sola vez", antes + 1, descifrados)
        l.borra("sesion")
        Thread.sleep(15)
        assertNull(LlaveroWindows(archivo, cifra, cifra).lee("sesion")); assertEquals("abc", LlaveroWindows(archivo, cifra, cifra).lee("clave-disco"))
        // Si no se puede cifrar (PowerShell bloqueado), no funciona y no se guarda nada en claro
        val roto = LlaveroWindows(File(tmp("roto"), "x.dpapi"), { null }, { null })
        assertFalse(roto.funciona()); assertFalse(roto.guarda("a", "b"))
    }

    @Test fun sustituirUnArchivoQueYaExisteFuncionaEnTodosLosSistemas() {
        val dir = tmp("sust"); val f = File(dir, "doc.json").also { it.writeText("viejo") }
        val t = File(dir, "doc.json.tmp").also { it.writeText("nuevo") }
        assertTrue(Sitio.sustituye(t, f)); assertEquals("nuevo", f.readText()); assertFalse(t.exists())
    }

    // ---------------------------------------------------------------- solo en Windows de verdad

    @Test fun enWindowsLaProteccionDeDatosCifraYDescifra() {
        assumeTrue(Sitio.sistema == Sitio.Sistema.WINDOWS)
        val claro = "la sesión de la familia, con tildes y ñ".toByteArray(Charsets.UTF_8)
        val cifrado = LlaveroWindows.dpapi(claro, proteger = true)
        assertNotNull("PowerShell y DPAPI responden", cifrado)
        assertFalse(cifrado!!.contentEquals(claro))
        assertEquals(String(claro, Charsets.UTF_8), String(LlaveroWindows.dpapi(cifrado, proteger = false)!!, Charsets.UTF_8))
        val f = File(tmp("dpapi"), "llavero.dpapi")
        val l = LlaveroWindows(f)
        assertTrue(l.funciona()); assertTrue(l.guarda("prueba", "vale"))
        assertEquals("vale", l.lee("prueba")); assertEquals("otra app lo lee", "vale", LlaveroWindows(f).lee("prueba"))
        assertFalse("en el disco no va en claro", f.readText().contains("vale"))
    }

    @Test fun enWindowsLosDatosVanALaCarpetaDeProgramasDeTuUsuario() {
        assumeTrue(Sitio.sistema == Sitio.Sistema.WINDOWS && System.getProperty("familia.dir") == null && System.getenv("FAMILIA_DIR") == null)
        assertTrue(Sitio.raiz.path.endsWith("Familia")); assertTrue(Sitio.raiz.path.contains("AppData", ignoreCase = true))
        assertTrue(Sitio.dispositivo("pruebawin").contains("-win-"))
    }

    @Test fun enWindowsElGuionEsperaInstalaYSeBorra() {
        assumeTrue(Sitio.sistema == Sitio.Sistema.WINDOWS)
        // Con un «instalador» que no existe, msiexec falla sin tocar nada; lo que se comprueba es que el guion corre entero y se borra
        val dir = tmp("guion"); val guion = File(dir, "poner.cmd").also { it.writeText(Actualizador.GUION_WINDOWS, Charsets.US_ASCII) }
        val msi = File(dir, "no existe.msi").also { it.writeText("x") }
        val p = ProcessBuilder("cmd.exe", "/c", guion.absolutePath, msi.absolutePath, File(dir, "nada.exe").absolutePath, "999999", "no")
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        assertTrue("acaba solo", p.waitFor(90, java.util.concurrent.TimeUnit.SECONDS))
        assertFalse("borra el instalador", msi.exists()); assertFalse("y se borra a sí mismo", guion.exists())
    }
}
