package cz.balat.pakman.experiment

import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.steps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/**
 * Výukový experiment (jen ve větvi `experiment/coroutine-per-ghost`, nikdy v produkčním kódu):
 * co se stane, když je každý duch vlastní coroutine s `delay`, místo aby se všichni pohnuli
 * v jednom čistém kroku `GameLogic.step`. Závěry jsou v komentářích u jednotlivých testů.
 */
class CoroutinePerGhostTest {

    /** Svět s jedním sdíleným generátorem náhody; `move` je synchronizovaný, takže nevznikají datové závody. */
    private class World(seed: Long, ghosts: Int) {
        private val random = Random(seed)
        val positions = IntArray(ghosts)

        /** Pořadí, v jakém duchové přišli na řadu; právě to určuje, kdo dostane jakou náhodu. */
        val order = mutableListOf<Int>()

        @Synchronized
        fun move(id: Int) {
            positions[id] += random.nextInt(3) - 1
            order += id
        }
    }

    /** Každý duch je jedna coroutine: čeká [period], pohne se, a tak [moves]krát. */
    private suspend fun runGhosts(world: World, ghosts: Int, moves: Int, period: Duration) = coroutineScope {
        repeat(ghosts) { id ->
            launch {
                repeat(moves) {
                    delay(period)
                    world.move(id)
                }
            }
        }
    }

    @Test
    fun `v runTest je to deterministicke, ale jen diky jednovlaknovemu plannovaci`() = runTest {
        suspend fun run(): Pair<List<Int>, List<Int>> {
            val world = World(seed = 1, ghosts = 4)
            runGhosts(world, 4, 200, 10.milliseconds)
            return world.order.toList() to world.positions.toList()
        }
        // Virtuální čas + jedno vlákno: úlohy ve stejný okamžik jdou ve stálém pořadí. Determinismus
        // tu nedává model „coroutine na entitu“, ale testovací plánovač.
        assertEquals(run(), run())
    }

    @Test
    fun `na Dispatchers Default se stejnym seedem poradi tahu lisi`() {
        // Pravděpodobnostní test: s reálnými vlákny a časovači se pořadí tahů duchů mezi běhy
        // téměř jistě liší, a tím i to, kdo dostane jaké číslo ze sdíleného generátoru.
        val orders = (1..10).map {
            runBlocking(Dispatchers.Default) {
                val world = World(seed = 1, ghosts = 4)
                runGhosts(world, 4, 200, 1.milliseconds)
                world.order.toList()
            }
        }
        assertTrue(orders.distinct().size > 1, "všech 10 běhů dalo stejné pořadí tahů")
    }

    @Test
    fun `delay nejde zrychlit ale cisty step ano`() {
        val ticks = 30
        val tick = 1.seconds / 60

        val realTime = measureTime {
            runBlocking { runGhosts(World(1, 1), ghosts = 1, moves = ticks, period = tick) }
        }
        // ×100: perioda ~167 µs, ale delay má rozlišení milisekundy, takže každý tah trvá aspoň 1 ms.
        val fast = measureTime {
            runBlocking { runGhosts(World(1, 1), ghosts = 1, moves = ticks, period = tick / 100) }
        }
        // Čistý krok čas nezná: celá minuta hry (3600 ticků) je otázkou milisekund.
        val pure = measureTime { GameLogic.initial(seed = 1).steps(3600) }

        assertTrue(realTime >= 450.milliseconds, "30 ticků po 1/60 s trvalo jen $realTime")
        assertTrue(fast >= 25.milliseconds, "zrychlení ×100 mělo trvat aspoň 30 ms, trvalo $fast")
        assertTrue(pure < realTime, "čistý step ($pure) měl být rychlejší než delay ($realTime)")
    }
}
