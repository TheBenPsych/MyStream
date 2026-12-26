package com.github.damontecres.wholphin.ui.main

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.Display
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.MainActivity
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.services.DeviceProfileService
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.services.PlayerFactory
import com.github.damontecres.wholphin.services.PreviewPlayers
import com.github.damontecres.wholphin.services.SpeedUpInstall
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.ui.playback.SurroundPassthrough
import com.github.damontecres.wholphin.ui.playback.isSoftwareVideoDecoder
import com.github.damontecres.wholphin.ui.touch.isTvDevice
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.math.roundToInt

/*
 * Check this TV / phone / tablet (Ben 2026-12-09: "an all in one tester for a TV to find any issues and then it creates
 * a report to give to you"; design https://claude.ai/artifact/A13VgnMq9yQADtYVdHUfBg). Server > Tools > Check this TV.
 *
 * Only looks: it never changes a setting. It plays Tower's test clips (benflix_devicecheck.py) with the sound off in the
 * real player, opens the video chip directly, times the line to Tower, wakes a drive, and reads memory, space, refresh
 * rates and the remote. Problems come first in plain words, and the report goes to Tower (Server > Health > Device
 * checks) so a TV's report can be copied on a phone or computer.
 */

/** How one check went */
enum class Verdict { GOOD, WARN, BAD, SKIP }

data class CheckLine(
    val title: String,
    val verdict: Verdict,
    /** A few words after the title, like "212 Mbps" */
    val short: String,
    /** What it means for watching, shown when it isn't Good */
    val why: String? = null,
    /** The numbers and names for Claude (the report only) */
    val detail: String = short,
    val group: String = "",
)

enum class CheckPhase { IDLE, RUNNING, REMOTE, TOUCH, DONE }

data class DeviceCheckState(
    val phase: CheckPhase = CheckPhase.IDLE,
    val long: Boolean = false,
    val step: Int = 0,
    val total: Int = 0,
    /** What it's doing right now, like "Playing a 4K HDR test clip" */
    val now: String = "",
    val lines: List<CheckLine> = emptyList(),
    val upcoming: List<String> = emptyList(),
    /** The test clip's player while one plays (the page shows it in a small window) */
    val player: Player? = null,
    val clipLabel: String = "",
    /** Remote check: the button to press now; touch check: which dot (0-2) */
    val prompt: String = "",
    val dot: Int = 0,
    val report: String? = null,
    val headline: String = "",
    val level: Verdict = Verdict.GOOD,
    val savedOnTower: Boolean = false,
    val towerProblem: String? = null,
    val stopped: Boolean = false,
    /** The last check on this device, from before (for the Start page) */
    val lastWhen: Long = 0,
    val lastHeadline: String = "",
    val lastLevel: Verdict = Verdict.GOOD,
    val lastReport: String? = null,
    val showLast: Boolean = false,
    /** Menu smoothness check (Ben 2026-12-12, P6): the look the moving test scene is drawn in now ("calm" or "glass") */
    val lookTest: String? = null,
)

/** What a test clip did in the player */
private data class ClipRun(
    val error: String? = null,
    val firstFrameMs: Long = -1,
    val decoder: String = "",
    val audioDecoder: String = "",
    val audioError: String? = null,
    val shown: Int = 0,
    val dropped: Int = 0,
    val rebuffers: Int = 0,
    val stallMs: Long = 0,
    val hdr: Boolean = false,
    val cues: Int = 0,
    val textMime: String = "",
    val bytesFirst15s: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
)

/** One Tower test clip, as /api/devicecheck/clips lists it */
private data class Clip(
    val name: String,
    val what: String,
    val path: String,
    val kind: String,
    val height: Int,
)

/** Which kind of device this is, in the words the page uses */
fun deviceWord(context: Context): String =
    when {
        isTvDevice(context) -> "TV"
        context.resources.configuration.smallestScreenWidthDp >= 600 -> "tablet"
        else -> "phone"
    }

@HiltViewModel
@OptIn(UnstableApi::class)
class DeviceCheckViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val helper: GameLibraryClient,
        private val playerFactory: PlayerFactory,
        private val preferences: DataStore<AppPreferences>,
        private val updateChecker: UpdateChecker,
        private val deviceProfileService: DeviceProfileService,
    ) : ViewModel() {
        private val prefs = context.getSharedPreferences("benflix_devicecheck", Context.MODE_PRIVATE)
        private val _state = MutableStateFlow(loadLast(DeviceCheckState()))
        val state: StateFlow<DeviceCheckState> = _state

        val word: String = deviceWord(context)
        val isTv = word == "TV"
        private var job: Job? = null
        private var keyWait: CompletableDeferred<Pair<String, Long>>? = null
        private var tapWait: CompletableDeferred<Boolean>? = null

        private val quick =
            OkHttpClient
                .Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .build()
        private val slow =
            OkHttpClient
                .Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()

        private fun loadLast(s: DeviceCheckState): DeviceCheckState =
            s.copy(
                lastWhen = prefs.getLong("at", 0),
                lastHeadline = prefs.getString("headline", "") ?: "",
                lastLevel = runCatching { Verdict.valueOf(prefs.getString("level", "GOOD") ?: "GOOD") }.getOrDefault(Verdict.GOOD),
                lastReport = prefs.getString("report", null),
            )

        fun showLast(show: Boolean) = _state.update { it.copy(showLast = show) }

        fun backToStart() = _state.update { loadLast(DeviceCheckState()) }

        // ------------------------------------------------------------------------------------------- running it

        fun start(long: Boolean) {
            if (job?.isActive == true) return
            job =
                viewModelScope.launch {
                    try {
                        run(long)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Device check failed")
                        add(
                            CheckLine(
                                "The check itself",
                                Verdict.BAD,
                                "Stopped by an error",
                                "Glowfin hit a problem running the check. The report says where.",
                                ex.toString(),
                            ),
                        )
                        finish()
                    }
                }
        }

        /** Back (or Stop): keeps what's done so far */
        fun stop() {
            val j = job ?: return
            if (!j.isActive) return
            _state.update { it.copy(stopped = true) }
            keyWait?.cancel()
            tapWait?.cancel()
            j.cancel()
            viewModelScope.launch {
                watching = false
                releasePlayer()
                // A stop in the middle of the refresh rate check: back to the TV's own picture mode
                if (isTv) runCatching { MainActivity.instance.changeDisplayMode(0) }
                finish()
            }
        }

        /** The remote check: a button arrived (name, how late in ms) */
        fun key(
            name: String,
            lateMs: Long,
        ): Boolean {
            val w = keyWait ?: return false
            w.complete(name to lateMs)
            return true
        }

        fun tapped() {
            tapWait?.complete(true)
        }

        fun skipInteractive() {
            keyWait?.complete("" to -1)
            tapWait?.complete(false)
        }

        override fun onCleared() {
            job?.cancel()
            _state.value.player?.release()
            super.onCleared()
        }

        private fun add(line: CheckLine) {
            _state.update { s -> s.copy(lines = s.lines + line, step = s.step + 1, upcoming = s.upcoming.drop(1)) }
        }

        private fun doing(text: String) = _state.update { it.copy(now = text) }

        // While the check runs: Tower is asked every second (to spot Wi-Fi drops) and the screen's frames are timed
        private data class Ping(
            val at: Long,
            val ok: Boolean,
            val ms: Long,
        )

        private val pings = mutableListOf<Ping>()
        private var longestFreezeMs = 0L
        private var ignoreFreezeUntil = 0L
        private var watching = false
        private var startedAt = 0L
        private var cpuAtStart = 0L
        private var gcCountStart = 0L
        private var gcTimeStart = 0L
        private val runs = mutableMapOf<String, ClipRun>()

        private fun frameWatch() {
            var last = 0L
            val cb =
                object : Choreographer.FrameCallback {
                    override fun doFrame(frameTimeNanos: Long) {
                        if (!watching) return
                        val now = SystemClock.uptimeMillis()
                        if (last > 0 && now > ignoreFreezeUntil) {
                            longestFreezeMs = maxOf(longestFreezeMs, now - last)
                        }
                        last = now
                        Choreographer.getInstance().postFrameCallback(this)
                    }
                }
            Handler(Looper.getMainLooper()).post { Choreographer.getInstance().postFrameCallback(cb) }
        }

        private fun pingWatch() =
            viewModelScope.launch(WholphinDispatchers.IO) {
                while (isActive && watching) {
                    val began = SystemClock.elapsedRealtime()
                    val ok =
                        try {
                            quick.newCall(request("/api/devicecheck/ping")).execute().use { it.isSuccessful }
                        } catch (_: Exception) {
                            false
                        }
                    val took = SystemClock.elapsedRealtime() - began
                    synchronized(pings) { pings.add(Ping(began, ok, took)) }
                    delay((1000 - took).coerceAtLeast(100))
                }
            }

        private fun request(path: String): Request =
            Request
                .Builder()
                .url(helper.address.trimEnd('/') + path)
                .header("X-Benflix-Token", helper.token)
                .build()

        private fun towerUrl(path: String): String {
            val sep = if (path.contains("?")) "&" else "?"
            return helper.address.trimEnd('/') + "/" + path.trimStart('/') + sep + "api_key=" + android.net.Uri.encode(helper.token)
        }

        private suspend fun run(long: Boolean) {
            val tv = isTv
            val steps =
                buildList {
                    addAll(listOf("Glowfin version", "Device and Android", "Busy in the background", "Free space", "Settings that matter"))
                    addAll(listOf("Tower's apps", "Line to Tower", "Wake a sleeping drive"))
                    addAll(listOf("Video chip", "Two videos at once"))
                    addAll(listOf("1080p H.264", "1080p 10-bit HEVC", "4K HDR10", "Dolby Vision", "AV1", "Anime subtitles"))
                    addAll(listOf("Converted copy (H.264)", "Converted copy (HEVC)"))
                    if (tv) add("Refresh rate")
                    addAll(listOf("Stereo sound", "Surround sound", "DTS and TrueHD"))
                    if (long) add("Stall watch")
                    add("Menu smoothness")
                    add(if (tv) "Remote buttons" else "Touch check")
                    addAll(listOf("Cold and warm start", "Wi-Fi drops", "Delay to Tower", "Memory"))
                }
            _state.value =
                loadLast(DeviceCheckState()).copy(
                    phase = CheckPhase.RUNNING,
                    long = long,
                    total = steps.size,
                    upcoming = steps,
                    now = "Starting",
                )
            synchronized(pings) { pings.clear() }
            runs.clear()
            longestFreezeMs = 0
            startedAt = SystemClock.elapsedRealtime()
            cpuAtStart = android.os.Process.getElapsedCpuTime()
            gcCountStart = gcStat("art.gc.blocking-gc-count")
            gcTimeStart = gcStat("art.gc.blocking-gc-time")
            watching = true
            frameWatch()
            pingWatch()
            withContext(WholphinDispatchers.Main) { PreviewPlayers.freeAll() }
            try {
                val appPrefs = preferences.data.first()
                // This device
                add(versionLine())
                add(deviceLine())
                add(busyLine())
                add(spaceLine())
                add(settingsLine(appPrefs))
                // Tower
                add(towerAppsLine())
                add(speedLine(long))
                add(wakeLine())
                // Picture
                doing("Opening the video chip")
                add(chipLine())
                add(twoAtOnceLine())
                val clips = clipList()
                add(clipLine(clips, "h264", "1080p H.264", appPrefs, if (long) 30 else 10))
                add(clipLine(clips, "hevc10", "1080p 10-bit HEVC", appPrefs, if (long) 30 else 10))
                add(clipLine(clips, "hdr10", "4K HDR10", appPrefs, if (long) 30 else 10))
                add(dolbyVisionLine())
                add(clipLine(clips, "av1", "AV1", appPrefs, if (long) 30 else 10))
                add(clipLine(clips, "ass", "Anime subtitles", appPrefs, 8))
                add(clipLine(clips, "hls_h264", "Converted copy (H.264)", appPrefs, if (long) 30 else 10))
                add(clipLine(clips, "hls_hevc", "Converted copy (HEVC)", appPrefs, if (long) 360 else 10))
                if (tv) add(refreshLine(appPrefs))
                addAll(soundLines())
                if (long) add(stallLine(appPrefs))
                add(lookLine())
                add(if (tv) remoteLine() else touchLine())
                add(startLine())
            } finally {
                watching = false
                withContext(NonCancellable) { releasePlayer() }
            }
            add(dropsLine())
            add(delayLine())
            add(memoryLine())
            finish()
        }

        private fun addAll(lines: List<CheckLine>) = lines.forEach { add(it) }

        /** One look's run in the menu smoothness check */
        private data class LookRun(
            val frames: Int,
            val slow: Int,
            val worstMs: Long,
            val seconds: Float,
            /** Counted from Android's whole-frame report (graphics chip included), not just the app's drawing step */
            val wholeFrame: Boolean = false,
        ) {
            val fps: Int get() = if (seconds > 0f) (frames / seconds).toInt() else 0
        }

        /**
         * Menu smoothness (Ben 2026-12-12, P6): the page shows a moving scene like a Home row (posters sliding past, the
         * side menu, tabs), first in the Calm look and then in the Glass look, and counts how many frames came late
         * on this screen. So the cost of the glass look on each TV is a real number, not a guess.
         */
        private suspend fun lookLine(): CheckLine {
            doing("Sliding a test row in the Calm look")
            val calm = lookRun("calm")
            doing("Sliding a test row in the Glass look")
            val glass = lookRun("glass")
            _state.update { it.copy(lookTest = null) }
            if (calm.frames < 10 || glass.frames < 10) {
                return CheckLine(
                    "Menu smoothness",
                    Verdict.SKIP,
                    "Couldn't measure",
                    null,
                    "calm ${calm.frames} frames, glass ${glass.frames} frames",
                )
            }
            val calmShare = calm.slow.toFloat() / calm.frames
            val glassShare = glass.slow.toFloat() / glass.frames
            val verdict =
                when {
                    glassShare > .2f || glass.worstMs > 250 -> Verdict.BAD
                    glassShare > .08f || glassShare - calmShare > .05f -> Verdict.WARN
                    else -> Verdict.GOOD
                }
            return CheckLine(
                "Menu smoothness",
                verdict,
                "Calm ${calm.fps} fps · Glass ${glass.fps} fps",
                when (verdict) {
                    Verdict.BAD -> "Rows stutter in the Glass look on this screen. Calm (or Lite mode) will feel smoother here."
                    Verdict.WARN -> "The Glass look is a little less smooth than Calm on this screen."
                    else -> null
                },
                "calm: ${calm.frames} frames in ${"%.1f".format(
                    Locale.US,
                    calm.seconds,
                )} s, ${calm.slow} late, worst ${calm.worstMs} ms | " +
                    "glass: ${glass.frames} frames in ${"%.1f".format(
                        Locale.US,
                        glass.seconds,
                    )} s, ${glass.slow} late, worst ${glass.worstMs} ms | " +
                    if (calm.wholeFrame && glass.wholeFrame) "whole frames timed" else "app drawing step only",
            )
        }

        private suspend fun lookRun(look: String): LookRun {
            _state.update { it.copy(lookTest = look) }
            // let the scene draw and settle before counting
            delay(LOOK_SETTLE_MS)
            val refresh =
                (context.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager)
                    ?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
                    ?.refreshRate
                    ?.takeIf { it > 1f } ?: 60f
            val lateMs = 1000f / refresh * 1.5f
            var frames = 0
            var slow = 0
            var worst = 0L
            var last = 0L
            var counting = true
            val began = SystemClock.uptimeMillis()
            val cb =
                object : Choreographer.FrameCallback {
                    override fun doFrame(frameTimeNanos: Long) {
                        if (!counting) return
                        val now = frameTimeNanos / 1_000_000
                        if (last > 0) {
                            val gap = now - last
                            frames++
                            if (gap > lateMs) slow++
                            worst = maxOf(worst, gap)
                        }
                        last = now
                        Choreographer.getInstance().postFrameCallback(this)
                    }
                }
            withContext(WholphinDispatchers.Main) {
                LookFrames.start(lateMs)
                Choreographer.getInstance().postFrameCallback(cb)
            }
            delay(LOOK_RUN_MS)
            // Bug batch 1 (N6): the count above only sees the app's own drawing step. The Glass look's extra work is
            // done after it, by the TV's graphics chip, so Android's own frame report (which times the whole frame,
            // chip included) is used wherever the TV has it (Android 7 and newer).
            val whole =
                withContext(WholphinDispatchers.Main) {
                    counting = false
                    LookFrames.stop()
                }
            val seconds = (SystemClock.uptimeMillis() - began) / 1000f
            return if (whole.frames >= 10) {
                LookRun(whole.frames, whole.slow, whole.worstMs, seconds, wholeFrame = true)
            } else {
                LookRun(frames, slow, worst, seconds)
            }
        }

        // ------------------------------------------------------------------------------------------- this device

        private suspend fun versionLine(): CheckLine {
            doing("Looking for a newer Glowfin")
            val installed = updateChecker.getInstalledVersion()
            val newest =
                try {
                    withTimeoutOrNull(10_000) { updateChecker.getRelease(installed) }?.version
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    null
                }
            val behind = newest != null && newest.isGreaterThan(installed)
            return CheckLine(
                "Glowfin version",
                if (behind) Verdict.WARN else Verdict.GOOD,
                if (behind) "$installed, $newest is out" else "$installed",
                if (behind) "A newer Glowfin is out. Update from the side menu, then check again." else null,
                "Glowfin $installed" + (newest?.let { " (newest $it)" } ?: " (couldn't see the newest)"),
            )
        }

        private fun deviceLine(): CheckLine {
            val display = ContextCompat.getDisplayOrDefault(context)
            val modes =
                display.supportedModes
                    .orEmpty()
                    .sortedWith(
                        compareByDescending<Display.Mode> { it.physicalWidth * it.physicalHeight }.thenByDescending { it.refreshRate },
                    )
            val modeText =
                modes
                    .groupBy { "${it.physicalWidth}x${it.physicalHeight}" }
                    .entries
                    .joinToString("; ") { (size, list) -> "$size @ " + list.joinToString("/") { hz(it.refreshRate) } + " Hz" }
            val launcher =
                try {
                    context.packageManager
                        .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                        ?.activityInfo
                        ?.packageName ?: "?"
                } catch (_: Exception) {
                    "?"
                }
            val offApps =
                try {
                    context.packageManager
                        .getInstalledApplications(0)
                        .count { (it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0 && !it.enabled }
                } catch (_: Exception) {
                    -1
                }
            val old = Build.VERSION.SDK_INT < Build.VERSION_CODES.O
            val noModes = modes.isEmpty()
            val detail =
                "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}) | Android ${Build.VERSION.RELEASE} (API " +
                    "${Build.VERSION.SDK_INT}) | " +
                    "${Runtime.getRuntime().availableProcessors()} cores | display modes: ${modeText.ifBlank { "none reported" }} | " +
                    "now ${display.mode?.let { "${it.physicalWidth}x${it.physicalHeight} @ ${hz(it.refreshRate)} Hz" } ?: "unknown"} | " +
                    "home-screen app: $launcher | system apps turned off: ${if (offApps < 0) "can't see" else offApps}"
            return CheckLine(
                "Device and Android",
                when {
                    old -> Verdict.BAD
                    noModes -> Verdict.WARN
                    else -> Verdict.GOOD
                },
                "${Build.MODEL}, Android ${Build.VERSION.RELEASE}",
                when {
                    old -> "Android 7 or older. Many videos and features won't work well on it."
                    noModes -> "This $word doesn't say which picture modes it has, so Glowfin can't match a movie's frame rate."
                    else -> null
                },
                detail,
            )
        }

        private fun busyLine(): CheckLine {
            doing("Checking what's busy")
            val installing =
                SpeedUpInstall.stillInstalling(context) ||
                    runCatching {
                        context.packageManager.packageInstaller.mySessions
                            .any { it.isActive }
                    }.getOrDefault(false)
            val load = loadAverage()
            val cores = Runtime.getRuntime().availableProcessors()
            val busy = load != null && load / cores > 0.8f
            val loadText =
                load?.let { "load ${"%.1f".format(Locale.US, it)} on $cores cores" } ?: "Android doesn't show the processor's load"
            return CheckLine(
                "Busy in the background",
                when {
                    installing -> Verdict.WARN
                    busy -> Verdict.WARN
                    else -> Verdict.GOOD
                },
                when {
                    installing -> "An update is still installing"
                    busy -> "The processor is busy"
                    else -> "Nothing heavy"
                },
                when {
                    installing -> {
                        "A Glowfin update is still going in, so everything is slower than usual and Glowfin will " +
                            "close by itself when it finishes. Check again after that."
                    }

                    busy -> {
                        "Something else is keeping the processor busy, so results may look worse than they are."
                    }

                    else -> {
                        null
                    }
                },
                "update installing: ${if (installing) "yes" else "no"} | $loadText",
            )
        }

        private fun loadAverage(): Float? =
            try {
                File("/proc/loadavg")
                    .readText()
                    .trim()
                    .split(" ")
                    .firstOrNull()
                    ?.toFloatOrNull()
            } catch (_: Exception) {
                null
            }

        private fun spaceLine(): CheckLine {
            val free = updateChecker.freeBytes()
            val total =
                try {
                    android.os.StatFs(context.filesDir.path).totalBytes
                } catch (_: Exception) {
                    -1L
                }
            val mb = free / 1_000_000
            val low = free in 0 until 500_000_000L
            val veryLow = free in 0 until 300_000_000L
            return CheckLine(
                "Free space",
                when {
                    veryLow -> Verdict.BAD
                    low -> Verdict.WARN
                    else -> Verdict.GOOD
                },
                if (free < 0) "Android didn't say" else size(free) + " free",
                when {
                    veryLow -> "Only $mb MB left. Updates need about 300 MB, so the next one may not fit."
                    low -> "Only $mb MB left. Updates need about 300 MB, so it's getting tight."
                    else -> null
                },
                "${size(free)} free of ${if (total > 0) size(total) else "?"}",
            )
        }

        private fun settingsLine(appPrefs: AppPreferences): CheckLine {
            val pb = appPrefs.playbackPreferences
            val lite = LiteMode.isOn(context)
            val surround = SurroundPassthrough.isOn(context)
            val refresh = pb.refreshRateSwitching
            val backend = pb.playerBackend
            val odd = isTv && !refresh
            return CheckLine(
                "Settings that matter",
                if (odd) Verdict.WARN else Verdict.GOOD,
                listOf(
                    "Lite ${if (lite) "on" else "off"}",
                    "Surround ${if (surround) "on" else "off"}",
                    "Refresh switching ${if (refresh) "on" else "off"}",
                ).joinToString(", "),
                if (odd) "Refresh switching is off, so 24 fps movies can look a little jumpy on this TV." else null,
                "Lite ${if (lite) "on" else "off"} | Surround passthrough ${if (surround) "on" else "off"} | " +
                    "Refresh switching ${if (refresh) "on" else "off"} | player $backend | " +
                    "AV1 ${pb.overrides.decodeAv1} | extensions ${pb.overrides.mediaExtensionsEnabled} | ASS " +
                    "${pb.overrides.assPlaybackMode}",
            )
        }

        // ------------------------------------------------------------------------------------------------ Tower

        private suspend fun towerAppsLine(): CheckLine =
            withContext(WholphinDispatchers.IO) {
                doing("Asking Tower")
                val helperOk =
                    try {
                        quick
                            .newCall(
                                Request.Builder().url(helper.address.trimEnd('/') + "/health").build(),
                            ).execute()
                            .use { it.isSuccessful }
                    } catch (_: Exception) {
                        false
                    }
                val jfOk =
                    try {
                        slow
                            .newCall(Request.Builder().url(helper.jellyfinUrl.trimEnd('/') + "/System/Info/Public").build())
                            .execute()
                            .use { it.isSuccessful }
                    } catch (_: Exception) {
                        false
                    }
                val away = helper.address.contains(GameLibraryClient.AWAY_PATH)
                CheckLine(
                    "Tower's apps",
                    if (helperOk && jfOk) Verdict.GOOD else Verdict.BAD,
                    when {
                        helperOk && jfOk -> "Both answer"
                        !jfOk && !helperOk -> "Neither answers"
                        !jfOk -> "Jellyfin doesn't answer"
                        else -> "Tower's helper doesn't answer"
                    },
                    if (helperOk && jfOk) null else "Without both, videos or this check can't work. Check Tower is on, then check again.",
                    "Jellyfin ${if (jfOk) "ok" else "no answer"} at ${helper.jellyfinUrl} | helper " +
                        "${if (helperOk) "ok" else "no answer"} at " +
                        "${helper.address} (${if (away) "away address" else "home address"})",
                )
            }

        private suspend fun speedLine(long: Boolean): CheckLine =
            withContext(WholphinDispatchers.IO) {
                doing("Timing the line to Tower")
                val limitMs = if (long) 20_000L else 10_000L
                var bytes = 0L
                var tookMs = 0L
                var error: String? = null
                try {
                    val began = SystemClock.elapsedRealtime()
                    slow.newCall(request("/api/devicecheck/speed?mb=${if (long) 300 else 120}")).execute().use { resp ->
                        if (!resp.isSuccessful) error = "Tower answered ${resp.code}"
                        val input = resp.body.byteStream()
                        val buf = ByteArray(256 * 1024)
                        while (SystemClock.elapsedRealtime() - began < limitMs) {
                            val n = input.read(buf)
                            if (n < 0) break
                            bytes += n
                        }
                    }
                    tookMs = SystemClock.elapsedRealtime() - began
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    error = ex.javaClass.simpleName
                }
                val mbps = if (tookMs > 0) bytes * 8 / 1000.0 / tookMs else 0.0
                val net = networkWords()
                CheckLine(
                    "Line to Tower",
                    when {
                        error != null && bytes == 0L -> Verdict.BAD
                        mbps < 25 -> Verdict.BAD
                        mbps < 60 -> Verdict.WARN
                        else -> Verdict.GOOD
                    },
                    if (bytes > 0) "${mbps.roundToInt()} Mbps" else "Couldn't time it",
                    when {
                        bytes == 0L -> "Tower didn't send the test data ($error)."
                        mbps < 25 -> "Too slow for most movies, so they'll stop to load. A cable or moving closer to the router helps."
                        mbps < 60 -> "Fine for 1080p, too slow for big 4K copies."
                        else -> null
                    },
                    "${"%.0f".format(Locale.US, mbps)} Mbps down (${size(bytes)} in ${tookMs / 1000.0} s) | $net" +
                        (error?.let { " | $it" } ?: ""),
                )
            }

        private fun networkWords(): String =
            try {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
                when {
                    caps == null -> {
                        "no network seen"
                    }

                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> {
                        "wired"
                    }

                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                        "Wi-Fi" +
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && caps.signalStrength != Int.MIN_VALUE) {
                                ", signal ${caps.signalStrength} dBm"
                            } else {
                                ""
                            }
                    }

                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> {
                        "mobile data"
                    }

                    else -> {
                        "other network"
                    }
                } + ", ${caps?.linkDownstreamBandwidthKbps?.let { "${it / 1000} Mbps link" } ?: ""}"
            } catch (_: Exception) {
                "network unknown"
            }

        private suspend fun wakeLine(): CheckLine =
            withContext(WholphinDispatchers.IO) {
                doing("Waking a sleeping drive on Tower")
                val began = SystemClock.elapsedRealtime()
                val answer =
                    try {
                        JSONObject(
                            OkHttpClient
                                .Builder()
                                .connectTimeout(5, TimeUnit.SECONDS)
                                .readTimeout(45, TimeUnit.SECONDS)
                                .build()
                                .newCall(request("/api/devicecheck/wake"))
                                .execute()
                                .use { it.body.string() },
                        )
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        JSONObject().put("ok", false).put("error", ex.javaClass.simpleName)
                    }
                val total = SystemClock.elapsedRealtime() - began
                wakeMs = if (answer.optBoolean("ok")) answer.optLong("ms") else -1
                if (!answer.optBoolean("ok")) {
                    return@withContext CheckLine(
                        "Wake a sleeping drive",
                        Verdict.SKIP,
                        "Couldn't try",
                        null,
                        "couldn't: ${answer.optString("error")}",
                    )
                }
                val ms = answer.optLong("ms")
                CheckLine(
                    "Wake a sleeping drive",
                    when {
                        ms > 15_000 -> Verdict.BAD
                        ms > 10_000 -> Verdict.WARN
                        else -> Verdict.GOOD
                    },
                    if (answer.optBoolean("asleep")) "${secs(ms)} (it was asleep)" else "${secs(ms)} (already awake)",
                    if (ms >
                        10_000
                    ) {
                        "A sleeping drive took a long time to wake, so the first video of the day can sit on loading."
                    } else {
                        null
                    },
                    "Tower read ${answer.optString(
                        "folder",
                    )} in $ms ms (${if (answer.optBoolean("asleep")) "drive was asleep" else "drive awake"}), $total ms round trip",
                )
            }

        private var wakeMs = -1L

        // -------------------------------------------------------------------------------------------- the video chip

        private fun hardwareDecoders(mime: String): List<MediaCodecInfo> =
            MediaCodecList(MediaCodecList.REGULAR_CODECS)
                .codecInfos
                .filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, true) } }
                .filter { info ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info.isHardwareAccelerated else !isSoftwareVideoDecoder(info.name)
                }

        /** Opens and starts a decoder, then lets go of it. Null when it worked, else what went wrong. */
        private fun tryOpen(
            name: String,
            mime: String,
            keep: MutableList<MediaCodec>? = null,
        ): String? {
            var codec: MediaCodec? = null
            return try {
                codec = MediaCodec.createByCodecName(name)
                codec.configure(MediaFormat.createVideoFormat(mime, 1920, 1080), null, null, 0)
                codec.start()
                if (keep != null) {
                    keep.add(codec)
                    codec = null
                }
                null
            } catch (ex: Exception) {
                val code = (ex as? MediaCodec.CodecException)?.let { " (0x%08x)".format(it.errorCode) }.orEmpty()
                "${ex.javaClass.simpleName}$code: ${ex.message?.take(120)}"
            } finally {
                codec?.let {
                    runCatching { it.stop() }
                    runCatching { it.release() }
                }
            }
        }

        private suspend fun chipLine(): CheckLine =
            withContext(WholphinDispatchers.IO) {
                val mimes =
                    listOf(
                        "H.264" to MediaFormat.MIMETYPE_VIDEO_AVC,
                        "HEVC" to MediaFormat.MIMETYPE_VIDEO_HEVC,
                        "VP9" to MediaFormat.MIMETYPE_VIDEO_VP9,
                        "AV1" to "video/av01",
                    )
                val results =
                    mimes.mapNotNull { (label, mime) ->
                        val first = hardwareDecoders(mime).firstOrNull() ?: return@mapNotNull Triple(label, "-", "no chip decoder")
                        Triple(label, first.name, tryOpen(first.name, mime))
                    }
                val failed = results.filter { it.third != null && it.third != "no chip decoder" }
                val noMemory = failed.any { it.third!!.contains("0xfffffff4") || it.third!!.contains("NO_MEMORY", true) }
                val mainFailed = failed.any { it.first == "H.264" || it.first == "HEVC" }
                CheckLine(
                    "Video chip",
                    when {
                        mainFailed -> Verdict.BAD
                        failed.isNotEmpty() -> Verdict.WARN
                        else -> Verdict.GOOD
                    },
                    when {
                        noMemory -> "Stuck (out of memory)"
                        failed.isNotEmpty() -> "Won't open for " + failed.joinToString { it.first }
                        else -> "Opens for " + results.filter { it.third == null }.joinToString { it.first }
                    },
                    when {
                        noMemory || mainFailed -> {
                            "The video chip won't open, so videos fall back to the slow backup decoder " +
                                "and lag. Unplug the $word for 30 seconds, then check again."
                        }

                        failed.isNotEmpty() -> {
                            "The chip won't open for ${failed.joinToString {
                                it.first
                            }}, so those videos get converted by Tower."
                        }

                        else -> {
                            null
                        }
                    },
                    results.joinToString(" | ") { (label, name, err) -> "$label: $name ${err ?: "opened"}" },
                )
            }

        private suspend fun twoAtOnceLine(): CheckLine =
            withContext(WholphinDispatchers.IO) {
                doing("Opening two videos at once")
                val mime =
                    if (hardwareDecoders(
                            MediaFormat.MIMETYPE_VIDEO_HEVC,
                        ).isNotEmpty()
                    ) {
                        MediaFormat.MIMETYPE_VIDEO_HEVC
                    } else {
                        MediaFormat.MIMETYPE_VIDEO_AVC
                    }
                val name = hardwareDecoders(mime).firstOrNull()?.name
                if (name == null) {
                    return@withContext CheckLine(
                        "Two videos at once",
                        Verdict.SKIP,
                        "No chip decoder to try",
                        null,
                        "no hardware decoder for $mime",
                    )
                }
                val held = mutableListOf<MediaCodec>()
                val first = tryOpen(name, mime, held)
                val second = if (first == null) tryOpen(name, mime, held) else null
                held.forEach {
                    runCatching { it.stop() }
                    runCatching { it.release() }
                }
                val ok = first == null && second == null
                CheckLine(
                    "Two videos at once",
                    if (ok) Verdict.GOOD else Verdict.WARN,
                    if (ok) "Both opened" else "Only one at a time",
                    if (ok) {
                        null
                    } else {
                        "The chip can only play one video at a time, so a trailer playing in the background " +
                            "can take it from the movie."
                    },
                    "$name ($mime): first ${first ?: "opened"}, second ${second ?: if (first == null) "opened" else "not tried"}",
                )
            }

        // --------------------------------------------------------------------------------------------- test clips

        private suspend fun clipList(): Map<String, Clip> =
            withContext(WholphinDispatchers.IO) {
                doing("Asking Tower for the test clips")
                try {
                    val j = helper.getJson("/api/devicecheck/clips")
                    val ready = j.optJSONObject("ready") ?: JSONObject()
                    clipsMaking = j.optBoolean("making") || j.opt("making") is String
                    ready
                        .keys()
                        .asSequence()
                        .mapNotNull { k ->
                            val c = ready.optJSONObject(k) ?: return@mapNotNull null
                            k to Clip(k, c.optString("what"), c.optString("path"), c.optString("kind"), c.optInt("height"))
                        }.toMap()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "No test clips")
                    emptyMap()
                }
            }

        private var clipsMaking = false

        private suspend fun releasePlayer() {
            val p = _state.value.player ?: return
            _state.update { it.copy(player = null, clipLabel = "") }
            withContext(WholphinDispatchers.Main) { runCatching { p.release() } }
        }

        /** Plays [url] for [seconds] (after its first picture) with the sound off, in the real player */
        private suspend fun play(
            url: String,
            label: String,
            seconds: Int,
            appPrefs: AppPreferences,
            hls: Boolean = false,
            seekToFraction: Float = 0f,
        ): ClipRun {
            var run = ClipRun()
            val creation = withContext(WholphinDispatchers.Main) { playerFactory.createVideoPlayer(PlayerBackend.EXO_PLAYER, appPrefs) }
            val player = creation.player
            val exo = player as? ExoPlayer
            val began = SystemClock.elapsedRealtime()
            var firstFrameAt = -1L
            var readyOnce = false
            var stallBegan = 0L
            var bytes15 = 0L
            var failure: String? = null
            val listener =
                object : AnalyticsListener {
                    override fun onVideoDecoderInitialized(
                        eventTime: AnalyticsListener.EventTime,
                        decoderName: String,
                        initializedTimestampMs: Long,
                        initializationDurationMs: Long,
                    ) {
                        run = run.copy(decoder = decoderName)
                    }

                    override fun onAudioDecoderInitialized(
                        eventTime: AnalyticsListener.EventTime,
                        decoderName: String,
                        initializedTimestampMs: Long,
                        initializationDurationMs: Long,
                    ) {
                        run = run.copy(audioDecoder = decoderName)
                    }

                    override fun onAudioCodecError(
                        eventTime: AnalyticsListener.EventTime,
                        audioCodecError: Exception,
                    ) {
                        run = run.copy(audioError = audioCodecError.toString().take(160))
                    }

                    override fun onVideoInputFormatChanged(
                        eventTime: AnalyticsListener.EventTime,
                        format: Format,
                        decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
                    ) {
                        run =
                            run.copy(
                                hdr = format.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084,
                                width = format.width,
                                height = format.height,
                            )
                    }

                    override fun onRenderedFirstFrame(
                        eventTime: AnalyticsListener.EventTime,
                        output: Any,
                        renderTimeMs: Long,
                    ) {
                        if (firstFrameAt < 0) firstFrameAt = SystemClock.elapsedRealtime()
                    }

                    override fun onPlaybackStateChanged(
                        eventTime: AnalyticsListener.EventTime,
                        state: Int,
                    ) {
                        val now = SystemClock.elapsedRealtime()
                        if (state == Player.STATE_READY) {
                            if (readyOnce && stallBegan > 0) run = run.copy(stallMs = run.stallMs + now - stallBegan)
                            readyOnce = true
                            stallBegan = 0
                        } else if (state == Player.STATE_BUFFERING && readyOnce) {
                            run = run.copy(rebuffers = run.rebuffers + 1)
                            stallBegan = now
                        }
                    }

                    override fun onLoadCompleted(
                        eventTime: AnalyticsListener.EventTime,
                        loadEventInfo: LoadEventInfo,
                        mediaLoadData: MediaLoadData,
                    ) {
                        if (SystemClock.elapsedRealtime() - began < 15_000) bytes15 += loadEventInfo.bytesLoaded
                    }

                    override fun onCues(
                        eventTime: AnalyticsListener.EventTime,
                        cueGroup: CueGroup,
                    ) {
                        if (cueGroup.cues.isNotEmpty()) run = run.copy(cues = run.cues + 1)
                    }

                    override fun onTracksChanged(
                        eventTime: AnalyticsListener.EventTime,
                        tracks: androidx.media3.common.Tracks,
                    ) {
                        tracks.groups
                            .firstOrNull { it.type == C.TRACK_TYPE_TEXT }
                            ?.getTrackFormat(0)
                            ?.let { f -> run = run.copy(textMime = f.sampleMimeType ?: f.codecs ?: "?") }
                    }

                    override fun onPlayerError(
                        eventTime: AnalyticsListener.EventTime,
                        error: PlaybackException,
                    ) {
                        val cause = error.cause?.let { " / ${it.javaClass.simpleName}: ${it.message?.take(120)}" }.orEmpty()
                        if (failure == null) failure = "${error.errorCodeName}$cause"
                    }
                }
            try {
                withContext(WholphinDispatchers.Main) {
                    exo?.addAnalyticsListener(listener)
                    player.volume = 0f
                    val item =
                        MediaItem
                            .Builder()
                            .setUri(url)
                            .apply { if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) }
                            .build()
                    player.trackSelectionParameters =
                        player.trackSelectionParameters
                            .buildUpon()
                            .setPreferredTextLanguage("en")
                            .setSelectUndeterminedTextLanguage(true)
                            .build()
                    player.setMediaItem(item)
                    player.prepare()
                    player.playWhenReady = true
                }
                _state.update { it.copy(player = player, clipLabel = label) }
                // Wait for the first picture (or an error) for up to 20 seconds
                val ready =
                    withTimeoutOrNull(20_000) {
                        while (firstFrameAt < 0 && failure == null) delay(50)
                        true
                    }
                failure?.let { return run.copy(error = it) }
                if (ready == null) return run.copy(error = "No picture after 20 seconds")
                run = run.copy(firstFrameMs = firstFrameAt - began)
                if (seekToFraction > 0f) {
                    // The stall watch plays from further in (not what Tower may still have in memory), and only
                    // counts pauses once it plays again after the jump
                    val d = player.duration
                    if (d > 0) player.seekTo((d * seekToFraction).toLong())
                    withTimeoutOrNull(20_000) {
                        delay(300)
                        while (player.playbackState != Player.STATE_READY && failure == null) delay(100)
                    }
                    run = run.copy(rebuffers = 0, stallMs = 0)
                }
                withContext(WholphinDispatchers.Main) { exo?.videoDecoderCounters?.let { it.ensureUpdated() } }
                val shownBefore = exo?.videoDecoderCounters?.renderedOutputBufferCount ?: 0
                val droppedBefore = exo?.videoDecoderCounters?.droppedBufferCount ?: 0
                val end = SystemClock.elapsedRealtime() + seconds * 1000L
                while (SystemClock.elapsedRealtime() < end && failure == null) {
                    delay(250)
                    val ended = withContext(WholphinDispatchers.Main) { player.playbackState == Player.STATE_ENDED }
                    if (ended) break
                }
                withContext(WholphinDispatchers.Main) { exo?.videoDecoderCounters?.ensureUpdated() }
                val counters = exo?.videoDecoderCounters
                run =
                    run.copy(
                        shown = (counters?.renderedOutputBufferCount ?: 0) - shownBefore,
                        dropped = (counters?.droppedBufferCount ?: 0) - droppedBefore,
                        bytesFirst15s = bytes15,
                    )
                failure?.let { run = run.copy(error = it) }
                return run
            } finally {
                withContext(NonCancellable) {
                    releasePlayer()
                    withContext(WholphinDispatchers.Main) { runCatching { player.release() } }
                }
            }
        }

        private suspend fun clipLine(
            clips: Map<String, Clip>,
            name: String,
            title: String,
            appPrefs: AppPreferences,
            seconds: Int,
        ): CheckLine {
            val clip = clips[name]
            val codecs = deviceProfileService.mediaCodecCapabilitiesTest
            val deviceSays =
                when (name) {
                    "hevc10", "hls_hevc" -> codecs.supportsHevc()
                    "hdr10" -> codecs.supportsHevcHDR10()
                    "av1" -> codecs.supportsAV1()
                    else -> true
                }
            if (clip == null) {
                return CheckLine(
                    title,
                    Verdict.SKIP,
                    if (deviceSays) "No test clip yet ($word says it can)" else "No test clip yet ($word says it can't)",
                    null,
                    "no Tower clip (${if (clipsMaking) "Tower is still making them" else "missing"}); device says " +
                        "${if (deviceSays) "it can play it" else "it can't play it"}",
                )
            }
            doing("Playing a ${clip.what} test clip" + if (seconds > 60) " for ${seconds / 60} minutes" else "")
            val r = play(towerUrl(clip.path), "Test clip · ${clip.what} · muted", seconds, appPrefs, hls = clip.kind == "hls")
            runs[name] = r
            val total = r.shown + r.dropped
            val lostShare = if (total > 0) r.dropped.toFloat() / total else 0f
            val software =
                r.decoder.isNotBlank() && (isSoftwareVideoDecoder(r.decoder) || r.decoder.startsWith("lib")) && clip.height >= 1080
            val subtitleProblem = name == "ass" && r.error == null && r.textMime.isBlank()
            val verdict =
                when {
                    r.error != null && !deviceSays -> Verdict.WARN

                    r.error != null -> Verdict.BAD

                    subtitleProblem -> Verdict.BAD

                    lostShare > 0.05f -> Verdict.BAD

                    software && name != "av1" -> Verdict.BAD

                    lostShare > 0.01f || software -> Verdict.WARN

                    r.rebuffers > 0 -> Verdict.WARN

                    r.firstFrameMs > 10_000 -> Verdict.WARN

                    // A screen without HDR isn't a problem to fix: it's said in the line's words instead
                    else -> Verdict.GOOD
                }
            val short =
                when {
                    r.error != null -> {
                        "Didn't play"
                    }

                    name == "ass" -> {
                        if (subtitleProblem) {
                            "Subtitle not found"
                        } else {
                            "Subtitle track read" +
                                if (r.cues > 0) " and shown" else ""
                        }
                    }

                    else -> {
                        "${r.dropped} of $total frames lost" +
                            (if (r.rebuffers > 0) ", ${r.rebuffers} pauses" else "") +
                            if (name == "hdr10" && !displayHdr()) " (this screen has no HDR, so Tower converts HDR movies)" else ""
                    }
                }
            val why =
                when {
                    r.error != null && !deviceSays -> {
                        "This $word can't play it itself, so Tower converts these videos (more " +
                            "work for Tower, a slower start)."
                    }

                    r.error != null -> {
                        "This $word says it can play it but the test clip failed. Videos like this may not start."
                    }

                    subtitleProblem -> {
                        "The styled subtitle track wasn't found, so anime signs and songs may not show."
                    }

                    software && name != "av1" -> {
                        "It played on the slow backup decoder instead of the video chip, so the " +
                            "picture lags. Unplug the $word for 30 seconds, then check again."
                    }

                    software -> {
                        "AV1 plays on the backup decoder here. Fine for 1080p on most ${word}s, but watch for lag."
                    }

                    lostShare > 0.01f -> {
                        "The picture lost ${(lostShare * 100).roundToInt()}% of its frames, so it looks jerky."
                    }

                    r.rebuffers > 0 -> {
                        "It stopped to load ${r.rebuffers} time${if (r.rebuffers != 1) "s" else ""}. The line " +
                            "to Tower may be dropping."
                    }

                    r.firstFrameMs > 10_000 -> {
                        "It took ${secs(r.firstFrameMs)} to show the first picture."
                    }

                    name == "hdr10" && !displayHdr() -> {
                        "This screen can't show HDR, so 4K HDR movies get converted by Tower " +
                            "and look a little flatter."
                    }

                    else -> {
                        null
                    }
                }
            val detail =
                if (r.error != null) {
                    "${clip.what}: ERROR ${r.error} | decoder ${r.decoder.ifBlank {
                        "none"
                    }} | device says ${if (deviceSays) "yes" else "no"}"
                } else {
                    "${clip.what}: ${r.dropped}/$total frames lost in ${seconds}s, ${r.decoder.ifBlank { "decoder ?" }}" +
                        (if (software) " (BACKUP DECODER)" else "") +
                        ", first picture ${secs(r.firstFrameMs)}" +
                        (if (r.rebuffers > 0) ", ${r.rebuffers} pauses (${secs(r.stallMs)})" else "") +
                        (
                            if (name ==
                                "hdr10"
                            ) {
                                ", HDR10 ${if (r.hdr) "seen" else "not seen"}, screen HDR ${if (displayHdr()) "yes" else "no"}"
                            } else {
                                ""
                            }
                        ) +
                        (if (name == "ass") ", text ${r.textMime.ifBlank { "none" }}, ${r.cues} cue updates" else "") +
                        (if (r.audioDecoder.isNotBlank()) ", sound ${r.audioDecoder}" else "") +
                        (r.audioError?.let { ", SOUND ERROR $it" } ?: "")
                }
            return CheckLine(title, verdict, short, why, detail)
        }

        private fun displayHdr(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                try {
                    @Suppress("DEPRECATION")
                    ContextCompat
                        .getDisplayOrDefault(context)
                        .hdrCapabilities
                        ?.supportedHdrTypes
                        ?.isNotEmpty() == true
                } catch (_: Exception) {
                    false
                }

        private fun dolbyVisionLine(): CheckLine {
            val codecs = deviceProfileService.mediaCodecCapabilitiesTest
            val decoder = codecs.supportsHevcDolbyVision()
            val screen =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    try {
                        @Suppress("DEPRECATION")
                        ContextCompat
                            .getDisplayOrDefault(context)
                            .hdrCapabilities
                            ?.supportedHdrTypes
                            ?.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION) == true
                    } catch (_: Exception) {
                        false
                    }
            val both = decoder && screen
            return CheckLine(
                "Dolby Vision",
                // Not having Dolby Vision is normal and nothing to fix, so it never keeps a check from "All good"
                Verdict.GOOD,
                if (both) "This $word can show it" else "Not on this $word, the HDR10 picture plays instead",
                null,
                "decoder ${if (decoder) "yes" else "no"}, screen ${if (screen) "yes" else "no"} (no Dolby Vision test clip: " +
                    "Tower can't make one)",
            )
        }

        // -------------------------------------------------------------------------------------------- refresh rate

        private suspend fun refreshLine(appPrefs: AppPreferences): CheckLine {
            if (!appPrefs.playbackPreferences.refreshRateSwitching) {
                return CheckLine("Refresh rate", Verdict.SKIP, "Skipped (switching is off)", null, "skipped: refresh switching is off")
            }
            doing("Switching the TV to 24 Hz and back")
            val display = ContextCompat.getDisplayOrDefault(context)
            val now = display.mode
            val target =
                display.supportedModes.orEmpty().firstOrNull {
                    it.physicalWidth == now.physicalWidth &&
                        it.physicalHeight == now.physicalHeight &&
                        kotlin.math.abs(it.refreshRate - 23.976f) < 0.6f
                }
            if (target == null) {
                return CheckLine(
                    "Refresh rate",
                    Verdict.WARN,
                    "No 24 Hz mode",
                    "This TV doesn't offer 24 Hz, so 24 fps movies shake a little (judder).",
                    "no 24 Hz mode at ${now.physicalWidth}x${now.physicalHeight}; modes: " +
                        display.supportedModes.orEmpty().joinToString { "${it.physicalWidth}x${it.physicalHeight}@${hz(it.refreshRate)}" },
                )
            }
            val there = switchTo(target.modeId)
            val back = switchTo(0, expect = now.modeId)
            val ok = there >= 0 && there < 3000
            return CheckLine(
                "Refresh rate",
                when {
                    there < 0 -> Verdict.BAD
                    !ok -> Verdict.WARN
                    else -> Verdict.GOOD
                },
                if (there <
                    0
                ) {
                    "Didn't switch"
                } else {
                    "${hz(now.refreshRate)} > ${hz(target.refreshRate)} > back in ${secs(there + maxOf(back, 0))}"
                },
                when {
                    there < 0 -> "The TV didn't switch to 24 Hz, so 24 fps movies shake a little (judder)."
                    !ok -> "The TV took ${secs(there)} to switch, so videos start with a longer black screen."
                    else -> null
                },
                "${hz(
                    now.refreshRate,
                )} -> ${hz(
                    target.refreshRate,
                )} Hz in ${if (there < 0) "never (5 s)" else "$there ms"}, back in ${if (back < 0) "never" else "$back ms"}",
            )
        }

        /** Asks for display mode [modeId] (0 = the TV's own) and waits for it; ms taken, or -1 */
        private suspend fun switchTo(
            modeId: Int,
            expect: Int = modeId,
        ): Long {
            val dm = context.getSystemService(DisplayManager::class.java) ?: return -1
            val done = CompletableDeferred<Unit>()
            val listener =
                object : DisplayManager.DisplayListener {
                    override fun onDisplayAdded(displayId: Int) = Unit

                    override fun onDisplayRemoved(displayId: Int) = Unit

                    override fun onDisplayChanged(displayId: Int) {
                        if (dm.getDisplay(displayId)?.mode?.modeId == expect) done.complete(Unit)
                    }
                }
            val began = SystemClock.elapsedRealtime()
            ignoreFreezeUntil = SystemClock.uptimeMillis() + 8000
            withContext(WholphinDispatchers.Main) {
                dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
                MainActivity.instance.changeDisplayMode(modeId)
            }
            return try {
                if (dm.getDisplay(Display.DEFAULT_DISPLAY)?.mode?.modeId == expect) done.complete(Unit)
                val got = withTimeoutOrNull(5000) { done.await() }
                if (got == null) -1 else SystemClock.elapsedRealtime() - began
            } finally {
                withContext(WholphinDispatchers.Main) { dm.unregisterDisplayListener(listener) }
                delay(1500)
            }
        }

        // ---------------------------------------------------------------------------------------------------- sound

        @Suppress("DEPRECATION")
        private fun passthrough(encoding: Int): Boolean =
            try {
                androidx.media3.exoplayer.audio.AudioCapabilities
                    .getCapabilities(context)
                    .supportsEncoding(encoding)
            } catch (_: Exception) {
                false
            }

        private fun audioDecoder(mime: String): String? =
            MediaCodecList(MediaCodecList.REGULAR_CODECS)
                .codecInfos
                .firstOrNull { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mime, true) } }
                ?.name

        private fun soundLines(): List<CheckLine> {
            val aac = runs["h264"]
            val ac3 = runs["hevc10"]
            val eac3 = runs["hdr10"]
            val stereo =
                when {
                    aac == null -> {
                        CheckLine(
                            "Stereo sound",
                            Verdict.SKIP,
                            "No test clip",
                            null,
                            "no clip; AAC decoder ${audioDecoder(MimeTypes.AUDIO_AAC) ?: "none"}",
                        )
                    }

                    aac.audioError != null -> {
                        CheckLine(
                            "Stereo sound",
                            Verdict.BAD,
                            "Didn't play",
                            "Stereo AAC sound failed, so most videos would be silent.",
                            "AAC: ${aac.audioError}",
                        )
                    }

                    else -> {
                        CheckLine("Stereo sound", Verdict.GOOD, "Plays", null, "AAC via ${aac.audioDecoder.ifBlank { "?" }}")
                    }
                }
            val surroundErr = listOfNotNull(ac3?.audioError, eac3?.audioError)
            val surroundPass = passthrough(C.ENCODING_AC3) || passthrough(C.ENCODING_E_AC3)
            val surround =
                when {
                    ac3 == null && eac3 == null -> {
                        CheckLine(
                            "Surround sound",
                            Verdict.SKIP,
                            "No test clip",
                            null,
                            "no clip; AC3 decoder ${audioDecoder(
                                MimeTypes.AUDIO_AC3,
                            ) ?: "none"}, passthrough ${if (surroundPass) "yes" else "no"}",
                        )
                    }

                    surroundErr.isNotEmpty() -> {
                        CheckLine(
                            "Surround sound",
                            Verdict.BAD,
                            "Didn't play",
                            "Dolby (AC3/E-AC3) sound failed, so many movies would be silent.",
                            surroundErr.joinToString(" | "),
                        )
                    }

                    !(surroundPass && SurroundPassthrough.isOn(context)) &&
                        listOfNotNull(ac3, eac3).all { it.error == null && it.audioDecoder.isBlank() } -> {
                        // The clips played, but no sound decoder ever opened and nothing was passed to a soundbar
                        CheckLine(
                            "Surround sound",
                            Verdict.WARN,
                            "Couldn't tell",
                            "The test clips played, but their Dolby sound never started. Movies with surround sound may be silent.",
                            "no AC3/E-AC3 decoder opened | AC3 decoder ${audioDecoder(MimeTypes.AUDIO_AC3) ?: "none"}" +
                                " | passthrough AC3 ${passthrough(C.ENCODING_AC3)}, E-AC3 ${passthrough(C.ENCODING_E_AC3)}",
                        )
                    }

                    else -> {
                        CheckLine(
                            "Surround sound",
                            Verdict.GOOD,
                            if (surroundPass && SurroundPassthrough.isOn(context)) "Sent to the soundbar" else "Plays",
                            null,
                            "AC3 via ${ac3?.audioDecoder?.ifBlank {
                                "passthrough/none"
                            } ?: "-"}, E-AC3 via ${eac3?.audioDecoder?.ifBlank { "passthrough/none" } ?: "-"}" +
                                " | passthrough AC3 ${passthrough(C.ENCODING_AC3)}, E-AC3 ${passthrough(C.ENCODING_E_AC3)}",
                        )
                    }
                }
            val dts = audioDecoder(MimeTypes.AUDIO_DTS) != null || passthrough(C.ENCODING_DTS)
            val truehd = audioDecoder(MimeTypes.AUDIO_TRUEHD) != null || passthrough(C.ENCODING_DOLBY_TRUEHD)
            val big =
                CheckLine(
                    "DTS and TrueHD",
                    Verdict.GOOD,
                    when {
                        dts && truehd -> "Both play here"
                        dts -> "DTS plays, Tower converts TrueHD"
                        truehd -> "TrueHD plays, Tower converts DTS"
                        else -> "Tower converts them"
                    },
                    null,
                    "DTS decoder ${audioDecoder(MimeTypes.AUDIO_DTS) ?: "none"}, passthrough ${passthrough(C.ENCODING_DTS)} | " +
                        "TrueHD decoder ${audioDecoder(
                            MimeTypes.AUDIO_TRUEHD,
                        ) ?: "none"}, passthrough ${passthrough(C.ENCODING_DOLBY_TRUEHD)}",
                )
            return listOf(stereo, surround, big)
        }

        // ------------------------------------------------------------------------------------------- stall watch

        private suspend fun stallLine(appPrefs: AppPreferences): CheckLine {
            doing("Playing a real movie from Tower for a minute")
            val movie =
                try {
                    withContext(WholphinDispatchers.IO) { helper.getJson("/api/devicecheck/movie") }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    JSONObject().put("ok", false).put("error", ex.message ?: ex.javaClass.simpleName)
                }
            if (!movie.optBoolean("ok")) {
                return CheckLine("Stall watch", Verdict.SKIP, "Couldn't try", null, "no movie: ${movie.optString("error")}")
            }
            val r = play(towerUrl(movie.optString("path")), "A movie from Tower · muted", 60, appPrefs, seekToFraction = 0.3f)
            runs["movie"] = r
            val verdict =
                when {
                    r.error != null -> Verdict.BAD
                    r.rebuffers > 1 -> Verdict.BAD
                    r.rebuffers == 1 -> Verdict.WARN
                    else -> Verdict.GOOD
                }
            return CheckLine(
                "Stall watch",
                verdict,
                when {
                    r.error != null -> "Didn't play"
                    r.rebuffers == 0 -> "No pauses in a minute"
                    else -> "${r.rebuffers} pause${if (r.rebuffers != 1) "s" else ""} to load"
                },
                when {
                    r.error != null -> {
                        "A real movie from Tower didn't play straight from the drive."
                    }

                    r.rebuffers > 0 -> {
                        "A real movie stopped to load ${r.rebuffers} time${if (r.rebuffers != 1) "s" else ""} " +
                            "in a minute (${secs(
                                r.stallMs,
                            )} in all). That's the \"keeps stopping to load\" problem: usually Wi-Fi."
                    }

                    else -> {
                        null
                    }
                },
                "${movie.optString("name")} (${movie.optString("codec")} ${movie.optInt("height")}p, ${size(movie.optLong("size"))}): " +
                    (
                        r.error?.let { "ERROR $it" }
                            ?: "${r.rebuffers} pauses (${secs(r.stallMs)}), ${r.dropped}/${r.shown + r.dropped} frames lost, "
                    ) +
                    "first picture ${secs(r.firstFrameMs)}, ${size(r.bytesFirst15s)} loaded in the first 15 s, decoder ${r.decoder}",
            )
        }

        // --------------------------------------------------------------------------------- remote and touch checks

        private suspend fun remoteLine(): CheckLine {
            val keys = listOf("Up", "Down", "Left", "Right", "OK", "Back")
            val got = mutableListOf<Pair<String, Long>>()
            var skipped = false
            _state.update { it.copy(phase = CheckPhase.REMOTE, now = "Remote check") }
            try {
                for ((i, k) in keys.withIndex()) {
                    _state.update { it.copy(prompt = k) }
                    val w = CompletableDeferred<Pair<String, Long>>()
                    keyWait = w
                    val answer = withTimeoutOrNull(if (i == 0) 15_000 else 10_000) { w.await() }
                    if (answer == null && i == 0) {
                        skipped = true
                        break
                    }
                    if (answer?.first == "") {
                        skipped = true
                        break
                    }
                    got.add(k to (answer?.second ?: -1))
                }
            } finally {
                keyWait = null
                _state.update { it.copy(phase = CheckPhase.RUNNING, prompt = "") }
            }
            if (skipped && got.isEmpty()) return CheckLine("Remote buttons", Verdict.SKIP, "Skipped", null, "skipped")
            val missing = got.filter { it.second < 0 }.map { it.first }
            val slowest = got.filter { it.second >= 0 }.maxOfOrNull { it.second } ?: 0
            return CheckLine(
                "Remote buttons",
                when {
                    missing.isNotEmpty() -> Verdict.BAD
                    slowest > 300 -> Verdict.WARN
                    else -> Verdict.GOOD
                },
                if (missing.isEmpty()) "${got.size} of ${got.size}, slowest $slowest ms" else "${missing.joinToString()} didn't arrive",
                when {
                    missing.isNotEmpty() -> {
                        "Glowfin never got ${missing.joinToString()}. The remote may need new batteries " +
                            "or pairing again."
                    }

                    slowest > 300 -> {
                        "Button presses arrive late (up to $slowest ms), so menus feel sluggish."
                    }

                    else -> {
                        null
                    }
                },
                got.joinToString { (k, ms) -> "$k ${if (ms < 0) "missing" else "$ms ms"}" },
            )
        }

        private suspend fun touchLine(): CheckLine {
            var hit = 0
            var missed = 0
            var skipped = false
            _state.update { it.copy(phase = CheckPhase.TOUCH, now = "Touch check") }
            try {
                for (i in 0 until 3) {
                    _state.update { it.copy(dot = i) }
                    val w = CompletableDeferred<Boolean>()
                    tapWait = w
                    when (withTimeoutOrNull(12_000) { w.await() }) {
                        true -> {
                            hit++
                        }

                        false -> {
                            skipped = true
                            break
                        }

                        null -> {
                            missed++
                        }
                    }
                }
            } finally {
                tapWait = null
                _state.update { it.copy(phase = CheckPhase.RUNNING) }
            }
            if (skipped && hit == 0) return CheckLine("Touch check", Verdict.SKIP, "Skipped", null, "skipped")
            return CheckLine(
                "Touch check",
                if (missed > 0) Verdict.WARN else Verdict.GOOD,
                "$hit of ${hit + missed} taps",
                if (missed > 0) "Some taps didn't arrive. A screen protector or a dirty screen can do that." else null,
                "$hit taps arrived, $missed missed",
            )
        }

        // ------------------------------------------------------------------------------------ measured all along

        private fun startLine(): CheckLine {
            val warm = runs["h264"]?.firstFrameMs ?: -1
            val movie = runs["movie"]
            val cold = movie?.firstFrameMs ?: -1
            val loaded = movie?.bytesFirst15s ?: -1
            val badCold = movie != null && (movie.error != null || cold > 10_000 || loaded == 0L)
            return CheckLine(
                "Cold and warm start",
                when {
                    badCold -> Verdict.BAD
                    warm > 10_000 || wakeMs > 15_000 -> Verdict.WARN
                    warm < 0 && cold < 0 -> Verdict.SKIP
                    else -> Verdict.GOOD
                },
                listOfNotNull(
                    if (warm >= 0) "warm ${secs(warm)}" else null,
                    if (cold >= 0) "movie ${secs(cold)}" else null,
                    if (wakeMs >= 0) "drive wake ${secs(wakeMs)}" else null,
                ).joinToString(", ").ifBlank { "Not measured" },
                when {
                    badCold -> "A real movie took too long to start (or loaded nothing in 15 seconds)."
                    warm > 10_000 -> "Even a small clip took ${secs(warm)} to start."
                    wakeMs > 15_000 -> "A sleeping drive took ${secs(wakeMs)} to wake."
                    else -> null
                },
                "warm clip first picture ${if (warm >= 0) "$warm ms" else "-"} | movie first picture " +
                    "${if (cold >= 0) "$cold ms" else "-"}, " +
                    "${if (loaded >= 0) size(loaded) else "-"} in its first 15 s | drive wake ${if (wakeMs >= 0) "$wakeMs ms" else "-"}",
            )
        }

        private fun dropsLine(): CheckLine {
            val list = synchronized(pings) { pings.toList() }
            if (list.size < 5) return CheckLine("Wi-Fi drops", Verdict.SKIP, "Not enough time to tell", null, "${list.size} pings")
            // A gap: Tower didn't answer, or the next answer came over 2.5 s after the last good one
            val gaps = mutableListOf<Pair<Long, Long>>()
            var lastOk = list.first().at
            var gapStart = -1L
            for (p in list) {
                if (p.ok) {
                    val since = p.at - lastOk
                    if (gapStart >= 0 || since > 2500) gaps.add((lastOk - startedAt) to since)
                    gapStart = -1
                    lastOk = p.at + p.ms
                } else if (gapStart < 0) {
                    gapStart = p.at
                }
            }
            if (gapStart >= 0) gaps.add((lastOk - startedAt) to (list.last().at - lastOk))
            val real = gaps.filter { it.second > 2000 }
            return CheckLine(
                "Wi-Fi drops",
                when {
                    real.isEmpty() -> Verdict.GOOD
                    real.size == 1 && real[0].second < 4000 -> Verdict.WARN
                    else -> Verdict.BAD
                },
                if (real.isEmpty()) "None" else "${real.size} drop${if (real.size != 1) "s" else ""}",
                if (real.isEmpty()) {
                    null
                } else {
                    "The line to Tower stopped ${real.size} time${if (real.size != 1) "s" else ""} for a few seconds. That's " +
                        "the kind of stop that freezes a movie. A cable or moving the router closer fixes it."
                },
                "${list.size} pings, ${list.count { !it.ok }} unanswered" +
                    if (real.isNotEmpty()) {
                        " | gaps: " +
                            real.joinToString { (at, len) -> "${secs(len)} at ${at / 60000}:${"%02d".format((at / 1000) % 60)}" }
                    } else {
                        ""
                    },
            )
        }

        private fun delayLine(): CheckLine {
            val ok = synchronized(pings) { pings.filter { it.ok }.map { it.ms }.sorted() }
            if (ok.isEmpty()) return CheckLine("Delay to Tower", Verdict.SKIP, "Tower never answered", null, "no answers")
            val mid = ok[ok.size / 2]
            val worst = ok.last()
            val away = helper.address.contains(GameLibraryClient.AWAY_PATH)
            return CheckLine(
                "Delay to Tower",
                when {
                    mid > 150 -> Verdict.BAD
                    mid > 60 || away -> Verdict.WARN
                    else -> Verdict.GOOD
                },
                "$mid ms" + if (away) ", away address" else "",
                when {
                    mid > 150 -> "Tower is slow to answer ($mid ms), so menus and starting videos feel slow."
                    away -> "This $word reaches Tower through the internet address. At home that's slower than it needs to be."
                    mid > 60 -> "Tower is a little slow to answer ($mid ms)."
                    else -> null
                },
                "typical $mid ms, worst $worst ms over ${ok.size} answers | ${if (away) "away address" else "home address"} " +
                    "${helper.address}",
            )
        }

        private fun memoryLine(): CheckLine {
            val am = context.getSystemService(ActivityManager::class.java)
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            val rt = Runtime.getRuntime()
            val heapUsed = (rt.totalMemory() - rt.freeMemory())
            val gcCount = gcStat("art.gc.blocking-gc-count") - gcCountStart
            val gcTime = gcStat("art.gc.blocking-gc-time") - gcTimeStart
            val wall = SystemClock.elapsedRealtime() - startedAt
            val cpu = android.os.Process.getElapsedCpuTime() - cpuAtStart
            val cores = rt.availableProcessors()
            val share = if (wall > 0) (100.0 * cpu / wall / cores).roundToInt() else -1
            val freeMb = info.availMem / 1_000_000
            val low = info.lowMemory || freeMb < 300
            val pauses = longestFreezeMs > 500
            return CheckLine(
                "Memory",
                when {
                    low && pauses -> Verdict.BAD
                    low || pauses -> Verdict.WARN
                    else -> Verdict.GOOD
                },
                "${size(info.availMem)} free of ${size(info.totalMem)}" + if (pauses) ", screen froze ${secs(longestFreezeMs)}" else "",
                when {
                    low -> "Only $freeMb MB free. Android may close Glowfin in the background, and videos can stutter."
                    pauses -> "Glowfin's screen froze for ${secs(longestFreezeMs)} at one point, so menus can feel stuck."
                    else -> null
                },
                "${size(
                    info.availMem,
                )} free of ${size(info.totalMem)}, low-memory flag ${info.lowMemory}, large-memory class ${am?.largeMemoryClass} MB | " +
                    "Glowfin heap ${size(heapUsed)} of ${size(rt.maxMemory())} | blocking GC $gcCount times, $gcTime ms | " +
                    "longest screen freeze $longestFreezeMs ms | Glowfin used $share% of the processor during the check",
            )
        }

        private fun gcStat(name: String): Long =
            try {
                Debug.getRuntimeStat(name)?.toLongOrNull() ?: 0L
            } catch (_: Exception) {
                0L
            }

        // ------------------------------------------------------------------------------------------- the report

        private suspend fun finish() {
            val s = _state.value
            val lines = s.lines
            val bad = lines.filter { it.verdict == Verdict.BAD }
            val warn = lines.filter { it.verdict == Verdict.WARN }
            val good = lines.count { it.verdict == Verdict.GOOD }
            val headline =
                when {
                    bad.isEmpty() && warn.isEmpty() -> "All good"
                    bad.isEmpty() -> "${warn.size} to look at"
                    warn.isEmpty() -> "${bad.size} problem${if (bad.size != 1) "s" else ""}"
                    else -> "${bad.size} problem${if (bad.size != 1) "s" else ""}, ${warn.size} to look at"
                } + if (s.stopped) " (stopped early)" else ""
            val level =
                when {
                    bad.isNotEmpty() -> Verdict.BAD
                    warn.isNotEmpty() -> Verdict.WARN
                    else -> Verdict.GOOD
                }
            val stamp = SimpleDateFormat("MMM d yyyy h:mm a z", Locale.US).format(Date())
            val text =
                buildString {
                    appendLine("Glowfin device check: ${Build.MODEL} ($word)")
                    appendLine(
                        "Glowfin ${BuildConfig.VERSION_NAME} | ${Build.MANUFACTURER} ${Build.MODEL} | Android " +
                            "${Build.VERSION.RELEASE} | $stamp",
                    )
                    appendLine(
                        "${if (s.long) "Long" else "Quick"} check. Result: $headline, $good good" +
                            lines.count { it.verdict == Verdict.SKIP }.let { if (it > 0) ", $it skipped" else "" },
                    )

                    fun section(
                        title: String,
                        list: List<CheckLine>,
                    ) {
                        if (list.isEmpty()) return
                        appendLine()
                        appendLine(title)
                        list.forEach { appendLine("- ${it.title}: ${it.detail}") }
                    }
                    section("PROBLEMS", bad)
                    section("LOOK AT THIS", warn)
                    section("GOOD", lines.filter { it.verdict == Verdict.GOOD })
                    section("SKIPPED", lines.filter { it.verdict == Verdict.SKIP })
                }
            _state.update {
                it.copy(
                    phase = CheckPhase.DONE,
                    report = text,
                    headline = headline,
                    level = level,
                    now = "",
                    upcoming = emptyList(),
                    prompt = "",
                )
            }
            prefs.edit {
                putLong("at", System.currentTimeMillis())
                putString("headline", headline)
                putString("level", level.name)
                putString("report", text)
            }
            // Tower keeps it (Server > Health > Device checks) and adds its own notes about this device
            try {
                val answer =
                    withContext(WholphinDispatchers.IO) {
                        helper.postJson(
                            "/api/devicecheck/report",
                            JSONObject()
                                .put("device", Build.MODEL ?: "A screen")
                                .put("label", "${Build.MODEL} ($word)")
                                .put("kind", word)
                                .put("version", BuildConfig.VERSION_NAME)
                                .put("level", level.towerWord())
                                .put("headline", headline)
                                .put("text", text),
                        )
                    }
                if (answer.optBoolean("ok")) {
                    val full = answer.optString("text").ifBlank { text }
                    prefs.edit { putString("report", full) }
                    _state.update { it.copy(report = full, savedOnTower = true, towerProblem = null) }
                } else {
                    _state.update { it.copy(towerProblem = answer.optString("error").ifBlank { "Tower didn't keep it." }) }
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't save the device check on Tower")
                _state.update { it.copy(towerProblem = ex.message ?: "Couldn't reach Tower.") }
            }
        }

        /** Where the browser's Device checks list is, for the scan code on TVs */
        val reportPageUrl: String get() = helper.address.trimEnd('/') + "/#/server/health/health"
    }

/** Menu smoothness check: how long each look's scene settles, then how long frames are counted */
private const val LOOK_SETTLE_MS = 800L
private const val LOOK_RUN_MS = 4000L

private fun Verdict.towerWord(): String =
    when (this) {
        Verdict.BAD -> "bad"
        Verdict.WARN -> "warn"
        else -> "ok"
    }

private fun hz(rate: Float): String =
    if (kotlin.math.abs(rate - rate.roundToInt()) <
        0.05f
    ) {
        "${rate.roundToInt()}"
    } else {
        "%.2f".format(Locale.US, rate)
    }

private fun secs(ms: Long): String = if (ms < 0) "-" else "%.1f s".format(Locale.US, ms / 1000.0)

private fun size(bytes: Long): String =
    when {
        bytes < 0 -> "?"
        bytes >= 1_000_000_000 -> "%.1f GB".format(Locale.US, bytes / 1e9)
        else -> "${bytes / 1_000_000} MB"
    }

/**
 * Menu smoothness check (bug batch 1, N6): whole-frame times from Android's own frame report, while the test scene
 * moves. The scene ([LookFrameReport] in the panel) hands each frame's time in; the check starts and stops the count.
 * Only touched on the main thread.
 */
internal object LookFrames {
    class Count(
        val frames: Int,
        val slow: Int,
        val worstMs: Long,
    )

    private var on = false
    private var lateMs = 0f
    private var frames = 0
    private var slow = 0
    private var worstMs = 0L

    fun start(lateMs: Float) {
        this.lateMs = lateMs
        frames = 0
        slow = 0
        worstMs = 0L
        on = true
    }

    fun frame(totalMs: Long) {
        if (!on) return
        frames++
        if (totalMs > lateMs) slow++
        if (totalMs > worstMs) worstMs = totalMs
    }

    fun stop(): Count {
        on = false
        return Count(frames, slow, worstMs)
    }
}
