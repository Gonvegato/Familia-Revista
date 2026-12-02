package com.gonzalo.gamerate

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.gonzalo.familia.LaFamilia
import com.gonzalo.familia.nucleo.Emulador
import com.gonzalo.familia.nucleo.Familia
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Azabache con la cuenta de la familia de verdad (el emulador oficial de Firebase con las reglas de `nube/reglas.json`). [marfil] y
 * [hiedra] son otras apps de la familia (el núcleo a secas) que escriben sus libros y juegos en la misma cuenta.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CuentaAzabacheTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var otra: Familia
    private lateinit var store: Store

    @Before fun prepara() {
        Emulador.limpia()
        Emulador.cuenta("gonzalo")
        LaFamilia.reiniciaParaPruebas()
        LaFamilia.configPruebas = Emulador.cfg
        Cosas.olvidaParaPruebas(); Cosas.migrarEnElMomento = true
        Propias.olvidaParaPruebas(); Propias.migrarEnElMomento = true
        LaFamilia.inicia(ctx)
        store = Store(ctx)
        runBlocking { Account.signIn(store, "gonzalo", "secreto1") }
        otra = Emulador.dispositivo("gonzalo")
        listOf("libros", "juegos", "tiempo", "azabache", "ajustes").forEach { otra.coleccion(it); LaFamilia.coleccion(it) }
    }

    @After fun suelta() { LaFamilia.reiniciaParaPruebas(); LaFamilia.configPruebas = null }

    private fun sincroniza() {
        assertTrue(LaFamilia.sincronizaYa().ok); assertTrue(otra.sincroniza().ok); assertTrue(LaFamilia.sincronizaYa().ok)
        shadowOf(Looper.getMainLooper()).idle()
        CuentaHermanas.refrescar(ctx, store)
    }

    private fun libro(kid: String) = otra.coleccion("libros").nodo(kid)!!

    private fun espera(que: String, cond: () -> Boolean) {
        val hasta = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < hasta) { shadowOf(Looper.getMainLooper()).idle(); if (runCatching(cond).getOrDefault(false)) return; Thread.sleep(50) }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(que, cond())
    }

    /** Como en el móvil: la hermana sube y Azabache sincroniza; lo demás lo hace la propia app (sin llamar a nada a mano). */
    private fun llega() { assertTrue(otra.sincroniza().ok); assertTrue(LaFamilia.sincronizaYa().ok) }

    @Test fun loQueCambiasEnMarfilLlegaSoloAAzabache() {
        // Azabache 1.2 ya tenía este libro de Marfil, como pendiente y dentro de una saga
        val clave = "libro:la comunidad del anillo:j r r tolkien"
        val kid = Hermanas.kidDe(clave)
        store.savePlays(listOf(Play(77L, "La comunidad del anillo", "", "", 0, emptyList(), creator = "J. R. R. Tolkien")), BOOKS.id)
        Hermanas.guardaEnlacesPublico(ctx, "marfil", mapOf(clave to 77L))
        store.saveSagas(listOf(Saga(5L, "El Señor de los Anillos", listOf(77L), kind = BOOKS.id)))
        Sincro.init(ctx)
        // En Marfil lo empiezas a leer
        otra.coleccion("libros").pon(kid, mapOf("clave" to clave, "t" to "La comunidad del anillo", "a" to "J. R. R. Tolkien", "estado" to "en_curso", "fr" to 0.2))
        llega()
        espera("sale en leyendo") { store.loadPlays(BOOKS.id).any { it.id == 77L && it.status == 1 } }
        // Lo terminas hoy
        otra.coleccion("libros").pon(kid, mapOf("estado" to "terminado", "fin" to listOf(System.currentTimeMillis())))
        llega()
        espera("pasa a leídos") { store.load(BOOKS.id).any { it.id == 77L } && store.loadPlays(BOOKS.id).none { it.id == 77L } }
        assertTrue("sin valorar", Hermanas.sinValorar(store.load(BOOKS.id).single { it.id == 77L }))
    }

    @Test fun siEntrasEnOtraAppAzabacheEntraSolaYTraeLoDeLaCuenta() {
        Sincro.init(ctx)
        // Azabache sin cuenta (como al pasar de la 1.2: entraste después en Marfil)
        Account.signOut(store)
        assertFalse(store.paired)
        otra.coleccion("libros").pon(Hermanas.kidDe("libro:dune:frank herbert"), mapOf("clave" to "libro:dune:frank herbert", "t" to "Dune", "a" to "Frank Herbert", "estado" to "en_curso"))
        assertTrue(otra.sincroniza().ok)
        // Entra la hermana (lo que hace Acceso.pideAHermanas con la cuenta de Marfil): Azabache la adopta y trae lo de la cuenta sin tocar nada
        kotlin.concurrent.thread { LaFamilia.entrar("gonzalo", "secreto1") }.join()
        espera("Jonsu dentro") { Store(ctx).paired }
        espera("y con lo de Seshat") { Store(ctx).loadPlays(BOOKS.id).any { it.name == "Dune" && it.status == 1 } }
    }

    @Test fun unaListaViejaEnPantallaNoDeshaceLoQueCambioMarfil() {
        val kidA = Hermanas.kidDe("libro:dune:frank herbert"); val kidB = Hermanas.kidDe("libro:hyperion:dan simmons")
        otra.coleccion("libros").pon(kidA, mapOf("clave" to "libro:dune:frank herbert", "t" to "Dune", "a" to "Frank Herbert", "estado" to "en_curso"))
        otra.coleccion("libros").pon(kidB, mapOf("clave" to "libro:hyperion:dan simmons", "t" to "Hyperion", "a" to "Dan Simmons", "estado" to "en_curso"))
        sincroniza()
        assertTrue(Cosas.activa(ctx))
        val antes = store.loadPlays(BOOKS.id)                       // lo que tiene la pantalla
        assertEquals(2, antes.size)
        // Mientras, en Marfil terminas Hyperion
        otra.coleccion("libros").pon(kidB, mapOf("estado" to "terminado"))
        assertTrue(otra.sincroniza().ok); assertTrue(LaFamilia.sincronizaYa().ok)
        // Y en Azabache apuntas algo en Dune, sobre la lista que tenías (con Hyperion aún «leyendo»)
        store.savePlays(antes.map { if (it.name == "Dune") it.copy(memos = it.memos + Memo(1L, "Arrakis")) else it }, BOOKS.id, antes)
        sincroniza()
        assertEquals("lo que hizo Seshat se queda", "terminado", libro(kidB).texto("estado"))
        assertTrue("y lo tuyo llega", libro(kidA).texto("az").contains("Arrakis"))
        assertEquals("en_curso", libro(kidA).texto("estado"))
        assertTrue(store.load(BOOKS.id).any { it.name == "Hyperion" })
    }

    @Test fun loQueSoloEstabaEnAzabachePasaALaCuentaComunConSuNumeroDeSiempre() {
        // El Azabache de antes: un juego y un libro que nunca pasaron por Hiedra ni Marfil
        val g = ctx.getSharedPreferences("gamerate", android.content.Context.MODE_PRIVATE)
        val marzo = java.time.LocalDate.of(2025, 3, 1).toEpochDay(); val junio = java.time.LocalDate.of(2024, 6, 1).toEpochDay()
        g.edit().putString("games", org.json.JSONArray().put(gameToJson(Game(501L, "Outer Wilds", "", 97, 95, 99, 98, 96, "Inolvidable", end = marzo, platform = "PC"))).toString())
            .putString("books", org.json.JSONArray().put(gameToJson(Game(502L, "Solaris", "", 90, 85, 92, 80, 88, "", creator = "Stanisław Lem", end = junio))).toString()).commit()
        ctx.getSharedPreferences("cosas_cuenta", android.content.Context.MODE_PRIVATE).edit().clear().commit(); Cosas.olvidaParaPruebas()
        // Como en el móvil: en segundo plano (mientras, Azabache sigue con sus listas de siempre)
        Cosas.migrarEnElMomento = false
        sincroniza()
        espera("lo de antes pasa a la cuenta") { Cosas.activa(ctx) }
        sincroniza()
        val j = otra.coleccion("juegos").vivos().single { it.texto("t") == "Outer Wilds" }
        assertEquals(97L, j.entero("nota")); assertEquals("terminado", j.texto("estado")); assertEquals(501L, j.entero("azid")); assertEquals("PC", j.texto("pl"))
        assertEquals(java.time.LocalDate.of(2025, 3, 1), java.time.Instant.ofEpochMilli(j.entero("fin")).atZone(java.time.ZoneId.systemDefault()).toLocalDate())
        val l = otra.coleccion("libros").nodo(Hermanas.kidDe(Cosas.claveLibro("Solaris", "Stanisław Lem")))!!
        assertEquals("Stanisław Lem", l.texto("a")); assertEquals(90L, l.entero("nota")); assertEquals("terminado", l.texto("estado"))
        assertEquals("la clave, como la de Seshat (la ł no es una tilde: se queda)", "libro:solaris:stanisław lem", l.texto("clave"))
        // Y en Azabache es la misma ficha, con su número de siempre (el que usan tus sagas y tu diario)
        assertEquals("libro:cien anos de soledad:gabriel garcia marquez", Cosas.claveLibro("Cien años de soledad", "Gabriel García Márquez"))
        assertEquals(97, store.load(GAMES.id).single { it.id == 501L }.general)
        assertEquals(90, store.load(BOOKS.id).single { it.id == 502L }.general)
    }

    @Test fun pasarALeidosEnAzabacheLoTerminaEnMarfilYBorrarLoBorra() {
        val kidX = Hermanas.kidDe("libro:dune:frank herbert"); val kidY = Hermanas.kidDe("libro:hyperion:dan simmons")
        otra.coleccion("libros").pon(kidX, mapOf("clave" to "libro:dune:frank herbert", "t" to "Dune", "a" to "Frank Herbert", "estado" to "en_curso"))
        otra.coleccion("libros").pon(kidY, mapOf("clave" to "libro:hyperion:dan simmons", "t" to "Hyperion", "a" to "Dan Simmons", "estado" to "en_curso"))
        sincroniza()
        assertTrue(Cosas.activa(ctx))
        // Dune: «Terminar y valorar» (la app lo quita de en curso y lo pone en valorados, en dos guardados)
        val p0 = store.loadPlays(BOOKS.id); val x = p0.single { it.name == "Dune" }
        store.savePlays(p0.filter { it.id != x.id }, BOOKS.id, p0)
        val g0 = store.load(BOOKS.id)
        store.save(g0 + Game(x.id, x.name, x.cover, 80, 80, 80, 80, 80, "", end = java.time.LocalDate.now().toEpochDay(), creator = x.creator), BOOKS.id, g0)
        // Hyperion: lo quitas
        val p1 = store.loadPlays(BOOKS.id)
        assertEquals(listOf("Hyperion"), p1.map { it.name })
        store.savePlays(p1.filter { it.name != "Hyperion" }, BOOKS.id, p1)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        sincroniza()
        assertEquals("terminado", libro(kidX).texto("estado")); assertFalse("cambiar de lista no lo borra", libro(kidX).borrado); assertEquals(80L, libro(kidX).entero("nota"))
        assertTrue("quitarlo sí", otra.coleccion("libros").todos()[kidY]!!.borrado)
        assertTrue(store.load(BOOKS.id).any { it.name == "Dune" }); assertTrue(store.loadPlays(BOOKS.id).none { it.name == "Hyperion" })
    }

    @Test fun loPropioDeAzabacheEsDeLaCuentaSinCopia() {
        sincroniza()
        assertTrue(Propias.activa(ctx))
        // Un apunte del diario: va a la cuenta, él solo (sin pasar por una copia de aquí)
        store.saveDiario(listOf(Nota(11L, java.time.LocalDate.now().toEpochDay(), "Hoy, Dune")))
        assertTrue(LaFamilia.sincronizaYa().ok); assertTrue(otra.sincroniza().ok)
        assertTrue(otra.coleccion("azabache").nodo("diario~11")!!.texto("o").contains("Hoy, Dune"))
        // Una saga que creas en tu otro Azabache: aquí se lee de la cuenta, sin mezclar nada
        otra.coleccion("azabache").pon("sagas~99", mapOf("o" to sagaToJson(Saga(99L, "Dune", emptyList(), kind = BOOKS.id, updated = 5L)).toString(), "b" to 0L))
        assertTrue(otra.sincroniza().ok); assertTrue(LaFamilia.sincronizaYa().ok)
        assertTrue("llega sola", store.loadSagas().any { it.id == 99L && it.name == "Dune" })
        // Borrar el apunte lo borra de la cuenta
        store.saveDiario(emptyList())
        assertTrue(LaFamilia.sincronizaYa().ok); assertTrue(otra.sincroniza().ok)
        assertTrue(otra.coleccion("azabache").todos()["diario~11"]!!.borrado)
        assertTrue(store.loadDiario().isEmpty())
        // Lo de este móvil (la apariencia) no va a la cuenta por aquí
        assertTrue(otra.coleccion("azabache").todos().keys.none { it.startsWith("skin") })
    }

    @Test fun laPortadaQuePonesEnHiedraLlegaSolaAAzabache() {
        Sincro.init(ctx)
        val h = otra.imagenes.guarda(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4, 5, 6, 7, 8, 9, 10), "image/jpeg")
        otra.coleccion("juegos").pon("j_cccccccccccc", mapOf("t" to "Hades", "pl" to "PC", "estado" to "en_curso", "portada" to h))
        llega()
        espera("con la portada de Bastet") { store.loadPlays(GAMES.id).singleOrNull { it.name == "Hades" }?.cover?.let { it.isNotBlank() && java.io.File(it).isFile } == true }
    }

    /**
     * Quitar por error un juego pendiente que vino de Orion (Polaris no lo había tocado nunca) y «Deshacer» pasado el momento: vuelve EL
     * MISMO juego de la cuenta, con sus lanzadores, y no otro con el mismo nombre.
     */
    @Test fun borrarYDeshacerRecuperaElMismoJuegoDeOrion() {
        otra.coleccion("juegos").pon("j_dddddddddddd", mapOf("t" to "Celeste", "pl" to "PC", "estado" to "pendiente", "k" to listOf("steam:504230")))
        sincroniza()
        assertTrue(Cosas.activa(ctx))
        val p0 = store.loadPlays(GAMES.id); val x = p0.single { it.name == "Celeste" }
        // Lo quitas…
        store.savePlays(p0.filter { it.id != x.id }, GAMES.id, p0)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        sincroniza()
        assertTrue("borrado en la cuenta", otra.coleccion("juegos").todos()["j_dddddddddddd"]!!.borrado)
        // …y «Deshacer»: la ficha vuelve tal cual estaba
        val p1 = store.loadPlays(GAMES.id)
        store.savePlays(p1 + x, GAMES.id, p1)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        sincroniza()
        val celestes = otra.coleccion("juegos").vivos().filter { it.texto("t") == "Celeste" }
        assertEquals("uno solo, y el de siempre", listOf("j_dddddddddddd"), celestes.map { it.ref })
        assertFalse(otra.coleccion("juegos").todos()["j_dddddddddddd"]!!.borrado)
    }

    @Test fun unLibroQueEstasLeyendoNuncaSaleLeidoConUnCero() {
        val kid = Hermanas.kidDe("libro:dune:frank herbert")
        otra.coleccion("libros").pon(kid, mapOf("clave" to "libro:dune:frank herbert", "t" to "Dune", "a" to "Frank Herbert", "estado" to "en_curso", "fr" to 0.3))
        sincroniza()
        assertTrue("está en curso", store.loadPlays(BOOKS.id).any { it.name == "Dune" && it.status == 1 })
        assertFalse("no está entre los leídos", store.load(BOOKS.id).any { it.name == "Dune" })
        // Lo terminas en Marfil: pasa a leídos «sin valorar» (nunca con un 0 que no has puesto)
        otra.coleccion("libros").pon(kid, mapOf("estado" to "terminado", "fin" to listOf(System.currentTimeMillis())))
        sincroniza()
        val g = store.load(BOOKS.id).single { it.name == "Dune" }
        assertTrue("sin valorar", Hermanas.sinValorar(g))
        // Lo valoras en Azabache: la nota va al libro de la cuenta (la ve Marfil)
        store.save(store.load(BOOKS.id).map { if (it.name == "Dune") it.copy(general = 88, gfx = 80, story = 90, music = 70, gameplay = 85, review = "La especia.") else it }, BOOKS.id)
        AzabacheNube.sube(ctx, store)
        sincroniza()
        assertEquals(88L, libro(kid).entero("nota")); assertEquals("La especia.", libro(kid).texto("resena"))
        assertEquals("terminado", libro(kid).texto("estado"))
        // Lo relees en Marfil: vuelve a estar en curso aquí (y su nota se queda en el libro de la cuenta)
        otra.coleccion("libros").pon(kid, mapOf("estado" to "en_curso"))
        sincroniza()
        assertTrue(store.loadPlays(BOOKS.id).any { it.name == "Dune" && it.status == 1 })
        assertFalse(store.load(BOOKS.id).any { it.name == "Dune" })
        assertEquals(88L, libro(kid).entero("nota"))
        // Lo terminas otra vez: vuelve con su nota
        otra.coleccion("libros").pon(kid, mapOf("estado" to "terminado"))
        sincroniza()
        assertEquals(88, store.load(BOOKS.id).single { it.name == "Dune" }.general)
    }

    @Test fun lasNotasDeOtroAzabacheLlegan() {
        val id = "j_aaaaaaaaaaaa"
        otra.coleccion("juegos").pon(id, mapOf("t" to "Hades", "pl" to "PC", "estado" to "terminado", "nota" to 93L, "crit" to listOf(90L, 95L, 99L, 92L), "resena" to "Brutal"))
        sincroniza()
        val g = store.load(GAMES.id).single { it.name == "Hades" }
        assertEquals(93, g.general); assertEquals(99, g.music); assertEquals("Brutal", g.review)
        // Lo que dice Hiedra del estado manda: lo vuelves a jugar
        otra.coleccion("juegos").pon(id, mapOf("estado" to "en_curso"))
        sincroniza()
        assertTrue(store.loadPlays(GAMES.id).any { it.name == "Hades" })
    }

    @Test fun cambiarSoloElApunteNoPisaElEstadoQuePusoLaHermana() {
        val id = "j_bbbbbbbbbbbb"
        otra.coleccion("juegos").pon(id, mapOf("t" to "Celeste", "estado" to "en_curso"))
        sincroniza()
        // Mientras, Hiedra lo da por pasado; aquí aún no se ha enterado y apuntas algo en su ficha en curso
        otra.coleccion("juegos").pon(id, mapOf("estado" to "terminado"))
        assertTrue(otra.sincroniza().ok)
        store.savePlays(store.loadPlays(GAMES.id).map { if (it.name == "Celeste") it.copy(memos = it.memos + Memo(1L, "El capítulo 7 es durísimo")) else it }, GAMES.id)
        AzabacheNube.sube(ctx, store)
        sincroniza()
        assertEquals("el estado de Bastet no se pisa", "terminado", otra.coleccion("juegos").nodo(id)!!.texto("estado"))
        assertTrue("el apunte de Jonsu viaja en el propio juego", otra.coleccion("juegos").nodo(id)!!.texto("az").contains("durísimo"))
    }

    @Test fun unTokenMaloQueSePegaNoPisaElBuenoDeLaCuenta() {
        // El bueno está en la cuenta (puesto en otro móvil) y aquí aún no ha llegado
        otra.ponClave("kdrive_token", "bueno"); otra.ponClave("kdrive_id", "123")
        assertTrue(otra.sincroniza().ok)
        KDrive.save(ctx, "malo", "777")
        assertEquals("se comprueba el pegado", "malo", KDrive.token(ctx))
        KDrive.descarta(ctx) // la comprobación ha fallado
        sincroniza()
        assertEquals("bueno", otra.clave("kdrive_token")); assertEquals("bueno", KDrive.token(ctx)); assertEquals("123", KDrive.drive(ctx))
        // Uno que sí funciona pasa a la cuenta
        KDrive.save(ctx, "nuevo", "https://ksuite.infomaniak.com/kdrive/app/drive/456/files"); KDrive.confirma(ctx)
        sincroniza()
        assertEquals("nuevo", otra.clave("kdrive_token")); assertEquals("456", otra.clave("kdrive_id"))
    }

    @Test fun unaClaveCambiadaEnOtraAppNoVuelveALaVieja() {
        store.key = "sg1"
        sincroniza()
        assertEquals("la que pones en Jonsu va a la cuenta al momento", "sg1", otra.clave("steamgriddb"))
        // La cambias en Hiedra; este Azabache sube lo suyo antes de haberla bajado
        otra.ponClave("steamgriddb", "sg2"); assertTrue(otra.sincroniza().ok)
        assertTrue(LaFamilia.sincronizaYa().ok)
        AzabacheNube.sube(ctx, store)
        sincroniza()
        assertEquals("sg2", otra.clave("steamgriddb"))
        AzabacheNube.baja(store)
        assertEquals("y aquí llega la nueva", "sg2", store.key)
    }

    @Test fun loPropioDeAzabacheLlegaATuOtroAzabache() {
        val pelis = Kind(42, "Películas", listOf("Imagen", "Guion", "Música", "Interpretación"), listOf("Pendiente", "Viendo", "Abandonada"), isBook = false, custom = true)
        store.kinds = store.kinds + pelis
        store.save(listOf(Game(7L, "Alien", "", 95, 90, 90, 90, 90, "Obra maestra", updated = 1_000L)), 42)
        AzabacheNube.sube(ctx, store)
        assertTrue(LaFamilia.sincronizaYa().ok); assertTrue(otra.sincroniza().ok)
        val n = otra.coleccion("azabache").nodo("items_42~7")!!
        assertEquals("Alien", org.json.JSONObject(n.texto("o")).optString("name"))
        // Las categorías también (una a una, o todas juntas si ninguna tiene número)
        assertTrue("las categorías también", otra.coleccion("azabache").todos().keys.any { it == "kinds" || it.startsWith("kinds~") })
        // En otro Azabache (los datos de la cuenta, mezclados en un Store vacío)
        val d = AzabacheNube.datos()
        assertTrue(d.toString(), d.optJSONArray("items_42")?.toString()?.contains("Alien") == true)
    }
}
