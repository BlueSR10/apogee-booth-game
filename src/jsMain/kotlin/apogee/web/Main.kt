package apogee.web

fun main() {
    val params = js("new URLSearchParams(window.location.search)")
    val canvas = js("document.getElementById('c')")
    val code = params.get("r") as String?
    val screen = params.get("screen") as String?
    when {
        code != null -> Viewer(canvas, code).start()
        screen == "board" -> Spectator(canvas).start()
        else -> {
            val game = Game(canvas)
            val operator = Operator(game)
            operator.install()
            game.start()
            val dbg = js("({})")
            dbg.force = { v: dynamic -> game.forceInput(if (v == null) null else (v == true)) }
            dbg.autoplay = { c: dynamic -> game.autoplay(c as String?) }
            dbg.houseCodes = { val a = js("[]"); for (h in apogee.booth.HouseRuns.ALL) a.push(h.code); a }
            dbg.verify = { c: dynamic -> game.verify(c as String) }
            dbg.setAscent = { m: Double -> game.setAscent(m) }
            dbg.board = { JSON.stringify(game.boardMessage()) }
            dbg.takeEvents = { game.takeEvents() }
            dbg.held = { game.input.held }
            dbg.prefill = { n: Int -> game.prefill(n) }
            dbg.setCourse = { i: Int -> game.setCourse(i) }
            dbg.operator = { operator.toggle() }
            dbg.state = { game.debugState() }
            dbg.fast = { n: Int -> game.fastForward(n) }
            dbg.capture = { n: Int, now: Double -> game.captureStep(n, now) }
            js("window").__apogee = dbg
            registerServiceWorker()
        }
    }
}

private fun registerServiceWorker() {
    val nav = js("navigator")
    val proto = js("window.location.protocol") as String
    if (nav.serviceWorker != undefined && (proto == "https:" || proto == "http:")) {
        nav.serviceWorker.register("sw.js").catch({ _: dynamic -> })
    }
}
