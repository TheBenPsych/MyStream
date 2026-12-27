package com.github.damontecres.wholphin.ui.downloads

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.services.DownloadService
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.setup.JellyfinUserAndImage
import com.github.damontecres.wholphin.ui.setup.PinEntryDialog
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** Whose downloads to show when there's no internet */
data class OfflineProfile(
    val userId: UUID?,
    val kids: Boolean,
)

@HiltViewModel
class OfflineDownloadsViewModel
    @Inject
    constructor(
        val service: DownloadService,
        private val serverDao: JellyfinServerDao,
    ) : ViewModel() {
        private val _users = MutableStateFlow<List<JellyfinUser>>(emptyList())

        /** Profiles saved on this phone that have downloads */
        val users: StateFlow<List<JellyfinUser>> = _users

        init {
            viewModelScope.launch {
                try {
                    val withDownloads =
                        service.items.value
                            .mapNotNull { it.userId }
                            .toSet()
                    _users.value =
                        withContext(WholphinDispatchers.IO) {
                            serverDao
                                .getServers()
                                .flatMap { it.users }
                                .filter { it.id in withDownloads }
                                .distinctBy { it.id }
                        }
                } catch (ex: Exception) {
                    Timber.e(ex, "Could not load profiles for offline downloads")
                }
            }
        }
    }

/**
 * Benflix on phones: a Downloads button on the start screens, so saved movies and episodes can be watched
 * even when the server can't be reached (no internet, on a plane). You still pick your profile first,
 * and profiles with a PIN still ask for it. Kids only sees what was downloaded in Kids.
 */
@Composable
fun OfflineDownloadsButton(
    modifier: Modifier = Modifier,
    showWhenEmpty: Boolean = false,
) {
    if (rememberIsTv()) return
    // The "You're offline" screen has its own big Downloads button
    if (OfflineScreenState.showing.value > 0) return
    val viewModel: OfflineDownloadsViewModel = hiltViewModel()
    val all by viewModel.service.items.collectAsState()
    if (all.isEmpty() && !showWhenEmpty) return
    var open by remember { mutableStateOf(false) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .navigationBarsPadding()
                .padding(16.dp)
                .background(BenflixColors.Raised, BenflixShapes.Panel)
                .clickable { open = true }
                .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(text = stringResource(R.string.fa_download), fontFamily = FontAwesome, fontSize = 16.sp, color = Color.White)
        Text(
            text = stringResource(R.string.downloads_title),
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            color = Color.White,
        )
    }
    if (open) {
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            OfflineDownloads(viewModel, onClose = { open = false })
        }
    }
}

@Composable
private fun OfflineDownloads(
    viewModel: OfflineDownloadsViewModel,
    onClose: () -> Unit,
) {
    val users by viewModel.users.collectAsState()
    val all by viewModel.service.items.collectAsState()
    val hasKids = all.any { it.kids }
    var profile by remember { mutableStateOf<OfflineProfile?>(null) }
    var askPinFor by remember { mutableStateOf<JellyfinUser?>(null) }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(BenflixColors.PlainPage),
    ) {
        val chosen = profile
        if (chosen != null) {
            DownloadsPage(
                onClose = { profile = null },
                offlineProfile = chosen,
                modifier = Modifier.fillMaxSize(),
            )
            return@Box
        }
        BackHandler(onBack = onClose)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
        ) {
            Text(
                text = stringResource(R.string.downloads_whos_watching),
                fontSize = BenflixType.rowName,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 24.dp),
            )
            if (all.isEmpty()) {
                Text(
                    text = stringResource(R.string.downloads_none),
                    fontSize = BenflixType.body,
                    color = BenflixColors.Muted,
                    textAlign = TextAlign.Center,
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(users, key = { it.id }) { user ->
                    ProfileTile(user.id, user.name.orEmpty()) {
                        if (user.hasPin) askPinFor = user else profile = OfflineProfile(user.id, false)
                    }
                }
                if (hasKids) {
                    item("kids") {
                        ProfileTile(KIDS_ID, stringResource(R.string.kids_profile)) {
                            profile = OfflineProfile(null, true)
                        }
                    }
                }
            }
        }
    }
    askPinFor?.let { user ->
        PinEntryDialog(
            who = JellyfinUserAndImage(user, imageUrl = null, known = true),
            onDismissRequest = { askPinFor = null },
            pin = user.pin,
            // (a password needs Tower, and Tower is off here)
            otherWay = "Not now",
            onOtherWay = { askPinFor = null },
            onTextChange = {
                if (it == user.pin) {
                    askPinFor = null
                    profile = OfflineProfile(user.id, false)
                }
            },
        )
    }
}

@Composable
private fun ProfileTile(
    id: UUID,
    name: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .clickable(onClick = onClick)
                .padding(8.dp),
    ) {
        UserIconCardImage(id = id, name = name, imageUrl = null, modifier = Modifier.size(96.dp))
        Text(
            text = name,
            fontSize = BenflixType.body,
            color = Color.White,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

private val KIDS_ID = UUID(0L, 1L)

/** Counts how many "You're offline" screens are up, so the small floating Downloads button can hide */
object OfflineScreenState {
    val showing = mutableStateOf(0)
}

/** True when the error is just "can't reach the server" (no internet, server off, wrong address) */
fun isOfflineError(exception: Throwable?): Boolean {
    var e = exception
    while (e != null) {
        if (e is java.net.UnknownHostException ||
            e is java.net.ConnectException ||
            e is java.net.SocketTimeoutException ||
            e is java.net.NoRouteToHostException ||
            e.message?.contains("unreachable", ignoreCase = true) == true
        ) {
            return true
        }
        e = e.cause
    }
    return false
}

/**
 * Benflix: a clean "You're offline" screen instead of a red error, with the logo, a big Downloads button
 * (phones) and Try again. The technical details are tucked away behind "Details".
 */
@Composable
fun OfflineScreen(
    exception: Throwable?,
    modifier: Modifier = Modifier,
) {
    val isTv = rememberIsTv()
    val context = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        OfflineScreenState.showing.value++
        onDispose { OfflineScreenState.showing.value-- }
    }
    var openDownloads by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    // Benflix: Tower moved to a new address? Type it here instead of being stuck on Try again.
    var askAddress by remember { mutableStateOf(false) }
    var addressProblem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focus =
        remember {
            androidx.compose.ui.focus
                .FocusRequester()
        }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(BenflixColors.PlainPage),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
        ) {
            // Calm X5 (Ben 2026-12-02): the same calm empty page as Live TV, Books and Requests: a grey icon, two lines
            val calm = com.github.damontecres.wholphin.ui.theme.GlowfinTheme.calm
            if (calm) {
                Text(
                    text = stringResource(R.string.fa_wifi),
                    fontFamily = FontAwesome,
                    fontSize = 48.sp,
                    color = BenflixColors.Muted,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            } else {
                com.github.damontecres.wholphin.ui.nav.BenflixLogo(
                    modifier = Modifier.padding(bottom = 24.dp),
                )
                // New look: the soft little picture behind the wifi sign
                com.github.damontecres.wholphin.ui.components.SoftArtTile {
                    Text(
                        text = stringResource(R.string.fa_wifi),
                        fontFamily = FontAwesome,
                        fontSize = 44.sp,
                        color = BenflixColors.Text,
                    )
                }
            }
            Text(
                text = stringResource(R.string.offline_title),
                fontSize = BenflixType.pageTitle,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text =
                    if (calm && !isTv) {
                        "Glowfin can't reach Tower right now. What you saved still plays."
                    } else {
                        stringResource(if (isTv) R.string.offline_body_tv else R.string.offline_body)
                    },
                fontSize = BenflixType.body,
                color = if (calm) BenflixColors.Soft else BenflixColors.Muted,
                textAlign = TextAlign.Center,
            )
            if (!isTv) {
                OfflineButton(
                    icon = R.string.fa_download,
                    label = if (calm) "Watch my downloads" else stringResource(R.string.offline_go_to_downloads),
                    primary = true,
                    onClick = { openDownloads = true },
                    modifier = Modifier.padding(top = 12.dp).focusRequester(focus),
                )
            }
            OfflineButton(
                icon = R.string.fa_rotate_right,
                label = stringResource(R.string.offline_try_again),
                primary = isTv,
                onClick = { (context as? android.app.Activity)?.recreate() },
                modifier = if (isTv) Modifier.padding(top = 12.dp).focusRequester(focus) else Modifier,
            )
            OfflineButton(
                icon = R.string.fa_location_dot,
                label = "Change server address",
                primary = false,
                onClick = { askAddress = true },
            )
            addressProblem?.let {
                Text(
                    text = it,
                    fontSize = BenflixType.small,
                    color = BenflixColors.Problem,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = stringResource(if (showDetails) R.string.offline_hide_details else R.string.offline_details),
                fontSize = BenflixType.small,
                color = BenflixColors.Muted,
                modifier =
                    Modifier
                        .padding(top = 8.dp)
                        .clickable { showDetails = !showDetails }
                        .padding(8.dp),
            )
            if (showDetails) {
                Text(
                    text =
                        generateSequence(exception) { it.cause }
                            .mapNotNull { it.localizedMessage }
                            .distinct()
                            .joinToString("\n"),
                    fontSize = BenflixType.tag,
                    color = BenflixColors.Muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    if (askAddress) {
        com.github.damontecres.wholphin.ui.preferences.StringInputDialog(
            input =
                com.github.damontecres.wholphin.ui.preferences.StringInput(
                    title = "Tower's address (like 192.168.1.105:8096)",
                    value = "",
                    keyboardOptions =
                        androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        ),
                    onSubmit = {},
                ),
            onSave = { typed ->
                askAddress = false
                addressProblem = "Checking…"
                scope.launch {
                    val problem =
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.github.damontecres.wholphin.data.ServerMoved
                                .useAddress(context, typed)
                        }
                    addressProblem = problem
                    if (problem == null) (context as? android.app.Activity)?.recreate()
                }
            },
            onDismissRequest = { askAddress = false },
        )
    }
    if (openDownloads) {
        val viewModel: OfflineDownloadsViewModel = hiltViewModel()
        Dialog(
            onDismissRequest = { openDownloads = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            OfflineDownloads(viewModel, onClose = { openDownloads = false })
        }
    }
}

@Composable
private fun OfflineButton(
    icon: Int,
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    com.github.damontecres.wholphin.ui.theme.Button(
        onClick = onClick,
        shape =
            androidx.tv.material3.ButtonDefaults
                .shape(BenflixShapes.Small),
        border =
            com.github.damontecres.wholphin.ui.theme
                .glowfinButtonBorder(BenflixShapes.Small),
        colors =
            androidx.tv.material3.ButtonDefaults.colors(
                containerColor = if (primary) BENFLIX_RED else BenflixColors.Raised,
                contentColor = if (primary) Color(0xFF0B0C10) else Color.White,
                focusedContainerColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.FocusFill,
                focusedContentColor = com.github.damontecres.wholphin.ui.theme.BenflixColors.OnFocusFill,
            ),
        modifier = modifier.widthIn(min = 240.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = stringResource(icon), fontFamily = FontAwesome, fontSize = 16.sp)
            Text(text = label, fontSize = BenflixType.body, fontWeight = FontWeight.Medium)
        }
    }
}

// Benflix redesign: main buttons are white with dark words
private val BENFLIX_RED = Color(0xFFF2F2F4)
