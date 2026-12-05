package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Testy domečku duchů na klasickém bludišti: vypouštění v tickách, odchod ven, zákaz návratu. */
class GhostHouseTest {

    // Pac-Man je zaparkovaný ve zdi, takže žádná kolize nezmění časování duchů.
    private val start = GameLogic.initial(seed = 1).withParkedPacman()

    @Test
    fun `klasicke bludiste ma vychod nad dvermi a tunel`() {
        val maze = start.maze
        assertEquals(Pos(13, 11), maze.houseExit)
        assertTrue(Pos(0, 14) in maze.tunnel && Pos(5, 14) in maze.tunnel)
        assertTrue(Pos(22, 14) in maze.tunnel && Pos(27, 14) in maze.tunnel)
        assertTrue(Pos(6, 14) !in maze.tunnel && Pos(21, 14) !in maze.tunnel)
        assertEquals(12, maze.tunnel.size)
    }

    @Test
    fun `duchove vychazeji po sto dvaceti tickach`() {
        GhostId.entries.forEachIndexed { index, id ->
            val release = index * Rules.GHOST_RELEASE_INTERVAL
            assertEquals(GhostPhase.IN_HOUSE, start.steps(release).ghost(id).phase, "$id před vypuštěním")
            assertNotEquals(GhostPhase.IN_HOUSE, start.steps(release + 1).ghost(id).phase, "$id po vypuštění")
        }
    }

    @Test
    fun `vsichni ctyri duchove se dostanou ven`() {
        val state = start.steps(1000)
        assertTrue(state.ghosts.all { it.phase == GhostPhase.ACTIVE }, "fáze: ${state.ghosts.map { it.phase }}")
    }

    @Test
    fun `z kazde startovni pozice duch dojde na vychod`() {
        for (id in GhostId.entries) {
            var state = start.copy(ghosts = start.ghosts.map { it.copy(releaseTick = if (it.id == id) 0 else 1_000_000) })
            var ticks = 0
            while (state.ghost(id).phase != GhostPhase.ACTIVE && ticks < 300) {
                state = GameLogic.step(state, null).state
                ticks++
            }
            assertEquals(GhostPhase.ACTIVE, state.ghost(id).phase, "$id nevyšel do 300 ticků")
            assertEquals(start.maze.houseExit, state.ghost(id).mover.pos)
        }
    }

    @Test
    fun `aktivni duch se nikdy nevrati do domecku ani na dvere`() {
        var state = start
        repeat(5000) {
            state = GameLogic.step(state, null).state
            for (ghost in state.ghosts.filter { it.phase == GhostPhase.ACTIVE }) {
                val pos = ghost.mover.pos
                assertTrue(state.maze.canGhostEnter(pos), "duch ${ghost.id} ve zdi na $pos v ticku ${state.tick}")
                assertTrue(!state.maze.isDoor(pos), "duch ${ghost.id} na dveřích v ticku ${state.tick}")
            }
        }
        assertTrue(state.ghosts.all { it.phase == GhostPhase.ACTIVE })
    }

    @Test
    fun `snedeny duch se objevi doma a po tri vterinach vyjde`() {
        // Vystrašený aktivní duch stojí na stejné dlaždici jako Pac-Man => hned ho snědí.
        val chaser = start.ghost(GhostId.CHASER)
        val pacmanPos = Pos(13, 23)
        val state = start.copy(
            pacman = Pacman(Mover(pacmanPos, Direction.UP, 8), Direction.UP),
            ghosts = start.ghosts.map {
                if (it.id == GhostId.CHASER) {
                    it.copy(mover = it.mover.copy(pos = pacmanPos), phase = GhostPhase.ACTIVE, frightened = true)
                } else {
                    it.copy(releaseTick = 1_000_000)
                }
            },
            frightenedTicks = 100,
        )
        val (afterEaten, events) = GameLogic.step(state, null)

        assertEquals(listOf<GameEvent>(GameEvent.GhostEaten(GhostId.CHASER, 200)), events)
        val eaten = afterEaten.ghost(GhostId.CHASER)
        assertEquals(GhostPhase.IN_HOUSE, eaten.phase)
        assertEquals(chaser.home, eaten.mover.pos)
        assertEquals(0, eaten.mover.progress)
        assertTrue(!eaten.frightened)
        assertEquals(afterEaten.tick + Rules.EATEN_GHOST_HOME_TICKS, eaten.releaseTick)

        // Do vypuštění stojí, pak vyjde.
        val almost = afterEaten.steps(Rules.EATEN_GHOST_HOME_TICKS)
        assertEquals(GhostPhase.IN_HOUSE, almost.ghost(GhostId.CHASER).phase)
        assertEquals(GhostPhase.LEAVING, almost.steps(1).ghost(GhostId.CHASER).phase)
    }
}
