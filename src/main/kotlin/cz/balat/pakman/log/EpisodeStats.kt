package cz.balat.pakman.log

import cz.balat.pakman.engine.EngineEvent
import kotlinx.coroutines.flow.Flow

/**
 * Odběratel, který sčítá události jádra do [counts] podle jejich názvu. Běží souběžně s recorderem
 * nad stejným `SharedFlow`: každý odběratel dostane všechny události nezávisle na ostatních.
 */
class StatsCollector {

    /** Dosavadní počty podle názvu události; čtěte až po doběhnutí hry (zapisuje jedna coroutine). */
    val counts: Map<String, Int>
        field = mutableMapOf<String, Int>()

    /** Přečte [events] až do konce a sečte události jádra. */
    suspend fun collect(events: Flow<EngineEvent>) {
        events.collect { event ->
            if (event is EngineEvent.Ticked) {
                for (e in event.events) {
                    val name = e.name()
                    counts[name] = (counts[name] ?: 0) + 1
                }
            }
        }
    }
}
