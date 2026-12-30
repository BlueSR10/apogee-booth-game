package apogee.web

/** Merges pointer, keyboard and gamepad into a single "button held" signal, plus a long-press hotspot for the operator panel. */
class Input(private val onGesture: () -> Unit, private val onOperator: () -> Unit) {
    private var pointerDown = false
    private val keys = HashSet<String>()
    private var padDown = false
    private var operatorTimer = 0
    private var operatorArmed = false

    val held: Boolean get() = pointerDown || keys.isNotEmpty() || padDown

    fun install() {
        val w = js("window")
        w.addEventListener("pointerdown", { e: dynamic ->
            val x = (e.clientX as Number).toDouble()
            val y = (e.clientY as Number).toDouble()
            if (x < 90.0 && y < 90.0) {
                operatorArmed = true
                operatorTimer = js("setTimeout")({
                    if (operatorArmed) {
                        operatorArmed = false; onOperator()
                    }
                }, 2000)
                return@addEventListener
            }
            onGesture()
            pointerDown = true
            e.preventDefault()
        }, js("({passive:false})"))
        val up = { e: dynamic ->
            pointerDown = false
            if (operatorArmed) {
                operatorArmed = false
                js("clearTimeout")(operatorTimer)
            }
        }
        w.addEventListener("pointerup", up)
        w.addEventListener("pointercancel", up)
        w.addEventListener("blur", { _: dynamic -> pointerDown = false; keys.clear() })
        w.addEventListener("keydown", { e: dynamic ->
            val key = e.key as String
            if (e.ctrlKey == true && e.shiftKey == true && (key == "O" || key == "o")) {
                onOperator()
                e.preventDefault()
            } else if (!IGNORED.contains(key) && e.ctrlKey != true && e.metaKey != true && e.altKey != true) {
                onGesture()
                keys.add(key)
                e.preventDefault()
            }
        }, js("({passive:false})"))
        w.addEventListener("keyup", { e: dynamic -> keys.remove(e.key as String) })
        w.addEventListener("contextmenu", { e: dynamic -> e.preventDefault() })
    }

    /** Polls the first connected gamepad; call once per frame. */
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
        if (any && !padDown) onGesture()
        padDown = any
    }

    companion object {
        private val IGNORED =
            setOf("F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12", "Escape", "Tab", "Shift", "Control", "Alt", "Meta", "CapsLock")
    }
}
