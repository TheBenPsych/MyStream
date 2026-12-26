package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.profileinstaller.ProfileVerifier
import java.util.concurrent.TimeUnit

/**
 * Speed batch 6 (F6): how long Glowfin took to open and to start a video, sent to Tower, so Server > Health > Speed
 * shows every screen's times over two weeks (before, each TV only remembered its own last opening). Only the kind of
 * timing, how long, and the device's model are sent.
 */
object SpeedReport {
    /** Set by [GameLibraryClient] once it exists; timings from before that wait here (only the latest few) */
    @Volatile var send: ((kind: String, ms: Long, what: String) -> Unit)? = null
        set(value) {
            field = value
            val waiting = synchronized(early) { early.toList().also { early.clear() } }
            if (value != null) waiting.forEach { (k, ms, what) -> value(k, ms, what) }
        }

    private val early = ArrayDeque<Triple<String, Long, String>>()

    fun note(
        kind: String,
        ms: Long,
        /** Where the time went, for a video that took a while to start */
        what: String = "",
    ) {
        if (ms <= 0) return
        val s = send
        if (s != null) {
            s(kind, ms, what)
        } else {
            synchronized(early) {
                early.addLast(Triple(kind, ms, what))
                while (early.size > 5) early.removeFirst()
            }
        }
    }

    /**
     * Speed (Ben 2026-12-26): whether Android has prepared this version yet (until then Glowfin's code needs about
     * twice the work), and whether updates still arrive prepared here. Sent along with the opening time, so Tower
     * shows why a screen is slow. Asks Android, so not for the screen's own thread.
     */
    fun state(context: Context): String {
        val prepared =
            runCatching {
                ProfileVerifier
                    .getCompilationStatusAsync()
                    .get(5, TimeUnit.SECONDS)
                    .isCompiledWithProfile
            }.getOrNull()
        return listOfNotNull(
            prepared?.let { if (it) "prepared" else "unprepared" },
            "plain updates".takeUnless { SpeedUpInstall.isOn(context) },
        ).joinToString(" - ")
    }

    const val OPEN = "open"
    const val PLAY = "play"

    /** How long a sleeping Tower drive took to wake when a video was about to play */
    const val WAKE = "wake"
}
