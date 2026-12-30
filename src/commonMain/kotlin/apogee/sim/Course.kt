package apogee.sim

/** A satellite the tether can latch onto. Static anchors have a zero orbit radius. */
class Anchor(
    val id: Int,
    val row: Int,
    val cx: Double,
    val cy: Double,
    private var rx: Double,
    private var ry: Double,
    private val cs: Double,
    private val sn: Double,
    val orbitRadius: Double,
) {
    var x: Double = cx + rx
        private set
    var y: Double = cy + ry
        private set
    var vx: Double = 0.0
        private set
    var vy: Double = 0.0
        private set

    val orbiting: Boolean get() = orbitRadius > 0.0

    /** Advances the orbit by one tick using a literal rotation step (no trigonometry). */
    fun advance() {
        if (!orbiting) return
        val nx = rx * cs - ry * sn
        val ny = rx * sn + ry * cs
        rx = nx
        ry = ny
        val px = x
        val py = y
        x = cx + rx
        y = cy + ry
        vx = (x - px) / K.DT
        vy = (y - py) / K.DT
    }

    fun copy(): Anchor = Anchor(id, row, cx, cy, rx, ry, cs, sn, orbitRadius).also {
        it.x = x; it.y = y; it.vx = vx; it.vy = vy
    }
}

/** Deterministic course generator: (seed) -> all anchors from the ground to the limit. */
object Course {
    private class LayerRule(val orbitChance: Double, val radiusLo: Double, val radiusHi: Double, val speedLo: Int, val speedHi: Int, val gap: Double)

    private val RULES = arrayOf(
        LayerRule(0.40, 12.0, 24.0, 0, 1, 64.0),
        LayerRule(0.70, 20.0, 40.0, 0, 2, 68.0),
        LayerRule(0.85, 30.0, 60.0, 1, 3, 72.0),
        LayerRule(1.00, 40.0, 80.0, 2, 4, 76.0),
        LayerRule(1.00, 50.0, 100.0, 3, 5, 80.0),
    )

    fun generate(seed: Int): Array<Anchor> {
        val out = ArrayList<Anchor>(400)
        // Anchor 0 is the start anchor: the round begins with the tether already latched to it.
        out.add(Anchor(0, 0, 0.0, K.START_ANCHOR_Y, 0.0, 0.0, 1.0, 0.0, 0.0))
        var y = K.START_ANCHOR_Y + 46.0
        var row = 0
        var id = 1
        while (y < K.LIMIT_ALTITUDE + 500.0) {
            val layer = Layers.indexAt(y)
            val rule = RULES[layer]
            val rng = Rng(Rng.mix(seed, row))
            val count = if (rng.nextDouble() < 0.34) 3 else 2
            val xs = DoubleArray(count)
            var placed = 0
            while (placed < count) {
                var cand = 0.0
                var tries = 0
                while (true) {
                    cand = rng.range(-300.0, 300.0)
                    var ok = true
                    for (j in 0 until placed) {
                        val d = cand - xs[j]
                        if (d < 95.0 && d > -95.0) ok = false
                    }
                    tries++
                    if (ok || tries >= 8) break
                }
                xs[placed] = cand
                placed++
            }
            for (j in 0 until count) {
                val cyJ = y + rng.range(-12.0, 12.0)
                val roll = rng.nextDouble()
                val orbits = roll < rule.orbitChance
                if (orbits) {
                    val radius = rng.range(rule.radiusLo, rule.radiusHi)
                    val speedIdx = rule.speedLo + rng.below(rule.speedHi - rule.speedLo + 1)
                    val dirIdx = rng.nextInt() and 63
                    val flip = rng.nextDouble() < 0.5
                    val cs = Tables.STEP_COS[speedIdx]
                    val sn = if (flip) -Tables.STEP_SIN[speedIdx] else Tables.STEP_SIN[speedIdx]
                    out.add(Anchor(id++, row, xs[j], cyJ, radius * Tables.DIR_COS[dirIdx], radius * Tables.DIR_SIN[dirIdx], cs, sn, radius))
                } else {
                    out.add(Anchor(id++, row, xs[j], cyJ, 0.0, 0.0, 1.0, 0.0, 0.0))
                }
            }
            y += rule.gap + rng.range(-10.0, 10.0)
            row++
        }
        return out.toTypedArray()
    }
}
