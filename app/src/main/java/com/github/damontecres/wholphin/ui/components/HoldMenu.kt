package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import org.jellyfin.sdk.model.api.BaseItemKind

/** Which part of the hold menu a line is in */
enum class HoldPlace { EVERYDAY, MORE, ONLY_YOU }

/**
 * Every line of a title's or a song's hold menu, in the order they show (Easier to use e1, Ben 2026-12-26). Holding OK (or a
 * finger) used to open a dozen lines with everyday things in between repair tools. Now the everyday lines come
 * first, the rest is behind More, and the main profile's repair tools sit under "Only you" there.
 */
enum class HoldLine(
    val place: HoldPlace,
) {
    PLAY(HoldPlace.EVERYDAY),
    RESTART(HoldPlace.EVERYDAY),
    SHUFFLE(HoldPlace.EVERYDAY),
    SHOW(HoldPlace.EVERYDAY),
    AUDIO(HoldPlace.EVERYDAY),
    SUBTITLES(HoldPlace.EVERYDAY),
    VERSION(HoldPlace.EVERYDAY),
    QUEUE(HoldPlace.EVERYDAY),
    MY_LIST(HoldPlace.EVERYDAY),
    WATCHED(HoldPlace.EVERYDAY),
    OUT_OF_KEEP_WATCHING(HoldPlace.EVERYDAY),
    OUT_OF_UP_NEXT(HoldPlace.EVERYDAY),
    OUT_OF_PLAYLIST(HoldPlace.EVERYDAY),

    // A song's own lines (Easier to use 12, Ben 2026-12-26)
    SONG_NEXT(HoldPlace.EVERYDAY),
    SONG_UP_NEXT(HoldPlace.EVERYDAY),
    SONG_PLAYLIST(HoldPlace.EVERYDAY),
    SONG_LIKE(HoldPlace.EVERYDAY),
    SONG_RADIO(HoldPlace.EVERYDAY),
    SONG_ARTIST(HoldPlace.EVERYDAY),
    SONG_OUT_OF_PLAYLIST(HoldPlace.EVERYDAY),
    SONG_NOT_HERE(HoldPlace.EVERYDAY),

    SONG_ON_PHONE(HoldPlace.MORE),
    SONG_DISLIKE(HoldPlace.MORE),
    SONG_NO_ARTIST(HoldPlace.MORE),
    SONG_DISCOVERY(HoldPlace.MORE),
    SONG_LIKE_THIS(HoldPlace.MORE),
    SONG_QUEUE(HoldPlace.MORE),
    SONG_ALBUM(HoldPlace.MORE),

    SONG_INFO(HoldPlace.ONLY_YOU),
    SONG_FIND_AGAIN(HoldPlace.ONLY_YOU),
    SONG_DELETE(HoldPlace.ONLY_YOU),

    OPEN(HoldPlace.MORE),
    ALBUM(HoldPlace.MORE),
    ARTIST(HoldPlace.MORE),
    WATCHED_UP_TO(HoldPlace.MORE),
    PLAYLIST(HoldPlace.MORE),
    PLAY_WITH(HoldPlace.MORE),
    CLEAR_TRACKS(HoldPlace.MORE),
    ABOUT_FILE(HoldPlace.MORE),
    REPORT(HoldPlace.MORE),
    DELETE(HoldPlace.MORE),

    PICTURE(HoldPlace.ONLY_YOU),
    WIDE_PICTURE(HoldPlace.ONLY_YOU),
    REFRESH(HoldPlace.ONLY_YOU),
    FIX_DETAILS(HoldPlace.ONLY_YOU),
    FIX_MATCH(HoldPlace.ONLY_YOU),
    KIDS(HoldPlace.ONLY_YOU),
    FILE_DETAILS(HoldPlace.ONLY_YOU),
    SEND_LOG(HoldPlace.ONLY_YOU),
}

class HoldMenu(
    lines: List<Pair<HoldLine, DialogItem>>,
) {
    private val sorted = lines.sortedBy { it.first.ordinal }

    private fun at(place: HoldPlace) = sorted.filter { it.first.place == place }.map { it.second }

    private fun onlyYou(): List<DialogItemEntry> = at(HoldPlace.ONLY_YOU).let { if (it.isEmpty()) it else listOf(heading("Only you")) + it }

    /** What holding OK opens: the everyday lines, then More */
    fun short(onMore: () -> Unit): List<DialogItemEntry> {
        val more = at(HoldPlace.MORE) + at(HoldPlace.ONLY_YOU)
        return at(HoldPlace.EVERYDAY) +
            if (more.isEmpty()) emptyList() else listOf(DialogItem("More", BenflixIcon.MORE.vector, onClick = onMore))
    }

    /** Behind More. A line that closes the menu closes both ([closeAll]). */
    fun rest(closeAll: () -> Unit): List<DialogItemEntry> =
        (at(HoldPlace.MORE) + onlyYou()).map { entry ->
            if (entry is DialogItem && entry.dismissOnClick) {
                entry.copy(
                    dismissOnClick = false,
                    onClick = {
                        closeAll()
                        entry.onClick()
                    },
                )
            } else {
                entry
            }
        }

    /** Everything in one list */
    fun whole(): List<DialogItemEntry> = at(HoldPlace.EVERYDAY) + at(HoldPlace.MORE) + onlyYou()
}

internal class HoldMenuBuilder {
    private val lines = mutableListOf<Pair<HoldLine, DialogItem>>()

    fun line(
        line: HoldLine,
        item: DialogItem,
    ) {
        lines += line to item
    }

    fun build() = HoldMenu(lines)
}

internal fun holdMenu(fill: HoldMenuBuilder.() -> Unit): HoldMenu = HoldMenuBuilder().apply(fill).build()

/** A small grey name over a group of lines; the remote passes over it */
private fun heading(text: String) =
    DialogItem(
        headlineContent = {
            Text(
                text = text,
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                modifier = Modifier.padding(top = 4.dp),
            )
        },
        onClick = {},
        enabled = false,
    )

/** What you like rather than plan to watch keeps the heart: songs, albums and artists */
internal val HEART_TYPES =
    setOf(BaseItemKind.AUDIO, BaseItemKind.MUSIC_ALBUM, BaseItemKind.MUSIC_ARTIST, BaseItemKind.PERSON)

/** The My List line's words, or null for [HEART_TYPES] (Easier to use e2: one name for My List everywhere) */
internal fun myListWords(
    type: BaseItemKind,
    onList: Boolean,
): Int? =
    when {
        type in HEART_TYPES -> null
        onList -> R.string.my_list_remove
        else -> R.string.my_list_add
    }
