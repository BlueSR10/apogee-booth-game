package apogee.web

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

external interface Gradient {
    fun addColorStop(offset: Double, color: String)
}

external interface TextMetrics {
    val width: Double
}

/** Minimal typed view of CanvasRenderingContext2D, covering only what the game draws with. */
external interface Ctx {
    var fillStyle: dynamic
    var strokeStyle: dynamic
    var lineWidth: Double
    var lineCap: String
    var lineJoin: String
    var globalAlpha: Double
    var globalCompositeOperation: String
    var font: String
    var textAlign: String
    var textBaseline: String
    var shadowBlur: Double
    var shadowColor: String
    var shadowOffsetX: Double
    var shadowOffsetY: Double
    fun save()
    fun restore()
    fun translate(x: Double, y: Double)
    fun scale(x: Double, y: Double)
    fun rotate(a: Double)
    fun beginPath()
    fun closePath()
    fun moveTo(x: Double, y: Double)
    fun lineTo(x: Double, y: Double)
    fun arc(x: Double, y: Double, r: Double, a0: Double, a1: Double)
    fun quadraticCurveTo(cx: Double, cy: Double, x: Double, y: Double)
    fun fill()
    fun stroke()
    fun clip()
    fun rect(x: Double, y: Double, w: Double, h: Double)
    fun fillRect(x: Double, y: Double, w: Double, h: Double)
    fun strokeRect(x: Double, y: Double, w: Double, h: Double)
    fun clearRect(x: Double, y: Double, w: Double, h: Double)
    fun fillText(s: String, x: Double, y: Double)
    fun strokeText(s: String, x: Double, y: Double)
    fun measureText(s: String): TextMetrics
    fun createLinearGradient(x0: Double, y0: Double, x1: Double, y1: Double): Gradient
    fun createRadialGradient(x0: Double, y0: Double, r0: Double, x1: Double, y1: Double, r1: Double): Gradient
    fun setLineDash(segments: Array<Double>)
    fun drawImage(image: dynamic, dx: Double, dy: Double)
    fun drawImage(image: dynamic, dx: Double, dy: Double, dw: Double, dh: Double)
}

const val TAU = 2.0 * PI

fun clamp(v: Double, lo: Double, hi: Double): Double = max(lo, min(hi, v))
fun lerp(a: Double, b: Double, t: Double): Double = a + (b - a) * t
fun smooth(t: Double): Double {
    val x = clamp(t, 0.0, 1.0)
    return x * x * (3.0 - 2.0 * x)
}

/** Parses "#rrggbb" into a 3-element array. */
fun rgb(hex: String): IntArray {
    val h = hex.removePrefix("#")
    return intArrayOf(h.substring(0, 2).toInt(16), h.substring(2, 4).toInt(16), h.substring(4, 6).toInt(16))
}

fun mixColor(a: IntArray, b: IntArray, t: Double): String {
    val r = lerp(a[0].toDouble(), b[0].toDouble(), t).toInt()
    val g = lerp(a[1].toDouble(), b[1].toDouble(), t).toInt()
    val bl = lerp(a[2].toDouble(), b[2].toDouble(), t).toInt()
    return "rgb($r,$g,$bl)"
}

fun rgba(c: IntArray, a: Double): String = "rgba(${c[0]},${c[1]},${c[2]},${clamp(a, 0.0, 1.0)})"

/** Cheap integer hash used only for visual randomness (never for simulation). */
fun hash01(a: Int, b: Int): Double {
    var h = a * 374761393 + b * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF).toDouble() / 16777216.0
}

fun Ctx.circle(x: Double, y: Double, r: Double) {
    beginPath()
    arc(x, y, r, 0.0, TAU)
}

fun Ctx.glow(x: Double, y: Double, r: Double, color: IntArray, alpha: Double) {
    val g = createRadialGradient(x, y, 0.0, x, y, r)
    g.addColorStop(0.0, rgba(color, alpha))
    g.addColorStop(1.0, rgba(color, 0.0))
    fillStyle = g
    fillRect(x - r, y - r, r * 2, r * 2)
}

fun Ctx.roundedRect(x: Double, y: Double, w: Double, h: Double, r: Double) {
    beginPath()
    moveTo(x + r, y)
    lineTo(x + w - r, y)
    quadraticCurveTo(x + w, y, x + w, y + r)
    lineTo(x + w, y + h - r)
    quadraticCurveTo(x + w, y + h, x + w - r, y + h)
    lineTo(x + r, y + h)
    quadraticCurveTo(x, y + h, x, y + h - r)
    lineTo(x, y + r)
    quadraticCurveTo(x, y, x + r, y)
    closePath()
}
