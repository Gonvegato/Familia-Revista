package com.gonzalo.hiedra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CocoonTest {
    private fun ms(y: Int, m: Int, d: Int, h: Int, min: Int, s: Int = 0): Long =
        LocalDateTime.of(y, m, d, h, min, s).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Test
    fun analizaLogConLaunchYSwap() {
        val log = """
            [2026-09-09 20:57:27.909] [----] ══════ Launch: Loco Roco USA PSP-pSyPSP ══════
            [2026-09-09 20:57:27.914] [INFO] Game: Loco Roco | File: Loco_Roco_USA_PSP-pSyPSP.iso
            [2026-09-09 20:57:27.915] [INFO] ROM URI: content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fpsp%2FLoco_Roco.iso
            [2026-09-09 20:57:27.916] [INFO] Player: PPSSPP (org.ppsspp.ppsspp/.PpssppActivity)
            [2026-09-09 21:30:00.100] [----] ══════ Swap: Burnout 3 - Takedown (EUR) ══════
            [2026-09-09 21:30:00.105] [INFO] File: Burnout_3.chd
            [2026-09-09 21:30:00.110] [INFO] ROM URI: content://x/ROMs%2Fps2%2FBurnout_3.chd
            [2026-09-09 21:30:00.120] [INFO] Player: NetherSX2 (xyz.aethersx2.android/.MainActivity)
        """.trimIndent()

        val ls = Cocoon.analizarLog(log)
        assertEquals(2, ls.size)
        assertEquals("Loco Roco", ls[0].titulo)
        assertEquals("psp", ls[0].sistema)
        assertEquals("PSP", ls[0].plataforma)
        assertEquals("org.ppsspp.ppsspp", ls[0].paquete)
        assertEquals("Loco_Roco_USA_PSP-pSyPSP", ls[0].archivo)

        assertEquals("Burnout 3: Takedown", ls[1].titulo)
        assertEquals("ps2", ls[1].sistema)
        assertEquals("PS2", ls[1].plataforma)
        assertEquals("xyz.aethersx2.android", ls[1].paquete)
    }

    @Test
    fun atribuyeTramosYDivideEnSwapYMedianoche() {
        val t1 = ms(2026, 9, 9, 23, 30)
        val tSwap = ms(2026, 9, 9, 23, 50)
        val tFin = ms(2026, 9, 10, 0, 20)
        val lanzamientos = listOf(
            Cocoon.Lanzamiento(t1, "Minish Cap", "gba", "GBA", "com.retroarch"),
            Cocoon.Lanzamiento(tSwap, "Metroid Zero", "gba", "GBA", "com.retroarch"),
        )
        val tramos = mapOf("com.retroarch" to listOf(Cocoon.Tramo(t1, tFin)))

        val regs = Cocoon.atribuir(lanzamientos, tramos, ZoneOffset.UTC)
        assertEquals(2, regs.size)

        val minish = regs.first { it.titulo == "Minish Cap" }
        assertEquals(20L * 60_000L, minish.totalMs)
        assertEquals(20L * 60_000L, minish.dias["2026-09-09"])

        val metroid = regs.first { it.titulo == "Metroid Zero" }
        assertEquals(30L * 60_000L, metroid.totalMs)
        assertEquals(10L * 60_000L, metroid.dias["2026-09-09"])
        assertEquals(20L * 60_000L, metroid.dias["2026-09-10"])
    }

    @Test
    fun tramosDesdePasosMantieneSesionEntreActividadesDelMismoEmulador() {
        val pasos = listOf(
            Uso.Paso(1000L, true, "MenuActivity"),
            Uso.Paso(5000L, true, "GameActivity"),
            Uso.Paso(5200L, false, "MenuActivity"),
            Uso.Paso(65_000L, false, "GameActivity"),
        )
        val tramos = Cocoon.tramosDesdePasos(pasos, 0L, 100_000L)
        assertEquals(1, tramos.size)
        assertEquals(1000L, tramos[0].inicio)
        assertEquals(65_000L, tramos[0].fin)
    }

    @Test
    fun analizaHistorialJson() {
        val json = """
            [
              {"title": "Chrono Trigger (USA)", "platform": "nds", "startTime": "2026-09-08T18:00:00Z", "endTime": "2026-09-08T19:30:00Z"},
              {"title": "Chrono Trigger", "platform": "nds", "startTime": "2026-09-09T10:00:00Z", "duration": 1800}
            ]
        """.trimIndent()
        val regs = Cocoon.analizarHistorialJson(json)
        assertEquals(1, regs.size)
        assertEquals("Chrono Trigger", regs[0].titulo)
        assertEquals("nds", regs[0].sistema)
        assertTrue(regs[0].totalMs >= 120L * 60_000L)
    }

    @Test
    fun bananaNativeNuncaCreaJuegoBananaNativeYUsaAliasOAccesoDirecto() {
        val t1 = ms(2026, 9, 10, 18, 0)
        val t2 = ms(2026, 9, 10, 18, 40)
        val t3 = ms(2026, 9, 10, 19, 0)
        val t4 = ms(2026, 9, 10, 19, 30)

        val pkgBanana = "dev.banananative.app"
        // 1) Sin alias, un lanzamiento genérico «Banana Native» NO crea una ficha basura «Banana Native»
        val soloContenedor = listOf(Cocoon.Lanzamiento(t1, "Banana Native", "", "Android", pkgBanana))
        val sinAlias = Cocoon.atribuir(soloContenedor, mapOf(pkgBanana to listOf(Cocoon.Tramo(t1, t2))), ZoneOffset.UTC)
        assertTrue(sinAlias.isEmpty())

        // 2) Con alias configurado, acredita el tiempo al juego real en Switch 2
        val alias = listOf(Cocoon.AliasApp(pkgBanana, "Banana Native", "Donkey Kong Bananza", "Switch 2", 0L))
        val conAlias = Cocoon.atribuir(soloContenedor, mapOf(pkgBanana to listOf(Cocoon.Tramo(t1, t2))), ZoneOffset.UTC, aliases = alias)
        assertEquals(1, conAlias.size)
        assertEquals("Donkey Kong Bananza", conAlias[0].titulo)
        assertEquals("Switch 2", conAlias[0].plataforma)
        assertEquals(40L * 60_000L, conAlias[0].totalMs)
        assertTrue(conAlias[0].esAliasApp)

        // 3) Si en Cocoon hay un acceso directo con el título real del juego, prevalece el título real sobre el alias
        val conAccesoDirecto = listOf(Cocoon.Lanzamiento(t3, "Mario Kart World", "switch2", "Switch 2", pkgBanana))
        val mix = Cocoon.atribuir(conAccesoDirecto, mapOf(pkgBanana to listOf(Cocoon.Tramo(t3, t4))), ZoneOffset.UTC, aliases = alias)
        assertEquals(1, mix.size)
        assertEquals("Mario Kart World", mix[0].titulo)
        assertEquals(30L * 60_000L, mix[0].totalMs)
    }

    @Test
    fun renombrarJuegoEnOrionMantieneElSeguimientoSinDuplicar() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        Biblioteca.fijaParaPruebas(emptyList())
        Biblioteca.cargada = true
        Biblioteca.olvidaBorradosParaPruebas()

        val r1 = Cocoon.Registro(
            titulo = "Zelda Minish Cap",
            sistema = "gba",
            plataforma = "GBA",
            archivo = "Zelda_MC",
            dias = mapOf("2026-09-10" to 20L * 60_000L),
            totalMs = 20L * 60_000L,
            ultima = ms(2026, 9, 10, 12, 0),
        )
        Cocoon.aplicarRegistros(ctx, listOf(r1))
        assertEquals(1, Biblioteca.juegos.size)

        // El usuario cambia el nombre del juego en Orion
        val original = Biblioteca.juegos.first()
        Biblioteca.poner(original.copy(titulo = "The Legend of Zelda: The Minish Cap"))

        // Llega una nueva sesión de Cocoon con el nombre original del archivo/log
        val r2 = r1.copy(
            dias = mapOf("2026-09-10" to 50L * 60_000L),
            totalMs = 50L * 60_000L,
            ultima = ms(2026, 9, 10, 13, 0),
        )
        Cocoon.aplicarRegistros(ctx, listOf(r2))

        // Sigue habiendo 1 solo juego, conserva el nombre elegido por el usuario y suma las nuevas horas
        assertEquals(1, Biblioteca.juegos.size)
        val actualizado = Biblioteca.juegos.first()
        assertEquals("The Legend of Zelda: The Minish Cap", actualizado.titulo)
        assertEquals(50L * 60_000L, actualizado.msJugados)
    }

    /**
     * Un emulador que usan los dos: Cocoon lanzó «Minish Cap» y, dos días después, ORION abre en ese mismo emulador otro juego. Ese rato
     * ya lo cuenta Orion en su juego: no se le suma además a «Minish Cap». Si luego Cocoon vuelve a lanzar algo, vuelve a contar.
     */
    @Test
    fun loQueAbreOrionEnElMismoEmuladorNoSeLeSumaAlJuegoDeCocoon() {
        val tCocoon = ms(2026, 9, 9, 18, 0)
        val tOrion = ms(2026, 9, 11, 20, 0)
        val tCocoon2 = ms(2026, 9, 12, 10, 0)
        val lanz = listOf(
            Cocoon.Lanzamiento(tCocoon, "Minish Cap", "gba", "GBA", "com.retroarch"),
            Cocoon.Lanzamiento(tCocoon2, "Metroid Zero", "gba", "GBA", "com.retroarch"),
        )
        val tramos = mapOf("com.retroarch" to listOf(
            Cocoon.Tramo(tCocoon, tCocoon + 30 * 60_000L),            // 30 min de Minish Cap, desde Cocoon
            Cocoon.Tramo(tOrion + 5_000L, tOrion + 45 * 60_000L),      // 45 min de otro juego, abierto desde Orion
            Cocoon.Tramo(tCocoon2, tCocoon2 + 20 * 60_000L),          // 20 min de Metroid, otra vez desde Cocoon
        ))
        // Sin saber lo de Orion (como estaba): los 45 min se van a Minish Cap
        val antes = Cocoon.atribuir(lanz, tramos, ZoneOffset.UTC)
        assertTrue(antes.first { it.titulo == "Minish Cap" }.totalMs > 70 * 60_000L)
        // Sabiéndolo: Minish Cap se queda en sus 30 min y Metroid en sus 20
        val regs = Cocoon.atribuir(lanz, tramos, ZoneOffset.UTC, deOrion = mapOf("com.retroarch" to listOf(tOrion)))
        assertEquals(30L * 60_000L, regs.first { it.titulo == "Minish Cap" }.totalMs)
        assertEquals(20L * 60_000L, regs.first { it.titulo == "Metroid Zero" }.totalMs)
        // Orion lo abre A MITAD de un rato que empezó Cocoon (sin salir del emulador no pasa, pero por si acaso): se corta ahí
        val seguido = Cocoon.atribuir(listOf(lanz[0]), mapOf("com.retroarch" to listOf(Cocoon.Tramo(tCocoon, tCocoon + 60 * 60_000L))), ZoneOffset.UTC,
            deOrion = mapOf("com.retroarch" to listOf(tCocoon + 40 * 60_000L)))
        assertEquals(40L * 60_000L, seguido.single().totalMs)
    }

    /** Las ROMs no tienen por qué colgar de una carpeta «ROMs»: vale la carpeta más cercana que sea un sistema. */
    @Test
    fun elSistemaSaleDeLaCarpetaAunqueNoSeLlameRoms() {
        val log = """
            [2026-09-09 20:57:27.909] [----] ══════ Launch: Patapon 2 ══════
            [2026-09-09 20:57:27.914] [INFO] Game: Patapon 2 | File: Patapon_2.iso
            [2026-09-09 20:57:27.915] [INFO] ROM URI: content://com.android.externalstorage.documents/tree/primary%3AJuegos/document/primary%3AJuegos%2Fpsp%2FPatapon_2.iso
            [2026-09-09 20:57:27.916] [INFO] Player: PPSSPP (org.ppsspp.ppsspp/.PpssppActivity)
            [2026-09-10 10:00:00.000] [----] ══════ Launch: Final Fantasy VII ══════
            [2026-09-10 10:00:00.010] [INFO] Game: Final Fantasy VII | File: disc1.chd
            [2026-09-10 10:00:00.020] [INFO] ROM URI: content://com.android.externalstorage.documents/tree/9C33-6BBD%3AEmu/document/9C33-6BBD%3AEmu%2Fpsx%2FFinal%20Fantasy%20VII%2Fdisc1.chd
            [2026-09-10 10:00:00.030] [INFO] Player: DuckStation (com.github.stenzek.duckstation/.EmulationActivity)
        """.trimIndent()
        val l = Cocoon.analizarLog(log)
        assertEquals(2, l.size)
        assertEquals("psp", l[0].sistema); assertEquals("PSP", l[0].plataforma)
        assertEquals("la subcarpeta del juego no es el sistema: lo es «psx», más arriba", "psx", l[1].sistema)
        assertEquals(null, Cocoon.carpetaConocida("content://x/tree/primary%3ADescargas/document/primary%3ADescargas%2Fvarios%2Fjuego.bin"))
    }

    /** 3DS con Azahar: sus formatos de ahora (.cci, .zcci) dan la misma clave de ROM que le pone Orion (el nombre sin extensión). */
    @Test
    fun unJuegoDe3dsEnFormatoCciCasaConLaRomDeOrion() {
        val log = """
            [2026-11-20 21:00:00.000] [----] ══════ Launch: Mario Kart 7 ══════
            [2026-11-20 21:00:00.010] [INFO] Game: Mario Kart 7 | File: Mario Kart 7 (Europe).zcci
            [2026-11-20 21:00:00.020] [INFO] ROM URI: content://com.android.externalstorage.documents/tree/primary%3AROMs/document/primary%3AROMs%2Fn3ds%2FMario%20Kart%207%20(Europe).zcci
            [2026-11-20 21:00:00.030] [INFO] Player: Azahar (New) (org.azahar_emu.azahar/org.citra.citra_emu.activities.EmulationActivity)
        """.trimIndent()
        val l = Cocoon.analizarLog(log).single()
        assertEquals("n3ds", l.sistema); assertEquals("3DS", l.plataforma)
        assertEquals("org.azahar_emu.azahar", l.paquete)
        assertEquals("Mario Kart 7 (Europe)", l.archivo)
        assertEquals(Lanzador.rom("n3ds", "Mario Kart 7 (Europe)").clave, Lanzador.rom(l.sistema, l.archivo).clave)
        assertEquals("Mario Kart 7", l.titulo)
    }
}
