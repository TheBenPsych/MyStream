package com.github.damontecres.wholphin.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.cards.GridCard
import com.github.damontecres.wholphin.ui.cards.ItemRowTitle
import com.github.damontecres.wholphin.ui.components.BenflixTipId
import com.github.damontecres.wholphin.ui.components.BenflixTipLine
import com.github.damontecres.wholphin.ui.components.SearchEditTextBox
import com.github.damontecres.wholphin.ui.components.rememberContextMenu
import com.github.damontecres.wholphin.ui.components.rememberVoiceSearch
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.detail.CardGrid
import com.github.damontecres.wholphin.ui.detail.CardGridItem
import com.github.damontecres.wholphin.ui.detail.GridItemDetails
import com.github.damontecres.wholphin.ui.detail.livetv.ProgramDialog
import com.github.damontecres.wholphin.ui.door.DoorTab
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.RemoteShortcuts
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import kotlin.time.Duration.Companion.milliseconds

internal const val SEARCH_ROW = 0
internal const val TAB_ROW = SEARCH_ROW + 1
internal const val SEERR_ROW = TAB_ROW + 1
internal const val COMBINED_ROW = SEERR_ROW
internal const val RESULTS_START = SEERR_ROW + 1

/** How long after the last letter the search starts */
private val TYPING_WAIT_TV = 350.milliseconds
private val TYPING_WAIT_PHONE = 250.milliseconds

/** Steady Search: what the Requests search adds to the page (off everywhere else) */
internal data class RequestsSearchLook(
    val on: Boolean = false,
    val read: List<SearchReadAsk> = emptyList(),
    val open: (SearchReadAsk) -> Unit = {},
)

internal val LocalRequestsSearch = androidx.compose.runtime.compositionLocalOf { RequestsSearchLook() }

@Composable
fun SearchPage(
    initialQuery: String,
    userPreferences: UserPreferences,
    modifier: Modifier = Modifier,
    /** Opened from Requests: what you can ask for comes first, books and manga are searched too */
    requests: Boolean = false,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    // Kids can't use Requests, so the Requests search is never on there
    val asking = requests && !com.github.damontecres.wholphin.services.KidsMode.isActive
    viewModel.requestsMode = asking
    val read by viewModel.readAsk.collectAsState()
    val look = remember(asking, read) { RequestsSearchLook(asking, read, viewModel::openReadAsk) }
    androidx.compose.runtime.CompositionLocalProvider(LocalRequestsSearch provides look) {
        SearchPageBody(initialQuery, userPreferences, modifier, viewModel)
    }
}

@Composable
private fun SearchPageBody(
    initialQuery: String,
    userPreferences: UserPreferences,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val state by viewModel.state.collectAsState()
    val foundGames by viewModel.games.collectAsState()
    val musicAsk by viewModel.musicAsk.collectAsState()
    val musicNote by viewModel.musicNote.collectAsState()
    LaunchedEffect(musicNote) {
        musicNote?.let {
            com.github.damontecres.wholphin.ui.components.BenflixNotices
                .pill(it)
            viewModel.musicNote.value = null
        }
    }
    val programDialogState by viewModel.programDialogState.collectAsState()

    // Start with current preferences, but collect updates when view options change
    val prefs =
        viewModel.userPreferencesService.flow
            .collectAsState(userPreferences)
            .value.appPreferences.interfacePreferences.searchPreferences
    // Benflix redesign: results are always the rows (one combined search)
    val combinedMode = true
    val voiceSearchButtonVisible = prefs.showVoiceSearchButton

    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val focusRequesters =
        remember(state.includedSearchableTypes.size) { List(RESULTS_START + state.includedSearchableTypes.size) { FocusRequester() } }

    val seerrActive by viewModel.seerrActive.collectAsState()
    var showViewOptions by rememberSaveable { mutableStateOf(false) }
    var showFilterTypeDialog by rememberSaveable { mutableStateOf(false) }
    var searchClicked by rememberSaveable(query) { mutableStateOf(false) }
    var immediateSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var showProgramDialog by remember { mutableStateOf(false) }

    // Landing on a finished name shows its results (the box keeps what was typed)
    var trying by remember { mutableStateOf<String?>(null) }

    val position by viewModel.position.collectAsState()

    fun setPosition(pos: RowColumn) {
        Timber.v("pos=%s", pos)
        viewModel.position.value = pos
    }

    val contextMenu = rememberContextMenu(userPreferences, viewModel)

    LifecycleResumeEffect(Unit) {
        onPauseOrDispose {
            viewModel.voiceInputManager.stopListening()
        }
    }

    val isTv = rememberIsTv()

    fun triggerImmediateSearch(searchQuery: String) {
        immediateSearchQuery = searchQuery
        searchClicked = true
        viewModel.search(searchQuery, combinedMode)
    }

    LaunchedEffect(query, combinedMode) {
        when {
            immediateSearchQuery == query -> {
                immediateSearchQuery = null
            }

            else -> {
                // Search speed (Ben 2026-11-21): this wait was 750. Older searches are stopped when a new letter
                // comes, so a short wait is safe; TVs wait a touch longer because remote typing is slower
                delay(if (isTv) TYPING_WAIT_TV else TYPING_WAIT_PHONE)
                viewModel.search(query, combinedMode, keepShowing = true)
            }
        }
    }
    val searchContext = LocalContext.current
    val onClickItem = { _: Int, item: BaseItem ->
        Timber.v("Clicked %s, type=%s", item.id, item.type)
        RecentSearches.add(searchContext, viewModel.recentAccount, query)
        if (item.type == BaseItemKind.TV_PROGRAM || item.type == BaseItemKind.PROGRAM || item.type == BaseItemKind.LIVE_TV_PROGRAM) {
            viewModel.fetchProgramForDialog(item.id)
            showProgramDialog = true
        } else {
            viewModel.navigationManager.navigateTo(item.destination())
        }
    }
    val onLongClickItem = { rowIndex: Int, index: Int, item: BaseItem ->
        setPosition(RowColumn(rowIndex, index))
        contextMenu.showContextMenu(index, item)
    }
    val onPlayItem = { _: Int, item: BaseItem ->
        viewModel.navigationManager.navigateTo(Destination.Playback(item))
    }

    val onClickDiscover = { _: Int, item: DiscoverItem ->
        RecentSearches.add(searchContext, viewModel.recentAccount, query)
        val dest =
            if (item.jellyfinItemId != null && item.type.baseItemKind != null) {
                Destination.MediaItem(
                    itemId = item.jellyfinItemId,
                    type = item.type.baseItemKind,
                )
            } else {
                Destination.DiscoveredItem(item)
            }
        viewModel.navigationManager.navigateTo(dest)
    }

    val positionCallback = { _: Int, _: Int -> }

    LaunchedEffect(
        searchClicked,
        state,
        combinedMode,
        seerrActive,
    ) {
        if (!searchClicked || position.row > TAB_ROW) return@LaunchedEffect
        // Trying a finished name on TV: focus stays on the name
        if (trying != null) return@LaunchedEffect

        withContext(WholphinDispatchers.IO) {
            // Pressing a recent search or a finished name: once the results are in, go to the first one
            val result = state.combinedResults
            if (result is SearchResult.Success || result is SearchResult.SuccessSeerr) {
                onMain {
                    // Only once per press. It used to run again every time more results joined in (music, Ask
                    // for it) and every time you came back to Search (after a title or a video), pulling the
                    // remote off the letters or the card you came back to.
                    if (focusRequesters.getOrNull(COMBINED_ROW)?.tryRequestFocus() == true) searchClicked = false
                }
            }
        }
    }

    // ---- Glowfin new look (Ben picked 2026-11-22) ----
    val suggestions by viewModel.suggestions.collectAsState()
    val foundBooks by viewModel.books.collectAsState()
    LaunchedEffect(trying) {
        val t = trying ?: return@LaunchedEffect
        delay(300.milliseconds)
        viewModel.search(t, combinedMode, preview = true, keepShowing = true)
    }
    val pickSuggestion = { name: String ->
        trying = null
        query = name
        RecentSearches.add(searchContext, viewModel.recentAccount, name)
        triggerImmediateSearch(name)
    }
    var recent by remember(viewModel.recentAccount, query.isBlank()) {
        mutableStateOf(RecentSearches.get(searchContext, viewModel.recentAccount))
    }
    val removeRecent = { text: String ->
        RecentSearches.remove(searchContext, viewModel.recentAccount, text)
        recent = RecentSearches.get(searchContext, viewModel.recentAccount)
    }
    // Browse genres and moods: moods, genres, channel types, consoles and Watch in order, on their own page
    var browsing by rememberSaveable { mutableStateOf(false) }

    // The kind pills beside the box (Everything, Movies 6, ...); the picked one shows only that kind
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var kinds by remember { mutableStateOf<List<SearchKind>>(emptyList()) }
    var kindQuery by rememberSaveable { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (kindQuery != query) {
            kindQuery = query
            kind = null
        }
    }

    // Back from a title lands on the same result, with the letters still tucked away
    var restoreKey by remember {
        mutableStateOf(viewModel.lastOpened?.takeIf { viewModel.resultsWereFocused && query.isNotBlank() })
    }
    LaunchedEffect(Unit) {
        delay(RESTORE_GIVE_UP_MS)
        restoreKey = null
    }
    // TV: in the results, the letters tuck away and the result you're on fills the screen
    var inResults by remember { mutableStateOf(restoreKey != null) }
    val tucked = isTv && inResults && query.isNotBlank() && !browsing
    var focused by remember { mutableStateOf<SearchFocus?>(null) }
    var shown by remember { mutableStateOf<SearchFocus?>(null) }
    LaunchedEffect(Unit) {
        // Only once you stop moving (like Home), so moving along a row stays smooth on the weak TVs
        snapshotFlow { focused }.collectLatest { f ->
            if (f == null) return@collectLatest
            if (shown != null) delay(PREVIEW_DELAY_MS)
            shown = f
        }
    }

    val letters = remember { LetterLineState() }
    var focusLetters by remember { mutableIntStateOf(0) }
    LaunchedEffect(focusLetters) {
        if (focusLetters == 0) return@LaunchedEffect
        delay(LETTERS_BACK_MS)
        letters.focusLast()
    }
    val untuck: () -> Unit = {
        inResults = false
        focusLetters += 1
    }
    // The mic is the first key (left out when this device can't listen or it's turned off in the view options)
    val voice =
        rememberVoiceSearch(
            onSpeechResult = { spoken ->
                trying = null
                query = spoken
                triggerImmediateSearch(spoken)
            },
            voiceInputManager = viewModel.voiceInputManager,
        )?.takeIf { voiceSearchButtonVisible }
    // The remote's own search/mic button talks too
    val latestVoice by rememberUpdatedState(voice)
    DisposableEffect(Unit) {
        RemoteShortcuts.onSearchKeyHere = { latestVoice?.invoke() }
        onDispose { RemoteShortcuts.onSearchKeyHere = null }
    }

    // Ben's rule: Search opens on the letters (the letters line itself sends the focus on to the A, or the key you
    // were last on, whenever the focus comes into it from somewhere else, see LetterLine)
    var pageHasFocus by remember { mutableStateOf(false) }
    var resultsFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (restoreKey != null) {
            // Back from a title: the row puts the focus back on the card. If it can't, the letters come back.
            val openedAt = android.os.SystemClock.uptimeMillis()
            delay(RESTORE_GIVE_UP_MS)
            // Ben 2026-12-01: after watching something, Search could come back with the letters tucked away and
            // the remote on nothing (or on the small box) when the card couldn't be found in time on the TV. If
            // the remote isn't in the results by now and you haven't pressed anything, the letters come back.
            val untouched =
                com.github.damontecres.wholphin.ui.util.LastRemoteKey.pressAt < openedAt
            if (isTv && (!pageHasFocus || (!resultsFocused && untouched))) untuck()
            return@LaunchedEffect
        }
        delay(FIRST_FOCUS_MS)
        // Phones: only an empty Search puts you in the box. Coming back with results (from a title, or after
        // watching) used to pop the phone's keyboard up over them every time.
        if (isTv) {
            letters.focusLast()
        } else if (query.isBlank()) {
            focusRequesters.getOrNull(SEARCH_ROW)?.tryRequestFocus()
        }
    }
    val typed = { text: String ->
        trying = null
        query = text
    }

    val searchBox: @Composable (Modifier) -> Unit = { boxModifier ->
        // Phones: type straight into the box with the phone's own keyboard
        val textFieldFocusRequester = remember { FocusRequester() }
        Row(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                boxModifier
                    .focusRequester(focusRequesters[SEARCH_ROW])
                    .focusProperties { onEnter = { textFieldFocusRequester.tryRequestFocus() } }
                    .focusGroup(),
        ) {
            SearchEditTextBox(
                value = query,
                onValueChange = typed,
                onSearchClick = {
                    keyboardController?.hide()
                    triggerImmediateSearch(query)
                },
                placeholder = {
                    Text(
                        text =
                            if (com.github.damontecres.wholphin.services.KidsMode.isActive) {
                                "Movies and shows"
                            } else {
                                "Movies, shows, music, books"
                            },
                        color = BenflixColors.Muted,
                        fontSize = BenflixType.body,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                modifier =
                    Modifier
                        .weight(1f)
                        .focusRequester(textFieldFocusRequester),
            )
            if (voice != null) {
                MicPill(onClick = voice, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
    val results: @Composable (Modifier) -> Unit = { resultsModifier ->
        Box(modifier = resultsModifier) {
            if (query.isBlank()) return@Box
            SearchCombinedResults(
                result = state.combinedResults,
                askFor = (state.seerrResults as? SearchResult.SuccessSeerr)?.items.orEmpty(),
                didYouMean = state.didYouMean,
                plainWords = state.plainWords,
                games = foundGames,
                books = foundBooks,
                onClickBook = {
                    RecentSearches.add(searchContext, viewModel.recentAccount, query)
                    viewModel.navigationManager.navigateTo(Destination.BookTitle(it.id))
                },
                musicAsk = musicAsk,
                onAskMusic = { item, kind -> viewModel.askForMusic(item, kind) },
                query = query,
                onClickGame = { game ->
                    RecentSearches.add(searchContext, viewModel.recentAccount, query)
                    val dest = game.destination
                    if (dest != null) {
                        viewModel.navigationManager.navigateTo(dest)
                    } else {
                        com.github.damontecres.wholphin.ui.games.PendingGameOpen.id = game.romId
                        viewModel.navigationManager.navigateTo(Destination.Games)
                    }
                },
                focusRequester = focusRequesters[COMBINED_ROW],
                onClickItem = onClickItem,
                onLongClickItem = { index, item ->
                    onLongClickItem(COMBINED_ROW, index, item)
                },
                onPlayItem = onPlayItem,
                onClickPosition = { setPosition(it) },
                onClickDiscover = onClickDiscover,
                positionCallback = positionCallback,
                kind = kind,
                onKinds = { kinds = it },
                onFocusResult = { focused = it },
                restoreKey = restoreKey,
                onRestored = { restoreKey = null },
                onOpened = {
                    viewModel.lastOpened = it
                    viewModel.resultsWereFocused = isTv
                },
                onDidYouMean = { name ->
                    keyboardController?.hide()
                    pickSuggestion(name)
                },
                modifier = Modifier.fillMaxSize(),
            )
            // Find it or ask for it (Ben 2026-12-12): when Requests can't be reached, say so (it used to look the
            // same as there being nothing to ask for)
            if (state.askFailed && !com.github.damontecres.wholphin.services.KidsMode.isActive) {
                Text(
                    text = "Couldn't reach Requests just now, so things to ask for aren't showing. Search again in a moment.",
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.small,
                    maxLines = 2,
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                            .background(Glowfin.Deep, BenflixShapes.Card)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
    val kindPills: @Composable (Modifier) -> Unit = { pillsModifier ->
        if (kinds.size > 1 || kind != null) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 8.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                contentPadding = PaddingValues(horizontal = if (isTv) 0.dp else 16.dp),
                modifier = pillsModifier,
            ) {
                item(key = "all") {
                    DoorTab(label = "Everything", selected = kind == null, wide = isTv, onClick = { kind = null })
                }
                items(kinds, key = { it.key }) { k ->
                    DoorTab(
                        label = "${k.label} ${k.count}",
                        selected = kind == k.key,
                        wide = isTv,
                        onClick = { kind = k.key },
                    )
                }
            }
        }
    }
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .onFocusChanged {
                    pageHasFocus = it.hasFocus
                }.onPreviewKeyEvent { event ->
                    // TV: a keyboard, or the remote's number buttons, type straight into the box
                    if (!isTv || browsing || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val native = event.nativeKeyEvent
                    val c = native.unicodeChar.toChar()
                    when {
                        native.keyCode == android.view.KeyEvent.KEYCODE_DEL -> {
                            typed(query.dropLast(1))
                            true
                        }

                        native.unicodeChar != 0 && (c.isLetterOrDigit() || (c == ' ' && query.isNotEmpty())) -> {
                            typed(query + c.lowercaseChar())
                            true
                        }

                        else -> {
                            false
                        }
                    }
                },
    ) {
        if (browsing) {
            BackHandler { browsing = false }
            val browseFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                delay(FIRST_FOCUS_MS)
                browseFocus.tryRequestFocus()
            }
            Column(Modifier.fillMaxSize().padding(top = LocalTopBarOverlap.current)) {
                Text(
                    text = "Browse genres and moods",
                    color = BenflixColors.Text,
                    fontSize = BenflixType.rowName,
                    fontWeight = if (GlowfinTheme.calm) FontWeight.Medium else FontWeight.ExtraBold,
                    modifier = Modifier.padding(start = 24.dp, bottom = 6.dp),
                )
                SearchStart(
                    navigationManager = viewModel.navigationManager,
                    account = viewModel.recentAccount,
                    onClickRecent = {},
                    showRecent = false,
                    showPopular = false,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .focusRequester(browseFocus)
                            .focusGroup(),
                )
            }
        } else if (isTv) {
            BackHandler(tucked) { untuck() }
            val resultsEntry = remember { FocusRequester() }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val linesTop = BOX_TOP + PILL_HEIGHT + 10.dp
                val resultsTop = if (tucked) linesTop + INFO_LINE + 4.dp else linesTop + KEY_HEIGHT + 8.dp + LINE_HEIGHT + 14.dp
                val top = shown
                if (tucked && top != null) {
                    // Steady Search (Ben 2026-12-09): one quiet line says what you're on, so two whole rows fit under
                    // it (the big picture top left room for one, and the rows jumped when it came and went)
                    SearchInfoLine(
                        focus = top,
                        modifier =
                            Modifier
                                .padding(start = BenflixSpace.tvEdge, end = BenflixSpace.tvEdge, top = linesTop)
                                .height(INFO_LINE),
                    )
                }
                // The box (and, in the results, the kind pills beside it) in the header's own row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = BenflixSpace.tvEdge, end = CLOCK_ROOM, top = BOX_TOP)
                            // The tab bar rule: with results showing, Down from the box or the kind pills goes into them
                            .tabLineDown(if (tucked) resultsEntry else null)
                            .onPreviewKeyEvent { event ->
                                // Up from the box or the kind pills brings the letters back
                                if (tucked && event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                                    untuck()
                                    true
                                } else {
                                    false
                                }
                            },
                ) {
                    if (tucked) {
                        SearchPill(query = query, small = true, onClick = untuck, modifier = Modifier.width(SMALL_BOX))
                        kindPills(Modifier.weight(1f))
                    } else {
                        SearchPill(query = query, modifier = Modifier.widthIn(max = BIG_BOX).fillMaxWidth())
                    }
                }
                if (!tucked) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(start = BenflixSpace.tvEdge, end = BenflixSpace.tvEdge, top = linesTop)
                                .onFocusChanged { if (it.hasFocus) inResults = false },
                    ) {
                        // Batch list 3 (L2): letters that can't come next in any name on Glowfin are faded
                        var liveLetters by remember { mutableStateOf<Set<Char>?>(null) }
                        LaunchedEffect(query) {
                            liveLetters =
                                if (query.isBlank()) {
                                    null
                                } else {
                                    com.github.damontecres.wholphin.util.FuzzyTitles.nextLetters(
                                        viewModel.api,
                                        viewModel.recentAccount?.toUUIDOrNull(),
                                        query,
                                    )
                                }
                        }
                        LetterLine(
                            query = query,
                            onQueryChange = typed,
                            onMic = voice,
                            state = letters,
                            liveLetters = liveLetters,
                        )
                        if (query.isBlank()) {
                            RecentLine(
                                recent = recent,
                                onPick = { text ->
                                    query = text
                                    RecentSearches.add(searchContext, viewModel.recentAccount, text)
                                    triggerImmediateSearch(text)
                                },
                                onRemove = removeRecent,
                                onBrowse = { browsing = true },
                                modifier = Modifier.height(LINE_HEIGHT),
                            )
                        } else {
                            FinishedNamesLine(
                                query = query,
                                names = suggestions.take(MAX_NAMES),
                                // Steady Search (Ben 2026-12-09: "once I scroll down it changes and removed tons of
                                // what it was showing"): landing on a name no longer swaps the results to that
                                // name. Results only change when the words in the box change; OK puts a name there.
                                onPick = pickSuggestion,
                                modifier = Modifier.height(LINE_HEIGHT),
                            )
                        }
                    }
                    if (query.isBlank()) {
                        // Find it or ask for it (Ben 2026-12-12): one Popular on Glowfin row instead of an empty page
                        LaunchedEffect(Unit) { viewModel.loadPopular() }
                        val popular by viewModel.popular.collectAsState()
                        if (popular.isNotEmpty()) {
                            SearchPopularRow(
                                titles = popular,
                                onClick = { onClickItem(0, it) },
                                modifier = Modifier.fillMaxWidth().padding(top = resultsTop),
                            )
                        } else {
                            Text(
                                text = "Results show here as you type",
                                color = if (GlowfinTheme.calm) Glowfin.Dim else BenflixColors.Text.copy(alpha = .55f),
                                fontSize = BenflixType.lead,
                                fontWeight = if (GlowfinTheme.calm) FontWeight.Normal else FontWeight.SemiBold,
                                modifier = Modifier.padding(start = BenflixSpace.tvEdge, top = resultsTop + 40.dp),
                            )
                        }
                        PhoneTypeHint(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 18.dp))
                    }
                }
                results(
                    Modifier
                        .fillMaxSize()
                        .padding(top = resultsTop)
                        .focusRequester(resultsEntry)
                        .onFocusChanged {
                            resultsFocused = it.hasFocus
                            if (it.hasFocus) inResults = true
                        },
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(top = LocalTopBarOverlap.current),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                searchBox(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp))
                BenflixTipLine(tip = BenflixTipId.SEARCH, modifier = Modifier.padding(horizontal = 16.dp))
                if (query.isBlank()) {
                    // Your recent searches and the Browse pill, then what's popular (Easier to use 10)
                    RecentLine(
                        recent = recent,
                        onPick = { text ->
                            query = text
                            RecentSearches.add(searchContext, viewModel.recentAccount, text)
                            keyboardController?.hide()
                            triggerImmediateSearch(text)
                        },
                        onRemove = removeRecent,
                        onBrowse = { browsing = true },
                        edge = 16.dp,
                        modifier = Modifier.height(LINE_HEIGHT),
                    )
                } else {
                    if (suggestions.isNotEmpty()) {
                        SuggestionChips(
                            query = query,
                            suggestions = suggestions,
                            onPick = { name ->
                                keyboardController?.hide()
                                pickSuggestion(name)
                            },
                        )
                    }
                    kindPills(Modifier.fillMaxWidth())
                }
                if (query.isBlank()) {
                    LaunchedEffect(Unit) { viewModel.loadPopular() }
                    val popular by viewModel.popular.collectAsState()
                    if (popular.isNotEmpty()) {
                        SearchPopularWall(
                            titles = popular,
                            onClick = { onClickItem(0, it) },
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                } else {
                    results(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        contextMenu.Compose()
    }
    if (showViewOptions) {
        SearchViewOptionsDialog(
            combinedResults = combinedMode,
            onCombinedResultsChange = viewModel::setCombinedResults,
            voiceSearchButtonVisible = voiceSearchButtonVisible,
            onVoiceSearchButtonVisibleChange = viewModel::setVoiceSearchButtonVisible,
            onClickFilterTypes = { showFilterTypeDialog = true },
            onDismissRequest = { showViewOptions = false },
        )
    }

    if (showFilterTypeDialog) {
        SearchTypeOptionsDialog(
            onDismissRequest = { showFilterTypeDialog = false },
            searchableTypes = state.possibleSearchableTypes,
            excludedSearchableTypes = state.excludedSearchableTypes,
            discoverAvailable = seerrActive,
            discoverEnabled = state.discoverEnabled,
            onClick = viewModel::onClickExcludeSearchableType,
            onClickDiscover = viewModel::onClickExcludeDiscover,
        )
    }

    if (showProgramDialog) {
        val onDismissRequest = { showProgramDialog = false }
        ProgramDialog(
            state = programDialogState.loading,
            canRecord = false, // Glowfin: no recording (Ben 2026-12-07)
            onDismissRequest = onDismissRequest,
            onWatch = {
                onDismissRequest.invoke()
                val channelId = it.data.channelId
                if (channelId != null) {
                    viewModel.navigationManager.navigateTo(
                        Destination.Playback(
                            itemId = channelId,
                            positionMs = 0L,
                        ),
                    )
                } else {
                    com.github.damontecres.wholphin.ui.components.BenflixNotices
                        .pill("Program has no channel ID")
                }
            },
            onRecord = { program, series ->
                viewModel.record(
                    programId = program.id,
                    series = series,
                )
                onDismissRequest.invoke()
            },
            onCancelRecord = { program, series ->
                viewModel.cancelRecording(
                    series = series,
                    timerId = if (series) program.data.seriesTimerId else program.data.timerId,
                )
                onDismissRequest.invoke()
            },
        )
    }
}

/** TV, in the results: one line with the name of the result you're on and its facts ("Movie · 2001") */
@Composable
private fun SearchInfoLine(
    focus: SearchFocus,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        Text(
            text = focus.name,
            color = BenflixColors.Text,
            fontSize = BenflixType.lead,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        val fromRequests = LocalRequestsSearch.current.on
        val words =
            listOfNotNull(
                focus.facts.takeIf { it.isNotBlank() },
                when {
                    // The Requests search says when a title is already here
                    !focus.ask -> if (fromRequests && focus.item != null) "On Glowfin · OK to open it" else null

                    focus.asked -> "Asked for, on its way"

                    else -> "Not on Glowfin yet · OK to ask for it"
                },
            ).joinToString(" · ")
        if (words.isNotBlank()) {
            Text(text = words, color = BenflixColors.Soft, fontSize = BenflixType.small, maxLines = 1)
        }
    }
}

@Composable
fun SearchCombinedResults(
    result: SearchResult,
    focusRequester: FocusRequester,
    onClickItem: (Int, BaseItem) -> Unit,
    onLongClickItem: (Int, BaseItem) -> Unit,
    onPlayItem: (Int, BaseItem) -> Unit,
    onClickPosition: (RowColumn) -> Unit,
    onClickDiscover: (Int, DiscoverItem) -> Unit,
    positionCallback: (columns: Int, position: Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Benflix redesign: the library results show as door columns, with these titles in Ask for it */
    askFor: List<DiscoverItem>? = null,
    didYouMean: String? = null,
    games: List<SearchGame> = emptyList(),
    onClickGame: (SearchGame) -> Unit = {},
    plainWords: String? = null,
    musicAsk: List<SearchMusicAsk> = emptyList(),
    onAskMusic: (SearchMusicAsk, String) -> Unit = { _, _ -> },
    query: String = "",
    books: List<BookTile> = emptyList(),
    onClickBook: (BookTile) -> Unit = {},
    kind: String? = null,
    onKinds: (List<SearchKind>) -> Unit = {},
    onFocusResult: (SearchFocus) -> Unit = {},
    restoreKey: String? = null,
    onRestored: () -> Unit = {},
    onOpened: (String) -> Unit = {},
    onDidYouMean: (String) -> Unit = {},
) {
    if (askFor != null &&
        result is SearchResult.Success &&
        (result.items.isNotEmpty() || askFor.isNotEmpty() || games.isNotEmpty() || musicAsk.isNotEmpty() || books.isNotEmpty())
    ) {
        val items = remember(result) { result.items.filterNotNull() }
        SearchDoorResults(
            items = items,
            askFor = askFor,
            focusRequester = focusRequester,
            onClickItem = { onClickItem(items.indexOf(it), it) },
            onClickAsk = { onClickDiscover(0, it) },
            didYouMean = didYouMean,
            games = games,
            onClickGame = onClickGame,
            plainWords = plainWords,
            musicAsk = musicAsk,
            onAskMusic = onAskMusic,
            query = query,
            books = books,
            onClickBook = onClickBook,
            kind = kind,
            onKinds = onKinds,
            onFocusResult = onFocusResult,
            restoreKey = restoreKey,
            onRestored = onRestored,
            onOpened = onOpened,
            onDidYouMean = onDidYouMean,
            modifier = modifier,
        )
        return
    }
    when (result) {
        SearchResult.NoQuery -> {}

        SearchResult.Searching -> {
            if (!KidsLook.on) {
                // Calm Q9 (Ben 2026-12-02): grey shapes of the rows show at once, no spinner, no words (like Home)
                SearchWaitingRows(modifier)
            } else {
                SearchResultPlaceholder(
                    title = stringResource(R.string.results),
                    message = stringResource(R.string.searching),
                    modifier = modifier.padding(16.dp),
                )
            }
        }

        is SearchResult.Error -> {
            SearchResultPlaceholder(
                title = stringResource(R.string.results),
                message = stringResource(R.string.search_failed),
                messageColor = MaterialTheme.colorScheme.error,
                modifier = modifier.padding(16.dp),
            )
        }

        is SearchResult.Success -> {
            if (result.items.isEmpty()) {
                SearchResultPlaceholder(
                    title = stringResource(R.string.results),
                    message = stringResource(R.string.no_results),
                    modifier = modifier.padding(16.dp),
                )
            } else {
                SearchGrid(
                    items = result.items,
                    focusRequester = focusRequester,
                    onClickItem = onClickItem,
                    onLongClickItem = onLongClickItem,
                    onPlayItem = onPlayItem,
                    onClickPosition = onClickPosition,
                    positionCallback = positionCallback,
                    cardContent = { details ->
                        GridCard(
                            item = details.item,
                            onClick = details.onClick,
                            onLongClick = details.onLongClick,
                            modifier = details.mod,
                            fillWidth = details.widthPx,
                        )
                    },
                    modifier = modifier,
                )
            }
        }

        is SearchResult.SuccessSeerr -> {
            if (result.items.isEmpty()) {
                SearchResultPlaceholder(
                    title = stringResource(R.string.results),
                    message = stringResource(R.string.no_results),
                    modifier = modifier.padding(16.dp),
                )
            } else {
                SearchGrid(
                    items = result.items,
                    focusRequester = focusRequester,
                    onClickItem = onClickDiscover,
                    onLongClickItem = { _, _ -> },
                    onPlayItem = { _, _ -> },
                    onClickPosition = onClickPosition,
                    positionCallback = positionCallback,
                    cardContent = { details ->
                        DiscoverItemCard(
                            item = details.item,
                            onClick = details.onClick,
                            onLongClick = details.onLongClick,
                            modifier = details.mod,
                        )
                    },
                    modifier = modifier,
                )
            }
        }
    }
}

@Composable
private fun <T : CardGridItem> SearchGrid(
    items: List<T?>,
    focusRequester: FocusRequester,
    onClickItem: (Int, T) -> Unit,
    onLongClickItem: (Int, T) -> Unit,
    onPlayItem: (Int, T) -> Unit,
    onClickPosition: (RowColumn) -> Unit,
    cardContent: @Composable (GridItemDetails<T>) -> Unit,
    positionCallback: (columns: Int, position: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(0.dp),
        modifier = modifier,
    ) {
        ItemRowTitle(stringResource(R.string.results))

        CardGrid(
            pager = items,
            onClickItem = { index, item ->
                onClickPosition.invoke(RowColumn(COMBINED_ROW, index))
                onClickItem.invoke(index, item)
            },
            onLongClickItem = onLongClickItem,
            onClickPlay = { index, item ->
                onClickPosition.invoke(RowColumn(COMBINED_ROW, index))
                onPlayItem.invoke(index, item)
            },
            letterPosition = { -1 },
            gridFocusRequester = focusRequester,
            showJumpButtons = false,
            showLetterButtons = false,
            positionCallback = positionCallback,
            modifier = Modifier.fillMaxSize(),
            cardContent = cardContent,
        )
    }
}

/** Calm Q9: two grey rows in the results' own shape while the first answer comes back */
@Composable
private fun SearchWaitingRows(modifier: Modifier = Modifier) {
    val isTv = rememberIsTv()
    val shape = BenflixShapes.Card
    val (w, h) = if (isTv) 120.dp to 180.dp else 100.dp to 150.dp
    Column(
        verticalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 16.dp),
        modifier = modifier.padding(top = 8.dp).clipToBounds(),
    ) {
        repeat(2) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = if (isTv) BenflixSpace.tvEdge else 16.dp),
            ) {
                Box(Modifier.size(width = 120.dp, height = 16.dp).background(BenflixColors.Raised, BenflixShapes.Card))
                Row(horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 10.dp)) {
                    repeat(8) { Box(Modifier.size(width = w, height = h).background(BenflixColors.Raised, shape)) }
                }
            }
        }
    }
}

@Composable
fun SearchResultPlaceholder(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    messageColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.padding(bottom = 32.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = messageColor,
        )
    }
}

/** Glowfin new look (Search, TV), at the TCL's 960 by 540 */
private val BOX_TOP = 22.dp

/** Steady Search: the height of the one line that names the result you're on */
private val INFO_LINE = 26.dp
private val BIG_BOX = 500.dp
private val SMALL_BOX = 190.dp

/** Room left at the top right for the header's clock */
private val CLOCK_ROOM = 184.dp
private const val TOP_SHARE = 0.52f

/** Calm Q3: one result row's height (name line, poster, gaps), and how much of the next row peeks in under it */
private val SEARCH_ROW_BLOCK = 226.dp
private val SEARCH_ROW_PEEK = 54.dp

private const val MAX_NAMES = 6
private const val PREVIEW_DELAY_MS = 250L
private const val FIRST_FOCUS_MS = 60L
private const val LETTERS_BACK_MS = 50L
private const val RESTORE_GIVE_UP_MS = 2_500L
