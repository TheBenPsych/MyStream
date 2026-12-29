package com.github.damontecres.wholphin.ui.detail.series

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.services.ShowProgress
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.cards.EpisodeStandIn
import com.github.damontecres.wholphin.ui.cards.OVER_LIT_CARD
import com.github.damontecres.wholphin.ui.cards.hasOwnPicture
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.rateIcon
import com.github.damontecres.wholphin.ui.components.rateWord
import com.github.damontecres.wholphin.ui.components.rememberLoved
import com.github.damontecres.wholphin.ui.detail.AskForSimilarRow
import com.github.damontecres.wholphin.ui.detail.askForSimilarName
import com.github.damontecres.wholphin.ui.detail.title.CalmWordTab
import com.github.damontecres.wholphin.ui.detail.title.StripPart
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.detail.title.TitleCastRow
import com.github.damontecres.wholphin.ui.detail.title.TitleLit
import com.github.damontecres.wholphin.ui.detail.title.TitleMoreItem
import com.github.damontecres.wholphin.ui.detail.title.TitleMorePanel
import com.github.damontecres.wholphin.ui.detail.title.TitleNamedRow
import com.github.damontecres.wholphin.ui.detail.title.TitleOverview
import com.github.damontecres.wholphin.ui.detail.title.TitlePage
import com.github.damontecres.wholphin.ui.detail.title.TitlePicture
import com.github.damontecres.wholphin.ui.detail.title.TitlePosterRow
import com.github.damontecres.wholphin.ui.detail.title.TitleReviewsRow
import com.github.damontecres.wholphin.ui.detail.title.TitleTab
import com.github.damontecres.wholphin.ui.detail.title.TitleTop
import com.github.damontecres.wholphin.ui.detail.title.endsAtWords
import com.github.damontecres.wholphin.ui.detail.title.logoChoiceItem
import com.github.damontecres.wholphin.ui.detail.title.rememberScoreParts
import com.github.damontecres.wholphin.ui.detail.title.titleDetails
import com.github.damontecres.wholphin.ui.detail.title.titleLinks
import com.github.damontecres.wholphin.ui.door.TopLine
import com.github.damontecres.wholphin.ui.door.WIDE_CARD_WIDTH
import com.github.damontecres.wholphin.ui.door.doorFocusBorder
import com.github.damontecres.wholphin.ui.door.progress
import com.github.damontecres.wholphin.ui.main.oneScore
import com.github.damontecres.wholphin.ui.main.rememberSaidNow
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.premiereDay
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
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
    /** Liked or not (null = take the rating off), and whether it was "Love it" */
    val rate: (likes: Boolean?, loved: Boolean) -> Unit,
    val markShowWatched: () -> Unit,
    val pickSeason: (Int) -> Unit,
    val openItem: (BaseItem) -> Unit,
    val openPerson: (Person) -> Unit,
    val fixMatch: (() -> Unit)?,
    val request: (() -> Unit)?,
    val openAsk: (DiscoverItem) -> Unit,
    /** Easier to use 24: a genre, network or creator pressed in About */
    val openLink: (com.github.damontecres.wholphin.ui.nav.Destination) -> Unit,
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
    // Sub and dub (Ben 2026-12-18): Tower's one list says which voices this show has (D4) and the Sub / Dub
    // button beside Play picks which ones it starts with (D5)
    val subDubInfo =
        com.github.damontecres.wholphin.ui.components
            .rememberSubDub(series.id)
    val voiceMode =
        com.github.damontecres.wholphin.ui.components
            .rememberVoicesMode(series.data)
    val anime = state.subDub != null || subDubInfo != null
    // D6: a partly dubbed show works out its SUB ONLY episodes as the page opens (not only once About is reached)
    if (subDubInfo?.partial == true && !easy) LoadSubOnlyTags(series)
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
            .hiltViewModel(key = "watch-order-${series.id}")
    // Calm B3: the page opens at once; the tab appears when Tower answers (anime, and shows with spin-offs)
    androidx.compose.runtime.LaunchedEffect(series.id) { watchOrder.load(series.id, watchQuery) }
    val franchise = watchOrder.info.collectAsState().value
    // Ben 2026-11-22: the Rate button shows the choice you just made right away (likes, and loved),
    // instead of waiting for the server copy, which could come back stale and flip it back to "Rate"
    var ratePick by remember(series.id) { mutableStateOf<Pair<Boolean?, Boolean>?>(null) }
    val likes = ratePick.let { if (it != null) it.first else series.data.userData?.likes }
    val lovedHere = rememberLoved(series.id)
    val loved = ratePick?.second ?: lovedHere
    val trailer = state.trailers.firstOrNull()
    val buttons =
        buildList {
            add(
                TitleButton(
                    label =
                        (state.nextUpLabel ?: "Play") +
                            com.github.damontecres.wholphin.ui.components
                                .voicesPlayWords(subDubInfo, voiceMode.value),
                    // "Resume S1 E4", then only "Resume" and the line under it says which one
                    shorter = state.nextUpLabel?.let { listOf(it.replace(" · ", " "), it.substringBefore(' ')) } ?: listOf("Play"),
                    which =
                        state.nextUp?.let {
                            listOfNotNull(
                                state.nextUpLabel?.substringAfter(' '),
                                it.name.takeIf { _ ->
                                    it.parentIndexNumber != 0
                                },
                            ).joinToString(" · ")
                        },
                    icon = BenflixIcon.PLAY,
                    onClick = actions.playNext,
                    note = state.progress?.words(),
                    // Calm T2: the aqua line under the buttons for how much of the show you've watched
                    progress = state.progress?.takeIf { it.started }?.let { showSeen(series) },
                    noteUnder = true,
                ),
            )
            if (!easy && subDubInfo?.dub == true && subDubInfo.sub) {
                add(
                    com.github.damontecres.wholphin.ui.components
                        .voicesButton(series.id, voiceMode),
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
            add(
                TitleButton(
                    label = if (series.favorite) "On My List" else "My List",
                    shorter = if (series.favorite) listOf("On list") else emptyList(),
                    icon = if (series.favorite) BenflixIcon.CHECK else BenflixIcon.PLUS,
                    onClick = { actions.setMyList(!series.favorite) },
                ),
            )
            // Full check 2G (Ben 2026-12-21): Rate is a button here too, like on movies (it was tucked inside More)
            add(
                TitleButton(
                    label = rateWord(likes, loved),
                    icon = rateIcon(likes),
                    onClick = { showRate = true },
                ),
            )
            add(TitleButton(label = "More", icon = BenflixIcon.MORE, onClick = { showMore = true }))
        }
    // On a TV the page stands like Home (Ben 2026-12-28), and its words follow the episode the remote is on
    val asHome = rememberIsTv() && !easy && !KidsLook.on
    val litEpisode = remember(series.id) { mutableStateOf<BaseItem?>(null) }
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
                    TitleTab("Episodes", heading = false, pinFirstRow = true) { scope ->
                        EpisodesSection(
                            seasons = state.seasons,
                            seasonIndex = state.inlineSeasonIndex,
                            episodes = state.inlineEpisodes,
                            landId = state.landEpisodeId,
                            // Anime: "S3 E12 · #57", counting every episode of the seasons before
                            numberOffset = if (anime) animeOffset(state.seasons, state.inlineSeasonIndex) else null,
                            side = scope.side,
                            big = easy,
                            wide = scope.wide,
                            onPickSeason = actions.pickSeason,
                            onPlay = { actions.playEpisode(it, false) },
                            onHold = if (easy) null else ({ held = it }),
                            onLit = if (asHome) ({ litEpisode.value = it }) else null,
                        )
                        if (!easy) {
                            NextSeasonAsk(
                                seriesId = series.id,
                                modifier = Modifier.padding(start = scope.side, end = scope.side, top = 12.dp),
                                sayWhen = false,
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
            // Glowfin Specials & bonus (Ben 2026-11-27): deleted scenes, behind the scenes, interviews...
            val bonus = (state.seriesExtras + state.extras).distinctBy { "${it.type}|${it.title}" }
            if (bonus.isNotEmpty() && actions.openExtra != null) {
                add(TitleTab("Bonus") { scope -> BonusRow(scope, bonus, actions.openExtra) })
            }
            // Calm T3: Ask for similar sits inside More like this
            val askSimilar = !easy && (state.discovered.isNotEmpty() || state.discoveredMore.isNotEmpty())
            if (state.similar.isNotEmpty() || askSimilar) {
                add(
                    TitleTab("More like this") { scope ->
                        val both = state.similar.isNotEmpty() && askSimilar
                        TitlePosterRow(scope, state.similar, actions.openItem, name = if (both) "More like this" else null)
                        if (askSimilar) {
                            TitleNamedRow(askForSimilarName(state.askKind, show = true) + " · not on Glowfin yet", scope) {
                                AskForSimilarRow(
                                    best = state.discovered,
                                    more = state.discoveredMore,
                                    side = scope.side,
                                    showName = !scope.wide,
                                    onClick = actions.openAsk,
                                )
                            }
                        }
                    },
                )
            }
            // Calm T3 (Ben 2026-12-02): Cast and crew and Characters and voices are round faces inside About
            add(
                TitleTab("About", info = true) { scope ->
                    TitleOverview(
                        scope = scope,
                        title = series.title.orEmpty(),
                        story = series.data.overview,
                        strip = if (asHome) strip + scores.drop(1) else strip,
                        extra = if (anime && !easy) ({ AnimeFacts(series) }) else null,
                        details = remember(series, state.isAdmin) { titleDetails(series, state.isAdmin, show = true) },
                        links = if (easy) emptyMap() else remember(series) { titleLinks(series, show = true, open = actions.openLink) },
                    )
                    if (!easy && state.people.isNotEmpty()) {
                        TitleNamedRow("Cast and crew", scope, top = true) { TitleCastRow(scope, state.people, actions.openPerson) }
                    }
                    if (anime && !easy) {
                        AnimeRows(series, Modifier.padding(start = scope.side, top = 14.dp), withMovies = franchise == null)
                    }
                    if (!easy && reviews.isNotEmpty()) {
                        TitleNamedRow("What people said", scope, top = true) { TitleReviewsRow(scope, reviews) }
                    }
                },
            )
            // Ben 2026-12-10: Watch order is always the second tab
            if (franchise != null) {
                add(
                    minOf(1, size),
                    TitleTab("Watch order", scrolls = false) { scope ->
                        WatchOrderSection(scope, watchOrder)
                    },
                )
            }
        }
    // Ben 2026-12-26: "New episode Sunday" stood under the episodes, cut off by the bottom of the TV with nothing to
    // press, so the remote couldn't get to it. It is part of the line of facts at the top now, like in the browser
    val nextAir = if (easy) null else rememberNextAir(series.id)
    val line =
        rememberSaidNow(series, state.nextUp, state.inlineEpisodes, state.progress) { today, at ->
            TopLine.showPage(
                series = series,
                next = state.nextUp,
                season = state.inlineEpisodes,
                started = state.progress?.started == true,
                episodesLeft = state.progress?.episodesLeft,
                minutesLeft = state.progress?.minutesLeft ?: 0L,
                today = today,
                at = at,
            ) ?: "".takeIf { state.progress == null }
        }
    TitlePage(
        top =
            if (asHome) {
                TitleTop(
                    line = line,
                    facts =
                        remember(series, state.seasons.size, state.subDub, subDubInfo, nextAir, scores) {
                            showMeta(
                                series,
                                state.copy(subDub = subDubInfo?.label ?: state.subDub),
                                nextAir,
                                listOfNotNull(series.data.officialRating, scores.oneScore()),
                            )
                        },
                    lit = { litEpisode.value?.let { litWords(it) } },
                )
            } else {
                null
            },
        title = series.title.orEmpty(),
        originalTitle = series.data.originalTitle,
        accent = BenflixColors.Shows,
        picture = TitlePicture.Backdrop(series),
        info =
            remember(series, state.seasons.size, state.subDub, subDubInfo, nextAir) {
                showMeta(series, state.copy(subDub = subDubInfo?.label ?: state.subDub), nextAir)
            },
        // D4: "English dub: Seasons 1 to 4, all 52 episodes · Japanese with subtitles" under the buttons
        statusLine = if (easy) null else subDubInfo?.lines(show = true)?.joinToString(" · ")?.takeIf { it.isNotBlank() },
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
                            ratePick = v to false
                            actions.rate(v, false)
                        },
                        selected = likes == false,
                    ),
                    BenflixChoice(
                        "I like it",
                        {
                            val v = if (likes == true && !loved) null else true
                            ratePick = v to false
                            actions.rate(v, false)
                        },
                        selected = likes == true && !loved,
                    ),
                    BenflixChoice(
                        "Love it",
                        {
                            ratePick = true to true
                            actions.rate(true, true)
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

/**
 * Calm T4/T5/T8 (Ben 2026-12-02): the season line, then the episodes.
 * TV: seasons as plain words (white for the one you're on, a thin line under each for how much you've watched,
 * aqua part way, grey when finished). Every episode of the season is in one row, however long the season is
 * (Ben 2026-12-17 took the 1-25 / 26-50 groups out). One row of
 * episode pictures (outline for the remote, nothing grows, round tick when watched), and one line under it for
 * the episode the remote is on: name, length and the start of its story.
 * Phones and upright tablets: the same season line you swipe, then the episodes as a list, a picture each.
 */
@Composable
private fun EpisodesSection(
    seasons: List<BaseItem?>,
    seasonIndex: Int,
    episodes: List<BaseItem>,
    /** Ben 2026-12-19: the episode whose card opened the page; the row starts on it when it's in this season */
    landId: java.util.UUID?,
    numberOffset: Int?,
    side: Dp,
    big: Boolean,
    wide: Boolean,
    onPickSeason: (Int) -> Unit,
    onPlay: (BaseItem) -> Unit,
    onHold: ((BaseItem) -> Unit)?,
    /** A page that stands like Home: its big words at the top are about the episode the remote is on (null = none) */
    onLit: ((BaseItem?) -> Unit)? = null,
) {
    val asHome = onLit != null
    var focused by remember(seasonIndex) { mutableStateOf<BaseItem?>(null) }
    val all = remember(episodes) { episodes.distinctBy { it.id } }
    // Some anime seasons already count on from the season before (S2 starts at E25): no "#" then
    val offset = remember(all, numberOffset) { numberOffset?.takeIf { all.firstOrNull { !it.isSpecial() }?.data?.indexNumber == 1 } }
    // Ben 2026-12-17: no 1-25 / 26-50 groups on long seasons any more, every episode of the season is in the list
    val shownEpisodes = all
    val startIndex =
        remember(shownEpisodes, landId) {
            shownEpisodes.indexOfFirst { it.id == landId }.takeIf { it >= 0 }
                ?: shownEpisodes.indexOfFirst { !it.played }.coerceAtLeast(0)
        }
    val rowState = androidx.compose.runtime.key(seasonIndex) { rememberLazyListState(initialFirstVisibleItemIndex = startIndex) }
    // Jellyfin feel E2 (Ben 2026-12-16): episode pictures as wide as Keep watching and Up next, one wide size everywhere
    val cardWidth =
        if (big) {
            260.dp
        } else if (asHome) {
            if (seasons.size > 1) HOME_EPISODE_UNDER_SEASONS else HOME_EPISODE
        } else {
            WIDE_CARD_WIDTH
        }
    // E1: true while the remote is on the row of episodes
    var inRow by remember { mutableStateOf(false) }
    // Full check 2F (Ben 2026-12-21): the name shows once, under its picture. Only when it was too long to fit there
    // does the line under the row say it in full
    var nameCut by remember(seasonIndex) { mutableStateOf(false) }
    // Down from the tabs lands on the season you're on (the line remembers it)
    val seasonRow = rememberLazyListState(initialFirstVisibleItemIndex = (seasonIndex - 1).coerceAtLeast(0))
    val selectedSeason = remember { FocusRequester() }
    // The tab bar rule: Down from the season words goes onto the episodes
    val episodesRow = remember { FocusRequester() }
    Column(Modifier.fillMaxWidth()) {
        // (a show with one season has no word to pick)
        if (!asHome || seasons.size > 1) {
            LazyRow(
                state = seasonRow,
                contentPadding = PaddingValues(start = side - 14.dp, end = side),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .padding(
                            bottom =
                                if (asHome) {
                                    4.dp
                                } else if (wide) {
                                    8.dp
                                } else {
                                    10.dp
                                },
                        ).tabLineDown(if (wide) episodesRow else null)
                        .focusRestorer(selectedSeason)
                        // E1: the row slides up over this line while the remote is on it; no sliver of it is left showing
                        .graphicsLayer { alpha = if (wide && inRow && !asHome) 0f else 1f },
            ) {
                itemsIndexed(seasons, key = { index, _ -> "season-$index" }) { index, season ->
                    val selected = index == seasonIndex
                    CalmWordTab(
                        text = season?.name ?: "Season ${index + 1}",
                        selected = selected,
                        wide = wide,
                        small = true,
                        seen = remember(season) { season?.let(::seasonSeen) },
                        onClick = { onPickSeason(index) },
                        modifier = if (selected) Modifier.focusRequester(selectedSeason) else Modifier,
                    )
                }
            }
        }
        if (wide) {
            // Jellyfin feel J1: the lit episode stays on the left line and the row slides under it, like every row of covers
            CoverRowMotion(side) {
                LazyRow(
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = side),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier =
                        Modifier.focusRequester(episodesRow).onFocusChanged {
                            inRow = it.hasFocus
                            if (!it.hasFocus) onLit?.invoke(null)
                        },
                ) {
                    itemsIndexed(shownEpisodes, key = { _, it -> it.id.toString() }) { _, ep ->
                        EpisodeCard(
                            episode = ep,
                            number = episodeNumber(ep, offset),
                            width = cardWidth,
                            onClick = { onPlay(ep) },
                            onLongClick = onHold?.let { hold -> { hold(ep) } },
                            onFocus = {
                                focused = ep
                                onLit?.invoke(ep)
                            },
                            lit = focused?.id == ep.id,
                            nameBelow = !asHome && inRow && focused?.id == ep.id,
                            onLitNameCut = { nameCut = it },
                        )
                    }
                }
            }
            // Jellyfin feel E1 (Ben 2026-12-16): under the row, the episode the remote is on gets a line of facts
            // (number, name, length, the day it aired, when it would end) and then its story. Two lines of story
            // fit above the bottom of a TV with the E2 pictures, three on a taller screen, one on the big Kids
            // page. The space is always kept, so nothing moves when the words change, and the words only show
            // while the remote is on the row.
            if (!asHome) {
                LitEpisodeWords(
                    episode = focused,
                    number = focused?.let { episodeNumber(it, offset) },
                    sayName = nameCut,
                    storyLines =
                        when {
                            big -> 1
                            LocalConfiguration.current.screenHeightDp >= TALL_SCREEN -> 3
                            else -> 2
                        },
                    modifier =
                        Modifier
                            .padding(start = side, end = side, top = 4.dp)
                            .widthIn(max = 900.dp)
                            .graphicsLayer { alpha = if (inRow) 1f else 0f },
                )
            }
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = side),
            ) {
                shownEpisodes.forEach { ep ->
                    EpisodeListRow(
                        episode = ep,
                        number = episodeNumber(ep, offset),
                        onClick = { onPlay(ep) },
                        onLongClick = onHold?.let { hold -> { hold(ep) } },
                    )
                }
            }
        }
    }
}

/** The words at the top while the remote is on an episode: "S1 · E7 · Low Water · Jun 16, 2010" */
@Composable
private fun litWords(episode: BaseItem): TitleLit {
    val line = rememberSaidNow(episode) { today, at -> TopLine.about(episode, today, at) }
    return TitleLit(
        line = line,
        facts =
            remember(episode) {
                val d = episode.data
                val aired =
                    d.premiereDay?.format(
                        java.time.format.DateTimeFormatter
                            .ofPattern("MMM d, yyyy", java.util.Locale.getDefault()),
                    )
                listOfNotNull(
                    d.parentIndexNumber?.takeIf { it > 0 }?.let { "S$it" },
                    episodeNumber(episode, null),
                    episode.name,
                    aired,
                ).joinToString(" · ")
            },
        story = episode.data.overview,
    )
}

/** An episode's picture on a page that stands like Home: they fit whole under its picture, names and all */
private val HOME_EPISODE = 214.dp
private val HOME_EPISODE_UNDER_SEASONS = 190.dp

/** A screen at least this tall (dp) has room for a third line of the lit episode's story */
private const val TALL_SCREEN = 600

/**
 * E1: "31m · Jun 16, 2010 · Ends 9:42 PM", then the story of the episode the remote is on. [sayName] puts the number
 * and name first, for a name that was cut off under its picture.
 */
@Composable
private fun LitEpisodeWords(
    episode: BaseItem?,
    number: String?,
    sayName: Boolean,
    storyLines: Int,
    modifier: Modifier = Modifier,
) {
    val ends = endsAtWords(episode)
    val facts =
        remember(episode, number, ends, sayName) {
            androidx.compose.ui.text.buildAnnotatedString {
                if (episode == null) return@buildAnnotatedString
                if (sayName) {
                    withStyle(
                        androidx.compose.ui.text
                            .SpanStyle(color = Color.White, fontWeight = FontWeight.Medium),
                    ) {
                        append(listOfNotNull(number, episode.name).joinToString(" · "))
                    }
                }
                val aired =
                    episode.data.premiereDay?.format(
                        java.time.format.DateTimeFormatter
                            .ofPattern("MMM d, yyyy", java.util.Locale.getDefault()),
                    )
                val more = listOfNotNull(runtimeWords(episode), aired, ends)
                if (sayName && more.isNotEmpty()) append(" · ")
                append(more.joinToString(" · "))
            }
        }
    Column(modifier) {
        Text(
            text = facts,
            color = BenflixColors.Soft,
            fontSize = BenflixType.small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text =
                episode
                    ?.data
                    ?.overview
                    ?.takeIf { it.isNotBlank() }
                    .orEmpty(),
            color = BenflixColors.Soft,
            fontSize = BenflixType.small,
            minLines = storyLines,
            maxLines = storyLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "24m", "1 h 2 m" */
private fun runtimeWords(episode: BaseItem): String? {
    val ticks = episode.data.runTimeTicks ?: return null
    val minutes = (ticks / 600_000_000L).toInt()
    if (minutes <= 0) return null
    return if (minutes < 60) "${minutes}m" else "${minutes / 60} h ${minutes % 60} m"
}

/** Phones (T8): one episode as a line you tap, its picture on the left */
@Composable
private fun EpisodeListRow(
    episode: BaseItem,
    number: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusRow,
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = BenflixColors.FocusRow,
                pressedContentColor = BenflixColors.Text,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EpisodePicture(episode, 128.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    text = listOfNotNull(number, episode.name).joinToString(" · "),
                    color = BenflixColors.Text,
                    fontSize = BenflixType.small,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // Sub and dub D6: "Sub only" on episodes the dub hasn't reached
                val subOnly =
                    com.github.damontecres.wholphin.services
                        .subOnlyFor(episode)
                listOfNotNull(
                    runtimeWords(episode),
                    if (subOnly) "Sub only" else null,
                ).joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                    Text(text = it, color = BenflixColors.Soft, fontSize = BenflixType.tag, modifier = Modifier.padding(top = 3.dp))
                }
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

/**
 * A wide episode picture with "E5 · Name" under it (calm T4), an aqua line for how far you are and a small round
 * tick when watched. Jellyfin feel J3 (Ben 2026-12-15): on the calm look it is lit the same way as every cover and
 * wide card (the frame, shadow and small lift fade on together); this row had been missed.
 */
@Composable
internal fun EpisodeCard(
    episode: BaseItem,
    number: String?,
    width: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    lit: Boolean = false,
    /** Says whether this card's name was cut off, while it's the lit one */
    onLitNameCut: ((Boolean) -> Unit)? = null,
    /** The line under the row says a name that is too long for here, so this says only "E3" and it isn't there twice */
    nameBelow: Boolean = false,
) {
    var cut by remember(episode.id) { mutableStateOf(false) }
    if (lit && onLitNameCut != null) {
        androidx.compose.runtime.LaunchedEffect(cut) { onLitNameCut(cut) }
    }
    val upcoming = episode.data.premiereDay?.isAfter(java.time.LocalDate.now()) == true
    val shape = BenflixShapes.Card
    Column(modifier.width(width)) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = ClickableSurfaceDefaults.shape(shape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = BenflixColors.Raised,
                    focusedContainerColor = BenflixColors.Raised,
                ),
            border = if (GlowfinTheme.calm) ClickableSurfaceDefaults.border() else doorFocusBorder(shape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier =
                Modifier
                    .then(if (GlowfinTheme.calm) Modifier.glowFocus(shape, cover = true) else Modifier)
                    .size(width, width * 9f / 16f)
                    .onFocusChanged { if (it.isFocused) onFocus() },
        ) { EpisodePictureInside(episode, width) }
        Text(
            text = if (nameBelow && cut && number != null) number else listOfNotNull(number, episode.name).joinToString(" · "),
            color = if (lit) BenflixColors.Text else BenflixColors.Soft,
            fontSize = BenflixType.small,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // (stays true once found: the short "E3" always fits)
            onTextLayout = { if (it.hasVisualOverflow) cut = true },
            modifier = Modifier.zIndex(OVER_LIT_CARD).padding(top = 7.dp),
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

/** Phones: an episode picture on its own (in the episode list) */
@Composable
private fun EpisodePicture(
    episode: BaseItem,
    width: Dp,
) {
    Box(
        Modifier
            .size(width, width * 9f / 16f)
            .clip(BenflixShapes.Card)
            .background(BenflixColors.Raised),
    ) { EpisodePictureInside(episode, width) }
}

/** What's inside an episode picture: the picture (or the stand-in), SPECIAL / MOVIE tag, tick and progress */
@Composable
private fun EpisodePictureInside(
    episode: BaseItem,
    width: Dp,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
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
                color = BenflixColors.Text,
                fontSize = BenflixType.tag,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.sp,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(Color(0xB0000000), BenflixShapes.Small)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (!episode.isSpecial() &&
            com.github.damontecres.wholphin.services
                .subOnlyFor(episode)
        ) {
            // Sub and dub D6 (Ben 2026-12-18): in a partly dubbed show, episodes the dub hasn't reached
            Text(
                text = "SUB ONLY",
                color = BenflixColors.Soft,
                fontSize = BenflixType.tag,
                fontWeight = FontWeight.SemiBold,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(BenflixColors.Tray.copy(alpha = .85f), BenflixShapes.Small)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (episode.played) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(20.dp)
                        .background(Color(0xB0000000), CircleShape),
            ) { BenflixIconImage(BenflixIcon.CHECK, color = Color.White, size = 13.dp) }
        }
        if (progress != null) {
            com.github.damontecres.wholphin.ui.detail.title.CalmProgressBar(
                progress = progress,
                width = width - 16.dp,
                track = Color.White.copy(alpha = .25f),
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 7.dp),
            )
        }
    }
}

/** "2019 to 2023 · 4 seasons · TV-14 · Drama · Ended" */
private fun showMeta(
    series: BaseItem,
    state: SeriesState,
    nextAir: java.time.LocalDate?,
    /** Said after the seasons: the age rating and the score, where they have no line of their own */
    more: List<String> = emptyList(),
): String {
    val d = series.data
    val seasons = state.seasons.size
    val status =
        when {
            nextAir != null -> {
                "New episode ${airDayWords(nextAir)}"
            }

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
        more.joinToString(" · "),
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

/** A special Jellyfin shows inside a season (where it aired) */
private fun BaseItem.isSpecial(): Boolean = data.parentIndexNumber == 0

/** "E5", "Special" for specials, or on anime "E12 · #57" (counting every episode of the seasons before) */
internal fun episodeNumber(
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

/** How much of the whole show you've watched, 0 to 1, or null when unknown */
private fun showSeen(series: BaseItem): Float? {
    val all = series.data.recursiveItemCount ?: return null
    val unplayed = series.data.userData?.unplayedItemCount ?: return null
    if (all <= 0) return null
    return ((all - unplayed).coerceIn(0, all).toFloat() / all).takeIf { it > 0f }
}
