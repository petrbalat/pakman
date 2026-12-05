package cz.balat.pakman.ui

import androidx.compose.ui.geometry.Offset
import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.Mover
import cz.balat.pakman.core.Pos
import cz.balat.pakman.core.mazeOf
import kotlin.test.Test
import kotlin.test.assertEquals

/** Testy interpolace pozic mezi dlaždicemi. */
class RenderTest {

    @Test
    fun `na stredu dlazdice je offset presne dlazdice`() {
        assertEquals(Offset(3f, 2f), Mover(Pos(3, 2), Direction.RIGHT, 8).tileOffset())
    }

    @Test
    fun `v pulce presunu je posun o pul dlazdice ve smeru pohybu`() {
        assertEquals(Offset(3.5f, 2f), Mover(Pos(3, 2), Direction.RIGHT, 8, progress = 4).tileOffset())
        assertEquals(Offset(3f, 2.5f), Mover(Pos(3, 2), Direction.DOWN, 8, progress = 4).tileOffset())
        assertEquals(Offset(2.5f, 2f), Mover(Pos(3, 2), Direction.LEFT, 8, progress = 4).tileOffset())
        assertEquals(Offset(3f, 1.5f), Mover(Pos(3, 2), Direction.UP, 8, progress = 4).tileOffset())
    }

    @Test
    fun `interpolace respektuje rychlost entity`() {
        // Vystrašený duch (16 ticků na dlaždici) po 4 ticích ujel jen čtvrtinu dlaždice.
        assertEquals(Offset(3.25f, 2f), Mover(Pos(3, 2), Direction.RIGHT, 16, progress = 4).tileOffset())
    }

    @Test
    fun `otocka zpet polohu nezmeni`() {
        // reverse prohodí výchozí a cílovou dlaždici a zrcadlí progress => vykreslená poloha je stejná.
        val maze = mazeOf("#####", "#P..#", "#####")
        val before = Mover(Pos(2, 1), Direction.RIGHT, 8, progress = 3)

        assertEquals(before.tileOffset(), before.reverse(maze).tileOffset())
    }
}
