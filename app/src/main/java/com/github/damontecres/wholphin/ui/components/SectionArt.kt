package com.github.damontecres.wholphin.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R

/**
 * Light Trails (Ben approved 2026-12-23): one finished picture for every section, in Glowfin's own look (dark ink-blue
 * things with the logo's five streaks doing that section's job). They are plain pictures, never drawn or blurred live,
 * and their edges are see-through, so they melt into any theme's background. Each one is 4 wide by 3 tall.
 *
 * Rule: words never sit on or touch a picture, and they are never shown on a page full of covers.
 * The browser version shows the same files (server/web/img/light).
 */
enum class SectionArt(
    @param:DrawableRes val picture: Int,
) {
    SEARCH(R.drawable.light_search),
    HOME(R.drawable.light_home),
    MOVIES(R.drawable.light_movies),
    SHOWS(R.drawable.light_shows),
    ANIME(R.drawable.light_anime),
    LIVE(R.drawable.light_live),
    MUSIC(R.drawable.light_music),
    GAMES(R.drawable.light_games),
    BOOKS(R.drawable.light_books),
    MANGA(R.drawable.light_manga),
    REQUESTS(R.drawable.light_requests),
    MINE(R.drawable.light_mine),
    SETTINGS(R.drawable.light_settings),
    SERVER(R.drawable.light_server),
    HELP(R.drawable.light_help),
    UPDATE(R.drawable.light_update),
    SWITCH(R.drawable.light_switch),
    PARTY(R.drawable.light_party),

    /** Tower is off */
    OFF(R.drawable.light_off),
}

/** How big a section picture is read on a TV short of memory */
private const val SMALL_WIDTH = 720
private const val SMALL_HEIGHT = 540

/** Loaded off the drawing thread and only as big as it is shown, so an old TV never stops for it */
@Composable
fun SectionPicture(
    art: SectionArt,
    modifier: Modifier = Modifier,
) {
    AsyncImage(
        model = rememberBigPicture(art.picture, SMALL_WIDTH, SMALL_HEIGHT),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}
