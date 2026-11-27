package io.github.dakingeman.browserlab

/**
 * R236 groundwork (R235: Emre's idea from Zen, "always open certain domains in certain groups so things get auto routed").
 * Your own tab groups and the sites that always open in them. Plain rules, no Android, tested on their own.
 * Not shown anywhere yet: the screens wait for Emre's picks on the R236 mock-ups.
 */
object Groups {
    class Group(val id: String, var name: String, var icon: String, val sites: MutableList<String> = mutableListOf())

    /** R234-I2 (Emre: "3. A"): the icon set, by its small headings, in the order the picker shows it (Lucide names). */
    val ICONS: List<Pair<String, List<String>>> = listOf(
        "Play" to listOf("gamepad-2", "joystick", "trophy", "swords", "dice-5", "map"),
        "Learn" to listOf("scroll-text", "library", "lightbulb", "graduation-cap", "newspaper", "book-image"),
        "Watch and listen" to listOf("tv", "film", "music", "headphones", "mic"),
        "Shop and money" to listOf("shopping-cart", "tag", "wallet", "package"),
        "People" to listOf("message-circle", "users", "heart", "mail"),
        "Life" to listOf("house", "utensils", "paw-print", "sprout", "car", "plane"),
        "Make and work" to listOf("briefcase", "code", "palette", "wrench", "calendar", "star"))

    /** R236-G1: ready names, one press each, their icon with them. */
    val READY = listOf("Watch" to "tv", "Games" to "gamepad-2", "Guides" to "scroll-text", "News" to "newspaper",
        "Shopping" to "shopping-cart", "Music" to "music", "Reading" to "book-image", "Work" to "briefcase")

    /** The group a name would get its icon from, or the gamepad (Thimble lives on handhelds) for a name of your own. */
    fun iconFor(name: String) = READY.firstOrNull { it.first.equals(name.trim(), ignoreCase = true) }?.second ?: "gamepad-2"

    /** The group [url] always opens in, or null. "youtube.com" also takes m.youtube.com and music.youtube.com;
     *  when two rules fit, the longer one wins (music.youtube.com before youtube.com). */
    fun route(url: String?, groups: List<Group>): Group? {
        val (host, path) = where(url) ?: return null
        return groups.flatMap { g -> g.sites.map { s -> s to g } }
            .filter { (s, _) -> fits(s, host, path.lowercase()) }
            .maxByOrNull { it.first.length }?.second
    }
    /** R309: a rule is a site ("github.com") or a part of one ("github.com/ImranR98/Obtainium"); a part fits its own pages only. */
    private fun fits(rule: String, host: String, path: String): Boolean {
        val h = rule.substringBefore('/'); val p = rule.substringAfter('/', "").lowercase()
        if (!(host == h || host.endsWith(".$h"))) return false
        if (p.isEmpty()) return true
        return path == "/$p" || path.startsWith("/$p/")
    }
    /** A page's site and path, the way rules see it. R311: a YouTube video is /watch/<id> however it's linked
     *  (watch?v=, youtu.be, with a time or a playlist after it), so one video can have its own rule. */
    private fun where(url: String?): Pair<String, String>? {
        var host = hostOf(url) ?: return null
        val rest = (url ?: "").substringAfter("://").substringAfter('/', "")
        var path = "/" + rest.substringBefore('?').substringBefore('#').trim('/')
        val query = rest.substringAfter('?', "").substringBefore('#')
        if (host == "youtu.be") { host = "youtube.com"; path = "/watch" + path.takeIf { it != "/" }.orEmpty() }
        else if ((host == "youtube.com" || host.endsWith(".youtube.com")) && path == "/watch")
            query.split('&').firstOrNull { it.startsWith("v=") }?.removePrefix("v=")?.takeIf { it.isNotEmpty() }?.let { path = "/watch/$it" }
        return host to path
    }

    /**
     * R312 (Emre: "a specific tab, like that unique URL … or the whole website, like all of Wikipedia or all of YouTube"): the
     * smaller choice next to "All of the site" is the page itself, on every site alike (a Wikipedia article, a repo, a video;
     * a YouTube video is its own page, however it's linked). null on a site's front page, where there is nothing smaller.
     */
    fun part(url: String?): Pair<String, String>? {
        val (host, path) = where(url) ?: return null
        if (path.trim('/').isEmpty()) return null
        return "$host${path.trimEnd('/')}" to PAGE
    }
    const val PAGE = "this page"
    /** R317: a rule as a person reads it in a list: the site, or the site and the end of the page ("github.com › Obtainium"),
     *  never a whole address. */
    fun said(rule: String): String {
        val h = rule.substringBefore('/'); val p = rule.substringAfter('/', "")
        if (p.isEmpty()) return h
        val last = p.trimEnd('/').substringAfterLast('/').let { if (h == "youtube.com" && p.startsWith("watch/")) "a video" else it }
        return "$h \u203a ${if (last.length > 24) last.take(23) + "\u2026" else last}"
    }


    /** R289: pages where you sign in somewhere. They stay in the tab that opened them, so the sign-in comes back to it. */
    private val signInHosts = setOf("accounts.google.com", "login.microsoftonline.com", "login.live.com", "appleid.apple.com", "id.apple.com",
        "auth0.com", "login.yahoo.com", "discord.com/oauth2", "steamcommunity.com/openid", "id.twitch.tv", "api.twitter.com", "x.com/i/oauth2")
    private val signInPath = Regex("(?i)/(login|log-in|signin|sign-in|sign_in|oauth2?|openid|authorize|authorise|auth|sso|saml2?|session|sessions|connect/authorize)(/|\\?|$|\\.)")
    fun signIn(url: String): Boolean {
        val host = hostOf(url) ?: return false
        val path = url.substringAfter("://").substringAfter('/', "").let { "/$it" }
        if (signInHosts.any { s -> if ('/' in s) "$host$path".startsWith(s.removePrefix("www.")) else host == s || host.endsWith(".$s") }) return true
        if (host.startsWith("login.") || host.startsWith("auth.") || host.startsWith("sso.") || host.startsWith("accounts.")) return true
        return signInPath.containsMatchIn(path.substringBefore('#'))
    }

    /** "Always open [site] in [to]": a site belongs to one group at a time, so it leaves any other. */
    fun always(site: String, to: Group, groups: List<Group>) {
        val s = rule(site) ?: return
        groups.forEach { it.sites.remove(s) }
        to.sites.add(s)
    }

    /** R309: a rule as it is kept: a full address gives its site; "github.com/ImranR98/Obtainium" (no scheme) keeps its part. */
    fun rule(site: String): String? {
        val t = site.trim()
        if ("://" in t || '/' !in t) return clean(t)
        // R311: typed with a path, it is read like an address, so "youtu.be/abc" and "youtube.com/watch?v=abc" are one video
        val (h, path) = where("https://$t") ?: return null
        val p = path.trim('/').replace(",", "").replace(SEP.toString(), "")
        return if (p.isEmpty()) h else "$h/$p"
    }
    /** The plain site of an address or a typed site: no scheme, no www. or m., lower case. */
    fun clean(site: String): String? = hostOf(if ("://" in site) site else "https://$site")

    private fun hostOf(url: String?): String? {
        val u = url?.trim() ?: return null
        val rest = u.substringAfter("://", "").ifEmpty { return null }
        val h = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringAfter('@').substringBefore(':').lowercase()
        if (h.isEmpty() || '.' !in h) return null
        return h.removePrefix("www.").removePrefix("m.")
    }

    /** Saved as one line per group: id, name, icon, sites, split by a character a name can't hold. */
    private const val SEP = '\u001f'
    fun save(groups: List<Group>): String = groups.joinToString("\n") { g ->
        listOf(g.id, g.name.replace(SEP, ' ').replace('\n', ' '), g.icon, g.sites.joinToString(",")).joinToString(SEP.toString()) }
    fun load(text: String?): MutableList<Group> {
        val seen = HashSet<String>()
        return (text ?: "").lines().filter { it.isNotBlank() }.mapNotNull { l ->
            val p = l.split(SEP); if (p.size < 4) null else {
                // R239: two groups made in the same millisecond once shared an id; the later one gets its own (its tabs stay with the first)
                var id = p[0]; var k = 2; while (!seen.add(id)) id = "${p[0]}-${k++}"
                Group(id, p[1], p[2], p[3].split(',').filter { it.isNotBlank() }.toMutableList()) } }.toMutableList()
    }
    /** R239: an id no group has yet. */
    fun freshId(groups: List<Group>, now: Long): String { var n = now; while (groups.any { it.id == "g$n" }) n++; return "g$n" }
}
