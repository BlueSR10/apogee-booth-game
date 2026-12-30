package apogee.web

import kotlin.math.pow

/**
 * Procedural sound built from WebAudio oscillators and filtered noise, so the project ships no audio files.
 * The context starts on the first user gesture; every method is a no-op until then or when muted.
 */
class Audio {
    private var ac: dynamic = null
    private var master: dynamic = null
    private var noiseBuf: dynamic = null
    private var padGain: dynamic = null
    private var padOsc: dynamic = js("[]")
    private var padFilter: dynamic = null
    private var reelOsc: dynamic = null
    private var reelGain: dynamic = null
    var volume = 0.7
        set(v) {
            field = clamp(v, 0.0, 1.0); master?.gain?.value = field
        }
    var music = true
        set(v) {
            field = v; padGain?.gain?.value = if (v) 0.05 else 0.0
        }

    /** Must be called from a user gesture handler. */
    fun unlock() {
        if (ac != null) {
            if (ac.state == "suspended") ac.resume()
            return
        }
        val ctor = js("window.AudioContext || window.webkitAudioContext") ?: return
        ac = js("new ctor()")
        master = ac.createGain()
        master.gain.value = volume
        master.connect(ac.destination)
        val len = (ac.sampleRate as Number).toInt()
        noiseBuf = ac.createBuffer(1, len, ac.sampleRate)
        val d = noiseBuf.getChannelData(0)
        var s = 22222
        for (i in 0 until len) {
            s = s xor (s shl 13); s = s xor (s ushr 17); s = s xor (s shl 5)
            d[i] = ((s ushr 8).toDouble() / 8388608.0) - 1.0
        }
        startPad()
        startReel()
    }

    val ready: Boolean get() = ac != null

    private fun startPad() {
        padGain = ac.createGain()
        padGain.gain.value = if (music) 0.05 else 0.0
        padFilter = ac.createBiquadFilter()
        padFilter.type = "lowpass"
        padFilter.frequency.value = 700.0
        padFilter.connect(padGain)
        padGain.connect(master)
        val freqs = doubleArrayOf(110.0, 164.81, 220.0, 277.18)
        padOsc = js("[]")
        for (i in freqs.indices) {
            val o = ac.createOscillator()
            o.type = if (i % 2 == 0) "sawtooth" else "triangle"
            o.frequency.value = freqs[i]
            o.detune.value = (i - 1.5) * 6.0
            o.connect(padFilter)
            o.start()
            padOsc.push(o)
        }
    }

    private fun startReel() {
        reelGain = ac.createGain()
        reelGain.gain.value = 0.0
        val f = ac.createBiquadFilter()
        f.type = "bandpass"
        f.frequency.value = 600.0
        f.Q.value = 3.0
        reelOsc = f
        val src = ac.createBufferSource()
        src.buffer = noiseBuf
        src.loop = true
        src.connect(f)
        f.connect(reelGain)
        reelGain.connect(master)
        src.start()
    }

    /** Continuous reeling hiss: loudness and pitch follow rope tension and speed. */
    fun reel(active: Boolean, speed01: Double) {
        if (ac == null) return
        val now = ac.currentTime
        reelGain.gain.setTargetAtTime(if (active) 0.05 + 0.12 * speed01 else 0.0, now, 0.05)
        reelOsc.frequency.setTargetAtTime(500.0 + 2200.0 * speed01, now, 0.05)
    }

    /** Pad pitch and brightness rise with the atmosphere layer. */
    fun setLayer(layer: Int, altitude01: Double) {
        if (ac == null) return
        val now = ac.currentTime
        val root = 110.0 * 2.0.pow(layer * 2.0 / 12.0)
        val ratios = doubleArrayOf(1.0, 1.5, 2.0, 2.5198)
        for (i in ratios.indices) padOsc[i].frequency.setTargetAtTime(root * ratios[i], now, 1.5)
        padFilter.frequency.setTargetAtTime(500.0 + 2500.0 * altitude01, now, 1.0)
    }

    private fun tone(freq: Double, dur: Double, type: String, vol: Double, delay: Double = 0.0, slideTo: Double = 0.0) {
        if (ac == null || volume <= 0.0) return
        val t0 = ac.currentTime + delay
        val o = ac.createOscillator()
        val g = ac.createGain()
        o.type = type
        o.frequency.setValueAtTime(freq, t0)
        if (slideTo > 0.0) o.frequency.exponentialRampToValueAtTime(slideTo, t0 + dur)
        g.gain.setValueAtTime(0.0001, t0)
        g.gain.exponentialRampToValueAtTime(vol, t0 + 0.01)
        g.gain.exponentialRampToValueAtTime(0.0001, t0 + dur)
        o.connect(g)
        g.connect(master)
        o.start(t0)
        o.stop(t0 + dur + 0.05)
    }

    private fun noise(dur: Double, freq: Double, vol: Double, delay: Double = 0.0) {
        if (ac == null || volume <= 0.0) return
        val t0 = ac.currentTime + delay
        val src = ac.createBufferSource()
        src.buffer = noiseBuf
        val f = ac.createBiquadFilter()
        f.type = "bandpass"
        f.frequency.value = freq
        f.Q.value = 1.2
        val g = ac.createGain()
        g.gain.setValueAtTime(vol, t0)
        g.gain.exponentialRampToValueAtTime(0.0001, t0 + dur)
        src.connect(f); f.connect(g); g.connect(master)
        src.start(t0)
        src.stop(t0 + dur + 0.05)
    }

    fun grab() {
        tone(220.0, 0.12, "triangle", 0.16, 0.0, 440.0); noise(0.08, 2200.0, 0.12)
    }

    fun release() {
        tone(520.0, 0.18, "sine", 0.12, 0.0, 180.0); noise(0.2, 900.0, 0.08)
    }

    fun perfect(combo: Int) {
        val steps = intArrayOf(0, 2, 4, 7, 9, 12, 14, 16)
        val f = 440.0 * 2.0.pow(steps[(combo - 1).coerceIn(0, steps.size - 1)] / 12.0)
        tone(f, 0.25, "triangle", 0.2)
        tone(f * 1.5, 0.3, "sine", 0.12, 0.06)
    }

    fun net() {
        tone(180.0, 0.4, "sawtooth", 0.18, 0.0, 60.0); noise(0.35, 400.0, 0.2)
    }

    fun layer() {
        for (i in 0 until 4) tone(330.0 * 2.0.pow(i * 4.0 / 12.0), 0.5, "sine", 0.14, i * 0.09)
    }

    fun limit() {
        for (i in 0 until 7) tone(440.0 * 2.0.pow(i * 2.0 / 12.0), 0.6, "triangle", 0.16, i * 0.07)
    }

    fun count(n: Int) {
        tone(if (n == 0) 880.0 else 440.0, if (n == 0) 0.35 else 0.12, "square", 0.08)
    }

    fun finish() {
        tone(392.0, 0.2, "triangle", 0.16); tone(523.0, 0.2, "triangle", 0.16, 0.12); tone(659.0, 0.4, "triangle", 0.18, 0.24)
    }

    fun tick() {
        tone(1200.0, 0.03, "square", 0.04)
    }
}
