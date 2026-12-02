package com.gonzalo.familia.nucleo

import java.io.File

/**
 * Dónde guarda el núcleo lo suyo en el dispositivo: la copia local de la cuenta, lo pendiente de subir y las imágenes.
 * Los nombres son relativos («libros.json», «img/ab12…»). Escribir es atómico: o queda el archivo entero nuevo o el viejo.
 */
interface Disco {
    fun lee(nombre: String): ByteArray?
    fun escribe(nombre: String, datos: ByteArray)
    fun borra(nombre: String)
    fun existe(nombre: String): Boolean = lee(nombre) != null
    fun leeTexto(nombre: String): String? = lee(nombre)?.toString(Charsets.UTF_8)
    fun escribeTexto(nombre: String, texto: String) = escribe(nombre, texto.toByteArray(Charsets.UTF_8))
}

/** Un directorio de verdad (en Android, el de la app; en el PC, el de la familia). */
class DiscoArchivos(private val dir: File) : Disco {
    init { dir.mkdirs() }
    private fun f(n: String) = File(dir, n)
    override fun lee(nombre: String): ByteArray? = f(nombre).takeIf { it.isFile }?.let { runCatching { it.readBytes() }.getOrNull() }
    override fun existe(nombre: String) = f(nombre).isFile
    private val cerrojos = java.util.concurrent.ConcurrentHashMap<String, Any>()

    override fun escribe(nombre: String, datos: ByteArray) {
        // Un archivo, una escritura a la vez (y cada una con su temporal: dos hilos nunca se pisan el renombrado)
        synchronized(cerrojos.getOrPut(nombre) { Any() }) {
            val destino = f(nombre)
            destino.parentFile?.mkdirs()
            val tmp = File(destino.parentFile, destino.name + "." + Thread.currentThread().id + "." + System.nanoTime() + ".tmp")
            try {
                tmp.outputStream().use { o -> o.write(datos); o.fd.sync() }
                // (sustituir de una vez: en Windows `renameTo` falla si el destino existe, y borrar antes dejaba un instante sin archivo)
                try { java.nio.file.Files.move(tmp.toPath(), destino.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE) }
                catch (e: java.nio.file.AtomicMoveNotSupportedException) { java.nio.file.Files.move(tmp.toPath(), destino.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
            } finally { tmp.delete() }
        }
    }
    override fun borra(nombre: String) { f(nombre).delete() }
}

/** En memoria (para las pruebas). */
class DiscoMemoria : Disco {
    val archivos = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    override fun lee(nombre: String) = archivos[nombre]?.copyOf()
    override fun escribe(nombre: String, datos: ByteArray) { archivos[nombre] = datos.copyOf() }
    override fun borra(nombre: String) { archivos.remove(nombre) }
}

/**
 * La hora para las marcas de cada campo ([m]): la del dispositivo, corregida con la del servidor en cuanto se conoce
 * (así un móvil con la hora mal no gana ni pierde cambios que no le tocan).
 */
interface Reloj {
    fun ahora(): Long
}

class RelojSistema : Reloj {
    @Volatile var desfase = 0L
    override fun ahora() = System.currentTimeMillis() + desfase
    /** Lo que dice el servidor de su hora en este momento (por ejemplo, la marca `u` que acaba de poner). */
    fun ajusta(horaServidor: Long, horaLocalCuandoLlego: Long = System.currentTimeMillis()) {
        if (horaServidor > 0) desfase = horaServidor - horaLocalCuandoLlego
    }

    /**
     * La hora del servidor en la cabecera de una respuesta cualquiera ([antes] y [despues]: la hora de aquí al pedir y al acabar de recibir).
     * Esa cabecera va al segundo, así que solo corrige un reloj que se va de verdad (más de medio minuto); lo fino lo sigue haciendo
     * [ajusta]. Sin esto el desfase no se conocía hasta la primera SUBIDA con éxito: un dispositivo con el reloj un día adelantado marcaba
     * sus cambios con la hora de mañana, y durante un día nadie más podía cambiar ese campo (el servidor rechazaba lo de los demás).
     */
    fun ajustaSiSeVa(fechaServidor: Long, antes: Long, despues: Long) {
        if (fechaServidor <= 0L) return
        if (fechaServidor < antes + desfase - SE_VA || fechaServidor > despues + desfase + SE_VA) desfase = fechaServidor - antes
    }

    companion object { const val SE_VA = 30_000L }
}
