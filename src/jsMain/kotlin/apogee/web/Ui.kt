package apogee.web

import apogee.booth.Entry
import apogee.sim.K
import apogee.sim.Layers
import apogee.sim.World
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Text and panel drawing helpers shared by every screen. All sizes are for a 1080 px tall canvas and scale with [unit]. */
class Ui(private val ctx: Ctx, var palette: Palette) {
    var unit = 1.0
    var w = 1920.0
    var h = 1080.0

    fun layout(width: Double, height: Double) {
        w = width
        h = height
        unit = min(height / 1080.0, width / 900.0)
    }

    fun text(
        s: String,
        x: Double,
        y: Double,
        size: Double,
        color: String,
        weight: Int = 600,
        align: String = "left",
        mono: Boolean = false,
        baseline: String = "alphabetic"
    ) {
        ctx.font = "$weight ${size * unit}px ${if (mono) "'JetBrains Mono'" else "'Chakra Petch'"}, sans-serif"
        ctx.textAlign = align
        ctx.textBaseline = baseline
        ctx.fillStyle = color
        shadowOn()
        ctx.fillText(s, x, y)
        shadowOff()
    }

    private fun shadowOn() {
        ctx.shadowColor = "rgba(0,12,40,0.55)"
        ctx.shadowOffsetX = 0.0
        ctx.shadowOffsetY = 2.0 * unit
        ctx.shadowBlur = 0.0
    }

    private fun shadowOff() {
        ctx.shadowColor = "rgba(0,0,0,0)"
        ctx.shadowOffsetY = 0.0
    }

    fun body(s: String, x: Double, y: Double, size: Double, color: String, align: String = "left", weight: Int = 500) {
        ctx.font = "$weight ${size * unit}px 'Atkinson Hyperlegible Next', sans-serif"
        ctx.textAlign = align
        ctx.textBaseline = "alphabetic"
        ctx.fillStyle = color
        shadowOn()
        ctx.fillText(s, x, y)
        shadowOff()
    }

    fun panel(x: Double, y: Double, pw: Double, ph: Double, alpha: Double = 0.82) {
        ctx.fillStyle = "rgba(6,12,30,$alpha)"
        ctx.roundedRect(x, y, pw, ph, 18.0 * unit)
        ctx.fill()
        ctx.strokeStyle = rgba(palette.text, 0.14)
        ctx.lineWidth = 2.0 * unit
        ctx.stroke()
    }

    fun bar(x: Double, y: Double, bw: Double, bh: Double, frac: Double, color: IntArray) {
        ctx.fillStyle = "rgba(255,255,255,0.14)"
        ctx.roundedRect(x, y, bw, bh, bh / 2)
        ctx.fill()
        val fw = max(bh, bw * clamp(frac, 0.0, 1.0))
        ctx.fillStyle = rgba(color, 1.0)
        ctx.roundedRect(x, y, fw, bh, bh / 2)
        ctx.fill()
    }

    private fun txt(c: IntArray, a: Double = 1.0) = rgba(c, a)

    private fun fmt(n: Int): String {
        val s = n.toString()
        val sb = StringBuilder()
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append(',')
            sb.append(s[i])
        }
        return sb.toString()
    }

    fun clock(ticksLeft: Int): String {
        val sec = max(0, (ticksLeft + 59) / 60)
        return "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"
    }

    /** In-round heads-up display. */
    fun hud(world: World, ghost: World?, now: Double, ascent: Long, goal: Long, hint: Boolean) {
        val top = ctx.createLinearGradient(0.0, 0.0, 0.0, 270.0 * unit)
        top.addColorStop(0.0, "rgba(4,12,34,0.62)")
        top.addColorStop(1.0, "rgba(4,12,34,0.0)")
        ctx.fillStyle = top
        ctx.fillRect(0.0, 0.0, w, 270.0 * unit)
        val bottom = ctx.createLinearGradient(0.0, h - 230.0 * unit, 0.0, h)
        bottom.addColorStop(0.0, "rgba(4,12,34,0.0)")
        bottom.addColorStop(1.0, "rgba(4,12,34,0.6)")
        ctx.fillStyle = bottom
        ctx.fillRect(0.0, h - 230.0 * unit, w, 230.0 * unit)
        holdRing(world.pressed, now)
        val m = 40.0 * unit
        // altitude
        text("ALTITUDE", m, 70.0 * unit, 26.0, txt(palette.text, 0.75), 600)
        text("${fmt(world.maxAlt.toInt())} m", m, 150.0 * unit, 84.0, txt(palette.text), 700, "left", true)
        if (ghost != null) {
            val d = (world.maxAlt - ghost.maxAlt).toInt()
            val ahead = d >= 0
            text(
                "HOUSE PRO  ${if (ahead) "+" else "-"}${fmt(kotlin.math.abs(d))} m",
                m,
                196.0 * unit,
                30.0,
                if (ahead) txt(palette.accent) else txt(palette.ghost),
                700,
                "left",
                true
            )
        }
        // layer
        val layer = Layers.indexAt(world.maxAlt)
        val lo = Layers.FLOORS[layer]
        val hi = if (layer + 1 < Layers.FLOORS.size) Layers.FLOORS[layer + 1] else K.LIMIT_ALTITUDE
        text(Layers.NAMES[layer].uppercase(), w / 2, 62.0 * unit, 34.0, txt(palette.text), 700, "center")
        if (world.aurora) text("AURORA  -  PERFECT CHAINS x2", w / 2, 160.0 * unit, 26.0, "rgba(120,255,190,1)", 700, "center")
        bar(w / 2 - 260.0 * unit, 80.0 * unit, 520.0 * unit, 12.0 * unit, (world.maxAlt - lo) / (hi - lo), palette.accent)
        text("${lo.toInt()} m", w / 2 - 260.0 * unit, 124.0 * unit, 22.0, txt(palette.text, 0.7), 600, "left", true)
        text("${hi.toInt()} m", w / 2 + 260.0 * unit, 124.0 * unit, 22.0, txt(palette.text, 0.7), 600, "right", true)
        // time
        val low = world.ticksLeft < 600
        val pulse = if (low) 0.6 + 0.4 * sin(now * 10.0) else 1.0
        text("TIME", w - m, 70.0 * unit, 26.0, txt(palette.text, 0.75), 600, "right")
        text(clock(world.ticksLeft), w - m, 150.0 * unit, 84.0, if (low) txt(palette.danger, pulse) else txt(palette.text), 700, "right", true)
        bar(
            w - m - 260.0 * unit,
            168.0 * unit,
            260.0 * unit,
            10.0 * unit,
            world.ticksLeft.toDouble() / world.durationTicks,
            if (low) palette.danger else palette.accent
        )
        text("SCORE ${fmt(world.score)}", w - m, 216.0 * unit, 32.0, txt(palette.accent2), 700, "right", true)
        // combo
        if (world.combo > 0) {
            val bounce = 1.0 + 0.08 * sin(now * 14.0)
            text("x${world.combo}", m, h - 150.0 * unit, 92.0 * bounce, txt(palette.accent2), 700, "left", true)
            text("PERFECT CHAIN", m, h - 100.0 * unit, 30.0, txt(palette.accent2, 0.9), 700)
            for (i in 0 until K.COMBO_MAX) {
                ctx.fillStyle = if (i < world.combo) txt(palette.accent2) else "rgba(255,255,255,0.2)"
                ctx.fillRect(m + i * 30.0 * unit, h - 78.0 * unit, 22.0 * unit, 10.0 * unit)
            }
        }
        // booth ascent
        ascentBar(w - m - 560.0 * unit, h - 70.0 * unit, 560.0 * unit, ascent + world.maxAlt.toLong(), goal)
        if (hint) {
            val a = 0.75 + 0.25 * sin(now * 3.0)
            plate(w / 2, h - 171.0 * unit, 900.0 * unit, 76.0 * unit)
            text("HOLD to reel in   |   RELEASE to fling", w / 2, h - 160.0 * unit, 40.0, txt(palette.text, a), 700, "center")
        }
        if (world.stun > 0) text("CAUGHT BY THE NET", w / 2, h * 0.36, 56.0, txt(palette.danger), 700, "center")
    }

    /** Large on-screen button state so spectators and the player can see what the input is doing. */
    fun holdRing(down: Boolean, now: Double) {
        val cx = w / 2
        val cy = h - 92.0 * unit
        val r = 44.0 * unit
        ctx.beginPath()
        ctx.arc(cx, cy, r, 0.0, TAU)
        ctx.fillStyle = if (down) rgba(palette.accent2, 0.9) else "rgba(255,255,255,0.12)"
        ctx.fill()
        ctx.strokeStyle = rgba(if (down) palette.accent2 else palette.text, 0.9)
        ctx.lineWidth = 4.0 * unit
        ctx.stroke()
        text(if (down) "REEL" else "HOLD", cx, cy + 9.0 * unit, 24.0, if (down) "#07122e" else txt(palette.text), 700, "center")
    }

    /** Dark backing plate so instruction text stays readable on a bright sky. */
    private fun plate(cx: Double, cy: Double, pw: Double, ph: Double) {
        ctx.fillStyle = "rgba(4,10,28,0.78)"
        ctx.roundedRect(cx - pw / 2, cy - ph / 2, pw, ph, ph / 2)
        ctx.fill()
    }

    fun ascentBar(x: Double, y: Double, bw: Double, total: Long, goal: Long) {
        text("BOOTH ASCENT", x, y - 12.0 * unit, 22.0, txt(palette.text, 0.85), 600)
        text("${fmt(min(total, goal).toInt())} / ${fmt(goal.toInt())} m", x + bw, y - 12.0 * unit, 22.0, txt(palette.text, 0.85), 600, "right", true)
        bar(x, y, bw, 14.0 * unit, total.toDouble() / goal.toDouble(), palette.accent2)
    }

    fun countdown(progress: Double, now: Double) {
        val remaining = 3 - floor(progress * 3.0).toInt()
        val frac = (progress * 3.0) % 1.0
        val scale = 1.0 + 0.5 * (1.0 - smooth(frac * 3.0))
        text("${max(1, remaining)}", w / 2, h * 0.45, 260.0 * scale, txt(palette.text, 1.0 - frac * 0.6), 700, "center", true, "middle")
        plate(w / 2, h * 0.68 + 20.0 * unit, 1000.0 * unit, 170.0 * unit)
        text("HOLD to reel in   |   RELEASE to fling", w / 2, h * 0.68, 46.0, txt(palette.accent2), 700, "center")
        text("Chain perfect catches for a multiplier", w / 2, h * 0.68 + 60.0 * unit, 30.0, txt(palette.text, 0.85), 600, "center")
    }

    fun attract(now: Double, top: List<Entry>, board: String, ascent: Long, goal: Long, tipIndex: Int, demoScore: Int, aurora: Boolean) {
        // dim left side for the title
        val g = ctx.createLinearGradient(0.0, 0.0, w * 0.6, 0.0)
        g.addColorStop(0.0, "rgba(3,8,24,0.86)")
        g.addColorStop(0.7, "rgba(3,8,24,0.55)")
        g.addColorStop(1.0, "rgba(3,8,24,0.0)")
        ctx.fillStyle = g
        ctx.fillRect(0.0, 0.0, w, h)
        val x = 90.0 * unit
        text("DEMO RUN", x, 80.0 * unit, 26.0, txt(palette.ghost), 700)
        text("APOGEE", x, 330.0 * unit, 190.0, txt(palette.text), 700)
        text("How high can you swing?", x, 400.0 * unit, 46.0, txt(palette.accent), 600)
        val tips = arrayOf(
            "HOLD to reel in a passing satellite",
            "RELEASE to fling yourself upward",
            "Chain perfect catches for a bigger multiplier",
            "75 seconds. Five layers of sky.",
        )
        body(tips[tipIndex % tips.size], x, 470.0 * unit, 38.0, txt(palette.text, 0.92))
        val pulse = 0.55 + 0.45 * sin(now * 4.0)
        ctx.fillStyle = rgba(palette.accent2, 0.15 + 0.2 * pulse)
        ctx.roundedRect(x, 540.0 * unit, 700.0 * unit, 130.0 * unit, 65.0 * unit)
        ctx.fill()
        ctx.strokeStyle = rgba(palette.accent2, 0.9)
        ctx.lineWidth = 4.0 * unit
        ctx.stroke()
        text("HOLD ANY BUTTON TO START", x + 350.0 * unit, 628.0 * unit, 46.0, txt(palette.accent2), 700, "center")
        // leaderboard
        val px = w - 700.0 * unit
        panel(px, 120.0 * unit, 610.0 * unit, 560.0 * unit)
        text(board, px + 32.0 * unit, 180.0 * unit, 34.0, txt(palette.accent), 700)
        if (top.isEmpty()) {
            body("No pilots yet. Be the first.", px + 32.0 * unit, 260.0 * unit, 34.0, txt(palette.text, 0.85))
        } else {
            for ((i, e) in top.withIndex()) {
                val y = 250.0 * unit + i * 80.0 * unit
                text("${i + 1}", px + 32.0 * unit, y, 44.0, if (i == 0) txt(palette.accent2) else txt(palette.text, 0.8), 700, "left", true)
                text(e.callsign, px + 100.0 * unit, y, 34.0, txt(palette.text), 600)
                text(fmt(e.score), px + 580.0 * unit, y, 38.0, txt(palette.text), 700, "right", true)
                text("${fmt(e.alt)} m", px + 580.0 * unit, y + 30.0 * unit, 22.0, txt(palette.text, 0.6), 500, "right", true)
            }
        }
        panel(px, 700.0 * unit, 610.0 * unit, 150.0 * unit, 0.6)
        ascentBar(px + 28.0 * unit, 750.0 * unit, 554.0 * unit, ascent, goal)
        ctx.fillStyle = "rgba(120,255,190,1)"
        ctx.fillRect(px + 28.0 * unit + 277.0 * unit - 2.0 * unit, 732.0 * unit, 4.0 * unit, 34.0 * unit)
        text(
            if (aurora) "AURORA ACTIVE: perfect chains x2" else "Half way unlocks the AURORA: chains x2",
            px + 28.0 * unit,
            808.0 * unit,
            26.0,
            if (aurora) "rgba(120,255,190,1)" else txt(palette.text, 0.9),
            700
        )
        body("Demo: house pro run, score ${fmt(demoScore)}", x, h - 60.0 * unit, 26.0, txt(palette.text, 0.7))
    }

    fun fmtScore(n: Int) = fmt(n)
}
