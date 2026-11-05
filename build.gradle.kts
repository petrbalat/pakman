import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.5.0"
    kotlin("plugin.compose") version "2.5.0"
    kotlin("plugin.serialization") version "2.5.0"
    id("org.jetbrains.compose") version "1.13.0"
}

group = "cz.balat"
version = "1.0.0"

val composeVersion = "1.13.0"
val coroutinesVersion = "1.11.0"
val mainClassName = "cz.balat.pakman.MainKt"
// Vypne úvodní hlášku kotlin-logging na stdout.
val appJvmArgs = listOf("-Dkotlin-logging.logStartupMessage=false")

dependencies {
    implementation("org.jetbrains.compose.ui:ui:$composeVersion")
    implementation("org.jetbrains.compose.foundation:foundation:$composeVersion")
    implementation("org.jetbrains.compose.material3:material3:$composeVersion")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:$coroutinesVersion")
    // Poskytuje Dispatchers.Main (Swing EDT), na kterém běží Compose Desktop.
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:$coroutinesVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    implementation("org.slf4j:slf4j-api:2.0.20")
    implementation("io.github.oshai:kotlin-logging-jvm:8.0.7")
    runtimeOnly("ch.qos.logback:logback-classic:1.6.8")

    testImplementation(kotlin("test"))
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:$coroutinesVersion")
    testImplementation("org.jetbrains.compose.ui:ui-test:$composeVersion")
}

kotlin {
    jvmToolchain(25)
}

tasks.test {
    useJUnitPlatform()
}

// Velká část API kotlinx-coroutines-test (currentTime, advanceTimeBy…) je stále experimentální.
tasks.compileTestKotlin {
    compilerOptions.optIn.addAll(
        "kotlinx.coroutines.ExperimentalCoroutinesApi",
        "androidx.compose.ui.test.ExperimentalTestApi",
    )
}

compose.desktop {
    application {
        mainClass = mainClassName
        args += "--mode=ui"
        jvmArgs += appJvmArgs

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "pakman"
            packageVersion = "1.0.0"
        }
    }
}

// Režimy bez okna spouštíme přes obyčejný JavaExec se stejným toolchainem jako kompilace.
listOf("runHeadless" to "headless", "runServer" to "server").forEach { (taskName, mode) ->
    tasks.register<JavaExec>(taskName) {
        group = "application"
        description = "Spustí Pakman v režimu --mode=$mode."
        classpath = sourceSets.main.get().runtimeClasspath
        mainClass = mainClassName
        args("--mode=$mode")
        jvmArgs(appJvmArgs)
        javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
    }
}
