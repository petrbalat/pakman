package cz.balat.pakman.engine

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameStatus
import cz.balat.pakman.core.stateOf
import cz.balat.pakman.core.steps
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Testy herní smyčky: tempo ve virtuálním čase, rušení a ukončení. */
class GameEngineTest {

    private val corridor = arrayOf(
        "#########################",
        "#P......................#",
        "#########################",
    )

    private fun TestScope.realTimeEngine(speed: Double = 1.0, input: InputSource = InputSource { null }) =
        GameEngine(
            stateOf(*corridor),
            input,
            RealTimePacer(speed, testScheduler.timeSource),
        )

    @Test
    fun `za virtualni sekundu probehne 60 ticku`() = runTest {
        val engine = realTimeEngine()
        backgroundScope.launch { engine.run() }

        advanceTimeBy(1.seconds)
        // advanceTimeBy nespustí úlohy naplánované přesně na cílový čas; ty dožene runCurrent.
        runCurrent()
        assertEquals(60, engine.state.value.tick)

        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(120, engine.state.value.tick)
    }

    @Test
    fun `dvojnasobna rychlost da 120 ticku za sekundu`() = runTest {
        val engine = realTimeEngine(speed = 2.0)
        backgroundScope.launch { engine.run() }

        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(120, engine.state.value.tick)
    }

    @Test
    fun `pomaly tick se dozene`() = runTest {
        // V ticku 10 vstup „zasekne“ smyčku na 50 ms; pacer pak čeká kratší dobu, dokud skluz nedožene.
        val engine = realTimeEngine(input = { state ->
            if (state.tick == 10L) delay(50.milliseconds)
            null
        })
        backgroundScope.launch { engine.run() }

        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(60, engine.state.value.tick)
    }

    @Test
    fun `unlimited odehraje deset tisic ticku bez posunu casu`() = runTest {
        val engine = GameEngine(stateOf(*corridor), { null }, UnlimitedPacer)

        val result = engine.run(maxTicks = 10_000)

        assertEquals(10_000, result.tick)
        assertEquals(0, testScheduler.currentTime)
    }

    @Test
    fun `zruseni jobu smycku zastavi`() = runTest {
        val engine = realTimeEngine()
        val job = launch { engine.run() }

        advanceTimeBy(500.milliseconds)
        runCurrent()
        job.cancel()
        runCurrent()
        val tickAtCancel = engine.state.value.tick

        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(tickAtCancel, engine.state.value.tick)
        assertTrue(tickAtCancel in 29..30)
        assertTrue(job.isCancelled)
    }

    @Test
    fun `bez suspend pointu smycku zastavi ensureActive`() = runTest {
        // Pacer nesuspenduje (jako RealTimePacer při skluzu), rušení tak chytá jen ensureActive.
        val engine = GameEngine(
            stateOf(*corridor),
            { state ->
                if (state.tick == 100L) currentCoroutineContext().cancel()
                null
            },
            { },
        )
        val job = launch { engine.run() }
        job.join()

        // Rozběhnutý krok se dokončí (tick 100 → 101), před dalším se smyčka zastaví.
        assertEquals(101, engine.state.value.tick)
        assertTrue(job.isCancelled)
    }

    @Test
    fun `smycka v backgroundScope se po testu sama zrusi`() {
        lateinit var job: Job
        runTest {
            val engine = realTimeEngine()
            job = backgroundScope.launch { engine.run() }
            advanceTimeBy(100.milliseconds)
            runCurrent()
            assertTrue(job.isActive)
        }
        assertTrue(job.isCancelled)
    }

    @Test
    fun `engine da stejny vysledek jako cisty cyklus step`() = runTest {
        val script = List(1000) { i -> Direction.entries[(i / 40) % Direction.entries.size] }
        val engine = GameEngine(GameLogic.initial(seed = 42), ScriptedInput(script), UnlimitedPacer)

        val result = engine.run(maxTicks = 1000)

        assertEquals(GameLogic.initial(seed = 42).steps(1000) { script[it] }, result)
    }

    @Test
    fun `klavesnicovy vstup rozhybe pacmana ve virtualnim case`() = runTest {
        val keys = MutableStateFlow<Direction?>(null)
        val engine = realTimeEngine(input = KeyboardInput(keys))
        backgroundScope.launch { engine.run() }

        // Bez stisknuté klávesy platí výchozí směr (doleva do zdi) => Pac-Man stojí.
        advanceTimeBy(1.seconds)
        runCurrent()
        assertEquals(0, engine.state.value.score)

        // Klávesa stisknutá „mezi ticky“ se projeví v dalším ticku; za sekundu sní několik teček.
        keys.value = Direction.RIGHT
        advanceTimeBy(1.seconds)
        runCurrent()
        assertTrue(engine.state.value.score >= 70, "skóre ${engine.state.value.score}")
        assertEquals(Direction.RIGHT, engine.state.value.pacman.mover.dir)
    }

    @Test
    fun `smycka sama skonci na konci hry`() = runTest {
        // Pac-Man s jediným životem jde vstříc duchovi; nedosažitelná tečka dole drží level naživu.
        val engine = GameEngine(
            stateOf("#P..G#", "######", "#.####").copy(lives = 1),
            ScriptedInput(List(100) { Direction.RIGHT }),
            UnlimitedPacer,
        )
        val job = launch { engine.run() }
        job.join()

        assertEquals(GameStatus.GAME_OVER, engine.state.value.status)
        assertEquals(0, engine.state.value.lives)
        assertEquals(12, engine.state.value.tick)
        assertTrue(job.isCompleted)
        assertFalse(job.isCancelled)
    }
}
