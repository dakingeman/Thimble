package io.github.dakingeman.browserlab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.View
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Draws the pointer, the frame and the Tune panel with the app's own code at the Odin 2 Portal's real screen
 * (835 x 469 units, 2.3 pixels each) and saves the pictures, so they can be looked at before a build goes out.
 * The web page behind is a capture from a desktop browser; only the overlay is the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w835dp-h469dp-land-368dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OverlayRenderTest {
    private val dir = File(System.getProperty("lab.shots") ?: "shots")
    private val app: Context get() = RuntimeEnvironment.getApplication()

    private fun shot(name: String, page: String, h: Int, set: (SteerOverlay, Tune) -> Unit) {
        val w = 1920
        val o = SteerOverlay(app)
        val tune = Tune(app.getSharedPreferences("tune-$name", Context.MODE_PRIVATE))
        o.tune = tune; o.colour = tune.colour
        set(o, tune)
        o.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        o.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFF0B0C0E.toInt())
        val bg = File(dir, page)
        if (bg.exists()) BitmapFactory.decodeFile(bg.path)?.let { c.drawBitmap(it, 0f, 0f, null) }
        o.draw(c)
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(dir, "$name.png").length() > 1000)
    }

    private fun rowOf(t: Tune, key: String) = t.rows.indexOfFirst { it.key == key }
    private fun box(name: String, fallback: List<Float>) = File(dir, name).takeIf { it.exists() }?.readText()?.trim()?.split(",")?.map { it.toFloat() } ?: fallback
    private val g = 2f * 2.3f; private val rad = 6f * 2.3f; private val ring = 8f * 2.3f
    private fun frameOf(b: List<Float>) = Shape(b[0] - g, b[1] - g, b[2] + g, b[3] + g, rad, 1f)

    @Test fun tunePanelWithTheHintBar() = shot("tune-hides", "page-425.png", 977) { o, t -> o.tuneOpen = true; o.tuneRow = rowOf(t, "hide"); o.tuneNote = "120 Hz  ·  sticks reach 141 and 118 %" }
    @Test fun tunePanelVibrateRow() = shot("tune-vibrate", "page-425.png", 977) { o, t -> o.tuneOpen = true; o.tuneRow = rowOf(t, "buzz"); o.tuneNote = "120 Hz" }
    @Test fun tunePanelFullHeight() = shot("tune-full", "page-469.png", 1078) { o, t -> o.tuneOpen = true; o.tuneRow = rowOf(t, "scroll"); o.tuneNote = "120 Hz" }
    @Test fun litLink() = shot("lit-resting", "page-425.png", 977) { o, _ ->
        val b = box("link.txt", listOf(200f, 300f, 500f, 350f)); o.shape = frameOf(b); o.highlight = Box(b[0], b[1], b[2], b[3])
        o.labelTitle = "Top of the page"; o.labelSub = "Push the stick down and click: bottom"; o.labelAlpha = 1f
    }
    @Test fun aTinyLinkStaysReadableInsideItsFrame() = shot("lit-tiny", "page-425.png", 977) { o, _ -> o.shape = frameOf(box("tiny.txt", listOf(200f, 300f, 230f, 334f))) }
    @Test fun halfFaded() = shot("fading", "page-425.png", 977) { o, _ -> o.shape = frameOf(box("link.txt", listOf(200f, 300f, 500f, 350f))); o.fade = 0.4f }

    /** The pointer ring arriving at a link and opening up into its frame: five moments of the 0.14 s it takes. */
    @Test fun thePointerFlowsIntoTheFrame() {
        val b = box("link.txt", listOf(200f, 300f, 500f, 350f)); val frame = frameOf(b)
        val px = b[0] + 6f; val py = (b[1] + b[3]) / 2f                   // the pointer has just touched the link's left end
        val m = Morph(0.14f); m.step(Shape(px - ring, py - ring, px + ring, py + ring, ring, 0f), 1L, 1f / 120f)
        var s = m.step(frame, 2L, 0f)!!
        val steps = listOf(0f, 0.02f, 0.03f, 0.04f, 0.06f)                 // 0, 20, 50, 90 and 150 ms after touching
        for (i in steps.indices) {
            s = m.step(frame, 2L, steps[i])!!
            val cur = s
            shot("morph-$i", "page-425.png", 977) { o, _ -> o.shape = cur; o.pointerX = px; o.pointerY = py }
        }
    }
}
