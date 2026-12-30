package apogee.sim

/** Tunable constants of rule version [K.RULES_VERSION]. Changing any value requires a new version. */
object K {
    const val RULES_VERSION = 1
    const val TPS = 60
    const val DT = 1.0 / 60.0
    const val ROUND_TICKS = 4500

    const val G = 900.0
    const val DRAG = 0.9994
    const val VMAX = 1050.0

    const val START_ANCHOR_Y = 150.0
    const val START_Y = 20.0
    const val START_VX = 230.0
    const val GRAB_MIN = 34.0
    const val GRAB_MAX = 235.0
    const val ROPE_MIN = 46.0
    const val REEL_SPEED = 85.0
    const val LOOKAHEAD = 0.22
    const val BUFFER_TICKS = 15

    const val NET_DROP = 250.0
    const val NET_BOOST = 360.0
    const val STUN_TICKS = 66
    const val X_LIMIT = 380.0

    const val CATCH_WINDOW_TICKS = 110
    const val CATCH_MIN_GAIN = 18.0
    const val COMBO_MAX = 8
    const val STYLE_PER_COMBO = 10

    const val LIMIT_ALTITUDE = 7000.0
    const val DIGEST_EVERY = 30

    /** Run variant bit: aurora (unlocked by the booth's shared climb) doubles style points. */
    const val VARIANT_AURORA = 1
}

/** The five atmosphere layers a run climbs through. */
object Layers {
    val FLOORS: DoubleArray = doubleArrayOf(0.0, 1000.0, 2200.0, 3600.0, 5200.0)
    val NAMES: Array<String> = arrayOf("Troposphere", "Stratosphere", "Mesosphere", "Thermosphere", "Exosphere")

    fun indexAt(altitude: Double): Int {
        var i = 0
        while (i < FLOORS.size - 1 && altitude >= FLOORS[i + 1]) i++
        return i
    }
}
