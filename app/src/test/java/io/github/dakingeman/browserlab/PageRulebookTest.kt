package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R225: what you see on a page is on the rulebook: the pointer's hints, the scroll bar and its notes, "Still loading", the lab's
 * Tune panel (SteerOverlay), quick search, the find bar, the part bar (fix a part, snip) and Page tools. The pointer and frame
 * keep their tuned lines, named in SteerOverlay's companion. Also: the whole app uses the five text sizes and nothing else.
 */
class PageRulebookTest {
    private fun read(n: String) = File("src/main/java/io/github/dakingeman/browserlab/$n").readText()
    private val main = read("MainActivity.kt")
    private fun part(src: String, from: String, to: String) = src.substringAfter(from).substringBefore(to).also { assertTrue("part '$from' wasn't found", it.length in 200 until src.length) }
    private val parts by lazy { listOf(
        read("SteerOverlay.kt").substringAfter("private val dp ="),
        part(main, "private fun evenChip(", "/** Out of Page tools"),
        part(main, "private fun keycap(", "private fun openQuick("),
        part(main, "private fun buildFindBar(", "private fun findStep("),
        part(main, "private fun buildPartBar(", "private fun partCan("),
        part(main, "private fun holdPill(", "showLabel(if (n == 1) \"Snip removed\""),
        part(main, "private fun partLookBar()", "private fun partScopeSet("),
    ) }

    @Test fun thePageHasNoNumbersOfItsOwn() {
        val stray = parts.flatMap { Regex("\\b\\d+(?:\\.\\d+)?f? \\* (?:dp|sp)\\b|\\* dp\\.toInt\\(\\)").findAll(it).map { m -> m.value }.toList() }
        assertTrue("sizes off the rulebook: $stray", stray.isEmpty())
        val sizes = parts.flatMap { Regex("text\\([^()]*, (\\d+)f, |textSize = \\d+|font\\(\\d+|write\\([^)]*, \\d+f,").findAll(it).map { m -> m.value }.toList() }
        assertTrue("text sizes off the type scale: $sizes", sizes.isEmpty())
        val bare = parts.flatMap { Regex("lp\\([^()]*?, (\\d+)f\\)|lp\\([^()]*?, (\\d+)f, ").findAll(it).map { m -> m.value }.filter { v -> !v.contains(" 0f") }.toList() }
        assertTrue("hand-typed gaps: $bare", bare.isEmpty())
        val colours = parts.flatMap { Regex("0x[0-9A-Fa-f]{8}").findAll(it).map { m -> m.value }.toList() }
        assertTrue("colours typed in: $colours", colours.isEmpty())
    }

    @Test fun everyTextSizeIsOneOfTheFive() {
        val dir = File("src/main/java/io/github/dakingeman/browserlab")
        val scale = setOf(12f, 14f, 16f, 20f, 24f)
        val off = dir.listFiles()!!.filter { it.name.endsWith(".kt") && it.name != "Badges.kt" }.flatMap { f ->
            Regex("textSize\\s*=\\s*(\\d+(?:\\.\\d+)?)f\\b|\\btext\\([^,\\n]*,\\s*(\\d+(?:\\.\\d+)?)f|(\\d{2}(?:\\.\\d+)?)f\\s*\\*\\s*(?:sp|resources\\.displayMetrics\\.scaledDensity)\\b|font\\((\\d+(?:\\.\\d+)?)f|widthOf\\([^,]*, (\\d+(?:\\.\\d+)?)f")
                .findAll(f.readText()).mapNotNull { m -> m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toFloat()?.takeIf { it !in scale }?.let { "${f.name}: ${m.value}" } }.toList() }
        assertTrue("text sizes off the five: $off", off.isEmpty())
    }

    @Test fun theBarsShareTheirShapes() {
        // the part bar is the note card's twin; the find bar and quick search are pills of their own height, with the chosen ring
        assertTrue(main.contains("cornerRadius = NOTE_CORNER * dp; setStroke((Design.Size.EDGE * dp).toInt().coerceAtLeast(1), Design.Veil.RIM)"))
        assertTrue(main.contains("cornerRadius = Design.Corner.pill(Design.Size.ROW) * dp; setStroke((Look.RING * dp).toInt(), Look.PINE)"))
        assertTrue(main.contains("cornerRadius = Design.Corner.pill(QUICK_H) * dp; setStroke((Look.RING * dp).toInt(), Look.PINE)"))
        // the looks: 36 pills 4 inside a 44 pill
        assertEquals(44f, Design.Size.TILE + 2 * Design.Space.XS, 0f)
        // the scroll bar's mark lane ends 4 left of the widest bar
        assertEquals(10f, SteerOverlay.RAIL_W + SteerOverlay.RAIL_HOT + Design.Space.XS, 0f)
    }
}
