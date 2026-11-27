package io.github.dakingeman.browserlab

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * R209: words that are dimmed on purpose still have to be readable. Settings showed the side you were not in at 45 %,
 * which put its hint lines at 2.6 : 1 on the page (measured on the Odin). The rule is 4.5 : 1 for words.
 */
class ReadabilityTest {
    private val base = 0xFF16171B.toInt()
    private fun ch(c: Int, s: Int) = (c shr s and 0xFF) / 255.0
    private fun lin(v: Double) = if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    private fun lum(c: Int) = 0.2126 * lin(ch(c, 16)) + 0.7152 * lin(ch(c, 8)) + 0.0722 * lin(ch(c, 0))
    private fun contrast(a: Int, b: Int): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
    private fun over(top: Int, alpha: Float, under: Int): Int {
        fun mix(s: Int) = ((top shr s and 0xFF) * alpha + (under shr s and 0xFF) * (1 - alpha)).toInt()
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    @Test fun theRestingSideOfSettingsStaysReadable() {
        for ((name, colour) in listOf("quiet words" to Look.MUTED, "main words" to Look.TEXT)) {
            val c = contrast(over(colour, SettingsPage.RESTING, base), base)
            assertTrue("Settings, the side you are not in: $name are only %.1f : 1 on the page".format(c), c >= 4.5)
        }
        // the old strength fails, so this check would have caught it
        assertTrue(contrast(over(Look.MUTED, 0.45f, base), base) < 4.5)
    }
}
