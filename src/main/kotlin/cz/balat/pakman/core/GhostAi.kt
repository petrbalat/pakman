package cz.balat.pakman.core

/** Režim duchů podle tabulky v ticích: rozptyl do rohů, nebo pronásledování. */
enum class GhostMode { SCATTER, CHASE }

/**
 * Cílové dlaždice a volba směru duchů. Čisté funkce bez stavu: stejný vstup dá vždy stejný cíl,
 * takže chování duchů v režimech Scatter a Chase vůbec nepotřebuje náhodu.
 */
object GhostAi {

    /** Při shodě vzdáleností vyhrává směr dřív v tomto pořadí (jako v originále). */
    private val TIE_ORDER = listOf(Direction.UP, Direction.LEFT, Direction.DOWN, Direction.RIGHT)

    /** Roh, do kterého [id] míří ve Scatteru; leží těsně mimo bludiště, takže duch krouží kolem rohu. */
    fun scatterCorner(id: GhostId, maze: Maze): Pos = when (id) {
        GhostId.CHASER -> Pos(maze.width - 3, -3)
        GhostId.AMBUSHER -> Pos(2, -3)
        GhostId.FLANKER -> Pos(maze.width - 1, maze.height)
        GhostId.WANDERER -> Pos(0, maze.height)
    }

    /**
     * Cílová dlaždice [ghost] v režimu [mode]. Scatter = jeho roh. Chase: CHASER míří na Pac-Mana,
     * AMBUSHER o [Rules.AMBUSH_AHEAD] dlaždic před něj, FLANKER na zrcadlový obraz polohy [chaserPos]
     * kolem bodu [Rules.FLANK_AHEAD] dlaždic před Pac-Manem (bez CHASERa se bere Pac-Man),
     * WANDERER na Pac-Mana, ale blíž než [Rules.WANDERER_SHY_DISTANCE] dlaždic do svého rohu.
     */
    fun target(ghost: Ghost, pacman: Pacman, chaserPos: Pos?, mode: GhostMode, maze: Maze): Pos {
        val corner = scatterCorner(ghost.id, maze)
        if (mode == GhostMode.SCATTER) return corner
        val pos = pacman.mover.pos
        val dir = pacman.mover.dir
        fun ahead(n: Int) = Pos(pos.x + dir.dx * n, pos.y + dir.dy * n)
        return when (ghost.id) {
            GhostId.CHASER -> pos
            GhostId.AMBUSHER -> ahead(Rules.AMBUSH_AHEAD)
            GhostId.FLANKER -> {
                val pivot = ahead(Rules.FLANK_AHEAD)
                val chaser = chaserPos ?: pos
                Pos(2 * pivot.x - chaser.x, 2 * pivot.y - chaser.y)
            }
            GhostId.WANDERER ->
                if (distanceSquared(ghost.mover.pos, pos) < Rules.WANDERER_SHY_DISTANCE * Rules.WANDERER_SHY_DISTANCE) corner
                else pos
        }
    }

    /** Směry, kterými může [mover] pokračovat ze středu dlaždice: průchozí a ne zpět, v pořadí `Direction.entries`. */
    fun options(maze: Maze, mover: Mover, canEnter: (Pos) -> Boolean): List<Direction> =
        Direction.entries.filter { it != mover.dir.opposite && canEnter(maze.neighbor(mover.pos, it)) }

    /**
     * Ze směrů [options] vybere ten, po kterém bude duch nejblíž k [target] (čtverec vzdálenosti
     * bez zalomení tunelu); při shodě rozhoduje pořadí UP, LEFT, DOWN, RIGHT.
     */
    fun chooseDirection(mover: Mover, target: Pos, options: List<Direction>): Direction =
        TIE_ORDER.filter { it in options }.minBy { distanceSquared(mover.pos + it, target) }

    private fun distanceSquared(a: Pos, b: Pos): Int {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return dx * dx + dy * dy
    }
}
