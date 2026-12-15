package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.BACKSPACE
import com.github.damontecres.wholphin.services.BENFLIX_TYPE
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.model.api.GeneralCommand
import org.jellyfin.sdk.model.api.GeneralCommandType
import org.jellyfin.sdk.model.api.PlayCommand
import org.jellyfin.sdk.model.api.PlaystateCommand
import timber.log.Timber
import javax.inject.Inject
import kotlin.time.Duration

/** Another Benflix (usually a TV) that's open right now and signed in as you */
data class BenflixScreen(
    val sessionId: String,
    val name: String,
    /** Benflix music: the song this TV is playing right now ("Song · Artist"), or null */
    val music: String? = null,
)

/**
 * Benflix "Play on TV": the phone asks the server which other Benflix apps are open for this
 * person, and tells the one you pick to start playing. Benflix has to be open on the TV.
 */
@HiltViewModel
class PlayOnTvViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        val cast: com.github.damontecres.wholphin.services.CastToTv,
    ) : ViewModel() {
        /** null while looking */
        private val _screens = MutableStateFlow<List<BenflixScreen>?>(null)
        val screens: StateFlow<List<BenflixScreen>?> = _screens

        fun look(quiet: Boolean = false) {
            if (!quiet) _screens.value = null
            viewModelScope.launch {
                _screens.value =
                    try {
                        withContext(WholphinDispatchers.IO) {
                            val me = serverRepository.currentUser?.id
                            val myDevice = api.deviceInfo.id
                            // No "active in the last N minutes" filter: the server only counts playing or signing in as
                            // activity, so a TV that's just open on a page used to vanish after a while. The server
                            // already only lists Benflix apps that are connected right now (supportsRemoteControl).
                            // Any profile is fine (the TV is often on Kids or someone else's profile); the server
                            // decides who's allowed to control which TV.
                            api.sessionApi
                                .getSessions(controllableByUserId = me)
                                .content
                                .filter {
                                    it.deviceId?.startsWith(BENFLIX_DEVICE_PREFIX) == true &&
                                        it.deviceId != myDevice &&
                                        it.supportsRemoteControl
                                }.sortedByDescending { it.lastActivityDate }
                                .distinctBy { it.deviceId }
                                .mapNotNull { s ->
                                    val device = s.deviceName ?: "Glowfin"
                                    val name =
                                        if (s.userId != me && !s.userName.isNullOrBlank()) "$device (${s.userName})" else device
                                    val song =
                                        s.nowPlayingItem?.takeIf { it.type == org.jellyfin.sdk.model.api.BaseItemKind.AUDIO }?.let { np ->
                                            listOfNotNull(np.name, np.albumArtist ?: np.artists?.firstOrNull()).joinToString(" · ")
                                        }
                                    s.id?.let { BenflixScreen(it, name, song) }
                                }
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Play on TV: couldn't look for screens")
                        emptyList()
                    }
            }
        }

        suspend fun play(
            screen: BenflixScreen,
            item: BaseItem,
            position: Duration,
        ): Boolean =
            try {
                withContext(WholphinDispatchers.IO) {
                    api.sessionApi.play(
                        sessionId = screen.sessionId,
                        playCommand = PlayCommand.PLAY_NOW,
                        itemIds = listOf(item.id),
                        startPositionTicks = position.inWholeMilliseconds * TICKS_PER_MS,
                    )
                }
                true
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Play on TV: couldn't send it")
                false
            }

        /** Music redesign 3 (Play on): the queue from the playing song, starting at [positionMs] there */
        suspend fun playSongs(
            screen: BenflixScreen,
            ids: List<java.util.UUID>,
            positionMs: Long,
        ): Boolean =
            try {
                withContext(WholphinDispatchers.IO) {
                    api.sessionApi.play(
                        sessionId = screen.sessionId,
                        playCommand = PlayCommand.PLAY_NOW,
                        itemIds = ids,
                        startIndex = 0,
                        startPositionTicks = positionMs * TICKS_PER_MS,
                    )
                }
                true
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Play on: couldn't send the songs")
                false
            }

        /** Benflix phone remote: a remote button */
        fun press(
            screen: BenflixScreen,
            command: GeneralCommandType,
        ) = send { api.sessionApi.sendGeneralCommand(screen.sessionId, command) }

        /** Benflix phone remote: play/pause and skipping */
        fun playstate(
            screen: BenflixScreen,
            command: PlaystateCommand,
        ) = send { api.sessionApi.sendPlaystateCommand(screen.sessionId, command) }

        /** Benflix phone remote: types the text into the box that's selected on the TV */
        fun type(
            screen: BenflixScreen,
            text: String,
        ) = send {
            val userId = serverRepository.currentUser?.id ?: return@send
            api.sessionApi.sendFullGeneralCommand(
                screen.sessionId,
                GeneralCommand(
                    name = GeneralCommandType.SEND_STRING,
                    controllingUserId = userId,
                    arguments = mapOf("String" to text, BENFLIX_TYPE to "1"),
                ),
            )
        }

        private fun send(block: suspend () -> Unit) {
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    block()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Remote: couldn't send")
                }
            }
        }

        companion object {
            private const val BENFLIX_DEVICE_PREFIX = "benflix-"
            private const val TICKS_PER_MS = 10_000L
        }
    }

/** The "Play on TV" button under Play on the phone's movie and episode pages */
@Composable
fun PlayOnTvButton(
    item: BaseItem,
    position: Duration,
    viewModel: PlayOnTvViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val screens by viewModel.screens.collectAsState()
    OutlinedButton(
        onClick = {
            viewModel.look()
            open = true
        },
        scale = OutlinedButtonDefaults.scale(focusedScale = 1f),
        shape = OutlinedButtonDefaults.shape(BenflixShapes.Small),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text("Play on TV", fontWeight = FontWeight.SemiBold)
    }
    if (open) {
        // Benflix: TVs with Chromecast built in show up too, even without Benflix on them
        val castScreens by viewModel.cast.screens.collectAsState()
        val castOk = remember { viewModel.cast.available }
        androidx.compose.runtime.DisposableEffect(castOk) {
            if (castOk) viewModel.cast.startLooking()
            onDispose { if (castOk) viewModel.cast.stopLooking() }
        }
        BasicDialog(onDismissRequest = { open = false }) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(min = 280.dp, max = 420.dp).padding(20.dp),
            ) {
                Text("Play on which TV?", fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
                castScreens.forEach { screen ->
                    ListItem(
                        selected = false,
                        onClick = {
                            val sent = viewModel.cast.play(screen, item, position)
                            open = false
                            val text = if (sent) "Casting to ${screen.name}…" else "Couldn't reach ${screen.name}"
                            com.github.damontecres.wholphin.ui.components.BenflixNotices
                                .pill(text)
                        },
                        headlineContent = { Text(screen.name) },
                        supportingContent = { Text("Chromecast") },
                        scale = ListItemDefaults.scale(focusedScale = 1f),
                    )
                }
                when (val list = screens) {
                    null -> {
                        Text("Looking for TVs…")
                    }

                    else -> {
                        if (list.isEmpty() && castScreens.isEmpty()) {
                            Text(
                                if (castOk) {
                                    "No TV found. Open Glowfin on the TV, or check the Chromecast TV is on the same Wi-Fi."
                                } else {
                                    "No TV found. Open Glowfin on the TV, then try again."
                                },
                            )
                        }
                        list.forEach { screen ->
                            ListItem(
                                selected = false,
                                onClick = {
                                    viewModel.viewModelScope.launch {
                                        val sent = viewModel.play(screen, item, position)
                                        open = false
                                        // Batch list 5 (R1): pause, back 10, ahead 10 and Next on the phone's lock screen
                                        if (sent) {
                                            com.github.damontecres.wholphin.services.TvRemoteService
                                                .start(context, screen.sessionId, screen.name)
                                        }
                                        val text = if (sent) "Playing on ${screen.name}" else "Couldn't reach ${screen.name}"
                                        com.github.damontecres.wholphin.ui.components.BenflixNotices
                                            .pill(text)
                                    }
                                },
                                headlineContent = { Text(screen.name) },
                                scale = ListItemDefaults.scale(focusedScale = 1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Benflix "TV remote" on the phone: pick a TV, then big buttons that work like its remote.
 * Benflix has to be open on the TV.
 */
@Composable
fun PhoneRemoteDialog(
    onDismiss: () -> Unit,
    viewModel: PlayOnTvViewModel = hiltViewModel(),
) {
    val screens by viewModel.screens.collectAsState()
    var screen by remember { mutableStateOf<BenflixScreen?>(null) }
    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.look() }
    BasicDialog(onDismissRequest = onDismiss) {
        Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier =
                Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(20.dp),
        ) {
            val tv = screen
            if (tv == null) {
                Text("Which TV?", fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
                when (val list = screens) {
                    null -> {
                        Text("Looking for TVs…")
                    }

                    else -> {
                        if (list.isEmpty()) {
                            Text("No TV found. Open Glowfin on the TV, then try again.")
                            RemoteKey("Look again") { viewModel.look() }
                        }
                        list.forEach { s -> RemoteKey(s.name, wide = true) { screen = s } }
                    }
                }
            } else {
                Text(tv.name, fontSize = BenflixType.lead, fontWeight = FontWeight.SemiBold)
                // Benflix music: what the TV is playing, with previous, play/pause and next (checks every 5 seconds)
                androidx.compose.runtime.LaunchedEffect(tv.sessionId) {
                    while (true) {
                        kotlinx.coroutines.delay(5_000)
                        viewModel.look(quiet = true)
                    }
                }
                val fresh = screens?.firstOrNull { it.sessionId == tv.sessionId }
                val song = if (fresh != null) fresh.music else tv.music
                if (song != null) {
                    Column(
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    com.github.damontecres.wholphin.ui.theme.BenflixColors.Music
                                        .copy(alpha = 0.18f),
                                    RoundedCornerShape(14.dp),
                                ).padding(12.dp),
                    ) {
                        Text(
                            "Playing on ${tv.name}",
                            fontSize = BenflixType.small,
                            color = com.github.damontecres.wholphin.ui.theme.BenflixColors.Music,
                        )
                        Text(
                            song,
                            fontSize = BenflixType.body,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            RemoteKey("⏮") { viewModel.playstate(tv, PlaystateCommand.PREVIOUS_TRACK) }
                            RemoteKey("⏯", highlight = true) { viewModel.playstate(tv, PlaystateCommand.PLAY_PAUSE) }
                            RemoteKey("⏭") { viewModel.playstate(tv, PlaystateCommand.NEXT_TRACK) }
                        }
                    }
                }
                RemoteKey("▲") { viewModel.press(tv, GeneralCommandType.MOVE_UP) }
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RemoteKey("◀") { viewModel.press(tv, GeneralCommandType.MOVE_LEFT) }
                    RemoteKey("OK", highlight = true) { viewModel.press(tv, GeneralCommandType.SELECT) }
                    RemoteKey("▶") { viewModel.press(tv, GeneralCommandType.MOVE_RIGHT) }
                }
                RemoteKey("▼") { viewModel.press(tv, GeneralCommandType.MOVE_DOWN) }
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RemoteKey("Back") { viewModel.press(tv, GeneralCommandType.BACK) }
                    RemoteKey("Home") { viewModel.press(tv, GeneralCommandType.GO_HOME) }
                }
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RemoteKey("−10s") { viewModel.playstate(tv, PlaystateCommand.REWIND) }
                    RemoteKey("⏯") { viewModel.playstate(tv, PlaystateCommand.PLAY_PAUSE) }
                    RemoteKey("+10s") { viewModel.playstate(tv, PlaystateCommand.FAST_FORWARD) }
                }
                var text by remember { mutableStateOf("") }
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    textStyle =
                        androidx.compose.ui.text
                            .TextStyle(
                                fontFamily = BenflixFont,
                                color = androidx.compose.ui.graphics.Color.White,
                                fontSize = BenflixType.lead,
                            ),
                    cursorBrush =
                        androidx.compose.ui.graphics
                            .SolidColor(androidx.compose.ui.graphics.Color.White),
                    decorationBox = { inner ->
                        androidx.compose.foundation.layout.Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .background(
                                        androidx.compose.ui.graphics
                                            .Color(0xFF26262B),
                                        BenflixShapes.Card,
                                    ).padding(12.dp),
                        ) {
                            if (text.isEmpty()) Text("Type for the TV's search box", color = androidx.compose.ui.graphics.Color.Gray)
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    RemoteKey("Send text") {
                        if (text.isNotBlank()) viewModel.type(tv, text)
                        text = ""
                    }
                    RemoteKey("⌫ Delete") { viewModel.type(tv, BACKSPACE) }
                }
            }
        }
    }
}

@Composable
private fun RemoteKey(
    label: String,
    wide: Boolean = false,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    androidx.compose.foundation.layout.Box(
        contentAlignment = androidx.compose.ui.Alignment.Center,
        modifier =
            Modifier
                .then(if (wide) Modifier.fillMaxWidth() else Modifier.widthIn(min = 76.dp))
                .background(
                    if (highlight) {
                        androidx.compose.ui.graphics
                            .Color(0xFFF2F2F4)
                    } else {
                        androidx.compose.ui.graphics
                            .Color(0xFF26262B)
                    },
                    BenflixShapes.Panel,
                ).clickable {
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onClick()
                }.padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Text(
            label,
            fontSize = BenflixType.lead,
            fontWeight = FontWeight.SemiBold,
            color =
                if (highlight) {
                    androidx.compose.ui.graphics
                        .Color(0xFF0B0C10)
                } else {
                    androidx.compose.ui.graphics.Color.White
                },
        )
    }
}
