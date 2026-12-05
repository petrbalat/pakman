# Pakman — Čisté herní jádro (`core`)

> Balíček: `cz.balat.pakman.core` · Stav: Fáze 1 (viz [PRD.md](PRD.md))

Čisté herní jádro implementuje kompletní pravidla a stav simulace bez jakékoli závislosti na coroutines, čase (`delay`, systémové hodiny), náhodě mimo stav (`Random.Default`) nebo UI. Celá simulace je postavená na čisté deterministické transformaci:

```
GameLogic.step(state, input) -> StepResult(nextState, events)
```

O tom, *kdy* a v jakém tempu se `step` volá (reálný čas 60 ticků/s, zrychlený headless běh, testy s virtuálním časem nebo lock-step RL server), rozhoduje až vnější vrstva (`engine`, `Headless`, případně `env`).

## 1. Přehled souborů balíčku `core`

| Soubor | Veřejné typy / definice | Role v jádru |
|--------|-------------------------|--------------|
| `GameLogic.kt` | `GameLogic`, `StepResult` | Vstupní bod jádra: inicializace `initial()` a čistý krok `step()` |
| `GameState.kt` | `GameState`, `GameStatus` | Neměnný snímek kompletního stavu hry včetně ticku a RNG |
| `Actors.kt` | `Mover`, `Pacman`, `Ghost`, `GhostId` | Sdílená mechanika pohybu po mřížce a chování Pac-Mana a duchů |
| `Maze.kt` | `Maze` | Neměnná mapa bludiště, parsování znaků, dotazy na zdi/dveře a tunel |
| `ClassicMaze.kt` | `CLASSIC_MAZE_ROWS` | Textová definice klasického bludiště 28 × 31 dlaždic |
| `Pos.kt` | `Pos` | Souřadnice dlaždice `(x, y)` v mřížce |
| `Direction.kt` | `Direction` | Čtyři směry pohybu (`UP`, `DOWN`, `LEFT`, `RIGHT`) a opačný směr |
| `Rng.kt` | `Rng` | Neměnný deterministický generátor SplitMix64 zabalený v `value class` |
| `GameEvent.kt` | `GameEvent`, `PelletEaten`, `PowerPelletEaten`, `LevelCleared` | Události vyprodukované během jednoho ticku |
| `Rules.kt` | `Rules` | Konstanty pravidel (rychlosti v ticích, skóre, počáteční životy) |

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
        +isGameOver: Boolean
    }

    class GameStatus {
        <<enumeration>>
        PLAYING
        CLEARED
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
        +isWall(pos: Pos) Boolean
        +isDoor(pos: Pos) Boolean
        +neighbor(pos: Pos, dir: Direction) Pos
        +canPacmanEnter(pos: Pos) Boolean
        +canGhostEnter(pos: Pos) Boolean
        +classic()$ Maze
    }

    class Rules {
        <<object>>
        +TICKS_PER_SECOND: Int = 60
        +PACMAN_TICKS_PER_TILE: Int = 8
        +GHOST_TICKS_PER_TILE: Int = 9
        +PELLET_SCORE: Int = 10
        +POWER_PELLET_SCORE: Int = 50
        +START_LIVES: Int = 3
    }

    class Mover {
        <<data class>>
        +pos: Pos
        +dir: Direction
        +progress: Int
        +advance(maze: Maze, ticksPerTile: Int, canEnter) Mover
        +reverse(maze: Maze, ticksPerTile: Int) Mover
    }

    class Pacman {
        <<data class>>
        +mover: Mover
        +desiredDir: Direction
        +move(maze: Maze, input: Direction?) Pacman
    }

    class Ghost {
        <<data class>>
        +id: GhostId
        +mover: Mover
        +move(maze: Maze, rng: Rng) Pair~Ghost, Rng~
    }

    class GhostId {
        <<enumeration>>
        CHASER
        AMBUSHER
        FLANKER
        WANDERER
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

    class PelletEaten {
        <<data class>>
        +pos: Pos
    }

    class PowerPelletEaten {
        <<data class>>
        +pos: Pos
    }

    class LevelCleared {
        <<data object>>
    }

    GameLogic ..> GameState
    GameLogic ..> StepResult
    GameLogic ..> Rules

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

    Mover *-- Pos
    Mover --> Direction : dir

    GameEvent <|.. PelletEaten
    GameEvent <|.. PowerPelletEaten
    GameEvent <|.. LevelCleared
```

### Poznámky k datovému modelu

- **Neměnnost (`GameState`):** Celý stav je strom `data class` a immutable kolekcí (`Set<Pos>`, `List<Ghost>`). Nový tick vždy vytvoří novou instanci přes `copy(...)`, takže stav lze bezpečně sdílet přes `StateFlow` a v testech přímo porovnávat přes `==`.
- **`Maze` a rovnost:** Odvozené vlastnosti (`pellets`, `powerPellets`, `pacmanStart`, `ghostStarts`) jsou v těle třídy mimo primární konstruktor — do `equals` a `hashCode` tedy vstupuje pouze `rows`. `Maze.classic()` vrací jednu sdílenou neměnnou instanci z `CLASSIC_MAZE_ROWS`.
- **Sdílený `Mover`:** Základní posun po mřížce a otočku o 180° mezi dlaždicemi řeší jediný datový typ `Mover`. `Pacman` i `Ghost` se liší jen rychlostí (`Rules.PACMAN_TICKS_PER_TILE` vs `Rules.GHOST_TICKS_PER_TILE`), rozhodováním o směru a predikátem průchodnosti (`Maze::canPacmanEnter` vs `Maze::canGhostEnter`).
- **Bezalokační `Rng`:** `Rng` je `@JvmInline value class` nad jediným `Long` stavem, takže uvnitř `GameState` nezavádí zbytečnou alokaci obalového objektu.

---

## 3. Inicializace hry (`GameLogic.initial`)

Volání `GameLogic.initial(seed, maze)` sestaví výchozí `GameState` pro `tick = 0` na zadaném bludišti (výchozí je `Maze.classic()`):

- **Pac-Man:** začíná na `maze.pacmanStart` otočený doleva (`Direction.LEFT`), s `progress = 0` a bufferem směru `desiredDir = Direction.LEFT`.
- **Duchové:** spárují se podle `GhostId.entries.zip(maze.ghostStarts)` v pořadí čtení bludiště (řádek, sloupec); každý začíná na své startovní dlaždici otočený nahoru (`Direction.UP`, `progress = 0`).
- **Sběratelné prvky:** `pellets` a `powerPellets` se zkopírují přímo z `maze.pellets` a `maze.powerPellets`.
- **Metastav:** `score = 0`, `lives = Rules.START_LIVES` (`3`), `level = 1`, `status = GameStatus.PLAYING`, `rng = Rng(seed)`.

---

## 4. Průběh jednoho ticku (`GameLogic.step`)

Každý tick posune simulaci o `1/60` virtuální sekundy. `GameLogic.step(state, input)` provede fáze v pevném pořadí: kontrola konce hry, pohyb Pac-Mana, jedení teček, pohyb duchů v pevném pořadí s protahováním `Rng`, vyhodnocení konce levelu a inkrementace `tick`.

### 4.1 Tok řízení v `GameLogic.step`

```mermaid
flowchart TD
    START(["Vstup: state, input"]) --> CHECK_END{"state.isGameOver?"}
    CHECK_END -- Ano --> RET_SAME(["Návrat: StepResult(state, emptyList)"])
    CHECK_END -- Ne --> MOVE_PAC["pacman = state.pacman.move(maze, input)"]
    MOVE_PAC --> CHECK_CENTER{"pacman.mover.progress == 0?"}
    CHECK_CENTER -- Ne --> GHOSTS
    CHECK_CENTER -- Ano --> CHECK_PELLET{"pos in pellets?"}
    CHECK_PELLET -- Ano --> EAT_PELLET["pellets -= pos, score += 10, events += PelletEaten(pos)"] --> GHOSTS
    CHECK_PELLET -- Ne --> CHECK_POWER{"pos in powerPellets?"}
    CHECK_POWER -- Ano --> EAT_POWER["powerPellets -= pos, score += 50, events += PowerPelletEaten(pos)"] --> GHOSTS
    CHECK_POWER -- Ne --> GHOSTS

    GHOSTS["Cyklus přes state.ghosts v pevném pořadí"] --> MOVE_GHOST["(moved, rng) = ghost.move(maze, rng)"]
    MOVE_GHOST --> CHECK_CLEAR{"pellets.isEmpty() && powerPellets.isEmpty()?"}
    CHECK_CLEAR -- Ano --> ADD_CLEAR["events += LevelCleared, status = CLEARED"] --> BUILD_NEXT
    CHECK_CLEAR -- Ne --> KEEP_PLAY["status = PLAYING"] --> BUILD_NEXT
    BUILD_NEXT["next = state.copy(tick = state.tick + 1, ...)"] --> RET(["Návrat: StepResult(next, events)"])
```

### 4.2 Sekvenční pohled jednoho aktivního ticku

```mermaid
sequenceDiagram
    participant C as Volající (GameEngine / Test)
    participant GL as GameLogic
    participant P as Pacman
    participant M as Mover
    participant G as Ghost
    participant R as Rng
    participant MZ as Maze

    C->>GL: step(state, input)
    GL->>P: move(maze, input)
    alt desired == opposite uprostřed hrany
        P->>M: reverse(maze, 8)
        M->>MZ: neighbor(pos, dir)
    end
    P->>M: advance(maze, 8, canPacmanEnter)
    M->>MZ: neighbor / canPacmanEnter
    P-->>GL: nový Pacman

    Note over GL: Pokud pacman.mover.progress == 0, zkontroluje pellets a powerPellets a přičte skóre

    loop pro každého ducha v state.ghosts
        GL->>G: move(maze, rng)
        opt progress == 0 a na křižovatce jsou >= 2 směry
            G->>MZ: canGhostEnter(neighbor)
            G->>R: nextInt(options.size)
            R-->>G: index, nextRng
        end
        G->>M: advance(maze, 9, canGhostEnter)
        G-->>GL: nový Ghost, nextRng
    end

    Note over GL: Kontrola vyprázdnění teček (LevelCleared), tick + 1 a sestavení nového GameState
    GL-->>C: StepResult(nextState, events)
```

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
- **Vodorovný tunel:** `Maze.neighbor(pos, dir)` zalamuje pouze sloupec pomocí `mod`: `Pos((pos.x + dir.dx).mod(width), pos.y + dir.dy)`. V klasickém bludišti je takto propojen levý a pravý okraj na řádku `14`. Svislé souřadnice se nezalamují — cokoli mimo `0 until height` hlásí `isWall` jako zeď.
- **Rychlosti:** Pac-Man projde jednu dlaždici za `8` ticků (`60 / 8 = 7,5` dlaždice/s), duch za `9` ticků (`60 / 9 ≈ 6,67` dlaždice/s).

### 5.2 Pohyb Pac-Mana (`Pacman.move`)

Pac-Man drží v `desiredDir` poslední požadovaný směr (input buffer). Pokud hráč drží nebo klepne do směru ještě před křižovatkou, Pac-Man zatočí při prvním příchodu na střed dlaždice, kde je daný směr průchozí. Otočka o 180° je povolena okamžitě i uprostřed hrany.

```mermaid
flowchart TD
    IN(["Vstup: maze, input"]) --> DES["desired = input ?: desiredDir"]
    DES --> AT_CENTER{"mover.progress == 0?"}

    AT_CENTER -- Ano --> CAN_TURN{"canPacmanEnter(neighbor(pos, desired))?"}
    CAN_TURN -- Ano --> SET_DIR["turned = mover.copy(dir = desired)"] --> ADV
    CAN_TURN -- Ne --> KEEP_DIR["turned = mover (drží původní dir)"] --> ADV

    AT_CENTER -- Ne --> IS_OPP{"desired == mover.dir.opposite?"}
    IS_OPP -- Ano --> REV["turned = mover.reverse(maze, 8): pos = neighbor(pos, dir), dir = dir.opposite, progress = 8 - progress"] --> ADV
    IS_OPP -- Ne --> KEEP_MID["turned = mover (zůstává v pohybu)"] --> ADV

    ADV["moved = turned.advance(maze, 8, canPacmanEnter)"] --> OUT(["Návrat: Pacman(moved, desired)"])
```

- Při `reverse` mezi dlaždicemi se prohodí výchozí a cílová dlaždice (`neighbor(pos, dir)`), otočí směr (`dir.opposite`) a zbytek dráhy se zrcadlí (`ticksPerTile - progress`). Například z `progress = 2` (2/8 z `A` do `B`) vznikne `progress = 6` z `B` do `A`, takže zbývají přesně 2 ticky zpět na `A`.
- Pokud `desired` na středu dlaždice míří do zdi, `turned` zůstane v původním směru `mover.dir` (Pac-Man jede rovně, nebo zastaví před čelní zdí), ale `desired` zůstává uložen pro příští možnou odbočku.

### 5.3 Pohyb ducha (`Ghost.move`)

Ve fázi 1 používají duchové jednoduchou náhodnou procházku bez otočky o 180° (otočí se jen ve slepé uličce). Rozhodují se výhradně na středu dlaždice (`progress == 0`), a to v pevném pořadí `Direction.entries` (`UP`, `DOWN`, `LEFT`, `RIGHT`).

```mermaid
flowchart TD
    IN(["Vstup: maze, rng"]) --> AT_CENTER{"mover.progress == 0?"}
    AT_CENTER -- Ne --> ADV["advance(maze, 9, canGhostEnter)"] --> RET_NO_RNG(["Návrat: Pair(ghost, rng)"])

    AT_CENTER -- Ano --> FILTER["options = Direction.entries kde dir != dir.opposite a canGhostEnter(neighbor)"]
    FILTER --> SIZE{"options.size"}

    SIZE -- "0 (slepá ulička)" --> DEAD_END["dir = mover.dir.opposite (bez RNG)"] --> MOVE_STEP
    SIZE -- "1 (chodba / zatáčka)" --> SINGLE["dir = options.single() (bez RNG)"] --> MOVE_STEP
    SIZE -- ">= 2 (křižovatka)" --> RAND["(index, nextRng) = rng.nextInt(options.size); dir = options[index]"] --> MOVE_STEP

    MOVE_STEP["m = mover.copy(dir = dir); moved = m.advance(maze, 9, canGhostEnter)"] --> RET(["Návrat: Pair(Ghost(id, moved), nextRng)"])
```

- Generátor `rng` se spotřebovává **pouze na skutečných křižovatkách** (`options.size >= 2`). V chodbách, zatáčkách a slepých uličkách se stav `rng` nemění.
- Na rozdíl od Pac-Mana používají duchové `Maze::canGhostEnter`, takže mohou projít dveřmi domečku (`-`).

---

## 6. Stavový automat hry

```mermaid
stateDiagram-v2
    [*] --> PLAYING : GameLogic.initial(seed, maze)
    PLAYING --> PLAYING : step() - zůstávají tečky nebo power pellety
    PLAYING --> CLEARED : step() - poslední tečka snědena / LevelCleared
    CLEARED --> CLEARED : step() - isGameOver == true, vrací stav beze změny
```

> `GameStatus.GAME_OVER` je v enumu již definován, ale ve fázi 1 ještě nenastává — ztráta životů při kolizi s duchem a konec hry po vyčerpání životů přibydou ve fázi 4.

---

## 7. Determinismus a generátor `Rng` (SplitMix64)

Každý běh hry se stejným `seed` a stejnou posloupností `input` musí dávat bit po bitu stejný `GameState`. Jádro toho dosahuje třemi vlastnostmi:

1. **Vlastní implementace SplitMix64 (`Rng`):** Nezávisí na interních změnách `kotlin.random.Random` mezi verzemi standardní knihovny, takže uložené záznamy epizod (replay) zůstanou reprodukovatelné dlouhodobě.
2. **Čistá funkce přechodu:** `nextLong()` přičte ke stavu konstantu `GOLDEN_GAMMA` (`0x9E3779B97F4A7C15`), aplikuje dva xorshift-násobící mixy (`MIX_1`, `MIX_2`) a finální xor-shift (`z xor (z ushr 31)`), přičemž vrátí pár `(hodnota, Rng(novýStav))`. `nextInt(bound)` odřízne znaménkový bit přes `(value ushr 1) % bound`.
3. **Fixní pořadí vyhodnocování:** `Direction.entries` má pevné pořadí (`UP`, `DOWN`, `LEFT`, `RIGHT`) a duchové v `GameLogic.step` zpracovávají `rng` postupně jeden po druhém v pořadí seznamu `state.ghosts`. Nikde neexistuje sdílený mutovatelný stav ani paralelní závod vláken.

---

## 8. Bludiště, pravidla a návaznost na Fázi 4

### 8.1 Znaky textové mapy (`Maze` a `CLASSIC_MAZE_ROWS`)

Klasické bludiště `CLASSIC_MAZE_ROWS` má rozměr `28 × 31` dlaždic, obsahuje 4 power pellety (`o`), symetrický tunel na řádku `14` a centrální domeček duchů uzavřený dveřmi `-`.

| Znak | Význam | Pac-Man (`canPacmanEnter`) | Duch (`canGhostEnter`) |
|------|--------|----------------------------|------------------------|
| `#` | Zeď | neprojde | neprojde |
| `-` | Dveře domečku duchů | neprojde | projde |
| `.` | Podlaha s obyčejnou tečkou | projde (+10 b., `PelletEaten`) | projde |
| `o` | Podlaha s power pelletem | projde (+50 b., `PowerPelletEaten`) | projde |
| ` ` (mezera) | Prázdná podlaha | projde | projde |
| `P` | Startovní pozice Pac-Mana (podlaha bez tečky) | projde | projde |
| `G` | Startovní pozice ducha (podlaha bez tečky) | projde | projde |

`Maze.init` vyžaduje, aby všechny řádky měly stejnou šířku (`rows.first().length`) a mapa obsahovala právě jeden start `'P'`.

### 8.2 Konstanty pravidel (`Rules`)

| Konstanta | Hodnota | Význam |
|-----------|---------|--------|
| `TICKS_PER_SECOND` | `60` | Cílová frekvence simulace (používá pacer v `engine`) |
| `PACMAN_TICKS_PER_TILE` | `8` | Počet ticků na 1 dlaždici pro Pac-Mana (`7,5` dl/s) |
| `GHOST_TICKS_PER_TILE` | `9` | Počet ticků na 1 dlaždici pro ducha (`~6,67` dl/s) |
| `PELLET_SCORE` | `10` | Body za snědenou tečku |
| `POWER_PELLET_SCORE` | `50` | Body za snědený power pellet |
| `START_LIVES` | `3` | Počáteční počet životů |

### 8.3 Co jádro ve Fázi 1 záměrně neřeší (rozšíření ve Fázi 4)

- Kolize Pac-Man × duch (stejná dlaždice nebo prohození dlaždic během ticku), ztráta života, reset pozic a přechod do `GameStatus.GAME_OVER`.
- Přechod na další level (`level + 1`) po vyčištění bludiště a zrychlování podle čísla levelu.
- Režimy duchů (časovaná tabulka `Scatter` / `Chase`, `Frightened` po snědení power pelletu, zrychlení/zpomalení duchů v tunelu a režimu frightened).
- Cílová AI jednotlivých `GhostId` (`CHASER`, `AMBUSHER`, `FLANKER`, `WANDERER`) a časované vypouštění duchů z domečku.
