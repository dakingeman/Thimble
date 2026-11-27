package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** R317-D: the menu's address reads as the site and the page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AddrTest {
    @Test fun readsAsSiteAndPage() {
        assertEquals("youtube.com \u203a watch", Addr.short("https://m.youtube.com/watch?v=zqJA4BS8zkg&pp=0gcJCTclA"))
        assertEquals("github.com", Addr.short("https://github.com/"))
        assertEquals("github.com \u203a ImranR98 \u203a Obtainium", Addr.short("https://github.com/ImranR98/Obtainium"))
        assertEquals("github.com \u203a ImranR98 \u203a \u2026 \u203a v1.7.5", Addr.short("https://github.com/ImranR98/Obtainium/releases/tag/v1.7.5"))
        assertEquals("en.wikipedia.org \u203a wiki \u203a Thimble", Addr.short("https://en.wikipedia.org/wiki/Thimble#History"))
        assertEquals("", Addr.short(""))
        assertEquals("file:///sdcard/a.pdf", Addr.short("file:///sdcard/a.pdf"))
    }

    /** R327-A: copied and shared addresses lose their tracking tags and nothing else. */
    @Test fun cleansTrackingTags() {
        assertEquals("https://example.com/a?id=5#top", Addr.clean("https://example.com/a?fbclid=IwAR1&id=5&utm_source=fb#top"))
        assertEquals("https://example.com/a", Addr.clean("https://example.com/a?gclid=x&utm_medium=cpc"))
        assertEquals("https://m.youtube.com/watch?v=zqJA4BS8zkg", Addr.clean("https://m.youtube.com/watch?v=zqJA4BS8zkg&pp=0gcJCTclA"))
        assertEquals("https://youtu.be/abc?t=42", Addr.clean("https://youtu.be/abc?si=Xy12&t=42"))
        assertEquals("https://open.spotify.com/track/1", Addr.clean("https://open.spotify.com/track/1?si=abc"))
        // other sites keep their own "si", "s" or "pp"; anything without tags comes back exactly as it was
        assertEquals("https://shop.example/p?si=1&pp=2&s=3", Addr.clean("https://shop.example/p?si=1&pp=2&s=3"))
        assertEquals("https://en.wikipedia.org/wiki/Thimble#History", Addr.clean("https://en.wikipedia.org/wiki/Thimble#History"))
        assertEquals("https://a.b/?q=a%20b&x", Addr.clean("https://a.b/?q=a%20b&x&FBCLID=1"))
        assertEquals("https://a.b/#?fbclid=1", Addr.clean("https://a.b/#?fbclid=1"))
        assertEquals("not a link", Addr.clean("not a link"))
    }
}
