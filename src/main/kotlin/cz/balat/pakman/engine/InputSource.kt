package cz.balat.pakman.engine

import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.GameState
import cz.balat.pakman.core.Rng
import kotlinx.coroutines.flow.StateFlow

/**
 * Odkud engine bere směr pro Pac-Mana. Je `suspend`, aby šlo čekat i na externího agenta
 * nebo klávesnici; `null` znamená „nic nestisknuto“.
 */
fun interface InputSource {
    /** Požadovaný směr pro tick, který se právě chystá ze [state]. */
    suspend fun next(state: GameState): Direction?
}

/**
 * Přehraje předem daný skript: akce na indexu `i` platí pro tick `i`; po konci skriptu `null`.
 * Stejný formát (akce podle ticku) bude potřebovat replay ve fázi 5.
 */
class ScriptedInput(private val actions: List<Direction?>) : InputSource {
    override suspend fun next(state: GameState): Direction? = actions.getOrNull(state.tick.toInt())
}

/**
 * Vstup z klávesnice: v každém ticku vrátí poslední směr, který UI zapsalo do [keys].
 * `null` = zatím nic nestisknuto.
 */
class KeyboardInput(private val keys: StateFlow<Direction?>) : InputSource {
    // Jen čteme `.value` (vzorkování v ticku), nesbíráme `collect`: klávesa stisknutá mezi ticky
    // se projeví v dalším. StateFlow je thread-safe, takže zápis z EDT a čtení z Default stačí.
    // Opakované vracení stejného směru nevadí, Pacman.desiredDir je buffer.
    override suspend fun next(state: GameState): Direction? = keys.value
}

/**
 * Náhodný hráč: každých [changeEvery] ticků zvolí nový směr ze seedovaného [Rng].
 * Seed (ne `Random.Default`) dělá headless běh reprodukovatelný.
 */
class RandomInput(seed: Long, private val changeEvery: Int = 32) : InputSource {
    // Měnitelný stav je tu v pořádku: není součástí GameState a patří jedinému enginu.
    private var rng = Rng(seed)
    private var current: Direction? = null

    override suspend fun next(state: GameState): Direction? {
        if (state.tick % changeEvery == 0L) {
            val (index, nextRng) = rng.nextInt(Direction.entries.size)
            rng = nextRng
            current = Direction.entries[index]
        }
        return current
    }
}
