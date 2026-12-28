package com.github.damontecres.wholphin.util

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import com.github.damontecres.wholphin.services.AutoProblems
import kotlinx.coroutines.CoroutineScope
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Glowfin (Ben's newest TCL closed while a profile was picked, 2026-12-27, and Tower never heard why): Android 11 and
 * newer keep their own short list of why an app closed, also from before this version. The first look tells Tower about
 * every close of the last days that happened on screen. After that only the kinds Glowfin can't note by itself go: a
 * fault below our own code, no answer to the remote, or no memory left.
 *
 * It only reads, and it goes to the same place as other crashes (Glowfin problems on the Server page).
 */
object ClosedRecord {
    private const val PREFS = "glowfin_closed_record"
    private const val KEY_LOOKED = "looked"
    private const val KEEP_MS = 7L * 24 * 60 * 60 * 1000
    private const val MAX_READ = 16

    // Tower keeps 12 lines of 200 letters and 1,500 letters in all
    private const val MAX_CLOSES = 6
    private const val MAX_WORDS = 150
    private const val TRACE_LINES = 5
    private const val TRACE_BYTES = 256 * 1024

    internal data class Close(
        val at: Long,
        val reason: Int,
        val status: Int,
        val onScreen: Boolean,
        val words: String,
    )

    // Android's own numbers for why (ApplicationExitInfo.REASON_...), some of them newer than Android 11
    private const val EXIT_SELF = 1
    private const val SIGNALED = 2
    private const val LOW_MEMORY = 3
    private const val CRASH = 4
    private const val CRASH_NATIVE = 5
    private const val ANR = 6
    private const val INITIALIZATION_FAILURE = 7
    private const val EXCESSIVE_USE = 9
    private const val UPDATED = 16

    private val names =
        mapOf(
            EXIT_SELF to "closed itself",
            SIGNALED to "was stopped",
            LOW_MEMORY to "the TV ran out of memory",
            CRASH to "crash",
            CRASH_NATIVE to "crash below Glowfin's own code",
            ANR to "no answer to the remote",
            INITIALIZATION_FAILURE to "could not start",
            EXCESSIVE_USE to "used too much",
            10 to "closed by a person or by Android",
            11 to "the person's account was stopped",
            12 to "something it needs stopped",
            UPDATED to "an update went in",
        )

    /** Glowfin notes these by itself, or they are no surprise */
    private val notedElsewhere = setOf(EXIT_SELF, SIGNALED, CRASH)
    private val faults = setOf(LOW_MEMORY, CRASH_NATIVE, ANR, INITIALIZATION_FAILURE, EXCESSIVE_USE)

    /** Call when the app's screen is made. Reads in the background. */
    fun look(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val app = context.applicationContext
        CoroutineScope(WholphinDispatchers.IO).launch {
            try {
                read(app)
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't read why Glowfin closed")
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun read(app: Context) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val looked = prefs.getLong(KEY_LOOKED, 0L)
        val since = maxOf(looked, now - KEEP_MS)
        val activities = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val records =
            activities
                .getHistoricalProcessExitReasons(app.packageName, 0, MAX_READ)
                .filter { it.processName == app.packageName && it.timestamp > since }
        val note =
            describe(
                records.map {
                    Close(
                        at = it.timestamp,
                        reason = it.reason,
                        status = it.status,
                        onScreen = it.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE,
                        words = it.description.orEmpty(),
                    )
                },
                firstLook = looked == 0L,
            )
        if (note != null) {
            val trace = records.firstOrNull { it.reason == CRASH_NATIVE || it.reason == ANR }?.let(::traceLines)
            AutoProblems.saveCrash(app, listOfNotNull(note, trace).joinToString("\n"))
        }
        prefs.edit { putLong(KEY_LOOKED, now) }
    }

    /** The words for Tower, newest close first, or null when there is nothing to tell */
    internal fun describe(
        closes: List<Close>,
        firstLook: Boolean,
    ): String? {
        val shown = closes.filter { it.onScreen && (firstLook || it.reason in faults) }
        if (shown.none { it.reason in faults || it.reason in notedElsewhere }) return null
        val time = SimpleDateFormat("MMM d HH:mm:ss", Locale.US)
        return (
            listOf("Android's own record of why Glowfin closed") +
                shown.sortedByDescending { it.at }.take(MAX_CLOSES).map {
                    "${time.format(Date(it.at))}: ${names[it.reason] ?: "reason ${it.reason}"} (${it.status}) ${it.words}"
                        .trim()
                        .take(MAX_WORDS)
                }
        ).joinToString("\n")
    }

    /** The few lines that say where it went wrong, from the report Android kept with it (not every TV keeps one) */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun traceLines(info: ApplicationExitInfo): String? =
        try {
            info.traceInputStream?.use { stream ->
                val bytes = ByteArray(TRACE_BYTES)
                var size = 0
                while (size < bytes.size) {
                    val more = stream.read(bytes, size, bytes.size - size)
                    if (more < 0) break
                    size += more
                }
                pickLines(String(bytes, 0, size, Charsets.ISO_8859_1), frozen = info.reason == ANR)
            }
        } catch (ex: Exception) {
            Timber.v(ex, "No report was kept with it")
            null
        }

    /**
     * A freeze keeps plain text (the main thread's lines are the ones to read). A fault below our code keeps a packed
     * file, so only the readable words in it are looked at: what went wrong and which libraries it was in.
     */
    internal fun pickLines(
        report: String,
        frozen: Boolean,
    ): String? {
        val lines =
            if (frozen) {
                report
                    .substringAfter("\"main\"", "")
                    .lineSequence()
                    .drop(1)
                    .takeWhile { it.isNotBlank() }
                    .map { it.trim() }
                    .filter { it.startsWith("at ") || it.startsWith("native: ") }
            } else {
                Regex("[\\x20-\\x7e]{6,}")
                    .findAll(report)
                    .map { it.value.trim() }
                    .filter { "SIG" in it || "Abort" in it || "abort" in it || ".so" in it || "null pointer" in it }
            }
        return lines
            .distinct()
            .take(TRACE_LINES)
            .joinToString("\n") { it.take(MAX_WORDS) }
            .ifBlank { null }
    }
}
