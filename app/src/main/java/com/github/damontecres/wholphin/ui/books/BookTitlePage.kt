package com.github.damontecres.wholphin.ui.books

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.BookPage
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.services.BookVolume
import com.github.damontecres.wholphin.services.CoverChoice
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.detail.title.StripPart
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.detail.title.TitleGrid
import com.github.damontecres.wholphin.ui.detail.title.TitleMoreItem
import com.github.damontecres.wholphin.ui.detail.title.TitleMorePanel
import com.github.damontecres.wholphin.ui.detail.title.TitleOverview
import com.github.damontecres.wholphin.ui.detail.title.TitlePage
import com.github.damontecres.wholphin.ui.detail.title.TitlePicture
import com.github.damontecres.wholphin.ui.detail.title.TitleTab
import com.github.damontecres.wholphin.ui.detail.title.TitleTabScope
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.preferences.StringInput
import com.github.damontecres.wholphin.ui.preferences.StringInputDialog
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.pickedAtRest
import com.github.damontecres.wholphin.ui.theme.plainAtRest
import com.github.damontecres.wholphin.ui.theme.surfaceBorder
import com.github.damontecres.wholphin.ui.theme.surfaceColors
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import kotlinx.coroutines.delay

/**
 * A book's own page (Glowfin B1): the D1 title page, movie-style, the big cover on the right. Read (or Keep
 * reading 64%), Listen when you have it both ways (the line under the buttons says whether your places match),
 * Want to read and More. Under the buttons: About this book in big words, then In this series, More by the
 * author and More like this, one row after another, so Down walks the whole page.
 *
 * Manga (back 2026-11-21): the same page. Read Chapter 1 (or Keep reading Chapter 12), Want to read and More;
 * About this manga, then every chapter in reading order (a tick on the ones you've read, the one you're on lit),
 * then More like this. Phones can save chapters for reading with no internet from More.
 */
@Composable
fun BookTitlePage(
    id: String,
    modifier: Modifier = Modifier,
    viewModel: BookTitleViewModel = hiltViewModel(key = "book-$id"),
) {
    // Coming back from the reader or the player: look again, so the place is fresh
    LifecycleResumeEffect(id) {
        viewModel.load(id)
        onPauseOrDispose { }
    }
    val page by viewModel.page.collectAsState()
    val problem by viewModel.problem.collectAsState()
    val note by viewModel.note.collectAsState()
    val covers by viewModel.covers.collectAsState()
    LaunchedEffect(note) {
        if (note != null) {
            delay(5_000)
            viewModel.note.value = null
        }
    }
    val isTv = rememberIsTv()
    val config = LocalConfiguration.current
    val wide = isTv || config.screenWidthDp > config.screenHeightDp
    val edge = if (wide) BenflixSpace.tvEdge else BenflixSpace.phoneEdge
    val p = page
    if (p == null) {
        Column(Modifier.fillMaxSize().padding(edge), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (problem != null) {
                // New look: the soft picture, one sentence and one white button
                com.github.damontecres.wholphin.ui.components.ProblemPage(
                    title = "Couldn't open this book",
                    line = problem!!,
                    icon = BenflixIcon.BOOK,
                    onClick = viewModel::reload,
                )
            }
        }
        return
    }
    covers?.let { list ->
        CoverDialog(
            page = p,
            choices = list,
            onDismiss = { viewModel.covers.value = null },
            onPick = { c, all -> viewModel.pickCover(p, c, all) },
            onReset = { viewModel.resetCover(p) },
        )
    }
    val onTile: (BookTile) -> Unit = { viewModel.navigationManager.navigateTo(Destination.BookTitle(it.id)) }
    BookOnTitleFrame(p, viewModel, note, onTile, modifier)
}

@Composable
private fun BookOnTitleFrame(
    p: BookPage,
    viewModel: BookTitleViewModel,
    note: String?,
    onTile: (BookTile) -> Unit,
    modifier: Modifier,
) {
    val t = p.tile
    val isTv = rememberIsTv()
    var showMore by remember { mutableStateOf(false) }
    val seriesBooks =
        remember(p) {
            if (t.series.isBlank()) {
                emptyList()
            } else {
                (p.moreBy + p.moreLike)
                    .filter {
                        it.series == t.series && it.id != t.id
                    }.distinctBy { it.id }
            }
        }
    val nextVol = remember(p) { p.volumes.firstOrNull { it.id == p.next } }
    val saved by viewModel.mangaOffline.items.collectAsState()
    val savedHere = remember(saved, t.id) { saved.filter { it.titleId == t.id } }
    val booksSaved by viewModel.booksOffline.items.collectAsState()
    val bookSaved = remember(booksSaved, t.id) { booksSaved.firstOrNull { it.id == t.id } }
    // Ben 2026-12-27: the book's open page and its whole series in order. Kids keep the page they know.
    val openPage = !viewModel.isKids
    var showStory by remember { mutableStateOf(false) }
    val main =
        when {
            t.isManga -> {
                nextVol?.let { v ->
                    val started = p.volumes.any { it.done || it.progress > 0f }
                    listOf(if (started) "Keep reading" else "Read", v.name.takeIf { it != "Read" }).filterNotNull().joinToString(" ")
                }
            }

            t.isAudio -> {
                if (p.placePos > 0) "Keep listening" else "Listen"
            }

            !t.readable -> {
                null
            }

            else -> {
                when {
                    p.placePct <= 0.005f || t.status == "done" -> "Read"
                    openPage -> "Keep reading"
                    else -> "Keep reading ${(p.placePct * 100).toInt()}%"
                }
            }
        }
    val buttons =
        buildList {
            add(
                TitleButton(
                    label = main ?: "Read",
                    icon = if (t.isAudio) BenflixIcon.HEADPHONES else BenflixIcon.BOOK,
                    onClick = { viewModel.start(p) },
                    off =
                        when {
                            main != null -> null

                            !t.readable && !t.isAudio -> "This kind of file (${p.file.removePrefix(
                                ".",
                            ).uppercase()}) can't be opened in Glowfin"

                            else -> "Nothing to open yet"
                        },
                    note = if (t.isAudio && p.secondsLeft in 1 until p.seconds) hoursMinutes(p.secondsLeft) + " left" else null,
                ),
            )
            if (p.otherId != null) {
                val audio = p.otherKind == "audiobook"
                val here = p.handoff
                add(
                    if (here != null) {
                        // Idea Box 29: start the other way of the book where you are in this one
                        TitleButton(
                            if (audio) "Listen from here" else "Read from here",
                            if (audio) BenflixIcon.HEADPHONES else BenflixIcon.BOOK,
                            { viewModel.openOther(p, fromHere = true) },
                            note = if (audio) "Starts $here" else "Opens at $here",
                        )
                    } else {
                        TitleButton(
                            if (audio) "Listen" else "Read",
                            if (audio) BenflixIcon.HEADPHONES else BenflixIcon.BOOK,
                            { viewModel.openOther(p) },
                        )
                    },
                )
            }
            if (openPage && isTv && t.kind == "book" && t.readable) {
                add(TitleButton("Read on my phone", BenflixIcon.PHONE, { viewModel.sendToPhone(p) }))
            }
            add(
                TitleButton(
                    if (t.want) "On My List" else "My List",
                    if (t.want) BenflixIcon.CHECK else BenflixIcon.PLUS,
                    { viewModel.toggleWant(p) },
                ),
            )
            if (openPage && !isTv && viewModel.booksOffline.canSave(p) && (bookSaved == null || bookSaved.failed)) {
                add(TitleButton("Download", BenflixIcon.DOWNLOAD, { viewModel.saveBookOnPhone(p) }))
            }
            add(TitleButton("More", BenflixIcon.MORE, { showMore = true }))
        }
    val scores = remember(p) { p.scores.map { s -> StripPart(s.site, "%.1f".format(s.score) + "/${s.outOf}") } }
    val strip =
        buildList {
            if (p.narrator.isNotBlank()) add(StripPart("Read by", p.narrator))
            if (!t.isAudio && p.minutes > 0) add(StripPart("About ${hoursMinutes(p.minutes * 60)} to read"))
        }
    // Glowfin B1: the rows under the buttons, top to bottom
    val tabs =
        buildList {
            add(
                TitleTab(
                    when {
                        t.isManga -> "About this manga"

                        // No description: the chapters are the whole row, so it says that
                        p.desc.isBlank() && t.isAudio && p.chapters.size > 1 -> "${p.chapters.size} chapters"

                        else -> "About this book"
                    },
                ) { scope ->
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (p.desc.isNotBlank()) {
                            Text(
                                text = p.desc,
                                color = BenflixColors.Text,
                                fontSize = BenflixType.lead,
                                lineHeight = BenflixType.lead * 1.45f,
                                maxLines = if (scope.wide) 8 else Int.MAX_VALUE,
                                overflow = TextOverflow.Ellipsis,
                                modifier =
                                    Modifier
                                        .padding(start = scope.side, end = scope.side)
                                        .then(if (scope.wide) Modifier.widthIn(max = 900.dp) else Modifier.fillMaxWidth()),
                            )
                        }
                        TitleOverview(
                            scope = scope,
                            title = t.name,
                            story = null,
                            strip = strip,
                            extra = {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (p.missing > 0) {
                                        Text(
                                            "Tower is missing ${p.missing} " + (if (p.missing == 1) "part" else "parts") +
                                                " of this audiobook.",
                                            color = BenflixColors.Warning,
                                            fontSize = BenflixType.small,
                                        )
                                    }
                                    note?.let {
                                        Text(
                                            it,
                                            color = BenflixColors.Books,
                                            fontSize = BenflixType.small,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    if (t.isAudio && p.chapters.size > 1) {
                                        if (p.desc.isNotBlank()) {
                                            Text(
                                                "${p.chapters.size} chapters",
                                                color = BenflixColors.Text,
                                                fontSize = BenflixType.body,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                        val shown = p.chapters.take(MAX_CHAPTERS_SHOWN)
                                        FlowRowOf(
                                            shown.map { c ->
                                                "${c.index + 1}. ${c.title}" +
                                                    if (c.seconds > 0) " · " + hoursMinutes(c.seconds) else ""
                                            },
                                        ) { i -> viewModel.listen(p, shown[i].index) }
                                    }
                                }
                            },
                        )
                    }
                },
            )
            if (t.isManga && p.volumes.isNotEmpty()) {
                val left = p.volumes.count { !it.done }
                add(
                    TitleTab(
                        if (p.unit == "ch") "Chapters" else "Volumes",
                        note = "${p.volumes.size}" + if (left in 1 until p.volumes.size) " · $left left" else "",
                    ) { scope ->
                        MangaChapters(scope, p, savedHere.filter { it.done }.map { it.volId }.toSet(), viewModel::openVolume)
                    },
                )
            }
            if (seriesBooks.isNotEmpty()) {
                add(TitleTab("In this series", note = t.series) { scope -> BookTiles(scope, seriesBooks, onTile) })
            }
            if (p.moreBy.isNotEmpty()) {
                add(
                    TitleTab(
                        if (t.author.isNotBlank()) "More by ${t.author}" else "More by this author",
                    ) { scope -> BookTiles(scope, p.moreBy, onTile) },
                )
            }
            if (p.moreLike.isNotEmpty()) {
                add(TitleTab("More like this") { scope -> BookTiles(scope, p.moreLike, onTile) })
            }
        }
    val info =
        buildList {
            add(
                if (t.isAudio) {
                    "Audiobook"
                } else if (t.isManga) {
                    "Manga"
                } else {
                    "Book"
                },
            )
            if (t.author.isNotBlank()) add(t.author)
            t.year?.let { add("$it") }
            if (t.isManga && p.pubStatus.isNotBlank()) add(p.pubStatus)
            if (t.isManga && t.line.isNotBlank()) add(t.line)
            if (t.isAudio && p.seconds > 0) add(hoursMinutes(p.seconds))
            if (t.series.isNotBlank()) add(t.series + (t.seriesIndex?.let { " #" + it.toString().removeSuffix(".0") } ?: ""))
        }.joinToString("  ·  ")
    if (openPage) {
        OpenBookPage(
            p = p,
            buttons = buttons,
            saved = savedHere.filter { it.done }.map { it.volId }.toSet(),
            viewModel = viewModel,
            modifier = modifier,
        )
    } else {
        TitlePage(
            title = t.name,
            accent = BenflixColors.Books,
            picture = TitlePicture.Cover(t.cover, if (t.isAudio) 1f else BOOK_RATIO, BenflixColors.Books),
            info = info,
            buttons = buttons,
            tabs = tabs,
            // "Listening is at the same spot, chapter 14" under the buttons
            statusLine = p.placeLine.takeIf { it.isNotBlank() },
            rows = true,
            scores = scores,
            modifier = modifier,
        )
    }
    if (showStory) {
        WholeStory(p, onDismiss = { showStory = false })
    }
    val kindleAsk by viewModel.kindleAsk.collectAsState()
    kindleAsk?.let { address ->
        StringInputDialog(
            input =
                StringInput(
                    title = "Your Kindle's email address (ends in @kindle.com)",
                    value = address,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                    onSubmit = {},
                ),
            onSave = { typed -> viewModel.saveKindleAddress(p, typed) },
            onDismissRequest = { viewModel.kindleAsk.value = null },
        )
    }
    if (showMore) {
        TitleMorePanel(
            title = t.name,
            onDismiss = { showMore = false },
            items =
                buildList {
                    if (t.isManga) {
                        val word = if (p.unit == "ch") "chapter" else "volume"
                        add(TitleMoreItem("Mark every $word read", BenflixIcon.CHECK, { viewModel.mark(t.id, true, false) }))
                        add(TitleMoreItem("Mark every $word not read", BenflixIcon.CLOSE, { viewModel.mark(t.id, false, false) }))
                        // Phones (Ben 2026-11-21): save chapters for reading with no internet
                        if (!isTv) {
                            add(TitleMoreItem("Download the next 20 ${word}s", BenflixIcon.DOWNLOAD, { viewModel.saveForOffline(p, 20) }))
                            add(TitleMoreItem("Download every $word", BenflixIcon.DOWNLOAD, { viewModel.saveForOffline(p, null) }))
                            if (savedHere.isNotEmpty()) {
                                add(
                                    TitleMoreItem("Remove downloads from this phone (${savedHere.size})", BenflixIcon.TRASH, {
                                        viewModel.deleteOffline(p)
                                    }),
                                )
                            }
                        }
                    } else {
                        add(
                            TitleMoreItem(if (t.status == "done") "Mark not finished" else "Mark finished", BenflixIcon.CHECK, {
                                viewModel.mark(t.id, t.status != "done", false)
                            }),
                        )
                        // Batch list 3 J1: phones keep audiobooks and EPUB ebooks for no internet
                        if (!isTv && viewModel.booksOffline.canSave(p)) {
                            if (bookSaved == null || bookSaved.failed) {
                                add(TitleMoreItem("Save on this phone", BenflixIcon.DOWNLOAD, { viewModel.saveBookOnPhone(p) }))
                            } else {
                                add(
                                    TitleMoreItem(
                                        if (bookSaved.done) "Remove from this phone" else "Stop saving on this phone",
                                        BenflixIcon.TRASH,
                                        { viewModel.removeBookFromPhone(p) },
                                    ),
                                )
                            }
                        }
                    }
                    if (openPage && p.desc.isNotBlank()) {
                        add(TitleMoreItem("The whole story on the back", BenflixIcon.BOOK, { showStory = true }))
                    }
                    if (isTv && !openPage && t.kind == "book" && t.readable) {
                        add(TitleMoreItem("Send to my phone", BenflixIcon.PHONE, { viewModel.sendToPhone(p) }))
                    }
                    // Send to Kindle (Ben 2026-11-21): EPUB only, Tower checks the file again before it sends
                    if (t.kind == "book" && p.file == ".epub") {
                        add(TitleMoreItem("Send to Kindle", BenflixIcon.PHONE, { viewModel.sendToKindle(p) }))
                        add(TitleMoreItem("Change Kindle address", BenflixIcon.PHONE, { viewModel.sendToKindle(p, changeAddress = true) }))
                    }
                    if (p.canPickCover) add(TitleMoreItem("Change cover", BenflixIcon.IMAGE, { viewModel.loadCovers(p) }, youOnly = true))
                },
        )
    }
}

/**
 * Every chapter of a manga in reading order: one row to slide along on TV and wide screens, three rows on phones.
 * A tick on the ones you've read, the one you're on lit, NEW on ones that arrived since you last looked, and a
 * small arrow on ones saved on this phone. The row opens on the chapter you're on.
 */
@Composable
internal fun MangaChapters(
    scope: TitleTabScope,
    p: BookPage,
    saved: Set<String>,
    onOpen: (BookVolume) -> Unit,
) {
    val vols = p.volumes
    val at = remember(p) { vols.indexOfFirst { it.id == p.next }.coerceAtLeast(0) }
    // Long lists show just the number ("12"), short ones the whole name and the chapter's own name
    val many = vols.size > 40
    val chip: @Composable (BookVolume) -> Unit = { v ->
        ChapterChip(
            label = if (many) v.short else listOf(v.name, v.title).filter { it.isNotBlank() }.joinToString(" · "),
            done = v.done,
            current = v.id == p.next,
            isNew = v.isNew,
            saved = v.id in saved,
            onClick = { onOpen(v) },
        )
    }
    if (scope.wide) {
        val state = rememberLazyListState(initialFirstVisibleItemIndex = (at - 2).coerceAtLeast(0))
        LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = scope.side, vertical = 4.dp),
        ) {
            items(vols, key = { it.id }) { v -> chip(v) }
        }
    } else {
        val state = rememberLazyGridState(initialFirstVisibleItemIndex = (at - 3).coerceAtLeast(0))
        LazyHorizontalGrid(
            rows = GridCells.Fixed(3),
            state = state,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = scope.side),
            modifier = Modifier.fillMaxWidth().height(148.dp),
        ) {
            items(vols, key = { it.id }) { v -> chip(v) }
        }
    }
}

/** One chapter: its number or name, a tick when read, lit when it's the one you're on */
@Composable
private fun ChapterChip(
    label: String,
    done: Boolean,
    current: Boolean,
    isNew: Boolean,
    saved: Boolean,
    onClick: () -> Unit,
) {
    if (GlowfinTheme.calm) {
        CalmChapterTile(label, done, current, isNew, saved, onClick)
        return
    }
    val shape = BenflixShapes.Pill
    val ink =
        when {
            current -> BenflixColors.OnBooks
            done -> BenflixColors.Muted
            else -> BenflixColors.Text
        }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = if (current) BenflixColors.Books else BenflixColors.Raised,
                contentColor = ink,
                focusedContainerColor = if (current) BenflixColors.Books else BenflixColors.FocusRow,
                focusedContentColor = if (current) BenflixColors.OnBooks else BenflixColors.Text,
            ),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.5.dp, BenflixColors.Focus), shape = shape)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp).widthIn(min = 22.dp, max = 260.dp),
        ) {
            Text(
                text = label,
                fontSize = BenflixType.small,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isNew && !done) {
                Text(
                    "NEW",
                    fontSize = BenflixType.tag,
                    fontWeight = FontWeight.Medium,
                    color = if (current) ink else BenflixColors.Books,
                )
            }
            if (saved) BenflixIconImage(BenflixIcon.DOWNLOAD, color = ink, size = 13.dp)
            if (done) BenflixIconImage(BenflixIcon.CHECK, color = if (current) ink else BenflixColors.Books, size = 13.dp)
        }
    }
}

/**
 * Calm U9 (Ben 2026-12-02): a chapter is a simple dark tile: a grey tick on read ones, the one you're on aqua, new
 * ones a small aqua dot instead of a NEW tag. The remote turns any tile white.
 */
@Composable
private fun CalmChapterTile(
    label: String,
    done: Boolean,
    current: Boolean,
    isNew: Boolean,
    saved: Boolean,
    onClick: () -> Unit,
) {
    val shape = BenflixShapes.Small
    var lit by remember { mutableStateOf(false) }
    val rest = if (current) pickedAtRest(shape) else plainAtRest()
    val ink =
        when {
            lit -> BenflixColors.OnFocusFill
            done && !current -> BenflixColors.Muted
            else -> rest.words
        }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = rest.surfaceColors(),
        border = rest.surfaceBorder(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.onFocusChanged { lit = it.isFocused },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp).widthIn(min = 22.dp, max = 260.dp),
        ) {
            if (isNew && !done) {
                Box(Modifier.size(7.dp).background(Glowfin.Mark, CircleShape))
            }
            Text(
                text = label,
                color = ink,
                fontSize = BenflixType.small,
                fontWeight = if (current || lit) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (saved) BenflixIconImage(BenflixIcon.DOWNLOAD, color = ink, size = 13.dp)
            if (done) BenflixIconImage(BenflixIcon.CHECK, color = ink, size = 13.dp)
        }
    }
}

/** Book covers inside a tab: one row on TV, 3 across on phones */
@Composable
private fun BookTiles(
    scope: TitleTabScope,
    tiles: List<BookTile>,
    onClick: (BookTile) -> Unit,
    onLongClick: ((BookTile) -> Unit)? = null,
) {
    if (scope.wide) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = scope.side)) {
            items(tiles, key = { it.id }) { t ->
                BookCard(t, 110.dp, onClick = { onClick(t) }, onLongClick = onLongClick?.let { { it(t) } })
            }
        }
    } else {
        TitleGrid(scope, tiles.size) { i, w ->
            val t = tiles[i]
            BookCard(t, w, onClick = { onClick(t) }, onLongClick = onLongClick?.let { { it(t) } })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowOf(
    labels: List<String>,
    onPick: (Int) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            BookChip(label, false, onClick = { onPick(i) })
        }
    }
}

/** Ben's cover picker: pick a cover, then "Just this book" or "Every book in this series" */
@Composable
private fun CoverDialog(
    page: BookPage,
    choices: List<CoverChoice>,
    onDismiss: () -> Unit,
    onPick: (CoverChoice, Boolean) -> Unit,
    onReset: () -> Unit,
) {
    var picked by remember { mutableStateOf<CoverChoice?>(null) }
    BasicDialog(onDismissRequest = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.widthIn(max = 760.dp).padding(22.dp)) {
            Text("Pick a cover", fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold, color = BenflixColors.Text)
            val chosen = picked
            if (chosen == null) {
                if (choices.isEmpty()) {
                    Text("Looking for covers…", color = BenflixColors.Muted, fontSize = BenflixType.body)
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(choices, key = { it.url }) { c ->
                        BookCard(
                            tile =
                                page.tile.copy(
                                    id = c.url,
                                    name = c.label,
                                    cover = c.thumb,
                                    line = c.edition,
                                    status = "not",
                                    isNew = false,
                                    newCount = 0,
                                ),
                            width = 110.dp,
                            onClick = { picked = c },
                            nameUnder = true,
                        )
                    }
                }
                MusicButton("Use the first cover again", BenflixIcon.REFRESH, onClick = onReset)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    BookCoverImage(chosen.thumb, chosen.label, Modifier.width(110.dp).aspectRatio(BOOK_RATIO))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MusicButton("Just this book", null, primary = true, onClick = { onPick(chosen, false) })
                        if (page.tile.series.isNotBlank()) {
                            MusicButton("Every book in this series", null, onClick = { onPick(chosen, true) })
                        }
                        MusicButton("Pick another", null, onClick = { picked = null })
                    }
                }
            }
            MusicButton("Cancel", null, onClick = onDismiss)
        }
    }
}

private const val MAX_CHAPTERS_SHOWN = 60
