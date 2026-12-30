package apogee.web

import apogee.booth.Callsign
import apogee.replay.Codec
import apogee.replay.Replay
import apogee.replay.Run
import apogee.sim.K
import apogee.sim.Layers
import apogee.sim.World
import kotlin.math.min

/** Second-display scoreboard fed by BroadcastChannel messages from the kiosk window. */
class Spectator(canvas: dynamic) {
    private val r = Renderer(canvas)
    private val ui = Ui(r.ctx, Palette.DEFAULT)
    private var mode = "ATTRACT"
    private var alt = 0
    private var score = 0
    private var left = 0
    private var ghostAlt = 0
    private var ascent = 0.0
    private var goal = 60000.0
    private var top = ""
    private var course = 1
    private var card = ""
    private var cardScore = 0

    fun start() {
        r.resize()
        js("window").addEventListener("resize", { _: dynamic -> r.resize() })
        val ch = js("new BroadcastChannel('apogee-booth')")
        ch.onmessage = { e: dynamic -> apply(e.data) }
        if (capture) {
            val dbg = js("({})")
            dbg.feed = { d: dynamic -> apply(d) }
            dbg.render = { now: Double -> draw(now) }
            js("window").__spectator = dbg
            draw(0.0)
        } else {
            js("window").requestAnimationFrame({ t: Double -> frame(t / 1000.0) })
        }
    }

    private fun frame(now: Double) {
        draw(now)
        js("window").requestAnimationFrame({ t: Double -> frame(t / 1000.0) })
    }

    private fun apply(d: dynamic) {
        mode = d.mode as String
        alt = (d.alt as Number).toInt(); score = (d.score as Number).toInt(); left = (d.left as Number).toInt()
        ghostAlt = (d.ghostAlt as Number).toInt(); ascent = (d.ascent as Number).toDouble(); goal = (d.goal as Number).toDouble()
        top = d.top as String; course = (d.course as Number).toInt(); card = d.card as String; cardScore = (d.cardScore as Number).toInt()
    }

    private val capture: Boolean = (js("new URLSearchParams(window.location.search).has('capture')") as Boolean)

    private fun draw(now: Double) {
        val ctx = r.ctx
        ui.layout(r.w, r.h)
        val u = ui.unit
        val g = ctx.createLinearGradient(0.0, 0.0, 0.0, r.h)
        g.addColorStop(0.0, "#07122e"); g.addColorStop(1.0, "#1b3d85")
        ctx.fillStyle = g
        ctx.fillRect(0.0, 0.0, r.w, r.h)
        ui.text("APOGEE  LIVE", 80.0 * u, 120.0 * u, 80.0, "#f4fbff", 700)
        ui.text("COURSE $course", 80.0 * u, 170.0 * u, 34.0, "rgba(47,214,255,1)", 600)
        when (mode) {
            "PLAY" -> {
                ui.text("${ui.fmtScore(alt)} m", 80.0 * u, 420.0 * u, 230.0, "#ffffff", 700, "left", true)
                ui.text("TIME ${ui.clock(left)}", 80.0 * u, 500.0 * u, 54.0, "rgba(255,200,87,1)", 700, "left", true)
                if (ghostAlt > 0) ui.text("HOUSE PRO ${ui.fmtScore(ghostAlt)} m", 80.0 * u, 570.0 * u, 40.0, "rgba(182,156,255,1)", 700, "left", true)
                ui.bar(80.0 * u, 620.0 * u, 900.0 * u, 26.0 * u, alt / K.LIMIT_ALTITUDE, Palette.DEFAULT.accent)
                for (i in 1 until Layers.FLOORS.size) ui.text(
                    Layers.NAMES[i],
                    80.0 * u + 900.0 * u * (Layers.FLOORS[i] / K.LIMIT_ALTITUDE),
                    690.0 * u,
                    20.0,
                    "rgba(255,255,255,0.7)",
                    600,
                    "center"
                )
            }

            "RESULT" -> {
                ui.text(card.uppercase(), 80.0 * u, 360.0 * u, 100.0, "#ffffff", 700)
                ui.text(ui.fmtScore(cardScore), 80.0 * u, 540.0 * u, 200.0, "rgba(255,200,87,1)", 700, "left", true)
            }

            else -> {
                ui.text(if (mode == "READY") "GET READY" else "WALK UP AND HOLD A BUTTON", 80.0 * u, 400.0 * u, 80.0, "rgba(255,200,87,1)", 700)
                ui.body("75 seconds. Five layers of sky. Beat the house pro.", 80.0 * u, 470.0 * u, 40.0, "rgba(255,255,255,0.9)")
            }
        }
        val px = r.w - 760.0 * u
        ui.panel(px, 80.0 * u, 680.0 * u, 760.0 * u, 0.6)
        ui.text("TOP PILOTS", px + 36.0 * u, 150.0 * u, 40.0, "rgba(47,214,255,1)", 700)
        var i = 0
        for (row in top.split(';')) {
            if (row.isBlank()) continue
            val p = row.split('|')
            val y = 230.0 * u + i * 74.0 * u
            ui.text("${i + 1}", px + 36.0 * u, y, 44.0, if (i == 0) "rgba(255,200,87,1)" else "rgba(255,255,255,0.85)", 700, "left", true)
            ui.text(p[0], px + 110.0 * u, y, 36.0, "#ffffff", 600)
            ui.text(ui.fmtScore(p[1].toInt()), px + 640.0 * u, y, 40.0, "#ffffff", 700, "right", true)
            i++
        }
        ui.ascentBar(80.0 * u, r.h - 90.0 * u, r.w - 160.0 * u, ascent.toLong() + (if (mode == "PLAY") alt.toLong() else 0L), goal.toLong())
        @Suppress("UNUSED_EXPRESSION") now
    }
}

/** Phone page opened from a result QR: decodes the link, re-simulates the run and replays it. */
class Viewer(private val canvas: dynamic, private val code: String) {
    private val r = Renderer(canvas)
    private val ui = Ui(r.ctx, Palette.DEFAULT)
    private var world: World? = null
    private var run: Run? = null
    private var verified = false
    private var error: String? = null
    private var callsign = ""
    private var claimed = 0
    private val cursor = IntArray(1)
    private var acc = 0.0
    private var last = 0.0
    private var holdAfterEnd = 0.0

    fun start() {
        r.resize()
        js("window").addEventListener("resize", { _: dynamic -> r.resize() })
        val d = Codec.decode(code)
        if (d == null) {
            error = "This replay link could not be read."
        } else {
            val out = Replay.simulate(d.run)
            if (out == null) error = "This replay uses rules the page does not know."
            else {
                verified = out.digest == d.claimedDigest && out.score == d.claimedScore
                callsign = Callsign.of(out.digest, out.score)
                claimed = out.score
                run = d.run
                world = World(d.run.seed, d.run.ticks, d.run.variant)
            }
        }
        val doc = js("document")
        val a = doc.createElement("a")
        val href = js("window.location.href") as String
        a.href = href.substringBefore('?')
        a.textContent = "Play APOGEE yourself"
        a.setAttribute(
            "style",
            "position:fixed;left:50%;bottom:18px;transform:translateX(-50%);padding:12px 22px;border-radius:30px;background:#ffc857;color:#07122e;font:700 20px 'Chakra Petch',sans-serif;text-decoration:none;cursor:pointer;white-space:nowrap"
        )
        doc.body.appendChild(a)
        if (capture) {
            val dbg = js("({})")
            dbg.step = { ticks: Int, now: Double -> advance(ticks); draw(now) }
            dbg.verified = { verified }
            js("window").__viewer = dbg
            draw(0.0)
        } else {
            js("window").requestAnimationFrame({ t: Double -> frame(t / 1000.0) })
        }
    }

    private val capture: Boolean = (js("new URLSearchParams(window.location.search).has('capture')") as Boolean)

    private fun advance(ticks: Int) {
        val w = world ?: return
        val rn = run ?: return
        repeat(ticks) {
            if (!w.finished) {
                w.step(rn.pressedAt(w.tick, cursor)); r.onEvents(w, Palette.DEFAULT, false)
            }
        }
    }

    private fun frame(now: Double) {
        val dt = clamp(now - last, 0.0, 0.1)
        last = now
        val w0 = world
        val rn0 = run
        if (w0 != null && rn0 != null) {
            if (!w0.finished) {
                acc += dt
                var n = 0
                while (acc >= K.DT && n < 5) {
                    w0.step(rn0.pressedAt(w0.tick, cursor)); r.onEvents(w0, Palette.DEFAULT, false); acc -= K.DT; n++
                }
            } else {
                holdAfterEnd += dt
                if (holdAfterEnd > 5.0) {
                    world = World(rn0.seed, rn0.ticks, rn0.variant); cursor[0] = 0; holdAfterEnd = 0.0; r.resetCamera()
                }
            }
        }
        draw(now)
        js("window").requestAnimationFrame({ t: Double -> frame(t / 1000.0) })
    }

    private fun draw(now: Double) {
        val w = world
        val rn = run
        ui.layout(r.w, r.h)
        val u = ui.unit
        if (w != null && rn != null) {
            r.frame(Scene(w, null, min(1.0, acc / K.DT), apogee.booth.Mode.PLAY, now, Palette.DEFAULT, false, false, w.aurora))
            ui.text("${ui.fmtScore(w.maxAlt.toInt())} m", 30.0 * u, 100.0 * u, 74.0, "#ffffff", 700, "left", true)
            ui.text("${Layers.NAMES[w.layer].uppercase()}  ·  TIME ${ui.clock(w.ticksLeft)}", 30.0 * u, 150.0 * u, 30.0, "rgba(255,255,255,0.9)", 700)
            val col = if (verified) "rgba(47,214,255,1)" else "rgba(255,93,122,1)"
            // keep the verdict above the "Play APOGEE yourself" button, which is about 96 CSS pixels tall at the bottom
            val dpr = r.w / (js("window.innerWidth") as Number).toDouble()
            val floor = r.h - 96.0 * dpr
            ui.panel(r.w * 0.05, floor - 235.0 * u, r.w * 0.9, 195.0 * u, 0.8)
            if (verified) {
                ui.text("VERIFIED REPLAY", r.w / 2, floor - 170.0 * u, 40.0, col, 700, "center")
                ui.text("${callsign.uppercase()}  ·  ${ui.fmtScore(claimed)} pts", r.w / 2, floor - 120.0 * u, 36.0, "#ffffff", 700, "center")
            } else ui.text("COULD NOT VERIFY THIS LINK", r.w / 2, floor - 140.0 * u, 40.0, col, 700, "center")
            ui.body("Re-simulated on this device. Nothing was uploaded.", r.w / 2, floor - 68.0 * u, 26.0, "rgba(255,255,255,0.9)", "center")
        } else {
            r.ctx.fillStyle = "#07122e"
            r.ctx.fillRect(0.0, 0.0, r.w, r.h)
            ui.text(error ?: "", r.w / 2, r.h / 2, 40.0, "#ffffff", 700, "center")
        }
    }
}
