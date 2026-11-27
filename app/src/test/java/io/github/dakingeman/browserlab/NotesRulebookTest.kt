package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R224: notes, the hold-A menus (the link menu too) and the button hints (the strip and the every-button sheet) are on the
 * rulebook. Every size is a Design name or one of the named sizes (NOTE_*, POP_*, LINK_*, PromptBar.HEIGHT, ButtonMap's
 * ROW_ONE and MOST_W); the words use the type scale; the curves nest. This fails if a hand-typed size comes back.
 */
class NotesRulebookTest {
    private fun read(n: String) = File("src/main/java/io/github/dakingeman/browserlab/$n").readText()
    private val main = read("MainActivity.kt")
    private val prompts = read("Prompts.kt")
    private fun part(src: String, from: String, to: String) = src.substringAfter(from).substringBefore(to)
    private val parts = listOf(
        part(main, "private val noteTileBg", "private val noteBg by lazy"),
        part(main, "private fun showNote() {", "// ---------------------------------------------------------------- History"),
        part(main, "private fun popOpen(", "/** [back]: the choice goes back"),
        part(main, "private fun linkMenuOpen(", "/** R160-F: where a short link really goes"),
        part(prompts, "class PromptBar(", "/**\n * R117"),
        part(prompts, "class ButtonMap(", "\u0000"),
        read("NoteIcon.kt"),
    )

    @Test fun theyHaveNoNumbersOfTheirOwn() {
        parts.forEach { assertTrue("a part wasn't found", it.length > 200) }
        val stray = parts.flatMap { Regex("\\b\\d+(?:\\.\\d+)?f? \\* (?:dp|sp)\\b|\\* dp\\.toInt\\(\\)").findAll(it).map { m -> m.value }.toList() }
        assertTrue("sizes off the rulebook: $stray", stray.isEmpty())
        val sizes = parts.flatMap { Regex("text\\([^()]*, (\\d+)f, |textSize = \\d+|font\\(\\d+").findAll(it).map { m -> m.value }.toList() }
        assertTrue("text sizes off the type scale: $sizes", sizes.isEmpty())
        val bare = parts.flatMap { Regex("lp\\([^()]*?, (\\d+)f\\)|lp\\([^()]*?, (\\d+)f, ").findAll(it).map { m -> m.value }.filter { v -> !v.contains(" 0f") }.toList() }
        assertTrue("hand-typed gaps: $bare", bare.isEmpty())
        val colours = parts.flatMap { Regex("0x[0-9A-Fa-f]{8}").findAll(it).map { m -> m.value }.toList() }
        assertTrue("colours typed in: $colours", colours.isEmpty())
    }

    @Test fun theCurvesNest() {
        // a note: card 24, 16 inside it, its tile 8; a 40 tile with its 16s is the card's 72
        assertEquals(Design.Corner.S, Design.Corner.inner(Design.Corner.XL, Design.Space.L), 0f)
        assertEquals(72f, 40f + 2 * Design.Space.L, 0f)
        // a menu: frame 16, 4 inside it, rows and the link check card 12
        assertEquals(Design.Corner.M, Design.Corner.inner(Design.Corner.L, Design.Space.XS), 0f)
        assertTrue(main.contains("Look.row(dp, Design.Corner.inner(Design.Corner.L, POP_IN))"))
        assertTrue(main.contains("cornerRadius = Design.Corner.inner(Design.Corner.L, POP_IN) * dp"))
    }

    @Test fun theStripIsABadgeAndItsRoom() {
        assertEquals(40f, PromptBar.HEIGHT, 0f)
        assertTrue(main.contains("LinearLayout.LayoutParams(MATCH_PARENT, (PromptBar.HEIGHT * dp).toInt())"))
        // the sheet keeps above the strip and its rows are never smaller than a tile
        assertTrue(prompts.contains("val room = height - PromptBar.HEIGHT * dp - Design.Space.XL * dp"))
        assertTrue(prompts.contains(".coerceAtLeast(Design.Size.TILE * dp)"))
    }
}
