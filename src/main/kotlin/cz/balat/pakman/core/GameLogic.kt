package cz.balat.pakman.core

/** Výsledek jednoho ticku: nový stav a události, které během něj nastaly. */
data class StepResult(val state: GameState, val events: List<GameEvent>)

/**
 * Čistá herní logika: z jednoho stavu a vstupu spočítá další stav a události.
 *
 * Záměrně neví nic o čase, coroutines ani UI. Čas je jen počet ticků ve [GameState] a náhoda
 * seedovaný [Rng] ve stavu, takže stejný kód běží v reálném tempu, zrychleně i v testu a stejný
 * seed s ostatními vstupy dává vždy stejný výsledek. Žádné `delay`, `Random.Default` ani
 * systémový čas — o tom, *kdy* se `step` zavolá, rozhoduje až smyčka ve fázi 2.
 *
 * **Proč ne „coroutine na každého ducha“** (experiment ve větvi `experiment/coroutine-per-ghost`):
 * souběh není determinismus. Na `Dispatchers.Default` určuje pořadí tahů duchů plánovač vláken,
 * a tím i to, kdo dostane jaké číslo ze sdíleného generátoru, takže stejný seed dá pokaždé jinou hru.
 * Deterministický je takový model jen v `runTest` (jedno vlákno, virtuální čas), a to zásluhou testovacího
 * plánovače. Reálný `delay` navíc nejde zrychlit (rozlišení milisekundy), kdežto čistý krok ano.
 */
object GameLogic {

    /** Počáteční stav hry na bludišti [maze]; [seed] určuje veškerou náhodu. */
    fun initial(seed: Long, maze: Maze = Maze.classic()): GameState = GameState(
        maze = maze,
        tick = 0,
        pacman = spawnPacman(maze, level = 1),
        ghosts = spawnGhosts(maze, level = 1, startTick = 0),
        pellets = maze.pellets,
        powerPellets = maze.powerPellets,
        score = 0,
        lives = Rules.START_LIVES,
        level = 1,
        status = GameStatus.PLAYING,
        rng = Rng(seed),
    )

    /** Pac-Man na startu: otočený doleva, rychlost podle [level]. */
    private fun spawnPacman(maze: Maze, level: Int): Pacman =
        Pacman(Mover(maze.pacmanStart, Direction.LEFT, Rules.pacmanTicksPerTile(level)), Direction.LEFT)

    /** Duchové v domečku; duch s indexem `i` vyjde v ticku `startTick + i * GHOST_RELEASE_INTERVAL`. */
    private fun spawnGhosts(maze: Maze, level: Int, startTick: Long): List<Ghost> =
        GhostId.entries.zip(maze.ghostStarts) { id, pos ->
            Ghost(
                id = id,
                mover = Mover(pos, Direction.UP, Rules.ghostTicksPerTile(level)),
                home = pos,
                phase = GhostPhase.IN_HOUSE,
                releaseTick = startTick + id.ordinal * Rules.GHOST_RELEASE_INTERVAL,
            )
        }

    /**
     * Jeden tick hry v pevném pořadí: časovače, pohyb Pac-Mana a jedení, konec levelu, vypuštění
     * duchů z domečku, pohyb duchů, kolize (snědení, smrt, game over). [input] je požadovaný směr,
     * `null` = nic nestisknuto. Po konci hry vrací stav beze změny.
     * Detailní popis pravidel je v [doc/core.md](doc/core.md), sekce 4 „Průběh jednoho ticku“.
     */
    fun step(state: GameState, input: Direction?): StepResult {
        if (state.isGameOver) return StepResult(state, emptyList())
        val maze = state.maze
        val level = state.level
        val nextTick = state.tick + 1
        val events = mutableListOf<GameEvent>()

        // 1. Časovače: frightened zastavuje tabulku režimů, takže se obě počítají v ticích a nikdy zároveň.
        var ghosts = state.ghosts
        var frightenedTicks = state.frightenedTicks
        var modeTicks = state.modeTicks
        if (frightenedTicks > 0) {
            frightenedTicks--
            if (frightenedTicks == 0) ghosts = ghosts.map { it.copy(frightened = false) }
        } else {
            modeTicks++
            if (Rules.modeAt(modeTicks) != Rules.modeAt(state.modeTicks)) ghosts = ghosts.map { it.reversed(maze) }
        }

        // 2. Pac-Man. Jí se jen na středu dlaždice, takže otočka mezi dlaždicemi nic „nesní“.
        val pacman = state.pacman.move(maze, input, Rules.pacmanTicksPerTile(level))
        var pellets = state.pellets
        var powerPellets = state.powerPellets
        var score = state.score
        var ghostsEaten = state.ghostsEaten
        val pos = pacman.mover.pos
        if (pacman.mover.progress == 0) {
            if (pos in pellets) {
                pellets -= pos
                score += Rules.PELLET_SCORE
                events += GameEvent.PelletEaten(pos)
            } else if (pos in powerPellets) {
                powerPellets -= pos
                score += Rules.POWER_PELLET_SCORE
                events += GameEvent.PowerPelletEaten(pos)
                frightenedTicks = Rules.frightenedTicks(level)
                ghostsEaten = 0
                ghosts = ghosts.map { it.copy(frightened = true).reversed(maze) }
            }
        }

        // 3. Konec levelu má přednost před kolizemi: tečky zpět, rychlejší hra, nové pozice i časovače.
        if (pellets.isEmpty() && powerPellets.isEmpty()) {
            events += GameEvent.LevelCleared
            val newLevel = level + 1
            val next = state.copy(
                tick = nextTick,
                pacman = spawnPacman(maze, newLevel),
                ghosts = spawnGhosts(maze, newLevel, nextTick),
                pellets = maze.pellets,
                powerPellets = maze.powerPellets,
                score = score,
                level = newLevel,
                modeTicks = 0,
                frightenedTicks = 0,
                ghostsEaten = 0,
            )
            return StepResult(next, events)
        }

        // 4. Vypuštění z domečku. Bludiště bez dveří nemá kudy vycházet, duch je rovnou aktivní.
        ghosts = ghosts.map {
            if (it.phase == GhostPhase.IN_HOUSE && state.tick >= it.releaseTick) {
                it.copy(phase = if (maze.houseExit == null) GhostPhase.ACTIVE else GhostPhase.LEAVING)
            } else {
                it
            }
        }

        // 5. Pohyb duchů. Generátor se protahuje mezi duchy v pevném pořadí => výsledek je deterministický.
        val mode = Rules.modeAt(modeTicks)
        val chaserPos = ghosts.firstOrNull { it.id == GhostId.CHASER }?.mover?.pos
        var rng = state.rng
        val moved = ghosts.map { ghost ->
            if (ghost.phase == GhostPhase.IN_HOUSE) return@map ghost
            val speed =
                if (ghost.frightened || maze.isTunnel(ghost.mover.pos)) Rules.GHOST_SLOW_TICKS_PER_TILE
                else Rules.ghostTicksPerTile(level)
            val target: Pos? = when {
                ghost.phase == GhostPhase.LEAVING -> maze.houseExit
                ghost.frightened -> null // vystrašený duch bloudí náhodně
                else -> GhostAi.target(ghost, pacman, chaserPos, mode, maze)
            }
            val (next, nextRng) = ghost.move(maze, target, speed, rng)
            rng = nextRng
            val atExit = next.phase == GhostPhase.LEAVING && next.mover.pos == maze.houseExit
            if (atExit) next.copy(phase = GhostPhase.ACTIVE) else next
        }

        // 6. Kolize: stejná dlaždice po kroku, nebo prohození dlaždic (aby se entity neprošly skrz sebe).
        val pacBefore = state.pacman.mover.tile(maze)
        val pacAfter = pacman.mover.tile(maze)
        var killed = false
        val afterCollisions = moved.mapIndexed { i, ghost ->
            val before = state.ghosts[i].mover.tile(maze)
            val after = ghost.mover.tile(maze)
            val hit = ghost.phase != GhostPhase.IN_HOUSE &&
                (after == pacAfter || (after == pacBefore && before == pacAfter))
            when {
                !hit -> ghost
                ghost.frightened -> {
                    val points = Rules.ghostScore(ghostsEaten++)
                    score += points
                    events += GameEvent.GhostEaten(ghost.id, points)
                    // Zjednodušení „očí“: snědený duch se hned objeví doma a po chvíli vyjde.
                    ghost.copy(
                        mover = Mover(ghost.home, Direction.UP, Rules.ghostTicksPerTile(level)),
                        phase = GhostPhase.IN_HOUSE,
                        releaseTick = nextTick + Rules.EATEN_GHOST_HOME_TICKS,
                        frightened = false,
                        turnAround = false,
                    )
                }
                else -> {
                    killed = true
                    ghost
                }
            }
        }

        val running = state.copy(
            tick = nextTick,
            pacman = pacman,
            ghosts = afterCollisions,
            pellets = pellets,
            powerPellets = powerPellets,
            score = score,
            rng = rng,
            modeTicks = modeTicks,
            frightenedTicks = frightenedTicks,
            ghostsEaten = ghostsEaten,
        )
        if (!killed) return StepResult(running, events)

        // 7. Smrt: ubyde život; po posledním hra končí, jinak se resetují pozice a časovače (tečky zůstanou).
        events += GameEvent.PacmanDied
        val lives = state.lives - 1
        if (lives == 0) {
            events += GameEvent.GameOver
            return StepResult(running.copy(lives = 0, status = GameStatus.GAME_OVER), events)
        }
        val respawned = running.copy(
            pacman = spawnPacman(maze, level),
            ghosts = spawnGhosts(maze, level, nextTick),
            lives = lives,
            modeTicks = 0,
            frightenedTicks = 0,
            ghostsEaten = 0,
        )
        return StepResult(respawned, events)
    }
}
