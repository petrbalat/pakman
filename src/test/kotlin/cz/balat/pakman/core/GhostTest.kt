package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Testy náhodné procházky duchů (fáze 1: bez AI a bez kolizí s Pac-Manem). */
class GhostTest {

    // Pac-Man je v oddělené místnosti a nedosažitelná tečka drží hru naživu.
    private val corridor = stateOf(
        "#######",
        "#G....#",
        "#######",
        "#P#.###",
        "#######",
    )

    private fun GameState.ghostMover() = ghosts.single().mover

    @Test
    fun `duch ujede dlazdici za devet ticku`() {
        assertEquals(Pos(1, 1), corridor.steps(8).ghostMover().pos)
        assertEquals(Pos(2, 1), corridor.steps(9).ghostMover().pos)
        assertEquals(Pos(3, 1), corridor.steps(18).ghostMover().pos)
    }

    @Test
    fun `ve slepe ulicce se duch otoci`() {
        val atEnd = corridor.steps(36).ghostMover()
        assertEquals(Pos(5, 1), atEnd.pos)
        assertEquals(Direction.RIGHT, atEnd.dir)

        val turned = corridor.steps(37).ghostMover()
        assertEquals(Direction.LEFT, turned.dir)
        assertEquals(1, turned.progress)
    }

    @Test
    fun `duch projde dvermi domecku`() {
        val state = stateOf(
            "#####",
            "#G-.#",
            "#####",
            "#P###",
            "#####",
        )
        assertEquals(Pos(2, 1), state.steps(9).ghostMover().pos)
        assertEquals(Pos(3, 1), state.steps(18).ghostMover().pos)
    }

    @Test
    fun `v mistnosti duch bloudi bez zdi a bez otaceni`() {
        var state = stateOf(
            "#####",
            "#G..#",
            "#...#",
            "#...#",
            "#####",
            "#P#.#",
            "#####",
        )
        val visited = mutableSetOf<Pos>()
        repeat(2000) {
            val before = state.ghostMover()
            state = GameLogic.step(state, null).state
            val after = state.ghostMover()
            assertTrue(!state.maze.isWall(after.pos), "duch ve zdi na ${after.pos}")
            // Rozhoduje se na středu dlaždice; v místnosti není slepá ulička, takže žádná otočka zpět.
            if (before.progress == 0) assertNotEquals(before.dir.opposite, after.dir)
            visited += after.pos
        }
        assertTrue(visited.size > 3, "duch prošel jen $visited")
    }
}
