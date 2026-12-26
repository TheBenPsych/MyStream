package com.github.damontecres.wholphin.services

import android.os.SystemClock
import com.github.damontecres.wholphin.services.hilt.AuthOkHttpClient
import com.github.damontecres.wholphin.services.hilt.IoCoroutineScope
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Benflix: gets a video ready before Play is pressed, so it starts sooner.
 *
 * - On a details page, the item Play will start is fetched and kept for a minute, so the player
 *   doesn't have to ask the server for it again.
 * - A small bit of the video file is read, which wakes the server's hard drive if it went to
 *   sleep (that spin-up is often the slowest part of starting a video on a home server).
 * - During the credits, the same is done for the next episode.
 * - When Play is pressed from anywhere (Continue watching, Up next, Search), the player does the same the moment
 *   it knows the video, alongside its other questions, instead of waiting for the video to open. That drive was
 *   going to wake for this Play anyway, so it is never an extra spin-up (Ben 2026-12-06: no waking drives while
 *   just browsing Home).
 *
 * Glowfin 2026-12-07 (episode took longer than the drive's spin-up): it used to read only the file's first bytes.
 * Tower usually still holds those in memory (Jellyfin and Tdarr read every file's start), so the read came back
 * at once without touching the drive, and the drive only woke after Play, when the player reached the part
 * where the episode starts. Now it reads where the video will start (the resume point) and a little further on,
 * which are the parts the player is about to need.
 */
@Singleton
class PlaybackPrep
    @Inject
    constructor(
        private val api: ApiClient,
        @param:AuthOkHttpClient private val http: OkHttpClient,
        @param:IoCoroutineScope private val scope: CoroutineScope,
    ) {
        private class Ready(
            val item: BaseItemDto,
            val at: Long,
        )

        private val ready = ConcurrentHashMap<UUID, Ready>()
        private val warmedAt = ConcurrentHashMap<UUID, Long>()

        /** The details page already has the full item: keep it and wake its disk */
        fun hold(item: BaseItemDto) {
            if (!item.isVideo()) return
            ready[item.id] = Ready(item, SystemClock.elapsedRealtime())
            trim()
            warm(item, resumeMs(item))
        }

        /** Fetch the full item (like the next episode of a show), keep it and wake its disk */
        fun prepare(itemId: UUID) {
            if (fresh(itemId) != null) return
            scope.launch {
                try {
                    hold(api.userLibraryApi.getItem(itemId).content)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.v(ex, "Could not get %s ready", itemId)
                }
            }
        }

        /** The item kept by [hold] or [prepare], if it's less than a minute old (used once) */
        fun take(itemId: UUID): BaseItemDto? = fresh(itemId)?.also { ready.remove(itemId) }

        /** Bug check B2: wake-up reads still waiting on Tower (how many per video, and when the last began) */
        private val waking = ConcurrentHashMap<UUID, Int>()
        private val wakingSince = ConcurrentHashMap<UUID, Long>()

        /**
         * True while a wake-up read for this video hasn't come back yet: its drive is most likely still spinning up,
         * so the player waits for it instead of switching to Tower's converted copy (see PlaybackStuck)
         */
        fun isWaking(itemId: UUID): Boolean {
            val since = wakingSince[itemId] ?: return false
            return waking.containsKey(itemId) && SystemClock.elapsedRealtime() - since < WAKING_MAX_MS
        }

        /**
         * Read a little of the video where it will start playing, so a sleeping hard drive spins up now, not after
         * the player asks for that part. [startMs] is where playback will begin (0 = the start).
         */
        fun warm(
            item: BaseItemDto,
            startMs: Long = 0L,
        ) {
            if (!item.isVideo()) return
            val now = SystemClock.elapsedRealtime()
            val last = warmedAt[item.id]
            if (last != null && now - last < WARM_AGAIN_MS) return
            warmedAt[item.id] = now
            val source = item.mediaSources?.firstOrNull()
            val spots = warmSpots(source?.size, item.runTimeTicks ?: source?.runTimeTicks, startMs)
            val url =
                try {
                    api.videosApi.getVideoStreamUrl(
                        itemId = item.id,
                        mediaSourceId = source?.id,
                        static = true,
                    )
                } catch (ex: Exception) {
                    Timber.v(ex, "Could not make the address to wake the disk for %s", item.id)
                    return
                }
            spots.forEach { offset ->
                waking.merge(item.id, 1, Int::plus)
                wakingSince[item.id] = now
                scope.launch {
                    try {
                        val request =
                            Request
                                .Builder()
                                .url(url)
                                .header("Range", "bytes=$offset-${offset + WARM_BYTES - 1}")
                                .build()
                        warmHttp.newCall(request).execute().use { response ->
                            response.body.byteStream().use { it.read(ByteArray(READ_BUFFER)) }
                        }
                        val took = SystemClock.elapsedRealtime() - now
                        Timber.v("Woke the disk for %s at byte %s in %s ms", item.id, offset, took)
                        if (took >= ASLEEP_MS) {
                            com.github.damontecres.wholphin.util.PlayerTimer
                                .stepTook("Tower's drive answering", took)
                        }
                        // Only a drive that was really asleep takes this long; Server > Health > Speed shows it
                        if (took >= ASLEEP_MS && reported.add(item.id)) SpeedReport.note(SpeedReport.WAKE, took)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.v(ex, "Could not wake the disk for %s", item.id)
                    } finally {
                        waking.computeIfPresent(item.id) { _, n -> if (n <= 1) null else n - 1 }
                    }
                }
            }
        }

        /** A drive can take longer to spin up than a normal request is allowed to wait */
        private val warmHttp: OkHttpClient by lazy {
            http
                .newBuilder()
                .readTimeout(WARM_TIMEOUT_S, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(WARM_TIMEOUT_S, java.util.concurrent.TimeUnit.SECONDS)
                .build()
        }

        /** Videos whose wake-up time was already sent to Tower (one per video per app start) */
        private val reported: MutableSet<UUID> = ConcurrentHashMap.newKeySet<UUID>()

        private fun fresh(itemId: UUID): BaseItemDto? {
            val entry = ready[itemId] ?: return null
            return if (SystemClock.elapsedRealtime() - entry.at < FRESH_MS) {
                entry.item
            } else {
                ready.remove(itemId)
                null
            }
        }

        private fun trim() {
            if (ready.size <= MAX_ITEMS) return
            ready.entries
                .sortedBy { it.value.at }
                .take(ready.size - MAX_ITEMS)
                .forEach { ready.remove(it.key) }
        }

        private fun BaseItemDto.isVideo() = type == BaseItemKind.MOVIE || type == BaseItemKind.EPISODE

        companion object {
            private const val FRESH_MS = 60_000L
            private const val WARM_AGAIN_MS = 5 * 60_000L
            internal const val WARM_BYTES = 65_536L
            private const val READ_BUFFER = 65_536
            private const val MAX_ITEMS = 6
            private const val WARM_TIMEOUT_S = 40L
            private const val ASLEEP_MS = 1_500L

            /** Past what Jellyfin and Tdarr read of every file's start, so this part is rarely held in memory */
            internal const val FURTHER_BYTES = 24L * 1024 * 1024

            /** A wake-up read that hasn't answered after this long no longer counts as "the drive is waking" */
            const val WAKING_MAX_MS = 60_000L

            /** Where the details page's Play will start: the resume point, or the start */
            fun resumeMs(item: BaseItemDto): Long = (item.userData?.playbackPositionTicks ?: 0L) / 10_000L

            /**
             * Which bytes of the file to read: where [startMs] is in the file (guessed from its size and length),
             * and a little further on. Pure, so it can be tested.
             */
            fun warmSpots(
                sizeBytes: Long?,
                runTimeTicks: Long?,
                startMs: Long,
            ): List<Long> {
                val size = sizeBytes?.takeIf { it > WARM_BYTES * 2 }
                val lengthMs = runTimeTicks?.div(10_000L)?.takeIf { it > 0 }
                val start =
                    if (size != null && lengthMs != null && startMs > 0) {
                        (size.toDouble() * (startMs.coerceAtMost(lengthMs).toDouble() / lengthMs)).toLong()
                    } else {
                        0L
                    }
                val further = start + FURTHER_BYTES
                val last = size?.let { it - WARM_BYTES } ?: Long.MAX_VALUE
                return listOf(start.coerceIn(0L, last), further.coerceIn(0L, last)).distinct()
            }
        }
    }
