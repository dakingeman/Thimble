package io.github.dakingeman.browserlab

/**
 * Notes from Thimble (R86, R87, built R103). Plain rules, no Android, so they are tested on their own:
 * - one note at a time;
 * - questions (things the site wants: a pop-up, a download) go first and wait; news queues behind them;
 * - the same note shows once per site per day;
 * - news leaves after [NEWS_MS]; a question nobody answers keeps the safe choice and leaves after [ASK_MS];
 * - the setting decides what shows at all: everything, only questions, or nothing (questions then simply take the safe choice).
 */
class Note(
    val key: String, val site: String, val title: String, val sub: String,
    val question: Boolean = false, val yes: String = "", val no: String = "",
    /** R106: Select answers yes at once (one press), for undo. */
    val oneTap: Boolean = false,
    /** R148: the mark in the card's tile (a Glyph kind); the Thimble mark when the note is about Thimble itself. */
    val glyph: Int = 0,
    /** R163: the sites this note is about (a closed tab's own icon, or a stack of them); empty = the glyph. */
    val hosts: List<String> = emptyList(),
    /** R166: an app's own icon (from the downloaded file) for the tile. */
    val pic: android.graphics.Bitmap? = null,
    /** R168: a note that shows something happening (a download, a check, the installer opening). It stays while it runs
     *  and goes when [Live.over] is set or another note takes its place with [Notes.swap]. */
    val live: Live? = null,
    /** R172: what happens when nobody answers (or the page changes); null = the usual "no". For a two-way choice where "no"
     *  is an action of its own (Open the site's page / Translate here), so waiting never picks one. */
    val lapse: (() -> Unit)? = null,
    /** R169: how long it stays, when not the usual (0). */
    val ms: Long = 0L,
    /** R289 (Emre: "a little difference when it's warranted… to avoid users from pressing something accidentally"): a choice
     *  that can't be undone. Amber instead of Pine, Select only steps onto it, and A must be held. */
    val careful: Boolean = false,
    /** R291 (Emre: "the button presses never cause any issues… always allows them to dismiss it"): one rule for every note.
     *  A does the main thing, X the second thing when there is one ([alt]), B always leaves it without doing anything. */
    val alt: String = "",
    val altAnswer: (() -> Unit)? = null,
    val answer: ((Boolean) -> Unit)? = null,
) {
    /** R194: the tab this note is about (a translate offer, what was kept out of a page); null = about Thimble itself
     *  (a download, an undo), which shows wherever you are. */
    var tab: Any? = null
    /** R252 (Emre: "make sure thumbnails appear in the pop ups when downloading images or videos"): the picture itself, filling
     *  the tile. It can arrive after the note is shown (read from the saved file). */
    var photo: android.graphics.Bitmap? = null
}

/** R168: what a live note shows right now. [part] 0..1 is how much is done; below 0 means "can't tell yet" (a moving sweep). */
class Live(var sub: String, var part: Float = -1f, /** R173: the longest line it may show, so the card is that wide from the start and never jumps */ val widest: String = "") {
    @Volatile var over = false
    /** Called every frame while shown, to bring [sub] and [part] up to date. */
    var pull: (() -> Unit)? = null
}

class Notes(var level: Int = ALL) {
    var shown: Note? = null; private set
    var shownAt = 0L; private set
    private val waiting = ArrayDeque<Note>()
    private val seen = HashSet<String>()
    val more get() = waiting.size

    /**
     * R194 (Emre: flicking through tabs, notes "appear in other pages where the note isn't relevant anymore"): a note about a
     * page belongs to that page's tab. Leave the tab and the note steps [aside], untouched; come back and it is there again,
     * with a fresh clock, questions first. News you already had time to read (1.5 s) is simply done.
     */
    var here: Any? = null; private set
    private val aside = ArrayList<Note>()
    private fun fits(n: Note) = n.tab == null || n.tab === here
    private fun safe(n: Note) { if (n.question) { val l = n.lapse; if (l != null) l() else n.answer?.invoke(false) } }
    private fun queue(n: Note) { if (n.question) waiting.add(waiting.indexOfFirst { !it.question }.let { if (it < 0) waiting.size else it }, n) else waiting.addLast(n) }
    /** The tab on screen is now [tab]. [alive] says whether a tab still exists (a closed tab's questions take the safe choice).
     *  Returns true when what is shown changed. */
    fun at(tab: Any?, now: Long, alive: (Any) -> Boolean = { true }): Boolean {
        if (tab === here) return false
        here = tab; var changed = false
        shown?.let { s -> if (!fits(s)) { if (s.question || s.live != null || now - shownAt < READ_MS) aside.add(s); shown = null; held = false; changed = true } }
        val away = waiting.filter { !fits(it) }; if (away.isNotEmpty()) { waiting.removeAll(away); aside.addAll(away) }
        val dead = aside.filter { t -> t.tab?.let { !alive(it) } == true }; if (dead.isNotEmpty()) { aside.removeAll(dead); dead.forEach { safe(it) } }
        while (aside.size > ASIDE_MAX) { val old = aside.firstOrNull { !it.question } ?: aside.first(); aside.remove(old); safe(old) }
        val back = aside.filter { fits(it) }; if (back.isNotEmpty()) { aside.removeAll(back); back.forEach { queue(it) } }
        val cur = shown
        if (cur == null) { next(now); if (shown != null) changed = true }
        else if (!cur.question && cur.live == null) waiting.firstOrNull { it.question }?.let { q -> waiting.remove(q); waiting.addFirst(cur); shown = q; shownAt = now; changed = true }
        return changed
    }

    /** Returns true if the note will be shown (now or later). */
    fun post(n: Note, now: Long, day: Long): Boolean {
        if (level == OFF || (level == QUESTIONS && !n.question)) { n.answer?.invoke(false); return false }
        if (!n.question && !seen.add("${n.key}|${n.site}|$day")) return false
        if (!fits(n)) { aside.add(n); return true }      // R194: about another tab: it waits there
        val cur = shown
        when {
            cur == null -> { shown = n; shownAt = now }
            n.question && !cur.question -> { waiting.addFirst(cur); shown = n; shownAt = now }   // news steps aside for a question
            n.question -> waiting.add(waiting.indexOfFirst { !it.question }.let { if (it < 0) waiting.size else it }, n)
            else -> waiting.addLast(n)
        }
        return true
    }

    /** Call every frame. Returns true when what is shown changed. */
    fun tick(now: Long): Boolean {
        val cur = shown ?: return false
        cur.live?.let { l -> if (!l.over) return false; next(now); return true }      // R168: runs as long as the thing it shows
        if (now - shownAt < (if (held) maxOf(limit(cur), HELD_MS) else limit(cur))) return false
        if (cur.question) { val l = cur.lapse; if (l != null) l() else cur.answer?.invoke(false) }          // nobody answered: the safe choice stands
        next(now); return true
    }

    /** R149: how long a note stays. News 4 s (Material's shortest), one-press notes (Undo, Install) 6 s, questions 8 s. */
    fun limit(n: Note) = when { n.ms > 0L -> n.ms; !n.question -> NEWS_MS; n.oneTap -> TAP_MS; else -> ASK_MS }
    /** R149: how much of the note's time is left, 1 to 0; drawn as a quiet line on notes you can act on. */
    fun left(now: Long): Float { val n = shown ?: return 0f; return (1f - (now - shownAt).toFloat() / limit(n)).coerceIn(0f, 1f) }

    /** The answer may [swap] in what comes next (R168: Download becomes the download's own live note in the same card). */
    /** R291: the note's second action (X); then the next note, as with A or B. */
    fun answerAlt(now: Long) { val cur = shown ?: return; cur.altAnswer?.invoke(); if (shown === cur) next(now) }
    fun answer(yes: Boolean, now: Long) { val cur = shown ?: return; cur.answer?.invoke(yes); if (shown === cur) next(now) }

    /**
     * R168: [n] takes [old]'s place, the same card changing what it says (no slide out and in, so nothing goes blank between
     * "Download" and "Downloading", or "Downloading" and "Install"). If [old] is no longer anywhere, [n] is posted as usual.
     */
    fun swap(old: Note?, n: Note, now: Long, day: Long): Boolean {
        if (old != null && n.tab == null) n.tab = old.tab      // R194: what takes a note's place is about the same tab
        if (old != null && shown === old) { shown = n; shownAt = now; return true }
        val i = if (old == null) -1 else waiting.indexOf(old)
        if (i >= 0) { waiting[i] = n; return true }
        val k = if (old == null) -1 else aside.indexOf(old)
        if (k >= 0) { aside[k] = n; return true }
        return post(n, now, day)
    }

    /** Something only the page can show is gone (the page changed): its waiting questions take the safe choice. */
    /** R168: live notes (a download still running) stay: they're about Thimble, not the page. */
    fun clear(now: Long) {
        fun drop(n: Note) { if (n.question) { val l = n.lapse; if (l != null) l() else n.answer?.invoke(false) } }
        shown?.let { drop(it) }; waiting.forEach { drop(it) }
        val keep = waiting.filter { it.live != null }; waiting.clear(); waiting.addAll(keep)
        if (shown?.live == null) { shown = waiting.removeFirstOrNull(); shownAt = now }
    }

    private fun next(now: Long) {
        var n: Note? = null
        while (waiting.isNotEmpty()) { val w = waiting.removeFirst(); if (fits(w)) { n = w; break } else aside.add(w) }
        shown = n; shownAt = now; held = false
    }

    /** R191: stepping onto a question (Select) gives it a fresh clock and a long one: it doesn't leave while you're choosing.
     *  Stepping off again gives it its usual time back. */
    var held = false; private set
    fun hold(on: Boolean, now: Long) { if (on == held) return; held = on; if (shown != null) shownAt = now }

    companion object {
        const val ALL = 0; const val QUESTIONS = 1; const val OFF = 2
        const val NEWS_MS = 4000L; const val TAP_MS = 6000L; const val ASK_MS = 8000L; const val HELD_MS = 30_000L
        /** R194: news seen this long is read; no more than this many notes wait with other tabs. */
        const val READ_MS = 1500L; const val ASIDE_MAX = 12
    }
}
