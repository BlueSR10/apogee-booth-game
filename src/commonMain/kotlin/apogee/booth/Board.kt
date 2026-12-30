package apogee.booth

import kotlinx.serialization.Serializable

/** One saved round on the booth leaderboard. The replay [code] is the proof; [score] is only a cache. */
@Serializable
class Entry(val code: String, val score: Int, val alt: Int, val at: Long, val callsign: String, val course: Int)

object Board {
    /** Rank (1-based) the given score would take among [entries]. */
    fun rankOf(entries: List<Entry>, score: Int): Int = 1 + entries.count { it.score > score }

    /** Share of earlier players this score beats, 0..100. */
    fun percentile(entries: List<Entry>, score: Int): Int {
        if (entries.isEmpty()) return 100
        val beaten = entries.count { it.score < score }
        return (beaten * 100) / entries.size
    }

    fun top(entries: List<Entry>, n: Int): List<Entry> = entries.sortedByDescending { it.score }.take(n)

    /** Title earned by the highest layer reached. */
    fun title(layer: Int, reachedLimit: Boolean): String = when {
        reachedLimit -> "Beyond the Limit"
        layer >= 4 -> "Exosphere Pilot"
        layer == 3 -> "Thermosphere Ace"
        layer == 2 -> "Mesosphere Climber"
        layer == 1 -> "Stratosphere Scout"
        else -> "Cloud Hopper"
    }
}

/** Collective climb of everyone at the booth, in metres. */
object Ascent {
    /** Metres of altitude to reach each milestone, shown as the booth's shared progress. */
    fun milestoneProgress(total: Long, goal: Long): Double = if (goal <= 0L) 0.0 else (total.toDouble() / goal.toDouble()).coerceIn(0.0, 1.0)
}
