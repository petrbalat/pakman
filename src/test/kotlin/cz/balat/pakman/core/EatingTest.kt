package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Testy jedení teček, skóre a konce levelu. */
class EatingTest {

    @Test
    fun `tecka da 10 bodu a zmizi`() {
        val start: GameState = stateOf(
            "#######",
            "#P..#.#", // tečka za zdí je nedosažitelná, hra tedy běží dál
            "#######",
        )
        (val state: GameState, val events: List<GameEvent>) = start.play(8, hold(Direction.RIGHT))
        assertEquals(10, state.score)
        assertEquals(listOf<GameEvent>(GameEvent.PelletEaten(Pos(2, 1))), events)
        assertFalse(Pos(2, 1) in state.pellets)
    }

    @Test
    fun `snedena tecka se nepocita podruhe`() {
        val start = stateOf(
            "#######",
            "#P..#.#",
            "#######",
        )
        // Pac-Man po dvou tečkách narazí na zeď a stojí; na políčku bez tečky už nic nezíská.
        (val state, val events) = start.play(60, hold(Direction.RIGHT))
        assertEquals(20, state.score)
        assertEquals(2, events.size)
        assertFalse(state.isGameOver)
    }

    @Test
    fun `power pellet da 50 bodu`() {
        val start = stateOf(
            "#######",
            "#P.o#.#",
            "#######",
        )
        (val state, val events) = start.play(16, hold(Direction.RIGHT))
        assertEquals(60, state.score)
        assertEquals(
            listOf(GameEvent.PelletEaten(Pos(2, 1)), GameEvent.PowerPelletEaten(Pos(3, 1))),
            events,
        )
    }

    @Test
    fun `posledni tecka zacne dalsi level`() {
        val start = stateOf(
            "#####",
            "#P.o#",
            "#####",
        )
        (val state, val events) = start.play(16, hold(Direction.RIGHT))
        assertEquals(GameEvent.LevelCleared, events.last())
        assertFalse(state.isGameOver)
        assertEquals(GameStatus.PLAYING, state.status)
        assertEquals(2, state.level)
        assertEquals(60, state.score) // body se přenášejí do dalšího levelu
        assertEquals(start.maze.pellets, state.pellets)
        assertEquals(start.maze.powerPellets, state.powerPellets)
    }

    @Test
    fun `po konci hry se stav uz nemeni`() {
        val over = stateOf(
            "#####",
            "#P.o#",
            "#####",
        ).copy(status = GameStatus.GAME_OVER)

        (val state, val events) = GameLogic.step(over, Direction.LEFT)
        assertEquals(over, state)
        assertTrue(events.isEmpty())
    }
}
