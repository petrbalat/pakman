package cz.balat.pakman.log

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameState
import cz.balat.pakman.core.Maze
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.RandomInput
import cz.balat.pakman.engine.RealTimePacer
import cz.balat.pakman.engine.runObserved
import cz.balat.pakman.playHeadless
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.StringReader
import java.io.StringWriter
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Odehraje headless hru do paměti a vrátí koncový stav spolu s načteným záznamem. */
suspend fun recordHeadless(seed: Long, maxTicks: Long): Pair<GameState, Episode> {
    val writer = StringWriter()
    val header = EpisodeLine.Header(seed = seed, input = "random", maze = Maze.classic().rows)
    val recorder = EpisodeRecorder(header) { writer }
    val state = playHeadless(seed, maxTicks, listOf(recorder::record), EmptyCoroutineContext)
    return state to Replay.read(StringReader(writer.toString()))
}

/** Testy přehrání záznamu: stejný seed a akce musí dát stejnou hru. */
class ReplayTest {

    @Test
    fun `akce ze zaznamu se dopocitaji do dalsi zmeny`() = runTest {
        val episode = Episode(
            header = EpisodeLine.Header(seed = 1, input = "test", maze = listOf("#P.#")),
            steps = listOf(
                EpisodeLine.Step(1, Direction.RIGHT, 0, 0, 3, emptyList()),
                EpisodeLine.Step(3, Direction.RIGHT, 10, 10, 3, listOf("PelletEaten")),
                EpisodeLine.Step(5, Direction.LEFT, 0, 10, 3, emptyList()),
            ),
            summary = EpisodeLine.Summary(ticks = 6, score = 10, level = 1, lives = 3, reason = EndReason.TICK_LIMIT),
        )
        val input = Replay.input(episode)
        val base = GameLogic.initial(1, Maze(episode.header.maze))

        assertEquals(
            listOf(Direction.RIGHT, Direction.RIGHT, Direction.RIGHT, Direction.RIGHT, Direction.LEFT, Direction.LEFT),
            (0L until 6L).map { input.next(base.copy(tick = it)) },
        )
    }

    @Test
    fun `replay headless epizody da stejny stav`() = runTest {
        val (state, episode) = recordHeadless(seed = 7L, maxTicks = 20_000)

        assertEquals(state.score, episode.summary.score)
        assertEquals(state.tick, episode.summary.ticks)
        // Porovnání celého GameState (včetně rng, duchů a časovačů) je silnější než jen skóre.
        assertEquals(state, Replay.play(episode))
    }

    @Test
    fun `replay zruseneho zaznamu skonci v ticku zruseni`() = runTest {
        val writer = StringWriter()
        val seed = 3L
        val header = EpisodeLine.Header(seed = seed, input = "random", maze = GameLogic.initial(seed).maze.rows)
        val recorder = EpisodeRecorder(header) { writer }
        val engine = GameEngine(GameLogic.initial(seed), RandomInput(seed), RealTimePacer(1.0, testScheduler.timeSource))
        val job = launch { engine.runObserved(listOf(recorder::record), observerContext = EmptyCoroutineContext) }

        advanceTimeBy(2.seconds)
        runCurrent()
        job.cancel()
        runCurrent()

        val episode = Replay.read(StringReader(writer.toString()))
        assertEquals(EndReason.CANCELLED, episode.summary.reason)
        assertEquals(engine.state.value, Replay.play(episode))
    }
}
