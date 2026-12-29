package com.github.damontecres.wholphin.ui.nav

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.discover.CALM_YELLOW
import com.github.damontecres.wholphin.ui.door.DoorTab
import com.github.damontecres.wholphin.ui.door.TAB_PAD
import com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import kotlinx.coroutines.delay

/** The pages behind your picture in the menu, as the words along their top (TV) */
enum class MeSpot(
    val word: String,
) {
    WATCHING("My watching"),
    SETTINGS("Settings"),
    SERVER("Server"),
    HELP("Help"),
    UPDATE("Update"),
    SWITCH("Switch profile"),
    ;

    /** Null: Switch profile leaves for Who's watching */
    val page: Destination?
        get() =
            when (this) {
                WATCHING -> Destination.MyBenflix
                SETTINGS -> Destination.Settings(PreferenceScreenOption.BASIC)
                SERVER -> Destination.ServerStatus
                HELP -> Destination.Help
                UPDATE -> Destination.UpdateApp
                SWITCH -> null
            }
}

/** One of the pages behind your picture: they keep it lit in the menu */
fun Destination.isMePage(): Boolean =
    this is Destination.Me ||
        this is Destination.MyBenflix ||
        this is Destination.ServerStatus ||
        this is Destination.UpdateApp ||
        this is Destination.Help ||
        (this is Destination.Settings && screen == PreferenceScreenOption.BASIC)

/**
 * Light Trails (Ben approved 2026-12-23), TV: a page behind your picture, with the words along the top that go to the
 * others. The words are drawn over the page, in the clock's row; [content] is told how far down they reach.
 */
@Composable
fun MeFrame(
    here: MeSpot,
    modifier: Modifier = Modifier,
    /** The word at the end that looks something up on this page ("Find a setting") */
    findWord: String? = null,
    onFind: () -> Unit = {},
    /** The page puts the remote somewhere itself */
    ownStart: Boolean = false,
    content: @Composable (top: Dp) -> Unit,
) {
    val me = LocalMeModel.current
    val top = LocalTopBarOverlap.current
    val page = remember { FocusRequester() }
    var inPage by remember { mutableStateOf(false) }
    LaunchedEffect(MeFocus.picks) { if (!ownStart) startOn(page) { inPage } }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .onFocusChanged { inPage = it.hasFocus }
                .focusRequester(page)
                .focusRestorer()
                .focusGroup(),
        ) { content(top) }
        val spots = MeSpot.entries.filter { it != MeSpot.SERVER || me?.isAdmin == true }
        val words = remember(spots.size) { List(spots.size) { FocusRequester() } }
        val on = spots.indexOf(here)
        LazyRow(
            contentPadding = PaddingValues(start = BenflixSpace.tvEdge - TAB_PAD, end = BenflixSpace.tvEdge),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(top = WORDS_TOP, end = CLOCK_ROOM)
                    .height((top - WORDS_GAP).coerceAtLeast(40.dp))
                    .fillMaxWidth()
                    .tabLineDown(page)
                    .then(words.getOrNull(on)?.let { Modifier.focusRestorer(it) } ?: Modifier),
        ) {
            itemsIndexed(spots, key = { _, spot -> spot.name }) { i, spot ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DoorTab(
                        label = spot.word,
                        selected = i == on,
                        wide = true,
                        onClick = {
                            val to = spot.page
                            when {
                                to == null -> me?.onSwitchProfile?.invoke()
                                spot != here -> me?.go?.invoke(to)
                                else -> page.tryRequestFocus()
                            }
                        },
                        modifier = Modifier.focusRequester(words[i]),
                    )
                    // A dot: Server has something for you, or an update is ready
                    val dot =
                        when {
                            spot == MeSpot.SERVER && me?.serverNeedsYou == true -> CALM_YELLOW
                            spot == MeSpot.UPDATE && me?.updateReady == true -> Glowfin.Aqua
                            else -> null
                        }
                    if (dot != null) Box(Modifier.padding(end = 8.dp).size(7.dp).background(dot, CircleShape))
                }
            }
            if (findWord != null) {
                item(key = "find") { DoorTab(label = findWord, selected = false, wide = true, onClick = onFind) }
            }
        }
    }
}

/** The TV header's row: 18dp from the top, with 6dp under it (see BenflixPageHeader), and room for the clock */
private val WORDS_TOP = 18.dp
private val WORDS_GAP = 24.dp
private val CLOCK_ROOM = 160.dp
private const val START_TRIES = 12
private const val START_STEP_MS = 90L

/** Puts the remote on the first button of [page], unless it is [there] already or you pressed an arrow first */
internal suspend fun startOn(
    page: FocusRequester,
    there: () -> Boolean,
) {
    // (a weak TV can take a moment to draw the page; once you press an arrow the remote is yours)
    val askedAt = SystemClock.uptimeMillis()
    repeat(START_TRIES) {
        delay(START_STEP_MS)
        if (there() || LastRemoteKey.arrowAt > askedAt) return
        page.tryRequestFocus()
    }
}
