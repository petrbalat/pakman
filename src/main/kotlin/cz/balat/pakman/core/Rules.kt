package cz.balat.pakman.core

/** Konstanty herních pravidel; čas se všude měří v ticích, ne v sekundách. */
object Rules {
    /** Počet ticků za sekundu reálného času (používá až smyčka v `engine`). */
    const val TICKS_PER_SECOND = 60

    const val SPEED: Double = 1.0

    /** Za kolik ticků ujede Pac-Man jednu dlaždici (7,5 dlaždice/s). */
    const val PACMAN_TICKS_PER_TILE = 8

    /** Za kolik ticků ujede duch jednu dlaždici. */
    const val GHOST_TICKS_PER_TILE = 9

    /** Body za obyčejnou tečku. */
    const val PELLET_SCORE = 10

    /** Body za power pellet. */
    const val POWER_PELLET_SCORE = 50

    /** Počet životů na začátku hry. */
    const val START_LIVES = 3
}
