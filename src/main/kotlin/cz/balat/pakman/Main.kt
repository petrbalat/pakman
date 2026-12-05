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

/** Hodnota argumentu `--<name>=<hodnota>`, nebo `null`, pokud argument chybí. */
fun argValue(args: Array<String>, name: String): String? =
    args.firstOrNull { it.startsWith("--$name=") }?.substringAfter("=")

/** Vstupní bod: podle režimu spustí UI, headless běh nebo HTTP server. */
fun main(args: Array<String>) {
    val mode = parseMode(args)
    logger.info { "Pakman startuje v režimu $mode" }
    when (mode) {
        Mode.UI -> runUi(args)
        Mode.HEADLESS -> runHeadless(args)
        Mode.SERVER -> logger.warn { "Server režim zatím není implementován (fáze 7)." }
    }
}
