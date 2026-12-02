package com.gonzalo.mostaza

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las fuentes que dan un vídeo de aviso del debrid en vez de la película ([FuentesRotas]). */
class RotasTest {
    @Test fun reconoceElAviso() {
        // El de MediaFusion en ElfHosted («Content unavailable… infringing_file») dura unos dos minutos
        assertTrue(FuentesRotas.esAviso(119_000L, 96))
        assertTrue("sin saber lo que dura la película", FuentesRotas.esAviso(119_000L, 0))
        assertFalse("una película de verdad", FuentesRotas.esAviso(96 * 60_000L, 96))
        assertFalse("un episodio corto de verdad", FuentesRotas.esAviso(3 * 60_000L, 5))
        assertFalse("sin duración (directo, o aún no se sabe)", FuentesRotas.esAviso(0L, 96))
        assertFalse(FuentesRotas.esAviso(FuentesRotas.MAX_AVISO_MS, 96))
    }

    /** Solo una dirección directa de un debrid puede ser «el aviso»: ni un torrent, ni un archivo tuyo, ni un especial de dos minutos. */
    @Test fun soloSeSospechaDeLoQuePuedeSerUnAviso() {
        assertTrue(FuentesRotas.puedeSerAviso(TipoFuente.DIRECTA, privada = false, especial = false))
        assertFalse("un torrent", FuentesRotas.puedeSerAviso(TipoFuente.TORRENT, privada = false, especial = false))
        assertFalse("un archivo de tu nube", FuentesRotas.puedeSerAviso(TipoFuente.DIRECTA, privada = true, especial = false))
        assertFalse("un extra de la temporada 0", FuentesRotas.puedeSerAviso(TipoFuente.DIRECTA, privada = false, especial = true))
    }

    @Test fun elCampoValeParaLaCuentaYNoLlevaSecretos() {
        val c = Elector.clave(Fuente(nombre = "x", url = "https://rd.example/resolve/CLAVESECRETA/abc/Peli.2024.1080p.mkv"))
        val k = FuentesRotas.campo(c)
        assertEquals(25, k.length); assertTrue(k.startsWith("r"))
        assertTrue("sin . # \$ [ ] /", k.none { it in ".#\$[]/" })
        assertFalse(k.contains("CLAVESECRETA"))
        assertEquals(k, FuentesRotas.campo(c))
        assertNotEquals(k, FuentesRotas.campo(c + "x"))
        // El grupo de la cuenta lo acepta como número
        assertEquals(EspejoCuenta.Tipo.LARGO, FuentesRotas.GRUPO.tipo(k))
        assertEquals(null, FuentesRotas.GRUPO.tipo("otra"))
    }

    @Test fun caduca() {
        val ahora = 10_000_000_000L
        assertTrue(FuentesRotas.rota(ahora - 1000L, ahora))
        assertFalse(FuentesRotas.rota(ahora - FuentesRotas.CADUCA_MS, ahora))
        assertFalse(FuentesRotas.rota(0L, ahora))
    }

    @Test fun elElectorNoEligeSolaUnaRota() {
        val buena = Candidata(Fuente(nombre = "Peli (2024) [1080p] [Castellano]", url = "https://d/2"), "B", 1, 0)
        val rota = Candidata(Fuente(nombre = "Peli (2024) [1080p] [Castellano] 🇪🇸", url = "https://d/1"), "A", 0, 0)
        val claveRota = Elector.clave(rota.fuente)
        val e = Elector.elige(listOf(rota, buena), PrefsElector(), Red(50_000L), Capacidades(hevc = true, av1 = true, hdr = true, dv = true), 100, true, rotas = { it == claveRota })
        assertEquals(buena, e.elegida)
        assertEquals("sigue en la lista, al final", rota, e.ordenadas.last())
        val todas = Elector.elige(listOf(rota, buena), PrefsElector(), Red(50_000L), Capacidades(hevc = true, av1 = true, hdr = true, dv = true), 100, true, rotas = { true })
        assertEquals("si todas dan el aviso, ninguna sola", null, todas.elegida)
    }
}

/** Lo que se enseña de un torrent mientras arranca (para que no parezca colgado). */
class ResumenTorrentTest {
    @org.junit.Test fun elResumen() {
        org.junit.Assert.assertEquals("buscando gente", resumenTorrent(0, 0, 0f, true))
        org.junit.Assert.assertEquals("sin nadie conectado", resumenTorrent(0, 0, 0f, false))
        org.junit.Assert.assertEquals("1 par · 300 KB/s", resumenTorrent(1, 300_000, 0f, false))
        org.junit.Assert.assertEquals("4 pares · 1,2 MB/s · 3 %", resumenTorrent(4, 1_200_000, 0.031f, false))
        org.junit.Assert.assertEquals("1 par de 35 conocidos · el tracker dice 120 semillas · 18 KB/s", resumenTorrent(1, 18_000, 0f, false, 35, 120))
        org.junit.Assert.assertEquals("1 par · el tracker dice 1 semilla", resumenTorrent(1, 0, 0f, false, 1, 1))
    }
}
