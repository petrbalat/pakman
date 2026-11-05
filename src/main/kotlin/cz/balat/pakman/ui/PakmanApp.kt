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
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.InputSource
import cz.balat.pakman.engine.RealTimePacer
import cz.balat.pakman.log.EpisodeLine
import cz.balat.pakman.log.EpisodeRecorder
import kotlinx.coroutines.flow.MutableStateFlow

/** Počet dp na jednu dlaždici bludiště; z něj se odvozuje velikost okna. */
private const val TILE_DP = 20

/** Namapuje klávesu na směr: šipky a WASD; jiná klávesa vrací `null`. */
fun keyToDirection(key: Key): Direction? = when (key) {
    Key.DirectionUp, Key.W -> Direction.UP
    Key.DirectionDown, Key.S -> Direction.DOWN
    Key.DirectionLeft, Key.A -> Direction.LEFT
    Key.DirectionRight, Key.D -> Direction.RIGHT
    else -> null
}

/**
 * Otevře okno hry a blokuje, dokud uživatel okno nezavře. Čte `--seed=` (výchozí 42)
 * a `--record=on|off` (výchozí off, záznam do `logs/episodes`); šipky/WASD řídí Pac-Mana,
 * `R` spustí novou hru (seed = základní seed + číslo hry).
 */
fun runUi(args: Array<String>) {
    val baseSeed = argValue(args, "seed")?.toLong() ?: 42L
    val record = argFlag(args, "record", default = false)
    val maze = GameLogic.initial(baseSeed).maze

    application {
        // Klávesnice (EDT) zapisuje do flow, engine (Default) z něj čte v každém ticku.
        val keys = remember { MutableStateFlow<Direction?>(null) }
        var gameId by remember { mutableIntStateOf(0) }

        Window(
            onCloseRequest = ::exitApplication,
            title = "Pakman",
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
                } else {
                    keyToDirection(event.key)?.let { keys.value = it } != null
                }
            },
        ) {
            MaterialTheme {
                GameScreen(
                    gameId = gameId,
                    newEngine = { id ->
                        GameEngine(GameLogic.initial(baseSeed + id), InputSource { keys.value }, RealTimePacer())
                    },
                    newObservers = { id ->
                        if (!record) {
                            emptyList()
                        } else {
                            val header = EpisodeLine.Header(seed = baseSeed + id, input = "keyboard", maze = maze.rows)
                            listOf(EpisodeRecorder.toFile(header).first::record)
                        }
                    },
                )
            }
        }
    }
}
