@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.github.damontecres.wholphin

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.NavBackStack
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.SurfaceDefaults
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.services.AppUpgradeHandler
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.DatePlayedInvalidationService
import com.github.damontecres.wholphin.services.DeviceProfileService
import com.github.damontecres.wholphin.services.GameStreamReturn
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.IntentResult
import com.github.damontecres.wholphin.services.IntentService
import com.github.damontecres.wholphin.services.LatestNextUpSchedulerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PlaybackLifecycleObserver
import com.github.damontecres.wholphin.services.RefreshRateService
import com.github.damontecres.wholphin.services.ResumeTimer
import com.github.damontecres.wholphin.services.ScreensaverService
import com.github.damontecres.wholphin.services.ServerEventListener
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.services.SetupNavigationManager
import com.github.damontecres.wholphin.services.SuggestionsSchedulerService
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.UserSwitchListener
import com.github.damontecres.wholphin.services.hilt.AuthOkHttpClient
import com.github.damontecres.wholphin.services.tvprovider.TvProviderSchedulerService
import com.github.damontecres.wholphin.ui.BenflixIntro
import com.github.damontecres.wholphin.ui.CoilConfig
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.collectLatestIn
import com.github.damontecres.wholphin.ui.components.BenflixNoticeLayer
import com.github.damontecres.wholphin.ui.components.LoadingSpinner
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.playback.PlayExternalViewModel
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.theme.colors.MyStreamThemeColors
import com.github.damontecres.wholphin.ui.theme.toChoice
import com.github.damontecres.wholphin.ui.touch.PhoneFit
import com.github.damontecres.wholphin.ui.touch.touchTaps
import com.github.damontecres.wholphin.ui.util.ProvideLocalClock
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.util.DebugLogTree
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.requestSerializersModule
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import timber.log.Timber
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val viewModel: MainActivityViewModel by viewModels()
    private val playExternalViewModel: PlayExternalViewModel by viewModels()

    @Inject
    lateinit var userPreferencesDataStore: DataStore<AppPreferences>

    /** Benflix: ticks off finished anime episodes on AniList */
    @Inject
    lateinit var aniListSync: com.github.damontecres.wholphin.services.AniListSync

    @Inject
    lateinit var malSync: com.github.damontecres.wholphin.services.MalSync

    /** Benflix (A2): watch spots that didn't reach Tower yet (offline downloads, dropped Wi-Fi) */
    @Inject
    lateinit var watchProgressQueue: com.github.damontecres.wholphin.services.WatchProgressQueue

    /** Benflix: counts real watch time for the monthly and yearly stats */
    @Inject
    lateinit var watchTime: com.github.damontecres.wholphin.services.BenflixWatchTime

    @Inject
    lateinit var userPreferencesService: UserPreferencesService

    @AuthOkHttpClient
    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var navigationManager: NavigationManager

    @Inject
    lateinit var setupNavigationManager: SetupNavigationManager

    @Inject
    lateinit var updateChecker: UpdateChecker

    @Inject
    lateinit var playbackLifecycleObserver: PlaybackLifecycleObserver

    @Inject
    lateinit var imageUrlService: ImageUrlService

    @Inject
    lateinit var refreshRateService: RefreshRateService

    @Inject
    lateinit var userSwitchListener: UserSwitchListener

    @Inject
    lateinit var tvProviderSchedulerService: TvProviderSchedulerService

    @Inject
    lateinit var suggestionsSchedulerService: SuggestionsSchedulerService

    @Inject
    lateinit var latestNextUpSchedulerService: LatestNextUpSchedulerService

    @Inject
    lateinit var backdropService: BackdropService

    // Note: unused but injected to ensure it is created
    @Inject
    lateinit var serverEventListener: ServerEventListener

    // Note: unused but injected to ensure it is created
    @Inject
    lateinit var datePlayedInvalidationService: DatePlayedInvalidationService

    @Inject
    lateinit var screensaverService: ScreensaverService

    @Inject
    lateinit var intentService: IntentService

    private var signInAuto = true
    private var playerBackend: PlayerBackend? = null
    private var resumeMinutes = AppPreference.RESUME_DEFAULT_MINUTES

    private val json =
        Json {
            classDiscriminator = "_type"
            serializersModule = requestSerializersModule
        }

    @OptIn(ExperimentalTvMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        instance = this
        com.github.damontecres.wholphin.services.BenflixDubChoice
            .load(this)
        com.github.damontecres.wholphin.services.ChannelPrefs
            .load(this)
        // Benflix safety: Kids come back from this device before anything is drawn. The sign-in
        // check that follows turns them off again if the saved one was for someone else.
        com.github.damontecres.wholphin.services.ProfileModes
            .restoreEarly(this)
        com.github.damontecres.wholphin.util.StartupTimer
            .mark(com.github.damontecres.wholphin.util.StartupTimer.SCREEN)
        com.github.damontecres.wholphin.util.SilentClose
            .checkLastTime(this)
        com.github.damontecres.wholphin.util.ClosedRecord
            .look(this)
        Timber.i("MainActivity.onCreate: savedInstanceState is null=${savedInstanceState == null}")
        lifecycle.addObserver(playbackLifecycleObserver)
        if (savedInstanceState == null) {
            // Delete the update file left in Downloads by the last update (once it's installed it isn't needed)
            lifecycleScope.launch(WholphinDispatchers.IO) {
                delay(UPDATE_CHECK_DELAY_MS)
                updateChecker.cleanupLeftoverDownload()
            }
            // Glowfin phone notifications: start the half-hourly look on phones, and ask Android once (after Who's watching)
            lifecycleScope.launch {
                delay(15_000L)
                com.github.damontecres.wholphin.services.PhoneAlerts
                    .start(this@MainActivity)
            }
        }

        val backStackStr = savedInstanceState?.getString(KEY_BACK_STACK)
        val restoredBackStack =
            if (backStackStr != null) {
                try {
                    json.decodeFromString<List<Destination>>(backStackStr)
                } catch (ex: Exception) {
                    // Best-effort: a previously persisted back stack we can no longer decode
                    // must not crash startup; fall back to a fresh start destination.
                    Timber.w(ex, "Could not restore back stack; starting fresh")
                    null
                }
            } else {
                null
            }
        if (restoredBackStack != null) {
            Timber.d("Restoring back stack")
            var backStack = restoredBackStack
            if (!playExternalViewModel.launched.value) {
                val lastDest = backStack.lastOrNull()
                if (lastDest.isPlayback) {
                    Timber.v("Restoring back stack without playback")
                    backStack = backStack.toMutableList().apply { removeAt(lastIndex) }
                }
            }
            navigationManager.backStack = NavBackStack(*backStack.toTypedArray())
        } else {
            navigationManager.backStack = NavBackStack(Destination.Home())
        }

        viewModel.serverRepository.currentUserFlow
            .onEach { user ->
                withContext(WholphinDispatchers.Main) {
                    if (user?.hasPin == true) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }.catch { ex ->
                Timber.e(ex, "Error with settings flag secure")
            }.launchIn(lifecycleScope)

        screensaverService.keepScreenOn
            .onEach { keepScreenOn ->
                Timber.v("keepScreenOn: %s", keepScreenOn)
                withContext(WholphinDispatchers.Main) {
                    if (keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }.catch { ex ->
                Timber.e(ex, "Error with keepScreenOn")
            }.launchIn(lifecycleScope)

        userPreferencesDataStore.data.collectLatestIn(lifecycleScope) { prefs ->
            signInAuto = prefs.signInAutomatically
            playerBackend = prefs.playbackPreferences.playerBackend
            resumeMinutes = ResumeTimer.minutes(prefs)
        }

        // Benflix: if Android closed the app in the background and the person comes back soon,
        // skip Who's watching (checked against the timer in Settings)
        val checkResume = savedInstanceState?.getBoolean(KEY_IN_APP, false) == true
        if (savedInstanceState == null) ResumeTimer.clear(this)
        // Benflix redesign 2: the first open after an update shows "Finishing the update" and starts clean
        val finishingUpdate =
            savedInstanceState == null &&
                com.github.damontecres.wholphin.ui.UpdateFinish
                    .firstOpenAfterUpdate(this)
        // Glowfin (Ben 2026-12-08): Glowfin is open again, so the "Updating" / "Glowfin is updated" notice goes away
        if (finishingUpdate) {
            com.github.damontecres.wholphin.services.UpdateProgressNotice
                .setPending(this, false)
            com.github.damontecres.wholphin.services.UpdateProgressNotice
                .clear(this)
        }
        if (aniListSync.isSignInReturn(intent)) aniListSync.finishSignIn(intent)
        if (malSync.isSignInReturn(intent)) malSync.finishSignIn(intent)
        justMade = checkResume
        // Stability (Ben 2026-12-26): Android made the screen again while someone was using it (dark mode came on, the
        // language or a picture setting changed): stay on the page. It used to end on Who's watching
        val remade = checkResume && savedInstanceState?.getBoolean(KEY_REMADE, false) == true && inApp()
        if (remade) {
            com.github.damontecres.wholphin.util.StartupTimer
                .markSignedIn()
        } else {
            viewModel.appStart(intent, resume = if (checkResume) null else false)
        }
        // Benflix: learn TV or phone before anything draws, so the shared text sizes are right
        val isTv =
            com.github.damontecres.wholphin.ui.touch
                .isTvDevice(this)
        // Speed (Ben 2026-12-26): on a TV Glowfin paints the whole screen itself, so Android's own background under it
        // was one more full-screen paint in every picture the TV drew, never seen
        if (isTv) window.setBackgroundDrawable(null)
        setContent {
            PhoneFit {
                MaterialTheme(colorScheme = MyStreamThemeColors.darkScheme) {
                    val userPreferences by userPreferencesService.flow.collectAsState(null)
                    Surface(
                        modifier = Modifier.fillMaxSize().touchTaps(),
                        // Speed (Ben 2026-12-26): MainContent paints the whole screen, so this only does until it's there
                        colors =
                            SurfaceDefaults.colors(
                                containerColor =
                                    if (userPreferences == null) MaterialTheme.colorScheme.surface else Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ),
                    ) {
                        // Benflix startup animation, every time the app is opened fresh
                        var showIntro by rememberSaveable { mutableStateOf(true) }
                        var finishing by rememberSaveable { mutableStateOf(finishingUpdate) }
                        if (userPreferences == null) {
                            // Show loading page if it is taking a while to get app preferences
                            var showLoading by remember { mutableStateOf(false) }
                            LaunchedEffect(Unit) {
                                delay(500.milliseconds)
                                Timber.i("Showing loading page")
                                showLoading = true
                            }
                            if (showLoading) {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxSize()
                                            .background(Color.Black),
                                ) {
                                    LoadingSpinner()
                                }
                            }
                        } else {
                            userPreferences?.let { userPreferences ->
                                val appPreferences = userPreferences.appPreferences
                                CoilConfig(
                                    prefs = appPreferences,
                                    okHttpClient = okHttpClient,
                                    debugLogging = false,
                                    enableCache = true,
                                )
                                LaunchedEffect(appPreferences.debugLogging) {
                                    DebugLogTree.INSTANCE.enabled = appPreferences.debugLogging
                                }
                                val baseBringIntoView = androidx.compose.foundation.gestures.LocalBringIntoViewSpec.current
                                val isTvDevice =
                                    com.github.damontecres.wholphin.ui.touch
                                        .rememberIsTv()
                                val screenWidthPx =
                                    androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width
                                val snappyBringIntoView =
                                    remember(baseBringIntoView, isTvDevice, screenWidthPx) {
                                        com.github.damontecres.wholphin.ui.util
                                            .SnappyBringIntoViewSpec(baseBringIntoView, isTvDevice, screenWidthPx * .7f)
                                    }
                                CompositionLocalProvider(
                                    LocalImageUrlService provides imageUrlService,
                                    androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides snappyBringIntoView,
                                ) {
                                    // Glowfin themes: the look this person picked (Kids always keeps its own)
                                    val pickedLook =
                                        if (com.github.damontecres.wholphin.ui.theme.KidsLook.on) {
                                            com.github.damontecres.wholphin.ui.theme.BluePurpleLook
                                        } else {
                                            appPreferences.benflixPreferences.look
                                                .toChoice()
                                                .look
                                        }
                                    if (com.github.damontecres.wholphin.ui.theme.GlowfinTheme.look !== pickedLook) {
                                        com.github.damontecres.wholphin.ui.theme.GlowfinTheme.look = pickedLook
                                    }
                                    // Glass theme (Ben 2026-12-12, D5): what sits behind the glass
                                    val glassMode =
                                        when (appPreferences.benflixPreferences.glassColour) {
                                            com.github.damontecres.wholphin.preferences.GlassColour.GLASS_COLOUR_DEEP_SEA -> {
                                                com.github.damontecres.wholphin.ui.theme.GlassColourMode.DEEP_SEA
                                            }

                                            com.github.damontecres.wholphin.preferences.GlassColour.GLASS_COLOUR_OFF -> {
                                                com.github.damontecres.wholphin.ui.theme.GlassColourMode.OFF
                                            }

                                            else -> {
                                                com.github.damontecres.wholphin.ui.theme.GlassColourMode.PICTURE
                                            }
                                        }
                                    if (com.github.damontecres.wholphin.ui.theme.GlassWash.mode != glassMode) {
                                        com.github.damontecres.wholphin.ui.theme.GlassWash.mode = glassMode
                                    }
                                    WholphinTheme(
                                        true,
                                        accent = appPreferences.benflixPreferences.accent,
                                    ) {
                                        SystemBarsMatchPage()
                                        com.github.damontecres.wholphin.ui.touch.Haptics.enabled =
                                            !appPreferences.benflixPreferences.hapticsOff
                                        com.github.damontecres.wholphin.ui.playback.BenflixSubtitleFilter.englishOnly =
                                            !appPreferences.benflixPreferences.allSubtitleLanguages
                                        ProvideLocalClock {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                MainContent(
                                                    backStack = setupNavigationManager.backStack,
                                                    navigationManager = navigationManager,
                                                    userPreferences = userPreferences,
                                                    backdropService = backdropService,
                                                    screensaverService = screensaverService,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                // Speed batch 3 (C7): the layers on top read the open page in their own
                                                // small part, so changing page doesn't redraw everything around them
                                                TopLayers(navigationManager)
                                                // Benflix: friendly screen while the server is down
                                                com.github.damontecres.wholphin.ui.main
                                                    .ServerNapLayer()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (finishing) {
                            com.github.damontecres.wholphin.ui.touch
                                .TapCover()
                            com.github.damontecres.wholphin.ui
                                .FinishingUpdateScreen(onDone = {
                                    finishing = false
                                    // Glowfin (Ben 2026-12-08): a small note that the update worked
                                    com.github.damontecres.wholphin.ui.components.BenflixNotices.pill(
                                        // Bug batch 3 (Q3): after "Put back" this is the older version, so say that
                                        (
                                            if (com.github.damontecres.wholphin.services
                                                    .isPutBackCopy()
                                            ) {
                                                "Put back version "
                                            } else {
                                                "Updated to version "
                                            }
                                        ) + com.github.damontecres.wholphin.BuildConfig.VERSION_NAME,
                                        6_000L,
                                    )
                                })
                        } else if (showIntro) {
                            com.github.damontecres.wholphin.ui.touch
                                .TapCover()
                            BenflixIntro(onFinished = { showIntro = false })
                        }
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        com.github.damontecres.wholphin.ui.util.FastScroll
            .onKey(event)
        com.github.damontecres.wholphin.ui.util.LastRemoteKey
            .onKey(event)
        if (screensaverService.state.value.run { show || showDim }) {
            // Benflix screensaver: OK opens what's on screen, any other button just wakes the app
            val jump =
                if (screensaverService.state.value.show &&
                    event.action == KeyEvent.ACTION_DOWN &&
                    event.keyCode in OK_KEYS
                ) {
                    com.github.damontecres.wholphin.ui.components.ScreensaverJump.item
                } else {
                    null
                }
            screensaverService.stop(false)
            screensaverService.pulse()
            jump?.let { navigationManager.navigateTo(it.destination()) }
            return true
        } else {
            screensaverService.pulse()
            // Benflix notices: OK while a corner card shows opens it (the card never takes the remote's focus)
            if (event.keyCode in OK_KEYS) {
                val notices = com.github.damontecres.wholphin.ui.components.BenflixNotices
                if (event.action == KeyEvent.ACTION_DOWN && (okToCard || notices.wantsOk())) {
                    okToCard = true
                    return true
                }
                if (event.action == KeyEvent.ACTION_UP && okToCard) {
                    okToCard = false
                    notices.openShowing()
                    return true
                }
            }
            if (event.action == KeyEvent.ACTION_DOWN && event.keyCode in ARROW_KEYS) {
                com.github.damontecres.wholphin.ui.components.BenflixNotices
                    .remoteMoved()
            }
            // A held arrow moves about 10 times a second on the browsing pages (players and games keep every press)
            if (navigationManager.backStack.lastOrNull()?.fullScreen != true &&
                com.github.damontecres.wholphin.ui.util.FastScroll
                    .tooSoon(event)
            ) {
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    /** OK went down while a corner card was showing, so letting go opens it (not the page under it) */
    private var okToCard = false

    /** Made again with a saved place (Android had closed Glowfin while away), and not on screen yet */
    private var justMade = false

    /** Coming back from another app, and not on screen yet */
    private var comingBack = false

    /** Past Who's watching, on Glowfin's own pages */
    private fun inApp() = setupNavigationManager.backStack.lastOrNull() is SetupDestination.AppContent

    override fun onResume() {
        super.onResume()
        justMade = false
        comingBack = false
        Timber.d("onResume")
        viewModel.appResume()
        lifecycleScope.launchDefault {
            screensaverService.pulse()
        }
    }

    override fun onRestart() {
        super.onRestart()
        Timber.d("onRestart")
        comingBack = true
        if (GameStreamReturn.pending || ResumeTimer.expectedTrip || playExternalViewModel.launched.value) {
            // Back from playing a game (stay on the Games tab), the external player, the AniList
            // sign-in or the updater's Android screens: stay where we were
            GameStreamReturn.pending = false
            ResumeTimer.expectedTrip = false
            ResumeTimer.resumeAllowed = true
            return
        }
        // Benflix: came back soon enough? Then go right back to where they were
        val inApp = inApp()
        val pinProfile =
            viewModel.serverRepository.current.value
                ?.user
                ?.isProtected == true
        ResumeTimer.resumeAllowed =
            inApp && !pinProfile && ResumeTimer.withinTime(this, resumeMinutes)
        Timber.i("onRestart: resumeAllowed=%s", ResumeTimer.resumeAllowed)
        // Away too long: Home starts on the banner again
        if (!ResumeTimer.resumeAllowed) {
            com.github.damontecres.wholphin.ui.main.HomeJump
                .request()
        }
        viewModel.appStart(null, resume = ResumeTimer.resumeAllowed)
        if (!playExternalViewModel.launched.value) {
            // If restarting during playback that is not external, go back a page
            val lastDest = navigationManager.backStack.lastOrNull()
            if (lastDest.isPlayback) {
                Timber.v("onRestart: go back from playback")
                navigationManager.goBack()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        Timber.d("onStop")
        com.github.damontecres.wholphin.util.SilentClose
            .forget(this)
        com.github.damontecres.wholphin.util.FreezeWatch
            .offScreen()
        if (!isChangingConfigurations) ResumeTimer.markLeft(this)
        screensaverService.stop(true)
        tvProviderSchedulerService.launchOneTimeRefresh()
    }

    override fun onPause() {
        super.onPause()
        Timber.d("onPause")
    }

    override fun onStart() {
        super.onStart()
        Timber.d("onStart")
        com.github.damontecres.wholphin.util.SilentClose
            .onScreen(this)
        com.github.damontecres.wholphin.util.FreezeWatch
            .onScreen(this)

        lifecycleScope.launchDefault {
            // Check for an update a little after opening, so it doesn't slow down the first screen
            delay(UPDATE_CHECK_DELAY_MS)
            val appPreferences = userPreferencesDataStore.data.first()
            if (UpdateChecker.ACTIVE && appPreferences.autoCheckForUpdates) {
                try {
                    updateChecker.maybeShowUpdateToast(
                        appPreferences.updateUrl,
                        isPlaying = {
                            // The quiet update download waits while a show, Live TV or a game is on
                            when (navigationManager.backStack.lastOrNull()) {
                                is Destination.Playback,
                                is Destination.PlaybackList,
                                is Destination.MovieGamePlay,
                                Destination.Channels,
                                -> true

                                else -> false
                            }
                        },
                    )
                } catch (ex: Exception) {
                    Timber.w(
                        ex,
                        "Exception during update check",
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        Timber.d("onSaveInstanceState")
        try {
            val str = json.encodeToString(navigationManager.backStack.toList())
            // Android closes the app when too much is put away here, so a very long way back is left out
            if (str.length <= MAX_BACK_STACK) outState.putString(KEY_BACK_STACK, str)
        } catch (ex: Exception) {
            // Best-effort: some destinations carry types we can't serialize; skip persisting
            // the back stack rather than crashing in onSaveInstanceState.
            Timber.w(ex, "Could not persist back stack; skipping")
        }
        outState.putBoolean(KEY_EXTERNAL_PLAYER, playerBackend == PlayerBackend.EXTERNAL_PLAYER)
        outState.putBoolean(
            KEY_IN_APP,
            inApp(),
        )
        outState.putBoolean(KEY_REMADE, isChangingConfigurations)
    }

    override fun onRestoreInstanceState(savedInstanceState: Bundle) {
        super.onRestoreInstanceState(savedInstanceState)
        Timber.d("onRestoreInstanceState")
    }

    override fun onDestroy() {
        super.onDestroy()
        Timber.d("onDestroy")
    }

    // Benflix: a phone playing a movie or show goes into a small window when you leave (see PhonePip)
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        com.github.damontecres.wholphin.ui.playback.PhonePip
            .onLeave(this)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        com.github.damontecres.wholphin.ui.playback.PhonePip.active = isInPictureInPictureMode
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Timber.d("onConfigurationChanged: newConfig=%s", newConfig)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Timber.v("onNewIntent")
        // Benflix: back from signing in to AniList; stay on the page that was open
        if (aniListSync.isSignInReturn(intent)) {
            aniListSync.finishSignIn(intent)
            return
        }
        // Benflix: back from signing in to MyAnimeList
        if (malSync.isSignInReturn(intent)) {
            malSync.finishSignIn(intent)
            return
        }
        setIntent(intent)
        viewModel.appStart(
            intent,
            // Android had closed Glowfin while away: the come-back timer decides, as it does without this press
            resume = if (justMade) null else ResumeTimer.resumeAllowed,
            // Glowfin's own button on the remote while Glowfin is already open: nothing changes
            stay = !justMade && !comingBack && inApp(),
        )
    }

    fun changeDisplayMode(modeId: Int) {
        lifecycleScope.launch(WholphinDispatchers.Main + ExceptionHandler(autoToast = true)) {
            try {
                val attrs = window.attributes
                if (attrs.preferredDisplayModeId != modeId) {
                    Timber.d("Switch preferredDisplayModeId to %s", modeId)
                    window.attributes = attrs.apply { preferredDisplayModeId = modeId }
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Error switching preferredDisplayModeId to %s", modeId)
                com.github.damontecres.wholphin.ui.components.BenflixNotices
                    .pill("Error changing display mode")
            }
        }
    }

    companion object {
        private const val KEY_BACK_STACK = "backStack"
        private const val MAX_BACK_STACK = 150_000
        private const val KEY_EXTERNAL_PLAYER = "extPlayer"
        private const val KEY_IN_APP = "benflixInApp"
        private const val KEY_REMADE = "glowfinRemade"

        lateinit var instance: MainActivity
            private set
    }
}

@HiltViewModel
class MainActivityViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val preferences: DataStore<AppPreferences>,
        val serverRepository: ServerRepository,
        private val setupNavigationManager: SetupNavigationManager,
        private val navigationManager: NavigationManager,
        private val deviceProfileService: DeviceProfileService,
        private val backdropService: BackdropService,
        private val appUpgradeHandler: AppUpgradeHandler,
        private val intentService: IntentService,
    ) : ViewModel() {
        private val mutex = Mutex()

        /**
         * @param resume true = the person came back soon, skip Who's watching. null = check the
         * Benflix come-back timer (used when Android had closed the app in the background).
         * @param stay true = Glowfin is open and in use, so only a link in [intent] may change the page
         */
        fun appStart(
            intent: Intent?,
            resume: Boolean? = false,
            stay: Boolean = false,
        ) {
            viewModelScope.launchDefault {
                mutex.withLock {
                    try {
                        handleAppUpgrade()
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error during app upgrade!")
                        showToast(
                            context,
                            "Error during app upgrade: ${ex.localizedMessage}",
                        )
                    }

                    com.github.damontecres.wholphin.util.StartupTimer
                        .mark(com.github.damontecres.wholphin.util.StartupTimer.UPDATE_CHECK)
                    try {
                        val result = handleIntent(intent)
                        if (result) {
                            Timber.i("appStart was handled by intent")
                            return@withLock
                        }
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error parsing intent")
                    }

                    if (stay) return@withLock
                    try {
                        val resumeNow =
                            resume
                                ?: ResumeTimer.withinTime(
                                    context,
                                    ResumeTimer.minutes(preferences.data.first()),
                                )
                        handleAppStart(resumeNow)
                    } catch (ex: Exception) {
                        Timber.e(ex, "Error during appStart")
                        setupNavigationManager.navigateTo(SetupDestination.ServerList)
                    }
                }
                // Benflix: the intro can stop waiting, whichever way the app opened
                com.github.damontecres.wholphin.util.StartupTimer
                    .markSignedIn()
            }
            viewModelScope.launchDefault {
                // Create the mediaCodecCapabilitiesTest if needed
                deviceProfileService.mediaCodecCapabilitiesTest.supportsAVC()
            }
        }

        fun appResume() {
            viewModelScope.launchDefault {
                mutex.withLock {
                    try {
                        Timber.v("Updating userDto")
                        serverRepository.updateUserDto()
                    } catch (ex: Exception) {
                        Timber.w(ex, "Error during appResume")
                    }
                }
            }
        }

        /**
         * Handle an [Intent], navigating if needed
         *
         * @return true if the intent was handled, false if normal app start should proceed
         */
        @VisibleForTesting
        internal suspend fun handleIntent(intent: Intent?): Boolean {
            val result = intent?.let { intentService.parseIntent(intent) }
            when (result) {
                is IntentResult.Error -> {
                    val current = serverRepository.current.value
                    val destination =
                        if (current != null) {
                            SetupDestination.UserList(current.server)
                        } else {
                            SetupDestination.ServerList
                        }
                    setupNavigationManager.navigateTo(destination)
                    Timber.e("Error parsing intent: %s", result.message)
                    showToast(context, result.message)
                    return true
                }

                is IntentResult.Target -> {
                    val current = serverRepository.current.value
                    if (current != null) {
                        Timber.i("Received valid intent, switching to AppContent")

                        if (result.addHomeToBackStack) {
                            navigationManager.reloadHome()
                        } else {
                            navigationManager.backStack.clear()
                        }
                        navigationManager.backStack.addAll(result.destinations)

                        setupNavigationManager.navigateTo(
                            SetupDestination.AppContent(current),
                        )
                    } else {
                        // This should never happen, but just reset app state if it does
                        setupNavigationManager.navigateTo(SetupDestination.ServerList)
                        Timber.e("Error parsing intent, no user is active")
                        showToast(context, "Glowfin couldn't open that link.")
                    }
                    return true
                }

                IntentResult.NoOp,
                null,
                -> {
                    // Not handled
                    return false
                }
            }
        }

        private suspend fun handleAppUpgrade() {
            val needUpgrade = appUpgradeHandler.needUpgrade()
            if (needUpgrade) {
                showToast(
                    context,
                    context.getString(
                        R.string.updated_toast,
                        appUpgradeHandler.currentVersion.toString(),
                    ),
                )
                appUpgradeHandler.run()
            }
            // Benflix speed: the 6 MB subtitle font (only needed when MPV plays) used to be copied
            // before sign-in on every update, which took about 2 s on older TVs. Copy it on the side.
            viewModelScope.launch(WholphinDispatchers.IO) {
                appUpgradeHandler.copySubfont(needUpgrade)
                // Benflix: look at this device again after an update (quietly; never undoes the person's own choices)
                if (needUpgrade) appUpgradeHandler.rerunDeviceCheck()
            }
        }

        /**
         * Handle starting the app including auto sign in and navigating to the right starting page
         */
        @VisibleForTesting
        internal suspend fun handleAppStart(resume: Boolean = false) {
            // Benflix: coming back within the timer works like "Sign in automatically" (still asks
            // on profiles with a PIN)
            val signInAutomatically = preferences.data.first().signInAutomatically || resume
            val currentUser = serverRepository.current.value
            if (signInAutomatically && currentUser != null && !currentUser.user.isProtected) {
                // Hot reload
                Timber.v("Hot reload restoring state")
                // Benflix: back after a while (maybe on a different network now)? Make sure the server answers at
                // the address in use, else switch to one that does, before Home starts asking it for rows
                try {
                    kotlinx.coroutines.withTimeoutOrNull(4_000) { serverRepository.reconnect() }
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't check the server address")
                }
                setupNavigationManager.navigateTo(
                    SetupDestination.AppContent(currentUser),
                )
                com.github.damontecres.wholphin.util.StartupTimer
                    .markSignedIn()
            } else {
                val restoredSession =
                    if (signInAutomatically) {
                        Timber.v("Sign in automatically")
                        serverRepository.restoreLastSession()
                    } else {
                        serverRepository.getMostRecentServer()
                    }
                Timber.d("Restore last session result=%s", restoredSession)
                setupNavigationManager.navigateTo(restoredSession.destination)
                com.github.damontecres.wholphin.util.StartupTimer
                    .markSignedIn()
            }
        }
    }

private val Destination?.isPlayback: Boolean
    get() =
        this is Destination.Playback ||
            this is Destination.PlaybackList

/** Wait this long after opening before checking for an app update */
private const val UPDATE_CHECK_DELAY_MS = 8_000L

/** The remote buttons that mean "OK" */
private val OK_KEYS = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

/** The remote's arrows */
private val ARROW_KEYS =
    setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)

/** Speed batch 3 (C7): the notices and pop-up layers, reading the open page once, in their own redraw scope */
@Composable
private fun BoxScope.TopLayers(navigationManager: NavigationManager) {
    val dest = navigationManager.backStack.lastOrNull()
    // Benflix: Kids bedtime (only when a parent PIN is set)
    com.github.damontecres.wholphin.ui.main.BedtimeLayer(
        currentDestination = dest,
    )
    // Benflix: pop-up messages from Ben
    com.github.damontecres.wholphin.ui.main.MessageLayer(
        currentDestination = dest,
    )
    // Ben 2026-12-03: no update pop-up. A new version shows as Update in the side menu only.
    // Benflix: "Your request is here!"
    com.github.damontecres.wholphin.ui.main.RequestArrivedLayer(
        currentDestination = dest,
    )
    // Benflix notices: the 7-second corner card and the white pill
    BenflixNoticeLayer(
        currentDestination = dest,
    )
    // Benflix: Ben's auto "Couldn't find it" check (people are told on Home)
    com.github.damontecres.wholphin.ui.main
        .CantFindLayer()
    // Benflix Wrapped (December)
    com.github.damontecres.wholphin.ui.main.BenflixWrappedLayer(
        currentDestination = dest,
    )
    // Benflix: YouTube trailers play in a pop-up inside the app
    com.github.damontecres.wholphin.ui.components
        .YouTubeTrailerLayer()
}

/**
 * Full check 1F (Ben 2026-12-21): the strips behind a phone's clock and its Back button match the page in every
 * theme. Android 15 and newer draw the page behind them already.
 */
@Suppress("DEPRECATION")
@Composable
private fun SystemBarsMatchPage() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val window =
        androidx.activity.compose.LocalActivity.current
            ?.window ?: return
    val page =
        com.github.damontecres.wholphin.ui.theme.BenflixColors.Tray
            .toArgb()
    SideEffect {
        if (window.statusBarColor != page) window.statusBarColor = page
        if (window.navigationBarColor != page) window.navigationBarColor = page
    }
}
