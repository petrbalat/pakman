package cz.balat.pakman.core

/** Stav běhu hry. */
enum class GameStatus {
    /** Hra běží. */
    PLAYING,

    /** Snědeny všechny tečky (ve fázi 1 to znamená konec hry). */
    CLEARED,

    /** Došly životy (zatím se nepoužívá, přibude ve fázi 4). */
    GAME_OVER,
}

/**
 * Kompletní, neměnný stav hry. Čas je [tick] uvnitř stavu, náhoda je [rng] uvnitř stavu —
 * proto stejný seed a stejné vstupy dávají vždy stejný výsledek a stav jde porovnávat přes `==`.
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
) {
    /** Hra už nepokračuje (splněno nebo prohráno). */
    val isGameOver: Boolean
        get() = status != GameStatus.PLAYING
}
