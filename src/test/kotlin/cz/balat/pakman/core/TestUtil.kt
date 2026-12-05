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
