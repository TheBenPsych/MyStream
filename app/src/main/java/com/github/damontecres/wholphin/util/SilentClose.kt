package com.github.damontecres.wholphin.util

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import androidx.core.content.edit
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.services.AutoProblems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File

/**
 * Glowfin (Ben's old TCL dropped to Google's home screen while Glowfin was loading, 2026-12-24): when a TV runs out of
 * memory, or something outside our own code fails, Android closes the open app without telling it. No crash report is
 * made, so nobody can see it happened. Android 11 and newer keep a note of why; this old TCL has Android 9.
 *
 * So a small note is kept while Glowfin is on screen and taken away when it leaves the screen, crashes or closes itself.
 * A note still there at the next start means it was closed while open. It then goes to Server > Health > Glowfin
 * problems with how long Glowfin had been open and how much memory was left. A TV that was unplugged or restarted, or
 * an update that was put in meanwhile, is not reported.
 */
object SilentClose {
    private const val PREFS = "glowfin_silent_close"
    private const val KEY_OPENED = "opened"
    private const val KEY_SEEN = "seen"
    private const val KEY_MEMORY = "memory"
    private const val KEY_WARNING = "warning"
    private const val KEY_VERSION = "version"

    /** Memory is looked at this long after opening, then no more (loading is over by then) */
    private val LOOKS_MS = longArrayOf(3_000L, 8_000L, 15_000L, 30_000L, 60_000L)

    @Volatile
    private var open = false
    private val handler by lazy { Handler(Looper.getMainLooper()) }

    /** Call once when the app's screen is made: tells Tower about the last time, if it ended without a word */
    fun checkLastTime(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val opened = prefs.getLong(KEY_OPENED, 0L)
            if (opened == 0L || open) return
            val note =
                describe(
                    opened = opened,
                    seen = prefs.getLong(KEY_SEEN, opened),
                    now = SystemClock.elapsedRealtime(),
                    sameVersion = prefs.getInt(KEY_VERSION, 0) == BuildConfig.VERSION_CODE,
                    memory = prefs.getString(KEY_MEMORY, null),
                    warning = prefs.getInt(KEY_WARNING, 0),
                )
            prefs.edit { clear() }
            if (note != null) CoroutineScope(WholphinDispatchers.IO).launch { AutoProblems.saveCrash(context, note) }
        } catch (ex: Exception) {
            Timber.w(ex, "Couldn't look at how Glowfin closed last time")
        }
    }

    /** The words for Tower, or null when there is nothing to tell. The times are since the TV was switched on. */
    internal fun describe(
        opened: Long,
        seen: Long,
        now: Long,
        sameVersion: Boolean,
        memory: String?,
        warning: Int,
    ): String? {
        // An update closes the app by itself, and a clock that went back means the TV was restarted
        if (!sameVersion || now < seen) return null
        return listOfNotNull(
            "Closed by the TV while it was open, with no error of its own",
            "Open for at least ${(seen - opened) / 1000} s",
            memory,
            if (warning > 0) "The TV had warned it was short of memory (level $warning)" else null,
        ).joinToString("\n")
    }

    fun onScreen(context: Context) {
        open = true
        val app = context.applicationContext
        val now = SystemClock.elapsedRealtime()
        save(app) {
            putLong(KEY_OPENED, now)
            putLong(KEY_SEEN, now)
            putInt(KEY_VERSION, BuildConfig.VERSION_CODE)
            remove(KEY_WARNING)
        }
        handler.removeCallbacksAndMessages(null)
        LOOKS_MS.forEach { after -> handler.postDelayed({ look(app) }, after) }
    }

    /** Android says the TV is short of memory */
    fun onWarning(
        context: Context,
        level: Int,
    ) {
        if (!open) return
        save(context) { putInt(KEY_WARNING, level) }
        look(context.applicationContext)
    }

    /** Left the screen, crashed, or closing on purpose: that is no surprise */
    fun forget(
        context: Context,
        atOnce: Boolean = false,
    ) {
        open = false
        try {
            handler.removeCallbacksAndMessages(null)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = atOnce) { clear() }
        } catch (_: Throwable) {
        }
    }

    private fun look(app: Context) {
        CoroutineScope(WholphinDispatchers.IO).launch {
            val words = memoryWords(app)
            if (!open) return@launch
            save(app) {
                putLong(KEY_SEEN, SystemClock.elapsedRealtime())
                putString(KEY_MEMORY, words)
            }
        }
    }

    /** "Glowfin used 310 MB (60 MB of it Java), 95 MB of 1450 MB left on the TV" */
    private fun memoryWords(app: Context): String? =
        try {
            val activities = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val device = ActivityManager.MemoryInfo().also { activities.getMemoryInfo(it) }
            val runtime = Runtime.getRuntime()
            val java = (runtime.totalMemory() - runtime.freeMemory()) / MB
            "Glowfin used ${memoryHeld() / MB} MB ($java MB of it Java), " +
                "${device.availMem / MB} MB of ${device.totalMem / MB} MB left on the TV"
        } catch (ex: Exception) {
            Timber.v(ex, "Couldn't read the memory")
            null
        }

    /**
     * The memory Glowfin holds, with what it shares with other apps. Speed (Ben 2026-12-26): Android's own count
     * (getPss) goes through every bit of memory one by one and holds the app up meanwhile, and it ran five times in the
     * first minute, just while everything loads. This number is always ready.
     */
    private fun memoryHeld(): Long {
        val pages = File("/proc/self/statm").readText().split(' ')[1].toLong()
        return pages * Os.sysconf(OsConstants._SC_PAGESIZE)
    }

    private fun save(
        context: Context,
        change: android.content.SharedPreferences.Editor.() -> Unit,
    ) {
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(action = change)
        } catch (ex: Exception) {
            Timber.v(ex, "Couldn't keep the open note")
        }
    }

    private const val MB = 1024L * 1024
}
