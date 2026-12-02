package com.gonzalo.hiedra

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Sincronización periódica en segundo plano con Cocoon: cada hora (si la batería no está baja)
 * lee `Cocoon/launch_debug.log`, cruza con «acceso al uso» y actualiza Orion y Polaris sin que
 * tengas que abrir la app.
 */
class CocoonWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Cocoon.activo(c) || !Uso.permitido(c)) return Result.success()
        runCatching { Cocoon.sincronizar(c) }
        return Result.success()
    }

    companion object {
        private const val NOMBRE = "cocoon_sincro"

        fun programar(c: Context) {
            if (!Cocoon.activo(c)) return
            runCatching {
                val req = PeriodicWorkRequestBuilder<CocoonWorker>(1, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                    .build()
                WorkManager.getInstance(c).enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP, req)
            }
        }

        fun cancelar(c: Context) {
            runCatching { WorkManager.getInstance(c).cancelUniqueWork(NOMBRE) }
        }
    }
}
