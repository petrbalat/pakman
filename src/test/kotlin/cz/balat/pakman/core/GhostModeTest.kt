package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Testy režimů duchů: tabulka Scatter/Chase v ticích, otočky, frightened po power pelletu a rychlosti. */
class GhostModeTest {

    @Test
    fun `tabulka rezimu prepina v presnych tickach`() {
        // Hranice úseků: 420, 1620, 2040, 3240, 3540, 4740, 5040 (kumulativně).
        val expected = listOf(
            0L to GhostMode.SCATTER, 419L to GhostMode.SCATTER,
            420L to GhostMode.CHASE, 1619L to GhostMode.CHASE,
            1620L to GhostMode.SCATTER, 2039L to GhostMode.SCATTER,
            2040L to GhostMode.CHASE, 3239L to GhostMode.CHASE,
            3240L to GhostMode.SCATTER, 3539L to GhostMode.SCATTER,
            3540L to GhostMode.CHASE, 4739L to GhostMode.CHASE,
            4740L to GhostMode.SCATTER, 5039L to GhostMode.SCATTER,
            5040L to GhostMode.CHASE, 1_000_000_000L to GhostMode.CHASE,
        )
        for ((ticks, mode) in expected) assertEquals(mode, Rules.modeAt(ticks), "modeTicks = $ticks")
    }

    // Dlouhá chodba: duch začíná vlevo a ve Scatteru míří do pravého horního rohu, tedy doprava.
    // Pac-Man je zaparkovaný mimo; tečky v chodbě jsou pro něj nedosažitelné.
    private val longCorridor = stateOf(
        "#".repeat(61),
        "#G" + ".".repeat(58) + "#",
        "#".repeat(61),
        "#P" + "#".repeat(59),
    ).withParkedPacman()

    @Test
    fun `pri zmene rezimu se duch otoci`() {
        val before = longCorridor.steps(419)
        assertEquals(GhostMode.SCATTER, before.ghostMode)
        assertEquals(Direction.RIGHT, before.ghost(GhostId.CHASER).mover.dir)

        val after = longCorridor.steps(420)
        assertEquals(GhostMode.CHASE, after.ghostMode)
        assertEquals(Direction.LEFT, after.ghost(GhostId.CHASER).mover.dir)
    }

    // Pac-Man jí power pellet po 8 ticích; duch je v tu chvíli uprostřed dlaždice.
    private val powerRun = stateOf(
        "#".repeat(18),
        "#Po" + ".".repeat(9) + "G" + "....#",
        "#".repeat(18),
        "#.#" + "#".repeat(15), // nedosažitelná tečka drží level naživu
    )

    @Test
    fun `power pellet vystrasi duchy a otoci je`() {
        val before = powerRun.steps(7, hold(Direction.RIGHT))
        assertEquals(0, before.frightenedTicks)
        assertEquals(Direction.RIGHT, before.ghost(GhostId.CHASER).mover.dir)

        val after = powerRun.steps(8, hold(Direction.RIGHT))
        assertEquals(Rules.frightenedTicks(1), after.frightenedTicks)
        assertTrue(after.ghosts.all { it.frightened })
        assertEquals(Direction.LEFT, after.ghost(GhostId.CHASER).mover.dir)
    }

    // Duch je v oddělené chodbě, takže ho Pac-Man nepotká a jeho smrt/snědení nemění časovače.
    private val separated = stateOf(
        "#".repeat(10),
        "#Po......#",
        "#".repeat(10),
        "#G.......#",
        "#".repeat(10),
    )

    @Test
    fun `po vystrasenem se vraci stav a tabulka rezimu pokracuje tam kde stala`() {
        val eaten = separated.steps(8, hold(Direction.RIGHT))
        assertEquals(8, eaten.modeTicks)

        // Po 360 ticích frightened končí a tabulka za tu dobu neposunula ani o tick.
        val back = eaten.steps(360)
        assertEquals(0, back.frightenedTicks)
        assertTrue(back.ghosts.none { it.frightened })
        assertEquals(8, back.modeTicks)

        assertEquals(9, back.steps(1).modeTicks)
    }

    @Test
    fun `vystraseny duch i duch v tunelu jdou pomalu`() {
        val corridor = stateOf(
            "#############",
            "#G..........#",
            "#############",
            "#P#.#########",
        )
        val frightened = corridor.withParkedPacman().frightened()
        assertEquals(Pos(1, 1), frightened.steps(15).ghost(GhostId.CHASER).mover.pos)
        assertEquals(Pos(2, 1), frightened.steps(16).ghost(GhostId.CHASER).mover.pos)
        assertEquals(16, frightened.steps(16).ghost(GhostId.CHASER).mover.ticksPerTile)
    }

    @Test
    fun `v tunelu duch zpomaluje i bez vystraseni`() {
        val tunnel = stateOf(
            "######",
            " G    ",
            "######",
            "#P#.##",
            "######",
        ).withParkedPacman()
        val fast = stateOf("#######", "#G....#", "#######", "#P#.###", "#######").withParkedPacman()

        assertEquals(Pos(1, 1), tunnel.steps(15).ghost(GhostId.CHASER).mover.pos)
        assertEquals(Pos(2, 1), tunnel.steps(16).ghost(GhostId.CHASER).mover.pos)
        // Mimo tunel stejná cesta zabere jen 9 ticků.
        assertEquals(Pos(2, 1), fast.steps(9).ghost(GhostId.CHASER).mover.pos)
    }
}
