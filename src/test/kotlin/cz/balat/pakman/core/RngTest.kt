package cz.balat.pakman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Testy seedovaného generátoru náhody. */
class RngTest {

    private fun sequence(seed: Long, count: Int, bound: Int): List<Int> {
        var rng = Rng(seed)
        return List(count) {
            val (value, next) = rng.nextInt(bound)
            rng = next
            value
        }
    }

    @Test
    fun `stejny seed dava stejnou posloupnost`() {
        assertEquals(sequence(42, 100, 1000), sequence(42, 100, 1000))
    }

    @Test
    fun `jiny seed dava jinou posloupnost`() {
        assertNotEquals(sequence(1, 100, 1000), sequence(2, 100, 1000))
    }

    @Test
    fun `hodnoty jsou v intervalu 0 az bound`() {
        assertTrue(sequence(7, 1000, 3).all { it in 0 until 3 })
    }

    @Test
    fun `generator je neměnny a vraci novy stav`() {
        val rng = Rng(5)
        val (first, next) = rng.nextLong()
        assertEquals(first, rng.nextLong().first) // původní generátor se nezměnil
        assertNotEquals(rng, next)
    }
}
