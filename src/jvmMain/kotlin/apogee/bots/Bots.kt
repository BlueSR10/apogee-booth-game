package apogee.bots

import apogee.replay.Recorder
import apogee.replay.Run
import apogee.sim.K
import apogee.sim.Rng
import apogee.sim.World

/** A macro action: wait, press until the tether latches, hold for [hold] ticks after the latch, release. */
class Macro(val wait: Int, val hold: Int)

/** Executes one [Macro] tick by tick; usable both for real play and for rollouts on a world copy. */
class MacroRunner(private val m: Macro) {
    private var phase = 0
    private var n = 0
    var done = false
        private set

    /** Returns the button state for this tick given the current world. */
    fun next(w: World): Boolean {
        when (phase) {
            0 -> {
                if (n >= m.wait) {
                    phase = 1
                    n = 0
                    return next(w)
                }
                n++
                return false
            }

            1 -> {
                if (w.attached >= 0) {
                    phase = 2
                    n = 0
                    return next(w)
                }
                n++
                if (n > 14) { // never latched: give up this macro
                    done = true
                    return false
                }
                return true
            }

            else -> {
                if (n >= m.hold) {
                    done = true
                    return false
                }
                n++
                return true
            }
        }
    }
}

object Planner {
    private val WAITS = intArrayOf(0, 3, 6, 10, 15, 22, 30)
    private val HOLDS = IntArray(23) { it * 2 }

    /** Plays [m] on a copy of [w] and returns a value for the resulting state: mechanical energy in metres plus a reach bonus. */
    fun value(w: World, m: Macro): Double {
        val c = w.copy()
        val r = MacroRunner(m)
        val falls0 = c.falls
        var guard = 0
        while (!r.done && !c.finished && guard < 200) {
            c.step(r.next(c))
            guard++
        }
        if (c.finished) return c.score.toDouble() + 1000.0
        if (c.falls > falls0) return -1000.0
        val energy = c.py + (c.vx * c.vx + c.vy * c.vy) / (2.0 * K.G)
        var bonus = 0.0
        val id = c.targetAnchor()
        if (id >= 0) {
            val a = c.anchors[id]
            val gain = a.y - c.py
            if (gain > 0.0) bonus = 0.5 * gain
        }
        return energy + bonus + c.style * 0.5
    }

    /** Candidates sorted best first. */
    fun rank(w: World): List<Pair<Macro, Double>> {
        val out = ArrayList<Pair<Macro, Double>>()
        for (wait in WAITS) for (hold in HOLDS) {
            val m = Macro(wait, hold)
            out.add(m to value(w, m))
        }
        out.sortByDescending { it.second }
        return out
    }
}

/**
 * Plays a round by repeatedly choosing a macro. [jitter] perturbs the timing of the chosen macro and
 * [topK] lets the bot pick among its best few candidates, which models a less precise player.
 */
class Bot(private val jitter: Int, private val topK: Int, seed: Int, private val reaction: Int = 0) {
    private val rng = Rng(seed)
    private var runner: MacroRunner? = null
    private var pause = 0

    fun decide(w: World): Boolean {
        if (pause > 0) {
            pause--
            return false
        }
        var r = runner
        if ((r == null || r.done) && w.pressed) return false
        if (r == null || r.done) {
            val ranked = Planner.rank(w)
            val pick = ranked[rng.below(minOf(topK, ranked.size))].first
            val dw = if (jitter == 0) 0 else rng.below(2 * jitter + 1) - jitter
            val dh = if (jitter == 0) 0 else rng.below(2 * jitter + 1) - jitter
            r = MacroRunner(Macro(maxOf(0, pick.wait + dw + reaction), maxOf(0, pick.hold + dh)))
            runner = r
        }
        val out = r.next(w)
        if (r.done) runner = null
        return out
    }

    companion object {
        fun play(seed: Int, bot: Bot, variant: Int = 0): PlayResult {
            val w = World(seed, K.ROUND_TICKS, variant)
            val rec = Recorder(seed, K.ROUND_TICKS, variant)
            while (!w.finished) {
                val p = bot.decide(w)
                rec.record(w.tick, p)
                w.step(p)
            }
            return PlayResult(w, rec.toRun())
        }
    }
}

class PlayResult(val world: World, val run: Run)
