package cz.balat.pakman.core

/** Výsledek jednoho ticku: nový stav a události, které během něj nastaly. */
data class StepResult(val state: GameState, val events: List<GameEvent>)

/**
 * Čistá herní logika: z jednoho stavu a vstupu spočítá další stav a události.
 *
 * Záměrně neví nic o čase, coroutines ani UI. Čas je jen počet ticků ve [GameState] a náhoda
 * seedovaný [Rng] ve stavu, takže stejný kód běží v reálném tempu, zrychleně i v testu a stejný
 * seed s ostatními vstupy dává vždy stejný výsledek. Žádné `delay`, `Random.Default` ani
 * systémový čas — o tom, *kdy* se `step` zavolá, rozhoduje až smyčka ve fázi 2.
 */
object GameLogic {

    /** Počáteční stav hry na bludišti [maze]; [seed] určuje veškerou náhodu. */
    fun initial(seed: Long, maze: Maze = Maze.classic()): GameState = GameState(
        maze = maze,
        tick = 0,
        pacman = Pacman(Mover(maze.pacmanStart, Direction.LEFT), Direction.LEFT),
        ghosts = GhostId.entries.zip(maze.ghostStarts) { id, pos -> Ghost(id, Mover(pos, Direction.UP)) },
        pellets = maze.pellets,
        powerPellets = maze.powerPellets,
        score = 0,
        lives = Rules.START_LIVES,
        level = 1,
        status = GameStatus.PLAYING,
        rng = Rng(seed),
    )

    /**
     * Jeden tick hry: pohyb Pac-Mana, jedení teček, pohyb duchů, kontrola konce levelu.
     * [input] je požadovaný směr, `null` = nic nestisknuto. Po konci hry vrací stav beze změny.
     * Detailní popis pravidel je v [doc/core.md](doc/core.md), sekce 4 „Průběh jednoho ticku“.
     */
    fun step(state: GameState, input: Direction?): StepResult {
        if (state.isGameOver) return StepResult(state, emptyList())
        val maze = state.maze
        val events = mutableListOf<GameEvent>()

        val pacman = state.pacman.move(maze, input)

        // Jí se jen na středu dlaždice, takže otočka mezi dlaždicemi nic „nesní“.
        var pellets = state.pellets
        var powerPellets = state.powerPellets
        var score = state.score
        val pos = pacman.mover.pos
        if (pacman.mover.progress == 0) {
            if (pos in pellets) {
                pellets -= pos
                score += Rules.PELLET_SCORE
                events += GameEvent.PelletEaten(pos)
            } else if (pos in powerPellets) {
                powerPellets -= pos
                score += Rules.POWER_PELLET_SCORE
                events += GameEvent.PowerPelletEaten(pos)
            }
        }

        // Generátor se protahuje mezi duchy v pevném pořadí => výsledek je deterministický.
        var rng = state.rng
        val ghosts = state.ghosts.map { ghost ->
            val (moved, nextRng) = ghost.move(maze, rng)
            rng = nextRng
            moved
        }

        val cleared = pellets.isEmpty() && powerPellets.isEmpty()
        if (cleared) events += GameEvent.LevelCleared

        val next = state.copy(
            tick = state.tick + 1,
            pacman = pacman,
            ghosts = ghosts,
            pellets = pellets,
            powerPellets = powerPellets,
            score = score,
            status = if (cleared) GameStatus.CLEARED else GameStatus.PLAYING,
            rng = rng,
        )
        return StepResult(next, events)
    }
}
