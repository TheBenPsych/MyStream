package com.github.damontecres.wholphin.ui.discover

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.detail.discover.AdultContentFlags
import com.github.damontecres.wholphin.ui.detail.discover.ExplicitFlags
import com.github.damontecres.wholphin.ui.detail.discover.isAdultAge
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.main.LIGHT_COVER
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.toLocalDate
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.ScrollToTopBringIntoViewSpec
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.ui.util.rememberStoppedOn
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

/*
 * Requests > Coming soon (Ben 2026-12-26). Two rows, because "coming out" means two things: what can be had at home this
 * week, by day, and what is only in theaters. US days only. Tower picks about a dozen for each person and changes most
 * of them every day (server/benflix_coming.py); See all has every one.
 */

/** A title that's coming, and when it can be had at home */
internal class ComingTitle(
    val item: DiscoverItem,
    /** null = no day yet */
    val home: LocalDate?,
    /** The number of the season that starts, for a show */
    val season: Int?,
    /** Why it's for this person ("From the director of Heat"), or null */
    val why: String?,
)

internal class Coming(
    val home: List<ComingTitle>,
    val homeAll: List<ComingTitle>,
    val theaters: List<ComingTitle>,
    val theatersAll: List<ComingTitle>,
)

@HiltViewModel
class ComingViewModel
    @Inject
    constructor(
        private val helper: GameLibraryClient,
        private val seerrService: SeerrService,
    ) : ViewModel() {
        internal val page = MutableStateFlow<Coming?>(null)

        /** Tower didn't answer, and there is nothing from last time */
        val failed = MutableStateFlow(false)
        private var job: Job? = null

        /** Keeps asking until Tower has looked everything up */
        fun load() {
            if (job?.isActive == true) return
            job =
                viewModelScope.launchIO {
                    while (true) {
                        val now = answer()
                        if (now != null && !now.optBoolean("building")) {
                            page.value =
                                Coming(
                                    home = titles(now.optJSONArray("home")),
                                    homeAll = titles(now.optJSONArray("homeAll")),
                                    theaters = titles(now.optJSONArray("theaters")),
                                    theatersAll = titles(now.optJSONArray("theatersAll")),
                                )
                            failed.value = false
                            return@launchIO
                        }
                        if (page.value != null) return@launchIO
                        failed.value = now == null
                        delay(if (now == null) ASK_AGAIN_MS else BUILDING_MS)
                    }
                }
        }

        /** Nobody is looking at the page: stop asking ([load] starts again) */
        fun rest() {
            job?.cancel()
        }

        private suspend fun answer(): JSONObject? =
            try {
                helper.getJsonKept(PATH)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Coming soon")
                null
            }

        private suspend fun titles(all: JSONArray?): List<ComingTitle> =
            all.objects().mapNotNull { p ->
                ComingTitle(
                    item = seerrService.towerTitle(p) ?: return@mapNotNull null,
                    home = toLocalDate(p.words("homeDay")),
                    season = p.optInt("season").takeIf { it > 0 },
                    why = p.words("reason"),
                )
            }

        private companion object {
            const val PATH = "/api/requests/coming"
            const val BUILDING_MS = 5_000L
            const val ASK_AGAIN_MS = 20_000L
        }
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ComingSoon(
    viewModel: BenflixRequestsViewModel,
    isTv: Boolean,
    /** TV: how far down the header (and the words in it) reach */
    top: Dp,
    coming: ComingViewModel = hiltViewModel(),
    forYou: ForYouViewModel = hiltViewModel(),
    music: MusicRequestsViewModel = hiltViewModel(),
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refreshRequested()
        coming.load()
        onPauseOrDispose { coming.rest() }
    }
    val page by coming.page.collectAsState()
    val failed by coming.failed.collectAsState()
    val gone by forYou.gone.collectAsState()
    val hidden by viewModel.hidden.collectAsState()
    val asked by viewModel.askedKeys.collectAsState()
    val ratings by viewModel.ratings.collectAsState()
    val explicit by ExplicitFlags.flagged.collectAsState()
    val adults by AdultContentFlags.flagged.collectAsState()
    LaunchedEffect(page) { viewModel.loadRatings(page?.let { it.home + it.theaters }.orEmpty().map { it.item }) }

    val shown: (List<ComingTitle>) -> List<ComingTitle> = { all ->
        all
            .filter {
                val key = it.item.requestKey()
                key !in hidden && key !in explicit && it.item.towerKey() !in gone
            }.map {
                // (asked for from here: it stays, with its word)
                val now = it.item.requestKey() in asked && it.item.availability == SeerrAvailability.UNKNOWN
                val state = if (viewModel.isAdmin) SeerrAvailability.PROCESSING else SeerrAvailability.PENDING
                if (now) ComingTitle(it.item.copy(availability = state), it.home, it.season, it.why) else it
            }
    }
    val home = remember(page, hidden, gone, explicit, asked) { shown(page?.home.orEmpty()) }
    val homeAll = remember(page, hidden, gone, explicit, asked) { shown(page?.homeAll.orEmpty()) }
    val theaters = remember(page, hidden, gone, explicit, asked) { shown(page?.theaters.orEmpty()) }
    val theatersAll = remember(page, hidden, gone, explicit, asked) { shown(page?.theatersAll.orEmpty()) }

    var menuItem by remember { mutableStateOf<DiscoverItem?>(null) }
    ForYouPanels(
        viewModel = viewModel,
        music = music,
        item = menuItem,
        song = null,
        isTv = isTv,
        onNo = { forYou.no(it.towerKey(), it.title.orEmpty()) },
        onClose = { menuItem = null },
    )

    val describe: (ComingTitle) -> OnForYou = { one ->
        val item = one.item
        OnForYou(
            reason = one.bigWords(),
            title = item.title.orEmpty(),
            facts =
                listOfNotNull(
                    if (item.type == SeerrItemType.MOVIE) "Movie" else "Show",
                    item.releaseDate?.year?.toString(),
                    ratings[item.requestKey()]?.age,
                    one.why,
                ).joinToString(" · "),
            story = item.overview,
            picture = item.backDropUrl,
            cover = item.posterUrl,
            adult = isAdultAge(ratings[item.requestKey()]?.age) || item.requestKey() in adults,
        )
    }
    val focused = remember { mutableStateOf<OnForYou?>(null) }
    val first =
        (home + theaters).firstOrNull()?.let(describe)
            ?: when {
                failed -> plainWords("What's coming isn't ready yet", NOT_READY)
                page == null -> plainWords("Looking up what's coming", "The first time takes a minute or two.")
                else -> plainWords("Nothing new this week", "Come back in a day or two.")
            }

    val list = rememberLazyListState()
    val wall = rememberWall(list) { row -> if (row == THEATERS && home.isNotEmpty()) 1 else 0 }
    val litRow = remember { LitRow() }
    val cover: @Composable (ComingTitle, Boolean, Modifier) -> Unit = { one, atHome, modifier ->
        RequestPoster(
            item = one.item,
            width = if (isTv && atHome) DAY_COVER else LIGHT_COVER,
            showName = !isTv,
            subtitle = if (atHome) one.home?.let(::dayName) else one.homeWords(),
            // (the days stand over the first row; a phone says it under the name)
            cornerNote = one.season?.let { "Season $it" } ?: if (isTv && !atHome) one.shortWords() else null,
            onClick = { menuItem = one.item },
            onLongClick = { if (one.item.canAskFor()) viewModel.ask(one.item) else menuItem = one.item },
            onFocus = { focused.value = describe(one) },
            modifier = modifier,
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth
        Column(Modifier.fillMaxSize()) {
            if (isTv) ForYouTop(wide, top, rememberStoppedOn(focused, REST_MS), first)
            val defaultSpec = LocalBringIntoViewSpec.current
            val toTop = remember { ScrollToTopBringIntoViewSpec(0f) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (isTv) toTop else defaultSpec) {
                LazyColumn(
                    state = list,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 48.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f).onFocusChanged { if (!it.hasFocus) litRow.leave() },
                ) {
                    if (page == null) {
                        if (!isTv) {
                            item(key = "words") {
                                Column(Modifier.padding(horizontal = BenflixSpace.phoneEdge)) { ForYouWords(first) }
                            }
                        }
                        item(key = "loading") { LoadingPage(Modifier.height(200.dp), focusEnabled = false) }
                        return@LazyColumn
                    }
                    when (wall.open) {
                        HOME -> {
                            coverWall(wall, HOME_NAME, homeAll, isTv) { one, modifier -> cover(one, false, modifier) }
                            return@LazyColumn
                        }

                        THEATERS -> {
                            coverWall(wall, THEATERS_NAME, theatersAll, isTv) { one, modifier -> cover(one, false, modifier) }
                            return@LazyColumn
                        }
                    }
                    if (home.isEmpty() && theaters.isEmpty() && !isTv) {
                        item(key = "words") {
                            Column(Modifier.padding(horizontal = BenflixSpace.phoneEdge)) { ForYouWords(first) }
                        }
                    }
                    if (home.isNotEmpty()) {
                        item(key = HOME) {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow(HOME, litRow, Modifier.wallRow(wall, HOME)) {
                                    ComingRow(
                                        name = HOME_NAME,
                                        say = "Ask now and we'll get it that day",
                                        titles = home,
                                        isTv = isTv,
                                        days = true,
                                        onAll = if (homeAll.size > home.size) ({ wall.show(HOME) }) else null,
                                    ) { one, modifier -> cover(one, true, modifier) }
                                }
                            }
                        }
                    }
                    if (theaters.isNotEmpty()) {
                        item(key = THEATERS) {
                            CompositionLocalProvider(LocalBringIntoViewSpec provides defaultSpec) {
                                DimmedRow(THEATERS, litRow, Modifier.wallRow(wall, THEATERS)) {
                                    ComingRow(
                                        name = THEATERS_NAME,
                                        say = "Not ready at home yet",
                                        titles = theaters,
                                        isTv = isTv,
                                        days = false,
                                        onAll = if (theatersAll.size > theaters.size) ({ wall.show(THEATERS) }) else null,
                                    ) { one, modifier -> cover(one, false, modifier) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One of the two rows. [days] = the day it's ready stands over the first cover of that day, with a line under it */
@Composable
private fun ComingRow(
    name: String,
    say: String,
    titles: List<ComingTitle>,
    isTv: Boolean,
    days: Boolean,
    onAll: (() -> Unit)?,
    cover: @Composable (ComingTitle, Modifier) -> Unit,
) {
    val wide = if (isTv && days) DAY_COVER else LIGHT_COVER
    Column(Modifier.fillMaxWidth().scrollAsOneBlock()) {
        val words: @Composable (Modifier) -> Unit = { modifier ->
            Text(text = say, color = BenflixColors.Muted, fontSize = BenflixType.small, maxLines = 1, modifier = modifier)
        }
        if (isTv) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RequestRowName(name, true, Modifier.weight(1f, fill = false))
                words(Modifier.padding(bottom = 8.dp))
            }
        } else {
            RequestRowName(name, false)
            words(Modifier.padding(start = BenflixSpace.tvEdge, bottom = 8.dp))
        }
        CoverRowMotion(BenflixSpace.tvEdge) {
            LazyRow(
                verticalAlignment = Alignment.Bottom,
                contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
            ) {
                itemsIndexed(titles, key = { _, t -> t.item.requestKey() }) { i, one ->
                    val newDay = i == 0 || titles[i - 1].home != one.home
                    val lastOfDay = i == titles.lastIndex || titles[i + 1].home != one.home
                    Column {
                        if (days) {
                            DayOver(
                                day = one.home?.takeIf { newDay },
                                // (the line goes on over the gap to the next cover of the same day)
                                wide = if (lastOfDay) wide else wide + COVER_GAP,
                            )
                        }
                        Box(Modifier.padding(end = if (days && lastOfDay) DAY_GAP else COVER_GAP)) { cover(one, Modifier) }
                    }
                }
                if (onAll != null) {
                    item(key = "all") { SeeAllCover(wide, wide * 1.5f, onAll) }
                }
            }
        }
    }
}

@Composable
private fun DayOver(
    day: LocalDate?,
    wide: Dp,
) {
    Column(Modifier.width(wide).padding(bottom = 10.dp)) {
        Text(
            text = day?.let(::dayName).orEmpty(),
            color = BenflixColors.Soft,
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Box(
            Modifier
                .padding(top = 4.dp)
                .fillMaxWidth()
                .height(1.5.dp)
                .background(BenflixColors.Muted.copy(alpha = .5f)),
        )
    }
}

/** "Today", "Tomorrow" or "Tuesday" (the row is about the next seven days) */
internal fun dayName(
    day: LocalDate,
    today: LocalDate = LocalDate.now(),
): String =
    when (day) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
    }

/** The big words at the top: when it can be watched here */
internal fun ComingTitle.bigWords(today: LocalDate = LocalDate.now()): String {
    val day = home ?: return "In theaters now, no home date yet"
    if (day.isAfter(today.plusDays(6))) {
        return "In theaters now, home on ${day.month.getDisplayName(TextStyle.FULL, Locale.US)} ${day.dayOfMonth}"
    }
    val say = dayName(day, today).let { if (it == "Today" || it == "Tomorrow") it.lowercase() else "on $it" }
    return if (season != null) "Season $season starts $say" else "Ready at home $say"
}

/** The short words under a phone cover: "Home Jan 20" or "No date yet" */
internal fun ComingTitle.homeWords(): String {
    val day = home ?: return "No date yet"
    return "Home ${day.month.getDisplayName(TextStyle.SHORT, Locale.US)} ${day.dayOfMonth}"
}

/** On a TV cover, where there's room for one short word: "Jan 20" or "No date" */
internal fun ComingTitle.shortWords(): String = if (home == null) "No date" else homeWords().removePrefix("Home ")

private const val HOME = "home"
private const val THEATERS = "theaters"
private const val HOME_NAME = "Ready at home this week"
private const val THEATERS_NAME = "In theaters"

/** TV: a little smaller, so the covers and the days over them fit under the top */
private val DAY_COVER = 94.dp
private val COVER_GAP = 12.dp
private val DAY_GAP = 26.dp
