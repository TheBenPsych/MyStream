package com.github.damontecres.wholphin.ui.playback

import android.media.MediaCodecList
import android.os.Build
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.Util
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.github.damontecres.wholphin.services.isReleased
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.seekBack
import com.github.damontecres.wholphin.ui.seekForward
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.PlaystateRequest
import org.jellyfin.sdk.model.api.TrickplayInfo
import org.jellyfin.sdk.model.extensions.ticks
import timber.log.Timber
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Fetches the seek bar's preview sheets ahead of time.
 *
 * Deeper performance check 2026-12-12 (Y2): this used to line up every sheet of the whole video the moment Play
 * was pressed, before the video itself was asked for, and unpacked each one at full size into memory (about 23 MB
 * a sheet, 8 sheets for a 2 hour movie) only to throw most away again. On a TV with little memory that was a burst
 * of work right when the video was trying to start, and it pushed the posters out of memory. Now it waits until the
 * video is really playing, then fetches one sheet at a time, starting with the part being watched, and only saves
 * them to storage (the seek bar unpacks the one sheet it shows).
 */
internal suspend fun PlaybackViewModel.prefetchTrickplay(
    duration: Duration,
    trickplayInfo: TrickplayInfo,
    mediaSourceId: UUID?,
    forItem: UUID,
) {
    val tilesPerImage = trickplayInfo.tileWidth * trickplayInfo.tileHeight
    if (tilesPerImage <= 0 || trickplayInfo.interval <= 0) return
    val totalCount =
        (duration.inWholeMilliseconds / trickplayInfo.interval).toInt() / tilesPerImage + 1
    // Wait for the picture: nothing competes with the video while it starts
    var waited = 0L
    while (true) {
        delay(TRICKPLAY_LOOK_MS)
        waited += TRICKPLAY_LOOK_MS
        if (this.itemId != forItem) return
        val playing = withContext(WholphinDispatchers.Main) { runCatching { !player.isReleased && player.isPlaying }.getOrDefault(false) }
        if (playing || waited >= TRICKPLAY_MAX_WAIT_MS) break
    }
    delay(TRICKPLAY_SETTLE_MS)
    val positionMs =
        withContext(WholphinDispatchers.Main) { runCatching { if (player.isReleased) 0L else player.currentPosition }.getOrDefault(0L) }
    val here = ((positionMs / trickplayInfo.interval).toInt() / tilesPerImage).coerceIn(0, totalCount - 1)
    trickplayOrder(here, totalCount).forEach { index ->
        if (this.itemId != forItem) return
        val url = getTrickplayUrl(index, trickplayInfo, mediaSourceId)
        try {
            context.imageLoader.execute(
                ImageRequest
                    .Builder(context)
                    .data(url)
                    // A tiny unpack: the sheet is saved to storage, but never held in memory at full size
                    .size(TRICKPLAY_WARM_PX)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .build(),
            )
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.v(ex, "Couldn't fetch a seek preview sheet ahead of time")
        }
    }
}

/** The sheet being watched first, then the ones after it, then the ones before it (nearest first) */
internal fun trickplayOrder(
    here: Int,
    total: Int,
): List<Int> = (here until total) + (here - 1 downTo 0)

private const val TRICKPLAY_LOOK_MS = 1_000L
private const val TRICKPLAY_MAX_WAIT_MS = 60_000L
private const val TRICKPLAY_SETTLE_MS = 4_000L
private const val TRICKPLAY_WARM_PX = 16

/**
 * Cancels listening for segments and clears current segment state
 */
internal fun PlaybackViewModel.resetSegmentState() {
    segmentJob?.cancel()
    autoSkippedSegments.clear()
    outroShownSegments.clear()
    mutableState.update { it.copy(currentSegment = null) }
}

internal fun PlaybackViewModel.listenForTranscodeReason(): Job =
    viewModelScope.launchIO {
        state.map { it.currentPlayback }.collectLatest {
            if (it != null && it.playMethod == PlayMethod.TRANSCODE && it.transcodeInfo == null) {
                try {
                    var transcodeInfo = it.transcodeInfo
                    while (isActive && transcodeInfo == null) {
                        delay(2.seconds)
                        transcodeInfo =
                            api.sessionApi
                                .getSessions(deviceId = deviceInfo.id)
                                .content
                                .firstOrNull()
                                ?.transcodingInfo
                        if (transcodeInfo == null) delay(3.seconds)
                    }
                    Timber.v("transcodeInfo=$transcodeInfo")
                    updateCurrentPlayback { current ->
                        current?.copy(transcodeInfo = transcodeInfo)
                    }
                } catch (ex: Exception) {
                    if (ex !is CancellationException) {
                        Timber.w(ex, "Exception trying to get session info")
                        updateCurrentPlayback { current ->
                            current?.copy(transcodeInfo = null)
                        }
                    }
                }
            }
        }
    }

internal suspend fun PlaybackViewModel.handlePlaystateRequest(request: PlaystateRequest) =
    withContext(WholphinDispatchers.Main) {
        when (request.command) {
            PlaystateCommand.STOP -> {
                release()
                navigationManager.goBack()
            }

            PlaystateCommand.PAUSE -> {
                player.pause()
            }

            PlaystateCommand.UNPAUSE -> {
                player.play()
            }

            PlaystateCommand.NEXT_TRACK -> {
                playNextUp()
            }

            PlaystateCommand.PREVIOUS_TRACK -> {
                playPrevious()
            }

            PlaystateCommand.SEEK -> {
                request.seekPositionTicks?.ticks?.let {
                    player.seekTo(it.inWholeMilliseconds)
                }
            }

            PlaystateCommand.REWIND -> {
                player.seekBack(
                    preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                )
            }

            PlaystateCommand.FAST_FORWARD -> {
                player.seekForward(
                    preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                )
            }

            PlaystateCommand.PLAY_PAUSE -> {
                Util.handlePlayPauseButtonAction(player)
            }
        }
    }

internal fun PlaybackViewModel.updateDecoder(
    decoderName: String,
    type: MediaType,
) {
    viewModelScope.launchDefault {
        val codecInfo =
            MediaCodecList(MediaCodecList.ALL_CODECS)
                .codecInfos
                .firstOrNull { !it.isEncoder && it.name == decoderName }
        val decoderString =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (codecInfo?.isHardwareAccelerated == true) {
                    "$decoderName (HW)"
                } else {
                    decoderName
                }
            } else {
                decoderName
            }
        updateCurrentPlayback {
            when (type) {
                MediaType.VIDEO -> it?.copy(videoDecoder = decoderString)
                MediaType.AUDIO -> it?.copy(audioDecoder = decoderString)
                else -> throw IllegalArgumentException("Unsupported type: $type")
            }
        }
    }
}
