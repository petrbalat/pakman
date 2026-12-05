package cz.balat.pakman.core

import kotlin.math.max

/** Konstanty a funkce herních pravidel; čas se všude měří v ticích, ne v sekundách. */
object Rules {
    /** Počet ticků za sekundu reálného času (používá až smyčka v `engine`). */
    const val TICKS_PER_SECOND = 60

    const val SPEED: Double = 1.0

    /** Za kolik ticků ujede duch jednu dlaždici, když je vystrašený nebo v tunelu (nezávisle na levelu). */
    const val GHOST_SLOW_TICKS_PER_TILE = 16

    /** Nejmenší počet ticků na dlaždici, na který rychlost s levelem klesne. */
    const val MIN_TICKS_PER_TILE = 5

    /** Body za obyčejnou tečku. */
    const val PELLET_SCORE = 10

    /** Body za power pellet. */
    const val POWER_PELLET_SCORE = 50

    /** Počet životů na začátku hry. */
    const val START_LIVES = 3

    /** Rozestup vypouštění duchů z domečku: duch s indexem `i` vyjde `i * 120` ticků po začátku života. */
    const val GHOST_RELEASE_INTERVAL = 120

    /** Jak dlouho (v ticích) snědený duch čeká v domečku, než znovu vyjde. */
    const val EATEN_GHOST_HOME_TICKS = 180

    /** O kolik dlaždic před Pac-Manem míří AMBUSHER. */
    const val AMBUSH_AHEAD = 4

    /** O kolik dlaždic před Pac-Manem leží střed vektoru FLANKERA. */
    const val FLANK_AHEAD = 2

    /** Vzdálenost (v dlaždicích), blíž než které se WANDERER stydí a utíká do svého rohu. */
    const val WANDERER_SHY_DISTANCE = 8

    /** Délky fází Scatter, Chase, Scatter, … v ticích (7 s / 20 s / 7 s / 20 s / 5 s / 20 s / 5 s); pak Chase napořád. */
    private val MODE_SCHEDULE = listOf(420, 1200, 420, 1200, 300, 1200, 300)

    /** Počet ticků na dlaždici pro Pac-Mana v [level]: 8, každý další level o 1 méně, nejméně 5. */
    fun pacmanTicksPerTile(level: Int): Int = max(MIN_TICKS_PER_TILE, 8 - (level - 1))

    /** Počet ticků na dlaždici pro ducha v [level]: 9, každý další level o 1 méně, nejméně 5. */
    fun ghostTicksPerTile(level: Int): Int = max(MIN_TICKS_PER_TILE, 9 - (level - 1))

    /** Jak dlouho jsou duchové vystrašení po power pelletu: 6 s, každý level o 1 s méně, nejméně 1 s. */
    fun frightenedTicks(level: Int): Int = max(60, 360 - 60 * (level - 1))

    /** Režim duchů po [modeTicks] ticích bez frightened (sudý úsek tabulky = Scatter, lichý = Chase, po tabulce Chase). */
    fun modeAt(modeTicks: Long): GhostMode {
        var remaining = modeTicks
        for ((index, length) in MODE_SCHEDULE.withIndex()) {
            if (remaining < length) return if (index % 2 == 0) GhostMode.SCATTER else GhostMode.CHASE
            remaining -= length
        }
        return GhostMode.CHASE
    }

    /** Body za ducha snědeného jako [eatenBefore]. v řadě během jednoho power pelletu: 200, 400, 800, 1600. */
    fun ghostScore(eatenBefore: Int): Int = 200 shl eatenBefore.coerceIn(0, 3)
}
