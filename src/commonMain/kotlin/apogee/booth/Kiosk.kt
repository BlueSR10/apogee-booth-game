package apogee.booth

/** Top-level screens of the booth kiosk. */
enum class Mode { ATTRACT, READY, PLAY, RESULT }

/** Timings of the kiosk state machine, in 60 Hz UI ticks. */
class KioskTimings(
    val countdownTicks: Int = 150,
    val resultMinTicks: Int = 75,
    val resultTimeoutTicks: Int = 720,
    val idleToAttractTicks: Int = 45 * 60,
    val playIdleAbortTicks: Int = 20 * 60,
    val abortedResultTicks: Int = 180,
)

/**
 * The kiosk state machine. It owns no clock: the caller feeds it one [tick] per 60 Hz frame and
 * button edges via [press] and [release]. Every mutable value is rebuilt by [hardReset], so nothing
 * can leak from one visitor to the next.
 */
class Kiosk(private val t: KioskTimings = KioskTimings()) {
    var mode: Mode = Mode.ATTRACT
        private set

    /** UI ticks spent in the current mode. */
    var modeTicks: Int = 0
        private set

    /** UI ticks since the last button activity. */
    var idleTicks: Int = 0
        private set

    var held: Boolean = false
        private set

    /** True when the current result came from walking away mid-round. */
    var aborted: Boolean = false
        private set

    /** Rounds started since the last [hardReset]; used by operator statistics. */
    var roundsStarted: Int = 0
        private set

    private var pendingEvent: Event = Event.NONE

    enum class Event { NONE, ROUND_READY, ROUND_START, ROUND_END, RESULT_SHOWN, TO_ATTRACT }

    /** The transition that happened during the last call to [tick], [press] or [release], consumed on read. */
    fun takeEvent(): Event {
        val e = pendingEvent
        pendingEvent = Event.NONE
        return e
    }

    fun press() {
        held = true
        idleTicks = 0
        when (mode) {
            Mode.ATTRACT -> enter(Mode.READY, Event.ROUND_READY)
            Mode.RESULT -> if (modeTicks >= t.resultMinTicks && !aborted) enter(Mode.READY, Event.ROUND_READY)
            else -> Unit
        }
    }

    fun release() {
        held = false
        idleTicks = 0
    }

    /** Called by the game when the simulated round ends. */
    fun roundFinished() {
        if (mode == Mode.PLAY) {
            aborted = false
            enter(Mode.RESULT, Event.ROUND_END)
        }
    }

    fun tick() {
        modeTicks++
        if (!held) idleTicks++
        when (mode) {
            Mode.READY -> if (modeTicks >= t.countdownTicks) enter(Mode.PLAY, Event.ROUND_START)
            Mode.PLAY -> if (idleTicks >= t.playIdleAbortTicks) {
                aborted = true
                enter(Mode.RESULT, Event.ROUND_END)
            }

            Mode.RESULT -> {
                val limit = if (aborted) t.abortedResultTicks else t.resultTimeoutTicks
                if (modeTicks >= limit) hardReset()
            }

            Mode.ATTRACT -> Unit
        }
        if (mode != Mode.ATTRACT && mode != Mode.PLAY && idleTicks >= t.idleToAttractTicks) hardReset()
    }

    /** Returns to the attract loop and forgets everything about the previous visitor. */
    fun hardReset() {
        mode = Mode.ATTRACT
        modeTicks = 0
        idleTicks = 0
        held = false
        aborted = false
        pendingEvent = Event.TO_ATTRACT
    }

    private fun enter(m: Mode, e: Event) {
        mode = m
        modeTicks = 0
        if (m == Mode.READY) roundsStarted++
        pendingEvent = e
    }

    /** Fraction (0..1) of the READY countdown that has elapsed. */
    fun countdownProgress(): Double = if (mode == Mode.READY) modeTicks.toDouble() / t.countdownTicks else 0.0

    /** Ticks left before RESULT returns to the attract loop. */
    fun resultTicksLeft(): Int = (if (aborted) t.abortedResultTicks else t.resultTimeoutTicks) - modeTicks
}
