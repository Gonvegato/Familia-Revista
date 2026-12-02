package com.gonzalo.cosmos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Un tile del menú Home (Fila 1 = los 5 mundos; Fila 2 = los 5 menús de Polaris). */
sealed class TileHome(val id: String, val nombre: String, val subtitulo: String, val iconoRes: Int) {
    class DeMundo(val mundo: Mundo) : TileHome(mundo.id, mundo.nombre, mundo.subtitulo, mundo.iconoRes)
    class DePolaris(val menu: MenuPolaris) : TileHome(menu.id, menu.nombre, menu.subtitulo, menu.iconoRes)
}

enum class SubMenuMundo(val etiqueta: String) {
    PORTADA("Portada"),
    BIBLIOTECA("Biblioteca"),
    CIFRAS("Cifras"),
    AJUSTES("Ajustes"),
}

/**
 * Estado compartido entre la pantalla superior y la pantalla inferior.
 * Al ser único, funciona idéntico tanto en móvil (2 pantallas apiladas) como en AYN Thor
 * (pantalla superior proyectada en la segunda pantalla física vía Presentation API).
 */
object EstadoCosmos {
    val fila1: List<TileHome.DeMundo> = Mundo.entries.map { TileHome.DeMundo(it) }
    val fila2: List<TileHome.DePolaris> = MenuPolaris.entries.map { TileHome.DePolaris(it) }
    val todosTiles: List<TileHome> = fila1 + fila2

    var indiceSeleccionado by mutableIntStateOf(0)
    var abierto by mutableStateOf<TileHome?>(null)
    var subMenu by mutableStateOf(SubMenuMundo.PORTADA)
    var filtroEstado by mutableStateOf(EstadoObra.EN_CURSO)
    var obraSeleccionadaId by mutableStateOf<String?>(null)

    val tileActual: TileHome get() = todosTiles.getOrElse(indiceSeleccionado) { todosTiles.first() }

    fun seleccionarTile(i: Int) {
        val norm = i.coerceIn(0, todosTiles.lastIndex)
        if (norm == indiceSeleccionado) {
            abrirActual()
        } else {
            indiceSeleccionado = norm
            SonidosCosmos.mover()
        }
    }

    fun moverCursor(delta: Int) {
        if (abierto != null) return
        val n = todosTiles.size
        indiceSeleccionado = ((indiceSeleccionado + delta) % n + n) % n
        SonidosCosmos.mover()
    }

    fun abrirActual() {
        val t = tileActual
        abierto = t
        subMenu = SubMenuMundo.PORTADA
        filtroEstado = EstadoObra.EN_CURSO
        if (t is TileHome.DeMundo) {
            val lista = DatosCosmos.obrasDe(t.mundo)
            obraSeleccionadaId = lista.firstOrNull { it.estado == EstadoObra.EN_CURSO }?.id ?: lista.firstOrNull()?.id
        } else {
            obraSeleccionadaId = DatosCosmos.enCurso().firstOrNull()?.id
        }
        SonidosCosmos.abrir()
    }

    fun volverAHome(): Boolean {
        if (abierto == null) return false
        abierto = null
        SonidosCosmos.volver()
        return true
    }

    fun obraActualDe(mundo: Mundo): Obra? {
        val lista = DatosCosmos.obrasDe(mundo)
        return lista.firstOrNull { it.id == obraSeleccionadaId }
            ?: lista.firstOrNull { it.estado == EstadoObra.EN_CURSO }
            ?: lista.firstOrNull()
    }
}
