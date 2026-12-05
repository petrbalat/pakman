package cz.balat.pakman.engine

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Testy zdrojů vstupu. */
class InputSourceTest {

    private fun GameState.atTick(tick: Long) = copy(tick = tick)

    @Test
    fun `scripted input vraci akci podle ticku a po konci null`() = runTest {
        val input = ScriptedInput(listOf(Direction.LEFT, null, Direction.UP))
        val state = GameLogic.initial(seed = 1)

        assertEquals(Direction.LEFT, input.next(state.atTick(0)))
        assertEquals(null, input.next(state.atTick(1)))
        assertEquals(Direction.UP, input.next(state.atTick(2)))
        assertEquals(null, input.next(state.atTick(3)))
    }

    @Test
    fun `keyboard input vraci aktualni hodnotu flow`() = runTest {
        val keys = MutableStateFlow<Direction?>(null)
        val input = KeyboardInput(keys)
        val state = GameLogic.initial(seed = 1)

        assertEquals(null, input.next(state))
        keys.value = Direction.UP
        assertEquals(Direction.UP, input.next(state))
        // Bez další změny platí poslední směr dál (buffer řeší Pacman.desiredDir).
        assertEquals(Direction.UP, input.next(state.atTick(1)))
        keys.value = Direction.LEFT
        assertEquals(Direction.LEFT, input.next(state.atTick(2)))
    }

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
