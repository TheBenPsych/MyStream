package com.github.damontecres.wholphin.services

/**
 * Speed batch 6 (F6): how long Glowfin took to open and to start a video, sent to Tower, so Server > Health > Speed
 * shows every screen's times over two weeks (before, each TV only remembered its own last opening). Only the kind of
 * timing, how long, and the device's model are sent.
 */
object SpeedReport {
    /** Set by [GameLibraryClient] once it exists; timings from before that wait here (only the latest few) */
    @Volatile var send: ((kind: String, ms: Long) -> Unit)? = null
        set(value) {
            field = value
            val waiting = synchronized(early) { early.toList().also { early.clear() } }
            if (value != null) waiting.forEach { (k, ms) -> value(k, ms) }
        }

    private val early = ArrayDeque<Pair<String, Long>>()

    fun note(
        kind: String,
        ms: Long,
    ) {
        if (ms <= 0) return
        val s = send
        if (s != null) {
            s(kind, ms)
        } else {
            synchronized(early) {
                early.addLast(kind to ms)
                while (early.size > 5) early.removeFirst()
            }
        }
    }

    const val OPEN = "open"
    const val PLAY = "play"

    /** How long a sleeping Tower drive took to wake when a video was about to play */
    const val WAKE = "wake"
}
