package com.gonzalo.familia.pc

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.AsynchronousFileChannel
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.file.StandardOpenOption
import java.util.concurrent.ExecutionException

/**
 * Un canal para hablar con otro programa de este ordenador (mpv, por su «IPC»): en Linux y en el Mac, un socket de Unix (un archivo en
 * una carpeta que solo abre tu usuario); en Windows, una tubería con nombre (`\\.\pipe\<nombre>`), que es lo que mpv ofrece allí.
 *
 * La tubería de Windows se abre para leer y escribir A LA VEZ desde dos hilos (uno espera lo que dice mpv mientras otro le manda
 * órdenes). Con un archivo normal de Java eso se atasca: Windows hace las operaciones de un mismo manejador de una en una, y la lectura
 * que espera bloquea a la escritura. Por eso se abre con `AsynchronousFileChannel` (E/S solapada), que no tiene ese problema.
 */
interface CanalLocal : AutoCloseable {
    val entrada: InputStream
    val salida: OutputStream

    companion object {
        /** Dónde escucha el otro programa: en Windows el nombre de la tubería; en los demás, un archivo dentro de [carpeta]. */
        fun direccion(carpeta: File, nombre: String, sistema: Sitio.Sistema = Sitio.sistema): String =
            if (sistema == Sitio.Sistema.WINDOWS) "\\\\.\\pipe\\familia-$nombre" else File(carpeta, "$nombre.sock").absolutePath

        /** ¿Es la dirección de una tubería de Windows? */
        fun esTuberia(direccion: String) = direccion.startsWith("\\\\.\\pipe\\")

        /** Se conecta (una vez; quien llama reintenta mientras el otro programa arranca). Lanza un error si aún no está. */
        fun abre(direccion: String): CanalLocal = if (esTuberia(direccion)) Tuberia(direccion) else SocketUnix(direccion)
    }
}

private class SocketUnix(direccion: String) : CanalLocal {
    private val canal: SocketChannel = SocketChannel.open(StandardProtocolFamily.UNIX).also { c ->
        try { c.connect(UnixDomainSocketAddress.of(File(direccion).toPath())) } catch (e: Exception) { runCatching { c.close() }; throw e }
    }
    override val entrada: InputStream = Channels.newInputStream(canal)
    override val salida: OutputStream = Channels.newOutputStream(canal)
    override fun close() { runCatching { canal.close() } }
}

/** La tubería con nombre de Windows, con E/S solapada (la posición que piden las llamadas no significa nada en una tubería). */
private class Tuberia(direccion: String) : CanalLocal {
    private val canal: AsynchronousFileChannel = AsynchronousFileChannel.open(java.nio.file.Paths.get(direccion), StandardOpenOption.READ, StandardOpenOption.WRITE)

    private fun <T> espera(f: java.util.concurrent.Future<T>): T = try { f.get() } catch (e: ExecutionException) { throw IOException(e.cause ?: e) } catch (e: InterruptedException) { Thread.currentThread().interrupt(); throw IOException(e) }

    override val entrada: InputStream = object : InputStream() {
        private val uno = ByteArray(1)
        override fun read(): Int { val n = read(uno, 0, 1); return if (n <= 0) -1 else uno[0].toInt() and 0xFF }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            val n = espera(canal.read(ByteBuffer.wrap(b, off, len), 0))
            return if (n == null || n < 0) -1 else n
        }
        override fun close() = this@Tuberia.close()
    }

    override val salida: OutputStream = object : OutputStream() {
        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)
        override fun write(b: ByteArray, off: Int, len: Int) {
            val buf = ByteBuffer.wrap(b, off, len)
            while (buf.hasRemaining()) { val n = espera(canal.write(buf, 0)); if (n == null || n <= 0) throw IOException("la tubería no admite más") }
        }
        override fun close() = this@Tuberia.close()
    }

    override fun close() { runCatching { canal.close() } }
}
