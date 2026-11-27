package io.github.dakingeman.browserlab

import android.content.Context

/**
 * R241 (R240-B, Emre: "anything to do with this invidicvual site is bundled makes more sense and saves space"): what one site
 * keeps for itself, page size and desktop site. Every other site follows Settings → Page size. A private tab's changes live
 * only while Thimble runs: nothing about a private visit is written down.
 */
object Sites {
    const val STORE = "sites"
    /** 70 % … 130 %: how big a page is drawn. Bigger than 100 % helps small text (R238, Emre: "users who cant see small thing"). */
    val SIZES = floatArrayOf(0.70f, 0.85f, 1f, 1.15f, 1.30f)
    val SIZE_NAMES = listOf("70 %", "85 %", "100 %", "115 %", "130 %")
    /** Settings → Page size (0 is 100 %, 1 is 85 %, 2 is 70 %) as a place in [SIZES]. */
    fun fromTune(page: Int) = 2 - page.coerceIn(0, 2)

    /** One key per site, whether it is its mobile address or not (en.m.wikipedia.org and en.wikipedia.org are one site). */
    fun key(url: String?): String = LinkKey.site(url).replace(".m.", ".")

    private val mem = HashMap<String, Int>()
    private val memDesk = HashMap<String, Boolean>()
    private fun prefs(c: Context) = c.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    /** The place in [SIZES] for this site, or null when it follows Settings. */
    fun size(c: Context, k: String, private: Boolean): Int? {
        if (k.isEmpty()) return null
        if (private) mem["p:$k"]?.let { return it }
        return prefs(c).getInt("s:$k", -1).takeIf { it in SIZES.indices }
    }
    fun setSize(c: Context, k: String, private: Boolean, v: Int?, default: Int) {
        if (k.isEmpty()) return
        val keep = v?.coerceIn(0, SIZES.size - 1)?.takeIf { it != default }
        if (private) { if (v == null) mem.remove("p:$k") else mem["p:$k"] = v.coerceIn(0, SIZES.size - 1); return }
        prefs(c).edit().apply { if (keep == null) remove("s:$k") else putInt("s:$k", keep) }.apply()
    }
    fun desktop(c: Context, k: String, private: Boolean): Boolean {
        if (k.isEmpty()) return false
        if (private) memDesk["p:$k"]?.let { return it }
        return prefs(c).getBoolean("d:$k", false)
    }
    fun setDesktop(c: Context, k: String, private: Boolean, on: Boolean) {
        if (k.isEmpty()) return
        if (private) { memDesk["p:$k"] = on; return }
        prefs(c).edit().apply { if (on) putBoolean("d:$k", true) else remove("d:$k") }.apply()
    }
    /** Forgets everything this site kept (its size and desktop site). */
    fun reset(c: Context, k: String, private: Boolean) { setSize(c, k, private, null, -1); setDesktop(c, k, private, false); mem.remove("p:$k"); memDesk.remove("p:$k") }
    /** Private tabs' sites are forgotten with them. */
    fun forgetPrivate() { mem.clear(); memDesk.clear() }
}
