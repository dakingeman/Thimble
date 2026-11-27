package io.github.dakingeman.browserlab

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R210: the start page is a web page, so the app's rulebook (Design.kt) can't reach it by itself. This keeps it honest:
 * every size in its styles is a named value at the top (:root), and each of those is a whole number of parts (4 px),
 * apart from the few the rulebook names itself.
 */
class StartPageRulebookTest {
    private val css = File("src/main/assets/start.html").readText().substringAfter("<style>").substringBefore("</style>")
        .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
    private val root = css.substringAfter(":root{").substringBefore("}")
    private val rest = css.replace(":root{$root}", "")

    @Test fun noNumbersOfItsOwnBelowTheNamedValues() {
        val stray = Regex("(?<![\\w-])\\d*\\.?\\d+(px|s|ms|em|rem)\\b").findAll(rest).map { it.value }.toList()
        assertTrue("start.html has sizes outside :root: $stray", stray.isEmpty())
    }

    @Test fun everyNamedSizeIsOnTheGrid() {
        // the ring (Design.Size.RING) and the private box's quiet edge (R134) are the two lines that are not whole parts
        val lines = setOf("--ring" to 3f, "--edge" to 1.5f)
        // text sizes come from the type scale, which has its own steps (12, 14, 16); their line heights are whole parts
        val type = setOf("--caption" to Design.Type.CAPTION, "--body" to Design.Type.BODY, "--title" to Design.Type.TITLE)
        val off = Regex("(--[a-z-]+):(\\d*\\.?\\d+)px").findAll(root).map { it.groupValues[1] to it.groupValues[2].toFloat() }
            .filter { (n, v) -> v % Design.PART != 0f && (n to v) !in lines && (n to v) !in type }.toList()
        assertTrue("start.html values off the 4 px grid: $off", off.isEmpty())
        assertTrue("the ring is the rulebook's ring", root.contains("--ring:${Design.Size.RING.toInt()}px"))
        assertTrue("the standard move is the rulebook's", Regex("--standard:(\\d*\\.\\d+)s").find(root)?.groupValues?.get(1)?.toFloat()?.let { Math.round(it * 1000).toLong() } == Design.Motion.STANDARD)
    }
}
