package com.github.damontecres.wholphin.ui.discover

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.ui.components.SectionArt
import com.github.damontecres.wholphin.ui.components.rememberBigPicture
import com.github.damontecres.wholphin.ui.main.homeTopTall
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.CalmLook
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock

/*
 * Requests > Browse (Ben 2026-12-26, "Build For you and Browse"): six picture buttons say what kind of thing you are
 * after, plain words under them (Funny, Scary...) narrow it down, and the covers are under those.
 *
 * On a TV the buttons and the words stand where the top describes a cover. They give that room up while the remote is in
 * the covers and take it back when it goes up again, so nothing ever slides. On a phone they are the first thing in the
 * page and scroll away with it.
 */

/** What Browse can show, in the order of its buttons */
internal enum class BrowseKind(
    val label: String,
    val art: SectionArt,
) {
    MOVIES("Movies", SectionArt.MOVIES),
    SHOWS("Shows", SectionArt.SHOWS),
    ANIME("Anime", SectionArt.ANIME),
    MUSIC("Music", SectionArt.MUSIC),
    BOOKS("Books", SectionArt.BOOKS),
    MANGA("Manga", SectionArt.MANGA),
}

/** One word button under the kinds */
internal class BrowseWord(
    val label: String,
    val on: Boolean,
    val onClick: () -> Unit,
)

internal const val EVERYTHING = "Everything"
internal const val MORE_CHOICES = "More choices"

/** What the kinds and words over the covers share with the covers' page */
internal class BrowseHead(
    val kind: BrowseKind,
    val onKind: (BrowseKind) -> Unit,
) {
    /** The remote is in the covers, so the top describes the one it is on */
    var inCovers by mutableStateOf(false)

    /** A page of its own is open over the covers (an album, every cover of a row): no kinds and words */
    var covered by mutableStateOf(false)

    var words by mutableStateOf<List<BrowseWord>>(emptyList())
}

/** Null anywhere but on Browse */
internal val LocalBrowseHead = staticCompositionLocalOf<BrowseHead?> { null }

/** The words for this kind, from the page that knows them */
@Composable
internal fun BrowseWords(words: List<BrowseWord>) {
    val head = LocalBrowseHead.current ?: return
    SideEffect { head.words = words }
}

/** Takes the kinds and words away while something else has the whole page */
@Composable
internal fun CoverBrowseHead() {
    val head = LocalBrowseHead.current ?: return
    DisposableEffect(head) {
        head.covered = true
        onDispose { head.covered = false }
    }
}

/** On a TV the kinds and words stand in the top half now, so it describes nothing */
@Composable
internal fun browseHeadShows(): Boolean = LocalBrowseHead.current?.let { !it.inCovers && !it.covered } == true

@Composable
internal fun RequestsBrowse(
    kind: BrowseKind,
    onKind: (BrowseKind) -> Unit,
    viewModel: BenflixRequestsViewModel,
    isTv: Boolean,
    /** TV: how far down the header (and the words in it) reach */
    top: Dp,
) {
    val head = remember(kind) { BrowseHead(kind, onKind) }
    val covers = remember { FocusRequester() }
    CompositionLocalProvider(LocalBrowseHead provides head) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val page = maxWidth
            Box(
                Modifier
                    .fillMaxSize()
                    .onFocusChanged { head.inCovers = it.hasFocus }
                    .focusRequester(covers)
                    .focusGroup(),
            ) {
                key(kind) {
                    when (kind) {
                        BrowseKind.MOVIES -> FindShelf(FindSection.MOVIES, viewModel, top)
                        BrowseKind.SHOWS -> FindShelf(FindSection.SHOWS, viewModel, top)
                        BrowseKind.ANIME -> FindShelf(FindSection.ANIME, viewModel, top)
                        BrowseKind.MUSIC -> MusicShelf(top = top)
                        BrowseKind.BOOKS -> BooksShelf(top = top)
                        BrowseKind.MANGA -> MangaShelf(top = top)
                    }
                }
            }
            if (isTv && !head.covered) {
                // (see-through, not gone, while the remote is in the covers: Up from them comes back to it)
                KindsAndWords(
                    head = head,
                    covers = covers,
                    modifier =
                        Modifier
                            .padding(top = top)
                            .height(homeTopTall(page) - top)
                            .alpha(if (head.inCovers) 0f else 1f),
                )
            }
        }
    }
}

@Composable
private fun KindsAndWords(
    head: BrowseHead,
    /** What is under them: they lie over the covers' page, so Down has to be told where to go (the tab bar rule) */
    covers: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val picked = remember { FocusRequester() }
    val words = remember { FocusRequester() }
    Column(
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = BenflixSpace.tvEdge)
                    .tabLineDown { if (head.words.isEmpty()) covers else words }
                    .focusRestorer(picked)
                    .focusGroup(),
        ) {
            BrowseKind.entries.forEach { kind ->
                KindButton(
                    kind = kind,
                    here = kind == head.kind,
                    picture = Modifier.aspectRatio(KIND_SHAPE),
                    onClick = { if (kind != head.kind) head.onKind(kind) },
                    modifier = Modifier.weight(1f).then(if (kind == head.kind) Modifier.focusRequester(picked) else Modifier),
                )
            }
        }
        WordsRow(head, Modifier.tabLineDown(covers).focusRequester(words))
    }
}

@Composable
private fun WordsRow(
    head: BrowseHead,
    modifier: Modifier = Modifier,
) {
    if (head.words.isEmpty()) return
    val first = remember { FocusRequester() }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = BenflixSpace.tvEdge),
        modifier = modifier.focusRestorer(first).focusGroup(),
    ) {
        items(head.words, key = { it.label }) { word ->
            WordButton(word, if (word === head.words.firstOrNull()) Modifier.focusRequester(first) else Modifier)
        }
    }
}

/** Phones: the kinds, three beside each other, and the words, as the first thing in the page */
internal fun LazyListScope.browseHeadItem(
    head: BrowseHead?,
    isTv: Boolean,
) {
    if (isTv || head == null || head.covered) return
    item(key = "browse-kinds") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            BrowseKind.entries.chunked(KINDS_ACROSS).forEach { three ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = BenflixSpace.phoneEdge),
                ) {
                    three.forEach { kind ->
                        KindButton(
                            kind = kind,
                            here = kind == head.kind,
                            picture = Modifier.height(KIND_PICTURE_PHONE),
                            onClick = { if (kind != head.kind) head.onKind(kind) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            WordsRow(head)
        }
    }
}

/** A kind's own Glowfin picture with its name under it, never on it. The one you are on has an aqua edge. */
@Composable
private fun KindButton(
    kind: BrowseKind,
    here: Boolean,
    picture: Modifier,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Panel
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = litWhite(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.then(if (here) Modifier.border(2.dp, Glowfin.Aqua, shape) else Modifier),
    ) {
        Column {
            AsyncImage(
                model = rememberBigPicture(kind.art.picture, KIND_READ_WIDE, KIND_READ_TALL),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().then(picture).background(PICTURE_GROUND),
            )
            Text(
                text = kind.label,
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
            )
        }
    }
}

@Composable
internal fun WordButton(
    word: BrowseWord,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Card
    Surface(
        onClick = word.onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = litWhite(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.height(36.dp).then(if (word.on) Modifier.border(2.dp, Glowfin.Aqua, shape) else Modifier),
    ) {
        Text(
            text = word.label,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 15.dp),
        )
    }
}

/** Raised, and white with dark words while the remote is on it */
@Composable
internal fun litWhite() =
    ClickableSurfaceDefaults.colors(
        containerColor = BenflixColors.Raised,
        contentColor = BenflixColors.Text,
        focusedContainerColor = Color.White,
        focusedContentColor = Glowfin.Ink,
        pressedContainerColor = Color.White,
        pressedContentColor = Glowfin.Ink,
    )

/** Which row is open as a whole page of covers, and which one to go back to */
internal class WallState {
    var open by mutableStateOf<String?>(null)
    internal var back by mutableStateOf<String?>(null)

    /** The row the remote goes back into */
    val into = FocusRequester()

    fun show(row: String) {
        back = null
        open = row
    }

    fun close() {
        back = open
        open = null
    }
}

/**
 * See all: opens at the top and closes with Back, with the remote in the row it came from. [place] says where a row is in
 * the page's list.
 */
@Composable
internal fun rememberWall(
    list: LazyListState,
    place: (String) -> Int,
): WallState {
    val wall = remember { WallState() }
    if (wall.open != null) {
        CoverBrowseHead()
        BackHandler { wall.close() }
    }
    LaunchedEffect(wall.open) {
        val row = wall.back
        when {
            wall.open != null -> {
                list.scrollToItem(0)
                wall.into.tryRequestFocus("wall")
            }

            row != null -> {
                list.scrollToItem(place(row).coerceAtLeast(0))
                wall.into.tryRequestFocus("wall")
                wall.back = null
            }
        }
    }
    return wall
}

/** Where a row can be gone back into (see [WallState]) */
internal fun Modifier.wallRow(
    wall: WallState,
    row: String,
): Modifier = if (wall.open == null && wall.back == row) focusRequester(wall.into).focusGroup() else this

/** Every cover of a row, a page of its own in the same list: the top goes on describing the one you are on */
internal fun <T> LazyListScope.coverWall(
    wall: WallState,
    title: String,
    covers: List<T>,
    isTv: Boolean,
    /** A row near the end came on the page */
    onNearEnd: () -> Unit = {},
    cover: @Composable (T, Modifier) -> Unit,
) {
    val across = if (isTv) WALL_ACROSS else KINDS_ACROSS
    item(key = "wall-name") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RequestRowName(title, isTv, Modifier.weight(1f))
            // (a TV has Back on the remote)
            if (!isTv) QuietWord("Close", null, false, wall::close, Modifier.padding(end = 6.dp))
        }
    }
    val lines = covers.chunked(across)
    items(lines.size, key = { "wall-$it" }) { i ->
        if (i >= lines.size - 2) LaunchedEffect(lines.size) { onNearEnd() }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().scrollAsOneBlock().padding(horizontal = BenflixSpace.tvEdge),
        ) {
            lines[i].forEachIndexed { at, one ->
                Box { cover(one, if (i == 0 && at == 0) Modifier.focusRequester(wall.into) else Modifier) }
            }
        }
    }
}

/** The last thing in a row that has more than it shows */
@Composable
internal fun SeeAllCover(
    width: Dp,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors = litWhite(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.size(width, height),
    ) {
        Text(
            text = "See all",
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

/** The kind each person browsed last, on this device */
internal object LastBrowseKind {
    private const val PREFS = "benflix_requests_kind"

    fun get(
        context: Context,
        user: String,
    ): BrowseKind =
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(user, null)
            ?.let { name -> BrowseKind.entries.firstOrNull { it.name == name } } ?: BrowseKind.MOVIES

    fun set(
        context: Context,
        user: String,
        kind: BrowseKind,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(user, kind.name)
            .apply()
    }
}

/** How many covers a row shows before See all */
internal const val ROW_SHOWS = 20

private const val KINDS_ACROSS = 3
private const val WALL_ACROSS = 7

/** The pictures are drawn 4 to 3; a TV shows them whole */
private const val KIND_SHAPE = 4f / 3f
private val KIND_PICTURE_PHONE = 64.dp
private const val KIND_READ_WIDE = 360
private const val KIND_READ_TALL = 270

/** Glowfin's own black, which the pictures melt into */
private val PICTURE_GROUND = CalmLook.ink
