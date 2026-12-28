package com.github.damontecres.wholphin.ui.preferences

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.SingletonImageLoader
import coil3.imageLoader
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AppSwitchPreference
import com.github.damontecres.wholphin.preferences.ExoPlayerPreferences
import com.github.damontecres.wholphin.preferences.ExperimentalPreference
import com.github.damontecres.wholphin.preferences.HdrFormatPreferences
import com.github.damontecres.wholphin.preferences.MpvPreferences
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.ScreensaverPreference
import com.github.damontecres.wholphin.preferences.SkipSegmentPreferences
import com.github.damontecres.wholphin.preferences.advancedPreferences
import com.github.damontecres.wholphin.preferences.basicPreferences
import com.github.damontecres.wholphin.preferences.experimentalPreferences
import com.github.damontecres.wholphin.preferences.lazyListWrapScrolling
import com.github.damontecres.wholphin.preferences.screensaverPreferences
import com.github.damontecres.wholphin.preferences.updateBenflixPreferences
import com.github.damontecres.wholphin.preferences.updatePlaybackPreferences
import com.github.damontecres.wholphin.services.HiddenGenres
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.services.Release
import com.github.damontecres.wholphin.services.SeerrConnectionStatus
import com.github.damontecres.wholphin.services.SpeedStats
import com.github.damontecres.wholphin.services.UpdateChecker
import com.github.damontecres.wholphin.services.isUpdateFor
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.BoardHead
import com.github.damontecres.wholphin.ui.components.BoardRow
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingSpinner
import com.github.damontecres.wholphin.ui.components.LocalBoardFoot
import com.github.damontecres.wholphin.ui.components.ScrollableDialog
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.main.BedtimeViewModel
import com.github.damontecres.wholphin.ui.main.HiddenGenresDialog
import com.github.damontecres.wholphin.ui.main.ParentPinDialog
import com.github.damontecres.wholphin.ui.main.ParentalControlsDialog
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.playOnClickSound
import com.github.damontecres.wholphin.ui.playSoundOnFocus
import com.github.damontecres.wholphin.ui.playback.SurroundPassthrough
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings
import com.github.damontecres.wholphin.ui.serverSupportedMessage
import com.github.damontecres.wholphin.ui.setup.ReleaseNotes
import com.github.damontecres.wholphin.ui.setup.UpdateViewModel
import com.github.damontecres.wholphin.ui.setup.seerr.SeerrDialog
import com.github.damontecres.wholphin.ui.setup.seerr.SeerrDialogMode
import com.github.damontecres.wholphin.ui.setup.seerr.SwitchSeerrViewModel
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.toChoice
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay
import timber.log.Timber
import java.util.Locale

@Composable
fun PreferencesContent(
    initialPreferences: AppPreferences,
    preferenceScreenOption: PreferenceScreenOption,
    modifier: Modifier = Modifier,
    viewModel: PreferencesViewModel = hiltViewModel(),
    updateVM: UpdateViewModel = hiltViewModel(),
    seerrVm: SwitchSeerrViewModel = hiltViewModel(),
    bedtimeViewModel: BedtimeViewModel = hiltViewModel(),
    onFocus: (Int, Int) -> Unit = { _, _ -> },
    // Benflix: the Settings page hosts this. New UI 5 (Ben 2026-12-21): one list, the settings changed most first and
    // then every group folded; or, while something is typed in "Find a setting", the settings that match
    hostedFolds: List<SettingsFold>? = null,
    hostedQuery: String? = null,
    /** Light Trails, TV: every group is open in one list, and this tells the page around it which one the remote is in */
    board: SettingsBoard? = null,
) {
    val hosted = hostedFolds != null || hostedQuery != null
    // The groups that are open (by their name), so they are still open when you come back from a setting's own page
    var openFolds by rememberSaveable { mutableStateOf(listOf<Int>()) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val firstFocusRequester = remember { FocusRequester() }
    val lastFocusRequester = remember { FocusRequester() }

    var focusedIndex by rememberSaveable { mutableStateOf(Pair(0, 0)) }
    val state = board?.list ?: rememberLazyListState()
    var preferences by remember { mutableStateOf(initialPreferences) }
    val currentUser by viewModel.currentUser.collectAsState()
    var showPinFlow by remember { mutableStateOf(false) }
    var showVersionDialog by remember { mutableStateOf(false) }
    // Tapping "Installed version" 5 times quickly opens the hidden speed meter
    var versionTaps by remember { mutableStateOf(0) }
    var lastVersionTap by remember { mutableStateOf(0L) }
    var showSpeedMeter by remember { mutableStateOf(false) }
    LaunchedEffect(lastVersionTap) {
        // A single tap (or a few) still opens the version notes, just a moment later
        delay(1_500)
        if (versionTaps in 1..4) showVersionDialog = true
        versionTaps = 0
    }
    val players by viewModel.externalPlayers.collectAsState()
    val serverSupported by viewModel.serverSupported.collectAsState()
    val serverVersionMessage =
        remember(resources, serverSupported) {
            resources.serverSupportedMessage(serverSupported.second, serverSupported.first)
        }

    var cacheUsage by remember { mutableStateOf(CacheUsage(0, 0, 0)) }
    val seerrConnection by viewModel.seerrConnection.collectAsState()
    var seerrDialogMode by remember { mutableStateOf<SeerrDialogMode>(SeerrDialogMode.None) }
    var showQuickConnectDialog by remember { mutableStateOf(false) }
    var showLocaleChoiceDialog by remember { mutableStateOf(false) }
    var showHiddenGenres by remember { mutableStateOf(false) }
    var showHomeRows by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var showParentPin by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.preferenceDataStore.data.collect {
            preferences = it
        }
    }
    var updateCache by remember { mutableStateOf(false) }
    LaunchedEffect(updateCache) {
        val imageUsedMemory = context.imageLoader.memoryCache?.size ?: 0L
        val imageMaxMemory = context.imageLoader.memoryCache?.maxSize ?: 0L
        val imageDisk = context.imageLoader.diskCache?.size ?: 0L
        cacheUsage = CacheUsage(imageUsedMemory, imageMaxMemory, imageDisk)
        updateCache = false
    }

    val updateState by updateVM.state.collectAsState()
    val release = updateState.release
    LaunchedEffect(preferences.updateUrl, preferences.autoCheckForUpdates) {
        if (UpdateChecker.ACTIVE && preferences.autoCheckForUpdates) {
            updateVM.init()
        }
    }

    val movementSounds = false
    val installedVersion = updateVM.currentVersion
    val updateAvailable =
        remember(updateState.release) {
            updateState.release?.version?.isUpdateFor(installedVersion) ?: false
        }

    // Benflix: the screensaver is TV-only, so its settings are hidden on phones
    val isTv = rememberIsTv()
    val currentUserDto by viewModel.currentUserDto.collectAsState()
    // Benflix: admin-only settings (Server page, OMDb key)
    val isAdmin = currentUserDto?.policy?.isAdministrator == true

    // Benflix: settings search (type a word, see every matching setting from all sections)
    var settingsQuery by rememberSaveable { mutableStateOf("") }
    var showSettingsSearch by remember { mutableStateOf(false) }
    val effectiveQuery = hostedQuery ?: settingsQuery
    val showSearchBox = preferenceScreenOption == PreferenceScreenOption.BASIC && !hosted

    fun isShown(pref: AppPreference<AppPreferences, *>): Boolean =
        (isTv || pref != AppPreference.ScreensaverSettings) &&
            (!isTv || pref != AppPreference.MobileDataQualityPref) &&
            (!isTv || pref != AppPreference.HapticsPref) &&
            (isTv || pref != AppPreference.MenuNamesPref) &&
            (!isTv || pref != AppPreference.PhoneAlertsPref) &&
            (isAdmin || pref != AppPreference.ServerPage) &&
            (isAdmin || pref != AppPreference.OmdbKey)

    val searchResults =
        remember(effectiveQuery, preferences, isTv, isAdmin) {
            if (effectiveQuery.isBlank()) {
                null
            } else {
                val all =
                    (basicPreferences + advancedPreferences)
                        .flatMap { group ->
                            group.preferences +
                                group.conditionalPreferences
                                    .filter { it.condition.invoke(preferences) }
                                    .flatMap { it.preferences }
                        }.distinct()
                listOf(
                    PreferenceGroup(
                        title = R.string.benflix_settings_search_results,
                        preferences =
                            all.filter { pref ->
                                isShown(pref) &&
                                    resources.getString(pref.title).contains(effectiveQuery.trim(), ignoreCase = true)
                            },
                    ),
                )
            }
        }

    // Which of the list's groups each fold starts at, so its line is drawn right above it
    val folds = hostedFolds?.takeIf { searchResults == null }
    val foldAt =
        remember(folds) {
            buildMap<Int, SettingsFold> {
                var at = 0
                folds?.forEach { fold ->
                    put(at, fold)
                    at += fold.groups.size
                }
            }
        }
    // The other way round: each of the list's groups' fold, and the last group of each fold
    val foldOf = remember(folds) { folds.orEmpty().flatMap { fold -> fold.groups.map { fold } } }
    val foldEnd = remember(foldOf) { foldOf.withIndex().associate { (i, fold) -> fold.title to i } }
    val prefList =
        when (preferenceScreenOption) {
            PreferenceScreenOption.BASIC -> {
                searchResults ?: folds?.flatMap { it.shownGroups(board != null || it.title in openFolds) }
                    ?: basicPreferences
            }

            PreferenceScreenOption.ADVANCED -> {
                advancedPreferences
            }

            PreferenceScreenOption.EXO_PLAYER -> {
                ExoPlayerPreferences
            }

            PreferenceScreenOption.MPV -> {
                MpvPreferences
            }

            PreferenceScreenOption.SCREENSAVER -> {
                screensaverPreferences
            }

            PreferenceScreenOption.SKIP_SEGMENTS -> {
                SkipSegmentPreferences
            }

            PreferenceScreenOption.EXPERIMENTAL -> {
                experimentalPreferences
            }

            PreferenceScreenOption.HDR_FORMATS -> {
                HdrFormatPreferences
            }
        }
    // Behind the scenes holds several groups, which keep their small grey names
    val severalGroups = folds.orEmpty().filter { it.groups.size > 1 }.flatMap { it.groups }

    if (board != null && folds != null) {
        SideEffect { board.counts = folds.associate { it.title to it.count(preferences, ::isShown) } }
    }

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Forces the animated to trigger
        visible = true
    }

    LaunchedEffect(preferences.playbackPreferences.playerBackend) {
        if (preferences.playbackPreferences.playerBackend == PlayerBackend.MPV) {
            Timber.d("Checking for libmpv")
            try {
                System.loadLibrary("mpv")
                System.loadLibrary("player")
            } catch (ex: UnsatisfiedLinkError) {
                Timber.w(ex, "Could not load libmpv")
                showToast(context, "MPV is not supported on this device")
                viewModel.preferenceDataStore.updateData {
                    it.updatePlaybackPreferences { playerBackend = PlayerBackend.EXO_PLAYER }
                }
            }
        }
    }

    val showUpdate =
        UpdateChecker.ACTIVE &&
            preferenceScreenOption == PreferenceScreenOption.BASIC &&
            preferences.autoCheckForUpdates &&
            updateAvailable &&
            // Benflix: on the Settings page the update is the line in Help
            !hosted

    AnimatedVisibility(
        visible = visible,
        // Benflix: every settings page now fades in (the old slide-in panel was Wholphin's look)
        enter = fadeIn(BenflixMotion.enter()),
        exit = fadeOut(BenflixMotion.exit()),
        modifier = modifier,
    ) {
        LaunchedEffect(Unit) {
            // (while something is typed, the remote stays on "Find a setting")
            if (!hosted || folds != null) focusRequester.tryRequestFocus()
        }
        Column {
            // Benflix: big Benflix-font title on every settings page
            if (folds == null && LocalBoardFoot.current == null) {
                BenflixSettingsTitle(
                    text =
                        if (hosted) {
                            stringResource(R.string.benflix_settings_search_results)
                        } else {
                            stringResource(preferenceScreenOption.benflixPageInfo().title)
                        },
                )
            }
            LazyColumn(
                state = state,
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(0.dp),
                contentPadding = if (LocalBoardFoot.current != null) PaddingValues(bottom = 8.dp) else PaddingValues(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // (counted, so a group on the left knows which line it starts at)
                var at = 0

                fun line(
                    key: Any? = null,
                    content: @Composable () -> Unit,
                ) {
                    at++
                    item(key = key) { content() }
                }
                serverVersionMessage?.let { message ->
                    line {
                        ListItem(
                            selected = false,
                            enabled = true,
                            onClick = {},
                            headlineContent = {
                                PreferenceTitle(message, color = MaterialTheme.colorScheme.error)
                            },
                            modifier = Modifier,
                            scale = ListItemDefaults.scale(focusedScale = 1f),
                        )
                    }
                }
                if (showUpdate) {
                    line {
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused = interactionSource.collectIsFocusedAsState().value
                        val updateFocusRequester = remember { FocusRequester() }
                        LaunchedEffect(Unit) {
                            // Benflix: on the new Settings page focus stays on the section menu
                            // until you move right, so don't pull it into the update
                            if (!hosted && focusedIndex.first == 0 && focusedIndex.second == 0) {
                                // Only re-focus if the user hasn't moved
                                updateFocusRequester.tryRequestFocus()
                            }
                        }
                        ClickPreference(
                            title = stringResource(R.string.install_update),
                            onClick = {
                                if (movementSounds) playOnClickSound(context)
                                viewModel.navigationManager.navigateTo(Destination.UpdateApp)
                            },
                            summary = release?.version?.toString(),
                            interactionSource = interactionSource,
                            modifier =
                                Modifier
                                    .focusRequester(updateFocusRequester)
                                    .focusRequester(firstFocusRequester)
                                    .playSoundOnFocus(movementSounds)
                                    .lazyListWrapScrolling(
                                        state = state,
                                        focused = focused,
                                        isFirst = true,
                                        isLast = false,
                                        firstFocusRequester = firstFocusRequester,
                                        lastFocusRequester = lastFocusRequester,
                                    ),
                        )
                    }
                }

                if (showSearchBox) {
                    line {
                        ClickPreference(
                            title = stringResource(R.string.benflix_settings_search),
                            onClick = { showSettingsSearch = true },
                            summary = settingsQuery.ifBlank { null },
                            onLongClick = { settingsQuery = "" },
                        )
                    }
                    if (searchResults != null && searchResults.first().preferences.isEmpty()) {
                        line {
                            Text(
                                text = stringResource(R.string.benflix_settings_no_results),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp),
                            )
                        }
                    }
                }
                prefList.forEachIndexed { groupIndex, group ->
                    foldAt[groupIndex]?.let { fold ->
                        if (board != null) {
                            board.startOf[fold.title] = at
                            line("fold-${fold.title}") { BoardHead(stringResource(fold.title)) }
                            return@let
                        }
                        // The first one is always open and has a heading; the next ones are lines that fold
                        if (fold.hint == null) {
                            line("fold-${fold.title}") { SettingsBigHeading(stringResource(fold.title)) }
                            return@let
                        }
                        if (groupIndex == foldAt.keys.first { foldAt.getValue(it).hint != null }) {
                            line("fold-rest") { SettingsBigHeading(stringResource(R.string.benflix_settings_rest)) }
                        }
                        line("fold-${fold.title}") {
                            val open = fold.title in openFolds
                            GlowfinListRow(
                                label = stringResource(fold.title),
                                icon = fold.icon,
                                selected = open,
                                labelColor = if (fold.adminOnly) GlowfinAdminYellow else Glowfin.Text,
                                supporting = stringResource(fold.hint),
                                note = fold.note ?: fold.count(preferences, ::isShown).toString(),
                                chevron = true,
                                open = open,
                                onClick = { openFolds = if (open) openFolds - fold.title else openFolds + fold.title },
                            )
                        }
                    }
                    val groupPreferences =
                        (
                            group.preferences +
                                group.conditionalPreferences
                                    .filter { it.condition.invoke(preferences) }
                                    .map { it.preferences }
                                    .flatten()
                        ).filter { isShown(it) }
                    if (groupPreferences.isEmpty()) {
                        if (hosted && searchResults != null) {
                            line {
                                Text(
                                    text = stringResource(R.string.benflix_settings_no_results),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp),
                                )
                            }
                        }
                        return@forEachIndexed
                    }
                    // Benflix: a small grey heading between groups, only when a page has more than one
                    val named = if (folds == null) !hosted && prefList.size > 1 else group in severalGroups
                    if (named) {
                        line {
                            if (LocalBoardFoot.current != null) {
                                BoardHead(stringResource(group.title))
                            } else {
                                BenflixSettingsHeading(stringResource(group.title))
                            }
                        }
                    }
                    groupPreferences.forEachIndexed { prefIndex, pref ->
                        pref as AppPreference<AppPreferences, Any>
                        // The soundbar switch lives in the player too; here it sits with the settings changed most
                        if (isTv && folds != null && groupIndex == 0 && pref == AppPreference.AutoPlayNextUp) {
                            line("surround") {
                                SurroundRow(
                                    benflixSettingCard().then(
                                        board?.let { Modifier.goesLeftTo(it.wordOf(folds.first().title)) } ?: Modifier,
                                    ),
                                )
                            }
                        }
                        // (the Settings page has "Find a setting" above its first line, so Up doesn't jump to the end there)
                        val isFirst = !hosted && groupIndex == 0 && prefIndex == 0 && !showUpdate && !showSearchBox
                        val isLast =
                            !hosted && groupIndex == prefList.lastIndex && prefIndex == groupPreferences.lastIndex
                        line("set-$groupIndex-$prefIndex") {
                            val interactionSource = remember { MutableInteractionSource() }
                            val focused = interactionSource.collectIsFocusedAsState().value
                            val fold = foldOf.getOrNull(groupIndex)
                            val focusModifier =
                                Modifier
                                    .then(
                                        when {
                                            board == null || fold == null -> {
                                                Modifier
                                            }

                                            // (from the left, Right goes to a group's first setting; Left goes back to its name)
                                            prefIndex == 0 && foldAt[groupIndex] === fold -> {
                                                Modifier.focusRequester(board.firstOf(fold.title)).goesLeftTo(board.wordOf(fold.title))
                                            }

                                            else -> {
                                                Modifier.goesLeftTo(board.wordOf(fold.title))
                                            }
                                        },
                                    ).ifElse(
                                        groupIndex == focusedIndex.first && prefIndex == focusedIndex.second,
                                        Modifier.focusRequester(focusRequester),
                                    ).lazyListWrapScrolling(
                                        state,
                                        focused,
                                        isFirst,
                                        isLast,
                                        firstFocusRequester,
                                        lastFocusRequester,
                                    )
                            // Benflix: each setting sits on its own dark card, on every settings page
                            val cardModifier = benflixSettingCard()
                            LaunchedEffect(focused) {
                                if (focused) {
                                    focusedIndex = Pair(groupIndex, prefIndex)
                                    if (fold != null) board?.here = fold.title
                                    if (movementSounds) playOnClickSound(context)
                                    onFocus.invoke(groupIndex, prefIndex)
                                }
                            }
                            // Batch list 3 (L1): a setting that does nothing right now is greyed with why, and skipped
                            val greyWhy = GreyedSettings.why(pref, preferences)
                            if (greyWhy != null) {
                                Box(modifier = cardModifier) { GreyedSetting(stringResource(pref.title), greyWhy) }
                                return@line
                            }
                            Box(modifier = cardModifier) {
                                when (pref) {
                                    AppPreference.InstalledVersion -> {
                                        ClickPreference(
                                            title = stringResource(R.string.installed_version),
                                            onClick = {
                                                val now = System.currentTimeMillis()
                                                versionTaps = if (now - lastVersionTap < 1_500) versionTaps + 1 else 1
                                                lastVersionTap = now
                                                if (versionTaps >= 5) {
                                                    versionTaps = 0
                                                    showSpeedMeter = true
                                                    viewModel.measureServerPing()
                                                }
                                            },
                                            onLongClick = {
                                                viewModel.navigationManager.navigateTo(Destination.Debug)
                                            },
                                            summary = installedVersion.toString(),
                                            interactionSource = interactionSource,
                                            modifier = focusModifier,
                                        )
                                    }

                                    AppPreference.Update -> {
                                        ClickPreference(
                                            title =
                                                if (release != null && updateAvailable) {
                                                    stringResource(R.string.install_update)
                                                } else if (!preferences.autoCheckForUpdates && release == null) {
                                                    stringResource(R.string.check_for_updates)
                                                } else {
                                                    stringResource(R.string.no_update_available)
                                                },
                                            onClick = {
                                                if (movementSounds) playOnClickSound(context)
                                                if (release != null && updateAvailable) {
                                                    release?.let {
                                                        viewModel.navigationManager.navigateTo(
                                                            Destination.UpdateApp,
                                                        )
                                                    }
                                                } else {
                                                    updateVM.init()
                                                }
                                            },
                                            onLongClick = {
                                                if (movementSounds) playOnClickSound(context)
                                                viewModel.navigationManager.navigateTo(Destination.UpdateApp)
                                            },
                                            summary =
                                                if (updateAvailable) {
                                                    release?.version?.let { "Version $it is ready. See what's new and install it" }
                                                } else {
                                                    null
                                                },
                                            interactionSource = interactionSource,
                                            modifier = focusModifier,
                                        )
                                    }

                                    AppPreference.ClearImageCache -> {
                                        val summary =
                                            remember(cacheUsage) {
                                                cacheUsage.let {
                                                    val diskMB =
                                                        it.imageDiskUsed / AppPreference.MEGA_BIT
                                                    val memoryUsedMB =
                                                        it.imageMemoryUsed / AppPreference.MEGA_BIT
                                                    val memoryMaxMB =
                                                        it.imageMemoryMax / AppPreference.MEGA_BIT
                                                    "Disk: ${diskMB}mb, Memory: ${memoryUsedMB}mb/${memoryMaxMB}mb"
                                                }
                                            }
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = {
                                                SingletonImageLoader.get(context).let {
                                                    it.memoryCache?.clear()
                                                    it.diskCache?.clear()
                                                    updateCache = true
                                                }
                                            },
                                            modifier = focusModifier,
                                            summary = summary,
                                            onLongClick = {},
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.SendAppLogs -> {
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = {
                                                viewModel.sendAppLogs()
                                            },
                                            modifier = focusModifier,
                                            summary = pref.summary(context, null),
                                            onLongClick = {},
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    SubtitleSettings.Reset -> {
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = {
                                                viewModel.resetSubtitleSettings()
                                            },
                                            modifier = focusModifier,
                                            summary = pref.summary(context, null),
                                            onLongClick = {},
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.ParentPin -> {
                                        LaunchedEffect(Unit) { bedtimeViewModel.refreshPin() }
                                        val hasParentPin by bedtimeViewModel.hasPin.collectAsState()
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = { showParentPin = true },
                                            modifier = focusModifier,
                                            summary =
                                                stringResource(
                                                    if (hasParentPin) R.string.benflix_parent_pin_on else R.string.benflix_parent_pin_off,
                                                ),
                                            onLongClick = null,
                                            interactionSource = interactionSource,
                                        )
                                        if (showParentPin) {
                                            ParentPinDialog(
                                                hasPin = hasParentPin,
                                                checkPin = bedtimeViewModel::checkPin,
                                                setPin = bedtimeViewModel::setPin,
                                                onDone = { showParentPin = false },
                                            )
                                        }
                                    }

                                    AppPreference.AnimeListPref -> {
                                        com.github.damontecres.wholphin.ui.main.AnimeListSetting(
                                            title = stringResource(pref.title),
                                            modifier = focusModifier,
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.TrailerAppPref -> {
                                        com.github.damontecres.wholphin.ui.components.TrailerAppSetting(
                                            title = stringResource(pref.title),
                                            modifier = focusModifier,
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.PhoneAlertsPref -> {
                                        PhoneAlertsSetting(
                                            title = stringResource(pref.title),
                                            modifier = focusModifier,
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.OmdbKey -> {
                                        OmdbKeySetting(
                                            title = stringResource(pref.title),
                                            modifier = focusModifier,
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.ParentalMore -> {
                                        var showParental by remember { mutableStateOf(false) }
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = { showParental = true },
                                            modifier = focusModifier,
                                            summary = stringResource(R.string.benflix_parental_more_summary),
                                            onLongClick = null,
                                            interactionSource = interactionSource,
                                        )
                                        if (showParental) {
                                            ParentalControlsDialog(
                                                onDismiss = { showParental = false },
                                                viewModel = bedtimeViewModel,
                                            )
                                        }
                                    }

                                    AppPreference.ThingsYouLovePref -> {
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = { viewModel.navigationManager.navigateTo(Destination.ThingsYouLove) },
                                            modifier = focusModifier,
                                            summary = "Pick a few favourites, and your rows fill up with things like them",
                                            onLongClick = null,
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.ThemePref -> {
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = { showTheme = true },
                                            modifier = focusModifier,
                                            summary = "Pick the colours and style of Glowfin",
                                            onLongClick = null,
                                            interactionSource = interactionSource,
                                            value =
                                                preferences.benflixPreferences.look
                                                    .toChoice()
                                                    .title,
                                        )
                                    }

                                    AppPreference.HomeRowsPref -> {
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = { showHomeRows = true },
                                            modifier = focusModifier,
                                            summary = "Pick the rows on Home, Movies, Shows and Anime",
                                            onLongClick = null,
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.HiddenGenresPref -> {
                                        val hiddenCount = HiddenGenres.hidden.size
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = { showHiddenGenres = true },
                                            modifier = focusModifier,
                                            summary =
                                                when (hiddenCount) {
                                                    0 -> "None hidden"
                                                    1 -> "1 genre hidden"
                                                    else -> "$hiddenCount genres hidden"
                                                },
                                            onLongClick = null,
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.ProfilePicturePref -> {
                                        var showPicturePicker by remember { mutableStateOf(false) }
                                        val user = currentUser
                                        com.github.damontecres.wholphin.ui.setup.AvatarChoices
                                            .init(LocalContext.current)
                                        val picked =
                                            user?.id?.let {
                                                com.github.damontecres.wholphin.ui.setup.ProfilePicture
                                                    .picked(it)
                                            }
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = { if (user != null) showPicturePicker = true },
                                            modifier = focusModifier,
                                            summary = picked?.title ?: "Automatic",
                                            onLongClick = null,
                                            interactionSource = interactionSource,
                                        )
                                        if (showPicturePicker && user != null) {
                                            com.github.damontecres.wholphin.ui.setup.AvatarPickerDialog(
                                                userId = user.id,
                                                onPick = { index -> viewModel.pickPicture(index) },
                                                onDismissRequest = { showPicturePicker = false },
                                            )
                                        }
                                    }

                                    AppPreference.ProtectProfilePreference -> {
                                        val summary =
                                            when {
                                                currentUser?.requireLogin == true -> R.string.require_login
                                                currentUser?.hasPin == true -> R.string.require_pin_code
                                                else -> R.string.none
                                            }
                                        ChoicePreference(
                                            title = stringResource(pref.title),
                                            summary = stringResource(summary),
                                            interactionSource = interactionSource,
                                            possibleValues =
                                                listOf(
                                                    stringResource(R.string.none),
                                                    stringResource(R.string.require_pin_code),
                                                    stringResource(R.string.require_login),
                                                ),
                                            selectedIndex =
                                                when {
                                                    currentUser?.requireLogin == true -> ProfileProtection.LOGIN
                                                    currentUser?.hasPin == true -> ProfileProtection.PIN
                                                    else -> ProfileProtection.NONE
                                                }.ordinal,
                                            onValueChange = {
                                                currentUser?.let { user ->
                                                    when (ProfileProtection.entries[it]) {
                                                        ProfileProtection.NONE -> {
                                                            viewModel.removeLoginAndPin(user)
                                                        }

                                                        ProfileProtection.PIN -> {
                                                            showPinFlow = true
                                                        }

                                                        ProfileProtection.LOGIN -> {
                                                            viewModel.setRequireLogin(user)
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = focusModifier,
                                        )
                                    }

                                    AppPreference.SeerrIntegration -> {
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = {
                                                seerrDialogMode =
                                                    when (val conn = seerrConnection.connection) {
                                                        is SeerrConnectionStatus.Error -> {
                                                            SeerrDialogMode.Error(
                                                                conn.server,
                                                                conn.user,
                                                                conn.ex,
                                                            )
                                                        }

                                                        SeerrConnectionStatus.NotConfigured -> {
                                                            SeerrDialogMode.Add
                                                        }

                                                        is SeerrConnectionStatus.Success -> {
                                                            SeerrDialogMode.Remove(
                                                                conn.current,
                                                            )
                                                        }
                                                    }
                                            },
                                            modifier = focusModifier,
                                            summary =
                                                when (seerrConnection.connection) {
                                                    is SeerrConnectionStatus.Error -> {
                                                        stringResource(R.string.voice_error_server)
                                                    }

                                                    SeerrConnectionStatus.NotConfigured -> {
                                                        stringResource(R.string.add_server)
                                                    }

                                                    is SeerrConnectionStatus.Success -> {
                                                        stringResource(R.string.enabled)
                                                    }
                                                },
                                            onLongClick = {},
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.QuickConnect -> {
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = {
                                                if (currentUser != null) {
                                                    showQuickConnectDialog = true
                                                }
                                            },
                                            modifier = focusModifier,
                                            summary = pref.summary(context, null),
                                            onLongClick = {},
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    ScreensaverPreference.Start -> {
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = {
                                                viewModel.screensaverService.start()
                                            },
                                            modifier = focusModifier,
                                            summary = pref.summary(context, null),
                                            onLongClick = {},
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    AppPreference.ExternalPlayerApp -> {
                                        val value = pref.getter.invoke(preferences).toString()
                                        val selectedIndex =
                                            remember(value, players) {
                                                players.indexOfFirstOrNull { it.identifier == value }
                                            } ?: 0
                                        ChoicePreference(
                                            title = stringResource(pref.title),
                                            summary = players[selectedIndex].name,
                                            interactionSource = interactionSource,
                                            possibleValues = players,
                                            labels = players.map { it.name },
                                            selectedIndex = selectedIndex,
                                            onValueChange = { index ->
                                                scope.launch(ExceptionHandler()) {
                                                    val newValue =
                                                        players.getOrNull(index)?.identifier ?: ""
                                                    preferences =
                                                        viewModel.preferenceDataStore.updateData { prefs ->
                                                            pref.setter.invoke(prefs, newValue)
                                                        }
                                                }
                                            },
                                            valueDisplay = { index, item ->
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    if (item.icon != null) {
                                                        Image(
                                                            bitmap = item.icon,
                                                            contentDescription = null,
                                                            modifier = Modifier.width(40.dp),
                                                        )
                                                    }
                                                    Text(item.name)
                                                }
                                            },
                                            modifier = focusModifier,
                                        )
                                    }

                                    AppPreference.UserInterfaceLanguage -> {
                                        val locale =
                                            remember(currentUser?.uiLanguage) {
                                                currentUser?.uiLanguage?.let { Locale.forLanguageTag(it) }
                                                    ?: Locale.getDefault()
                                            }
                                        ClickPreference(
                                            title = stringResource(pref.title),
                                            onClick = {
                                                showLocaleChoiceDialog = true
                                            },
                                            modifier = focusModifier,
                                            summary = locale.getDisplayName(locale),
                                            onLongClick = null,
                                            interactionSource = interactionSource,
                                        )
                                    }

                                    ExperimentalPreference.Enable -> {
                                        var showConfirm by remember { mutableStateOf(false) }
                                        pref as AppSwitchPreference<AppPreferences>
                                        val value = pref.getter.invoke(preferences)
                                        SwitchPreference(
                                            title = stringResource(pref.title),
                                            value = value,
                                            onClick = {
                                                if (value) {
                                                    scope.launch(ExceptionHandler()) {
                                                        preferences =
                                                            viewModel.preferenceDataStore.updateData { prefs ->
                                                                pref.setter.invoke(prefs, false)
                                                            }
                                                    }
                                                } else {
                                                    showConfirm = true
                                                }
                                            },
                                            summaryOn = pref.summaryOn?.let { stringResource(pref.summaryOn) },
                                            summaryOff = pref.summaryOff?.let { stringResource(pref.summaryOff) },
                                        )
                                        if (showConfirm) {
                                            ConfirmDialog(
                                                title = stringResource(R.string.confirm_enable_experimental_title),
                                                body = stringResource(R.string.confirm_enable_experimental_body),
                                                onCancel = { showConfirm = false },
                                                onConfirm = {
                                                    showConfirm = false
                                                    scope.launch(ExceptionHandler()) {
                                                        preferences =
                                                            viewModel.preferenceDataStore.updateData { prefs ->
                                                                pref.setter.invoke(prefs, true)
                                                            }
                                                    }
                                                },
                                            )
                                        }
                                    }

                                    else -> {
                                        val value = pref.getter.invoke(preferences)
                                        ComposablePreference(
                                            preference = pref,
                                            value = value,
                                            onNavigate = viewModel.navigationManager::navigateTo,
                                            onValueChange = { newValue ->
                                                val validation = pref.validate(preferences, newValue)
                                                when (validation) {
                                                    is PreferenceValidation.Invalid -> {
                                                        // TODO?
                                                        com.github.damontecres.wholphin.ui.components.BenflixNotices.pill(
                                                            validation.message,
                                                        )
                                                    }

                                                    PreferenceValidation.Valid -> {
                                                        scope.launch(ExceptionHandler()) {
                                                            preferences =
                                                                viewModel.preferenceDataStore.updateData { prefs ->
                                                                    pref.setter(prefs, newValue)
                                                                }
                                                        }
                                                    }
                                                }
                                            },
                                            interactionSource = interactionSource,
                                            modifier = focusModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    val ends = foldOf.getOrNull(groupIndex)?.takeIf { groupIndex == foldEnd[it.title] }
                    if (board != null && ends != null) {
                        board.moreIn[ends.title].orEmpty().forEach { more ->
                            line("more-${more.title}") {
                                BoardRow(
                                    title = more.title,
                                    value = null,
                                    explain = more.explain,
                                    onClick = more.onClick,
                                    acts = listOf(BoardAct(more.act, onClick = more.onClick)),
                                    modifier = Modifier.goesLeftTo(board.wordOf(ends.title)),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showPinFlow && currentUser != null) {
            currentUser?.let { user ->
                SetPinFlow(
                    currentPin = user.pin,
                    onAddPin = {
                        viewModel.setPin(user, it)
                        showPinFlow = false
                    },
                    onRemovePin = {
                        viewModel.setPin(user, null)
                        showPinFlow = false
                    },
                    onDismissRequest = { showPinFlow = false },
                )
            }
        }
    }

    SeerrDialog(
        seerrDialogMode = seerrDialogMode,
        seerrConnection = seerrConnection,
        onDismissRequest = { seerrDialogMode = SeerrDialogMode.None },
        seerrVm = seerrVm,
    )

    if (showQuickConnectDialog) {
        BenflixQuickConnect(onDismiss = { showQuickConnectDialog = false })
    }
    if (showVersionDialog) {
        LaunchedEffect(Unit) {
            viewModel.fetchReleaseNotes()
        }
        val release by viewModel.releaseNotes.collectAsState()
        ScrollableDialog(
            onDismissRequest = { showVersionDialog = false },
        ) {
            item {
                when (val r = release) {
                    is DataLoadingState.Error -> {
                        ErrorMessage(message = "This setting didn't load. Go back and try again.", exception = r.exception)
                    }

                    DataLoadingState.Pending,
                    DataLoadingState.Loading,
                    -> {
                        LoadingSpinner()
                    }

                    is DataLoadingState.Success<Release> -> {
                        ReleaseNotes(r.data)
                    }
                }
            }
        }
    }
    if (showSpeedMeter) {
        val ping by viewModel.serverPingMs.collectAsState()
        ScrollableDialog(
            onDismissRequest = { showSpeedMeter = false },
        ) {
            item {
                SpeedMeter(ping = ping)
            }
        }
    }
    if (showSettingsSearch) {
        StringInputDialog(
            input =
                StringInput(
                    title = stringResource(R.string.benflix_settings_search),
                    value = settingsQuery,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onSubmit = {},
                ),
            onSave = {
                showSettingsSearch = false
                settingsQuery = it
            },
            onDismissRequest = { showSettingsSearch = false },
        )
    }
    if (showLocaleChoiceDialog) {
        LocaleChoiceDialog(
            onDismissRequest = { showLocaleChoiceDialog = false },
        )
    }
    if (showHomeRows) {
        val userId = currentUser?.id
        if (userId != null) {
            com.github.damontecres.wholphin.ui.door
                .PageRowsDialog(userId = userId, onDismiss = { showHomeRows = false })
        } else {
            showHomeRows = false
        }
    }
    if (showHiddenGenres) {
        HiddenGenresDialog(onDismiss = { showHiddenGenres = false })
    }
    if (showTheme) {
        ThemePickerDialog(
            picked = preferences.benflixPreferences.look,
            onPick = { pick ->
                scope.launch(ExceptionHandler()) {
                    viewModel.preferenceDataStore.updateData { it.updateBenflixPreferences { look = pick } }
                }
            },
            onDismiss = { showTheme = false },
        )
    }
}

@Composable
fun PreferencesPage(
    initialPreferences: AppPreferences,
    preferenceScreenOption: PreferenceScreenOption,
    modifier: Modifier = Modifier,
) {
    // Glass theme (Ben 2026-12-12): no solid page, so the glass colour shows behind Settings
    val glassWash =
        com.github.damontecres.wholphin.ui.theme
            .rememberGlassWashOn()
    Box(
        modifier = if (glassWash) modifier else modifier.background(MaterialTheme.colorScheme.background),
    ) {
        when (preferenceScreenOption) {
            // Benflix: the main Settings page has its own layout (menu on the left on TV)
            PreferenceScreenOption.BASIC -> {
                BenflixSettingsPage(initialPreferences, Modifier.fillMaxSize())
            }

            PreferenceScreenOption.ADVANCED,
            PreferenceScreenOption.EXO_PLAYER,
            PreferenceScreenOption.MPV,
            PreferenceScreenOption.SCREENSAVER,
            PreferenceScreenOption.SKIP_SEGMENTS,
            PreferenceScreenOption.EXPERIMENTAL,
            PreferenceScreenOption.HDR_FORMATS,
            -> {
                // Benflix: the same look as the main Settings page (was Wholphin's side panel)
                BenflixSettingsFrame(
                    info = preferenceScreenOption.benflixPageInfo(),
                    modifier = Modifier.fillMaxSize(),
                ) { contentModifier ->
                    PreferencesContent(
                        initialPreferences,
                        preferenceScreenOption,
                        contentModifier,
                    )
                }
            }
        }
    }
}

data class CacheUsage(
    val imageMemoryUsed: Long,
    val imageMemoryMax: Long,
    val imageDiskUsed: Long,
)

/** The hidden speed meter: a few plain numbers that show where time goes */
@Composable
private fun SpeedMeter(ping: Long?) {
    val context = LocalContext.current
    var lite by remember { mutableStateOf(LiteMode.isOn(context)) }

    // Speed check (Ben 2026-11-18): after each update Android runs the app slower until it has prepared it, which
    // it does while the TV sleeps. This says whether that has happened yet for the version installed now.
    val spedUp by androidx.compose.runtime.produceState<String?>(null) {
        value =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val status =
                        androidx.profileinstaller.ProfileVerifier
                            .getCompilationStatusAsync()
                            .get()
                    when {
                        status.isCompiledWithProfile -> "yes"
                        status.hasProfileEnqueuedForCompilation() -> "not yet (Android does it while the TV sleeps)"
                        else -> "no"
                    }
                }.getOrNull() ?: "unknown"
            }
    }

    fun ms(value: Long?) = value?.let { if (it < 0) "failed" else "$it ms" } ?: "not measured yet"
    val lines =
        listOf(
            "Server reply" to (ping?.let { ms(it) } ?: "measuring..."),
            "Home top rows" to ms(SpeedStats.homeTopRowsMs),
            "Home shown from last time" to if (SpeedStats.homeFromSaved) "yes" else "no",
            "First Clips video" to ms(SpeedStats.clipsFirstMs),
            "Sped up by Android" to (spedUp ?: "checking..."),
            // Speed batch 9 (I5): updates go in already prepared, unless that didn't work once on this device
            "Updates arrive prepared" to
                if (com.github.damontecres.wholphin.services.SpeedUpInstall
                        .isOn(context)
                ) {
                    "on"
                } else {
                    "off on this device"
                },
        )
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(16.dp),
    ) {
        Text(
            text = "Speed meter",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        lines.forEach { (label, value) ->
            Text(
                text = "$label: $value",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = "Under 100 ms reply from Tower is great at home. Over 500 ms means Tower or the Wi-Fi is slow.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchPreference(
            title = "Lite mode",
            value = lite,
            onClick = {
                lite = !lite
                LiteMode.set(context, lite)
            },
            summaryOn = "On: no trailer previews or clip preloading, for slower TVs",
            summaryOff = "Off",
        )
    }
}

/** Whether Dolby sound goes to the soundbar as it is (the same switch as in the player's Settings) */
@Composable
private fun SurroundRow(modifier: Modifier) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(SurroundPassthrough.isOn(context)) }
    SwitchPreference(
        title = stringResource(R.string.surround_passthrough),
        value = on,
        summary = stringResource(R.string.surround_passthrough_summary),
        onClick = {
            SurroundPassthrough.toggle(context)
            on = SurroundPassthrough.isOn(context)
        },
        modifier = modifier,
    )
}
