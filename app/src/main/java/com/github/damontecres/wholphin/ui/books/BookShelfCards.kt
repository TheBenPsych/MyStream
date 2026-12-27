package com.github.damontecres.wholphin.ui.books

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.services.BookGroup
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.ui.discover.litWhite
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.nav.returnHere
import com.github.damontecres.wholphin.ui.search.CoverWord
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.util.Surface

/*
 * The two wide cards of Books: a book you are in, with the chapter and the time left, and a series with all its covers.
 */

/** On a TV OK goes straight into the book and hold OK to its other way; a phone has a button for each */
@Composable
internal fun ReadingCard(
    tile: BookTile,
    size: ShelfSize,
    spots: BookSpots,
    row: String,
    viewModel: BooksViewModel,
) {
    if (size.isTv) {
        Surface(
            onClick = { viewModel.openNow(tile) },
            onLongClick = { viewModel.openOtherWay(tile) },
            shape = ClickableSurfaceDefaults.shape(BenflixShapes.Panel),
            colors = litWhite(),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier =
                Modifier
                    .returnHere("book-" + tile.id)
                    .then(spots.of(row, tile.id))
                    .size(READING_WIDE, size.tall)
                    .onFocusChanged { if (it.isFocused) spots.onLit(bookTop(tile, open = true)) },
        ) {
            ReadingWords(tile, size.tall - PAD * 2, Modifier.padding(PAD).fillMaxSize())
        }
        return
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier
                .width(READING_PHONE)
                .clip(BenflixShapes.Panel)
                .background(BenflixColors.Raised)
                .padding(PAD),
    ) {
        Surface(
            onClick = { viewModel.opener.openPage(tile) },
            shape = ClickableSurfaceDefaults.shape(BenflixShapes.Small),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = BenflixColors.Raised,
                    contentColor = BenflixColors.Text,
                    focusedContainerColor = BenflixColors.Raised,
                    focusedContentColor = BenflixColors.Text,
                    pressedContainerColor = BenflixColors.Raised,
                    pressedContentColor = BenflixColors.Text,
                ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        ) {
            ReadingWords(tile, PHONE_CARD_COVER, Modifier.fillMaxWidth().height(PHONE_CARD_COVER))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MusicButton(
                label = if (tile.isAudio) "Listen" else "Read",
                icon = null,
                onClick = { viewModel.openNow(tile) },
                primary = true,
                modifier = Modifier.weight(1f),
            )
            if (tile.linked != null) {
                MusicButton(
                    label = if (tile.isAudio) "Read" else "Listen",
                    icon = null,
                    onClick = { viewModel.openOtherWay(tile) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ReadingWords(
    tile: BookTile,
    coverTall: Dp,
    modifier: Modifier,
) {
    val ink = LocalContentColor.current
    val lit = ink == Glowfin.Ink
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = modifier) {
        // (an audiobook's cover is square, so it is as wide as it can be next to the words)
        val cover =
            if (tile.isAudio) {
                Modifier
                    .width(
                        coverTall * SQUARE_SHARE,
                    ).aspectRatio(1f)
            } else {
                Modifier.height(coverTall).aspectRatio(BOOK_RATIO)
            }
        BookCoverImage(tile.cover, tile.name, cover)
        Column(Modifier.weight(1f)) {
            Text(
                text = tile.name,
                fontSize = BenflixType.lead,
                lineHeight = BenflixType.lead * NAME_LINE,
                fontWeight = BenflixWeight.Press,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val where = tile.where.ifBlank { if (tile.isAudio) "Listening" else tile.line }
            listOf(where, tile.left).filter { it.isNotBlank() }.forEachIndexed { i, words ->
                Text(
                    text = words,
                    color = ink.copy(alpha = QUIET),
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = if (i == 0) 5.dp else 0.dp),
                )
            }
            if (tile.progress > 0f) {
                Box(
                    Modifier
                        .padding(top = 9.dp)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(BenflixShapes.Round)
                        .background(ink.copy(alpha = TRACK)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(tile.progress.coerceIn(LEAST_BAR, 1f))
                            .fillMaxHeight()
                            .background(if (lit) lerp(Glowfin.Aqua, Glowfin.Ink, DARKER) else Glowfin.Aqua),
                    )
                }
            }
        }
    }
}

/** A series: its covers in order (the ones that aren't here see-through, with Ask), its name and how many you read */
@Composable
internal fun SeriesCard(
    group: BookGroup,
    size: ShelfSize,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val all = group.order.ifEmpty { group.titles }
    // (a long series shows the part you are in)
    val from =
        if (all.size <=
            MOST_COVERS
        ) {
            0
        } else {
            (all.indexOfFirst { it.id == group.nextBook()?.id } - 1).coerceIn(0, all.size - MOST_COVERS)
        }
    val shown = all.drop(from).take(MOST_COVERS)
    val tall = size.tall - SERIES_WORDS
    val each = tall * BOOK_RATIO
    val covers = each * shown.size + COVER_GAP * (shown.size - 1)
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Panel),
        colors = litWhite(),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.width(maxOf(covers, LEAST_SERIES) + PAD * 2),
    ) {
        Column(Modifier.padding(PAD)) {
            Row(horizontalArrangement = Arrangement.spacedBy(COVER_GAP)) {
                shown.forEach { book ->
                    Box(Modifier.size(each, tall)) {
                        AsyncImage(
                            model = book.cover,
                            contentDescription = book.name,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .fillMaxSize()
                                    .clip(BenflixShapes.Small)
                                    .background(BenflixColors.PanelHigh)
                                    .alpha(if (book.notHere) FADED else 1f),
                        )
                        if (book.ask) bookWord(book)?.let { CoverWord(it, Modifier.align(Alignment.BottomStart).padding(4.dp)) }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text(
                    text = group.name,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (group.started) "${group.read} of ${all.size} read" else "${all.size} books",
                    fontSize = BenflixType.small,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}

private const val NAME_LINE = 1.2f
private const val QUIET = .72f
private const val TRACK = .22f
private const val LEAST_BAR = .03f
private const val DARKER = .35f
private const val FADED = .35f
private const val MOST_COVERS = 6

/** A square cover against the height of the others, so the words beside it keep their room */
private const val SQUARE_SHARE = .84f

private val READING_WIDE = 276.dp
private val READING_PHONE = 262.dp
private val PHONE_CARD_COVER = 108.dp
private val PAD = 11.dp
private val COVER_GAP = 7.dp
private val SERIES_WORDS = 52.dp
private val LEAST_SERIES = 232.dp
