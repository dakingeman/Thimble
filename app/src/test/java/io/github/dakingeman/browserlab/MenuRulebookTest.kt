package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R218: the Y menu's frame is on the rulebook. One inset all round (MENU_INSET), the room for the tab rows worked out from
 * named parts (MENU_FIXED, no bare 165), the small chips built from Design's names. This fails if a hand-typed size creeps
 * back into the menu's frame, or the room for the rows stops adding up.
 */
class MenuRulebookTest {
    private val src = File("src/main/java/io/github/dakingeman/browserlab/MainActivity.kt").readText()
    private val build = src.substringAfter("private fun buildShelf()").substringBefore("private fun liftCover(")
    private val sections = src.substringAfter("the tab sections. Private first").substringBefore("R112: the row under the tabs holds")

    private fun handTyped(code: String) = Regex("\\((\\d+(?:\\.\\d+)?)f? \\* dp\\)").findAll(code).map { it.groupValues[1].toFloat() }.toSet()

    @Test fun theFrameHasNoNumbersOfItsOwn() {
        // left by name: 4 (a chip sits 4 inside the 48 address, corner 20 = 24 - 4), 8, 24 and 48 (on the scale), 40 (the chips'
        // row), 28 (the edge fade), 20 (the address words' inset, next on the list), 1, 2, 3, 11, 16, 20 in the section dot, the
        // picture's inset and the pick bar (their own rounds)
        val allowed = setOf(1f, 2f, 3f, 4f, 8f, 11f, 16f, 20f, 24f, 28f, 40f, 48f)
        val stray = (handTyped(build) + handTyped(sections)) - allowed
        assertTrue("the Y menu has sizes off the rulebook: $stray", stray.isEmpty())
        assertTrue("panel inset is one value all round", build.contains("setPadding(ins, ins, ins, ((MENU_INSET + SHELF_SINK) * dp).toInt())"))
        assertTrue("the room for the rows is worked out, not typed", src.contains("- (MENU_FIXED * dp).toInt()") && !src.contains("(165 * dp)"))
    }

    @Test fun theRoomForTheRowsAddsUp() {
        // on screen besides the grid: page kept in sight 32, inset 16, address row 48, gap 12, chips row 40, gap to the cards
        // 8 less the lift room 6 above them, the lift room under them taken back (-6), inset 16
        val fixed = 32f + 16f + Design.Size.CONTROL + Design.Space.M + 40f + (Design.Space.S - 6f) - 6f + 16f
        assertEquals(160f, fixed, 0f)
        val line = src.lines().first { it.contains("private const val MENU_FIXED") }
        assertTrue(line, line.contains("PAGE_PEEK + MENU_INSET + Design.Size.CONTROL + Design.Space.M + 40f + (Design.Space.S - LIFT_ROOM) - LIFT_ROOM + MENU_INSET"))
        assertTrue(src.contains("private const val PAGE_PEEK = Design.Space.XXL") && src.contains("private const val MENU_INSET = Design.Space.L") && src.contains("private const val LIFT_ROOM = 6f"))
    }

    @Test fun aCountSitsInsideItsChipLikeAPillInAPill() {
        // chip 40 high, corner 20; badge 24 high, 8 from the chip's top, bottom and end: corner 12 = 20 - 8
        val gap = (40f - 24f) / 2f
        assertEquals(Design.Space.S, gap, 0f)
        assertEquals(Design.Corner.pill(24f), Design.Corner.inner(20f, gap), 0f)
        assertTrue(sections.contains("setPadding((Design.Space.M * dp).toInt(), 0, (Design.Space.S * dp).toInt(), 0)"))
    }
}
