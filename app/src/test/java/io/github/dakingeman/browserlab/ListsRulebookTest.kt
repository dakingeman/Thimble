package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R220: History, Downloads and the picking bar they share with the menu are on the rulebook. Every size is a Design name or
 * one of the named list sizes (PAGE_HEAD, PICK_IN, SHEET_IN, ROW_CORNER, ROW_GAP, LIST_IN, SLOT_W, ICON_BOX, FOLD_BTN, TIME_W,
 * DL_TILE, HIST_LEFT_W); the words use the type scale; the curves nest. This fails if a hand-typed size comes back.
 */
class ListsRulebookTest {
    private val src = File("src/main/java/io/github/dakingeman/browserlab/MainActivity.kt").readText()
    private fun part(from: String, to: String) = src.substringAfter(from).substringBefore(to)
    private val parts = listOf(
        part("private fun pickBar(", "private fun text("),
        part("private fun buildHistory(", "// ---------------------------------------------------------------- R147"),
        part("private fun buildDownloads(", "private fun dlShown()"),
        part("private fun dlPaintFilters()", "/** A file host shown"),
        part("private fun dlEntry(", "/** Four times a second"),
        part("private fun sheet()", "private fun pathOf("),
        part("private fun histEntry(", "private fun openHistory()"),
    )

    @Test fun theListsHaveNoNumbersOfTheirOwn() {
        parts.forEach { assertTrue("a part wasn't found", it.length > 200) }
        val stray = parts.flatMap { Regex("\\((\\d+(?:\\.\\d+)?)f? \\* dp\\)").findAll(it).map { m -> m.value }.toList() }
        assertTrue("History or Downloads has sizes off the rulebook: $stray", stray.isEmpty())
        val sizes = parts.flatMap { Regex("text\\([^()]*, (\\d+)f, Look|textSize = \\d+").findAll(it).map { m -> m.value }.toList() }
        assertTrue("History or Downloads has text sizes off the type scale: $sizes", sizes.isEmpty())
        val bare = parts.flatMap { Regex("lp\\([^()]*?, (\\d+)f\\)|lp\\([^()]*?, (\\d+)f, ").findAll(it).map { m -> m.value }.filter { v -> !v.contains(" 0f") }.toList() }
        assertTrue("History or Downloads has hand-typed gaps: $bare", bare.isEmpty())
        assertTrue("no colours typed in", parts.none { it.contains("0xFF243833") || it.contains("0x14FFFFFF") || it.contains("0x40FFFFFF") })
    }

    @Test fun thePickingBarIsAPillWithPillsInside() {
        // 48 in the pages, 40 in the menu: the buttons are 4 inside, so their corner is the bar's less 4 at both heights
        for (h in listOf(Design.Size.CONTROL, 40f)) {
            val inner = h - 2 * Design.Space.XS
            assertEquals(Design.Corner.pill(inner), Design.Corner.inner(Design.Corner.pill(h), Design.Space.XS), 0f)
        }
        assertTrue(src.contains("cornerRadius = Design.Corner.pill(high) * dp; setStroke((Look.RING * dp).toInt(), Look.PINE)"))
        assertTrue(src.contains("Look.box(dp, Design.Corner.inner(Design.Corner.pill(high), PICK_IN), 0)"))
    }

    @Test fun rowsNestInTheirSheet() {
        // sheet corner 16, padding 4 → row corner 12; words above a list start where the rows' contents start (4 + 12)
        assertEquals(Design.Corner.M, Design.Corner.inner(Design.Corner.L, Design.Space.XS), 0f)
        assertTrue(src.contains("private const val LIST_IN = SHEET_IN + Design.Space.M"))
        // a download row: the 48 tile with 8 above and below; a history row at least a row high
        assertTrue(src.contains("minimumHeight = ((DL_TILE + 2 * Design.Space.S) * dp).toInt()"))
        assertTrue(src.contains("minimumHeight = (Design.Size.ROW * dp).toInt()"))
        // the folder line sits under the middle of the icon box and the indent stays one box
        assertEquals(Design.Size.ICON + 2 * Design.Space.XS, 2 * ((Design.Size.ICON + 2 * Design.Space.XS - Design.Size.RING_S) / 2f) + Design.Size.RING_S, 0f)
    }

    @Test fun theFiltersLookLikeSettingsSections() {
        val f = parts[3]
        assertTrue(f.contains("setColor(Look.LIT); cornerRadius = Design.Corner.M * dp; setStroke((Look.RING * dp).toInt(), Look.PINE)"))
        assertTrue(f.contains("(Design.Size.CONTROL * dp).toInt()"))
        assertTrue(src.contains("LinearLayout.LayoutParams((SettingsPage.LEFT_W * dp).toInt(), MATCH_PARENT)"))
    }
}
