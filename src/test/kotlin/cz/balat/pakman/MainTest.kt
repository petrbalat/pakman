package cz.balat.pakman

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Smoke testy fáze 0: parsování argumentů a funkční kotlinx-coroutines-test. */
class MainTest {

    @Test
    fun `bez argumentu je vychozi rezim UI`() {
        assertEquals(Mode.UI, parseMode(emptyArray()))
    }

    @Test
    fun `rezim se cte z argumentu mode`() {
        assertEquals(Mode.HEADLESS, parseMode(arrayOf("--mode=headless")))
        assertEquals(Mode.SERVER, parseMode(arrayOf("--foo", "--mode=server")))
    }

    @Test
    fun `runTest pouziva virtualni cas`() = runTest {
        // delay v runTest nečeká reálně — jen posune virtuální hodiny scheduleru.
        delay(10_000)
        assertEquals(10_000, testScheduler.currentTime)
    }
}
