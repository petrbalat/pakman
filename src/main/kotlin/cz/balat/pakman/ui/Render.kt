package cz.balat.pakman.ui

import androidx.compose.ui.geometry.Offset
import cz.balat.pakman.core.Mover

/**
 * Poloha entity v jednotkách dlaždic (levý horní roh dlaždice, střed řeší kreslení):
 * dlaždice [Mover.pos] posunutá ve směru pohybu o `progress / ticksPerTile`. Díky tomu UI
 * pohyb plynule interpoluje, i když se jádro hýbe po celých dlaždicích.
 * [ticksPerTile] je zatím konstanta z `Rules`; ve fázi 4 (frightened, tunel, levely) přijde ze stavu.
 */
fun Mover.tileOffset(ticksPerTile: Int): Offset {
    val fraction = progress.toFloat() / ticksPerTile
    return Offset(pos.x + dir.dx * fraction, pos.y + dir.dy * fraction)
}
