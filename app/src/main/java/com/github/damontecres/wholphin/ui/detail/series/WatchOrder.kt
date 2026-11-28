package com.github.damontecres.wholphin.ui.detail.series

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.api.seerr.model.RequestPostRequest
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.detail.title.TitleTabScope
import com.github.damontecres.wholphin.ui.door.doorFocusBorder
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject

/**
 * Glowfin Watch order (Ben 2026-11-28): the whole franchise of an anime (every show, season, movie and
 * special) in the order to watch, with what's here, what's on its way and an Ask button on what's missing.
 * Tower works out the list (benflix_specials.py, /api/specials/franchise) from AniList and the anime lists.
 */
data class FranchisePiece(
    val anilist: Int,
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
    /** here, some, coming, missing, soon or unknown */
    val state: String,
    val askKind: String?,
    val askTmdb: Int?,
    val askSeason: Int?,
    val askEpisode: Int?,
    /** Why there's no Ask button ("Ask for the show first...") */
    val why: String,
    val image: String,
    /** The story piece to watch before this one */
    val after: String,
) {
    val canAsk get() = askKind != null && (state == "missing" || state == "some" || state == "soon")
    val askKey get() = "$askKind-$askTmdb-$askSeason-$askEpisode"
}

data class FranchiseInfo(
    val name: String,
    val pieces: List<FranchisePiece>,
    val canGet: Boolean,
)

internal fun parseFranchise(j: JSONObject): FranchiseInfo? {
    if (!j.optBoolean("anime")) return null
    val list = j.optJSONArray("pieces") ?: return null
    val pieces =
        (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val ask = o.optJSONObject("ask")
            FranchisePiece(
                anilist = o.optInt("anilist"),
                title = o.optString("title"),
                kind = o.optString("kind"),
                year = if (o.isNull("year")) null else o.optInt("year"),
                size = o.optString("size"),
                part = o.optString("part", "story"),
                tag = o.optString("tag", "story"),
                state = o.optString("state", "unknown"),
                askKind = ask?.optString("kind")?.takeIf { it.isNotBlank() },
                askTmdb = ask?.takeIf { it.has("tmdb") }?.optInt("tmdb"),
                askSeason = ask?.takeIf { it.has("season") }?.optInt("season"),
                askEpisode = ask?.takeIf { it.has("episode_id") }?.optInt("episode_id"),
                why = o.optString("why"),
                image = o.optString("image"),
                after = o.optString("after"),
            )
        }
    // One movie or one show on its own isn't a franchise: no tab
    if (pieces.size < 2) return null
    return FranchiseInfo(
        name = j.optString("name"),
        pieces = pieces,
        canGet = j.optBoolean("can_get") && !KidsMode.isActive,
    )
}

/** The query Tower needs for a title: "tmdb=42509&kind=tv" */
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
    ) : ViewModel() {
        private val _info = MutableStateFlow<FranchiseInfo?>(null)
        val info: StateFlow<FranchiseInfo?> = _info

        /** Asks made on this page, so the row says "Asked" straight away */
        private val _asked = MutableStateFlow<Set<String>>(emptySet())
        val asked: StateFlow<Set<String>> = _asked

        private val _everything = MutableStateFlow(false)
        val everything: StateFlow<Boolean> = _everything
        private var loadedFor: String? = null

        fun load(query: String) {
            if (loadedFor == query) return
            loadedFor = query
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    _info.value = parseFranchise(helper.getJson("/api/specials/franchise?$query"))
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    // Older Tower, or not anime: no Watch order tab
                    Timber.d(ex, "No watch order for %s", query)
                }
            }
        }

        fun toggleEverything() {
            _everything.value = !_everything.value
        }

        private suspend fun askOne(p: FranchisePiece) {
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
                .distinctBy { it.askKey }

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

private fun tagWords(tag: String): String =
    when (tag) {
        "story" -> "Story"
        "nice" -> "Nice to have"
        "retelling" -> "Retelling"
        "spinoff" -> "Spin-off"
        else -> "Skippable"
    }

private val HereGreen = Color(0xFF5AD08A)
private val WayYellow = Color(0xFFF2C14E)
private val MissRed = Color(0xFFFF8A7A)

/** What the row's status says, and its dot colour (null = an Ask button instead) */
private fun stateWords(
    p: FranchisePiece,
    asked: Boolean,
    canGet: Boolean,
): Pair<String, Color>? =
    when {
        asked -> "Asked" to WayYellow
        p.state == "here" -> "Here" to HereGreen
        p.state == "coming" -> "On its way" to WayYellow
        p.state == "some" && !(canGet && p.canAsk) -> "Some here" to WayYellow
        p.state == "soon" && !(canGet && p.canAsk) -> "Not out yet" to BenflixColors.Soft
        p.state == "unknown" -> "Not listed" to BenflixColors.Soft
        canGet && p.canAsk -> null
        else -> "Missing" to MissRed
    }

/** The Watch order tab: the franchise in order, with Ask buttons */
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
    val shown = if (everything) all.pieces else all.pieces.filter { it.tag != "skip" }
    var focused by remember(all) { mutableStateOf(shown.firstOrNull { it.tag == "story" && it.state == "missing" } ?: shown.firstOrNull()) }
    val here = all.pieces.count { it.state == "here" }
    val coming = all.pieces.count { it.state == "coming" || it.askKey in asked }
    val missing = all.pieces.count { (it.state == "missing" || it.state == "some") && it.askKey !in asked }
    val toAsk = viewModel.storyToAsk(all)
    Column(
        verticalArrangement = Arrangement.spacedBy(if (scope.wide) 6.dp else 8.dp),
        modifier = Modifier.padding(start = scope.side, end = scope.side, bottom = 12.dp),
    ) {
        Text(
            text =
                listOfNotNull(
                    "${all.pieces.size} pieces",
                    here.takeIf { it > 0 }?.let { "$it here" },
                    coming.takeIf { it > 0 }?.let { "$it on its way" },
                    missing.takeIf { it > 0 }?.let { "$it missing" },
                ).joinToString(" · "),
            color = BenflixColors.Soft,
            fontSize = BenflixType.small,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (all.canGet && toAsk.isNotEmpty()) {
                Button(onClick = viewModel::askStory, scale = ButtonDefaults.scale(focusedScale = 1f)) {
                    Text(
                        if (toAsk.size == 1) "Ask for the missing story piece" else "Ask for the ${toAsk.size} missing story pieces",
                    )
                }
            }
            if (hidden > 0) {
                Button(onClick = viewModel::toggleEverything, scale = ButtonDefaults.scale(focusedScale = 1f)) {
                    Text(if (everything) "Story first" else "Everything ($hidden more)")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                var lastPart = "story"
                shown.forEachIndexed { i, p ->
                    if (p.part != lastPart) {
                        lastPart = p.part
                        Text(
                            text =
                                if (p.part ==
                                    "spinoff"
                                ) {
                                    "SPIN-OFFS · NEW MAIN CHARACTERS"
                                } else {
                                    "SIDE STORIES · RETELLINGS, WATCH ANY TIME"
                                },
                            color = BenflixColors.Soft,
                            fontSize = BenflixType.tag,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    WatchOrderRow(
                        number = i + 1,
                        piece = p,
                        asked = p.askKey in asked,
                        canGet = all.canGet,
                        wide = scope.wide,
                        onFocus = { focused = p },
                        onAsk = { viewModel.ask(p) },
                    )
                }
            }
            if (scope.wide) {
                focused?.let { WatchOrderPanel(it, it.askKey in asked, all.canGet) }
            }
        }
    }
}

@Composable
private fun WatchOrderRow(
    number: Int,
    piece: FranchisePiece,
    asked: Boolean,
    canGet: Boolean,
    wide: Boolean,
    onFocus: () -> Unit,
    onAsk: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    val status = stateWords(piece, asked, canGet)
    val dim = piece.tag == "nice" || piece.tag == "skip"
    Surface(
        onClick = { if (status == null) onAsk() },
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised.copy(alpha = if (dim) 0.6f else 1f),
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusRow,
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = BenflixColors.FocusRow,
                pressedContentColor = BenflixColors.Text,
            ),
        border = doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            Modifier
                .fillMaxWidth()
                .onFocusChanged { if (it.isFocused) onFocus() },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            if (wide) {
                val have = piece.state == "here"
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (have) HereGreen else Color.Transparent)
                            .border(2.dp, if (have) HereGreen else BenflixColors.Line, CircleShape),
                ) {
                    Text(
                        text = "$number",
                        fontSize = BenflixType.tag,
                        fontWeight = FontWeight.Bold,
                        color = if (have) Color(0xFF06200F) else BenflixColors.Soft,
                    )
                }
            }
            Box(
                Modifier
                    .width(if (wide) 76.dp else 64.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(BenflixColors.Panel),
            ) {
                if (piece.image.isNotBlank()) {
                    AsyncImage(
                        model = piece.image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (wide) piece.title else "$number · ${piece.title}",
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        listOfNotNull(
                            piece.kind,
                            piece.year?.toString(),
                            piece.size.takeIf { it.isNotBlank() },
                            if (wide) null else tagWords(piece.tag),
                        ).joinToString(" · "),
                    fontSize = BenflixType.tag,
                    color = BenflixColors.Soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (wide) {
                Text(
                    text = tagWords(piece.tag),
                    fontSize = BenflixType.tag,
                    color = if (piece.tag == "story") BenflixColors.Text else BenflixColors.Soft,
                    modifier =
                        Modifier
                            .border(1.5.dp, if (piece.tag == "story") BenflixColors.Focus else BenflixColors.Line, RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            if (status == null) {
                Text(
                    text = "Ask",
                    fontSize = BenflixType.tag,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0B0F1C),
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFFEEF2F8))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (wide) Modifier.width(96.dp) else Modifier,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(status.second))
                    Text(text = status.first, fontSize = BenflixType.tag, maxLines = 1)
                }
            }
        }
    }
}

/** TV: the focused piece, bigger, with where it goes in the story */
@Composable
private fun WatchOrderPanel(
    p: FranchisePiece,
    asked: Boolean,
    canGet: Boolean,
) {
    val status = stateWords(p, asked, canGet)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier
                .width(230.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(BenflixColors.Raised)
                .padding(12.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(BenflixColors.Panel),
        ) {
            if (p.image.isNotBlank()) {
                AsyncImage(
                    model = p.image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(text = p.title, fontSize = BenflixType.body, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(
            text =
                when {
                    p.after.isNotBlank() -> "Watch after: ${p.after}"
                    p.part == "side" -> "A retelling. Watch any time after the first show."
                    p.part == "spinoff" -> "A spin-off with its own story. Watch any time."
                    p.tag == "skip" -> "Recap or short extra. Safe to skip."
                    else -> "Start here."
                },
            fontSize = BenflixType.tag,
            color = BenflixColors.Soft,
        )
        Text(
            text =
                when {
                    status == null -> "Press OK to ask for it."
                    p.why.isNotBlank() && status.first == "Missing" -> p.why
                    else -> status.first
                },
            fontSize = BenflixType.tag,
            color = BenflixColors.Text,
        )
    }
}

/** fillMaxSize inside a Box without importing BoxScope here */
private fun Modifier.fillMaxSize(): Modifier = this.then(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
