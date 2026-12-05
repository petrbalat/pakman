package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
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
        var eaten = 0

        repeat(1000) { i ->
            val result: StepResult = GameLogic.step(state, input(i))
            state = result.state
            eaten += result.events.count { it is GameEvent.PelletEaten || it is GameEvent.PowerPelletEaten }

            assertTrue(maze.canPacmanEnter(state.pacman.mover.pos), "Pac-Man v neprůchozí dlaždici v ticku $i")
            state.ghosts.forEach {
                assertTrue(maze.canGhostEnter(it.mover.pos), "duch ${it.id} ve zdi v ticku $i")
            }
        }

        assertEquals(1000, state.tick)
        assertTrue(state.score > 0)
        val pelletsEaten = initial.pellets.size - state.pellets.size
        val powerEaten = initial.powerPellets.size - state.powerPellets.size
        assertEquals(eaten, pelletsEaten + powerEaten)
        assertEquals(Rules.PELLET_SCORE * pelletsEaten + Rules.POWER_PELLET_SCORE * powerEaten, state.score)
    }

    @Test
    fun `stejny seed a vstupy davaji stejny stav`() {
        val a = GameLogic.initial(seed = 7).steps(1000, input)
        val b = GameLogic.initial(seed = 7).steps(1000, input)
        assertEquals(a, b)
    }

    @Test
    fun `jiny seed da jine pozice duchu`() {
        val a = GameLogic.initial(seed = 1).steps(1000, input)
        val b = GameLogic.initial(seed = 2).steps(1000, input)
        assertNotEquals(a.ghosts, b.ghosts)
        assertEquals(a.pacman, b.pacman) // Pac-Man závisí jen na vstupu, ne na náhodě
    }
}
