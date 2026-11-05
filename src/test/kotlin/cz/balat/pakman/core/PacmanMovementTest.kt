package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Testy pohybu Pac-Mana: rychlost v ticích, zdi, buffer směru, otočka, dveře, tunel. */
class PacmanMovementTest {

    private val corridor = stateOf(
        "#######",
        "#P....#",
        "#######",
    )

    @Test
    fun `po osmi ticich se posune o dlazdici`() {
        val after7 = corridor.steps(7, hold(Direction.RIGHT))
        assertEquals(Pos(1, 1), after7.pacman.mover.pos)
        assertEquals(7, after7.pacman.mover.progress)

        val after8 = corridor.steps(8, hold(Direction.RIGHT))
        assertEquals(Pos(2, 1), after8.pacman.mover.pos)
        assertEquals(0, after8.pacman.mover.progress)
    }

    @Test
    fun `pred zdi stoji ale cas bezi`() {
        val state = corridor.steps(20, hold(Direction.UP))
        assertEquals(Pos(1, 1), state.pacman.mover.pos)
        assertEquals(0, state.pacman.mover.progress)
        assertEquals(20, state.tick)
    }

    @Test
    fun `zadany smer se uplatni az na krizovatce`() {
        val turn = stateOf(
            "#####",
            "#P..#",
            "###.#",
            "###.#",
            "#####",
        )
        // Nejdřív doprava, pak se celou dobu drží DOLŮ; zatočí se až tam, kde to jde (na x = 3).
        val input = { i: Int -> if (i == 0) Direction.RIGHT else Direction.DOWN }

        val atJunction = turn.steps(16, input)
        assertEquals(Pos(3, 1), atJunction.pacman.mover.pos)

        val afterTurn = turn.steps(24, input)
        assertEquals(Pos(3, 2), afterTurn.pacman.mover.pos)
        assertEquals(Direction.DOWN, afterTurn.pacman.mover.dir)
    }

    @Test
    fun `bez vstupu drzi posledni smer`() {
        val state = corridor.steps(16) { i -> if (i == 0) Direction.RIGHT else null }
        assertEquals(Pos(3, 1), state.pacman.mover.pos)
    }

    @Test
    fun `otocka uprostred dlazdice se vraci a nic nesnedi`() {
        val input = { i: Int -> if (i < 4) Direction.RIGHT else Direction.LEFT }

        val midway = corridor.steps(4, input)
        assertEquals(4, midway.pacman.mover.progress)

        val result = corridor.play(8, input)
        assertEquals(Pos(1, 1), result.state.pacman.mover.pos)
        assertEquals(Direction.LEFT, result.state.pacman.mover.dir)
        assertEquals(0, result.state.pacman.mover.progress)
        assertEquals(0, result.state.score)
        assertTrue(result.events.isEmpty())
    }

    @Test
    fun `dvere domecku pacman neprojde`() {
        val state = stateOf(
            "#####",
            "#P-.#",
            "#####",
            "#####",
        ).steps(30, hold(Direction.RIGHT))
        assertEquals(Pos(1, 1), state.pacman.mover.pos)
    }

    private val tunnel = stateOf(
        "######",
        " P    ",
        "######",
        "#.####", // nedosažitelná tečka, aby hra neskončila snědením všeho
        "######",
    )

    @Test
    fun `tunel zaloma doleva`() {
        assertEquals(Pos(0, 1), tunnel.steps(8, hold(Direction.LEFT)).pacman.mover.pos)
        assertEquals(Pos(5, 1), tunnel.steps(16, hold(Direction.LEFT)).pacman.mover.pos)
    }

    @Test
    fun `tunel zaloma doprava`() {
        assertEquals(Pos(5, 1), tunnel.steps(32, hold(Direction.RIGHT)).pacman.mover.pos)
        assertEquals(Pos(0, 1), tunnel.steps(40, hold(Direction.RIGHT)).pacman.mover.pos)
    }
}
