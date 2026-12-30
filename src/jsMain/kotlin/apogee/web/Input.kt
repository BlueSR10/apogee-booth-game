package apogee.web

/**
 * Merges pointer, keyboard and gamepad into a single "button held" signal, plus a long-press hotspot for the operator panel.
 *
 * Two operator options change how the signal is formed:
 * * [lockedDevice]: while a round is running only the device that started it counts, so a bystander cannot interfere.
 * * [toggleMode]: one press holds the tether and the next press releases it, for visitors who cannot keep a button down.
 */
class Input(private val onGesture: () -> Unit, private val onOperator: () -> Unit) {
    private var pointerDown = false
    private val keys = HashSet<String>()
    private var padDown = false
    private var operatorTimer = 0
    private var operatorArmed = false
    private var toggled = false

    /** Device that produced the most recent press: "pointer", "keyboard" or "pad". */
    var lastPressDevice = "pointer"
        private set

    /** When not null, only this device is read. */
    var lockedDevice: String? = null

    var toggleMode = false
        set(v) {
            field = v
            toggled = false
        }

    val held: Boolean
        get() {
            if (toggleMode) return toggled
            val lock = lockedDevice
            return when (lock) {
                null -> pointerDown || keys.isNotEmpty() || padDown
                "pointer" -> pointerDown
                "keyboard" -> keys.isNotEmpty()
                else -> padDown
            }
        }

    fun resetToggle() {
        toggled = false
    }

    private fun pressed(device: String) {
        lastPressDevice = device
        val lock = lockedDevice
        if (toggleMode && (lock == null || lock == device)) toggled = !toggled
    }

    fun install() {
        val w = js("window")
        w.addEventListener("pointerdown", { e: dynamic ->
            val x = (e.clientX as Number).toDouble()
            val y = (e.clientY as Number).toDouble()
            if (x < 90.0 && y < 90.0) {
                operatorArmed = true
                operatorTimer = js("setTimeout")({
                    if (operatorArmed) {
                        operatorArmed = false
                        onOperator()
                    }
                }, 2000)
                return@addEventListener
            }
            onGesture()
            if (!pointerDown) pressed("pointer")
            pointerDown = true
            e.preventDefault()
        }, js("({passive:false})"))
        val up = { _: dynamic ->
            pointerDown = false
            if (operatorArmed) {
                operatorArmed = false
                js("clearTimeout")(operatorTimer)
            }
        }
        w.addEventListener("pointerup", up)
        w.addEventListener("pointercancel", up)
        w.addEventListener("blur", { _: dynamic ->
            pointerDown = false
            keys.clear()
        })
        w.addEventListener("keydown", { e: dynamic ->
            val key = e.key as String
            if (e.ctrlKey == true && e.shiftKey == true && (key == "O" || key == "o")) {
                onOperator()
                e.preventDefault()
            } else if (!IGNORED.contains(key) && e.ctrlKey != true && e.metaKey != true && e.altKey != true) {
                onGesture()
                if (keys.isEmpty()) pressed("keyboard")
                keys.add(key)
                e.preventDefault()
            }
        }, js("({passive:false})"))
        w.addEventListener("keyup", { e: dynamic -> keys.remove(e.key as String) })
        w.addEventListener("contextmenu", { e: dynamic -> e.preventDefault() })
    }

    /** Polls the connected gamepads; call once per frame. */
    fun pollGamepad() {
        val pads = js("navigator.getGamepads ? navigator.getGamepads() : []")
        var any = false
        val n = (pads.length as Number).toInt()
        for (i in 0 until n) {
            val p = pads[i] ?: continue
            val bs = p.buttons
            val bn = (bs.length as Number).toInt()
            for (b in 0 until bn) if (bs[b].pressed == true) any = true
            if (any) break
        }
        if (any && !padDown) {
            onGesture()
            pressed("pad")
        }
        padDown = any
    }

    companion object {
        private val IGNORED =
            setOf("F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12", "Escape", "Tab", "Shift", "Control", "Alt", "Meta", "CapsLock")
    }
}
