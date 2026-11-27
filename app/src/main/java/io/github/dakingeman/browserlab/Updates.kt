package io.github.dakingeman.browserlab

/**
 * R286 (Emre: "1. A"): once a day Thimble asks GitHub whether a newer Thimble is out, and a quiet note offers it.
 * Only the question "what is the newest release?" goes to GitHub; nothing about you or your browsing.
 * Plain rules here (no Android), so they are tested on their own.
 */
object Updates {
    const val REPO = "dakingeman/thimble"
    const val API = "https://api.github.com/repos/$REPO/releases/latest"
    /** A day, give or take: at most one question to GitHub in this time. */
    const val EVERY_MS = 20L * 60 * 60 * 1000
    /** "Later" brings the same version back after this long, not every day. */
    const val LATER_MS = 3L * 24 * 60 * 60 * 1000

    class Release(val version: String, val page: String, val files: List<ApkHelp.Item>)

    /** "v1.2.0", "1.2", "Thimble 1.2" → [1, 2, 0]; empty when there is no number (a preview or lab build). */
    fun parts(v: String): List<Int> {
        val m = Regex("(\\d+(?:\\.\\d+)*)").find(v.trim()) ?: return emptyList()
        return m.value.split('.').map { it.toIntOrNull() ?: 0 }
    }

    /** True when [got] is a later version than [have]. Builds without a version number (previews, lab) never ask. */
    fun newer(have: String, got: String): Boolean {
        val a = parts(have); val b = parts(got)
        if (a.isEmpty() || b.isEmpty() || !have.trim().first().let { it.isDigit() || it == 'v' }) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return y > x
        }
        return false
    }

    /** Time to ask GitHub again? */
    fun due(lastAsked: Long, now: Long) = lastAsked <= 0L || now - lastAsked >= EVERY_MS || now < lastAsked

    /** Show the note for [version] now? Once per version, again after "Later" has had its time. */
    fun offer(version: String, seenVersion: String, seenAt: Long, now: Long) =
        version != seenVersion || now - seenAt >= LATER_MS || now < seenAt

    /** GitHub's answer (the "latest release" JSON) → the release, or null when it can't be read or has no app file. */
    fun read(json: String): Release? = try {
        val o = org.json.JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) null else {
            val tag = o.optString("tag_name").ifEmpty { o.optString("name") }
            val assets = o.optJSONArray("assets")
            val files = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
                .filter { it.optString("name").endsWith(".apk", true) }
                .map { ApkHelp.Item(it.optString("browser_download_url"), it.optString("name"), size(it.optLong("size"))) }
            if (tag.isEmpty() || files.isEmpty()) null else Release(tag.removePrefix("v").removePrefix("V"), o.optString("html_url"), files)
        }
    } catch (_: Exception) { null }

    fun size(bytes: Long): String = when {
        bytes <= 0L -> ""
        bytes >= 1_000_000L -> "%.1f MB".format(java.util.Locale.ROOT, bytes / 1_000_000.0)
        else -> "${(bytes + 999) / 1000} KB"
    }

    /** Asks GitHub (call off the main thread). Null on any trouble: no internet, GitHub busy, no release yet. */
    fun fetch(): Release? = try {
        val c = java.net.URL(API).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Thimble")
        try { if (c.responseCode == 200) read(c.inputStream.bufferedReader().use { it.readText() }) else null } finally { c.disconnect() }
    } catch (_: Exception) { null }
}

/**
 * R286 (Emre: "2. A"): when Thimble closes by itself, what went wrong is kept on the device, and the next start offers to
 * copy it for a bug report. Nothing is sent anywhere. Web addresses and file paths are taken out first.
 */
object CrashNote {
    const val FILE = "last-crash.txt"
    private const val MAX = 6000

    fun clean(s: String): String = s
        .replace(Regex("(?i)\\b(https?|file|content|blob|data|moz-extension|resource)://\\S+"), "<address>")
        .replace(Regex("/(storage|sdcard|data/user|data/data)/\\S+"), "<file>")
        .replace(Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+"), "<email>")

    /** R289: GitHub's new-issue page with the title and the report filled in. GitHub takes about 8000 letters in an address,
     *  so the report is cut to fit (the top of what went wrong is what matters). */
    fun issueUrl(repo: String, report: String): String {
        val first = report.lines().getOrNull(1)?.substringBefore(':')?.substringAfterLast('.')?.trim().orEmpty().ifEmpty { "a crash" }
        val title = "Crash: $first"
        fun enc(x: String) = java.net.URLEncoder.encode(x, "UTF-8").replace("+", "%20")
        var body = report.take(3000)
        fun make(b: String) = "https://github.com/$repo/issues/new?title=${enc(title)}&body=${enc("**What happened**\nThimble closed by itself.\n\n**What I was doing**\n\n\n**Details**\n```\n$b\n```")}"
        var u = make(body)
        while (u.length > 7500 && body.length > 200) { body = body.take(body.length - 300); u = make(body) }
        return u
    }

    /** The report as it is copied: a short header (version, Android, device, time), then what went wrong. */
    fun report(version: String, android: String, device: String, timeUtc: String, trace: String): String {
        val head = "Thimble $version · Android $android · $device · $timeUtc\n"
        return (head + clean(trace)).take(MAX)
    }
}
