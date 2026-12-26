package com.github.damontecres.wholphin.ui.playback

import androidx.annotation.OptIn
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.github.damontecres.wholphin.services.AutoProblems
import com.github.damontecres.wholphin.services.PreviewPlayers
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.VideoRange
import timber.log.Timber

/*
 * Glowfin (Ben 2026-12-08, "lagging very bad"): the TV's video chip wouldn't open ("Unable to instantiate codec
 * OMX.realtek.video.decoder ... err 0xfffffff4", out of memory) after it had crashed earlier that evening. The
 * player then quietly used the TV's backup software decoder, which can't keep up with 1080p, so the picture
 * dropped most of its frames.
 *
 * Now: the first time it happens Glowfin frees anything else holding the chip (trailer previews) and starts the
 * video again from the same spot. If the chip still won't open, it says so in plain words: only unplugging the
 * TV for a moment frees it.
 */

/** The TV's slow backup decoder (runs on the main chip, not the video chip) */
fun isSoftwareVideoDecoder(name: String): Boolean = name.startsWith("OMX.google.") || name.startsWith("c2.android.")

/**
 * Pure decision, so it can be unit tested: what to do once a video opened on the backup decoder.
 * 0 = nothing, 1 = free the video chip and start again, 2 = tell the viewer to unplug the TV.
 */
fun stuckChipStep(
    decoderName: String,
    hardwareFailed: Boolean,
    videoHeight: Int,
    alreadyRetried: Boolean,
): Int =
    when {
        !hardwareFailed || !isSoftwareVideoDecoder(decoderName) || videoHeight < STUCK_CHIP_MIN_HEIGHT -> 0
        !alreadyRetried -> 1
        else -> 2
    }

@OptIn(UnstableApi::class)
internal fun PlaybackViewModel.onBackupVideoDecoder(decoderName: String) {
    val playback = state.value.currentPlayback ?: return
    val itemNow = playback.item.id
    val video = playback.mediaSourceInfo.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
    val step =
        stuckChipStep(
            decoderName = decoderName,
            hardwareFailed = videoChipFailedFor == itemNow,
            videoHeight = video?.height ?: 0,
            alreadyRetried = videoChipRetried,
        )
    when (step) {
        1 -> {
            videoChipRetried = true
            videoChipFailedFor = null
            Timber.w("TV's video chip wouldn't open, using %s; freeing it and starting again", decoderName)
            AutoProblems.note(AutoProblems.FIXER, "Video chip wouldn't open ($decoderName), freed it and started again")
            viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
                val exo = player as? ExoPlayer ?: return@launch
                val positionMs = exo.currentPosition.coerceAtLeast(0L)
                PreviewPlayers.freeAll()
                withContext(WholphinDispatchers.IO) {
                    createPlayer(
                        isHdr = video?.videoRange == VideoRange.HDR,
                        is4k = (video?.width ?: 0) > 2560,
                        force = true,
                    )
                }
                if (state.value.currentPlayback
                        ?.item
                        ?.id != itemNow
                ) {
                    return@launch
                }
                mutableState.update { it.copy(currentPlayback = null) }
                changeStreams(
                    item = currentItem.item,
                    sourceId = playback.mediaSourceInfo.id,
                    audioIndex = playback.audioIndex,
                    subtitleIndex = playback.subtitleIndex,
                    positionMs = positionMs,
                    enableDirectPlay = playback.playMethod == org.jellyfin.sdk.model.api.PlayMethod.DIRECT_PLAY,
                    enableDirectStream = playback.playMethod != org.jellyfin.sdk.model.api.PlayMethod.TRANSCODE,
                )
                player.prepare()
                player.play()
            }
        }

        2 -> {
            videoChipFailedFor = null
            Timber.w("TV's video chip still won't open, using %s", decoderName)
            AutoProblems.note(AutoProblems.FIXER, "Video chip stuck ($decoderName), asked to unplug the TV")
            showNotice(
                PlayerNotice(
                    title = "Your TV's video chip is stuck",
                    message = "Unplug the TV for 30 seconds to fix it. Until then the picture may stutter.",
                    autoHideMs = 20_000L,
                ),
            )
        }
    }
}

/** Smaller videos play fine on the backup decoder */
internal const val STUCK_CHIP_MIN_HEIGHT = 720
