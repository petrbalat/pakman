package cz.balat.pakman.core

/** Co se během jednoho ticku stalo; slouží pro log, reward i efekty v UI. */
sealed interface GameEvent {

    /** Pac-Man snědl obyčejnou tečku na [pos]. */
    data class PelletEaten(val pos: Pos) : GameEvent

    /** Pac-Man snědl power pellet na [pos]. */
    data class PowerPelletEaten(val pos: Pos) : GameEvent

    /** Pac-Man snědl vystrašeného ducha [id] a dostal za něj [points] bodů. */
    data class GhostEaten(val id: GhostId, val points: Int) : GameEvent

    /** Pac-Man se srazil s nevystrašeným duchem a přišel o život. */
    data object PacmanDied : GameEvent

    /** Poslední tečka je snědená, začíná další level. */
    data object LevelCleared : GameEvent

    /** Došly životy, hra skončila. */
    data object GameOver : GameEvent
}
