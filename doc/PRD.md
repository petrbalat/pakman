# Pakman — Product Requirements Document

> Verze: 1.0 · Datum: 2026-11-05 · Autor: balat

## 1. Účel a cíle

Pakman je **zjednodušený klon Pac-Mana** v Kotlinu + Compose Desktop. Projekt má dva účely:

1. **Výuka Kotlin coroutines** — každá fáze vývoje je navržená tak, aby procvičila konkrétní
   skupinu konceptů (suspend, structured concurrency, cancellation, Flow, Channel,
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
- Pixelově přesná replika originálu (pre-turn/cornering, zpomalení při jedení teček, intermise, originální bugy; konkrétní zjednodušení pravidel viz [core.md](core.md)).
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

## 3. Herní pravidla

Kompletní specifikace herních pravidel a čistého jádra (`cz.balat.pakman.core`) — bludiště,
pohyb po mřížce, rychlosti, bodování, životy, levely, AI a režimy duchů, domeček, kolize,
stavové automaty, deterministické `Rng` i zjednodušení oproti originálu — je popsaná
v samostatném dokumentu **[core.md](core.md)**.

## 4. Architektura

### 4.1 Balíčky (jeden Gradle modul)
```
src/main/kotlin/cz/balat/pakman/
├── core/      # čisté herní jádro (BEZ coroutines) — viz doc/core.md
├── engine/    # GameEngine (herní smyčka), TickPacer, InputSource, EngineEvent
├── log/       # EpisodeLine + EpisodeRecorder (JSONL), StatsCollector, Replay (závisí na core.GameEvent)
├── env/       # PacmanEnv (reset/step), Observation, Reward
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
    end
    LOOP -- "StateFlow GameState" --> UI["Compose UI"]
    LOOP -- "SharedFlow EngineEvent" --> REC["EpisodeRecorder (IO)"]
    LOOP -- "SharedFlow EngineEvent" --> STATS["StatsCollector"]
    ENV["PacmanEnv reset/step"] --> STEP
    SRV["Ktor server"] --> ENV
    PY["Python gymnasium + TensorFlow"] -- HTTP JSON --> SRV
```

### 4.2 Klíčová rozhraní (náčrt)

Rozhraní čistého jádra (`GameLogic`, `StepResult`, `GameState`, `GameEvent`…) viz [core.md](core.md).
Níže je náčrt rozhraní pro vrstvu `engine`:

```kotlin
/** Určuje tempo smyčky. Jediné místo, kde se pracuje s (virtuálním) časem. */
fun interface TickPacer { suspend fun awaitNextTick() }

/** Odkud engine bere směr pro Pac-Mana; suspend, aby šlo čekat i na externího agenta. */
fun interface InputSource { suspend fun next(state: GameState): Direction? }

/** Herní smyčka; stav publikuje přes StateFlow, události přes SharedFlow. */
class GameEngine(
    initial: GameState,
    private val input: InputSource,
    private val pacer: TickPacer,
) {
    val state: StateFlow<GameState>
    val events: SharedFlow<EngineEvent>
    suspend fun run(maxTicks: Long = Long.MAX_VALUE): GameState   // běží do game over, limitu nebo zrušení scope
}

/** Co engine publikuje: `Ticked(input, events, state)` v každém ticku, na konci `Finished(state)`. */
sealed interface EngineEvent

/** Odehraje hru a souběžně s ní spustí odběratele (`supervisorScope`); pád odběratele hru neshodí. */
suspend fun GameEngine.runObserved(observers: List<EventObserver>, maxTicks: Long = Long.MAX_VALUE): GameState
```
> `SharedFlow<GameEvent>` by nestačil: replay potřebuje i akci každého ticku a recorder musí poznat
> konec hry (`SharedFlow` sám nikdy nekončí), proto `EngineEvent` obaluje události jádra.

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
        events.emit(Ticked(dir, result.events, result.state)) // log nesmí nic ztratit => emit může suspendovat
    }
    events.emit(Finished(state.value))              // odběratelé podle toho poznají konec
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
        L->>S: publish state + emit Ticked (po smyčce Finished)
    end
```

### 4.4 Režimy běhu

| Režim | Pacer | Vstup | Výstup | Použití |
|-------|-------|-------|--------|---------|
| **UI** (`--mode=ui`) | `RealTimePacer(1.0)` | klávesnice → `MutableStateFlow<Direction?>` → `InputSource` | Compose | hraní |
| **UI replay** (`--mode=ui --replay=<soubor>`) | `RealTimePacer(speed)` | `Replay.input(episode)` | Compose | přehrání záznamu (hráč / agent) |
| **Test** | `RealTimePacer` + `testScheduler.timeSource` | skript (lambda `InputSource`) | asserty | jednotkové testy, virtuální čas |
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
  - `DELETE /envs/{id}`
- **Python:** `pakman_env.py` implementuje `gymnasium.Env` (`reset`, `step`, `observation_space`,
  `action_space`) nad HTTP. Paralelní prostředí při tréninku řeší Python (např. `AsyncVectorEnv`
  proti více `/envs/{id}` na jednom serveru nebo proti více spuštěným instancím aplikace).
  Volitelně později přechod na rychlejší transport (WebSocket / gRPC / stdin-stdout) nebo batch
  endpoint (viz sekce 8).

### 4.6 Logování

Dvě oddělené vrstvy:
1. **Diagnostický log** — SLF4J + Logback přes `kotlin-logging` (`logger.info { }`), běžné aplikační zprávy.
2. **Záznam epizody (JSONL)** — pro RL a replay, soubor `logs/episodes/<timestamp>-<seed>.jsonl`:
   ```jsonl
   {"type":"header","version":"1.0.0","seed":42,"input":"random","maze":["####...","#P..."]}
   {"type":"step","tick":8,"action":"LEFT","reward":10,"score":10,"lives":3,"events":["PelletEaten"]}
   {"type":"summary","ticks":5321,"score":2340,"level":1,"lives":0,"reason":"GAME_OVER"}
   ```
   Header obsahuje řádky bludiště, takže je záznam soběstačný. Step řádek se píše **jen v ticku
   s událostí nebo změnou akce** (`action` platí do další změny, `reward` = přírůstek skóre);
   `reason` je `GAME_OVER`, `TICK_LIMIT` nebo `CANCELLED` (restart, zavření okna).
- Recorder je **odběratel `SharedFlow<EngineEvent>`** (`EpisodeRecorder.record`), zapisuje na
  `Dispatchers.IO` a jeho životní cyklus je svázaný se scope hry (structured concurrency ⇒ po
  skončení nebo zrušení hry se soubor dopíše a zavře, ve `finally` v `NonCancellable`).
  Souběžně běží `StatsCollector` (počty událostí).
- **Replay:** `seed` + posloupnost akcí ⇒ identická hra (`Replay.read` / `Replay.play`). Slouží jako test
  determinismu (shodný celý `GameState`) a k vizualizaci epizod agenta v UI.
- Logování jde vypnout argumentem `--record=on|off`: výchozí **on v headless**, **off v UI**.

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
- Základ balíčku `core`: bludiště, pohyb Pac-Mana, sběr teček, deterministické `Rng` a základní
  pohyb duchů (AI, kolize, životy a levely až ve fázi 4) — výsledná podoba jádra viz [core.md](core.md).
- **Testy:** 37 testů v `src/test/.../core` (parsování bludiště, pohyb a zeď, tunel, sběr teček,
  rychlost v ticích).
- **Hotovo když:** jde sestavit hru čistě voláním `step` v cyklu `repeat(1000)` v testu.
- *Coroutines:* žádné — záměrně. Ujasnit si, proč logika nemá vědět o čase.

### Fáze 2 — První herní smyčka v coroutines ✅ hotovo
- `GameEngine.run()` jako `suspend` funkce, `TickPacer` (`RealTimePacer` s korekcí skluzu přes
  `TimeSource`, `UnlimitedPacer` s `yield()`), `RandomInput`.
- Konzolový `main` (headless) — spuštění smyčky v `runBlocking`, výpis skóre.
- Implementace: balíček `engine` (`GameEngine`, `TickPacer`, `InputSource` s `RandomInput`; skripty v testech
  jsou lambdy `InputSource`), `Headless.kt` (`playHeadless`, `runHeadless` s `--seed=` a `--ticks=`),
  13 nových testů. `SharedFlow` událostí přibyl ve fázi 5.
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
- Klávesnice (`onKeyEvent`) zapisuje do `MutableStateFlow<Direction>` → `InputSource`.
- Engine spouštěný v `LaunchedEffect` / `rememberCoroutineScope` na `Dispatchers.Default`;
  zavření okna zruší scope ⇒ smyčka skončí.
- Velikost okna podle bludiště (např. 20 px/dlaždice ⇒ 560 × 620 + HUD).
- Klávesa `R` spustí novou hru: změna `gameId` je klíč `LaunchedEffect`, takže se stará smyčka zruší a spustí nová.
- Implementace: balíček `ui` (`PakmanApp` s `runUi(args)` a `keyToDirection`, `GameScreen`, `MazeCanvas`
  s `tileOffset`); klávesnice je lambda `InputSource { keys.value }`, ovládání šipkami/WASD, `--seed=` jako
  v headless režimu. 12 nových testů, včetně Compose UI testů (`ui-test`, `runComposeUiTest` v2)
  s `StepPacer` řízeným testem.
- **Hotovo když:** hra je hratelná v reálném tempu, zavření okna nezanechá běžící coroutine.
- *Coroutines:* `StateFlow` a conflation (UI nevadí přeskočený stav), `Dispatchers.Main`
  vs `Default`, `withContext`, vazba scope na životní cyklus UI (`LaunchedEffect` klíče),
  proč do `StateFlow` nikdy nepublikovat mutable objekt.

### Fáze 4 — Duchové, režimy a kompletní pravidla ✅ hotovo
- Dokončení balíčku `core` (AI duchů, režimy Scatter/Chase/Frightened, domeček, kolize, životy,
  levely, game over) — kompletní popis viz [core.md](core.md).
- **Výukový experiment (větev `experiment/coroutine-per-ghost`, `CoroutinePerGhostTest`):**
  každý duch jako vlastní coroutine s `delay` — ukázka nedeterminismu a nemožnosti zrychlení;
  závěr je v KDoc `GameLogic` a v [core.md](core.md).
- **Testy:** 106 testů celkem (nově `GhostAiTest`, `GhostModeTest`, `GhostHouseTest`,
  `CollisionTest`, `LevelTest`) — cílové dlaždice, přepnutí režimů, frightened, kolize včetně
  prohození dlaždic, determinismus.
- *Coroutines:* proč „coroutine per entita“ není dobrý model pro simulaci; rozdíl mezi
  *concurrency* a *determinismem*; `Dispatchers.Default` a souběh v testu.

### Fáze 5 — Události a logování ✅ hotovo
- Publikace událostí jádra (`GameEvent`, viz [core.md](core.md)) obalených v `EngineEvent` přes `MutableSharedFlow`
  (buffer 256, `BufferOverflow.SUSPEND`).
- `EpisodeRecorder` (JSONL na `Dispatchers.IO`), diagnostický log, `Replay`.
- Více odběratelů najednou (recorder, `StatsCollector`); UI efekty záměrně vynechány.
- Implementace: `engine` (`EngineEvent`, `runObserved` v `Observers.kt`), balíček `log` (`EpisodeLine`,
  `EpisodeRecorder`, `StatsCollector`, `Replay`), argument `--record=on|off`, napojení v `Headless.kt`
  a `GameScreen`/`PakmanApp`. 16 nových testů (122 celkem).
- **Testy:** recorder zachytí všechny události i v režimu `Unlimited`; replay JSONL = stejný
  finální `GameState`; selhání recorderu neshodí hru (`supervisorScope`).
- *Coroutines:* `SharedFlow` vs `StateFlow` (události se nesmí ztratit!), `replay`,
  `extraBufferCapacity`, `BufferOverflow`, backpressure (`emit` suspenduje), `buffer`, `conflate`,
  `onEach`/`launchIn`, `Dispatchers.IO`, `supervisorScope`, `CoroutineExceptionHandler`,
  `try/finally` + `NonCancellable` pro zavření souboru.

### Fáze 6 — Přehrávání záznamů v UI ✅ hotovo
- Režim přehrávání epizod v `PakmanApp`: argumenty `--replay=<soubor>` (načte JSONL přes
  existující `Replay.read` / `Replay.input`, spustí hru se seedem a bludištěm ze záznamu a ukončí
  ji po `summary.ticks`) a `--speed=<násobek>` (výchozí `1.0`, předává se do stávajícího
  `RealTimePacer(speed)`; funguje i při ručním hraní).
- V režimu replay se klávesy šipek/WASD ignorují a nenahrává se nový záznam (`--record` je
  vypnutý); klávesa `R` spustí přehrávání od začátku.
- Záměrně vynecháno (pro RL zbytečné): řízení rychlosti a pauza za běhu (`Channel`/`select`)
  i paralelní headless runner — RL běží bez paceru naplno podle CPU a paralelismus řeší
  více prostředí v serveru nebo více spuštěných instancí aplikace (např. s JDK 25 AOT cache).
- Implementace: `UiConfig` + `parseUiConfig` (čisté parsování `--seed/--speed/--record/--replay`, `--speed` musí být
  kladný, při replay je záznam vždy vypnutý), `Replay.engine(episode, pacer)` (sdílí ho `Replay.play` i UI),
  `GameScreen(maxTicks, endText)` (po posledním ticku záznamu se zobrazí „Konec záznamu! R = přehrát znovu“),
  titulek okna s názvem souboru a rychlostí. 6 nových testů (128 celkem).
- **Testy:** parsování `--replay=` a `--speed=`; `GameScreen` s `Replay.input` a `maxTicks`
  přehraje nahranou epizodu do shodného finálního stavu a po `R` začne znovu.
- **Hotovo když:** záznam vytvořený přes `./gradlew runHeadless` jde přehrát v okně přes
  `./gradlew run --args="--mode=ui --replay=logs/episodes/<soubor>.jsonl --speed=4"`.
- *Coroutines:* znovupoužití stejné `GameEngine` smyčky s jiným `InputSource` a rychlostí
  `RealTimePacer`; `StateFlow` conflation v Compose UI při zrychleném přehrávání.

### Fáze 7 — RL prostředí a externí API
- `PacmanEnv` (`reset`/`step`), `Observation` encoder, konfigurovatelný reward.
- Ktor server (`--mode=server`), JSON API dle 4.5, registr prostředí (`ConcurrentHashMap`).
- `python/pakman_env.py` (gymnasium wrapper) + smoke test náhodným agentem.
- **Volitelné výukové cvičení:** `ChannelAgentInput` — propojit *běžící* `GameEngine` s externím
  `step()` přes dva rendezvous kanály (inverze řízení: smyčka čeká na akci, volající čeká na výsledek).
- **Testy:** `PacmanEnv` deterministický; observation má správný tvar a hodnoty; HTTP test přes
  `testApplication`.
- **Hotovo když:** Python skript odehraje 10 epizod přes HTTP a vypíše průměrné skóre;
  záznamy epizod agenta jdou přehrát v UI (fáze 6).
- *Coroutines:* suspend handlery v Ktor, `withContext(Dispatchers.Default)` pro CPU práci,
  timeouty (`withTimeout`), rendezvous kanály jako synchronizace (volitelné cvičení).

### Fáze 8 — (následný projekt) TensorFlow + RL
Mimo rozsah tohoto PRD. Předpokládaný postup: DQN nad observation tensorem → PPO s paralelními
prostředími (např. `AsyncVectorEnv` v Pythonu nad více instancemi nebo `/envs/{id}`)
→ vizualizace naučeného agenta přes replay v UI. Požadavky na prostředí z této fáze (rychlost,
determinismus, tvar observation) jsou zapracované ve fázích 5–7.

## 6. Mapa coroutine konceptů

| Koncept | Fáze |
|---------|------|
| `suspend`, `runBlocking`, `launch`, `Job` | 2 |
| Kooperativní rušení, `isActive`, `yield` | 2 |
| `runTest`, virtuální čas, `TestCoroutineScheduler` | 2, 4 |
| `StateFlow`, `collectAsState`, conflation | 3, 6 |
| Dispatchery, `withContext`, lifecycle scope v UI | 3, 5 |
| Determinismus vs concurrency | 4 |
| `SharedFlow`, backpressure, buffery | 5 |
| `supervisorScope`, `CoroutineExceptionHandler`, `NonCancellable` | 5 |
| Ktor suspend handlery, `withTimeout`, rendezvous `Channel` (volitelné) | 7 |

## 7. Testovací strategie
- **Jednotkové testy jádra** (fáze 1, 4): čisté funkce, bez coroutines, rychlé.
- **Testy smyčky** (fáze 2, 5): `runTest` + `backgroundScope`, virtuální čas, asserty na počet ticků
  a události. Žádné `Thread.sleep`, žádné reálné čekání.
- **Test determinismu**: stejný seed + akce ⇒ stejný `GameState` (porovnání `data class`).
- **Replay test**: JSONL záznam ⇒ stejné finální skóre.
- **Výkonový test** (tagovaný, nespouštět v běžném buildu): ticky/s v režimu `Unlimited`.

## 8. Rizika a otevřené otázky
| Téma | Poznámka / návrh |
|------|------------------|
| Výkon immutable stavu | Tečky jako `Set<Pos>` — kopie jen při snědení. Pokud nebude stačit G3, přejít na `BitSet` uvnitř stavu. |
| Transport do Pythonu | HTTP JSON je nejjednodušší, ale pomalé (~ms/krok). Pokud bude úzkým hrdlem síťová latence, přidat volitelně batch (`VectorEnv` + `POST /vector/step`) nebo přejít na WebSocket / stdin-stdout. |
| Paralelní běhy pro RL | Pro začátek stačí spouštět více procesů aplikace (např. s JDK 25 AOT cache) nebo využít více `/envs/{id}` na jednom serveru z Python `AsyncVectorEnv`. In-process `VectorEnv` řešit až při potřebě desítek+ paralelních prostředí. |
| Délka kroku agenta | „1 dlaždice“ vs pevný frame-skip — rozhodnout podle prvních experimentů v RL. |
| Observation | Plná mřížka vs kompaktní featury (vzdálenosti k duchům). Začít mřížkou (CNN). |
| Přesnost originálu | Rychlosti a časovače jsou zjednodušené; doladit podle pocitu z hraní. |
