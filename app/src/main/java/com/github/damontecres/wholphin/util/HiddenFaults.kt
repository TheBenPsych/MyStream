package com.github.damontecres.wholphin.util

import com.github.damontecres.wholphin.services.AutoProblems

/**
 * Glowfin (stability, Ben 2026-12-26): a background job that failed no longer closes the app, so nobody would notice it.
 * A mistake in Glowfin itself goes to Server > Health > Glowfin problems instead, each one once per opening. Tower being
 * away or slow is not one of those, and is left out.
 */
object HiddenFaults {
    private const val MOST = 5
    private val told = mutableSetOf<String>()

    fun tell(fault: Throwable) {
        val words = describe(fault) ?: return
        synchronized(told) {
            if (told.size >= MOST || !told.add(words)) return
        }
        AutoProblems.note(AutoProblems.HIDDEN, words, what = "")
    }

    /** What went wrong and where in Glowfin, or null when it is only an answer that didn't come */
    internal fun describe(fault: Throwable): String? {
        val ours =
            fault is Error ||
                fault is NullPointerException ||
                fault is IllegalStateException ||
                fault is IllegalArgumentException ||
                fault is IndexOutOfBoundsException ||
                fault is NoSuchElementException ||
                fault is ClassCastException ||
                fault is ConcurrentModificationException
        if (!ours) return null
        val at = fault.stackTrace.firstOrNull { it.className.startsWith("com.github.damontecres") }
        val place = at?.let { " at ${it.fileName}:${it.lineNumber}" }.orEmpty()
        return "${fault.javaClass.simpleName}$place: ${fault.message.orEmpty().take(120)}"
    }
}
