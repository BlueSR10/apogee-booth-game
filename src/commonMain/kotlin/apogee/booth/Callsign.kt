package apogee.booth

import apogee.sim.Rng

/** Anonymous, friendly names for results, derived from the run digest so no personal data is needed at the booth. */
object Callsign {
    private val FIRST = arrayOf(
        "Silver", "Velvet", "Crimson", "Quiet", "Brisk", "Amber", "Lucky", "Cobalt", "Neon", "Gentle",
        "Rapid", "Misty", "Golden", "Wild", "Lunar", "Solar", "Frosty", "Bright", "Swift", "Cosmic",
    )
    private val SECOND = arrayOf(
        "Gale", "Comet", "Falcon", "Kite", "Orbit", "Spark", "Drift", "Heron", "Meteor", "Zephyr",
        "Aurora", "Swallow", "Nova", "Breeze", "Condor", "Pulse", "Vapor", "Photon", "Skiff", "Glider",
    )

    fun of(digest: Int, score: Int): String {
        val r = Rng(Rng.mix(digest, score))
        return FIRST[r.below(FIRST.size)] + " " + SECOND[r.below(SECOND.size)]
    }
}
