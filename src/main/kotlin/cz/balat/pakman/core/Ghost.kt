package cz.balat.pakman.core

/** Identita ducha; určuje cílovou dlaždici v režimu Chase a roh v režimu Scatter (viz [GhostAi]). */
enum class GhostId { CHASER, AMBUSHER, FLANKER, WANDERER }

/** Kde duch je v cyklu domeček → ven. */
enum class GhostPhase {
    /** Čeká v domečku do [Ghost.releaseTick]. */
    IN_HOUSE,

    /** Míří z domečku k východu (smí projít dveřmi). */
    LEAVING,

    /** Běžný pohyb v bludišti; dveřmi domečku už neprojde. */
    ACTIVE,
}

/**
 * Duch: identita, pohyb a stav. [home] je jeho startovní dlaždice (návrat po snědení),
 * [releaseTick] tick, od kterého smí opustit domeček, [frightened] příznak vystrašení
 * a [turnAround] požadavek na otočku o 180° při nejbližším příchodu na střed dlaždice.
 */
data class Ghost(
    val id: GhostId,
    val mover: Mover,
    val home: Pos,
    val phase: GhostPhase,
    val releaseTick: Long,
    val frightened: Boolean = false,
    val turnAround: Boolean = false,
) {

    /** Smí duch vstoupit na [pos]? Aktivní duch dveřmi domečku neprojde, vycházející ano. */
    fun canEnter(maze: Maze, pos: Pos): Boolean =
        maze.canGhostEnter(pos) && (phase != GhostPhase.ACTIVE || !maze.isDoor(pos))

    /**
     * Okamžitá otočka při změně režimu nebo po power pelletu (jen pro aktivní duchy).
     * Mezi dlaždicemi se otočí hned, na středu dlaždice až při dalším rozhodování ([turnAround]).
     */
    fun reversed(maze: Maze): Ghost = when {
        phase != GhostPhase.ACTIVE -> this
        mover.progress == 0 -> copy(turnAround = true)
        else -> copy(mover = mover.reverse(maze))
    }

    /**
     * Jeden tick pohybu. Na středu dlaždice vybere směr (bez otočky zpět, jen ve slepé uličce nebo
     * po [turnAround] se otočí) a zvolí rychlost [speed]. [target] `null` = vystrašený duch,
     * který volí náhodně ze seedovaného [rng]; jinak míří k cíli. Vrací ducha i posunutý generátor.
     */
    fun move(maze: Maze, target: Pos?, speed: Int, rng: Rng): Pair<Ghost, Rng> {
        var m = mover
        var nextRng = rng
        if (m.progress == 0) {
            m = m.copy(ticksPerTile = speed)
            val options = GhostAi.options(maze, m) { canEnter(maze, it) }
            val back = m.dir.opposite
            val dir = when {
                turnAround && canEnter(maze, maze.neighbor(m.pos, back)) -> back
                options.isEmpty() -> back
                options.size == 1 -> options.single()
                target == null -> {
                    val [index: Int, next: Rng] = nextRng.nextInt(options.size)
                    nextRng = next
                    options[index]
                }
                else -> GhostAi.chooseDirection(m, target, options)
            }
            m = m.copy(dir = dir)
        }
        val moved = m.advance(maze) { canEnter(maze, it) }
        return copy(mover = moved, turnAround = false) to nextRng
    }
}
