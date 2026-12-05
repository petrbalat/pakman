# Pakman

## Project Overview
Minimální desktopová aplikace v Kotlinu s Jetpack Compose (Compose Multiplatform, desktop/JVM target). Jeden Gradle modul (root), vstupní bod `main()` otevírá jedno okno.

## Konvence pro komentáře
Komentáře v kódu piš stručně — typicky ~3 řádky (proč, ne co). Žádné dlouhé rozbory.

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
└── src/main/kotlin/
    └── Main.kt             # fun main() = application { Window(...) }
```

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
