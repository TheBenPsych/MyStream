package com.github.damontecres.wholphin.games

import org.json.JSONObject
import kotlin.math.roundToInt

/** How a streamed game would do on this device */
enum class StreamFit { GOOD, OK, BAD }

/** The picture a streamed game would get here, sharpest first (batch 2, "Auto-fit") */
enum class StreamPicture(
    val height: Int,
    val fps: Int,
    val words: String,
) {
    SHARP(1080, 60, "Full picture"),
    BALANCED(720, 60, "Lighter picture"),
    LIGHT(720, 30, "Lightest picture"),
}

/** How one test clip went through this device's video chip */
data class DecodeRun(
    val height: Int,
    /** "H.264" or "HEVC" */
    val codec: String,
    /** The usual time from handing a picture to the chip until it could be shown */
    val delayMs: Double,
    /** Every picture came back, and the chip wasn't falling further and further behind */
    val keepsUp: Boolean,
)

/** What the game check measured and what it means (Games: Download or Stream, piece 2) */
data class GameCheckResult(
    val at: Long,
    /** Which network it was measured on: another one means checking again */
    val network: String,
    val fit: StreamFit,
    val picture: StreamPicture,
    val codec: String,
    val mbps: Double,
    val networkMs: Double,
    /** Share of the answers that came late, 0 to 1 */
    val lateShare: Double,
    /** The video chip's part of the button delay; below 0 when it couldn't be measured */
    val decodeMs: Double,
    val away: Boolean = false,
) {
    val speedFit: StreamFit get() = GameCheckRules.speedFit(mbps)
    val steadyFit: StreamFit get() = GameCheckRules.steadyFit(lateShare)
    val delayMs: Double get() = networkMs + decodeMs.coerceAtLeast(0.0)
    val delayFit: StreamFit get() = GameCheckRules.delayFit(delayMs, picture)

    /** Without the chip's part the answer is only half an answer, so it's asked again next time */
    val complete: Boolean get() = away || speedFit == StreamFit.BAD || decodeMs >= 0

    fun toJson(): String =
        JSONObject()
            .put("at", at)
            .put("network", network)
            .put("fit", fit.name)
            .put("picture", picture.name)
            .put("codec", codec)
            .put("mbps", mbps)
            .put("networkMs", networkMs)
            .put("lateShare", lateShare)
            .put("decodeMs", decodeMs)
            .put("away", away)
            .toString()

    companion object {
        fun fromJson(text: String?): GameCheckResult? =
            try {
                val j = JSONObject(text.orEmpty())
                GameCheckResult(
                    at = j.getLong("at"),
                    network = j.getString("network"),
                    fit = StreamFit.valueOf(j.getString("fit")),
                    picture = StreamPicture.valueOf(j.getString("picture")),
                    codec = j.optString("codec"),
                    mbps = j.getDouble("mbps"),
                    networkMs = j.getDouble("networkMs"),
                    lateShare = j.getDouble("lateShare"),
                    decodeMs = j.getDouble("decodeMs"),
                    away = j.optBoolean("away"),
                )
            } catch (_: Exception) {
                null
            }
    }
}

/**
 * The game check's pass marks (batch 2, approved 2026-12-15). They are starting marks: the streaming test on the
 * server is there to correct them, and the server's own part of the delay isn't in them yet.
 */
object GameCheckRules {
    const val GOOD_MBPS = 25.0
    const val OK_MBPS = 12.0
    const val GOOD_DELAY_MS = 40.0
    const val OK_DELAY_MS = 70.0
    const val GOOD_LATE = 0.02
    const val OK_LATE = 0.10

    /** Checked again after this long, and whenever the device is on another network */
    const val FRESH_DAYS = 30
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val RETRY_MS = 60L * 60 * 1000

    /** At 30 pictures a second each one waits one more 60th of a second */
    private const val SLOW_PICTURE_MS = 17.0

    /** An answer this much later than usual is a stutter the player would feel */
    private const val LATE_MS = 30.0

    fun speedFit(mbps: Double): StreamFit =
        when {
            mbps >= GOOD_MBPS -> StreamFit.GOOD
            mbps >= OK_MBPS -> StreamFit.OK
            else -> StreamFit.BAD
        }

    fun steadyFit(lateShare: Double): StreamFit =
        when {
            lateShare <= GOOD_LATE -> StreamFit.GOOD
            lateShare <= OK_LATE -> StreamFit.OK
            else -> StreamFit.BAD
        }

    fun delayFit(
        delayMs: Double,
        picture: StreamPicture = StreamPicture.SHARP,
    ): StreamFit {
        val felt = delayMs + if (picture == StreamPicture.LIGHT) SLOW_PICTURE_MS else 0.0
        return when {
            felt < GOOD_DELAY_MS -> StreamFit.GOOD
            felt <= OK_DELAY_MS -> StreamFit.OK
            else -> StreamFit.BAD
        }
    }

    fun median(values: List<Double>): Double = if (values.isEmpty()) 0.0 else values.sorted()[values.size / 2]

    /** Share of answers that came much later than usual; [lost] ones never came at all */
    fun lateShare(
        answersMs: List<Double>,
        lost: Int = 0,
    ): Double {
        val all = answersMs.size + lost
        if (all == 0) return 1.0
        val usual = median(answersMs)
        return (answersMs.count { it > usual + LATE_MS } + lost).toDouble() / all
    }

    /**
     * How one clip went, from each picture's delay in the order they were handed over. The first few are left out:
     * a chip that is just starting up is always slow. Null when too few came back to tell.
     */
    fun decodeRun(
        height: Int,
        codec: String,
        delaysMs: List<Double>,
        sent: Int,
    ): DecodeRun? {
        val steady = delaysMs.drop(WARM_UP)
        if (steady.size < WARM_UP) return null
        val part = steady.size / 3
        val growing = median(steady.takeLast(part)) - median(steady.take(part)) > SLOW_PICTURE_MS
        return DecodeRun(height, codec, median(steady), keepsUp = !growing && delaysMs.size >= sent * 0.95)
    }

    private const val WARM_UP = 15

    /** The sharpest picture that stays quick and smooth here, with the video kind this chip is fastest at */
    fun bestPicture(
        mbps: Double,
        networkMs: Double,
        runs: List<DecodeRun>,
    ): Pair<StreamPicture, DecodeRun?> {
        val sharp = runs.filter { it.height == 1080 && it.keepsUp }.minByOrNull { it.delayMs }
        val lighter = runs.filter { it.height == 720 && it.keepsUp }.minByOrNull { it.delayMs }
        if (sharp != null && mbps >= GOOD_MBPS) {
            val delay = networkMs + sharp.delayMs
            // A full picture that takes too long gives way to a lighter one, if that is really quicker
            if (delay < GOOD_DELAY_MS || lighter == null || lighter.delayMs > sharp.delayMs - 2) {
                return StreamPicture.SHARP to sharp
            }
        }
        val smaller = lighter ?: sharp
        if (smaller != null) return StreamPicture.BALANCED to smaller
        return StreamPicture.LIGHT to runs.minByOrNull { it.delayMs }
    }

    fun judge(
        at: Long,
        network: String,
        mbps: Double,
        networkMs: Double,
        lateShare: Double,
        runs: List<DecodeRun>,
    ): GameCheckResult {
        val measured = runs.isNotEmpty()
        val (picture, run) =
            if (measured) {
                bestPicture(mbps, networkMs, runs)
            } else {
                (if (mbps >= GOOD_MBPS) StreamPicture.SHARP else StreamPicture.BALANCED) to null
            }
        val decodeMs = run?.delayMs ?: -1.0
        val delay = delayFit(networkMs + decodeMs.coerceAtLeast(0.0), picture)
        val worst = maxOf(speedFit(mbps), steadyFit(lateShare), delay)
        // Good means the full picture: a lighter one is never better than OK
        val fit = if (picture == StreamPicture.SHARP) worst else maxOf(worst, StreamFit.OK)
        return GameCheckResult(at, network, fit, picture, run?.codec.orEmpty(), mbps, networkMs, lateShare, decodeMs)
    }

    /** Away from home nothing is measured: streamed games are for home only (picked in batch 1) */
    fun awayResult(
        at: Long,
        network: String,
    ) = GameCheckResult(at, network, StreamFit.BAD, StreamPicture.LIGHT, "", 0.0, 0.0, 0.0, -1.0, away = true)

    fun needsCheck(
        last: GameCheckResult?,
        network: String,
        now: Long,
    ): Boolean =
        when {
            last == null -> true
            last.network != network -> true
            now < last.at -> true
            !last.complete -> now - last.at > RETRY_MS
            else -> now - last.at > FRESH_DAYS * DAY_MS
        }

    /** The numbers behind it, for the Server page */
    fun detail(r: GameCheckResult): String =
        if (r.away) {
            "Checked away from home"
        } else {
            listOfNotNull(
                "${r.mbps.roundToInt()} Mbps",
                "network ${r.networkMs.roundToInt()} ms",
                if (r.decodeMs >= 0) "video chip ${r.decodeMs.roundToInt()} ms (${r.codec})" else "video chip not measured",
                if (r.lateShare > GOOD_LATE) "${(r.lateShare * 100).roundToInt()}% late" else null,
                "${r.picture.height}p, ${r.picture.fps} pictures a second".takeIf { r.fit != StreamFit.BAD },
            ).joinToString(", ")
        }
}
