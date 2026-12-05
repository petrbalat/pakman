package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Testy levelů: přechod po vyčištění bludiště, zrychlování a zkracování frightened. */
class LevelTest {

    private val tiny = stateOf(
        "#####",
        "#P.o#",
        "#####",
    )

    @Test
    fun `vycisteni bludiste zacne druhy level se vsim jako na zacatku`() {
        (val state, val events) = tiny.play(16, hold(Direction.RIGHT))

        assertEquals(GameEvent.LevelCleared, events.last())
        assertEquals(2, state.level)
        assertEquals(tiny.maze.pellets, state.pellets)
        assertEquals(tiny.maze.powerPellets, state.powerPellets)
        assertEquals(tiny.pacman.mover.pos, state.pacman.mover.pos)
        assertEquals(0, state.pacman.mover.progress)
        assertEquals(0, state.modeTicks)
        assertEquals(0, state.frightenedTicks)
        assertEquals(Rules.START_LIVES, state.lives)
        assertFalse(state.isGameOver)
    }

    @Test
    fun `vycisteni ma prednost pred kolizi ve stejnem ticku`() {
        // Pac-Man stojí na poslední tečce a duch je na stejné dlaždici: level se vyčistí, nikdo nezemře.
        val base = stateOf("#PG.#", "#####", "#.###")
        val state = base.copy(
            pellets = setOf(Pos(1, 0)),
            ghosts = base.ghosts.map { it.copy(phase = GhostPhase.ACTIVE, mover = it.mover.copy(pos = Pos(1, 0))) },
        )
        val [after, events] = GameLogic.step(state, null)

        assertEquals(listOf(GameEvent.PelletEaten(Pos(1, 0)), GameEvent.LevelCleared), events)
        assertEquals(2, after.level)
        assertEquals(Rules.START_LIVES, after.lives)
    }

    @Test
    fun `rychlosti rostou s levelem az na minimum`() {
        assertEquals(listOf(8, 7, 6, 5, 5, 5), (1..6).map { Rules.pacmanTicksPerTile(it) })
        assertEquals(listOf(9, 8, 7, 6, 5, 5), (1..6).map { Rules.ghostTicksPerTile(it) })
    }

    @Test
    fun `frightened se s levelem zkracuje az na vterinu`() {
        assertEquals(listOf(360, 300, 240, 180, 120, 60, 60), (1..7).map { Rules.frightenedTicks(it) })
    }

    @Test
    fun `body za duchy se zdvojnasobuji do 1600 a dal se nezvysuji`() {
        assertEquals(listOf(200, 400, 800, 1600, 1600), (0..4).map { Rules.ghostScore(it) })
    }

    @Test
    fun `ve druhem levelu ujede pacman dlazdici za sedm ticku`() {
        val level2 = tiny.steps(16, hold(Direction.RIGHT))

        assertEquals(7, level2.steps(1, hold(Direction.RIGHT)).pacman.mover.ticksPerTile)
        assertEquals(Pos(1, 1), level2.steps(6, hold(Direction.RIGHT)).pacman.mover.pos)
        assertEquals(Pos(2, 1), level2.steps(7, hold(Direction.RIGHT)).pacman.mover.pos)
    }

    @Test
    fun `ve druhem levelu je frightened kratsi`() {
        val level2 = stateOf("#Po.#", "#####", "#.###").copy(level = 2)
        // Pac-Man ve 2. levelu ujede dlaždici za 7 ticků a power pellet je hned vedle.
        assertEquals(Rules.frightenedTicks(2), level2.steps(7, hold(Direction.RIGHT)).frightenedTicks)
        assertEquals(300, Rules.frightenedTicks(2))
    }
}
