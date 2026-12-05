package cz.balat.pakman.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.stateOf
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.ScriptedInput
import cz.balat.pakman.engine.TickPacer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pacer řízený testem: tick nastane, až ho test pošle přes [tick]. Zaznamená, že byl zrušen
 * (smyčka čekala v [awaitNextTick] a coroutine byla zrušena) — důkaz, že UI smyčku po sobě uklidí.
 */
private class StepPacer : TickPacer {
    private val ticks = Channel<Unit>(Channel.UNLIMITED)
    var cancelled = false
        private set

    fun tick(count: Int = 1) = repeat(count) { ticks.trySend(Unit) }

    override suspend fun awaitNextTick() {
        try {
            ticks.receive()
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        }
    }
}

/** Testy `GameScreen`: promítnutí stavu do UI a životní cyklus herní smyčky. */
class GameScreenTest {

    private val corridor = arrayOf("#########", "#P......#", "#########")

    // EmptyCoroutineContext: smyčka běží na dispatcheru testu, ne na reálném Dispatchers.Default.
    private val testLoop = EmptyCoroutineContext

    private fun engine(pacer: StepPacer, vararg rows: String = corridor) =
        GameEngine(stateOf(*rows), ScriptedInput(List(100) { Direction.RIGHT }), pacer)

    @Test
    fun `hud ukazuje vychozi hodnoty`() = runComposeUiTest {
        setContent { GameScreen(0, { engine(StepPacer()) }, testLoop) }
        waitForIdle()

        onNodeWithText("Skóre: 0").assertExists()
        onNodeWithText("Životy: 3").assertExists()
        onNodeWithText("Level: 1").assertExists()
    }

    @Test
    fun `stav enginu se promitne do hudu`() = runComposeUiTest {
        val pacer = StepPacer()
        setContent { GameScreen(0, { engine(pacer) }, testLoop) }
        waitForIdle()

        pacer.tick(8) // za 8 ticků Pac-Man dojede na první tečku
        waitForIdle()

        onNodeWithText("Skóre: 10").assertExists()
    }

    @Test
    fun `opusteni kompozice zrusi smycku`() = runComposeUiTest {
        val pacer = StepPacer()
        var show by mutableStateOf(true)
        setContent { if (show) GameScreen(0, { engine(pacer) }, testLoop) }
        waitForIdle()
        assertFalse(pacer.cancelled)

        show = false // totéž, co zavření okna
        waitForIdle()

        assertTrue(pacer.cancelled)
    }

    @Test
    fun `zmena gameId spusti novou hru a starou smycku zrusi`() = runComposeUiTest {
        val pacers = mutableListOf<StepPacer>()
        var gameId by mutableIntStateOf(0)
        setContent {
            GameScreen(gameId, { engine(StepPacer().also(pacers::add)) }, testLoop)
        }
        waitForIdle()
        pacers.single().tick(8)
        waitForIdle()
        onNodeWithText("Skóre: 10").assertExists()

        gameId = 1 // restart (klávesa R)
        waitForIdle()

        assertEquals(2, pacers.size)
        assertTrue(pacers[0].cancelled)
        assertFalse(pacers[1].cancelled)
        onNodeWithText("Skóre: 0").assertExists()
    }

    @Test
    fun `po konci hry se zobrazi napoveda k restartu`() = runComposeUiTest {
        val pacer = StepPacer()
        // Jediný život a duch v cestě => po 12 ticích konec hry (nedosažitelná tečka dole drží level naživu).
        setContent {
            GameScreen(
                0,
                {
                    GameEngine(
                        stateOf("#P..G#", "######", "#.####").copy(lives = 1),
                        ScriptedInput(List(100) { Direction.RIGHT }),
                        pacer,
                    )
                },
                testLoop,
            )
        }
        waitForIdle()
        onNodeWithText("Konec hry! R = nová hra").assertDoesNotExist()

        pacer.tick(12)
        waitForIdle()

        onNodeWithText("Konec hry! R = nová hra").assertExists()
    }
}
