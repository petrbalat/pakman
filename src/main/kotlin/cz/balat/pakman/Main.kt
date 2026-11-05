package cz.balat.pakman

import cz.balat.pakman.ui.runUi
import io.github.oshai.kotlinlogging.KotlinLogging

private val logger = KotlinLogging.logger {}

/** Režim běhu aplikace, volený argumentem `--mode=`. */
enum class Mode { UI, HEADLESS, SERVER }

/**
 * Najde v argumentech `--mode=<ui|headless|server>`; bez něj vrací [Mode.UI].
 * Neznámá hodnota vyhodí výjimku (jednoduchost před robustností).
 */
fun parseMode(args: Array<String>): Mode =
    args.firstOrNull { it.startsWith("--mode=") }
        ?.substringAfter("=")
        ?.let { Mode.valueOf(it.uppercase()) }
        ?: Mode.UI

/** Vstupní bod: podle režimu spustí UI, headless běh nebo HTTP server. */
fun main(args: Array<String>) {
    val mode = parseMode(args)
    logger.info { "Pakman startuje v režimu $mode" }
    when (mode) {
        Mode.UI -> runUi()
        Mode.HEADLESS -> logger.warn { "Headless režim zatím není implementován (fáze 2)." }
        Mode.SERVER -> logger.warn { "Server režim zatím není implementován (fáze 7)." }
    }
}
