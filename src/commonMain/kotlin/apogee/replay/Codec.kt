package apogee.replay

import apogee.sim.K

/**
 * Compact text form of a run for QR codes and links:
 * base64url( version, seed(4), ticks(varint), edgeCount(varint), edge deltas(varint)..., score(varint), digest(4) ).
 * The trailing score and digest let a viewer detect a corrupt link before replaying; the replay result is what counts.
 */
object Codec {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    class Decoded(val run: Run, val claimedScore: Int, val claimedDigest: Int)

    fun encode(run: Run, score: Int, digest: Int): String {
        val b = ByteList()
        b.add(run.rules or (run.variant shl 4))
        b.addInt(run.seed)
        b.addVar(run.ticks)
        b.addVar(run.edges.size)
        var prev = 0
        for (e in run.edges) {
            b.addVar(e - prev)
            prev = e
        }
        b.addVar(score)
        b.addInt(digest)
        return base64(b.toArray())
    }

    fun decode(text: String): Decoded? {
        val bytes = unbase64(text.trim()) ?: return null
        var pos = 0
        fun byte(): Int = if (pos < bytes.size) bytes[pos++].toInt() and 255 else throw IllegalStateException("eof")
        fun int(): Int = (byte() shl 24) or (byte() shl 16) or (byte() shl 8) or byte()
        fun varint(): Int {
            var shift = 0
            var out = 0
            while (true) {
                val v = byte()
                out = out or ((v and 127) shl shift)
                if (v and 128 == 0) return out
                shift += 7
                if (shift > 28) throw IllegalStateException("varint")
            }
        }
        return try {
            val head = byte()
            val rules = head and 15
            val variant = head shr 4
            val seed = int()
            val ticks = varint()
            val n = varint()
            if (n < 0 || n > 4096) return null
            val edges = IntArray(n)
            var prev = 0
            for (i in 0 until n) {
                prev += varint()
                edges[i] = prev
            }
            val score = varint()
            val digest = int()
            if (pos != bytes.size) return null
            Decoded(Run(rules, seed, ticks, edges, variant), score, digest)
        } catch (e: IllegalStateException) {
            null
        }
    }

    private class ByteList {
        private var data = ByteArray(64)
        private var n = 0
        fun add(v: Int) {
            if (n == data.size) data = data.copyOf(n * 2)
            data[n++] = v.toByte()
        }

        fun addInt(v: Int) {
            add(v ushr 24); add(v ushr 16); add(v ushr 8); add(v)
        }

        fun addVar(v: Int) {
            var x = v
            while (x >= 128) {
                add((x and 127) or 128)
                x = x ushr 7
            }
            add(x)
        }

        fun toArray(): ByteArray = data.copyOf(n)
    }

    private fun base64(b: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < b.size) {
            val b0 = b[i].toInt() and 255
            val b1 = if (i + 1 < b.size) b[i + 1].toInt() and 255 else 0
            val b2 = if (i + 2 < b.size) b[i + 2].toInt() and 255 else 0
            sb.append(ALPHABET[b0 shr 2])
            sb.append(ALPHABET[((b0 and 3) shl 4) or (b1 shr 4)])
            if (i + 1 < b.size) sb.append(ALPHABET[((b1 and 15) shl 2) or (b2 shr 6)])
            if (i + 2 < b.size) sb.append(ALPHABET[b2 and 63])
            i += 3
        }
        return sb.toString()
    }

    private fun unbase64(s: String): ByteArray? {
        val out = ByteList()
        var acc = 0
        var bits = 0
        for (ch in s) {
            val v = ALPHABET.indexOf(ch)
            if (v < 0) return null
            acc = (acc shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.add((acc shr bits) and 255)
                acc = acc and ((1 shl bits) - 1)
            }
        }
        return out.toArray()
    }

    @Suppress("unused")
    private val rulesVersion = K.RULES_VERSION
}
