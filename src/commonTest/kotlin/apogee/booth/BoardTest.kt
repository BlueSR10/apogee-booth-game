package apogee.booth

import kotlin.test.Test
import kotlin.test.assertEquals

class BoardTest {
    private fun entry(score: Int) = Entry("code$score", score, score / 2, 0L, "PILOT", 0)

    private val entries = listOf(entry(500), entry(1200), entry(900), entry(900), entry(3000))

    @Test
    fun rankCountsOnlyStrictlyBetterScores() {
        assertEquals(1, Board.rankOf(entries, 4000))
        assertEquals(2, Board.rankOf(entries, 1200 + 1))
        assertEquals(3, Board.rankOf(entries, 900))
        assertEquals(6, Board.rankOf(entries, 100))
    }

    @Test
    fun percentileIsTheShareOfBeatenPlayers() {
        assertEquals(100, Board.percentile(emptyList(), 10))
        assertEquals(80, Board.percentile(entries, 1500))
        assertEquals(20, Board.percentile(entries, 900))
        assertEquals(0, Board.percentile(entries, 100))
    }

    @Test
    fun topIsSortedAndTruncated() {
        assertEquals(listOf(3000, 1200, 900), Board.top(entries, 3).map { it.score })
    }

    @Test
    fun titleFollowsTheHighestLayerAndTheLimit() {
        assertEquals("Cloud Hopper", Board.title(0, false))
        assertEquals("Thermosphere Ace", Board.title(3, false))
        assertEquals("Exosphere Pilot", Board.title(4, false))
        assertEquals("Beyond the Limit", Board.title(4, true))
    }

    @Test
    fun boothProgressIsClampedAndSafeWithoutAGoal() {
        assertEquals(0.5, Ascent.milestoneProgress(30000, 60000))
        assertEquals(1.0, Ascent.milestoneProgress(90000, 60000))
        assertEquals(0.0, Ascent.milestoneProgress(5, 0))
    }
}
