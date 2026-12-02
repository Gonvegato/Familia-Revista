package com.gonzalo.iptv

import org.junit.Assert.assertEquals
import org.junit.Test

/** Buscar y ordenar por nombre no miran tildes ni mayúsculas (y lo que no lleva tildes sale igual por el camino corto). */
class BuscarTest {
    @Test fun sinTildesNiMayusculas() {
        assertEquals("la 1 hd", Buscar.normal("  La 1 HD "))
        assertEquals("television espanola", Buscar.normal("Televisión Española"))
        assertEquals("canal+ accion", Buscar.normal("CANAL+ Acción"))
        assertEquals("nino", Buscar.normal("Niño"))
        assertEquals("", Buscar.normal("   "))
        // Con y sin tildes ordenan juntos
        assertEquals(listOf("Antena 3", "Árbol", "Azul"), listOf("Azul", "Árbol", "Antena 3").sortedBy { Buscar.normal(it) })
    }

    /** `tvg-shift`: la guía de ese canal, desplazada esas horas (también medias horas y hacia atrás). */
    @Test fun laGuiaDesplazada() {
        val p = Programa("la1", 10 * 3_600_000L, 11 * 3_600_000L, "Telediario")
        assertEquals(p, p.desplazado(0.0))
        assertEquals(11 * 3_600_000L, p.desplazado(1.0).inicio); assertEquals(12 * 3_600_000L, p.desplazado(1.0).fin)
        assertEquals(8 * 3_600_000L + 1_800_000L, p.desplazado(-1.5).inicio)
        assertEquals("Telediario", p.desplazado(2.0).titulo)
    }
}
