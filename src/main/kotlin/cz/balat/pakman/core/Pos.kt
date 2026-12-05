package cz.balat.pakman.core

/** Pozice dlaždice v bludišti: [x] je sloupec, [y] řádek (počátek vlevo nahoře). */
data class Pos(val x: Int, val y: Int) {

    /** Sousední pozice ve směru [d] (bez zalomení tunelu — to řeší [Maze.neighbor]). */
    operator fun plus(d: Direction): Pos = Pos(x + d.dx, y + d.dy)
}
