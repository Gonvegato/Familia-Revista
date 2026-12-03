package com.gonzalo.cian

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gonzalo.familia.ActualizadorComun
import com.gonzalo.familia.NubeFamilia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Actualizador automático de Altair desde Google Drive (`Familia/versiones/Altair-<versión>.apk`),
 * siguiendo el mismo patrón de Pulsar, Sirius y Orion con `ActualizadorComun` y `NubeFamilia`.
 */
object Actualizador {
    class Nueva(val nombre: String, val versionCode: Long, val archivo: File, val silenciosa: Boolean)

    var nueva by mutableStateOf<Nueva?>(null)
        private set
    var estado by mutableStateOf("")
        private set

    private val ocupado = AtomicBoolean(false)

    /** «Altair-0.2.0.apk» o «Cian-0.2.0.apk» → [0, 2, 0]. */
    fun versionDe(nombre: String): List<Int>? =
        Regex("""^(?:Altair|Cian)-(\d+(?:\.\d+)*)\.apk$""").find(nombre)
            ?.groupValues?.get(1)?.split('.')?.mapNotNull { it.toIntOrNull() }

    private fun anota(ctx: Context, msg: String) {
        val hora = LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }
        estado = "$hora · $msg"
        ctx.getSharedPreferences("altair_act", Context.MODE_PRIVATE).edit().putString("estado", estado).apply()
    }

    fun cargarEstado(ctx: Context) {
        if (estado.isBlank()) {
            estado = ctx.getSharedPreferences("altair_act", Context.MODE_PRIVATE).getString("estado", "").orEmpty()
        }
    }

    @Suppress("DEPRECATION")
    private fun versionActual(ctx: Context): List<Int> {
        val name = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty()
        }.getOrDefault("0.1.0")
        return name.split('.').mapNotNull { it.toIntOrNull() }.ifEmpty { listOf(0, 1, 0) }
    }

    suspend fun comprobar(ctx: Context) = withContext(Dispatchers.IO) {
        if (!ocupado.compareAndSet(false, true)) return@withContext
        try {
            if (!ActualizadorComun.hayInternet(ctx)) {
                anota(ctx, "Sin conexión")
                return@withContext
            }
            if (!NubeFamilia.gdriveOn(ctx)) {
                anota(ctx, "Google Drive no configurado")
                return@withContext
            }
            val archivos = NubeFamilia.versionesDual(ctx)
            val ultima = ActualizadorComun.ultimaDual(archivos) { versionDe(it) }
            if (ultima == null) {
                anota(ctx, "Sin versiones de Altair en Drive/versiones")
                return@withContext
            }
            val (remota, verRemota) = ultima
            if (!ActualizadorComun.mayor(verRemota, versionActual(ctx))) {
                anota(ctx, "Al día (${verRemota.joinToString(".")})")
                return@withContext
            }
            anota(ctx, "Descargando ${remota.nombre}…")
            val dir = File(ctx.cacheDir, "actualizaciones").apply { mkdirs() }
            val destino = File(dir, remota.nombre)
            NubeFamilia.bajaVersion(ctx, remota, destino)
            val code = ActualizadorComun.validaApk(ctx, destino)
            if (code == null) {
                destino.delete()
                anota(ctx, "APK no válido o firma distinta")
                return@withContext
            }
            val silenciosa = ActualizadorComun.puedeSilenciosa(ctx)
            nueva = Nueva(remota.nombre, code, destino, silenciosa)
            anota(ctx, "Lista ${remota.nombre}")
        } catch (e: Exception) {
            anota(ctx, "Error: ${e.message?.take(50) ?: "red"}")
        } finally {
            ocupado.set(false)
        }
    }

    fun instalarAhora(ctx: Context) {
        val n = nueva ?: return
        runCatching {
            ActualizadorComun.instalaApk(ctx, n.archivo, n.silenciosa, ActualizadorReceiver::class.java)
            anota(ctx, "Instalando ${n.nombre}…")
        }.onFailure {
            anota(ctx, "No pude iniciar la instalación")
        }
    }
}

class ActualizadorReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { context.startActivity(it) } }
        }
    }
}

class ActualizadorReabrir : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?.let { runCatching { context.startActivity(it) } }
        }
    }
}
