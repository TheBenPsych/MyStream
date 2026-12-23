package com.github.damontecres.wholphin.ui.components.reef

import android.content.Context
import androidx.core.content.edit

/** How much the tank asks of the TV. Each one is lighter than the one before */
enum class ReefStep(
    /** The longest side of the picture the graphics chip draws; the TV stretches it to fill the screen */
    val longestSide: Int,
    /** The longest side of the water and the reef behind the animals. They are soft, so less is enough */
    val backdrop: Int,
    /** In how many turns the water and the reef are redrawn, one for every picture */
    val strips: Int,
    /** Smaller schools and fewer visitors */
    val fewerFish: Boolean,
    /** Smooth edges around animals and people */
    val smoothEdges: Boolean,
    /** The visitors' reflection in the floor */
    val reflections: Boolean,
) {
    FULL(1920, 1920, 6, fewerFish = false, smoothEdges = true, reflections = true),
    SOFTER_WATER(1920, 1280, 6, fewerFish = false, smoothEdges = true, reflections = true),
    SMALLER_PICTURE(1280, 1280, 6, fewerFish = false, smoothEdges = true, reflections = true),
    FEWER_FISH(1280, 960, 8, fewerFish = true, smoothEdges = false, reflections = false),
    SMALLEST(960, 640, 8, fewerFish = true, smoothEdges = false, reflections = false),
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
    private const val KEY_STEP = "aquarium_step"
    private const val KEY_DAY = "aquarium_step_day"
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

    /** Slow TVs (Lite mode) never start above [ReefStep.FEWER_FISH] */
    internal fun start(
        saved: Int,
        daysAgo: Long,
        lite: Boolean,
    ): ReefStep {
        val again = if (daysAgo in 0 until TRY_AGAIN_DAYS) saved else saved - 1
        val lowest = if (lite) ReefStep.FEWER_FISH.ordinal else 0
        return ReefStep.entries[again.coerceIn(lowest, ReefStep.entries.lastIndex)]
    }
}
