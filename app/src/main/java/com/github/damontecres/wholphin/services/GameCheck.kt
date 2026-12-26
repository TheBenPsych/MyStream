package com.github.damontecres.wholphin.services

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Surface
import com.github.damontecres.wholphin.games.DecodeRun
import com.github.damontecres.wholphin.games.GameCheckResult
import com.github.damontecres.wholphin.games.GameCheckRules
import com.github.damontecres.wholphin.games.GameWords
import com.github.damontecres.wholphin.games.StreamFit
import com.github.damontecres.wholphin.ui.playback.isSoftwareVideoDecoder
import com.github.damontecres.wholphin.ui.touch.isTvDevice
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class GameCheckState(
    val result: GameCheckResult? = null,
    val running: Boolean = false,
    /** What it's looking at right now */
    val now: String = "",
    /** Why the last try gave no answer */
    val problem: String? = null,
)

/**
 * The game check (Games: Download or Stream, piece 2; Ben 2026-12-15). About ten seconds: how fast and steady the link
 * to the server is, and how long this device's video chip takes to unpack a picture like a streamed game's. It only
 * looks, plays nothing and changes no setting. The result stays on this device and goes to Server > Health > Game checks.
 *
 * It lives longer than the page it was started from, so closing a game's page doesn't cut it off half way.
 */
@Singleton
class GameCheck
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val helper: GameLibraryClient,
    ) {
        private val prefs = context.getSharedPreferences("benflix_game_check", Context.MODE_PRIVATE)
        private val scope = CoroutineScope(SupervisorJob() + WholphinDispatchers.IO)
        private var job: Job? = null

        private val _state = MutableStateFlow(GameCheckState(GameCheckResult.fromJson(prefs.getString(KEY, null))))
        val state: StateFlow<GameCheckState> = _state

        private val http =
            OkHttpClient
                .Builder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build()

        /** Runs the check when this device never had one, is on another network, or the last one is a month old */
        fun ensure() {
            scope.launch {
                val result = _state.value.result
                if (GameCheckRules.needsCheck(result, networkKey(), System.currentTimeMillis())) start()
            }
        }

        @Synchronized
        fun start() {
            if (job?.isActive == true) return
            _state.update { it.copy(running = true, now = "Looking at the connection", problem = null) }
            job =
                scope.launch {
                    try {
                        val result = measure()
                        prefs.edit().putString(KEY, result.toJson()).apply()
                        _state.value = GameCheckState(result)
                        report(result)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "The game check stopped")
                        _state.update {
                            it.copy(
                                running = false,
                                now = "",
                                problem = "Your Glowfin server didn't answer. Try again in a minute.",
                            )
                        }
                    }
                }
        }

        private suspend fun measure(): GameCheckResult {
            helper.pickAddress()
            val network = networkKey()
            val address = helper.address.trimEnd('/')
            val now = System.currentTimeMillis()
            if (address.contains(GameLibraryClient.AWAY_PATH)) return GameCheckRules.awayResult(now, network)
            val mbps = speed(address)
            _state.update { it.copy(now = "Timing how quickly it answers") }
            val (answers, lost) = answerTimes(address)
            val runs =
                if (GameCheckRules.speedFit(mbps) == StreamFit.BAD) {
                    emptyList()
                } else {
                    _state.update { it.copy(now = "Timing this device's video chip") }
                    decodeRuns(address)
                }
            return GameCheckRules.judge(
                at = now,
                network = network,
                mbps = mbps,
                networkMs = GameCheckRules.median(answers),
                lateShare = GameCheckRules.lateShare(answers, lost),
                runs = runs,
            )
        }

        private fun request(url: String): Request =
            Request
                .Builder()
                .url(url)
                .header("X-Benflix-Token", helper.token)
                .build()

        /** Megabits a second from the server. The first moment is left out, because every download starts slowly */
        private suspend fun speed(address: String): Double =
            http.newCall(request("$address/api/devicecheck/speed?mb=400")).execute().use { resp ->
                check(resp.isSuccessful) { "The server answered ${resp.code}" }
                val input = resp.body.byteStream()
                val buf = ByteArray(128 * 1024)
                val began = SystemClock.elapsedRealtime()
                var from = 0L
                var bytes = 0L
                var early = 0L
                var last = began
                while (last - began < SPEED_MS) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    last = SystemClock.elapsedRealtime()
                    if (from == 0L) {
                        early += n
                        if (last - began >= SPEED_RAMP_MS) from = last
                    } else {
                        bytes += n
                    }
                }
                if (bytes > 0 && last > from) {
                    bytes * 8 / 1000.0 / (last - from)
                } else {
                    // A link so quick that everything arrived before the count began: then the whole of it counts
                    early * 8 / 1000.0 / (last - began).coerceAtLeast(1)
                }
            }

        /**
         * How long the server takes to answer a knock on its door (opening a connection is exactly one trip there and
         * back, with no work in between), and how many knocks went unanswered. Asked quickly one after another, so
         * the Wi-Fi doesn't doze off in between the way it does on an idle device.
         */
        private suspend fun answerTimes(address: String): Pair<List<Double>, Int> {
            val url = checkNotNull(address.toHttpUrlOrNull()) { "No server address" }
            val where = InetSocketAddress(url.host, url.port)
            val times = mutableListOf<Double>()
            var lost = 0
            for (i in 0 until KNOCKS + KNOCKS_FIRST) {
                currentCoroutineContext().ensureActive()
                val began = System.nanoTime()
                val ok =
                    try {
                        Socket().use { it.connect(where, KNOCK_WAIT_MS) }
                        true
                    } catch (_: java.io.IOException) {
                        false
                    }
                val ms = (System.nanoTime() - began) / 1_000_000.0
                if (i >= KNOCKS_FIRST) {
                    if (ok) {
                        times.add(ms)
                    } else {
                        lost++
                    }
                }
                check(lost < KNOCKS_LOST) { "The server stopped answering" }
                delay(KNOCK_EVERY_MS)
            }
            return times to lost
        }

        // ------------------------------------------------------------------------------------------ the video chip

        private data class Kind(
            val clip: String,
            val height: Int,
            val codec: String,
            val mime: String,
        )

        private suspend fun decodeRuns(address: String): List<DecodeRun> {
            val ready =
                try {
                    helper.getJson("/api/devicecheck/clips").optJSONObject("ready")
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.i(ex, "No test clips for the game check")
                    null
                } ?: return emptyList()
            val runs = mutableListOf<DecodeRun>()
            for (kind in KINDS) {
                // The smaller picture only matters when the full one is slow here
                if (kind.height == 720 && runs.any { it.height == 1080 && it.keepsUp && it.delayMs < QUICK_MS }) continue
                val path = ready.optJSONObject(kind.clip)?.optString("path").orEmpty()
                if (path.isBlank()) continue
                val name = hardwareDecoder(kind.mime) ?: continue
                val file = File(context.cacheDir, "game-check.mp4")
                try {
                    http.newCall(request("$address/$path")).execute().use { resp ->
                        check(resp.isSuccessful) { "The server answered ${resp.code}" }
                        file.outputStream().use { out -> resp.body.byteStream().copyTo(out) }
                    }
                    decode(file, name, kind)?.let { runs.add(it) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    // Busy or stuck chip, or a clip it can't open: the other kinds still count
                    Timber.i(ex, "The game check couldn't time ${kind.clip}")
                } finally {
                    file.delete()
                }
            }
            return runs
        }

        private fun hardwareDecoder(mime: String): String? =
            MediaCodecList(MediaCodecList.REGULAR_CODECS)
                .codecInfos
                .firstOrNull { info ->
                    !info.isEncoder &&
                        info.supportedTypes.any { it.equals(mime, true) } &&
                        if (Build.VERSION.SDK_INT >=
                            Build.VERSION_CODES.Q
                        ) {
                            info.isHardwareAccelerated
                        } else {
                            !isSoftwareVideoDecoder(info.name)
                        }
                }?.name

        /**
         * Hands the clip's pictures to the chip 60 times a second, like a stream would, and times how long each one
         * takes to come out. Nothing is shown and nothing is heard.
         */
        private suspend fun decode(
            file: File,
            decoder: String,
            kind: Kind,
        ): DecodeRun? {
            val extractor = MediaExtractor()
            val texture = SurfaceTexture(0)
            val surface = Surface(texture)
            var codec: MediaCodec? = null
            try {
                extractor.setDataSource(file.path)
                val track =
                    (0 until extractor.trackCount).firstOrNull {
                        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == kind.mime
                    } ?: return null
                extractor.selectTrack(track)
                val format = extractor.getTrackFormat(track)
                val frames = mutableListOf<ByteArray>()
                val room = ByteBuffer.allocateDirect(MAX_FRAME)
                while (true) {
                    room.clear()
                    val size = extractor.readSampleData(room, 0)
                    if (size < 0) break
                    val bytes = ByteArray(size)
                    room.position(0)
                    room.get(bytes, 0, size)
                    frames.add(bytes)
                    extractor.advance()
                }
                if (frames.isEmpty()) return null
                codec = MediaCodec.createByCodecName(decoder)
                format.setInteger(MediaFormat.KEY_PRIORITY, 0)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val caps = codec.codecInfo.getCapabilitiesForType(kind.mime)
                    if (caps.isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_LowLatency)) {
                        format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
                    }
                }
                codec.configure(format, surface, null, 0)
                codec.start()
                return GameCheckRules.decodeRun(kind.height, kind.codec, time(codec, frames), frames.size)
            } finally {
                codec?.let {
                    runCatching { it.stop() }
                    runCatching { it.release() }
                }
                surface.release()
                texture.release()
                extractor.release()
            }
        }

        private suspend fun time(
            codec: MediaCodec,
            frames: List<ByteArray>,
        ): List<Double> {
            val delays = mutableListOf<Double>()
            val info = MediaCodec.BufferInfo()
            val began = System.nanoTime() + FRAME_NS
            var next = 0
            val giveUp = began + frames.size * FRAME_NS + LAST_ONES_NS
            while (delays.size < frames.size && System.nanoTime() < giveUp) {
                currentCoroutineContext().ensureActive()
                if (next < frames.size && System.nanoTime() >= began + next * FRAME_NS) {
                    val slot = codec.dequeueInputBuffer(0)
                    if (slot >= 0) {
                        val bytes = frames[next]
                        codec.getInputBuffer(slot)?.apply {
                            clear()
                            put(bytes)
                        }
                        codec.queueInputBuffer(slot, 0, bytes.size, next * FRAME_NS / 1000, 0)
                        next++
                    }
                }
                val out = codec.dequeueOutputBuffer(info, 1000)
                if (out >= 0) {
                    // Counted from when the picture was due, so a chip too busy to take it in is counted as late too
                    val number = (info.presentationTimeUs * 1000 + FRAME_NS / 2) / FRAME_NS
                    delays.add((System.nanoTime() - (began + number * FRAME_NS)) / 1_000_000.0)
                    codec.releaseOutputBuffer(out, false)
                }
            }
            return delays
        }

        // ------------------------------------------------------------------------------------------------- the rest

        /** Which network this is: wired or not, and its router. Needs no permission, and never leaves this device */
        private fun networkKey(): String =
            try {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val active = cm?.activeNetwork
                val caps = cm?.getNetworkCapabilities(active)
                val kind =
                    when {
                        caps == null -> "none"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "wired"
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                        else -> "other"
                    }
                val router =
                    cm
                        ?.getLinkProperties(active)
                        ?.routes
                        ?.firstOrNull { it.isDefaultRoute && it.gateway is java.net.Inet4Address }
                        ?.gateway
                        ?.hostAddress
                "$kind ${router.orEmpty()}"
            } catch (_: Exception) {
                "unknown"
            }

        /** The result for Server > Health > Game checks. Not reaching it doesn't matter: the next check sends again */
        private suspend fun report(result: GameCheckResult) {
            val name = Settings.Global.getString(context.contentResolver, "device_name")?.takeIf { it.isNotBlank() }
            val kind = if (isTvDevice(context)) "TV" else "phone"
            // Made up once for this device, so two TVs of the same model stay two lines on the list
            val id =
                prefs.getString(KEY_ID, null) ?: java.util.UUID
                    .randomUUID()
                    .toString()
                    .take(8)
                    .also { prefs.edit().putString(KEY_ID, it).apply() }
            try {
                helper.postJson(
                    "/api/devicecheck/game",
                    JSONObject()
                        .put("device", "${Build.MODEL} $id")
                        .put("label", name ?: "${Build.MODEL} ($kind)")
                        .put(
                            "level",
                            when {
                                result.away -> "off"
                                result.fit == StreamFit.GOOD -> "ok"
                                result.fit == StreamFit.OK -> "warn"
                                else -> "bad"
                            },
                        ).put("headline", GameWords.fitWord(result))
                        .put("detail", GameCheckRules.detail(result)),
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i(ex, "Couldn't send the game check")
            }
        }

        private companion object {
            const val KEY = "last"
            const val KEY_ID = "device"
            const val SPEED_MS = 3500L
            const val SPEED_RAMP_MS = 700L
            const val KNOCKS = 80
            const val KNOCKS_FIRST = 10
            const val KNOCKS_LOST = 20
            const val KNOCK_WAIT_MS = 500
            const val KNOCK_EVERY_MS = 15L
            const val FRAME_NS = 1_000_000_000L / 60
            const val LAST_ONES_NS = 500_000_000L
            const val MAX_FRAME = 4 * 1024 * 1024

            /** A chip this quick at the full picture has nothing to win from the smaller one */
            const val QUICK_MS = 30.0

            val KINDS =
                listOf(
                    Kind("game_hevc_1080", 1080, "HEVC", MediaFormat.MIMETYPE_VIDEO_HEVC),
                    Kind("game_h264_1080", 1080, "H.264", MediaFormat.MIMETYPE_VIDEO_AVC),
                    Kind("game_hevc_720", 720, "HEVC", MediaFormat.MIMETYPE_VIDEO_HEVC),
                    Kind("game_h264_720", 720, "H.264", MediaFormat.MIMETYPE_VIDEO_AVC),
                )
        }
    }
