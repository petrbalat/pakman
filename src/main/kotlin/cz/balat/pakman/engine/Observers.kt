package cz.balat.pakman.engine

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameEvent
import cz.balat.pakman.core.GameState
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlin.coroutines.CoroutineContext

private val logger = KotlinLogging.logger {}

/** Co engine publikuje odběratelům: jeden záznam za tick a nakonec zpráva o dokončení. */
sealed interface EngineEvent {

    /**
     * Proběhl tick: [input] je směr použitý v kroku, [events] události z jádra
     * a [state] stav po kroku (`state.tick` je číslo právě odehraného ticku).
     */
    data class Ticked(val input: Direction?, val events: List<GameEvent>, val state: GameState) : EngineEvent

    /** Smyčka řádně doběhla (konec hry nebo `maxTicks`); poslední zpráva. Při zrušení nepřijde. */
    data class Finished(val state: GameState) : EngineEvent
}

/**
 * Odběratel událostí enginu (recorder, statistiky…). Tok, který dostane, končí po
 * [EngineEvent.Finished]; po jeho vyčerpání může odběratel uklidit (zavřít soubor).
 */
typealias EventObserver = suspend (events: Flow<EngineEvent>) -> Unit

/**
 * Odehraje hru jako [GameEngine.run] a souběžně s ní spustí [observers]. Vrací až po doběhnutí
 * hry **i** všech odběratelů, takže jsou záznamy uzavřené. Pád odběratele hru neshodí:
 * výjimku zaloguje [onObserverError] a hra běží dál. Odběratelé běží v [observerContext]
 * (výchozí `Dispatchers.IO`, protože zapisují na disk).
 */
suspend fun GameEngine.runObserved(
    observers: List<EventObserver>,
    maxTicks: Long = Long.MAX_VALUE,
    observerContext: CoroutineContext = Dispatchers.IO,
    onObserverError: (Throwable) -> Unit = { logger.error(it) { "Odběratel událostí selhal, hra běží dál" } },
): GameState = supervisorScope {
    // supervisorScope: pád jednoho dítěte nezruší sourozence ani tělo scope (hru). V obyčejném
    // coroutineScope by výjimka odběratele shodila celou smyčku. Výjimku proto zachytí handler.
    val handler = CoroutineExceptionHandler { _, e -> onObserverError(e) }
    observers.forEach { observer ->
        // UNDISPATCHED: coroutine běží ihned a synchronně až do prvního suspendu, tedy odběratel
        // je přihlášený k SharedFlow dřív, než smyčka odehraje první tick. S výchozím startem
        // by se mohl rozběhnout později a první události by mu uplynuly (replay = 0).
        launch(observerContext + handler, start = CoroutineStart.UNDISPATCHED) {
            // SharedFlow sám nikdy nekončí; transformWhile ho utne hned po Finished, aby odběratel skončil.
            observer(events.transformWhile { emit(it); it !is EngineEvent.Finished })
        }
    }
    // Spadlý odběratel se odhlásí od SharedFlow, takže na něj emit přestane čekat.
    // supervisorScope vrátí výsledek až poté, co všichni odběratelé dokončí.
    run(maxTicks)
}
