package io.github.dakingeman.browserlab

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R210: counts the design numbers that are typed into the code by hand (the same count as tools/design_audit.py) and
 * fails when any count goes up. As screens move onto [Design], lower the limits here; never raise them.
 */
class DesignAuditTest {
    private val skip = setOf("Tune.kt", "Logo.kt", "SvgPath.kt", "Badges.kt", "Design.kt")
    private val src: Map<String, String> by lazy {
        val dir = listOf("src/main/java/io/github/dakingeman/browserlab", "app/src/main/java/io/github/dakingeman/browserlab").map { File(it) }.first { it.isDirectory }
        dir.listFiles()!!.filter { it.name.endsWith(".kt") && it.name !in skip }.associate { it.name to it.readText() }
    }
    private fun values(vararg patterns: String): Set<Float> = src.values.flatMap { s -> patterns.flatMap { p -> Regex(p).findAll(s).mapNotNull { it.groupValues[1].toFloatOrNull() }.toList() } }.toSet()

    @Test fun theHandTypedNumbersOnlyGoDown() {
        val corners = values("""cornerRadius\s*=\s*(\d+(?:\.\d+)?)f?\s*\*\s*dp""", """drawRoundRect\([^;]*?,\s*(\d+(?:\.\d+)?)f\s*\*\s*dp,\s*\d""", """rad\s*=\s*(\d+(?:\.\d+)?)f\s*\*\s*dp""", """radius\s*=\s*(\d+(?:\.\d+)?)f?\s*\*\s*dp""")
        val text = values("""textSize\s*=\s*(\d+(?:\.\d+)?)f\b""", """\btext\([^,\n]*,\s*(\d+(?:\.\d+)?)f""", """(\d{2}(?:\.\d+)?)f\s*\*\s*sp\b""", """(\d{2}(?:\.\d+)?)f\s*\*\s*resources\.displayMetrics\.scaledDensity""")
        val timings = values("""setDuration\((\d+)L?\)""", """duration\s*=\s*(\d+)L?\b""")
        val named = Regex("0x([0-9A-Fa-f]{8})").findAll(src.getValue("MenuLook.kt")).map { it.groupValues[1].uppercase() }.toSet()
        val byHand = src.values.flatMap { Regex("""0x([0-9A-Fa-f]{8})\b""").findAll(it).map { m -> m.groupValues[1].uppercase() }.toList() }.toSet() - named
        println("DESIGN-AUDIT corners ${corners.size} · text sizes ${text.size} · timings ${timings.size} · colours by hand ${byHand.size}")
        // baseline, lab 318 (R209): 19, 8, 12, 25. Lab 324 (R215, the tab pill): 18, 8, 12, 24. Lab 332 (R224, notes, menus, hints): 13, 7, 12, 17. Lab 333 (R225, the page, quick search, the part bar, five text sizes): 0, 0, 12, 10. Lab 334 (R226, the rest, the three timings): 0, 0, 0, 0
        assertTrue("more different corner roundings than before: ${corners.sorted()}", corners.size <= 0)
        assertTrue("more different text sizes than before: ${text.sorted()}", text.size <= 0)
        assertTrue("more different timings than before: ${timings.sorted()}", timings.size <= 0)
        assertTrue("more hand-typed colours than before: $byHand", byHand.size <= 0)
    }
}
