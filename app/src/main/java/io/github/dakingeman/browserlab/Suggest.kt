package io.github.dakingeman.browserlab

import kotlin.math.ln

/**
 * R230 (R229-H-A, Emre: "depending on how relevant it is, should be contextual and reccomend based on whats most likely being
 * searched for"): what quick search suggests while you type. Your open tabs and the sites you visit, ranked by how well
 * they match and how often and how lately you've been there (Firefox calls it "frecency"), mixed with the search engine's
 * own suggestions. Plain Kotlin so the tests can check the ranking.
 */
object Suggest {
    enum class Kind { TAB, SITE, SEARCH }
    /** [fill] is what goes in the box when it's picked (an address, or words to search); [tab] the open tab's place. */
    data class Item(val kind: Kind, val title: String, val sub: String, val fill: String, val host: String = "", val tab: Int = -1, val score: Double = 0.0)
    class Page(val url: String, val title: String, val at: Long)
    class OpenTab(val index: Int, val url: String, val title: String)

    const val MAX = 4

    /** The engine's suggestion address (OpenSearch answers: ["words", ["one", "two", ...]]), or null for none. */
    fun endpoint(engine: Int, q: String): String? {
        val e = java.net.URLEncoder.encode(q, "UTF-8")
        return when (engine) {
            0 -> "https://duckduckgo.com/ac/?type=list&q=$e"
            1 -> "https://www.startpage.com/osuggestions?q=$e"
            2 -> "https://search.brave.com/api/suggest?q=$e"
            3 -> "https://suggestqueries.google.com/complete/search?client=firefox&q=$e"
            else -> null
        }
    }
    /** The second list in an OpenSearch answer, read by hand (plain Kotlin, so the tests read it the same way the Odin does). */
    fun parse(body: String): List<String> {
        val t = body.trim(); if (!t.startsWith("[")) return emptyList()
        var i = 1; var depth = 1; var lists = 0; var inList = false
        val out = ArrayList<String>()
        while (i < t.length && depth > 0) {
            val c = t[i]
            when {
                c == '"' -> {
                    val sb = StringBuilder(); i++
                    while (i < t.length && t[i] != '"') {
                        if (t[i] == '\\' && i + 1 < t.length) { i++
                            when (t[i]) { 'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'u' -> if (i + 4 < t.length) { sb.append(t.substring(i + 1, i + 5).toInt(16).toChar()); i += 4 }; else -> sb.append(t[i]) }
                        } else sb.append(t[i])
                        i++
                    }
                    if (inList && depth == 2) sb.toString().takeIf { it.isNotBlank() }?.let { out += it }
                }
                c == '[' || c == '{' -> { depth++; if (depth == 2 && c == '[') { lists++; inList = lists == 1 } }
                c == ']' || c == '}' -> { if (depth == 2 && inList) return out; depth-- }
            }
            i++
        }
        return out
    }

    /** Something typed that looks like an address: one word with a dot or a slash. */
    fun looksAddress(q: String) = !q.trim().contains(' ') && (q.contains('.') || q.contains('/'))

    /** How well [q] fits a page: 3 its site starts with it, 2 a word of its title starts with it, 1 it's in the address. */
    fun fit(q: String, url: String, title: String): Int {
        val s = q.trim().lowercase(); if (s.isEmpty()) return 0
        val site = LinkKey.site(url)
        if (site.startsWith(s)) return 3
        val words = title.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.any { it.startsWith(s) } || (s.contains(' ') && title.lowercase().contains(s))) return 2
        if (url.lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.").contains(s)) return 1
        return 0
    }

    /** Firefox's frecency in short: each visit counts more the more recent it is. */
    fun frecency(visits: List<Long>, now: Long): Double = visits.sumOf { at ->
        val days = (now - at) / 86_400_000.0
        when { days <= 4 -> 100.0; days <= 14 -> 70.0; days <= 31 -> 50.0; days <= 90 -> 30.0; else -> 10.0 }
    }

    fun rank(q: String, tabs: List<OpenTab>, pages: List<Page>, engine: List<String>, now: Long = System.currentTimeMillis()): List<Item> {
        val typed = q.trim(); if (typed.isEmpty()) return emptyList()
        val address = looksAddress(typed); val words = typed.contains(' ')
        val out = ArrayList<Item>()
        val seen = HashSet<String>()
        // open tabs: going to one beats opening it again (R228's no double tabs)
        for (t in tabs) {
            val f = fit(typed, t.url, t.title); val key = LinkKey.same(t.url)
            if (f == 0 || key.isEmpty() || !seen.add(key)) continue
            out += Item(Kind.TAB, t.title.ifBlank { LinkKey.site(t.url) }, "Go to tab", t.url, LinkKey.site(t.url), t.index, f * 1.6 * (if (words) 0.7 else 1.0) + 1.0)
        }
        // pages you've been to, by address, best visited first
        pages.groupBy { LinkKey.same(it.url) }.forEach { (key, vs) ->
            if (key.isEmpty() || key in seen) return@forEach
            val last = vs.maxBy { it.at }; val f = fit(typed, last.url, last.title); if (f == 0) return@forEach
            seen += key
            val score = f * (1.0 + ln(1.0 + frecency(vs.map { it.at }, now) / 50.0)) * (if (words) 0.7 else 1.0) * (if (address) 1.3 else 1.0)
            out += Item(Kind.SITE, last.title.ifBlank { LinkKey.site(last.url) }, LinkKey.site(last.url), last.url, LinkKey.site(last.url), score = score)
        }
        // the engine's suggestions, in their own order; less when you're typing an address
        val lower = typed.lowercase()
        engine.filter { it.trim().lowercase() != lower }.distinctBy { it.lowercase() }.forEachIndexed { i, s ->
            out += Item(Kind.SEARCH, s, "", s, score = (2.6 - i * 0.35) * (if (address) 0.5 else 1.0) * (if (words) 1.2 else 1.0))
        }
        return out.sortedByDescending { it.score }
    }

    /** The [rows] to show: the best ones, but when you're typing words and the engine has ideas, its best one always gets
     *  the last row (your own pages never crowd it out completely). */
    fun choose(ranked: List<Item>, rows: Int, q: String): List<Item> {
        val top = ranked.take(rows)
        if (rows < 2 || looksAddress(q) || top.any { it.kind == Kind.SEARCH }) return top
        val best = ranked.firstOrNull { it.kind == Kind.SEARCH } ?: return top
        return top.dropLast(1) + best
    }
}
