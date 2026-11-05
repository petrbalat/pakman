package cz.balat.pakman.log

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.GameState
import cz.balat.pakman.core.Maze
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.InputSource
import cz.balat.pakman.engine.TickPacer
import cz.balat.pakman.engine.UnlimitedPacer
import java.io.Reader

/** Načtený záznam epizody: [header], kroky a [summary]. */
data class Episode(
    val header: EpisodeLine.Header,
    val steps: List<EpisodeLine.Step>,
    val summary: EpisodeLine.Summary,
)

/**
 * Přehrání záznamu: seed a akce stačí k tomu, aby vznikla identická hra (jádro je deterministické).
 * Slouží jako test determinismu a později k vizualizaci epizod v UI.
 */
object Replay {

    /** Načte JSONL ze [reader]; záznam musí mít právě jeden header a summary. */
    fun read(reader: Reader): Episode {
        val lines = reader.useLines { sequence ->
            sequence.filter { it.isNotBlank() }
                .map { EpisodeJson.decodeFromString(EpisodeLine.serializer(), it) }
                .toList()
        }
        return Episode(
            header = lines.filterIsInstance<EpisodeLine.Header>().single(),
            steps = lines.filterIsInstance<EpisodeLine.Step>(),
            summary = lines.filterIsInstance<EpisodeLine.Summary>().single(),
        )
    }

    /** Vstup, který přehraje akce záznamu; každá akce ze step řádku platí do další změny. */
    fun input(episode: Episode): InputSource {
        var next = 0
        var current: Direction? = null
        return InputSource { state ->
            val tick = state.tick + 1
            while (next < episode.steps.size && episode.steps[next].tick <= tick) {
                current = episode.steps[next++].action
            }
            current
        }
    }

    /**
     * Engine připravený přehrát [episode]: seed a bludiště ze záznamu, akce z [input]. Tempo určuje
     * [pacer] (bez čekání pro test, `RealTimePacer(speed)` pro UI); smyčku je třeba spustit s
     * `maxTicks = episode.summary.ticks`.
     */
    fun engine(episode: Episode, pacer: TickPacer): GameEngine =
        GameEngine(GameLogic.initial(episode.header.seed, Maze(episode.header.maze)), input(episode), pacer)

    /** Odehraje epizodu znovu bez čekání na čas a vrátí koncový stav (stejný jako při záznamu). */
    suspend fun play(episode: Episode): GameState =
        engine(episode, UnlimitedPacer).run(episode.summary.ticks)
}
