package cz.balat.pakman.ui

import androidx.compose.ui.input.key.Key
import cz.balat.pakman.core.Direction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Testy mapování kláves na směry. */
class KeysTest {

    @Test
    fun `sipky mapuji na smery`() {
        assertEquals(Direction.UP, keyToDirection(Key.DirectionUp))
        assertEquals(Direction.DOWN, keyToDirection(Key.DirectionDown))
        assertEquals(Direction.LEFT, keyToDirection(Key.DirectionLeft))
        assertEquals(Direction.RIGHT, keyToDirection(Key.DirectionRight))
    }

    @Test
    fun `wasd mapuje na smery`() {
        assertEquals(Direction.UP, keyToDirection(Key.W))
        assertEquals(Direction.LEFT, keyToDirection(Key.A))
        assertEquals(Direction.DOWN, keyToDirection(Key.S))
        assertEquals(Direction.RIGHT, keyToDirection(Key.D))
    }

    @Test
    fun `jina klavesa nema smer`() {
        assertNull(keyToDirection(Key.R))
        assertNull(keyToDirection(Key.Spacebar))
    }
}
