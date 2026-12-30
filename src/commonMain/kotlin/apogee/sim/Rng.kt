package apogee.sim

/**
 * Small integer-only PRNG (xorshift32). It uses only 32-bit integer operations, which behave
 * identically on the JVM and in JavaScript, so a seed always produces the same sequence.
 */
class Rng(seed: Int) {
    private var s: Int = if (seed == 0) 0x1badf00d else seed

    fun nextInt(): Int {
        var x = s
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        s = x
        return x
    }

    /** Uniform value in [0, 1) with 24 bits of resolution. */
    fun nextDouble(): Double = (nextInt() ushr 8).toDouble() / 16777216.0

    /** Uniform value in [lo, hi). */
    fun range(lo: Double, hi: Double): Double = lo + (hi - lo) * nextDouble()

    /** Uniform integer in [0, n). */
    fun below(n: Int): Int = ((nextInt() ushr 8).toLong() * n / 16777216L).toInt()

    companion object {
        /** Mixes two integers into a well-spread seed (Murmur-style finalizer). */
        fun mix(a: Int, b: Int): Int {
            var h = a xor (b * -1640531535)
            h = h xor (h ushr 15)
            h *= 739982445
            h = h xor (h ushr 12)
            h *= 696265017
            h = h xor (h ushr 15)
            return h
        }
    }
}
