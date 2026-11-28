package com.github.damontecres.wholphin.ui.detail.series

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.services.ShowProgress
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.EpisodeStandIn
import com.github.damontecres.wholphin.ui.cards.hasOwnPicture
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.detail.AskForSimilarRow
import com.github.damontecres.wholphin.ui.detail.askForSimilarName
import com.github.damontecres.wholphin.ui.detail.title.LocalTitleDownTarget
import com.github.damontecres.wholphin.ui.detail.title.StripPart
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.detail.title.TitleCastRow
import com.github.damontecres.wholphin.ui.detail.title.TitleMoreItem
import com.github.damontecres.wholphin.ui.detail.title.TitleMorePanel
import com.github.damontecres.wholphin.ui.detail.title.TitleOverview
import com.github.damontecres.wholphin.ui.detail.title.TitlePage
import com.github.damontecres.wholphin.ui.detail.title.TitlePicture
import com.github.damontecres.wholphin.ui.detail.title.TitlePosterRow
import com.github.damontecres.wholphin.ui.detail.title.TitleTab
import com.github.damontecres.wholphin.ui.detail.title.logoChoiceItem
import com.github.damontecres.wholphin.ui.detail.title.rememberScoreParts
import com.github.damontecres.wholphin.ui.detail.title.titleDetails
import com.github.damontecres.wholphin.ui.door.doorFocusBorder
import com.github.damontecres.wholphin.ui.door.progress
import com.github.damontecres.wholphin.ui.premiereDay
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.PersonKind

/** What the show page can do */
class SeriesHeroActions(
    val playNext: () -> Unit,
    val shuffle: () -> Unit,
    val rewatch: (() -> Unit)?,
    val playEpisode: (BaseItem, fromStart: Boolean) -> Unit,
    val setEpisodeWatched: (BaseItem, Boolean) -> Unit,
    val trailer: (Trailer) -> Unit,
    val setMyList: (Boolean) -> Unit,
    val rate: (Boolean?) -> Unit,
    val markShowWatched: () -> Unit,
    val pickSeason: (Int) -> Unit,
    val openItem: (BaseItem) -> Unit,
    val openPerson: (Person) -> Unit,
    val fixMatch: (() -> Unit)?,
    val request: (() -> Unit)?,
    val openAsk: (DiscoverItem) -> Unit,
    /** Admin only: Change poster */
    val pickPoster: (() -> Unit)? = null,
    /** Change logo in More (the poster picker on its logo tab) */
    val pickLogo: (() -> Unit)? = null,
    /** Glowfin Specials & bonus: open a Bonus tile (a video, or the list of one kind) */
    val openExtra: ((com.github.damontecres.wholphin.ui.nav.Destination) -> Unit)? = null,
)

/**
 * Glowfin D1: a show's own page. Buttons: Resume S2 E4 (or Play), Trailer (greyed out when there isn't
 * one), My List, More. Right under them: season chips and one row of wide episode pictures, then Cast and
 * crew, More like this, Ask for similar and About. Anime shows also get Characters and voices.
 * It is one list, so Down always reaches every row (the remote used to get
 * stuck on Play here).
 */
@Composable
fun SeriesHeroContent(
    series: BaseItem,
    state: SeriesState,
    easy: Boolean,
    actions: SeriesHeroActions,
    modifier: Modifier = Modifier,
) {
    var showMore by remember { mutableStateOf(false) }
    var showRate by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf<BaseItem?>(null) }
    var showCatchUp by remember { mutableStateOf(false) }
    val anime = state.subDub != null
    val guest = com.github.damontecres.wholphin.services.GuestMode.isActive
    // Glowfin Watch order (Ben 2026-11-28): the whole anime franchise in order, with Ask buttons
    val watchQuery =
        remember(series.id) {
            com.github.damontecres.wholphin.ui.detail.series.watchOrderQuery(
                isMovie = false,
                tmdb = series.data.providerIds.orEmpty()["Tmdb"],
                tvdb = series.data.providerIds.orEmpty()["Tvdb"],
            )
        }
    val watchOrder: com.github.damontecres.wholphin.ui.detail.series.WatchOrderViewModel =
        androidx.hilt.lifecycle.viewmodel.compose
            .hiltViewModel(key = "watch-order-${watchQuery ?: series.id}")
    androidx.compose.runtime.LaunchedEffect(watchQuery) { watchQuery?.let { watchOrder.load(it) } }
    val franchise = watchOrder.info.collectAsState().value
    // Ben 2026-11-22: the Rate button shows the choice you just made right away (likes, and loved = on My List),
    // instead of waiting for the server copy, which could come back stale and flip it back to "Rate"
    var ratePick by remember(series.id) { mutableStateOf<Pair<Boolean?, Boolean>?>(null) }
    val likes = ratePick.let { if (it != null) it.first else series.data.userData?.likes }
    val loved = ratePick?.second ?: series.favorite
    val trailer = state.trailers.firstOrNull()
    val buttons =
        buildList {
            add(
                TitleButton(
                    label = state.nextUpLabel ?: "Play",
                    icon = BenflixIcon.PLAY,
                    onClick = actions.playNext,
                    note = state.progress?.words(),
                ),
            )
            // Idea Box 25: back after three weeks or more? A quick reminder of the last episodes watched
            if (!easy && state.catchUp.isNotEmpty()) {
                add(
                    TitleButton(
                        label = "Catch me up",
                        icon = BenflixIcon.INFO,
                        onClick = { showCatchUp = true },
                        note = "What happened in the last episodes you watched",
                    ),
                )
            }
            if (state.inlineEpisodes.isNotEmpty()) {
                add(TitleButton(label = "Episodes", icon = BenflixIcon.LIST, onClick = {}, opensTab = "Episodes"))
            }
            // Glowfin Kids (K1): just Play and Episodes, big and round. No trailer, My List or More.
            if (easy) return@buildList
            add(
                TitleButton(
                    label = "Trailer",
                    icon = BenflixIcon.TRAILER,
                    onClick = { trailer?.let(actions.trailer) },
                    off = if (trailer == null) "No trailer for this one yet" else null,
                ),
            )
            // Glowfin Guest (ui-17): nothing saved, so no My List
            if (!guest) {
                add(
                    TitleButton(
                        label = "My List",
                        icon = if (series.favorite) BenflixIcon.CHECK else BenflixIcon.PLUS,
                        onClick = { actions.setMyList(!series.favorite) },
                        note = if (series.favorite) "On your list" else null,
                    ),
                )
            }
            add(TitleButton(label = "More", icon = BenflixIcon.MORE, onClick = { showMore = true }))
        }
    val scores = rememberScoreParts(series)
    val strip = remember(series) { listOfNotNull(showMakers(series)) }
    // Glowfin D1: the rows under the buttons, top to bottom (seasons and episodes first)
    val reviews =
        com.github.damontecres.wholphin.ui.detail.title
            .rememberTitleReviews(series, "tv")
    val tabs =
        buildList {
            if (state.inlineEpisodes.isNotEmpty()) {
                add(
                    TitleTab("Episodes", heading = false) { scope ->
                        EpisodesSection(
                            seasons = state.seasons,
                            seasonIndex = state.inlineSeasonIndex,
                            episodes = state.inlineEpisodes,
                            // Anime: "S3 E12 · #57", counting every episode of the seasons before
                            numberOffset = if (anime) animeOffset(state.seasons, state.inlineSeasonIndex) else null,
                            side = scope.side,
                            big = easy,
                            wide = scope.wide,
                            onPickSeason = actions.pickSeason,
                            onPlay = { actions.playEpisode(it, false) },
                            onHold = if (easy) null else ({ held = it }),
                        )
                        if (!easy) {
                            NextSeasonAsk(
                                seriesId = series.id,
                                modifier = Modifier.padding(start = scope.side, end = scope.side, top = 12.dp),
                            )
                        }
                        // Ben 2026-11-22: anime shows get Watch order and Missing pieces (movies and specials)
                        if (anime && !easy) {
                            StoryRow(
                                series = series,
                                side = scope.side,
                                onPlay = { actions.playEpisode(BaseItem(it), false) },
                            )
                        }
                    },
                )
            }
            if (franchise != null && !guest) {
                add(
                    TitleTab("Watch order", note = franchise.name.takeIf { it.isNotBlank() && it != series.title }) { scope ->
                        WatchOrderSection(scope, watchOrder)
                    },
                )
            }
            // Glowfin Specials & bonus (Ben 2026-11-27): deleted scenes, behind the scenes, interviews...
            val bonus = (state.seriesExtras + state.extras).distinctBy { "${it.type}|${it.title}" }
            if (bonus.isNotEmpty() && actions.openExtra != null) {
                add(TitleTab("Bonus") { scope -> BonusRow(scope, bonus, actions.openExtra) })
            }
            if (!easy && state.people.isNotEmpty()) {
                add(TitleTab("Cast and crew") { scope -> TitleCastRow(scope, state.people, actions.openPerson) })
            }
            if (!easy && !guest && reviews.isNotEmpty()) {
                add(
                    TitleTab(
                        "What people said",
                    ) { scope ->
                        com.github.damontecres.wholphin.ui.detail.title
                            .TitleReviewsRow(scope, reviews)
                    },
                )
            }
            if (state.similar.isNotEmpty()) {
                add(TitleTab("More like this") { scope -> TitlePosterRow(scope, state.similar, actions.openItem) })
            }
            if (!easy && !guest && (state.discovered.isNotEmpty() || state.discoveredMore.isNotEmpty())) {
                add(
                    TitleTab(askForSimilarName(state.askKind, show = true), note = "Not on Glowfin yet") { scope ->
                        AskForSimilarRow(
                            best = state.discovered,
                            more = state.discoveredMore,
                            side = scope.side,
                            showName = !scope.wide,
                            onClick = actions.openAsk,
                        )
                    },
                )
            }
            if (anime && !easy) {
                add(TitleTab("Characters and voices") { scope -> AnimeRows(series, Modifier.padding(start = scope.side)) })
            }
            add(
                TitleTab("About", info = true) { scope ->
                    TitleOverview(
                        scope = scope,
                        title = series.title.orEmpty(),
                        story = null,
                        strip = strip,
                        extra = if (anime && !easy) ({ AnimeFacts(series) }) else null,
                        details = remember(series, state.isAdmin) { titleDetails(series, state.isAdmin, show = true) },
                    )
                },
            )
        }
    TitlePage(
        title = series.title.orEmpty(),
        originalTitle = series.data.originalTitle,
        accent = BenflixColors.Shows,
        picture = TitlePicture.Backdrop(series),
        info = remember(series, state.seasons.size, state.subDub) { showMeta(series, state) },
        rating = if (easy) null else series.data.officialRating,
        buttons = buttons,
        tabs = tabs,
        big = easy,
        rows = true,
        story = series.data.overview,
        scores = if (easy) emptyList() else scores,
        logoUrl =
            com.github.damontecres.wholphin.ui.components
                .rememberLogoUrl(series),
        findLogo =
            com.github.damontecres.wholphin.ui.components
                .rememberLogoFinder(series),
        tagline =
            if (easy) {
                null
            } else {
                series.data.taglines
                    ?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }
            },
        modifier = modifier,
    )

    if (showCatchUp) {
        BenflixChoiceDialog(
            title = "Where you left off",
            subtitle = series.title,
            choices =
                state.catchUp.map { line ->
                    BenflixChoice(
                        label = listOf(line.number, line.name).filter { it.isNotBlank() }.joinToString(" · "),
                        note = line.story,
                        onClick = {},
                    )
                } +
                    BenflixChoice(
                        label = state.nextUpLabel ?: "Play",
                        icon = BenflixIcon.PLAY,
                        onClick = {
                            showCatchUp = false
                            actions.playNext()
                        },
                    ),
            onDismissRequest = { showCatchUp = false },
        )
    }

    if (showMore) {
        val context = androidx.compose.ui.platform.LocalContext.current
        val nameInstead =
            com.github.damontecres.wholphin.ui.components.LogoChoice
                .usesName(series.id)
        TitleMorePanel(
            title = series.title.orEmpty(),
            onDismiss = { showMore = false },
            items =
                buildList {
                    add(
                        TitleMoreItem(
                            if (series.played) "Mark the whole show as not watched" else "Mark the whole show as watched",
                            BenflixIcon.CHECK,
                            actions.markShowWatched,
                        ),
                    )
                    actions.rewatch?.let { add(TitleMoreItem("Watch again from the start", BenflixIcon.PLAY, it)) }
                    add(TitleMoreItem("Shuffle episodes", BenflixIcon.SHUFFLE, actions.shuffle))
                    if (!easy) {
                        add(
                            TitleMoreItem(
                                when (likes) {
                                    true -> if (loved) "Rate (you loved it)" else "Rate (you liked it)"
                                    false -> "Rate (not for you)"
                                    null -> "Rate"
                                },
                                BenflixIcon.THUMB,
                                { showRate = true },
                            ),
                        )
                    }
                    actions.request?.let { add(TitleMoreItem("Ask for more seasons", BenflixIcon.REQUESTS, it)) }
                    add(logoChoiceItem(context, series.id, nameInstead))
                    actions.pickPoster?.let { add(TitleMoreItem("Pick a poster", BenflixIcon.IMAGE, it, youOnly = true)) }
                    actions.pickLogo?.let { add(TitleMoreItem("Change logo", BenflixIcon.IMAGE, it, youOnly = true)) }
                    actions.fixMatch?.let { add(TitleMoreItem("Wrong show? Fix the match", BenflixIcon.FLAG, it, youOnly = true)) }
                },
        )
    }
    if (showRate) {
        BenflixChoiceDialog(
            title = "Rate ${series.title}",
            subtitle = "This shapes what Glowfin picks for you",
            onDismissRequest = { showRate = false },
            choices =
                listOf(
                    BenflixChoice(
                        "Not for me",
                        {
                            val v = if (likes == false) null else false
                            ratePick = v to loved
                            actions.rate(v)
                        },
                        selected = likes == false,
                    ),
                    BenflixChoice(
                        "I like it",
                        {
                            val v = if (likes == true && !loved) null else true
                            ratePick = v to loved
                            actions.rate(v)
                        },
                        selected = likes == true && !loved,
                    ),
                    BenflixChoice(
                        "Love it",
                        {
                            ratePick = true to true
                            actions.rate(true)
                            if (!series.favorite) actions.setMyList(true)
                        },
                        note = "Also adds it to My List",
                        selected = likes == true && loved,
                    ),
                ),
        )
    }
    val markUpTo: com.github.damontecres.wholphin.services.MarkWatchedUpToViewModel =
        androidx.hilt.lifecycle.viewmodel.compose
            .hiltViewModel()
    held?.let { episode ->
        BenflixChoiceDialog(
            title = episode.name,
            onDismissRequest = { held = null },
            choices =
                buildList {
                    add(BenflixChoice("Play from the start", { actions.playEpisode(episode, true) }, BenflixIcon.PLAY))
                    add(
                        BenflixChoice(
                            if (episode.played) "Mark as not watched" else "Mark as watched",
                            { actions.setEpisodeWatched(episode, !episode.played) },
                            BenflixIcon.CHECK,
                        ),
                    )
                    // Approved hold menu: Mark watched, Mark all before as watched, Play from the start
                    add(BenflixChoice("Mark all before as watched", { markUpTo.markUpTo(episode) }, BenflixIcon.CHECK))
                },
        )
    }
}

/** Season chips, the focused episode's story, then one row of wide episode pictures */
@Composable
private fun EpisodesSection(
    seasons: List<BaseItem?>,
    seasonIndex: Int,
    episodes: List<BaseItem>,
    numberOffset: Int?,
    side: Dp,
    big: Boolean,
    wide: Boolean,
    onPickSeason: (Int) -> Unit,
    onPlay: (BaseItem) -> Unit,
    onHold: ((BaseItem) -> Unit)?,
) {
    var focused by remember(seasonIndex) { mutableStateOf<BaseItem?>(null) }
    val all = remember(episodes) { episodes.distinctBy { it.id } }
    // Some anime seasons already count on from the season before (S2 starts at E25): no "#" then
    val offset = remember(all, numberOffset) { numberOffset?.takeIf { all.firstOrNull { !it.isSpecial() }?.data?.indexNumber == 1 } }
    // Long seasons (more than 50 episodes) get group chips: 1-25, 26-50, ... (approved ep-chunks)
    val groups = remember(all) { if (all.size > LONG_SEASON) all.indices.chunked(GROUP_SIZE) else emptyList() }
    val firstUnwatched = remember(all) { all.indexOfFirst { !it.played }.coerceAtLeast(0) }
    var group by remember(seasonIndex, all.size) { mutableStateOf(if (groups.isEmpty()) 0 else firstUnwatched / GROUP_SIZE) }
    val shownEpisodes =
        remember(all, group, groups) {
            if (groups.isEmpty()) all else groups.getOrNull(group)?.map { all[it] }.orEmpty()
        }
    val shown = focused ?: shownEpisodes.firstOrNull { !it.played } ?: shownEpisodes.firstOrNull()
    val startIndex = remember(shownEpisodes) { shownEpisodes.indexOfFirst { !it.played }.coerceAtLeast(0) }
    val rowState = androidx.compose.runtime.key(seasonIndex, group) { rememberLazyListState(initialFirstVisibleItemIndex = startIndex) }
    val cardWidth =
        if (big) {
            300.dp
        } else if (wide) {
            // Fits the title page's tab area (the bottom 40% of the screen)
            210.dp
        } else {
            200.dp
        }
    // Ben 2026-11-22 (TV photo): Down from Resume skipped the season buttons and landed on 1-25.
    // Down from the buttons now always lands on the season you are on (scrolling it into view first).
    val seasonRow = rememberLazyListState()
    val selectedSeason = remember { FocusRequester() }
    var selectedShown by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val downTarget = LocalTitleDownTarget.current
    if (downTarget != null && seasons.size > 1) {
        val target = rememberUpdatedState(seasonIndex)
        val shown = rememberUpdatedState(selectedShown)
        DisposableEffect(downTarget) {
            val enter = {
                if (shown.value) {
                    selectedSeason.tryRequestFocus()
                } else {
                    scope.launch {
                        seasonRow.scrollToItem((target.value - 1).coerceAtLeast(0))
                        withFrameNanos { }
                        selectedSeason.tryRequestFocus()
                    }
                    true
                }
            }
            downTarget.enter = enter
            onDispose { if (downTarget.enter === enter) downTarget.enter = null }
        }
    }
    Column(Modifier.fillMaxWidth()) {
        if (seasons.size > 1) {
            LazyRow(
                state = seasonRow,
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                itemsIndexed(seasons) { index, season ->
                    val selected = index == seasonIndex
                    if (selected) {
                        DisposableEffect(Unit) {
                            selectedShown = true
                            onDispose { selectedShown = false }
                        }
                    }
                    SeasonChip(
                        text = season?.name ?: "Season ${index + 1}",
                        seen = remember(season) { season?.let(::seasonSeen) },
                        selected = selected,
                        onClick = { onPickSeason(index) },
                        modifier = if (selected) Modifier.focusRequester(selectedSeason) else Modifier,
                    )
                }
            }
        } else {
            SectionTitle(seasons.firstOrNull()?.name ?: "Episodes", side)
        }
        if (groups.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                itemsIndexed(groups) { index, range ->
                    // The episode numbers on the cards, so a season that counts on (E26 to E75) isn't labelled 1-25
                    val numbers = range.mapNotNull { i -> all[i].takeIf { !it.isSpecial() }?.data?.indexNumber }
                    val from = numbers.minOrNull() ?: (range.first() + 1)
                    val to = numbers.maxOrNull() ?: (range.last() + 1)
                    GroupChip(
                        text = "$from–$to",
                        selected = index == group,
                        onClick = { group = index },
                    )
                }
            }
        }
        shown?.let { ep ->
            Text(
                text =
                    listOfNotNull(
                        episodeNumber(ep, offset),
                        ep.name,
                        ep.data.overview?.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .padding(start = side, end = side, bottom = 14.dp)
                        .widthIn(max = 900.dp),
            )
        }
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = side),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(shownEpisodes, key = { _, it -> it.id.toString() }) { _, ep ->
                EpisodeCard(
                    episode = ep,
                    number = episodeNumber(ep, offset),
                    width = cardWidth,
                    onClick = { onPlay(ep) },
                    onLongClick = onHold?.let { hold -> { hold(ep) } },
                    onFocus = { focused = ep },
                )
            }
        }
    }
}

/**
 * How much of a season you've watched, 0 to 1, or null when you haven't started it (or it's unknown).
 * Shown as a thin line inside the bottom of the season button, so the button keeps its size.
 */
private fun seasonSeen(season: BaseItem): Float? {
    val all = season.data.childCount ?: 0
    val unplayed = season.data.userData?.unplayedItemCount
    if (all <= 0 || unplayed == null) return if (season.data.userData?.played == true) 1f else null
    val seen = (all - unplayed).coerceIn(0, all)
    return if (seen == 0) null else seen.toFloat() / all
}

@Composable
private fun SeasonChip(
    text: String,
    seen: Float?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Pill
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (selected) BenflixColors.Shows else BenflixColors.Raised,
                contentColor = if (selected) BenflixColors.OnShows else BenflixColors.Soft,
                focusedContainerColor = if (selected) BenflixColors.Shows else BenflixColors.FocusRow,
                focusedContentColor = if (selected) BenflixColors.OnShows else BenflixColors.Text,
            ),
        border = doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(
            text = text,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
        // Drawn over the bottom edge, inside the button: no extra height or width, so nothing below moves
        if (seen != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(start = 12.dp, end = 12.dp, bottom = 3.dp),
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (selected) Color(0x2E000000) else Color(0x24FFFFFF)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(seen)
                            .fillMaxHeight()
                            .background(if (selected) BenflixColors.OnShows else BenflixColors.Shows),
                    )
                }
            }
        }
    }
}

/** A wide episode picture with "E5 · Name" under it, a progress line and a small tick when watched */
@Composable
internal fun EpisodeCard(
    episode: BaseItem,
    number: String?,
    width: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    val height = width * 9f / 16f
    val url =
        remember(episode.id) {
            imageUrlService.getItemImageUrl(
                episode,
                ImageType.PRIMARY,
                fillWidth = with(density) { width.roundToPx() },
                useSeriesForPrimary = false,
            )
        }
    val progress = remember(episode) { episode.progress() }
    val upcoming = episode.data.premiereDay?.isAfter(java.time.LocalDate.now()) == true
    val shape = BenflixShapes.Card
    Column(Modifier.width(width)) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = ClickableSurfaceDefaults.shape(shape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = BenflixColors.Raised,
                    focusedContainerColor = BenflixColors.Raised,
                ),
            border = doorFocusBorder(shape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier =
                Modifier
                    .size(width, height)
                    .onFocusChanged { if (it.isFocused) onFocus() },
        ) {
            Box(Modifier.fillMaxSize()) {
                var failed by remember(episode.id) { mutableStateOf(false) }
                if (url != null && episode.hasOwnPicture() && !failed) {
                    AsyncImage(
                        model = url,
                        contentDescription = episode.name,
                        contentScale = ContentScale.Crop,
                        alpha = if (upcoming) 0.4f else 1f,
                        onError = { failed = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // No picture of its own: the show's backdrop with a big episode number
                    EpisodeStandIn(episode, width)
                }
                if (episode.isSpecial()) {
                    Text(
                        // Anime movies filed in the show's Specials get MOVIE (Ben 2026-11-22)
                        text =
                            if (com.github.damontecres.wholphin.services.NextEpisode
                                    .isMovieSpecial(episode.data)
                            ) {
                                "MOVIE"
                            } else {
                                // Glowfin Specials & bonus: Tower's label (part of the story, extra, skippable)
                                SpecialLabels.tag(episode.data.seriesId, episode.data.indexNumber)?.let { "SPECIAL · $it" } ?: "SPECIAL"
                            },
                        color = BenflixColors.Tray,
                        fontSize = BenflixType.tag,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.sp,
                        modifier =
                            Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .background(BenflixColors.Text, BenflixShapes.Small)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (episode.played) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(18.dp)
                                .background(BenflixColors.Text, CircleShape),
                    ) { BenflixIconImage(BenflixIcon.CHECK, color = BenflixColors.Tray, size = 13.dp) }
                }
                if (progress != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(BenflixShapes.Small)
                            .background(Color(0x99000000)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                .height(4.dp)
                                .background(BenflixColors.Text),
                        )
                    }
                }
            }
        }
        Text(
            text = listOfNotNull(number, episode.name).joinToString(" · "),
            color = if (upcoming) BenflixColors.Muted else BenflixColors.Text,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (upcoming) {
            episode.data.premiereDay?.let {
                // "Coming Sat, Nov 8" instead of "Coming 2026-11-08"
                val day =
                    remember(it) {
                        it.format(
                            java.time.format.DateTimeFormatter
                                .ofPattern("EEE, MMM d", java.util.Locale.getDefault()),
                        )
                    }
                Text(text = "Coming $day", color = BenflixColors.Muted, fontSize = BenflixType.tag)
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    side: Dp,
) {
    Text(
        text = title,
        color = BenflixColors.Text,
        fontSize = BenflixType.lead,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = side, end = side, bottom = 8.dp),
    )
}

/** "2019 to 2023 · 4 seasons · TV-14 · Drama · Ended" */
private fun showMeta(
    series: BaseItem,
    state: SeriesState,
): String {
    val d = series.data
    val seasons = state.seasons.size
    val status =
        when {
            d.status.equals("Ended", true) -> {
                "Ended"
            }

            // Approved: "New episodes on Fridays" in the info line when Jellyfin knows the day
            d.status.equals("Continuing", true) -> {
                d.airDays
                    ?.takeIf { it.size in 1..2 }
                    ?.joinToString(" and ") { day -> day.name.lowercase().replaceFirstChar { it.uppercase() } + "s" }
                    ?.let { "New episodes on $it" }
                    ?: "Still airing"
            }

            else -> {
                null
            }
        }
    return listOfNotNull(
        d.productionYear?.toString(),
        seasons.takeIf { it > 0 }?.let { if (it == 1) "1 season" else "$it seasons" },
        d.genres?.firstOrNull(),
        state.subDub,
        status,
    ).filter { it.isNotBlank() }.joinToString(" · ")
}

/** "Created by **Dan Erickson**" (or the network) for the slim strip */
private fun showMakers(series: BaseItem): StripPart? {
    val created =
        series.data.people
            .orEmpty()
            .filter { it.type == PersonKind.CREATOR }
            .mapNotNull { it.name }
            .take(2)
            .joinToString(", ")
    if (created.isNotBlank()) return StripPart("Created by", created)
    val network =
        series.data.studios
            ?.mapNotNull { it.name }
            ?.take(2)
            ?.joinToString(", ")
    return network?.takeIf { it.isNotBlank() }?.let { StripPart("Network", it) }
}

/** "12 episodes left · 8 h 20 m" under the buttons once you've started a show */
private fun ShowProgress.words(): String? {
    if (!started || episodesLeft <= 0) return null
    val time =
        when {
            minutesLeft <= 0 -> null
            minutesLeft < 60 -> "$minutesLeft m"
            minutesLeft % 60 == 0L -> "${minutesLeft / 60} h"
            else -> "${minutesLeft / 60} h ${minutesLeft % 60} m"
        }
    val count = if (episodesLeft == 1) "1 episode left" else "$episodesLeft episodes left"
    return listOfNotNull(count, time).joinToString(" · ")
}

/** Seasons with more than this many episodes get group chips */
private const val LONG_SEASON = 50

/** Episodes per group chip */
private const val GROUP_SIZE = 25

/** A special Jellyfin shows inside a season (where it aired) */
private fun BaseItem.isSpecial(): Boolean = data.parentIndexNumber == 0

/** "E5", "Special" for specials, or on anime "E12 · #57" (counting every episode of the seasons before) */
private fun episodeNumber(
    episode: BaseItem,
    offset: Int?,
): String? {
    if (episode.isSpecial()) {
        return if (com.github.damontecres.wholphin.services.NextEpisode
                .isMovieSpecial(episode.data)
        ) {
            "Movie"
        } else {
            "Special"
        }
    }
    val number = episode.data.indexNumber ?: return null
    return if (offset != null && offset > 0) "E$number · #${offset + number}" else "E$number"
}

/** How many episodes the seasons before this one have (not counting Specials), or null if unknown */
private fun animeOffset(
    seasons: List<BaseItem?>,
    seasonIndex: Int,
): Int? {
    if (seasonIndex <= 0) return 0
    var total = 0
    seasons.take(seasonIndex).forEach { season ->
        if (season == null) return null
        if (season.data.indexNumber == 0) return@forEach
        total += season.data.childCount ?: return null
    }
    return total
}

@Composable
private fun GroupChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    // Approved gc-square: squarer white chips for groups (seasons stay round and blue)
    val shape = BenflixShapes.Card
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (selected) BenflixColors.Text else BenflixColors.Raised,
                contentColor = if (selected) BenflixColors.Tray else BenflixColors.Soft,
                focusedContainerColor = if (selected) BenflixColors.Text else BenflixColors.FocusRow,
                focusedContentColor = if (selected) BenflixColors.Tray else BenflixColors.Text,
            ),
        border = doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(
            text = text,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}
