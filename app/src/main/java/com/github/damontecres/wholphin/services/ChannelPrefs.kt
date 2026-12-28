package com.github.damontecres.wholphin.services

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber

/**
 * The person's Channels picks: starred channels, the last few channels watched and the channel
 * types they hid. Saved on the device and to their account (see BenflixSettingsSync), so they
 * follow the person between the TV and the phone.
 * Channels are saved by [ChannelSchedule.key] (their name), since live channel numbers can change.
 */
object ChannelPrefs {
    const val PREFS = "benflix_channel_prefs"
    private const val FAVOURITES = "favourites"
    private const val RECENT = "recent"
    private const val HIDDEN = "hidden"
    private const val REMINDERS = "reminders"
    private const val EVERY = "every"
    private const val RECENT_MAX = 10
    private const val COUNT = "count_"
    private const val COUNTS = "counts"
    private const val COUNTS_SAVED = 40
    private const val LIVE_KEY = "live:"

    @Volatile private var prefs: SharedPreferences? = null

    private val _favourites = MutableStateFlow<List<String>>(emptyList())
    val favourites: StateFlow<List<String>> = _favourites

    private val _recent = MutableStateFlow<List<String>>(emptyList())

    /** Newest first */
    val recent: StateFlow<List<String>> = _recent

    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** How often each channel was watched, by its key */
    val counts: StateFlow<Map<String, Int>> = _counts

    private val _hidden = MutableStateFlow<Set<String>>(emptySet())

    /** Channel type names (as in [ChannelSchedule.group]) the person doesn't want to see */
    val hidden: StateFlow<Set<String>> = _hidden

    private val _reminders = MutableStateFlow<List<ChannelReminder>>(emptyList())

    /** Shows the person asked to be reminded about (Live TV "Remind me"), on this device only */
    val reminders: StateFlow<List<ChannelReminder>> = _reminders

    fun toggleReminder(reminder: ChannelReminder) {
        val now = System.currentTimeMillis()
        val kept = _reminders.value.filter { it.startMs > now - REMINDER_KEEP_MS }
        _reminders.value =
            if (kept.any { it.key == reminder.key && it.startMs == reminder.startMs }) {
                kept.filterNot { it.key == reminder.key && it.startMs == reminder.startMs }
            } else {
                kept + reminder
            }
        save(REMINDERS, _reminders.value.map { it.encode() })
    }

    private val _everyTime = MutableStateFlow<Set<String>>(emptySet())

    /** "Remind me every time" shows, as "channel key|show name" (approved: second reminder button) */
    val everyTime: StateFlow<Set<String>> = _everyTime

    fun isEveryTime(
        key: String,
        title: String,
    ) = "$key|$title" in _everyTime.value

    fun toggleEveryTime(
        key: String,
        title: String,
    ) {
        val id = "$key|$title"
        _everyTime.value = if (id in _everyTime.value) _everyTime.value - id else _everyTime.value + id
        save(EVERY, _everyTime.value.toList())
    }

    /** Adds a reminder for each upcoming showing of the "every time" shows in today's line-up */
    fun addEveryTime(lineup: List<ChannelSchedule>) {
        if (_everyTime.value.isEmpty() || lineup.isEmpty()) return
        val now = System.currentTimeMillis()
        val wanted =
            lineup.flatMap { schedule ->
                schedule.programs
                    .filter { !it.noGuide && it.startMs > now && "${schedule.key}|${it.showName()}" in _everyTime.value }
                    .map { ChannelReminder(schedule.key, it.startMs, it.showName()) }
            }
        val missing = wanted.filterNot { w -> _reminders.value.any { it.key == w.key && it.startMs == w.startMs } }
        if (missing.isEmpty()) return
        _reminders.value = _reminders.value + missing
        save(REMINDERS, _reminders.value.map { it.encode() })
    }

    /** Called once when the app starts */
    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        // Glowfin (Nov 2026): only real live channels are left, so home-made channels fall off the lists
        _favourites.value = read(p, FAVOURITES).filter { it.startsWith(LIVE_KEY) }
        _recent.value = read(p, RECENT).filter { it.startsWith(LIVE_KEY) }
        _hidden.value = read(p, HIDDEN).toSet()
        _counts.value = readCounts(p)
        _everyTime.value = read(p, EVERY).toSet()
        val now = System.currentTimeMillis()
        _reminders.value = read(p, REMINDERS).mapNotNull { ChannelReminder.decode(it) }.filter { it.startMs > now - REMINDER_KEEP_MS }
    }

    fun toggleFavourite(key: String) {
        val now = _favourites.value
        _favourites.value = if (key in now) now - key else now + key
        save(FAVOURITES, _favourites.value)
    }

    /** Moves a favourite one place left (-1) or right (+1) in the Favourites row */
    fun moveFavourite(
        key: String,
        by: Int,
    ) {
        val list = _favourites.value.toMutableList()
        val from = list.indexOf(key)
        if (from < 0) return
        val to = (from + by).coerceIn(0, list.lastIndex)
        if (to == from) return
        list.removeAt(from)
        list.add(to, key)
        _favourites.value = list
        save(FAVOURITES, list)
    }

    fun addRecent(key: String) {
        _recent.value = (listOf(key) + _recent.value.filter { it != key }).take(RECENT_MAX)
        save(RECENT, _recent.value)
    }

    /** Watched for a while (not flipped past): counts for Your channels on Live TV's first page */
    fun addWatched(key: String) {
        val count = (_counts.value[key] ?: 0) + 1
        _counts.value = _counts.value + (key to count)
        prefs?.edit()?.putInt(COUNT + key, count)?.apply()
    }

    fun setHidden(
        group: String,
        hide: Boolean,
    ) {
        _hidden.value = if (hide) _hidden.value + group else _hidden.value - group
        save(HIDDEN, _hidden.value.toList())
    }

    /** Everything, for saving to the person's account */
    fun toJson(): JSONObject =
        JSONObject()
            .put(FAVOURITES, JSONArray(_favourites.value))
            .put(RECENT, JSONArray(_recent.value))
            .put(HIDDEN, JSONArray(_hidden.value.toList().sorted()))
            .put(
                COUNTS,
                JSONObject().apply {
                    _counts.value.entries
                        .sortedByDescending { it.value }
                        .take(COUNTS_SAVED)
                        .forEach { put(it.key, it.value) }
                },
            )

    /**
     * The browser used to save a channel by its plain name ("CNN") while the app saves "live:cnn", so neither saw the
     * other's favourites (full check 7A). A plain name is turned into the app's key. The old home-made channels'
     * keys match nothing in the guide, so they stay out of sight.
     */
    private fun savedKey(key: String): String = if (key.startsWith(LIVE_KEY)) key else LIVE_KEY + key.lowercase()

    /** Swap in the picks saved on the person's account (when they pick their profile) */
    fun restore(json: JSONObject) {
        try {
            json.optJSONArray(FAVOURITES)?.let {
                _favourites.value = it.strings().map(::savedKey).distinct()
                save(FAVOURITES, _favourites.value)
            }
            json.optJSONArray(RECENT)?.let {
                _recent.value =
                    it
                        .strings()
                        .map(::savedKey)
                        .distinct()
                        .take(RECENT_MAX)
                save(RECENT, _recent.value)
            }
            json.optJSONArray(HIDDEN)?.let {
                _hidden.value = it.strings().toSet()
                save(HIDDEN, _hidden.value.toList())
            }
            // Someone else's picks may still be here, so what's on the account takes their place
            json.optJSONObject(COUNTS)?.let { saved ->
                val counts =
                    saved
                        .keys()
                        .asSequence()
                        .associateWith { saved.optInt(it) }
                        .filterValues { it > 0 }
                prefs?.edit()?.apply {
                    _counts.value.keys.forEach { remove(COUNT + it) }
                    counts.forEach { (key, count) -> putInt(COUNT + key, count) }
                    apply()
                }
                _counts.value = counts
            }
        } catch (ex: Exception) {
            Timber.w(ex, "Could not read saved channel picks")
        }
    }

    private fun JSONArray.strings(): List<String> = (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotEmpty() } }

    private fun readCounts(p: SharedPreferences): Map<String, Int> =
        p.all.entries
            .mapNotNull { (name, value) -> (value as? Int)?.takeIf { name.startsWith(COUNT) }?.let { name.removePrefix(COUNT) to it } }
            .toMap()

    private fun read(
        p: SharedPreferences,
        name: String,
    ): List<String> =
        try {
            p.getString(name, null)?.let { JSONArray(it).strings() }.orEmpty()
        } catch (ex: Exception) {
            emptyList()
        }

    private fun save(
        name: String,
        values: List<String>,
    ) {
        prefs?.edit()?.putString(name, JSONArray(values).toString())?.apply()
    }
}

/** A Live TV "Remind me": the channel, when the show starts and its name */
data class ChannelReminder(
    val key: String,
    val startMs: Long,
    val title: String,
) {
    fun encode() = "$startMs|$key|$title"

    companion object {
        fun decode(text: String): ChannelReminder? {
            val parts = text.split('|', limit = 3)
            if (parts.size < 3) return null
            val start = parts[0].toLongOrNull() ?: return null
            return ChannelReminder(key = parts[1], startMs = start, title = parts[2])
        }
    }
}

/** Old reminders are forgotten 10 minutes after their show started */
private const val REMINDER_KEEP_MS = 10 * 60_000L
