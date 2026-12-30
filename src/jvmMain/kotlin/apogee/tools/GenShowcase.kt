package apogee.tools

import apogee.bots.Bot
import apogee.booth.HouseRuns
import apogee.replay.Codec
import apogee.replay.Replay
import java.io.File

/**
 * Searches bot runs with human-like timing on one house course and writes the most watchable ones as JSON.
 * Usage: GenShowcaseKt <course index> <bot seeds> <jitter> <topK> <output.json> [variant]
 */
fun main(args: Array<String>) {
    val courseIdx = args[0].toInt()
    val tries = args[1].toInt()
    val jitter = args[2].toInt()
    val topK = args[3].toInt()
    val out = File(args[4])
    val variant = if (args.size > 5) args[5].toInt() else 0
    val seed = HouseRuns.ALL[courseIdx].seed

    class Cand(val botSeed: Int, val score: Int, val alt: Int, val layer: Int, val perfects: Int, val falls: Int, val combo: Int, val code: String)

    val found = ArrayList<Cand>()
    for (i in 1..tries) {
        val res = Bot.play(seed, Bot(jitter, topK, 900 + i), variant)
        val o = Replay.simulate(res.run)!!
        check(o.digest == res.world.digest)
        found.add(Cand(900 + i, o.score, o.maxAlt, res.world.layer, o.perfects, o.falls, res.world.maxCombo, Codec.encode(res.run, o.score, o.digest)))
        println("botSeed=${900 + i} score=${o.score} alt=${o.maxAlt} layer=${res.world.layer} perfects=${o.perfects} falls=${o.falls} bestCombo=${res.world.maxCombo}")
    }
    val ranked = found.sortedByDescending { it.perfects * 3 + it.layer * 20 + it.combo * 5 - it.falls * 4 }
    val sb = StringBuilder("[\n")
    for ((i, c) in ranked.take(5).withIndex()) {
        sb.append("  {\"course\": $courseIdx, \"seed\": $seed, \"botSeed\": ${c.botSeed}, \"score\": ${c.score}, \"alt\": ${c.alt}, \"layer\": ${c.layer}, \"perfects\": ${c.perfects}, \"falls\": ${c.falls}, \"bestCombo\": ${c.combo}, \"code\": \"${c.code}\"}")
        sb.append(if (i < 4) ",\n" else "\n")
    }
    sb.append("]\n")
    out.writeText(sb.toString())
    println("wrote ${out.path}")
}
