package com.gonzalo.cosmos

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Sonidos táctiles suaves estilo Nintendo 3DS / Cocoon sintetizados en memoria (sin archivos externos).
 * Se pueden silenciar en cualquier momento desde Ajustes.
 */
object SonidosCosmos {
    @Volatile var activos = true

    fun mover() { if (activos) tono(560.0, 740.0, 42, 0.12) }
    fun abrir() {
        if (!activos) return
        thread(isDaemon = true) {
            reproducir(523.25, 783.99, 75, 0.14)
            reproducir(783.99, 1046.5, 105, 0.12)
        }
    }
    fun volver() { if (activos) tono(620.0, 410.0, 58, 0.11) }

    private fun tono(f0: Double, f1: Double, ms: Int, vol: Double) {
        thread(isDaemon = true) { reproducir(f0, f1, ms, vol) }
    }

    private fun reproducir(f0: Double, f1: Double, ms: Int, vol: Double) = runCatching {
        val sr = 22050
        val n = (sr * ms) / 1000
        if (n <= 0) return@runCatching
        val buf = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / n
            val freq = f0 + (f1 - f0) * t
            phase += 2.0 * PI * freq / sr
            val env = sin(PI * t) * exp(-2.0 * t)
            buf[i] = (sin(phase) * env * vol * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(buf.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(buf, 0, buf.size)
        track.play()
        Thread.sleep((ms + 30).toLong())
        track.release()
    }
}
