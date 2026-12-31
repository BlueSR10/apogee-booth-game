package apogee.tools

import apogee.booth.HouseRuns
import apogee.sim.Course
import apogee.sim.Layers
import java.io.File

/** Counts, per atmosphere layer, how many satellites of the twelve shipped courses are on an orbit. Usage: OrbitShareKt <output file> */
fun main(args: Array<String>) {
    val total = IntArray(Layers.NAMES.size)
    val orbiting = IntArray(Layers.NAMES.size)
    for (h in HouseRuns.ALL) {
        for (a in Course.generate(h.seed)) {
            val layer = Layers.indexAt(a.cy)
            total[layer]++
            if (a.orbiting) orbiting[layer]++
        }
    }
    val sb = StringBuilder("Orbiting satellites per layer on the ${HouseRuns.ALL.size} shipped courses (the start anchor counts as a static satellite)\n")
    for (i in total.indices) {
        sb.append("%-13s %4d of %4d  %5.1f %%\n".format(Layers.NAMES[i], orbiting[i], total[i], 100.0 * orbiting[i] / total[i]))
    }
    File(args[0]).writeText(sb.toString())
    print(sb)
}
