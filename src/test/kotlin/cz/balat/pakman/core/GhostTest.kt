package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Testy pohybu duchů: rychlost, slepá ulička, dveře domečku a náhodná procházka vystrašeného ducha. */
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

    // Domeček: dveře na (2, 2), východ nad nimi na (2, 1); Pac-Man je v oddělené místnosti dole.
    private val house = stateOf(
        "#####",
        "#...#",
        "##-##",
        "#.G.#",
        "#####",
        "#P#.#",
        "#####",
    )

    @Test
    fun `vychazejici duch projde dvermi a stane se aktivnim`() {
        assertEquals(GhostPhase.IN_HOUSE, house.ghosts.single().phase)

        val atDoor = house.steps(9).ghosts.single()
        assertEquals(Pos(2, 2), atDoor.mover.pos)
        assertEquals(GhostPhase.LEAVING, atDoor.phase)

        val out = house.steps(18).ghosts.single()
        assertEquals(Pos(2, 1), out.mover.pos)
        assertEquals(GhostPhase.ACTIVE, out.phase)
    }

    @Test
    fun `aktivni duch dvermi domecku neprojde`() {
        var state = house.steps(18)
        repeat(2000) {
            state = GameLogic.step(state, null).state
            val ghost = state.ghosts.single()
            assertTrue(!state.maze.isDoor(ghost.mover.pos), "aktivní duch na dveřích v ticku ${state.tick}")
            assertEquals(1, ghost.mover.pos.y, "duch se vrátil do domečku v ticku ${state.tick}")
        }
    }

    // Vystrašený duch v místnosti 3 × 3 bloudí náhodně; Pac-Man je mimo, ať nevzniká kolize.
    private val room = stateOf(
        "#####",
        "#G..#",
        "#...#",
        "#...#",
        "#####",
        "#P#.#",
        "#####",
    ).frightened(ticks = 100_000)

    @Test
    fun `vystraseny duch bloudi bez zdi a bez otaceni`() {
        var state = room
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

    @Test
    fun `nahodna prochazka vystraseneho ducha zavisi na seedu`() {
        val a = room.copy(rng = Rng(1)).steps(500)
        val b = room.copy(rng = Rng(2)).steps(500)
        assertNotEquals(a.ghosts, b.ghosts)
    }
}
