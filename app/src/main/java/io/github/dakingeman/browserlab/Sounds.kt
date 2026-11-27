package io.github.dakingeman.browserlab

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock

/**
 * R302 (Emre: "B is the best i think"): Thimble's one sound set, R301-B "Glass, small steps". Nine short sounds, made and
 * measured in tools/thimble_sounds.py (Browser Lab\sound), loaded once into memory so every press is heard in the same frame. They follow the media volume, as Inlay's do.
 *
 * Rules (R296–R301): nothing for the pointer touching links or for scrolling; Move is the quietest and plays one of four takes
 * in turn, never more often than [MOVE_GAP_MS] (so a held D-pad sounds on about every other step); every play varies ±5% in
 * loudness, never in pitch; "Like Android" follows Android's Touch sounds and silent mode; "On" plays on silent too.
 */
class Sounds(context: Context) {
    enum class Cue { MOVE, BACK, TAB, CHOOSE, MENU_CLOSE, MENU_OPEN, ASK, FAIL, DONE,
        // R303 (Emre: "long pressing something", "selecting multiple things", "move the tab order around", "little pop-ups")
        STEP, SECTION, JUMP, HOLD, LIFT, DROP, SLOT, PICK, UNPICK, SWITCH_ON, SWITCH_OFF, EDGE, NEW_TAB, CLOSE_TAB, POP, NOTE, SHOT }

    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder().setMaxStreams(5).setAudioAttributes(AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ids = HashMap<Cue, Int>()
    private val moves = ArrayList<Int>()
    private var moveTake = 0
    private var lastMove = 0L
    private var lastNote = 0L
    private var lastAny = 0L
    private val rnd = java.util.Random()

    /** 0 = like Android's Touch sounds, 1 = on, 2 = off ([Tune] "sounds"). */
    var mode = 0
    /** Test only: plays whatever the settings say (thimble.test/soundpretend/1). */
    var pretend = false
    /** 0..4 ([Tune] "soundvol"): 3 dB a step, the middle (2) 6 dB under full. */
    var level = 2

    init {
        val raw = mapOf(Cue.BACK to R.raw.thimble_back, Cue.TAB to R.raw.thimble_tab, Cue.CHOOSE to R.raw.thimble_choose,
            Cue.MENU_CLOSE to R.raw.thimble_menu_close, Cue.MENU_OPEN to R.raw.thimble_menu_open, Cue.ASK to R.raw.thimble_ask,
            Cue.FAIL to R.raw.thimble_fail, Cue.DONE to R.raw.thimble_done,
            Cue.STEP to R.raw.thimble_step, Cue.SECTION to R.raw.thimble_section, Cue.JUMP to R.raw.thimble_jump, Cue.HOLD to R.raw.thimble_hold,
            Cue.LIFT to R.raw.thimble_lift, Cue.DROP to R.raw.thimble_drop, Cue.SLOT to R.raw.thimble_slot, Cue.PICK to R.raw.thimble_pick,
            Cue.UNPICK to R.raw.thimble_unpick, Cue.SWITCH_ON to R.raw.thimble_switch_on, Cue.SWITCH_OFF to R.raw.thimble_switch_off,
            Cue.EDGE to R.raw.thimble_edge, Cue.NEW_TAB to R.raw.thimble_new_tab, Cue.CLOSE_TAB to R.raw.thimble_close_tab,
            Cue.POP to R.raw.thimble_pop, Cue.NOTE to R.raw.thimble_note, Cue.SHOT to R.raw.thimble_shot)
        try {
            raw.forEach { (c, r) -> ids[c] = pool.load(app, r, 1) }
            listOf(R.raw.thimble_move, R.raw.thimble_move1, R.raw.thimble_move2, R.raw.thimble_move3).forEach { moves += pool.load(app, it, 1) }
        } catch (_: Exception) { }
    }

    fun on(): Boolean {
        if (pretend) return true
        if (mode == 2) return false
        if (mode == 1) return true          // "On" is your own choice: it plays on silent too (handhelds are often left on silent)
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        return try { android.provider.Settings.System.getInt(app.contentResolver, android.provider.Settings.System.SOUND_EFFECTS_ENABLED, 1) == 1 } catch (_: Exception) { true }
    }

    /** Plays [c]; false when it was left out (off, too soon after another, or a Move inside its gap). */
    fun play(c: Cue): Boolean {
        if (!on()) return false
        // R305 hard rule: one sound at a time. A second within ONE_MS of the last is the same moment, so it isn't played
        val t = SystemClock.uptimeMillis(); if (t - lastAny < ONE_MS) return false
        val id = if (c == Cue.MOVE) {
            val now = SystemClock.uptimeMillis(); if (now - lastMove < MOVE_GAP_MS) return false; lastMove = now
            moves.getOrNull(moveTake++ % moves.size.coerceAtLeast(1))
        } else ids[c]
        if (id == null || id == 0) return false
        // R303: a note says its sound at most every 1.5 s, so a burst of notes is one sound, not a chatter
        if (c == Cue.NOTE) { val now = SystemClock.uptimeMillis(); if (now - lastNote < 1500L) return false; lastNote = now }
        val v = (Math.pow(10.0, (level - 4) * 3.0 / 20.0) * (0.95 + 0.1 * rnd.nextDouble())).toFloat().coerceIn(0f, 1f)
        lastAny = t
        try { pool.play(id, v, v, 1, 0, 1f) } catch (_: Exception) { }
        return true
    }

    /** Test only: why sounds are on or off right now. */
    fun why(): String = "mode=$mode ringer=${audio?.ringerMode} touch=${try { android.provider.Settings.System.getInt(app.contentResolver, android.provider.Settings.System.SOUND_EFFECTS_ENABLED, -1) } catch (_: Exception) { -2 }} loaded=${ids.size}+${moves.size}"

    fun release() { try { pool.release() } catch (_: Exception) { } }

    companion object { const val MOVE_GAP_MS = 90L; const val ONE_MS = 80L }
}
