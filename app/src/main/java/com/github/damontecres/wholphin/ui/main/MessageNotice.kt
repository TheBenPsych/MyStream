package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.BenflixMessage
import com.github.damontecres.wholphin.services.BenflixMessages
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.BenflixPopups
import com.github.damontecres.wholphin.ui.components.popupTurn
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixRed
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Benflix: pop-up messages from Ben, live ones and ones saved for the next time you open Benflix */
@HiltViewModel
class MessageNoticeViewModel
    @Inject
    constructor(
        private val messages: BenflixMessages,
        private val serverRepository: ServerRepository,
    ) : ViewModel() {
        val waiting: StateFlow<List<BenflixMessage>> = messages.waiting

        /** When saved messages were last checked, so coming back to the app doesn't check too often */
        @Volatile
        private var lastCheck = 0L
        private var foregroundJob: Job? = null

        init {
            viewModelScope.launch(WholphinDispatchers.IO) {
                serverRepository.current
                    .map { it?.user?.id }
                    .distinctUntilChanged()
                    .collectLatest { userId ->
                        if (userId != null) {
                            lastCheck = System.currentTimeMillis()
                            // Let Home settle first
                            delay(4_000)
                            messages.checkSaved(userId)
                            lastCheck = System.currentTimeMillis()
                        }
                    }
            }
        }

        /** Benflix: the app came back to the front, so look for messages saved while it was away */
        fun onForeground() {
            if (System.currentTimeMillis() - lastCheck < FOREGROUND_GAP_MS) return
            if (foregroundJob?.isActive == true) return
            foregroundJob =
                viewModelScope.launch(WholphinDispatchers.IO) {
                    delay(2_000)
                    val userId = serverRepository.currentUser?.id ?: return@launch
                    lastCheck = System.currentTimeMillis()
                    messages.checkSaved(userId)
                }
        }

        /**
         * Benflix: a regular look for saved messages while the app is open. Live pop-ups need a live connection
         * to the server, and some server setups block it, so this makes sure a message still arrives within a
         * couple of minutes (also on a TV that's just sitting on Home or playing something).
         */
        suspend fun poll() {
            val userId = serverRepository.currentUser?.id ?: return
            lastCheck = System.currentTimeMillis()
            messages.checkSaved(userId)
        }

        fun done(message: BenflixMessage) = messages.done(message)
    }

/** Sits on top of every page. Live messages show even while watching; saved ones wait until playback stops. */
@Composable
fun MessageLayer(
    currentDestination: Destination?,
    viewModel: MessageNoticeViewModel = hiltViewModel(),
) {
    val waiting by viewModel.waiting.collectAsState()
    // Benflix: look for saved messages again when the app comes back to the front
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onForeground() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(POLL_MS)
                viewModel.poll()
            }
        }
    }
    val playing = currentDestination is Destination.Playback || currentDestination is Destination.PlaybackList
    // Notices redesign: nothing covers a movie. While something plays, a message is a small corner card,
    // and the Needs-you panel (with Got it) opens once playback stops.
    LaunchedEffect(playing, waiting) {
        if (!playing) return@LaunchedEffect
        waiting.forEach { m ->
            BenflixNotices.card(
                BenflixNotices.Card(
                    id = "msg-${m.id}",
                    title = m.header.ifBlank { "Message from Ben" },
                    line =
                        m.text
                            .lineSequence()
                            .firstOrNull()
                            .orEmpty()
                            .take(70) + " · opens after this",
                    whilePlaying = true,
                ),
            )
        }
    }
    val message = waiting.firstOrNull { !playing }
    if (!popupTurn("ben-message", BenflixPopups.MESSAGE, message != null)) return
    message ?: return
    val focus = remember(message.id) { FocusRequester() }
    val isTv = rememberIsTv()
    BasicDialog(onDismissRequest = { viewModel.done(message) }) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .widthIn(max = 560.dp)
                    .padding(if (isTv) 28.dp else 20.dp),
        ) {
            Text(
                text = message.header.uppercase(),
                color = BenflixRed,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.5.sp,
                fontSize = BenflixType.small,
            )
            Text(
                text = message.text,
                color = Color.White,
                fontSize = if (isTv) BenflixType.rowName else BenflixType.lead,
                lineHeight = if (isTv) 30.sp else 25.sp,
                maxLines = 10,
                overflow = TextOverflow.Ellipsis,
            )
            if (!message.live) {
                Text(
                    text = "Sent while you were away",
                    color = Color(0xFF9A9AA3),
                    fontSize = BenflixType.small,
                )
            }
            Button(
                onClick = { viewModel.done(message) },
                modifier = Modifier.padding(top = 6.dp).focusRequester(focus),
                scale = ButtonDefaults.scale(focusedScale = 1f),
            ) {
                Text("Got it")
            }
        }
    }
    LaunchedEffect(message.id) {
        delay(200)
        try {
            focus.requestFocus()
        } catch (_: IllegalStateException) {
        }
        // A live message closes by itself after a while, so a TV nobody is looking at doesn't keep it up forever
        if (message.live) {
            delay(LIVE_SHOW_MS)
            viewModel.done(message)
        }
    }
}

private const val LIVE_SHOW_MS = 60_000L

/** Benflix: at most one saved-message check this often when the app comes back to the front */
private const val FOREGROUND_GAP_MS = 60_000L

/** Benflix: how often an open Benflix looks for saved messages */
private const val POLL_MS = 75_000L
