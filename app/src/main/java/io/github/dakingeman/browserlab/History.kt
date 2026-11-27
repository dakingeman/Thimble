package io.github.dakingeman.browserlab

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * History (R106/R107): every page you open, on the device only. One row per visit; the same page again within
 * 30 minutes only moves its time forward. Kept for a year (Chrome keeps 90 days); about 250 bytes a visit, so even
 * heavy use stays a few megabytes. Searching looks in titles and addresses.
 */
class History(context: Context) : SQLiteOpenHelper(context, "history.db", null, 1) {
    class Visit(val id: Long, val url: String, val title: String, val host: String, val at: Long)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE visits (id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT NOT NULL, title TEXT NOT NULL, host TEXT NOT NULL, at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX visits_at ON visits(at)")
    }
    override fun onUpgrade(db: SQLiteDatabase, a: Int, b: Int) {}

    fun add(url: String, title: String, host: String, now: Long = System.currentTimeMillis()) {
        val db = writableDatabase
        db.rawQuery("SELECT id, at FROM visits WHERE url = ? ORDER BY at DESC LIMIT 1", arrayOf(url)).use { c ->
            if (c.moveToFirst() && now - c.getLong(1) < 30 * 60_000L) {
                db.update("visits", ContentValues().apply { put("at", now); if (title.isNotBlank()) put("title", title.take(200)) }, "id = ?", arrayOf(c.getLong(0).toString()))
                return
            }
        }
        db.insert("visits", null, ContentValues().apply { put("url", url); put("title", title.take(200)); put("host", host); put("at", now) })
        if (Math.random() < 0.02) db.delete("visits", "at < ?", arrayOf((now - 365L * 86_400_000L).toString()))
    }

    fun retitle(url: String, title: String) {
        if (title.isBlank()) return
        writableDatabase.execSQL("UPDATE visits SET title = ? WHERE id = (SELECT id FROM visits WHERE url = ? ORDER BY at DESC LIMIT 1)", arrayOf(title.take(200), url))
    }

    fun list(search: String = "", limit: Int = 300): List<Visit> {
        val q = search.trim()
        val (where, args) = if (q.isEmpty()) "" to arrayOf<String>() else "WHERE title LIKE ? OR url LIKE ?" to arrayOf("%$q%", "%$q%")
        return readableDatabase.rawQuery("SELECT id, url, title, host, at FROM visits $where ORDER BY at DESC LIMIT $limit", args).use { c ->
            buildList { while (c.moveToNext()) add(Visit(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))) }
        }
    }

    /** R108: everything from one site, for removing a whole site (and putting it back if undone). */
    fun ofHost(host: String): List<Visit> = readableDatabase.rawQuery("SELECT id, url, title, host, at FROM visits WHERE host = ?", arrayOf(host)).use { c -> buildList { while (c.moveToNext()) add(Visit(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))) } }
    fun removeHost(host: String) { writableDatabase.delete("visits", "host = ?", arrayOf(host)) }
    /** Puts removed visits back exactly as they were, ids included, so the list looks the way it did before (R110). */
    fun restore(list: List<Visit>) { val db = writableDatabase; list.forEach { v -> db.insertWithOnConflict("visits", null, ContentValues().apply { put("id", v.id); put("url", v.url); put("title", v.title); put("host", v.host); put("at", v.at) }, SQLiteDatabase.CONFLICT_IGNORE) } }
    fun remove(id: Long) { writableDatabase.delete("visits", "id = ?", arrayOf(id.toString())) }
    fun clear() { writableDatabase.delete("visits", null, null) }
    /** R222: every visit, oldest first (for a backup). */
    fun all(): List<Visit> = readableDatabase.rawQuery("SELECT id, url, title, host, at FROM visits ORDER BY at", null).use { c -> buildList { while (c.moveToNext()) add(Visit(c.getLong(0), c.getString(1), c.getString(2), c.getString(3), c.getLong(4))) } }
    /** R222: visits from a backup, as new rows; one with the same address and time as one already here is skipped. */
    fun addAll(list: List<Visit>) {
        val db = writableDatabase; db.beginTransaction()
        try {
            list.forEach { v ->
                val there = db.rawQuery("SELECT 1 FROM visits WHERE url = ? AND at = ? LIMIT 1", arrayOf(v.url, v.at.toString())).use { it.moveToFirst() }
                if (!there) db.insert("visits", null, ContentValues().apply { put("url", v.url); put("title", v.title); put("host", v.host); put("at", v.at) })
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
}
