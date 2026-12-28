package com.github.damontecres.wholphin.ui.detail.movie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.services.AniListFacts
import com.github.damontecres.wholphin.services.MovieCollection
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.QrCode
import com.github.damontecres.wholphin.ui.components.rateIcon
import com.github.damontecres.wholphin.ui.components.rateWord
import com.github.damontecres.wholphin.ui.components.rememberLoved
import com.github.damontecres.wholphin.ui.detail.AskForSimilarRow
import com.github.damontecres.wholphin.ui.detail.HeroButton
import com.github.damontecres.wholphin.ui.detail.askForSimilarName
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
import com.github.damontecres.wholphin.ui.detail.title.TitleTextLink
import com.github.damontecres.wholphin.ui.detail.title.TitleTop
import com.github.damontecres.wholphin.ui.detail.title.logoChoiceItem
import com.github.damontecres.wholphin.ui.detail.title.rememberScoreParts
import com.github.damontecres.wholphin.ui.detail.title.titleDetails
import com.github.damontecres.wholphin.ui.detail.title.titleLinks
import com.github.damontecres.wholphin.ui.door.TopLine
import com.github.damontecres.wholphin.ui.door.lengthText
import com.github.damontecres.wholphin.ui.main.oneScore
import com.github.damontecres.wholphin.ui.main.rememberSaidNow
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.extensions.ticks
import kotlin.time.Duration

/** What the movie page can do, so the page itself stays simple */
class MovieHeroActions(
    val play: (Duration) -> Unit,
    val trailer: (Trailer) -> Unit,
    val setMyList: (Boolean) -> Unit,
    /** Liked or not (null = take the rating off), and whether it was "Love it" */
    val rate: (likes: Boolean?, loved: Boolean) -> Unit,
    val setWatched: (Boolean) -> Unit,
    val streams: () -> Unit,
    val fileDetails: () -> Unit,
    val openItem: (BaseItem) -> Unit,
    val openPerson: (Person) -> Unit,
    val openCollection: (MovieCollection) -> Unit,
    val openAsk: (DiscoverItem) -> Unit,
    /** Easier to use 24: a genre, studio or director pressed in About */
    val openLink: (com.github.damontecres.wholphin.ui.nav.Destination) -> Unit,
    /** Admin only: Change poster */
    val pickPoster: (() -> Unit)? = null,
    /** Change logo in More (the poster picker on its logo tab) */
    val pickLogo: (() -> Unit)? = null,
    /** Pick the cut (Idea Box 30): Theatrical, Extended, Director's cut... remembered for this movie */
    val pickCut: ((org.jellyfin.sdk.model.api.MediaSourceInfo) -> Unit)? = null,
)

/**
 * Glowfin D1: a movie's own page. Buttons: Resume (or Play), Trailer (greyed out when there isn't one),
 * My List, Rate, More. Rows under them: Cast and crew, More like this, Ask for similar, Finish the
 * collection, More from the director, and About (details).
 * Kids and Easy read get bigger buttons and no Rate or asking.
 */
@Composable
fun MovieHeroContent(
    movie: BaseItem,
    state: MovieState,
    easy: Boolean,
    isAdmin: Boolean,
    actions: MovieHeroActions,
    modifier: Modifier = Modifier,
) {
    val dto = movie.data
    val resume = dto.userData?.playbackPositionTicks?.ticks ?: Duration.ZERO
    val canResume = resume.inWholeSeconds > 30 && !movie.played
    val collection = state.collection
    val part = collection?.partOf(movie.id)
    var showMore by remember { mutableStateOf(false) }
    var showRate by remember { mutableStateOf(false) }
    var showLinks by remember { mutableStateOf(false) }
    var showCuts by remember { mutableStateOf(false) }
    // Pick the cut (Idea Box 30): movies that come in more than one version
    val cuts = remember(movie) { MovieCuts.of(movie) }
    val chosenCutId = state.chosenStreams?.source?.id
    val chosenCut = cuts.firstOrNull { it.id == chosenCutId } ?: cuts.firstOrNull()
    val left =
        if (canResume) {
            dto.runTimeTicks
                ?.ticks
                ?.minus(resume)
                ?.takeIf { it.isPositive() }
        } else {
            null
        }
    // Glowfin Watch order (Ben 2026-11-28): the whole anime franchise in order, with Ask buttons
    val watchQuery =
        remember(movie.id) {
            com.github.damontecres.wholphin.ui.detail.series.watchOrderQuery(
                isMovie = true,
                tmdb = movie.data.providerIds.orEmpty()["Tmdb"],
                tvdb = movie.data.providerIds.orEmpty()["Tvdb"],
            )
        }
    val watchOrder: com.github.damontecres.wholphin.ui.detail.series.WatchOrderViewModel =
        androidx.hilt.lifecycle.viewmodel.compose
            .hiltViewModel(key = "watch-order-${movie.id}")
    // Calm B3: the page opens at once; the tab appears when Tower answers (any movie in a series, not only anime)
    androidx.compose.runtime.LaunchedEffect(movie.id) { watchOrder.load(movie.id, watchQuery) }
    val franchise = watchOrder.info.collectAsState().value
    // Ben 2026-11-22: the Rate button shows the choice you just made right away (likes, and loved),
    // instead of waiting for the server copy, which could come back stale and flip it back to "Rate"
    var ratePick by remember(movie.id) { mutableStateOf<Pair<Boolean?, Boolean>?>(null) }
    val likes = ratePick.let { if (it != null) it.first else dto.userData?.likes }
    val lovedHere = rememberLoved(movie.id)
    val loved = ratePick?.second ?: lovedHere
    // Sub and dub (Ben 2026-12-18): Tower's list says which voices this anime movie has (D4), and the Sub / Dub
    // button beside Play picks which ones it starts with (D5)
    val subDubInfo =
        com.github.damontecres.wholphin.ui.components
            .rememberSubDub(movie.id)
    val voiceMode =
        com.github.damontecres.wholphin.ui.components
            .rememberVoicesMode(dto)
    val buttons =
        buildList {
            add(
                TitleButton(
                    label =
                        (if (canResume) "Resume" else "Play") +
                            com.github.damontecres.wholphin.ui.components
                                .voicesPlayWords(subDubInfo, voiceMode.value),
                    shorter = listOf(if (canResume) "Resume" else "Play"),
                    icon = BenflixIcon.PLAY,
                    onClick = { actions.play(if (canResume) resume else Duration.ZERO) },
                    note = left?.let { "${lengthText(it)} left" },
                    progress = if (canResume) dto.userData?.playedPercentage?.let { (it / 100.0).toFloat() } else null,
                ),
            )
            // Glowfin Kids (K1): just Play, big and round. No trailer, My List, rating or More.
            if (easy) return@buildList
            if (subDubInfo?.dub == true && subDubInfo.sub) {
                add(
                    com.github.damontecres.wholphin.ui.components
                        .voicesButton(movie.id, voiceMode),
                )
            }
            if (cuts.size > 1 && chosenCut != null && actions.pickCut != null) {
                add(
                    TitleButton(
                        label = MovieCuts.name(chosenCut),
                        icon = BenflixIcon.FILM,
                        onClick = { showCuts = true },
                        note = "${cuts.size} cuts of this movie. Press to pick one.",
                    ),
                )
            }
            val trailer = state.trailers.firstOrNull()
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
                    label = if (movie.favorite) "On My List" else "My List",
                    shorter = if (movie.favorite) listOf("On list") else emptyList(),
                    icon = if (movie.favorite) BenflixIcon.CHECK else BenflixIcon.PLUS,
                    onClick = { actions.setMyList(!movie.favorite) },
                ),
            )
            if (!easy) {
                add(
                    TitleButton(
                        label = rateWord(likes, loved),
                        icon = rateIcon(likes),
                        onClick = { showRate = true },
                    ),
                )
            }
            add(TitleButton(label = "More", icon = BenflixIcon.MORE, onClick = { showMore = true }))
        }
    // On a TV the page stands like Home, with the same words (Ben 2026-12-28)
    val asHome = rememberIsTv() && !easy && !KidsLook.on
    val scores = rememberScoreParts(movie)
    val strip =
        remember(movie, state.chosenStreams) {
            buildList {
                audioLanguage(movie, state)?.let { add(StripPart(it)) }
                directors(movie)?.let { add(StripPart("Director", it)) }
            }
        }
    val reviews =
        com.github.damontecres.wholphin.ui.detail.title
            .rememberTitleReviews(movie, "movie")
    // Calm T3 (Ben 2026-12-02): More like this, Watch order (second, Ben 2026-12-10), About. Cast and crew sit inside About as round faces;
    // the other rows (Ask for similar, the collection, the director's other films) sit inside More like this.
    val tabs =
        buildList {
            val askSimilar = !easy && (state.discovered.isNotEmpty() || state.discoveredMore.isNotEmpty())
            val finish = franchise == null && collection != null && collection.items.size > 1
            val director = !easy && state.fromDirector.isNotEmpty()
            if (state.similar.isNotEmpty() || askSimilar || finish || director) {
                add(
                    TitleTab("More like this") { scope ->
                        val several = listOf(state.similar.isNotEmpty(), askSimilar, finish, director).count { it } > 1
                        TitlePosterRow(scope, state.similar, actions.openItem, name = if (several) "More like this" else null)
                        if (finish && collection != null) {
                            TitlePosterRow(
                                scope = scope,
                                items = collection.items,
                                onClick = actions.openItem,
                                current = movie,
                                name = collection.name,
                            )
                        }
                        if (director) {
                            TitlePosterRow(
                                scope,
                                state.fromDirector,
                                actions.openItem,
                                name = "More from ${state.directorName ?: "the director"}",
                            )
                        }
                        if (askSimilar) {
                            com.github.damontecres.wholphin.ui.detail.title.TitleRowName(
                                askForSimilarName(state.askKind, show = false) + " · not on Glowfin yet",
                                scope,
                            )
                            AskForSimilarRow(
                                best = state.discovered,
                                more = state.discoveredMore,
                                side = scope.side,
                                showName = !scope.wide,
                                onClick = actions.openAsk,
                            )
                        }
                    },
                )
            }
            add(
                TitleTab("About", info = true) { scope ->
                    TitleOverview(
                        scope = scope,
                        title = movie.title.orEmpty(),
                        story = dto.overview,
                        strip = if (asHome) strip + scores.drop(1) else strip,
                        details = remember(movie, isAdmin) { titleDetails(movie, isAdmin) },
                        links = if (easy) emptyMap() else remember(movie) { titleLinks(movie, show = false, open = actions.openLink) },
                    )
                    if (!easy && state.people.isNotEmpty()) {
                        com.github.damontecres.wholphin.ui.detail.title
                            .TitleRowName("Cast and crew", scope, top = true)
                        TitleCastRow(scope, state.people, actions.openPerson)
                    }
                    if (!easy && reviews.isNotEmpty()) {
                        com.github.damontecres.wholphin.ui.detail.title
                            .TitleRowName("What people said", scope, top = true)
                        com.github.damontecres.wholphin.ui.detail.title
                            .TitleReviewsRow(scope, reviews)
                    }
                },
            )
            // Ben 2026-12-10: Watch order is always the second tab
            if (franchise != null) {
                add(
                    minOf(1, size),
                    TitleTab("Watch order", scrolls = false) { scope ->
                        com.github.damontecres.wholphin.ui.detail.series
                            .WatchOrderSection(scope, watchOrder)
                    },
                )
            }
        }
    val line = rememberSaidNow(movie) { today, at -> TopLine.about(movie, today, at) }
    TitlePage(
        top =
            if (asHome) {
                TitleTop(
                    line = line,
                    facts =
                        remember(movie, subDubInfo, scores) {
                            listOfNotNull(movieInfo(movie), dto.officialRating, scores.oneScore(), subDubInfo?.label)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                        },
                )
            } else {
                null
            },
        title = movie.title.orEmpty(),
        originalTitle = dto.originalTitle,
        accent = BenflixColors.Movies,
        picture = TitlePicture.Backdrop(movie),
        info =
            com.github.damontecres.wholphin.ui.detail.title.endsAtWords(movie).let { ends ->
                remember(movie, ends, subDubInfo) {
                    // D4: "SUB | DUB" on anime movies too
                    listOfNotNull(movieInfo(movie, ends), subDubInfo?.label).filter { it.isNotBlank() }.joinToString(" · ")
                }
            },
        // D4: "English dub · Japanese with subtitles" under the buttons
        statusLine = if (easy) null else subDubInfo?.lines(show = false)?.joinToString(" · ")?.takeIf { it.isNotBlank() },
        rating = if (easy) null else dto.officialRating,
        // (standing like Home there is no room for its part of a collection: that is in More, and in More like this)
        infoExtra =
            if (part != null && collection != null && !asHome) {
                { TitleTextLink("Part ${part.first} of ${part.second} · ${collection.name}", { actions.openCollection(collection) }) }
            } else {
                null
            },
        buttons = buttons,
        tabs = tabs,
        big = easy,
        rows = true,
        story = dto.overview,
        scores = if (easy) emptyList() else scores,
        logoUrl =
            com.github.damontecres.wholphin.ui.components
                .rememberLogoUrl(movie),
        findLogo =
            com.github.damontecres.wholphin.ui.components
                .rememberLogoFinder(movie),
        tagline = if (easy) null else dto.taglines?.firstOrNull()?.takeIf { it.isNotBlank() },
        chips =
            if (easy) {
                emptyList()
            } else {
                remember(movie) {
                    com.github.damontecres.wholphin.ui.detail.title
                        .qualityChips(movie)
                }
            },
        modifier = modifier,
    )

    if (showMore) {
        val aniList = AniListFacts.info.value[movie.id]
        val context = androidx.compose.ui.platform.LocalContext.current
        val nameInstead =
            com.github.damontecres.wholphin.ui.components.LogoChoice
                .usesName(movie.id)
        TitleMorePanel(
            title = movie.title.orEmpty(),
            onDismiss = { showMore = false },
            items =
                buildList {
                    add(
                        TitleMoreItem(
                            if (movie.played) "Mark as not watched" else "Mark as watched",
                            BenflixIcon.CHECK,
                            { actions.setWatched(!movie.played) },
                        ),
                    )
                    if (canResume) add(TitleMoreItem("Play from the start", BenflixIcon.PLAY, { actions.play(Duration.ZERO) }))
                    add(TitleMoreItem("Audio, subtitles and version", BenflixIcon.GEAR, actions.streams))
                    if (collection != null) {
                        add(TitleMoreItem("Go to ${collection.name}", BenflixIcon.FILM, { actions.openCollection(collection) }))
                    }
                    if (aniList != null) add(TitleMoreItem("Open on AniList or MAL", BenflixIcon.ARROW, { showLinks = true }))
                    add(logoChoiceItem(context, movie.id, nameInstead))
                    if (isAdmin) {
                        actions.pickPoster?.let { add(TitleMoreItem("Pick a poster", BenflixIcon.IMAGE, it, youOnly = true)) }
                        actions.pickLogo?.let { add(TitleMoreItem("Change logo", BenflixIcon.IMAGE, it, youOnly = true)) }
                        add(TitleMoreItem("File details", BenflixIcon.SERVER, actions.fileDetails, youOnly = true))
                    }
                },
        )
    }
    if (showRate) {
        BenflixChoiceDialog(
            title = "Rate ${movie.title}",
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
                            if (!movie.favorite) actions.setMyList(true)
                        },
                        note = "Also adds it to My List",
                        selected = likes == true && loved,
                    ),
                ),
        )
    }
    if (showCuts && actions.pickCut != null) {
        val shortest = cuts.mapNotNull { it.runTimeTicks }.minOrNull()
        BenflixChoiceDialog(
            title = "Which cut?",
            subtitle = "Glowfin remembers your pick for this movie. Play uses it.",
            onDismissRequest = { showCuts = false },
            choices =
                cuts.map { cut ->
                    val length = cut.runTimeTicks?.ticks
                    val extra =
                        cut.runTimeTicks?.let { t -> shortest?.let { (t - it).ticks } }?.takeIf { it.inWholeMinutes >= 1 }
                    BenflixChoice(
                        MovieCuts.name(cut),
                        {
                            showCuts = false
                            actions.pickCut?.invoke(cut)
                        },
                        note =
                            listOfNotNull(
                                length?.let { lengthText(it) },
                                extra?.let { "+${it.inWholeMinutes} min" },
                            ).joinToString("  ·  ").ifBlank { null },
                        selected = cut.id == chosenCut?.id,
                    )
                },
        )
    }
    if (showLinks) {
        val info = AniListFacts.info.value[movie.id]
        if (info == null) {
            showLinks = false
        } else {
            LinksDialog(
                aniListUrl = "https://anilist.co/anime/${info.id}",
                malUrl = info.idMal?.let { "https://myanimelist.net/anime/$it" },
                onDismiss = { showLinks = false },
            )
        }
    }
}

/** "2024 · 2h 46m · Sci-fi · Adventure" (the age rating has its own small box) */
private fun movieInfo(
    movie: BaseItem,
    /** Jellyfin feel T2: "Ends 9:42 PM" (TV), right after the length */
    ends: String? = null,
): String {
    val d = movie.data
    return listOfNotNull(
        d.productionYear?.toString(),
        d.runTimeTicks?.ticks?.let(::lengthText),
        ends,
        d.genres
            ?.take(2)
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString(" · "),
    ).filter { it.isNotBlank() }.joinToString(" · ")
}

private fun directors(movie: BaseItem): String? =
    movie.data.people
        .orEmpty()
        .filter { it.type == PersonKind.DIRECTOR }
        .mapNotNull { it.name }
        .take(2)
        .joinToString(", ")
        .takeIf { it.isNotBlank() }

/** The language of the sound track that will play ("English") */
private fun audioLanguage(
    movie: BaseItem,
    state: MovieState,
): String? {
    val streams =
        movie.data.mediaSources
            ?.firstOrNull()
            ?.mediaStreams
            .orEmpty()
    val stream =
        state.chosenStreams?.audioStream?.stream
            ?: streams.firstOrNull { it.type == MediaStreamType.AUDIO && it.isDefault }
            ?: streams.firstOrNull { it.type == MediaStreamType.AUDIO }
            ?: return null
    val code = stream.language
    if (!code.isNullOrBlank() && code != "und") {
        val name =
            try {
                java.util.Locale
                    .forLanguageTag(code)
                    .getDisplayLanguage(java.util.Locale.ENGLISH)
            } catch (ex: Exception) {
                null
            }
        if (!name.isNullOrBlank() && name != code) return name
    }
    return null
}

/** On TV: QR codes to open the anime on AniList or MAL with a phone. Phones open the link. */
@Composable
private fun LinksDialog(
    aniListUrl: String,
    malUrl: String?,
    onDismiss: () -> Unit,
) {
    val isTv = rememberIsTv()
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!isTv) {
        BenflixChoiceDialog(
            title = "Open on",
            onDismissRequest = onDismiss,
            choices =
                listOfNotNull(
                    BenflixChoice("AniList", { openLink(context, aniListUrl) }),
                    malUrl?.let { BenflixChoice("MyAnimeList", { openLink(context, it) }) },
                ),
        )
        return
    }
    com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = onDismiss) {
        val close = remember { FocusRequester() }
        LaunchedEffect(Unit) { close.tryRequestFocus() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier
                    .background(BenflixColors.Panel, BenflixShapes.Panel)
                    .padding(24.dp),
        ) {
            Text("Scan with your phone", color = BenflixColors.Text, fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp), modifier = Modifier.padding(vertical = 18.dp)) {
                LinkCode("AniList", aniListUrl)
                malUrl?.let { LinkCode("MyAnimeList", it) }
            }
            HeroButton(label = "Close", icon = BenflixIcon.BACK, onClick = onDismiss, modifier = Modifier.focusRequester(close))
        }
    }
}

@Composable
private fun LinkCode(
    label: String,
    url: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        QrCode(text = url, modifier = Modifier.width(150.dp).aspectRatio(1f))
        Text(label, color = BenflixColors.Soft, fontSize = BenflixType.body, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun openLink(
    context: android.content.Context,
    url: String,
) {
    try {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(
                android.content.Intent.FLAG_ACTIVITY_NEW_TASK,
            ),
        )
    } catch (ex: Exception) {
        timber.log.Timber.w(ex, "Could not open %s", url)
    }
}

/** Pick the cut (Idea Box 30): the versions of a movie, with names people know */
object MovieCuts {
    fun of(movie: BaseItem): List<org.jellyfin.sdk.model.api.MediaSourceInfo> =
        movie.data.mediaSources
            .orEmpty()
            .filter { it.id != null }
            .distinctBy { it.id }

    private val KNOWN =
        listOf(
            "director's cut" to "Director's cut",
            "directors cut" to "Director's cut",
            "extended" to "Extended",
            "theatrical" to "Theatrical",
            "unrated" to "Unrated",
            "uncut" to "Uncut",
            "imax" to "IMAX",
            "final cut" to "Final cut",
            "ultimate" to "Ultimate cut",
            "special edition" to "Special edition",
            "remastered" to "Remastered",
            "4k" to "4K",
            "2160p" to "4K",
            "1080p" to "1080p",
        )

    /** "Extended", "Director's cut"... from the version's name (Jellyfin takes it from the file name) */
    fun name(source: org.jellyfin.sdk.model.api.MediaSourceInfo): String {
        val raw = source.name.orEmpty()
        val low = raw.lowercase().replace('’', '\'')
        KNOWN.firstOrNull { low.contains(it.first) }?.let { return it.second }
        return raw
            .substringAfterLast(" - ")
            .trim()
            .ifBlank { "Version" }
            .take(28)
    }
}
