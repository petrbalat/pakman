package cz.balat.pakman.engine

import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameState
import cz.balat.pakman.core.StepResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Herní smyčka: čeká na tick podle [pacer], vezme vstup z [input], zavolá čistý
 * [GameLogic.step] a publikuje nový stav. Čas řídí jen pacer, logika o něm nic neví.
 */
class GameEngine(
    initial: GameState,
    private val input: InputSource,
    private val pacer: TickPacer,
) {

    /** Poslední stav hry; ten je immutable, takže ho lze bezpečně sdílet mezi coroutines. */
    val state: StateFlow<GameState>
        field = MutableStateFlow(initial)

    /**
     * Běží, dokud hra neskončí, `state.tick` nedosáhne [maxTicks] nebo není coroutine zrušena;
     * vrací koncový stav. Smyčka sama nic nespouští — běží v coroutine volajícího
     * (`launch`, `runBlocking`, `runTest`), takže ji zruší zrušení jeho scope.
     * Není určena k souběžnému volání z více coroutines.
     */
    suspend fun run(maxTicks: Long = Long.MAX_VALUE): GameState {
        while (!state.value.isGameOver && state.value.tick < maxTicks) {
            // Rušení je kooperativní: RealTimePacer po skluzu nesuspenduje, proto kontrolujeme
            // i tady. Krok, který už běží, se dokončí; zastavíme se až před dalším.
            currentCoroutineContext().ensureActive()
            pacer.awaitNextTick() // suspend point: tady smyčka čeká a tady se i zruší
            val result: StepResult = GameLogic.step(state.value, input.next(state.value))
            state.value = result.state
        }
        return state.value
    }
}
