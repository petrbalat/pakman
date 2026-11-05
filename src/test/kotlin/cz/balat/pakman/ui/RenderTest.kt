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
        assertEquals(Offset(3f, 2f), Mover(Pos(3, 2), Direction.RIGHT).tileOffset(8))
    }

    @Test
    fun `v pulce presunu je posun o pul dlazdice ve smeru pohybu`() {
        assertEquals(Offset(3.5f, 2f), Mover(Pos(3, 2), Direction.RIGHT, progress = 4).tileOffset(8))
        assertEquals(Offset(3f, 2.5f), Mover(Pos(3, 2), Direction.DOWN, progress = 4).tileOffset(8))
        assertEquals(Offset(2.5f, 2f), Mover(Pos(3, 2), Direction.LEFT, progress = 4).tileOffset(8))
        assertEquals(Offset(3f, 1.5f), Mover(Pos(3, 2), Direction.UP, progress = 4).tileOffset(8))
    }

    @Test
    fun `otocka zpet polohu nezmeni`() {
        // reverse prohodí výchozí a cílovou dlaždici a zrcadlí progress => vykreslená poloha je stejná.
        val maze = mazeOf("#####", "#P..#", "#####")
        val before = Mover(Pos(2, 1), Direction.RIGHT, progress = 3)

        assertEquals(before.tileOffset(8), before.reverse(maze, 8).tileOffset(8))
    }
}
