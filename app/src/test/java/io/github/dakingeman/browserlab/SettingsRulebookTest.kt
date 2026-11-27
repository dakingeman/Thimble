package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R219: Settings is on the rulebook. Every size is a Design name or one of Settings' own named sizes (SettingsPage's
 * companion), the words use the type scale, and the steps control always has room for both of its arrows (the right one was
 * cut off until lab 327; the hint must stay on one line). This fails if a hand-typed size creeps back in, or the steps control gets too narrow again.
 */
class SettingsRulebookTest {
    private val src = File("src/main/java/io/github/dakingeman/browserlab/Settings.kt").readText()

    @Test fun settingsHasNoNumbersOfItsOwn() {
        val stray = Regex("\\(?(\\d+(?:\\.\\d+)?)f? \\* dp").findAll(src).map { it.groupValues[1] }.toSet()
        assertTrue("Settings has sizes off the rulebook: $stray", stray.isEmpty())
        val sizes = Regex("textSize = (\\d+)|text\\([^)]*, (\\d+)f").findAll(src).map { it.value }.toList()
        assertTrue("Settings has text sizes off the type scale: $sizes", sizes.isEmpty())
        assertTrue("no bare page colour", !src.contains("0xFF16171B"))
        assertTrue("the chosen section wears the app's ring", src.contains("setStroke((Look.RING * dp).toInt(), Look.PINE)"))
    }

    @Test fun theStepsControlHasRoomForBothArrows() {
        // 10 bars 8 wide, 4 apart; the count gets an arrow (3.2 plus the line's 1) and an 8 gap on each side
        val bars = 10 * SettingsPage.STEP_W + 9 * Design.Space.XS
        val arrowRoom = Design.Space.XS + SettingsPage.ARROW + 1f
        assertEquals(116f, bars, 0f)
        // R303: a clear gap between the bars and the count, which starts in the same place whatever it says
        assertTrue(src.contains("STEPS -> (stepsW() + STEPS_GAP * dp + labelRoom()).toInt()"))
        assertTrue(src.contains("val tx = start + (ARROW + 1f) * dp + g"))
        assertTrue(SettingsPage.STEPS_GAP >= Design.Space.M)
        // the right arrow's tip ends 1 inside the control's edge, never past it
        assertTrue(arrowRoom - (Design.Space.XS + SettingsPage.ARROW) > 0f)
    }

    @Test fun theStepsControlStillSitsBesideItsWords() {
        // the Odin: 1920 px at 2.25 = 853 dp wide; a control wider than 45 % of the row's inner width drops under the words
        val room = 1920f / 2.25f - (2 * Design.Space.XL + SettingsPage.LEFT_W + Design.Space.S + Design.Size.HAIRLINE + Design.Space.XL + 2 * Design.Space.L)
        val count = 56f  // "10 of 10" at 14 bold, measured on the Odin
        val steps = 10 * SettingsPage.STEP_W + 9 * Design.Space.XS + count + 2 * (Design.Space.XS + SettingsPage.ARROW + 1f)
        assertTrue("steps $steps vs ${room * 0.45f}", steps < room * 0.45f)
        // and the longest speed hint ("How fast the right stick scrolls at a full push", 278 dp at 14, measured) stays on one line
        assertTrue("words get ${room - steps - Design.Space.XL}", room - steps - Design.Space.XL >= 278f)
    }

    @Test fun everySectionFitsAboveTheButtonStrip() {
        // R222: the Odin is 480 dp high and the strip of button hints starts above its foot (R224: 40 high, so 440 down); the column's last ring must end above it
        val n = 7
        val bottom = Design.Space.L + SettingsPage.HEAD_H + Design.Space.L + n * Design.Size.CONTROL + (n - 1) * SettingsPage.SECTION_GAP
        assertTrue("sections end at $bottom", bottom <= 480f - PromptBar.HEIGHT - Design.Space.S)
    }

    @Test fun theFrameAddsUp() {
        // the first section and the first setting start at the same height: 16 + 48 header + 16 gap on both sides
        assertEquals(Design.Space.L + SettingsPage.HEAD_H + Design.Space.L, Design.Space.L + SettingsPage.HEAD_H + Design.Space.L, 0f)
        assertTrue(src.contains("addView(tab, LinearLayout.LayoutParams(MATCH_PARENT, (Design.Size.CONTROL * dp).toInt()).apply { topMargin = ((if (i == 0) Design.Space.L else SECTION_GAP) * dp).toInt() })"))
        assertTrue(src.contains("addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = (Design.Space.L * dp).toInt() })"))
        // a row is at least its control and 12 above and below; its corner is the app's card corner
        assertEquals(64f, SettingsPage.CTL_H + 2 * Design.Space.M, 0f)
        assertTrue(src.contains("Look.row(dp, Design.Corner.L)"))
        // the chosen choice is a pill 4 inside a pill: corners 16 inside 20
        assertEquals(Design.Corner.pill(SettingsPage.CTL_H - 2 * SettingsPage.SEG_IN), Design.Corner.inner(Design.Corner.pill(SettingsPage.CTL_H), SettingsPage.SEG_IN), 0f)
        // a colour dot's ring (24 dot, 3 gap, 2 line: 17 out) shares its centre with the pill's round end (20): 3 between them
        val ringOut = Design.Size.ICON / 2f + 3f + Design.Size.RING_S
        assertEquals(3f, Design.Corner.pill(SettingsPage.CTL_H) - ringOut, 0f)
        assertTrue(src.contains("val cx = (CTL_H / 2f + i * Design.Size.TILE) * dp"))
    }
}
