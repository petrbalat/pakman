package cz.balat.pakman.core

/** Sestaví bludiště z řádků (zkratka pro testy). */
fun mazeOf(vararg rows: String): Maze = Maze(rows.toList())

/** Počáteční stav hry na malé testovací mapě. */
fun stateOf(vararg rows: String, seed: Long = 1L): GameState = GameLogic.initial(seed, mazeOf(*rows))

/**
 * Odehraje [ticks] ticků; vstup pro tick `i` (počítáno od 0 v rámci tohoto volání) dodá [input].
 * Vrací koncový stav a všechny události, které během toho nastaly.
 */
fun GameState.play(ticks: Int, input: (Int) -> Direction? = { null }): StepResult {
    var state: GameState = this
    val events = mutableListOf<GameEvent>()
    repeat(ticks) { i ->
        val result: StepResult = GameLogic.step(state, input(i))
        state = result.state
        events += result.events
    }
    return StepResult(state, events)
}

/** Odehraje [ticks] ticků a vrátí jen koncový stav. */
fun GameState.steps(ticks: Int, input: (Int) -> Direction? = { null }): GameState = play(ticks, input).state

/** Vstup, který pořád drží jeden směr. */
fun hold(direction: Direction): (Int) -> Direction? = { direction }

/** Duch s identitou [id]. */
fun GameState.ghost(id: GhostId): Ghost = ghosts.first { it.id == id }

/** Všichni duchové jsou vystrašení na [ticks] ticků (jako po power pelletu). */
fun GameState.frightened(ticks: Int = Rules.frightenedTicks(level)): GameState =
    copy(frightenedTicks = ticks, ghosts = ghosts.map { it.copy(frightened = true) })

/**
 * Pac-Man zaparkovaný na nedostupné dlaždici (0, 0) ve zdi: nic nesní, nikdo se s ním nesrazí,
 * ale duchové ho dál „vidí“ jako cíl. Hodí se pro testy chování duchů bez vlivu kolizí.
 */
fun GameState.withParkedPacman(): GameState =
    copy(pacman = Pacman(Mover(Pos(0, 0), Direction.UP, Rules.pacmanTicksPerTile(level)), Direction.UP))

/** Všichni duchové jsou venku z domečku (aktivní), bez čekání na vypuštění. */
fun GameState.withActiveGhosts(): GameState = copy(ghosts = ghosts.map { it.copy(phase = GhostPhase.ACTIVE) })
