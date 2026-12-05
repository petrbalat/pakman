package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Testy kolizí Pac-Mana s duchy: smrt, životy, game over, snědení vystrašených duchů, prohození dlaždic. */
class CollisionTest {

    // Pac-Man a duch proti sobě v chodbě; tečka dole je nedosažitelná, aby se level nevyčistil.
    private val faceOff = stateOf(
        "#P..G#",
        "######",
        "#.####",
    )

    @Test
    fun `srazka s duchem stoji zivot a vrati pozice`() {
        (val state, val events) = faceOff.play(12, hold(Direction.RIGHT))

        assertTrue(GameEvent.PacmanDied in events)
        assertFalse(GameEvent.GameOver in events)
        assertEquals(2, state.lives)
        assertEquals(GameStatus.PLAYING, state.status)
        // Pozice se vrátily na start, snědená tečka (2, 1) zůstala snědená a skóre se nevzalo.
        assertEquals(faceOff.pacman.mover.pos, state.pacman.mover.pos)
        assertEquals(0, state.pacman.mover.progress)
        assertEquals(faceOff.ghosts.map { it.home }, state.ghosts.map { it.mover.pos })
        assertTrue(state.ghosts.all { it.phase == GhostPhase.IN_HOUSE })
        assertFalse(Pos(2, 0) in state.pellets)
        assertTrue(Pos(3, 0) in state.pellets)
        assertEquals(10, state.score)
        assertEquals(0, state.modeTicks)
    }

    @Test
    fun `po smrti hra pokracuje a duch znovu vyjde`() {
        val afterDeath = faceOff.steps(12, hold(Direction.RIGHT))
        // Tick smrti je 12; duch dostane nové vypuštění od tohoto okamžiku.
        assertEquals(12, afterDeath.ghosts.single().releaseTick)
        assertEquals(GhostPhase.IN_HOUSE, afterDeath.steps(0).ghosts.single().phase)
        assertEquals(GhostPhase.ACTIVE, afterDeath.steps(1).ghosts.single().phase)
    }

    @Test
    fun `smrt na posledni zivot ukonci hru`() {
        val last = faceOff.copy(lives = 1)
        (val state, val events) = last.play(12, hold(Direction.RIGHT))

        assertEquals(listOf(GameEvent.PelletEaten(Pos(2, 0)), GameEvent.PacmanDied, GameEvent.GameOver), events)
        assertEquals(0, state.lives)
        assertEquals(GameStatus.GAME_OVER, state.status)
        assertTrue(state.isGameOver)

        // Po konci hry se stav ani události už nemění.
        val [again, moreEvents] = GameLogic.step(state, Direction.LEFT)
        assertEquals(state, again)
        assertTrue(moreEvents.isEmpty())
    }

    @Test
    fun `vystraseneho ducha pacman snede a nezemre`() {
        val frightened = faceOff.frightened()
        (val state, val events) = frightened.play(40, hold(Direction.RIGHT))

        assertTrue(GameEvent.GhostEaten(GhostId.CHASER, 200) in events)
        assertFalse(GameEvent.PacmanDied in events)
        assertEquals(3, state.lives)
        // 2 tečky po 10 + 200 za ducha.
        assertEquals(220, state.score)
        assertEquals(1, state.ghostsEaten)
    }

    @Test
    fun `ctyri vystraseni duchove davaji 200 400 800 a 1600`() {
        val base = stateOf(
            "#######",
            "#PGGGG#",
            "#######",
            "#.#####",
        )
        // Všichni čtyři jsou venku, vystrašení, na dlaždici Pac-Mana.
        val state = base.copy(
            ghosts = base.ghosts.map {
                it.copy(mover = it.mover.copy(pos = base.pacman.mover.pos), phase = GhostPhase.ACTIVE, frightened = true)
            },
            frightenedTicks = 100,
        )
        val [after, events] = GameLogic.step(state, null)

        assertEquals(
            listOf(
                GameEvent.GhostEaten(GhostId.CHASER, 200),
                GameEvent.GhostEaten(GhostId.AMBUSHER, 400),
                GameEvent.GhostEaten(GhostId.FLANKER, 800),
                GameEvent.GhostEaten(GhostId.WANDERER, 1600),
            ),
            events,
        )
        assertEquals(3000, after.score)
        assertEquals(4, after.ghostsEaten)
        assertEquals(3, after.lives)
    }

    @Test
    fun `power pellet vynuluje pocitadlo snedenych duchu`() {
        val state = stateOf("#Po..#", "######", "#.####").copy(ghostsEaten = 3)
        assertEquals(0, state.steps(8, hold(Direction.RIGHT)).ghostsEaten)
    }

    @Test
    fun `cele miniti se vzdy skonci srazkou`() {
        // Pro různé vzdálenosti (tj. různé fáze přechodů obou entit) se nikdy neprojdou skrz sebe.
        for (gap in 1..14) {
            val width = gap + 4
            val state = stateOf(
                "#P" + ".".repeat(gap) + "G#",
                "#".repeat(width),
                "#." + "#".repeat(width - 2),
            )
            val [after, events] = state.play(200, hold(Direction.RIGHT))
            assertTrue(GameEvent.PacmanDied in events, "gap $gap: Pac-Man a duch se minuli, Pac-Man na ${after.pacman.mover}")
        }
    }

    @Test
    fun `vystrasene miniti se vzdy skonci snedenim ducha`() {
        for (gap in 1..14) {
            val width = gap + 4
            val state = stateOf(
                "#P" + ".".repeat(gap) + "G#",
                "#".repeat(width),
                "#." + "#".repeat(width - 2),
            ).frightened()
            val events = state.play(200, hold(Direction.RIGHT)).events
            assertTrue(events.any { it is GameEvent.GhostEaten }, "gap $gap: Pac-Man vystrašeného ducha minul")
        }
    }

    @Test
    fun `duch v domecku srazku nezpusobi`() {
        // Duch čeká v domečku na stejné dlaždici jako Pac-Man, ale ještě nevyšel.
        val state = stateOf("#####", "#PG.#", "#####", "#.###").let { s ->
            s.copy(ghosts = s.ghosts.map { it.copy(mover = it.mover.copy(pos = s.pacman.mover.pos), releaseTick = 100) })
        }
        val [after, events] = GameLogic.step(state, null)
        assertTrue(events.isEmpty())
        assertEquals(3, after.lives)
    }
}
