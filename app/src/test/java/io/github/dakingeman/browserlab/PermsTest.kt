package io.github.dakingeman.browserlab

import org.robolectric.RuntimeEnvironment
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** R260 (R260-1 D): what a site may use is kept per site; "this time" stays this time; three "Not now"s and it stops asking. */
@RunWith(RobolectricTestRunner::class)
class PermsTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()

    @Test fun thisTimeKeepsNothing() {
        assertTrue(Perms.answer(c, "maps.example", Perms.LOCATION, Perms.ONCE, false))
        assertEquals("ask", Perms.state(c, "maps.example", Perms.LOCATION))
    }
    @Test fun alwaysIsKeptAndResetForgets() {
        Perms.answer(c, "meet.example", Perms.BOTH, Perms.ALWAYS, false)
        assertEquals("always", Perms.state(c, "meet.example", Perms.CAMERA)); assertEquals("always", Perms.state(c, "meet.example", Perms.BOTH))
        assertEquals(listOf(Perms.MIC to "Allowed", Perms.CAMERA to "Allowed"), Perms.kept(c, "meet.example"))
        Perms.reset(c, "meet.example"); assertEquals("ask", Perms.state(c, "meet.example", Perms.MIC))
    }
    @Test fun threeNotNowsStopTheAsking() {
        repeat(2) { assertFalse(Perms.answer(c, "news.example", Perms.NOTIFY, Perms.NOT_NOW, false)) }
        assertEquals("ask", Perms.state(c, "news.example", Perms.NOTIFY))
        Perms.answer(c, "news.example", Perms.NOTIFY, Perms.NOT_NOW, false)
        assertEquals("never", Perms.state(c, "news.example", Perms.NOTIFY))
    }
    @Test fun privateTabsAndDroppedQuestionsKeepNothing() {
        assertTrue(Perms.answer(c, "maps.example", Perms.LOCATION, Perms.ALWAYS, true))
        assertFalse(Perms.answer(c, "maps.example", Perms.LOCATION, Perms.DROPPED, false))
        assertEquals("ask", Perms.state(c, "maps.example", Perms.LOCATION))
    }
    @Test fun wordsStayShort() {
        listOf(Perms.LOCATION, Perms.MIC, Perms.CAMERA, Perms.BOTH, Perms.NOTIFY).forEach { k ->
            assertTrue(Perms.title(k).length <= 32); assertTrue(Perms.sub(k).split(' ').size <= 8); assertTrue(Perms.wants(k).length <= 36) }
    }
}
