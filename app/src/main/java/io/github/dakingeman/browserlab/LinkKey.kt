package io.github.dakingeman.browserlab

/**
 * R228 (R227-B and G): what counts as "the same page" and "the same site", for no double tabs and for site apps.
 * Plain Java so the tests can check it.
 */
object LinkKey {
    private fun parts(u: String): java.net.URI? = try { java.net.URI(u.substringBefore('#').replace(" ", "%20")) } catch (_: Exception) { null }
    /** Thimble's own pages (the start page) and anything that isn't a web address count as no site. */
    fun isWeb(u: String?) = u != null && (u.startsWith("http://") || u.startsWith("https://")) && !u.contains("://127.0.0.1") && !u.contains("start.html")
    /** A site as people mean it: its host, without "www." or "m." */
    fun site(u: String?): String = if (!isWeb(u)) "" else (parts(u!!)?.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
    /** The same page, whatever http/https, "www.", a last slash or the part after # say. "" for no site. */
    fun same(u: String?): String {
        if (!isWeb(u)) return ""
        val p = parts(u!!) ?: return u
        return site(u) + (p.rawPath ?: "").removeSuffix("/") + (p.rawQuery?.let { "?$it" } ?: "")
    }
}
