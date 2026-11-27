package io.github.dakingeman.browserlab

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * R222 (Emre's idea, R218; sketches R221-A/B/C): one file holds everything Thimble keeps for you, so a reinstall or a new
 * handheld loses nothing. The file is a .zip with one readable JSON inside, saved in Download › Thimble › Backups.
 *
 * Tidy by rule: backups made by themselves (and the one made just before a restore) keep only the newest [KEEP]; ones you
 * save by hand are never deleted by Thimble. It never runs while a page loads (only when you leave Thimble), and it skips
 * itself when the device has less than [MIN_FREE] free.
 *
 * Never in a backup: private tabs (Thimble never writes them down), site sign-ins and cookies (they stay in the engine),
 * passwords (Thimble keeps none), the add-ons' own lists, pictures of tabs, downloaded files themselves.
 */
object Backup {
    const val KEEP = 3
    private const val MIN_FREE = 200L * 1024 * 1024
    private const val FOLDER = "Download/Thimble/Backups"
    private const val ENTRY = "thimble-backup.json"
    private const val FORMAT = 1

    /** What a backup can hold, in the order the restore rows show them. */
    val KINDS = listOf("tabs", "settings", "history", "start", "downloads", "marks", "fixes")
    val NAMES = mapOf("tabs" to "Tabs", "settings" to "Settings", "history" to "History", "start" to "Start page", "downloads" to "Downloads list", "marks" to "Page marks", "fixes" to "Page fixes")
    /** Thimble's own stores behind each kind. Settings also carries what Thimble has learned about you (hints, stick reach, counts). */
    private val PREFS = mapOf(
        "tabs" to listOf("tabs"),
        "settings" to listOf("tune", "dark", "translate", "prot", "tips", "prompts", "sticks", "kept", Sites.STORE),
        "start" to listOf("recent"),
        "downloads" to listOf("downloads"),
        "marks" to listOf("marks"),
        // R223: each site's snips and colour fixes, as Thimble keeps a copy of them ([SiteKeep])
        "fixes" to listOf(SiteKeep.STORE),
    )

    /** Set the moment a restore has written its files: nothing in Thimble may write over them before the restart. */
    @Volatile var frozen = false

    class Found(val uri: Uri, val name: String, val size: Long, val at: Long) {
        val auto get() = name.contains("(automatic)") || name.contains("(before restore)")
        val why get() = when { name.contains("(before restore)") -> "Saved before a restore"; auto -> "Saved by itself"; else -> "You saved it" }
    }
    class Content(val json: JSONObject, val from: Uri?) {
        val made get() = json.optLong("made")
        /** How much of each kind is in it ("18 tabs"), or null when the backup has none of that kind. */
        fun count(kind: String): Int? = when (kind) {
            "history" -> json.optJSONArray("history")?.length()
            "settings" -> if (prefs("tune") != null) 1 else null
            else -> {
                val p = prefs(PREFS[kind]!![0]) ?: return null
                when (kind) {
                    "tabs", "start", "downloads" -> try { JSONArray(p.optJSONObject("list")?.optString("v") ?: "[]").length() } catch (_: Exception) { 0 }
                    else -> p.length()
                }
            }
        }
        fun prefs(name: String): JSONObject? = json.optJSONObject("prefs")?.optJSONObject(name)
    }

    private fun prefs(c: Context, name: String) = c.getSharedPreferences(name, Context.MODE_PRIVATE)
    private fun state(c: Context) = prefs(c, "backup")
    fun lastSaved(c: Context): Long = state(c).getLong("last", 0L)
    fun lastSize(c: Context): Long = state(c).getLong("size", 0L)

    // ---------------------------------------------------------------- writing

    /** Everything, as one JSON object. */
    fun build(c: Context, history: History, version: String): JSONObject {
        val all = JSONObject()
        PREFS.values.flatten().forEach { name ->
            val o = JSONObject()
            prefs(c, name).all.forEach { (k, v) ->
                if (name == "tabs" && k == "snapUrl") return@forEach          // the launch picture isn't in the backup
                val t = when (v) { is Int -> "i"; is Long -> "l"; is Boolean -> "b"; is Float -> "f"; is Set<*> -> "set"; else -> "s" }
                o.put(k, JSONObject().put("t", t).put("v", if (v is Set<*>) JSONArray(v.toList()) else v))
            }
            all.put(name, o)
        }
        val h = JSONArray(); history.all().forEach { v -> h.put(JSONArray().put(v.url).put(v.title).put(v.host).put(v.at)) }
        return JSONObject().put("thimble", FORMAT).put("made", System.currentTimeMillis()).put("app", version)
            .put("device", "${Build.MANUFACTURER} ${Build.MODEL}").put("prefs", all).put("history", h)
    }

    private fun roomFor(): Boolean = try { StatFs(Environment.getExternalStorageDirectory().path).availableBytes > MIN_FREE } catch (_: Exception) { true }

    /** Writes a backup. [why] "" = saved by hand; "automatic" or "before restore" otherwise (those take part in the tidy-up). */
    fun save(c: Context, history: History, version: String, why: String = ""): Found? {
        if (!roomFor()) return null
        val bytes = build(c, history, version).toString(1).toByteArray()
        val stamp = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.UK).format(Date())
        val name = "Thimble backup $stamp" + (if (why.isEmpty()) "" else " ($why)") + ".zip"
        val cr = c.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, FOLDER); put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            cr.openOutputStream(uri)?.use { out -> ZipOutputStream(out).use { z -> z.putNextEntry(ZipEntry(ENTRY)); z.write(bytes); z.closeEntry() } } ?: throw IllegalStateException("no stream")
            cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) { try { cr.delete(uri, null, null) } catch (_: Exception) { }; return null }
        val size = try { cr.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L } catch (_: Exception) { 0L }
        state(c).edit().putLong("last", System.currentTimeMillis()).putLong("size", size).apply {
            if (why == "automatic") putLong("auto", System.currentTimeMillis())
        }.apply()
        tidy(c)
        return Found(uri, name, size, System.currentTimeMillis())
    }

    /** The backups this Thimble made (Android only shows an app its own files without the file picker), newest first. */
    fun list(c: Context): List<Found> = try {
        c.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME, MediaStore.Downloads.SIZE, MediaStore.Downloads.DATE_ADDED),
            "${MediaStore.Downloads.RELATIVE_PATH} LIKE ? AND ${MediaStore.Downloads.IS_PENDING} = 0", arrayOf("$FOLDER%"), "${MediaStore.Downloads.DATE_ADDED} DESC")?.use { q ->
            buildList { while (q.moveToNext()) add(Found(Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, q.getLong(0).toString()), q.getString(1), q.getLong(2), q.getLong(3) * 1000L)) }
        } ?: emptyList()
    } catch (_: Exception) { emptyList() }

    /** Keeps the newest [KEEP] backups Thimble made by itself; never touches ones saved by hand. */
    fun tidy(c: Context) { list(c).filter { it.auto }.drop(KEEP).forEach { try { c.contentResolver.delete(it.uri, null, null) } catch (_: Exception) { } } }

    /** Called when you leave Thimble: saves one by itself if it's due ([every]: 0 off, 1 weekly, 2 daily). Off the main thread. */
    fun autoIfDue(c: Context, every: Int, history: History, version: String, hasSomething: Boolean) {
        if (every == 0 || frozen || !hasSomething) return
        val gap = if (every == 2) 86_400_000L else 7 * 86_400_000L
        if (System.currentTimeMillis() - state(c).getLong("auto", 0L) < gap) return
        state(c).edit().putLong("auto", System.currentTimeMillis()).apply()          // one try per gap, even if it fails
        val app = c.applicationContext
        Thread { try { save(app, history, version, "automatic") } catch (_: Exception) { } }.start()
    }

    // ---------------------------------------------------------------- reading and restoring

    fun read(c: Context, uri: Uri): Content? = try {
        c.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { z ->
                var e = z.nextEntry
                while (e != null && e.name != ENTRY) e = z.nextEntry
                if (e == null) null else JSONObject(String(z.readBytes())).takeIf { it.optInt("thimble") in 1..FORMAT }?.let { Content(it, uri) }
            }
        }
    } catch (_: Exception) { null }

    private fun putAll(e: android.content.SharedPreferences.Editor, o: JSONObject, onlyNew: Set<String>? = null) {
        o.keys().forEach { k ->
            if (onlyNew != null && k in onlyNew) return@forEach
            val x = o.getJSONObject(k)
            when (x.getString("t")) {
                "i" -> e.putInt(k, x.getInt("v")); "l" -> e.putLong(k, x.getLong("v")); "b" -> e.putBoolean(k, x.getBoolean("v"))
                "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                "set" -> { val a = x.getJSONArray("v"); e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                else -> e.putString(k, x.getString("v"))
            }
        }
    }

    /**
     * A JSON list kept as a string under "list": what's here, then what the backup adds. Only what's already here counts as a
     * double, as many times as it's here: three start pages here and three in the backup add none; one here and three in the
     * backup add two. (R222: repeats inside the backup itself are kept; Emre has three Guardian tabs on purpose.)
     */
    private fun mergeList(here: String?, add: String?, key: (JSONObject) -> String): String {
        val a = try { JSONArray(here ?: "[]") } catch (_: Exception) { JSONArray() }
        val left = HashMap<String, Int>(); for (i in 0 until a.length()) key(a.getJSONObject(i)).let { left[it] = (left[it] ?: 0) + 1 }
        val b = try { JSONArray(add ?: "[]") } catch (_: Exception) { JSONArray() }
        for (i in 0 until b.length()) { val o = b.getJSONObject(i); val k = key(o); val n = left[k] ?: 0; if (n > 0) left[k] = n - 1 else a.put(o) }
        return a.toString()
    }

    /**
     * Writes the [picks] from [content] into Thimble's stores. [replace]: what's here of those kinds goes first; otherwise the
     * backup's tabs, History, start page, Downloads list and page marks are added to what's here. Settings always come back
     * as they were in the backup (two sets of settings can't be added together). Thimble must restart straight after.
     */
    fun restore(c: Context, history: History, content: Content, picks: Set<String>, replace: Boolean) {
        frozen = true
        picks.filter { it != "history" }.forEach { kind ->
            PREFS[kind]!!.forEach { name ->
                val from = content.prefs(name) ?: return@forEach
                val p = prefs(c, name)
                if (replace || kind == "settings") { val e = p.edit().clear(); putAll(e, from); e.commit(); return@forEach }
                val e = p.edit()
                when (kind) {
                    "tabs" -> {
                        e.putString("list", mergeList(p.getString("list", "[]"), from.optJSONObject("list")?.optString("v")) { it.optString("u") + "|" + it.optString("t") })
                        e.putString("closed", mergeList(p.getString("closed", "[]"), from.optJSONObject("closed")?.optString("v")) { it.optString("u") + "|" + it.optLong("a") })
                        // R234: resting tabs come back too
                        // R236: your own groups come back when there are none here (a group's id keeps its tabs and sites together)
                        if (Groups.load(p.getString("groups", "")).isEmpty()) from.optJSONObject("groups")?.optString("v")?.let { e.putString("groups", it) }
                        e.putString("resting", mergeList(p.getString("resting", "[]"), from.optJSONObject("resting")?.optString("v")) { it.optString("u") + "|" + it.optLong("r") })
                    }
                    "start", "downloads" -> e.putString("list", mergeList(p.getString("list", "[]"), from.optJSONObject("list")?.optString("v")) { it.toString() })
                    else -> putAll(e, from, onlyNew = p.all.keys)          // page marks: the backup's marks for pages that have none here
                }
                e.commit()
            }
        }
        // R223: those sites take their snips and fixes back the next time they open
        if ("fixes" in picks) content.prefs(SiteKeep.STORE)?.keys()?.asSequence()?.toList()?.let { SiteKeep.restored(c, it) }
        if ("history" in picks) {
            val a = content.json.optJSONArray("history") ?: JSONArray()
            val list = (0 until a.length()).map { val v = a.getJSONArray(it); History.Visit(0, v.getString(0), v.getString(1), v.getString(2), v.getLong(3)) }
            if (replace) history.clear()
            history.addAll(list)
        }
        prefs(c, "tabs").edit().remove("snapUrl").commit()          // the launch picture belongs to the old tabs
    }

    /** Starts Thimble again from scratch, so it reads what was restored (nothing in memory gets to write over it). */
    fun restart(a: Activity) {
        frozen = true
        a.packageManager.getLaunchIntentForPackage(a.packageName)?.let { a.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
        Runtime.getRuntime().exit(0)
    }

    /** "Today, 19:50", "Yesterday, 03:10", "Sunday, 03:10", "8 November, 03:10". */
    fun whenSaid(at: Long, now: Long = System.currentTimeMillis()): String {
        val day = 86_400_000L
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
        val today = cal.timeInMillis
        val time = SimpleDateFormat("HH:mm", Locale.UK).format(Date(at))
        val d = when { at >= today -> "Today"; at >= today - day -> "Yesterday"; at >= today - 6 * day -> SimpleDateFormat("EEEE", Locale.UK).format(Date(at)); else -> SimpleDateFormat("d MMMM", Locale.UK).format(Date(at)) }
        return "$d, $time"
    }
    fun sizeSaid(b: Long): String = when { b <= 0 -> ""; b < 1024 * 1024 -> "${(b + 1023) / 1024} KB"; else -> String.format(Locale.UK, "%.1f MB", b / 1048576.0) }
}
