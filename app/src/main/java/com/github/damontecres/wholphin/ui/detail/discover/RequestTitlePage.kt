package com.github.damontecres.wholphin.ui.detail.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.DiscoverRating
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.cards.DiscoverItemCard
import com.github.damontecres.wholphin.ui.cards.DiscoverPersonRow
import com.github.damontecres.wholphin.ui.cards.ItemRow
import com.github.damontecres.wholphin.ui.cards.PersonCard
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.detail.title.StripPart
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.detail.title.TitleOverview
import com.github.damontecres.wholphin.ui.detail.title.TitlePage
import com.github.damontecres.wholphin.ui.detail.title.TitlePicture
import com.github.damontecres.wholphin.ui.detail.title.TitleRowName
import com.github.damontecres.wholphin.ui.detail.title.TitleTab
import com.github.damontecres.wholphin.ui.detail.title.TitleTextLink
import com.github.damontecres.wholphin.ui.discover.RequestPoster
import com.github.damontecres.wholphin.ui.discover.WishList
import com.github.damontecres.wholphin.ui.discover.WishListViewModel
import com.github.damontecres.wholphin.ui.discover.rememberCanRequestFor
import com.github.damontecres.wholphin.ui.discover.rememberRequestFor
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import kotlin.math.roundToInt

/**
 * Benflix Redesign 2: a movie or show that isn't on Benflix yet, on the shared title page frame.
 * Buttons: Ask for it (or where the ask is: waiting, on its way, Watch now), Ask for the rest (shows
 * partly here), Trailer (greyed out when there isn't one), Cancel my ask. Tabs: Overview (story, scores,
 * who asked with Approve / Decline for Ben, tags), More to ask for, Cast.
 */
@Composable
fun RequestTitlePage(
    isMovie: Boolean,
    tmdbId: Int?,
    title: String,
    story: String?,
    info: String,
    backdropUrl: String?,
    availability: SeerrAvailability,
    isAdmin: Boolean,
    canRequest: Boolean,
    canCancel: Boolean,
    cantFind: Boolean,
    trailers: List<Trailer>,
    rating: DiscoverRating?,
    similar: List<DiscoverItem>,
    recommended: List<DiscoverItem>,
    people: List<DiscoverItem>,
    requestOnClick: () -> Unit,
    cancelOnClick: () -> Unit,
    goToOnClick: () -> Unit,
    trailerOnClick: (Trailer) -> Unit,
    onClickItem: (DiscoverItem) -> Unit,
    onClickPerson: (DiscoverItem) -> Unit,
    modifier: Modifier = Modifier,
    /** Streaming services that have it right now ("Netflix", "Hulu"), so nobody waits for a download they don't need */
    streamingOn: List<String> = emptyList(),
    /** TMDB's poster for it, kept with the My List entry */
    posterPath: String? = null,
    wishViewModel: WishListViewModel = hiltViewModel(),
    /**
     * Ben 2026-11-28: seasons of a show that's here which aren't asked for or on Glowfin yet (Edgerunners season 2),
     * as (name, air date "2026-05-01" or null). They get their own Ask button.
     */
    openSeasons: List<Pair<String, String?>> = emptyList(),
    /** Ben 2026-12-26: it's asked for and got a yes, but Seerr's notes don't show anything getting it */
    maybeStuck: Boolean = false,
) {
    val kids by KidsMode.active.collectAsState()
    // Ben 2026-12-12 (bug check B1): cast and crew come as one list, and a person with two jobs (the director who also
    // wrote it) is in it twice. Two cards for the same person crashed the TV's Cast row, so each person shows once,
    // with their jobs joined on the one card
    val everyone = remember(people) { onePerPerson(people) }
    // My List for a title that isn't here yet: Tower keeps it and moves it to the real My List when it arrives
    val wishes by WishList.keys.collectAsState()
    LaunchedEffect(Unit) { wishViewModel.load() }
    val wished = tmdbId != null && WishList.key(isMovie, tmdbId) in wishes
    val here = availability == SeerrAvailability.AVAILABLE || availability == SeerrAvailability.PARTIALLY_AVAILABLE
    val blocked = cantFind && !here
    // Gone from Glowfin again, with no open ask: it can be asked for like any other
    val canAskNow = availability == SeerrAvailability.UNKNOWN || availability == SeerrAvailability.DELETED
    val asked = maybeStuck && availability == SeerrAvailability.PROCESSING
    // Ben only, at home: Tower knows for sure whether it's stuck, and can start it again right from the button
    val holdUp = if (asked && isAdmin && !kids && tmdbId != null) hiltViewModel<HoldUpViewModel>(key = "hold-up-$isMovie-$tmdbId") else null
    LaunchedEffect(holdUp) { if (tmdbId != null) holdUp?.load(isMovie, tmdbId) }
    val why = holdUp?.holdUp?.collectAsState()?.value
    val first =
        when {
            blocked -> {
                TitleButton("Couldn't find it", BenflixIcon.WARNING, {}, off = "Ben looked, but couldn't find this one yet")
            }

            kids && canAskNow -> {
                TitleButton("Ask for it", BenflixIcon.REQUESTS, {}, off = "Ask a grown-up to ask for this one")
            }

            canAskNow -> {
                TitleButton(
                    "Ask for it",
                    BenflixIcon.REQUESTS,
                    requestOnClick,
                    off = if (canRequest) null else "Your profile can't ask for these",
                )
            }

            availability == SeerrAvailability.PENDING -> {
                TitleButton(
                    if (isAdmin) "Waiting for you" else "Asked · waiting for Ben",
                    BenflixIcon.CALENDAR,
                    {},
                    note = if (isAdmin) "Approve or decline it in Overview" else "Ben has to say yes first",
                )
            }

            asked && why?.lookingAgain == true -> {
                TitleButton("On its way", BenflixIcon.DOWNLOAD, {}, note = "Tower is looking for it again")
            }

            asked && why?.lost == true -> {
                TitleButton(
                    "Try again",
                    BenflixIcon.REFRESH,
                    { holdUp?.lookAgain() },
                    note = "It was asked for, but nothing is looking for it right now",
                )
            }

            asked -> {
                TitleButton("Asked for already", BenflixIcon.CHECK, {}, note = "You can follow it in Requests")
            }

            availability == SeerrAvailability.PROCESSING -> {
                TitleButton("On its way", BenflixIcon.DOWNLOAD, {}, note = "Glowfin is getting it now")
            }

            here -> {
                TitleButton("Watch now", BenflixIcon.PLAY, goToOnClick)
            }

            else -> {
                TitleButton("Ask for it", BenflixIcon.REQUESTS, {}, off = "This one can't be asked for")
            }
        }
    val trailer = trailers.firstOrNull()
    // Glowfin new look (Ben 2026-11-22): Ben's For: Me picker sits here, next to Ask for it
    val canFor = rememberCanRequestFor(isAdmin)
    val forPick = if (canFor) rememberRequestFor() else null
    val buttons =
        buildList {
            add(first)
            if (forPick != null && canAskNow && canRequest && !blocked) {
                add(
                    TitleButton(
                        "For: ${forPick.forName}",
                        BenflixIcon.PERSON,
                        forPick.open,
                        note = "Who this ask is for. It goes on their list and they're told when it's ready",
                    ),
                )
            }
            if (!here && !kids && tmdbId != null) {
                add(
                    TitleButton(
                        if (wished) "On My List" else "My List",
                        if (wished) BenflixIcon.CHECK else BenflixIcon.PLUS,
                        {
                            wishViewModel.set(isMovie, tmdbId, title, posterPath, !wished)
                            // Not asked for yet: adding it to My List asks for it too
                            if (!wished && !blocked && canRequest && canAskNow) requestOnClick()
                        },
                        note =
                            if (wished) {
                                "On your list. It moves into My List the moment it arrives"
                            } else {
                                "Keeps it on your list and asks for it"
                            },
                    ),
                )
            }
            val gaps = if (!isMovie && here && !kids && canRequest && !cantFind) openSeasons else emptyList()
            if (gaps.isNotEmpty()) {
                val today =
                    java.time.LocalDate
                        .now()
                        .toString()
                val comes =
                    gaps
                        .singleOrNull()
                        ?.second
                        ?.take(10)
                        ?.takeIf { it > today }
                        ?.let {
                            runCatching {
                                java.time.LocalDate
                                    .parse(it)
                                    .format(
                                        java.time.format.DateTimeFormatter
                                            .ofPattern("MMMM d, yyyy", java.util.Locale.US),
                                    )
                            }.getOrNull()
                        }
                add(
                    TitleButton(
                        if (gaps.size == 1) "Ask for ${gaps[0].first}" else "Ask for the ${gaps.size} missing seasons",
                        BenflixIcon.REQUESTS,
                        requestOnClick,
                        note =
                            when {
                                comes != null -> "Comes out $comes. Ask now and it shows up when it airs"
                                gaps.size == 1 -> "This season isn't on Glowfin yet"
                                else -> "These seasons aren't on Glowfin yet"
                            },
                    ),
                )
            } else if (availability == SeerrAvailability.PARTIALLY_AVAILABLE && !cantFind && !kids) {
                add(TitleButton("Ask for the rest", BenflixIcon.REQUESTS, requestOnClick, note = "Some of it isn't on Glowfin yet"))
            }
            // Glowfin Specials & bonus (Ben 2026-11-27): a show that's all here can still ask for its specials
            if (!isMovie && availability == SeerrAvailability.AVAILABLE && canRequest && !kids && gaps.isEmpty()) {
                add(
                    TitleButton(
                        "Ask for specials",
                        BenflixIcon.REQUESTS,
                        requestOnClick,
                        note = "Specials that are part of the story, and bonus videos",
                    ),
                )
            }
            add(
                TitleButton(
                    "Trailer",
                    BenflixIcon.TRAILER,
                    { trailer?.let(trailerOnClick) },
                    off = if (trailer == null) "No trailer for this one yet" else null,
                ),
            )
            if (canCancel && !kids) {
                add(TitleButton("Cancel my ask", BenflixIcon.TRASH, cancelOnClick))
            }
        }
    // Glowfin Watch order (Ben 2026-11-28): the whole anime franchise in order, with Ask buttons
    val watchQuery =
        remember(isMovie, tmdbId) {
            com.github.damontecres.wholphin.ui.detail.series
                .watchOrderQuery(isMovie, tmdbId?.toString())
        }
    val watchOrder: com.github.damontecres.wholphin.ui.detail.series.WatchOrderViewModel =
        hiltViewModel(key = "watch-order-${watchQuery ?: "none"}")
    LaunchedEffect(watchQuery) { watchQuery?.let { watchOrder.load(it) } }
    val franchise by watchOrder.info.collectAsState()
    val tabs =
        buildList {
            add(
                TitleTab("Overview") { scope ->
                    // Glowfin: the Details list (who made it, release, cost, awards, show status) comes from
                    // the same lookup as the scores strip
                    val facts = tmdbId?.let { hiltViewModel<SeerrExtrasViewModel>(key = "seerr-extras-$isMovie-$it") }
                    LaunchedEffect(isMovie, tmdbId) { tmdbId?.let { facts?.load(isMovie, it) } }
                    val extras = facts?.extras?.collectAsState()?.value
                    TitleOverview(
                        details = extras?.details.orEmpty(),
                        scope = scope,
                        title = title,
                        story = story,
                        strip =
                            if (streamingOn.isEmpty() || kids) {
                                emptyList()
                            } else {
                                listOf(StripPart("Streaming now on", streamingOn.joinToString(", ")))
                            },
                        extra =
                            tmdbId?.let { id ->
                                {
                                    Column(Modifier.fillMaxWidth()) {
                                        SeerrExtrasBlock(
                                            isMovie = isMovie,
                                            tmdbId = id,
                                            fallbackCritic = rating?.criticRating,
                                            fallbackAudience = rating?.audienceRating?.let { (it * 10).roundToInt() },
                                            modifier = Modifier.padding(bottom = 6.dp),
                                        )
                                        // Everything else this studio (or network) made that isn't here yet
                                        extras?.studio?.takeIf { it.id != null }?.let { studio ->
                                            TitleTextLink(
                                                text = "See everything from ${studio.name} ›",
                                                onClick = { facts?.openStudio() },
                                                modifier = Modifier.padding(bottom = 6.dp),
                                            )
                                        }
                                        // Ben only: why something he said yes to hasn't arrived yet
                                        if (isAdmin && availability == SeerrAvailability.PROCESSING && !kids) {
                                            HoldUpBlock(isMovie = isMovie, tmdbId = id, modifier = Modifier.padding(bottom = 10.dp))
                                        }
                                        // What happens next: three plain steps, lit up to where the ask is now
                                        val step =
                                            when (availability) {
                                                SeerrAvailability.UNKNOWN, SeerrAvailability.DELETED -> 0

                                                SeerrAvailability.PENDING -> 1

                                                // Not when it may be stuck: "Getting it now" wouldn't be true
                                                SeerrAvailability.PROCESSING -> 2.takeIf { !asked }

                                                else -> null
                                            }
                                        if (step != null && !kids && !blocked && (step > 0 || canRequest)) {
                                            AskStepsBlock(
                                                at = step,
                                                isAdmin = isAdmin,
                                                modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
                                            )
                                        }
                                        // Part 2 of 4, with one button to ask for the rest of the film series
                                        extras?.collectionId?.let { set ->
                                            FilmSetBlock(
                                                collectionId = set,
                                                thisTmdbId = id,
                                                canRequest = canRequest,
                                                modifier = Modifier.padding(bottom = 10.dp),
                                            )
                                        }
                                        // Who asked (one line), with Approve / Decline for Ben
                                        WhoAskedBlock(
                                            isMovie = isMovie,
                                            tmdbId = id,
                                            title = title,
                                            available = availability == SeerrAvailability.AVAILABLE,
                                            modifier = Modifier.padding(bottom = 4.dp),
                                        )
                                        com.github.damontecres.wholphin.ui.discover.CantFindBlock(
                                            isMovie = isMovie,
                                            tmdbId = id,
                                            available = availability == SeerrAvailability.AVAILABLE,
                                            modifier = Modifier.padding(bottom = 4.dp),
                                        )
                                        SeerrTagsBlock(isMovie = isMovie, tmdbId = id, modifier = Modifier.padding(top = 4.dp))
                                        AnimeGenresBlock(isMovie = isMovie, tmdbId = id, modifier = Modifier.padding(top = 6.dp))
                                    }
                                }
                            },
                    )
                },
            )
            if (franchise != null) {
                add(
                    TitleTab("Watch order", scrolls = false) { scope ->
                        com.github.damontecres.wholphin.ui.detail.series
                            .WatchOrderSection(scope, watchOrder)
                    },
                )
            }
            if (similar.isNotEmpty() || recommended.isNotEmpty()) {
                add(
                    TitleTab("More to ask for") { scope ->
                        val (alike, second) =
                            remember(similar, recommended) {
                                val seen = mutableSetOf<String>()
                                similar.filter { seen.add("${it.type}-${it.id}") } to recommended.filter { seen.add("${it.type}-${it.id}") }
                            }
                        val both = alike.isNotEmpty() && second.isNotEmpty()
                        listOf("More like this" to alike, "Recommended" to second).forEach { (name, list) ->
                            if (list.isEmpty()) return@forEach
                            if (scope.wide) {
                                // Ben 2026-12-09 ("the rows were cut off"): the big Requests cards were taller than the
                                // room a tab has on TV. The same small posters as every other title page fit whole, and
                                // each row scrolls into view as one block (its name included).
                                Column(Modifier.fillMaxWidth().scrollAsOneBlock().padding(top = 2.dp, bottom = 14.dp)) {
                                    if (both) TitleRowName(name, scope)
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = scope.side),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(list, key = { "${it.type}-${it.id}" }) { item ->
                                            RequestPoster(
                                                item = item,
                                                width = 96.dp,
                                                showName = false,
                                                subtitle = null,
                                                cornerNote = null,
                                                onClick = { onClickItem(item) },
                                                onLongClick = {},
                                                onFocus = {},
                                            )
                                        }
                                    }
                                }
                            } else {
                                ItemRow(
                                    title = name,
                                    items = list,
                                    onClickItem = { _, item -> onClickItem(item) },
                                    onLongClickItem = { _, _ -> },
                                    cardContent = { _, item, mod, onClick, onLongClick ->
                                        DiscoverItemCard(
                                            item = item,
                                            onClick = onClick,
                                            onLongClick = onLongClick,
                                            showOverlay = true,
                                            modifier = mod,
                                        )
                                    },
                                    horizontalPadding = scope.side,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                )
                            }
                        }
                    },
                )
            }
            if (everyone.isNotEmpty()) {
                add(
                    TitleTab("Cast") { scope ->
                        if (scope.wide) {
                            // The same fix for Cast: one row of faces that fits the tab's room (no second "People" name)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = scope.side, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxWidth().scrollAsOneBlock(),
                            ) {
                                items(everyone, key = { "${it.type}-${it.id}" }) { person ->
                                    PersonCard(
                                        name = person.title,
                                        role = person.subtitle,
                                        imageUrl = person.posterUrl,
                                        favorite = false,
                                        onClick = { onClickPerson(person) },
                                        onLongClick = {},
                                        modifier = Modifier.width(100.dp),
                                    )
                                }
                            }
                        } else {
                            DiscoverPersonRow(
                                people = everyone,
                                onClick = onClickPerson,
                                modifier = Modifier.padding(start = scope.side),
                            )
                        }
                    },
                )
            }
        }
    // Ben 2026-12-08 ("Requests pages do not show age ratings?"): the age rating on the title line, and "Adult" for
    // adults-only titles (MyAnimeList's rating for anime). Kids never see Requests.
    val ageFacts = tmdbId?.let { hiltViewModel<SeerrExtrasViewModel>(key = "seerr-extras-$isMovie-$it") }
    LaunchedEffect(isMovie, tmdbId) { tmdbId?.let { ageFacts?.load(isMovie, it) } }
    val ageExtras = ageFacts?.extras?.collectAsState()?.value
    val infoLine =
        listOfNotNull(
            info.takeIf { it.isNotBlank() },
            ageExtras?.ageRating?.takeIf { it.isNotBlank() && !kids },
            if (ageExtras?.adult == true && !kids) "Adult" else null,
        ).joinToString(" · ")
    TitlePage(
        title = title,
        accent = if (isMovie) BenflixColors.Movies else BenflixColors.Shows,
        picture = TitlePicture.Wide(backdropUrl),
        info = infoLine,
        buttons = buttons,
        tabs = tabs,
        modifier = modifier,
    )
}

/** Each person once, in the order they first appear, with all their roles and jobs on one line ("Director, Writer") */
internal fun onePerPerson(people: List<DiscoverItem>): List<DiscoverItem> =
    people
        .groupBy { "${it.type}-${it.id}" }
        .values
        .map { same ->
            val jobs = same.mapNotNull { it.subtitle?.takeIf { s -> s.isNotBlank() } }.distinct()
            if (same.size == 1) same.first() else same.first().copy(subtitle = jobs.joinToString(", ").ifBlank { null })
        }
