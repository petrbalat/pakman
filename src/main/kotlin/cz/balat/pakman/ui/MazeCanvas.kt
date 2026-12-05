package cz.balat.pakman.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import cz.balat.pakman.core.Direction
import cz.balat.pakman.core.Ghost
import cz.balat.pakman.core.GhostId
import cz.balat.pakman.core.Pacman
import cz.balat.pakman.core.GameState
import cz.balat.pakman.core.Pos
import kotlin.math.abs

private val WallColor = Color(0xFF2121DE)
private val DoorColor = Color(0xFFFFB8DE)
private val PelletColor = Color(0xFFFFB897)
private val PacmanColor = Color(0xFFFFFF00)
private val FrightenedColor = Color(0xFF4060FF)

private fun ghostColor(id: GhostId): Color = when (id) {
    GhostId.CHASER -> Color(0xFFFF0000)
    GhostId.AMBUSHER -> Color(0xFFFFB8FF)
    GhostId.FLANKER -> Color(0xFF00FFFF)
    GhostId.WANDERER -> Color(0xFFFFB851)
}

/**
 * Vykreslí [state] na plátno: zdi, tečky, Pac-Mana a duchy. Dlaždice se škáluje podle velikosti
 * plátna, takže kreslení funguje při změně velikosti okna i jiném DPI. Je to čistá funkce stavu,
 * i blikání power pelletů se počítá z ticků, ne z hodin.
 */
@Composable
fun MazeCanvas(state: GameState, modifier: Modifier = Modifier) {
    val maze = state.maze
    // clipToBounds: entita v tunelu vyjede za okraj plátna a objeví se na druhé straně.
    Canvas(modifier.aspectRatio(maze.width.toFloat() / maze.height).clipToBounds()) {
        val tile = minOf(size.width / maze.width, size.height / maze.height)

        for (y in 0 until maze.height) {
            for (x in 0 until maze.width) {
                val pos = Pos(x, y)
                when {
                    maze.isWall(pos) -> drawRect(WallColor, Offset(x * tile, y * tile), Size(tile, tile))
                    maze.isDoor(pos) -> drawRect(
                        DoorColor,
                        Offset(x * tile, (y + 0.4f) * tile),
                        Size(tile, tile * 0.2f),
                    )
                }
            }
        }

        state.pellets.forEach { drawCircle(PelletColor, tile * 0.1f, center(it, tile)) }
        // Power pellety blikají podle ticku (15 ticků svítí, 15 ne).
        if (state.tick / 15 % 2 == 0L) {
            state.powerPellets.forEach { drawCircle(PelletColor, tile * 0.4f, center(it, tile)) }
        }

        state.ghosts.forEach { drawGhost(it, tile, frightenedLook(it, state)) }
        drawPacman(state.pacman, tile)
    }
}

private fun center(pos: Pos, tile: Float) = Offset((pos.x + 0.5f) * tile, (pos.y + 0.5f) * tile)

/** Jak vypadá vystrašený duch: tělo modré, v poslední vteřině střídavě bílé (čistá funkce ticku, ne hodin). */
private enum class FrightenedLook { NONE, BLUE, WHITE }

private fun frightenedLook(ghost: Ghost, state: GameState): FrightenedLook = when {
    !ghost.frightened -> FrightenedLook.NONE
    state.frightenedTicks < 120 && state.frightenedTicks / 10 % 2 == 0 -> FrightenedLook.WHITE
    else -> FrightenedLook.BLUE
}

private fun DrawScope.drawPacman(pacman: Pacman, tile: Float) {
    val mover = pacman.mover
    val topLeft = mover.tileOffset() * tile
    // Ústa se otevírají a zavírají během přechodu mezi dlaždicemi; ve stoje jsou zavřená.
    val t = mover.progress.toFloat() / mover.ticksPerTile
    val mouth = 40f * (1f - abs(2f * t - 1f))
    val facing = when (mover.dir) {
        Direction.RIGHT -> 0f
        Direction.DOWN -> 90f
        Direction.LEFT -> 180f
        Direction.UP -> 270f
    }
    drawArc(
        color = PacmanColor,
        startAngle = facing + mouth,
        sweepAngle = 360f - 2 * mouth,
        useCenter = true,
        topLeft = topLeft + Offset(tile * 0.05f, tile * 0.05f),
        size = Size(tile * 0.9f, tile * 0.9f),
    )
}

private fun DrawScope.drawGhost(ghost: Ghost, tile: Float, look: FrightenedLook) {
    val mover = ghost.mover
    val topLeft = mover.tileOffset() * tile
    val body = tile * 0.9f
    val origin = topLeft + Offset(tile * 0.05f, tile * 0.05f)
    val color = when (look) {
        FrightenedLook.NONE -> ghostColor(ghost.id)
        FrightenedLook.BLUE -> FrightenedColor
        FrightenedLook.WHITE -> Color.White
    }

    // Tělo = půlkruh nahoře + obdélník dole.
    drawArc(color, 180f, 180f, true, origin, Size(body, body))
    drawRect(color, origin + Offset(0f, body / 2), Size(body, body / 2))

    // Oči se dívají ve směru pohybu.
    val look = Offset(mover.dir.dx * tile * 0.06f, mover.dir.dy * tile * 0.06f)
    for (eyeX in listOf(0.32f, 0.68f)) {
        val eye = origin + Offset(body * eyeX, body * 0.38f)
        drawCircle(Color.White, tile * 0.13f, eye)
        drawCircle(Color(0xFF2121DE), tile * 0.07f, eye + look)
    }
}
