package cz.balat.pakman.core

private val GOLDEN_GAMMA = 0x9E3779B97F4A7C15uL.toLong()
private val MIX_1 = 0xBF58476D1CE4E5B9uL.toLong()
private val MIX_2 = 0x94D049BB133111EBuL.toLong()

/**
 * Neměnný generátor náhody SplitMix64. Každé volání vrací hodnotu **i nový generátor**,
 * takže stav hry zůstává immutable a stejný seed dává vždy stejnou posloupnost.
 * Vlastní implementace místo `kotlin.random`, aby replay nezávisel na verzi standardní knihovny.
 */
@JvmInline
value class Rng(val state: Long) {

    /** Další 64bitová hodnota a generátor posunutý o jeden krok. */
    fun nextLong(): Pair<Long, Rng> {
        val s = state + GOLDEN_GAMMA
        var z = s
        z = (z xor (z ushr 30)) * MIX_1
        z = (z xor (z ushr 27)) * MIX_2
        return (z xor (z ushr 31)) to Rng(s)
    }

    /** Další číslo z intervalu `0 until bound` (zanedbatelné zkreslení modulem je pro hru v pořádku). */
    fun nextInt(bound: Int): Pair<Int, Rng> {
        val (value, next) = nextLong()
        return ((value ushr 1) % bound).toInt() to next
    }
}
