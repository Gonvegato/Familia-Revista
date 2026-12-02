package com.gonzalo.cobre.pc

import com.gonzalo.iptv.desplazado
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import com.gonzalo.familia.pc.Actualizador
import com.gonzalo.familia.pc.LaFamilia
import com.gonzalo.familia.pc.Llavero
import com.gonzalo.iptv.Almacen
import com.gonzalo.iptv.Buscar
import com.gonzalo.iptv.Canal
import com.gonzalo.iptv.Emparejador
import com.gonzalo.iptv.Envoltorio
import com.gonzalo.iptv.Guia
import com.gonzalo.iptv.IptvError
import com.gonzalo.iptv.Lista
import com.gonzalo.iptv.Programa
import com.gonzalo.iptv.Red
import com.gonzalo.iptv.RedJava
import com.gonzalo.iptv.Secretos
import com.gonzalo.iptv.TipoLista
import com.gonzalo.iptv.Xtream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.swing.SwingUtilities

/** Una lista con lo suyo ya leído del disco: los grupos (en su orden), los canales y su guía, con qué canal de la guía es cada uno. */
class Cargada(val lista: Lista, val grupos: List<String>, val canales: List<Canal>, val guia: Guia?) {
    val porClave: Map<String, Canal> = canales.associateBy { it.clave }
    /** Los grupos en orden: los del servidor (Xtream) y, si no, como salen en la lista. */
    val todosLosGrupos: List<String> = (grupos + canales.map { it.grupo }).distinct()
    private val emparejados: Map<String, String> = guia?.let { g -> val e = Emparejador(g.canales); canales.mapNotNull { c -> e.busca(c)?.let { c.clave to it } }.toMap() }.orEmpty()
    /** El id de la guía de un canal (o null si no tiene). */
    fun idGuia(c: Canal): String? = emparejados[c.clave]
}

/** Lo que va «a la pantalla» desde otro hilo (en las pruebas, al momento). */
internal fun enPantalla(que: () -> Unit) { if (LaFamilia.alMomento || SwingUtilities.isEventDispatchThread()) que() else SwingUtilities.invokeLater(que) }

/**
 * La tele: lo de tus listas en este ordenador ([Almacen] de `iptv`, el mismo que en el móvil: los canales, el videoclub y la guía, que son
 * caché y no van a la cuenta; lo que lleva direcciones, cifrado con [Cifrado]). Baja a trozos y en segundo plano (una cosa a la vez por
 * lista), y cada cuánto: los canales una vez al día (o cuando lo pides), la guía cada [AjustesGuia.horas] horas, el videoclub al entrar en
 * él si tiene más de un día. [version] sube cuando cambia algo (las pantallas lo leen y se repintan).
 */
object Tele {
    var version by mutableIntStateOf(0)
        private set
    /** Lo que se está haciendo con cada lista («Bajando los canales…»), para enseñarlo. */
    val ocupada = mutableStateMapOf<String, String>()
    /** El último error de cada lista (sin secretos). */
    val errores = mutableStateMapOf<String, String>()

    @Volatile var red: Red = RedJava("Pulsar/${Actualizador.version}")
    @Volatile private var almacenPropio: Almacen? = null
    /** En las pruebas: sin cifrar (para mirar lo que queda en el disco) o con otro llavero. */
    @Volatile var envoltorioPruebas: Envoltorio? = null
    val almacen: Almacen get() = almacenPropio ?: synchronized(this) {
        almacenPropio ?: Almacen(File(Local.dir, "listas"), object : Red { override fun abre(url: String, cabeceras: Map<String, String>) = red.abre(url, cabeceras) },
            envoltorioPruebas ?: Cifrado.de(Local.dir, LaFamilia.llaveroPruebas ?: Llavero.delSistema)).also { almacenPropio = it }
    }
    private val cargadas = ConcurrentHashMap<String, Cargada>()
    private val hilos = Executors.newFixedThreadPool(2) { r -> Thread(r, "cobre-tele").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    /** En las pruebas de pantallas: listas fijas (sin bajar nada). */
    @Volatile var fijas: Map<String, Cargada>? = null

    private fun avisa() = enPantalla { version++ }

    /** Lo de una lista ya leído (del disco la primera vez: bloquea; llámalo fuera del hilo de la pantalla), o null si aún no hay nada. */
    fun cargada(l: Lista): Cargada? {
        fijas?.let { return it[l.id] }
        cargadas[l.id]?.let { c -> if (c.lista == l && (c.guia == null || c.guia.vigente)) return c }
        val (grupos, canales) = almacen.canales(l)
        if (canales.isEmpty()) return null
        return Cargada(l, grupos, canales, almacen.guia(l)).also { cargadas[l.id] = it }
    }

    /** Lo de una lista si ya está en memoria (sin tocar el disco: para el hilo de la pantalla). */
    fun enMemoria(id: String): Cargada? = fijas?.get(id) ?: cargadas[id]

    /** Que la lista se ponga al día: lo que toque (o todo, si [todo]). En segundo plano; [alAcabar] en el hilo de la pantalla. */
    fun actualiza(l: Lista, todo: Boolean = false, alAcabar: (String?) -> Unit = {}) {
        if (fijas != null || ocupada.containsKey(l.id)) { alAcabar(null); return }
        ocupada[l.id] = "Poniéndose al día…"
        hilos.execute {
            var error: String? = null
            try {
                val est = almacen.estado(l, "canales")
                val sinCanales = almacen.canales(l).second.isEmpty()
                if (todo || sinCanales || System.currentTimeMillis() - est.cuando > 24 * 3_600_000L) {
                    enPantalla { ocupada[l.id] = "Bajando los canales…" }
                    almacen.actualizaCanales(l)
                    cargadas.remove(l.id); avisa()
                }
                // Como mucho un intento cada 3 horas por sí sola: si la guía del proveedor solo trae hoy y parte de mañana (muy común) «caduca»
                // siempre, y cada vuelta del reproductor lanzaba otra bajada entera (cientos de MB) que competía con el canal siguiente.
                val hacePoco = !todo && System.currentTimeMillis() - (intentoGuia[l.id] ?: 0L) < 3 * 3_600_000L
                val guiaToca = todo || (!hacePoco && almacen.guiaCaducada(l, AjustesGuia.horas()))
                if (guiaToca && almacen.fuentesGuia(l).isNotEmpty()) {
                    intentoGuia[l.id] = System.currentTimeMillis()
                    enPantalla { ocupada[l.id] = "Bajando la guía…" }
                    runCatching { almacen.actualizaGuia(l, almacen.canales(l).second, AjustesGuia.dias()) }.onFailure { e -> if (todo) error = (e as? IptvError)?.message }
                    cargadas.remove(l.id); avisa()
                }
                if (todo && l.esXtream) {
                    enPantalla { ocupada[l.id] = "Bajando el videoclub…" }
                    // (las series, aunque fallen las películas: iban en fila y un fallo de las primeras dejaba «Series» sin bajar)
                    try { almacen.actualizaPeliculas(l) } finally { almacen.actualizaSeries(l); avisa() }
                }
            } catch (e: Exception) {
                error = Secretos.tapa((e as? IptvError)?.message ?: "No se ha podido poner al día.", l.secretos)
            } finally {
                val err = error?.let { Secretos.tapa(it, l.secretos) }
                enPantalla { ocupada.remove(l.id); if (err != null) errores[l.id] = err else errores.remove(l.id); version++; alAcabar(err) }
            }
        }
    }

    /** Solo la guía, ya (Ajustes → Guía: «Bajar ahora»). */
    fun actualizaGuia(l: Lista, alAcabar: (String?) -> Unit = {}) {
        if (fijas != null || ocupada.containsKey(l.id)) { alAcabar(null); return }
        ocupada[l.id] = "Bajando la guía…"
        hilos.execute {
            val err = runCatching { almacen.actualizaGuia(l, almacen.canales(l).second, AjustesGuia.dias()); null }
                .getOrElse { e -> Secretos.tapa((e as? IptvError)?.message ?: "No se ha podido bajar la guía.", l.secretos) }
            cargadas.remove(l.id)
            enPantalla { ocupada.remove(l.id); if (err != null) errores[l.id] = err else errores.remove(l.id); version++; alAcabar(err) }
        }
    }

    /** El videoclub de un login de Xtream, si no está o tiene más de un día (en segundo plano). */
    fun videoclub(l: Lista, alAcabar: () -> Unit = {}) {
        if (fijas != null || !l.esXtream || ocupada.containsKey(l.id)) { alAcabar(); return }
        // Cada mitad por su cuenta: si las películas bajaban bien y las series fallaban (son enormes), «Series» se quedaba vacío un día
        // entero, porque solo se miraba la fecha de las películas.
        val hace = System.currentTimeMillis() - 24 * 3_600_000L
        val pelisViejas = almacen.estado(l, "peliculas").cuando < hace; val seriesViejas = almacen.estado(l, "series").cuando < hace
        if (!pelisViejas && !seriesViejas) { alAcabar(); return }
        ocupada[l.id] = "Bajando el videoclub…"
        hilos.execute {
            var err: String? = null
            fun intenta(baja: () -> Unit) { try { baja() } catch (e: Exception) { err = Secretos.tapa((e as? IptvError)?.message ?: "No se ha podido bajar el videoclub.", l.secretos) } }
            if (pelisViejas) intenta { almacen.actualizaPeliculas(l) }
            if (seriesViejas) intenta { almacen.actualizaSeries(l) }
            enPantalla { ocupada.remove(l.id); err?.let { errores[l.id] = it }; version++; alAcabar() }
        }
    }

    /** Cuándo se intentó por última vez bajar sola la guía de cada lista (en esta sesión de la app). */
    private val intentoGuia = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Al abrir la app: cada lista se pone al día si le toca (sin molestar). */
    fun alAbrir() { if (fijas == null) Listas.usables().forEach { actualiza(it) } }

    /** Lo leído de una lista, fuera de la memoria (se vuelve a leer: ha cambiado la lista). */
    fun suelta(l: Lista) { cargadas.remove(l.id); avisa() }

    /** Al quitar una lista: lo suyo del ordenador, fuera. */
    fun olvida(l: Lista) { cargadas.remove(l.id); runCatching { almacen.olvida(l) }; avisa() }

    // ---------------------------------------------------------------- la guía de un canal

    private val cortas = ConcurrentHashMap<String, Pair<Long, List<Programa>>>()

    /** Los programas de un canal: de la guía de la lista o, en Xtream y si no tiene, los de su guía corta (pedidos y guardados un rato). */
    fun programas(l: Lista, c: Canal): List<Programa> {
        val cg = cargada(l)
        // (con su `tvg-shift`, si la lista lo trae: la guía de ese canal va desplazada esas horas)
        cg?.idGuia(c)?.let { id -> cg.guia?.programas(id)?.takeIf { it.isNotEmpty() }?.let { ps -> return if (c.desfase == 0.0) ps else ps.map { it.desplazado(c.desfase) } } }
        if (!l.esXtream || c.idXtream <= 0 || fijas != null) return emptyList()
        val k = "${l.id}~${c.clave}"
        cortas[k]?.let { (t, p) -> if (System.currentTimeMillis() - t < 15 * 60_000L) return p }
        val p = runCatching { Xtream(l, red).guiaCorta(c, 6) }.getOrDefault(emptyList())
        cortas[k] = System.currentTimeMillis() to p
        return p
    }

    /** Lo que se emite ahora y lo siguiente (de la guía ya bajada: no pide nada a la red; para pintar listas largas). */
    fun ahoraYDespuesRapido(cg: Cargada, c: Canal, ahora: Long = System.currentTimeMillis()): Pair<Programa?, Programa?> {
        val id = cg.idGuia(c) ?: return (cortas["${cg.lista.id}~${c.clave}"]?.second?.let { l -> l.firstOrNull { it.emitiendose(ahora) } to l.firstOrNull { it.inicio > ahora } }) ?: (null to null)
        if (c.desfase == 0.0) return cg.guia?.ahoraYDespues(id, ahora) ?: (null to null)
        val ms = (c.desfase * 3_600_000L).toLong()
        return cg.guia?.ahoraYDespues(id, ahora - ms)?.let { (ya, luego) -> ya?.desplazado(c.desfase) to luego?.desplazado(c.desfase) } ?: (null to null)
    }

    // ---------------------------------------------------------------- ver un canal (la dirección lleva secretos: no se enseña ni se apunta)

    fun url(l: Lista, c: Canal): String = if (l.esXtream) Xtream(l, red).urlDirecto(c) else c.url

    /** Las cabeceras que se mandan al servidor del canal: las del canal y, si tiene, el user-agent de la lista. */
    fun cabeceras(l: Lista, c: Canal): Map<String, String> {
        val m = LinkedHashMap(c.cabeceras)
        if (l.agente.isNotBlank() && m.keys.none { it.equals("User-Agent", true) }) m["User-Agent"] = l.agente
        return m
    }

    /** Las cabeceras de lo del videoclub de una lista (su user-agent, si tiene). */
    fun cabecerasLista(l: Lista): Map<String, String> = if (l.agente.isNotBlank()) mapOf("User-Agent" to l.agente) else emptyMap()

    /** Los canales que se ven (sin los de los grupos que escondes), en el orden que elijas. */
    fun visibles(cg: Cargada, grupo: String? = null, orden: AjustesDirecto.Orden = AjustesDirecto.orden()): List<Canal> {
        val ocultos = MiCuenta.ocultos(cg.lista.id)
        val l = cg.canales.filter { (grupo == null || it.grupo == grupo) && it.grupo !in ocultos }
        return ordena(l, orden)
    }

    fun ordena(l: List<Canal>, orden: AjustesDirecto.Orden): List<Canal> = when (orden) {
        AjustesDirecto.Orden.LISTA -> l
        AjustesDirecto.Orden.NUMERO -> l.sortedWith(compareBy({ if (it.numero > 0) it.numero else Int.MAX_VALUE }, { it.nombre.lowercase() }))
        AjustesDirecto.Orden.NOMBRE -> l.sortedBy { Buscar.normal(it.nombre) }
    }

    /** Tus favoritos de una lista, en tu orden (los que están en sus canales). */
    fun favoritos(cg: Cargada, favs: List<Favorito> = MiCuenta.favoritos()): List<Canal> = favs.filter { it.lista == cg.lista.id }.mapNotNull { cg.porClave[it.canal] }

    fun tipoNombre(t: TipoLista) = when (t) { TipoLista.M3U -> "Lista M3U"; TipoLista.ARCHIVO -> "Archivo M3U"; TipoLista.XTREAM -> "Xtream Codes" }

    /** (Para las pruebas.) */
    fun olvidaParaPruebas() { cargadas.clear(); cortas.clear(); almacenPropio = null; fijas = null; ocupada.clear(); errores.clear(); envoltorioPruebas = null; red = RedJava("Pulsar/${Actualizador.version}") }

    /** (Para las pruebas: espera a que se haya bajado lo pedido.) */
    fun esperaParaPruebas() { runCatching { hilos.submit {}.get(60, java.util.concurrent.TimeUnit.SECONDS); hilos.submit {}.get(60, java.util.concurrent.TimeUnit.SECONDS) } }
}
