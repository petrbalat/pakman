package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Odehrání celé hry čistým voláním `step` v cyklu: kritérium „hotovo“ fáze 1 a determinismus. */
class GameSimulationTest {

    private val script = listOf(
        Direction.LEFT, Direction.UP, Direction.LEFT, Direction.DOWN,
        Direction.RIGHT, Direction.UP, Direction.RIGHT, Direction.DOWN,
    )

    /** Skriptovaný vstup: každých 40 ticků další směr ze seznamu. */
    private val input = { i: Int -> script[(i / 40) % script.size] }

    @Test
    fun `tisic ticku klasicke hry`() {
        var state = GameLogic.initial(seed = 42)
        val maze = state.maze
        val initial = state
        var scoreFromEvents = 0

        repeat(1000) { i ->
            val result: StepResult = GameLogic.step(state, input(i))
            state = result.state
            scoreFromEvents += result.events.sumOf {
                when (it) {
                    is GameEvent.PelletEaten -> Rules.PELLET_SCORE
                    is GameEvent.PowerPelletEaten -> Rules.POWER_PELLET_SCORE
                    is GameEvent.GhostEaten -> it.points
                    else -> 0
                }
            }

            assertTrue(maze.canPacmanEnter(state.pacman.mover.pos), "Pac-Man v neprůchozí dlaždici v ticku $i")
            state.ghosts.forEach {
                assertTrue(maze.canGhostEnter(it.mover.pos), "duch ${it.id} ve zdi v ticku $i")
            }
        }

        // Hra mohla skončit dřív, jen když Pac-Man přišel o všechny životy.
        assertTrue(state.tick == 1000L || state.isGameOver, "tick ${state.tick}, status ${state.status}")
        assertTrue(state.score > 0)
        // Tečky po smrti zůstávají snědené a za 1000 ticků se level nevyčistí.
        assertEquals(1, state.level)
        assertEquals(scoreFromEvents, state.score)
        val pelletsEaten = initial.pellets.size - state.pellets.size
        val powerEaten = initial.powerPellets.size - state.powerPellets.size
        assertTrue(state.score >= Rules.PELLET_SCORE * pelletsEaten + Rules.POWER_PELLET_SCORE * powerEaten)
    }

    @Test
    fun `stejny seed a vstupy davaji stejny stav`() {
        val a = GameLogic.initial(seed = 7).steps(1000, input)
        val b = GameLogic.initial(seed = 7).steps(1000, input)
        assertEquals(a, b)
    }

    @Test
    fun `bez power pelletu pohyb duchu na seedu nezavisi`() {
        // Náhodu spotřebovává jen frightened; Scatter a Chase jsou čistě deterministické.
        // Bez vstupu Pac-Man jen dojede doleva ke zdi a power pelletu se ani nedotkne.
        val a = GameLogic.initial(seed = 1).steps(600)
        val b = GameLogic.initial(seed = 2).steps(600)
        assertEquals(GameLogic.initial(seed = 1).powerPellets, a.powerPellets) // žádný power pellet nebyl snědený
        assertEquals(a.ghosts, b.ghosts)
        assertEquals(a.pacman, b.pacman) // Pac-Man závisí jen na vstupu, ne na náhodě
    }

    @Test
    fun `dvacet tisic ticku se stejnym seedem dava stejny stav i udalosti`() {
        // Vstup je čistá funkce indexu ticku (hash přes Rng), takže oba běhy dostanou totéž.
        val noisyInput = { i: Int ->
            val (value, _) = Rng(i.toLong()).nextInt(Direction.entries.size + 1)
            Direction.entries.getOrNull(value)
        }
        val a = GameLogic.initial(seed = 99).play(20_000, noisyInput)
        val b = GameLogic.initial(seed = 99).play(20_000, noisyInput)

        assertEquals(a.state, b.state)
        assertEquals(a.events, b.events)
        assertTrue(a.events.any { it is GameEvent.PacmanDied }, "za 20 000 ticků měl Pac-Man aspoň jednou zemřít")
    }
}
