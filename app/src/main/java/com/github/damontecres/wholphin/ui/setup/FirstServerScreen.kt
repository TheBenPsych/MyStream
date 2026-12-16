package com.github.damontecres.wholphin.ui.setup

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixWordLogo
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.LoadingState
import kotlinx.coroutines.delay

/*
 * Benflix redesign (approved 2026-11-07): on a brand-new device with no server yet, look for one on
 * the home Wi-Fi first and ask "Is this your server?". If none turns up, go straight to typing the
 * address, with the same keyboard as signing in.
 */

private enum class FirstServerStep { LOOKING, FOUND, TYPE }

@Composable
fun FirstServerScreen(
    state: SwitchServerState,
    viewModel: SwitchServerViewModel,
    modifier: Modifier = Modifier,
    /** Calm S8: opened from "Add a server" on the server list, so Back goes back to that list */
    onBack: (() -> Unit)? = null,
) {
    val isTv = rememberIsTv()
    var step by rememberSaveable { mutableStateOf(FirstServerStep.LOOKING) }
    var address by rememberSaveable { mutableStateOf("") }
    // Calm S6: the server it's connecting to, for the Connecting line
    var sentTo by rememberSaveable { mutableStateOf("") }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.discoverServers() else step = FirstServerStep.TYPE
        }
    LaunchedEffect(Unit) {
        viewModel.clearAddServerState()
        if (step != FirstServerStep.LOOKING) return@LaunchedEffect
        if (viewModel.hasPermission) {
            viewModel.discoverServers()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
        delay(LOOK_MS)
        if (step == FirstServerStep.LOOKING) step = FirstServerStep.TYPE
    }
    LaunchedEffect(state.discoveredServers.isNotEmpty()) {
        if (state.discoveredServers.isNotEmpty() && step == FirstServerStep.LOOKING) step = FirstServerStep.FOUND
    }
    val connecting = state.addServerState is LoadingState.Loading
    val error =
        (state.addServerState as? LoadingState.Error)?.let {
            "Couldn't reach that server. Check the address and try again."
        }
    BackHandler(enabled = connecting || onBack != null) {
        if (connecting) viewModel.cancelAddServer() else onBack?.invoke()
    }
    if (GlowfinTheme.calm) {
        CalmFirstServer(
            step = step,
            found = state.discoveredServers.take(MAX_FOUND),
            address = address,
            onAddress = {
                address = it
                viewModel.clearAddServerState()
            },
            connecting = connecting,
            error = error,
            isTv = isTv,
            connectingTo = sentTo,
            onPick = {
                sentTo = it
                viewModel.addServer(it, showToast = false)
            },
            onTypeInstead = {
                viewModel.clearAddServerState()
                step = FirstServerStep.TYPE
            },
            onSend = {
                if (address.isNotBlank() && !connecting) {
                    sentTo = address.trim()
                    viewModel.addServer(address.trim(), showToast = false)
                }
            },
            onCancel = viewModel::cancelAddServer,
            modifier = modifier,
        )
        return
    }
    Box(
        modifier
            .fillMaxSize()
            .background(BenflixColors.Tray),
    ) {
        NightSea(modifier = Modifier.fillMaxSize())
        BenflixWordLogo(
            height = if (isTv) 26.dp else 22.dp,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = if (isTv) BenflixSpace.tvOuterEdge else BenflixSpace.phoneEdge, top = if (isTv) 27.dp else 17.dp),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // Phones: the buttons stay above the keyboard instead of hiding behind it
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(top = if (isTv) 72.dp else 64.dp, bottom = 24.dp, start = 16.dp, end = 16.dp),
        ) {
            when (step) {
                FirstServerStep.LOOKING -> {
                    Question("Looking for your server…", "Checking your home Wi-Fi")
                }

                FirstServerStep.FOUND -> {
                    Question("Is this your server?", "We found it on your Wi-Fi")
                    val first = remember { FocusRequester() }
                    LaunchedEffect(Unit) { first.tryRequestFocus() }
                    state.discoveredServers.take(MAX_FOUND).forEachIndexed { i, server ->
                        SignInButton(
                            label = "Yes, ${server.name ?: server.url}",
                            white = true,
                            big = true,
                            enabled = !connecting,
                            modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                        ) { viewModel.addServer(server.url, showToast = false) }
                        Text(text = server.url, color = BenflixColors.Muted, fontSize = BenflixType.small)
                    }
                    SignInButton("No, type the address", enabled = !connecting) {
                        viewModel.clearAddServerState()
                        step = FirstServerStep.TYPE
                    }
                }

                FirstServerStep.TYPE -> {
                    Question("What's your server address?", "Like 192.168.1.105:8096 or myserver.duckdns.org")
                    Answer(
                        value = address,
                        onValue = {
                            address = it
                            viewModel.clearAddServerState()
                        },
                        password = false,
                        error = error,
                        isTv = isTv,
                        onDone = { if (address.isNotBlank() && !connecting) viewModel.addServer(address.trim(), showToast = false) },
                        fieldTag = "server_url_text",
                    )
                    SignInButton(
                        label = "Next",
                        white = true,
                        enabled = address.isNotBlank() && !connecting,
                        modifier = Modifier.padding(top = 6.dp),
                    ) { viewModel.addServer(address.trim(), showToast = false) }
                }
            }
            if (connecting) {
                Text(text = "Connecting…", color = BenflixColors.Soft, fontSize = BenflixType.body)
            }
            if (step == FirstServerStep.FOUND && error != null) {
                Text(text = error, color = BenflixColors.Soft, fontSize = BenflixType.small)
            }
        }
    }
}

/**
 * Calm Server setup (Ben approved S2-S6 + S9, 2026-12-02): a plain black page with the logo top left. Looking and
 * Connecting show a thin moving aqua line; the button the remote is on is white, the others dark grey; the address
 * box is a dark grey panel with an aqua cursor, with quick keys for whole pieces of an address above the TV keyboard.
 */
@Composable
private fun CalmFirstServer(
    step: FirstServerStep,
    found: List<JellyfinServer>,
    address: String,
    onAddress: (String) -> Unit,
    connecting: Boolean,
    error: String?,
    isTv: Boolean,
    connectingTo: String,
    onPick: (String) -> Unit,
    onTypeInstead: () -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(BenflixColors.PlainPage),
    ) {
        BenflixWordLogo(
            height = if (isTv) 22.dp else 20.dp,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = if (isTv) 40.dp else BenflixSpace.phoneEdge, top = if (isTv) 26.dp else 18.dp),
        )
        val top =
            when {
                connecting -> if (isTv) 150.dp else 200.dp
                step == FirstServerStep.LOOKING -> if (isTv) 190.dp else 220.dp
                step == FirstServerStep.FOUND -> if (isTv) 110.dp else 140.dp
                else -> if (isTv) 40.dp else 64.dp
            }
        Column(
            horizontalAlignment = if (isTv || step != FirstServerStep.TYPE || connecting) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(if (isTv) 6.dp else 10.dp),
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    // Phones: Next stays above the keyboard instead of hiding behind it
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(top = top, bottom = 20.dp, start = 16.dp, end = 16.dp)
                    .widthIn(max = if (isTv) 900.dp else 460.dp),
        ) {
            when {
                connecting -> {
                    // S6: a short Connecting screen with a way back to fix the address
                    Question("Connecting to your server…", hostOf(connectingTo))
                    CalmScanLine()
                    val cancel = remember { FocusRequester() }
                    LaunchedEffect(Unit) { cancel.tryRequestFocus() }
                    CalmButton("Cancel", big = true, modifier = Modifier.padding(top = 40.dp).focusRequester(cancel), onClick = onCancel)
                }

                step == FirstServerStep.LOOKING -> {
                    // S2: no night sea or glow, a thin aqua line moves while it looks
                    Question("Looking for your server…", "Checking your home Wi-Fi")
                    CalmScanLine()
                }

                step == FirstServerStep.FOUND -> {
                    // S3: the button the remote is on is white, the address small and grey under it
                    Question("Is this your server?", "We found it on your Wi-Fi")
                    val first = remember { FocusRequester() }
                    LaunchedEffect(Unit) { first.tryRequestFocus() }
                    found.forEachIndexed { i, server ->
                        CalmButton(
                            label = "Yes, ${server.name ?: server.url}",
                            big = true,
                            icon = BenflixIcon.SERVER,
                            modifier =
                                (
                                    if (i ==
                                        0
                                    ) {
                                        Modifier.focusRequester(first)
                                    } else {
                                        Modifier
                                    }
                                ).padding(top = if (i == 0) 16.dp else 8.dp),
                        ) { onPick(server.url) }
                        Text(text = server.url, color = BenflixColors.Muted, fontSize = BenflixType.small)
                    }
                    CalmButton("No, type the address", big = true, modifier = Modifier.padding(top = 14.dp), onClick = onTypeInstead)
                    if (error != null) {
                        Text(
                            text = error,
                            color = BenflixColors.Soft,
                            fontSize = BenflixType.small,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }

                isTv -> {
                    // S4 + S9: dark grey address panel, calm keys, quick keys for whole pieces of an address
                    Question("What's your server address?", "Like 192.168.1.105:8096 or myserver.duckdns.org")
                    Answer(
                        value = address,
                        onValue = onAddress,
                        password = false,
                        error = error,
                        isTv = true,
                        onDone = onSend,
                        fieldTag = "server_url_text",
                        quickKeys = QUICK_KEYS,
                    )
                    CalmButton(
                        label = "Next",
                        white = address.isNotBlank(),
                        enabled = address.isNotBlank(),
                        modifier = Modifier.padding(top = 10.dp),
                        onClick = onSend,
                    )
                }

                else -> {
                    // S5: the same calm look on a phone, a full-width Next above the phone's own keyboard
                    Text(
                        text = "What's your server address?",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Like 192.168.1.105:8096 or myserver.duckdns.org",
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.small,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Answer(
                        value = address,
                        onValue = onAddress,
                        password = false,
                        error = error,
                        isTv = false,
                        onDone = onSend,
                        fieldTag = "server_url_text",
                    )
                    CalmButton(
                        label = "Next",
                        white = address.isNotBlank(),
                        enabled = address.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        onClick = onSend,
                    )
                }
            }
        }
    }
}

/** "demo.jellyfin.org" from "https://demo.jellyfin.org/stable", for the Connecting line */
private fun hostOf(address: String): String =
    address
        .trim()
        .substringAfter("://")
        .substringBefore('/')
        .ifBlank { "Your server" }

/** S9 (Ben 2026-12-02): whole pieces of an address, one press each */
private val QUICK_KEYS = listOf("192.168.1.", ":8096", ".duckdns.org", "http://", "https://")

private const val LOOK_MS = 6000L
private const val MAX_FOUND = 3
