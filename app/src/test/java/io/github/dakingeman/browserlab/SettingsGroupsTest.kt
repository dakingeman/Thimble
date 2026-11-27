package io.github.dakingeman.browserlab

import android.content.Context
import android.widget.TextView
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * R223: Settings' groups of rows (Emre: "Next group of rows"). Every group key is a real row, each heading sits right over
 * its first row, and LT/RT go from group to group and come round at the ends ("On Button icons: RT → Scroll speed").
 * Also the copy of each site's snips and colour fixes that backups carry.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SettingsGroupsTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private fun page() = SettingsPage(c, object : SettingsPage.Host {
        override fun value(key: String) = 0
        override fun set(key: String, v: Int) {}
        override fun addOn(which: Int) = Pair(false, null as String?)
        override fun toggleAddOn(which: Int, done: () -> Unit) {}
        override val version = "lab 331"
    })
    private fun key(v: android.view.View?) = (v?.tag as? SettingsPage.Item)?.key

    @Test fun everyGroupStartsOnARealRowUnderItsHeading() {
        val p = page()
        p.sections.forEachIndexed { i, s ->
            s.groups.keys.forEach { k -> assertTrue("${s.name}: $k is a row", s.items.any { it.key == k }) }
            p.show(i)
            assertEquals(s.name, s.groups.size, p.groupStarts.size)
            // R309: a heading sits on the first row of its group that shows (Groups heads New group while there are no groups)
            p.groupStarts.forEach { r -> val h = p.headingOver(r) as? TextView; assertTrue("${s.name}: heading over ${key(r)}", h != null && h.text in s.groups.values) }
            if (s.groups.isNotEmpty()) assertEquals("${s.name} opens on a group", s.items.first().key, key(p.groupStarts.first()))
        }
    }

    @Test fun triggersGoFromGroupToGroupAndComeRound() {
        val p = page(); p.show(p.sections.indexOfFirst { it.name == "Controls" })
        val icons = p.rows.first { key(it) == "icons" }
        assertEquals("scroll", key(p.jump(icons, 1)))                     // Emre's picture: on Button icons, RT → Scroll speed
        assertEquals("steer", key(p.jump(p.rows.first { key(it) == "pointer" }, 1)))
        assertEquals("icons", key(p.jump(p.rows.first { key(it) == "hide" }, 1)))     // past the last group: back to the first
        assertEquals("steer", key(p.jump(icons, -1)))                     // from the first group LT comes round to the last (Pointer)
        // R303: sounds and vibration have their own section, with no groups
        p.show(p.sections.indexOfFirst { it.name == "Sound and vibration" })
        assertEquals(listOf("sounds", "soundvol", "buzz"), p.rows.map { key(it) })
        // a section without groups: RT to the last row, LT to the first
        p.show(p.sections.indexOfFirst { it.name == "About" })
        assertEquals(p.rows.last(), p.jump(p.rows.first(), 1))
        assertEquals(p.rows.first(), p.jump(p.rows.last(), -1))
    }

    @Test fun aSitesFixesAreKeptAndComeBack() {
        val o = "https://www.theguardian.com"
        c.getSharedPreferences(SiteKeep.STORE, Context.MODE_PRIVATE).edit().clear().commit()
        SiteKeep.changed(c, o, "__thSnips", "[{\"s\":\"#ad\"}]")
        SiteKeep.changed(c, o, "__thParts", "[{\"s\":\"h1\"}]")
        SiteKeep.changed(c, o, "localStuff", "x")                            // only the three names are kept
        // a site with its own fixes and no restore waiting keeps its own
        assertNull(SiteKeep.answer(c, o, JSONObject().put("__thSnips", "[{\"s\":\"#ad\"}]").put("__thParts", "[{\"s\":\"h1\"}]")))
        // a fresh install: the site has nothing, so the copy goes back in
        val give = SiteKeep.answer(c, o, JSONObject())!!
        assertEquals("[{\"s\":\"#ad\"}]", give.getString("__thSnips")); assertEquals(2, give.length())
        // clearing the last fix on a site drops the site from the copy
        SiteKeep.changed(c, o, "__thSnips", null); SiteKeep.changed(c, o, "__thParts", null)
        assertNull(c.getSharedPreferences(SiteKeep.STORE, Context.MODE_PRIVATE).getString(o, null))
        // snips made before lab 331 join the copy the first time their site opens
        SiteKeep.answer(c, "https://a.org", JSONObject().put("__thSnipsOff", "1"))
        assertEquals("{\"__thSnipsOff\":\"1\"}", c.getSharedPreferences(SiteKeep.STORE, Context.MODE_PRIVATE).getString("https://a.org", null))
        // a restored site takes the backup's copy even though it has fixes of its own, once
        SiteKeep.restored(c, listOf("https://a.org"))
        assertEquals("1", SiteKeep.answer(c, "https://a.org", JSONObject().put("__thParts", "[]"))!!.getString("__thSnipsOff"))
        assertNull(SiteKeep.answer(c, "https://a.org", JSONObject().put("__thParts", "[]")))
    }

    @Test fun backupsCarryTheFixes() {
        val h = History(c); h.clear()
        c.getSharedPreferences(SiteKeep.STORE, Context.MODE_PRIVATE).edit().clear().putString("https://b.org", "{\"__thSnips\":\"[1]\"}").commit()
        val content = Backup.Content(Backup.build(c, h, "lab 331"), null)
        assertEquals(1, content.count("fixes"))
        c.getSharedPreferences(SiteKeep.STORE, Context.MODE_PRIVATE).edit().clear().commit()
        Backup.restore(c, h, content, setOf("fixes"), replace = false); Backup.frozen = false
        assertEquals("{\"__thSnips\":\"[1]\"}", c.getSharedPreferences(SiteKeep.STORE, Context.MODE_PRIVATE).getString("https://b.org", null))
        assertEquals("[1]", SiteKeep.answer(c, "https://b.org", JSONObject().put("__thSnips", "[0]"))!!.getString("__thSnips"))
    }
}
