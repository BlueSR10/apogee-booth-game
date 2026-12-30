package apogee.tools

import apogee.bots.Bot
import apogee.replay.Replay

/** Plays many rounds with bots of different skill and prints score distributions (used to tune difficulty). */
fun main(args: Array<String>) {
    val seeds = (args.getOrNull(0) ?: "3").toInt()
    val only = args.getOrNull(1)?.split(",")
    val levels = listOf(
        Triple("pro", 0, 1),
        Triple("good", 3, 2),
        Triple("average", 6, 4),
        Triple("novice", 12, 8),
    )
    for ((name, jitter, topK) in levels) {
        if (only != null && name !in only) continue
        val scores = ArrayList<Int>()
        val layers = ArrayList<Int>()
        var limit = 0
        for (s in 1..seeds) {
            val t0 = System.nanoTime()
            val res = Bot.play(1000 + s, Bot(jitter, topK, 77 + s, reaction = if (name == "novice") 6 else 0))
            val replay = Replay.simulate(res.run)!!
            check(replay.digest == res.world.digest) { "replay mismatch" }
            scores.add(res.world.score)
            layers.add(res.world.layer)
            if (res.world.reachedLimit) limit++
            println("  $name seed=${1000 + s} score=${res.world.score} alt=${res.world.maxAlt.toInt()} layer=${res.world.layer} catches=${res.world.catches} perfects=${res.world.perfects} falls=${res.world.falls} edges=${res.run.edges.size} end=${res.world.tick} (${(System.nanoTime() - t0) / 1_000_000} ms)")
        }
        scores.sort()
        println("$name: median=${scores[scores.size / 2]} min=${scores.first()} max=${scores.last()} limit=$limit/$seeds")
    }
}
