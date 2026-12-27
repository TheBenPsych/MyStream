package com.github.damontecres.wholphin.ui.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.VoiceInputManager
import com.github.damontecres.wholphin.ui.components.rememberVoiceSearch
import com.github.damontecres.wholphin.ui.detail.livetv.ProgramDialog
import com.github.damontecres.wholphin.ui.discover.AskInPlace
import com.github.damontecres.wholphin.ui.games.PendingGameOpen
import com.github.damontecres.wholphin.ui.music.SongMenu
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.RemoteShortcuts
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jellyfin.sdk.model.api.BaseItemKind

/**
 * The one Search (Ben 2026-12-26): finds what is on Glowfin and what can be asked for, books and manga too. This part
 * holds the typed word and what opens on top of the page; [SearchTv] and [SearchPhone] draw it.
 */
@Composable
fun SearchPage(
    initialQuery: String,
    @Suppress("UNUSED_PARAMETER") userPreferences: UserPreferences,
    modifier: Modifier = Modifier,
    /** Opened from Requests. It is the same page: everything that can be asked for is always in it. */
    @Suppress("UNUSED_PARAMETER") requests: Boolean = false,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val isTv = rememberIsTv()
    // Handed on as it is and only read in the small parts that show it, so a letter doesn't draw the page again
    val query = rememberSaveable { mutableStateOf(initialQuery) }
    // Words that don't wait for a pause: said, picked, or finished with the keyboard's Search key
    val atOnce = remember { mutableStateOf(initialQuery.takeIf { it.isNotBlank() }) }
    var landOn by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { viewModel.loadStart() }
    LaunchedEffect(Unit) {
        snapshotFlow { query.value to atOnce.value }.collectLatest { (text, now) ->
            viewModel.typing(text)
            if (now != text && text.isNotBlank()) delay(if (isTv) PAUSE_TV_MS else PAUSE_PHONE_MS)
            viewModel.search(text)
        }
    }
    val onType =
        remember {
            { text: String ->
                landOn = null
                atOnce.value = null
                query.value = text
            }
        }
    val lookNow =
        remember {
            { text: String ->
                atOnce.value = text
                query.value = text
            }
        }
    val pick =
        remember {
            { text: String ->
                lookNow(text)
                landOn = text.trim()
            }
        }

    val talk = remember { mutableStateOf<(() -> Unit)?>(null) }
    Talking(viewModel.voiceInputManager, onSpoken = pick, talk = talk)

    val music by viewModel.musicNote.collectAsState()
    LaunchedEffect(music) {
        music?.let {
            BenflixNotices.pill(it)
            viewModel.musicNote.value = null
        }
    }

    // ---- What opens on top of the page ----
    var askItem by remember { mutableStateOf<DiscoverItem?>(null) }
    // (the ask panel's helper is only made the first time something is opened to ask for)
    var askUsed by remember { mutableStateOf(false) }
    var askSpot by remember { mutableStateOf<CoverSpot?>(null) }
    var askMusic by remember { mutableStateOf<SearchMusicAsk?>(null) }
    var warnFor by remember { mutableStateOf<DiscoverItem?>(null) }
    var songMenu by remember { mutableStateOf<BaseItem?>(null) }
    var program by remember { mutableStateOf(false) }

    /** Explicit titles someone chose to see */
    var seen by rememberSaveable { mutableStateOf(emptyList<Int>()) }

    val nav = viewModel.navigationManager
    val open: (ResultLine, CoverSpot) -> Unit = { line, spot ->
        when (line) {
            is ResultLine.Item -> {
                if (line.item.type in ON_NOW) {
                    viewModel.fetchProgramForDialog(line.item.id)
                    program = true
                } else {
                    viewModel.opened(line, spot)
                    nav.navigateTo(line.item.destination())
                }
            }

            is ResultLine.Game -> {
                viewModel.opened(line, spot)
                val game = line.game.destination
                if (game == null) PendingGameOpen.id = line.game.romId
                nav.navigateTo(game ?: Destination.Games)
            }

            is ResultLine.Book -> {
                viewModel.opened(line, spot)
                nav.navigateTo(Destination.BookTitle(line.book.id))
            }

            is ResultLine.Ask -> {
                when (val e = line.entry) {
                    is AskEntry.Title -> {
                        askSpot = spot
                        if (e.item.explicit && e.item.id !in seen) {
                            warnFor = e.item
                        } else {
                            // (the panel opens over the page, so there is no page to come back from yet)
                            viewModel.opened(line, null)
                            askUsed = true
                            askItem = e.item
                        }
                    }

                    is AskEntry.Music -> {
                        askMusic = e.item
                    }

                    is AskEntry.Read -> {
                        viewModel.opened(line, spot)
                        viewModel.openReadAsk(e.item)
                    }
                }
            }
        }
    }
    val latestOpen by rememberUpdatedState(open)
    val presses =
        remember(seen) {
            SearchPresses(
                onOpen = { line, spot -> latestOpen(line, spot) },
                onMore = { line ->
                    val song = (line as? ResultLine.Item)?.item?.takeIf { it.type == BaseItemKind.AUDIO }
                    if (song != null) ({ songMenu = song }) else null
                },
                isHidden = { line ->
                    val title = ((line as? ResultLine.Ask)?.entry as? AskEntry.Title)?.item
                    title != null && title.explicit && title.id !in seen
                },
                onPick = pick,
            )
        }

    Box(modifier.fillMaxSize().typeOnKeys(isTv, query, onType)) {
        if (isTv) {
            SearchTv(
                query = query,
                onType = onType,
                talk = talk,
                presses = presses,
                landOn = landOn,
                onLanded = { landOn = null },
                viewModel = viewModel,
            )
        } else {
            SearchPhone(
                query = query,
                onType = onType,
                onSearchNow = { lookNow(query.value) },
                talk = talk,
                presses = presses,
                viewModel = viewModel,
            )
        }
    }

    warnFor?.let { item ->
        ExplicitWarning(
            item = item,
            onShow = {
                seen = seen + item.id
                warnFor = null
                askUsed = true
                askItem = item
            },
            onDismiss = { warnFor = null },
        )
    }
    if (askUsed) {
        AskInPlace(
            item = askItem,
            onDismiss = { askItem = null },
            // More info: the full page, with Back landing on this cover again
            onInfo = { item ->
                viewModel.lastOpened = askSpot
                val here = item.jellyfinItemId
                val kind = item.type.baseItemKind
                nav.navigateTo(
                    if (here != null &&
                        kind != null
                    ) {
                        Destination.MediaItem(itemId = here, type = kind)
                    } else {
                        Destination.DiscoveredItem(item)
                    },
                )
            },
            onAsked = viewModel::asked,
        )
    }
    askMusic?.let { item ->
        MusicAskDialog(
            item = item,
            onAsk = { kind ->
                viewModel.askForMusic(item, kind)
                askMusic = null
            },
            onDismiss = { askMusic = null },
        )
    }
    songMenu?.let { song ->
        SongMenu(song = song, liked = song.data.userData?.isFavorite == true, onDismiss = { songMenu = null })
    }
    if (program) {
        val state by viewModel.programDialogState.collectAsState()
        ProgramDialog(
            state = state.loading,
            canRecord = false, // Glowfin: no recording (Ben 2026-12-07)
            onDismissRequest = { program = false },
            onWatch = {
                program = false
                val channel = it.data.channelId
                if (channel != null) {
                    nav.navigateTo(Destination.Playback(itemId = channel, positionMs = 0L))
                } else {
                    BenflixNotices.pill("This one has no channel")
                }
            },
            onRecord = { _, _ -> program = false },
            onCancelRecord = { _, _ -> program = false },
        )
    }
}

/** A keyboard, or the remote's number buttons, type into a TV's Search from anywhere on the page */
private fun Modifier.typeOnKeys(
    isTv: Boolean,
    query: MutableState<String>,
    onType: (String) -> Unit,
): Modifier =
    if (!isTv) {
        this
    } else {
        onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val native = event.nativeKeyEvent
            val c = native.unicodeChar.toChar()
            when {
                native.keyCode == android.view.KeyEvent.KEYCODE_DEL -> {
                    onType(query.value.dropLast(1))
                    true
                }

                native.unicodeChar != 0 && (c.isLetterOrDigit() || (c == ' ' && query.value.isNotEmpty())) -> {
                    onType(query.value + c.lowercaseChar())
                    true
                }

                else -> {
                    false
                }
            }
        }
    }

/**
 * Listening, on a part of its own: how loud you talk changes many times a second, and only this may be drawn again for
 * it. [talk] stays null on a device that can't listen.
 */
@Composable
private fun Talking(
    voice: VoiceInputManager,
    onSpoken: (String) -> Unit,
    talk: MutableState<(() -> Unit)?>,
) {
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { voice.stopListening() }
    }
    val start = rememberVoiceSearch(onSpeechResult = onSpoken, voiceInputManager = voice)
    val latest by rememberUpdatedState(start)
    val can = start != null
    LaunchedEffect(can) { talk.value = if (can) ({ latest?.invoke() }) else null }
    // The remote's own search or mic button talks too
    DisposableEffect(Unit) {
        RemoteShortcuts.onSearchKeyHere = { latest?.invoke() }
        onDispose { RemoteShortcuts.onSearchKeyHere = null }
    }
}

private val ON_NOW = setOf(BaseItemKind.TV_PROGRAM, BaseItemKind.PROGRAM, BaseItemKind.LIVE_TV_PROGRAM)

/** How long after the last letter the page looks for it. A letter pressed in between starts the wait again. */
private const val PAUSE_TV_MS = 500L
private const val PAUSE_PHONE_MS = 350L
