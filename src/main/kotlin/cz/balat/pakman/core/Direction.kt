package cz.balat.pakman.core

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
