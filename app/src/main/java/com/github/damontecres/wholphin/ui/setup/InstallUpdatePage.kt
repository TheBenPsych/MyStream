package com.github.damontecres.wholphin.ui.setup

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.DownloadCallback
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.Release
import com.github.damontecres.wholphin.services.ResumeTimer
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.isPutBackCopy
import com.github.damontecres.wholphin.services.isUpdateFor
import com.github.damontecres.wholphin.ui.OneTimeLaunchedEffect
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.BoardFoot
import com.github.damontecres.wholphin.ui.components.BoardRow
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.ListBoard
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.components.LoadingSpinner
import com.github.damontecres.wholphin.ui.components.SectionArt
import com.github.damontecres.wholphin.ui.dimAndBlur
import com.github.damontecres.wholphin.ui.formatBytes
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.preferences.GlowfinTextButton
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.Version
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel
    @Inject
    constructor(
        private val userPreferencesService: UserPreferencesService,
        val updater: UpdateChecker,
        val navigationManager: NavigationManager,
    ) : ViewModel(),
        DownloadCallback {
        private val _state = MutableStateFlow(InstallUpdateState())
        val state: StateFlow<InstallUpdateState> = _state

        private val _bytesDownloaded = MutableStateFlow(0L)
        val bytesDownloaded: StateFlow<Long> = _bytesDownloaded

        val currentVersion = updater.getInstalledVersion()

        fun init() {
            _state.update { it.copy(loading = LoadingState.Loading) }
            viewModelScope.launchIO {
                val updateUrl = userPreferencesService.getCurrent().appPreferences.updateUrl
                try {
                    val release = updater.getLatestRelease(updateUrl)
                    _state.update {
                        it.copy(
                            loading = LoadingState.Success,
                            release = release,
                            contentLength = -1L,
                        )
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error fetching release from %s", updateUrl)
                    _state.update { it.copy(loading = LoadingState.Error(ex)) }
                }
            }
        }

        private var downloadJob: Job? = null

        fun installRelease(release: Release) {
            // Ignore a second press while a download is already running
            if (downloadJob?.isActive == true) return
            downloadJob =
                viewModelScope.launchIO {
                    try {
                        _state.update { it.copy(downloading = true, retryMessage = null, installNote = null) }
                        var attempt = 0
                        while (true) {
                            try {
                                _bytesDownloaded.value = 0L
                                val uri = updater.downloadRelease(release, this@UpdateViewModel)
                                // Free room first, or Android says "There was a problem parsing the package"
                                updater.makeRoomForInstall(uri)
                                // The page opens the installer from the screen (see InstallUpdatePage)
                                _state.update {
                                    it.copy(
                                        downloadedUri = uri,
                                        downloadedVersion = release.version,
                                        plainInstall = false,
                                        installRequest = it.installRequest + 1,
                                    )
                                }
                                break
                            } catch (ex: IOException) {
                                // A new build replaces the old one on GitHub every time a change is merged.
                                // For a minute or two the file is missing (or the connection drops), so wait and try again
                                // instead of making you press Download a second time.
                                if (attempt >= RETRY_DELAYS_SECONDS.size) throw ex
                                val wait = RETRY_DELAYS_SECONDS[attempt]
                                attempt++
                                Timber.w(ex, "Download failed, retry %d in %ds", attempt, wait)
                                for (left in wait downTo 1) {
                                    _state.update {
                                        it.copy(
                                            contentLength = -1L,
                                            retryMessage = "A newer build is still uploading. Trying again in ${left}s...",
                                        )
                                    }
                                    delay(1000)
                                }
                                _state.update { it.copy(retryMessage = null) }
                            }
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error downloading")
                        _state.update { it.copy(loading = LoadingState.Error(ex)) }
                    } finally {
                        _state.update { it.copy(downloading = false, retryMessage = null) }
                    }
                }
        }

        /**
         * Glowfin (Ben 2026-12-08, U2): installs the version before the newest (rebuilt with a higher number, so
         * Android takes it). This device stays on it until a newer version than the newest comes out.
         */
        fun putBack(release: Release) {
            if (downloadJob?.isActive == true || release.putBackUrl == null) return
            downloadJob =
                viewModelScope.launchIO {
                    try {
                        _state.update { it.copy(downloading = true, retryMessage = null, installNote = null) }
                        _bytesDownloaded.value = 0L
                        val uri = updater.downloadPutBack(release, this@UpdateViewModel)
                        updater.makeRoomForInstall(uri)
                        _state.update {
                            it.copy(
                                downloadedUri = uri,
                                // Not the newest version's file, so Install now never reuses it
                                downloadedVersion = null,
                                plainInstall = true,
                                installRequest = it.installRequest + 1,
                            )
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error downloading the version to put back")
                        _state.update { it.copy(loading = LoadingState.Error(ex)) }
                    } finally {
                        _state.update { it.copy(downloading = false, retryMessage = null) }
                    }
                }
        }

        /** The last [InstallUpdateState.installRequest] the page already opened the installer for */
        var handledInstallRequest = 0

        /** Open the installer again for the file that's already downloaded, no need to download it twice */
        fun installDownloaded() {
            viewModelScope.launchIO {
                // Free room first, or Android says "There was a problem parsing the package"
                updater.makeRoomForInstall(_state.value.downloadedUri)
                _state.update { it.copy(installRequest = it.installRequest + 1, installNote = null) }
            }
        }

        /** How many times Android's install screen closed and this version was still the one running */
        private var installerReturns = 0

        /**
         * Android's install screen closed and the update isn't installed (it failed, or it was cancelled).
         * No note on screen any more (Ben 2026-12-05): room is now made before every install, see
         * UpdateChecker.makeRoomForInstall. A file that failed twice is still quietly swapped for a fresh copy.
         */
        fun installerCameBack() {
            installerReturns++
            // Failed twice with the same file: throw it away, so the next Install now downloads a fresh copy
            val fresh = installerReturns >= 2
            if (fresh) installerReturns = 0
            viewModelScope.launchIO {
                val freeMb = updater.freeBytes().let { if (it >= 0) it / (1024 * 1024) else -1L }
                Timber.w("Back from the install screen without updating, %d MB free, fresh copy next=%s", freeMb, fresh)
                if (fresh) updater.discardDownload()
                _state.update {
                    it.copy(
                        downloadedUri = if (fresh) null else it.downloadedUri,
                        downloadedVersion = if (fresh) null else it.downloadedVersion,
                    )
                }
            }
        }

        fun cancelDownload() {
            viewModelScope.launchIO {
                downloadJob?.cancel()
                downloadJob = null
                _state.update {
                    it.copy(
                        downloading = false,
                        contentLength = -1L,
                    )
                }
            }
        }

        override fun contentLength(contentLength: Long) {
            _state.update { it.copy(contentLength = contentLength) }
        }

        override fun bytesDownloaded(bytes: Long) {
            _bytesDownloaded.value = bytes
        }

        companion object {
            /** Waits between download tries, about 3 minutes in total, long enough for a new build to finish uploading */
            private val RETRY_DELAYS_SECONDS = listOf(5, 10, 15, 30, 30, 30, 30, 30)
        }
    }

data class InstallUpdateState(
    val loading: LoadingState = LoadingState.Pending,
    val downloading: Boolean = false,
    val release: Release? = null,
    val contentLength: Long = -1L,
    val retryMessage: String? = null,
    /** The finished download, kept so "Install now" can open the installer again without downloading */
    val downloadedUri: Uri? = null,
    val downloadedVersion: Version? = null,
    /** Goes up by one each time the page should open Android's install screen */
    val installRequest: Int = 0,
    /** Shown under the buttons after Android's install screen closed without updating */
    val installNote: String? = null,
    /** Glowfin (U2): the file is a put-back version, installed the usual way (never the prepared way) */
    val plainInstall: Boolean = false,
)

@Composable
fun InstallUpdatePage(
    preferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: UpdateViewModel = hiltViewModel(),
) {
    OneTimeLaunchedEffect { viewModel.init() }

    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var permissions by remember { mutableStateOf(viewModel.updater.hasPermissions()) }
    var pendingRelease by remember { mutableStateOf<Release?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    // Android's install screen. Opened from this screen while it's on screen (not from the download in the
    // background), because some TVs quietly ignored the background launch, so the install screen never showed up.
    // It opens in its own task: inside Benflix's task, an older TCL TV (Android 9) closed the install
    // screen when the update replaced Benflix, so it never showed "App installed" / Open.
    fun openInstaller(
        uri: Uri,
        allowPrepared: Boolean = true,
    ) {
        fun launch(plainView: Boolean): Boolean =
            try {
                // Coming back from the installer isn't "away" (no Who's watching)
                ResumeTimer.expectedTrip = true
                context.startActivity(
                    viewModel.updater
                        .installIntent(uri, plainView)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            } catch (ex: ActivityNotFoundException) {
                ResumeTimer.expectedTrip = false
                Timber.w(ex, "No installer for plainView=%s", plainView)
                false
            }
        // Only one install screen at a time. Two at once (for example a slow TV still "Preparing" the first one)
        // read the same file together, and the second said "There was a problem parsing the package".
        val now = SystemClock.elapsedRealtime()
        if (now - lastInstallerOpenAt < INSTALLER_REOPEN_GAP_MS) {
            Timber.w("Install screen was just opened, not opening a second one")
            return
        }
        lastInstallerOpenAt = now
        // Android copies the update before installing it. With too little room that copy fails and Android only
        // says "There was a problem parsing the package", so say the real reason here first.
        try {
            val freeMb = viewModel.updater.freeBytes().let { if (it >= 0) it / (1024 * 1024) else -1L }
            Timber.i("Opening the install screen, %d MB free", freeMb)
            if (freeMb in 0 until LOW_SPACE_MB) {
                com.github.damontecres.wholphin.ui.components.BenflixNotices
                    .pill("Only $freeMb MB free here. If the update fails, free some space in Settings > Apps and try again.")
            }
        } catch (ex: Exception) {
            Timber.w(ex, "Couldn't read the free space")
        }
        // Speed batch 9 (I5, Ben 2026-12-06): the update goes in already prepared, so Android readies Glowfin's code
        // during the install instead of the next time the TV sleeps. No extra screen or button: if this way can't be
        // used, or didn't work once on this device, the usual install screen below opens as always.
        val prepared =
            allowPrepared &&
                com.github.damontecres.wholphin.services.SpeedUpInstall
                    .canUse(context)
        // Notice if the install screen covers Benflix at all, even for a moment or as a small box on top
        var leftScreen = false
        lateinit var observer: LifecycleEventObserver
        observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_PAUSE) leftScreen = true
                // Back from the install screen (cancelled or failed): Install now works again straight away
                if (event == Lifecycle.Event.ON_RESUME && leftScreen) {
                    lastInstallerOpenAt = 0L
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    viewModel.installerCameBack()
                    if (prepared) {
                        // Still here, so the update didn't go in: give a cancel a moment to be heard, then decide
                        scope.launch {
                            delay(PREPARED_ANSWER_WAIT_MS)
                            com.github.damontecres.wholphin.services.SpeedUpInstall
                                .cameBack(context)
                        }
                    }
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (prepared) {
            scope.launch {
                val handed =
                    com.github.damontecres.wholphin.services.SpeedUpInstall
                        .start(context, uri)
                if (!handed) {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    lastInstallerOpenAt = 0L
                    openInstaller(uri, allowPrepared = false)
                }
            }
            return
        }
        if (!launch(plainView = false) && !launch(plainView = true)) {
            lifecycleOwner.lifecycle.removeObserver(observer)
            lastInstallerOpenAt = 0L
            com.github.damontecres.wholphin.ui.components.BenflixNotices
                .pill("Couldn't open the installer. Try Install now again.")
            return
        }
        // Safety net: only if the install screen never showed up at all, open it the other way
        scope.launch {
            delay(INSTALLER_CHECK_MS)
            if (!leftScreen && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                Timber.w("Installer didn't show up, trying again")
                lifecycleOwner.lifecycle.removeObserver(observer)
                launch(plainView = true)
            }
        }
    }

    LaunchedEffect(state.installRequest) {
        val uri = state.downloadedUri
        if (state.installRequest > viewModel.handledInstallRequest && uri != null) {
            viewModel.handledInstallRequest = state.installRequest
            // Wait until Benflix is really on screen, so Android doesn't treat it as a background launch
            lifecycleOwner.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            openInstaller(uri, allowPrepared = !state.plainInstall)
        }
    }

    // Step 3: back from the "Install unknown apps" screen, carry on with the download
    val unknownSourcesLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            pendingRelease?.let { viewModel.installRelease(it) }
            pendingRelease = null
        }

    // Step 2: Android needs "Install unknown apps" switched on for Benflix before the installer can open
    fun afterStoragePermission(release: Release) {
        if (viewModel.updater.canInstallPackages()) {
            viewModel.installRelease(release)
            return
        }
        pendingRelease = release
        try {
            // Coming back from Android's settings isn't "away", so the download carries on
            ResumeTimer.expectedTrip = true
            unknownSourcesLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
        } catch (ex: ActivityNotFoundException) {
            // Some TVs don't have this screen, the installer will ask instead
            ResumeTimer.expectedTrip = false
            Timber.w(ex, "No unknown sources settings screen")
            pendingRelease = null
            viewModel.installRelease(release)
        }
    }

    // Step 1 (only older Android, like Fire OS 7): permission to save the file. Once allowed, keep going
    // straight to the download instead of making you press the button again
    val launcher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions(),
        ) { results ->
            permissions = viewModel.updater.hasPermissions() || results.values.all { it }
            val release = pendingRelease
            pendingRelease = null
            if (permissions && release != null) {
                afterStoragePermission(release)
            }
        }

    fun startUpdate(release: Release) {
        if (permissions) {
            afterStoragePermission(release)
        } else {
            pendingRelease = release
            launcher.launch(
                arrayOf(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                ),
            )
        }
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
            val release = state.release
            if (release != null) {
                LaunchedEffect(release) {
                    // "After this show" was pressed and the show has ended, so start right away
                    if (com.github.damontecres.wholphin.services.UpdateAfterShow.startWhenOpened) {
                        com.github.damontecres.wholphin.services.UpdateAfterShow.startWhenOpened = false
                        if (release.version.isUpdateFor(viewModel.currentVersion)) startUpdate(release)
                    }
                }
                val alreadyDownloaded =
                    state.downloadedUri != null && state.downloadedVersion == release.version
                InstallUpdatePageContent(
                    currentVersion = viewModel.currentVersion,
                    release = release,
                    alreadyDownloaded = alreadyDownloaded,
                    installNote = state.installNote,
                    onInstallRelease = {
                        if (alreadyDownloaded) viewModel.installDownloaded() else startUpdate(release)
                    },
                    onCancel = {
                        viewModel.navigationManager.goBack()
                    },
                    onPutBack = { viewModel.putBack(release) },
                    onLookAgain = { viewModel.init() },
                    modifier = modifier.dimAndBlur(state.downloading),
                )
            } else {
                Text(
                    text = "No release found! Check the update URL.",
                )
            }
            if (state.downloading) {
                val bytesDownloaded by viewModel.bytesDownloaded.collectAsState(0L)
                DownloadDialog(
                    contentLength = state.contentLength,
                    bytesDownloaded = bytesDownloaded,
                    retryMessage = state.retryMessage,
                    onDismissRequest = {
                        viewModel.cancelDownload()
                    },
                )
            }
        }
    }
}

/** How long to wait for Android's install screen before trying to open it a second way */
private const val INSTALLER_CHECK_MS = 6_000L

/** After opening the install screen, ignore another open for this long, so two never stack up */
private const val INSTALLER_REOPEN_GAP_MS = 10_000L

/** How long to wait, back on this page after a prepared update, for Android to say it was cancelled */
private const val PREPARED_ANSWER_WAIT_MS = 2_000L

/** Under this much free room, warn that the update may not fit (Android needs a second copy to install it) */
private const val LOW_SPACE_MB = 650L

/** When the install screen was last opened (since the TV or phone started) */
private var lastInstallerOpenAt = 0L

@Composable
fun InstallUpdatePageContent(
    currentVersion: Version,
    release: Release,
    onInstallRelease: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    alreadyDownloaded: Boolean = false,
    installNote: String? = null,
    onPutBack: () -> Unit = {},
    onLookAgain: () -> Unit = {},
) {
    // Only offer the download when it's really newer than what's installed
    val newer = release.version.isUpdateFor(currentVersion)
    if (!rememberIsTv()) {
        // Phones: version and buttons on top, What's new below, all scrolling together
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
        ) {
            UpdateActions(
                currentVersion = currentVersion,
                release = release,
                newer = newer,
                alreadyDownloaded = alreadyDownloaded,
                installNote = installNote,
                onInstallRelease = onInstallRelease,
                onCancel = onCancel,
                onPutBack = onPutBack,
                modifier = Modifier.fillMaxWidth(),
            )
            WhatsNewBox(release, currentVersion, Modifier.fillMaxWidth())
        }
        return
    }
    UpdateBoard(currentVersion, release, newer, alreadyDownloaded, installNote, onInstallRelease, onPutBack, onLookAgain, modifier)
}

/** Glowfin (U2): on the newest version (not already a put-back one), the version before it can be put back */
private fun canPutBack(
    release: Release,
    currentVersion: Version,
): Boolean =
    !release.version.isUpdateFor(currentVersion) &&
        release.putBackUrl != null &&
        release.putBackOf != null &&
        release.version == currentVersion &&
        com.github.damontecres.wholphin.BuildConfig.VERSION_CODE % 2 == 0

private const val CLOSES_WORDS =
    "Glowfin will close for a few minutes while it updates. That's normal, it will be ready again soon."
private const val PUT_BACK_WORDS =
    "Something wrong since this update? Put back installs the version before it. The next new version still arrives as usual."

/**
 * Light Trails (Ben approved 2026-12-23), TV: Update is one short list: install it (or look again), read what's new,
 * and put the version before back. What the lit line does is at the bottom.
 */
@Composable
private fun UpdateBoard(
    currentVersion: Version,
    release: Release,
    newer: Boolean,
    alreadyDownloaded: Boolean,
    installNote: String?,
    onInstallRelease: () -> Unit,
    onPutBack: () -> Unit,
    onLookAgain: () -> Unit,
    modifier: Modifier,
) {
    var reading by rememberSaveable { mutableStateOf(false) }
    var hasRead by remember { mutableStateOf(false) }
    val foot = remember { BoardFoot() }
    val first = remember { FocusRequester() }
    val notes = remember { FocusRequester() }
    val page = remember { FocusRequester() }
    LaunchedEffect(reading) {
        when {
            reading -> page.requestFocusWhenReady()
            hasRead -> notes.requestFocusWhenReady()
            else -> first.requestFocusWhenReady()
        }
    }
    if (reading) {
        BackHandler { reading = false }
        NotesPage(release, currentVersion, modifier.padding(horizontal = BenflixSpace.tvEdge).focusRequester(page))
        return
    }
    val handOver by com.github.damontecres.wholphin.services.SpeedUpInstall.handOver
        .collectAsState()
    ListBoard(foot = foot, modifier = modifier, picture = SectionArt.UPDATE) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            val part = handOver
            if (newer) {
                val install = {
                    com.github.damontecres.wholphin.services.UpdateAfterShow.pending = false
                    onInstallRelease()
                }
                BoardRow(
                    title = if (part != null) "Getting the update ready" else "Install version ${release.version}",
                    // How far Glowfin is with handing the update to Android
                    value = if (part != null) "${(part.coerceIn(0f, 1f) * 100).toInt()}%" else "You have $currentVersion",
                    explain = installNote ?: CLOSES_WORDS,
                    onClick = install,
                    acts =
                        listOf(
                            BoardAct(if (alreadyDownloaded) stringResource(R.string.install_now) else "Install now", onClick = install),
                        ),
                    modifier = Modifier.focusRequester(first),
                )
            } else {
                // Bug batch 2 (P1): on a put-back copy, say why the version just left isn't offered again
                BoardRow(
                    title = "You're up to date",
                    value = "Version $currentVersion",
                    explain =
                        if (isPutBackCopy() && release.version.isGreaterThan(currentVersion)) {
                            "You put this version back. Version ${release.version} is the one you left, so it isn't offered again."
                        } else {
                            "A new version shows here and in the menu by itself."
                        },
                    onClick = onLookAgain,
                    acts = listOf(BoardAct("Look again", onClick = onLookAgain)),
                    modifier = Modifier.focusRequester(first),
                )
            }
            val read = {
                hasRead = true
                reading = true
            }
            BoardRow(
                title = "What's new",
                value = "Version ${release.version}",
                explain = "Everything that changed, in plain words.",
                onClick = read,
                acts = listOf(BoardAct("Read", onClick = read)),
                modifier = Modifier.focusRequester(notes),
            )
            // (OK goes down to its button first, so it never starts by accident)
            if (canPutBack(release, currentVersion)) {
                BoardRow(
                    title = "Put back ${release.putBackOf}",
                    value = null,
                    explain = PUT_BACK_WORDS,
                    onClick = onPutBack,
                    acts = listOf(BoardAct("Put back", onClick = onPutBack)),
                    choose = true,
                )
            }
        }
    }
}

/** TV: What's new over the whole page, Up and Down scroll it */
@Composable
private fun NotesPage(
    release: Release,
    currentVersion: Version,
    modifier: Modifier,
) {
    val scrollAmount = 100f
    val columnState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun scroll(reverse: Boolean = false) {
        scope.launch(ExceptionHandler()) {
            columnState.scrollBy(if (reverse) -scrollAmount else scrollAmount)
        }
    }
    val columnInteractionSource = remember { MutableInteractionSource() }
    val columnFocused by columnInteractionSource.collectIsFocusedAsState()
    val shape = BenflixShapes.Panel
    LazyColumn(
        state = columnState,
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .focusable(interactionSource = columnInteractionSource)
                .fillMaxSize()
                .background(Glowfin.Deep, shape)
                .border(if (columnFocused) 2.dp else 1.dp, if (columnFocused) Glowfin.Aqua else Glowfin.Line, shape)
                .onKeyEvent {
                    if (it.type == KeyEventType.KeyUp) {
                        return@onKeyEvent false
                    }
                    if (it.key == Key.DirectionDown) {
                        scroll(false)
                        return@onKeyEvent true
                    }
                    if (it.key == Key.DirectionUp) {
                        if (columnState.canScrollBackward) {
                            scroll(true)
                            return@onKeyEvent true
                        }
                    }
                    return@onKeyEvent false
                },
    ) {
        item {
            Text(
                text = "What's new",
                color = Glowfin.Text,
                fontFamily = GlowfinDisplayFont,
                fontWeight = FontWeight.Medium,
                fontSize = BenflixType.rowName,
            )
        }
        item {
            ReleaseNotes(release, installed = currentVersion)
        }
    }
}

@Composable
private fun WhatsNewBox(
    release: Release,
    currentVersion: Version,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Panel
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .background(Glowfin.Deep, shape)
                .border(1.dp, Glowfin.Line, shape)
                .padding(16.dp),
    ) {
        Text(
            text = "What's new",
            color = Glowfin.Text,
            fontFamily = GlowfinDisplayFont,
            fontWeight = FontWeight.Medium,
            fontSize = BenflixType.rowName,
        )
        ReleaseNotes(release, installed = currentVersion)
    }
}

/**
 * Glowfin (S1): "You have version 4.12", then "Version 4.13 is ready" with Install now (Ben 2026-11-18: no "After this show")
 * ("You're up to date" when nothing is newer).
 */
@Composable
private fun UpdateActions(
    currentVersion: Version,
    release: Release,
    newer: Boolean,
    alreadyDownloaded: Boolean,
    onInstallRelease: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    installNote: String? = null,
    onPutBack: () -> Unit = {},
) {
    val canPutBack = canPutBack(release, currentVersion)
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        Text(
            text = "You have version $currentVersion",
            color = Glowfin.Dim,
            fontSize = BenflixType.small,
        )
        Text(
            text = if (newer) "Version ${release.version} is ready" else "You're up to date",
            color = Glowfin.Text,
            fontFamily = GlowfinDisplayFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = BenflixType.pageTitle,
        )
        // Start on Install now (or Back when there's nothing to get), so one OK press works
        val firstFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { firstFocus.requestFocusWhenReady() }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 10.dp),
        ) {
            if (newer) {
                GlowfinTextButton(
                    label = if (alreadyDownloaded) stringResource(R.string.install_now) else "Install now",
                    primary = true,
                    onClick = {
                        com.github.damontecres.wholphin.services.UpdateAfterShow.pending = false
                        onInstallRelease()
                    },
                    modifier = Modifier.focusRequester(firstFocus),
                )
            } else {
                GlowfinTextButton(
                    label = "Back",
                    onClick = onCancel,
                    modifier = Modifier.focusRequester(firstFocus),
                )
                if (canPutBack) {
                    GlowfinTextButton(
                        label = "Put back ${release.putBackOf}",
                        onClick = onPutBack,
                    )
                }
            }
        }
        // Bug batch 2 (P1): on a put-back copy, say why the version just left isn't offered again
        if (!newer && isPutBackCopy() && release.version.isGreaterThan(currentVersion)) {
            Text(
                text =
                    "You put back version $currentVersion. Version ${release.version} is the one you left, " +
                        "so it isn't offered again. The next new version will show here.",
                color = Glowfin.Dim,
                fontSize = BenflixType.small,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (canPutBack) {
            Text(
                text = PUT_BACK_WORDS,
                color = Glowfin.Dim,
                fontSize = BenflixType.small,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        // Glowfin (Ben 2026-12-08, "obvious to a non techy user"): say up front that Glowfin closes for a while
        // during the update, and show a bar while Glowfin hands the update to Android
        if (newer) {
            val handOver by com.github.damontecres.wholphin.services.SpeedUpInstall.handOver
                .collectAsState()
            val part = handOver
            if (part != null) {
                Text(
                    text = "Getting the update ready…",
                    color = Glowfin.Text,
                    fontSize = BenflixType.small,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Box(
                    modifier =
                        Modifier
                            .padding(top = 4.dp)
                            .width(320.dp)
                            .height(6.dp)
                            .background(Glowfin.Line, BenflixShapes.Small),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(part.coerceIn(0.02f, 1f))
                                .background(Glowfin.Aqua, BenflixShapes.Small),
                    )
                }
            } else {
                Text(
                    text = CLOSES_WORDS,
                    color = Glowfin.Dim,
                    fontSize = BenflixType.small,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        if (newer && installNote != null) {
            Text(
                text = installNote,
                color = Glowfin.Text,
                fontSize = BenflixType.small,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
fun ReleaseNotes(
    release: Release,
    modifier: Modifier = Modifier,
    installed: Version? = null,
) {
    Markdown(
        content = release.content(installed),
        typography =
            markdownTypography(
                h1 = MaterialTheme.typography.headlineLarge,
                h2 = MaterialTheme.typography.headlineMedium,
                h3 = MaterialTheme.typography.headlineSmall,
                text = MaterialTheme.typography.bodySmall,
                code = MaterialTheme.typography.bodySmall,
            ),
        modifier = modifier,
    )
}

@Composable
fun DownloadDialog(
    contentLength: Long,
    bytesDownloaded: Long,
    onDismissRequest: () -> Unit,
    retryMessage: String? = null,
) {
    val progress =
        if (contentLength > 0) {
            bytesDownloaded.toFloat() / contentLength
        } else {
            null
        }
    BasicDialog(
        onDismissRequest = onDismissRequest,
        elevation = 6.dp,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier,
            ) {
                Text(
                    text = stringResource(R.string.downloading),
                    fontSize = BenflixType.rowName,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (progress != null) {
                    CircularProgressIndicator(
                        progress = { progress },
                        color = MaterialTheme.colorScheme.border,
                        modifier =
                            Modifier
                                .size(48.dp)
                                .padding(8.dp),
                    )
                } else {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.border,
                        modifier =
                            Modifier
                                .size(48.dp)
                                .padding(8.dp),
                    )
                }
            }
            if (retryMessage != null) {
                Text(
                    text = retryMessage,
                    fontSize = BenflixType.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (progress != null) {
                val bytes = formatBytes(bytesDownloaded)
                val size = formatBytes(contentLength)
                Text(
                    text = "$bytes / $size",
                    fontSize = BenflixType.lead,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun InstallUpdatePageContentPreview() {
    WholphinTheme {
        InstallUpdatePageContent(
            currentVersion = Version.fromString("v0.4.0"),
            release =
                Release(
                    version = Version.fromString("v0.5.3"),
                    downloadUrl = "https://url",
                    publishedAt = null,
                    body =
                        "## Header 2\n" +
                            "Lorem ipsum dolor sit amet consectetur adipiscing elit. Quisque faucibus " +
                            "ex sapien vitae pellentesque sem placerat. In id cursus mi pretium " +
                            "tellus duis convallis. Tempus leo eu aenean sed diam urna tempor. " +
                            "Pulvinar vivamus fringilla lacus nec metus bibendum egestas. " +
                            "Iaculis massa nisl malesuada lacinia integer nunc posuere. " +
                            "Ut hendrerit semper vel class aptent taciti sociosqu. Ad litora " +
                            "torquent per conubia nostra inceptos himenaeos.\n\n" +
                            "### Header 3\n" +
                            "Lorem ipsum dolor sit amet consectetur adipiscing elit. Quisque faucibus " +
                            "ex sapien vitae pellentesque sem placerat. In id cursus mi pretium " +
                            "tellus duis convallis. Tempus leo eu aenean sed diam urna tempor. " +
                            "Pulvinar vivamus fringilla lacus nec metus bibendum egestas. " +
                            "Iaculis massa nisl malesuada lacinia integer nunc posuere. " +
                            "Ut hendrerit semper vel class aptent taciti sociosqu. Ad litora " +
                            "torquent per conubia nostra inceptos himenaeos.",
                    notes = listOf(),
                ),
            onInstallRelease = {},
            onCancel = {},
        )
    }
}
