package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Test

class SitesTest {
    @Test fun aSiteAndItsPhoneAddressAreOne() {
        assertEquals("en.wikipedia.org", Sites.key("https://en.m.wikipedia.org/wiki/AYN"))
        assertEquals("en.wikipedia.org", Sites.key("https://en.wikipedia.org/wiki/AYN"))
        assertEquals("youtube.com", Sites.key("https://m.youtube.com/watch?v=1"))
        assertEquals("", Sites.key("about:blank"))
    }
    @Test fun settingsSizeIsAPlaceInTheList() {
        assertEquals("100 %", Sites.SIZE_NAMES[Sites.fromTune(0)]); assertEquals("85 %", Sites.SIZE_NAMES[Sites.fromTune(1)]); assertEquals("70 %", Sites.SIZE_NAMES[Sites.fromTune(2)])
        assertEquals(Sites.SIZES.size, Sites.SIZE_NAMES.size)
    }
}
