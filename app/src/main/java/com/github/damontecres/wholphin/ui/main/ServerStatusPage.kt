package com.github.damontecres.wholphin.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.TowerSetupCheck
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.discover.MusicFiles
import com.github.damontecres.wholphin.ui.preferences.StringInput
import com.github.damontecres.wholphin.ui.preferences.StringInputDialog
import com.github.damontecres.wholphin.ui.setup.AvatarChoices
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.PhonePullToRefresh
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.PlaystateCommand
import timber.log.Timber
import javax.inject.Inject

/** Benflix: green, gold or red for the traffic lights */
internal enum class Light { GOOD, WARN, BAD, UNKNOWN }

@HiltViewModel
class ServerStatusViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        val serverRepository: ServerRepository,
        val data: ServerDashboardData,
        private val actions: BenflixServerActions,
        private val setupCheck: com.github.damontecres.wholphin.services.TowerSetupCheck,
        val navigationManager: com.github.damontecres.wholphin.services.NavigationManager,
    ) : ViewModel() {
        /** Redesign 2: Tower needs the setup command (null = up to date, or Tower couldn't be asked) */
        val setupNeed = setupCheck.need

        fun checkSetup(fresh: Boolean = false) {
            viewModelScope.launch(WholphinDispatchers.IO) { setupCheck.check(fresh) }
        }

        /** A short result to show in a pop-up (title to text) */
        private val _notice = MutableStateFlow<Pair<String, String>?>(null)
        val notice: StateFlow<Pair<String, String>?> = _notice

        private val _chores = MutableStateFlow<List<ServerChore>?>(null)
        val chores: StateFlow<List<ServerChore>?> = _chores

        private val _libraries = MutableStateFlow<List<BaseItemDto>?>(null)
        val libraries: StateFlow<List<BaseItemDto>?> = _libraries

        private var choreWatch: Job? = null

        fun clearNotice() {
            _notice.value = null
        }

        fun pause(w: WatchingNow) =
            act("Couldn't pause ${w.who}") {
                if (w.paused) actions.resume(w.sessionId) else actions.pause(w.sessionId)
                data.refreshWatchingSoon()
            }

        fun message(
            w: WatchingNow,
            text: String,
        ) {
            if (text.isBlank()) return
            act("Couldn't send the message") {
                actions.message(w.sessionId, text.trim())
                _notice.value = "Message sent" to "It popped up on ${w.who}'s ${w.device.ifBlank { "screen" }}."
            }
        }

        /** Opens the Tools section: the libraries (for Scan) and the chores */
        fun loadTools() {
            act(null) { if (_libraries.value == null) _libraries.value = actions.libraries() }
            refreshChores()
        }

        fun scan(library: BaseItemDto?) =
            act("Couldn't start the scan") {
                actions.scan(library?.id)
                _notice.value =
                    "Scanning" to
                    "Jellyfin is looking for new files in ${library?.name ?: "every library"}. " +
                    "New things show up on Home when it's done. You can watch it in Every job on Tower."
                delay(1_000)
                refreshChores()
            }

        fun runChore(chore: ServerChore) =
            act("Couldn't start ${chore.name}") {
                actions.runChore(chore.id)
                delay(1_000)
                refreshChores()
            }

        /** Reads the chores, and keeps reading them every few seconds while one is running */
        private fun refreshChores() {
            choreWatch?.cancel()
            choreWatch =
                viewModelScope.launch(WholphinDispatchers.IO) {
                    repeat(CHORE_CHECKS) {
                        val list = safeCall { actions.chores() } ?: return@launch
                        _chores.value = list
                        if (list.none { it.running }) return@launch
                        delay(3_000)
                    }
                }
        }

        /** When a planned restart will happen (millis), or null */
        val plannedRestart: StateFlow<Long?> = actions.plannedRestart

        /**
         * Warns every screen first, then restarts Jellyfin after [minutes] (0 = now).
         * The wait happens app-wide, so leaving this page doesn't call the restart off.
         */
        fun restart(minutes: Int) =
            act("Couldn't restart Jellyfin") {
                if (minutes > 0) {
                    actions.messageEveryone(
                        "Glowfin is restarting in $minutes minute" + (if (minutes == 1) "" else "s") +
                            ". It'll be back a minute later.",
                    )
                    actions.planRestart(minutes) { problem ->
                        if (problem != null) _notice.value = "Couldn't restart Jellyfin" to problem
                    }
                    _notice.value =
                        "Restart planned" to
                        "Everyone was warned. Jellyfin restarts in $minutes minute" +
                        (if (minutes == 1) "" else "s") +
                        ", even if you leave this page. Just keep Glowfin open on this device until then. " +
                        "You can call it off under Tower, Restart."
                    return@act
                }
                actions.restartJellyfin()
                _notice.value = "Restarting" to "Jellyfin is restarting. It usually takes about a minute to come back."
            }

        fun cancelRestart() =
            act("Couldn't call off the restart") {
                if (actions.cancelPlannedRestart()) {
                    _notice.value = "Restart called off" to "Jellyfin won't restart. Everyone was told."
                }
            }

        private fun act(
            failTitle: String?,
            block: suspend () -> Unit,
        ) {
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    block()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Server page action failed")
                    if (failTitle != null) {
                        _notice.value = failTitle to (ex.message ?: "The server said no. Try again in a moment.")
                    }
                }
            }
        }

        private suspend fun <T> safeCall(block: suspend () -> T): T? =
            try {
                block()
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Server page: chores could not load")
                null
            }

        fun stop(sessionId: String) {
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    api.sessionApi.sendPlaystateCommand(sessionId, PlaystateCommand.STOP)
                    data.refreshWatchingSoon()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not stop that stream")
                }
            }
        }
    }

/**
 * Benflix Server page (only for admins), from scratch (Ben 2026-12-27, "throw everything out"): four words along the top,
 * Today, People, Library and Tower, each with one big sentence and a few calm lines. The page's colour says how Tower
 * is. What each word shows is in ServerSpots.kt; every older page still opens from a line (ServerMap.kt says where).
 * Phones: the same, and pull down to refresh.
 */
@Composable
fun ServerStatusPage(
    modifier: Modifier = Modifier,
    viewModel: ServerStatusViewModel = hiltViewModel(),
    toolsViewModel: ServerToolsViewModel = hiltViewModel(),
    adminTitle: AdminTitleViewModel = hiltViewModel(),
    towerViewModel: ServerTowerViewModel = hiltViewModel(),
    speedCheck: ServerSpeedCheckViewModel = hiltViewModel(),
    care: ServerCareViewModel = hiltViewModel(),
    cardsModel: TowerCardsViewModel = hiltViewModel(),
    driveModel: DriveHealthViewModel = hiltViewModel(),
) {
    val isTv = rememberIsTv()
    val context = LocalContext.current
    val data = viewModel.data
    val userDto by viewModel.serverRepository.currentUserDtoFlow.collectAsState(null)
    val isAdmin = userDto?.policy?.isAdministrator == true
    LaunchedEffect(isAdmin) { if (isAdmin) data.preload() }
    LaunchedEffect(Unit) {
        AvatarChoices.init(context)
        com.github.damontecres.wholphin.ui.components.ServerAlertNotice
            .clear()
    }
    // "Watching now" only keeps checking while this page is on screen
    LifecycleResumeEffect(isAdmin) {
        if (isAdmin) data.startWatching()
        onPauseOrDispose { data.stopWatching() }
    }
    // Settings' "Find a setting" opens one of the pages straight away
    val jump = remember { ServerPageJump.take()?.let { ServerMap.line(it) } }
    var spot by rememberSaveable { mutableStateOf(jump?.spot ?: ServerSpot.TODAY) }
    // The pages that are open, one on top of the other; Back closes the last one
    var trail by rememberSaveable { mutableStateOf(jump?.let { ServerMap.trailTo(it) }.orEmpty()) }
    val openKey = trail.lastOrNull()
    val openLine = openKey?.let { ServerMap.line(it) }
    val shownTool = openLine?.tool
    val shownPart = openLine?.part
    val shownWrong = openKey?.takeIf { it.startsWith(WRONG_KEY) }?.let { k -> ServerWrong.entries.firstOrNull { WRONG_KEY + it.name == k } }

    val toolsState by toolsViewModel.state.collectAsState()
    var toolsDialog by remember { mutableStateOf<ServerToolsDialog?>(null) }
    val header by data.header.collectAsState()
    val watching by data.watching.collectAsState()
    val library by data.library.collectAsState()
    val problems by data.problems.collectAsState()
    val reports by data.problemReports.collectAsState()
    val disks by data.disks.collectAsState()
    val loadingParts by data.loading.collectAsState()
    val updatedAt by data.updatedAt.collectAsState()
    val waitingOn by data.waitingOn.collectAsState()
    var stopping by remember { mutableStateOf<WatchingNow?>(null) }
    var messaging by remember { mutableStateOf<WatchingNow?>(null) }
    var askRestart by remember { mutableStateOf(false) }
    val history by data.history.collectAsState()
    val careReport by care.report.collectAsState()
    val activity by care.activity.collectAsState()
    val activityProblem by care.activityProblem.collectAsState()
    val signins by care.signins.collectAsState()
    val careReportProblem by care.reportProblem.collectAsState()
    val carePlaytest by care.playtest.collectAsState()
    val careTidy by care.tidy.collectAsState()
    val careTicked by care.ticked.collectAsState()
    val careBiggest by care.showBiggest.collectAsState()
    val careProblem by care.libraryProblem.collectAsState()
    val chores by viewModel.chores.collectAsState()
    val libraries by viewModel.libraries.collectAsState()
    val plannedRestart by viewModel.plannedRestart.collectAsState()
    val notice by viewModel.notice.collectAsState()
    val tower by data.tower.collectAsState()
    val towerProblem by data.towerProblem.collectAsState()
    val harbor by data.harbor.collectAsState()
    val tracks by towerViewModel.tracks.collectAsState()
    val speedState by speedCheck.state.collectAsState()
    val tracksProblem by towerViewModel.tracksProblem.collectAsState()
    val setupNeed by viewModel.setupNeed.collectAsState()
    val drives by driveModel.list.collectAsState()
    val towerCards by cardsModel.cards.collectAsState()

    // What the open page needs, asked when it opens
    LaunchedEffect(openKey, spot, isAdmin) {
        if (!isAdmin) return@LaunchedEffect
        when {
            shownTool != null -> {
                when (shownTool) {
                    ServerTool.SCAN, ServerTool.CHORES -> {
                        viewModel.loadTools()
                    }

                    ServerTool.SPACE, ServerTool.TIDY, ServerTool.CHECKUP -> {
                        care.loadLibrary()
                        data.refreshTower(fresh = false)
                    }

                    ServerTool.DOWNLOADS, ServerTool.APPS, ServerTool.DRIVES -> {
                        data.refreshTower()
                    }

                    ServerTool.VERSIONS -> {
                        toolsViewModel.loadVersions()
                    }

                    ServerTool.TRACKS -> {
                        towerViewModel.loadTracks()
                    }

                    ServerTool.SETUP -> {
                        viewModel.checkSetup(fresh = true)
                    }

                    // (one of Tower's cards loads itself)
                    else -> {}
                }
            }

            shownPart != null -> {
                when (shownPart) {
                    ServerPart.WEEK -> {
                        care.loadReport()
                    }

                    ServerPart.PROBLEMS -> {}

                    ServerPart.NOW -> {
                        data.loadHistory()
                    }

                    ServerPart.ACTIVITY -> {
                        care.loadActivity()
                    }
                }
            }

            shownWrong != null -> {
                cardsModel.load(shownWrong.card)
            }

            openKey == ServerPage.BY_ITSELF.asLine().key -> {
                cardsModel.load(BY_ITSELF_CARD)
            }

            else -> {
                viewModel.checkSetup()
                data.refreshTower(fresh = false)
                care.loadSignins()
                when (spot) {
                    ServerSpot.TODAY -> {}

                    ServerSpot.PEOPLE -> {
                        toolsViewModel.loadPeople()
                        if (toolsState.versions == null) toolsViewModel.loadVersions()
                        data.loadHistory()
                        care.loadActivity()
                    }

                    ServerSpot.LIBRARY -> {
                        care.loadLibrary()
                        cardsModel.load(MISSING_CARD)
                    }

                    ServerSpot.TOWER -> {
                        driveModel.load()
                        cardsModel.load(BY_ITSELF_CARD)
                        cardsModel.load(CRASHES_CARD)
                    }
                }
            }
        }
    }

    // Getting around. On a TV the remote follows: into the page that opened, or back onto the line you came from
    var moves by remember { mutableStateOf(0) }
    var aim by remember { mutableStateOf<String?>(null) }
    var settled by remember { mutableStateOf(false) }
    var inPage by remember { mutableStateOf(false) }
    val pageFocus = remember { FocusRequester() }
    val spotFocus = remember { mutableMapOf<String, FocusRequester>() }
    val focusOf: (String) -> FocusRequester = { spotFocus.getOrPut(it) { FocusRequester() } }
    val listStates = remember { mutableMapOf<String, LazyListState>() }
    val pathOf: (ServerSpot, List<String>) -> String = { s, t -> (listOf(s.name) + t).joinToString("/") }
    val openPage: (String) -> Unit = { key ->
        val next = trail + key
        // (a page opens at its top; the one under it keeps its place)
        listStates.remove(pathOf(spot, next))
        trail = next
        aim = null
        moves++
    }
    val closePage: () -> Unit = {
        aim = trail.lastOrNull()
        trail = trail.dropLast(1)
        moves++
    }
    val toSpot: (ServerSpot) -> Unit = { s ->
        listStates.remove(pathOf(s, emptyList()))
        spot = s
        trail = emptyList()
    }
    val openPageLine: (ServerLine) -> Unit = { openPage(it.key) }
    val openTool: (ServerTool) -> Unit = { openPage(it.asLine().key) }
    // Where one of Tower's buttons says to go
    val go: (String) -> Unit = { name ->
        when (name) {
            "today", "people" -> {
                toSpot(if (name == "today") ServerSpot.TODAY else ServerSpot.PEOPLE)
                aim = null
                moves++
            }

            "requests" -> {
                viewModel.navigationManager.navigateTo(com.github.damontecres.wholphin.ui.nav.Destination.Requests)
            }

            else -> {
                ServerMap.go(name)?.let(openPageLine)
            }
        }
    }
    BackHandler(enabled = isAdmin && trail.isNotEmpty()) { closePage() }
    val ways = ServerWays(open = openPageLine, openKey = openPage, go = go, dialog = { toolsDialog = it }, focusOf = focusOf)

    val left = remember { LeftAlone(context) }
    val needs =
        towerNeeds(
            online = header?.online,
            tower = tower,
            towerProblem = towerProblem,
            setupWaiting = setupNeed != null,
            harbor = harbor?.takeIf { it.linked },
            signins = signins,
            left = left,
            isTv = isTv,
            openTool = openTool,
            onSlow = { openPage(WRONG_KEY + ServerWrong.SLOW.name) },
            onGo = go,
            onAsk = towerViewModel::ask,
            onSignin = care::answerSignin,
            onCopy = {
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                clip?.setPrimaryClip(android.content.ClipData.newPlainText("Glowfin setup command", TowerSetupCheck.COMMAND))
                com.github.damontecres.wholphin.ui.components.BenflixNotices
                    .pill("Copied. Now paste it in Unraid's Terminal.")
            },
        )
    val checking = header == null || (tower == null && towerProblem == null)
    val people =
        remember(toolsState.people, toolsState.versions, history, activity, watching, userDto?.id) {
            toolsState.people?.let { peopleFacts(it, toolsState.versions, history, activity, watching, userDto?.id) }
        }
    val person =
        openKey?.takeIf { it.startsWith("who") }?.substringAfter(':')?.let { id ->
            people?.firstOrNull {
                it.user.id.toString() ==
                    id
            }
        }
    val litPerson = rememberSaveable { mutableStateOf<String?>(null) }
    // Someone you just removed: their page closes by itself
    LaunchedEffect(openKey, people, person) {
        if (openKey?.startsWith("who") == true && people != null && person == null) {
            trail = emptyList()
            aim = null
            moves++
        }
    }

    // Nothing to light yet: a page that is still being asked for waits a moment, so the remote starts at its top
    val ready =
        when {
            shownWrong != null -> towerCards[shownWrong.card] != null
            openKey == null && spot == ServerSpot.TODAY -> !checking
            openKey == null && spot == ServerSpot.PEOPLE -> people != null || toolsState.peopleFailed
            else -> true
        }
    LaunchedEffect(moves, isAdmin, ready) {
        if (!isTv || !isAdmin) return@LaunchedEffect
        settled = false
        repeat(FOCUS_TRIES) { n ->
            delay(FOCUS_STEP_MS)
            // Back goes to the line you came from first: the page may already have lit its first button by itself
            val back = aim
            if (back != null && n <= AIM_TRIES) {
                if (focusOf(back).tryRequestFocus()) aim = null
                return@repeat
            }
            if (inPage) {
                settled = true
                return@LaunchedEffect
            }
            if (!ready && n < WAIT_TRIES) return@repeat
            pageFocus.tryRequestFocus()
        }
        settled = true
    }

    val ago by produceState(agoText(updatedAt), updatedAt) {
        while (true) {
            value = agoText(updatedAt)
            delay(30_000)
        }
    }
    val statusWords =
        when {
            loadingParts > 0 -> "Loading new numbers…"
            waitingOn.isNotEmpty() -> "Still checking: " + waitingOn.joinToString(", ").lowercase() + "…"
            else -> ago
        }
    // Benflix: Refresh also tries People and Messages again if they couldn't be read
    val refreshAll: () -> Unit = {
        data.refresh()
        data.refreshTower()
        toolsViewModel.retryFailed()
        viewModel.checkSetup(fresh = true)
    }
    val pressWrong = rememberCardPress(shownWrong?.card.orEmpty(), cardsModel, go)
    val pressJobs = rememberCardPress(BY_ITSELF_CARD, cardsModel, go)
    val sectionTitle: @Composable (String) -> Unit = { SectionTitle(it) }

    // The name on top of an older page, and the page Back goes to
    val nameOf: (String?) -> String = { key ->
        when {
            key == null -> {
                spot.word
            }

            key.startsWith(WRONG_KEY) -> {
                ServerWrong.entries
                    .firstOrNull { WRONG_KEY + it.name == key }
                    ?.title
                    .orEmpty()
            }

            key.startsWith("who") -> {
                person?.name ?: ServerSpot.PEOPLE.word
            }

            else -> {
                ServerMap.line(key)?.title.orEmpty()
            }
        }
    }
    val upName = nameOf(trail.dropLast(1).lastOrNull())
    val oldHead: LazyListScope.(String, String) -> Unit = { title, line ->
        item(key = "page-head") {
            Column(Modifier.offset(x = if (isTv) 0.dp else -PHONE_HEAD_IN)) {
                SpotHead(title, upName, closePage)
                SpotSay(line)
            }
        }
    }
    val toolPage: LazyListScope.(ServerTool) -> Unit = { tool ->
        oldHead(if (tool == ServerTool.DEVICE_CHECK) "Check this " + deviceWord(context) else tool.title, tool.line)
        when (tool) {
            ServerTool.SCAN -> {
                scanItems(libraries, viewModel::scan)
            }

            ServerTool.CHECKUP -> {
                checkupItems(toolsState, toolsViewModel, { toolsDialog = it }, sectionTitle) { title, found ->
                    when {
                        tower == null -> emptyList()
                        title == "Missing episodes" -> listOf("Search" to { towerViewModel.searchMissing(found) })
                        title.startsWith("Low quality") -> listOf("Find a better copy" to { towerViewModel.searchBetter(found) })
                        else -> emptyList()
                    }
                }
            }

            ServerTool.POSTERS -> {
                item(key = "fix-posters") {
                    ServerActionRow(
                        headline = "Fix posters",
                        supporting =
                            "Missing, blurry or wrong-shaped posters, one at a time. " +
                                "Missing ones also get filled in every night.",
                        onClick = toolsViewModel::openPosterFixer,
                        actions = listOf("Start" to { toolsViewModel.openPosterFixer() }),
                    )
                }
            }

            ServerTool.MUSIC -> {
                item(key = "music-files") { MusicFiles() }
            }

            ServerTool.SPACE -> {
                spaceItems(toolsState, toolsViewModel, sectionTitle)
            }

            ServerTool.TIDY -> {
                careLibraryItems(carePlaytest, careTidy, careTicked, careBiggest, careProblem, care)
            }

            ServerTool.DOWNLOADS -> {
                towerDownloadItems(tower, towerProblem, towerViewModel, showApps = false)
            }

            ServerTool.TRACKS -> {
                trackTidyItems(tracks, tracksProblem, towerViewModel)
            }

            ServerTool.DEVICE_CHECK -> {
                item(key = "device-check") { DeviceCheckPanel() }
            }

            ServerTool.SPEED -> {
                towerCardItems("speed", "Every screen")
                speedCheckItems(speedState, speedCheck)
                startupSpeedItem(sectionTitle)
            }

            ServerTool.GAMES -> {
                gameProblemItems()
            }

            ServerTool.VERSIONS -> {
                versionItems(
                    versions = toolsState.versions,
                    failed = toolsState.versionsFailed,
                    onLoad = toolsViewModel::loadVersions,
                    onMessage = { ids, title, prefill -> toolsDialog = ServerToolsDialog.WritePopupToMany(ids, title, prefill) },
                    sectionTitle = sectionTitle,
                )
            }

            ServerTool.MESSAGES -> {
                messageItems(toolsState, { toolsDialog = it }, sectionTitle)
            }

            ServerTool.KIDS_RATINGS -> {
                kidsRatingItems()
            }

            ServerTool.SETUP -> {
                item(key = "setup-tools") {
                    val need = setupNeed
                    if (need != null) {
                        ServerSetupCard(need)
                    } else {
                        ServerActionRow(
                            headline = "Tower is up to date",
                            supporting = "When an update needs the setup command, it shows here and on Today.",
                            leading = { Dot(Light.GOOD) },
                        )
                    }
                }
            }

            ServerTool.APPS -> {
                towerDownloadItems(tower, towerProblem, towerViewModel, showDownloads = false)
            }

            ServerTool.CHORES -> {
                towerCardItems("jobs", "Glowfin's jobs")
                choreItems(chores, viewModel::runChore)
            }

            ServerTool.DRIVES -> {
                diskItems(disks)
                driveHealthItems()
                towerCardItems("drivemap", "What's on each drive")
            }

            ServerTool.HEALTH -> {
                towerCardItems("health", "Right now")
                towerCardItems("healthparts", "Parts")
                towerCardItems("health24", "Last 24 hours")
            }

            ServerTool.BOOKS -> {
                bookListItems()
            }

            else -> {
                tool.card?.let { towerCardItems(it, tool.title) }
            }
        }
    }

    val partPage: LazyListScope.(ServerPart) -> Unit = { part ->
        oldHead(part.title, "")
        item(key = "part-top") { ServerTabLine(part.line, statusWords, refreshAll) }
        when (part) {
            ServerPart.WEEK -> {
                careReportItems(careReport, careReportProblem, care)
            }

            ServerPart.PROBLEMS -> {
                problemReportItems(
                    reports = reports,
                    viewModel = toolsViewModel,
                    showDialog = { toolsDialog = it },
                    sectionTitle = sectionTitle,
                    onFileDetails = adminTitle::fileDetails,
                    onFixMatch = adminTitle::openFixMatch,
                )
                serverProblemItems(problems)
            }

            ServerPart.NOW -> {
                uploadMeterItem(watching)
                towerBusyItems(tower)
                watchingItems(
                    watching = watching,
                    isTv = isTv,
                    onStop = { stopping = it },
                    onPause = viewModel::pause,
                    onMessage = { messaging = it },
                )
                historyItems(history)
            }

            ServerPart.ACTIVITY -> {
                activityItems(activity, activityProblem)
            }
        }
    }

    val personPage: LazyListScope.(String) -> Unit = { key ->
        val p = person
        when {
            p == null || key.startsWith(WHO_KEY) -> {
                personItems(ways, p, isTv, closePage)
            }

            key.startsWith(WHO_DEVICES) -> {
                personDeviceItems(ways, p, closePage)
            }

            key.startsWith(WHO_CAN) -> {
                personCanItems(
                    ways = ways,
                    p = p,
                    libraries = toolsState.libraries,
                    onAllowed = { toolsViewModel.toggleAllowed(p.user, it) },
                    onLibrary = { toolsViewModel.toggleLibrary(p.user, it) },
                    onBack = closePage,
                )
            }

            else -> {
                personWatchedItems(p, closePage)
            }
        }
    }

    val content: LazyListScope.() -> Unit = {
        when {
            shownTool != null -> {
                toolPage(shownTool)
            }

            shownPart != null -> {
                partPage(shownPart)
            }

            shownWrong != null -> {
                val card = towerCards[shownWrong.card]
                foundItems(ways, shownWrong, card, pressWrong, { cardsModel.load(shownWrong.card) }, closePage)
            }

            openKey?.startsWith("who") == true -> {
                personPage(openKey)
            }

            openKey == ServerPage.WRONG.asLine().key -> {
                wrongItems(ways, isTv, closePage)
            }

            openKey == ServerPage.BY_ITSELF.asLine().key -> {
                byItselfItems(ways, towerCards[BY_ITSELF_CARD], pressJobs, closePage)
            }

            openKey == ServerPage.LATELY.asLine().key -> {
                latelyItems(ways, closePage)
            }

            openKey == ServerPage.SETUP_ALL.asLine().key -> {
                setupAllItems(ways, setupNeed != null, closePage)
            }

            openKey == ServerPage.RESTART.asLine().key -> {
                restartItems(
                    ways = ways,
                    planned = plannedRestart?.let { clockWords(it) },
                    onRestart = { askRestart = true },
                    onCallOff = viewModel::cancelRestart,
                    onBack = closePage,
                )
            }

            spot == ServerSpot.TODAY -> {
                todayItems(ways, needs, tower, disks?.sumOf { it.freeBytes }, watching, checking)
            }

            spot == ServerSpot.PEOPLE -> {
                peopleSpotItems(ways, people, toolsState.peopleFailed, isTv, litPerson)
            }

            spot == ServerSpot.LIBRARY -> {
                librarySpotItems(
                    ways = ways,
                    library = library,
                    disks = disks,
                    tower = tower,
                    missing = towerCards[MISSING_CARD]?.count ?: 0,
                    broken = carePlaytest?.broken.orEmpty().size,
                    onScan = { viewModel.scan(null) },
                )
            }

            else -> {
                towerSpotItems(
                    ways = ways,
                    tower = tower,
                    problem = towerProblem,
                    harbor = harbor,
                    drives = drives,
                    byItself = towerCards[BY_ITSELF_CARD],
                    crashes = towerCards[CRASHES_CARD],
                    setupWaiting = setupNeed != null,
                )
            }
        }
    }

    val path = pathOf(spot, trail)
    val listState = listStates.getOrPut(path) { LazyListState() }
    val scope = rememberCoroutineScope()
    // The older pages are made of cards, which need a little air between them and the edge of a phone
    val older = shownTool != null || shownPart != null
    val edge =
        when {
            isTv -> BenflixSpace.tvEdge - SPOT_PAD
            older -> OLD_PHONE_EDGE
            else -> BenflixSpace.phoneEdge - SPOT_PAD
        }
    ServerFrame(
        spot = spot,
        needs = needs.size,
        warm = needs.isNotEmpty(),
        page = pageFocus,
        onSpot = toSpot,
        onWords = { if (settled) scope.launch { listState.scrollToItem(0) } },
        onBack = { viewModel.navigationManager.goBack() },
        modifier = modifier,
    ) {
        if (!isAdmin) {
            SpotHead(if (userDto == null) "One moment…" else "Only the server's admin can see this page")
            return@ServerFrame
        }
        val list: @Composable () -> Unit = {
            key(path) {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(if (older) 10.dp else 0.dp),
                    contentPadding =
                        PaddingValues(
                            start = edge,
                            end = if (isTv) 28.dp else edge,
                            top = 4.dp,
                            bottom = if (isTv) 48.dp else 96.dp,
                        ),
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .focusRequester(pageFocus)
                            .focusRestorer()
                            .focusGroup(),
                    content = content,
                )
            }
        }
        CompositionLocalProvider(LocalServerGo provides go) {
            Box(Modifier.fillMaxSize().onFocusChanged { inPage = it.hasFocus }) {
                if (isTv) {
                    list()
                } else {
                    PhonePullToRefresh(refreshing = loadingParts > 0, onRefresh = refreshAll, modifier = Modifier.fillMaxSize()) { list() }
                }
            }
        }
    }

    AdminTitleDialogs(adminTitle)
    ServerToolsDialogs(
        state = toolsState,
        viewModel = toolsViewModel,
        dialog = toolsDialog,
        onDismiss = { toolsDialog = null },
        showDialog = { toolsDialog = it },
    )
    messaging?.let { w ->
        StringInputDialog(
            input =
                StringInput(
                    title = "Message to ${w.who}",
                    value = "",
                    keyboardOptions =
                        KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                    onSubmit = {},
                    maxLines = 3,
                ),
            onSave = {
                messaging = null
                viewModel.message(w, it)
            },
            onDismissRequest = { messaging = null },
        )
    }
    if (askRestart) {
        DialogPopup(
            showDialog = true,
            title = "Restart Jellyfin?",
            dialogItems =
                listOf(
                    5 to "Warn everyone, restart in 5 minutes",
                    1 to "Warn everyone, restart in 1 minute",
                    0 to "Restart now",
                ).map { (minutes, label) ->
                    DialogItem(
                        headlineContent = { Text(label) },
                        supportingContent =
                            if (minutes == 0) {
                                { Text("Anyone watching gets stopped for about a minute") }
                            } else {
                                { Text("A pop-up warns every screen first. You can leave this page.") }
                            },
                        onClick = {
                            askRestart = false
                            viewModel.restart(minutes)
                        },
                    )
                },
            onDismissRequest = { askRestart = false },
            dismissOnClick = false,
            waitToLoad = false,
        )
    }
    notice?.let { (title, body) ->
        ConfirmDialog(
            title = title,
            body = body,
            onCancel = viewModel::clearNotice,
            onConfirm = viewModel::clearNotice,
        )
    }
    ServerTowerDialogs(towerViewModel)
    ServerCareDialogs(care)
    stopping?.let { w ->
        ConfirmDialog(
            title = "Stop ${w.who}'s stream?",
            body = "This stops \"${w.what}\" on ${w.device.ifBlank { "their device" }}. Their spot is saved.",
            onCancel = { stopping = null },
            onConfirm = {
                viewModel.stop(w.sessionId)
                stopping = null
            },
        )
    }
}

/** Tower's cards the four words read a number from */
private const val BY_ITSELF_CARD = "byitself"
private const val MISSING_CARD = "missing"
private const val CRASHES_CARD = "crashes"

/** The remote keeps trying to land on a page for about 5 seconds (a weak TV can take a moment to draw it) */
private const val FOCUS_TRIES = 40
private const val FOCUS_STEP_MS = 120L

/** How long a page that is still being asked for is waited on, and the line you came from, before the page's top */
private const val WAIT_TRIES = 12
private const val AIM_TRIES = 6
private const val CHORE_CHECKS = 200
private val OLD_PHONE_EDGE = 12.dp

/** Puts an older page's name on the same left line as the four words */
private val PHONE_HEAD_IN = 10.dp

private fun clockWords(at: Long): String =
    java.time.Instant
        .ofEpochMilli(at)
        .atZone(java.time.ZoneId.systemDefault())
        .format(
            java.time.format.DateTimeFormatter
                .ofPattern("h:mm a"),
        )

private fun agoText(at: Long): String? {
    if (at <= 0) return null
    val minutes = ((System.currentTimeMillis() - at) / 60_000).toInt()
    return when {
        minutes < 1 -> "Updated just now"
        minutes == 1 -> "Updated 1 min ago"
        minutes < 60 -> "Updated $minutes min ago"
        minutes < 120 -> "Updated 1 hour ago"
        minutes < 60 * 24 -> "Updated ${minutes / 60} hours ago"
        else -> "Updated ${minutes / (60 * 24)} days ago"
    }
}

@Composable
internal fun Dot(
    light: Light,
    size: androidx.compose.ui.unit.Dp = 12.dp,
) {
    Box(
        modifier =
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    when (light) {
                        Light.GOOD -> GoodGreen
                        Light.WARN -> WarnGold
                        Light.BAD -> BadRed
                        Light.UNKNOWN -> Color.Gray
                    },
                ),
    )
}

/** Benflix: who's watching, with posters, how far in they are, their app version and a Stop button */
private fun LazyListScope.watchingItems(
    watching: List<WatchingNow>?,
    isTv: Boolean,
    onStop: (WatchingNow) -> Unit,
    onPause: (WatchingNow) -> Unit,
    onMessage: (WatchingNow) -> Unit,
) {
    item { SectionTitle(if (watching == null) "Watching now" else "Watching now (${watching.size})") }
    when {
        watching == null -> {
            item { LoadingBox("Seeing who's watching…") }
        }

        watching.isEmpty() -> {
            item { ServerActionRow(headline = "Nobody is watching right now") }
        }

        else -> {
            items(watching, key = { it.sessionId }) { w ->
                ServerActionRow(
                    headline = "${w.who} · ${w.what}" + if (w.paused) " (paused)" else "",
                    supporting =
                        listOf(
                            w.device,
                            w.app,
                            w.timeLeft.orEmpty(),
                            w.mbps?.let { "%.1f Mbps".format(it) }.orEmpty(),
                            if (w.away) "away from home" else "",
                        ).filter { it.isNotBlank() }
                            .joinToString(" · "),
                    extra = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                            w.progress?.let { ProgressLine(it) }
                            // Phones: the long "how it plays" note goes under, so it never gets cut off
                            if (!isTv) StatusChip(text = w.howItPlays, color = if (w.converting) WarnGold else GoodGreen)
                            w.why?.let { Text(text = "Why: $it", fontSize = BenflixType.small, color = WarnGold) }
                        }
                    },
                    leading = {
                        AsyncImage(
                            model = w.posterUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .width(54.dp)
                                    .height(80.dp)
                                    .clip(BenflixShapes.Small)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    },
                    trailing =
                        if (isTv) {
                            { StatusChip(text = w.howItPlays, color = if (w.converting) WarnGold else GoodGreen) }
                        } else {
                            null
                        },
                    onClick = { onPause(w) },
                    actions =
                        listOf(
                            (if (w.paused) "Resume" else "Pause") to { onPause(w) },
                            "Message" to { onMessage(w) },
                            "Stop" to { onStop(w) },
                        ),
                )
            }
        }
    }
}

/** Benflix: how much of the home internet all the streams use together */
private fun LazyListScope.uploadMeterItem(watching: List<WatchingNow>?) {
    val list = watching.orEmpty()
    if (list.isEmpty()) return
    item {
        val total = list.sumOf { it.mbps ?: 0.0 }
        val awayTotal = list.filter { it.away }.sumOf { it.mbps ?: 0.0 }
        val awayCount = list.count { it.away }
        ServerActionRow(
            headline = "Using about %.0f Mbps in total".format(total),
            supporting =
                if (awayCount == 0) {
                    "Everyone is at home, so your internet upload isn't used"
                } else {
                    "%d away from home, using about %.0f Mbps of your internet upload".format(awayCount, awayTotal)
                },
        )
    }
}

/** Benflix: what everyone started watching today and earlier this week */
private fun LazyListScope.historyItems(history: List<WatchedEntry>?) {
    // Benflix: "today" is the TV's own day; the log's times are in UTC
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone)
    val list =
        history ?: run {
            item { SectionTitle("Watched today") }
            item { LoadingBox("Reading what everyone watched…") }
            return
        }
    val (todays, earlier) =
        // The server's times already arrive in this time zone
        list.partition { it.at.toLocalDate() == today }
    // One line for each person and show, not one for every press of play
    val now = watchedLines(todays)
    val before = watchedLines(earlier)
    item { SectionTitle("Watched today (${now.size})") }
    if (now.isEmpty()) item { ServerActionRow(headline = "Nothing yet today") }
    items(now.take(HISTORY_SHOWN)) { e -> ServerActionRow(headline = e.title, supporting = e.sub) }
    if (before.isNotEmpty()) {
        item { SectionTitle("Earlier this week (${before.size})") }
        items(before.take(HISTORY_SHOWN)) { e -> ServerActionRow(headline = e.title, supporting = e.sub) }
    }
}

private const val HISTORY_SHOWN = 40

private fun LazyListScope.scanItems(
    libraries: List<BaseItemDto>?,
    onScan: (BaseItemDto?) -> Unit,
) {
    item { SectionTitle("Scan for new stuff") }
    item {
        ServerActionRow(
            headline = "Scan every library",
            supporting = "Makes Jellyfin look for new files now instead of waiting",
            onClick = { onScan(null) },
            actions = listOf("Scan" to { onScan(null) }),
        )
    }
    items(libraries.orEmpty(), key = { "lib-${it.id}" }) { lib ->
        ServerActionRow(
            headline = lib.name.orEmpty(),
            onClick = { onScan(lib) },
            actions = listOf("Scan" to { onScan(lib) }),
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

private fun LazyListScope.choreItems(
    chores: List<ServerChore>?,
    onChore: (ServerChore) -> Unit,
) {
    item { SectionTitle("Server chores") }
    when {
        chores == null -> {
            item { LoadingBox("Reading the server's chores…") }
        }

        else -> {
            items(chores, key = { "chore-${it.id}" }) { c ->
                ServerActionRow(
                    headline = c.name,
                    supporting =
                        when {
                            c.running -> "Running now" + (c.progress?.let { " · $it%" } ?: "")
                            c.failed -> "Failed last time (${c.lastRun ?: "?"})" + (c.error?.let { ": $it" } ?: "")
                            c.lastRun != null -> "Last ran ${c.lastRun}"
                            else -> "Hasn't run yet"
                        },
                    extra = c.progress?.takeIf { c.running }?.let { { ProgressLine(it / 100f) } },
                    leading = { Dot(if (c.failed) Light.WARN else Light.GOOD) },
                    actions = if (c.running) emptyList() else listOf("Run now" to { onChore(c) }),
                )
            }
        }
    }
}

@Composable
internal fun ProgressLine(share: Float) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .background(Color.White.copy(alpha = 0.15f), BenflixShapes.Pill),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(share.coerceIn(0.02f, 1f))
                    .height(4.dp)
                    .background(MaterialTheme.colorScheme.primary, BenflixShapes.Pill),
        )
    }
}

private fun LazyListScope.diskItems(disks: List<ServerDisk>?) {
    when {
        disks == null -> {
            item { SectionTitle("Disk space") }
            item { LoadingBox("Checking the disks… (sleeping disks can take a few seconds to wake up)") }
        }

        disks.isNotEmpty() -> {
            item { SectionTitle("Disk space") }
            items(disks) { disk -> DiskBar(disk) }
        }
    }
}

/** Benflix: problems from the server's own log, in plain English, with repeats counted */
private fun LazyListScope.serverProblemItems(problems: List<ServerProblem>?) {
    item {
        SectionTitle(
            if (problems == null) "From the server, last day" else "From the server, last day (${problems.sumOf { it.count }})",
        )
    }
    when {
        problems == null -> {
            item { LoadingBox("Looking for problems…") }
        }

        problems.isEmpty() -> {
            item { ServerActionRow(headline = "No problems. All good!") }
        }

        else -> {
            items(problems) { p ->
                ServerActionRow(
                    headline = p.text + if (p.count > 1) "  ×${p.count}" else "",
                    supporting = listOfNotNull(p.time, p.tip).joinToString(" · "),
                )
            }
        }
    }
}

/** Benflix: a grey box with a gently pulsing line, shown where a section is still loading */
@Composable
internal fun LoadingBox(text: String) {
    val pulse = rememberInfiniteTransition(label = "loading")
    val alpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "loadingAlpha",
    )
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp)
                .background(ServerCardColor, BenflixShapes.Card)
                .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = text,
            fontSize = BenflixType.body,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayer { this.alpha = alpha },
        )
    }
}

private val GoodGreen = Color(0xFF5BD18B)
private val WarnGold get() = BenflixColors.Check
private val BadRed = Color(0xFFFF7A7A)

@Composable
internal fun SectionTitle(text: String) {
    // Benflix: a small grey heading over each group of cards, like the Settings pages
    Text(
        text = text.uppercase(),
        fontSize = BenflixType.small,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        // (in line with the words on the cards)
        modifier = Modifier.padding(start = if (rememberIsTv()) SPOT_PAD else 4.dp, top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun StatusChip(
    text: String,
    color: Color,
) {
    Text(
        text = text,
        color = color,
        fontSize = BenflixType.small,
        fontWeight = FontWeight.Medium,
        modifier =
            Modifier
                .background(color.copy(alpha = 0.16f), BenflixShapes.Pill)
                .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** Benflix: a bar showing how full a disk is, gold with a warning when it's nearly full */
@Composable
private fun DiskBar(disk: ServerDisk) {
    val color = if (disk.nearlyFull) WarnGold else GoodGreen
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .background(ServerCardColor, BenflixShapes.Card)
                .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = disk.name,
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${sizeText(disk.freeBytes)} free of ${sizeText(disk.totalBytes)}",
                fontSize = BenflixType.small,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .background(Color.White.copy(alpha = 0.12f), BenflixShapes.Pill),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(disk.usedShare.coerceIn(0.02f, 1f))
                        .height(10.dp)
                        .background(color, BenflixShapes.Pill),
            )
        }
        if (disk.nearlyFull) {
            Text(
                text = "Almost full! New downloads may stop soon. Delete a few things or add a disk.",
                fontSize = BenflixType.small,
                color = WarnGold,
            )
        }
    }
}

private fun sizeText(bytes: Long): String {
    val tb = bytes / 1_000_000_000_000.0
    return if (tb >= 1) "%.1f TB".format(tb) else "%.0f GB".format(bytes / 1_000_000_000.0)
}
