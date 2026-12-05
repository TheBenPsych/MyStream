package com.github.damontecres.wholphin.services

import android.content.Context
import kotlin.random.Random

/**
 * Batch list 2 (G1): shuffle that spreads artists out. The same artist never plays twice in a row when there's
 * any other choice, and songs heard recently (the last [RECENT_KEEP] on this device) wait until the end.
 */
object ArtistSpread {
    private const val FILE = "benflix_music_recent"
    private const val KEY = "ids"
    private const val RECENT_KEEP = 150

    /** Shuffles [items], then spreads them so one artist doesn't come twice in a row. [after] is the artist playing now. */
    fun <T> spread(
        items: List<T>,
        artistOf: (T) -> String?,
        recent: Set<String> = emptySet(),
        idOf: (T) -> String? = { null },
        after: String? = null,
        random: Random = Random.Default,
    ): List<T> {
        if (items.size < 2) return items
        val (old, fresh) = items.shuffled(random).partition { t -> idOf(t)?.let { it in recent } == true }
        val out = ArrayList<T>(items.size)
        var last = after?.lowercase()
        for (group in listOf(fresh, old)) {
            val pool = group.toMutableList()
            while (pool.isNotEmpty()) {
                val at = pool.indexOfFirst { t -> artistOf(t)?.lowercase().let { it == null || it != last } }.takeIf { it >= 0 } ?: 0
                val pick = pool.removeAt(at)
                out.add(pick)
                last = artistOf(pick)?.lowercase()
            }
        }
        return out
    }

    /** Songs heard lately on this device (newest last) */
    fun recent(context: Context): Set<String> =
        context
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY, "")
            .orEmpty()
            .split(',')
            .filter { it.isNotBlank() }
            .toSet()

    /** A song started playing */
    fun heard(
        context: Context,
        id: String,
    ) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val list =
            prefs
                .getString(KEY, "")
                .orEmpty()
                .split(',')
                .filter { it.isNotBlank() && it != id }
        prefs.edit().putString(KEY, (list + id).takeLast(RECENT_KEEP).joinToString(",")).apply()
    }
}
