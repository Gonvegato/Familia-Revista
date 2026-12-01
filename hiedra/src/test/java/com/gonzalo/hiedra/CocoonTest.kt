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
}
