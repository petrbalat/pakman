package cz.balat.pakman.core

/**
 * Pozice a směr pohyblivé entity. [progress] = kolik ticků už ujela z dlaždice [pos]
 * směrem k sousední dlaždici (0 = stojí přesně na středu dlaždice). UI z toho interpoluje polohu.
 */
data class Mover(val pos: Pos, val dir: Direction, val progress: Int = 0) {

    /**
     * Posune entitu o jeden tick. Na středu dlaždice před zdí stojí; jinak přidá [progress]
     * a po [ticksPerTile] ticích přeskočí na sousední dlaždici.
     */
    fun advance(maze: Maze, ticksPerTile: Int, canEnter: (Pos) -> Boolean): Mover {
        if (progress == 0 && !canEnter(maze.neighbor(pos, dir))) return this
        val next = progress + 1
        return if (next == ticksPerTile) Mover(maze.neighbor(pos, dir), dir, 0) else copy(progress = next)
    }

    /** Otočka o 180° mezi dlaždicemi: výchozí a cílová dlaždice se prohodí, ujetá vzdálenost se zrcadlí. */
    fun reverse(maze: Maze, ticksPerTile: Int): Mover =
        Mover(maze.neighbor(pos, dir), dir.opposite, ticksPerTile - progress)
}

/** Pac-Man: pohyb plus [desiredDir] = buffer požadovaného směru (zatočí, jakmile to jde). */
data class Pacman(val mover: Mover, val desiredDir: Direction) {

    /**
     * Jeden tick pohybu. [input] `null` = nic nestisknuto, platí poslední požadovaný směr.
     * Zatáčet (kolmo) jde jen na středu dlaždice, otočka zpět i uprostřed.
     */
    fun move(maze: Maze, input: Direction?): Pacman {
        val desired: Direction = input ?: desiredDir
        val turned: Mover = when {
            mover.progress == 0 ->
                if (maze.canPacmanEnter(maze.neighbor(mover.pos, desired))) mover.copy(dir = desired) else mover
            desired == mover.dir.opposite -> mover.reverse(maze, Rules.PACMAN_TICKS_PER_TILE)
            else -> mover
        }
        val moved = turned.advance(maze, Rules.PACMAN_TICKS_PER_TILE, maze::canPacmanEnter)
        return Pacman(moved, desired)
    }
}

/** Identita ducha; pojmenováno podle chování, které dostane ve fázi 4 (zatím všichni bloudí). */
enum class GhostId { CHASER, AMBUSHER, FLANKER, WANDERER }

/** Duch: identita a pohyb. */
data class Ghost(val id: GhostId, val mover: Mover) {

    /**
     * Jeden tick pohybu: na středu dlaždice zvolí náhodný průchozí směr kromě otočky zpět
     * (jen ve slepé uličce se otočí). Vrací ducha i posunutý generátor [rng].
     */
    fun move(maze: Maze, rng: Rng): Pair<Ghost, Rng> {
        var m = mover
        var nextRng = rng
        if (m.progress == 0) {
            val options = Direction.entries.filter {
                it != m.dir.opposite && maze.canGhostEnter(maze.neighbor(m.pos, it))
            }
            val dir = when (options.size) {
                0 -> m.dir.opposite
                1 -> options.single()
                else -> {
                    val [index: Int, next: Rng] = nextRng.nextInt(options.size)
                    nextRng = next
                    options[index]
                }
            }
            m = m.copy(dir = dir)
        }
        return copy(mover = m.advance(maze, Rules.GHOST_TICKS_PER_TILE, maze::canGhostEnter)) to nextRng
    }
}
