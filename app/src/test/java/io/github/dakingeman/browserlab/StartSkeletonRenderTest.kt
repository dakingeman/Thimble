package io.github.dakingeman.browserlab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * R210: the outline that covers a start page while it loads has to sit exactly where the page's own parts will be, or
 * everything jumps when the cover lifts. It had no idea about the "Kept out so far" line, so with that line showing its
 * cards sat 30 dp too high. Here the outline is drawn by the app's own code at the Odin's screen and the places of the
 * search box and the two rows of cards are read from the picture and compared with the start page's numbers.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w835dp-h469dp-land-368dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StartSkeletonRenderTest {
    private val dir = File(System.getProperty("lab.shots") ?: "shots")

    private fun draw(kept: Boolean, engine: Boolean = true): Bitmap {
        val v = StartSkeleton(RuntimeEnvironment.getApplication()).apply { cards = 6; this.kept = kept; this.engine = engine; visibility = View.INVISIBLE }
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1920, 1080)
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(0xFF16171B.toInt()); v.draw(c)
        return bmp
    }

    /** Where the card colour starts and ends down one column of the picture, in the page's own px. */
    private fun runs(b: Bitmap, x: Int, k: Float): List<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>(); var from = -1
        for (y in 0 until b.height) {
            val on = b.getPixel(x, y) == Look.SURFACE
            if (on && from < 0) from = y
            if (!on && from >= 0) { out += (from / k) to (y / k); from = -1 }
        }
        return out
    }

    @Test fun theOutlineSitsWhereThePageWillBe() {
        // the page's own px: Firefox lays the page out in whole px across the screen, and the outline uses the same scale
        val across = (1920f / RuntimeEnvironment.getApplication().resources.displayMetrics.density).roundToInt()
        val k = 1920f / across
        // a column near the right end of the second card: through the search box and both rows of cards, clear of every grey line
        val x = (((across - 760) / 2f + 24 + 229.33f + Design.Space.M + 229.33f * 0.9f) * k).toInt()
        for (kept in listOf(false, true)) {
            val b = draw(kept)
            dir.mkdirs(); FileOutputStream(File(dir, "r210-skeleton-${if (kept) "kept" else "plain"}.png")).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val shift = if (kept) Design.Space.M + Design.Type.lineHeight(Design.Type.BODY) else 0f
            val head = 32f + 56f + shift + Design.Space.XXL
            val grid = head + Design.Type.lineHeight(Design.Type.BODY) + Design.Space.M
            val want = listOf(36f to 84f, grid to grid + 64f, grid + 64f + Design.Space.M to grid + 128f + Design.Space.M)
            val got = runs(b, x, k)
            assertEquals("search box and two rows of cards (kept line: $kept): $got", want.size, got.size)
            for (i in want.indices) assertTrue("part $i (kept line: $kept) is at ${got[i]}, the page has it at ${want[i]}",
                abs(got[i].first - want[i].first) <= 0.75f && abs(got[i].second - want[i].second) <= 0.75f)
        }
    }
}
