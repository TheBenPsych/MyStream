package com.github.damontecres.wholphin.ui.nav

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.NowPlayingStatus
import com.github.damontecres.wholphin.ui.books.AudiobookViewModel
import com.github.damontecres.wholphin.ui.books.BookCoverImage
import com.github.damontecres.wholphin.ui.components.BenflixMark
import com.github.damontecres.wholphin.ui.components.GlowfinIcon
import com.github.damontecres.wholphin.ui.components.GlowfinIconImage
import com.github.damontecres.wholphin.ui.components.SectionArt
import com.github.damontecres.wholphin.ui.components.SectionPicture
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.music.CoverImage
import com.github.damontecres.wholphin.ui.music.MusicPillViewModel
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.GlassPieces
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.HomeLight
import com.github.damontecres.wholphin.ui.theme.fadingSurfaceColors
import com.github.damontecres.wholphin.ui.theme.lightAmount
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.Surface
import kotlinx.coroutines.delay

/**
 * How wide the Light Trails menu is with its names showing: room for its longest one, "Requests", also in the heavier
 * letters of the lit line (Ben 2026-12-24: it said "Reques..."), and more when the TV itself is set to bigger words
 */
val lightMenuWidth: Dp
    @Composable get() = BESIDE_NAME + NAME_ROOM * LocalDensity.current.fontScale.coerceAtLeast(1f)

/** And with its icons only. Every page starts right of this, or of [lightMenuWidth] when the names always show. */
val LightMenuIconsWidth: Dp = 60.dp

/** One place in the menu */
private class MenuSpot(
    val key: String,
    val label: String,
    val icon: GlowfinIcon?,
    val onPick: () -> Unit,
    /** The page you're on (or the one it was opened from) */
    val on: Boolean = false,
    /** Its section picture and the short fact shown with it; none for a place that opens a player */
    val art: SectionArt? = null,
    val fact: String = "",
    val count: Int = 0,
    /** Something other than an icon at the start of the line: your picture, or the cover of the song */
    val lead: (@Composable () -> Unit)? = null,
)

/**
 * Light Trails (Ben approved 2026-12-23, part 1): the side menu for everyone but Kids. A slim column of icons (Ben
 * 2026-12-24: collapsed is the default on TV). Go into it and the names are there at once, over the page's edge:
 * nothing slides or fades, the icons stay where they are and the page never moves, so a weak TV has next to nothing
 * to draw. Settings > Look > Side menu names keeps the names showing all the time.
 *
 * Gray outline = a place, solid aqua with a bar at the screen's edge = the page you're on, white line = the remote.
 * Stop for a third of a second on another place and its section picture shows where the page is ([SectionDoor]); keep
 * moving and nothing happens.
 *
 * Left from the page goes to the place you're on, Up and Down go round, Right (or ☰ Menu) goes back to the page.
 * Back goes Home, and on Home it asks to close Glowfin. The hand-off to a newly picked page is the same one
 * [BenflixRail] has (Kids still uses that menu).
 */
@Composable
fun LightMenu(
    model: RailModel,
    contentFocus: FocusRequester,
    control: RailControl,
    modifier: Modifier = Modifier,
    facts: MenuFactsViewModel = hiltViewModel(),
) {
    val counts by facts.counts.collectAsState()
    var menuFocused by remember { mutableStateOf(false) }
    // On = the remote came here on purpose (Left, or ☰ Menu). A page that is still loading can leave the focus here for
    // a moment too; then nothing lights up and the focus is handed to the page as soon as it can take it.
    var opened by remember { mutableStateOf(false) }
    val quiet = menuFocused && !opened && !model.alwaysOpen
    val namesStay = model.alwaysOpen || model.namesAlways
    val open = opened && menuFocused
    val names = namesStay || open
    var handoffs by remember { mutableIntStateOf(0) }
    // Speed (Ben 2026-12-26): nothing on this level may read it while composing, or every step in the menu builds the
    // whole menu again (only the two lines that change are redrawn)
    val lit = remember { mutableStateOf<String?>(null) }
    val focus = remember { HashMap<String, FocusRequester>() }

    /** A place was picked: the menu goes quiet, and the new page takes the focus once it can */
    fun leaveFor(go: () -> Unit) {
        if (!model.alwaysOpen) {
            opened = false
            RailPick.at = SystemClock.uptimeMillis()
        }
        go()
        if (!model.alwaysOpen) handoffs++
    }

    val playing = playingSpot(model.destination)
    val spots =
        buildList {
            playing?.let { spot -> add(spot { go -> leaveFor(go) }) }
            addAll(placeSpots(model, counts) { go -> leaveFor(go) })
        }
    spots.forEach { spot -> if (spot.key !in focus) focus[spot.key] = FocusRequester() }
    val home = spots.firstOrNull { it.on } ?: spots.firstOrNull { it.key == HOME }

    fun goIn() {
        opened = true
        home?.let { focus[it.key] }?.tryRequestFocus()
    }

    SideEffect {
        // The page never slides for this menu
        control.fade = null
        control.menuOpen = opened
    }
    LaunchedEffect(opened) { if (opened) facts.load() }

    // ☰ Menu goes in and out; holding it opens your page. Only a press made since this menu was built counts (it is
    // built again after every video)
    val openSeen = remember { control.openRequests }
    val profileSeen = remember { control.profileRequests }
    LaunchedEffect(control.openRequests) {
        if (control.openRequests > openSeen) {
            if (opened && menuFocused) {
                opened = false
                contentFocus.tryRequestFocus()
            } else {
                goIn()
            }
        }
    }
    LaunchedEffect(control.profileRequests) {
        if (control.profileRequests > profileSeen) leaveFor(model.onMe)
    }
    val now by rememberUpdatedState(model)
    val pageFocus by rememberUpdatedState(contentFocus)
    if (menuFocused && opened && !model.alwaysOpen && !model.leaving) {
        BackHandler {
            when {
                // A page inside another one: back to it (its own Back then takes you out)
                !model.mainPage -> {
                    opened = false
                    contentFocus.tryRequestFocus()
                }

                model.destination is Destination.Home -> {
                    model.onLeave()
                }

                else -> {
                    leaveFor(model.onHome)
                }
            }
        }
    }
    LaunchedEffect(handoffs) {
        if (handoffs == 0) return@LaunchedEffect
        repeat(HANDOFF_TRIES) {
            delay(HANDOFF_STEP_MS)
            if (!menuFocused || opened) return@LaunchedEffect
            if (now.isTop()) pageFocus.tryRequestFocus()
        }
    }
    LaunchedEffect(model.destination) {
        if (now.alwaysOpen) return@LaunchedEffect
        if (SystemClock.uptimeMillis() - RailPick.at > PICK_FRESH_MS) return@LaunchedEffect
        repeat(HANDOFF_TRIES) {
            delay(HANDOFF_STEP_MS)
            if (control.contentFocused || opened) return@LaunchedEffect
            if (now.isTop()) pageFocus.tryRequestFocus()
        }
    }
    LaunchedEffect(menuFocused) {
        if (menuFocused || !opened) return@LaunchedEffect
        delay(BLINK_MS)
        if (!menuFocused) opened = false
    }

    Box(modifier.fillMaxSize()) {
        if (!model.alwaysOpen) {
            SectionDoor(
                spot = { if (open) spots.firstOrNull { it.key == lit.value } else null },
                modifier = Modifier.fillMaxSize().padding(start = lightMenuWidth),
            )
        }
        val glass = GlowfinTheme.glass
        BoxWithConstraints(
            Modifier
                .fillMaxHeight()
                .width(if (names) lightMenuWidth else LightMenuIconsWidth)
                .drawBehind {
                    if (names && !namesStay) drawOverPage()
                    if (glass) {
                        drawGlass()
                    } else if (!names || namesStay) {
                        drawGround(names)
                    }
                },
        ) {
            // Every place fits on a TV without scrolling, also while a song plays and an update is ready; a phone
            // turned sideways is shorter and scrolls
            val line =
                if (model.alwaysOpen) {
                    LINE
                } else {
                    ((maxHeight - LOGO_TOP - LOGO - LOGO_GAP - BOTTOM) / spots.size).coerceIn(LINE_LEAST, LINE)
                }
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .fillMaxWidth()
                    .padding(top = LOGO_TOP, bottom = BOTTOM)
                    .onFocusChanged {
                        val came = it.hasFocus && !menuFocused
                        menuFocused = it.hasFocus
                        if (!came || opened || model.alwaysOpen) return@onFocusChanged
                        if (SystemClock.uptimeMillis() - LastRemoteKey.leftAt < LEFT_FRESH_MS) goIn() else handoffs++
                    }.focusGroup()
                    .focusProperties {
                        onEnter = {
                            if (requestedFocusDirection == FocusDirection.Left && !model.alwaysOpen) goIn()
                        }
                        onExit = {
                            if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) {
                                cancelFocusChange()
                            }
                        }
                    }.onPreviewKeyEvent { event ->
                        if (model.alwaysOpen) return@onPreviewKeyEvent false
                        val down = event.type == KeyEventType.KeyDown
                        when {
                            event.key == Key.DirectionRight -> {
                                if (down) {
                                    opened = false
                                    contentFocus.tryRequestFocus()
                                }
                                true
                            }

                            quiet -> {
                                // Tucked away behind a page that is still loading: Left goes into the menu, the other
                                // buttons go to the page
                                if (down && event.key == Key.DirectionLeft) {
                                    goIn()
                                } else if (down) {
                                    contentFocus.tryRequestFocus()
                                }
                                event.key != Key.Back
                            }

                            event.key == Key.DirectionUp || event.key == Key.DirectionDown -> {
                                if (down) {
                                    val at = spots.indexOfFirst { it.key == lit.value }
                                    val to = at + if (event.key == Key.DirectionUp) -1 else 1
                                    // It goes round, but holding the button stops at the end instead of spinning
                                    val round = event.nativeKeyEvent.repeatCount == 0
                                    if (to in spots.indices || round) {
                                        focus[spots[(to + spots.size) % spots.size].key]?.tryRequestFocus()
                                    }
                                }
                                true
                            }

                            else -> {
                                false
                            }
                        }
                    },
            ) {
                Box(
                    Modifier
                        .padding(start = LOGO_START, bottom = LOGO_GAP)
                        .size(LOGO)
                        .focusProperties { canFocus = false }
                        .clickable(onClickLabel = "Home", onClick = model.onHome),
                ) { BenflixMark(size = LOGO) }
                spots.forEach { spot ->
                    // Your picture (and Update, when there is one) stand at the bottom
                    if (spot.key == (if (model.updateReady) UPDATE else ME)) Spacer(Modifier.weight(1f))
                    MenuLine(
                        spot = spot,
                        height = line,
                        names = names,
                        quiet = quiet,
                        onLit = { lit.value = spot.key },
                        modifier = Modifier.focusRequester(focus.getValue(spot.key)),
                    )
                }
            }
        }
    }
}

/** The places, top to bottom: Search, Home, Movies, Shows, Anime, Live TV, Music, Games, Books, Requests, Update, you */
private fun placeSpots(
    model: RailModel,
    counts: MenuCounts,
    go: (() -> Unit) -> Unit,
): List<MenuSpot> {
    val here = model.litAs
    val door = here.door()
    return buildList {
        if (model.showSearch) {
            add(
                MenuSpot(
                    key = SEARCH,
                    label = "Search",
                    icon = GlowfinIcon.SEARCH,
                    onPick = { go(model.onSearch) },
                    on = here is Destination.Search,
                    art = SectionArt.SEARCH,
                    fact = "Movies, shows, songs, books, games and channels",
                ),
            )
        }
        add(
            MenuSpot(
                key = HOME,
                label = "Home",
                icon = GlowfinIcon.HOME,
                onPick = { go(model.onHome) },
                on = here is Destination.Home,
                art = SectionArt.HOME,
                fact = "What you're watching and what's new",
            ),
        )
        MenuDoors.filter { it in model.doors || (it == BenflixDoor.ANIME && model.showAnime) }.forEach { place ->
            add(
                MenuSpot(
                    key = place.name,
                    label = place.title,
                    icon = place.glowIcon(),
                    onPick = { go { if (place == BenflixDoor.ANIME) model.onAnime() else model.onPlace(place, DOOR_HOME) } },
                    on = door == place,
                    art = place.sectionArt(),
                    fact = place.fact(counts),
                ),
            )
        }
        if (model.showRequests) {
            add(
                MenuSpot(
                    key = REQUESTS,
                    label = "Requests",
                    icon = GlowfinIcon.REQUESTS,
                    onPick = { go(model.onRequests) },
                    on = here is Destination.Requests,
                    art = SectionArt.REQUESTS,
                    fact = model.requestsNote ?: "Ask for anything that's missing",
                    count = model.requestsCount,
                ),
            )
        }
        if (model.updateReady) {
            add(
                MenuSpot(
                    key = UPDATE,
                    label = "Update",
                    icon = GlowfinIcon.UPDATE,
                    onPick = { go(model.onUpdate) },
                    on = here is Destination.UpdateApp,
                    art = SectionArt.UPDATE,
                    fact = "A new version is ready",
                ),
            )
        }
        add(
            MenuSpot(
                key = ME,
                label = model.user.name.orEmpty(),
                icon = null,
                onPick = { go(model.onMe) },
                on = here is Destination.Me,
                art = SectionArt.MINE,
                fact = "Your hours, your settings and the server",
                lead = {
                    UserIconCardImage(
                        id = model.user.id,
                        name = model.user.name.orEmpty(),
                        imageUrl = model.userImageUrl,
                        modifier = Modifier.size(FACE),
                    )
                },
            ),
        )
    }
}

/** Movies, Shows, Anime, Live TV, Music, Games, Books */
private val MenuDoors =
    listOf(
        BenflixDoor.MOVIES,
        BenflixDoor.SHOWS,
        BenflixDoor.ANIME,
        BenflixDoor.LIVE_TV,
        BenflixDoor.MUSIC,
        BenflixDoor.GAMES,
        BenflixDoor.BOOKS,
    )

fun BenflixDoor.sectionArt(): SectionArt =
    when (this) {
        BenflixDoor.MOVIES -> SectionArt.MOVIES
        BenflixDoor.SHOWS -> SectionArt.SHOWS
        BenflixDoor.ANIME -> SectionArt.ANIME
        BenflixDoor.LIVE_TV -> SectionArt.LIVE
        BenflixDoor.MUSIC -> SectionArt.MUSIC
        BenflixDoor.GAMES -> SectionArt.GAMES
        BenflixDoor.BOOKS -> SectionArt.BOOKS
    }

private fun BenflixDoor.fact(counts: MenuCounts): String =
    when (this) {
        BenflixDoor.MOVIES -> countWords(counts.movies, "movie", "movies")
        BenflixDoor.SHOWS -> countWords(counts.shows, "show", "shows")
        BenflixDoor.ANIME -> countWords(counts.anime, "title", "titles")
        BenflixDoor.MUSIC -> countWords(counts.songs, "song", "songs")
        else -> null
    } ?: description

/**
 * While a song or an audiobook is on, its cover stands above the places: OK opens Now playing (or the audiobook
 * player). Null when nothing is on.
 */
@Composable
private fun playingSpot(
    destination: Destination,
    music: MusicPillViewModel = hiltViewModel(),
    books: AudiobookViewModel = hiltViewModel(),
): (((() -> Unit) -> Unit) -> MenuSpot)? {
    val song by music.musicService.state.collectAsState()
    val book by books.audiobooks.now.collectAsState()
    val audio = song.currentAudio?.takeIf { song.queueSize > 0 }
    val songOn = audio != null && song.status == NowPlayingStatus.PLAYING
    // Music first, unless only the audiobook is actually playing
    val reading = book?.takeIf { audio == null || (it.playing && !songOn) }
    if (audio == null && reading == null) return null
    val playing = reading?.playing ?: songOn
    return { go ->
        MenuSpot(
            key = PLAYING,
            label = if (playing) "Playing" else "Paused",
            icon = null,
            onPick = { go { if (reading != null) books.open() else music.open() } },
            on = destination is Destination.NowPlaying || destination is Destination.AudiobookPlayer,
            lead = {
                val shape = BenflixShapes.Small
                if (reading != null) {
                    BookCoverImage(reading.cover, reading.name, Modifier.size(FACE).clip(shape), audio = true)
                } else {
                    CoverImage(audio?.imageUrl, Modifier.size(FACE), shape = shape)
                }
            },
        )
    }
}

/** One line: the icon, and the name while the names show. The icon never moves. */
@Composable
private fun MenuLine(
    spot: MenuSpot,
    height: Dp,
    names: Boolean,
    quiet: Boolean,
    onLit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var hasFocus by remember { mutableStateOf(false) }
    val focused = hasFocus && !quiet
    Box(Modifier.fillMaxWidth().height(height)) {
        if (spot.on) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .size(width = HERE_BAR, height = HERE_BAR_TALL)
                    .background(Glowfin.Aqua, BenflixShapes.Small),
            )
        }
        Surface(
            onClick = spot.onPick,
            shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
            colors =
                fadingSurfaceColors(
                    amount = lightAmount(focused),
                    container = Color.Transparent,
                    content = if (spot.on) Glowfin.Aqua else BenflixColors.Soft,
                    litContainer = BenflixColors.FocusFill,
                    litContent = BenflixColors.OnFocusFill,
                ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier =
                modifier
                    .padding(start = LINE_START, end = LINE_END)
                    .fillMaxSize()
                    .onFocusChanged {
                        hasFocus = it.isFocused
                        if (it.isFocused) onLit()
                    },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ICON_GAP),
                modifier = Modifier.fillMaxSize().padding(start = ICON_START, end = 4.dp),
            ) {
                val color =
                    when {
                        focused -> BenflixColors.OnFocusFill
                        spot.on -> Glowfin.Aqua
                        else -> BenflixColors.Soft
                    }
                if (spot.icon != null) {
                    GlowfinIconImage(icon = spot.icon, color = color, size = ICON, contentDescription = null, filled = focused || spot.on)
                } else {
                    spot.lead?.invoke()
                }
                if (names) {
                    Text(
                        text = spot.label,
                        fontSize = BenflixType.menu,
                        fontWeight = if (focused || spot.on) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (spot.count > 0) {
                Text(
                    text = if (spot.count > MOST_SHOWN) "$MOST_SHOWN+" else "${spot.count}",
                    color = BenflixColors.OnFocusFill,
                    fontSize = BenflixType.badge,
                    lineHeight = BenflixType.badge,
                    fontWeight = BenflixWeight.Name,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .offset(x = COUNT_START, y = COUNT_TOP)
                            .background(BenflixColors.Check, BenflixShapes.Round)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
    }
}

/**
 * What stands behind the place the remote stopped on: its section picture, its name and one short fact, over the page.
 * The first one waits until you stop; once one is up, the words change at once and the picture follows when you stop.
 */
@Composable
private fun SectionDoor(
    /** A question, so the place is looked up here and not in the menu around it */
    spot: () -> MenuSpot?,
    modifier: Modifier,
) {
    var words by remember { mutableStateOf<MenuSpot?>(null) }
    var picture by remember { mutableStateOf<SectionArt?>(null) }
    var up by remember { mutableStateOf(false) }
    val next = spot()?.takeIf { !it.on && it.art != null }
    LaunchedEffect(next?.key) {
        if (next == null) {
            up = false
            return@LaunchedEffect
        }
        if (up) {
            words = next
            delay(PICTURE_REST_MS)
        } else {
            delay(DOOR_REST_MS)
            words = next
        }
        picture = next.art
        up = true
    }
    AnimatedVisibility(
        visible = up,
        enter = fadeIn(tween(BenflixMotion.IN_MS)),
        exit = fadeOut(tween(BenflixMotion.OUT_MS)),
        modifier = modifier,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Glowfin.Ink)) {
            val tall = (maxHeight - DOOR_TOP * 2).coerceAtMost(maxWidth * DOOR_SHARE / DOOR_RATIO)
            picture?.let { art ->
                SectionPicture(
                    art,
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = DOOR_TOP)
                        .size(width = tall * DOOR_RATIO, height = tall),
                )
            }
            val shown = words ?: return@BoxWithConstraints
            // (the newest fact, in case the count came in while it was up)
            val fact = next?.takeIf { it.key == shown.key }?.fact ?: shown.fact
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = WORDS_START, top = WORDS_TOP).widthIn(max = WORDS_WIDE),
            ) {
                Text(
                    text = shown.label,
                    color = BenflixColors.Text,
                    fontFamily = GlowfinDisplayFont,
                    fontSize = BenflixType.hero,
                    fontWeight = BenflixWeight.Name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = fact,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.body,
                    lineHeight = BenflixType.body * 1.4f,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = FACT_WIDE),
                )
            }
        }
    }
}

/**
 * The menu's own ground. The pages that still have a picture reaching the screen's left edge melt into it, so the
 * names are always on plain ground; it ends right where the page's own words start.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGround(names: Boolean) {
    val ink = HomeLight.over(Glowfin.Ink)
    // Icons only: it stops at the menu's edge, since a lit word at the top of the page starts right there
    val end = size.width + if (names) GROUND_MELT.toPx() else 0f
    drawRect(
        brush =
            Brush.horizontalGradient(
                0f to ink,
                GROUND_SOLID to ink.copy(alpha = .94f),
                1f to ink.copy(alpha = 0f),
                startX = 0f,
                endX = end,
            ),
        size = Size(end, size.height),
    )
}

/** The open menu's names stand over the page: plain ground, and a soft shade where it ends */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOverPage() {
    val ink = HomeLight.over(Glowfin.Ink)
    val shade = OVER_SHADE.toPx()
    drawRect(ink)
    drawRect(
        brush =
            Brush.horizontalGradient(
                0f to ink.copy(alpha = .7f),
                1f to ink.copy(alpha = 0f),
                startX = size.width,
                endX = size.width + shade,
            ),
        topLeft = Offset(size.width, 0f),
        size = Size(shade, size.height),
    )
}

/** Glass: the menu floats in the same painted glass pill as before, never a live blur */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlass() {
    val at = Offset(GLASS_GAP.toPx(), GLASS_GAP.toPx())
    val pill = Size(size.width - at.x * 2, size.height - at.y * 2)
    val corner = CornerRadius(GLASS_CORNER.toPx())
    drawRoundRect(GlassPieces.Panel, at, pill, corner)
    drawRoundRect(GlassPieces.FillBrush, at, pill, corner)
    drawRoundRect(GlassPieces.RimBrush, at, pill, corner, style = Stroke(1.dp.toPx()))
}

private const val PLAYING = "playing"
private const val SEARCH = "search"
private const val HOME = "home"
private const val REQUESTS = "requests"
private const val UPDATE = "update"
private const val ME = "me"

private val LOGO = 32.dp
private val LOGO_START = 16.dp
private val LOGO_TOP = 18.dp
private val LOGO_GAP = 6.dp
private val BOTTOM = 8.dp

/** A line's height, and the least it gets when a song plays and an update waits at the same time */
private val LINE = 42.dp
private val LINE_LEAST = 34.dp
private val LINE_START = 8.dp
private val LINE_END = 6.dp
private val ICON = 23.dp

/** Everything on a line but its name (the gaps, the icon), and the room its name gets */
private val BESIDE_NAME = 61.dp
private val NAME_ROOM = 87.dp
private val ICON_START = 10.dp
private val ICON_GAP = 10.dp
private val FACE = 24.dp
private val HERE_BAR = 4.dp
private val HERE_BAR_TALL = 24.dp
private val COUNT_START = 24.dp
private val COUNT_TOP = 4.dp
private const val MOST_SHOWN = 99

private val GROUND_MELT = 10.dp
private const val GROUND_SOLID = .62f
private val OVER_SHADE = 24.dp
private val GLASS_GAP = 4.dp
private val GLASS_CORNER = 24.dp

private val DOOR_TOP = 20.dp
private const val DOOR_RATIO = 4f / 3f
private const val DOOR_SHARE = .8f
private val WORDS_START = 20.dp
private val WORDS_TOP = 62.dp
private val WORDS_WIDE = 420.dp
private val FACT_WIDE = 250.dp

/** Stop this long on a place before its picture shows; once one is up, the next picture waits this long */
private const val DOOR_REST_MS = 320L
private const val PICTURE_REST_MS = 260L

/** The page gets the focus offered every 100 ms for up to 15 s (a slow server on a weak TV) */
private const val HANDOFF_STEP_MS = 100L
private const val HANDOFF_TRIES = 150
private const val BLINK_MS = 600L
private const val LEFT_FRESH_MS = 400L
private const val PICK_FRESH_MS = 3000L
