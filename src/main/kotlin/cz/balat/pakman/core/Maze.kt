package cz.balat.pakman.core

/**
 * Statická mapa bludiště z textové definice. Znaky: `#` zeď, `.` tečka, `o` power pellet,
 * `-` dveře domečku, mezera prázdná dlaždice, `P` start Pac-Mana, `G` start ducha
 * (`P` a `G` jsou podlaha bez tečky). Nevalidní vstup vyhodí výjimku.
 */
data class Maze(val rows: List<String>) {

    /** Šířka bludiště v dlaždicích. */
    val width: Int = rows.first().length

    /** Výška bludiště v dlaždicích. */
    val height: Int = rows.size

    init {
        require(rows.all { it.length == width }) { "Všechny řádky bludiště musí mít stejnou šířku" }
        require(rows.sumOf { row -> row.count { it == 'P' } } == 1) { "Bludiště musí mít právě jeden start 'P'" }
    }

    // Odvozená data jsou v těle třídy, ne v konstruktoru => nejsou v equals/hashCode (rovnost = jen rows).

    /** Počáteční pozice obyčejných teček. */
    val pellets: Set<Pos> = positionsOf('.').toSet()

    /** Počáteční pozice power pelletů. */
    val powerPellets: Set<Pos> = positionsOf('o').toSet()

    /** Startovní dlaždice Pac-Mana. */
    val pacmanStart: Pos = positionsOf('P').single()

    /** Startovní dlaždice duchů v pořadí čtení (řádek, sloupec). */
    val ghostStarts: List<Pos> = positionsOf('G')

    /** Dlaždice těsně nad prvními dveřmi domečku (kudy duchové vyjdou ven); `null`, když bludiště dveře nemá. */
    val houseExit: Pos? = positionsOf('-').firstOrNull()?.let { Pos(it.x, it.y - 1) }

    /**
     * Dlaždice tunelu, kde duchové zpomalují: v řádku otevřeném na obou okrajích úsek od okraje
     * dovnitř, dokud jsou nad i pod dlaždicí zdi (na klasickém bludišti řádek 14, x 0–5 a 22–27).
     */
    val tunnel: Set<Pos> = buildSet {
        for (y in 1 until height - 1) {
            val row = rows[y]
            if (row.first() == '#' || row.last() == '#') continue
            fun inTunnel(x: Int) = row[x] != '#' && rows[y - 1][x] == '#' && rows[y + 1][x] == '#'
            var x = 0
            while (x < width && inTunnel(x)) add(Pos(x++, y))
            x = width - 1
            while (x >= 0 && inTunnel(x)) add(Pos(x--, y))
        }
    }

    private fun positionsOf(c: Char): List<Pos> =
        rows.flatMapIndexed { y, row -> row.indices.filter { row[it] == c }.map { x -> Pos(x, y) } }

    // Sloupec se zalamuje => levý a pravý okraj spolu sousedí (tunel). Řádky se nezalamují.
    private fun cell(pos: Pos): Char = rows[pos.y][pos.x.mod(width)]

    /** Je na [pos] zeď? Mimo bludiště (řádky) se počítá jako zeď. */
    fun isWall(pos: Pos): Boolean = pos.y !in 0 until height || cell(pos) == '#'

    /** Jsou na [pos] dveře domečku? */
    fun isDoor(pos: Pos): Boolean = pos.y in 0 until height && cell(pos) == '-'

    /** Sousední dlaždice ve směru [dir]; vodorovně se zalamuje, takže funguje tunel. */
    fun neighbor(pos: Pos, dir: Direction): Pos = Pos((pos.x + dir.dx).mod(width), pos.y + dir.dy)

    /** Je [pos] v tunelu (duchové tam zpomalují)? */
    fun isTunnel(pos: Pos): Boolean = pos in tunnel

    /** Smí na [pos] vstoupit Pac-Man? (ne do zdi a ne do dveří domečku) */
    fun canPacmanEnter(pos: Pos): Boolean = !isWall(pos) && !isDoor(pos)

    /** Smí na [pos] vstoupit duch? (jen ne do zdi, dveřmi projde) */
    fun canGhostEnter(pos: Pos): Boolean = !isWall(pos)

    companion object {
        private val classic = Maze(CLASSIC_MAZE_ROWS)

        /** Klasické bludiště 28 × 31 (jedna sdílená instance, je neměnná). */
        fun classic(): Maze = classic
    }
}

/**
 * Řádky klasického bludiště 28 × 31: vlastní layout ve stylu arkádového (symetrie, tunel
 * na řádku 14, domeček s dveřmi, 4 power pellety). Jako literály v uvozovkách, protože
 * tunelový řádek začíná i končí mezerou, kterou by editor při ukládání mohl smazat.
 */
private val CLASSIC_MAZE_ROWS: List<String> = listOf(
    "############################",
    "#............##............#",
    "#.###.######.##.######.###.#",
    "#o###.######.##.######.###o#",
    "#.###.######.##.######.###.#",
    "#..........................#",
    "#.####.##.########.##.####.#",
    "#.####.##.########.##.####.#",
    "#......##....##....##......#",
    "######.##### ## #####.######",
    "######.##### ## #####.######",
    "######.##          ##.######",
    "######.## ###--### ##.######",
    "######.## #      # ##.######",
    "      .   # GGGG #   .      ",
    "######.## #      # ##.######",
    "######.## ######## ##.######",
    "######.##          ##.######",
    "######.## ######## ##.######",
    "######.## ######## ##.######",
    "#............##............#",
    "#.####.#####.##.#####.####.#",
    "#.####.#####.##.#####.####.#",
    "#o..##.......P .......##..o#",
    "###.##.##.########.##.##.###",
    "###.##.##.########.##.##.###",
    "#......##....##....##......#",
    "#.####.#####.##.#####.####.#",
    "#.####.#####.##.#####.####.#",
    "#..........................#",
    "############################",
)
