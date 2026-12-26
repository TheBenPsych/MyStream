package com.github.damontecres.wholphin.util

import android.content.Context
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.github.damontecres.wholphin.services.AutoProblems
import timber.log.Timber

/**
 * Glowfin (stability, Ben 2026-12-26): when the app stops answering the remote, nothing was written down, so a freeze
 * could only be guessed at. While Glowfin is on screen, a quiet background thread asks the main thread to answer every
 * few seconds. No answer for [FROZEN_MS] = what the main thread was stuck on goes to Server > Health > Glowfin problems.
 *
 * It only looks: it never restarts, pokes or shows anything. One note per opening is enough.
 */
object FreezeWatch {
    private const val ASK_EVERY_MS = 3_000L
    internal const val FROZEN_MS = 8_000L
    private const val LOOK_MS = 1_000L
    private const val STACK_LINES = 40

    @Volatile
    private var watcher: Thread? = null

    @Volatile
    private var told = false

    fun onScreen(context: Context) {
        if (told || watcher != null) return
        val app = context.applicationContext
        watcher =
            Thread({ watch(app) }, "glowfin-freeze-watch").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
                start()
            }
    }

    fun offScreen() {
        watcher?.interrupt()
        watcher = null
    }

    private fun watch(app: Context) {
        val main = Handler(Looper.getMainLooper())
        try {
            while (watcher === Thread.currentThread()) {
                val answer = Answer()
                main.post(answer)
                var waited = 0L
                while (!answer.came && waited < FROZEN_MS) {
                    val from = SystemClock.uptimeMillis()
                    Thread.sleep(LOOK_MS)
                    val slept = SystemClock.uptimeMillis() - from
                    // The whole TV stood still (or the app was paused by it), so that time doesn't count
                    if (slept < LOOK_MS * 2) waited += slept
                }
                if (!answer.came && !Debug.isDebuggerConnected()) {
                    told = true
                    val stack = Looper.getMainLooper().thread.stackTrace
                    // (it may have answered just now)
                    if (!answer.came) AutoProblems.saveCrash(app, describe(waited, stack))
                    return
                }
                Thread.sleep(ASK_EVERY_MS)
            }
        } catch (_: InterruptedException) {
            // Left the screen
        } catch (ex: Exception) {
            Timber.w(ex, "The freeze watcher stopped")
        }
    }

    /** The words for Tower: how long, and what the main thread was doing */
    internal fun describe(
        waitedMs: Long,
        stack: Array<StackTraceElement>,
    ): String =
        (
            listOf("Glowfin froze: no answer to the remote for ${waitedMs / 1000} s") +
                stack.take(STACK_LINES).map { "at $it" }
        ).joinToString("\n")

    private class Answer : Runnable {
        @Volatile
        var came = false

        override fun run() {
            came = true
        }
    }
}
