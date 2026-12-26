package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.ServerNap
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.services.SetupNavigationManager
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.systemApi
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class ServerNapViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val setupNavigationManager: SetupNavigationManager,
    ) : ViewModel() {
        /** Seconds until the next check, for "Checking again in 15 seconds" */
        private val _countdown = MutableStateFlow(CHECK_EVERY_S)
        val countdown: StateFlow<Int> = _countdown

        /** Hidden for a while after "Watch my downloads" */
        private val _hiddenUntil = MutableStateFlow(0L)
        val hiddenUntil: StateFlow<Long> = _hiddenUntil

        private var job: Job? = null

        /** Benflix: "Watch my downloads" was picked during this nap, so stay where they are when it's back */
        @Volatile
        private var watchingDownloads = false

        /** Keeps checking while the server is down; when it's back, goes to Who's watching */
        fun watch() {
            if (job?.isActive == true) return
            watchingDownloads = false
            job =
                viewModelScope.launch {
                    while (isActive && ServerNap.down.value) {
                        for (s in CHECK_EVERY_S downTo 1) {
                            _countdown.value = s
                            delay(1_000)
                            if (!ServerNap.down.value) break
                        }
                        if (ServerNap.down.value) checkNow()
                    }
                    backToProfiles()
                }
        }

        suspend fun checkNow() {
            try {
                // Nobody signed in yet (the app opened on Who's watching): there is no address in use to ask, so look
                // for the saved server. Without this the nap never ended until the app was closed (full check 1A)
                if (serverRepository.currentServer == null) {
                    if (serverRepository.savedServerAwake() != null) ServerNap.awake()
                    return
                }
                // Benflix: first look for the server at every known address (home Wi-Fi, Tower's name, the
                // internet name), so a phone that just came home isn't stuck retrying the internet address
                serverRepository.reconnect()
                withContext(WholphinDispatchers.IO) { api.systemApi.getPublicSystemInfo() }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.v("Server still napping")
            }
        }

        fun tryNow() {
            viewModelScope.launch { checkNow() }
        }

        fun hideForAWhile() {
            _hiddenUntil.value = System.currentTimeMillis() + HIDE_MS
            watchingDownloads = true
        }

        private fun backToProfiles() {
            // Benflix: don't pull someone out of a downloaded video when the server wakes up
            if (watchingDownloads) {
                watchingDownloads = false
                return
            }
            val server = serverRepository.current.value?.server ?: return
            setupNavigationManager.navigateTo(SetupDestination.UserList(server))
        }

        companion object {
            const val CHECK_EVERY_S = 15
            private const val HIDE_MS = 10 * 60_000L
        }
    }

/**
 * Benflix: when the server can't be reached, a calm full-screen "taking a nap" message instead
 * of errors. It keeps checking, and when the server is back it goes to Who's watching.
 */
@Composable
fun ServerNapLayer(viewModel: ServerNapViewModel = hiltViewModel()) {
    val down by ServerNap.down.collectAsState()
    val hiddenUntil by viewModel.hiddenUntil.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(down) { if (down) viewModel.watch() }
    LaunchedEffect(hiddenUntil) {
        if (hiddenUntil > System.currentTimeMillis()) {
            delay(hiddenUntil - System.currentTimeMillis())
            tick++
        }
    }
    // tick changes when the "Watch my downloads" break is over, so this is checked again
    if (!down || (tick >= 0 && System.currentTimeMillis() < hiddenUntil)) return
    val countdown by viewModel.countdown.collectAsState()
    val isTv = rememberIsTv()
    val focus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(com.github.damontecres.wholphin.ui.theme.BenflixColors.Tray),
        ) {
            if (GlowfinTheme.calm) {
                CalmNap(
                    countdown = countdown,
                    isTv = isTv,
                    focus = focus,
                    onTryNow = viewModel::tryNow,
                    onDownloads = viewModel::hideForAWhile,
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.widthIn(max = 620.dp).padding(24.dp),
                ) {
                    com.github.damontecres.wholphin.ui.nav
                        .BenflixLogo(height = 44.dp)
                    Text(
                        "The server is taking a nap, or being worked on",
                        fontSize = BenflixType.rowName,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "Nothing is wrong with your ${napDevice(isTv)}. Glowfin will keep checking and bring you back as soon as it's up.",
                        fontSize = BenflixType.lead,
                        color = Color(0xFFD8D8F0),
                        textAlign = TextAlign.Center,
                    )
                    Text("Checking again in $countdown seconds…", fontSize = BenflixType.body, color = Color(0xFFA19D99))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Button(
                            onClick = viewModel::tryNow,
                            modifier = Modifier.focusRequester(focus),
                            scale = ButtonDefaults.scale(focusedScale = 1f),
                        ) {
                            Text("Try now")
                        }
                        if (!isTv) {
                            OutlinedButton(
                                onClick = viewModel::hideForAWhile,
                                scale = OutlinedButtonDefaults.scale(focusedScale = 1f),
                            ) { Text("Watch my downloads") }
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) {
            delay(200)
            focus.tryRequestFocus()
        }
    }
}

/**
 * Calm nap page (Ben approved S7, 2026-12-02): the same friendly words, the countdown also as a thin aqua line that
 * shrinks, "Try now" a plain white button and "Watch my downloads" dark grey, stacked on a phone so they're easy to tap.
 */
@Composable
private fun CalmNap(
    countdown: Int,
    isTv: Boolean,
    focus: FocusRequester,
    onTryNow: () -> Unit,
    onDownloads: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(max = 620.dp).padding(horizontal = 24.dp),
    ) {
        com.github.damontecres.wholphin.ui.components
            .BenflixWordLogo(height = if (isTv) 30.dp else 28.dp)
        Text(
            "The server is taking a nap, or being worked on",
            fontSize = if (isTv) 24.sp else 20.sp,
            lineHeight = if (isTv) 31.sp else 26.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 22.dp),
        )
        Text(
            "Nothing is wrong with your ${napDevice(isTv)}. Glowfin will keep checking and bring you back as soon as it's up.",
            fontSize = BenflixType.body,
            color = BenflixColors.Soft,
            textAlign = TextAlign.Center,
            lineHeight = BenflixType.body * 1.45f,
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            "Checking again in $countdown second${if (countdown == 1) "" else "s"}",
            fontSize = BenflixType.small,
            color = BenflixColors.Muted,
            modifier = Modifier.padding(top = 16.dp),
        )
        com.github.damontecres.wholphin.ui.setup.CalmDrainLine(
            left = countdown / ServerNapViewModel.CHECK_EVERY_S.toFloat(),
            modifier = Modifier.padding(top = 10.dp),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 22.dp),
        ) {
            com.github.damontecres.wholphin.ui.setup.CalmButton(
                "Try now",
                white = true,
                modifier = Modifier.widthIn(min = 220.dp).focusRequester(focus),
                onClick = onTryNow,
            )
            if (!isTv) {
                com.github.damontecres.wholphin.ui.setup.CalmButton(
                    "Watch my downloads",
                    modifier = Modifier.widthIn(min = 220.dp),
                    onClick = onDownloads,
                )
            }
        }
    }
}

/** DT8: the nap page names the device you're on: TV, tablet or phone */
@Composable
private fun napDevice(isTv: Boolean): String =
    when {
        isTv -> "TV"
        androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600 -> "tablet"
        else -> "phone"
    }
