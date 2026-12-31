package apogee.replay

import apogee.booth.HouseRuns
import apogee.sim.K
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CodecTest {
    private fun sampleRun(): Run = Run.of(11, listOf(30, 90, 150, 210, 400, 520))

    @Test
    fun garbageAndTruncatedLinksAreRejected() {
        val run = sampleRun()
        val o = Replay.simulate(run)!!
        val text = Codec.encode(run, o.score, o.digest)
        assertNull(Codec.decode(""))
        assertNull(Codec.decode("not a replay!"))
        assertNull(Codec.decode(text.dropLast(6)))
    }

    @Test
    fun linksWithMoreEdgesThanAnyRealRoundAreRejected() {
        val many = Run.of(11, (0 until 5000).map { it * 2 + 1 }, ticks = K.ROUND_TICKS * 2)
        assertNull(Codec.decode(Codec.encode(many, 0, 0)))
    }

    @Test
    fun auroraVariantTravelsInsideTheLinkAndRaisesTheScore() {
        val house = assertNotNull(Codec.decode(HouseRuns.ALL[0].code)).run
        val aurora = Run(house.rules, house.seed, house.ticks, house.edges, K.VARIANT_AURORA)
        val plain = Replay.simulate(house)!!
        val boosted = Replay.simulate(aurora)!!
        val decoded = assertNotNull(Codec.decode(Codec.encode(aurora, boosted.score, boosted.digest)))
        assertEquals(K.VARIANT_AURORA, decoded.run.variant)
        assertEquals(K.RULES_VERSION, decoded.run.rules)
        assertTrue(boosted.score > plain.score, "perfect chains are worth double under the aurora: ${boosted.score} vs ${plain.score}")
    }

    @Test
    fun runsWithUnorderedOrOutOfRangeEdgesDoNotSimulate() {
        assertNull(Replay.simulate(Run.of(11, listOf(50, 40))))
        assertNull(Replay.simulate(Run.of(11, listOf(10, K.ROUND_TICKS + 5))))
        assertNull(Replay.simulate(Run(K.RULES_VERSION + 1, 11, K.ROUND_TICKS, intArrayOf(10, 20))))
    }
}
