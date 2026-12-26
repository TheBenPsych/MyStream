package com.github.damontecres.wholphin.ui.books

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.BookTile
import com.github.damontecres.wholphin.services.PhoneBook
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.music.MusicRowName
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.util.items

/** The kinds of file the phone's file picker offers */
private val BOOK_TYPES = arrayOf("application/epub+zip", "application/pdf")

/**
 * Books on this phone (Ben 2026-12-09), phones and tablets only: an "On this phone" row of EPUBs and PDFs opened from
 * the phone, then the "Open a book from this phone" button. Tap a cover to read; press and hold it to take it off the
 * phone (a second tap on "Remove" makes sure).
 */
@Composable
fun PhoneBooksSection(
    viewModel: BooksViewModel,
    edge: Dp,
    cardWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val list by viewModel.phoneBooks.items.collectAsState()
    var removing by remember { mutableStateOf<String?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (list.isNotEmpty()) {
            MusicRowName("On this phone", Modifier.padding(start = edge))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(horizontal = edge),
            ) {
                items(list, key = { it.id }) { b ->
                    BookCard(
                        phoneTile(viewModel, b),
                        cardWidth,
                        onClick = { viewModel.openPhoneBook(b) },
                        onLongClick = { removing = b.id },
                    )
                }
            }
            val gone = removing?.let { id -> list.firstOrNull { it.id == id } }
            if (gone != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = edge)) {
                    MusicButton("Remove ${gone.name} from this phone", BenflixIcon.TRASH, onClick = {
                        viewModel.phoneBooks.delete(gone.id)
                        removing = null
                    })
                    MusicButton("Keep it", null, onClick = { removing = null })
                }
            } else {
                Text(
                    "Kept on this phone, works with no internet. Press and hold a cover to remove it.",
                    color = BenflixColors.Muted,
                    fontSize = BenflixType.small,
                    modifier = Modifier.padding(horizontal = edge),
                )
            }
        }
        PhoneOpenButton(viewModel, Modifier.padding(start = edge))
    }
}

/** "Open a book from this phone": the phone's own file picker, EPUB and PDF only */
@Composable
fun PhoneOpenButton(
    viewModel: BooksViewModel,
    modifier: Modifier = Modifier,
) {
    val pick =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) viewModel.importAndOpen(uri)
        }
    MusicButton(
        label = "Open a book from this phone",
        icon = BenflixIcon.PLUS,
        onClick = { runCatching { pick.launch(BOOK_TYPES) } },
        modifier = modifier,
    )
}

private fun phoneTile(
    viewModel: BooksViewModel,
    b: PhoneBook,
): BookTile {
    val cover =
        viewModel.phoneBooks
            .coverFile(b.id)
            .takeIf { it.isFile }
            ?.let { Uri.fromFile(it).toString() }
    return BookTile(
        id = b.id,
        kind = "book",
        name = b.name,
        author = b.author,
        series = "",
        seriesIndex = null,
        year = null,
        cover = cover,
        added = b.added,
        status =
            if (b.pct >= 0.99) {
                "done"
            } else if (b.pct > 0.005) {
                "reading"
            } else {
                "not"
            },
        progress = b.pct.toFloat(),
        line = if (b.isPdf) "PDF" else b.author,
        isNew = false,
        newCount = 0,
        want = false,
        linked = null,
        readable = true,
        genres = emptyList(),
        lastAt = b.added,
    )
}
