package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.detail.title.TitleStoryPanel
import com.github.damontecres.wholphin.ui.detail.title.TitleTextLink
import com.github.damontecres.wholphin.ui.preferences.GlowfinSettingRow
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

/*
 * Find it or ask for it (Ben 2026-12-12). Asking never needs a page load: on a TV, OK on something that isn't on
 * Glowfin opens a plain panel on the right (like Filters and the season picker) with what you need to decide and
 * "Ask for it" already lit, so OK, OK asks for a movie and you stay on the same cover. Phones keep their sheet from
 * the bottom. Search uses the same panel and sheet through [AskInPlace].
 */

/** "Movie · 1984 · ★ 6.3" */
internal fun DiscoverItem.askFacts(): String =
    listOfNotNull(
        when (type) {
            SeerrItemType.MOVIE -> "Movie"
            SeerrItemType.TV -> if (isAnime) "Anime" else "Show"
            else -> null
        },
        releaseDate?.year?.toString(),
        score?.takeIf { it > 0 }?.let { "★ ${"%.1f".format(it)}" },
    ).joinToString(" · ")

/** Whether this title can still be asked for (not asked, not coming, not here) */
internal fun DiscoverItem.canAskFor(): Boolean = availability == SeerrAvailability.UNKNOWN || availability == SeerrAvailability.DELETED

/** TV: the ask panel on the right. Made for the weak TCL: one flat colour, nothing blurred or animated. */
@Composable
internal fun AskSidePanel(
    item: DiscoverItem,
    canAsk: Boolean,
    onDismiss: () -> Unit,
    onAsk: () -> Unit,
    onInfo: () -> Unit,
    onHide: (() -> Unit)?,
    /** Admins: hide it for every profile */
    onHideForAll: (() -> Unit)? = null,
    /** The show's seasons are being fetched: the panel stays and says so (bug batch 1, N4) */
    busy: Boolean = false,
    /** Ben marked this one "Couldn't find it" (bug batch 1, N7) */
    cantFind: Boolean = false,
) {
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .fillMaxHeight()
                        .width(360.dp)
                        .background(Glowfin.Deep)
                        .padding(start = 28.dp, end = 22.dp, top = 24.dp, bottom = 16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Bottom) {
                        AsyncImage(
                            model = item.posterUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .width(96.dp)
                                    .height(144.dp)
                                    .clip(BenflixShapes.Card)
                                    .background(BenflixColors.Raised),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title.orEmpty(),
                                color = Glowfin.Text,
                                fontFamily = GlowfinDisplayFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = BenflixType.rowName,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val facts = item.askFacts()
                            if (facts.isNotBlank()) {
                                Text(
                                    facts,
                                    color = Glowfin.Dim,
                                    fontSize = BenflixType.small,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            // The same word the cover carries (Asked, Coming, Out Dec 18), or that it isn't here yet
                            val label = item.rqLabel(cantFind = cantFind)
                            Text(
                                text = if (cantFind) "Ben couldn't find this one" else label?.words ?: "Not on Glowfin yet",
                                color = label?.color ?: CALM_YELLOW,
                                fontSize = BenflixType.small,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    item.overview?.takeIf { it.isNotBlank() }?.let {
                        AskStory(
                            title = item.title.orEmpty(),
                            story = it,
                            maxLines = 5,
                            modifier = Modifier.weight(1f, fill = false).padding(top = 4.dp, bottom = 6.dp),
                        )
                    }
                    if (canAsk) {
                        GlowfinSettingRow(
                            title = if (busy) "Getting seasons" else "Ask for it",
                            value = null,
                            explain =
                                when {
                                    busy -> "One moment"
                                    item.type == SeerrItemType.TV -> "You pick the seasons next"
                                    else -> null
                                },
                            // A second press while the seasons load does nothing
                            onClick = { if (!busy) onAsk() },
                            modifier = Modifier.focusRequester(first),
                        )
                    }
                    GlowfinSettingRow(
                        title = "More info",
                        value = null,
                        explain = "Trailer, cast and more like it",
                        onClick = onInfo,
                        modifier = if (canAsk) Modifier else Modifier.focusRequester(first),
                    )
                    if (onHide != null) {
                        GlowfinSettingRow(
                            title = if (onHideForAll == null) "Hide this" else "Hide for me",
                            value = null,
                            explain = null,
                            onClick = onHide,
                        )
                    }
                    if (onHideForAll != null) {
                        GlowfinSettingRow(title = "Hide for everyone", value = null, explain = null, onClick = onHideForAll)
                    }
                }
                Text("Back closes this", color = Glowfin.Dim, fontSize = BenflixType.small)
            }
        }
        // The panel is drawn a moment after it opens, so the first button is asked for a few times
        LaunchedEffect(Unit) {
            repeat(ASK_FOCUS_TRIES) {
                if (first.tryRequestFocus()) return@LaunchedEffect
                delay(ASK_FOCUS_WAIT_MS)
            }
        }
    }
}

/** The first lines of a story, and More for the rest when it's longer (Ben 2026-12-27: the end couldn't be read) */
@Composable
internal fun AskStory(
    title: String,
    story: String,
    maxLines: Int,
    modifier: Modifier = Modifier,
) {
    var cut by remember(story) { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(
            text = story,
            color = BenflixColors.Soft,
            fontSize = BenflixType.small,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { cut = it.hasVisualOverflow },
            modifier = Modifier.weight(1f, fill = false),
        )
        // (the word lines up with the story's left edge; its focus pad sits outside it)
        if (cut) TitleTextLink("More", onClick = { open = true }, modifier = Modifier.offset(x = (-6).dp))
    }
    if (open) TitleStoryPanel(title = title, story = story, onDismiss = { open = false })
}

private const val ASK_FOCUS_TRIES = 8
private const val ASK_FOCUS_WAIT_MS = 60L

/**
 * The ask panel (TV) or sheet (phones) for a title found outside Requests, such as in Search. [item] is the title
 * to show, or null when nothing is open. Shows go on to the season picker. [onAsked] gets every title asked for
 * here so far, so its cover can say Asked straight away.
 */
@Composable
fun AskInPlace(
    item: DiscoverItem?,
    onDismiss: () -> Unit,
    onInfo: (DiscoverItem) -> Unit,
    onAsked: (Set<String>) -> Unit,
    viewModel: BenflixRequestsViewModel = hiltViewModel(),
) {
    val asked by viewModel.askedKeys.collectAsState()
    LaunchedEffect(asked) { onAsked(asked) }
    val seasonPick by viewModel.seasonPick.collectAsState()
    seasonPick?.let { pick ->
        SeasonAskPanel(
            pick = pick,
            onDismiss = viewModel::closeSeasonPick,
            onAsk = { viewModel.askSeasons(pick.item, it) },
            onAskEvery = { viewModel.askSeasons(pick.item, it, everyNew = true) },
        )
    }
    val asking by viewModel.asking.collectAsState()
    val isTv = rememberIsTv()
    // The panel turns into the season picker once the seasons are in
    LaunchedEffect(seasonPick) { if (seasonPick != null && item != null) onDismiss() }
    if (item != null) {
        QuickMenuDialog(
            item = item,
            onDismiss = onDismiss,
            busy = asking == item.requestKey(),
            onAsk = {
                // Bug batch 1 (N4): on a TV a show's panel stays up ("Getting seasons") until the picker is ready
                if (!(isTv && item.type == SeerrItemType.TV)) onDismiss()
                viewModel.ask(item)
            },
            onInfo = {
                onDismiss()
                onInfo(item)
            },
            onHide = null,
        )
    }
}
