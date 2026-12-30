package apogee.sim

import apogee.booth.HouseRuns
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

    /**
     * The twelve house runs were recorded on the JVM and carry the score and digest the JVM computed.
     * Replaying them here (on the JVM and again in Node/JavaScript) must reproduce both numbers exactly:
     * this is the cross-platform determinism check for the whole simulation.
     */
    @Test
    fun houseRunsReproduceJvmDigestsOnEveryPlatform() {
        for (h in HouseRuns.ALL) {
            val d = assertNotNull(Codec.decode(h.code), "decode seed ${h.seed}")
            val o = assertNotNull(Replay.simulate(d.run), "simulate seed ${h.seed}")
            assertEquals(d.claimedScore, o.score, "score for seed ${h.seed}")
            assertEquals(d.claimedDigest, o.digest, "digest for seed ${h.seed}")
            assertEquals(h.score, o.score)
            assertTrue(o.catches > 40, "run should exercise many catches, got ${o.catches}")
        }
    }

    @Test
    fun scriptedInputGoldenDigests() {
        val expected = mapOf(1 to -997739745, 2 to 8552611, 3 to -1891518932, 12345 to -588610877)
        for ((s, digest) in expected) {
            val o = assertNotNull(Replay.simulate(scriptedRun(s, s * 7 + 1)))
            assertEquals(digest, o.digest, "digest for seed $s")
        }
    }

    @Test
    fun tamperedReplayDoesNotMatchTheClaimedScore() {
        val h = HouseRuns.ALL[0]
        val d = assertNotNull(Codec.decode(h.code))
        val edges = d.run.edges.copyOf()
        edges[10] = edges[10] + 1
        val o = assertNotNull(Replay.simulate(Run(d.run.rules, d.run.seed, d.run.ticks, edges)))
        assertTrue(o.digest != d.claimedDigest, "a shifted input must change the digest")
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
