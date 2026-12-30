package apogee.booth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KioskTest {
    private fun Kiosk.run(ticks: Int) = repeat(ticks) { tick() }

    @Test
    fun fullCycleStaysWithinTwoMinutes() {
        val k = Kiosk()
        k.press()
        assertEquals(Mode.READY, k.mode)
        k.release()
        var total = 0
        while (k.mode == Mode.READY) {
            k.tick(); total++
        }
        assertEquals(Mode.PLAY, k.mode)
        repeat(4500) {
            k.tick(); total++; if (it % 30 == 0) {
            k.press(); k.release()
        }
        }
        k.roundFinished()
        assertEquals(Mode.RESULT, k.mode)
        while (k.mode == Mode.RESULT) {
            k.tick(); total++
        }
        assertEquals(Mode.ATTRACT, k.mode)
        assertTrue(total <= 120 * 60, "cycle took $total ticks")
    }

    @Test
    fun walkingAwayDuringPlayEndsTheRoundAndResets() {
        val k = Kiosk()
        k.press(); k.release()
        k.run(150)
        assertEquals(Mode.PLAY, k.mode)
        k.run(20 * 60)
        assertEquals(Mode.RESULT, k.mode)
        assertTrue(k.aborted)
        k.run(180)
        assertEquals(Mode.ATTRACT, k.mode)
    }

    @Test
    fun resultAcceptsNextPlayerOnlyAfterMinimumTime() {
        val k = Kiosk()
        k.press(); k.release()
        k.run(150)
        k.roundFinished()
        k.press(); k.release()
        assertEquals(Mode.RESULT, k.mode)
        k.run(80)
        k.press()
        assertEquals(Mode.READY, k.mode)
    }

    @Test
    fun hardResetClearsHeldButtonAndTimers() {
        val k = Kiosk()
        k.press()
        k.hardReset()
        assertEquals(Mode.ATTRACT, k.mode)
        assertEquals(false, k.held)
        assertEquals(0, k.idleTicks)
    }
}
