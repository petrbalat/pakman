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

## Tech Stack
- **Kotlin** 2.5.0 (plugin `kotlin("jvm")` + `kotlin("plugin.compose")` — Compose compiler je součástí Kotlinu, verze se drží shodná s Kotlinem)
- **Compose Multiplatform** 1.13.0 (plugin `org.jetbrains.compose`), Material 3
- **Gradle** 9.8.1 (wrapper) — nejvyšší verze podporovaná Kotlinem 2.5.0, **neupgradovat** bez ověření kompatibility
- **JDK** 25 (`kotlin { jvmToolchain(25) }`), lokálně Corretto 25 v `~/Library/Java/JavaVirtualMachines/corretto-25.0.4.1`

## Struktura
```
pakman/
├── settings.gradle.kts     # repozitáře, rootProject.name
├── build.gradle.kts        # pluginy, závislosti, compose.desktop.application
├── gradle.properties       # configuration cache, build cache
├── doc/PRD.md              # zadání a plán fází
└── src/main/kotlin/
    └── Main.kt             # fun main() = application { Window(...) }
```
Cílová balíčková struktura (`cz.balat.pakman.core | engine | log | env | server | ui`) viz PRD, sekce 4.1.

## Závislosti — důležité
- **Nepoužívat** `compose.desktop.currentOs` ani další `compose.*` aliasy — od CMP 1.13 jsou deprecated.
- Používat explicitní koordináty se stejnou verzí jako plugin:
  - `org.jetbrains.compose.ui:ui`
  - `org.jetbrains.compose.foundation:foundation`
  - `org.jetbrains.compose.material3:material3`
- Artefakt `ui` obsahuje skiko runtime pro všechny desktop OS; při balení se nativní knihovny ostatních OS odstraní automaticky.

## Build Commands
```bash
./gradlew build                     # kompilace
./gradlew run                       # spuštění aplikace (otevře okno)
./gradlew packageDistributionForCurrentOS   # nativní balíček (Dmg/Msi/Deb)
```
Na PATH není systémová Java — pokud Gradle nenajde JVM, nastav
`JAVA_HOME=/Users/balat/Library/Java/JavaVirtualMachines/corretto-25.0.4.1/Contents/Home`.

## Konfigurace aplikace
- `compose.desktop.application.mainClass = "MainKt"` — při přesunu `Main.kt` do balíčku upravit (např. `cz.balat.pakman.MainKt`).
- `nativeDistributions`: `packageName = "pakman"`, `packageVersion = "1.0.0"`.
