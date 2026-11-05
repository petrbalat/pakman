# Pakman

## Project Overview
Zjednodušený klon Pac-Mana v Kotlinu + Compose Desktop (Compose Multiplatform, desktop/JVM target). Jeden Gradle modul (root).
Účel: (1) výuka **Kotlin coroutines**, (2) prostředí pro **reinforcement learning** (Python/TensorFlow) — hra musí jít ovládat externě, běžet headless, zrychleně a deterministicky a logovat epizody.

**Zadání, architektura a fáze vývoje: [`doc/PRD.md`](doc/PRD.md)** — před prací na hře si ho přečti a drž se ho.

## Klíčové principy (detail v PRD, sekce 2)
- **Jednoduchost před robustností** — čitelný kód, neošetřovat všechny edge cases.
- **Čisté jádro** — herní logika `GameLogic.step(state, input)` je čistá funkce bez coroutines, času a UI. Coroutines řídí jen *kdy* se volá.
- **Čas = ticky** (60/s) uvnitř `GameState`; `delay` jen v `TickPacer` (real-time / zrychleně / virtuální čas v `runTest`).
- **Immutable `GameState`**, sdílený přes `StateFlow`; události přes `SharedFlow`.
- **Determinismus** — jediný zdroj náhody je seedovaný RNG ve stavu; žádný `Random.Default` ani systémový čas v logice.
- **Testy smyčky** přes `runTest` + virtuální čas, nikdy `Thread.sleep`.

## Konvence pro komentáře
- Každá veřejná třída/funkce má **KDoc** (1–3 věty).
- Inline komentáře stručně — typicky ~3 řádky (proč, ne co). Žádné dlouhé rozbory.
- U coroutine-specifických míst (dispatcher, `yield`, rušení, buffer, conflation) krátký výukový komentář s důvodem — kód slouží i jako studijní materiál.

## Rules (refactoring a styl kódu)
- **Explicit backing fields** místo dvojice `_x` + `x.asXxxFlow()`: veřejný typ je read-only (`StateFlow`/`SharedFlow`),
  zapisuje se přes `field`. Příklad: `val state: StateFlow<GameState>` + `field = MutableStateFlow(initial)` (`GameEngine`).
  Nové `private val _x` / `asStateFlow()` / `asSharedFlow()` nezavádět; i v ukázkách v PRD psát `state.value`, ne `_state.value`.
- Po refactoringu smazat nepoužité importy a ověřit `./gradlew test`.

## Tech Stack
- **Kotlin** 2.5.0 (plugin `kotlin("jvm")` + `kotlin("plugin.compose")` — Compose compiler je součástí Kotlinu, verze se drží shodná s Kotlinem)
- **Compose Multiplatform** 1.13.0 (plugin `org.jetbrains.compose`), Material 3
- **Gradle** 9.8.1 (wrapper) — nejvyšší verze podporovaná Kotlinem 2.5.0, **neupgradovat** bez ověření kompatibility
- **JDK** 25 (`kotlin { jvmToolchain(25) }`), lokálně Corretto 25 v `~/Library/Java/JavaVirtualMachines/corretto-25.0.4.1`
- **kotlinx-coroutines** 1.11.0 (`core`, `swing` = `Dispatchers.Main` pro Compose, `test`)
- **kotlinx-serialization-json** 1.13.0 (+ `kotlin("plugin.serialization")`)
- **Logování**: SLF4J 2.0.20 + Logback 1.6.8 (`src/main/resources/logback.xml`), v Kotlinu přes
  `kotlin-logging` 8.0.7 (`private val logger = KotlinLogging.logger {}`, `logger.info { }`)
- **Testy**: `kotlin("test")` + JUnit 6.1.3 (JUnit Platform) + `org.jetbrains.compose.ui:ui-test` (Compose UI testy,
  používat `androidx.compose.ui.test.v2.runComposeUiTest`; starý `runComposeUiTest` je deprecated). Opt-in
  `ExperimentalCoroutinesApi` a `ExperimentalTestApi` je zapnutý globálně pro testy (`compileTestKotlin`).

## Struktura
```
pakman/
├── settings.gradle.kts     # repozitáře, rootProject.name
├── build.gradle.kts        # pluginy, závislosti, compose.desktop.application, runHeadless/runServer
├── gradle.properties       # configuration cache, build cache, paměť daemonu
├── doc/PRD.md              # zadání a plán fází
└── src/
    ├── main/kotlin/cz/balat/pakman/
    │   ├── Main.kt         # parseMode(--mode=ui|headless|server), argValue + dispatch
    │   ├── Headless.kt     # playHeadless() + runHeadless(--seed=, --ticks=, --record=) — běh bez UI přes runBlocking
    │   ├── core/           # čistá logika (fáze 1 + 4), BEZ coroutines: Grid (Pos, Direction), Maze, GameState, GameLogic.step(),
    │   │                   #   Rng, GameEvent, Ghost (domeček, frightened), GhostAi (cíle duchů, Scatter/Chase), Rules (rychlosti, režimy); detail v doc/core.md
    │   ├── engine/         # herní smyčka (fáze 2, 5): GameEngine (state + events), TickPacer (RealTime/Unlimited),
    │   │                   #   InputSource (RandomInput), Observers (EngineEvent + runObserved v supervisorScope)
    │   ├── log/            # záznam epizod (fáze 5): EpisodeLine + EpisodeRecorder (JSONL), StatsCollector, Replay
    │   └── ui/             # Compose UI (fáze 3, 6): PakmanApp (runUi, UiConfig, okno + klávesy),
    │                       #   GameScreen (smyčka v LaunchedEffect + HUD), MazeCanvas (kreslení + tileOffset)
    ├── main/resources/logback.xml
    └── test/kotlin/cz/balat/pakman/
        ├── MainTest.kt, HeadlessTest.kt
        ├── core/           # testy jádra (TestUtil.kt = pomocníci stateOf/play/steps/frightened/withParkedPacman)
        ├── engine/         # testy smyčky přes runTest + virtuální čas (vč. událostí a odběratelů)
        ├── log/            # testy recorderu (JSONL) a replaye
        └── ui/             # čisté testy (klávesy, tileOffset, UiConfig) + Compose UI testy GameScreen (runComposeUiTest v2)
```
Cílová balíčková struktura (`cz.balat.pakman.core | engine | log | env | server | ui`) viz PRD, sekce 4.1 —
balíčky `env`, `server` vznikají postupně v příslušných fázích (`log` už existuje).
`GameEvent` žije v `core` (jádro ho produkuje), balíček `log` na něm jen závisí.
Výukový experiment „duch = coroutine s delay“ (fáze 4) žije jen ve větvi `experiment/coroutine-per-ghost`
(`src/test/.../experiment/CoroutinePerGhostTest.kt`), do masteru se nemerguje; závěr je v KDoc `GameLogic`.

## Závislosti — důležité
- **Nepoužívat** `compose.desktop.currentOs` ani další `compose.*` aliasy — od CMP 1.13 jsou deprecated.
- Používat explicitní koordináty se stejnou verzí jako plugin:
  - `org.jetbrains.compose.ui:ui`
  - `org.jetbrains.compose.foundation:foundation`
  - `org.jetbrains.compose.material3:material3`
- Artefakt `ui` obsahuje skiko runtime pro všechny desktop OS; při balení se nativní knihovny ostatních OS odstraní automaticky.

## Build Commands
```bash
./gradlew build                     # kompilace + testy
./gradlew test                      # jen testy
./gradlew run                       # UI režim (otevře okno, --mode=ui); šipky/WASD = pohyb, R = nová hra
                                    #   jiný seed: ./gradlew run --args="--mode=ui --seed=7"
./gradlew runHeadless               # headless režim (--mode=headless); jiný seed/počet ticků:
                                    #   ./gradlew runHeadless --args="--mode=headless --seed=7 --ticks=200000"
                                    #   záznam epizody do logs/episodes/*.jsonl (výchozí on; vypnout --record=off;
                                    #   v UI je výchozí off: ./gradlew run --args="--mode=ui --record=on")
                                    #   přehrání záznamu v okně (fáze 6), --speed= platí i pro ruční hru:
                                    #   ./gradlew run --args="--mode=ui --replay=logs/episodes/<soubor>.jsonl --speed=4"
./gradlew runServer                 # HTTP server pro RL (--mode=server)
./gradlew packageDistributionForCurrentOS   # nativní balíček (Dmg/Msi/Deb)
```
Na PATH není systémová Java — pokud Gradle nenajde JVM, nastav
`JAVA_HOME=/Users/balat/Library/Java/JavaVirtualMachines/corretto-25.0.4.1/Contents/Home`.

## Konfigurace aplikace
- `mainClass = "cz.balat.pakman.MainKt"` (proměnná `mainClassName` v `build.gradle.kts`, sdílí ji `run` i `runHeadless`/`runServer`).
- Režim se volí argumentem `--mode=ui|headless|server` (výchozí `ui`); `headless` je hotový (fáze 2), `server` je zatím jen stub (fáze 7).
- `nativeDistributions`: `packageName = "pakman"`, `packageVersion = "1.0.0"`.
