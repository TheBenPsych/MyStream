package com.github.damontecres.wholphin.ui.setup

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.ui.components.QrCode
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.QuietLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.LoadingState
import kotlinx.coroutines.delay

/*
 * A brand-new device with no server yet (Ben 2026-12-27). It looks on the home Wi-Fi first. One server there: it goes in
 * by itself. None: a TV shows a square to type the address on a phone, or its own letters; a phone asks right away.
 */

private enum class FirstServerStep { LOOKING, FOUND, NOT_HERE, TYPE }

@Composable
fun FirstServerScreen(
    state: SwitchServerState,
    viewModel: SwitchServerViewModel,
    modifier: Modifier = Modifier,
    /** Opened from "Add a server" on the server list, so Back goes back to that list */
    onBack: (() -> Unit)? = null,
) {
    val isTv = rememberIsTv()
    var step by rememberSaveable { mutableStateOf(FirstServerStep.LOOKING) }
    // Counts up with every look at the Wi-Fi ("Look again")
    var look by rememberSaveable { mutableStateOf(0) }
    var address by rememberSaveable { mutableStateOf("") }
    // The server it's connecting to, for the Connecting page
    var sentTo by rememberSaveable { mutableStateOf("") }
    val notFound = if (isTv) FirstServerStep.NOT_HERE else FirstServerStep.TYPE
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) viewModel.discoverServers() else step = notFound
        }
    LaunchedEffect(look) {
        viewModel.clearAddServerState()
        if (step != FirstServerStep.LOOKING) return@LaunchedEffect
        if (viewModel.hasPermission) {
            viewModel.discoverServers()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
        delay(LOOK_MS)
        if (step == FirstServerStep.LOOKING) step = notFound
    }
    val found = state.discoveredServers.take(MAX_FOUND)
    LaunchedEffect(found.isNotEmpty(), step) {
        if (found.isNotEmpty() && step == FirstServerStep.LOOKING) step = FirstServerStep.FOUND
    }
    val connecting = state.addServerState is LoadingState.Loading
    val failed = state.addServerState is LoadingState.Error
    val connect: (String) -> Unit = {
        val to = it.trim()
        if (to.isNotEmpty() && !connecting) {
            sentTo = to
            viewModel.addServer(to, showToast = false)
        }
    }
    val goTo: (FirstServerStep) -> Unit = {
        viewModel.clearAddServerState()
        step = it
    }
    val typing = step == FirstServerStep.TYPE
    BackHandler(enabled = connecting || onBack != null || (typing && isTv)) {
        when {
            connecting -> viewModel.cancelAddServer()
            typing && isTv -> goTo(FirstServerStep.NOT_HERE)
            else -> onBack?.invoke()
        }
    }
    QuietPage(QuietLook.Night, modifier, lines = !(typing || step == FirstServerStep.NOT_HERE) || connecting) {
        when {
            connecting -> {
                MiddleWords("Going in", "Connecting to ${hostOf(sentTo)}.", scanning = true) { first ->
                    QuietButton("Cancel", first, onClick = viewModel::cancelAddServer)
                }
            }

            step == FirstServerStep.LOOKING -> {
                MiddleWords("Looking for your server", "Checking this Wi-Fi.", scanning = true)
            }

            step == FirstServerStep.FOUND -> {
                // From the server list a server is being added on purpose, so nothing goes in by itself there
                FoundServer(
                    found = found,
                    failed = failed,
                    byItself = onBack == null,
                    onGoIn = { connect(it.url) },
                    onOther = { goTo(notFound) },
                )
            }

            step == FirstServerStep.NOT_HERE -> {
                NotOnThisWifi(
                    failed = failed,
                    onAddress = connect,
                    onType = { goTo(FirstServerStep.TYPE) },
                    onLookAgain = {
                        goTo(FirstServerStep.LOOKING)
                        look++
                    },
                )
            }

            else -> {
                TypeAddress(
                    isTv = isTv,
                    address = address,
                    onAddress = {
                        address = it
                        if (failed) viewModel.clearAddServerState()
                    },
                    failed = failed,
                    onGoIn = { connect(address) },
                )
            }
        }
    }
}

/** A sentence, a line and buttons in the middle of the page at the left (a phone: under the logo, buttons at the bottom) */
@Composable
internal fun BoxScope.MiddleWords(
    headline: String,
    line: String,
    scanning: Boolean = false,
    buttons: (@Composable (first: Modifier) -> Unit)? = null,
) {
    val isTv = rememberIsTv()
    val first = remember { FocusRequester() }
    LaunchedEffect(headline) { if (buttons != null && isTv) first.requestFocusWhenReady() }
    if (isTv) {
        Column(Modifier.padding(start = QUIET_SIDE, top = 176.dp)) {
            QuietHeadline(headline)
            QuietLine(line, Modifier.padding(top = 12.dp).widthIn(max = 700.dp))
            if (scanning) CalmScanLine(Modifier.padding(top = 22.dp))
            if (buttons != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 32.dp)) {
                    buttons(Modifier.focusRequester(first))
                }
            }
        }
    } else {
        Column(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .quietPhoneColumn()
                    .padding(top = 90.dp),
        ) {
            QuietHeadline(headline)
            QuietLine(line, Modifier.padding(top = 10.dp))
            if (scanning) CalmScanLine(Modifier.padding(top = 22.dp))
            if (buttons != null) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 36.dp)) {
                    buttons(Modifier)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.FoundServer(
    found: List<JellyfinServer>,
    failed: Boolean,
    byItself: Boolean,
    onGoIn: (JellyfinServer) -> Unit,
    onOther: () -> Unit,
) {
    // Several servers: you say which. One: it goes in after a moment, unless that was tried and didn't work.
    val only = found.singleOrNull()
    val going = only != null && byItself && !failed
    LaunchedEffect(only?.id, going) {
        if (!going || only == null) return@LaunchedEffect
        delay(GO_IN_MS)
        onGoIn(only)
    }
    MiddleWords(
        headline = if (found.size > 1) "Which one is yours?" else "Found your server",
        line =
            when {
                failed -> "It didn't answer. It may still be starting, so try again in a minute."
                only == null -> "These are on this Wi-Fi."
                going -> "It's called ${only.words}, and it's on this Wi-Fi. Going in now."
                else -> "It's called ${only.words}, and it's on this Wi-Fi."
            },
    ) { first ->
        found.forEachIndexed { i, server ->
            QuietButton(
                label = if (only != null) "Go in" else server.words,
                modifier = if (i == 0) first else Modifier,
                main = i == 0,
            ) { onGoIn(server) }
        }
        QuietButton("Use a different one", onClick = onOther)
    }
}

private val JellyfinServer.words: String get() = name?.ifBlank { null } ?: hostOf(url)

/** A TV with no server on its Wi-Fi: type the address on a phone, or here */
@Composable
private fun NotOnThisWifi(
    failed: Boolean,
    onAddress: (String) -> Unit,
    onType: () -> Unit,
    onLookAgain: () -> Unit,
) {
    val phonePage = rememberAddressFromPhone(onAddress)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    Row(horizontalArrangement = Arrangement.spacedBy(52.dp), modifier = Modifier.padding(start = QUIET_SIDE, top = 112.dp)) {
        if (phonePage != null) QuietQr(phonePage, 270.dp)
        Column(Modifier.widthIn(max = 540.dp)) {
            QuietHeadline(if (failed) "That one didn't answer" else "Your server isn't\non this Wi-Fi")
            QuietLine(
                text =
                    when {
                        failed -> "Check the address and try again."
                        phonePage != null -> "Point your phone's camera at the square and type the address there. This TV does the rest."
                        else -> "Type its address here. It's the one you open Glowfin with when you're not at home."
                    },
                modifier = Modifier.padding(top = 14.dp).widthIn(max = 500.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 32.dp)) {
                QuietButton("Type it here", Modifier.focusRequester(first), onClick = onType)
                QuietButton("Look again", onClick = onLookAgain)
            }
        }
    }
}

/** A square for a phone's camera, on white so every camera reads it */
@Composable
internal fun QuietQr(
    text: String,
    size: Dp,
) {
    Box(Modifier.background(QuietLook.Words, BenflixShapes.Panel).padding(16.dp)) {
        QrCode(text = text, modifier = Modifier.size(size - 32.dp))
    }
}

@Composable
private fun BoxScope.TypeAddress(
    isTv: Boolean,
    address: String,
    onAddress: (String) -> Unit,
    failed: Boolean,
    onGoIn: () -> Unit,
) {
    val question = "What's the address?"
    val line = if (failed) "That one didn't answer. Check it and try again." else "The one you open Glowfin with when you're not at home."
    if (isTv) {
        TypePage(
            kind = TypeKind.ADDRESS,
            question = question,
            line = line,
            value = address,
            onValue = onAddress,
            hidden = false,
            buttons = { QuietButton("Go in", enabled = address.isNotBlank(), onClick = onGoIn) },
        )
        return
    }
    Column(
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                // The button stays above the keyboard instead of hiding behind it
                .imePadding()
                .quietPhoneColumn(),
    ) {
        QuietHeadline(question)
        QuietLine(line, Modifier.padding(top = 8.dp, bottom = 24.dp))
        QuietField(
            label = "Like myserver.duckdns.org",
            value = address,
            onValue = onAddress,
            kind = TypeKind.ADDRESS,
            focusFirst = true,
            onDone = onGoIn,
            tag = "server_url_text",
        )
        QuietButton(
            label = "Go in",
            main = true,
            enabled = address.isNotBlank(),
            modifier = Modifier.padding(top = 18.dp),
            onClick = onGoIn,
        )
    }
}

/** "demo.jellyfin.org" from "https://demo.jellyfin.org/stable" */
internal fun hostOf(address: String): String =
    address
        .trim()
        .substringAfter("://")
        .substringBefore('/')
        .ifBlank { "your server" }

private const val LOOK_MS = 6000L

/** Long enough to read the name and press Use a different one */
private const val GO_IN_MS = 3500L
private const val MAX_FOUND = 3
