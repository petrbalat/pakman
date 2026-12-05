# Pakman — Čisté herní jádro (`core`)

> Balíček: `cz.balat.pakman.core` · Stav: Fáze 4 (viz [PRD.md](PRD.md))

Čisté herní jádro implementuje kompletní pravidla a stav simulace bez jakékoli závislosti na coroutines, čase (`delay`, systémové hodiny), náhodě mimo stav (`Random.Default`) nebo UI. Celá simulace je postavená na čisté deterministické transformaci:

```
GameLogic.step(state, input) -> StepResult(nextState, events)
```

O tom, *kdy* a v jakém tempu se `step` volá (reálný čas 60 ticků/s, zrychlený headless běh, testy s virtuálním časem nebo lock-step RL server), rozhoduje až vnější vrstva (`engine`, `Headless`, případně `env`).

## 1. Přehled souborů balíčku `core`

| Soubor | Veřejné typy / definice | Role v jádru |
|--------|-------------------------|--------------|
| `GameLogic.kt` | `GameLogic`, `StepResult` | Vstupní bod jádra: inicializace `initial()` a čistý krok `step()` (pořadí fází ticku, kolize, životy, levely) |
| `GameState.kt` | `GameState`, `GameStatus` | Neměnný snímek kompletního stavu hry včetně ticku, časovačů a RNG |
| `Actors.kt` | `Mover`, `Pacman` | Sdílená mechanika pohybu po mřížce (rychlost v `Mover`) a chování Pac-Mana |
| `Ghost.kt` | `Ghost`, `GhostId`, `GhostPhase` | Duch: stav (domeček, vystrašení, otočka) a jeden tick jeho pohybu |
| `GhostAi.kt` | `GhostAi`, `GhostMode` | Cílové dlaždice, rohy pro Scatter a volba směru na křižovatce |
| `Maze.kt` | `Maze` | Neměnná mapa bludiště, parsování znaků, dotazy na zdi/dveře, východ z domečku a tunel |
| `ClassicMaze.kt` | `CLASSIC_MAZE_ROWS` | Textová definice klasického bludiště 28 × 31 dlaždic |
| `Pos.kt` | `Pos` | Souřadnice dlaždice `(x, y)` v mřížce |
| `Direction.kt` | `Direction` | Čtyři směry pohybu (`UP`, `DOWN`, `LEFT`, `RIGHT`) a opačný směr |
| `Rng.kt` | `Rng` | Neměnný deterministický generátor SplitMix64 zabalený v `value class` |
| `GameEvent.kt` | `GameEvent` a její podtypy | Události vyprodukované během jednoho ticku |
| `Rules.kt` | `Rules` | Konstanty a funkce pravidel (rychlosti podle levelu, tabulka režimů, frightened, body) |

---

## 2. Diagram tříd

```mermaid
classDiagram
    class GameLogic {
        <<object>>
        +initial(seed: Long, maze: Maze) GameState
        +step(state: GameState, input: Direction?) StepResult
    }

    class StepResult {
        <<data class>>
        +state: GameState
        +events: List~GameEvent~
    }

    class GameState {
        <<data class>>
        +maze: Maze
        +tick: Long
        +pacman: Pacman
        +ghosts: List~Ghost~
        +pellets: Set~Pos~
        +powerPellets: Set~Pos~
        +score: Int
        +lives: Int
        +level: Int
        +status: GameStatus
        +rng: Rng
        +modeTicks: Long
        +frightenedTicks: Int
        +ghostsEaten: Int
        +ghostMode: GhostMode
        +isGameOver: Boolean
    }

    class GameStatus {
        <<enumeration>>
        PLAYING
        GAME_OVER
    }

    class Maze {
        <<data class>>
        +rows: List~String~
        +width: Int
        +height: Int
        +pellets: Set~Pos~
        +powerPellets: Set~Pos~
        +pacmanStart: Pos
        +ghostStarts: List~Pos~
        +houseExit: Pos?
        +tunnel: Set~Pos~
        +isWall(pos: Pos) Boolean
        +isDoor(pos: Pos) Boolean
        +isTunnel(pos: Pos) Boolean
        +neighbor(pos: Pos, dir: Direction) Pos
        +canPacmanEnter(pos: Pos) Boolean
        +canGhostEnter(pos: Pos) Boolean
        +classic()$ Maze
    }

    class Rules {
        <<object>>
        +pacmanTicksPerTile(level) Int
        +ghostTicksPerTile(level) Int
        +frightenedTicks(level) Int
        +modeAt(modeTicks) GhostMode
        +ghostScore(eatenBefore) Int
    }

    class Mover {
        <<data class>>
        +pos: Pos
        +dir: Direction
        +ticksPerTile: Int
        +progress: Int
        +advance(maze: Maze, canEnter) Mover
        +reverse(maze: Maze) Mover
        +tile(maze: Maze) Pos
    }

    class Pacman {
        <<data class>>
        +mover: Mover
        +desiredDir: Direction
        +move(maze: Maze, input: Direction?, ticksPerTile: Int) Pacman
    }

    class Ghost {
        <<data class>>
        +id: GhostId
        +mover: Mover
        +home: Pos
        +phase: GhostPhase
        +releaseTick: Long
        +frightened: Boolean
        +turnAround: Boolean
        +canEnter(maze: Maze, pos: Pos) Boolean
        +reversed(maze: Maze) Ghost
        +move(maze: Maze, target: Pos?, speed: Int, rng: Rng) Pair~Ghost, Rng~
    }

    class GhostId {
        <<enumeration>>
        CHASER
        AMBUSHER
        FLANKER
        WANDERER
    }

    class GhostPhase {
        <<enumeration>>
        IN_HOUSE
        LEAVING
        ACTIVE
    }

    class GhostMode {
        <<enumeration>>
        SCATTER
        CHASE
    }

    class GhostAi {
        <<object>>
        +scatterCorner(id: GhostId, maze: Maze) Pos
        +target(ghost, pacman, chaserPos, mode, maze) Pos
        +options(maze, mover, canEnter) List~Direction~
        +chooseDirection(mover, target, options) Direction
    }

    class Pos {
        <<data class>>
        +x: Int
        +y: Int
        +plus(d: Direction) Pos
    }

    class Direction {
        <<enumeration>>
        UP
        DOWN
        LEFT
        RIGHT
        +dx: Int
        +dy: Int
        +opposite: Direction
    }

    class Rng {
        <<value class>>
        +state: Long
        +nextLong() Pair~Long, Rng~
        +nextInt(bound: Int) Pair~Int, Rng~
    }

    class GameEvent {
        <<sealed interface>>
    }

    GameLogic ..> GameState
    GameLogic ..> StepResult
    GameLogic ..> Rules
    GameLogic ..> GhostAi

    StepResult *-- GameState
    StepResult *-- "0..*" GameEvent

    GameState *-- Maze
    GameState *-- Pacman
    GameState *-- "0..*" Ghost
    GameState *-- GameStatus
    GameState *-- Rng
    GameState --> "0..*" Pos : pellets / powerPellets

    Pacman *-- Mover
    Pacman --> Direction : desiredDir

    Ghost *-- Mover
    Ghost --> GhostId
    Ghost --> GhostPhase
    GhostAi ..> GhostMode
    Rules ..> GhostMode

    Mover *-- Pos
    Mover --> Direction : dir
```

`GameEvent` má podtypy `PelletEaten(pos)`, `PowerPelletEaten(pos)`, `GhostEaten(id, points)`, `PacmanDied`, `LevelCleared` a `GameOver`.

### Poznámky k datovému modelu

- **Neměnnost (`GameState`):** Celý stav je strom `data class` a immutable kolekcí (`Set<Pos>`, `List<Ghost>`). Nový tick vždy vytvoří novou instanci přes `copy(...)`, takže stav lze bezpečně sdílet přes `StateFlow` a v testech přímo porovnávat přes `==`.
- **`Maze` a rovnost:** Odvozené vlastnosti (`pellets`, `powerPellets`, `pacmanStart`, `ghostStarts`, `houseExit`, `tunnel`) jsou v těle třídy mimo primární konstruktor — do `equals` a `hashCode` tedy vstupuje pouze `rows`. `Maze.classic()` vrací jednu sdílenou neměnnou instanci z `CLASSIC_MAZE_ROWS`.
- **Sdílený `Mover`:** Základní posun po mřížce a otočku o 180° řeší jediný datový typ `Mover`. `Pacman` i `Ghost` se liší rozhodováním o směru a predikátem průchodnosti (`Maze::canPacmanEnter` vs. `Ghost.canEnter`).
- **Rychlost nese `Mover`:** pole `ticksPerTile` se mění **jen na středu dlaždice** (`progress == 0`). Kdyby se změnilo uprostřed, mohl by být `progress` větší než nová rychlost a entita by se zasekla. UI z toho navíc interpoluje polohu bez znalosti pravidel.
- **Bezalokační `Rng`:** `Rng` je `@JvmInline value class` nad jediným `Long` stavem, takže uvnitř `GameState` nezavádí zbytečnou alokaci obalového objektu.
- **Časovače ve stavu:** `modeTicks` (tabulka Scatter/Chase), `frightenedTicks` (zbývající vystrašení) a `ghostsEaten` (kolik duchů se snědlo od posledního power pelletu) jsou součástí `GameState`, takže celý herní čas je v ticích.

---

## 3. Inicializace hry (`GameLogic.initial`)

Volání `GameLogic.initial(seed, maze)` sestaví výchozí `GameState` pro `tick = 0` na zadaném bludišti (výchozí je `Maze.classic()`):

- **Pac-Man:** začíná na `maze.pacmanStart` otočený doleva (`Direction.LEFT`), s `progress = 0`, bufferem směru `desiredDir = Direction.LEFT` a rychlostí podle levelu 1.
- **Duchové:** spárují se podle `GhostId.entries.zip(maze.ghostStarts)` v pořadí čtení bludiště (řádek, sloupec). Každý začíná na své startovní dlaždici (`home`) ve fázi `IN_HOUSE`, otočený nahoru; duch s indexem `i` má `releaseTick = i * 120`.
- **Sběratelné prvky:** `pellets` a `powerPellets` se zkopírují přímo z `maze.pellets` a `maze.powerPellets`.
- **Metastav:** `score = 0`, `lives = Rules.START_LIVES` (`3`), `level = 1`, `status = GameStatus.PLAYING`, `rng = Rng(seed)`, `modeTicks = 0`, `frightenedTicks = 0`, `ghostsEaten = 0`.

Stejné privátní pomocné funkce (`spawnPacman`, `spawnGhosts`) použije i reset po smrti a přechod na další level.

---

## 4. Průběh jednoho ticku (`GameLogic.step`)

Každý tick posune simulaci o `1/60` virtuální sekundy. `GameLogic.step(state, input)` provede fáze v pevném pořadí (pořadí je součástí determinismu):

1. **Konec hry:** pokud `status == GAME_OVER`, vrátí stav beze změny a bez událostí.
2. **Časovače:** je-li `frightenedTicks > 0`, sníží se (na 0 duchům zmizí příznak `frightened`) a tabulka režimů **stojí**. Jinak se zvýší `modeTicks` a při změně `Rules.modeAt(modeTicks)` se všichni aktivní duchové otočí.
3. **Pac-Man:** pohyb rychlostí podle levelu a jedení teček. Power pellet nastaví `frightenedTicks = Rules.frightenedTicks(level)`, vynuluje `ghostsEaten`, všem duchům dá `frightened = true` a aktivní otočí.
4. **Konec levelu:** když nezbývají žádné tečky, vznikne `LevelCleared`, `level + 1`, tečky se obnoví, pozice a časovače se resetují a krok končí (kolize se tento tick nevyhodnocují).
5. **Vypuštění z domečku:** duch `IN_HOUSE` s `state.tick >= releaseTick` přejde do `LEAVING` (v bludišti bez dveří rovnou do `ACTIVE`).
6. **Pohyb duchů** v pevném pořadí `state.ghosts`, `Rng` se protahuje jedním duchem za druhým.
7. **Kolize** (viz 4.3): snědení vystrašených duchů, pak případná smrt Pac-Mana.
8. **Nový stav** s `tick + 1`.

### 4.1 Tok řízení v `GameLogic.step`

```mermaid
flowchart TD
    START(["Vstup: state, input"]) --> CHECK_END{"isGameOver?"}
    CHECK_END -- Ano --> RET_SAME(["StepResult(state, prázdné události)"])
    CHECK_END -- Ne --> TIMERS["1. Časovače: frightenedTicks--, jinak modeTicks++ a případná otočka"]
    TIMERS --> MOVE_PAC["2. pacman.move(maze, input, rychlost levelu)"]
    MOVE_PAC --> EAT{"progress == 0 a je tu tečka?"}
    EAT -- "tečka" --> EAT_PELLET["+10 b., PelletEaten"] --> CLEARED
    EAT -- "power pellet" --> EAT_POWER["+50 b., PowerPelletEaten, frightened pro všechny"] --> CLEARED
    EAT -- "nic" --> CLEARED
    CLEARED{"3. Žádné tečky?"} -- Ano --> NEXT_LEVEL(["LevelCleared, level + 1, reset pozic a časovačů"])
    CLEARED -- Ne --> RELEASE["4. Vypuštění z domečku podle releaseTick"]
    RELEASE --> GHOSTS["5. Pohyb duchů (cíl, rychlost, rng)"]
    GHOSTS --> COLL["6. Kolize s duchy"]
    COLL --> KILLED{"Zabil nevystrašený duch?"}
    KILLED -- Ne --> RET(["StepResult(next, events)"])
    KILLED -- Ano --> LIVES{"lives - 1 == 0?"}
    LIVES -- Ano --> GAME_OVER(["PacmanDied, GameOver, status = GAME_OVER"])
    LIVES -- Ne --> RESPAWN(["PacmanDied, reset pozic a časovačů, tečky zůstanou"])
```

### 4.2 Sekvenční pohled jednoho aktivního ticku

```mermaid
sequenceDiagram
    participant C as Volající (GameEngine / Test)
    participant GL as GameLogic
    participant P as Pacman
    participant AI as GhostAi
    participant G as Ghost
    participant R as Rng
    participant MZ as Maze

    C->>GL: step(state, input)
    GL->>GL: časovače (frightened nebo tabulka režimů)
    GL->>P: move(maze, input, rychlost)
    P->>MZ: neighbor / canPacmanEnter
    P-->>GL: nový Pacman

    Note over GL: Pokud progress == 0: tečka, power pellet, případně konec levelu

    loop pro každého ducha mimo domeček
        GL->>AI: target(ghost, pacman, chaserPos, mode, maze)
        AI-->>GL: cílová dlaždice (nebo null pro vystrašeného)
        GL->>G: move(maze, target, speed, rng)
        opt progress == 0
            G->>AI: options a chooseDirection
            opt vystrašený na křižovatce
                G->>R: nextInt(options.size)
            end
        end
        G-->>GL: nový Ghost, nextRng
    end

    GL->>GL: kolize (stejná dlaždice nebo prohození)
    GL-->>C: StepResult(nextState, events)
```

### 4.3 Kolize

Pro vyhodnocení kolizí se nepoužívá `Mover.pos`, ale `Mover.tile(maze)`: do poloviny přechodu je to výchozí dlaždice, pak už cílová. Kolize tak odpovídá tomu, co hráč vidí. Duch (mimo `IN_HOUSE`) se srazí s Pac-Manem, když:

- po kroku stojí na **stejné dlaždici** jako Pac-Man, **nebo**
- se **prohodili dlaždice**: duch je po kroku tam, kde byl Pac-Man před krokem, a Pac-Man tam, kde byl duch (jinak by se při čelním míjení mohli projít skrz sebe).

Vyhodnocení probíhá ve dvou částech:

1. **Vystrašení duchové** jsou snědeni v pořadí `state.ghosts`: body `Rules.ghostScore(ghostsEaten++)` (200, 400, 800, 1600), událost `GhostEaten`. Snědený duch se hned objeví doma (`home`) ve fázi `IN_HOUSE`, `frightened = false` a vyjde za `Rules.EATEN_GHOST_HOME_TICKS` (180) ticků — zjednodušení „očí“ z originálu.
2. **Nevystrašený duch** zabije Pac-Mana: `lives - 1`, `PacmanDied`. Při 0 životech `GameOver` a `GAME_OVER`, jinak se resetují pozice (Pac-Man na start, duchové do domečku s novými `releaseTick`), `modeTicks`, `frightenedTicks` a `ghostsEaten`. Tečky a skóre zůstávají. Po smrti **není** žádná pauza („READY“), hra pokračuje hned.

> **Poznámka k jedení teček:** Tečky a power pellety se sbírají výhradně při `pacman.mover.progress == 0` (na středu dlaždice). Díky tomu Pac-Man nemůže „sebrat“ tečku z cílové dlaždice, pokud se uprostřed přechodu otočí o 180° zpět.

---

## 5. Algoritmy pohybu po mřížce

### 5.1 Princip `Mover` (ticky, `progress` a tunel)

Všechny pohyblivé entity se pohybují po diskrétní mřížce (`Pos(x, y)` s počátkem `[0, 0]` vlevo nahoře; osa `x` roste doprava, osa `y` dolů). Plynulost v čase vyjadřuje čítač `progress` v intervalu `0 until ticksPerTile`:

- `progress == 0` znamená, že entita stojí přesně na středu dlaždice `pos`.
- `progress in 1 until ticksPerTile` znamená, že entita je na cestě mezi `pos` a sousední dlaždicí `maze.neighbor(pos, dir)`. UI z poměru `progress.toFloat() / ticksPerTile` interpoluje vykreslenou pozici.
- Metoda `advance`:
  1. Pokud `progress == 0` a na sousední dlaždici `neighbor(pos, dir)` nelze vstoupit (`!canEnter(...)`), entita zůstává stát na místě (`return this`).
  2. Jinak inkrementuje `next = progress + 1`.
  3. Jakmile `next == ticksPerTile`, přeskočí na sousední dlaždici `neighbor(pos, dir)` s `progress = 0`.
- `reverse` (otočka o 180°): mezi dlaždicemi se výchozí a cílová dlaždice prohodí a ujetá vzdálenost se zrcadlí (`ticksPerTile - progress`); na středu dlaždice (`progress == 0`) se jen obrátí směr.
- **Vodorovný tunel:** `Maze.neighbor(pos, dir)` zalamuje pouze sloupec pomocí `mod`: `Pos((pos.x + dir.dx).mod(width), pos.y + dir.dy)`. V klasickém bludišti je takto propojen levý a pravý okraj na řádku `14`. Svislé souřadnice se nezalamují — cokoli mimo `0 until height` hlásí `isWall` jako zeď.
- **Rychlosti:** viz tabulka v sekci 8.2. Pac-Man projde dlaždici za `8` ticků na levelu 1 (`7,5` dlaždice/s), duch za `9`; s každým levelem o tick méně, nejméně `5`.

### 5.2 Pohyb Pac-Mana (`Pacman.move`)

Pac-Man drží v `desiredDir` poslední požadovaný směr (input buffer). Pokud hráč drží nebo klepne do směru ještě před křižovatkou, Pac-Man zatočí při prvním příchodu na střed dlaždice, kde je daný směr průchozí. Otočka o 180° je povolena okamžitě i uprostřed hrany. Na středu dlaždice se také nastaví `ticksPerTile` podle aktuálního levelu.

```mermaid
flowchart TD
    IN(["Vstup: maze, input, ticksPerTile"]) --> DES["desired = input ?: desiredDir"]
    DES --> AT_CENTER{"mover.progress == 0?"}

    AT_CENTER -- Ano --> SPEED["centered = mover.copy(ticksPerTile)"]
    SPEED --> CAN_TURN{"canPacmanEnter(neighbor(pos, desired))?"}
    CAN_TURN -- Ano --> SET_DIR["turned = centered.copy(dir = desired)"] --> ADV
    CAN_TURN -- Ne --> KEEP_DIR["turned = centered (drží původní dir)"] --> ADV

    AT_CENTER -- Ne --> IS_OPP{"desired == mover.dir.opposite?"}
    IS_OPP -- Ano --> REV["turned = mover.reverse(maze)"] --> ADV
    IS_OPP -- Ne --> KEEP_MID["turned = mover (zůstává v pohybu)"] --> ADV

    ADV["moved = turned.advance(maze, canPacmanEnter)"] --> OUT(["Návrat: Pacman(moved, desired)"])
```

- Při `reverse` mezi dlaždicemi se prohodí výchozí a cílová dlaždice, otočí směr a zbytek dráhy se zrcadlí. Například z `progress = 2` (2/8 z `A` do `B`) vznikne `progress = 6` z `B` do `A`, takže zbývají přesně 2 ticky zpět na `A`.
- Pokud `desired` na středu dlaždice míří do zdi, `turned` zůstane v původním směru `mover.dir` (Pac-Man jede rovně, nebo zastaví před čelní zdí), ale `desired` zůstává uložen pro příští možnou odbočku.

### 5.3 Pohyb ducha (`Ghost.move`)

Duch se rozhoduje výhradně na středu dlaždice (`progress == 0`) a vybírá směr pro následující dlaždici. Nikdy se neotočí o 180° (kromě slepé uličky a vynucené otočky), takže jeho možnosti jsou `GhostAi.options` = průchozí sousední dlaždice bez té, odkud přišel, v pořadí `Direction.entries`.

```mermaid
flowchart TD
    IN(["Vstup: maze, target, speed, rng"]) --> AT_CENTER{"mover.progress == 0?"}
    AT_CENTER -- Ne --> ADV["advance(maze, canEnter)"]
    AT_CENTER -- Ano --> SET_SPEED["ticksPerTile = speed"]
    SET_SPEED --> TURN{"turnAround a jde zpět?"}
    TURN -- Ano --> BACK["dir = opposite"] --> ADV
    TURN -- Ne --> SIZE{"options.size"}
    SIZE -- "0 (slepá ulička)" --> DEAD["dir = opposite"] --> ADV
    SIZE -- "1" --> SINGLE["dir = options.single()"] --> ADV
    SIZE -- ">= 2" --> WHO{"target == null (vystrašený)?"}
    WHO -- Ano --> RAND["index = rng.nextInt(options.size)"] --> ADV
    WHO -- Ne --> AIM["dir = GhostAi.chooseDirection(mover, target, options)"] --> ADV
    ADV --> RET(["Návrat: Pair(ghost, rng)"])
```

- `Rng` se spotřebuje **pouze u vystrašeného ducha na skutečné křižovatce** (`options.size >= 2`). Scatter a Chase jsou čistě deterministické, takže bez power pelletu pohyb duchů na seedu nezávisí.
- `Ghost.canEnter`: aktivní duch dveřmi domečku (`-`) **neprojde** (nevrací se do domečku), ale `LEAVING` ano.
- **Vynucená otočka (`turnAround`)**: při změně režimu a po power pelletu se aktivní duch obrací. Mezi dlaždicemi se otočí rovnou (`Mover.reverse`), na středu dlaždice si příznak `turnAround` pamatuje do příštího rozhodování. Prostá změna `dir` by nestačila, protože rozhodování by směr zpět vyloučilo.

### 5.4 AI duchů (`GhostAi`)

Duch na křižovatce zvolí z `options` směr, po kterém bude jeho další dlaždice nejblíž k cíli (čtverec eukleidovské vzdálenosti, bez zalomení tunelu); při shodě vyhrává pořadí **UP, LEFT, DOWN, RIGHT**.

| Duch | Chase (cíl) | Scatter (roh) |
|------|-------------|---------------|
| `CHASER` | dlaždice Pac-Mana | `(w − 3, −3)` vpravo nahoře |
| `AMBUSHER` | 4 dlaždice před Pac-Manem | `(2, −3)` vlevo nahoře |
| `FLANKER` | zrcadlový obraz polohy CHASERa kolem bodu 2 dlaždice před Pac-Manem (`2·pivot − chaser`; bez CHASERa se jako druhý bod bere Pac-Man) | `(w − 1, h)` vpravo dole |
| `WANDERER` | Pac-Man, ale blíž než 8 dlaždic jde do svého rohu | `(0, h)` vlevo dole |

Rohy leží těsně mimo bludiště, takže duch kolem nich krouží. Fáze `LEAVING` míří na `maze.houseExit`, vystrašený duch cíl nemá a volí náhodně.

---

## 6. Stavové automaty

### 6.1 Hra

```mermaid
stateDiagram-v2
    [*] --> PLAYING : GameLogic.initial(seed, maze)
    PLAYING --> PLAYING : step() - tečky, kolize se život neztratil
    PLAYING --> PLAYING : step() - poslední tečka, level + 1
    PLAYING --> PLAYING : step() - smrt, ale zbývají životy (reset pozic)
    PLAYING --> GAME_OVER : step() - smrt na poslední život
    GAME_OVER --> GAME_OVER : step() - vrací stav beze změny
```

### 6.2 Duch

```mermaid
stateDiagram-v2
    [*] --> IN_HOUSE : start hry, levelu nebo života
    IN_HOUSE --> LEAVING : tick >= releaseTick (bez dveří rovnou ACTIVE)
    LEAVING --> ACTIVE : dojel na maze.houseExit
    ACTIVE --> IN_HOUSE : snědený vystrašený duch (home, +180 ticků)
    LEAVING --> IN_HOUSE : snědený vystrašený duch
```

Příznak `frightened` je nezávislý na fázi: zapne ho power pellet, vypne ho konec `frightenedTicks` nebo snědení.

---

## 7. Determinismus a generátor `Rng` (SplitMix64)

Každý běh hry se stejným `seed` a stejnou posloupností `input` musí dávat bit po bitu stejný `GameState`. Jádro toho dosahuje třemi vlastnostmi:

1. **Vlastní implementace SplitMix64 (`Rng`):** Nezávisí na interních změnách `kotlin.random.Random` mezi verzemi standardní knihovny, takže uložené záznamy epizod (replay) zůstanou reprodukovatelné dlouhodobě.
2. **Čistá funkce přechodu:** `nextLong()` přičte ke stavu konstantu `GOLDEN_GAMMA` (`0x9E3779B97F4A7C15`), aplikuje dva xorshift-násobící mixy (`MIX_1`, `MIX_2`) a finální xor-shift (`z xor (z ushr 31)`), přičemž vrátí pár `(hodnota, Rng(novýStav))`. `nextInt(bound)` odřízne znaménkový bit přes `(value ushr 1) % bound`.
3. **Fixní pořadí vyhodnocování:** `Direction.entries` má pevné pořadí, při shodě vzdáleností rozhoduje `UP, LEFT, DOWN, RIGHT` a duchové v `GameLogic.step` zpracovávají `rng` postupně v pořadí seznamu `state.ghosts`. Nikde neexistuje sdílený mutovatelný stav ani paralelní závod vláken.

Náhoda se po fázi 4 spotřebovává jen u vystrašených duchů na křižovatkách; ostatní chování (AI, režimy, domeček, kolize) je čistě funkcí stavu.

> **Proč ne „coroutine na každého ducha“?** Výukový experiment (větev `experiment/coroutine-per-ghost`, test `CoroutinePerGhostTest`) ukázal, že souběh není determinismus: na `Dispatchers.Default` se pořadí tahů duchů a tím i přidělování náhody mezi běhy liší, v `runTest` je výsledek stálý jen díky jednovláknovému testovacímu plánovači a `delay` nejde zrychlit pod rozlišení milisekundy. Čistý krok `step` je rychlý, reprodukovatelný a nezávislý na vláknech.

---

## 8. Bludiště, pravidla a konstanty

### 8.1 Znaky textové mapy (`Maze` a `CLASSIC_MAZE_ROWS`)

Klasické bludiště `CLASSIC_MAZE_ROWS` má rozměr `28 × 31` dlaždic, obsahuje 4 power pellety (`o`), symetrický tunel na řádku `14` a centrální domeček duchů uzavřený dveřmi `-`.

| Znak | Význam | Pac-Man (`canPacmanEnter`) | Duch (`Ghost.canEnter`) |
|------|--------|----------------------------|-------------------------|
| `#` | Zeď | neprojde | neprojde |
| `-` | Dveře domečku duchů | neprojde | projde jen `IN_HOUSE`/`LEAVING` |
| `.` | Podlaha s obyčejnou tečkou | projde (+10 b., `PelletEaten`) | projde |
| `o` | Podlaha s power pelletem | projde (+50 b., `PowerPelletEaten`) | projde |
| ` ` (mezera) | Prázdná podlaha | projde | projde |
| `P` | Startovní pozice Pac-Mana (podlaha bez tečky) | projde | projde |
| `G` | Startovní pozice ducha (podlaha bez tečky) | projde | projde |

`Maze.init` vyžaduje, aby všechny řádky měly stejnou šířku (`rows.first().length`) a mapa obsahovala právě jeden start `'P'`.

Odvozené údaje: `houseExit` je dlaždice nad **prvními dveřmi** v pořadí čtení (na klasické mapě `(13, 11)`), `null` pokud bludiště dveře nemá. `tunnel` je v každém řádku otevřeném na obou okrajích úsek od okraje dovnitř, dokud jsou nad i pod dlaždicí zdi (na klasické mapě `x` 0–5 a 22–27 na řádku 14).

### 8.2 Pravidla (`Rules`)

| Pravidlo | Hodnota | Význam |
|----------|---------|--------|
| `TICKS_PER_SECOND` | `60` | Cílová frekvence simulace (používá pacer v `engine`) |
| `pacmanTicksPerTile(level)` | `max(5, 8 − (level − 1))` | Ticky na dlaždici pro Pac-Mana (`7,5` dl/s na levelu 1) |
| `ghostTicksPerTile(level)` | `max(5, 9 − (level − 1))` | Ticky na dlaždici pro ducha |
| `GHOST_SLOW_TICKS_PER_TILE` | `16` | Vystrašený duch a duch v tunelu (nezávisle na levelu) |
| `PELLET_SCORE` / `POWER_PELLET_SCORE` | `10` / `50` | Body za tečku a power pellet |
| `ghostScore(n)` | `200 shl min(n, 3)` | Body za `n`-tého ducha po jednom power pelletu: 200/400/800/1600 |
| `START_LIVES` | `3` | Počáteční počet životů |
| tabulka režimů | 420, 1200, 420, 1200, 300, 1200, 300 ticků, pak Chase | Scatter/Chase střídavě (7 s / 20 s / 7 s / 20 s / 5 s / 20 s / 5 s / ∞) |
| `frightenedTicks(level)` | `max(60, 360 − 60·(level − 1))` | Délka vystrašení: 6 s, každý level o 1 s méně, nejméně 1 s |
| `GHOST_RELEASE_INTERVAL` | `120` | Duch s indexem `i` vyjde `i · 120` ticků po začátku života/levelu |
| `EATEN_GHOST_HOME_TICKS` | `180` | Jak dlouho snědený duch čeká v domečku |
| `AMBUSH_AHEAD` / `FLANK_AHEAD` | `4` / `2` | Předstih cílů AMBUSHERa a FLANKERa |
| `WANDERER_SHY_DISTANCE` | `8` | Vzdálenost, blíž než které WANDERER utíká do rohu |

### 8.3 Zjednodušení oproti originálu

- Snědený duch se okamžitě objeví v domečku (žádné „oči“ cestou zpět).
- Žádná pauza „READY“ po smrti ani po dokončení levelu, žádné ovoce ani „Elroy“.
- Rozhodování ducha probíhá na středu aktuální dlaždice, ne o dlaždici dopředu.
- Rychlost se mění jen na hranici dlaždice (frightened, tunel, level).
- Tabulka režimů stojí po dobu frightened a po smrti i novém levelu začíná od nuly.
