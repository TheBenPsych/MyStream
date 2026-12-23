package com.github.damontecres.wholphin.ui.components.reef

import android.content.Context
import androidx.core.content.edit

/**
 * How much the tank asks of the TV. Each one is lighter than the one before.
 *
 * A slower TV first gets fewer things to draw: fewer visitors, smaller schools, and nothing far away in the
 * water. The picture itself stays sharp. Only the last two steps make it smaller, for TVs that need even more.
 */
enum class ReefStep(
    /** The longest side of the picture the graphics chip draws; the TV stretches it to fill the screen */
    val longestSide: Int,
    /** The longest side of the water and the reef behind the animals. They are soft, so less is enough */
    val backdrop: Int,
    /** In how many turns the water and the reef are redrawn, one for every picture */
    val strips: Int,
    /** Big animals in the tank at the same time. The others wait their turn, so every kind still comes by */
    val animals: Int,
    /** Visitors at the same time, not counting those who walk past */
    val visitors: Int,
    /** How many of 100 fish in a school are there */
    val fish: Int,
    /** Schools further away than this (metres) are left out */
    val far: Float,
    /** Jellyfish */
    val jellies: Int,
    /** Animals get their simpler shapes when they look this many times bigger than on a fast TV */
    val rough: Float,
    /** Smooth edges around animals and people */
    val smoothEdges: Boolean,
    /** The visitors' reflection in the floor */
    val reflections: Boolean,
) {
    FULL(1920, 1920, 6, 22, 24, 100, 99f, 11, 1f, smoothEdges = true, reflections = true),
    LESS_FAR(1920, 1920, 12, 16, 18, 80, 28f, 9, 1.2f, smoothEdges = true, reflections = true),
    LESS(1920, 1600, 14, 11, 12, 65, 25f, 7, 1.5f, smoothEdges = true, reflections = false),
    LITTLE(1920, 1280, 14, 7, 8, 50, 24f, 5, 1.7f, smoothEdges = true, reflections = false),
    SMALLER_PICTURE(1280, 1280, 14, 6, 7, 45, 18.5f, 4, 1.7f, smoothEdges = true, reflections = false),
    SMALLEST(960, 640, 12, 5, 6, 40, 16f, 3, 2f, smoothEdges = false, reflections = false),
    ;

    val lighter get() = entries.getOrNull(ordinal + 1)
}

/**
 * Watches whether the TV keeps up, and says when to step down. The tank draws about 30 pictures a second;
 * a TV that is often late with the next one is struggling.
 */
class ReefPace {
    private var skip = SETTLE
    private var drawn = 0
    private var late = 0

    /** Call for every picture drawn, with the seconds since the one before. True = step down now */
    fun struggling(seconds: Float): Boolean {
        if (skip > 0) {
            skip--
            return false
        }
        drawn++
        if (seconds > LATE_SECONDS) late++
        if (drawn < WATCH) return false
        val tooMany = late > WATCH / 4
        drawn = 0
        late = 0
        if (tooMany) skip = SETTLE
        return tooMany
    }

    companion object {
        /** On time is 33 ms (42 ms on a TV that is set to 24 pictures a second) */
        const val LATE_SECONDS = .046f

        /** Pictures to look at before deciding, and to ignore first: starting up is always bumpy */
        const val WATCH = 90
        const val SETTLE = 45
    }
}

/** Remembers the step this TV needed, so the next screensaver starts smooth */
object ReefMemory {
    private const val PREFS = "benflix_speed"

    // Named anew when the steps changed, so every TV starts at the best one again
    private const val KEY_STEP = "aquarium_amount"
    private const val KEY_DAY = "aquarium_amount_day"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /** After this many days one better step gets another try, in case the TV was only busy that night */
    private const val TRY_AGAIN_DAYS = 14

    fun load(
        context: Context,
        lite: Boolean,
        now: Long = System.currentTimeMillis(),
    ): ReefStep {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return start(prefs.getInt(KEY_STEP, 0), now / DAY_MS - prefs.getLong(KEY_DAY, 0), lite)
    }

    fun save(
        context: Context,
        step: ReefStep,
        now: Long = System.currentTimeMillis(),
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putInt(KEY_STEP, step.ordinal)
            putLong(KEY_DAY, now / DAY_MS)
        }
    }

    /** Slow TVs (Lite mode) never start above [ReefStep.LESS] */
    internal fun start(
        saved: Int,
        daysAgo: Long,
        lite: Boolean,
    ): ReefStep {
        val again = if (daysAgo in 0 until TRY_AGAIN_DAYS) saved else saved - 1
        val lowest = if (lite) ReefStep.LESS.ordinal else 0
        return ReefStep.entries[again.coerceIn(lowest, ReefStep.entries.lastIndex)]
    }
}
