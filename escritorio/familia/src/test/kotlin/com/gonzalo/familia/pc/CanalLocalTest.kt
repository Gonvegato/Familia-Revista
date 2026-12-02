package com.gonzalo.familia.pc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * El canal con el que se habla con mpv: un socket de Unix en Linux y en el Mac, una tubería con nombre en Windows. Lo que importa en los
 * dos: mientras un hilo espera lo que diga el otro programa, otro hilo puede mandarle órdenes (en Windows, con un archivo normal, eso se
 * atasca: por eso la tubería va con E/S solapada).
 */
class CanalLocalTest {
    @Test fun laDireccionEsUnArchivoOUnaTuberiaSegunElSistema() {
        val dir = File("/tmp/x")
        assertEquals("\\\\.\\pipe\\familia-s12", CanalLocal.direccion(dir, "s12", Sitio.Sistema.WINDOWS))
        assertTrue(CanalLocal.esTuberia(CanalLocal.direccion(dir, "s12", Sitio.Sistema.WINDOWS)))
        val unix = CanalLocal.direccion(dir, "s12", Sitio.Sistema.LINUX)
        assertTrue(unix.endsWith("s12.sock")); assertFalse(CanalLocal.esTuberia(unix))
    }

    /** Lee líneas en su hilo y las deja en una cola (como hace el cliente de mpv). */
    private fun lector(c: CanalLocal): LinkedBlockingQueue<String> {
        val q = LinkedBlockingQueue<String>()
        Thread({ runCatching { c.entrada.bufferedReader(Charsets.UTF_8).useLines { ls -> ls.forEach { q.put(it) } } }; q.put("<cerrado>") }, "prueba-lector").apply { isDaemon = true; start() }
        return q
    }

    private fun conversacion(c: CanalLocal) {
        val q = lector(c)
        assertEquals("lo que dice el otro sin que se le pregunte", "hola", q.poll(15, TimeUnit.SECONDS))
        // Con el lector esperando, escribir no se atasca
        val escritor = Thread { c.salida.write("uno\n".toByteArray()); c.salida.flush() }.apply { isDaemon = true; start() }
        escritor.join(10_000)
        assertFalse("escribir mientras otro hilo lee no se queda parado", escritor.isAlive)
        assertEquals("eco uno", q.poll(15, TimeUnit.SECONDS))
        c.salida.write("dos con eñe y tildes: canción\n".toByteArray(Charsets.UTF_8)); c.salida.flush()
        assertEquals("eco dos con eñe y tildes: canción", q.poll(15, TimeUnit.SECONDS))
        c.salida.write("fin\n".toByteArray()); c.salida.flush()
        assertEquals("al cerrar el otro, la lectura acaba", "<cerrado>", q.poll(15, TimeUnit.SECONDS))
        c.close()
    }

    @Test fun porUnSocketDeUnixSeLeeYSeEscribeALaVez() {
        assumeTrue(Sitio.sistema != Sitio.Sistema.WINDOWS)
        val dir = Files.createTempDirectory("canal").toFile()
        val direccion = CanalLocal.direccion(dir, "p")
        val servidor = ServerSocketChannel.open(StandardProtocolFamily.UNIX).also { it.bind(UnixDomainSocketAddress.of(File(direccion).toPath())) }
        Thread({
            servidor.accept().use { s ->
                val r = Channels.newInputStream(s).bufferedReader(Charsets.UTF_8); val w = Channels.newOutputStream(s)
                w.write("hola\n".toByteArray()); w.flush()
                while (true) { val l = r.readLine() ?: break; if (l == "fin") break; w.write(("eco $l\n").toByteArray(Charsets.UTF_8)); w.flush() }
            }
        }, "prueba-servidor").apply { isDaemon = true; start() }
        conversacion(CanalLocal.abre(direccion))
        servidor.close()
    }

    @Test fun enWindowsPorUnaTuberiaConNombreSeLeeYSeEscribeALaVez() {
        assumeTrue(Sitio.sistema == Sitio.Sistema.WINDOWS)
        val nombre = "prueba-" + System.nanoTime()
        val direccion = CanalLocal.direccion(File("."), nombre)
        // El otro lado, con PowerShell: una tubería con nombre que saluda y hace de eco, como hace mpv con su IPC
        val guion = "\$p = New-Object System.IO.Pipes.NamedPipeServerStream('familia-$nombre', [System.IO.Pipes.PipeDirection]::InOut, 1, [System.IO.Pipes.PipeTransmissionMode]::Byte, [System.IO.Pipes.PipeOptions]::Asynchronous); " +
            "\$p.WaitForConnection(); \$u = New-Object System.Text.UTF8Encoding \$false; \$r = New-Object System.IO.StreamReader(\$p, \$u); \$w = New-Object System.IO.StreamWriter(\$p, \$u); \$w.NewLine = \"`n\"; \$w.AutoFlush = \$true; " +
            "\$w.WriteLine('hola'); while ((\$l = \$r.ReadLine()) -ne \$null) { if (\$l -eq 'fin') { break }; \$w.WriteLine('eco ' + \$l) }; \$p.Dispose()"
        val servidor = ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive", "-Command", guion).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            var c: CanalLocal? = null
            val hasta = System.currentTimeMillis() + 30_000
            while (c == null && System.currentTimeMillis() < hasta) { c = runCatching { CanalLocal.abre(direccion) }.getOrNull(); if (c == null) Thread.sleep(200) }
            assertNotNull("la tubería se abre", c)
            conversacion(c!!)
        } finally { servidor.destroyForcibly() }
    }
}
