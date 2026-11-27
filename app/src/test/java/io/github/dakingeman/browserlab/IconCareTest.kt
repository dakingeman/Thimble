package io.github.dakingeman.browserlab

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * R211 (Emre: GitHub's icon "is really hard to see… there should be a rule in place"). Every kind of site icon goes
 * through the app's own IconCare and is then measured: enough of it has to stand out from a dark card. GitHub's real
 * icon is in here as the site sends it; the others are test shapes for the other kinds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w835dp-h469dp-land-368dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconCareTest {
    private val dir = File(System.getProperty("lab.shots") ?: "shots")
    private fun res(n: String) = javaClass.classLoader!!.getResourceAsStream("icons/$n").use { BitmapFactory.decodeStream(it) }
    private fun make(draw: (Canvas, Paint) -> Unit): Bitmap { val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888); draw(Canvas(b), Paint(Paint.ANTI_ALIAS_FLAG)); return b }

    private val github get() = res("github-favicon.png")
    /** two dark colours on a see-through ground */
    private val twoDark get() = make { c, p -> p.color = 0xFF14213D.toInt(); c.drawCircle(24f, 32f, 20f, p); p.color = 0xFF3A0F12.toInt(); c.drawCircle(42f, 32f, 18f, p) }
    /** a dark tile with a darker sign on it, nothing see-through */
    private val darkTile get() = make { c, p -> p.color = 0xFF1B1F23.toInt(); c.drawRect(0f, 0f, 64f, 64f, p); p.color = 0xFF000000.toInt(); c.drawCircle(32f, 32f, 16f, p) }
    /** a dark disc with a white sign: reads well as it is */
    private val darkWithWhite get() = make { c, p -> p.color = 0xFF052962.toInt(); c.drawCircle(32f, 32f, 30f, p); p.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(RectF(22f, 14f, 42f, 50f), 6f, 6f, p) }
    /** a bright icon */
    private val bright get() = make { c, p -> p.color = 0xFFFF6600.toInt(); c.drawRoundRect(RectF(4f, 4f, 60f, 60f), 12f, 12f, p) }
    /** a thin light outline: little paint, but all of it stands out */
    private val thinLight get() = make { c, p -> p.color = 0xFFEFEFEF.toInt(); p.style = Paint.Style.STROKE; p.strokeWidth = 3f; c.drawCircle(32f, 32f, 24f, p) }

    @Test fun everyIconReadsOnADarkCard() {
        val all = listOf("github" to github, "two dark colours" to twoDark, "dark tile" to darkTile, "dark with white" to darkWithWhite, "bright" to bright, "thin light line" to thinLight)
        // one picture: each icon as the site sends it (top) and as Thimble shows it (bottom), on the card colour
        val cell = 160; val sheet = Bitmap.createBitmap(cell * all.size, cell * 2, Bitmap.Config.ARGB_8888); val c = Canvas(sheet); c.drawColor(Look.SURFACE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        all.forEachIndexed { i, (name, raw) ->
            val shown = IconCare.readable(raw)
            assertTrue("$name: only %.0f %% of its box and %.0f %% of its paint stand out".format(IconCare.read(shown).ofBox * 100, IconCare.read(shown).ofPaint * 100), IconCare.read(shown).readable)
            c.drawBitmap(raw, null, RectF(i * cell + 32f, 32f, i * cell + 128f, 128f), p); c.drawBitmap(shown, null, RectF(i * cell + 32f, cell + 32f, i * cell + 128f, cell + 128f), p)
        }
        dir.mkdirs(); FileOutputStream(File(dir, "r211-icons.png")).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun gitHubsDarkMarkIsRedrawnLightInTheSameShape() {
        val raw = github
        assertFalse("as the site sends it, GitHub's icon does not stand out (so this check would have caught it)", IconCare.read(raw).readable)
        val shown = IconCare.readable(raw)
        var same = true
        for (y in 0 until raw.height) for (x in 0 until raw.width) {
            val a = raw.getPixel(x, y); val b = shown.getPixel(x, y)
            if (kotlin.math.abs((a ushr 24) - (b ushr 24)) > 1) same = false
            // (see-through edge pixels lose a little colour precision, so only the solid ones are compared)
            if (b ushr 24 >= 128 && listOf(16, 8, 0).any { kotlin.math.abs((b shr it and 0xFF) - (Look.TEXT shr it and 0xFF)) > 3 }) same = false
        }
        assertTrue("same shape, light ink", same)
    }

    @Test fun iconsThatReadWellAreLeftAlone() {
        for (b in listOf(darkWithWhite, bright, thinLight, res("github-favicon-dark.png"))) assertSame(b, IconCare.readable(b))
    }

    @Test fun darkColoursAreLiftedAndKeepTheirEssence() {
        // R213 (Emre: "keeping the essence of the colors… still recognizable"): hue and saturation don't move, only lightness, and no further than needed
        val raw = twoDark; val two = IconCare.readable(raw)
        assertTrue("no plate in the corner", two.getPixel(2, 2) ushr 24 == 0)
        for ((name, x) in listOf("blue" to 10, "red" to 56)) {
            val was = IconCare.hsl(raw.getPixel(x, 32)); val now = IconCare.hsl(two.getPixel(x, 32))
            val turn = kotlin.math.abs(was[0] - now[0]).let { minOf(it, 1f - it) } * 360f
            assertTrue("the $name one turned %.1f° in hue".format(turn), turn <= 3f)
            assertTrue("the $name one's saturation went from %.2f to %.2f".format(was[1], now[1]), kotlin.math.abs(was[1] - now[1]) <= 0.05f)
            assertTrue("the $name one is lighter, but not washed out: lightness %.2f".format(now[2]), now[2] > was[2] && now[2] < 0.80f)
            println("ESSENCE $name hue %.0f° -> %.0f° · saturation %.2f -> %.2f · lightness %.2f -> %.2f".format(was[0] * 360, now[0] * 360, was[1], now[1], was[2], now[2]))
        }
        // as little as needed: one step darker and it would not read
        val (a, b) = IconCare.range(raw)!!; val lo = IconCare.range(two)!!.first
        assertFalse("it was lifted further than needed", IconCare.read(IconCare.lift(raw, a, b, lo - 0.04f, lo - 0.04f + (b - a))).ofPaint >= 0.9f)
        // a dark tile with a darker sign: the sign stays as dark as it was, the tile rises just far enough to stand out (no frame)
        val tile = IconCare.readable(darkTile)
        fun light(p: Int) = ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)) / 3
        assertTrue("the tile stands out now: ${light(tile.getPixel(4, 4))}", light(tile.getPixel(4, 4)) in 100..170)
        assertTrue("the sign on it is as dark as before", light(tile.getPixel(32, 32)) < 30)
        assertTrue("no frame: the tile's own edge is the edge", tile.getPixel(1, 32) == tile.getPixel(6, 32))
    }

    @Test fun ofSeveralVersionsTheOneThatReadsWins() {
        val big = Bitmap.createScaledBitmap(github, 192, 192, true)        // big but needs help
        val small = res("github-favicon-dark.png")                          // small but reads as it is
        assertSame(small, IconCare.best(listOf(big, small)))
        assertSame(big, IconCare.best(listOf(github, big)))                 // both need help: the sharper one
    }

    @Test fun aSitesDarkModeIconIsAskedForFirst() {
        val html = """<link rel="icon" href="/a.png"><link rel="apple-touch-icon" href="/touch.png"><link rel="icon" media="(prefers-color-scheme: dark)" href="/dark.png"><link rel="icon" href="/v.svg"><link rel="manifest" href="/site.webmanifest">"""
        assertTrue(SiteIcons.iconLinks(html, "https://example.org/") == listOf("https://example.org/dark.png", "https://example.org/touch.png", "https://example.org/a.png"))
        assertTrue(SiteIcons.manifestLink(html, "https://example.org/") == "https://example.org/site.webmanifest")
        val m = """{"icons":[{"src":"i48.png","sizes":"48x48"},{"src":"/big/i512.png","sizes":"512x512"},{"src":"i192.png","sizes":"192x192"},{"src":"v.svg","sizes":"any"}]}"""
        assertTrue(SiteIcons.manifestIcons(m, "https://example.org/app/site.webmanifest") == listOf("https://example.org/big/i512.png", "https://example.org/app/i192.png"))
    }
}
