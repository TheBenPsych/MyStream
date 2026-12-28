package com.github.damontecres.wholphin.ui.playback

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.ChannelSession
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.LiveMatch
import com.github.damontecres.wholphin.services.LiveTitles
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SleepTimer
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.main.clock
import com.github.damontecres.wholphin.ui.main.icon
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** Benflix "This channel is broken": tells Tower, whose nightly channel check swaps it for a working one */
@HiltViewModel
class LiveExtrasViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val helper: GameLibraryClient,
        private val titles: LiveTitles,
    ) : ViewModel() {
        /** Does Glowfin have what's on (or can it be asked for)? */
        internal suspend fun match(channel: UUID?): LiveMatch? {
            val schedule = ChannelSession.lineup.firstOrNull { it.live.id == channel } ?: return null
            val on = schedule.programAt(System.currentTimeMillis()) ?: return null
            return titles.find(schedule, on)
        }

        internal fun open(
            match: LiveMatch,
            navigation: NavigationManager,
        ) = titles.open(match, navigation, leavePlayer = true)

        private val reported = mutableSetOf<String>()

        fun reportBroken(
            name: String?,
            number: String?,
            url: String?,
        ) {
            val key = url ?: number ?: name ?: return
            if (!reported.add(key)) {
                viewModelScope.launch { showToast(context, "Already sent. Tonight's channel check swaps it.") }
                return
            }
            viewModelScope.launch(WholphinDispatchers.IO) {
                val message =
                    try {
                        val answer =
                            helper.postJson(
                                "/api/livetv/broken",
                                JSONObject()
                                    .put("name", name ?: "")
                                    .put("number", number ?: "")
                                    .put("url", url ?: ""),
                            )
                        answer.optString("message", "Thanks! Tonight's channel check swaps it for a working one.")
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Could not report broken channel %s", name)
                        reported.remove(key)
                        "Couldn't reach Tower. This only works at home on your Wi-Fi."
                    }
                showToast(context, message)
            }
        }
    }

/**
 * Benflix extras while watching a live channel:
 * - "Pause live TV": after a pause, a "Behind live" tag; Back (or tapping the tag) jumps back to live
 * - "This channel is broken": a button while the player bar shows
 * - Watch from the start (or Ask for it), Back to the last channel, and the sleep timer on fireplace, rain and music
 *   channels (Ben 2026-12-28, "Build it with all four")
 */
@Composable
fun LiveExtras(
    player: Player,
    isLiveChannel: Boolean,
    controlsVisible: Boolean,
    channelName: String?,
    channelNumber: String?,
    streamUrl: String?,
    channelId: UUID?,
    navigationManager: NavigationManager,
    /** Keeps the buttons up: they came up, or the remote is moving over them */
    onStay: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiveExtrasViewModel = hiltViewModel(),
) {
    if (!isLiveChannel) return
    var behindMs by remember { mutableLongStateOf(0L) }
    var live by remember { mutableStateOf(false) }
    LaunchedEffect(player) {
        while (true) {
            live = player.isCurrentMediaItemLive
            val offset = if (live) player.currentLiveOffset else C.TIME_UNSET
            val target =
                player.currentMediaItem
                    ?.liveConfiguration
                    ?.targetOffsetMs
                    ?.takeIf { it != C.TIME_UNSET } ?: DEFAULT_TARGET_MS
            behindMs = if (offset == C.TIME_UNSET) 0L else (offset - target).coerceAtLeast(0L)
            delay(1_000)
        }
    }
    val behind = live && behindMs >= BEHIND_AFTER_MS
    val jumpToLive = {
        player.seekToDefaultPosition()
        player.play()
        behindMs = 0L
    }
    // Back while behind live catches up first; the next Back leaves as usual
    BackHandler(behind && !controlsVisible) { jumpToLive() }
    // Looked up when the buttons come up, so watching alone asks nothing. A new show gets a new answer.
    var match by remember(channelId) { mutableStateOf<LiveMatch?>(null) }
    LaunchedEffect(controlsVisible, channelId) { if (controlsVisible) match = viewModel.match(channelId) }
    LaunchedEffect(controlsVisible) { if (controlsVisible) onStay() }
    val sleep by ChannelSession.sleep.collectAsState()
    SleepWatch(sleep, navigationManager)
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier
                // Under the clock
                .padding(start = 24.dp, top = 52.dp, end = 24.dp, bottom = 24.dp)
                .onPreviewKeyEvent {
                    onStay()
                    false
                },
    ) {
        if (behind) {
            Pill(
                text = "Behind live · ${behindWords(behindMs)} · Jump to live",
                icon = null,
                onClick = jumpToLive,
            )
        }
        if (controlsVisible) {
            match?.let { found ->
                Pill(
                    text = if (found is LiveMatch.Have) "Watch from the start, no ads" else "Ask for it",
                    icon = found.icon(),
                    onClick = { viewModel.open(found, navigationManager) },
                )
            }
            val before = remember(channelId) { if (ChannelSession.isWatching(channelId)) ChannelSession.previous() else null }
            before?.let {
                Pill(
                    text = "Back to ${it.title}",
                    icon = BenflixIcon.REFRESH,
                    onClick = { ChannelSession.tune(navigationManager, it, replacePlayer = true) },
                )
            }
            if (ChannelSession.isBackground(channelId) || sleep != null) {
                Pill(
                    text = sleep?.let { "Turns off at ${clock(it.at)}" } ?: "Sleep timer",
                    icon = BenflixIcon.MOON,
                    onClick = { ChannelSession.nextSleep() },
                )
            }
            Pill(
                text = "This channel is broken",
                onClick = { viewModel.reportBroken(channelName, channelNumber, streamUrl) },
            )
        }
    }
}

/** Counts down to the sleep timer: a card a minute before, so whoever is still awake can keep it on, then the channel closes */
@Composable
private fun SleepWatch(
    sleep: SleepTimer?,
    navigationManager: NavigationManager,
) {
    LaunchedEffect(sleep) {
        if (sleep == null) return@LaunchedEffect
        delay((sleep.at - SLEEP_WARN_MS - System.currentTimeMillis()).coerceAtLeast(0L))
        BenflixNotices.card(
            BenflixNotices.Card(
                id = SLEEP_CARD,
                title = "Turning off in 1 minute",
                line = "Press OK to keep it on",
                whilePlaying = true,
                onOpen = { ChannelSession.stopSleep() },
                alwaysOk = true,
            ),
        )
        delay((sleep.at - System.currentTimeMillis()).coerceAtLeast(0L))
        ChannelSession.stopWatching()
        navigationManager.goBack()
    }
}

/** [icon]: null for the pill that says you're behind live */
@Composable
private fun Pill(
    text: String,
    onClick: () -> Unit,
    icon: BenflixIcon? = BenflixIcon.WARNING,
) {
    val strong = icon == null
    val calm = GlowfinTheme.calm
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Pill),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor =
                    when {
                        calm -> Color.Black.copy(alpha = .72f)
                        strong -> Color(0xE6E8D44D)
                        else -> Color.Black.copy(alpha = .7f)
                    },
                contentColor = if (strong && !calm) Color.Black else Color.White,
                focusedContainerColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.FocusFill,
                focusedContentColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        if (calm) {
            // Calm V9 (Ben 2026-12-02): "Behind live" is a quiet dark pill with a grey dot; the broken button looks
            // like the player's own buttons with a small warning mark
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                if (icon == null) {
                    Box(Modifier.size(8.dp).background(Glowfin.Dim, CircleShape))
                } else {
                    BenflixIconImage(icon, color = LocalContentColor.current, size = 16.dp)
                }
                Text(text = text, fontSize = BenflixType.Before.small, fontWeight = FontWeight.Medium)
            }
        } else {
            Text(
                text = text,
                fontSize = BenflixType.Before.small,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

private fun behindWords(ms: Long): String {
    val minutes = ms / 60_000
    return if (minutes < 1) "${ms / 1000} sec" else "$minutes min"
}

/** Counted as "behind" once this far back from the live edge */
private const val BEHIND_AFTER_MS = 20_000L

/** When a stream doesn't say how far from the edge it plays */
private const val DEFAULT_TARGET_MS = 10_000L

private const val SLEEP_WARN_MS = 60_000L
private const val SLEEP_CARD = "live-sleep"
