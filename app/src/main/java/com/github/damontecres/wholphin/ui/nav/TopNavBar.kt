package com.github.damontecres.wholphin.ui.nav

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

/**
 * One entry in the [TopNavBar]
 */
data class TopNavTab(
    val title: String,
    val selected: Boolean,
    val onClick: () -> Unit,
    /** The Jellyfin library behind this tab, if it is one */
    val libraryId: UUID? = null,
    /** Browse card picture and how many titles the library has */
    val imageUrl: String? = null,
    val count: Int? = null,
    /** More menu: the short grey line under the name, and its icon */
    val hint: String? = null,
    val glyph: String? = null,
    /** More menu: My Benflix, shown with your profile picture */
    val isProfile: Boolean = false,
    /** Benflix: a small red number, like requests waiting for Ben */
    val badge: Int? = null,
)

/** Height of the top line of the bar (logo and buttons) */
val TopNavBarHeight = 44.dp

/**
 * On door pages (TV) the picture goes up behind the top bar; this is how tall the bar is there, so the
 * page can start its words and rows below it. 0 everywhere else.
 */
val LocalTopBarOverlap = staticCompositionLocalOf { 0.dp }

/**
 * Where Down from the top bar goes on pages drawn under it. Compose's own guess sometimes finds nothing below
 * the bar's buttons (Ben: stuck in the top bar on a Daily mix), so a page can name its first button here.
 */
class TopBarDown {
    var target: androidx.compose.ui.focus.FocusRequester? = null
}

val LocalTopBarDown = staticCompositionLocalOf { TopBarDown() }

/** A page's way to say "Down from the top bar lands here" (while it's on screen) */
@androidx.compose.runtime.Composable
fun RegisterTopBarDown(target: androidx.compose.ui.focus.FocusRequester) {
    val holder = LocalTopBarDown.current
    androidx.compose.runtime.DisposableEffect(holder, target) {
        holder.target = target
        onDispose { if (holder.target === target) holder.target = null }
    }
}

/** Door pages (and Home's carousel) draw their picture up behind the page header (TV) */
fun Destination.underTopBar(): Boolean =
    this is Destination.Home ||
        this is Destination.MoviesDoor ||
        this is Destination.ShowsDoor ||
        this is Destination.AnimeDoor ||
        this is Destination.MusicDoor ||
        // The playing song is the last of Music's words, in the same line (Ben 2026-12-27)
        this is Destination.NowPlaying ||
        // Ben 2026-11-23 (TV photos): Games and Books work out their rows from the whole screen's height like
        // Music, but sat under the header instead of behind it, so their tabs sat below the clock and their rows
        // ran off the bottom of the screen
        this is Destination.Games ||
        this is Destination.BooksDoor ||
        // Light Trails (Live TV): the words sit in the header row like everywhere else, so the guide gets their line
        this is Destination.Channels ||
        // Glowfin new look (Requests): the tabs sit in the header row and the art goes up behind them
        this is Destination.Requests ||
        // Glowfin new look (Search): the box sits in the header row and the result's art goes up behind it
        this is Destination.Search ||
        // Server redesign (Ben 2026-11-28): the Server page's tabs sit in the header row, like Movies and Requests
        this is Destination.ServerStatus ||
        // Ben 2026-11-23: movie, show and episode pages too. The art fills the screen up behind the clock, with no
        // bar of its own, and the title and scores sit up in the corners
        isRowsTitlePage() ||
        // The open page of a book stands on the lines at Home's height (Ben 2026-12-27); Kids keep the plain page
        (this is Destination.BookTitle && !com.github.damontecres.wholphin.services.KidsMode.isActive) ||
        isMusicHero()

/** The details pages drawn by WideRowsTitlePage (movies, shows and episodes) */
fun Destination.isRowsTitlePage(): Boolean =
    (
        this is Destination.MediaItem &&
            (type == BaseItemKind.MOVIE || type == BaseItemKind.SERIES || type == BaseItemKind.EPISODE)
    ) ||
        this is Destination.SeriesOverview

/** Album, artist and playlist pages: the cover sits top right, up behind the bar (like a movie page) */
fun Destination.isMusicHero(): Boolean =
    (
        this is Destination.MediaItem &&
            (type == BaseItemKind.MUSIC_ALBUM || type == BaseItemKind.MUSIC_ARTIST || type == BaseItemKind.PLAYLIST)
    ) ||
        (this is Destination.MusicList && (kind == "liked" || kind == "mix" || kind == "songs"))

/**
 * The Benflix logo (redesign): four soft door-colour squares and "Benflix". Kids show a
 * badge next to it in the top bar instead (Redesign 2, section 11), so the logo itself stays the same for everyone.
 */
@Composable
fun BenflixLogo(
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 26.dp,
    markModifier: Modifier = Modifier,
) {
    com.github.damontecres.wholphin.ui.components.BenflixWordLogo(
        height = height,
        extra = null,
        markModifier = markModifier,
        modifier = modifier,
    )
}

/** Home and the door pages (Movies, Shows, Music, Books): where holding Play/Pause starts music */
fun Destination.isDoorPage(): Boolean =
    this is Destination.Home ||
        this is Destination.MoviesDoor ||
        this is Destination.ShowsDoor ||
        this is Destination.AnimeDoor ||
        this is Destination.MusicDoor ||
        this is Destination.BooksDoor
