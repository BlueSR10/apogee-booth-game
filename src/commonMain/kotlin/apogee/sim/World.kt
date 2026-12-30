package apogee.sim

import kotlin.math.floor
import kotlin.math.sqrt

/** Bit flags describing what happened during the last [World.step]. Rendering and audio read them; the simulation never does. */
object Ev {
    const val GRAB = 1
    const val RELEASE = 2
    const val PERFECT = 4
    const val NET = 8
    const val LAYER = 16
    const val LIMIT = 32
    const val FINISH = 64
    const val MISS = 128
}

/**
 * One round of the game. The whole state is plain doubles and ints and [step] uses only
 * + - * / sqrt floor and comparisons, so the same (seed, input edges) give the same result on every platform.
 */
class World private constructor(val seed: Int, val durationTicks: Int, val variant: Int, val anchors: Array<Anchor>) {
    constructor(seed: Int, durationTicks: Int = K.ROUND_TICKS, variant: Int = 0) : this(seed, durationTicks, variant, Course.generate(seed))

    /** True when the booth's shared climb has unlocked the aurora: perfect chains are worth double. */
    val aurora: Boolean get() = (variant and K.VARIANT_AURORA) != 0

    var tick = 0
        private set
    var px = 0.0
        private set
    var py = K.START_Y
        private set
    var vx = K.START_VX
        private set
    var vy = 0.0
        private set
    var prevX = 0.0
        private set
    var prevY = K.START_Y
        private set

    /** Id of the anchor the tether is latched to, or -1. */
    var attached = 0
        private set
    var rope = K.START_ANCHOR_Y - K.START_Y
        private set
    var pressed = false
        private set
    private var buffer = 0
    var stun = 0
        private set

    var maxAlt = 0.0
        private set
    var combo = 0
        private set
    var style = 0
        private set
    var catches = 0
        private set
    var perfects = 0
        private set
    var maxCombo = 0
        private set
    var falls = 0
        private set
    var layer = 0
        private set
    var finished = false
        private set
    var reachedLimit = false
        private set
    var events = 0
        private set
    var digest: Int = -2128831035
        private set

    private var awaitingCatch = false
    private var releaseTick = 0
    private var releaseAlt = 0.0

    val netFloor: Double get() = if (maxAlt > K.NET_DROP) maxAlt - K.NET_DROP else 0.0

    /** Ticks remaining before the round ends. */
    val ticksLeft: Int get() = durationTicks - tick

    /** Score of the round so far: altitude, style points and, when the limit is reached, a time bonus. */
    val score: Int
        get() {
            val alt = floor(maxAlt).toInt()
            val bonus = if (reachedLimit) (durationTicks - tick) / 6 else 0
            return alt + style + bonus
        }

    /** The anchor the tether would latch onto if the button were pressed now, or -1. */
    fun targetAnchor(): Int {
        val sx = px + vx * K.LOOKAHEAD
        val sy = py + vy * K.LOOKAHEAD + 40.0
        var best = -1
        var bestCost = 0.0
        val minRow = rowFloor()
        for (a in anchors) {
            if (a.row < minRow) continue
            if (a.y > py + 400.0) break
            val dx = a.x - px
            val dy = a.y - py
            val d2 = dx * dx + dy * dy
            if (d2 < K.GRAB_MIN * K.GRAB_MIN || d2 > K.GRAB_MAX * K.GRAB_MAX) continue
            if (a.y < py - 40.0) continue
            val ex = a.x - sx
            val ey = a.y - sy
            val cost = ex * ex + ey * ey
            if (best < 0 || cost < bestCost) {
                best = a.id
                bestCost = cost
            }
        }
        return best
    }

    private fun rowFloor(): Int {
        // anchors are generated bottom-up; skip rows far below the player cheaply
        val r = ((py - 90.0) / 90.0).toInt() - 1
        return if (r < 0) 0 else r
    }

    /** Advances the world by one tick with the given button state. */
    fun step(input: Boolean) {
        if (finished) return
        events = 0
        prevX = px
        prevY = py
        for (a in anchors) {
            if (a.y > py + 700.0) break
            a.advance()
        }

        val justPressed = input && !pressed
        val justReleased = !input && pressed
        pressed = input
        if (justPressed && stun == 0) buffer = K.BUFFER_TICKS
        if (justReleased) {
            buffer = 0
            if (attached >= 0) releaseTether()
        }
        if (stun > 0) {
            stun--
            if (stun == 0 && input) buffer = K.BUFFER_TICKS
        }
        if (buffer > 0 && attached < 0 && input && stun == 0) {
            val t = targetAnchor()
            if (t >= 0) {
                latch(t)
                buffer = 0
            } else {
                buffer--
            }
        } else if (buffer > 0 && !input) {
            buffer = 0
        }

        if (attached >= 0 && input) reel()

        vy -= K.G * K.DT
        vx *= K.DRAG
        vy *= K.DRAG
        px += vx * K.DT
        py += vy * K.DT
        if (attached >= 0) constrain()
        limitSpeed()

        if (px > K.X_LIMIT) {
            px = K.X_LIMIT
            if (vx > 0.0) vx = -vx * 0.5
        } else if (px < -K.X_LIMIT) {
            px = -K.X_LIMIT
            if (vx < 0.0) vx = -vx * 0.5
        }

        if (py > maxAlt) maxAlt = py
        val nl = Layers.indexAt(maxAlt)
        if (nl > layer) {
            layer = nl
            events = events or Ev.LAYER
        }

        if (py < netFloor) caughtByNet()

        if (awaitingCatch && tick - releaseTick > K.CATCH_WINDOW_TICKS) {
            awaitingCatch = false
            combo = 0
            events = events or Ev.MISS
        }

        tick++
        if (tick % K.DIGEST_EVERY == 0) foldDigest()
        if (maxAlt >= K.LIMIT_ALTITUDE) {
            reachedLimit = true
            finished = true
            events = events or Ev.LIMIT or Ev.FINISH
        } else if (tick >= durationTicks) {
            finished = true
            events = events or Ev.FINISH
        }
        if (finished) foldDigest()
    }

    private fun latch(id: Int) {
        val a = anchors[id]
        val dx = px - a.x
        val dy = py - a.y
        val d = sqrt(dx * dx + dy * dy)
        attached = id
        rope = if (d < K.ROPE_MIN) K.ROPE_MIN else d
        catches++
        events = events or Ev.GRAB
        if (awaitingCatch) {
            awaitingCatch = false
            if (py >= releaseAlt + K.CATCH_MIN_GAIN) {
                if (combo < K.COMBO_MAX) combo++
                if (combo > maxCombo) maxCombo = combo
                style += K.STYLE_PER_COMBO * combo * (if (aurora) 2 else 1)
                perfects++
                events = events or Ev.PERFECT
            } else {
                combo = 0
                events = events or Ev.MISS
            }
        }
    }

    private fun releaseTether() {
        attached = -1
        awaitingCatch = true
        releaseTick = tick
        releaseAlt = py
        events = events or Ev.RELEASE
    }

    /** Reeling in shortens the rope and conserves angular momentum, which is how a swing gains speed. */
    private fun reel() {
        val a = anchors[attached]
        val old = rope
        val next = if (old - K.REEL_SPEED * K.DT < K.ROPE_MIN) K.ROPE_MIN else old - K.REEL_SPEED * K.DT
        if (next >= old) return
        val dx = px - a.x
        val dy = py - a.y
        val r = sqrt(dx * dx + dy * dy)
        if (r > 1.0 && r >= old - 1.0) {
            val nx = dx / r
            val ny = dy / r
            var ux = vx - a.vx
            var uy = vy - a.vy
            val ur = ux * nx + uy * ny
            var tx = ux - ur * nx
            var ty = uy - ur * ny
            val scale = old / next
            tx *= scale
            ty *= scale
            ux = tx + ur * nx
            uy = ty + ur * ny
            vx = a.vx + ux
            vy = a.vy + uy
        }
        rope = next
    }

    private fun constrain() {
        val a = anchors[attached]
        val dx = px - a.x
        val dy = py - a.y
        val r2 = dx * dx + dy * dy
        if (r2 > rope * rope) {
            val r = sqrt(r2)
            val nx = dx / r
            val ny = dy / r
            px = a.x + nx * rope
            py = a.y + ny * rope
            var ux = vx - a.vx
            var uy = vy - a.vy
            val un = ux * nx + uy * ny
            if (un > 0.0) {
                ux -= un * nx
                uy -= un * ny
                vx = a.vx + ux
                vy = a.vy + uy
            }
        }
    }

    private fun limitSpeed() {
        val s2 = vx * vx + vy * vy
        if (s2 > K.VMAX * K.VMAX) {
            val k = K.VMAX / sqrt(s2)
            vx *= k
            vy *= k
        }
    }

    private fun caughtByNet() {
        attached = -1
        awaitingCatch = false
        combo = 0
        falls++
        px = if (px > 300.0) 300.0 else if (px < -300.0) -300.0 else px
        py = netFloor + 24.0
        vx = 0.0
        vy = K.NET_BOOST
        stun = K.STUN_TICKS
        buffer = 0
        events = events or Ev.NET
    }

    private fun foldDigest() {
        var h = digest
        h = fold(h, tick)
        h = fold(h, quant(px))
        h = fold(h, quant(py))
        h = fold(h, quant(vx))
        h = fold(h, quant(vy))
        h = fold(h, attached)
        h = fold(h, score)
        digest = h
    }

    private fun quant(v: Double): Int = floor(v * 64.0).toInt()

    private fun fold(h: Int, v: Int): Int = (h xor v) * 16777619

    /** Interpolated player position for drawing between two ticks. */
    fun drawX(alpha: Double): Double = prevX + (px - prevX) * alpha
    fun drawY(alpha: Double): Double = prevY + (py - prevY) * alpha

    /** Deep copy, used by bots to look ahead. */
    fun copy(): World = World(seed, durationTicks, variant, Array(anchors.size) { anchors[it].copy() }).also { w ->
        w.tick = tick; w.px = px; w.py = py; w.vx = vx; w.vy = vy; w.prevX = prevX; w.prevY = prevY
        w.attached = attached; w.rope = rope; w.pressed = pressed; w.buffer = buffer; w.stun = stun
        w.maxAlt = maxAlt; w.combo = combo; w.maxCombo = maxCombo; w.style = style; w.catches = catches; w.perfects = perfects
        w.falls = falls; w.layer = layer; w.finished = finished; w.reachedLimit = reachedLimit
        w.events = events; w.digest = digest; w.awaitingCatch = awaitingCatch
        w.releaseTick = releaseTick; w.releaseAlt = releaseAlt
    }
}
