package io.github.dakingeman.browserlab

import android.content.Context

/**
 * R260 (R260-1 D, Emre: "D I guess if it is the most stable and intuitive for users"): what a site may use.
 * Location, the microphone and the camera are asked with a question in the middle, right after you pressed something on
 * the page; notifications (and anything a site asks for without a press) wait quietly in This site until you answer.
 * An answer of "Always" is kept per site; "Not now" three times turns into Never. Private tabs keep nothing.
 */
object Perms {
    const val LOCATION = "location"; const val MIC = "microphone"; const val CAMERA = "camera"; const val BOTH = "camera and microphone"
    const val NOTIFY = "notifications"
    /** The three answers, in the order the question shows them. */
    const val ONCE = 0; const val ALWAYS = 1; const val NOT_NOW = 2
    /** The question went away without you (the tab closed, the page changed): nothing is kept. */
    const val DROPPED = -2
    /** "Not now" this many times and the site stops asking. */
    const val NOS = 3

    fun title(kind: String) = when (kind) {
        LOCATION -> "Use your location?"; MIC -> "Use your microphone?"; CAMERA -> "Use your camera?"
        BOTH -> "Use your camera and microphone?"; else -> "Send you notifications?" }
    fun sub(kind: String) = when (kind) {
        LOCATION -> "Roughly where you are"; NOTIFY -> "Only while its tab is open"; else -> "Only while this tab is open" }
    /** What the waiting note and This site say: "Wants your location". */
    fun wants(kind: String) = if (kind == NOTIFY) "Wants to send notifications" else "Wants your $kind"
    /** A few words for a note or a card: "Location", "Notifications". */
    fun name(kind: String) = kind.replaceFirstChar { it.uppercase() }
    /** The kinds a request stands for: camera and microphone together are two answers kept. */
    fun parts(kind: String) = if (kind == BOTH) listOf(CAMERA, MIC) else listOf(kind)

    private fun prefs(c: Context) = c.getSharedPreferences("site_perms", Context.MODE_PRIVATE)
    private fun key(host: String, kind: String) = "$host|$kind"

    /** "always", "never" or "ask". Camera and microphone together are only "always" when both are. */
    fun state(c: Context, host: String, kind: String): String {
        val s = parts(kind).map { prefs(c).getString(key(host, it), "") ?: "" }
        return when { s.all { it == "always" } -> "always"; s.any { it == "never" } -> "never"; else -> "ask" }
    }

    /** Keeps an answer and says what it means now: true when the site may use it this time. */
    fun answer(c: Context, host: String, kind: String, a: Int, private: Boolean): Boolean {
        if (a == DROPPED) return false
        if (private || host.isEmpty()) return a == ONCE || a == ALWAYS
        val e = prefs(c).edit()
        for (k in parts(kind)) {
            val was = prefs(c).getString(key(host, k), "") ?: ""
            when (a) {
                ALWAYS -> e.putString(key(host, k), "always")
                ONCE -> if (was.startsWith("no")) e.remove(key(host, k))
                else -> { val n = (was.removePrefix("no").toIntOrNull() ?: 0) + 1; e.putString(key(host, k), if (n >= NOS) "never" else "no$n") }
            }
        }
        e.apply()
        return a == ONCE || a == ALWAYS
    }

    /** What this site has been allowed or refused for good, for This site's card. */
    fun kept(c: Context, host: String): List<Pair<String, String>> = listOf(LOCATION, MIC, CAMERA, NOTIFY).mapNotNull { k ->
        when (prefs(c).getString(key(host, k), "")) { "always" -> k to "Allowed"; "never" -> k to "Blocked"; else -> null } }

    /** Forget every answer for this site (Reset this site, Forget this site). */
    fun reset(c: Context, host: String) {
        val e = prefs(c).edit(); prefs(c).all.keys.filter { it.startsWith("$host|") }.forEach { e.remove(it) }; e.apply()
    }
}
