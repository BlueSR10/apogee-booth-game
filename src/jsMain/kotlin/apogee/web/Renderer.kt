package apogee.web

import apogee.booth.Mode
import apogee.sim.Anchor
import apogee.sim.Ev
import apogee.sim.K
import apogee.sim.Layers
import apogee.sim.World
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything the renderer needs for one frame. */
class Scene(
    val world: World,
    val ghost: World?,
    val alpha: Double,
    val mode: Mode,
    val now: Double,
    val palette: Palette,
    val reduceMotion: Boolean,
    val showTarget: Boolean,
    val aurora: Boolean = false,
)

private class Particle(
    var x: Double,
    var y: Double,
    var vx: Double,
    var vy: Double,
    var life: Double,
    val max: Double,
    val size: Double,
    val color: IntArray,
    val ring: Boolean
)

/** Draws the world with Canvas2D. All randomness here is visual only; the simulation never sees it. */
class Renderer(private val canvas: dynamic) {
    val ctx: Ctx = canvas.getContext("2d").unsafeCast<Ctx>()
    var w = 1920.0
        private set
    var h = 1080.0
        private set
    private var scale = 2.0
    private var camX = 0.0
    private var camY = 0.0
    private var camInit = false
    private var lastNow = 0.0
    private var shake = 0.0
    private val particles = ArrayList<Particle>()
    private val trailX = DoubleArray(40)
    private val trailY = DoubleArray(40)
    private var trailN = 0
    private var flash = 0.0
    private var layerBanner = 0.0
    private var layerBannerText = ""
    private val glowCache = HashMap<String, dynamic>()
    private val cloudSprites = ArrayList<dynamic>()

    /** Internal resolution factor, lowered automatically when the device cannot keep 30 fps. */
    var quality = 1.0
        set(v) {
            if (v != field) {
                field = v
                resize()
            }
        }

    private fun newCanvas(cw: Int, ch: Int): dynamic {
        val c = js("document.createElement('canvas')")
        c.width = cw
        c.height = ch
        return c
    }

    private fun glowSprite(c: IntArray): dynamic {
        val key = "${c[0]},${c[1]},${c[2]}"
        val hit = glowCache[key]
        if (hit != null) return hit
        val cv = newCanvas(128, 128)
        val g = cv.getContext("2d").unsafeCast<Ctx>()
        val grad = g.createRadialGradient(64.0, 64.0, 0.0, 64.0, 64.0, 64.0)
        grad.addColorStop(0.0, rgba(c, 1.0))
        grad.addColorStop(0.35, rgba(c, 0.35))
        grad.addColorStop(1.0, rgba(c, 0.0))
        g.fillStyle = grad
        g.fillRect(0.0, 0.0, 128.0, 128.0)
        glowCache[key] = cv
        return cv
    }

    private fun glow(x: Double, y: Double, r: Double, c: IntArray, alpha: Double) {
        ctx.globalAlpha = clamp(alpha, 0.0, 1.0)
        ctx.drawImage(glowSprite(c), x - r, y - r, r * 2, r * 2)
        ctx.globalAlpha = 1.0
    }

    private fun buildCloudSprites() {
        if (cloudSprites.isNotEmpty()) return
        for (v in 0 until 5) {
            val cv = newCanvas(512, 256)
            val g = cv.getContext("2d").unsafeCast<Ctx>()
            val n = 7 + v % 3
            for (j in 0 until n) {
                val t = j.toDouble() / (n - 1)
                val cx = 90.0 + t * 330.0 + (hash01(v, j) - 0.5) * 40.0
                val bump = 1.0 - kotlin.math.abs(t - 0.5) * 1.5
                val cy = 150.0 - bump * 34.0 * hash01(v, j + 20) - 14.0 * hash01(v, j + 50)
                val r = 38.0 + 52.0 * bump * (0.6 + 0.6 * hash01(v, j + 70))
                val grad = g.createRadialGradient(cx, cy, r * 0.1, cx, cy, r)
                grad.addColorStop(0.0, "rgba(255,255,255,0.95)")
                grad.addColorStop(0.55, "rgba(246,250,255,0.55)")
                grad.addColorStop(1.0, "rgba(235,245,255,0.0)")
                g.fillStyle = grad
                g.fillRect(cx - r, cy - r, r * 2, r * 2)
            }
            g.globalCompositeOperation = "source-atop"
            val shade = g.createLinearGradient(0.0, 90.0, 0.0, 210.0)
            shade.addColorStop(0.0, "rgba(255,255,255,0.0)")
            shade.addColorStop(1.0, "rgba(120,150,205,0.35)")
            g.fillStyle = shade
            g.fillRect(0.0, 0.0, 512.0, 256.0)
            cloudSprites.add(cv)
        }
    }

    fun resize() {
        val dpr = clamp((js("window.devicePixelRatio || 1") as Number).toDouble(), 1.0, 2.0)
        val cw = (js("window.innerWidth") as Number).toDouble()
        val ch = (js("window.innerHeight") as Number).toDouble()
        val f = dpr * quality
        canvas.width = (cw * f).toInt()
        canvas.height = (ch * f).toInt()
        canvas.style.width = "${cw}px"
        canvas.style.height = "${ch}px"
        w = cw * f
        h = ch * f
        buildCloudSprites()
        // 800 m of world width must fit, and about 520 m of height should be visible.
        scale = min(w / 800.0, h / 520.0)
    }

    val unit: Double get() = h / 1080.0

    fun resetCamera() {
        camInit = false
        trailN = 0
        particles.clear()
        shake = 0.0
        flash = 0.0
        layerBanner = 0.0
    }

    private fun sx(wx: Double) = w / 2.0 + (wx - camX) * scale
    private fun sy(wy: Double) = h * 0.70 - (wy - camY) * scale

    fun clearBanner() {
        layerBanner = 0.0
    }

    fun addShake(v: Double) {
        shake = max(shake, v)
    }

    fun onEvents(world: World, palette: Palette, reduceMotion: Boolean) {
        val ev = world.events
        if (ev == 0) return
        val px = world.px
        val py = world.py
        if (ev and Ev.GRAB != 0) {
            if (world.attached >= 0) {
                val a = world.anchors[world.attached]
                burst(a.x, a.y, palette.accent, if (reduceMotion) 4 else 14, 120.0)
            }
            addShake(0.25)
        }
        if (ev and Ev.RELEASE != 0) burst(px, py, palette.text, if (reduceMotion) 3 else 10, 160.0)
        if (ev and Ev.PERFECT != 0) {
            ring(px, py, palette.accent2, 40.0 + world.combo * 10.0)
            burst(px, py, palette.accent2, if (reduceMotion) 6 else 24, 230.0)
            flash = 0.18
            addShake(0.5)
        }
        if (ev and Ev.NET != 0) {
            burst(px, py, palette.danger, if (reduceMotion) 8 else 30, 260.0)
            addShake(1.0)
        }
        if (ev and Ev.LAYER != 0) {
            layerBanner = 1.0
            layerBannerText = Layers.NAMES[world.layer].uppercase()
            flash = 0.3
            ring(px, py, palette.accent, 160.0)
        }
        if (ev and Ev.LIMIT != 0) {
            flash = 0.8
            burst(px, py, palette.accent2, 60, 420.0)
        }
    }

    private fun burst(x: Double, y: Double, c: IntArray, n: Int, speed: Double) {
        for (i in 0 until n) {
            val a = (hash01(i, particles.size + 3)) * TAU
            val s = speed * (0.3 + 0.7 * hash01(i + 9, particles.size))
            particles.add(Particle(x, y, cos(a) * s, sin(a) * s, 0.0, 0.7 + 0.5 * hash01(i, 5), 2.0 + 3.0 * hash01(i, 11), c, false))
        }
    }

    private fun ring(x: Double, y: Double, c: IntArray, radius: Double) {
        particles.add(Particle(x, y, 0.0, 0.0, 0.0, 0.6, radius, c, true))
    }

    fun frame(s: Scene) {
        val dt = clamp(s.now - lastNow, 0.0, 0.1)
        lastNow = s.now
        val wd = s.world
        val px = wd.drawX(s.alpha)
        val py = wd.drawY(s.alpha)
        if (!camInit) {
            camX = px
            camY = py + 60.0
            camInit = true
        }
        val targetY = py + clamp(wd.vy * 0.12, -60.0, 90.0) + 40.0
        camY += (targetY - camY) * (1.0 - kotlin.math.exp(-dt * 6.0))
        camX += (clamp(px * 0.5, -60.0, 60.0) - camX) * (1.0 - kotlin.math.exp(-dt * 4.0))
        shake = max(0.0, shake - dt * 2.2)
        val shakeAmt = if (s.reduceMotion) 0.0 else shake * 7.0 * unit
        val ox = if (shakeAmt > 0.0) (hash01((s.now * 60.0).toInt(), 1) - 0.5) * shakeAmt * 2.0 else 0.0
        val oy = if (shakeAmt > 0.0) (hash01((s.now * 60.0).toInt(), 2) - 0.5) * shakeAmt * 2.0 else 0.0

        ctx.save()
        ctx.translate(ox, oy)
        drawSky(camY, s)
        drawStars(s)
        if (s.aurora) drawAurora(s)
        drawClouds(s, 0)
        drawClouds(s, 1)
        drawLayerLines(s)
        drawNet(wd, s)
        drawAnchors(wd, s)
        s.ghost?.let { drawGhost(it, s) }
        drawTrail(wd, s, px, py)
        drawTether(wd, s, px, py)
        drawPlayer(wd, s, px, py)
        drawClouds(s, 2)
        updateParticles(dt)
        drawParticles(s)
        ctx.restore()
        if (flash > 0.0) {
            ctx.globalAlpha = clamp(flash, 0.0, 0.5)
            ctx.fillStyle = "#ffffff"
            ctx.fillRect(0.0, 0.0, w, h)
            ctx.globalAlpha = 1.0
            flash = max(0.0, flash - dt * 1.6)
        }
        if (s.mode == apogee.booth.Mode.ATTRACT) layerBanner = 0.0
        if (layerBanner > 0.0) {
            drawLayerBanner(s)
            layerBanner = max(0.0, layerBanner - dt * 0.45)
        }
    }

    private fun drawSky(altCam: Double, s: Scene) {
        val alt = max(0.0, altCam)
        val g = ctx.createLinearGradient(0.0, 0.0, 0.0, h)
        g.addColorStop(0.0, Sky.top(alt + 250.0))
        g.addColorStop(1.0, Sky.bottom(alt - 150.0))
        ctx.fillStyle = g
        ctx.fillRect(0.0, 0.0, w, h)
        val a = Sky.starAlpha(alt)
        if (a > 0.6) {
            val aur = ctx.createLinearGradient(0.0, h * 0.2, 0.0, h * 0.8)
            val pulse = 0.5 + 0.5 * sin(s.now * 0.5)
            aur.addColorStop(0.0, rgba(s.palette.accent, 0.0))
            aur.addColorStop(0.5, rgba(s.palette.accent, 0.07 * (a - 0.6) * (0.6 + pulse)))
            aur.addColorStop(1.0, rgba(s.palette.accent, 0.0))
            ctx.fillStyle = aur
            ctx.fillRect(0.0, 0.0, w, h)
        }
    }

    private fun drawAurora(s: Scene) {
        val ribbonColors = arrayOf(intArrayOf(80, 255, 170), intArrayOf(60, 220, 255), intArrayOf(170, 120, 255))
        ctx.lineCap = "round"
        for (r in 0 until 3) {
            val base = h * (0.22 + 0.16 * r)
            val c = ribbonColors[r]
            for (pass in 0 until 2) {
                ctx.strokeStyle = rgba(c, if (pass == 0) 0.10 else 0.16)
                ctx.lineWidth = (if (pass == 0) 90.0 else 34.0) * unit
                ctx.beginPath()
                var x = -40.0
                while (x <= w + 40.0) {
                    val y = base + sin(x * 0.0035 + s.now * 0.45 + r * 2.1) * 46.0 * unit + sin(x * 0.011 + s.now * 0.9 + r) * 12.0 * unit
                    if (x < 0.0) ctx.moveTo(x, y) else ctx.lineTo(x, y)
                    x += 48.0 * unit
                }
                ctx.stroke()
            }
        }
    }

    private fun drawStars(s: Scene) {
        val a = Sky.starAlpha(camY)
        if (a <= 0.01) return
        for (i in 0 until 160) {
            val depth = 0.05 + 0.2 * hash01(i, 1)
            val bx = hash01(i, 2) * w
            val by = hash01(i, 3) * h
            var x = (bx - camX * scale * depth) % w
            if (x < 0) x += w
            var y = (by + camY * scale * depth) % h
            if (y < 0) y += h
            val tw = 0.6 + 0.4 * sin(s.now * (1.0 + hash01(i, 4) * 2.0) + i)
            ctx.globalAlpha = a * tw * (0.35 + 0.65 * hash01(i, 5))
            ctx.fillStyle = "#ffffff"
            val r = (0.8 + 1.8 * hash01(i, 6)) * unit
            ctx.fillRect(x, y, r, r)
        }
        ctx.globalAlpha = 1.0
    }

    private fun drawClouds(s: Scene, depth: Int) {
        val ca = Sky.cloudAlpha(camY)
        if (ca <= 0.01) return
        val par = doubleArrayOf(0.25, 0.5, 1.25)[depth]
        val spacing = doubleArrayOf(300.0, 240.0, 520.0)[depth]
        val size = doubleArrayOf(240.0, 330.0, 440.0)[depth]
        val alphaBase = doubleArrayOf(0.55, 0.7, 0.28)[depth]
        val camp = camY * par
        val first = floor((camp - 330.0) / spacing).toInt()
        val last = floor((camp + 520.0) / spacing).toInt()
        ctx.globalAlpha = clamp(ca * alphaBase, 0.0, 1.0)
        for (band in first..last) {
            for (k in 0 until 2) {
                val hx = hash01(band * 7 + depth, k + 17)
                val hy = hash01(band * 13 + depth, k + 29)
                val wx = (hx - 0.5) * 1400.0 + sin(s.now * 0.02 * (depth + 1) + band) * 25.0
                val wy = band * spacing + hy * spacing
                val x = w / 2.0 + (wx - camX * par) * scale
                val y = h * 0.70 - (wy - camp) * scale
                val cw = size * (0.8 + 0.5 * hash01(band, k + 41)) * scale
                val ch = cw * 0.5
                if (x < -cw || x > w + cw || y < -ch || y > h + ch) continue
                ctx.drawImage(cloudSprites[(band * 3 + k + depth).mod(cloudSprites.size)], x - cw / 2, y - ch / 2, cw, ch)
            }
        }
        ctx.globalAlpha = 1.0
    }

    private fun drawLayerLines(s: Scene) {
        if (s.mode == Mode.ATTRACT) return
        for (i in 1 until Layers.FLOORS.size) {
            val y = sy(Layers.FLOORS[i])
            if (y < -40 || y > h + 40) continue
            ctx.strokeStyle = rgba(s.palette.text, 0.28)
            ctx.lineWidth = 2.0 * unit
            ctx.setLineDash(arrayOf(18.0 * unit, 14.0 * unit))
            ctx.beginPath()
            ctx.moveTo(0.0, y)
            ctx.lineTo(w, y)
            ctx.stroke()
            ctx.setLineDash(emptyArray())
            ctx.fillStyle = rgba(s.palette.text, 0.55)
            ctx.font = "600 ${22.0 * unit}px 'Chakra Petch', sans-serif"
            ctx.textAlign = "left"
            ctx.textBaseline = "bottom"
            ctx.fillText("${Layers.NAMES[i].uppercase()}  ${Layers.FLOORS[i].toInt()} m", 24.0 * unit, y - 8.0 * unit)
        }
        val limitY = sy(K.LIMIT_ALTITUDE)
        if (limitY > -40 && limitY < h + 40) {
            ctx.strokeStyle = rgba(s.palette.accent2, 0.9)
            ctx.lineWidth = 4.0 * unit
            ctx.beginPath(); ctx.moveTo(0.0, limitY); ctx.lineTo(w, limitY); ctx.stroke()
            ctx.fillStyle = rgba(s.palette.accent2, 1.0)
            ctx.font = "700 ${30.0 * unit}px 'Chakra Petch', sans-serif"
            ctx.textAlign = "center"
            ctx.textBaseline = "bottom"
            ctx.fillText("THE LIMIT  ${K.LIMIT_ALTITUDE.toInt()} m", w / 2.0, limitY - 10.0 * unit)
        }
    }

    private fun drawNet(wd: World, s: Scene) {
        val nf = wd.netFloor
        val y = sy(nf)
        if (y > h + 20 || y < -20) return
        val danger = clamp((wd.py - nf) / 120.0, 0.0, 1.0)
        val a = 0.25 + 0.55 * (1.0 - danger)
        ctx.strokeStyle = rgba(s.palette.danger, a)
        ctx.lineWidth = 3.0 * unit
        ctx.beginPath()
        var x = 0.0
        ctx.moveTo(0.0, y)
        while (x <= w) {
            ctx.lineTo(x, y + sin(x * 0.02 + s.now * 3.0) * 4.0 * unit)
            x += 24.0 * unit
        }
        ctx.stroke()
        val g = ctx.createLinearGradient(0.0, y, 0.0, min(h, y + 180.0 * unit))
        g.addColorStop(0.0, rgba(s.palette.danger, 0.22 * a))
        g.addColorStop(1.0, rgba(s.palette.danger, 0.0))
        ctx.fillStyle = g
        ctx.fillRect(0.0, y, w, 180.0 * unit)
    }

    private fun drawAnchors(wd: World, s: Scene) {
        val target = if (s.showTarget && wd.attached < 0 && wd.stun == 0) wd.targetAnchor() else -1
        for (a in wd.anchors) {
            if (a.y > wd.py + 420.0) break
            if (a.y < wd.py - 330.0) continue
            val x = sx(a.x)
            val y = sy(a.y)
            if (a.orbiting) {
                ctx.strokeStyle = rgba(s.palette.text, 0.16)
                ctx.lineWidth = 1.5 * unit
                ctx.setLineDash(arrayOf(5.0 * unit, 7.0 * unit))
                ctx.circle(sx(a.cx), sy(a.cy), a.orbitRadius * scale)
                ctx.stroke()
                ctx.setLineDash(emptyArray())
            }
            val isAttached = wd.attached == a.id
            val isTarget = target == a.id
            if (isTarget) {
                ctx.strokeStyle = rgba(s.palette.accent2, 0.55)
                ctx.lineWidth = 2.5 * unit
                ctx.setLineDash(arrayOf(10.0 * unit, 9.0 * unit))
                ctx.beginPath(); ctx.moveTo(sx(wd.drawX(s.alpha)), sy(wd.drawY(s.alpha))); ctx.lineTo(x, y); ctx.stroke()
                ctx.setLineDash(emptyArray())
            }
            val col = if (isAttached) s.palette.accent else if (isTarget) s.palette.accent2 else s.palette.text
            val r = (if (isAttached || isTarget) 11.0 else 9.0) * scale
            glow(x, y, r * 3.2, col, if (isAttached || isTarget) 0.75 else 0.4)
            drawSatellite(x, y, r, col, a, s)
            if (isTarget) {
                val p = 0.5 + 0.5 * sin(s.now * 8.0)
                ctx.strokeStyle = rgba(s.palette.accent2, 0.9)
                ctx.lineWidth = 3.0 * unit
                ctx.circle(x, y, r * (2.0 + 0.4 * p))
                ctx.stroke()
            }
        }
    }

    private fun drawSatellite(x: Double, y: Double, r: Double, col: IntArray, a: Anchor, s: Scene) {
        ctx.save()
        ctx.translate(x, y)
        val rot = if (a.orbiting) s.now * 0.8 + a.id else 0.0
        ctx.rotate(rot)
        ctx.fillStyle = rgba(col, 0.55)
        ctx.fillRect(-r * 2.1, -r * 0.35, r * 1.4, r * 0.7)
        ctx.fillRect(r * 0.7, -r * 0.35, r * 1.4, r * 0.7)
        ctx.fillStyle = rgba(col, 1.0)
        ctx.roundedRect(-r * 0.7, -r * 0.7, r * 1.4, r * 1.4, r * 0.25)
        ctx.fill()
        ctx.fillStyle = "rgba(10,20,40,0.85)"
        ctx.circle(0.0, 0.0, r * 0.28)
        ctx.fill()
        ctx.restore()
    }

    private fun drawTrail(wd: World, s: Scene, px: Double, py: Double) {
        if (trailN < trailX.size) {
            trailX[trailN] = px; trailY[trailN] = py; trailN++
        } else {
            for (i in 1 until trailX.size) {
                trailX[i - 1] = trailX[i]; trailY[i - 1] = trailY[i]
            }
            trailX[trailX.size - 1] = px; trailY[trailX.size - 1] = py
        }
        val speed = sqrt(wd.vx * wd.vx + wd.vy * wd.vy)
        val heat = clamp(speed / 700.0, 0.0, 1.0)
        val col = intArrayOf(
            lerp(s.palette.accent[0].toDouble(), s.palette.accent2[0].toDouble(), heat).toInt(),
            lerp(s.palette.accent[1].toDouble(), s.palette.accent2[1].toDouble(), heat).toInt(),
            lerp(s.palette.accent[2].toDouble(), s.palette.accent2[2].toDouble(), heat).toInt(),
        )
        for (i in 1 until trailN) {
            val t = i.toDouble() / trailN
            ctx.strokeStyle = rgba(col, 0.55 * t)
            ctx.lineWidth = (2.0 + 9.0 * t) * unit
            ctx.lineCap = "round"
            ctx.beginPath()
            ctx.moveTo(sx(trailX[i - 1]), sy(trailY[i - 1]))
            ctx.lineTo(sx(trailX[i]), sy(trailY[i]))
            ctx.stroke()
        }
    }

    private fun drawTether(wd: World, s: Scene, px: Double, py: Double) {
        if (wd.attached < 0) return
        val a = wd.anchors[wd.attached]
        val dx = px - a.x
        val dy = py - a.y
        val dist = sqrt(dx * dx + dy * dy)
        val tension = clamp(dist / wd.rope, 0.0, 1.0)
        val reeling = wd.pressed
        val col = if (reeling) s.palette.accent2 else s.palette.accent
        ctx.strokeStyle = rgba(col, 0.25)
        ctx.lineWidth = (10.0 + 6.0 * tension) * unit
        ctx.lineCap = "round"
        ctx.beginPath(); ctx.moveTo(sx(a.x), sy(a.y)); ctx.lineTo(sx(px), sy(py)); ctx.stroke()
        ctx.strokeStyle = rgba(col, 1.0)
        ctx.lineWidth = (2.5 + 2.0 * tension) * unit
        ctx.beginPath(); ctx.moveTo(sx(a.x), sy(a.y)); ctx.lineTo(sx(px), sy(py)); ctx.stroke()
    }

    private fun drawPlayer(wd: World, s: Scene, px: Double, py: Double) {
        val x = sx(px)
        val y = sy(py)
        val r = 8.5 * scale
        val speed = sqrt(wd.vx * wd.vx + wd.vy * wd.vy)
        val ang = atan2(-wd.vy, wd.vx)
        val stunned = wd.stun > 0
        val blink = stunned && (floor(s.now * 12.0).toInt() % 2 == 0)
        val col = if (stunned) s.palette.danger else s.palette.text
        glow(x, y, r * 4.0, if (stunned) s.palette.danger else s.palette.accent, 0.9)
        if (blink) return
        ctx.save()
        ctx.translate(x, y)
        ctx.rotate(ang)
        val stretch = 1.0 + clamp(speed / 900.0, 0.0, 0.8)
        ctx.fillStyle = rgba(col, 1.0)
        ctx.beginPath()
        ctx.moveTo(r * 1.5 * stretch, 0.0)
        ctx.lineTo(-r * 0.9, r * 0.9)
        ctx.lineTo(-r * 0.4, 0.0)
        ctx.lineTo(-r * 0.9, -r * 0.9)
        ctx.closePath()
        ctx.fill()
        ctx.restore()
    }

    private fun drawGhost(g: World, s: Scene) {
        val x = sx(g.drawX(s.alpha))
        val y = sy(g.drawY(s.alpha))
        val r = 8.5 * scale
        glow(x, y, r * 3.2, s.palette.ghost, 0.6)
        ctx.strokeStyle = rgba(s.palette.ghost, 0.9)
        ctx.lineWidth = 2.5 * unit
        ctx.circle(x, y, r * 0.9)
        ctx.stroke()
        if (g.attached >= 0) {
            val a = g.anchors[g.attached]
            ctx.strokeStyle = rgba(s.palette.ghost, 0.35)
            ctx.lineWidth = 2.0 * unit
            ctx.beginPath(); ctx.moveTo(sx(a.x), sy(a.y)); ctx.lineTo(x, y); ctx.stroke()
        }
        val px = sx(s.world.drawX(s.alpha))
        val py = sy(s.world.drawY(s.alpha))
        val dx = px - x
        val dy = py - y
        if (dx * dx + dy * dy > 220.0 * 220.0 * unit * unit) {
            ctx.fillStyle = rgba(s.palette.ghost, 0.95)
            ctx.font = "700 ${20.0 * unit}px 'Chakra Petch', sans-serif"
            ctx.textAlign = "center"
            ctx.textBaseline = "middle"
            ctx.fillText("HOUSE PRO", x, y - r * 2.8)
        }
    }

    private fun updateParticles(dt: Double) {
        var i = 0
        while (i < particles.size) {
            val p = particles[i]
            p.life += dt
            if (p.life >= p.max) {
                particles.removeAt(i)
                continue
            }
            if (!p.ring) {
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.vy -= 200.0 * dt
                p.vx *= (1.0 - 1.5 * dt)
            }
            i++
        }
    }

    private fun drawParticles(s: Scene) {
        for (p in particles) {
            val t = p.life / p.max
            if (p.ring) {
                ctx.strokeStyle = rgba(p.color, 1.0 - t)
                ctx.lineWidth = 4.0 * unit
                ctx.circle(sx(p.x), sy(p.y), p.size * t * scale)
                ctx.stroke()
            } else {
                ctx.fillStyle = rgba(p.color, 1.0 - t)
                val r = p.size * unit * (1.0 - 0.5 * t)
                ctx.fillRect(sx(p.x) - r, sy(p.y) - r, r * 2, r * 2)
            }
        }
    }

    private fun drawLayerBanner(s: Scene) {
        val t = layerBanner
        val a = if (t > 0.8) (1.0 - t) / 0.2 else if (t < 0.3) t / 0.3 else 1.0
        ctx.globalAlpha = clamp(a, 0.0, 1.0)
        ctx.textAlign = "center"
        ctx.textBaseline = "middle"
        ctx.fillStyle = rgba(s.palette.text, 1.0)
        ctx.font = "700 ${92.0 * unit}px 'Chakra Petch', sans-serif"
        ctx.shadowColor = rgba(s.palette.accent, 0.9)
        ctx.shadowBlur = 30.0 * unit
        ctx.fillText(layerBannerText, w / 2.0, h * 0.28)
        ctx.shadowBlur = 0.0
        ctx.font = "600 ${34.0 * unit}px 'Chakra Petch', sans-serif"
        ctx.fillStyle = rgba(s.palette.accent2, 1.0)
        ctx.fillText("${Layers.FLOORS[min(Layers.FLOORS.size - 1, s.world.layer)].toInt()} m reached", w / 2.0, h * 0.28 + 72.0 * unit)
        ctx.globalAlpha = 1.0
    }

    @Suppress("unused")
    private val pi = PI
}
