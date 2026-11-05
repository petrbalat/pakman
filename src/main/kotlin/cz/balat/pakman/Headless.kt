package cz.balat.pakman

import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameState
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.RandomInput
import cz.balat.pakman.engine.UnlimitedPacer
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.runBlocking
import kotlin.time.measureTimedValue

private val logger = KotlinLogging.logger {}

/** Odehraje hru náhodným hráčem bez čekání na čas, nejvýše [maxTicks] ticků; vrací koncový stav. */
suspend fun playHeadless(seed: Long, maxTicks: Long): GameState =
    GameEngine(GameLogic.initial(seed), RandomInput(seed), UnlimitedPacer).run(maxTicks)

/** Headless režim: čte `--seed=` (výchozí 42) a `--ticks=` (výchozí 100 000), odehraje hru a zaloguje výsledek. */
fun runHeadless(args: Array<String>) {
    val seed = argValue(args, "seed")?.toLong() ?: 42L
    val ticks = argValue(args, "ticks")?.toLong() ?: 100_000L
    // runBlocking blokuje aktuální vlákno: v main je to správně, uvnitř coroutine nebo UI nikdy.
    val (state, elapsed) = runBlocking { measureTimedValue { playHeadless(seed, ticks) } }
    val ticksPerSecond = (state.tick * 1e9 / elapsed.inWholeNanoseconds.coerceAtLeast(1)).toLong()
    logger.info {
        "Headless seed=$seed: tick=${state.tick}, skóre=${state.score}, level=${state.level}, " +
            "status=${state.status}, ${elapsed.inWholeMilliseconds} ms (~$ticksPerSecond ticků/s)"
    }
}
