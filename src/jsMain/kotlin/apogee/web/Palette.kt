package apogee.web

import apogee.sim.K
import apogee.sim.Layers

/** Colors of the game; a second set is color-blind safe (blue/orange instead of cyan/amber/red). */
class Palette(
    val accent: IntArray,
    val accent2: IntArray,
    val danger: IntArray,
    val text: IntArray,
    val ghost: IntArray,
) {
    companion object {
        val DEFAULT = Palette(rgb("#2fd6ff"), rgb("#ffc857"), rgb("#ff5d7a"), rgb("#f4fbff"), rgb("#b69cff"))
        val SAFE = Palette(rgb("#3aa0ff"), rgb("#ffb000"), rgb("#ffffff"), rgb("#ffffff"), rgb("#e0e0e0"))
    }
}

/** Sky colors per layer, blended smoothly by altitude. */
object Sky {
    private val TOP = arrayOf(rgb("#3f8fe0"), rgb("#1c56ad"), rgb("#2a2a86"), rgb("#0c0f36"), rgb("#02030d"))
    private val BOTTOM = arrayOf(rgb("#cfeaff"), rgb("#78b4ea"), rgb("#6f5bc0"), rgb("#3a2a78"), rgb("#101847"))

    private fun blend(table: Array<IntArray>, altitude: Double): String {
        val i = Layers.indexAt(altitude)
        if (i >= table.size - 1) return mixColor(table[i], table[i], 0.0)
        val lo = Layers.FLOORS[i]
        val hi = Layers.FLOORS[i + 1]
        val mid = lo + (hi - lo) * 0.55
        return if (altitude < mid) mixColor(table[i], table[i], 0.0) else mixColor(table[i], table[i + 1], smooth((altitude - mid) / (hi - mid)))
    }

    fun top(altitude: Double): String = blend(TOP, altitude)
    fun bottom(altitude: Double): String = blend(BOTTOM, altitude)

    /** 0 at sea level, 1 once the stars are fully visible. */
    fun starAlpha(altitude: Double): Double = smooth((altitude - 900.0) / 2600.0)

    /** Cloud visibility: dense low down, gone in the upper layers. */
    fun cloudAlpha(altitude: Double): Double = 1.0 - smooth((altitude - 1500.0) / 1700.0)

    @Suppress("unused")
    val limit = K.LIMIT_ALTITUDE
}
