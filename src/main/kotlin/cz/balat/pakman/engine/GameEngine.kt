package cz.balat.pakman.engine

import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameState
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Herní smyčka: čeká na tick podle [pacer], vezme vstup z [input], zavolá čistý
 * [GameLogic.step], publikuje nový stav ([state]) a události ([events]).
 * Čas řídí jen pacer, logika o něm nic neví.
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
     * Události z každého ticku a na konci [EngineEvent.Finished]. Odběratel se musí přihlásit
     * před spuštěním [run] (`replay = 0`), jinak začátek nevidí.
     */
    val events: SharedFlow<EngineEvent>
        // Na rozdíl od StateFlow se události nesmí slévat (conflation by je ztrácela), proto SharedFlow.
        // SUSPEND = backpressure: když je buffer plný, emit čeká, pomalý odběratel hru zpomalí,
        // ale nic se neztratí. Buffer vyrovná krátké výkyvy. Bez odběratelů emit nic neukládá
        // a nečeká, takže headless benchmark se nezpomalí.
        field = MutableSharedFlow(replay = 0, extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.SUSPEND)

    /**
     * Běží, dokud hra neskončí, `state.tick` nedosáhne [maxTicks] nebo není coroutine zrušena;
     * vrací koncový stav. Po každém ticku publikuje [EngineEvent.Ticked] a po řádném doběhnutí
     * [EngineEvent.Finished] (při zrušení ne). Smyčka sama nic nespouští — běží v coroutine
     * volajícího (`launch`, `runBlocking`, `runTest`), takže ji zruší zrušení jeho scope.
     * Není určena k souběžnému volání z více coroutines.
     */
    suspend fun run(maxTicks: Long = Long.MAX_VALUE): GameState {
        while (!state.value.isGameOver && state.value.tick < maxTicks) {
            // Rušení je kooperativní: RealTimePacer po skluzu nesuspenduje, proto kontrolujeme
            // i tady. Krok, který už běží, se dokončí; zastavíme se až před dalším.
            currentCoroutineContext().ensureActive()
            pacer.awaitNextTick() // suspend point: tady smyčka čeká a tady se i zruší
            val direction = input.next(state.value)
            val result = GameLogic.step(state.value, direction)
            state.value = result.state
            events.emit(EngineEvent.Ticked(direction, result.events, result.state)) // může suspendovat (backpressure)
        }
        events.emit(EngineEvent.Finished(state.value))
        return state.value
    }
}
