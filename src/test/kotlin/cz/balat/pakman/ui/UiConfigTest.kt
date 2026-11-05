package cz.balat.pakman.ui

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Testy parsování argumentů UI režimu. */
class UiConfigTest {

    @Test
    fun `bez argumentu plati vychozi hodnoty`() {
        val config = parseUiConfig(emptyArray())

        assertEquals(42L, config.seed)
        assertEquals(1.0, config.speed)
        assertFalse(config.record)
        assertNull(config.replay)
    }

    @Test
    fun `replay a speed se naparsuji`() {
        val config = parseUiConfig(arrayOf("--mode=ui", "--replay=logs/x.jsonl", "--speed=4", "--seed=7"))

        assertEquals(Path.of("logs/x.jsonl"), config.replay)
        assertEquals(4.0, config.speed)
        assertEquals(7L, config.seed)
    }

    @Test
    fun `speed plati i pri rucni hre a record jde zapnout`() {
        val config = parseUiConfig(arrayOf("--speed=0.5", "--record=on"))

        assertEquals(0.5, config.speed)
        assertTrue(config.record)
    }

    @Test
    fun `pri prehravani se zaznam nenahrava`() {
        val config = parseUiConfig(arrayOf("--replay=logs/x.jsonl", "--record=on"))

        assertFalse(config.record)
    }

    @Test
    fun `nulova nebo zaporna rychlost vyhodi vyjimku`() {
        assertFailsWith<IllegalArgumentException> { parseUiConfig(arrayOf("--speed=0")) }
        assertFailsWith<IllegalArgumentException> { parseUiConfig(arrayOf("--speed=-2")) }
    }
}
