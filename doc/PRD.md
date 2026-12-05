# Pakman — Product Requirements Document

> Verze: 1.0 · Datum: 2026-12-05 · Autor: balat

## 1. Účel a cíle

Pakman je **zjednodušený klon Pac-Mana** v Kotlinu + Compose Desktop. Projekt má dva účely:

1. **Výuka Kotlin coroutines** — každá fáze vývoje je navržená tak, aby procvičila konkrétní
   skupinu konceptů (suspend, structured concurrency, cancellation, Flow, Channel, `select`,
   dispatchery, testování s virtuálním časem…).
2. **Prostředí pro reinforcement learning** — hotová hra poslouží jako „gym“ prostředí,
   nad kterým se bude v Pythonu (TensorFlow) trénovat agent. Hra proto musí jít ovládat
   programově, běžet bez UI, běžet zrychleně, být deterministická a logovat průběh.

### 1.1 Cíle
| # | Cíl | Měřítko |
|---|-----|---------|
| G1 | Hratelná hra v okně, která se chová „jako originál“ (60 ticků/s, rychlosti, režimy duchů) | ruční hraní |
| G2 | Herní smyčka v coroutines, spustitelná v testu s virtuálním časem | `runTest` testy prochází za < 1 s reálného času |
| G3 | Zrychlený headless běh | ≥ 50 000 ticků/s na jednom jádru (orientačně) |
| G4 | Determinismus | stejný `seed` + stejné akce ⇒ bit po bitu stejný výsledek |
| G5 | Externí ovládání (Gym-like API) | Python klient odehraje epizodu náhodným agentem |
| G6 | Logování epizod | JSONL záznam, ze kterého jde epizodu přehrát (replay) |
| G7 | Čitelný, okomentovaný kód | každá třída a funkce má KDoc |

### 1.2 Mimo rozsah (non-goals)
- Pixelově přesná replika originálu (pre-turn/cornering, zpomalení při jedení teček, „Elroy“ režim,
  přesná logika ghost house, ovoce, intermise, originální bugy).
- Zvuk, high-score persistence, menu, nastavení v UI.
- Samotný trénink v TensorFlow — to bude samostatný dokument (`doc/PRD-rl.md`).
- Robustní ošetření edge cases (viz principy níže).

## 2. Principy návrhu

1. **Jednoduchost před robustností.** Upřednostnit čitelný kód před ošetřováním všech okrajových
   stavů. Nevalidní vstup smí klidně vyhodit výjimku. Žádné předčasné optimalizace.
2. **Čisté jádro, coroutines kolem.** Herní logika je **čistá funkce bez coroutines, bez času,
   bez UI**: `step(state, input) -> StepResult`. Coroutines řídí *kdy* se `step` volá, ne *co* dělá.
3. **Čas = ticky, ne `delay`.** Všechny herní časovače (scatter/chase, frightened, vypouštění
   duchů) se počítají v ticích uvnitř `GameState`. `delay` se používá **jen** v pacingu smyčky.
   To je předpoklad determinismu i zrychlení.
4. **Neměnný stav.** `GameState` je immutable `data class`. Bezpečně se sdílí mezi coroutines
   přes `StateFlow`, snadno se loguje i porovnává v testech.
5. **Explicitní náhoda.** Jediný zdroj náhody je seedovaný generátor uvnitř stavu
   (např. `seed` + čítač). Nikdy `Random.Default` ani systémový čas v logice.
6. **Závislosti injektované zvenku.** Pacer (tempo), zdroj vstupu, zdroj času a logger se
   předávají konstruktorem ⇒ stejný engine běží v UI, v testu, headless i pro RL.

### 2.1 Konvence komentářů
- Každá veřejná třída, rozhraní a funkce má **KDoc** (1–3 věty: k čemu slouží, co vrací).
- Inline komentáře stručně (~3 řádky), vysvětlují **proč**, ne co (viz `AGENTS.md`).
- Místa, kde se děje něco „coroutinového“ (volba dispatcheru, `yield`, rušení, buffer,
  conflation), mají krátký **výukový komentář** s důvodem — kód slouží zároveň jako studijní materiál.

```kotlin
/**
 * Počká do začátku dalšího ticku podle zvolené rychlosti.
 * V `runTest` je `delay` virtuální, takže test proběhne okamžitě.
 */
override suspend fun awaitNextTick() {
    next += tickDuration / speed
    // Záporná hodnota = jsme pozadu; delay se vrátí hned a tím dožene skluz.
    delay(-next.elapsedNow())
}
```

## 3. Herní pravidla (zjednodušená)

| Prvek | Pravidlo |
|-------|----------|
| Bludiště | Klasické 28 × 31 dlaždic (vlastní layout ve stylu arkádového), definované textově (`#` zeď, `.` tečka, `o` power pellet, `-` dveře domečku, mezera = prázdno, `P` start Pac-Mana, `G` start ducha). Tunel vlevo/vpravo se teleportuje. |
| Tick | 60 ticků/s (originál ~60,6 Hz). |
| Pohyb | Po dlaždicích. Entita se posune o 1 dlaždici každých *N* ticků (viz rychlosti). UI pozici mezi dlaždicemi interpoluje. |
| Pac-Man | Drží „požadovaný směr“ (buffer) a zatočí, jakmile to jde. Ve zdi stojí. |
| Rychlosti (ticky/dlaždice) | Pac-Man 8 (7,5 dl/s), duch 9, duch frightened 16, duch v tunelu 16. Každý další level −1 tick (min. 5 pro Pac-Mana a ducha; 16 se s levelem nemění). Rychlost se mění jen na středu dlaždice. |
| Body | tečka 10, power pellet 50, duchové za jeden power pellet 200/400/800/1600. |
| Životy | 3. Po smrti reset pozic a časovačů (bez pauzy), tečky zůstávají; po posledním životě game over. |
| Level | Po snědení všech teček nový level (reset teček, pozic a časovačů, vyšší rychlost, kratší frightened). |
| Režimy duchů | Střídání Scatter/Chase podle tabulky v ticích (7 s / 20 s / 7 s / 20 s / 5 s / 20 s / 5 s / ∞); během Frightened tabulka stojí. Power pellet ⇒ Frightened 6 s (každý level o 1 s méně, minimum 1 s). Při změně režimu i po power pelletu aktivní duchové otočí směr. |
| AI duchů | Klasické cílové dlaždice: Blinky (Pac-Man), Pinky (4 před), Inky (vektor od Blinkyho), Clyde (Pac-Man / roh, pokud blíž než 8). Na křižovatce volí směr s nejmenší vzdáleností k cíli, nesmí se otočit. Frightened = náhodný směr ze seedovaného RNG. |
| Domeček | Duchové vycházejí podle časovače v ticích (0 / 2 / 4 / 6 s), dveřmi na dlaždici nad nimi; zpět do domečku už aktivní duch nevstoupí. Snědený duch se teleportuje do domečku a po 3 s vyjde (zjednodušení „očí“). |
| Kolize | Stejná dlaždice **nebo** prohození dlaždic během ticku (aby se neprošli skrz sebe); dlaždice entity = výchozí do poloviny přechodu, pak cílová. Vyčištění bludiště má ve stejném ticku přednost před kolizí. |

## 4. Architektura

### 4.1 Balíčky (jeden Gradle modul)
```
src/main/kotlin/cz/balat/pakman/
├── core/      # čistá logika: Maze, GameState, Direction, GameEvent, GameLogic.step(), ghost AI — BEZ coroutines
├── engine/    # GameEngine (herní smyčka), TickPacer, InputSource, GameCommand
├── log/       # EpisodeRecorder (JSONL), Replay (závisí na core.GameEvent)
├── env/       # PacmanEnv (reset/step), Observation, Reward, VectorEnv
├── server/    # HTTP API nad PacmanEnv (Ktor)
├── ui/        # Compose: GameScreen, MazeCanvas, klávesnice
└── Main.kt    # parsování argumentů, volba režimu (ui | headless | server)
python/
└── pakman_env.py   # gymnasium.Env wrapper nad HTTP API
```
> Po přesunu `Main.kt` do balíčku upravit `compose.desktop.application.mainClass`
> na `cz.balat.pakman.MainKt`.

```mermaid
flowchart LR
    subgraph core["core (čisté funkce)"]
        GS["GameState"] --> STEP["GameLogic.step()"]
        STEP --> SR["StepResult(state, events)"]
    end
    subgraph engine["engine (coroutines)"]
        LOOP["GameEngine.run()"] --> STEP
        PACER["TickPacer"] --> LOOP
        INPUT["InputSource"] --> LOOP
        CMD["Channel GameCommand"] --> LOOP
    end
    LOOP -- "StateFlow GameState" --> UI["Compose UI"]
    LOOP -- "SharedFlow GameEvent" --> REC["EpisodeRecorder (IO)"]
    ENV["PacmanEnv reset/step"] --> STEP
    SRV["Ktor server"] --> ENV
    PY["Python gymnasium + TensorFlow"] -- HTTP JSON --> SRV
```

### 4.2 Klíčová rozhraní (náčrt)

```kotlin
/** Čistá herní logika: z jednoho stavu a vstupu spočítá další stav a události. */
object GameLogic {
    fun initial(seed: Long, maze: Maze = Maze.classic()): GameState
    fun step(state: GameState, input: Direction?): StepResult
}

/** Výsledek jednoho ticku – nový stav a co se během něj stalo (pro log a reward). */
data class StepResult(val state: GameState, val events: List<GameEvent>)

/** Určuje tempo smyčky. Jediné místo, kde se pracuje s (virtuálním) časem. */
fun interface TickPacer { suspend fun awaitNextTick() }

/** Odkud engine bere směr pro Pac-Mana; suspend, aby šlo čekat i na externího agenta. */
fun interface InputSource { suspend fun next(state: GameState): Direction? }

/** Příkazy zvenku do běžící smyčky. */
sealed interface GameCommand {
    data object Pause : GameCommand
    data object Resume : GameCommand
    data class SetSpeed(val speed: Speed) : GameCommand
}

/** Rychlost běhu: násobek originálu, nebo bez čekání. */
sealed interface Speed {
    data class RealTime(val multiplier: Double = 1.0) : Speed
    data object Unlimited : Speed
}

/** Herní smyčka; stav publikuje přes StateFlow, události přes SharedFlow. */
class GameEngine(
    initial: GameState,
    private val input: InputSource,
    private val pacer: TickPacer,
) {
    val state: StateFlow<GameState>
    val events: SharedFlow<GameEvent>
    val commands: SendChannel<GameCommand>
    suspend fun run()   // běží, dokud není game over nebo zrušení scope
}
```

### 4.3 Herní smyčka — jádro

```kotlin
/** Hlavní smyčka: čekání na tick → vstup → čistý krok → publikace. */
suspend fun run(maxTicks: Long = Long.MAX_VALUE): GameState {
    while (!state.value.isGameOver && state.value.tick < maxTicks) {
        currentCoroutineContext().ensureActive()    // rušení i když pacer nesuspenduje (skluz)
        pacer.awaitNextTick()                        // suspend point = místo pro zrušení
        val dir = input.next(state.value)
        val result = GameLogic.step(state.value, dir)
        state.value = result.state                 // UI si vezme nejnovější (conflated)
        // fáze 5: result.events.forEach { events.emit(it) } — log nesmí nic ztratit
    }
    return state.value
}
```
> Čekání je **před** krokem (tick *k* padne na konec svého 1/60 s intervalu), takže po
> `advanceTimeBy(1.seconds)` je `tick == 60`. `maxTicks` potřebuje headless běh a testy s `Unlimited`.

```mermaid
sequenceDiagram
    participant L as GameEngine.run()
    participant I as InputSource
    participant G as GameLogic.step
    participant S as StateFlow / SharedFlow
    participant P as TickPacer
    loop dokud není game over (nebo maxTicks)
        L->>P: awaitNextTick()
        Note over P: RealTime: delay (v testu virtuální)<br/>Unlimited: yield()
        L->>I: next(state)
        I-->>L: Direction?
        L->>G: step(state, dir)
        G-->>L: StepResult
        L->>S: publish state (+ events od fáze 5)
    end
```

### 4.4 Režimy běhu

| Režim | Pacer | Vstup | Výstup | Použití |
|-------|-------|-------|--------|---------|
| **UI** (`--mode=ui`) | `RealTimePacer(1.0)` | klávesnice → `MutableStateFlow<Direction?>` → `KeyboardInput` | Compose | hraní |
| **UI zrychleně** | `RealTimePacer(4.0)` | skript / agent | Compose (`sample`) | sledování agenta |
| **Test** | `RealTimePacer` + `testScheduler.timeSource` | `ScriptedInput` | asserty | jednotkové testy, virtuální čas |
| **Headless** (`--mode=headless`) | `UnlimitedPacer` (`yield()`) | agent / náhodný | JSONL log | benchmark, sběr dat |
| **RL lock-step** (`--mode=server`) | žádný — krok řídí volající | `env.step(action)` | HTTP JSON | trénink v Pythonu |

Klíčová vlastnost: **v `runTest` běží i real-time pacer okamžitě**, protože `delay` používá
virtuální čas `TestCoroutineScheduler`. Test tak ověří i „reálné“ tempo:
`advanceTimeBy(1.seconds)` ⇒ přesně 60 ticků.

### 4.5 RL rozhraní

```kotlin
/** Gym-like prostředí: synchronní, deterministické, bez coroutines uvnitř. */
class PacmanEnv(private val config: EnvConfig = EnvConfig()) {
    fun reset(seed: Long): Observation
    fun step(action: Action): Transition   // provede config.ticksPerStep ticků (frame skip)
}

data class Transition(
    val observation: Observation,
    val reward: Double,
    val terminated: Boolean,   // game over
    val truncated: Boolean,    // limit kroků
    val info: Map<String, Any>, // score, lives, level, tick, events
)
```

- **Akce:** diskrétní `0=NONE, 1=UP, 2=DOWN, 3=LEFT, 4=RIGHT`.
- **Krok agenta:** výchozí = dokud Pac-Man neurazí 1 dlaždici (nebo nezemře); alternativně pevný
  frame-skip `ticksPerStep`. Agent tak nerozhoduje 60× za sekundu.
- **Observation:** tensor `C × 31 × 28` (float/0-1) s kanály: zdi, tečky, power pellety, Pac-Man,
  duchové normální, duchové frightened, (volitelně) směr pohybu; + skalární vektor
  (zbývající frightened ticky, životy, level). Serializace jako plochý `FloatArray` + `shape`.
- **Reward:** výchozí = přírůstek skóre; konfigurovatelně penalizace smrti (−500), bonus za level
  (+1000), malá penalizace za krok (−0,1). Funkce rewardu je oddělená, aby šla měnit bez zásahu do hry.
- **HTTP API (Ktor):**
  - `POST /envs` → `{id}` (vytvoří prostředí)
  - `POST /envs/{id}/reset` `{seed}` → observation
  - `POST /envs/{id}/step` `{action}` → transition
  - `POST /vector/step` `{actions:[...]}` → batch přechodů (paralelně přes coroutines)
  - `DELETE /envs/{id}`
- **Python:** `pakman_env.py` implementuje `gymnasium.Env` (`reset`, `step`, `observation_space`,
  `action_space`) nad HTTP. Volitelně později přechod na rychlejší transport (WebSocket / gRPC).

### 4.6 Logování

Dvě oddělené vrstvy:
1. **Diagnostický log** — SLF4J + Logback přes `kotlin-logging` (`logger.info { }`), běžné aplikační zprávy.
2. **Záznam epizody (JSONL)** — pro RL a replay, soubor `logs/episodes/<timestamp>-<seed>.jsonl`:
   ```jsonl
   {"type":"header","version":"1.0.0","seed":42,"config":{...}}
   {"type":"step","tick":8,"action":"LEFT","reward":10,"score":10,"lives":3,"events":["PelletEaten"]}
   {"type":"summary","ticks":5321,"score":2340,"level":1,"reason":"GAME_OVER"}
   ```
- Recorder je **odběratel `SharedFlow<GameEvent>`**, zapisuje na `Dispatchers.IO` a jeho životní
  cyklus je svázaný se scope hry (structured concurrency ⇒ po skončení hry se soubor zavře).
- **Replay:** `seed` + posloupnost akcí ⇒ identická hra. Slouží jako test determinismu a k
  vizualizaci epizod agenta v UI.
- Logování musí jít vypnout (v benchmarku a při tréninku jen souhrn).

## 5. Fáze vývoje

Každá fáze je samostatně spustitelná a testovaná. U každé je uvedeno, **které coroutine koncepty
procvičuje**. Fáze 1 je záměrně bez coroutines — čisté jádro je základ všeho dalšího.

### Fáze 0 — Příprava projektu ✅ hotovo
- Závislosti: `kotlinx-coroutines-core`, `kotlinx-coroutines-swing` (Main dispatcher pro Compose
  Desktop), `kotlinx-coroutines-test` (vše 1.11.0), `kotlin("test")` + JUnit 6.1.3,
  `kotlinx-serialization-json` 1.13.0 (+ plugin), `slf4j` 2.0.20 + `logback` 1.6.8 + `kotlin-logging` 8.0.7.
- Balíčková struktura dle 4.1, přesun `Main.kt`, úprava `mainClass`. Zatím existují jen
  `cz.balat.pakman` (`Main.kt` s `parseMode`) a `ui`; ostatní balíčky vznikají v příslušných fázích.
- Gradle úlohy: `run` (UI), `runHeadless`, `runServer` (`JavaExec` s argumenty `--mode=…`;
  headless/server jsou zatím stuby, které jen zalogují, že nejsou implementované).
- **Hotovo když:** `./gradlew build test` projde se smoke testem (`MainTest`: parsování režimu,
  virtuální čas v `runTest`).

### Fáze 1 — Čisté herní jádro (bez coroutines) ✅ hotovo
- `Maze` z textové definice, `Pos`, `Direction`, `GameState`, `GameLogic.step()`.
- Pohyb Pac-Mana po dlaždicích s rychlostí v ticích, buffer směru, tunel, jedení teček, skóre.
- Duchové dělají **náhodnou procházku** ze seedovaného RNG (SplitMix64 ve stavu, bez otočky o 180°
  kromě slepé uličky); kolize s Pac-Manem až ve fázi 4.
- Po snědení poslední tečky hra končí (`LevelCleared`, `GameStatus.CLEARED`); další level a životy přijdou ve fázi 4.
- Implementace: balíček `core` (`Maze`, `ClassicMaze`, `Actors`, `GameState`, `GameLogic`, `GameEvent`, `Rng`, `Rules`),
  37 testů v `src/test/.../core`.
- **Testy:** parsování bludiště, pohyb a zeď, tunel, sběr teček, „po 8 ticích se posune o dlaždici“.
- **Hotovo když:** jde sestavit hru čistě voláním `step` v cyklu `repeat(1000)` v testu.
- *Coroutines:* žádné — záměrně. Ujasnit si, proč logika nemá vědět o čase.

### Fáze 2 — První herní smyčka v coroutines ✅ hotovo
- `GameEngine.run()` jako `suspend` funkce, `TickPacer` (`RealTimePacer` s korekcí skluzu přes
  `TimeSource`, `UnlimitedPacer` s `yield()`), `ScriptedInput`.
- Konzolový `main` (headless) — spuštění smyčky v `runBlocking`, výpis skóre.
- Implementace: balíček `engine` (`GameEngine`, `TickPacer`, `InputSource` s `ScriptedInput` a `RandomInput`),
  `Headless.kt` (`playHeadless`, `runHeadless` s `--seed=` a `--ticks=`), 14 nových testů.
  Bez `SharedFlow` událostí (fáze 5), `GameCommand` a `Speed` (fáze 6).
- **Testy s `runTest`:**
  - `advanceTimeBy(1.seconds)` + `runCurrent()` ⇒ `tick == 60`;
  - `Unlimited` odehraje 10 000 ticků bez posunu virtuálního času;
  - zrušení `Job` smyčku zastaví (`job.cancel()`, `job.isCancelled`);
  - smyčka spuštěná v `backgroundScope` se po testu sama zruší.
- *Coroutines:* `suspend`, `runBlocking` vs `runTest`, `launch`, `Job`, kooperativní rušení
  (suspend pointy, `isActive`, `ensureActive`), `delay` vs `yield`, virtuální čas,
  `StandardTestDispatcher`, `advanceTimeBy`, `runCurrent`, `testScheduler.timeSource`.

### Fáze 3 — Compose UI a vstup ✅ hotovo
- `GameScreen` vykresluje `StateFlow<GameState>` přes `collectAsState()` na `Canvas`
  (interpolace pozic mezi dlaždicemi), HUD (skóre, životy, level).
- Klávesnice (`onKeyEvent`) zapisuje do `MutableStateFlow<Direction>` → `KeyboardInput`.
- Engine spouštěný v `LaunchedEffect` / `rememberCoroutineScope` na `Dispatchers.Default`;
  zavření okna zruší scope ⇒ smyčka skončí.
- Velikost okna podle bludiště (např. 20 px/dlaždice ⇒ 560 × 620 + HUD).
- Klávesa `R` spustí novou hru: změna `gameId` je klíč `LaunchedEffect`, takže se stará smyčka zruší a spustí nová.
- Implementace: balíček `ui` (`PakmanApp` s `runUi(args)`, `GameScreen`, `MazeCanvas`, `Keys`, `Render`)
  a `KeyboardInput` v `engine`; ovládání šipkami/WASD, `--seed=` jako v headless režimu. 13 nových testů,
  včetně Compose UI testů (`ui-test`, `runComposeUiTest` v2) s `StepPacer` řízeným testem.
- **Hotovo když:** hra je hratelná v reálném tempu, zavření okna nezanechá běžící coroutine.
- *Coroutines:* `StateFlow` a conflation (UI nevadí přeskočený stav), `Dispatchers.Main`
  vs `Default`, `withContext`, vazba scope na životní cyklus UI (`LaunchedEffect` klíče),
  proč do `StateFlow` nikdy nepublikovat mutable objekt.

### Fáze 4 — Duchové, režimy a kompletní pravidla ✅ hotovo
- Ghost AI (cílové dlaždice), Scatter/Chase tabulka, Frightened, domeček, kolize, životy, levely,
  game over — vše v ticích uvnitř `GameState`.
- **Výukový experiment (v samostatné větvi/testu, ne v produkčním kódu):** naprogramovat každého
  ducha jako vlastní coroutine s `delay` a ukázat, že výsledek **není deterministický** a nejde
  zrychlit. Závěr zdokumentovat v komentáři u `GameLogic`.
- Implementace: balíček `core` (nové `Ghost`, `GhostAi`; upravené `Actors`, `GameLogic`, `GameState`, `GameEvent`,
  `Maze`, `Rules`), rychlost entity nese `Mover.ticksPerTile`, `GameStatus.CLEARED` zrušen (po vyčištění
  bludiště následuje další level). Experiment je ve větvi `experiment/coroutine-per-ghost`
  (`CoroutinePerGhostTest`), závěr je v KDoc `GameLogic`. Po smrti a po levelu **není** pauza „READY“.
  Pravidla a zjednodušení detailně v [core.md](core.md). 108 testů celkem (nově `GhostAiTest`,
  `GhostModeTest`, `GhostHouseTest`, `CollisionTest`, `LevelTest`).
- **Testy:** cílové dlaždice každého ducha, přepnutí režimu v přesném ticku, power pellet ⇒
  frightened ⇒ návrat, kolize při prohození dlaždic, determinismus (2 běhy se stejným seedem = stejný stav).
- *Coroutines:* proč „coroutine per entita“ není dobrý model pro simulaci; rozdíl mezi
  *concurrency* a *determinismem*; `Dispatchers.Default` a souběh v testu.

### Fáze 5 — Události a logování
- `GameEvent` (sealed: `PelletEaten`, `PowerPelletEaten`, `GhostEaten`, `PacmanDied`,
  `LevelCleared`, `GameOver`), publikace přes `MutableSharedFlow`.
- `EpisodeRecorder` (JSONL na `Dispatchers.IO`), diagnostický log, `Replay`.
- Více odběratelů najednou (UI efekty, recorder, statistiky).
- **Testy:** recorder zachytí všechny události i v režimu `Unlimited`; replay JSONL = stejné
  finální skóre; selhání recorderu neshodí hru (`supervisorScope`).
- *Coroutines:* `SharedFlow` vs `StateFlow` (události se nesmí ztratit!), `replay`,
  `extraBufferCapacity`, `BufferOverflow`, backpressure (`emit` suspenduje), `buffer`, `conflate`,
  `onEach`/`launchIn`, `Dispatchers.IO`, `supervisorScope`, `CoroutineExceptionHandler`,
  `try/finally` + `NonCancellable` pro zavření souboru.

### Fáze 6 — Řízení rychlosti a paralelní běhy
- `Channel<GameCommand>`: pauza, pokračování, změna rychlosti za běhu (klávesy `P`, `+`, `-`).
  Smyčka čeká na tick **nebo** příkaz pomocí `select`.
- Headless runner: odehraje *N* epizod paralelně (`async` + `awaitAll`, omezení paralelismu
  `Dispatchers.Default.limitedParallelism(k)`), vypíše statistiky a ticky/s.
- UI v režimu „sledování agenta“ se zrychlením (`sample(16.ms)` na stav).
- **Testy:** pauza zastaví ticky i při posunu virtuálního času; `SetSpeed(RealTime(2.0))` ⇒
  120 ticků za virtuální sekundu; 100 paralelních epizod doběhne a výsledky odpovídají sekvenčnímu běhu.
- *Coroutines:* `Channel` (typy kapacit, `RENDEZVOUS`/`CONFLATED`), `select`, `onTimeout`,
  confinement stavu v jedné coroutine vs `Mutex`, `async`/`await`, `coroutineScope`,
  `limitedParallelism`, `flow.sample`, měření výkonu.

### Fáze 7 — RL prostředí a externí API
- `PacmanEnv` (`reset`/`step`), `Observation` encoder, konfigurovatelný reward, `VectorEnv`.
- Ktor server (`--mode=server`), JSON API dle 4.5, registr prostředí (`ConcurrentHashMap`).
- `python/pakman_env.py` (gymnasium wrapper) + smoke test náhodným agentem.
- **Volitelné výukové cvičení:** `ChannelAgentInput` — propojit *běžící* `GameEngine` s externím
  `step()` přes dva rendezvous kanály (inverze řízení: smyčka čeká na akci, volající čeká na výsledek).
- **Testy:** `PacmanEnv` deterministický; observation má správný tvar a hodnoty; `VectorEnv`
  vrací stejné výsledky jako sekvenční kroky; HTTP test přes `testApplication`.
- **Hotovo když:** Python skript odehraje 10 epizod přes HTTP a vypíše průměrné skóre;
  záznamy epizod jdou přehrát v UI.
- *Coroutines:* suspend handlery v Ktor, `withContext(Dispatchers.Default)` pro CPU práci,
  paralelní `VectorEnv` (`coroutineScope` + `async`), rendezvous kanály jako synchronizace,
  timeouty (`withTimeout`).

### Fáze 8 — (následný projekt) TensorFlow + RL
Mimo rozsah tohoto PRD. Předpokládaný postup: DQN nad observation tensorem → PPO s `VectorEnv`
→ vizualizace naučeného agenta přes replay v UI. Požadavky na prostředí z této fáze (rychlost,
determinismus, tvar observation) jsou zapracované ve fázích 5–7.

## 6. Mapa coroutine konceptů

| Koncept | Fáze |
|---------|------|
| `suspend`, `runBlocking`, `launch`, `Job` | 2 |
| Kooperativní rušení, `isActive`, `yield` | 2 |
| `runTest`, virtuální čas, `TestCoroutineScheduler` | 2, 4, 6 |
| `StateFlow`, `collectAsState`, conflation | 3 |
| Dispatchery, `withContext`, lifecycle scope v UI | 3, 5 |
| Determinismus vs concurrency | 4 |
| `SharedFlow`, backpressure, buffery | 5 |
| `supervisorScope`, `CoroutineExceptionHandler`, `NonCancellable` | 5 |
| `Channel`, `select`, confinement vs `Mutex` | 6 |
| `async`/`awaitAll`, `limitedParallelism` | 6, 7 |
| Ktor suspend handlery, `withTimeout`, rendezvous | 7 |

## 7. Testovací strategie
- **Jednotkové testy jádra** (fáze 1, 4): čisté funkce, bez coroutines, rychlé.
- **Testy smyčky** (fáze 2, 5, 6): `runTest` + `backgroundScope`, virtuální čas, asserty na počet ticků
  a události. Žádné `Thread.sleep`, žádné reálné čekání.
- **Test determinismu**: stejný seed + akce ⇒ stejný `GameState` (porovnání `data class`).
- **Replay test**: JSONL záznam ⇒ stejné finální skóre.
- **Výkonový test** (tagovaný, nespouštět v běžném buildu): ticky/s v režimu `Unlimited`.

## 8. Rizika a otevřené otázky
| Téma | Poznámka / návrh |
|------|------------------|
| Výkon immutable stavu | Tečky jako `Set<Pos>` — kopie jen při snědení. Pokud nebude stačit G3, přejít na `BitSet` uvnitř stavu. |
| Transport do Pythonu | HTTP JSON je nejjednodušší, ale pomalé (~ms/krok). Pro trénink případně batch (`/vector/step`) nebo WebSocket. |
| Délka kroku agenta | „1 dlaždice“ vs pevný frame-skip — rozhodnout podle prvních experimentů v RL. |
| Observation | Plná mřížka vs kompaktní featury (vzdálenosti k duchům). Začít mřížkou (CNN). |
| Přesnost originálu | Rychlosti a časovače jsou zjednodušené; doladit podle pocitu z hraní. |
