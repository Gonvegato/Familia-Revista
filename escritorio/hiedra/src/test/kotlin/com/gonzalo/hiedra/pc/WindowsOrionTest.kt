package com.gonzalo.hiedra.pc

import com.gonzalo.familia.pc.Sitio
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Orion en Windows: lo que lee del registro (la carpeta de Steam, los juegos de GOG, el juego que Steam tiene abierto), los juegos del
 * lanzador de Epic, cómo se reconoce un juego abierto por su carpeta, los emuladores y abrirse al iniciar sesión. Con textos y archivos de
 * ejemplo (valen en cualquier sistema); al final, lo que solo se puede comprobar en un Windows de verdad.
 */
class WindowsOrionTest {
    @get:Rule val tmp = TemporaryFolder()

    @Before fun prepara() { Pc.paraPruebas(tmp.root, emptyList()); Programas.flatpaksPruebas = emptySet() }
    @After fun fuera() {
        Pc.paraPruebas(null, null); Programas.pathPruebas = null; Programas.flatpaksPruebas = null
        Registro.salidaPruebas = null; Epic.carpetaPruebas = null; Emulacion.carpetasWindowsPruebas = null; Emulacion.instaladoPruebas = null
    }

    private val GOG = """

        HKEY_LOCAL_MACHINE\SOFTWARE\WOW6432Node\GOG.com\Games\1207658924
            gameID    REG_SZ    1207658924
            gameName    REG_SZ    The Witcher: Edición Mejorada
            path    REG_SZ    D:\GOG Games\The Witcher
            exe    REG_SZ    D:\GOG Games\The Witcher\System\witcher.exe
            workingDir    REG_SZ    D:\GOG Games\The Witcher\System
            dependsOn    REG_SZ    

        HKEY_LOCAL_MACHINE\SOFTWARE\WOW6432Node\GOG.com\Games\1207658925
            gameID    REG_SZ    1207658925
            gameName    REG_SZ    The Witcher - Banda sonora
            path    REG_SZ    D:\GOG Games\The Witcher
            dependsOn    REG_SZ    1207658924
    """.trimIndent()

    @Test fun elRegistroSeLeeConSusClavesYSusValores() {
        val r = Registro.analiza(GOG)
        assertEquals(2, r.size)
        val w = r["HKEY_LOCAL_MACHINE\\SOFTWARE\\WOW6432Node\\GOG.com\\Games\\1207658924"]!!
        assertEquals("The Witcher: Edición Mejorada", w["gameName"]); assertEquals("D:\\GOG Games\\The Witcher\\System\\witcher.exe", w["exe"])
        assertEquals("un valor vacío", "", w["dependsOn"])
        // Un número (lo que apunta Steam) y una clave que no existe
        assertEquals(1145360L, Registro.numero("0x117a10")); assertEquals(0L, Registro.numero("0x0")); assertNull(Registro.numero(null))
        assertTrue(Registro.analiza("ERROR: The system was unable to find the specified registry key or value.").values.all { it.isEmpty() })
    }

    @Test fun losJuegosDeGogSalenDelRegistroSinSusComplementos() {
        Registro.salidaPruebas = { clave, _ -> if (clave.contains("WOW6432Node\\GOG.com")) GOG else null }
        val l = Gog.juegos()
        assertEquals(listOf("The Witcher: Edición Mejorada"), l.map { it.nombre })
        val j = l.single()
        assertEquals("la misma clave que le da Heroic en Linux", "heroic:gog:1207658924", j.clave)
        assertEquals("GOG", j.etiqueta); assertEquals(Fuente.HEROIC, j.fuente)
        assertEquals("D:\\GOG Games\\The Witcher\\System\\witcher.exe", j.extra["exe"]); assertEquals("D:\\GOG Games\\The Witcher\\System", j.extra["dir"])
        assertEquals("D:\\GOG Games\\The Witcher", j.carpeta)
    }

    @Test fun losJuegosDeEpicSalenDeSusManifiestos() {
        val dir = tmp.newFolder("Manifests"); Epic.carpetaPruebas = dir
        File(dir, "a.item").writeText("""{"FormatVersion":0,"bIsIncompleteInstall":false,"AppCategories":["public","games","applications"],"DisplayName":"Alan Wake 2",
            "InstallLocation":"E:\\Epic Games\\AlanWake2","AppName":"c4763f236d08423eb47b4c3008779c84","CatalogNamespace":"dc9d2e595d0e4650b35d659f90d41059",
            "CatalogItemId":"9dbf04e8af7e4fd08e2f2e89c9e2c8f3","MainGameAppName":"c4763f236d08423eb47b4c3008779c84"}""")
        File(dir, "b.item").writeText("""{"bIsIncompleteInstall":true,"AppCategories":["games"],"DisplayName":"A medias","AppName":"medias","InstallLocation":"E:\\x"}""")
        File(dir, "c.item").writeText("""{"AppCategories":["engines"],"DisplayName":"Unreal Engine","AppName":"UE_5.4","InstallLocation":"E:\\UE"}""")
        File(dir, "d.item").writeText("""{"AppCategories":["games"],"DisplayName":"Un complemento","AppName":"dlc1","MainGameAppName":"c4763f236d08423eb47b4c3008779c84","InstallLocation":"E:\\x"}""")
        File(dir, "roto.item").writeText("{esto no es json")
        val l = Epic.juegos()
        assertEquals(listOf("Alan Wake 2"), l.map { it.nombre })
        val j = l.single()
        assertEquals("heroic:legendary:c4763f236d08423eb47b4c3008779c84", j.clave); assertEquals("Epic", j.etiqueta)
        assertEquals("E:\\Epic Games\\AlanWake2", j.carpeta)
        assertEquals("com.epicgames.launcher://apps/dc9d2e595d0e4650b35d659f90d41059%3A9dbf04e8af7e4fd08e2f2e89c9e2c8f3%3Ac4763f236d08423eb47b4c3008779c84?action=launch&silent=true", j.extra["url"])
        // Y entran en lo de este ordenador, junto a lo demás
        assertTrue(Pc.todos().any { it.clave == j.clave })
    }

    @Test fun elJuegoQueSteamTieneAbiertoSeLeeDelRegistro() {
        Registro.salidaPruebas = { clave, _ -> if (clave.endsWith("Valve\\Steam")) "\nHKEY_CURRENT_USER\\Software\\Valve\\Steam\n    SteamPath    REG_SZ    c:/program files (x86)/steam\n    RunningAppID    REG_DWORD    0x117a10\n" else null }
        assertEquals(setOf("1145360"), Steam.enMarchaWindows())
        assertEquals("c:/program files (x86)/steam", Registro.valor("HKCU\\Software\\Valve\\Steam", "steampath"))
        Registro.salidaPruebas = { _, _ -> "\nHKEY_CURRENT_USER\\Software\\Valve\\Steam\n    RunningAppID    REG_DWORD    0x0\n" }
        assertTrue(Steam.enMarchaWindows().isEmpty())
        Registro.salidaPruebas = { _, _ -> null }
        assertTrue("sin Steam", Steam.enMarchaWindows().isEmpty())
    }

    @Test fun unJuegoSeReconocePorSuCarpetaTambienEnWindows() {
        // En Windows se ve el programa de cada proceso (su ruta)
        val lineas = listOf("C:\\Windows\\System32\\svchost.exe", "E:\\Epic Games\\AlanWake2\\AlanWake2.exe", "D:\\GOG GAMES\\The Witcher\\System\\witcher.exe")
        assertTrue(Procesos.hayDe("E:\\Epic Games\\AlanWake2", lineas))
        assertTrue("sin mirar mayúsculas", Procesos.hayDe("D:\\GOG Games\\The Witcher", lineas))
        assertFalse(Procesos.hayDe("E:\\Epic Games\\AlanWake", lineas))
        assertFalse(Procesos.hayDe("C:\\", lineas))
        // Y el tiempo de un juego de Epic se cuenta mientras se ve abierto
        val p = Pc.Partida("heroic:legendary:x", "Alan Wake 2", "", 1_000L, "", cuenta = true)
        Pc.vigilaParaPruebas(p, "E:\\Epic Games\\AlanWake2")
        Pc.mira(10_000L, lineas); Pc.mira(70_000L, lineas)
        assertTrue(p.enMarcha)
        Pc.mira(80_000L, emptyList()); Pc.mira(90_000L, emptyList())
        assertEquals("un minuto visto", 60_000L, Pc.ultimaTerminadaParaPruebas)
    }

    @Test fun unJuegoDeSteamAbiertoEnWindowsSeVePorElRegistro() {
        val p = Pc.Partida("steam:1145360", "Hades II", "", 1_000L, "").also { Pc.vigilaParaPruebas(it, "") }
        // (vigilaParaPruebas no pone el id de Steam: se comprueba que con el registro la mirada lo ve como «de fuera» si está en la biblioteca;
        // aquí, lo básico: sin nada en el registro no se ve, y la partida sin carpeta no se da por vista)
        Pc.mira(5_000L, emptyList(), emptySet())
        assertFalse(p.enMarcha)
    }

    @Test fun losEmuladoresSeBuscanEnSusCarpetasDeWindows() {
        val emus = tmp.newFolder("Emuladores")
        File(emus, "RetroArch").mkdirs(); File(emus, "RetroArch/retroarch.exe").writeText("x")
        File(emus, "RetroArch/cores").mkdirs(); File(emus, "RetroArch/cores/mgba_libretro.dll").writeText("x")
        File(emus, "Dolphin").mkdirs(); File(emus, "Dolphin/Dolphin.exe").writeText("x")
        Emulacion.carpetasWindowsPruebas = { e -> listOf(File(emus, e.nombre)) }
        val dolphin = Emulacion.EMULADORES.first { it.id == "dolphin" }
        assertEquals(Instalado.Binario(File(emus, "Dolphin/Dolphin.exe").path), Emulacion.instalado(dolphin))
        assertNull("PCSX2 no está", Emulacion.instalado(Emulacion.EMULADORES.first { it.id == "pcsx2" }))
        assertTrue("todos los emuladores tienen su programa de Windows", Emulacion.EMULADORES.all { !Emulacion.EXES_WINDOWS[it.id].isNullOrEmpty() })
        // Dónde se busca de verdad: Archivos de programa, tu carpeta, una carpeta «Emuladores»…
        val sitios = Emulacion.carpetasWindows(dolphin).map { it.path.replace('\\', '/') }
        assertTrue(sitios.any { it.endsWith("/Emuladores/Dolphin") }); assertTrue(sitios.any { it.endsWith("/Documents/Dolphin") })
    }

    @Test fun abrirseAlIniciarSesion() {
        val exe = File(tmp.newFolder("Orion"), "Orion.exe").also { it.writeText("x") }
        assertEquals(exe, AlIniciarSesion.programa(exe.parentFile, Sitio.Sistema.WINDOWS))
        assertNull("en desarrollo no hay programa", AlIniciarSesion.programa(null, Sitio.Sistema.WINDOWS))
        assertEquals("\"${exe.absolutePath}\" --sala", AlIniciarSesion.ordenWindows(exe))
        assertTrue(AlIniciarSesion.desktopLinux(exe).contains("Exec=\"${exe.absolutePath}\" --sala"))
        // Apagar y suspender, con las órdenes de cada sistema
        assertEquals(listOf("shutdown.exe", "/s", "/t", "0"), Energia.ordenApagar(Sitio.Sistema.WINDOWS))
        assertEquals(listOf("systemctl", "poweroff"), Energia.ordenApagar(Sitio.Sistema.LINUX))
        assertEquals("rundll32.exe", Energia.ordenSuspender(Sitio.Sistema.WINDOWS).first())
    }

    // ---------------------------------------------------------------- solo en Windows de verdad

    @Test fun enWindowsElRegistroYLosProcesosResponden() {
        assumeTrue(Sitio.sistema == Sitio.Sistema.WINDOWS)
        Pc.paraPruebas(null, null)
        // Una clave que existe siempre, con un valor conocido
        assertNotNull("reg query responde", Registro.valor("HKLM\\SOFTWARE\\Microsoft\\Windows NT\\CurrentVersion", "CurrentBuild"))
        assertTrue("una clave que no existe da vacío", Registro.consulta("HKCU\\Software\\Familia\\NoExiste").values.all { it.isEmpty() })
        // Los procesos: al menos el de estas pruebas (java) sale con su ruta
        val lineas = Procesos.lineas()
        assertTrue("se ven procesos (${lineas.size})", lineas.isNotEmpty())
        assertTrue(lineas.any { it.contains("\\") })
        // Las carpetas de siempre existen
        assertTrue(Windows.programas.isNotEmpty() && Windows.programas.all { it.isDirectory }); assertTrue(Windows.local.isDirectory)
        // Mirar lo de este ordenador no falla aunque no haya Steam, Epic ni GOG
        assertNotNull(Pc.todos())
    }
}
