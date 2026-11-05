package cz.balat.pakman.core

/** Pozice dlaždice v bludišti: [x] je sloupec, [y] řádek (počátek vlevo nahoře). */
data class Pos(val x: Int, val y: Int) {

    /** Sousední pozice ve směru [d] (bez zalomení tunelu — to řeší [Maze.neighbor]). */
    operator fun plus(d: Direction): Pos = Pos(x + d.dx, y + d.dy)
}

/** Směr pohybu po mřížce; osa y roste směrem dolů (jako na obrazovce). */
enum class Direction(val dx: Int, val dy: Int) {
    UP(0, -1),
    DOWN(0, 1),
    LEFT(-1, 0),
    RIGHT(1, 0);

    /** Opačný směr (otočka o 180°). */
    val opposite: Direction
        get() = when (this) {
            UP -> DOWN
            DOWN -> UP
            LEFT -> RIGHT
            RIGHT -> LEFT
        }
}
