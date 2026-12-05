package cz.balat.pakman.engine

import cz.balat.pakman.core.Rules
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Určuje tempo herní smyčky: [awaitNextTick] se vrátí, až je čas na další tick.
 * Jediné místo v enginu, které pracuje s (případně virtuálním) časem.
 */
fun interface TickPacer {
    /** Počká do začátku dalšího ticku. */
    suspend fun awaitNextTick()
}

/**
 * Tempo reálného času: [Rules.TICKS_PER_SECOND] ticků za sekundu vynásobených [speed].
 * V `runTest` je `delay` virtuální, takže test proběhne okamžitě; [timeSource] pak musí být
 * `testScheduler.timeSource`.
 */
class RealTimePacer(
    speed: Double = Rules.SPEED,
    // Injektovaný zdroj času: s TimeSource.Monotonic by se v testu míchal reálný a virtuální čas.
    private val timeSource: TimeSource = TimeSource.Monotonic,
) : TickPacer {

    private val tickDuration = 1.seconds / Rules.TICKS_PER_SECOND / speed

    // Plánovaný čas dalšího ticku; vzniká až při prvním čekání, ne v konstruktoru, jinak by
    // pacer vytvořený dlouho před spuštěním smyčky „dohánějící“ dávkou ticků.
    private var next: TimeMark? = null

    override suspend fun awaitNextTick() {
        val target = (next ?: timeSource.markNow()) + tickDuration
        next = target
        // Absolutní rozvrh: pomalý tick se dožene a drift se nekumuluje (na rozdíl od delay(16)).
        // Záporná hodnota = jsme pozadu; delay(≤ 0) se vrátí hned a bez suspendu.
        delay(-target.elapsedNow())
    }
}

/** Bez čekání: každý tick následuje hned po předchozím (headless běh, benchmark, RL). */
object UnlimitedPacer : TickPacer {
    override suspend fun awaitNextTick() {
        // yield nečeká na čas, jen pustí ke slovu ostatní coroutines na dispatcheru
        // a je to suspend point, ve kterém se smyčka dozví o zrušení.
        yield()
    }
}
