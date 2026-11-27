package io.github.dakingeman.browserlab

/** R317-D: an address as a person reads it in the menu. */
object Addr {
    /** "https://m.youtube.com/watch?v=abc&pp=x" → "youtube.com › watch"; a site's front page is just the site; anything that
     *  isn't a web address (empty, a file, a search being typed) is left as it is. */
    fun short(url: String): String {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return url
        val rest = url.substringAfter("://")
        val host = rest.substringBefore('/').substringBefore('?').substringBefore('#').substringAfter('@').substringBefore(':').lowercase()
            .removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
        if (host.isEmpty()) return url
        val path = rest.substringAfter('/', "").substringBefore('?').substringBefore('#').trimEnd('/')
        if (path.isEmpty()) return host
        val parts = path.split('/').filter { it.isNotBlank() }.map { android.net.Uri.decode(it) }
        val said = if (parts.size <= 2) parts.joinToString(" \u203a ") else parts.first() + " \u203a \u2026 \u203a " + parts.last()
        return "$host \u203a $said"
    }

    /** R327-A: the tracking tags that only tell a site or an ad network where a click came from. Firefox removes these
     *  from addresses as pages open (GeckoPage); the same list is also taken off any address you copy or share. */
    val TRACKING = listOf(
        "fbclid", "gclid", "gbraid", "wbraid", "dclid", "msclkid", "mc_eid", "mc_cid", "igshid", "igsh", "yclid",
        "twclid", "ttclid", "li_fat_id", "_hsenc", "_hsmi", "__hssc", "__hstc", "__hsfp", "mkt_tok", "oly_anon_id",
        "oly_enc_id", "vero_id", "vero_conv", "wickedid", "s_cid", "_openstat", "srsltid", "epik", "rb_clickid")

    /** Extra tags taken off only when copying or sharing: campaign tags (utm_…) everywhere, plus a few sites' own
     *  "who shared this" tags. Never removed while browsing, because a few sites read them. */
    private val ON_SHARE = setOf("utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id", "utm_name")
    private val SITE = mapOf(
        "youtube.com" to setOf("pp", "si", "feature"), "youtu.be" to setOf("si", "feature"),
        "music.youtube.com" to setOf("si", "feature"), "open.spotify.com" to setOf("si"),
        "instagram.com" to setOf("igsh", "igshid"), "x.com" to setOf("s", "t"), "twitter.com" to setOf("s", "t"),
        "tiktok.com" to setOf("_r", "_t", "is_from_webapp", "sender_device"))

    /** The address with tracking tags removed, everything else left exactly as it was. Anything that isn't a web
     *  address comes back unchanged. */
    fun clean(url: String): String {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return url
        val hash = url.indexOf('#').let { if (it < 0) url.length else it }
        val q = url.indexOf('?').takeIf { it in 0 until hash } ?: return url
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfter('@').substringBefore(':').lowercase().removePrefix("www.").removePrefix("m.")
        val site = SITE[host] ?: SITE.entries.firstOrNull { host.endsWith("." + it.key) }?.value ?: emptySet()
        val parts = url.substring(q + 1, hash).split('&').filter { it.isNotEmpty() }
        val keep = parts.filter { p ->
            val k = android.net.Uri.decode(p.substringBefore('=')).lowercase()
            k !in TRACKING && k !in ON_SHARE && k !in site
        }
        if (keep.size == parts.size) return url
        return url.substring(0, q) + (if (keep.isEmpty()) "" else "?" + keep.joinToString("&")) + url.substring(hash)
    }
}
