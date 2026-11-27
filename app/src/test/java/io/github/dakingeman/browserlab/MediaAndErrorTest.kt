package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R247 (R246-S1 to S3, E2, E3) and R250: what the save menu's card says, the "didn't open" page's placeholders and causes,
 * and the audit rules that came with them (no picked words in the log; Forget this site keeps permissions and settings).
 */
class MediaAndErrorTest {
    private val main = File("src/main/java/io/github/dakingeman/browserlab/MainActivity.kt").readText()
    private val gecko = File("src/main/java/io/github/dakingeman/browserlab/GeckoPage.kt").readText()
    private val err = File("src/main/assets/error.html").readText()
    private val content = File("src/main/assets/labext/content.js").readText()

    private fun media(kind: String, w: Int = 0, h: Int = 0, many: Boolean = false, fmt: String = "", dur: Int = 0) =
        Media(kind, if (kind == "stream") "" else "https://example.com/a", "", w, h, many, fmt, dur, "", "")

    @Test fun thePictureCardSaysWhatYouGet() {
        val p = media("pic", 2400, 1600, many = true, fmt = "JPEG")
        assertEquals("Picture", p.kindWord); assertEquals("2400 × 1600", p.detail)
        assertEquals("The biggest this site has · JPEG", p.second("example.com"))
        val one = media("pic", 600, 400, fmt = "PNG").apply { bytes = 1_300_000 }
        assertEquals("PNG · 1.2 MB", one.second("example.com"))
        assertEquals("From example.com", media("pic").second("example.com"))
        assertEquals("", media("pic").detail)
    }

    @Test fun theVideoCardSaysQualityLengthAndSize() {
        val v = media("vid", 1920, 1080, fmt = "MP4", dur = 134).apply { bytes = 48L shl 20 }
        assertEquals("1080p · 2:14", v.detail); assertEquals("MP4 · 48 MB", v.second(""))
        assertEquals("4K", Media.quality(3840, 2160)); assertEquals("1080p", Media.quality(1080, 1920))
        assertEquals("1:02:03", Media.time(3723))
        val s = media("stream")
        assertEquals("can’t be saved", s.detail); assertEquals("This site sends it in small pieces", s.second("x"))
        assertEquals("stream", Media.video("blob:https://youtube.com/abc").kind)
        assertEquals("stream", Media.video("https://cdn.example/x/master.m3u8").kind)
        assertEquals("vid", Media.video("https://cdn.example/x/clip.mp4").kind)
    }

    @Test fun aStreamedVideoHasNoSaveLine() {
        val menu = main.substringAfter("private fun mediaMenuOpen(").substringBefore("private val shareAfter")
        val stream = menu.substringAfter("else -> {").substringBefore("}\n        }")
        assertFalse("no Save line for a video in pieces", stream.contains("Save"))
        assertTrue(stream.contains("Copy link to this page") && stream.contains("Share this page"))
    }

    @Test fun theErrorPageGetsEveryPlaceholder() {
        listOf("__U__", "__K__", "__N__", "__R__").forEach { assertTrue("error.html has $it", err.contains(it)) }
        val fill = gecko.substringAfter("context.assets.open(\"error.html\")").substringBefore("GeckoResult.fromValue")
        listOf("__K__", "__N__", "__R__", "__U__").forEach { assertTrue("onLoadError fills $it", fill.contains("\"$it\"")) }
        listOf("air", "wifioff", "nowifi", "portal", "noint", "ok").forEach { assertTrue("error.html knows $it", err.contains("n=='$it'")) }
    }

    @Test fun theLogNeverHoldsPickedWordsOrPasswordBoxes() {
        assertFalse("picked text never goes in the log", main.contains("text pick start -> \${r"))
        // text picking turns away anything you type in (password boxes included)
        val pick = content.substringAfter("F.TPICK_START = function").substringBefore("var lv =")
        assertTrue(pick.contains("input,textarea"))
    }

    /** R251: the engine refuses a message whose list mixes words and numbers (IllegalArgumentException), so MEDIA_INFO sends words only. */
    @Test fun mediaInfoSendsOnlyWords() {
        val c = main.substringAfter("g.call(\"MEDIA_INFO\", \"").substringBefore("\", 4000L)")
        assertEquals("three quoted words", 3, Regex("JSONObject.quote\\(").findAll(c).count())
    }

    @Test fun forgettingASiteKeepsItsSettings() {
        val f = gecko.substringAfter("fun forgetSite(").substringBefore("catch (_: Exception) { done(false) }")
        assertTrue(f.contains("COOKIES") && f.contains("DOM_STORAGES") && f.contains("AUTH_SESSIONS"))
        assertFalse("permissions and site settings stay", f.contains("PERMISSIONS") || f.contains("SITE_SETTINGS") || f.contains("ClearFlags.ALL)"))
    }
}
