package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Testy cílových dlaždic duchů a volby směru na křižovatce (čisté funkce, bez kroků hry). */
class GhostAiTest {

    private val maze = Maze.classic() // 28 × 31

    private fun pacman(x: Int, y: Int, dir: Direction) = Pacman(Mover(Pos(x, y), dir, 8), dir)

    private fun ghost(id: GhostId, x: Int, y: Int) =
        Ghost(id, Mover(Pos(x, y), Direction.UP, 9), home = Pos(x, y), phase = GhostPhase.ACTIVE, releaseTick = 0)

    private fun target(ghost: Ghost, pacman: Pacman, chaser: Pos? = null, mode: GhostMode = GhostMode.CHASE) =
        GhostAi.target(ghost, pacman, chaser, mode, maze)

    @Test
    fun `chaser miri primo na pacmana`() {
        assertEquals(Pos(10, 5), target(ghost(GhostId.CHASER, 20, 20), pacman(10, 5, Direction.RIGHT)))
    }

    @Test
    fun `ambusher miri ctyri dlazdice pred pacmana`() {
        val ghost = ghost(GhostId.AMBUSHER, 20, 20)
        assertEquals(Pos(14, 5), target(ghost, pacman(10, 5, Direction.RIGHT)))
        assertEquals(Pos(10, 1), target(ghost, pacman(10, 5, Direction.UP)))
        assertEquals(Pos(6, 5), target(ghost, pacman(10, 5, Direction.LEFT)))
    }

    @Test
    fun `flanker miri na zrcadlovy obraz chasera kolem bodu pred pacmanem`() {
        val ghost = ghost(GhostId.FLANKER, 20, 20)
        // Pivot = (12, 5); vektor od chasera (8, 9) k pivotu je (4, -4), cíl leží o stejný vektor dál: (16, 1).
        assertEquals(Pos(16, 1), target(ghost, pacman(10, 5, Direction.RIGHT), chaser = Pos(8, 9)))
        // Bez chasera se jako druhý bod bere Pac-Man: pivot (12, 5) + (2, 0) = (14, 5).
        assertEquals(Pos(14, 5), target(ghost, pacman(10, 5, Direction.RIGHT)))
    }

    @Test
    fun `wanderer pronasleduje zdaleka a zblizka utika do rohu`() {
        val pacman = pacman(10, 5, Direction.RIGHT)
        assertEquals(Pos(10, 5), target(ghost(GhostId.WANDERER, 10, 20), pacman)) // vzdálenost 15
        assertEquals(Pos(10, 5), target(ghost(GhostId.WANDERER, 10, 13), pacman)) // přesně 8 = ještě pronásleduje
        assertEquals(Pos(0, 31), target(ghost(GhostId.WANDERER, 10, 12), pacman)) // vzdálenost 7 = roh
    }

    @Test
    fun `ve scatteru miri kazdy duch do sveho rohu`() {
        val pacman = pacman(10, 5, Direction.RIGHT)
        fun corner(id: GhostId) = target(ghost(id, 10, 20), pacman, mode = GhostMode.SCATTER)

        assertEquals(Pos(25, -3), corner(GhostId.CHASER))
        assertEquals(Pos(2, -3), corner(GhostId.AMBUSHER))
        assertEquals(Pos(27, 31), corner(GhostId.FLANKER))
        assertEquals(Pos(0, 31), corner(GhostId.WANDERER))
    }

    private val corridor = mazeOf("#####", "#P..#", "#####")

    @Test
    fun `moznosti vynechaji otocku zpet a zdi`() {
        // Uprostřed 3 × 3 prostoru a ve slepé uličce.
        val room = mazeOf("#####", "#P..#", "#...#", "#...#", "#####")
        val mover = Mover(Pos(2, 2), Direction.RIGHT, 9)
        assertEquals(
            listOf(Direction.UP, Direction.DOWN, Direction.RIGHT),
            GhostAi.options(room, mover, room::canGhostEnter),
        )
        val deadEnd = Mover(Pos(3, 1), Direction.RIGHT, 9)
        assertEquals(emptyList(), GhostAi.options(corridor, deadEnd, corridor::canGhostEnter))
    }

    @Test
    fun `volba smeru vezme dlazdici nejblize cili`() {
        val mover = Mover(Pos(5, 5), Direction.RIGHT, 9)
        val options = listOf(Direction.UP, Direction.DOWN, Direction.RIGHT)
        assertEquals(Direction.UP, GhostAi.chooseDirection(mover, Pos(5, 0), options))
        assertEquals(Direction.DOWN, GhostAi.chooseDirection(mover, Pos(5, 10), options))
        assertEquals(Direction.RIGHT, GhostAi.chooseDirection(mover, Pos(9, 5), options))
    }

    @Test
    fun `pri shode vzdalenosti rozhoduje poradi nahoru doleva dolu doprava`() {
        val mover = Mover(Pos(5, 5), Direction.RIGHT, 9)
        // Cíl přímo na duchovi: všechny sousední dlaždice jsou stejně daleko (1).
        assertEquals(
            Direction.UP,
            GhostAi.chooseDirection(mover, Pos(5, 5), listOf(Direction.UP, Direction.DOWN, Direction.RIGHT)),
        )
        assertEquals(
            Direction.LEFT,
            GhostAi.chooseDirection(mover, Pos(5, 5), listOf(Direction.DOWN, Direction.LEFT)),
        )
        assertEquals(
            Direction.DOWN,
            GhostAi.chooseDirection(mover, Pos(5, 5), listOf(Direction.RIGHT, Direction.DOWN)),
        )
    }

    @Test
    fun `tunel se pri vypoctu vzdalenosti nezalamuje`() {
        // Duch na levém okraji s cílem vpravo nejde tunelem doleva, i když je to „přes okraj“ blíž.
        val mover = Mover(Pos(1, 14), Direction.DOWN, 9)
        val options = listOf(Direction.LEFT, Direction.RIGHT)
        assertEquals(Direction.RIGHT, GhostAi.chooseDirection(mover, Pos(26, 14), options))
    }
}
