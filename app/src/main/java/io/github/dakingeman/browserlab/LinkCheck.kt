package io.github.dakingeman.browserlab

import android.net.Uri

/**
 * R160-F (Emre: a link check that "can adapt to certain information and is contextual and smart and actually useful"):
 * what Thimble can tell about a link before you open it, worked out on the device in well under a millisecond. Nothing is
 * sent anywhere; Firefox's Safe Browsing list still checks the page as it opens (and shows the kept-out page).
 *
 * The verdict sets how much the hold-A link menu says: [Level.CLEAR] one quiet line, [Level.LOOK] one sentence why,
 * [Level.DANGER] the safe choice first. Only the single most important finding is shown as the sentence; the rest wait in
 * "More about this link".
 */
object LinkCheck {
    /** NOTE: worth knowing, not a warning (an app download from a normal site): grey, never amber, so amber keeps its meaning. */
    enum class Level { CLEAR, NOTE, LOOK, DANGER }
    /** One finding: [short] goes after the site name ("a short link"), [why] is the plain sentence, [ok] for the passed list. */
    class Finding(val level: Level, val short: String, val why: String)
    /** R161: one chip in "More about this link": a word or two and how it went (1 passed, 0 unknown or neutral, -1 failed). */
    class Chip(val label: String, val state: Int)
    class Result(val url: String, val host: String, val level: Level, val findings: List<Finding>, val passed: List<String>,
                 val shortener: Boolean, val download: String?, val chips: List<Chip> = emptyList()) {
        val top get() = findings.maxByOrNull { it.level.ordinal }
    }

    private val shorteners = setOf("bit.ly", "t.co", "tinyurl.com", "goo.gl", "ow.ly", "is.gd", "buff.ly", "rebrand.ly", "cutt.ly",
        "shorturl.at", "rb.gy", "t.ly", "tiny.cc", "s.id", "lnkd.in", "trib.al", "shorte.st", "adf.ly", "bl.ink", "v.gd", "qr.ae", "short.gy")
    /** Brands people get tricked with, and the addresses that really are theirs. */
    private val brands = mapOf(
        "paypal" to listOf("paypal.com", "paypal.me"), "google" to listOf("google.com", "google.at", "google.de", "googleusercontent.com", "youtube.com", "gstatic.com"),
        "apple" to listOf("apple.com", "icloud.com"), "amazon" to listOf("amazon.com", "amazon.de", "amazon.co.uk", "amazon.at", "amazonaws.com"),
        "microsoft" to listOf("microsoft.com", "live.com", "office.com", "outlook.com", "microsoftonline.com", "xbox.com"),
        "netflix" to listOf("netflix.com"), "facebook" to listOf("facebook.com", "fb.com", "meta.com"), "instagram" to listOf("instagram.com"),
        "whatsapp" to listOf("whatsapp.com", "whatsapp.net"), "steam" to listOf("steampowered.com", "steamcommunity.com", "steamdeck.com"),
        "github" to listOf("github.com", "github.io", "githubusercontent.com"), "dropbox" to listOf("dropbox.com"), "ebay" to listOf("ebay.com", "ebay.de", "ebay.at"),
        "nintendo" to listOf("nintendo.com", "nintendo.net"), "playstation" to listOf("playstation.com", "sony.com"), "discord" to listOf("discord.com", "discord.gg", "discordapp.com"),
        "binance" to listOf("binance.com"), "coinbase" to listOf("coinbase.com"), "revolut" to listOf("revolut.com"), "spotify" to listOf("spotify.com"))
    private val names = mapOf("paypal" to "PayPal", "github" to "GitHub", "whatsapp" to "WhatsApp", "playstation" to "PlayStation", "ebay" to "eBay")
    private fun nice(b: String) = names[b] ?: b.replaceFirstChar { it.uppercase() }
    private val appFiles = mapOf("apk" to "an Android app", "xapk" to "an Android app", "apks" to "an Android app", "exe" to "a Windows program",
        "msi" to "a Windows installer", "bat" to "a Windows script", "scr" to "a Windows program", "dmg" to "a Mac app", "jar" to "a Java program")

    /** The part of a host people read as "the site" (bbc.co.uk, not news.bbc.co.uk). */
    fun site(host: String): String {
        val p = host.split('.').filter { it.isNotEmpty() }
        if (p.size <= 2) return host
        val two = p.takeLast(2).joinToString(".")
        return if (p[p.size - 2].length <= 3 && p.last().length == 2) p.takeLast(3).joinToString(".") else two
    }

    /** Undo the usual look-alike swaps (paypa1 → paypal, rn → m), to see which brand a name is pretending to be. */
    private fun plain(s: String) = s.replace("rn", "m").replace("vv", "w").map { when (it) { '0' -> 'o'; '1' -> 'l'; '3' -> 'e'; '4' -> 'a'; '5' -> 's'; '7' -> 't'; '!' -> 'i'; else -> it } }.joinToString("")

    fun check(url: String, linkText: String?, pageHost: String?): Result {
        val u = try { Uri.parse(url) } catch (_: Exception) { null }
        val host = (u?.host ?: "").lowercase().removeSuffix(".")
        val bare = host.removePrefix("www.")
        val st = site(bare)
        val f = ArrayList<Finding>(); val ok = ArrayList<String>()

        // 1. letters that only look like ours (internationalised names written in another alphabet)
        if (host.split('.').any { it.startsWith("xn--") }) f += Finding(Level.DANGER, "letters that look alike",
            "Its name uses look-alike letters from another alphabet.")
        // 2. a brand's name on a site that isn't the brand's
        val raw = st.substringBeforeLast('.').substringBeforeLast('.').ifEmpty { st.substringBefore('.') }
        val label = plain(raw); val swapped = label != raw
        // a brand counts as a whole word (paypal-login, paypal) or with swapped letters (paypa1), never inside another word (pineapple)
        fun named(b: String) = Regex("(^|[-.])$b([-.]|$)").containsMatchIn(label) || (swapped && label.contains(b))
        val all = plain(bare)
        for ((brand, real) in brands) {
            val isReal = real.any { r -> bare == r || bare.endsWith(".$r") }
            if (isReal) { ok += "The real ${nice(brand)} site"; break }
            val name = nice(brand)
            if (named(brand) && !st.startsWith(brand + ".")) {
                f += Finding(Level.DANGER, "not $name", if (plain(st) != st) "Looks like $name, but it’s $st."
                    else "Uses $name’s name, but it’s $st."); break
            }
            if (Regex("(^|\\.)$brand\\.").containsMatchIn(all) && !named(brand)) {
                f += Finding(Level.DANGER, "not $name", "$name’s name is only in front. It’s really $st."); break
            }
        }
        // 3. a link whose words show a different site from where it goes
        // only when the link's words are themselves an address ("paypal.com", "https://my-bank.at/login"), not any text with a dot
        val shown = linkText?.trim()?.lowercase()?.let { Regex("""(?:https?://)?(?:www\.)?((?:[a-z0-9-]+\.)+[a-z]{2,})(?:[/:?#]\S*)?""").matchEntire(it)?.groupValues?.get(1) }
        if (shown != null && shown.contains('.') && site(shown) != st && !bare.endsWith(shown)) f += Finding(Level.LOOK, "goes somewhere else",
            "Says ${site(shown)}, goes to $st.")
        // 4. a short link hides where it goes
        val short = st in shorteners || bare in shorteners
        if (short) f += Finding(Level.LOOK, "a short link", "Short links hide where they go.")
        // 5. a bare number as the address
        if (Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(bare) || bare.startsWith("[")) f += Finding(Level.LOOK, "no site name",
            "A number instead of a site name.")
        // 6. an app or program, not a page
        val ext = (u?.lastPathSegment ?: "").substringAfterLast('.', "").lowercase()
        val download = appFiles[ext]
        if (download != null) f += Finding(Level.NOTE, download, "Install only from sites you trust.")
        // 7. no secure connection
        if (u?.scheme == "http") f += Finding(Level.LOOK, "not secure", "Not encrypted. Don’t type passwords there.")
        else ok += "Secure connection"
        if (f.none { it.short.startsWith("not ") }) ok += "No look-alike name"
        if (shown == null || site(shown) == st) ok += "Goes where it says"
        if (pageHost != null && site(pageHost) == st) ok += "Same site as this page"

        val level = f.maxOfOrNull { it.level } ?: Level.CLEAR
        // R161 (Emre: "a very small snapshot"): the same three checks for every link, so the eye learns where to look
        val fake = f.any { it.short.startsWith("not ") || it.short == "letters that look alike" || it.short == "no site name" }
        val chips = listOf(
            Chip("Secure", if (u?.scheme == "http") -1 else 1),
            Chip("Real name", if (fake) -1 else 1),
            Chip(if (short) "Hidden address" else "Honest link", when { f.any { it.short == "goes somewhere else" } -> -1; short -> 0; else -> 1 }))
        return Result(url, bare.ifEmpty { url }, level, f.sortedByDescending { it.level.ordinal }, ok, short, download, chips)
    }
}
