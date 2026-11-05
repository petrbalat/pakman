package cz.balat.pakman.engine

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Testy zdrojů vstupu. */
class InputSourceTest {

    private fun GameState.atTick(tick: Long) = copy(tick = tick)

    @Test
    fun `random input se stejnym seedem davaji stejnou posloupnost`() = runTest {
        val state = GameLogic.initial(seed = 1)
        suspend fun sequence(seed: Long): List<Direction?> {
            val input = RandomInput(seed)
            return (0L until 500L).map { tick -> input.next(state.atTick(tick)) }
        }

        assertEquals(sequence(5), sequence(5))
        assertNotNull(sequence(5).first())
    }
}
