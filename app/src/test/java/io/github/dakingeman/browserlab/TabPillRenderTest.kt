package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.io.FileOutputStream
import java.time.Duration
import kotlin.math.abs

/**
 * R195 (Emre: "the first and last tab in the pill seem to get cut off a bit with their highlights… we should ensure that
 * errors like this never happen"). The tab pill is drawn by the app's own code at the Odin's real screen, with the tab
 * you're on in every place it can be (first, in the middle, last; few tabs and many; private; picked up), and the ring
 * around it is measured from the picture: the same size everywhere, square, and its line the same thickness on all four
 * sides. A ring that is cut off anywhere is narrower or thinner on that side, and this fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w835dp-h469dp-land-368dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TabPillRenderTest {
    private val dir = File(System.getProperty("lab.shots") ?: "shots")
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val dp get() = app.resources.displayMetrics.density

    private fun tabs(n: Int) = List(n) { TabPill.Tab("site$it.example", "Page number ${it + 1}") }

    private fun draw(p: TabPill, after: Long = 400L): Bitmap {
        ShadowSystemClock.advanceBy(Duration.ofMillis(after))
        p.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        p.layout(0, 0, p.measuredWidth, p.measuredHeight)
        val bmp = Bitmap.createBitmap(p.measuredWidth, p.measuredHeight, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(0xFF0B0C0E.toInt()); p.draw(c)
        return bmp
    }

    private fun near(px: Int, colour: Int): Boolean {
        fun ch(v: Int, s: Int) = (v shr s) and 0xFF
        return abs(ch(px, 16) - ch(colour, 16)) < 28 && abs(ch(px, 8) - ch(colour, 8)) < 28 && abs(ch(px, 0) - ch(colour, 0)) < 28
    }

    /** The ring measured from the picture: its box, and how thick its line is on each side (through the middle). */
    class Ring(val l: Int, val t: Int, val r: Int, val b: Int, val left: Int, val right: Int, val top: Int, val bottom: Int) {
        val w get() = r - l + 1; val h get() = b - t + 1
        override fun toString() = "box ${w}x$h at $l,$t  line: left $left right $right top $top bottom $bottom"
    }

    private fun ring(bmp: Bitmap, colour: Int): Ring? {
        // only where the icons are: above the dots (the dash under the row is the same colour) and left of the words
        val band = (50f * dp).toInt().coerceAtMost(bmp.height); val wide = ((18f + 7 * 36f + 8f) * dp).toInt().coerceAtMost(bmp.width)
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in 0 until band) for (x in 0 until wide) if (near(bmp.getPixel(x, y), colour)) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y }
        if (r < 0) return null
        val my = (t + b) / 2; val mx = (l + r) / 2
        var left = 0; while (l + left <= r && near(bmp.getPixel(l + left, my), colour)) left++
        var right = 0; while (r - right >= l && near(bmp.getPixel(r - right, my), colour)) right++
        var top = 0; while (t + top <= b && near(bmp.getPixel(mx, t + top), colour)) top++
        var bottom = 0; while (b - bottom >= t && near(bmp.getPixel(mx, b - bottom), colour)) bottom++
        return Ring(l, t, r, b, left, right, top, bottom)
    }

    private fun save(bmp: Bitmap, name: String) { dir.mkdirs(); FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    private fun whole(what: String, g: Ring?, like: Ring?) {
        assertTrue("$what: no ring found", g != null); g!!
        assertTrue("$what: the ring is not square ($g)", abs(g.w - g.h) <= 1)
        val sides = listOf(g.left, g.right, g.top, g.bottom)
        assertTrue("$what: the ring's line is cut on one side ($g)", sides.max() - sides.min() <= 1 && sides.min() >= 3)
        if (like != null) assertTrue("$what: the ring is a different size from the one in the middle ($g, middle $like)", abs(g.w - like.w) <= 1 && abs(g.h - like.h) <= 1)
        // the ring's box is the 36 dp slot it sits in (the picture loses up to a pixel of soft edge on each side)
        assertTrue("$what: the ring is not 36 dp ($g)", abs(g.w - 36f * dp) <= 3f)
    }

    private fun sweep(name: String, private: Boolean, set: (TabPill, List<TabPill.Tab>, Int) -> Unit) {
        SiteIcons.quiet = true
        val colour = if (private) Look.DUSK else Look.PINE
        for (n in listOf(2, 3, 7, 8, 9, 16, 28, 40)) {
            var mid: Ring? = null
            val order = (listOf(n / 2) + (0 until n)).distinct()
            for (at in order) {
                val p = TabPill(app); p.calm = true; p.dusk = private
                set(p, tabs(n), at)
                val bmp = draw(p)
                val g = ring(bmp, colour)
                if (at == 0 || at == n - 1 || at == n / 2) if (n == 16 || n == 3) save(bmp, "pill-$name-$n-$at")
                whole("$name, $n tabs, on tab ${at + 1}", g, mid)
                if (mid == null) mid = g
            }
        }
    }

    @Test fun theRingIsWholeOnEveryTab() = sweep("ring", false) { p, list, at -> p.showTabs(list, at) }
    @Test fun theRingIsWholeOnEveryPrivateTab() = sweep("private", true) { p, list, at -> p.showTabs(list, at) }
    @Test fun theRingIsWholeWhileATabIsCarried() = sweep("carried", false) { p, list, at -> p.carry(list, at, (at - 1).coerceAtLeast(0)) }
    @Test fun theRingIsWholeWhileATabIsPickedUp() = sweep("picked-up", false) { p, list, at -> p.lift(list, at) }

    /** The picked-up tile is the 36 dp box under the icon, whole on the first and the last tab too. */
    @Test fun thePickedUpTileIsWholeAtBothEnds() {
        SiteIcons.quiet = true
        // Pine at 45 % over the panel
        fun mix(a: Int, b: Int) = (a * 0.45f + b * 0.55f).toInt()
        val tile = (0xFF shl 24) or (mix(0x1F, 0x1E) shl 16) or (mix(0x9E, 0x20) shl 8) or mix(0x86, 0x24)
        for (n in listOf(2, 8, 16)) for (at in listOf(0, n / 2, n - 1)) {
            val p = TabPill(app); p.calm = true; p.lift(tabs(n), at)
            val bmp = draw(p)
            var l = Int.MAX_VALUE; var r = -1; var t = Int.MAX_VALUE; var b = -1
            for (y in 0 until (50f * dp).toInt().coerceAtMost(bmp.height)) for (x in 0 until ((18f + 7 * 36f + 8f) * dp).toInt().coerceAtMost(bmp.width)) {
                val px = bmp.getPixel(x, y)
                if (near(px, tile) || near(px, Look.PINE)) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y }
            }
            val w = r - l + 1; val h = b - t + 1
            assertTrue("picked up, $n tabs, on tab ${at + 1}: the tile is ${w}x$h px, not the 36 dp box", abs(w - 36f * dp) <= 2f && abs(h - 36f * dp) <= 2f)
        }
    }

    /** Picking up, moving and putting down never change the pill's size, and a put-down tab leaves no pill behind. */
    @Test fun thePillKeepsItsSizeFromPickUpToPutDown() {
        SiteIcons.quiet = true
        for (n in listOf(2, 7, 16)) {
            val p = TabPill(app); p.calm = true
            p.lift(tabs(n), 1); val a = draw(p).width
            p.carry(tabs(n), 0, 1); val b = draw(p).width
            p.carryEnd(moved = true); val c = draw(p).width
            assertTrue("$n tabs: the pill is $a px picked up, $b moving, $c after", a == b && b == c)
            val q = TabPill(app); q.calm = true
            q.lift(tabs(n), 1); val d = draw(q).width
            q.carryEnd(moved = false, tap = true); val e = draw(q).width
            assertTrue("$n tabs: the pill is $d px picked up and $e after a tap", d == e)
            assertTrue("$n tabs: after a tap the pill still says how to move a tab", q.isShowing())
            val z = TabPill(app); z.calm = true
            z.lift(tabs(n), 1); draw(z); z.carryEnd(moved = false, tap = false); draw(z)
            assertTrue("$n tabs: put down without moving, the pill should be gone", !z.isShowing())
        }
    }

    /** At the end of the row the tab bumps 4 dp against that end and the words say so: the ring stays whole in the middle
     *  of the bump (animations on), on the first tab and on the last, and the pill keeps its size. */
    @Test fun theBumpAtTheEndOfTheRowCutsNothing() {
        SiteIcons.quiet = true
        for (n in listOf(2, 7, 8, 16)) for (first in listOf(true, false)) {
            val at = if (first) 0 else n - 1
            val p = TabPill(app); p.lift(tabs(n), at); val w = draw(p).width
            p.carryStop(first)
            val bmp = draw(p, 80L)       // the middle of the 160 ms bump: 4 dp out
            val g = ring(bmp, Look.PINE)
            if (n == 16) save(bmp, "pill-bump-" + (if (first) "first" else "last"))
            whole("bump, $n tabs, " + (if (first) "first" else "last"), g, null)
            assertTrue("bump, $n tabs: the pill changed size ($w to ${bmp.width})", bmp.width == w)
        }
    }

    /** However long the names and the words, the pill keeps 16 dp to each side of the screen (its view is 2 dp bigger all round). */
    @Test fun thePillNeverRunsEdgeToEdge() {
        SiteIcons.quiet = true
        val long = List(16) { TabPill.Tab("site$it.example", "A very long page name that goes on and on and on, number ${it + 1}, and then some more") }
        val p = TabPill(app); p.calm = true; p.lift(long, 0)
        val w = draw(p).width
        assertTrue("the pill is $w px wide on a 1920 px screen", w <= 1920 - (28f * dp).toInt())
    }

    /** Pictures for the round note: picked up on the first, a middle and the last of 16 tabs, and on 3 tabs. */
    /** R215: the pill as the app draws it, for the measured sheet (five tabs with the middle one current; many tabs; a note). */
    @Test fun picturesForTheMeasuredSheet() {
        SiteIcons.quiet = true
        TabPill(app).let { it.showTabs(tabs(5), 2); save(draw(it), "r215-pill-tabs") }
        TabPill(app).let { it.showTabs(tabs(18), 0); save(draw(it), "r215-pill-many") }
        TabPill(app).let { it.showText("Tab closed · Select to reopen"); save(draw(it), "r215-pill-note") }
    }

    @Test fun picturesOfThePickedUpPill() {
        SiteIcons.quiet = true
        for ((n, at) in listOf(16 to 0, 16 to 7, 16 to 15, 3 to 0)) { val p = TabPill(app); p.calm = true; p.lift(tabs(n), at); save(draw(p), "pill-lift-$n-$at") }
        val p = TabPill(app); p.calm = true; p.lift(tabs(16), 0); draw(p); p.carryEnd(moved = false, tap = true); save(draw(p), "pill-lift-tap")
    }
}
