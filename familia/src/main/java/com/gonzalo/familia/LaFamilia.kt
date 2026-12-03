package com.gonzalo.familia

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.gonzalo.familia.nucleo.Coleccion
import com.gonzalo.familia.nucleo.Config
import com.gonzalo.familia.nucleo.DiscoArchivos
import com.gonzalo.familia.nucleo.Familia
import com.gonzalo.familia.nucleo.RedJava
import java.io.File

/**
 * La cuenta de la familia en Android: una sola por app (sobre el núcleo, `com.gonzalo.familia.nucleo.Familia`).
 *
 *  - Se escucha en directo mientras se ve cualquier pantalla de la app; al ocultarse, lo que falte se sube con un trabajo de fondo
 *    en cuanto haya red (aunque Android congele la app).
 *  - Cada hora, con red, un trabajo de fondo baja lo nuevo (para que los widgets estén al día sin abrir la app).
 *  - [cambios] cambia cada vez que cambia algo de la cuenta: leerlo en una pantalla de Compose la repinta sola.
 */
object LaFamilia {
    /**
     * Seshat tiene dos versiones que hacen lo mismo para la cuenta: la normal y SesKobo (la misma, con lo del Kobo), cada una con su
     * paquete. En un móvil se instala una de las dos; las hermanas abren la que haya.
     */
    const val SESHAT = "com.gonzalo.marfil"
    const val SESKOBO = "com.gonzalo.marfil.seskobo"
    val SESHATS = listOf(SESHAT, SESKOBO)

    /** Las apps de la familia (sus paquetes). */
    val APPS = listOf("com.gonzalo.hiedra", SESHAT, SESKOBO, "com.gonzalo.cobalto", "com.gonzalo.gamerate", "com.gonzalo.mostaza", "com.gonzalo.cobre", "com.gonzalo.ammit", "com.gonzalo.atlas", "com.gonzalo.cian")

    /**
     * El paquete de la app que hace de [paquete] en este móvil: para Seshat, la que esté instalada (la normal o SesKobo; si estuvieran
     * las dos, la normal). Para las demás, ella misma.
     */
    fun instalada(ctx: Context, paquete: String): String =
        if (paquete !in SESHATS) paquete
        else SESHATS.firstOrNull { p -> runCatching { ctx.packageManager.getLaunchIntentForPackage(p) != null }.getOrDefault(false) } ?: paquete

    @Volatile private var f: Familia? = null
    private lateinit var appCtx: Context
    /** El contexto de la app (desde que se llamó a [inicia]). */
    val contexto: Context get() = appCtx
    private val principal = Handler(Looper.getMainLooper())

    /** Cambia con cada cambio de la cuenta (leído desde Compose, repinta). */
    var cambios by mutableIntStateOf(0)
        private set

    /** Lo último que pasó al sincronizar («Sincronizado», «Sin conexión: se reintenta solo»…). */
    var estado by mutableStateOf("")
        private set

    /** En las pruebas: otra dirección (el emulador de Firebase). */
    @Volatile var configPruebas: Config? = null

    val familia: Familia get() = f ?: error("LaFamilia.inicia(contexto) no se ha llamado")

    /** Al arrancar la app (en Application.onCreate o en la primera actividad). Se puede llamar varias veces. */
    @Synchronized
    fun inicia(ctx: Context): Familia {
        f?.let { return it }
        appCtx = ctx.applicationContext
        val dir = File(appCtx.filesDir, "familia")
        val seguro = DiscoCifrado.de(appCtx, File(appCtx.filesDir, "familia_seguro"))
        val nueva = Familia(configPruebas ?: Config(), RedJava(), DiscoArchivos(dir), seguro)
        nueva.alEncolar = { SubidaFamilia.encola(appCtx) }
        nueva.alSincronizar = { inf ->
            principal.post {
                estado = when {
                    inf.ok -> "Sincronizado"
                    inf.error == "Sin cuenta" -> ""
                    inf.error == "Sin conexión" -> "Sin conexión: se reintenta solo."
                    else -> inf.error.orEmpty()
                }
            }
            if (!inf.ok && nueva.pendientes > 0) SubidaFamilia.encola(appCtx)
        }
        nueva.alCambiarClaves = { avisa() }
        f = nueva
        principal.post { vigilaVida() }
        SubidaFamilia.periodica(appCtx)
        // Sin sesión: si una hermana ya la tiene, se entra solo
        pideSesion()
        return nueva
    }

    /** Una colección de la cuenta, avisando a Compose de sus cambios. */
    fun coleccion(nombre: String): Coleccion {
        val c = familia.coleccion(nombre)
        if (vigiladas.add(nombre)) c.alCambiar { avisa() }
        return c
    }

    /** Una colección de tu pareja (solo lectura). */
    fun ajena(uid: String, nombre: String): Coleccion {
        val c = familia.ajena(uid, nombre)
        if (vigiladas.add("$uid/$nombre")) c.alCambiar { avisa() }
        return c
    }

    private val vigiladas = java.util.Collections.synchronizedSet(HashSet<String>())

    private val oyentes = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    /** Para lo que no es Compose (los widgets): se llama en el hilo principal tras cada cambio. */
    fun alCambiar(o: () -> Unit) { oyentes += o }

    private val alEntrarOyentes = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    /** Se llama (en el hilo principal) cada vez que esta app entra en la cuenta, la pidas aquí o llegue de una hermana. */
    fun alEntrar(o: () -> Unit) { alEntrarOyentes += o }

    /** Sin sesión aquí: se pide a las hermanas (en segundo plano). Se mira al arrancar y cada vez que vuelves a la app. */
    private val pidiendo = java.util.concurrent.atomic.AtomicBoolean(false)
    fun pideSesion() {
        val fam = f ?: return
        // (si saliste de la cuenta a propósito en esta app, no vuelve a entrar sola con la sesión de una hermana: hasta que entres a mano)
        if (fam.sesion.dentro || salioAProposito() || !pidiendo.compareAndSet(false, true)) return
        Thread { try { runCatching { Acceso.pideAHermanas(appCtx) } } finally { pidiendo.set(false) } }.start()
    }

    @Volatile private var avisoPendiente = false
    private fun avisa() {
        if (avisoPendiente) return
        avisoPendiente = true
        // Varios cambios seguidos se juntan en un solo repintado
        principal.postDelayed({ avisoPendiente = false; cambios++; oyentes.forEach { runCatching { it() } } }, 50)
    }

    private var vigilando = false
    private fun vigilaVida() {
        if (vigilando) return
        vigilando = true
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                // Si entraste en otra app mientras esta seguía abierta, entra ahora sola
                pideSesion()
                f?.escucha()
            }
            override fun onStop(owner: LifecycleOwner) {
                f?.deja()
                if ((f?.pendientes ?: 0) > 0) SubidaFamilia.encola(appCtx)
            }
        })
    }

    /** Entra con usuario y contraseña (bloquea: llámalo fuera del hilo principal). Lo recuerda para tus otras apps. */
    fun entrar(usuario: String, contrasena: String) {
        val fam = familia
        val antes = fam.sesion.uid
        fam.sesion.entrar(usuario, contrasena)
        marcaSalio(false)
        if (antes.isNotBlank() && antes != fam.sesion.uid) fam.olvidaTodo()
        Acceso.guarda(appCtx, fam.sesion.usuario, contrasena)
        fam.programa(0)
        principal.post { cambios++; alEntrarOyentes.forEach { runCatching { it() } } }
    }

    private fun estadoPrefs() = appCtx.getSharedPreferences("familia_estado", Context.MODE_PRIVATE)
    private fun salioAProposito(): Boolean = runCatching { estadoPrefs().getBoolean("salio", false) }.getOrDefault(false)
    private fun marcaSalio(si: Boolean) { runCatching { estadoPrefs().edit().putBoolean("salio", si).apply() } }

    /** Cambios hechos en esta app que aún no han subido a la cuenta (para avisarlo antes de salir). */
    val sinSubir: Int get() = f?.pendientes ?: 0

    /** Lo que hay que decir debajo de «Salir de la cuenta» en [app]: lo que pasa de verdad y, si hay cambios sin subir, cuántos. */
    fun avisoSalir(app: String): String {
        val n = sinSubir
        return if (n > 0) "Hay $n ${if (n == 1) "cambio" else "cambios"} sin subir: se suben antes de salir si hay conexión; si no, se pierden"
        else "Solo en $app y en este dispositivo: lo de tu cuenta deja de verse aquí hasta que vuelvas a entrar"
    }

    /**
     * Sale de la cuenta en esta app (las demás siguen dentro) y olvida lo de la cuenta en este dispositivo. Antes intenta subir lo que
     * estaba sin subir (antes se tiraba sin más), y apunta que saliste a propósito: la app no vuelve a entrar sola con la sesión de una
     * hermana. Se puede llamar desde el hilo principal: lo que toca la red va en otro hilo y aquí se espera, como mucho, unos segundos
     * (antes esperaba sin tope al cerrojo de una sincronización en marcha: la pantalla se podía quedar parada).
     */
    fun salir() {
        val fam = familia
        marcaSalio(true)
        fam.deja()
        val cierre = Runnable {
            if (fam.pendientes > 0 && fam.sesion.dentro) runCatching { fam.sincroniza() }
            fam.sesion.salir()
            fam.olvidaTodo()
            Acceso.olvida(appCtx)
            principal.post { cambios++ }
        }
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) cierre.run()
        else { val t = Thread(cierre, "familia-salir"); t.start(); runCatching { t.join(3_500) } }
    }

    /** Sincroniza ya (bloquea). */
    fun sincronizaYa() = familia.sincroniza()

    /** Solo para las pruebas: olvida la cuenta de este proceso (la siguiente [inicia] empieza de cero). */
    fun reiniciaParaPruebas() {
        f?.deja()
        f = null
        vigiladas.clear(); oyentes.clear(); alEntrarOyentes.clear()
    }
}
