package com.github.damontecres.wholphin.ui.games.oneremote

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.time.LocalDate

/** The best rides on this device, and who hangs on the wall in the lobby */
internal class RideScores(
    private val prefs: SharedPreferences,
) {
    var last: Building
        get() = Building.entries.firstOrNull { it.name == prefs.getString(LAST, null) } ?: Building.APARTMENTS
        set(value) = prefs.edit { putString(LAST, value.name) }

    val wall: Set<String> get() = prefs.getStringSet(WALL, null).orEmpty()

    fun hang(names: Set<String>) {
        val before = wall
        if (!before.containsAll(names)) prefs.edit { putStringSet(WALL, before + names) }
    }

    fun best(
        kind: RideKind,
        building: Building = Building.APARTMENTS,
    ): Int =
        // Today's best is only for today
        if (kind == RideKind.TODAY && prefs.getLong(DAY, 0) != LocalDate.now().toEpochDay()) 0 else prefs.getInt(key(kind, building), 0)

    fun keep(
        kind: RideKind,
        building: Building,
        saved: Int,
    ) {
        if (saved <= best(kind, building)) return
        prefs.edit {
            putInt(key(kind, building), saved)
            if (kind == RideKind.TODAY) putLong(DAY, LocalDate.now().toEpochDay())
        }
    }

    /** The closest call there ever was here, in seconds. True when this one is. */
    fun close(seconds: Float): Boolean {
        if (seconds >= prefs.getFloat(CLOSEST, 9f)) return false
        prefs.edit { putFloat(CLOSEST, seconds) }
        return true
    }

    /** The apartments were there first, so theirs has the plain name */
    private fun key(
        kind: RideKind,
        building: Building,
    ): String =
        when {
            kind != RideKind.WHOLE -> "${BEST}_${kind.name}".lowercase()
            building == Building.APARTMENTS -> BEST
            else -> "${BEST}_${building.name}".lowercase()
        }

    private companion object {
        const val BEST = "going_down_best"
        const val CLOSEST = "going_down_closest"
        const val LAST = "going_down_building"
        const val WALL = "going_down_wall"
        const val DAY = "going_down_best_day"
    }
}

/**
 * Today's ride is the same for everybody in the house, so its floors are in a file that the browser reads too:
 * server/web/ride-days.json, made by tools/ride/days.js. After the last day it starts again with the first.
 */
internal object RideDays {
    suspend fun today(context: Context): List<Stop>? =
        withContext(Dispatchers.IO) {
            try {
                val text =
                    context.assets
                        .open("ride/ride-days.json")
                        .bufferedReader()
                        .use { it.readText() }
                read(text, LocalDate.now().toEpochDay())
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't read today's elevator ride")
                null
            }
        }

    fun read(
        text: String,
        day: Long,
    ): List<Stop> {
        val days =
            Json
                .parseToJsonElement(text)
                .jsonObject
                .getValue("days")
                .jsonArray
        return days[(day % days.size).toInt()]
            .jsonObject
            .getValue("s")
            .jsonArray
            .map { stop(it.jsonArray) }
    }

    /** Only a floor and a hallway: the big one is there */
    private fun stop(from: JsonArray): Stop {
        val floor = from[0].jsonPrimitive.int
        val hall = Hall.valueOf(from[1].word)
        if (from.size == 2) return Stop(floor, hall, emptyList(), big = true)
        return Stop(
            floor,
            hall,
            from[4].jsonArray.map { walker(it.jsonArray) },
            from[2].word.takeIf { it.isNotEmpty() }?.let { Trouble.valueOf(it) },
            from[3].jsonPrimitive.int,
            watcher = from[5].word.takeIf { it.isNotEmpty() }?.let { Watcher(Tenant.valueOf(it), from[6].jsonPrimitive.int) },
            stuck = from[7].jsonPrimitive.int,
            works = from[8].jsonPrimitive.float,
        )
    }

    private fun walker(from: JsonArray): Walker {
        val path = from[5].jsonArray.map { it.jsonPrimitive.float }.chunked(3) { (time, depth, lane) -> Spot(time, depth, lane) }
        val looks = from[6].jsonArray.chunked(2) { (since, look) -> since.jsonPrimitive.float to Look.valueOf(look.word) }
        return Walker(
            who = Tenant.valueOf(from[0].word),
            monster = looks.any { it.second != Look.HUMAN },
            path = path,
            looks = looks,
            side = from[1].jsonPrimitive.int,
            way = from[2].word.takeIf { it.isNotEmpty() }?.let { Way.valueOf(it) } ?: Way.WALK,
            trick = from[3].word.takeIf { it.isNotEmpty() }?.let { Trick.valueOf(it) },
            disguised = from[4].jsonPrimitive.int == 1,
            falls = from[4].jsonPrimitive.int == 2,
        )
    }

    private val JsonElement.word: String get() = jsonPrimitive.content.uppercase()
}
