package io.github.dakingeman.browserlab

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * R141: Dark Reader's per-site fixes (its dynamic-theme-fixes list, MIT), made into assets/darkfixes.json by tools/darkfixes.py.
 * For a page it gives the common fixes merged with the one most specific site entry, the way Dark Reader itself picks them.
 * Loaded once, off the main thread; until it's ready a page simply gets no fixes.
 */
object DarkFixes {
    @Volatile private var entries: JSONArray? = null
    @Volatile private var index: JSONObject? = null

    fun load(c: Context) {
        if (entries != null) return
        Thread {
            try {
                val o = JSONObject(c.assets.open("darkfixes.json").bufferedReader().use { it.readText() })
                index = o.getJSONObject("k"); entries = o.getJSONArray("e")
            } catch (_: Exception) { }
        }.apply { priority = Thread.MIN_PRIORITY }.start()
    }

    private fun keys(host: String): List<String> {
        val p = host.split('.').filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        if (p.size >= 2) out += p.takeLast(2).joinToString(".")
        if (p.size >= 3) out += p.takeLast(3).joinToString(".")
        return out
    }

    /** How well [pattern] fits this address: its length when it matches, -1 when it doesn't. */
    private fun fit(pattern: String, host: String, path: String): Int {
        val s = pattern.replace(Regex("^[a-z]+://"), "")
        val cut = s.indexOf('/')
        val ph = if (cut >= 0) s.substring(0, cut) else s
        val pp = if (cut >= 0) s.substring(cut) else ""
        val h = host.removePrefix("www."); val p = ph.removePrefix("www.")
        val hostOk = when {
            p.startsWith("*.") -> { val base = p.removePrefix("*."); h == base || h.endsWith(".$base") }
            p.contains('*') -> Regex("^" + p.split('*').joinToString("[^.]+") { Regex.escape(it) } + "$").matches(h)
            else -> h == p
        }
        if (!hostOk) return -1
        if (pp.isNotEmpty() && pp != "/" && !path.startsWith(pp.trimEnd('*'))) return -1
        return pattern.length
    }

    /** The fixes for [url], in the shape Dark Reader's engine takes, or null when the list isn't loaded yet. */
    fun forUrl(url: String?): JSONObject? {
        val e = entries ?: return null; val k = index ?: return null
        val u = Uri.parse(url ?: return null); val host = u.host?.lowercase() ?: return null
        val path = u.path ?: "/"
        var best: JSONObject? = null; var bestFit = -1
        for (key in keys(host)) {
            val ids = k.optJSONArray(key) ?: continue
            for (n in 0 until ids.length()) {
                val ent = e.getJSONObject(ids.getInt(n)); val urls = ent.getJSONArray("u")
                for (j in 0 until urls.length()) { val f = fit(urls.getString(j), host, path); if (f > bestFit) { bestFit = f; best = ent } }
            }
        }
        val common = e.getJSONObject(0)
        fun list(key: String) = JSONArray().also { a -> for (o in listOfNotNull(common, best)) o.optJSONArray(key)?.let { l -> for (i in 0 until l.length()) a.put(l.getString(i)) } }
        return JSONObject()
            .put("url", JSONArray().put(host))
            .put("invert", list("i"))
            .put("css", listOfNotNull(common.optString("c", ""), best?.optString("c", "")).filter { it.isNotEmpty() }.joinToString("\n"))
            .put("ignoreInlineStyle", list("s"))
            .put("ignoreImageAnalysis", list("m"))
            .put("ignoreCSSUrl", list("x"))
            .put("disableStyleSheetsProxy", false)
    }
}
