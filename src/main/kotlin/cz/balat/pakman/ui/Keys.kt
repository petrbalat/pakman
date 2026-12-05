package cz.balat.pakman.ui

import androidx.compose.ui.input.key.Key
import cz.balat.pakman.core.Direction

/** Namapuje klávesu na směr: šipky a WASD; jiná klávesa vrací `null`. */
fun keyToDirection(key: Key): Direction? = when (key) {
    Key.DirectionUp, Key.W -> Direction.UP
    Key.DirectionDown, Key.S -> Direction.DOWN
    Key.DirectionLeft, Key.A -> Direction.LEFT
    Key.DirectionRight, Key.D -> Direction.RIGHT
    else -> null
}
