package com.github.damontecres.wholphin.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.CantFindBlocked
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.detail.discover.AdultContentFlags
import com.github.damontecres.wholphin.ui.discover.RqLabel
import com.github.damontecres.wholphin.ui.discover.RqLabels
import com.github.damontecres.wholphin.ui.discover.requestKey
import com.github.damontecres.wholphin.ui.discover.rqLabel
import com.github.damontecres.wholphin.ui.door.doorFocusBorder
import com.github.damontecres.wholphin.ui.door.yearText
import com.github.damontecres.wholphin.ui.music.CoverImage
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.music.musicCardLine
import com.github.damontecres.wholphin.ui.music.musicCover
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.coverBorder
import com.github.damontecres.wholphin.ui.theme.coverLift
import com.github.damontecres.wholphin.ui.theme.coverScale
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/*
 * The covers in Search: what each one looks like, the word on it, and what pressing a song to ask for shows. No names
 * under covers (Ben): the cover says it, and on a TV the top of the page does.
 */

/** The yellow of everything you can ask for */
internal val ASK_YELLOW = Color(0xFFF2B33D)
private val ASK_INK = Color(0xFF1A1204)
private val EXPLICIT_RED = Color(0xFFFF8A75)

/** The word for "you can ask for this" */
internal val ASK_LABEL = RqLabel("Ask", ASK_YELLOW)

/** The label on a cover that isn't on Glowfin: Ask, or where its ask has got to (null for everything else) */
internal fun askLabelFor(
    line: ResultLine,
    cantFind: Set<String>,
): RqLabel? {
    if (line !is ResultLine.Ask) return null
    // (Ben's own label is "Needs your OK", which is for the Requests page and too long for these covers)
    val asked = RqLabel("Asked", Color.White)
    return when (val e = line.entry) {
        is AskEntry.Title -> {
            e.item.rqLabel(cantFind = e.item.requestKey() in cantFind)?.let { if (it == RqLabels.asked) asked else it }
                ?: if (e.item.availability == SeerrAvailability.PARTIALLY_AVAILABLE) RqLabels.someHere else ASK_LABEL
        }

        is AskEntry.Music -> {
            if (e.item.asked != null) asked else ASK_LABEL
        }

        is AskEntry.Read -> {
            when {
                e.item.have != null -> RqLabel("On Glowfin", Color.White)
                e.item.asked != null -> asked
                else -> ASK_LABEL
            }
        }
    }
}

/** The shape a card's picture takes */
private enum class CardShape { POSTER, SQUARE, ROUND }

private fun shapeOf(line: ResultLine): CardShape =
    when (line) {
        is ResultLine.Item -> {
            when {
                line.item.type == BaseItemKind.PERSON -> CardShape.ROUND
                line.item.type in MUSIC_KINDS || line.item.type == BaseItemKind.TV_CHANNEL -> CardShape.SQUARE
                else -> CardShape.POSTER
            }
        }

        is ResultLine.Ask -> {
            if (line.entry is AskEntry.Music) CardShape.SQUARE else CardShape.POSTER
        }

        is ResultLine.Game, is ResultLine.Book -> {
            CardShape.POSTER
        }
    }

/** How big a cover is in a row whose posters are [tall] high: music and channels square, people round */
internal fun coverSize(
    line: ResultLine,
    tall: Dp,
): Pair<Dp, Dp> =
    when (shapeOf(line)) {
        CardShape.POSTER -> tall * 2 / 3 to tall
        CardShape.SQUARE -> tall * SQUARE_SHARE to tall * SQUARE_SHARE
        CardShape.ROUND -> tall * ROUND_SHARE to tall * ROUND_SHARE
    }

/** One cover. Only the word at its bottom left says it isn't on Glowfin yet. */
@Composable
internal fun SearchCover(
    line: ResultLine,
    /** How high a poster in this row is */
    tall: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    /** An explicit title's cover stays hidden until someone chose to see it */
    hidden: Boolean = false,
) {
    val (w, h) = coverSize(line, tall)
    val round = shapeOf(line) == CardShape.ROUND
    val shape = if (round) BenflixShapes.Pill else BenflixShapes.Card
    val images = LocalImageUrlService.current
    val heightPx = with(LocalDensity.current) { h.roundToPx() }
    val url = remember(line.key, heightPx) { coverOf(images, line, heightPx) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.width(w)) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = ClickableSurfaceDefaults.shape(shape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = BenflixColors.Raised,
                    contentColor = BenflixColors.Text,
                    focusedContainerColor = BenflixColors.Raised,
                    focusedContentColor = BenflixColors.Text,
                ),
            border = coverBorder(shape),
            scale = coverScale(),
            modifier = modifier.coverLift(shape).size(width = w, height = h),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                if (hidden) {
                    HiddenCover()
                } else if (line is ResultLine.Game) {
                    GamePicture(line.game)
                } else if (url != null) {
                    AsyncImage(
                        model = url,
                        contentDescription = line.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = line.name,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.small,
                        fontWeight = FontWeight.Medium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(8.dp),
                    )
                }
                if (line is ResultLine.Ask && !hidden) AskWords(line)
            }
        }
        // People keep their names under their round photos: a face alone doesn't say who it is
        if (round) {
            Text(
                text = line.name,
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** The words on a cover to ask for: Ask, Asked, Coming... at the bottom left; Adult, or which one it is, at the top */
@Composable
private fun AskWords(line: ResultLine.Ask) {
    val cantFind by CantFindBlocked.keys.collectAsState()
    val adult by AdultContentFlags.flagged.collectAsState()
    val title = (line.entry as? AskEntry.Title)?.item
    Box(Modifier.fillMaxSize().padding(6.dp)) {
        askLabelFor(line, cantFind)?.let { CoverWord(it, Modifier.align(Alignment.BottomStart)) }
        // Covers that share a name say which is which (2011 · US)
        val top = if (title != null && title.requestKey() in adult) RqLabels.adult else title?.which?.let { RqLabel(it, Color.White) }
        top?.let { CoverWord(it, Modifier.align(Alignment.TopStart)) }
    }
}

@Composable
internal fun CoverWord(
    label: RqLabel,
    modifier: Modifier,
) {
    val ask = label == ASK_LABEL
    Text(
        text = label.words,
        color = if (ask) ASK_INK else label.color,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .background(if (ask) ASK_YELLOW else WORD_GROUND, BenflixShapes.Small)
                .padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

@Composable
private fun HiddenCover() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Explicit", color = EXPLICIT_RED, fontSize = BenflixType.small, fontWeight = FontWeight.SemiBold)
        Text("Cover hidden", color = BenflixColors.Soft, fontSize = BenflixType.tag, textAlign = TextAlign.Center)
    }
}

/** The last card of a long row opens the whole list */
@Composable
internal fun SeeAllCard(
    tall: Dp,
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** The row it ends, for its height */
    like: ResultLine? = null,
) {
    val shape = BenflixShapes.Card
    val (w, h) = like?.let { coverSize(it, tall) } ?: (tall * 2 / 3 to tall)
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.White.copy(alpha = .09f),
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
            ),
        border = doorFocusBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.size(width = w, height = h),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            modifier = Modifier.fillMaxSize(),
        ) {
            Text("See all", fontSize = BenflixType.small, fontWeight = FontWeight.Medium)
            Text("$count", fontSize = BenflixType.tag)
        }
    }
}

/** A result's cover; null when it has none, or draws its own (a game) */
internal fun coverOf(
    images: ImageUrlService,
    line: ResultLine,
    heightPx: Int,
): String? =
    when (line) {
        is ResultLine.Item -> {
            if (line.item.type in MUSIC_KINDS) {
                images.musicCover(line.item, heightPx)
            } else {
                images.getItemImageUrl(line.item, ImageType.PRIMARY, fillHeight = heightPx, useSeriesForPrimary = true)
            }
        }

        is ResultLine.Game -> {
            line.game.coverUrl
        }

        is ResultLine.Book -> {
            line.book.cover
        }

        is ResultLine.Ask -> {
            when (val e = line.entry) {
                is AskEntry.Title -> e.item.posterUrl
                is AskEntry.Music -> e.item.cover
                is AskEntry.Read -> e.item.cover
            }
        }
    }

/** The small words under a name: "Movie · 2014", "Song · Ariana Grande", "NES" */
internal fun subLine(line: ResultLine): String =
    when (line) {
        is ResultLine.Item -> {
            val item = line.item
            if (item.type in MUSIC_KINDS) {
                listOfNotNull(kindOf(item.type), musicCardLine(item)).joinToString(" · ")
            } else {
                listOf(kindOf(item.type), yearText(item).orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
            }
        }

        is ResultLine.Game -> {
            line.game.kind
        }

        is ResultLine.Book -> {
            val b = line.book
            listOf(
                when (b.kind) {
                    "audiobook" -> "Audiobook"
                    "manga" -> "Manga"
                    else -> "Book"
                },
                b.author,
            ).filter { it.isNotBlank() }.joinToString(" · ")
        }

        is ResultLine.Ask -> {
            when (val e = line.entry) {
                is AskEntry.Title -> {
                    listOfNotNull(
                        if (e.item.type == SeerrItemType.TV) "Show" else "Movie",
                        e.item.releaseDate
                            ?.year
                            ?.toString(),
                    ).joinToString(" · ")
                }

                is AskEntry.Music -> {
                    (if (e.item.kind == "album") "Album" else "Song") + " · " + e.item.artist
                }

                is AskEntry.Read -> {
                    listOfNotNull(
                        if (e.item.manga) "Manga" else "Book",
                        e.item.author.takeIf { it.isNotBlank() },
                        e.item.year?.toString(),
                        "On Glowfin".takeIf { _ -> e.item.have != null },
                    ).joinToString(" · ")
                }
            }
        }
    }

/** A game's box art (Tower's needs a token), or its colour square */
@Composable
private fun GamePicture(game: SearchGame) {
    val context = LocalContext.current
    if (game.coverUrl != null) {
        AsyncImage(
            model =
                remember(game.coverUrl) {
                    ImageRequest
                        .Builder(context)
                        .data(game.coverUrl)
                        .apply {
                            game.token?.let { httpHeaders(NetworkHeaders.Builder().set("X-Benflix-Token", it).build()) }
                        }.build()
                },
            contentDescription = game.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else if (game.colors.isNotEmpty()) {
        com.github.damontecres.wholphin.ui.games
            .GameIconSquare(game.colors, game.icon, size = 26.dp)
    }
}

internal fun kindOf(type: BaseItemKind): String =
    when (type) {
        BaseItemKind.MOVIE -> "Movie"
        BaseItemKind.BOX_SET -> "Collection"
        BaseItemKind.SERIES -> "Show"
        BaseItemKind.EPISODE -> "Episode"
        BaseItemKind.TV_CHANNEL -> "Live channel"
        BaseItemKind.LIVE_TV_PROGRAM, BaseItemKind.TV_PROGRAM -> "On live TV"
        BaseItemKind.PERSON -> "Person"
        BaseItemKind.AUDIO -> "Song"
        BaseItemKind.MUSIC_ALBUM -> "Album"
        BaseItemKind.MUSIC_ARTIST -> "Artist"
        BaseItemKind.PLAYLIST -> "Playlist"
        else -> ""
    }

/** Pressing a song or album in Ask for it: ask for just the song, or the whole album */
@Composable
internal fun MusicAskDialog(
    item: SearchMusicAsk,
    onAsk: (kind: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val context = LocalContext.current
    val preview =
        remember {
            com.github.damontecres.wholphin.services
                .songPreview(context)
        }
    DisposableEffect(Unit) { onDispose { preview.stop() } }
    // Benflix: the touch Dialog, so phone taps reach the buttons (a plain Dialog is its own window)
    com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .background(BenflixColors.Tray, BenflixShapes.Panel)
                    .padding(20.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverImage(url = item.cover, modifier = Modifier.size(72.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "NOT ON GLOWFIN YET",
                        color = BenflixColors.Muted,
                        fontSize = BenflixType.tag,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.sp,
                    )
                    Text(
                        item.title,
                        color = BenflixColors.Text,
                        fontSize = BenflixType.body,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.artist,
                        color = BenflixColors.Soft,
                        fontSize = BenflixType.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.kind == "song" && item.albumTitle.isNotBlank() && plainTitle(item.albumTitle) != plainTitle(item.title)) {
                        Text(
                            "Album: ${item.albumTitle}",
                            color = BenflixColors.Muted,
                            fontSize = BenflixType.small,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (item.asked != null) {
                Text("Already asked for: ${item.asked}", color = BenflixColors.Soft, fontSize = BenflixType.small)
            }
            if (item.kind == "song" && item.id != 0L) {
                // Benflix: hear 30 seconds of the song before asking for it
                val previewState by preview.state.collectAsState()
                MusicButton(
                    label =
                        com.github.damontecres.wholphin.ui.discover
                            .previewLabel(previewState, item.id),
                    icon = if (previewState.songId == item.id) BenflixIcon.STOP else BenflixIcon.PLAY,
                    onClick = { preview.toggle(item.id) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (item.kind == "song") {
                MusicButton(
                    label = "Ask for this song",
                    icon = null,
                    primary = true,
                    onClick = { onAsk("song") },
                    modifier = Modifier.fillMaxWidth().focusRequester(first),
                )
                if (item.albumId != 0L && item.albumTitle.isNotBlank() && plainTitle(item.albumTitle) != plainTitle(item.title)) {
                    MusicButton(
                        label = "Ask for the whole album",
                        icon = null,
                        onClick = { onAsk("album") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                MusicButton(
                    label = "Ask for this album",
                    icon = null,
                    primary = true,
                    onClick = { onAsk("album") },
                    modifier = Modifier.fillMaxWidth().focusRequester(first),
                )
            }
            MusicButton(label = "Cancel", icon = null, onClick = onDismiss, modifier = Modifier.fillMaxWidth())
        }
    }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
}

/** Phones: "See all" at the right of a row's name */
@Composable
internal fun SeeAllWords(onClick: () -> Unit) {
    Text(
        text = "See all",
        color = BenflixColors.Muted,
        fontSize = BenflixType.small,
        modifier =
            Modifier
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
    )
}

/**
 * Porn and hentai (Ben 2026-12-26): found only by the very name, its cover hidden, and this first. The remote starts on
 * Go back.
 */
@Composable
internal fun ExplicitWarning(
    item: DiscoverItem,
    onShow: () -> Unit,
    onDismiss: () -> Unit,
) {
    val back = remember { FocusRequester() }
    com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .background(BenflixColors.Tray, BenflixShapes.Panel)
                    .padding(24.dp),
        ) {
            Text("Explicit", color = EXPLICIT_RED, fontSize = BenflixType.body, fontWeight = FontWeight.SemiBold)
            Text(
                "This one is made for adults only",
                color = BenflixColors.Text,
                fontSize = 24.sp,
                fontWeight = FontWeight.Light,
            )
            Text(
                "It’s mainly sexual content. “${item.title.orEmpty()}” only shows up because you typed its name, and it stays out of every row.",
                color = BenflixColors.Soft,
                fontSize = BenflixType.body,
            )
            MusicButton(
                label = "Go back",
                icon = null,
                primary = true,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().focusRequester(back),
            )
            MusicButton(label = "Show it anyway", icon = null, onClick = onShow, modifier = Modifier.fillMaxWidth())
        }
    }
    LaunchedEffect(Unit) { back.tryRequestFocus() }
}

private val WORD_GROUND = Color(0xE60D0F16)

/** How high posters have to be for this cover to be [wide] */
internal fun tallFor(
    line: ResultLine,
    wide: Dp,
): Dp =
    when (shapeOf(line)) {
        CardShape.POSTER -> wide * 3 / 2
        CardShape.SQUARE -> wide / SQUARE_SHARE
        CardShape.ROUND -> wide / ROUND_SHARE
    }

/** Square covers and round photos stand a little lower than the posters of the same page */
private const val SQUARE_SHARE = .9f
private const val ROUND_SHARE = .72f
