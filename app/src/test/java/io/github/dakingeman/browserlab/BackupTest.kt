package io.github.dakingeman.browserlab

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * R222: a backup brings back exactly what it holds. Saved, wiped, restored and compared, in both ways (Replace and Add);
 * private tabs and the launch picture are never in it; a file that isn't a backup is refused; automatic ones are tidied.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BackupTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private fun p(n: String) = c.getSharedPreferences(n, Context.MODE_PRIVATE)
    private fun tabs(vararg u: String) = JSONArray().apply { u.forEach { put(JSONObject().put("u", it).put("t", it)) } }.toString()

    private fun setUp(h: History) {
        p("tabs").edit().clear().putString("list", tabs("start", "https://a.org/", "https://b.org/")).putInt("cur", 1).putString("snapUrl", "https://a.org/").commit()
        p("tune").edit().clear().putInt("pointer", 7).putInt("bkauto", 2).commit()
        p("recent").edit().clear().putString("list", JSONArray().put(JSONObject().put("u", "https://a.org/").put("t", "A")).toString()).commit()
        p("marks").edit().clear().putString("https://a.org/", "120").commit()
        p("downloads").edit().clear().putString("list", "[]").commit()
        p("tips").edit().clear().putStringSet("seen", setOf("a", "b")).putBoolean("x", true).putLong("l", 5L).putFloat("f", 1.5f).commit()
        h.clear(); h.add("https://a.org/", "A", "a.org", 1000L); h.add("https://b.org/", "B", "b.org", 2000L)
    }

    @Test fun replaceBringsBackExactlyWhatWasThere() {
        val h = History(c); setUp(h)
        val json = Backup.build(c, h, "lab 330")
        assertFalse("the launch picture isn't in a backup", json.toString().contains("snapUrl"))
        val content = Backup.Content(JSONObject(json.toString()), null)
        assertEquals(3, content.count("tabs")); assertEquals(2, content.count("history")); assertEquals(1, content.count("start")); assertEquals(1, content.count("marks"))
        // everything changes after the backup
        p("tabs").edit().clear().putString("list", tabs("https://z.org/")).commit()
        p("tune").edit().clear().putInt("pointer", 2).commit(); p("tips").edit().clear().commit(); h.clear(); h.add("https://z.org/", "Z", "z.org", 3000L)
        Backup.restore(c, h, content, Backup.KINDS.toSet(), replace = true); Backup.frozen = false
        assertEquals(tabs("start", "https://a.org/", "https://b.org/"), p("tabs").getString("list", ""))
        assertEquals(1, p("tabs").getInt("cur", 0)); assertNull(p("tabs").getString("snapUrl", null))
        assertEquals(7, p("tune").getInt("pointer", 0)); assertEquals(2, p("tune").getInt("bkauto", 0))
        assertEquals(setOf("a", "b"), p("tips").getStringSet("seen", null)); assertTrue(p("tips").getBoolean("x", false))
        assertEquals(5L, p("tips").getLong("l", 0L)); assertEquals(1.5f, p("tips").getFloat("f", 0f), 0f)
        assertEquals(listOf("https://a.org/", "https://b.org/"), h.all().map { it.url })
    }

    @Test fun addKeepsWhatsHereAndAddsTheRest() {
        val h = History(c); setUp(h)
        val content = Backup.Content(JSONObject(Backup.build(c, h, "lab 330").toString()), null)
        p("tabs").edit().clear().putString("list", tabs("https://b.org/", "https://z.org/")).commit()
        p("tune").edit().clear().putInt("pointer", 2).commit()
        h.clear(); h.add("https://a.org/", "A", "a.org", 1000L); h.add("https://z.org/", "Z", "z.org", 3000L)
        Backup.restore(c, h, content, setOf("tabs", "history", "settings"), replace = false); Backup.frozen = false
        val urls = JSONArray(p("tabs").getString("list", "[]")).let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("u") } }
        assertEquals(listOf("https://b.org/", "https://z.org/", "start", "https://a.org/"), urls)          // nothing twice
        assertEquals(7, p("tune").getInt("pointer", 0))          // settings always come back as they were
        assertEquals(listOf("https://a.org/", "https://b.org/", "https://z.org/"), h.all().map { it.url })          // the same visit isn't added twice
    }

    @Test fun repeatsInTheBackupAreKeptOnAFreshInstall() {
        // three start pages and two of the same site in the backup; a fresh install has one start page
        val h = History(c); setUp(h)
        p("tabs").edit().clear().putString("list", tabs("start", "start", "start", "https://g.com/", "https://g.com/")).commit()
        val content = Backup.Content(JSONObject(Backup.build(c, h, "lab 330").toString()), null)
        p("tabs").edit().clear().putString("list", tabs("start")).commit()
        Backup.restore(c, h, content, setOf("tabs"), replace = false); Backup.frozen = false
        val urls = JSONArray(p("tabs").getString("list", "[]")).let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("u") } }
        assertEquals(listOf("start", "start", "start", "https://g.com/", "https://g.com/"), urls)
    }

    @Test fun onlyWhatWasPickedComesBack() {
        val h = History(c); setUp(h)
        val content = Backup.Content(JSONObject(Backup.build(c, h, "lab 330").toString()), null)
        p("tune").edit().clear().putInt("pointer", 2).commit(); h.clear()
        Backup.restore(c, h, content, setOf("tabs"), replace = true); Backup.frozen = false
        assertEquals(2, p("tune").getInt("pointer", 0)); assertTrue(h.all().isEmpty())
    }

    @Test fun backupsNamedByWhoMadeThem() {
        val u = android.net.Uri.EMPTY
        assertTrue(Backup.Found(u, "Thimble backup 2026-11-15 19.50 (automatic).zip", 0, 0).auto)
        assertTrue(Backup.Found(u, "Thimble backup 2026-11-15 19.50 (before restore).zip", 0, 0).auto)
        assertFalse("ones you save are never tidied away", Backup.Found(u, "Thimble backup 2026-11-15 19.50.zip", 0, 0).auto)
        assertEquals("12 KB", Backup.sizeSaid(12_000)); assertEquals("1.4 MB", Backup.sizeSaid(1_468_006))
    }
}
