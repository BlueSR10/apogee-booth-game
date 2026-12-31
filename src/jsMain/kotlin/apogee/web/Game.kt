package apogee.web

import apogee.booth.Board
import apogee.booth.Callsign
import apogee.booth.Entry
import apogee.booth.HouseRuns
import apogee.booth.Kiosk
import apogee.booth.Mode
import apogee.booth.Qr
import apogee.replay.Codec
import apogee.replay.Recorder
import apogee.replay.Replay
import apogee.replay.Run
import apogee.sim.Ev
import apogee.sim.K
import apogee.sim.Layers
import apogee.sim.World
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class ResultCard(
    val score: Int,
    val alt: Int,
    val layer: Int,
    val limit: Boolean,
    val title: String,
    val rank: Int,
    val total: Int,
    val percentile: Int,
    val callsign: String,
    val code: String,
    val url: String,
    val qr: Array<BooleanArray>?,
    val perfects: Int,
    val catches: Int,
    val falls: Int,
    val bestCombo: Int,
    val houseScore: Int,
    val aborted: Boolean,
    val verified: Boolean,
)

/** The booth application: owns the loop, the kiosk state machine, the current round and everything drawn on screen. */
class Game(private val canvas: dynamic) {
    val settings: Settings = Persist.loadSettings()
    val store: StoreData = Persist.loadStore()
    val audio = Audio()
    val renderer = Renderer(canvas)
    val ui = Ui(renderer.ctx, Palette.DEFAULT)
    val kiosk = Kiosk()
    val input = Input({ audio.unlock(); requestWakeLock() }, { operatorToggle?.invoke() })
    var operatorToggle: (() -> Unit)? = null
    var recordHouseNext = false

    private var world: World = World(HouseRuns.ALL[0].seed)
    private var ghost: World? = null
    private var ghostRun: Run? = null
    private val ghostCursor = IntArray(1)
    private var recorder = Recorder(HouseRuns.ALL[0].seed)
    private var courseIdx = 0

    private var demoWorld: World = World(HouseRuns.ALL[0].seed)
    private var demoRun: Run = Codec.decode(HouseRuns.ALL[0].code)!!.run
    private val demoCursor = IntArray(1)
    private var demoIndex = 0
    private var demoScore = HouseRuns.ALL[0].score

    private var card: ResultCard? = null

    private class Verified(val score: Int, val alt: Int)

    /** Replay-checked results by replay code. Only entries in this map are shown on any board. */
    private val verified = HashMap<String, Verified>()
    private var pending: List<Entry> = emptyList()
    private var pendingIdx = 0
    private var pendingDirty = false
    private val houseScores = HashMap<Int, Int>()
    private var houseScoreNow = 0
    private var cycleActive = false
    private var cycleTicks = 0
    private val frameMs = DoubleArray(1800)
    private var frameCount = 0
    private var lastHeld = false
    private var forced: Boolean? = null
    private var autoRun: Run? = null
    private val autoCursor = IntArray(1)
    private var acc = 0.0
    private var last = 0.0
    private var uiNow = 0.0
    private var roundStartedAtMs = 0.0
    private var roundsThisSession = 0
    private var hintRounds = 0
    private var verifyTick = 0

    /** Capture mode only: flat (tick, event bits, combo) triples used to place synthesized sound effects in the demo video. */
    val eventLog: dynamic = js("[]")
    private var lastBroadcast = 0.0
    private var fps = 60.0
    var fpsMin = 60.0
        private set

    /** True when the page was opened with ?capture: no animation loop, frames are driven by [captureStep]. */
    val capture: Boolean = (js("new URLSearchParams(window.location.search).has('capture')") as Boolean)
    private var slowSeconds = 0.0
    val channel: dynamic = try {
        js("new BroadcastChannel('apogee-booth')")
    } catch (e: dynamic) {
        null
    }

    val palette: Palette get() = if (settings.safePalette) Palette.SAFE else Palette.DEFAULT

    /** The booth's shared climb resets every day; reaching half of the goal unlocks the aurora. */
    fun rollDay() {
        val today = dayNumber()
        if (store.ascentDay != today) {
            store.ascentDay = today
            store.ascent = 0
            Persist.saveStore(store)
        }
    }

    fun auroraOn(): Boolean {
        rollDay(); return store.ascent * 2L >= settings.goal
    }

    fun start() {
        rollDay()
        renderer.resize()
        js("window").addEventListener("resize", { _: dynamic -> renderer.resize() })
        js("document").addEventListener("visibilitychange", { _: dynamic -> if (js("document.visibilityState") == "visible") requestWakeLock() })
        input.install()
        input.toggleMode = settings.toggleInput
        audio.volume = settings.volume
        audio.music = settings.music
        revalidate()
        startDemo(0)
        if (!capture) js("window").requestAnimationFrame({ t: Double -> loop(t) })
    }

    private fun requestWakeLock() {
        try {
            val nav = js("navigator")
            if (nav.wakeLock != undefined) nav.wakeLock.request("screen").catch({ _: dynamic -> })
        } catch (e: dynamic) {
        }
    }

    fun courseIndexNow(): Int = if (settings.courseMode >= 0) min(settings.courseMode, HouseRuns.ALL.size - 1) else dayNumber() % HouseRuns.ALL.size

    private fun loop(tMs: Double) {
        val now = tMs / 1000.0
        val dt = clamp(now - last, 0.0, 0.1)
        if (last > 0.0 && dt > 0.0) {
            val inst = 1.0 / dt
            fps += (inst - fps) * 0.05
            fpsMin = min(fpsMin + (fps - fpsMin) * 0.002, fps)
        }
        if (last > 0.0 && dt > 0.0) {
            frameMs[frameCount % frameMs.size] = (now - last) * 1000.0
            frameCount++
        }
        last = now
        uiNow = now
        if (dt > 0.0 && fps < 28.0 && kiosk.mode != Mode.ATTRACT) slowSeconds += dt else slowSeconds = max(0.0, slowSeconds - dt)
        if (slowSeconds > 2.5 && renderer.quality > 0.55) {
            renderer.quality = renderer.quality - 0.2
            slowSeconds = 0.0
        }
        input.pollGamepad()
        acc += dt
        var steps = 0
        while (acc >= K.DT && steps < 5) {
            tickOnce()
            acc -= K.DT
            steps++
        }
        if (acc > K.DT) acc = 0.0
        render(now, acc / K.DT)
        broadcast(now)
        js("window").requestAnimationFrame({ t: Double -> loop(t) })
    }

    private fun tickOnce() {
        val held = forced ?: input.held
        if (held != lastHeld) {
            if (held) kiosk.press() else kiosk.release()
            lastHeld = held
        }
        if (cycleActive) cycleTicks++
        val before = kiosk.mode
        kiosk.tick()
        handleEvent(kiosk.takeEvent())
        if ((kiosk.mode == Mode.ATTRACT || kiosk.mode == Mode.RESULT) && verifyTick++ % 6 == 0) verifyOne()
        when (kiosk.mode) {
            Mode.ATTRACT -> stepDemo()
            Mode.READY -> {
                val t = kiosk.modeTicks
                if (t == 1 || t == 50 || t == 100) audio.count(1)
                if (t == 149) audio.count(0)
            }

            Mode.PLAY -> {
                val ar = autoRun
                val h = if (ar != null) ar.pressedAt(world.tick, autoCursor) else held
                if (ar != null && h != lastHeld) {
                    if (h) kiosk.press() else kiosk.release()
                    lastHeld = h
                }
                stepPlay(h)
            }

            Mode.RESULT -> Unit
        }
        if (before != kiosk.mode && kiosk.mode == Mode.PLAY) roundStartedAtMs = nowMs()
    }

    private fun handleEvent(e: Kiosk.Event) {
        when (e) {
            Kiosk.Event.ROUND_READY -> {
                audio.unlock()
                endCycle()
                cycleActive = true
                cycleTicks = 0
                input.lockedDevice = if (settings.singleDevice) input.lastPressDevice else null
                input.resetToggle()
                prepareRound()
            }

            Kiosk.Event.ROUND_END -> {
                input.lockedDevice = null
                finishRound()
            }

            Kiosk.Event.TO_ATTRACT -> {
                endCycle()
                input.lockedDevice = null
                input.resetToggle()
                card = null
                renderer.resetCamera()
                startDemo(demoIndex + 1)
            }

            else -> Unit
        }
    }

    private fun prepareRound() {
        courseIdx = courseIndexNow()
        val house = HouseRuns.ALL[courseIdx]
        val variant = if (auroraOn()) K.VARIANT_AURORA else 0
        world = World(house.seed, K.ROUND_TICKS, variant)
        recorder = Recorder(house.seed, K.ROUND_TICKS, variant)
        val override = store.houseOverrides[courseIdx]
        val overrideScore = houseScores[courseIdx]
        val useOverride = override != null && overrideScore != null
        val decoded = Codec.decode(if (useOverride) override!! else house.code)
        houseScoreNow = if (useOverride) overrideScore!! else house.score
        ghostRun = decoded?.run
        ghost = decoded?.let { World(it.run.seed, it.run.ticks, it.run.variant) }
        ghostCursor[0] = 0
        card = null
        renderer.resetCamera()
        roundsThisSession++
        hintRounds++
    }

    private fun stepPlay(held: Boolean) {
        if (world.finished) return
        recorder.record(world.tick, held)
        world.step(held)
        val g = ghost
        val gr = ghostRun
        if (g != null && gr != null && !g.finished) g.step(gr.pressedAt(g.tick, ghostCursor))
        renderer.onEvents(world, palette, settings.reduceMotion)
        soundFor(world.events)
        audio.reel(world.attached >= 0 && world.pressed, min(1.0, kotlin.math.sqrt(world.vx * world.vx + world.vy * world.vy) / 800.0))
        if (world.tick % 60 == 0) audio.setLayer(world.layer, min(1.0, world.maxAlt / K.LIMIT_ALTITUDE))
        if (world.finished) {
            kiosk.roundFinished()
            handleEvent(kiosk.takeEvent())
        }
    }

    private fun soundFor(ev: Int) {
        if (ev == 0) return
        if (capture) {
            eventLog.push(world.tick)
            eventLog.push(ev)
            eventLog.push(world.combo)
        }
        if (ev and Ev.GRAB != 0) audio.grab()
        if (ev and Ev.RELEASE != 0) audio.release()
        if (ev and Ev.PERFECT != 0) audio.perfect(world.combo)
        if (ev and Ev.NET != 0) audio.net()
        if (ev and Ev.LAYER != 0) audio.layer()
        if (ev and Ev.LIMIT != 0) audio.limit()
        if (ev and Ev.FINISH != 0) audio.finish()
    }

    private fun startDemo(index: Int) {
        demoIndex = index % HouseRuns.ALL.size
        val h = HouseRuns.ALL[demoIndex]
        demoRun = Codec.decode(h.code)!!.run
        demoWorld = World(h.seed)
        demoCursor[0] = 0
        demoScore = h.score
        renderer.resetCamera()
        audio.reel(false, 0.0)
    }

    private fun stepDemo() {
        if (demoWorld.finished || demoWorld.tick > 60 * 32) {
            startDemo(demoIndex + 1)
            return
        }
        demoWorld.step(demoRun.pressedAt(demoWorld.tick, demoCursor))
    }

    private fun finishRound() {
        audio.reel(false, 0.0)
        val aborted = kiosk.aborted
        val run = recorder.toRun()
        val outcome = Replay.simulate(run)
        val verified = outcome != null && outcome.digest == world.digest && outcome.score == world.score
        val score = world.score
        val code = Codec.encode(run, score, world.digest)
        val callsign = Callsign.of(world.digest, score)
        val sameCourse = boardEntries(courseIdx)
        val rank = Board.rankOf(sameCourse, score)
        val pct = Board.percentile(sameCourse, score)
        val base = if (settings.publicUrl.isNotBlank()) settings.publicUrl else publicBase()
        val url = "$base?r=$code"
        val qr = try {
            Qr.matrix(url)
        } catch (e: Throwable) {
            null
        }
        card = ResultCard(
            score, world.maxAlt.toInt(), world.layer, world.reachedLimit, Board.title(world.layer, world.reachedLimit),
            rank, sameCourse.size + 1, pct, callsign, code, url, qr, world.perfects, world.catches, world.falls,
            world.maxCombo, houseScoreNow, aborted, verified,
        )
        if (!aborted && verified) {
            this.verified[code] = Verified(score, world.maxAlt.toInt())
            store.entries.add(Entry(code, score, world.maxAlt.toInt(), nowMs().toLong(), callsign, courseIdx))
            if (store.entries.size > 600) {
                store.entries.sortByDescending { it.at }
                while (store.entries.size > 500) store.entries.removeAt(store.entries.size - 1)
                val kept = HashSet<String>()
                for (e in store.entries) kept.add(e.code)
                this.verified.keys.retainAll(kept)
            }
            store.ascent += world.maxAlt.toLong()
            store.rounds++
            if (recordHouseNext) {
                store.houseOverrides[courseIdx] = code
                houseScores[courseIdx] = score
                recordHouseNext = false
            }
        } else if (aborted) {
            store.aborted++
        }
        Persist.saveStore(store)
    }

    /** True when the page is not reachable from a phone (opened from a file or from this machine). */
    val localOnly: Boolean
        get() {
            val loc = js("window.location")
            val host = loc.hostname as String
            return (loc.protocol as String) == "file:" || host == "localhost" || host == "127.0.0.1"
        }

    private fun publicBase(): String {
        if (localOnly) return DEFAULT_PUBLIC_URL
        val loc = js("window.location")
        val href = loc.href as String
        val cut = href.indexOfAny(charArrayOf('?', '#'))
        return if (cut >= 0) href.substring(0, cut) else href
    }

    private fun todayTop(n: Int): List<Entry> = Board.top(boardEntries(courseIndexNow()), n)

    /** Entries of one course whose replay has been re-simulated, with the recomputed score and altitude. */
    private fun boardEntries(course: Int): List<Entry> {
        val out = ArrayList<Entry>()
        for (e in store.entries) {
            if (e.course != course) continue
            val v = verified[e.code] ?: continue
            out.add(Entry(e.code, v.score, v.alt, e.at, e.callsign, e.course))
        }
        return out
    }

    /** Re-simulates one stored entry; entries that do not reproduce their claimed score are deleted. */
    private fun verifyOne() {
        if (pendingIdx >= pending.size) return
        val e = pending[pendingIdx++]
        val d = Codec.decode(e.code)
        val o = d?.let { Replay.simulate(it.run) }
        if (d != null && o != null && e.course in HouseRuns.ALL.indices && d.run.seed == HouseRuns.ALL[e.course].seed &&
            d.run.ticks == K.ROUND_TICKS &&
            o.digest == d.claimedDigest && o.score == d.claimedScore
        ) {
            verified[e.code] = Verified(o.score, o.maxAlt)
        } else {
            store.entries.remove(e)
            store.rejected++
            pendingDirty = true
        }
        if (pendingIdx >= pending.size && pendingDirty) {
            Persist.saveStore(store)
            pendingDirty = false
        }
    }

    /** Starts checking every stored entry and house ghost again, for example after an import. */
    fun revalidate() {
        verified.clear()
        pending = ArrayList(store.entries)
        pendingIdx = 0
        houseScores.clear()
        for ((course, code) in store.houseOverrides.entries.toList()) {
            val d = Codec.decode(code)
            val o = d?.let { Replay.simulate(it.run) }
            val ok = d != null && o != null && course in HouseRuns.ALL.indices && d.run.seed == HouseRuns.ALL[course].seed &&
                o.digest == d.claimedDigest && o.score == d.claimedScore
            if (ok) houseScores[course] = o!!.score else {
                store.houseOverrides.remove(course)
                store.rejected++
            }
        }
    }

    val pendingChecks: Int get() = max(0, pending.size - pendingIdx)

    /** Closes the running visitor cycle (round start to the next round start or the return to attract), measured in simulation ticks. */
    private fun endCycle() {
        if (!cycleActive) return
        val sec = (cycleTicks / 60).toLong()
        store.cycleSecondsTotal += sec
        store.cycles++
        if (sec > store.cycleMax) store.cycleMax = sec
        cycleActive = false
    }

    /** Frame interval statistics over the last 30 seconds of rendering: median, 99th percentile and maximum in milliseconds. */
    fun frameStats(): DoubleArray {
        val n = min(frameCount, frameMs.size)
        if (n == 0) return doubleArrayOf(0.0, 0.0, 0.0)
        val a = frameMs.copyOf(n)
        a.sort()
        return doubleArrayOf(a[n / 2], a[min(n - 1, (n * 99) / 100)], a[n - 1])
    }

    private fun render(now: Double, alpha: Double) {
        ui.palette = palette
        ui.layout(renderer.w, renderer.h)
        val reduce = settings.reduceMotion
        when (kiosk.mode) {
            Mode.ATTRACT -> {
                val s = Scene(demoWorld, null, alpha, Mode.ATTRACT, now, palette, reduce, false, auroraOn())
                renderer.onEvents(demoWorld, palette, true)
                renderer.frame(s)
                ui.attract(
                    now,
                    todayTop(5),
                    "TOP PILOTS  ·  COURSE ${courseIndexNow() + 1}",
                    store.ascent,
                    settings.goal,
                    (now / 5.0).toInt(),
                    demoScore,
                    auroraOn()
                )
            }

            Mode.READY -> {
                renderer.frame(Scene(world, ghost, alpha, Mode.READY, now, palette, reduce, true, world.aurora))
                ui.countdown(kiosk.countdownProgress(), now)
            }

            Mode.PLAY -> {
                renderer.frame(Scene(world, ghost, alpha, Mode.PLAY, now, palette, reduce, true, world.aurora))
                ui.hud(world, ghost, now, store.ascent, settings.goal, hintRounds <= 3 && world.tick < 60 * 14)
            }

            Mode.RESULT -> {
                renderer.clearBanner()
                renderer.frame(Scene(world, ghost, 1.0, Mode.RESULT, now, palette, reduce, false, world.aurora))
                card?.let { drawResult(it, now) }
            }
        }
    }

    private fun drawResult(c: ResultCard, now: Double) {
        val ctx = renderer.ctx
        val u = ui.unit
        ctx.fillStyle = "rgba(3,8,24,0.72)"
        ctx.fillRect(0.0, 0.0, ui.w, ui.h)
        val p = palette
        val x = 110.0 * u
        ui.text(if (c.aborted) "ROUND ENDED" else "ROUND COMPLETE", x, 120.0 * u, 34.0, rgba(p.accent, 1.0), 700)
        ui.text(c.title.uppercase(), x, 210.0 * u, 76.0, rgba(p.text, 1.0), 700)
        val shown = (c.score * smooth((kiosk.modeTicks - 10) / 70.0)).toInt()
        ui.text(ui.fmtScore(shown), x, 400.0 * u, 190.0, rgba(p.accent2, 1.0), 700, "left", true)
        ui.text("POINTS  ·  ${ui.fmtScore(c.alt)} m  ·  ${Layers.NAMES[c.layer]}", x, 455.0 * u, 36.0, rgba(p.text, 0.9), 600)
        ui.text(c.callsign.uppercase(), x, 540.0 * u, 44.0, rgba(p.accent, 1.0), 700)
        ui.body("Rank #${c.rank} of ${c.total} on today's course  ·  you beat ${c.percentile}% of pilots", x, 590.0 * u, 34.0, rgba(p.text, 0.95))
        val diff = c.score - c.houseScore
        ui.body(
            if (diff > 0) "You beat the house pro by ${ui.fmtScore(diff)} points" else if (diff == 0) "You matched the house pro" else "House pro: ${
                ui.fmtScore(
                    c.houseScore
                )
            }  ·  ${ui.fmtScore(-diff)} points to catch",
            x, 640.0 * u, 34.0, rgba(if (diff >= 0) p.accent2 else p.ghost, 1.0), weight = 700
        )
        ui.body(
            "Catches ${c.catches}  ·  Perfect chains ${c.perfects}  ·  Best x${c.bestCombo}  ·  Net rescues ${c.falls}",
            x,
            700.0 * u,
            30.0,
            rgba(p.text, 0.8)
        )
        if (c.verified) ui.body("Run verified by replay", x, 750.0 * u, 28.0, rgba(p.accent, 0.95), weight = 700)
        // QR
        val qx = ui.w - 560.0 * u
        ui.panel(qx, 150.0 * u, 460.0 * u, 640.0 * u, 0.7)
        val qr = c.qr
        if (qr != null && !c.aborted) {
            val size = 380.0 * u
            val qrX = qx + 40.0 * u
            val qrY = 190.0 * u
            ctx.fillStyle = "#ffffff"
            ctx.roundedRect(qrX - 14.0 * u, qrY - 14.0 * u, size + 28.0 * u, size + 28.0 * u, 12.0 * u)
            ctx.fill()
            val n = qr.size
            val cell = size / n
            ctx.fillStyle = "#06101f"
            for (r in 0 until n) for (cc in 0 until n) if (qr[r][cc]) ctx.fillRect(qrX + cc * cell, qrY + r * cell, cell + 0.6, cell + 0.6)
            ui.text("SCAN TO REPLAY YOUR RUN", qx + 230.0 * u, 650.0 * u, 28.0, rgba(p.text, 1.0), 700, "center")
            ui.body("Opens a page that re-simulates the run", qx + 230.0 * u, 690.0 * u, 24.0, rgba(p.text, 0.8), "center")
            ui.body("and shows it as verified. No account.", qx + 230.0 * u, 722.0 * u, 24.0, rgba(p.text, 0.8), "center")
        }
        val left = max(0, kiosk.resultTicksLeft()) / 60
        val ready = kiosk.modeTicks >= 75 && !c.aborted
        val pulse = 0.6 + 0.4 * sin(now * 5.0)
        ui.text(if (ready) "HOLD TO PLAY AGAIN" else "", ui.w / 2, ui.h - 110.0 * u, 50.0, rgba(p.accent2, pulse), 700, "center")
        ui.body("Next pilot in $left s", ui.w / 2, ui.h - 60.0 * u, 30.0, rgba(p.text, 0.85), "center")
        ui.ascentBar(ui.w - 560.0 * u, ui.h - 70.0 * u, 460.0 * u, store.ascent, settings.goal)
    }

    private fun broadcast(now: Double) {
        if (channel == null || now - lastBroadcast < 0.2) return
        lastBroadcast = now
        channel.postMessage(boardMessage())
    }

    /** The state the second-screen scoreboard shows. */
    fun boardMessage(): dynamic {
        val top = todayTop(8)
        val sb = StringBuilder()
        for (e in top) sb.append(e.callsign).append('|').append(e.score).append('|').append(e.alt).append(';')
        val msg = js("({})")
        msg.mode = kiosk.mode.name
        msg.alt = world.maxAlt.toInt()
        msg.score = world.score
        msg.left = world.ticksLeft
        msg.ghostAlt = ghost?.maxAlt?.toInt() ?: 0
        msg.ascent = store.ascent.toDouble()
        msg.goal = settings.goal.toDouble()
        msg.top = sb.toString()
        msg.course = courseIndexNow() + 1
        msg.card = if (kiosk.mode == Mode.RESULT) (card?.callsign ?: "") else ""
        msg.cardScore = if (kiosk.mode == Mode.RESULT) (card?.score ?: 0) else 0
        return msg
    }

    // test and recording hooks (see tools/)
    fun forceInput(v: Boolean?) {
        forced = v
    }

    fun autoplay(code: String?) {
        autoRun = code?.let { Codec.decode(it)?.run }; autoCursor[0] = 0
    }

    fun fastForward(n: Int) {
        repeat(n) { tickOnce() }
    }

    fun captureStep(ticks: Int, now: Double) {
        fastForward(ticks); render(now, 0.0)
    }

    fun verify(code: String): String {
        val d = Codec.decode(code) ?: return "decode-failed";
        val o = Replay.simulate(d.run) ?: return "sim-failed"; return "${o.score}/${d.claimedScore} ${o.digest}/${d.claimedDigest}"
    }

    fun takeEvents(): dynamic {
        val out = eventLog.slice()
        eventLog.length = 0
        return out
    }

    fun setCourse(i: Int) {
        settings.courseMode = i
    }

    /** Test hook: fills the board with [n] entries that reuse the house runs, then re-checks them like a fresh load. */
    fun prefill(n: Int) {
        for (i in 0 until n) {
            val h = HouseRuns.ALL[i % HouseRuns.ALL.size]
            store.entries.add(Entry(h.code, h.score, 0, nowMs().toLong() - i, "TEST", i % HouseRuns.ALL.size))
        }
        revalidate()
    }

    fun setAscent(m: Double) {
        store.ascent = m.toLong(); store.ascentDay = dayNumber()
    }

    fun captureResize(q: Double) {
        renderer.quality = q
    }

    fun debugState(): String =
        "{\"mode\":\"${kiosk.mode}\",\"modeTicks\":${kiosk.modeTicks},\"tick\":${world.tick},\"alt\":${world.maxAlt.toInt()},\"score\":${world.score},\"rounds\":${store.rounds},\"layer\":${world.layer},\"catches\":${world.catches},\"falls\":${world.falls},\"entries\":${store.entries.size},\"fps\":${fps.toInt()},\"p99\":${frameStats()[1].toInt()},\"pending\":$pendingChecks,\"cycles\":${store.cycles},\"cycleAvg\":${if (store.cycles > 0) store.cycleSecondsTotal / store.cycles else 0},\"cycleMax\":${store.cycleMax},\"rejected\":${store.rejected},\"course\":${courseIndexNow()},\"ghostAlt\":${ghost?.maxAlt?.toInt() ?: -1}}"

    // operator-facing helpers
    fun fpsNow(): Double = fps
    val framesMeasured: Boolean get() = frameCount > 0
    fun hardResetNow() {
        kiosk.hardReset(); handleEvent(kiosk.takeEvent())
    }

    fun clearBoard() {
        store.entries.clear(); store.ascent = 0; store.rounds = 0; store.aborted = 0; store.cycleSecondsTotal = 0; store.cycles = 0; store.cycleMax = 0
        revalidate()
        Persist.saveStore(store)
    }

    fun save() {
        Persist.saveSettings(settings); Persist.saveStore(store); audio.volume = settings.volume; audio.music = settings.music
        input.toggleMode = settings.toggleInput
    }

    fun courseName(): String = "Course ${courseIndexNow() + 1}"
}

/** Address the result QR points to when the page runs from a file or localhost and the operator has not set one. */
const val DEFAULT_PUBLIC_URL = "https://bluesr10.github.io/apogee-booth-game/"
