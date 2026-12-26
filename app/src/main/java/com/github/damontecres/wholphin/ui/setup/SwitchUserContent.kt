package com.github.damontecres.wholphin.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.ServerNap
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.BenflixIntroState
import com.github.damontecres.wholphin.ui.components.BenflixWordLogo
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingSpinner
import com.github.damontecres.wholphin.ui.dimAndBlur
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

@Composable
fun SwitchUserContent(
    server: JellyfinServer,
    modifier: Modifier = Modifier,
    viewModel: SwitchUserViewModel =
        hiltViewModel<SwitchUserViewModel, SwitchUserViewModel.Factory>(
            creationCallback = { it.create(server) },
        ),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        viewModel.init()
        // The server was napping while this page loaded: load it again once it's back (full check 1A)
        ServerNap.down
            .drop(1)
            .filter { !it }
            .collect { viewModel.init() }
    }

    val state by viewModel.state.collectAsState()

    val currentUser by viewModel.serverRepository.currentUserFlow.collectAsState(null)
    var showAddUser by remember { mutableStateOf(false) }
    var addUser by remember(server) { mutableStateOf<JellyfinUser?>(null) }

    fun showAddUserDialog(user: JellyfinUser?) {
        addUser = user
        showAddUser = true
    }

    fun hideAddUserDialog() {
        addUser = null
        showAddUser = false
    }

    fun trySwitchUser(
        user: JellyfinUser,
        kids: Boolean = false,
    ) {
        // Benflix redesign: after picking someone, Home's doors grow out of the logo once
        BenflixIntroState.doorsPending = true
        scope.launch {
            // Kids is set by the view model, and only kept if the switch works
            val result = viewModel.trySwitchUser(user, kids)
            when (val r = result.await()) {
                is SwitchUserResult.Error -> {
                    com.github.damontecres.wholphin.ui.components.BenflixNotices
                        .pill(r.errorMessage)
                    if (r.showLogin) {
                        showAddUserDialog(user)
                    }
                }

                SwitchUserResult.Success -> {
                    // no-op, view model will navigate
                }
            }
        }
    }

    LaunchedEffect(state.switchUserState) {
        if (!showAddUser) {
            when (val s = state.switchUserState) {
                is LoadingState.Error -> {
                    val msg = s.message ?: s.exception?.localizedMessage
                    com.github.damontecres.wholphin.ui.components.BenflixNotices
                        .pill("Error: $msg")
                }

                else -> {}
            }
        }
    }
    var switchUserWithPin by remember { mutableStateOf<JellyfinUser?>(null) }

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
            // Benflix redesign 2 (su-family, 2026-11-10): the grown-ups are big round pictures in one row, and Kids, Big kids
            // and Guest sit a little smaller at the end with the names lined up. No fun facts.
            val introRunning by BenflixIntroState.running.collectAsState()
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose {
                    BenflixIntroState.whoMark = null
                    BenflixIntroState.whoLogo = null
                }
            }
            val isTvLayout = rememberIsTv()
            // Calm redesign batch 3 (L1, L2): plain black, no night sea; phones get two big circles per row
            val calm = com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm
            val phoneGrid = calm && !isTvLayout
            // Glass theme (Ben 2026-12-12, D4): the deep-sea glass colour shows behind the profiles
            val glassWash =
                com.github.damontecres.wholphin.ui.theme
                    .rememberGlassWashOn()
            Box(
                modifier =
                    modifier
                        .then(if (glassWash) Modifier else Modifier.background(BenflixColors.Tray))
                        .dimAndBlur(showAddUser || switchUserWithPin != null),
            ) {
                // Ben 2026-11-18: the still "night sea" sits behind the profiles (drawn, nothing to load)
                if (!calm) NightSea(modifier = Modifier.fillMaxSize())
                // Light Trails (Ben 2026-12-23): the logo's lines, uncovered from left to right
                val light = rememberWhoLight(waiting = introRunning)
                if (calm) WhoLight(light, wide = isTvLayout || LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp })
                // The logo stands over the question. The intro's logo glides into this spot, so it stays hidden
                // until it lands
                BenflixWordLogo(
                    height = if (isTvLayout) 26.dp else 22.dp,
                    markModifier =
                        Modifier.onGloballyPositioned { BenflixIntroState.whoMark = it.boundsInWindow() },
                    modifier =
                        Modifier
                            .align(if (calm) Alignment.TopCenter else Alignment.TopStart)
                            .padding(
                                start =
                                    if (calm) {
                                        0.dp
                                    } else if (isTvLayout) {
                                        40.dp
                                    } else {
                                        16.dp
                                    },
                                top = if (isTvLayout) 40.dp else 17.dp,
                            ).onGloballyPositioned { BenflixIntroState.whoLogo = it.boundsInWindow() }
                            .graphicsLayer { alpha = if (introRunning) 0f else 1f },
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .then(if (calm) Modifier.withTheLight(light) else Modifier)
                            .then(
                                if (phoneGrid) {
                                    Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(top = 72.dp, bottom = 32.dp)
                                } else {
                                    Modifier
                                },
                            ).padding(horizontal = 16.dp, vertical = if (isTvLayout) 40.dp else 32.dp),
                ) {
                    if (!phoneGrid) {
                        androidx.compose.foundation.layout
                            .Spacer(Modifier.weight(1f))
                    }
                    Text(
                        text = stringResource(R.string.select_user),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = if (calm) FontWeight.SemiBold else FontWeight.ExtraBold,
                        color = BenflixColors.Text,
                        textAlign = TextAlign.Center,
                    )
                    androidx.compose.foundation.layout
                        .Spacer(Modifier.height(if (phoneGrid) 44.dp else 36.dp))
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalProfileTileSize provides
                            if (isTvLayout) {
                                132.dp
                            } else if (phoneGrid) {
                                110.dp
                            } else {
                                92.dp
                            },
                    ) {
                        UserList(
                            users = state.users,
                            currentUser = currentUser,
                            onSwitchUser = { user ->
                                if (user.accessToken == null || user.requireLogin) {
                                    showAddUserDialog(user)
                                } else if (user.hasPin) {
                                    switchUserWithPin = user
                                } else {
                                    trySwitchUser(user)
                                }
                            },
                            onAddUser = {
                                showAddUserDialog(null)
                            },
                            // Built-in Kids profile, using a saved grown-up sign-in on this TV. The parent PIN,
                            // bedtime and limit belong to the whole TV (see BenflixParentPin), not this sign-in
                            kidsUser =
                                state.users
                                    .map { it.user }
                                    .takeIf { users -> users.none { it.name?.trim().equals("kids", ignoreCase = true) } }
                                    ?.firstOrNull { it.accessToken != null && !it.requireLogin },
                            onKids = { user -> trySwitchUser(user, kids = true) },
                            onRemoveUser = { user ->
                                viewModel.removeUser(user)
                            },
                            onPickPicture = { user, index -> viewModel.pickPicture(user, index) },
                            onSwitchServer = {
                                viewModel.setupNavigationManager.navigateTo(
                                    SetupDestination.ServerList,
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (!phoneGrid) {
                        androidx.compose.foundation.layout
                            .Spacer(Modifier.weight(1.3f))
                    }
                }
                val resources = LocalResources.current
                val message =
                    remember(resources, state.serverVersionSupported) {
                        resources.serverSupportedMessage(
                            state.serverVersionSupported,
                            state.serverVersion,
                        )
                    }
                SwitchErrorMessage(message)
            }
        }
    }

    if (showAddUser) {
        LaunchedEffect(Unit) {
            viewModel.clearSwitchUserState()
            viewModel.resetAttempts()
        }
        // Benflix redesign: one question per screen with the keyboard underneath (replaces the old pop-up)
        SignInScreens(
            serverName = server.name ?: server.url,
            serverUrl = server.url,
            knownName = addUser?.name,
            phoneAllowed = state.quickConnectEnabled,
            phoneCode = state.quickConnectStatus?.code,
            phoneProblem = state.quickConnectError,
            error = state.switchUserState as? LoadingState.Error,
            attempts = state.loginAttempts,
            actions =
                SignInActions(
                    login = { name, password -> viewModel.login(server, addUser, name, password) },
                    startPhone = { viewModel.initiateQuickConnect(server, addUser) },
                    stopPhone = { viewModel.cancelQuickConnect() },
                    clearError = { viewModel.clearSwitchUserState() },
                    openDebug = { viewModel.navigationManager.navigateTo(Destination.Debug) },
                    close = {
                        viewModel.cancelQuickConnect()
                        hideAddUserDialog()
                    },
                ),
        )
    }
    switchUserWithPin?.let { user ->
        PinEntryDialog(
            who = state.users.firstOrNull { it.user.id == user.id },
            leavingKids = com.github.damontecres.wholphin.services.KidsMode.isActive,
            onStayInKids = {
                switchUserWithPin = null
                viewModel.stayInKids()
            },
            heading =
                if (com.github.damontecres.wholphin.services.KidsMode.isActive) {
                    "Leaving ${com.github.damontecres.wholphin.services.KidsMode.displayName} for ${user.name ?: "a grown-up"}"
                } else {
                    null
                },
            onDismissRequest = { switchUserWithPin = null },
            pin = user.pin,
            onClickServerAuth = {
                showAddUserDialog(user)
                switchUserWithPin = null
            },
            onTextChange = {
                if (it == user.pin) {
                    trySwitchUser(user)
                }
            },
        )
    }
}
