package com.github.damontecres.wholphin.ui.detail.series

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.detail.title.CalmProgressBar
import com.github.damontecres.wholphin.ui.detail.title.TitleTabScope
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.util.LazyColumn
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import org.jellyfin.sdk.model.api.BaseItemKind
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * Watch order (calm redesign T7, Ben 2026-12-02): on EVERY title page that has an order to follow (anime, movie
 * series like John Wick, mixed orders like Star Wars or Marvel), the whole order with where YOU are in it:
 * Watched (tick), Watching (aqua line), Up next, Here, On its way, or Ask for it, and a line on top saying
 * "2 of 7 watched · next: Season 2, Episode 33". It opens on where you are.
 *
 * Tower works it out (benflix_watchorder.py, GET /api/watchorder?item=): anime from MyAnimeList first (AniList
 * only fills gaps), movie series from TMDB collections, mixed orders from a ready-made list on Tower. The title
 * page opens at once and the tab appears when Tower answers (B3); there's no tab when there's no order.
 */
data class FranchisePiece(
    val title: String,
    /** "Show", "Movie", "OVA", "Special"... */
    val kind: String,
    val year: Int?,
    /** "24 episodes", "1 h 30 min" */
    val size: String,
    /** story, side (retellings) or spinoff */
    val part: String,
    /** story, nice, retelling, spinoff or skip */
    val tag: String,
    /** watched, watching, next, here, some, coming, missing, soon or unknown */
    val state: String,
    /** Watching: how far, 0 to 1 */
    val progress: Float?,
    val askKind: String?,
    val askTmdb: Int?,
    val askSeason: Int?,
    val askEpisode: Int?,
    /** Why there's no Ask button ("Ask for the show first...") */
    val why: String,
    /** The story piece to watch before this one */
    val after: String,
    /** On Glowfin: the movie or show to open */
    val itemId: UUID?,
    val itemType: String,
    /** Not on Glowfin: the Requests page to open ("movie" or "tv" + its TMDB number) */
    val pageKind: String? = null,
    val pageTmdb: Int? = null,
) {
    val canAsk get() = askKind != null && (state == "missing" || state == "some" || state == "soon")
    val askKey get() = "$askKind-$askTmdb-$askSeason-$askEpisode-$title"
}

data class FranchiseInfo(
    val name: String,
    val pieces: List<FranchisePiece>,
    val canGet: Boolean,
    /** "2 of 7 watched · next: ..." */
    val watched: Int,
    val total: Int,
    val next: String,
    /** The line the list opens on (where you are) */
    val open: Int,
)

/** One line of a watch order, as Tower sends it (also used by the player's Up next, Batch list 2 F2) */
internal fun parseFranchisePiece(o: JSONObject): FranchisePiece {
    val ask = o.optJSONObject("ask")
    // Older Towers send no "page": fall back to what the Ask button would ask for
    val page = o.optJSONObject("page") ?: ask?.takeIf { it.optString("kind") in setOf("movie", "tv") && it.has("tmdb") }
    return FranchisePiece(
        title = o.optString("title"),
        kind = o.optString("kind"),
        year = if (o.isNull("year") || !o.has("year")) null else o.optInt("year"),
        size = o.optString("size"),
        part = o.optString("part", "story"),
        tag = o.optString("tag", "story"),
        state = o.optString("state", "unknown"),
        progress = if (o.has("progress") && !o.isNull("progress")) o.optDouble("progress").toFloat() else null,
        askKind = ask?.optString("kind")?.takeIf { it.isNotBlank() },
        askTmdb = ask?.takeIf { it.has("tmdb") }?.optInt("tmdb"),
        askSeason = ask?.takeIf { it.has("season") }?.optInt("season"),
        askEpisode = ask?.takeIf { it.has("episode_id") }?.optInt("episode_id"),
        why = o.optString("why"),
        after = o.optString("after"),
        itemId = o.optString("item").takeIf { it.length >= 32 }?.let { runCatching { parseJellyfinId(it) }.getOrNull() },
        itemType = o.optString("item_type"),
        pageKind = page?.optString("kind")?.takeIf { it == "movie" || it == "tv" },
        pageTmdb = page?.takeIf { it.has("tmdb") && !it.isNull("tmdb") }?.optInt("tmdb")?.takeIf { it > 0 },
    )
}

internal fun parseFranchise(j: JSONObject): FranchiseInfo? {
    val list = j.optJSONArray("pieces") ?: return null
    val pieces =
        (0 until list.length()).mapNotNull { i -> list.optJSONObject(i)?.let(::parseFranchisePiece) }
    // One movie or one show on its own isn't an order: no tab
    if (pieces.size < 2) return null
    val storyOnes = pieces.filter { it.part == "story" && it.tag != "skip" }
    return FranchiseInfo(
        name = j.optString("name"),
        pieces = pieces,
        canGet = j.optBoolean("can_get") && !KidsMode.isActive,
        watched = if (j.has("watched")) j.optInt("watched") else storyOnes.count { it.state == "watched" },
        total = if (j.has("total")) j.optInt("total") else storyOnes.size,
        next = j.optString("next"),
        open = j.optInt("open", 0).coerceIn(0, pieces.lastIndex),
    )
}

/** Jellyfin ids come without dashes */
private fun parseJellyfinId(raw: String): UUID {
    val hex = raw.replace("-", "")
    require(hex.length == 32)
    return UUID.fromString(
        "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}",
    )
}

/** The query an older Tower needs for an anime: "tmdb=42509&kind=tv" */
fun watchOrderQuery(
    isMovie: Boolean,
    tmdb: String?,
    tvdb: String? = null,
): String? {
    val t = tmdb?.filter { it.isDigit() }.orEmpty()
    val v = tvdb?.filter { it.isDigit() }.orEmpty()
    return when {
        t.isNotEmpty() -> "tmdb=$t&kind=${if (isMovie) "movie" else "tv"}"
        v.isNotEmpty() && !isMovie -> "tvdb=$v"
        else -> null
    }
}

@HiltViewModel
class WatchOrderViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val helper: GameLibraryClient,
        private val seerrService: SeerrService,
        private val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val _info = MutableStateFlow<FranchiseInfo?>(null)
        val info: StateFlow<FranchiseInfo?> = _info

        /** Asks made on this page, so the line says "Asked" straight away */
        private val _asked = MutableStateFlow<Set<String>>(emptySet())
        val asked: StateFlow<Set<String>> = _asked

        private val _everything = MutableStateFlow(false)
        val everything: StateFlow<Boolean> = _everything
        private var loadedFor: UUID? = null

        /**
         * Asks Tower for this title's order. The page never waits for it (B3): the tab turns up when it comes.
         * While Tower is still reading MyAnimeList for a new franchise it says so, and we look again a little later.
         * An older Tower without /api/watchorder falls back to the anime-only list.
         */
        fun load(
            itemId: UUID,
            oldQuery: String?,
        ) {
            if (loadedFor == itemId) return
            loadedFor = itemId
            viewModelScope.launch(WholphinDispatchers.IO) {
                val id = itemId.toString().replace("-", "")
                repeat(4) { attempt ->
                    try {
                        val answer = helper.getJsonKept("/api/watchorder?item=$id")
                        if (answer.optBoolean("building")) {
                            delay(15_000L * (attempt + 1))
                            return@repeat
                        }
                        _info.value = parseFranchise(answer)
                        return@launch
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.d(ex, "No watch order from Tower for %s", id)
                        oldQuery?.let { q ->
                            try {
                                val old = helper.getJson("/api/specials/franchise?$q")
                                if (old.optBoolean("anime")) _info.value = parseFranchise(old)
                            } catch (ex2: CancellationException) {
                                throw ex2
                            } catch (ex2: Exception) {
                                Timber.d(ex2, "No anime order for %s", q)
                            }
                        }
                        return@launch
                    }
                }
            }
        }

        /** Request pages (not on Glowfin yet): the anime-only list, by TMDB / TheTVDB number */
        fun load(query: String) {
            if (loadedFor != null) return
            loadedFor = UUID(0L, query.hashCode().toLong())
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    val old = helper.getJson("/api/specials/franchise?$query")
                    if (old.optBoolean("anime")) _info.value = parseFranchise(old)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.d(ex, "No watch order for %s", query)
                }
            }
        }

        fun toggleEverything() {
            _everything.value = !_everything.value
        }

        fun open(p: FranchisePiece) {
            val id = p.itemId ?: return
            val type = if (p.itemType.equals("Movie", true)) BaseItemKind.MOVIE else BaseItemKind.SERIES
            navigationManager.navigateTo(Destination.MediaItem(itemId = id, type = type))
        }

        /** A piece that isn't on Glowfin opens its Requests page (Ask for it is there); false when it has none */
        fun openRequest(p: FranchisePiece): Boolean {
            val tmdb = p.pageTmdb ?: return false
            val type = if (p.pageKind == "tv") SeerrItemType.TV else SeerrItemType.MOVIE
            navigationManager.navigateTo(
                Destination.DiscoveredItem(
                    DiscoverItem(
                        id = tmdb,
                        type = type,
                        title = p.title,
                        subtitle = null,
                        overview = null,
                        availability = SeerrAvailability.UNKNOWN,
                        releaseDate = null,
                        posterUrl = null,
                        backDropUrl = null,
                        logoUrl = null,
                        jellyfinItemId = null,
                    ),
                ),
            )
            return true
        }

        private suspend fun askOne(p: FranchisePiece) = askWatchOrderPiece(seerrService, helper, p)

        fun ask(p: FranchisePiece) {
            if (!p.canAsk || p.askKey in _asked.value) return
            _asked.value = _asked.value + p.askKey
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    askOne(p)
                    showToast(context, "Asked for ${p.title}")
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't ask for %s", p.title)
                    _asked.value = _asked.value - p.askKey
                    showToast(context, "Couldn't ask for ${p.title} right now. Try again in a minute.")
                }
            }
        }

        /** Every missing story piece that can be asked for (a season split in two parts is asked once) */
        fun storyToAsk(info: FranchiseInfo): List<FranchisePiece> =
            info.pieces
                .filter { it.tag == "story" && it.state != "soon" && it.canAsk && it.askKey !in _asked.value }
                .distinctBy { "${it.askKind}-${it.askTmdb}-${it.askSeason}-${it.askEpisode}" }

        fun askStory() {
            val info = _info.value ?: return
            val list = storyToAsk(info)
            if (list.isEmpty()) return
            _asked.value = _asked.value + list.map { it.askKey }
            viewModelScope.launch(WholphinDispatchers.IO) {
                var n = 0
                list.forEach { p ->
                    try {
                        askOne(p)
                        n++
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Couldn't ask for %s", p.title)
                        _asked.value = _asked.value - p.askKey
                    }
                }
                showToast(
                    context,
                    when {
                        n == list.size && n == 1 -> "Asked for ${list[0].title}"
                        n == list.size -> "Asked for $n story pieces"
                        n == 0 -> "Couldn't ask right now. Try again in a minute."
                        else -> "Asked for $n of ${list.size}. Try the rest again in a minute."
                    },
                )
            }
        }
    }

private val HereGreen = Color(0xFF46D27A)

/** What the right side of a line says */
private sealed interface Status {
    data object Watched : Status

    data class Watching(
        val progress: Float,
    ) : Status

    data object UpNext : Status

    data class Dot(
        val words: String,
        val color: Color,
    ) : Status

    data class Words(
        val words: String,
    ) : Status

    data object Ask : Status
}

private fun status(
    p: FranchisePiece,
    asked: Boolean,
    canGet: Boolean,
): Status =
    when {
        p.state == "watched" -> Status.Watched
        p.state == "watching" -> Status.Watching(p.progress ?: 0f)
        p.state == "next" -> Status.UpNext
        asked -> Status.Dot("Asked", Color.White)
        p.state == "here" -> Status.Dot("Here", HereGreen)
        p.state == "coming" -> Status.Dot("On its way", Glowfin.Aqua)
        canGet && p.canAsk -> Status.Ask
        p.state == "some" -> Status.Words("Some here")
        p.state == "soon" -> Status.Words("Not out yet")
        p.state == "unknown" -> Status.Words("Not listed")
        else -> Status.Words(p.why.ifBlank { "Not on Glowfin yet" })
    }

/** The Watch order tab: a plain numbered list; the remote is a white bar across the line */
@Composable
fun WatchOrderSection(
    scope: TitleTabScope,
    viewModel: WatchOrderViewModel,
) {
    val info by viewModel.info.collectAsState()
    val asked by viewModel.asked.collectAsState()
    val everything by viewModel.everything.collectAsState()
    val all = info ?: return
    val hidden = all.pieces.count { it.tag == "skip" }
    val shown = remember(all, everything) { if (everything) all.pieces else all.pieces.filter { it.tag != "skip" } }
    val openAt = remember(all, shown) { shown.indexOf(all.pieces.getOrNull(all.open)).coerceAtLeast(0) }
    val toAsk = viewModel.storyToAsk(all)
    // Ben 2026-12-10: a line opens its title; one not on Glowfin opens its Requests page (Kids' missing lines stay put)
    val onPress: (FranchisePiece) -> Unit = { p ->
        when {
            p.itemId != null -> viewModel.open(p)
            all.canGet && viewModel.openRequest(p) -> Unit
            all.canGet && p.canAsk -> viewModel.ask(p)
        }
    }
    val head: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
        ) {
            if (all.total > 0) CalmProgressBar(all.watched.toFloat() / all.total, 120.dp)
            Text(
                text =
                    listOfNotNull(
                        "${all.watched} of ${all.total} watched",
                        all.next.takeIf { it.isNotBlank() && all.watched < all.total }?.let { "next: $it" },
                    ).joinToString(" · "),
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
    val tools: @Composable () -> Unit = {
        if ((all.canGet && toAsk.isNotEmpty()) || hidden > 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                if (all.canGet && toAsk.isNotEmpty()) {
                    CalmPill(
                        if (toAsk.size == 1) "Ask for the missing story piece" else "Ask for the ${toAsk.size} missing story pieces",
                        viewModel::askStory,
                    )
                }
                if (hidden > 0) CalmPill(if (everything) "Story first" else "Everything ($hidden more)", viewModel::toggleEverything)
            }
        }
    }
    if (scope.wide) {
        val listState =
            remember(openAt) {
                androidx.compose.foundation.lazy
                    .LazyListState((openAt - 2).coerceAtLeast(0))
            }
        val opener = remember { FocusRequester() }
        Column(Modifier.fillMaxSize().padding(start = scope.side, end = scope.side)) {
            head()
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.widthIn(max = 600.dp).focusRestorer(opener),
            ) {
                itemsIndexed(shown, key = { i, p -> "$i-${p.title}" }) { i, p ->
                    WatchOrderLine(
                        number = i + 1,
                        piece = p,
                        status = status(p, p.askKey in asked, all.canGet),
                        wide = true,
                        onClick = { onPress(p) },
                        modifier = if (i == openAt) Modifier.focusRequester(opener) else Modifier,
                    )
                }
                item(key = "tools") { tools() }
            }
        }
    } else {
        Column(Modifier.fillMaxWidth().padding(start = scope.side, end = scope.side, bottom = 12.dp)) {
            head()
            shown.forEachIndexed { i, p ->
                WatchOrderLine(
                    number = i + 1,
                    piece = p,
                    status = status(p, p.askKey in asked, all.canGet),
                    wide = false,
                    onClick = { onPress(p) },
                )
            }
            tools()
        }
    }
}

@Composable
private fun WatchOrderLine(
    number: Int,
    piece: FranchisePiece,
    status: Status,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val dim = status == Status.Watched || piece.tag == "skip"
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = if (dim) BenflixColors.Muted else BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
    ) {
        val quiet = if (focused) BenflixColors.OnFocusFill.copy(alpha = .62f) else BenflixColors.Soft
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(if (wide) 30.dp else 44.dp)
                    .padding(horizontal = 12.dp),
        ) {
            Text(text = "$number", color = quiet, fontSize = BenflixType.small, modifier = Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = piece.title,
                    fontSize = BenflixType.body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!wide) {
                    Text(
                        text = listOfNotNull(piece.kind.takeIf { it.isNotBlank() }, piece.year?.toString()).joinToString(" · "),
                        color = quiet,
                        fontSize = BenflixType.tag,
                        maxLines = 1,
                    )
                }
            }
            if (wide && piece.kind.isNotBlank()) {
                Text(text = piece.kind, color = quiet, fontSize = BenflixType.tag, maxLines = 1)
            }
            StatusView(status, focused, quiet)
        }
    }
}

@Composable
private fun StatusView(
    status: Status,
    focused: Boolean,
    quiet: Color,
) {
    val words = if (focused) BenflixColors.OnFocusFill else BenflixColors.Soft
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.widthIn(min = 92.dp),
    ) {
        when (status) {
            Status.Watched -> {
                BenflixIconImage(BenflixIcon.CHECK, color = words, size = 14.dp)
                Text("Watched", color = quiet, fontSize = BenflixType.small, maxLines = 1)
            }

            is Status.Watching -> {
                CalmProgressBar(
                    status.progress,
                    56.dp,
                    track = if (focused) Color.Black.copy(alpha = .14f) else Color.White.copy(alpha = .18f),
                )
                Text("Watching", color = words, fontSize = BenflixType.small, maxLines = 1)
            }

            Status.UpNext -> {
                Text(
                    "Up next",
                    color = if (focused) BenflixColors.OnFocusFill else BenflixColors.Text,
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }

            is Status.Dot -> {
                Box(Modifier.size(7.dp).clip(CircleShape).background(status.color))
                Text(status.words, color = words, fontSize = BenflixType.small, maxLines = 1)
            }

            is Status.Words -> {
                Text(status.words, color = quiet, fontSize = BenflixType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Status.Ask -> {
                Text(
                    "Ask for it",
                    color = BenflixColors.Text,
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (focused) Color.Black.copy(alpha = .82f) else BenflixColors.Raised)
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/** A small dark pill you can press (Ask for the missing pieces, Story first / Everything) */
@Composable
private fun CalmPill(
    text: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(text = text, fontSize = BenflixType.small, maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
    }
}

/** Asks for one missing line of a watch order (the Watch order tab, and the player's Up next, F2) */
internal suspend fun askWatchOrderPiece(
    seerrService: SeerrService,
    helper: GameLibraryClient,
    p: FranchisePiece,
) {
    when (p.askKind) {
        "movie" -> {
            askForMovie(seerrService, helper, (p.askTmdb ?: error("no movie")).toLong(), p.title)
        }

        "tv" -> {
            if (!seerrService.active.first()) error("Seerr isn't set up")
            seerrService.api.requestApi.requestPost(
                RequestPostRequest(
                    mediaId = p.askTmdb ?: error("no show"),
                    mediaType = RequestPostRequest.MediaType.TV,
                    seasons = listOf(p.askSeason ?: 1),
                    is4k = false,
                    tags = emptyList(),
                ),
            )
        }

        "special" -> {
            helper.postJson("/api/specials/get", JSONObject().put("episode_id", p.askEpisode ?: error("no special")))
        }

        else -> {
            error("Nothing to ask for")
        }
    }
}
