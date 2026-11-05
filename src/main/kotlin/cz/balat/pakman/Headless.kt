package cz.balat.pakman

import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameState
import cz.balat.pakman.core.Maze
import cz.balat.pakman.engine.EventObserver
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.RandomInput
import cz.balat.pakman.engine.UnlimitedPacer
import cz.balat.pakman.engine.runObserved
import cz.balat.pakman.log.EpisodeLine
import cz.balat.pakman.log.EpisodeRecorder
import cz.balat.pakman.log.StatsCollector
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.CoroutineContext
import kotlin.time.measureTimedValue

private val logger = KotlinLogging.logger {}

/**
 * Odehraje hru náhodným hráčem bez čekání na čas, nejvýše [maxTicks] ticků; vrací koncový stav.
 * Události dostanou [observers] (běží v [observerContext]), hra počká, až dočtou.
 */
suspend fun playHeadless(
    seed: Long,
    maxTicks: Long,
    observers: List<EventObserver> = emptyList(),
    observerContext: CoroutineContext = Dispatchers.IO,
): GameState =
    GameEngine(GameLogic.initial(seed), RandomInput(seed), UnlimitedPacer)
        .runObserved(observers, maxTicks, observerContext)

/**
 * Headless režim: čte `--seed=` (výchozí 42), `--ticks=` (výchozí 100 000) a `--record=on|off`
 * (výchozí on, záznam do `logs/episodes`), odehraje hru a zaloguje výsledek se statistikami.
 */
fun runHeadless(args: Array<String>) {
    val seed = argValue(args, "seed")?.toLong() ?: 42L
    val ticks = argValue(args, "ticks")?.toLong() ?: 100_000L
    val stats = StatsCollector()
    val recording = if (argFlag(args, "record", default = true)) {
        EpisodeRecorder.toFile(EpisodeLine.Header(seed = seed, input = "random", maze = Maze.classic().rows))
    } else {
        null
    }
    val observers = listOfNotNull(stats::collect, recording?.first?.let { it::record })
    // runBlocking blokuje aktuální vlákno: v main je to správně, uvnitř coroutine nebo UI nikdy.
    val (state, elapsed) = runBlocking { measureTimedValue { playHeadless(seed, ticks, observers) } }
    val ticksPerSecond = (state.tick * 1e9 / elapsed.inWholeNanoseconds.coerceAtLeast(1)).toLong()
    logger.info {
        "Headless seed=$seed: tick=${state.tick}, skóre=${state.score}, level=${state.level}, " +
            "lives=${state.lives}, ${elapsed.inWholeMilliseconds} ms (~$ticksPerSecond ticků/s)"
    }
    logger.info { "Statistiky: ${stats.counts}" }
    recording?.second?.let { logger.info { "Záznam epizody: $it" } }
}
