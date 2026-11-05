package cz.balat.pakman.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import cz.balat.pakman.core.GameState
import cz.balat.pakman.engine.EventObserver
import cz.balat.pakman.engine.GameEngine
import cz.balat.pakman.engine.runObserved
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

private val logger = KotlinLogging.logger {}

/**
 * Herní obrazovka: spustí smyčku enginu vytvořeného přes [newEngine] a vykresluje jeho stav.
 * Změna [gameId] vytvoří nový engine (restart); opuštění kompozice smyčku zruší.
 * [loopContext] určuje, kde smyčka běží; test sem dává prázdný kontext, aby běžela na testovacím dispatcheru.
 * [newObservers] dodá odběratele událostí pro danou hru (např. recorder); při restartu nebo zavření
 * okna se zruší spolu se smyčkou a recorder dopíše záznam. [maxTicks] omezuje délku hry (přehrávání
 * záznamu končí po jeho posledním ticku) a po dosažení limitu se stejně jako po konci hry zobrazí [endText].
 */
@Composable
fun GameScreen(
    gameId: Int,
    newEngine: (gameId: Int) -> GameEngine,
    loopContext: CoroutineContext = Dispatchers.Default,
    newObservers: (gameId: Int) -> List<EventObserver> = { emptyList() },
    maxTicks: Long = Long.MAX_VALUE,
    endText: String = "Konec hry! R = nová hra",
) {
    val engine = remember(gameId) { newEngine(gameId) }

    // LaunchedEffect běží na dispatcheru kompozice (Swing EDT = Dispatchers.Main). Změna klíče
    // (nový engine při restartu) starou coroutine zruší a spustí novou; opuštění kompozice
    // (zavření okna) ji zruší taky. Zrušení projde withContext až do smyčky, ta skončí
    // na nejbližším suspend pointu a finally to zaloguje.
    LaunchedEffect(engine) {
        logger.info { "Herní smyčka startuje (gameId=$gameId)" }
        try {
            // CPU práci step() přesuneme z UI vlákna na Default; na Main by běžela taky,
            // ale ukrajovala by z rozpočtu snímku.
            withContext(loopContext) { engine.runObserved(newObservers(gameId), maxTicks) }
        } finally {
            logger.info { "Herní smyčka skončila (gameId=$gameId)" }
        }
    }

    // UI vidí vždy jen nejnovější stav (conflation), přeskočené mezistavy nevadí: při zrychleném
    // přehrávání (--speed=4) engine publikuje ~240 stavů/s, UI kreslí ~60 fps a mezistavy se slévají.
    // Stav je immutable: kdyby ho engine mutoval, StateFlow by změnu nepoznal (stejná reference)
    // a UI vlákno by mohlo číst napůl změněná data.
    val state: GameState by engine.state.collectAsState()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            Hud(state)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                MazeCanvas(state)
            }
        }
        if (state.isGameOver || state.tick >= maxTicks) {
            Text(
                endText,
                modifier = Modifier.align(Alignment.Center).background(Color(0xCC000000)).padding(16.dp),
                color = Color.Yellow,
                style = MaterialTheme.typography.headlineMedium,
            )
        }
    }
}

/** Horní lišta se skóre, životy a levelem. */
@Composable
private fun Hud(state: GameState) {
    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Skóre: ${state.score}", color = Color.White)
        Text("Životy: ${state.lives}", color = Color.White)
        Text("Level: ${state.level}", color = Color.White)
    }
}
