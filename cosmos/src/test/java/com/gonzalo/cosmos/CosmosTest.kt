package com.gonzalo.cosmos

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CosmosTest {
    @Test
    fun calculaRachaDeDiasSeguidosConTiempoYPalabras() {
        val hoy = LocalDate.of(2026, 12, 1)
        val msPorDia = mapOf(
            "2026-12-01" to 25L * 60_000L,
            "2026-11-30" to 10L * 60_000L,
            "2026-11-28" to 40L * 60_000L,
        )
        val palPorDia = mapOf(
            "2026-11-29" to 350,
        )
        assertEquals(4, DatosCosmos.calcularRacha(hoy, msPorDia, palPorDia))
    }

    @Test
    fun formateaMinutosLegibles() {
        assertEquals("0 min", DatosCosmos.formatoMinutos(0))
        assertEquals("45 min", DatosCosmos.formatoMinutos(45))
        assertEquals("2 h", DatosCosmos.formatoMinutos(120))
        assertEquals("1 h 35 m", DatosCosmos.formatoMinutos(95))
    }
}
