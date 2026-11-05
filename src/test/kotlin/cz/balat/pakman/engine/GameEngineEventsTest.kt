package cz.balat.pakman.engine

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameEvent
import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.play
import cz.balat.pakman.core.stateOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/** Testy publikace událostí: SharedFlow, backpressure, odběratelé a jejich selhání. */
class GameEngineEventsTest {

    private val corridor = arrayOf(
        "#########################",
        "#P......................#",
        "#########################",
    )

    // EmptyCoroutineContext: odběratelé běží na dispatcheru testu (virtuální čas), ne na Dispatchers.IO.
    private val testContext = EmptyCoroutineContext

    private fun collecting(into: MutableList<EngineEvent>): EventObserver = { flow -> flow.collect { into += it } }

    @Test
    fun `odberatel zachyti vsechny udalosti i v unlimited`() = runTest {
        val script = List(2000) { i -> Direction.entries[(i / 40) % Direction.entries.size] }
        val initial = GameLogic.initial(seed = 42)
        val engine = GameEngine(initial, { script.getOrNull(it.tick.toInt()) }, UnlimitedPacer)
        val received = mutableListOf<EngineEvent>()

        val result = engine.runObserved(listOf(collecting(received)), maxTicks = 2000, observerContext = testContext)

        val ticked = received.filterIsInstance<EngineEvent.Ticked>()
        val coreEvents = ticked.flatMap { it.events }
        assertEquals(result.tick.toInt(), ticked.size)
        assertEquals(initial.play(result.tick.toInt()) { script[it] }.events, coreEvents)
        assertTrue(coreEvents.any { it is GameEvent.PelletEaten })
        assertEquals(ticked.map { it.state.tick }, (1..ticked.size).map { it.toLong() })
    }

    @Test
    fun `pomaly odberatel nic neztrati a hru zpomali`() = runTest {
        val engine = GameEngine(stateOf(*corridor), { Direction.RIGHT }, UnlimitedPacer)
        val received = mutableListOf<EngineEvent>()
        val slow: EventObserver = { flow ->
            flow.collect {
                delay(1.milliseconds)
                received += it
            }
        }

        engine.runObserved(listOf(slow), maxTicks = 1000, observerContext = testContext)

        assertEquals(1000, received.count { it is EngineEvent.Ticked })
        // Buffer má 256 míst; zbytek hra odčekala (backpressure). Bez odběratele je čas 0.
        assertTrue(testScheduler.currentTime >= 1000 - 256, "čas ${testScheduler.currentTime}")
    }

    @Test
    fun `pozdni odberatel prijde o zacatek`() = runTest {
        val engine = GameEngine(stateOf(*corridor), { Direction.RIGHT }, UnlimitedPacer)
        engine.run(maxTicks = 10) // nikdo neposlouchá, události se zahodí
        val received = mutableListOf<EngineEvent>()

        engine.runObserved(listOf(collecting(received)), maxTicks = 20, observerContext = testContext)

        val ticks = received.filterIsInstance<EngineEvent.Ticked>().map { it.state.tick }
        assertEquals((11L..20L).toList(), ticks)
    }

    @Test
    fun `finished prijde prave jednou a na konci`() = runTest {
        // Konec hry: jediný život a duch v cestě.
        val over = GameEngine(
            stateOf("#P..G#", "######", "#.####").copy(lives = 1),
            { Direction.RIGHT },
            UnlimitedPacer,
        )
        val overEvents = mutableListOf<EngineEvent>()
        val overState = over.runObserved(listOf(collecting(overEvents)), observerContext = testContext)

        assertEquals(1, overEvents.count { it is EngineEvent.Finished })
        assertEquals(EngineEvent.Finished(overState), overEvents.last())
        assertTrue(overState.isGameOver)

        // Limit ticků.
        val limited = GameEngine(stateOf(*corridor), { null }, UnlimitedPacer)
        val limitedEvents = mutableListOf<EngineEvent>()
        val limitedState = limited.runObserved(listOf(collecting(limitedEvents)), maxTicks = 50, observerContext = testContext)

        assertEquals(1, limitedEvents.count { it is EngineEvent.Finished })
        assertIs<EngineEvent.Finished>(limitedEvents.last())
        assertEquals(50, limitedState.tick)
    }

    @Test
    fun `selhani odberatele neshodi hru`() = runTest {
        val script = List(500) { Direction.RIGHT }
        val expected = GameEngine(stateOf(*corridor), { script.getOrNull(it.tick.toInt()) }, UnlimitedPacer).run(maxTicks = 500)

        val engine = GameEngine(stateOf(*corridor), { script.getOrNull(it.tick.toInt()) }, UnlimitedPacer)
        val healthy = mutableListOf<EngineEvent>()
        val errors = mutableListOf<Throwable>()
        val failing: EventObserver = { flow ->
            var seen = 0
            flow.collect { if (++seen == 3) error("odběratel spadl") }
        }

        val result = engine.runObserved(
            listOf(failing, collecting(healthy)),
            maxTicks = 500,
            observerContext = testContext,
            onObserverError = { errors += it },
        )

        assertEquals(expected, result)
        assertEquals(1, errors.size)
        assertEquals("odběratel spadl", errors.single().message)
        // Zdravý odběratel dostal všech 500 ticků i Finished.
        assertEquals(500, healthy.count { it is EngineEvent.Ticked })
        assertIs<EngineEvent.Finished>(healthy.last())
    }

    @Test
    fun `zruseni zrusi i odberatele`() = runTest {
        val engine = GameEngine(stateOf(*corridor), { null }, RealTimePacer(1.0, testScheduler.timeSource))
        var observerCancelled = false
        val observer: EventObserver = { flow ->
            try {
                flow.collect { }
            } finally {
                observerCancelled = true
            }
        }
        val job = launch { engine.runObserved(listOf(observer), observerContext = testContext) }

        advanceTimeBy(300.milliseconds)
        runCurrent()
        job.cancel()
        runCurrent()

        assertTrue(job.isCancelled)
        assertTrue(observerCancelled)
    }
}
