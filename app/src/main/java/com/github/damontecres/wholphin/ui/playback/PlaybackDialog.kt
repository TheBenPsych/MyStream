package com.github.damontecres.wholphin.ui.playback

import android.media.AudioManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.services.LipSync
import com.github.damontecres.wholphin.services.SkipFix
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.formatMaxBitrate
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.touch.Dialog
import kotlin.time.Duration

enum class PlaybackDialogType {
    DEBUG,
    CAPTIONS,
    SETTINGS,
    AUDIO,
    PLAYBACK_SPEED,
    VIDEO_SCALE,
    SUBTITLE_DELAY,

    /** Benflix: "Subtitle timing" asks: let Tower line them up, or move them yourself */
    SUBTITLE_TIMING,
    BITRATE,
    NIGHT_MODE,

    /** Benflix: surround sound passthrough on/off (see SurroundPassthrough) */
    SURROUND_PASSTHROUGH,

    /** Benflix: seasons and episodes over the video (shown by PlaybackPage, not here) */
    EPISODES,

    /** Benflix: mark where the intro or credits really are, when a skip was wrong */
    FIX_SKIPS,

    /** Benflix: "Report a problem" from the player's Fix a problem list */
    REPORT,

    /** Benflix (Idea Box 29): "This copy is bad" asks before Tower throws the file away and finds a new one */
    BAD_COPY,

    /** Benflix: watch together with people on other TVs, phones and browsers */
    TOGETHER,

    /** Benflix (Idea Box 25): someone watching with you on your profile gets the same progress */
    ALSO_COUNTS,

    /** Glowfin player (P1): Louder, Quieter and Sound off, the same as the remote's own buttons */
    VOLUME,

    /** Sound and lips don't match: move the picture a little later or sooner (see LipSync) */
    LIP_SYNC,
}

data class PlaybackSettings(
    val showDebugInfo: Boolean,
    val audioIndex: Int?,
    val audioStreams: List<SimpleMediaStream>,
    val subtitleIndex: Int?,
    val subtitleStreams: List<SimpleMediaStream>,
    val playbackSpeed: Float,
    val contentScale: ContentScale,
    val subtitleDelay: Duration,
    val hasSubtitleDownloadPermission: Boolean,
    val playbackSpeedEnabled: Boolean,
    val maxBitrate: Long,
    /** The name shown under "Settings" (the movie or episode) */
    val title: String? = null,
    /** "Skip at the wrong time" only shows when there's something to skip (not on live channels) */
    val canFixSkips: Boolean = true,
    /** Watch together (not on live channels) */
    val canWatchTogether: Boolean = false,
    /** Benflix (Idea Box 25): "Also counts for" (main profile only, movies and episodes) */
    val canAlsoCount: Boolean = false,
    /** Benflix (Idea Box 29): "This copy is bad" (movies and episodes on Tower, not Kids) */
    val canSwapCopy: Boolean = false,
)

/**
 * Centralized UI component for displaying dialogs during playback
 *
 * Redesign 2 (approved pl-family): every list here is the one player side panel ([PlayerPanel]), in
 * words. The gear opens Settings: Subtitles, Audio, Subtitle timing and Quality first, then the "Fix a
 * problem" list (No sound, Subtitles wrong, Skip at the wrong time, Picture stutters, Report a problem),
 * then the rarely used extras.
 *
 * @see com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
 */
@Composable
fun PlaybackDialog(
    enableSubtitleDelay: Boolean,
    enableVideoScale: Boolean,
    type: PlaybackDialogType,
    settings: PlaybackSettings,
    onDismissRequest: () -> Unit,
    onControllerInteraction: () -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onChangeSubtitleDelay: (Duration) -> Unit,
) {
    val context = LocalContext.current
    val dismissAndPulse = {
        onControllerInteraction.invoke()
        onDismissRequest.invoke()
    }
    val subtitlesOn = settings.subtitleIndex != null && settings.subtitleIndex >= 0
    when (type) {
        PlaybackDialogType.DEBUG -> {
            throw IllegalStateException("Should not open a dialog with " + PlaybackDialogType.DEBUG)
        }

        PlaybackDialogType.CAPTIONS -> {
            val pick = { index: Int -> onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(index)) }
            val lines =
                buildList {
                    add(
                        PanelLine.Row(
                            label = "Off",
                            selected = settings.subtitleIndex == TrackIndex.DISABLED,
                            onClick = { pick(TrackIndex.DISABLED) },
                        ),
                    )
                    add(
                        PanelLine.Row(
                            label = "Only when people speak another language",
                            selected = settings.subtitleIndex == TrackIndex.ONLY_FORCED,
                            onClick = { pick(TrackIndex.ONLY_FORCED) },
                        ),
                    )
                    // "Signs & songs" / forced tracks stay out of the list (unless one is playing right now)
                    settings.subtitleStreams.filter { !it.hiddenSigns || it.index == settings.subtitleIndex }.forEach { choice ->
                        add(
                            PanelLine.Row(
                                label = choice.streamTitle ?: choice.displayTitle,
                                note = choice.displayTitle.takeIf { choice.streamTitle != null },
                                selected = choice.index == settings.subtitleIndex,
                                onClick = { pick(choice.index) },
                            ),
                        )
                    }
                    add(PanelLine.Heading("Something off?"))
                    // Benflix: these rows always show (greyed-out rows stay reachable and say why, ground rule 1)
                    val turnOnFirst = { Toast.makeText(context, "Pick a subtitle above first, then try again.", Toast.LENGTH_LONG).show() }
                    // Clean-up (Ben 2026-11-18): one Subtitle timing row; it asks whether Tower lines them up or you move them
                    add(
                        PanelLine.Row(
                            label = "Subtitle timing",
                            value = if (subtitlesOn && enableSubtitleDelay) delayWords(settings.subtitleDelay) else null,
                            note = if (subtitlesOn) "Let Tower line them up, or move them yourself" else "Turn subtitles on above first",
                            closes = !subtitlesOn,
                            onClick = {
                                if (subtitlesOn) onClickPlaybackDialogType.invoke(PlaybackDialogType.SUBTITLE_TIMING) else turnOnFirst()
                            },
                        ),
                    )
                    // One button for new subtitles: Bazarr throws out the ones on screen and gets different
                    // ones (Jellyfin's own search has nothing to search with on Tower, so it's gone).
                    // Ben 2026-11-30: called "Subtitles are wrong", and Harbor is told too (its Subtitles page)
                    add(
                        PanelLine.Row(
                            label = "Subtitles are wrong",
                            note =
                                if (subtitlesOn) {
                                    "Wrong words? Different ones are fetched, and Harbor is told"
                                } else {
                                    "Tower looks for subtitles"
                                },
                            onClick = { onPlaybackActionClick.invoke(PlaybackAction.FindBetterSubtitles) },
                        ),
                    )
                }
            PlayerPanel(title = "Subtitles", lines = lines, onDismissRequest = dismissAndPulse)
        }

        PlaybackDialogType.SETTINGS -> {
            val lines =
                buildList {
                    // Clean-up (Ben 2026-11-18): Subtitles, Audio and Subtitle timing have their own buttons now, so they
                    // are not repeated here
                    add(
                        PanelLine.Row(
                            label = "Quality",
                            value = qualityWords(settings.maxBitrate),
                            closes = false,
                            onClick = { onClickPlaybackDialogType(PlaybackDialogType.BITRATE) },
                        ),
                    )
                    if (settings.canWatchTogether) {
                        add(
                            PanelLine.Row(
                                label = "Watch together",
                                value = WatchTogether.code?.let { "On · ${WatchTogether.people.size + 1} watching" } ?: "Off",
                                note = "In step with other TVs, phones and the web Lobby",
                                icon = BenflixIcon.PERSON,
                                closes = false,
                                onClick = { onClickPlaybackDialogType(PlaybackDialogType.TOGETHER) },
                            ),
                        )
                    }
                    if (settings.canAlsoCount) {
                        val also =
                            com.github.damontecres.wholphin.services.AlsoCountsFor.chosen.value
                        add(
                            PanelLine.Row(
                                label = "Also counts for",
                                value = if (also.isEmpty()) "Just you" else also.joinToString(", ") { it.name },
                                note = "Someone watching with you on your profile keeps up too",
                                icon = BenflixIcon.PERSON,
                                closes = false,
                                onClick = { onClickPlaybackDialogType(PlaybackDialogType.ALSO_COUNTS) },
                            ),
                        )
                    }
                    add(PanelLine.Heading("Fix a problem"))
                    add(
                        PanelLine.Row(
                            label = "No sound",
                            note = "Glowfin brings the sound back",
                            icon = BenflixIcon.WARNING,
                            onClick = { onPlaybackActionClick(PlaybackAction.FixNoSound) },
                        ),
                    )
                    if (settings.canFixSkips) {
                        add(
                            PanelLine.Row(
                                label = "Skip at the wrong time",
                                note = "Mark where the intro or credits really are",
                                icon = BenflixIcon.WARNING,
                                closes = false,
                                onClick = { onClickPlaybackDialogType(PlaybackDialogType.FIX_SKIPS) },
                            ),
                        )
                    }
                    add(
                        PanelLine.Row(
                            label = "Sound and lips don't match",
                            note = "Move the picture a little later or sooner",
                            icon = BenflixIcon.WARNING,
                            closes = false,
                            onClick = { onClickPlaybackDialogType(PlaybackDialogType.LIP_SYNC) },
                        ),
                    )
                    add(
                        PanelLine.Row(
                            label = "Picture stutters",
                            note = "Restarts the picture, then tries a lighter one",
                            icon = BenflixIcon.WARNING,
                            onClick = { onPlaybackActionClick(PlaybackAction.FixPicture) },
                        ),
                    )
                    if (settings.canSwapCopy) {
                        add(
                            PanelLine.Row(
                                label = "This copy is bad",
                                note = "Glitches, wrong language, wrong episode or cut off",
                                icon = BenflixIcon.WARNING,
                                closes = false,
                                onClick = { onClickPlaybackDialogType(PlaybackDialogType.BAD_COPY) },
                            ),
                        )
                    }
                    add(
                        PanelLine.Row(
                            label = "Report a problem",
                            note = "Ben gets a note to fix it",
                            icon = BenflixIcon.FLAG,
                            closes = false,
                            onClick = { onClickPlaybackDialogType(PlaybackDialogType.REPORT) },
                        ),
                    )
                    add(PanelLine.Heading("More"))
                    add(
                        PanelLine.Row(
                            label =
                                stringResource(
                                    if (SurroundPassthrough.isOn(context)) {
                                        R.string.surround_passthrough_on
                                    } else {
                                        R.string.surround_passthrough_off
                                    },
                                ),
                            note = stringResource(R.string.surround_passthrough_summary),
                            onClick = {
                                SurroundPassthrough.toggle(context)
                                com.github.damontecres.wholphin.ui.components.BenflixNotices
                                    .pill(R.string.surround_passthrough_next_video)
                            },
                        ),
                    )
                    add(
                        PanelLine.Row(
                            label = "Speed",
                            value = speedWords(settings.playbackSpeed),
                            note = if (settings.playbackSpeedEnabled) null else "Can't change while the sound goes to the soundbar",
                            closes = false,
                            onClick = {
                                if (settings.playbackSpeedEnabled) {
                                    onClickPlaybackDialogType(PlaybackDialogType.PLAYBACK_SPEED)
                                } else {
                                    Toast.makeText(context, "Turn Surround to soundbar off to change the speed.", Toast.LENGTH_LONG).show()
                                }
                            },
                        ),
                    )
                    if (enableVideoScale) {
                        add(
                            PanelLine.Row(
                                label = "Picture size",
                                value = playbackScaleOptions[settings.contentScale]?.let { stringResource(it) },
                                closes = false,
                                onClick = { onClickPlaybackDialogType(PlaybackDialogType.VIDEO_SCALE) },
                            ),
                        )
                    }
                    add(
                        PanelLine.Row(
                            label = if (settings.showDebugInfo) "Hide playback info" else "Show playback info",
                            onClick = { onPlaybackActionClick.invoke(PlaybackAction.ShowDebug) },
                        ),
                    )
                }
            PlayerPanel(title = "Settings", subtitle = settings.title, lines = lines, onDismissRequest = onDismissRequest)
        }

        PlaybackDialogType.SUBTITLE_TIMING -> {
            val lines =
                buildList {
                    add(
                        PanelLine.Row(
                            label = "Let Tower line them up",
                            note = "Tower matches the words to the voices",
                            onClick = { onPlaybackActionClick.invoke(PlaybackAction.FixSubtitleTiming) },
                        ),
                    )
                    if (enableSubtitleDelay) {
                        add(
                            PanelLine.Row(
                                label = "Move them myself",
                                value = delayWords(settings.subtitleDelay),
                                note = "Earlier or later, a little at a time",
                                closes = false,
                                onClick = { onClickPlaybackDialogType.invoke(PlaybackDialogType.SUBTITLE_DELAY) },
                            ),
                        )
                    }
                }
            PlayerPanel(title = "Subtitle timing", lines = lines, onDismissRequest = dismissAndPulse)
        }

        PlaybackDialogType.AUDIO -> {
            val lines =
                settings.audioStreams.map { choice ->
                    PanelLine.Row(
                        label = choice.streamTitle ?: choice.displayTitle,
                        note = choice.displayTitle.takeIf { choice.streamTitle != null },
                        selected = choice.index == settings.audioIndex,
                        onClick = { onPlaybackActionClick.invoke(PlaybackAction.ToggleAudio(choice.index)) },
                    )
                }
            PlayerPanel(
                title = "Audio",
                subtitle = if (lines.size <= 1) "This one has one sound track" else null,
                lines = lines,
                onDismissRequest = dismissAndPulse,
            )
        }

        PlaybackDialogType.LIP_SYNC -> {
            var ms by remember { mutableStateOf(LipSync.savedMs(context)) }
            val now =
                when {
                    ms > 0 -> "Now: the picture is $ms ms later."
                    ms < 0 -> "Now: the picture is ${-ms} ms sooner."
                    else -> "Now: normal."
                }
            val waits = if (ms != 0 && !LipSync.live) " It starts the next time you press play." else ""
            PlayerPanel(
                title = "Sound and lips don't match",
                subtitle = "$now$waits Remembered on this device.",
                lines =
                    listOf(
                        PanelLine.Row(
                            label = "Lips move before the sound",
                            note = "Each press shows the picture a little later",
                            closes = false,
                            onClick = { ms = LipSync.set(context, ms + LipSync.STEP_MS) },
                        ),
                        PanelLine.Row(
                            label = "Sound comes before the lips",
                            note = "Each press shows the picture a little sooner",
                            closes = false,
                            onClick = { ms = LipSync.set(context, ms - LipSync.STEP_MS) },
                        ),
                        PanelLine.Row(
                            label = "Back to normal",
                            closes = false,
                            onClick = { ms = LipSync.set(context, 0) },
                        ),
                    ),
                onDismissRequest = dismissAndPulse,
            )
        }

        PlaybackDialogType.PLAYBACK_SPEED -> {
            PlayerPanel(
                title = "Speed",
                lines =
                    playbackSpeedOptions.map {
                        val value = it.toFloat()
                        PanelLine.Row(
                            label = speedWords(value),
                            selected = value == settings.playbackSpeed,
                            onClick = { onPlaybackActionClick.invoke(PlaybackAction.PlaybackSpeed(value)) },
                        )
                    },
                onDismissRequest = dismissAndPulse,
            )
        }

        PlaybackDialogType.VIDEO_SCALE -> {
            PlayerPanel(
                title = "Picture size",
                lines =
                    playbackScaleOptions.map { (scale, name) ->
                        PanelLine.Row(
                            label = stringResource(name),
                            selected = scale == settings.contentScale,
                            onClick = { onPlaybackActionClick.invoke(PlaybackAction.Scale(scale)) },
                        )
                    },
                onDismissRequest = dismissAndPulse,
            )
        }

        PlaybackDialogType.NIGHT_MODE -> {}

        PlaybackDialogType.VOLUME -> {
            VolumePanel(onDismissRequest = dismissAndPulse)
        }

        PlaybackDialogType.SURROUND_PASSTHROUGH -> {}

        PlaybackDialogType.EPISODES -> {}

        PlaybackDialogType.FIX_SKIPS -> {
            // Benflix: each fix is saved on Tower, which finds the same spot in the show's other episodes
            PlayerPanel(
                title = "Skip at the wrong time?",
                subtitle = "Pause at the right spot, then press one. Tower fixes the show's other episodes too.",
                lines =
                    listOf(
                        SkipFix.INTRO_START to "Intro starts here",
                        SkipFix.INTRO_END to "Intro ends here",
                        SkipFix.CREDITS_START to "Credits start here",
                        SkipFix.CREDITS_END to "Credits end here",
                        SkipFix.NO_INTRO to "No intro in this episode",
                        SkipFix.NO_INTRO_SHOW to "No intro in this whole show",
                        SkipFix.UNDO to "Undo my fixes for this episode",
                    ).map { (fix, name) ->
                        PanelLine.Row(
                            label = name,
                            note = skipFixHint(fix),
                            onClick = { onPlaybackActionClick.invoke(PlaybackAction.FixSkip(fix)) },
                        )
                    },
                onDismissRequest = onDismissRequest,
            )
        }

        PlaybackDialogType.ALSO_COUNTS -> {
            val alsoFor = com.github.damontecres.wholphin.services.AlsoCountsFor
            val chosen by alsoFor.chosen.collectAsState()
            val family by alsoFor.family.collectAsState()
            PlayerPanel(
                title = "Also counts for",
                subtitle = "Tick who's watching with you. When this ends, it's marked watched for them too, and their spot moves along.",
                lines =
                    buildList {
                        when {
                            family == null -> {
                                add(PanelLine.Heading("Looking for family profiles…"))
                            }

                            family.orEmpty().isEmpty() -> {
                                add(PanelLine.Heading("There are no other profiles on Glowfin yet"))
                            }

                            else -> {
                                family.orEmpty().forEach { person ->
                                    add(
                                        PanelLine.Row(
                                            label = person.name,
                                            selected = chosen.any { it.id == person.id },
                                            icon = if (chosen.any { it.id == person.id }) BenflixIcon.CHECK else BenflixIcon.PERSON,
                                            closes = false,
                                            onClick = { alsoFor.toggle(person) },
                                        ),
                                    )
                                }
                            }
                        }
                    },
                onDismissRequest = onDismissRequest,
            )
        }

        PlaybackDialogType.TOGETHER -> {
            val inLobby = WatchTogether.code
            androidx.compose.runtime.LaunchedEffect(inLobby) {
                if (inLobby == null) WatchTogether.loadLobbies(context)
            }
            val lobbies = WatchTogether.lobbies
            PlayerPanel(
                title = "Watch together",
                subtitle =
                    if (inLobby != null) {
                        val others = WatchTogether.people
                        if (others.isEmpty()) {
                            "Waiting for others. On another TV or phone: Settings > Watch together > join ${WatchTogether.hostName}'s."
                        } else {
                            "Watching with ${others.joinToString(", ")}. Play, pause and jumps happen for everyone."
                        }
                    } else {
                        "Watch in step with people on other TVs, phones and the web Lobby."
                    },
                lines =
                    buildList {
                        if (inLobby != null) {
                            WatchTogether.problem?.let { add(PanelLine.Heading(it)) }
                            add(
                                PanelLine.Row(
                                    label = "Stop watching together",
                                    icon = BenflixIcon.CLOSE,
                                    onClick = { onPlaybackActionClick.invoke(PlaybackAction.TogetherLeave) },
                                ),
                            )
                        } else {
                            add(
                                PanelLine.Row(
                                    label = "Start watching together",
                                    note = "Others join from their TV, phone or the web Lobby",
                                    icon = BenflixIcon.PLAY,
                                    onClick = { onPlaybackActionClick.invoke(PlaybackAction.TogetherStart) },
                                ),
                            )
                            when {
                                lobbies == null -> {
                                    add(PanelLine.Heading("Looking for people watching…"))
                                }

                                lobbies.none { !it.mine } -> {
                                    add(PanelLine.Heading("Nobody else is watching together right now"))
                                }

                                else -> {
                                    add(PanelLine.Heading("Join"))
                                    lobbies.filter { !it.mine }.forEach { lobby ->
                                        add(
                                            PanelLine.Row(
                                                label = "${lobby.hostName}'s",
                                                value = lobby.title.ifBlank { "Nothing on yet" },
                                                note = "${lobby.people} watching",
                                                icon = BenflixIcon.PERSON,
                                                onClick = { onPlaybackActionClick.invoke(PlaybackAction.TogetherJoin(lobby.code)) },
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    },
                onDismissRequest = dismissAndPulse,
            )
        }

        PlaybackDialogType.BAD_COPY -> {
            PlayerPanel(
                title = "Find a new copy?",
                subtitle =
                    "Tower throws this copy away, never picks it again, and finds a new one. " +
                        "It's usually back within an hour. Ben sees it on the Server page.",
                lines =
                    listOf(
                        PanelLine.Row(
                            label = "Yes, find a new copy",
                            icon = BenflixIcon.WARNING,
                            onClick = { onPlaybackActionClick.invoke(PlaybackAction.BadCopy) },
                        ),
                        PanelLine.Row(label = "No, keep this one", onClick = dismissAndPulse),
                    ),
                onDismissRequest = dismissAndPulse,
            )
        }

        PlaybackDialogType.REPORT -> {
            PlayerPanel(
                title = "Report a problem",
                subtitle = "What's wrong? Ben gets a note with the details, so he can fix it.",
                lines =
                    REPORT_CHOICES.map { problem ->
                        PanelLine.Row(label = problem, onClick = { onPlaybackActionClick.invoke(PlaybackAction.ReportProblem(problem)) })
                    },
                onDismissRequest = dismissAndPulse,
            )
        }

        PlaybackDialogType.SUBTITLE_DELAY -> {
            // Stays a small card (not the side panel), so the words stay in sight while you move them
            Dialog(
                onDismissRequest = onDismissRequest,
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
                dialogWindowProvider?.window?.setDimAmount(0f)

                Box(
                    modifier =
                        Modifier
                            .wrapContentSize()
                            .background(
                                AppColors.TransparentBlack50,
                                shape = BenflixShapes.Panel,
                            ),
                ) {
                    SubtitleDelay(
                        delay = settings.subtitleDelay,
                        onChangeDelay = onChangeSubtitleDelay,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }

        PlaybackDialogType.BITRATE -> {
            PlayerPanel(
                title = "Quality",
                subtitle = "Lower it if the picture keeps stopping to load",
                lines =
                    qualityChoices().map { bitrate ->
                        PanelLine.Row(
                            label = qualityWords(bitrate),
                            selected = if (isBestQuality(bitrate)) isBestQuality(settings.maxBitrate) else bitrate == settings.maxBitrate,
                            onClick = { onPlaybackActionClick.invoke(PlaybackAction.ChangeBitrate(bitrate)) },
                        )
                    },
                onDismissRequest = dismissAndPulse,
            )
        }
    }
}

/** What "Report a problem" offers in the player */
private val REPORT_CHOICES =
    listOf("No sound", "Subtitles wrong", "Picture stutters or freezes", "Skip at the wrong time", "Wrong video", "Something else")

/** "On time", "500ms later", "1s sooner" */
internal fun delayWords(delay: Duration): String =
    when {
        delay == Duration.ZERO -> "On time"
        delay.isPositive() -> "$delay later"
        else -> "${-delay} sooner"
    }

private fun speedWords(speed: Float): String = if (speed == 1f) "Normal" else "${speed.toString().removeSuffix(".0")}x"

/** Rates this high all play the original file, so they're one "Best" choice */
private const val BEST_QUALITY_MBPS = 60

internal fun isBestQuality(bitrate: Long): Boolean = bitrate / (1024.0 * 1024.0) >= BEST_QUALITY_MBPS

/**
 * The Quality menu's rows, highest first: one "Best" row (the top rate, so nothing is ever
 * squeezed), then each lower rate once. Before, every rate from 60 Mbps up showed as its own "Best".
 */
internal fun qualityChoices(): List<Long> {
    val all = AppPreference.bitrateValues.reversed()
    return listOfNotNull(all.firstOrNull()) + all.filterNot { isBestQuality(it) }
}

/** The quality in words: the top ones are "Best", the rest say about how sharp the picture is */
internal fun qualityWords(bitrate: Long): String {
    val mbps = bitrate / (1024.0 * 1024.0)
    return when {
        isBestQuality(bitrate) -> "Best"
        mbps >= 15 -> "Very sharp · ${formatMaxBitrate(bitrate)}"
        mbps >= 8 -> "Sharp (1080p) · ${formatMaxBitrate(bitrate)}"
        mbps >= 3 -> "Good (720p) · ${formatMaxBitrate(bitrate)}"
        else -> "Light · ${formatMaxBitrate(bitrate)}"
    }
}

/** Benflix: the small line under each "Fix skip times" choice */
private fun skipFixHint(fix: SkipFix): String? =
    when (fix) {
        SkipFix.INTRO_START -> "Press when the intro's first second plays"
        SkipFix.INTRO_END -> "Press right after the intro's last second"
        SkipFix.CREDITS_START -> "Press when the credits begin"
        SkipFix.CREDITS_END -> "Only if a scene or preview comes after the credits"
        SkipFix.NO_INTRO -> "Stops the Skip intro button on this episode"
        SkipFix.NO_INTRO_SHOW -> "Stops the Skip intro button on every episode"
        SkipFix.UNDO -> null
    }

/**
 * Glowfin player (P1): the Volume button. It moves the TV's (or phone's) own volume, like the remote's volume
 * buttons, and the TV shows its usual volume bar. A soundbar on HDMI follows along the same way. Nothing
 * about the sound itself changes.
 */
@Composable
private fun VolumePanel(onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager }
    val stream = AudioManager.STREAM_MUSIC

    fun read(): Pair<Int, Boolean> {
        val level = runCatching { audio?.getStreamVolume(stream) ?: 0 }.getOrDefault(0)
        val muted = runCatching { audio?.isStreamMute(stream) == true }.getOrDefault(false)
        return level to muted
    }
    var now by remember { mutableStateOf(read()) }
    val max = remember { runCatching { audio?.getStreamMaxVolume(stream) ?: 0 }.getOrDefault(0) }
    val change = { direction: Int ->
        runCatching { audio?.adjustStreamVolume(stream, direction, AudioManager.FLAG_SHOW_UI) }
        now = read()
    }
    val (level, muted) = now
    PlayerPanel(
        title = "Volume",
        subtitle =
            when {
                audio == null -> "Use your remote's volume buttons"
                muted -> "Sound is off"
                max > 0 -> "Level $level of $max"
                else -> null
            },
        lines =
            listOf(
                PanelLine.Row(label = "Louder", closes = false, onClick = { change(AudioManager.ADJUST_RAISE) }),
                PanelLine.Row(label = "Quieter", closes = false, onClick = { change(AudioManager.ADJUST_LOWER) }),
                PanelLine.Row(
                    label = if (muted) "Turn the sound back on" else "Sound off",
                    closes = false,
                    onClick = { change(if (muted) AudioManager.ADJUST_UNMUTE else AudioManager.ADJUST_MUTE) },
                ),
            ),
        onDismissRequest = onDismissRequest,
    )
}
