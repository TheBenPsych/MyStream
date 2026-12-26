package com.github.damontecres.wholphin.services

import android.content.Context
import org.json.JSONObject
import timber.log.Timber
import java.io.File

/**
 * Glowfin (Ben 2026-12-08, W1 + W2): crashes and playback problems are sent to Tower by themselves, so Server >
 * Health > Glowfin problems lists them and a problem is seen before anyone has to report it. Before, a crash asked
 * "send a crash report?" (easy to skip on a remote, and Tower never got one), and failed or stuck plays were only
 * known when someone noticed them.
 *
 * Only a short line goes: what kind of problem, the title's name, a few words on what happened, this device's model
 * and Glowfin's version. Nothing is sent while videos play normally. It stays on Tower.
 */
object AutoProblems {
    /** Set by [GameLibraryClient] once it exists; problems from before that wait here (only the latest few) */
    @Volatile var send: ((kind: String, what: String, detail: String) -> Unit)? = null
        set(value) {
            field = value
            val waiting = synchronized(early) { early.toList().also { early.clear() } }
            if (value != null) waiting.forEach { (k, w, d) -> value(k, w, d) }
        }

    /** The title playing now, so a problem can say which one (set by the player) */
    @Volatile var nowPlaying: String = ""

    private val early = ArrayDeque<Triple<String, String, String>>()

    fun note(
        kind: String,
        detail: String,
        what: String = nowPlaying,
    ) {
        val d = detail.take(DETAIL_MAX)
        val w = what.take(WHAT_MAX)
        Timber.i("Problem noted for Tower: %s, %s, %s", kind, w, d)
        val s = send
        if (s != null) {
            s(kind, w, d)
        } else {
            synchronized(early) {
                early.addLast(Triple(kind, w, d))
                while (early.size > 10) early.removeFirst()
            }
        }
    }

    /** Glowfin crashed: kept in a file (the crash report is made in another process), sent on the next chance */
    fun saveCrash(
        context: Context,
        detail: String,
    ) {
        try {
            val dir = File(context.filesDir, FOLDER).apply { mkdirs() }
            // Only the newest few, so a crash loop can't fill the TV
            dir
                .listFiles()
                ?.sortedBy { it.name }
                ?.dropLast(MAX_SAVED - 1)
                ?.forEach { it.delete() }
            File(dir, "crash-${System.currentTimeMillis()}.json")
                .writeText(JSONObject().put("detail", detail.take(CRASH_MAX)).toString())
        } catch (ex: Exception) {
            Timber.w(ex, "Couldn't keep the crash note")
        }
    }

    /** Sends the crash notes kept on this device, and forgets each one that went */
    suspend fun sendSavedCrashes(
        context: Context,
        sendOne: suspend (detail: String) -> Boolean,
    ) {
        val files = File(context.filesDir, FOLDER).listFiles()?.sortedBy { it.name } ?: return
        for (f in files) {
            val detail = runCatching { JSONObject(f.readText()).optString("detail") }.getOrDefault("")
            if (detail.isBlank() || sendOne(detail)) f.delete() else return
        }
    }

    /** The first lines of a crash, the part that says what went wrong and where */
    fun crashSummary(stack: String?): String =
        (stack ?: "")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(CRASH_LINES)
            .joinToString("\n")

    const val CRASH = "crash"

    /** The player hit an error (Glowfin then tries the other ways of playing it) */
    const val FAIL = "fail"

    /** The player loaded far too long and was started again */
    const val STUCK = "stuck"

    /** Glowfin switched to Tower's converted copy so a video would start */
    const val FALLBACK = "fallback"

    /** One of the player's own checks stepped in (sound brought back, picture restarted...) */
    const val FIXER = "fixer"

    /** Something in the background failed; before, this closed the app */
    const val HIDDEN = "hidden"

    /** Play to first picture took more than 10 seconds */
    const val SLOW = "slow"

    /** Play to first picture this long is reported as slow */
    const val SLOW_MS = 10_000L

    private const val FOLDER = "problem-notes"
    private const val MAX_SAVED = 5
    private const val DETAIL_MAX = 300
    private const val WHAT_MAX = 80
    private const val CRASH_MAX = 1_500
    private const val CRASH_LINES = 12
}
