package cz.balat.pakman.core

/** Co se během jednoho ticku stalo; slouží pro log, reward i efekty v UI. Další události přibudou ve fázích 4–5. */
sealed interface GameEvent {

    /** Pac-Man snědl obyčejnou tečku na [pos]. */
    data class PelletEaten(val pos: Pos) : GameEvent

    /** Pac-Man snědl power pellet na [pos]. */
    data class PowerPelletEaten(val pos: Pos) : GameEvent

    /** Poslední tečka je snědená, level je splněn. */
    data object LevelCleared : GameEvent
}
