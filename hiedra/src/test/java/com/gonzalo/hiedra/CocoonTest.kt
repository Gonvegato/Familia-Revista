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
}
