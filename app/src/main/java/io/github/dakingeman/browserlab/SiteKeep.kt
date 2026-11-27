package io.github.dakingeman.browserlab

import android.content.Context
import org.json.JSONObject

/**
 * R223 (Emre: "A", snips and colour fixes into backups): a site keeps its snips and colour fixes in its own storage, inside
 * the engine, where a backup can't reach them. So every change is also sent here and kept per site (one small line each).
 * A backup carries this copy; when a site opens and has none of its own (a new phone, a fresh install) or a restore just
 * brought its fixes back, the copy is written back into the site.
 * Private tabs never send or get anything.
 */
object SiteKeep {
    /** The site's own names for what it keeps (content.js). */
    val KEYS = listOf("__thSnips", "__thSnipsOff", "__thParts")
    const val STORE = "sitekeep"
    /** Sites a restore brought back: they take the copy even if they have fixes of their own. */
    private const val NEW = "sitekeepnew"
    /** A site's line can't grow without end: 60 snips and 30 fixes are already the most content.js keeps. */
    private const val MOST = 32_000

    private fun store(c: Context) = c.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    /** A site changed [key] to [value] (null: it has none now). Nothing is written while a restore is under way. */
    fun changed(c: Context, origin: String, key: String, value: String?) {
        if (Backup.frozen || key !in KEYS || !origin.startsWith("http")) return
        val p = store(c)
        val line = put(p.getString(origin, null), key, value)
        p.edit().apply { if (line == null) remove(origin) else putString(origin, line) }.apply()
    }

    /** The site's line with [key] set to [value]; null when nothing is left in it. */
    fun put(line: String?, key: String, value: String?): String? {
        val o = try { JSONObject(line ?: "{}") } catch (_: Exception) { JSONObject() }
        if (value == null || value.length > MOST) o.remove(key) else o.put(key, value)
        return if (o.length() == 0) null else o.toString()
    }

    /** A site opened. [now]: what it keeps of its own (empty: nothing). What to write into it, or null for nothing.
     *  A site that has its own and no restore waiting for it is the truth: the copy follows it (snips made before R223 too). */
    fun answer(c: Context, origin: String, now: JSONObject): JSONObject? {
        if (Backup.frozen || !origin.startsWith("http")) return null
        val has = now.length() > 0
        val fresh = store(c, NEW).getStringSet("o", emptySet())!!
        val line = store(c).getString(origin, null)
        val give = decide(line, has, origin in fresh)
        if (origin in fresh) store(c, NEW).edit().putStringSet("o", fresh - origin).apply()
        if (give == null && has) { val mine = KEYS.fold(null as String?) { l, k -> put(l, k, if (now.has(k)) now.optString(k) else null) }; if (mine != line) store(c).edit().putString(origin, mine).apply() }
        return give
    }

    /** The rule on its own: a site with nothing of its own gets the copy; one a restore just brought back gets it anyway. */
    fun decide(line: String?, has: Boolean, restored: Boolean): JSONObject? {
        if (line == null || (has && !restored)) return null
        return try { JSONObject(line) } catch (_: Exception) { null }
    }

    /** After a restore wrote [origins] back: those sites take their copy the next time they open. */
    fun restored(c: Context, origins: Collection<String>) {
        if (origins.isEmpty()) return
        val p = store(c, NEW)
        p.edit().putStringSet("o", p.getStringSet("o", emptySet())!! + origins).commit()
    }

    private fun store(c: Context, name: String) = c.getSharedPreferences(name, Context.MODE_PRIVATE)
}
