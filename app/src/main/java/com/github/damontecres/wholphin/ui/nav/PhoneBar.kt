package com.github.damontecres.wholphin.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.BenflixNotices
import com.github.damontecres.wholphin.ui.components.BenflixPanelDialog
import com.github.damontecres.wholphin.ui.components.CalmIconGrey
import com.github.damontecres.wholphin.ui.components.GlowfinIcon
import com.github.damontecres.wholphin.ui.components.GlowfinIconImage
import com.github.damontecres.wholphin.ui.components.SectionArt
import com.github.damontecres.wholphin.ui.components.SectionPicture
import com.github.damontecres.wholphin.ui.door.DOOR_HOME
import com.github.damontecres.wholphin.ui.door.DoorSection
import com.github.damontecres.wholphin.ui.setup.UserIconCardImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlassPieces
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.util.Surface

/** One tab along the phone's bottom bar */
data class PhoneTab(
    val key: String,
    val label: String,
    val icon: GlowfinIcon,
    val color: Color,
    val door: BenflixDoor? = null,
)

const val TAB_HOME = "home"
const val TAB_ANIME = "anime"
const val TAB_MORE = "more"

/**
 * Glowfin (Ben, 2026-11-18): Home, Movies, Shows, Anime and More along the bottom of every phone page.
 * Ben 2026-12-07: Music gets its own spot too, right before More, so it's one tap away (e.g. before driving):
 * Home, Movies, Shows, Anime, Music, More. Kids keep Home, Movies, Shows, Games, More. Everything else
 * (Search, Live TV, Games, Books, Requests, your profile, Settings) is under More.
 */
fun phoneTabs(
    doors: List<BenflixDoor>,
    anime: Boolean = true,
    kids: Boolean = false,
): List<PhoneTab> {
    // Calm C8 (Ben 2026-12-02): the Kids phone bar is Home, Movies, Shows, Games (then More)
    val wanted =
        if (kids) {
            listOf(BenflixDoor.MOVIES, BenflixDoor.SHOWS, BenflixDoor.GAMES)
        } else {
            listOf(BenflixDoor.MOVIES, BenflixDoor.SHOWS)
        }
    val shown = wanted.filter { it in doors }.take(if (kids) 3 else 2)
    val music = !kids && BenflixDoor.MUSIC in doors
    return buildList {
        add(PhoneTab(TAB_HOME, "Home", GlowfinIcon.HOME, BenflixColors.Text))
        shown.forEach { add(PhoneTab(it.name, it.title, it.glowIcon(), BenflixColors.Text, it)) }
        if (anime) add(PhoneTab(TAB_ANIME, "Anime", GlowfinIcon.ANIME, BenflixColors.Text, BenflixDoor.ANIME))
        if (music) {
            add(
                PhoneTab(
                    BenflixDoor.MUSIC.name,
                    BenflixDoor.MUSIC.title,
                    BenflixDoor.MUSIC.glowIcon(),
                    BenflixColors.Text,
                    BenflixDoor.MUSIC,
                ),
            )
        }
        add(PhoneTab(TAB_MORE, "More", GlowfinIcon.MORE, BenflixColors.Text))
    }
}

/** Which tab the page belongs to */
fun phoneTabFor(
    destination: Destination,
    tabs: List<PhoneTab>,
): String {
    if (destination is Destination.Home) return TAB_HOME
    val door = destination.door()
    return tabs.firstOrNull { it.door != null && it.door == door }?.key ?: TAB_MORE
}

@Composable
fun PhoneBottomBar(
    tabs: List<PhoneTab>,
    selected: String,
    moreDot: Boolean,
    onTab: (PhoneTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val glass = GlowfinTheme.glass
    // The quick messages sit above the bar (Ben 2026-12-26: they covered its buttons)
    val me = remember { Any() }
    DisposableEffect(me) { onDispose { BenflixNotices.barGone(me) } }
    Row(
        modifier =
            modifier
                .onSizeChanged { BenflixNotices.barDrawn(me, it.height) }
                .fillMaxWidth()
                .then(
                    if (glass) {
                        // Glass (Ben 2026-12-07): the bar floats as a glass pill with a light rim (painted, no blur)
                        Modifier
                            .background(Glowfin.Ink)
                            .navigationBarsPadding()
                            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                            .background(GlassPieces.Panel, BenflixShapes.Pill)
                            .border(1.dp, GlassPieces.Rim, BenflixShapes.Pill)
                            .padding(horizontal = 6.dp)
                    } else {
                        Modifier
                    },
                )
                // Calm H15 (Ben 2026-12-02): a plain black bar with a thin line on top
                .background(
                    when {
                        glass -> Color.Transparent
                        GlowfinTheme.calm -> Glowfin.Ink
                        else -> Glowfin.Deep
                    },
                ).drawBehind {
                    if (glass) return@drawBehind
                    drawLine(
                        Glowfin.Line,
                        androidx.compose.ui.geometry
                            .Offset(0f, 0f),
                        androidx.compose.ui.geometry
                            .Offset(size.width, 0f),
                        1.dp.toPx(),
                    )
                }.then(if (glass) Modifier else Modifier.navigationBarsPadding())
                .padding(top = 4.dp, bottom = 4.dp),
    ) {
        tabs.forEach { tab ->
            val on = tab.key == selected
            Surface(
                onClick = { onTab(tab) },
                shape = ClickableSurfaceDefaults.shape(BenflixShapes.Panel),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        focusedContainerColor = BenflixColors.FocusRow,
                        pressedContainerColor = BenflixColors.FocusRow,
                    ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                modifier = Modifier.weight(1f).height(58.dp),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier
                                // Six spots on narrow phones (Ben 2026-12-07): the glow shrinks with the spot, never past it
                                .widthIn(max = 56.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp)
                                .height(30.dp)
                                .then(
                                    when {
                                        on && glass -> Modifier.background(GlassPieces.Lens, BenflixShapes.Pill)
                                        on && !GlowfinTheme.calm -> Modifier.background(Glowfin.GlowAcross, BenflixShapes.Pill)
                                        else -> Modifier
                                    },
                                ),
                    ) {
                        // Glowfin: the tab you're on sits on the glow
                        GlowfinIconImage(
                            tab.icon,
                            color =
                                if (on) {
                                    // Light Trails (Ben 2026-12-23): solid aqua is the place you're on, everywhere
                                    if (GlowfinTheme.calm && !glass) Glowfin.Aqua else Color.White
                                } else if (GlowfinTheme.calm) {
                                    CalmIconGrey
                                } else {
                                    Glowfin.Dim
                                },
                            size = 24.dp,
                            contentDescription = null,
                            // Calm G4 (Ben 2026-12-02): line icons, the filled twin on the tab you're on
                            filled = on,
                        )
                        // On phones a white dot sits on More when an app update is ready
                        if (tab.key == TAB_MORE && moreDot) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = (-12).dp, y = 1.dp)
                                    .size(10.dp)
                                    .background(BenflixColors.Text, CircleShape),
                            )
                        }
                    }
                    Text(
                        text = tab.label,
                        color =
                            when {
                                on && GlowfinTheme.calm && !glass -> Glowfin.Aqua
                                on -> BenflixColors.Text
                                else -> Glowfin.Dim
                            },
                        fontSize = BenflixType.tag,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/** One line in the phone's More sheet or places sheet */
@Composable
private fun SheetRow(
    icon: BenflixIcon?,
    label: String,
    color: Color,
    note: String?,
    onClick: () -> Unit,
    muted: Boolean = false,
    glowIcon: GlowfinIcon? = null,
) {
    val shape = BenflixShapes.Panel
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusRow,
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = BenflixColors.FocusRow,
            ),
        border = focusRing(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
        ) {
            if (glowIcon != null) {
                GlowfinIconImage(glowIcon, color = color, size = 22.dp)
            } else if (icon != null) {
                BenflixIconImage(icon, color = color, size = 22.dp)
            }
            Text(
                text = label,
                color = if (muted) BenflixColors.Soft else BenflixColors.Text,
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            note?.let {
                Text(
                    text = it,
                    color = BenflixColors.Tray,
                    fontSize = BenflixType.tag,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier =
                        Modifier
                            .background(BenflixColors.Text, BenflixShapes.Pill)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * Calm X1 (Ben 2026-12-02, built with batch 4 so every later batch has it): the phone's More tab is a full calm page
 * instead of a sheet. A Search box on top (on phones Search lives here), then every other place as a plain line, with a
 * grey word on the right when something needs you ("2 waiting"), then your picture and name, which opens your page
 * (Settings and the Server page live there). The bottom bar stays: Home, Movies, Shows, Anime, Music, More.
 */
@Composable
fun PhoneMorePage(
    doors: List<BenflixDoor>,
    showSearch: Boolean,
    showRequests: Boolean,
    requestsNote: String?,
    /** Glowfin (ui-17): Kids have no My List here */
    showMyList: Boolean = true,
    user: JellyfinUser,
    userImageUrl: String?,
    userName: String,
    /** Tapping your picture opens the Me page (Settings, Help and the rest live there). Null = Kids */
    onMe: (() -> Unit)?,
    /** Ben 2026-11-18 (approved update-button-1): Update is the first line when a new version is ready */
    onUpdate: (() -> Unit)? = null,
    onDoor: (BenflixDoor) -> Unit,
    onSearch: () -> Unit,
    /** Glowfin: Anime has its own spot here only when it isn't on the bar (null = not here) */
    onAnime: (() -> Unit)? = null,
    onRequests: () -> Unit,
    onMyList: () -> Unit,
    /** Easier to use 17 (Ben 2026-12-26): what's saved on this phone, one tap from here (null = Kids) */
    onDownloads: (() -> Unit)? = null,
    downloadsNote: String? = null,
    onSwitchProfile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier =
            modifier
                .background(Glowfin.Ink)
                // (a tap on an empty spot stays on this page, never reaching the page underneath)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Text(
            text = "More",
            color = BenflixColors.Text,
            fontSize = BenflixType.pageTitle,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        if (showSearch) {
            // On phones Search lives here: a plain box that opens the search page
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(Glowfin.Deep, BenflixShapes.Pill)
                        .clickable(onClick = onSearch)
                        .padding(horizontal = 14.dp),
            ) {
                GlowfinIconImage(GlowfinIcon.SEARCH, color = BenflixColors.Soft, size = 17.dp)
                Text("Search", color = BenflixColors.Soft, fontSize = BenflixType.body, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (onUpdate != null) {
            MoreLine(null, "Update", "New version", onUpdate, benflixIcon = BenflixIcon.DOWNLOAD, noteColor = Glowfin.MarkWords)
        }
        if (onAnime != null) MoreLine(GlowfinIcon.ANIME, "Anime", null, onAnime)
        if (showRequests) {
            // Light Trails (Ben 2026-12-23): the places with their section pictures, two across
            val tiles =
                doors.map { door -> MoreTile(door.sectionArt(), door.title, null) { onDoor(door) } } +
                    MoreTile(SectionArt.REQUESTS, "Requests", requestsNote, onRequests)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                tiles.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { tile -> MorePictureTile(tile, Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        } else {
            doors.forEach { door -> MoreLine(door.glowIcon(), door.title, null, { onDoor(door) }) }
        }
        if (showMyList) MoreLine(null, "My List", null, onMyList, benflixIcon = BenflixIcon.PLUS)
        if (onDownloads != null) MoreLine(null, "Downloads", downloadsNote, onDownloads, benflixIcon = BenflixIcon.DOWNLOAD)
        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onMe ?: onSwitchProfile)
                    .padding(vertical = 8.dp),
        ) {
            UserIconCardImage(
                id = user.id,
                name = userName,
                imageUrl = userImageUrl,
                modifier = Modifier.size(40.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = userName,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.lead,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (onMe != null) "Your page, Settings, Server page" else "Switch profile",
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.tag,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BenflixIconImage(if (onMe != null) BenflixIcon.CHEVRON else BenflixIcon.SWITCH, color = BenflixColors.Soft, size = 16.dp)
        }
        Spacer(Modifier.height(16.dp))
    }
}

private class MoreTile(
    val art: SectionArt,
    val label: String,
    val note: String?,
    val onClick: () -> Unit,
)

/** A place on the phone's More page: its section picture with the name under it (never on it) */
@Composable
private fun MorePictureTile(
    tile: MoreTile,
    modifier: Modifier,
) {
    Column(
        modifier
            .clip(BenflixShapes.Card)
            .border(1.dp, Glowfin.Line, BenflixShapes.Card)
            .clickable(onClick = tile.onClick),
    ) {
        SectionPicture(tile.art, Modifier.fillMaxWidth().aspectRatio(4f / 3f))
        Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            Text(
                text = tile.label,
                color = BenflixColors.Text,
                fontSize = BenflixType.lead,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            tile.note?.let {
                Text(text = it, color = BenflixColors.Soft, fontSize = BenflixType.tag, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One plain line on the phone's More page: a line icon, the place's name, and a grey word on the right if needed */
@Composable
private fun MoreLine(
    icon: GlowfinIcon?,
    label: String,
    note: String?,
    onClick: () -> Unit,
    benflixIcon: BenflixIcon? = null,
    noteColor: Color = BenflixColors.Soft,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp),
    ) {
        if (icon != null) {
            GlowfinIconImage(icon, color = CalmIconGrey, size = 22.dp)
        } else if (benflixIcon != null) {
            BenflixIconImage(benflixIcon, color = CalmIconGrey, size = 22.dp)
        }
        Text(
            text = label,
            color = BenflixColors.Text,
            fontSize = BenflixType.lead,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        note?.let { Text(text = it, color = noteColor, fontSize = BenflixType.small, maxLines = 1) }
    }
}

/** Approved rx-phonepanel: a door's places, sliding up from the bottom (tap the door's tab again, or its name) */
@Composable
fun PhonePlacesSheet(
    door: BenflixDoor,
    places: List<DoorSection>,
    onPlace: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BenflixPanelDialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = door.title,
                color = door.color,
                fontSize = BenflixType.pageTitle,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 10.dp, bottom = 8.dp),
            )
            places.forEach { place ->
                SheetRow(
                    icon = place.icon,
                    label = if (place.key == DOOR_HOME) "${door.title} home" else place.label,
                    color = BenflixColors.Soft,
                    note = null,
                    onClick = { onPlace(place.key) },
                )
            }
        }
    }
}
