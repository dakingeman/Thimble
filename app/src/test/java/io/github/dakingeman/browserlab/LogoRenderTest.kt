package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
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
 * R208: the version 2 logo as the app itself draws it: the launch animation frame by frame, the live mark in each state
 * (both lines, one, none, the private tab's ghost) and the small one-colour icon. The pictures are saved for the round note,
 * and a few things are measured from them: the finished launch logo is the same picture as the still mark's shapes, the
 * lines never reach below the thumb, left and right mirror each other, and nothing touches the edge of its square.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w835dp-h469dp-land-368dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LogoRenderTest {
    private val dir = File(System.getProperty("lab.shots") ?: "shots")
    private val app: Context get() = RuntimeEnvironment.getApplication()
    private val bg = 0xFF16171B.toInt()

    private fun draw(v: View, size: Int): Bitmap {
        v.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, size, size)
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(bg); v.draw(c); return b
    }
    private fun save(b: Bitmap, name: String) { dir.mkdirs(); FileOutputStream(File(dir, "$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    private fun ink(b: Bitmap): IntArray {       // left, top, right, bottom of everything that is not background
        var l = b.width; var t = b.height; var r = -1; var bt = -1
        for (y in 0 until b.height) for (x in 0 until b.width) if (b.getPixel(x, y) != bg) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bt) bt = y }
        return intArrayOf(l, t, r, bt)
    }
    private fun white(px: Int) = (px shr 16 and 0xFF) > 200 && (px shr 8 and 0xFF) > 200

    @Test fun theLaunchAnimationFrameByFrame() {
        val v = LaunchLogo(app)
        ShadowSystemClock.advanceBy(Duration.ofMillis(1000))
        v.startedAt = SystemClock.uptimeMillis()
        var last = 0L
        for (t in listOf(0L, 115L, 170L, 255L, 340L, 425L, 510L, 595L, 680L, 765L, 830L, LaunchLogo.END)) {
            ShadowSystemClock.advanceBy(Duration.ofMillis(t - last)); last = t
            val b = draw(v, 600); save(b, "logo-launch-%04d".format(t))
            val box = ink(b)
            assertTrue("launch at $t ms: something touches the edge of the square (${box.toList()})", box[0] > 2 && box[1] > 2 && box[2] < 597 && box[3] < 597)
            // the white lines never reach below the thumb's base
            var lowestWhite = -1; var lowestAny = box[3]
            for (y in 0 until 600) for (x in 0 until 600) if (white(b.getPixel(x, y)) && abs(x - 300) > 130) lowestWhite = maxOf(lowestWhite, y)
            assertTrue("launch at $t ms: a line reaches below the thumb ($lowestWhite against $lowestAny)", lowestWhite < lowestAny)
        }
        // the finished frame is the same picture as the still logo
        val end = draw(v, 600); v.startedAt = 0L; val still = draw(v, 600)
        var diff = 0; for (y in 0 until 600) for (x in 0 until 600) if (end.getPixel(x, y) != still.getPixel(x, y)) diff++
        assertTrue("the animation's last frame differs from the still logo in $diff pixels", diff == 0)
        // left and right mirror each other
        var asym = 0; for (y in 0 until 600) for (x in 0 until 300) if (abs((still.getPixel(x, y) shr 8 and 0xFF) - (still.getPixel(599 - x, y) shr 8 and 0xFF)) > 60) asym++
        assertTrue("the still logo is not symmetrical ($asym pixels)", asym < 40)
    }

    @Test fun theMarkInEveryState() {
        for ((name, tr, ads, ghost) in listOf(Quad("both", true, true, false), Quad("inner", true, false, false), Quad("none", false, false, false), Quad("ghost-both", true, true, true), Quad("ghost-none", false, false, true))) {
            val m = ProtectionMark(app); m.ghost = ghost; m.show(tr, ads, false)
            val b = draw(m, 600); save(b, "logo-mark-$name")
            val box = ink(b)
            assertTrue("mark $name: touches the edge (${box.toList()})", box[0] > 2 && box[1] > 2 && box[2] < 597 && box[3] < 597)
            // centred: the space above and below differs by a few px at most
            assertTrue("mark $name: not centred up and down (top ${box[1]}, bottom ${599 - box[3]})", abs(box[1] - (599 - box[3])) <= 8)
            assertTrue("mark $name: not centred left and right (left ${box[0]}, right ${599 - box[2]})", abs(box[0] - (599 - box[2])) <= 3)
        }
        // the sizes it is really shown at: 18 dp in a row, 24 dp in the menu, and the small ghost
        for (dp in listOf(18, 24, 40)) for (ghost in listOf(false, true)) {
            val px = (dp * app.resources.displayMetrics.density).toInt()
            val m = ProtectionMark(app); m.ghost = ghost; m.show(true, true, false)
            save(draw(m, px), "logo-mark-${dp}dp" + if (ghost) "-ghost" else "")
        }
    }

    @Test fun theSmallIcon() {
        val g = Glyph(app, Glyph.THIMBLE).apply { color = Look.PINE }
        for (dp in listOf(24, 48, 200)) { val px = (dp * app.resources.displayMetrics.density).toInt(); val b = draw(g, px); save(b, "logo-small-${dp}dp")
            val box = ink(b); assertTrue("small icon at $dp dp: nothing drawn or touching the edge (${box.toList()})", box[2] > box[0] && box[0] >= 1 && box[2] <= px - 2) }
    }

    /** Every frame of the launch logo and of the protection lines coming on and going off, 60 a second, for a film of it. */
    @Test fun theFilms() {
        val film = File(dir, "film"); film.deleteRecursively(); film.mkdirs()
        fun put(b: Bitmap, name: String) { FileOutputStream(File(film, "$name.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val step = Duration.ofNanos(16_666_667L)
        val v = LaunchLogo(app); ShadowSystemClock.advanceBy(Duration.ofMillis(1000)); v.startedAt = SystemClock.uptimeMillis()
        var prev: Bitmap? = null; var biggest = 0
        for (i in 0 until 78) {
            val b = draw(v, 600); put(b, "launch-%03d".format(i))
            val box = ink(b); assertTrue("launch film frame $i touches the edge (${box.toList()})", box[0] > 2 && box[1] > 2 && box[2] < 597 && box[3] < 597)
            prev?.let { p -> var d = 0; for (y in 0 until 600 step 2) for (x in 0 until 600 step 2) if (abs((p.getPixel(x, y) shr 8 and 0xFF) - (b.getPixel(x, y) shr 8 and 0xFF)) > 40) d++; if (d > biggest) biggest = d }
            prev = b; ShadowSystemClock.advanceBy(step)
        }
        println("LOGO-FILM launch: biggest change between two frames " + biggest * 100 / 90000 + " % of the picture")
        assertTrue("the launch logo jumps: ${biggest * 100 / 90000} % of the picture changes in one frame", biggest * 100 / 90000 <= 8)
        for (ghost in listOf(false, true)) {
            val m = ProtectionMark(app); m.ghost = ghost; m.show(false, false, false); draw(m, 600)
            var n = 0; var least = 600; var lastTop = -1; var jump = 0
            // room: 8 of the logo's units (15 px here) between the ink and the edge of its square, in every frame
            fun run(frames: Int) { for (i in 0 until frames) { val b = draw(m, 600); put(b, (if (ghost) "ghost" else "mark") + "-%03d".format(n++))
                val box = ink(b); val room = minOf(box[0], box[1], 599 - box[2], 599 - box[3]); if (room < least) least = room
                assertTrue("protection film frame $n: only $room px between the ink and the edge of the square (${box.toList()})", room >= 14); ShadowSystemClock.advanceBy(step) } }
            run(12); m.show(true, true); run(66); m.show(false, false); run(54)
            m.show(true, false); run(48); m.show(true, true); run(60); m.show(true, false); run(48); m.show(false, true); run(60); m.show(true, false); run(66); m.show(false, false); run(48)
            // interrupted half way, both ways
            m.show(true, true); run(16); m.show(false, false); run(20); m.show(true, true); run(60)
            println("LOGO-FILM " + (if (ghost) "ghost" else "mark") + ": least room in any of $n frames $least px of 600")
        }
    }

    /** The places the small shapes show: the tab pill on Thimble's own page (thimble, and the ghost in a private tab) and a note's icon. */
    @Test fun theSmallPlaces() {
        SiteIcons.quiet = true
        for (private in listOf(false, true)) for (at in listOf(0, 1)) {
            val p = TabPill(app); p.calm = true; p.dusk = private
            p.showTabs(listOf(TabPill.Tab("", if (private) "Private tab" else "Start page"), TabPill.Tab("wikipedia.org", "Ayn Odin"), TabPill.Tab("", if (private) "Private tab" else "Start page")), at)
            ShadowSystemClock.advanceBy(Duration.ofMillis(400))
            p.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)); p.layout(0, 0, p.measuredWidth, p.measuredHeight)
            val b = Bitmap.createBitmap(p.measuredWidth, p.measuredHeight, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(bg); p.draw(c)
            save(b, "logo-pill-" + (if (private) "private" else "tabs") + "-$at")
        }
        val n = NoteIcon(app); n.hosts = listOf(""); val px = (40 * app.resources.displayMetrics.density).toInt(); save(draw(n, px), "logo-note-icon")
    }

    private data class Quad(val a: String, val b: Boolean, val c: Boolean, val d: Boolean)
}
