package cz.balat.pakman

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Testy headless běhu. */
class HeadlessTest {

    @Test
    fun `headless odehraje pozadovany pocet ticku bez posunu casu`() = runTest {
        val state = playHeadless(seed = 3, maxTicks = 5_000)

        // Náhodný hráč může v 5000 ticích přijít o všechny životy, pak hra skončí dřív.
        assertTrue(state.tick == 5_000L || state.isGameOver, "tick ${state.tick}, lives ${state.lives}")
        assertEquals(0, testScheduler.currentTime)
    }

    @Test
    fun `stejny seed da stejny stav`() = runTest {
        assertEquals(playHeadless(7, 5_000), playHeadless(7, 5_000))
    }

    @Test
    fun `argFlag cte on a off a pri jine hodnote selze`() {
        assertEquals(true, argFlag(arrayOf("--record=on"), "record", default = false))
        assertEquals(false, argFlag(arrayOf("--record=off"), "record", default = true))
        assertEquals(true, argFlag(emptyArray(), "record", default = true))
        assertFailsWith<IllegalStateException> { argFlag(arrayOf("--record=maybe"), "record", default = true) }
    }

    @Test
    fun `argValue cte hodnotu argumentu`() {
        val args = arrayOf("--mode=headless", "--seed=7")
        assertEquals("7", argValue(args, "seed"))
        assertEquals(null, argValue(args, "ticks"))
    }
}
