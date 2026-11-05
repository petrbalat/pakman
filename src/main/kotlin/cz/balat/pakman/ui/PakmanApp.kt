package cz.balat.pakman.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import cz.balat.pakman.argFlag
import cz.balat.pakman.argValue
import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameLogic
import cz.balat.pakman.core.Maze
import cz.balat.pakman.core.Rules
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.InputSource
import cz.balat.pakman.engine.RealTimePacer
import cz.balat.pakman.log.Episode
import cz.balat.pakman.log.EpisodeLine
import cz.balat.pakman.log.EpisodeRecorder
import cz.balat.pakman.log.Replay
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.file.Files
import java.nio.file.Path

private val logger = KotlinLogging.logger {}

/** Počet dp na jednu dlaždici bludiště; z něj se odvozuje velikost okna. */
private const val TILE_DP = 20

/**
 * Nastavení UI režimu z argumentů: [seed] první hry, [speed] jako násobek reálného tempa,
 * [record] zapíná záznam epizody a [replay] je soubor záznamu k přehrání (`null` = ruční hra).
 */
data class UiConfig(val seed: Long, val speed: Double, val record: Boolean, val replay: Path?)

/**
 * Přečte `--seed=` (výchozí 42), `--speed=` (výchozí 1.0, musí být kladná), `--record=on|off`
 * (výchozí off) a `--replay=<soubor>`. Při přehrávání je záznam vždy vypnutý, aby replay
 * nevytvářel další soubory.
 */
fun parseUiConfig(args: Array<String>): UiConfig {
    val replay = argValue(args, "replay")?.let { Path.of(it) }
    val speed = argValue(args, "speed")?.toDouble() ?: Rules.SPEED
    // Nulová rychlost by dala nekonečně dlouhý tick a smyčka by navždy čekala.
    require(speed > 0) { "Argument --speed musí být kladný, ne $speed" }
    return UiConfig(
        seed = argValue(args, "seed")?.toLong() ?: 42L,
        speed = speed,
        record = replay == null && argFlag(args, "record", default = false),
        replay = replay,
    )
}

/** Namapuje klávesu na směr: šipky a WASD; jiná klávesa vrací `null`. */
fun keyToDirection(key: Key): Direction? = when (key) {
    Key.DirectionUp, Key.W -> Direction.UP
    Key.DirectionDown, Key.S -> Direction.DOWN
    Key.DirectionLeft, Key.A -> Direction.LEFT
    Key.DirectionRight, Key.D -> Direction.RIGHT
    else -> null
}

/**
 * Otevře okno hry a blokuje, dokud uživatel okno nezavře. Čte `--seed=` (výchozí 42),
 * `--speed=` (násobek tempa, výchozí 1.0), `--record=on|off` (výchozí off, záznam do `logs/episodes`)
 * a `--replay=<soubor>` (přehraje záznam, viz [parseUiConfig]). Šipky/WASD řídí Pac-Mana
 * (při přehrávání se ignorují), `R` spustí novou hru (seed = základní seed + číslo hry)
 * nebo přehrávání od začátku.
 */
fun runUi(args: Array<String>) {
    val config = parseUiConfig(args)
    // Soubor se čte jednou před otevřením okna; Replay.read ho sám zavře.
    val episode: Episode? = config.replay?.let { file ->
        Files.newBufferedReader(file).let(Replay::read).also {
            logger.info { "Přehrávám ${file.toAbsolutePath()}: seed=${it.header.seed}, ${it.summary.ticks} ticků" }
        }
    }
    val maze = episode?.let { Maze(it.header.maze) } ?: Maze.classic()

    application {
        // Klávesnice (EDT) zapisuje do flow, engine (Default) z něj čte v každém ticku.
        val keys = remember { MutableStateFlow<Direction?>(null) }
        var gameId by remember { mutableIntStateOf(0) }

        Window(
            onCloseRequest = ::exitApplication,
            title = windowTitle(config),
            state = rememberWindowState(
                width = (maze.width * TILE_DP).dp,
                height = (maze.height * TILE_DP + 60).dp,
            ),
            onKeyEvent = { event ->
                if (event.type != KeyEventType.KeyDown) return@Window false
                if (event.key == Key.R) {
                    keys.value = null
                    gameId++
                    true
                } else if (episode != null) {
                    false // přehrávání: směr určuje záznam, ne klávesnice
                } else {
                    keyToDirection(event.key)?.let { keys.value = it } != null
                }
            },
        ) {
            MaterialTheme {
                GameScreen(
                    gameId = gameId,
                    newEngine = { id ->
                        // Stejná smyčka a pacer, jen jiný zdroj vstupu: klávesnice nebo záznam.
                        if (episode != null) {
                            Replay.engine(episode, RealTimePacer(config.speed))
                        } else {
                            GameEngine(
                                GameLogic.initial(config.seed + id),
                                InputSource { keys.value },
                                RealTimePacer(config.speed),
                            )
                        }
                    },
                    newObservers = { id ->
                        if (!config.record) {
                            emptyList()
                        } else {
                            val header = EpisodeLine.Header(seed = config.seed + id, input = "keyboard", maze = maze.rows)
                            listOf(EpisodeRecorder.toFile(header).first::record)
                        }
                    },
                    maxTicks = episode?.summary?.ticks ?: Long.MAX_VALUE,
                    endText = if (episode != null) "Konec záznamu! R = přehrát znovu" else "Konec hry! R = nová hra",
                )
            }
        }
    }
}

/** Titulek okna; při přehrávání obsahuje název souboru a rychlost. */
private fun windowTitle(config: UiConfig): String =
    config.replay?.let { "Pakman — replay ${it.fileName} (×${config.speed})" } ?: "Pakman"
