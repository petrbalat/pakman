package cz.balat.pakman.core

/** Stav běhu hry. */
enum class GameStatus {
    /** Hra běží. */
    PLAYING,

    /** Došly životy. */
    GAME_OVER,
}

/**
 * Kompletní, neměnný stav hry. Čas je [tick] uvnitř stavu, náhoda je [rng] uvnitř stavu —
 * proto stejný seed a stejné vstupy dávají vždy stejný výsledek a stav jde porovnávat přes `==`.
 *
 * Časovače duchů jsou také v ticích: [modeTicks] počítá ticky tabulky Scatter/Chase (během
 * frightened stojí), [frightenedTicks] zbývající ticky vystrašení a [ghostsEaten] kolik duchů
 * Pac-Man snědl od posledního power pelletu (určuje body 200/400/800/1600).
 */
data class GameState(
    val maze: Maze,
    val tick: Long,
    val pacman: Pacman,
    val ghosts: List<Ghost>,
    val pellets: Set<Pos>,
    val powerPellets: Set<Pos>,
    val score: Int,
    val lives: Int,
    val level: Int,
    val status: GameStatus,
    val rng: Rng,
    val modeTicks: Long = 0,
    val frightenedTicks: Int = 0,
    val ghostsEaten: Int = 0,
) {
    /** Aktuální režim duchů podle tabulky (platí mimo frightened). */
    val ghostMode: GhostMode
        get() = Rules.modeAt(modeTicks)

    /** Hra už nepokračuje (došly životy). */
    val isGameOver: Boolean
        get() = status == GameStatus.GAME_OVER
}
