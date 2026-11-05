package cz.balat.pakman.log

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameState
import cz.balat.pakman.core.Rules
import cz.balat.pakman.engine.EngineEvent
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.Writer
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val logger = KotlinLogging.logger {}

/**
 * Zapisuje epizodu jako JSONL do writeru z [open]: header, kroky (jen tick s událostí nebo
 * změnou akce) a summary. Je to odběratel `GameEngine.events`, viz [record]. [name] jen popisuje
 * záznam v diagnostickém logu.
 */
class EpisodeRecorder(
    private val header: EpisodeLine.Header,
    private val name: String = "záznam",
    private val open: () -> Writer,
) {

    /**
     * Přečte [events] až do [EngineEvent.Finished] a zapíše je. Blokující zápis na disk patří na
     * `Dispatchers.IO` (volající ho zvolí v `runObserved`), aby neblokoval Default ani Main.
     * Při zrušení nebo chybě dopíše summary `CANCELLED` a writer vždy zavře.
     */
    suspend fun record(events: Flow<EngineEvent>) {
        val writer = open()
        logger.info { "Záznam epizody otevřen: $name" }
        var lines = 0
        fun write(line: EpisodeLine) {
            writer.write(EpisodeJson.encodeToString(EpisodeLine.serializer(), line))
            writer.write("\n")
            lines++
        }
        var last: GameState? = null
        var reason: EndReason? = null
        try {
            write(header)
            var lastInput: Direction? = null
            var lastScore = 0
            events.collect { event ->
                when (event) {
                    is EngineEvent.Ticked -> {
                        last = event.state
                        if (event.events.isNotEmpty() || event.input != lastInput) {
                            val state = event.state
                            write(
                                EpisodeLine.Step(
                                    tick = state.tick,
                                    action = event.input,
                                    reward = state.score - lastScore,
                                    score = state.score,
                                    lives = state.lives,
                                    events = event.events.map { it.name() },
                                ),
                            )
                        }
                        lastInput = event.input
                        lastScore = event.state.score
                    }

                    is EngineEvent.Finished -> {
                        val end = if (event.state.isGameOver) EndReason.GAME_OVER else EndReason.TICK_LIMIT
                        reason = end
                        write(summary(event.state, end))
                    }
                }
            }
        } finally {
            // Ve zrušené coroutine by každé suspend volání hned hodilo CancellationException.
            // NonCancellable dovolí soubor dopsat a zavřít i při zrušení (restart, zavření okna).
            withContext(NonCancellable) {
                // Chyby tady jen ztlumíme, aby nepřebily původní příčinu (např. selhání zápisu).
                if (reason == null) try { write(summary(last, EndReason.CANCELLED)) } catch (_: IOException) {}
                try { writer.close() } catch (_: IOException) {}
                logger.info { "Záznam epizody uzavřen: $name, $lines řádků, důvod ${reason ?: EndReason.CANCELLED}" }
            }
        }
    }

    /** Summary ze [state]; bez jediného ticku (zrušeno hned na začátku) jsou hodnoty výchozí. */
    private fun summary(state: GameState?, reason: EndReason): EpisodeLine.Summary =
        EpisodeLine.Summary(
            ticks = state?.tick ?: 0,
            score = state?.score ?: 0,
            level = state?.level ?: 1,
            lives = state?.lives ?: Rules.START_LIVES,
            reason = reason,
        )

    companion object {
        private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")

        /** Výchozí adresář pro ukládání záznamů epizod. */
        val DEFAULT_DIR: Path = Path.of("logs", "episodes")

        /**
         * Recorder zapisující do `<dir>/<čas>-<seed>.jsonl`; adresář se vytvoří při otevření.
         * Vrací recorder a cestu k souboru.
         */
        fun toFile(header: EpisodeLine.Header, dir: Path = DEFAULT_DIR): Pair<EpisodeRecorder, Path> {
            val file = dir.resolve("${LocalDateTime.now().format(TIMESTAMP)}-${header.seed}.jsonl")
            val recorder = EpisodeRecorder(header, file.toString()) {
                Files.createDirectories(dir)
                Files.newBufferedWriter(file)
            }
            return recorder to file
        }
    }
}
