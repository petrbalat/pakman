package cz.balat.pakman.core

/**
 * Pozice a směr pohyblivé entity. [progress] = kolik ticků už ujela z dlaždice [pos]
 * směrem k sousední dlaždici (0 = stojí přesně na středu dlaždice); celá dlaždice trvá
 * [ticksPerTile] ticků. Rychlost se mění jen na středu dlaždice, takže `progress` je vždy platný.
 * UI z `progress / ticksPerTile` interpoluje polohu.
 */
data class Mover(val pos: Pos, val dir: Direction, val ticksPerTile: Int, val progress: Int = 0) {

    /**
     * Posune entitu o jeden tick. Na středu dlaždice před zdí stojí; jinak přidá [progress]
     * a po [ticksPerTile] ticích přeskočí na sousední dlaždici.
     */
    fun advance(maze: Maze, canEnter: (Pos) -> Boolean): Mover {
        if (progress == 0 && !canEnter(maze.neighbor(pos, dir))) return this
        val next = progress + 1
        return if (next == ticksPerTile) copy(pos = maze.neighbor(pos, dir), progress = 0) else copy(progress = next)
    }

    /**
     * Otočka o 180°. Mezi dlaždicemi se výchozí a cílová dlaždice prohodí a ujetá vzdálenost zrcadlí;
     * na středu dlaždice se jen obrátí směr.
     */
    fun reverse(maze: Maze): Mover =
        if (progress == 0) copy(dir = dir.opposite)
        else Mover(maze.neighbor(pos, dir), dir.opposite, ticksPerTile, ticksPerTile - progress)

    /**
     * Dlaždice, na které entita „opticky“ je: do poloviny přechodu ještě výchozí, pak už cílová.
     * Podle ní se vyhodnocují kolize, takže odpovídají tomu, co hráč vidí.
     */
    fun tile(maze: Maze): Pos = if (2 * progress < ticksPerTile) pos else maze.neighbor(pos, dir)
}

/** Pac-Man: pohyb plus [desiredDir] = buffer požadovaného směru (zatočí, jakmile to jde). */
data class Pacman(val mover: Mover, val desiredDir: Direction) {

    /**
     * Jeden tick pohybu rychlostí [ticksPerTile] (platí od příští dlaždice). [input] `null` = nic
     * nestisknuto, platí poslední požadovaný směr. Zatáčet (kolmo) jde jen na středu dlaždice,
     * otočka zpět i uprostřed.
     */
    fun move(maze: Maze, input: Direction?, ticksPerTile: Int): Pacman {
        val desired: Direction = input ?: desiredDir
        val turned: Mover = when {
            mover.progress == 0 -> {
                val centered = mover.copy(ticksPerTile = ticksPerTile)
                if (maze.canPacmanEnter(maze.neighbor(centered.pos, desired))) centered.copy(dir = desired) else centered
            }
            desired == mover.dir.opposite -> mover.reverse(maze)
            else -> mover
        }
        return Pacman(turned.advance(maze, maze::canPacmanEnter), desired)
    }
}
