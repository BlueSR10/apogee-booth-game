package apogee.tools

import java.io.File
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/**
 * Prints the raw bits of common math functions on fixed inputs, so the results can be compared bit for bit with
 * `tools/trig-probe.mjs` (Node and Chromium). Usage: TrigProbeKt <output file>
 */
fun main(args: Array<String>) {
    val sb = StringBuilder()
    fun emit(name: String, i: Int, v: Double) {
        sb.append(name).append(' ').append(i).append(' ').append(java.lang.Long.toHexString(java.lang.Double.doubleToRawLongBits(v))).append('\n')
    }
    for (i in 0 until 200) {
        val a = i * 0.37 + 0.001
        val b = (i % 50) * 0.13 + 0.1
        emit("sin", i, sin(a))
        emit("cos", i, cos(a))
        emit("tan", i, tan(a))
        emit("atan", i, atan(a))
        emit("atan2", i, atan2(a, 1.3))
        emit("exp", i, exp(a / 40.0))
        emit("ln", i, ln(b))
        emit("pow", i, b.pow(1.7))
        emit("hypot", i, hypot(a, 2.1))
        emit("tanh", i, tanh(a / 20.0))
        emit("cbrt", i, cbrt(a))
        emit("sqrt", i, sqrt(b))
        emit("floor", i, floor(a))
    }
    File(args[0]).writeText(sb.toString())
}
