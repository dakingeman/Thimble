package io.github.dakingeman.browserlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {
    private fun news(k: String, site: String = "a.com") = Note(k, site, k, "")
    private fun ask(k: String, said: MutableList<Boolean>) = Note(k, "a.com", k, "", question = true, answer = { said.add(it) })

    @Test fun oneAtATimeAndInOrder() {
        val n = Notes(); n.post(news("one"), 0, 1); n.post(news("two"), 0, 1)
        assertEquals("one", n.shown!!.key); assertEquals(1, n.more)
        n.tick(Notes.NEWS_MS); assertEquals("two", n.shown!!.key)
        n.tick(2 * Notes.NEWS_MS); assertNull(n.shown)
    }

    @Test fun aQuestionGoesFirstAndNewsWaits() {
        val said = mutableListOf<Boolean>(); val n = Notes()
        n.post(news("kept"), 0, 1); n.post(ask("popup", said), 100, 1)
        assertEquals("popup", n.shown!!.key)
        n.answer(true, 500); assertEquals(listOf(true), said); assertEquals("kept", n.shown!!.key)
    }

    @Test fun anUnansweredQuestionKeepsTheSafeChoice() {
        val said = mutableListOf<Boolean>(); val n = Notes()
        n.post(ask("popup", said), 0, 1)
        n.tick(Notes.ASK_MS - 1); assertTrue(said.isEmpty())
        n.tick(Notes.ASK_MS); assertEquals(listOf(false), said); assertNull(n.shown)
    }

    @Test fun theSameNewsOncePerSitePerDay() {
        val n = Notes()
        assertTrue(n.post(news("kept"), 0, 1)); n.tick(Notes.NEWS_MS)
        assertFalse(n.post(news("kept"), 10_000, 1))
        assertTrue(n.post(news("kept", "b.com"), 10_000, 1))
        n.tick(20_000); assertTrue(n.post(news("kept"), 20_000, 2))
    }

    @Test fun theSettingDecidesAndQuestionsStaySafe() {
        val said = mutableListOf<Boolean>()
        val q = Notes(Notes.QUESTIONS); assertFalse(q.post(news("kept"), 0, 1)); assertTrue(q.post(ask("p", said), 0, 1))
        val off = Notes(Notes.OFF); assertFalse(off.post(ask("p", said), 0, 1)); assertEquals(listOf(false), said)
    }

    @org.junit.Test fun liveNoteStaysUntilOverAndSwapsInPlace() {
        val n = Notes(); val l = Live("Starting")
        val pick = Note("apk-pick", "s", "App", "file", question = true, yes = "Download", oneTap = true)
        n.post(pick, 0, 0)
        val live = Note("dl-live", "w", "App", "", live = l)
        var swapped = false
        val pick2 = Note("apk-pick", "s2", "App", "file", question = true, yes = "Download", oneTap = true) { y -> if (y) swapped = n.swap(n.shown, live, 10, 0) }
        n.answer(true, 5); n.post(pick2, 6, 0); n.answer(true, 7)
        org.junit.Assert.assertTrue(swapped); org.junit.Assert.assertSame(live, n.shown)
        org.junit.Assert.assertFalse(n.tick(60_000)); org.junit.Assert.assertSame(live, n.shown)   // a running download never times out
        n.clear(60_001); org.junit.Assert.assertSame(live, n.shown)                                 // leaving the page keeps it
        val done = Note("dl-saved", "d", "App", "Install", question = true, yes = "Install", oneTap = true)
        n.swap(live, done, 70_000, 0); org.junit.Assert.assertSame(done, n.shown)
        val l2 = Live("x"); val o = Note("dl-open", "o", "App", "", live = l2); n.swap(done, o, 70_001, 0)
        l2.over = true; org.junit.Assert.assertTrue(n.tick(70_002)); org.junit.Assert.assertNull(n.shown)
    }

    // R194: a note about a page stays with that page's tab
    @Test fun aPageNoteWaitsWithItsTab() {
        val a = Any(); val b = Any(); val said = mutableListOf<Boolean>(); val n = Notes()
        n.at(a, 0)
        n.post(ask("translate", said).also { it.tab = a }, 0, 1)
        assertEquals("translate", n.shown?.key)
        assertTrue(n.at(b, 500)); assertNull(n.shown)                       // gone from the other tab, not answered
        assertTrue(said.isEmpty())
        n.tick(60_000); assertTrue(said.isEmpty())                          // and its clock does not run while it is away
        assertTrue(n.at(a, 61_000)); assertEquals("translate", n.shown?.key)   // back with its tab, with a fresh clock
        assertFalse(n.tick(61_000 + Notes.ASK_MS - 1))
    }
    @Test fun readNewsIsDoneAndThimblesOwnNotesShowAnywhere() {
        val a = Any(); val b = Any(); val n = Notes(); n.at(a, 0)
        n.post(news("kept").also { it.tab = a }, 0, 1)
        n.at(b, 2000); assertNull(n.shown)                                  // read for two seconds: done
        n.at(a, 3000); assertNull(n.shown)
        n.post(news("saved"), 3000, 1); n.at(b, 3100); assertEquals("saved", n.shown?.key)   // a download's note is not about a page
        n.post(news("kept2").also { it.tab = a }, 3200, 1); assertEquals("saved", n.shown?.key) // posted for a tab you're not on: it waits there
        n.tick(3000 + Notes.NEWS_MS); assertNull(n.shown)
        n.at(a, 9000); assertEquals("kept2", n.shown?.key)
    }
    @Test fun aClosedTabsQuestionTakesTheSafeChoice() {
        val a = Any(); val b = Any(); val said = mutableListOf<Boolean>(); val n = Notes(); n.at(a, 0)
        n.post(ask("popup", said).also { it.tab = a }, 0, 1); n.at(b, 100)
        n.at(Any(), 200) { it !== a }
        assertEquals(listOf(false), said)
    }
}
