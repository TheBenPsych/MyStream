package com.github.damontecres.wholphin.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.damontecres.wholphin.data.model.JellyfinServer
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.ServerNap
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.BenflixIntroState
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingSpinner
import com.github.damontecres.wholphin.ui.main.Couch
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.theme.QuietLook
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
        Couch.sit(emptySet())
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
        Couch.sit(emptySet())
        addUser = null
        showAddUser = false
    }

    // Watching together: who else is on the couch. It waits here until Home opens, or until nobody signed in after all
    var together by remember { mutableStateOf(false) }

    fun trySwitchUser(
        user: JellyfinUser,
        kids: Boolean = false,
    ) {
        // Benflix redesign: after picking someone, Home's doors grow out of the logo once
        BenflixIntroState.doorsPending = true
        if (kids) Couch.sit(emptySet())
        scope.launch {
            // Kids is set by the view model, and only kept if the switch works
            val result = viewModel.trySwitchUser(user, kids)
            when (val r = result.await()) {
                is SwitchUserResult.Error -> {
                    BenflixNotices.pill(r.errorMessage)
                    if (r.showLogin) showAddUserDialog(user) else Couch.sit(emptySet())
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
                    BenflixNotices.pill("Error: $msg")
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
            Box(modifier.background(QuietLook.Night)) { LoadingSpinner() }
        }

        LoadingState.Success -> {
            val introRunning by BenflixIntroState.running.collectAsState()
            DisposableEffect(Unit) {
                onDispose {
                    BenflixIntroState.whoMark = null
                    BenflixIntroState.whoLogo = null
                }
            }
            val open: (JellyfinUser) -> Unit = { user ->
                if (user.accessToken == null || user.requireLogin) {
                    showAddUserDialog(user)
                } else if (user.hasPin) {
                    switchUserWithPin = user
                } else {
                    trySwitchUser(user)
                }
            }
            val grownUps = remember(state.users) { state.users.filterNot { it.user.isKids } }
            if (together) {
                WatchingTogether(
                    grownUps = grownUps,
                    currentUser = currentUser,
                    onFind = { people ->
                        // The first one with a saved sign-in is who's signed in; the others are filled in on Home
                        val first = people.firstOrNull { it.user.accessToken != null && !it.user.requireLogin } ?: people.first()
                        Couch.sit(people.map { it.user.id }.toSet() - first.user.id)
                        open(first.user)
                    },
                    onAlone = {
                        Couch.sit(emptySet())
                        together = false
                    },
                    modifier = modifier,
                )
            } else {
                val resources = LocalResources.current
                val message =
                    remember(resources, state.serverVersionSupported) {
                        resources.serverSupportedMessage(state.serverVersionSupported, state.serverVersion)
                    }
                WhosWatching(
                    users = state.users,
                    // Built-in Kids profile, using a saved grown-up sign-in on this TV. The parent PIN, bedtime and
                    // limit belong to the whole TV (see BenflixParentPin), not this sign-in
                    kidsUser =
                        grownUps
                            .takeIf { it.size == state.users.size }
                            ?.map { it.user }
                            ?.firstOrNull { it.accessToken != null && !it.requireLogin },
                    currentUser = currentUser,
                    introRunning = introRunning,
                    canWatchTogether = grownUps.size > 1,
                    actions =
                        WhoActions(
                            open = open,
                            openKids = { user -> trySwitchUser(user, kids = true) },
                            someoneNew = { showAddUserDialog(null) },
                            together = { together = true },
                            remove = viewModel::removeUser,
                            pickPicture = viewModel::pickPicture,
                        ),
                    modifier = modifier,
                ) {
                    SwitchErrorMessage(message)
                }
            }
        }
    }

    if (showAddUser) {
        LaunchedEffect(Unit) {
            viewModel.clearSwitchUserState()
            viewModel.resetAttempts()
        }
        SignInScreens(
            serverName = server.name ?: hostOf(server.url),
            knownName = addUser?.name,
            phone =
                PhoneSignIn(
                    allowed = state.quickConnectEnabled,
                    code = state.quickConnectStatus?.code,
                    problem = state.quickConnectError,
                    square = viewModel::phoneSquare,
                    yesIsEnough = state.letInPage != null,
                ),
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
                    changeServer =
                        if (addUser == null) {
                            {
                                viewModel.cancelQuickConnect()
                                hideAddUserDialog()
                                viewModel.setupNavigationManager.navigateTo(SetupDestination.ServerList)
                            }
                        } else {
                            null
                        },
                ),
        )
    }
    switchUserWithPin?.let { user ->
        PinEntryDialog(
            who = state.users.firstOrNull { it.user.id == user.id } ?: JellyfinUserAndImage(user, imageUrl = null, known = true),
            leavingKids = KidsMode.isActive,
            onStayInKids = {
                switchUserWithPin = null
                viewModel.stayInKids()
            },
            onDismissRequest = {
                Couch.sit(emptySet())
                switchUserWithPin = null
            },
            pin = user.pin,
            otherWay = "Forgot it? Use the password",
            otherWayNote = "Signing in with the password takes the PIN off.",
            onOtherWay = {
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

private val JellyfinUser.isKids: Boolean get() = name?.trim().equals("kids", ignoreCase = true)
