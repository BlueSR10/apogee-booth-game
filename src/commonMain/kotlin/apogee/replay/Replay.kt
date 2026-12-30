package apogee.replay

import apogee.sim.K
import apogee.sim.World

/**
 * A recorded round: rules version, seed and the ticks at which the button changed state.
 * The button starts released; edge i toggles it at tick [edges]\[i\]. Nothing else is stored,
 * the score is always recomputed by simulating the run again.
 */
class Run(val rules: Int, val seed: Int, val ticks: Int, val edges: IntArray, val variant: Int = 0) {
    /** Button state at the given tick. */
    fun pressedAt(tick: Int, cursor: IntArray): Boolean {
        var c = cursor[0]
        while (c < edges.size && edges[c] <= tick) c++
        cursor[0] = c
        return (c and 1) == 1
    }

    companion object {
        fun of(seed: Int, edges: List<Int>, ticks: Int = K.ROUND_TICKS, variant: Int = 0): Run = Run(K.RULES_VERSION, seed, ticks, edges.toIntArray(), variant)
    }
}

class Outcome(
    val score: Int,
    val maxAlt: Int,
    val digest: Int,
    val endTick: Int,
    val reachedLimit: Boolean,
    val perfects: Int,
    val falls: Int,
    val catches: Int,
)

object Replay {
    /** Replays a run from scratch. Returns null when the rules version is unknown or the edge list is invalid. */
    fun simulate(run: Run): Outcome? {
        if (run.rules != K.RULES_VERSION || run.variant !in 0..K.VARIANT_AURORA) return null
        if (run.ticks <= 0 || run.ticks > K.ROUND_TICKS * 2) return null
        var last = -1
        for (e in run.edges) {
            if (e <= last || e < 0 || e >= run.ticks) return null
            last = e
        }
        val world = World(run.seed, run.ticks, run.variant)
        val cursor = IntArray(1)
        var t = 0
        while (!world.finished) {
            world.step(run.pressedAt(t, cursor))
            t++
        }
        return outcomeOf(world)
    }

    fun outcomeOf(w: World): Outcome =
        Outcome(w.score, kotlin.math.floor(w.maxAlt).toInt(), w.digest, w.tick, w.reachedLimit, w.perfects, w.falls, w.catches)
}

/** Records button changes while a round is played. */
class Recorder(val seed: Int, val ticks: Int = K.ROUND_TICKS, val variant: Int = 0) {
    private val edges = ArrayList<Int>()
    private var down = false

    fun record(tick: Int, pressed: Boolean) {
        if (pressed != down) {
            edges.add(tick)
            down = pressed
        }
    }

    fun toRun(): Run = Run(K.RULES_VERSION, seed, ticks, edges.toIntArray(), variant)
}
