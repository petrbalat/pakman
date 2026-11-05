package cz.balat.pakman.log

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.stateOf
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.RealTimePacer
import cz.balat.pakman.engine.UnlimitedPacer
import cz.balat.pakman.engine.runObserved
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.IOException
import java.io.StringWriter
import java.io.Writer
import java.nio.file.Files
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/** Writer, který si pamatuje, že byl zavřen (StringWriter.close() nedělá nic). */
private class TrackedWriter : StringWriter() {
    var closed = false
        private set

    override fun close() {
        closed = true
        super.close()
    }
}

/** Writer, který od [failAfter]-tého volání `write` hází [IOException] (plný disk). */
private class FailingWriter(private val failAfter: Int) : Writer() {
    private var calls = 0
    override fun write(cbuf: CharArray, off: Int, len: Int) {
        if (++calls > failAfter) throw IOException("disk plný")
    }

    override fun flush() = Unit
    override fun close() = Unit
}

/** Testy zápisu epizody do JSONL. */
class EpisodeRecorderTest {

    private val corridor = arrayOf("#P....#")

    private fun header(maze: Array<String>, seed: Long = 1L) =
        EpisodeLine.Header(seed = seed, input = "test", maze = maze.toList())

    private fun parse(text: String): List<EpisodeLine> =
        text.lines().filter { it.isNotBlank() }.map { EpisodeJson.decodeFromString(EpisodeLine.serializer(), it) }

    @Test
    fun `zaznam obsahuje header, zmeny akce a udalosti a summary`() = runTest {
        val writer = TrackedWriter()
        val recorder = EpisodeRecorder(header(corridor)) { writer }
        val engine = GameEngine(stateOf(*corridor), { Direction.RIGHT }, UnlimitedPacer)

        engine.runObserved(listOf(recorder::record), maxTicks = 8, observerContext = EmptyCoroutineContext)

        assertEquals(
            listOf(
                header(corridor),
                // Tick 1: změna akce (null → RIGHT); další ticky bez události se nezapisují.
                EpisodeLine.Step(1, Direction.RIGHT, reward = 0, score = 0, lives = 3, events = emptyList()),
                // Tick 8: Pac-Man dojel na první tečku.
                EpisodeLine.Step(8, Direction.RIGHT, reward = 10, score = 10, lives = 3, events = listOf("PelletEaten")),
                EpisodeLine.Summary(ticks = 8, score = 10, level = 1, lives = 3, reason = EndReason.TICK_LIMIT),
            ),
            parse(writer.toString()),
        )
        assertTrue(writer.closed)
        assertTrue(writer.toString().lineSequence().first().contains("\"type\":\"header\""))
    }

    @Test
    fun `konec hry zapise summary game over`() = runTest {
        val maze = arrayOf("#P..G#", "######", "#.####")
        val writer = TrackedWriter()
        val recorder = EpisodeRecorder(header(maze)) { writer }
        val engine = GameEngine(
            stateOf(*maze).copy(lives = 1),
            { Direction.RIGHT },
            UnlimitedPacer,
        )

        engine.runObserved(listOf(recorder::record), observerContext = EmptyCoroutineContext)

        val lines = parse(writer.toString())
        assertEquals(
            // Cestou k duchovi Pac-Man snědl jednu tečku (10 bodů).
            EpisodeLine.Summary(ticks = 12, score = 10, level = 1, lives = 0, reason = EndReason.GAME_OVER),
            lines.last(),
        )
        val lastStep = lines.filterIsInstance<EpisodeLine.Step>().last()
        assertEquals(listOf("PacmanDied", "GameOver"), lastStep.events)
        assertTrue(writer.closed)
    }

    @Test
    fun `zruseni dopise summary cancelled a zavre writer`() = runTest {
        val writer = TrackedWriter()
        val recorder = EpisodeRecorder(header(corridor)) { writer }
        val engine = GameEngine(
            stateOf(*corridor),
            { Direction.RIGHT },
            RealTimePacer(1.0, testScheduler.timeSource),
        )
        val job = launch {
            engine.runObserved(listOf(recorder::record), observerContext = EmptyCoroutineContext)
        }

        advanceTimeBy(300.milliseconds)
        runCurrent()
        job.cancel()
        runCurrent()

        val summary = parse(writer.toString()).last() as EpisodeLine.Summary
        assertEquals(EndReason.CANCELLED, summary.reason)
        assertEquals(engine.state.value.tick, summary.ticks)
        assertTrue(writer.closed)
    }

    @Test
    fun `selhani zapisu neshodi hru`() = runTest {
        val expected = GameEngine(stateOf(*corridor), { Direction.RIGHT }, UnlimitedPacer).run(maxTicks = 100)
        val recorder = EpisodeRecorder(header(corridor)) { FailingWriter(failAfter = 5) }
        val errors = mutableListOf<Throwable>()

        val result = GameEngine(stateOf(*corridor), { Direction.RIGHT }, UnlimitedPacer).runObserved(
            listOf(recorder::record),
            maxTicks = 100,
            observerContext = EmptyCoroutineContext,
            onObserverError = { errors += it },
        )

        assertEquals(expected, result)
        assertEquals(listOf("disk plný"), errors.map { it.message })
    }

    @Test
    fun `radky epizody projdou JSON round-trip`() {
        val lines = listOf(
            header(corridor, seed = 9),
            EpisodeLine.Step(3, null, reward = -1, score = 20, lives = 2, events = listOf("PacmanDied")),
            EpisodeLine.Summary(ticks = 5, score = 20, level = 2, lives = 2, reason = EndReason.CANCELLED),
        )
        for (line in lines) {
            val json = EpisodeJson.encodeToString(EpisodeLine.serializer(), line)
            assertEquals(line, EpisodeJson.decodeFromString(EpisodeLine.serializer(), json))
        }
    }

    @Test
    fun `toFile vytvori adresar a soubor s seedem v nazvu`() = runTest {
        val root = Files.createTempDirectory("pakman-test")
        try {
            val (recorder, file) = EpisodeRecorder.toFile(header(corridor, seed = 5), root.resolve("logs").resolve("episodes"))
            val engine = GameEngine(stateOf(*corridor, seed = 5), { Direction.RIGHT }, UnlimitedPacer)

            engine.runObserved(listOf(recorder::record), maxTicks = 10, observerContext = EmptyCoroutineContext)

            assertTrue(file.fileName.toString().endsWith("-5.jsonl"))
            val lines = parse(Files.readString(file))
            assertTrue(lines.first() is EpisodeLine.Header)
            assertTrue(lines.last() is EpisodeLine.Summary)
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
