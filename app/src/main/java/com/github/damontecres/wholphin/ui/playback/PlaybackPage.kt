package com.github.damontecres.wholphin.ui.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.children
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPresentationState
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.mpv.MpvPlayer
import com.github.damontecres.wholphin.preferences.AssPlaybackMode
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.skipBackOnResume
import com.github.damontecres.wholphin.services.SubtitleTiming
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.BenflixTip
import com.github.damontecres.wholphin.ui.components.BenflixTipId
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.LoadingSpinner
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.playback.overlay.DpadSeekOverlay
import com.github.damontecres.wholphin.ui.playback.overlay.LiveBarInfo
import com.github.damontecres.wholphin.ui.playback.overlay.PauseIndicator
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackOverlay
import com.github.damontecres.wholphin.ui.playback.overlay.SkipIndicator
import com.github.damontecres.wholphin.ui.playback.overlay.SkipSegmentButton
import com.github.damontecres.wholphin.ui.playback.overlay.rememberSeekBarState
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.applyTo
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.calculateEdgeSize
import com.github.damontecres.wholphin.ui.seasonEpisode
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.touch.swipeDownToClosePlayer
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.Media3SubtitleOverride
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.extensions.ticks
import timber.log.Timber
import kotlin.math.abs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * The actual playback page which shows media & playback controls
 */
@OptIn(UnstableApi::class)
@Composable
fun PlaybackPage(
    preferences: UserPreferences,
    destination: Destination,
    modifier: Modifier = Modifier,
    viewModel: PlaybackViewModel =
        hiltViewModel<PlaybackViewModel, PlaybackViewModel.Factory>(
            creationCallback = { it.create(destination) },
        ),
) {
    LifecycleStartEffect(destination) {
        onStopOrDispose {
            viewModel.release()
        }
    }
    val state by viewModel.state.collectAsState()
    when (val st = state.loading) {
        is LoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        LoadingState.Pending,
        LoadingState.Loading,
        -> {
            LoadingSpinner(modifier.background(Color.Black))
        }

        LoadingState.Success -> {
            val playerState by viewModel.currentPlayer.collectAsState()
            // The player keeps its own text sizes (Glowfin Finish left the player exactly as it was)
            com.github.damontecres.wholphin.ui.theme.PlayerTextSizes {
                PlaybackPageContent(
                    playerInstance = playerState!!,
                    preferences = preferences,
                    destination = destination,
                    viewModel = viewModel,
                    modifier = modifier,
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlaybackPageContent(
    playerInstance: PlayerInstance,
    preferences: UserPreferences,
    destination: Destination,
    modifier: Modifier = Modifier,
    viewModel: PlaybackViewModel,
    subtitleTiming: SubtitleTimingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val subtitleSearchState by viewModel.subtitleSearchState.collectAsState()
    val player = playerInstance.player
    val playerBackend = playerInstance.backend

    val prefs = preferences.appPreferences.playbackPreferences
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    LaunchedEffect(density) { viewModel.updateDensity(density) }
    val userDto by viewModel.currentUserDto.collectAsState()
    // Benflix (Idea Box 25): "Also counts for" is for the main profile (Jellyfin only lets an admin save someone else's spot)
    val canAlsoCount =
        userDto?.policy?.isAdministrator == true &&
            !com.github.damontecres.wholphin.services.KidsMode.isActive
    LaunchedEffect(canAlsoCount) { if (canAlsoCount) viewModel.loadAlsoCountsFamily() }

    var showDebugInfo by remember { mutableStateOf(prefs.showDebugInfo) }

    var playbackDialog by remember { mutableStateOf<PlaybackDialogType?>(null) }

    var contentScale by remember(playerBackend) {
        mutableStateOf(
            if (playerBackend == PlayerBackend.MPV) {
                ContentScale.FillBounds
            } else {
                prefs.globalContentScale.scale
            },
        )
    }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    // Hold for 2x (Ben 2026-11-21, phones): press and hold the picture and it plays at double speed until you
    // let go. Not while the sound goes to a soundbar untouched (its speed can't change).
    var holdFast by remember { mutableStateOf(false) }
    val canHoldFast by androidx.compose.runtime.rememberUpdatedState(
        playerBackend == PlayerBackend.MPV || state.currentPlayback?.audioDecoder != null,
    )
    // Full check 3M: the speed you pick stays with the show (or movie), like in the browser. It went back to normal at
    // every episode, and also when the player had to start again in the middle.
    val speedContext = LocalContext.current
    val speedId =
        state.currentPlayback
            ?.item
            ?.takeIf { it.type != BaseItemKind.TV_CHANNEL }
            ?.let { it.data.seriesId ?: it.id }
    LaunchedEffect(speedId) { playbackSpeed = speedId?.let { BenflixPlayerPrefs.speedFor(speedContext, it) } ?: 1f }
    LaunchedEffect(player, playbackSpeed, holdFast, canHoldFast) {
        player.setPlaybackSpeed(
            when {
                holdFast -> 2f
                canHoldFast -> playbackSpeed
                else -> 1f
            },
        )
    }

    LaunchedEffect(state.currentPlayback?.subtitleDelay) {
        val subtitleDelay = state.currentPlayback?.subtitleDelay ?: Duration.ZERO
        if (player is MpvPlayer) {
            player.subtitleDelay = subtitleDelay
        } else {
            // Benflix: the normal player moves the words too (see SubtitleTiming)
            SubtitleTiming.delayUs = subtitleDelay.inWholeMicroseconds
        }
    }
    DisposableEffect(Unit) { onDispose { SubtitleTiming.delayUs = 0L } }

    val presentationState = rememberPresentationState(player, false)
    val playbackState by rememberPlayerState(player)
    var showBuffering by remember { mutableStateOf(false) }
    LaunchedEffect(playbackState) {
        if (playbackState == PlayerState.BUFFERING) {
            // Delay before showing the loading indicator
            // So if buffering is quick, the UI won't flash
            delay(250)
            showBuffering = true
        } else {
            showBuffering = false
        }
    }
    val scaledModifier =
        Modifier.resizeWithContentScale(contentScale, presentationState.videoSizeDp)
    val focusRequester = remember { FocusRequester() }
    val playPauseState = rememberPlayPauseButtonState(player)
    val seekBarState = rememberSeekBarState(player, scope)

    LaunchedEffect(Unit) {
        focusRequester.tryRequestFocus()
    }
    val controllerViewState = remember { viewModel.controllerViewState }
    // Benflix (Ben, 2026-12-09): controls hide after 1 second, but never while one of their menus
    // (Subtitles, Audio, Episodes, Settings...) is open; they wait until it closes.
    LaunchedEffect(playbackDialog) {
        if (playbackDialog != null) controllerViewState.pulseControls(Long.MAX_VALUE)
    }
    // Benflix end of episode screen (Idea Box 31): while the next episode or movie is offered, the credits
    // shrink into a small window top right and the offer takes the screen. The controls bring the video back to
    // full size, and Watch credits puts the offer away until the video is over.
    val endOfferId = state.nextUp?.id ?: state.movieNext?.id
    // Ben 2026-12-17 (E2): an episode stays full size until it is really over (end of its credits, or of the video
    // when it has none), since lots of anime play the ending song over the last scene
    val episodeLeftMs by produceState(0L, endOfferId) {
        while (endOfferId != null) {
            value = viewModel.msUntilEpisodeEnds() ?: 0L
            delay(500L)
        }
        value = 0L
    }
    val endScreen = endOfferId != null && !controllerViewState.controlsVisible && episodeLeftMs <= 0L

    var skipIndicatorDuration by remember { mutableLongStateOf(0L) }
    com.github.damontecres.wholphin.util.PlayerBarTiming(
        androidx.compose.ui.platform.LocalContext.current.applicationContext,
        controllerViewState.controlsVisible,
    )
    LaunchedEffect(controllerViewState.controlsVisible) {
        // If controller shows/hides, immediately cancel the skip indicator
        skipIndicatorDuration = 0L
    }
    var skipPosition by remember { mutableLongStateOf(0L) }
    val updateSkipIndicator = { delta: Long ->
        if ((skipIndicatorDuration > 0 && delta < 0) || (skipIndicatorDuration < 0 && delta > 0)) {
            skipIndicatorDuration = 0
        }
        skipIndicatorDuration += delta
        skipPosition = player.currentPosition
    }
    val onDpadSeek: (Long) -> Unit = { deltaMs ->
        if (skipIndicatorDuration == 0L) {
            skipPosition = player.currentPosition
        }
        if ((skipIndicatorDuration > 0 && deltaMs < 0) ||
            (skipIndicatorDuration < 0 && deltaMs > 0)
        ) {
            skipIndicatorDuration = 0L
        }
        skipIndicatorDuration += deltaMs
        skipPosition =
            (skipPosition + deltaMs).coerceIn(
                minimumValue = 0L,
                maximumValue = player.duration.coerceAtLeast(0L),
            )
        seekBarState.onValueChange(skipPosition)
    }
    val keyHandler =
        remember(preferences) {
            PlaybackKeyHandler(
                player = player,
                controlsEnabled = state.nextUp == null,
                skipWithLeftRight = true,
                seekForward = preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                seekBack = preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                getDurationMs = { player.duration.coerceAtLeast(0L) },
                controllerViewState = controllerViewState,
                updateSkipIndicator = updateSkipIndicator,
                clearSkipIndicator = { skipIndicatorDuration = 0 },
                skipBackOnResume = preferences.appPreferences.playbackPreferences.skipBackOnResume,
                onInteraction = viewModel::reportInteraction,
                oneClickPause = preferences.appPreferences.playbackPreferences.oneClickPause,
                onStop = {
                    player.stop()
                    viewModel.navigationManager.goBack()
                },
                onPlaybackDialogTypeClick = { playbackDialog = it },
                isDpadSeekVisible = {
                    prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY && skipIndicatorDuration != 0L
                },
                onDpadSeek = onDpadSeek,
                dpadSeekMode = prefs.dpadSeekMode,
                onSeekToNext = viewModel::playNextUp,
                onPSeekToPrevious = viewModel::playPrevious,
                onDoubleSkipBack = viewModel::whatDidTheySay,
            )
        }

    val onPlaybackActionClick: (PlaybackAction) -> Unit = {
        when (it) {
            is PlaybackAction.PlaybackSpeed -> {
                playbackSpeed = it.value
                speedId?.let { id -> BenflixPlayerPrefs.setSpeedFor(speedContext, id, it.value) }
            }

            is PlaybackAction.Scale -> {
                contentScale = it.scale
            }

            PlaybackAction.ShowDebug -> {
                showDebugInfo = !showDebugInfo
            }

            PlaybackAction.ShowPlaylist -> {
                TODO()
            }

            PlaybackAction.ShowVideoFilterDialog -> {
                TODO()
            }

            is PlaybackAction.ToggleAudio -> {
                viewModel.changeAudioStream(it.index)
            }

            is PlaybackAction.ToggleCaptions -> {
                viewModel.changeSubtitleStream(it.index)
            }

            PlaybackAction.SearchCaptions -> {
                controllerViewState.hideControls()
                viewModel.searchForSubtitles()
            }

            PlaybackAction.FixSubtitleTiming -> {
                controllerViewState.hideControls()
                val playing = viewModel.state.value.currentPlayback
                if (playing != null && playing.subtitleIndex >= 0) {
                    subtitleTiming.fix(playing.itemId, playing.subtitleIndex) { viewModel.afterSubtitleFix() }
                }
            }

            PlaybackAction.FindBetterSubtitles -> {
                controllerViewState.hideControls()
                val playing = viewModel.state.value.currentPlayback
                if (playing != null) {
                    // With subtitles off, -1 tells Tower to just ask Bazarr for some
                    subtitleTiming.fix(playing.itemId, playing.subtitleIndex, better = true) { viewModel.afterSubtitleFix() }
                }
            }

            PlaybackAction.Next -> {
                // TODO focus is lost
                viewModel.playNextUp()
            }

            PlaybackAction.Previous -> {
                val pos = player.currentPosition
                if (state.previousEpisodeId != null) {
                    // Benflix: the Previous episode button goes to the episode before in the show
                    viewModel.playPreviousEpisode()
                } else if (pos < player.maxSeekToPreviousPosition && state.hasPrevious) {
                    viewModel.playPrevious()
                } else {
                    player.seekToPrevious()
                }
            }

            is PlaybackAction.ChangeBitrate -> {
                viewModel.changeMaxBitrate(it.maxBitrate)
            }

            is PlaybackAction.FixSkip -> {
                viewModel.fixSkip(it.fix)
            }

            PlaybackAction.FixNoSound -> {
                viewModel.fixSoundByHand()
            }

            PlaybackAction.FixPicture -> {
                viewModel.fixPictureByHand()
            }

            is PlaybackAction.ReportProblem -> {
                viewModel.reportProblem(it.problem)
            }

            is PlaybackAction.AlwaysSkip -> {
                state.currentPlayback?.item?.data?.seriesId?.let { show ->
                    if (it.intro) viewModel.setAlwaysSkipIntro(show, it.on) else viewModel.setAlwaysSkipOutro(show, it.on)
                }
            }

            PlaybackAction.BadCopy -> {
                viewModel.swapBadCopy()
            }
        }
    }

    val showSegment =
        state.currentSegment?.interacted == false &&
            state.nextUp == null && !controllerViewState.controlsVisible && skipIndicatorDuration == 0L &&
            // Benflix: the "Watch next" movie card sits in the same corner, so Skip waits until it's gone
            state.movieNext == null
    BackHandler(showSegment) {
        viewModel.updateSegment(state.currentSegment?.segment?.id, true)
    }

    val isTv = rememberIsTv()

    // Benflix: pause when headphones or a Bluetooth speaker disconnect, so it doesn't blast out loud
    val appContext = LocalContext.current
    DisposableEffect(player) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context?,
                    intent: Intent?,
                ) {
                    if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) player.pause()
                }
            }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { runCatching { appContext.unregisterReceiver(receiver) } }
    }

    // Benflix on phones: keep watching in a small window when leaving the app (see PhonePip)
    if (!isTv) {
        val activity = LocalActivity.current
        DisposableEffect(player, activity) {
            val listener =
                object : androidx.media3.common.Player.Listener {
                    override fun onEvents(
                        p: androidx.media3.common.Player,
                        events: androidx.media3.common.Player.Events,
                    ) {
                        val size = p.videoSize
                        val playing = p.playWhenReady && p.playbackState != androidx.media3.common.Player.STATE_ENDED
                        PhonePip.update(activity, playing, size.width, size.height)
                    }
                }
            player.addListener(listener)
            PhonePip.update(activity, player.playWhenReady, player.videoSize.width, player.videoSize.height)
            onDispose {
                player.removeListener(listener)
                PhonePip.clear(activity)
            }
        }
        LaunchedEffect(PhonePip.active) {
            if (PhonePip.active) controllerViewState.hideControls()
        }
    }

    // Benflix on phones: the player always turns sideways (either way up)
    if (!isTv) {
        val activity = LocalActivity.current
        DisposableEffect(activity) {
            val before = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            onDispose { activity?.requestedOrientation = before }
        }
    }
    val doubleTapSeek by rememberUpdatedState<(Boolean) -> Unit>(
        { forward ->
            val delta = if (forward) DOUBLE_TAP_SEEK_MS else -DOUBLE_TAP_SEEK_MS
            val duration = player.duration.coerceAtLeast(0L)
            val skipped = skipThatFits(positionMs = player.currentPosition, deltaMs = delta, durationMs = duration)
            if (skipped != 0L) player.seekTo(player.currentPosition + skipped)
            if (!forward) keyHandler.noteSkipBack()
            controllerViewState.hideControls()
            scope.launch {
                // Wait for the controls to hide first, since hiding them clears the "+10" note
                delay(120)
                updateSkipIndicator(skipped)
            }
        },
    )

    // Benflix ambient mode: artwork drifts across the screen after being paused for a while
    var showAmbient by remember { mutableStateOf(false) }
    var ambientKeyPresses by remember { mutableIntStateOf(0) }
    LaunchedEffect(playPauseState.showPlay, state.nextUp, ambientKeyPresses, playbackDialog) {
        showAmbient = false
        if (playPauseState.showPlay && state.nextUp == null && playbackDialog == null) {
            delay(AMBIENT_DELAY)
            showAmbient = true
        }
    }

    // Watching a channel: the guide that slides in at the side (Left on a TV, the Guide button on a phone)
    var showSideGuide by remember { mutableStateOf(false) }
    val watchingChannel =
        com.github.damontecres.wholphin.services.ChannelSession
            .isWatching((destination as? Destination.Playback)?.itemId)
    Box(
        modifier
            .background(Color.Black)
            .onPreviewKeyEvent {
                // The side guide handles its own buttons
                if (showSideGuide) return@onPreviewKeyEvent false
                if (watchingChannel && !controllerViewState.controlsVisible &&
                    it.key == Key.DirectionLeft
                ) {
                    if (it.type == KeyEventType.KeyUp) showSideGuide = true
                    return@onPreviewKeyEvent true
                }
                // Watching a channel: Up/Down flips to the next or previous channel, Right back to the last one
                if (com.github.damontecres.wholphin.services.ChannelSession.handlePlayerKey(
                        it,
                        controllerViewState.controlsVisible,
                        (destination as? Destination.Playback)?.itemId,
                        viewModel.navigationManager,
                    )
                ) {
                    return@onPreviewKeyEvent true
                }
                ambientKeyPresses++
                // The first press only wakes the screen from ambient mode
                showAmbient
            },
    ) {
        // The video stays full size while the Up next card shows in the corner over the credits
        val playerSize = 1f
        Box(
            modifier =
                Modifier
                    .fillMaxSize(playerSize)
                    .align(Alignment.TopCenter)
                    .onKeyEvent(keyHandler::onKeyEvent)
                    .focusRequester(focusRequester)
                    .focusable()
                    .then(
                        if (isTv) {
                            Modifier
                        } else {
                            // Benflix on phones: the controls only listened to the remote, so a finger
                            // could never bring them up. Tap the video to show or hide them, and
                            // any touch while they're up keeps them from hiding.
                            Modifier
                                .swipeDownToClosePlayer {
                                    player.stop()
                                    viewModel.navigationManager.goBack()
                                }.pointerInput(Unit) {
                                    // Benflix: double-tap the left or right side to go back or forward 10 seconds
                                    var lastUpTime = 0L
                                    var lastUpX = -1f
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        val isDouble =
                                            down.uptimeMillis - lastUpTime < viewConfiguration.doubleTapTimeoutMillis &&
                                                abs(down.position.x - lastUpX) < size.width / 3f
                                        if (isDouble) {
                                            down.consume()
                                            doubleTapSeek(down.position.x > size.width / 2f)
                                        } else if (controllerViewState.controlsVisible) {
                                            controllerViewState.pulseControls()
                                        }
                                        var finished = false
                                        var up =
                                            withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                                val lifted = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                                                finished = true
                                                lifted
                                            }
                                        if (!finished) {
                                            // Still held: play at double speed until the finger lifts
                                            val now = currentEvent.changes.firstOrNull { it.id == down.id }
                                            val moved =
                                                now == null ||
                                                    (now.position - down.position).getDistance() > viewConfiguration.touchSlop * 2
                                            if (!isDouble && !moved && canHoldFast && player.isPlaying) {
                                                holdFast = true
                                                val lifted = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                                                holdFast = false
                                                lifted?.consume()
                                                lastUpTime = 0L
                                                return@awaitEachGesture
                                            }
                                            up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                                        }
                                        if (up != null) {
                                            if (isDouble) up.consume()
                                            lastUpTime = up.uptimeMillis
                                            lastUpX = up.position.x
                                        }
                                    }
                                }.semantics {
                                    onClick {
                                        ambientKeyPresses++
                                        if (controllerViewState.controlsVisible) {
                                            controllerViewState.hideControls()
                                        } else {
                                            viewModel.reportInteraction()
                                            controllerViewState.showControls()
                                        }
                                        true
                                    }
                                }
                        },
                    ),
        ) {
            var playerSurfaceSize by remember { mutableStateOf(IntSize.Zero) }
            PlayerSurface(
                player = player,
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                modifier =
                    (
                        if (endScreen) {
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 24.dp, end = 24.dp)
                                .fillMaxWidth(END_SCREEN_VIDEO_WIDTH)
                                .aspectRatio(16f / 9f)
                        } else {
                            scaledModifier
                        }
                    ).onSizeChanged {
                        playerSurfaceSize = it
                    },
            )
            if (holdFast) {
                androidx.tv.material3.Text(
                    text = "2× speed",
                    color = Color.White,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 24.dp)
                            .background(
                                Color(0xAA000000),
                                BenflixShapes.Pill,
                            ).padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
            if (presentationState.coverSurface) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Color.Black),
                ) {
                    LoadingSpinner(focusEnabled = false)
                }
            } else {
                AnimatedVisibility(
                    visible = showBuffering,
                    enter = fadeIn(tween(easing = LinearEasing)),
                    exit = fadeOut(tween(easing = LinearEasing)),
                    modifier = Modifier.matchParentSize(),
                ) {
                    LoadingSpinner(
                        focusEnabled = false,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(AppColors.TransparentBlack25),
                    )
                }
            }

            AnimatedVisibility(
                visible =
                    !controllerViewState.controlsVisible &&
                        skipIndicatorDuration != 0L &&
                        prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY,
                enter = fadeIn(BenflixMotion.enter()) + slideInVertically { it / 2 },
                exit = fadeOut(BenflixMotion.exit()) + slideOutVertically { it },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    DpadSeekOverlay(
                        player = player,
                        seekPositionMs = skipPosition,
                        trickplayInfo = state.currentMediaInfo.trickPlayInfo,
                        trickplayUrlFor = viewModel::getTrickplayUrl,
                        chapters = state.currentMediaInfo.chapters,
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp)
                                .fillMaxWidth(.95f),
                    )
                }
                // Clear the overlay after a delay
                LaunchedEffect(skipIndicatorDuration) {
                    delay(1.5.seconds)
                    skipIndicatorDuration = 0L
                }
            }

            // If D-pad skipping, show the amount skipped in an animation
            if (!controllerViewState.controlsVisible && skipIndicatorDuration != 0L &&
                prefs.dpadSeekMode != DpadSeekMode.SEEKBAR_TRICKPLAY
            ) {
                // Skip time mode: show seek distance indicator
                SkipIndicator(
                    durationMs = skipIndicatorDuration,
                    onFinish = {
                        skipIndicatorDuration = 0L
                    },
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 70.dp),
                )
                // Show a small progress bar along the bottom of the screen
                if (prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_MINIMAL) {
                    val percent = skipPosition.toFloat() / player.duration.toFloat()
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .align(Alignment.BottomStart)
                                        .background(MaterialTheme.colorScheme.border)
                                        .clip(RectangleShape)
                                        .height(3.dp)
                                        .fillMaxWidth(percent),
                            )
                        }
                    }
                }
            }

            val controlsVisible =
                remember(controllerViewState.controlsVisible, playbackDialog, subtitleSearchState) {
                    controllerViewState.controlsVisible ||
                        playbackDialog != null ||
                        subtitleSearchState.status != SubtitleSearchStatus.Inactive
                }
            if (!controlsVisible && skipIndicatorDuration == 0L) {
                PauseIndicator(
                    player = player,
                    modifier =
                        Modifier
                            .align(Alignment.Center),
                )
            }

            var subtitleStyleAppliedForHdr by remember { mutableStateOf(state.currentMediaInfo.videoStream?.hdr == true) }
            val subtitleSettings =
                remember(state.currentMediaInfo) {
                    Timber.v("subtitle choice: ${state.currentMediaInfo.videoStream?.hdr}")
                    val useSeparate =
                        preferences.appPreferences.interfacePreferences.subtitlesPreferences.useSeparateHdr
                    if (useSeparate && state.currentMediaInfo.videoStream?.hdr == true) {
                        preferences.appPreferences.interfacePreferences.hdrSubtitlesPreferences
                    } else {
                        preferences.appPreferences.interfacePreferences.subtitlesPreferences
                    }
                }
            val subtitleImageOpacity =
                remember(subtitleSettings) { subtitleSettings.imageSubtitleOpacity / 100f }

            // Subtitles
            // Benflix: subtitles slide up out of the way of the player bar, the Skip button and the
            // Up next card, and slide back down when they go. Moved (not shrunk), so the words stay the same size.
            // Clean-up (Ben 2026-11-18): while the bar shows they sit just above it (its real height, not a guess).
            // Styled ASS/SSA subtitles (anime) place their own words and signs (some at the top), so they never move.
            // Instead the controls are drawn in front of all subtitles, so nothing covers a button.
            val styledSubtitles =
                remember(state.currentPlayback?.subtitleIndex, state.currentMediaInfo.subtitleStreams) {
                    state.currentMediaInfo.subtitleStreams
                        .firstOrNull { it.index == state.currentPlayback?.subtitleIndex }
                        ?.codec in setOf("ass", "ssa")
                }
            val screenHeightPx =
                with(density) {
                    LocalConfiguration.current.screenHeightDp.dp
                        .toPx()
                }
            val subtitleLiftPx by animateFloatAsState(
                when {
                    styledSubtitles -> {
                        0f
                    }

                    controllerViewState.controlsVisible -> {
                        controllerViewState.controlsHeightPx
                            .takeIf { it > 0 }
                            ?.toFloat() ?: (screenHeightPx * SUBTITLE_LIFT_CONTROLS)
                    }

                    showSegment || state.nextUp != null || state.movieNext != null -> {
                        screenHeightPx * SUBTITLE_LIFT_BUTTON
                    }

                    else -> {
                        0f
                    }
                },
                animationSpec = tween(durationMillis = 220),
                label = "subtitleLift",
            )
            val isImageSubtitles =
                remember(state.subtitleCues) { state.subtitleCues.firstOrNull()?.bitmap != null }

            // Reset cueCount when density changes to force re-applying subtitle style
            var cueCount by remember(density) { mutableIntStateOf(0) }

            val subtitleVisible =
                skipIndicatorDuration == 0L &&
                    state.currentPlayback?.subtitleIndexEnabled == true &&
                    !presentationState.coverSurface

            AndroidView(
                factory = { context ->
                    SubtitleView(context).apply {
                        subtitleSettings.applyTo(this)
                        playerInstance.assHandler?.let { assHandler ->
                            if (prefs.overrides.assPlaybackMode == AssPlaybackMode.ASS_LIBASS) {
                                Timber.v("Adding AssSubtitleView")
                                addView(
                                    AssSubtitleView(context, assHandler).apply {
                                        layoutParams =
                                            FrameLayout
                                                .LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                ).apply { gravity = Gravity.CENTER }
                                    },
                                )
                            }
                        }
                    }
                },
                update = { subtitleView ->
                    if (subtitleStyleAppliedForHdr != state.currentMediaInfo.videoStream?.hdr) {
                        // If the media has switched between SDR & HDR, reapply subtitle settings
                        Timber.v("Switching SDR/HDR, reapplying subtitle style")
                        subtitleSettings.applyTo(subtitleView)
                    }
                    subtitleView.setCues(state.subtitleCues)
                    if (state.subtitleCues.size > cueCount) {
                        Timber.i("Applying subtitle style to SubtitleView")
                        // The output creates a painter for each cue, so need to apply the changes when the number of cues increases
                        Media3SubtitleOverride(subtitleSettings.calculateEdgeSize(density))
                            .apply(subtitleView)
                        cueCount = state.subtitleCues.size
                    }
                    subtitleView.children.firstOrNull { it is AssSubtitleView }?.let {
                        (it as? AssSubtitleView)?.apply {
                            val resized =
                                layoutParams.let { it.width != playerSurfaceSize.width || it.height != playerSurfaceSize.height }

                            if (resized && playerSurfaceSize.width > 0 && playerSurfaceSize.height > 0) {
                                Timber.v("Resizing AssSubtitleView: %s", playerSurfaceSize)
                                layoutParams =
                                    FrameLayout
                                        .LayoutParams(
                                            playerSurfaceSize.width,
                                            playerSurfaceSize.height,
                                        ).apply { gravity = Gravity.CENTER }
                            }
                        }
                    }
                },
                onReset = {
                    it.setCues(null)
                },
                modifier =
                    Modifier
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                        .background(Color.Transparent)
                        .graphicsLayer {
                            translationY = -subtitleLiftPx
                            alpha =
                                if (!subtitleVisible) {
                                    0f
                                } else if (isImageSubtitles) {
                                    subtitleImageOpacity
                                } else {
                                    1f
                                }
                        },
            )

            // The playback controls

            // Live TV (approved pl-family): the same bar, with a LIVE pill and the programme's times
            val liveChannelId =
                state.currentPlayback
                    ?.item
                    ?.takeIf { it.type == BaseItemKind.TV_CHANNEL }
                    ?.id
            val liveBar by produceState<LiveBarInfo?>(null, liveChannelId) {
                if (liveChannelId == null) {
                    value = null
                    return@produceState
                }
                while (true) {
                    val now =
                        com.github.damontecres.wholphin.services.ChannelSession
                            .liveNow(liveChannelId)
                    value = LiveBarInfo(programme = now?.now, startMs = now?.startMs ?: 0L, endMs = now?.endMs ?: 0L, next = now?.next)
                    delay(30_000L)
                }
            }
            PlaybackOverlay(
                live = liveBar,
                modifier =
                    Modifier
                        .padding(WindowInsets.systemBars.asPaddingValues())
                        .fillMaxSize()
                        .background(Color.Transparent),
                item = state.currentPlayback?.item,
                player = player,
                controllerViewState = controllerViewState,
                showPlay = playPauseState.showPlay,
                previousEnabled = state.previousEpisodeId != null || state.hasPrevious,
                nextEnabled = state.hasNext,
                episodesEnabled =
                    state.currentPlayback
                        ?.item
                        ?.data
                        ?.seriesId != null,
                seekEnabled = true,
                seekForward = preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                seekBack = preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                skipBackOnResume = preferences.appPreferences.playbackPreferences.skipBackOnResume,
                onPlaybackActionClick = onPlaybackActionClick,
                onClickPlaybackDialogType = { playbackDialog = it },
                onSeekBarChange = seekBarState::onValueChange,
                showDebugInfo = showDebugInfo,
                currentPlayback = state.currentPlayback,
                trickplayInfo = state.currentMediaInfo.trickPlayInfo,
                trickplayUrlFor = viewModel::getTrickplayUrl,
                chapters = state.currentMediaInfo.chapters,
                currentSegment = state.currentSegment?.segment,
                showClock = preferences.appPreferences.interfacePreferences.showClock,
                analyticsState = state.analyticsState,
            )
        }

        // Benflix: the age rating in the top corner for a few seconds when something starts
        val ratingItem = state.currentPlayback?.item
        var ageRating by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(ratingItem?.id) {
            ageRating = null
            ageRating = ratingItem?.let { viewModel.ageRatingFor(it) }
        }
        AgeRatingNote(
            item = ratingItem,
            rating = ageRating,
            hidden = controllerViewState.controlsVisible,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(if (isTv) 40.dp else 16.dp),
        )

        // Tracks whether the picture has started, so the channel banner can say "Tuning in…" until then
        var channelPlaying by remember { mutableStateOf(player.isPlaying) }
        androidx.compose.runtime.DisposableEffect(player) {
            val listener =
                object : androidx.media3.common.Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying) channelPlaying = true
                    }
                }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }
        com.github.damontecres.wholphin.ui.main.ChannelBanner(
            playing = channelPlaying,
            // The player's own bar says the same, and its buttons were under this
            hidden = controllerViewState.controlsVisible,
            playingItemId = state.currentPlayback?.item?.id ?: (destination as? Destination.Playback)?.itemId,
            modifier = Modifier.align(Alignment.BottomStart),
        )
        // Benflix "Pause live TV" (Behind live tag, Jump to live) and "This channel is broken"
        val liveItem = state.currentPlayback?.item
        LiveExtras(
            player = player,
            isLiveChannel = liveItem?.type == BaseItemKind.TV_CHANNEL,
            controlsVisible = controllerViewState.controlsVisible && !showSideGuide,
            channelName = liveItem?.name,
            channelNumber = liveItem?.data?.channelNumber ?: liveItem?.data?.number,
            streamUrl = state.currentPlayback?.mediaSourceInfo?.path,
            channelId = (destination as? Destination.Playback)?.itemId,
            navigationManager = viewModel.navigationManager,
            onStay = {
                // The usual second is too short to walk up to these buttons
                controllerViewState.hideMilliseconds = controllerViewState.hideMilliseconds.coerceAtLeast(LIVE_BUTTONS_MS)
                controllerViewState.pulseControls()
            },
            modifier = Modifier.align(Alignment.TopEnd),
        )

        if (watchingChannel && !isTv && controllerViewState.controlsVisible && !showSideGuide) {
            Surface(
                onClick = { showSideGuide = true },
                shape =
                    androidx.tv.material3.ClickableSurfaceDefaults
                        .shape(BenflixShapes.Pill),
                colors =
                    androidx.tv.material3.ClickableSurfaceDefaults.colors(
                        containerColor = Color.Black.copy(alpha = .7f),
                        contentColor = Color.White,
                    ),
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp),
            ) {
                Text(
                    text = "Guide",
                    fontSize = BenflixType.Before.small,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        com.github.damontecres.wholphin.ui.main.ChannelSideGuide(
            visible = showSideGuide,
            playingItemId = (destination as? Destination.Playback)?.itemId,
            navigationManager = viewModel.navigationManager,
            onClose = {
                showSideGuide = false
                focusRequester.tryRequestFocus()
            },
        )

        PauseAmbient(
            visible = showAmbient,
            item = state.currentPlayback?.item,
            modifier = Modifier.fillMaxSize(),
        )

        // Ask to skip intros, etc button
        AnimatedVisibility(
            showSegment,
            modifier =
                Modifier
                    .padding(40.dp)
                    .align(Alignment.BottomEnd),
        ) {
            state.currentSegment?.let { segment ->
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    focusRequester.tryRequestFocus()
                    delay(10.seconds)
                    viewModel.updateSegment(segment.segment.id, true)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier.onKeyEvent {
                            // Up goes to the seek bar here too, while the remote sits on the Skip button
                            val up = isUp(it)
                            if (up && it.type == KeyEventType.KeyUp) controllerViewState.showControls(onSeekBar = true)
                            up
                        },
                ) {
                    // Benflix "Always for this show": skip this show's intro every time from now on
                    if (segment.segment.type == MediaSegmentType.INTRO &&
                        state.currentPlayback
                            ?.item
                            ?.data
                            ?.seriesId != null &&
                        !state.alwaysSkipIntro
                    ) {
                        Button(
                            onClick = { viewModel.alwaysSkipIntroForThisShow(segment.segment.id) },
                            scale = ButtonDefaults.scale(focusedScale = 1f),
                        ) {
                            Text(text = "Always for this show")
                        }
                    }
                    // Benflix: the same for the credits
                    if (segment.segment.type == MediaSegmentType.OUTRO &&
                        state.currentPlayback
                            ?.item
                            ?.data
                            ?.seriesId != null &&
                        !state.alwaysSkipOutro
                    ) {
                        Button(
                            onClick = { viewModel.alwaysSkipOutroForThisShow(segment.segment.id) },
                            scale = ButtonDefaults.scale(focusedScale = 1f),
                        ) {
                            Text(text = "Always for this show")
                        }
                    }
                    SkipSegmentButton(
                        type = segment.segment.type,
                        onClick = {
                            viewModel.updateSegment(segment.segment.id, false)
                        },
                        modifier = Modifier.focusRequester(focusRequester),
                    )
                }
            }
        }

        // Benflix first-time tip, the first time a Skip intro button shows
        BenflixTip(
            tip = BenflixTipId.SKIP_INTRO,
            show = showSegment && state.currentSegment?.segment?.type == MediaSegmentType.INTRO,
            alignment = Alignment.BottomStart,
            // A phone is too narrow for both: the tip sits above the Skip button instead of on it
            modifier = if (isTv) Modifier else Modifier.padding(bottom = 88.dp),
        )

        // Benflix: a heads-up when there's a scene after the credits
        AnimatedVisibility(
            // Not over the player's own buttons and clock
            visible = state.afterCreditsScene && !controllerViewState.controlsVisible,
            enter = fadeIn(BenflixMotion.enter()),
            exit = fadeOut(BenflixMotion.exit()),
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(24.dp),
        ) {
            Text(
                text = "Stay! There's a scene after the credits",
                color = Color.White,
                fontSize = BenflixType.Before.lead,
                modifier =
                    Modifier
                        .background(Color(0xE6202024), BenflixShapes.Card)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
            )
        }

        // Benflix "Watch next": a similar movie offered when a movie's credits start
        val movieNext = state.movieNext.takeIf { state.nextUp == null && !controllerViewState.controlsVisible }
        BackHandler(movieNext != null) { viewModel.dismissMovieNext() }
        AnimatedVisibility(
            visible = movieNext != null,
            enter = fadeIn(BenflixMotion.enter()),
            exit = fadeOut(BenflixMotion.exit()),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            state.movieNext?.let {
                // Benflix redesign: a 20 second countdown, then the next movie starts by itself
                // (not at bedtime, and not after 3 movies in a row with nobody pressing anything)
                val autoPlay = remember(it.id) { viewModel.shouldAutoPlayNextUp() && BenflixAutoplayChain.allowed() }
                // Ben 2026-12-17 (E1): after an episode (watch order or holiday row), the countdown runs to the end of
                // its credits or of the video, so it never starts the next one over the last seconds of the story
                val movieCountdown =
                    remember(it.id) { (viewModel.msUntilEpisodeEnds()?.let(::secondsUp) ?: MOVIE_COUNTDOWN_SECONDS).coerceAtLeast(1L) }
                var movieTimeLeft by remember(it.id) { mutableLongStateOf(movieCountdown) }
                if (autoPlay) {
                    LaunchedEffect(it.id) {
                        while (movieTimeLeft > 0) {
                            delay(1.seconds)
                            movieTimeLeft = viewModel.msUntilEpisodeEnds()?.let(::secondsUp) ?: (movieTimeLeft - 1)
                        }
                        viewModel.autoPlayMovieNext()
                    }
                }
                if (endScreen) {
                    NextUpScreen(
                        imageUrl = LocalImageUrlService.current.rememberImageUrl(it, org.jellyfin.sdk.model.api.ImageType.BACKDROP),
                    ) {
                        NextUpEpisode(
                            title = listOfNotNull(it.name, it.data.productionYear?.toString()).joinToString(" · "),
                            description = it.data.overview,
                            imageUrl = LocalImageUrlService.current.rememberImageUrl(it),
                            aspectRatio = it.aspectRatio ?: AspectRatios.WIDE,
                            onClick = {
                                viewModel.reportInteraction()
                                viewModel.playMovieNext()
                            },
                            timeLeft = if (autoPlay) movieTimeLeft.seconds else null,
                            totalCountdown = if (autoPlay) movieCountdown.seconds else null,
                            runtime = it.data.runTimeTicks?.ticks,
                            heading = stringResource(R.string.player_watch_next),
                            buttonText = stringResource(R.string.player_play_this),
                            countdownTextRes = R.string.player_plays_in,
                            onNotNow = viewModel::dismissMovieNext,
                            big = true,
                        )
                    }
                } else {
                    NextUpEpisode(
                        title = listOfNotNull(it.name, it.data.productionYear?.toString()).joinToString(" · "),
                        description = it.data.overview,
                        imageUrl = LocalImageUrlService.current.rememberImageUrl(it),
                        aspectRatio = it.aspectRatio ?: AspectRatios.WIDE,
                        onClick = {
                            viewModel.reportInteraction()
                            viewModel.playMovieNext()
                        },
                        timeLeft = if (autoPlay) movieTimeLeft.seconds else null,
                        totalCountdown = if (autoPlay) movieCountdown.seconds else null,
                        runtime = it.data.runTimeTicks?.ticks,
                        heading = stringResource(R.string.player_watch_next),
                        buttonText = stringResource(R.string.player_play_this),
                        countdownTextRes = R.string.player_plays_in,
                        onNotNow = viewModel::dismissMovieNext,
                        modifier =
                            Modifier
                                .padding(horizontal = 32.dp, vertical = 40.dp)
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                                .height(170.dp)
                                .background(
                                    Color.Black.copy(alpha = .82f),
                                    shape = BenflixShapes.Card,
                                ),
                    )
                }
            }
        }

        // Next up episode
        BackHandler(state.nextUp != null) {
            if (player.isPlaying) {
                scope.launch(ExceptionHandler()) {
                    viewModel.cancelUpNextEpisode()
                }
            } else {
                viewModel.navigationManager.goBack()
            }
        }
        AnimatedVisibility(
            state.nextUp != null,
            modifier =
                Modifier
                    .align(Alignment.BottomEnd),
        ) {
            state.nextUp?.let {
                var autoPlayEnabled by remember { mutableStateOf(viewModel.shouldAutoPlayNextUp()) }
                // Ben 2026-12-17 (E2): an episode's countdown runs to the end of its credits (the ending song can play
                // over the last scene); anything else keeps the delay from Settings
                val nextCountdown =
                    remember {
                        viewModel.msUntilEpisodeEnds()?.let(::secondsUp)
                            ?: preferences.appPreferences.playbackPreferences.autoPlayNextDelaySeconds
                    }.coerceAtLeast(1L)
                var timeLeft by remember { mutableLongStateOf(nextCountdown) }
                // Full check 3K: Watch credits (and Back) puts the card away, so the credits have the whole screen, and
                // the next episode is offered again when they are over. The card used to stay on top of them with its
                // countdown stopped, and nothing played after.
                val onWatchCredits: () -> Unit = { scope.launch(ExceptionHandler()) { viewModel.cancelUpNextEpisode() } }
                BackHandler(timeLeft > 0 && autoPlayEnabled) {
                    if (state.noCreditsLeft) {
                        timeLeft = -1
                        autoPlayEnabled = false
                    } else {
                        onWatchCredits()
                    }
                }
                if (autoPlayEnabled) {
                    LaunchedEffect(Unit) {
                        while (timeLeft > 0) {
                            delay(1.seconds)
                            timeLeft = viewModel.msUntilEpisodeEnds()?.let(::secondsUp) ?: (timeLeft - 1)
                        }
                        if (timeLeft == 0L && autoPlayEnabled) {
                            // Counted so Kids profiles stop after 3 in a row with no button pressed
                            BenflixAutoplayChain.count++
                            viewModel.playNextUp()
                        }
                    }
                }
                if (endScreen) {
                    NextUpScreen(imageUrl = LocalImageUrlService.current.rememberImageUrl(it)) {
                        NextUpEpisode(
                            title =
                                listOfNotNull(
                                    it.data.seasonEpisode,
                                    it.name,
                                ).joinToString(" - "),
                            description = it.data.overview,
                            imageUrl = LocalImageUrlService.current.rememberImageUrl(it),
                            aspectRatio = it.aspectRatio ?: AspectRatios.WIDE,
                            onClick = {
                                viewModel.reportInteraction()
                                controllerViewState.hideControls()
                                viewModel.playNextUp()
                            },
                            timeLeft = if (autoPlayEnabled) timeLeft.seconds else null,
                            runtime = it.data.runTimeTicks?.ticks,
                            totalCountdown = nextCountdown.seconds,
                            // Benflix: no "Watch credits" once the credits were skipped or the episode ended
                            onWatchCredits = onWatchCredits.takeUnless { state.noCreditsLeft },
                            big = true,
                        )
                    }
                } else {
                    NextUpEpisode(
                        title =
                            listOfNotNull(
                                it.data.seasonEpisode,
                                it.name,
                            ).joinToString(" - "),
                        description = it.data.overview,
                        imageUrl = LocalImageUrlService.current.rememberImageUrl(it),
                        aspectRatio = it.aspectRatio ?: AspectRatios.WIDE,
                        onClick = {
                            viewModel.reportInteraction()
                            controllerViewState.hideControls()
                            viewModel.playNextUp()
                        },
                        timeLeft = if (autoPlayEnabled) timeLeft.seconds else null,
                        runtime = it.data.runTimeTicks?.ticks,
                        totalCountdown = nextCountdown.seconds,
                        // Benflix: no "Watch credits" once the credits were skipped or the episode ended
                        onWatchCredits = onWatchCredits.takeUnless { state.noCreditsLeft },
                        modifier =
                            Modifier
                                .padding(horizontal = 32.dp, vertical = 40.dp)
                                .widthIn(max = 760.dp)
                                .fillMaxWidth()
                                .height(170.dp)
                                .background(
                                    Color.Black.copy(alpha = .82f),
                                    shape = BenflixShapes.Card,
                                ),
                    )
                }
            }
        }

        // Benflix heads-ups: skipped an episode, filler, keeps stopping, busy
        val notice = state.notice.takeIf { !controllerViewState.controlsVisible && state.nextUp == null && state.showDone == null }
        AnimatedVisibility(
            visible = notice != null,
            enter = fadeIn(BenflixMotion.enter()) + slideInVertically { -it / 3 },
            exit = fadeOut(BenflixMotion.exit()),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            state.notice?.let {
                PlayerNoticeCard(notice = it, isTv = isTv, onAction = viewModel::onNoticeAction)
            }
        }
        LaunchedEffect(state.notice == null) {
            if (state.notice == null && !controllerViewState.controlsVisible) focusRequester.tryRequestFocus()
        }

        // Full check 3L: when a Skip button, Watch next or Up next goes away, the remote goes back to the video. The
        // button took the highlight with it, so the next press on the remote could do nothing.
        val offerShows = showSegment || state.nextUp != null || movieNext != null || state.showDone != null
        LaunchedEffect(offerShows) {
            val free = state.notice == null && playbackDialog == null && !showSideGuide
            if (!offerShows && free && !controllerViewState.controlsVisible) focusRequester.tryRequestFocus()
        }
        // The same when the controls put themselves away: Play or the seek bar took the highlight with it, and the next Up
        // did nothing. A Skip or Up next button that comes back takes the highlight itself.
        LaunchedEffect(controllerViewState.controlsVisible) {
            val free = state.notice == null && playbackDialog == null && !showSideGuide
            if (!offerShows && free && !controllerViewState.controlsVisible) focusRequester.tryRequestFocus()
        }

        // Benflix: "You finished the show!"
        state.showDone?.let { done ->
            ShowDoneCard(
                done = done,
                isTv = isTv,
                onOpen = viewModel::openFromShowDone,
                onClose = viewModel::closeShowDone,
            )
        }
    }

    if (subtitleSearchState.status != SubtitleSearchStatus.Inactive) {
        val wasPlaying = remember { player.isPlaying }
        LaunchedEffect(Unit) {
            player.pause()
        }
        val onDismissRequest = {
            if (wasPlaying) {
                player.play()
            }
            viewModel.cancelSubtitleSearch()
        }
        BasicDialog(
            onDismissRequest = onDismissRequest,
            properties =
                DialogProperties(
                    usePlatformDefaultWidth = false,
                ),
        ) {
            Box(modifier = Modifier.padding(24.dp)) {
                DownloadSubtitlesContent(
                    state = subtitleSearchState.status,
                    language = subtitleSearchState.language,
                    onSearch = { lang ->
                        viewModel.searchForSubtitles(lang)
                    },
                    onClickDownload = {
                        viewModel.downloadAndSwitchSubtitles(it.id, wasPlaying)
                    },
                    modifier =
                        Modifier
                            .widthIn(max = 640.dp)
                            .heightIn(max = 400.dp),
                )
            }
        }
    }

    // "Story and details" from the player's Settings; Back returns there
    if (playbackDialog == PlaybackDialogType.STORY) {
        val playing = state.currentPlayback?.item
        if (playing == null) {
            playbackDialog = null
        } else {
            PlayerStoryPanel(
                item = playing,
                admin = userDto?.policy?.isAdministrator == true,
                onDismiss = { playbackDialog = PlaybackDialogType.SETTINGS },
            )
        }
    }

    // Benflix: the Episodes button opens seasons and episodes over the video
    if (playbackDialog == PlaybackDialogType.EPISODES) {
        val current = state.currentPlayback?.item
        if (current == null) {
            playbackDialog = null
        } else {
            Dialog(
                onDismissRequest = {
                    playbackDialog = null
                    if (controllerViewState.controlsVisible) controllerViewState.pulseControls()
                },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(contentAlignment = Alignment.BottomCenter, modifier = Modifier.fillMaxSize()) {
                    EpisodesPanel(
                        current = current,
                        onDismiss = {
                            playbackDialog = null
                            // Bug check B5: picking the episode that's already playing closes the list, and the
                            // 1 second hide timer starts again (it was left waiting for ever)
                            if (controllerViewState.controlsVisible) controllerViewState.pulseControls()
                        },
                    )
                }
            }
        }
    }

    val inAShow =
        state.currentPlayback
            ?.item
            ?.data
            ?.seriesId != null
    playbackDialog?.takeIf { it != PlaybackDialogType.EPISODES && it != PlaybackDialogType.STORY }?.let { type ->
        PlaybackDialog(
            type = type,
            settings =
                PlaybackSettings(
                    showDebugInfo = showDebugInfo,
                    audioIndex = state.currentPlayback?.audioIndex,
                    audioStreams = state.currentMediaInfo.audioStreams,
                    subtitleIndex = state.currentPlayback?.subtitleIndex,
                    subtitleStreams = state.currentMediaInfo.subtitleStreams,
                    playbackSpeed = playbackSpeed,
                    contentScale = contentScale,
                    subtitleDelay = state.currentPlayback?.subtitleDelay ?: Duration.ZERO,
                    hasSubtitleDownloadPermission =
                        remember(userDto) { userDto?.policy?.let { it.isAdministrator || it.enableSubtitleManagement } == true },
                    // TODO Passing through audio prevents changing playback speed
                    // See https://github.com/damontecres/Wholphin/issues/164
                    playbackSpeedEnabled = playerBackend == PlayerBackend.MPV || state.currentPlayback?.audioDecoder != null,
                    maxBitrate = state.maxBitrate,
                    title =
                        state.currentPlayback?.item?.let { playing ->
                            if (playing.type == BaseItemKind.EPISODE) {
                                listOfNotNull(
                                    playing.data.seriesName,
                                    playing.data.parentIndexNumber?.let { s -> playing.data.indexNumber?.let { e -> "S$s E$e" } },
                                    playing.data.name,
                                ).joinToString(" · ")
                            } else {
                                playing.name
                            }
                        },
                    canFixSkips = state.currentPlayback?.item?.type != BaseItemKind.TV_CHANNEL,
                    // Not for Kids profiles, like the Lobby (Ben, 2026-11-15)
                    canAlsoCount =
                        canAlsoCount &&
                            state.currentPlayback
                                ?.item
                                ?.type
                                .let { it == BaseItemKind.MOVIE || it == BaseItemKind.EPISODE },
                    canSwapCopy =
                        !com.github.damontecres.wholphin.services.KidsMode.isActive &&
                            state.currentPlayback
                                ?.item
                                ?.type
                                .let { it == BaseItemKind.MOVIE || it == BaseItemKind.EPISODE },
                    alwaysSkipIntro = state.alwaysSkipIntro.takeIf { inAShow },
                    alwaysSkipOutro = state.alwaysSkipOutro.takeIf { inAShow },
                    canShowStory =
                        state.currentPlayback?.item?.let { it.type != BaseItemKind.TV_CHANNEL } == true,
                ),
            onDismissRequest = {
                playbackDialog =
                    when (type) {
                        // Go back to settings dialog
                        PlaybackDialogType.PLAYBACK_SPEED,
                        PlaybackDialogType.VIDEO_SCALE,
                        -> PlaybackDialogType.SETTINGS

                        else -> null
                    }
                if (controllerViewState.controlsVisible) {
                    controllerViewState.pulseControls()
                }
            },
            onControllerInteraction = {
                controllerViewState.pulseControls(Long.MAX_VALUE)
            },
            onClickPlaybackDialogType = {
                if (it == PlaybackDialogType.SUBTITLE_DELAY) {
                    // Hide controls so subtitles are fully visible
                    controllerViewState.hideControls()
                }
                playbackDialog = it
            },
            onPlaybackActionClick = onPlaybackActionClick,
            onChangeSubtitleDelay = { viewModel.updateSubtitleDelay(it) },
            enableSubtitleDelay = true,
            enableVideoScale = player !is MpvPlayer,
        )
    }
}

private val AMBIENT_DELAY = 15.seconds

/** How long the buttons stay up on a live channel */
private const val LIVE_BUTTONS_MS = 5_000L

/** Benflix: how far a double-tap jumps on phones */
private const val DOUBLE_TAP_SEEK_MS = 10_000L

/** Benflix redesign: seconds before the next movie starts by itself */
private const val MOVIE_COUNTDOWN_SECONDS = 20L

/** Whole seconds left, rounded up (0 only when nothing is left) */
private fun secondsUp(ms: Long): Long = (ms + 999L) / 1000L

/** How far up (part of the screen height) subtitles move while the player bar shows, until its height is known */
private const val SUBTITLE_LIFT_CONTROLS = .3f

/** How far up subtitles move while a Skip button or Up next card shows */
private const val SUBTITLE_LIFT_BUTTON = .16f
