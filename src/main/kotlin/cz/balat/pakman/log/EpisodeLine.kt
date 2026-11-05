package cz.balat.pakman.log

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameEvent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Jeden řádek JSONL záznamu epizody; typ řádku určuje pole `type`. */
@Serializable
sealed interface EpisodeLine {

    /**
     * První řádek: [seed] a [maze] (řádky mapy) stačí k přehrání, [input] jen popisuje zdroj
     * vstupu (např. `random`).
     */
    @Serializable
    @SerialName("header")
    data class Header(
        val version: String = FORMAT_VERSION,
        val seed: Long,
        val input: String,
        val maze: List<String>,
    ) : EpisodeLine

    /**
     * Tick, ve kterém se stala událost nebo změnila akce. [action] platí od tohoto ticku do další
     * změny, [reward] je přírůstek skóre v tomto ticku, [events] jsou názvy událostí z jádra.
     */
    @Serializable
    @SerialName("step")
    data class Step(
        val tick: Long,
        val action: Direction?,
        val reward: Int,
        val score: Int,
        val lives: Int,
        val events: List<String>,
    ) : EpisodeLine

    /** Poslední řádek: výsledek epizody a [reason], proč skončila. */
    @Serializable
    @SerialName("summary")
    data class Summary(
        val ticks: Long,
        val score: Int,
        val level: Int,
        val lives: Int,
        val reason: EndReason,
    ) : EpisodeLine

    companion object {
        /** Verze formátu záznamu. */
        const val FORMAT_VERSION = "1.0.0"
    }
}

/** Proč epizoda skončila. */
enum class EndReason {
    /** Došly životy. */
    GAME_OVER,

    /** Smyčka doběhla do limitu ticků. */
    TICK_LIMIT,

    /** Smyčka byla zrušena (restart, zavření okna). */
    CANCELLED,
}

/** JSON konfigurace záznamu; výchozí hodnoty se zapisují, aby bylo `version` v každém headeru. */
val EpisodeJson: Json = Json { encodeDefaults = true }

/** Název události do logu, např. `PelletEaten`. */
fun GameEvent.name(): String = this::class.simpleName!!
