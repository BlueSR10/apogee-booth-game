package apogee.web

import apogee.booth.HouseRuns
import apogee.sim.K

/** Staff-only control panel. Open with a 2 s press on the top-left corner or Ctrl+Shift+O. */
class Operator(private val game: Game) {
    private val doc = js("document")
    private var root: dynamic = null
    private var confirmClear = false

    fun install() {
        game.operatorToggle = { toggle() }
    }

    fun toggle() {
        if (root != null) {
            close()
            return
        }
        val pin = game.settings.pin
        if (pin.isNotEmpty()) {
            val answer = js("window.prompt('Operator PIN')") as String?
            if (answer != pin) {
                game.store.operatorDenied++
                game.save()
                return
            }
        }
        open()
    }

    private fun close() {
        root.remove()
        root = null
        confirmClear = false
        game.save()
    }

    private fun open() {
        val el = doc.createElement("div")
        el.id = "op"
        doc.body.appendChild(el)
        root = el
        render()
    }

    private fun render() {
        val s = game.settings
        val st = game.store
        val avg = if (st.cycles > 0) st.cycleSecondsTotal / st.cycles else 0L
        val ft = game.frameStats()
        val courses = StringBuilder()
        courses.append("<option value='-1'${if (s.courseMode < 0) " selected" else ""}>Auto (course of the day)</option>")
        for (i in HouseRuns.ALL.indices) courses.append(
            "<option value='$i'${if (s.courseMode == i) " selected" else ""}>Course ${i + 1}${
                if (st.houseOverrides.containsKey(
                        i
                    )
                ) " (custom house ghost)" else ""
            }</option>"
        )
        root.innerHTML = """
<div class="opbox">
 <h2>APOGEE operator panel</h2>
 <div class="grid">
  <label>Volume <input id="op-vol" type="range" min="0" max="100" value="${(s.volume * 100).toInt()}"></label>
  <label><input id="op-music" type="checkbox" ${if (s.music) "checked" else ""}> Ambient music</label>
  <label><input id="op-reduce" type="checkbox" ${if (s.reduceMotion) "checked" else ""}> Reduce motion</label>
  <label><input id="op-safe" type="checkbox" ${if (s.safePalette) "checked" else ""}> Color-blind safe palette</label>
  <label>Course <select id="op-course">$courses</select></label>
  <label>Booth ascent goal (m) <input id="op-goal" type="number" min="1000" step="1000" value="${s.goal}"></label>
  <label><input id="op-single" type="checkbox" ${if (s.singleDevice) "checked" else ""}> One input device per round</label>
  <label><input id="op-toggle" type="checkbox" ${if (s.toggleInput) "checked" else ""}> Toggle input (press to grab, press again to release)</label>
  <label>Operator PIN (empty = none) <input id="op-pin" type="password" maxlength="12"></label>
  <label>Public URL for result QR <input id="op-url" type="text" placeholder="https://..."></label>
 </div>
 <div class="row">
  <button id="op-full">Fullscreen</button>
  <button id="op-reset">Hard reset to attract</button>
  <button id="op-house" class="${if (game.recordHouseNext) "on" else ""}">${if (game.recordHouseNext) "House ghost: next round will be saved" else "Save next round as house ghost"}</button>
  <button id="op-clear">${if (confirmClear) "Press again to clear the board" else "Clear board"}</button>
  <button id="op-export">Export JSON</button>
  <label class="file">Import JSON <input id="op-import" type="file" accept="application/json"></label>
  <button id="op-close">Close</button>
 </div>
 <div class="stats">
  <div><b>${st.rounds}</b> rounds</div>
  <div><b>${st.aborted}</b> walk-aways</div>
  <div><b>$avg s</b> avg cycle, max <b>${st.cycleMax} s</b> (limit 120 s)</div>
  <div><b>${st.entries.size}</b> board entries, <b>${game.pendingChecks}</b> awaiting replay check, <b>${st.rejected}</b> rejected</div>
  <div><b>${if (ft[1] > 0.0) "${ft[1].toInt()} ms" else "-"}</b> frame p99 (median ${
            if (ft[1] > 0.0) ft[0].toInt().toString() else "-"
        }, max ${if (ft[1] > 0.0) ft[2].toInt().toString() else "-"})</div>
  <div><b>${st.operatorDenied}</b> denied panel attempts</div>
  <div><b>${st.ascent}</b> m booth ascent</div>
  <div><b>${if (game.framesMeasured) game.fpsNow().toInt().toString() else "-"}</b> fps (min ${
            if (game.framesMeasured) game.fpsMin.toInt().toString() else "-"
        })</div>
  <div><b>${game.courseName()}</b> rules v${K.RULES_VERSION}</div>
 </div>
 ${if (game.localOnly && s.publicUrl.isBlank()) "<p class=\"hint\">This page runs from a file or localhost, so phones could not open its address. Result QR codes point to $DEFAULT_PUBLIC_URL until a public URL is set above.</p>" else ""}
 <p class="hint">Spectator screen: open this address with <code>?screen=board</code> on a second display. Reset gesture: press and hold the top-left corner for 2 seconds.</p>
</div>"""
        doc.getElementById("op-url").value = s.publicUrl
        doc.getElementById("op-pin").value = s.pin
        bind()
    }

    private fun bind() {
        val s = game.settings
        fun el(id: String): dynamic = doc.getElementById(id)
        el("op-vol").addEventListener(
            "input",
            { _: dynamic -> s.volume = (el("op-vol").value.unsafeCast<String>().toDouble()) / 100.0; game.audio.volume = s.volume })
        el("op-music").addEventListener("change", { _: dynamic -> s.music = el("op-music").checked == true; game.audio.music = s.music })
        el("op-reduce").addEventListener("change", { _: dynamic -> s.reduceMotion = el("op-reduce").checked == true })
        el("op-safe").addEventListener("change", { _: dynamic -> s.safePalette = el("op-safe").checked == true })
        el("op-course").addEventListener("change", { _: dynamic -> s.courseMode = el("op-course").value.unsafeCast<String>().toInt() })
        el("op-goal").addEventListener("change", { _: dynamic ->
            val v = el("op-goal").value.unsafeCast<String>().toLongOrNull()
            if (v != null && v >= 1000L) s.goal = v
        })
        el("op-single").addEventListener("change", { _: dynamic -> s.singleDevice = el("op-single").checked == true })
        el("op-toggle").addEventListener("change", { _: dynamic -> s.toggleInput = el("op-toggle").checked == true; game.input.toggleMode = s.toggleInput })
        el("op-pin").addEventListener("change", { _: dynamic -> s.pin = (el("op-pin").value as String).trim() })
        el("op-url").addEventListener("change", { _: dynamic -> s.publicUrl = (el("op-url").value as String).trim() })
        el("op-full").addEventListener("click", { _: dynamic -> doc.documentElement.requestFullscreen() })
        el("op-reset").addEventListener("click", { _: dynamic -> game.hardResetNow() })
        el("op-house").addEventListener("click", { _: dynamic -> game.recordHouseNext = !game.recordHouseNext; render() })
        el("op-clear").addEventListener("click", { _: dynamic ->
            if (confirmClear) {
                game.clearBoard(); confirmClear = false
            } else confirmClear = true
            render()
        })
        el("op-export").addEventListener("click", { _: dynamic -> download("apogee-booth-export.json", Persist.exportJson(game.store)) })
        el("op-import").addEventListener("change", { _: dynamic ->
            val f = el("op-import").files[0]
            if (f != null) {
                val reader = js("new FileReader()")
                reader.onload = { _: dynamic ->
                    val data = Persist.importJson(reader.result as String)
                    if (data != null) {
                        game.store.entries.clear(); game.store.entries.addAll(data.entries)
                        game.store.ascent = data.ascent.coerceIn(0L, 10L * game.settings.goal); game.store.rounds = data.rounds
                        game.store.houseOverrides.clear(); game.store.houseOverrides.putAll(data.houseOverrides)
                        game.revalidate()
                        game.save()
                        render()
                    }
                }
                reader.readAsText(f)
            }
        })
        el("op-close").addEventListener("click", { _: dynamic -> close() })
    }

    private fun download(name: String, text: String) {
        val blob = js("new Blob([text], {type: 'application/json'})")
        val url = js("URL").createObjectURL(blob)
        val a = doc.createElement("a")
        a.href = url
        a.download = name
        a.click()
        js("URL").revokeObjectURL(url)
    }
}
