package apogee.sim

import apogee.replay.Codec
import apogee.replay.Replay
import apogee.replay.Run
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ConformanceTest {
    /** A pseudo-random but fixed input script derived from the integer PRNG only. */
    private fun scriptedRun(seed: Int, scriptSeed: Int): Run {
        val rng = Rng(scriptSeed)
        val edges = ArrayList<Int>()
        var t = 20
        while (t < K.ROUND_TICKS - 5) {
            edges.add(t)
            t += 6 + rng.below(55)
        }
        return Run.of(seed, edges)
    }

    @Test
    fun printGolden() {
        for (s in intArrayOf(1, 2, 3, 12345)) {
            val o = Replay.simulate(scriptedRun(s, s * 7 + 1))!!
            println("GOLDEN seed=$s score=${o.score} alt=${o.maxAlt} digest=${o.digest} end=${o.endTick} catches=${o.catches} falls=${o.falls}")
        }
    }

    @Test
    fun replayIsRepeatable() {
        val run = scriptedRun(7, 99)
        val a = Replay.simulate(run)!!
        val b = Replay.simulate(run)!!
        assertEquals(a.digest, b.digest)
        assertEquals(a.score, b.score)
    }

    @Test
    fun codecRoundTrip() {
        val run = scriptedRun(42, 5)
        val o = Replay.simulate(run)!!
        val text = Codec.encode(run, o.score, o.digest)
        val d = assertNotNull(Codec.decode(text))
        assertEquals(run.seed, d.run.seed)
        assertEquals(run.edges.toList(), d.run.edges.toList())
        assertEquals(o.score, d.claimedScore)
        assertEquals(o.digest, d.claimedDigest)
        assertTrue(text.length < 400, "link payload too long: ${text.length}")
    }
}
