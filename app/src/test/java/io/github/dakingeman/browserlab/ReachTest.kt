package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * "Everything can be reached with the D-pad", measured on real pages.
 * The page files are what the app's own page reader returned for each site at the Odin's screen size.
 */
class ReachTest {
    private class Page(val w: Float, val h: Float, val boxes: List<Box>, val blocks: List<Int>)

    private fun load(name: String): Page {
        val text = javaClass.getResource("/pages/$name.json")!!.readText()
        val w = Regex("\"w\":([\\d.]+)").find(text)!!.groupValues[1].toFloat()
        val h = Regex("\"h\":([\\d.]+)").find(text)!!.groupValues[1].toFloat()
        val found = Regex("\\[(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+),[01],\\d,(\\d+)]").findAll(text).toList()
        val boxes = found.map { m -> Box(m.groupValues[1].toFloat(), m.groupValues[2].toFloat(), m.groupValues[3].toFloat(), m.groupValues[4].toFloat()) }
        return Page(w, h, boxes, found.map { it.groupValues[5].toInt() })
    }

    /** How many of the links on screen can be reached by pressing directions, starting from the middle. */
    private fun reach(p: Page): Pair<Int, Int> {
        val keep = p.boxes.indices.filter { val b = p.boxes[it]; b.r > 0f && b.l < p.w && b.b > 0f && b.t < p.h }
        val on = keep.map { p.boxes[it] }; val pieces = IntArray(keep.size) { p.blocks[keep[it]] }
        if (on.isEmpty()) return 0 to 0
        val start = Steering.nearest(on, p.w / 2f, p.h / 2f)
        val seen = HashSet<Int>(); val queue = ArrayDeque<Int>()
        seen.add(start); queue.add(start)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (d in Dir.values()) { val n = Steering.hop(on, on[cur], d, cur, pieces, pieces[cur]); if (n >= 0 && seen.add(n)) queue.add(n) }
        }
        return seen.size to on.size
    }

    @Test fun everyControlOnThePracticePageIsReachable() {
        val (got, all) = reach(load("home"))
        assertEquals("practice page: reachable controls", all, got)
    }

    @Test fun reportRealSites() {
        val out = StringBuilder()
        for (name in listOf("home", "wikipedia", "mariowiki", "reddit")) {
            val (got, all) = reach(load(name))
            out.append("$name: $got of $all on-screen controls reachable with the D-pad\n")
        }
        File("build").mkdirs(); File("build/reach.txt").writeText(out.toString())
    }
}
