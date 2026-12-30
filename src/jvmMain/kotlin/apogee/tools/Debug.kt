package apogee.tools

import apogee.bots.Bot
import apogee.sim.World

fun main(args: Array<String>) {
    val seed = (args.getOrNull(0) ?: "1001").toInt()
    val until = (args.getOrNull(1) ?: "400").toInt()
    val w = World(seed)
    val bot = Bot(0, 1, 78)
    for (a in w.anchors.take(10)) println("anchor ${a.id} row=${a.row} x=${a.x.toInt()} y=${a.y.toInt()} orbit=${a.orbitRadius.toInt()}")
    while (!w.finished && w.tick < until) {
        val p = bot.decide(w)
        w.step(p)
        if (w.tick % 6 == 0 || w.events != 0) println("t=${w.tick} p=$p att=${w.attached} rope=${w.rope.toInt()} pos=(${w.px.toInt()},${w.py.toInt()}) v=(${w.vx.toInt()},${w.vy.toInt()}) max=${w.maxAlt.toInt()} ev=${w.events} stun=${w.stun}")
    }
}
