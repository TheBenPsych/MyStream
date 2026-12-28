package com.github.damontecres.wholphin.ui.playback

internal const val HOLD_TO_SEEK_REPEAT_START_COUNT = 8

/**
 * How much of a skip still fits in the video: [deltaMs], cut off at the start and at the end.
 * With an unknown length ([durationMs] zero or less) only the start counts.
 */
fun skipThatFits(
    positionMs: Long,
    deltaMs: Long,
    durationMs: Long,
): Long =
    if (deltaMs < 0) {
        deltaMs.coerceAtLeast(-positionMs.coerceAtLeast(0L))
    } else if (durationMs > 0) {
        deltaMs.coerceAtMost((durationMs - positionMs).coerceAtLeast(0L))
    } else {
        deltaMs
    }

/**
 * Shared seek acceleration profile for hold-to-seek behavior.
 * Keep this in sync anywhere directional key repeat seeking is handled.
 */
fun calculateSeekAccelerationMultiplier(
    repeatCount: Int,
    durationMs: Long,
): Int {
    if (repeatCount <= 0 || durationMs <= 0L) return 1

    // Repeat cadence varies by device. Scaling down by 3 keeps ramp-up closer to multi-second holds.
    val scaledRepeatCount = repeatCount / 3
    if (scaledRepeatCount <= 0) return 1

    val durationMinutes = durationMs / 60_000L
    return when {
        durationMinutes < 30 -> {
            if (scaledRepeatCount < 30) 1 else 2
        }

        durationMinutes < 90 -> {
            when {
                scaledRepeatCount < 13 -> 1
                scaledRepeatCount < 50 -> 2
                scaledRepeatCount < 75 -> 3
                else -> 4
            }
        }

        durationMinutes < 150 -> {
            when {
                scaledRepeatCount < 20 -> 1
                scaledRepeatCount < 40 -> 2
                scaledRepeatCount < 60 -> 4
                else -> 6
            }
        }

        else -> {
            when {
                scaledRepeatCount < 20 -> 1
                scaledRepeatCount < 40 -> 3
                scaledRepeatCount < 60 -> 6
                else -> 10
            }
        }
    }
}
