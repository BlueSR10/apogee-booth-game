package apogee.tools

import apogee.booth.HouseRuns
import apogee.replay.Codec
import apogee.replay.Replay
import apogee.replay.Run
import apogee.sim.K

/** Prints a replay code of the first house course that lasts twice as long as a real round (used to test that the board refuses it). */
fun main() {
    val house = Codec.decode(HouseRuns.ALL[0].code)!!.run
    val long = Run(house.rules, house.seed, K.ROUND_TICKS * 2, house.edges, house.variant)
    val o = Replay.simulate(long)!!
    println(Codec.encode(long, o.score, o.digest))
}
