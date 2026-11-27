package io.github.dakingeman.browserlab

import org.json.JSONObject

/**
 * R247 (R246-S1 to S3): a picture or a video found under A, and what the hold-A menu says about it before you press.
 * [kind] is "pic", "vid" (one file that can be saved) or "stream" (sent in small pieces: can't be saved). [src] is the best
 * version the site has; [show] the one on screen (for the small picture in the card).
 */
class Media(val kind: String, val src: String, val show: String, var w: Int, var h: Int, val many: Boolean, var fmt: String,
            val dur: Int, val link: String, val alt: String) {
    var bytes = 0L
    /** Where it sits on screen, as parts of the window (left, top, width, height); null when not known. */
    var box: FloatArray? = null

    /** "Picture" or "Video", then what you'd get: "2400 × 1600", "1080p · 2:14", "can't be saved". */
    val kindWord get() = if (kind == "pic") "Picture" else "Video"
    val detail: String get() = when (kind) {
        "pic" -> if (w > 0 && h > 0) "$w × $h" else ""
        "vid" -> listOf(quality(w, h), time(dur)).filter { it.isNotEmpty() }.joinToString(" · ")
        else -> "can’t be saved"
    }
    /** The second line: where the size comes from, the kind of file, how big. Never empty. */
    fun second(host: String): String = when (kind) {
        "stream" -> "This site sends it in small pieces"
        else -> listOf(if (kind == "pic" && many) "The biggest this site has" else "", fmt, if (!(kind == "pic" && many) && bytes > 0) size(bytes) else "")
            .filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { if (host.isNotEmpty()) "From $host" else "From this page" }
    }

    companion object {
        fun from(o: JSONObject) = Media(o.optString("kind", "pic"), o.optString("src"), o.optString("show"), o.optInt("w"), o.optInt("h"),
            o.optInt("many") == 1, o.optString("fmt"), o.optInt("dur"), o.optString("link"), o.optString("alt")).apply {
            o.optJSONArray("box")?.takeIf { it.length() == 4 }?.let { a -> box = FloatArray(4) { a.optDouble(it, 0.0).toFloat() } } }
        /** What the engine says on its own (when the page's script couldn't look): only the address is known. */
        fun pic(u: String) = Media("pic", u, u, 0, 0, false, fmtOf(u), 0, "", "")
        fun video(u: String) = if (u.startsWith("http") && !Regex("\\.(m3u8|mpd)([?#]|$)", RegexOption.IGNORE_CASE).containsMatchIn(u))
            Media("vid", u, "", 0, 0, false, fmtOf(u), 0, "", "") else Media("stream", "", "", 0, 0, false, "", 0, "", "")

        fun fmtOf(u: String): String = when (Regex("\\.([a-z0-9]{2,5})([?#]|$)", RegexOption.IGNORE_CASE).find(u.substringBefore('#'))?.groupValues?.get(1)?.lowercase()) {
            "jpg", "jpeg" -> "JPEG"; "png" -> "PNG"; "webp" -> "WebP"; "gif" -> "GIF"; "avif" -> "AVIF"
            "mp4", "m4v" -> "MP4"; "webm" -> "WebM"; "mov" -> "MOV"; "ogv" -> "Ogg"; else -> ""
        }
        /** 1080p, 720p, 4K: the short side of the picture (a phone video stood on end is still 1080p). */
        fun quality(w: Int, h: Int): String { val p = if (w > 0 && h > 0) minOf(w, h) else h; return when { p <= 0 -> ""; p >= 2100 -> "4K"; else -> "${p}p" } }
        fun time(s: Int): String = when { s <= 0 -> ""; s >= 3600 -> "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60); else -> "%d:%02d".format(s / 60, s % 60) }
        fun size(b: Long): String = when { b >= 10L shl 20 -> "${(b + (1L shl 19)) shr 20} MB"; b >= 1L shl 20 -> "%.1f MB".format(java.util.Locale.ROOT, b / 1048576.0); else -> "${((b + 1023) / 1024).coerceAtLeast(1)} KB" }
    }
}
