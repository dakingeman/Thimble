package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** R228: links from other apps, sites with their own app, and no double tabs. */
class LinksInOutTest {
    @Test fun samePageWhateverTheSpelling() {
        val k = LinkKey.same("https://www.theguardian.com/world")
        assertEquals(k, LinkKey.same("http://theguardian.com/world/"))
        assertEquals(k, LinkKey.same("https://theguardian.com/world#comments"))
        assertNotEquals(k, LinkKey.same("https://theguardian.com/uk"))
        assertNotEquals(LinkKey.same("https://x.com/a?id=1"), LinkKey.same("https://x.com/a?id=2"))
    }
    @Test fun thimblesOwnPagesAreNoSite() {
        assertEquals("", LinkKey.same("http://127.0.0.1:8123/start.html"))
        assertEquals("", LinkKey.site("about:blank"))
        assertEquals("youtube.com", LinkKey.site("https://m.youtube.com/watch?v=1"))
        assertEquals("youtube.com", LinkKey.site("https://www.youtube.com/"))
    }
    @Test fun manifestTakesLinksAndKeepsOneWindow() {
        val m = File("src/main/AndroidManifest.xml").readText()
        assertTrue(m.contains("android.intent.action.VIEW") && m.contains("android:scheme=\"https\""))
        assertTrue(m.contains("android.intent.action.SEND"))
        assertTrue("a link from another app must not start a second Thimble", m.contains("launchMode=\"singleTask\""))
        assertTrue(File("build.gradle.kts").readText().contains("io.github.dakingeman") || File("build.gradle").exists())
    }
    @Test fun everyNewTabGoesThroughTheDoubleCheck() {
        val s = File("src/main/java/io/github/dakingeman/browserlab/MainActivity.kt").readText()
        assertTrue(s.contains("PopAct(Glyph.NEWTAB, \"Open in a new tab\") { openTab(l) }"))
        assertTrue(s.contains("closeQuick()\n        openTab(u)"))
    }
}
