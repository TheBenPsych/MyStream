package com.github.damontecres.wholphin.ui.setup

import android.content.res.Resources
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.BenflixWordLogo
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingSpinner
import com.github.damontecres.wholphin.ui.dimAndBlur
import com.github.damontecres.wholphin.ui.rememberInt
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.util.LoadingState
import org.jellyfin.sdk.model.ServerVersion

@Composable
fun SwitchServerContent(
    modifier: Modifier = Modifier,
    viewModel: SwitchServerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(Unit) {
        viewModel.init()
    }

    when (val st = state.loading) {
        is LoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        LoadingState.Loading,
        LoadingState.Pending,
        -> {
            LoadingSpinner(modifier)
        }

        LoadingState.Success -> {
            // Benflix redesign: a brand-new device asks "Is this your server?" (or for the address) first
            if (state.servers.isEmpty()) {
                FirstServerScreen(state, viewModel, modifier)
            } else {
                SwitchServerContentInternal(state, viewModel, modifier)
            }
        }
    }
}

/**
 * Calm S8 (Ben approved 2026-12-02): "Pick a server" as a simple list instead of cards. Each row has the name and
 * the address in grey, "used last" in words, and the one the remote is on is white. "Add a server" opens the same
 * calm Looking / Is this your server? / address screens as a brand-new device. Hold OK on a server to remove it.
 */
@Composable
private fun SwitchServerContentInternal(
    state: SwitchServerState,
    viewModel: SwitchServerViewModel,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val isTv = rememberIsTv()
    val focusRequesters =
        remember(state.servers.size) { List(state.servers.size + 1) { FocusRequester() } }
    var showAddServer by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf<JellyfinServer?>(null) }
    var focusedIndex by rememberInt(0)
    if (showAddServer) {
        FirstServerScreen(
            state = state,
            viewModel = viewModel,
            modifier = modifier,
            onBack = {
                viewModel.clearAddServerState()
                showAddServer = false
            },
        )
        return
    }
    val usedLast =
        remember(state.servers) {
            state.servers
                .filter { it.server.lastUsed != null }
                .maxByOrNull { it.server.lastUsed!! }
                ?.server
                ?.id
        }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(BenflixColors.Tray)
                .dimAndBlur(showDeleteDialog != null),
    ) {
        BenflixWordLogo(
            height = if (isTv) 22.dp else 20.dp,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = if (isTv) 40.dp else BenflixSpace.phoneEdge, top = if (isTv) 26.dp else 18.dp),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(top = if (isTv) 66.dp else 72.dp, bottom = 90.dp, start = 16.dp, end = 16.dp),
        ) {
            Text(
                text = "Pick a server",
                color = BenflixColors.Text,
                fontSize = if (isTv) 28.sp else 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 20.dp),
            )
            LaunchedEffect(state.loading) {
                if (state.loading == LoadingState.Success) focusRequesters.firstOrNull()?.tryRequestFocus()
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth(),
            ) {
                state.servers.forEachIndexed { index, server ->
                    val words =
                        listOfNotNull(
                            server.server.url,
                            when (server.status) {
                                ServerConnectionStatus.Pending -> "checking"
                                is ServerConnectionStatus.Error -> "can't reach it right now"
                                is ServerConnectionStatus.Success -> null
                            },
                            "used last".takeIf { server.server.id == usedLast },
                        ).joinToString(" · ")
                    ServerRow(
                        name = server.server.name?.ifBlank { null } ?: server.server.url,
                        line = words,
                        icon = BenflixIcon.SERVER,
                        onClick = {
                            when (server.status) {
                                is ServerConnectionStatus.Success -> viewModel.switchServer(server.server)
                                ServerConnectionStatus.Pending -> Unit
                                is ServerConnectionStatus.Error -> viewModel.testServer(server.server)
                            }
                        },
                        onLongClick = { showDeleteDialog = server.server },
                        modifier =
                            Modifier
                                .onFocusChanged { if (it.isFocused) focusedIndex = index }
                                .focusRequester(focusRequesters[index]),
                    )
                }
                ServerRow(
                    name = "Add a server",
                    line = null,
                    icon = BenflixIcon.PLUS,
                    onClick = { showAddServer = true },
                    onLongClick = null,
                    modifier =
                        Modifier
                            .onFocusChanged { if (it.isFocused) focusedIndex = -1 }
                            .focusRequester(focusRequesters.last()),
                )
            }
            Text(
                text = if (isTv) "Hold OK on a server to remove it" else "Press and hold a server to remove it",
                color = BenflixColors.Muted,
                fontSize = BenflixType.small,
                modifier = Modifier.padding(top = 24.dp),
            )
        }

        val errorMessage =
            remember(resources, focusedIndex, state.servers) {
                val server = state.servers.getOrNull(focusedIndex)
                serverErrorMessage(server, resources)
            }
        AnimatedContent(
            targetState = errorMessage,
            transitionSpec = {
                slideInVertically { it / 2 } togetherWith slideOutVertically { it }
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
        ) { message ->
            SwitchErrorMessage(message ?: "")
        }

        // Delete server dialog
        showDeleteDialog?.let { server ->
            DialogPopup(
                showDialog = true,
                title = server.name ?: server.url,
                dialogItems =
                    listOf(
                        DialogItem(
                            stringResource(R.string.switch_servers),
                            R.string.fa_arrow_left_arrow_right,
                        ) {
                            viewModel.switchServer(server)
                            showDeleteDialog = null
                        },
                        DialogItem(
                            stringResource(R.string.delete),
                            BenflixIcon.TRASH.vector,
                            Color.Red.copy(alpha = .8f),
                        ) {
                            viewModel.removeServer(server)
                            showDeleteDialog = null
                        },
                    ),
                onDismissRequest = { showDeleteDialog = null },
                dismissOnClick = true,
                waitToLoad = true,
                properties = DialogProperties(),
                elevation = 5.dp,
            )
        }
    }
}

/** One row of the server list: a white row when the remote is on it, soft grey words otherwise */
@Composable
private fun ServerRow(
    name: String,
    line: String?,
    icon: BenflixIcon,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    var lit by remember { mutableStateOf(false) }
    val shape = BenflixShapes.Card
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = ROW_WORDS,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
                pressedContainerColor = BenflixColors.Soft,
                pressedContentColor = Color.Black,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .fillMaxWidth()
                .height(64.dp)
                .onFocusChanged { lit = it.isFocused },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
        ) {
            BenflixIconImage(icon, color = if (lit) ROW_ICON_LIT else BenflixColors.Soft, size = 24.dp)
            Column {
                Text(text = name, fontSize = BenflixType.lead, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line != null) {
                    Text(
                        text = line,
                        color = if (lit) ROW_ICON_LIT else BenflixColors.Muted,
                        fontSize = BenflixType.tag,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val ROW_WORDS = Color(0xFFD8DADD)
private val ROW_ICON_LIT = Color(0xFF444444)

fun serverErrorMessage(
    server: ServerState?,
    resources: Resources,
): String? =
    if (server == null || server.status == ServerConnectionStatus.Pending) {
        null
    } else if (server.status is ServerConnectionStatus.Success) {
        resources.serverSupportedMessage(
            server.versionSupported,
            server.status.systemInfo.version
                ?.let { ServerVersion.fromString(it) },
        )
    } else if (server.status is ServerConnectionStatus.Error) {
        server.status.message
    } else {
        resources.serverSupportedMessage(
            server.versionSupported,
            null,
        )
    }

@Composable
fun BoxScope.SwitchErrorMessage(message: String?) {
    message?.let {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp, end = 32.dp, bottom = 32.dp)
                    .align(Alignment.BottomCenter),
        )
    }
}
