package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Testy parsování a dotazů nad bludištěm, včetně vlastností klasické mapy. */
class MazeTest {

    private val small = mazeOf(
        "#######",
        "#P.o-G#",
        "#######",
    )

    @Test
    fun `rozmery a znacky se nactou z textu`() {
        assertEquals(7, small.width)
        assertEquals(3, small.height)
        assertEquals(Pos(1, 1), small.pacmanStart)
        assertEquals(setOf(Pos(2, 1)), small.pellets)
        assertEquals(setOf(Pos(3, 1)), small.powerPellets)
        assertEquals(listOf(Pos(5, 1)), small.ghostStarts)
    }

    @Test
    fun `zdi dvere a pruchodnost`() {
        assertTrue(small.isWall(Pos(0, 0)))
        assertFalse(small.isWall(Pos(1, 1)))
        assertTrue(small.isDoor(Pos(4, 1)))
        assertFalse(small.canPacmanEnter(Pos(4, 1)))
        assertTrue(small.canGhostEnter(Pos(4, 1)))
        assertFalse(small.canGhostEnter(Pos(0, 1)))
    }

    @Test
    fun `mimo bludiste v ose y je zed`() {
        assertTrue(small.isWall(Pos(1, -1)))
        assertTrue(small.isWall(Pos(1, 3)))
        assertFalse(small.isDoor(Pos(1, 3)))
    }

    @Test
    fun `sousedni dlazdice se vodorovne zalamuje ale svisle ne`() {
        assertEquals(Pos(6, 1), small.neighbor(Pos(0, 1), Direction.LEFT))
        assertEquals(Pos(0, 1), small.neighbor(Pos(6, 1), Direction.RIGHT))
        assertEquals(Pos(1, -1), small.neighbor(Pos(1, 0), Direction.UP))
    }

    @Test
    fun `nestejna sirka radku vyhodi vyjimku`() {
        assertFailsWith<IllegalArgumentException> { mazeOf("###", "#P") }
    }

    @Test
    fun `chybejici nebo dvojity start vyhodi vyjimku`() {
        assertFailsWith<IllegalArgumentException> { mazeOf("###", "#.#") }
        assertFailsWith<IllegalArgumentException> { mazeOf("#####", "#P.P#") }
    }

    @Test
    fun `mapa bez duchu ma prazdny seznam startu`() {
        assertContentEquals(emptyList(), mazeOf("###", "#P#").ghostStarts)
    }

    // --- klasické bludiště ---

    private val classic = Maze.classic()

    private fun reachable(maze: Maze, from: Pos, canEnter: (Pos) -> Boolean): Set<Pos> {
        val seen = mutableSetOf(from)
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val pos = queue.removeFirst()
            for (dir in Direction.entries) {
                val next = maze.neighbor(pos, dir)
                if (canEnter(next) && seen.add(next)) queue.add(next)
            }
        }
        return seen
    }

    @Test
    fun `klasicke bludiste ma spravne rozmery a obsah`() {
        assertEquals(28, classic.width)
        assertEquals(31, classic.height)
        assertEquals(4, classic.powerPellets.size)
        assertEquals(4, classic.ghostStarts.size)
        assertTrue(classic.pellets.isNotEmpty())
    }

    @Test
    fun `klasicke bludiste je vodorovne symetricke`() {
        // P a G jsou jen značky startu, pro symetrii je bereme jako prázdné dlaždice.
        fun normalized(row: String) = row.map { if (it == 'P' || it == 'G') ' ' else it }.joinToString("")
        classic.rows.forEachIndexed { y, row ->
            assertEquals(normalized(row), normalized(row).reversed(), "řádek $y není symetrický")
        }
    }

    @Test
    fun `klasicke bludiste ma tunel`() {
        val tunnelRows = (0 until classic.height).filter { y ->
            !classic.isWall(Pos(0, y)) && !classic.isWall(Pos(classic.width - 1, y))
        }
        assertEquals(listOf(14), tunnelRows)
    }

    @Test
    fun `pacman dosahne vsech tecek`() {
        val reachable = reachable(classic, classic.pacmanStart, classic::canPacmanEnter)
        assertTrue(reachable.containsAll(classic.pellets + classic.powerPellets))
    }

    @Test
    fun `kazdy duch se dostane z domecku k pacmanovi`() {
        classic.ghostStarts.forEach { start ->
            assertTrue(classic.pacmanStart in reachable(classic, start, classic::canGhostEnter), "duch na $start")
        }
    }

    @Test
    fun `klasicke bludiste nema slepe uliky`() {
        for (y in 0 until classic.height) for (x in 0 until classic.width) {
            val pos = Pos(x, y)
            if (classic.isWall(pos)) continue
            val exits = Direction.entries.count { classic.canGhostEnter(classic.neighbor(pos, it)) }
            assertTrue(exits >= 2, "slepá ulička na $pos")
        }
    }
}
