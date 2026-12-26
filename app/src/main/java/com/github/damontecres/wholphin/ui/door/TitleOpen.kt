package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.rateIcon
import com.github.damontecres.wholphin.ui.components.rateWord
import com.github.damontecres.wholphin.ui.components.rememberLoved
import com.github.damontecres.wholphin.ui.detail.series.EpisodeCard
import com.github.damontecres.wholphin.ui.detail.series.StoryViewModel
import com.github.damontecres.wholphin.ui.detail.series.episodeNumber
import com.github.damontecres.wholphin.ui.detail.title.CalmPhoneIconButton
import com.github.damontecres.wholphin.ui.detail.title.CalmTitleButton
import com.github.damontecres.wholphin.ui.detail.title.TitleButton
import com.github.damontecres.wholphin.ui.music.rememberCoverGlow
import com.github.damontecres.wholphin.ui.nav.RowSpot
import com.github.damontecres.wholphin.ui.nav.rememberRowSpot
import com.github.damontecres.wholphin.ui.nav.rowSpot
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.util.CoverRowMotion
import com.github.damontecres.wholphin.ui.util.LastRemoteKey
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import java.util.UUID

/*
 * New UI 1 (Ben 2026-12-21, "Titles open in place"): pressing a movie or show no longer swaps the page.
 * TV: its picture grows, a row of buttons and one line of episodes appear under its story, and the row you were on
 * slides down but stays, so Left and Right there flip through titles while they are open. Back closes it.
 * Phones and tablets: a tap opens a panel right under the row.
 * Cast, watch order, extras and more like this stay on the title's own page (Full page).
 */

/** The buttons of an opened title, in the same order everywhere */
private fun openButtons(
    open: OpenTitle,
    loved: Boolean,
    onPlay: () -> Unit,
    onTrailer: () -> Unit,
    onMyList: () -> Unit,
    onRate: () -> Unit,
    onFullPage: () -> Unit,
): List<TitleButton> =
    listOf(
        TitleButton(
            label = open.playLabel,
            icon = BenflixIcon.PLAY,
            onClick = onPlay,
            note = open.left,
            progress = open.progress,
        ),
        TitleButton(
            label = "Trailer",
            icon = BenflixIcon.TRAILER,
            onClick = onTrailer,
            off = if (open.trailerKnown && open.trailer == null) "No trailer for this one yet" else null,
        ),
        TitleButton(
            label = if (open.favorite) "On My List" else "My List",
            icon = if (open.favorite) BenflixIcon.CHECK else BenflixIcon.PLUS,
            onClick = onMyList,
        ),
        TitleButton(
            label = rateWord(open.likes, loved),
            icon = rateIcon(open.likes),
            onClick = onRate,
        ),
        TitleButton(label = "Full page", icon = BenflixIcon.ARROW, onClick = onFullPage),
    )

/** Everything an opened title can ask or do, shared by the TV and the phone: the buttons, pop-ups and playing */
private class OpenActions(
    val buttons: List<TitleButton>,
    val pickSeason: () -> Unit,
    val playEpisode: (BaseItem) -> Unit,
)

@Composable
private fun rememberOpenActions(
    open: OpenTitle,
    model: TitleOpenViewModel,
    story: StoryViewModel,
): OpenActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rating by remember(open.card.id) { mutableStateOf(false) }
    var choosing by remember(open.card.id) { mutableStateOf(false) }
    var firstAsk by remember(open.card.id) { mutableStateOf<Pair<BaseItem, BaseItemDto>?>(null) }
    val name = open.card.title.orEmpty()
    val loved = rememberLoved(open.titleId)
    if (rating) RateChoices(name, open, loved, model) { rating = false }
    if (choosing) {
        BenflixChoiceDialog(
            title = name,
            onDismissRequest = { choosing = false },
            choices =
                open.seasons.mapIndexed { index, season ->
                    BenflixChoice(
                        label = season.name ?: "Season ${index + 1}",
                        onClick = { model.pickSeason(index) },
                        selected = index == open.seasonIndex,
                    )
                },
        )
    }
    firstAsk?.let { (episode, movie) ->
        // Ben 2026-11-22: a movie comes right before this episode and you haven't seen it? Ask once (as on the show page)
        BenflixChoiceDialog(
            title = "Watch ${movie.name} first?",
            subtitle = "It comes right before this in the story",
            onDismissRequest = { firstAsk = null },
            choices =
                listOf(
                    BenflixChoice("Watch ${movie.name} first", { model.playEpisode(BaseItem(movie)) }, BenflixIcon.PLAY),
                    BenflixChoice("Play ${episode.name ?: "this episode"}", { model.playEpisode(episode) }),
                ),
        )
    }
    return OpenActions(
        buttons =
            openButtons(
                open = open,
                loved = loved,
                onPlay = model::play,
                onTrailer = { open.trailer?.let { TrailerService.onClick(context, it, model::navigateTo) } },
                onMyList = { model.setMyList(!open.favorite) },
                onRate = { rating = true },
                onFullPage = model::fullPage,
            ),
        pickSeason = { choosing = true },
        playEpisode = { episode ->
            scope.launch {
                val movie = withContext(WholphinDispatchers.IO) { story.movieFirst(open.titleId, episode.id) }
                if (movie != null) firstAsk = episode to movie else model.playEpisode(episode)
            }
        },
    )
}

/** The same three choices as Rate on a title's own page */
@Composable
private fun RateChoices(
    name: String,
    open: OpenTitle,
    lovedBefore: Boolean,
    model: TitleOpenViewModel,
    onDismiss: () -> Unit,
) {
    val loved = open.likes == true && lovedBefore
    val liked = open.likes == true && !lovedBefore
    BenflixChoiceDialog(
        title = "Rate $name",
        subtitle = "This shapes what Glowfin picks for you",
        onDismissRequest = onDismiss,
        choices =
            listOf(
                BenflixChoice(
                    "Not for me",
                    { model.rate(if (open.likes == false) null else false, false) },
                    selected = open.likes == false,
                ),
                BenflixChoice("I like it", { model.rate(if (liked) null else true, false) }, selected = liked),
                BenflixChoice(
                    "Love it",
                    {
                        model.rate(true, true)
                        if (!open.favorite) model.setMyList(true)
                    },
                    note = "Also adds it to My List",
                    selected = loved,
                ),
            ),
    )
}

/** Pressing a greyed-out button says why it is grey */
@Composable
internal fun rememberOffTap(): (String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { why -> scope.launch { showToast(context, why) } }
}

/** Tells [model] when the page goes away and comes back, so an opened title knows what was watched meanwhile */
@Composable
private fun FollowPage(model: TitleOpenViewModel) {
    LifecycleStartEffect(model) {
        model.back()
        onStopOrDispose { model.away() }
    }
}

/**
 * TV: what appears under the story when a title opens. The buttons on one line, then one line of episodes. Nothing
 * here has a box behind it, so the picture stays clear.
 */
@Composable
internal fun OpenTitleDock(
    card: BaseItem,
    pinned: Boolean,
    model: TitleOpenViewModel,
    story: StoryViewModel,
    playFocus: FocusRequester,
    side: Dp,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(card, pinned) { model.show(card, pinned) }
    FollowPage(model)
    val state by model.open.collectAsState()
    // (the first moment, before the line above has run, already draws from the card itself)
    val open = state?.takeIf { it.card.id == card.id } ?: remember(card, pinned) { OpenTitle.of(card, pinned) }
    val actions = rememberOpenActions(open, model, story)
    // Easier to use 19 (Ben 2026-12-26): Down from any button lands on the episode you are up to, not the nearest one
    var episodes by remember { mutableStateOf<RowSpot?>(null) }
    Column(modifier) {
        OpenButtonRow(
            buttons = actions.buttons,
            playFocus = playFocus,
            side = side,
            modifier = Modifier.onArrow(Key.DirectionDown) { episodes?.land() == true },
        )
        if (open.isShow) {
            Box(Modifier.padding(top = DOCK_GAP)) {
                EpisodeLine(
                    open = open,
                    side = side,
                    width = DOCK_EPISODE,
                    onSeason = actions.pickSeason,
                    onPlay = actions.playEpisode,
                    onSpot = { episodes = it },
                )
            }
        }
    }
}

/** TV: the buttons of something opened in place: the first one with its word, the rest as icons with their word under them */
@Composable
internal fun OpenButtonRow(
    buttons: List<TitleButton>,
    playFocus: FocusRequester,
    side: Dp,
    modifier: Modifier = Modifier,
) {
    val offTap = rememberOffTap()
    var lit by remember { mutableStateOf<Int?>(null) }
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier
                .padding(start = side)
                .height(DOCK_BUTTONS)
                .focusRestorer(playFocus),
    ) {
        buttons.forEachIndexed { index, button ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = if (index > 0) Modifier.widthIn(min = 48.dp) else Modifier,
            ) {
                CalmTitleButton(
                    button = button,
                    primary = index == 0,
                    big = false,
                    lit = lit == 0 && index == 0,
                    noteInside = index == 0,
                    showProgress = index == 0,
                    wordUnder = index > 0,
                    onOffTap = offTap,
                    onFocus = {
                        if (it) {
                            lit = index
                        } else if (lit == index) {
                            lit = null
                        }
                    },
                    modifier =
                        Modifier
                            // Up stops here: Back is what closes a title, and the tabs are behind it
                            .focusProperties { up = FocusRequester.Cancel }
                            .then(if (index == 0) Modifier.focusRequester(playFocus) else Modifier),
                )
                if (index > 0) {
                    Text(
                        text = button.label,
                        color = if (lit == index) BenflixColors.Text else BenflixColors.Soft,
                        fontSize = BenflixType.tag,
                        lineHeight = BenflixType.tag * 1.2f,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier =
                            Modifier
                                .padding(top = 2.dp)
                                .widthIn(max = 104.dp)
                                .alpha(if (button.off != null) .42f else 1f),
                    )
                }
            }
        }
    }
}

/** One line of a season's episodes. It starts on the one you are up to, and the season tile sits at its very start. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpisodeLine(
    open: OpenTitle,
    side: Dp,
    width: Dp,
    onSeason: () -> Unit,
    onPlay: (BaseItem) -> Unit,
    /** TV: the line's place keeper, so the buttons above can hand the remote to the right episode */
    onSpot: (RowSpot) -> Unit = {},
) {
    val tileHeight = width * 9f / 16f
    if (!open.episodesKnown) {
        // Grey stand-ins hold the line's place, so nothing jumps when the episodes arrive
        Row(horizontalArrangement = Arrangement.spacedBy(EPISODE_GAP), modifier = Modifier.padding(start = side)) {
            repeat(WAITING_EPISODES) {
                Box(Modifier.size(width, tileHeight).background(BenflixColors.Raised, BenflixShapes.Card))
            }
        }
        return
    }
    if (open.episodes.isEmpty()) return
    // A row of its own for every show and season, so it always opens on the right episode
    // Easier to use 19 (Ben 2026-12-26): one season = no season tile, the line starts with the episodes
    val before = if (open.seasons.size > 1) 1 else 0
    key(open.card.id, open.seasonIndex, open.play?.id) {
        val start =
            remember {
                val next = open.episodes.indexOfFirst { it.id == open.play?.id }
                (if (next >= 0) next else open.episodes.indexOfFirst { !it.played }).coerceAtLeast(0) + before
            }
        // The card before it stays in sight on the left, so you can see there is more that way
        val list = rememberLazyListState(initialFirstVisibleItemIndex = (start - 1).coerceAtLeast(0))
        val spot = rememberRowSpot(start)
        LaunchedEffect(spot) { onSpot(spot) }
        var litId by remember { mutableStateOf<UUID?>(null) }
        CoverRowMotion(side + width + EPISODE_GAP) {
            LazyRow(
                state = list,
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(EPISODE_GAP),
                modifier =
                    Modifier
                        .onFocusChanged { if (!it.hasFocus) litId = null }
                        .focusProperties {
                            onEnter = {
                                if (LastRemoteKey.upDownJustNow()) spot.land()
                            }
                        },
            ) {
                if (before > 0) {
                    item(key = "season") {
                        SeasonTile(
                            open = open,
                            onClick = onSeason,
                            modifier = Modifier.rowSpot(spot, 0).size(width, tileHeight),
                        )
                    }
                }
                itemsIndexed(open.episodes, key = { _, it -> it.id.toString() }) { index, episode ->
                    EpisodeCard(
                        episode = episode,
                        number = episodeNumber(episode, null),
                        width = width,
                        onClick = { onPlay(episode) },
                        onLongClick = null,
                        onFocus = { litId = episode.id },
                        modifier = Modifier.rowSpot(spot, index + before),
                        lit = litId == episode.id,
                    )
                }
            }
        }
    }
}

/** "Season 2", "of 5": pressing it picks another season */
@Composable
private fun SeasonTile(
    open: OpenTitle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val seasons = open.seasons.count { it.indexNumber != 0 }
    val shape = BenflixShapes.Card
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Raised,
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.glowFocus(shape),
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        ) {
            Text(
                text = open.seasons.getOrNull(open.seasonIndex)?.name ?: "Season ${open.seasonIndex + 1}",
                fontSize = BenflixType.body,
                fontWeight = BenflixWeight.Press,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "of $seasons, change",
                fontSize = BenflixType.tag,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(.7f),
            )
        }
    }
}

/**
 * Phones and tablets: the panel a tap opens right under the row. Upright phones have the picture on top; wider
 * screens have the words on the left and the picture on the right. A second tap on the cover, Close or Back shuts it.
 */
@Composable
internal fun OpenTitlePanel(
    card: BaseItem,
    pinned: Boolean,
    model: TitleOpenViewModel,
    story: StoryViewModel,
    side: Dp,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(card, pinned) { model.show(card, pinned) }
    FollowPage(model)
    val state by model.open.collectAsState()
    val open = state?.takeIf { it.card.id == card.id } ?: remember(card, pinned) { OpenTitle.of(card, pinned) }
    val actions = rememberOpenActions(open, model, story)
    val offTap = rememberOffTap()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val roomy = maxWidth >= ROOMY
        // Easier to use 18 (Ben 2026-12-26): with no wide picture an upright phone showed half a black screen
        val besideCover = !roomy && remember(card) { !hasWidePicture(card) }
        val name: @Composable (Int) -> Unit = { lines ->
            Text(
                text = card.title.orEmpty(),
                color = BenflixColors.Text,
                fontSize = BenflixType.pageTitle,
                lineHeight = BenflixType.pageTitle * 1.15f,
                fontWeight = BenflixWeight.BigName,
                maxLines = lines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val words: @Composable (Modifier) -> Unit = { mod ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = mod) {
                if (!besideCover) {
                    name(2)
                    DoorInfo(item = card, easy = false, brightArt = false, showName = false, storyLines = 4)
                } else {
                    DoorStory(card, lines = 4)
                }
                CalmTitleButton(
                    button = actions.buttons.first(),
                    primary = true,
                    big = false,
                    lit = true,
                    fill = true,
                    noteInside = true,
                    showProgress = true,
                    onFocus = {},
                    onOffTap = offTap,
                )
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    actions.buttons.drop(1).forEach { CalmPhoneIconButton(it, offTap) }
                }
            }
        }
        // New UI 3 (Ben 2026-12-21): the page takes a deep shade from the cover you tapped
        val imageUrlService = LocalImageUrlService.current
        val cover =
            remember(
                card.id,
            ) { imageUrlService.getItemImageUrl(card, ImageType.PRIMARY, fillHeight = SHADE_COVER, useSeriesForPrimary = true) }
        val density = LocalDensity.current
        val coverPicture =
            remember(card.id, besideCover) {
                if (besideCover) {
                    imageUrlService.getItemImageUrl(
                        card,
                        ImageType.PRIMARY,
                        fillWidth = with(density) { COVER_WIDTH.roundToPx() },
                        useSeriesForPrimary = true,
                    )
                } else {
                    null
                }
            }
        val shade = rememberCoverGlow(cover, BenflixColors.Tray).main.copy(alpha = SHADE)
        val wash =
            remember(shade) {
                Brush.verticalGradient(0f to Color.Transparent, .2f to shade, .7f to shade, 1f to Color.Transparent)
            }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.background(wash)) {
            if (roomy) {
                Box(Modifier.fillMaxWidth()) {
                    PanelPicture(
                        card = card,
                        roomy = true,
                        modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(ROOMY_PICTURE).aspectRatio(16f / 9f),
                    )
                    words(Modifier.padding(start = side, top = 20.dp).fillMaxWidth(ROOMY_WORDS))
                    CloseButton(onClose, Modifier.align(Alignment.TopEnd).padding(8.dp))
                }
            } else if (besideCover) {
                Box(Modifier.fillMaxWidth()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(start = side, end = side, top = 20.dp).fillMaxWidth(),
                    ) {
                        AsyncImage(
                            model = coverPicture,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(COVER_WIDTH, COVER_WIDTH * 1.5f).clip(BenflixShapes.Card),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            // The first line keeps clear of the Close button
                            Box(Modifier.padding(end = 40.dp)) { name(3) }
                            DoorInfo(item = card, easy = false, brightArt = false, showName = false, storyLines = 0)
                        }
                    }
                    CloseButton(onClose, Modifier.align(Alignment.TopEnd).padding(8.dp))
                }
                words(Modifier.padding(horizontal = side))
            } else {
                Box(Modifier.fillMaxWidth()) {
                    PanelPicture(card = card, roomy = false, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    CloseButton(onClose, Modifier.align(Alignment.TopEnd).padding(8.dp))
                }
                words(Modifier.padding(horizontal = side))
            }
            if (open.isShow) {
                EpisodeLine(
                    open = open,
                    side = side,
                    width = PANEL_EPISODE,
                    onSeason = actions.pickSeason,
                    onPlay = actions.playEpisode,
                )
            }
        }
    }
}

/** Whether Jellyfin has a wide picture for it (an episode uses its show's) */
internal fun hasWidePicture(card: BaseItem): Boolean =
    if (card.type == BaseItemKind.EPISODE || card.type == BaseItemKind.SEASON) {
        !card.data.parentBackdropImageTags.isNullOrEmpty()
    } else {
        !card.data.backdropImageTags.isNullOrEmpty()
    }

/** The opened title's own wide picture, melting into the page (loaded at the size it is shown) */
@Composable
private fun PanelPicture(
    card: BaseItem,
    roomy: Boolean,
    modifier: Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val pixels = with(density) { maxWidth.roundToPx() }
        val url = remember(card.id, pixels) { imageUrlService.getItemImageUrl(card, ImageType.BACKDROP, fillWidth = pixels) }
        // The picture itself fades out, so the shade behind it shows (phones and tablets only, one still picture)
        val bottom = remember { Brush.verticalGradient(.55f to Color.Black, 1f to Color.Transparent) }
        val left = remember { Brush.horizontalGradient(0f to Color.Transparent, .5f to Color.Black) }
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(bottom, blendMode = BlendMode.DstIn)
                            if (roomy) drawRect(left, blendMode = BlendMode.DstIn)
                        },
            )
        }
    }
}

@Composable
internal fun CloseButton(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClose,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Round),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.Tray.copy(alpha = .7f),
                contentColor = BenflixColors.Text,
                focusedContainerColor = BenflixColors.Tray.copy(alpha = .7f),
                focusedContentColor = BenflixColors.Text,
                pressedContainerColor = BenflixColors.Raised,
                pressedContentColor = BenflixColors.Text,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.size(44.dp).clip(BenflixShapes.Round),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            BenflixIconImage(BenflixIcon.CLOSE, color = BenflixColors.Text, size = 20.dp)
        }
    }
}

/** TV: the button line with the small words under it, and the gap down to the episodes */
private val DOCK_BUTTONS = 60.dp
private val DOCK_GAP = 6.dp

/** An episode picture in an opened title: small on TV, so the row you came from still shows under it */
private val DOCK_EPISODE = 120.dp
private val PANEL_EPISODE = 168.dp
private val EPISODE_GAP = 12.dp
private const val WAITING_EPISODES = 6

/** From this width a phone on its side or a tablet has room for the picture beside the words */
private val ROOMY = 600.dp
private const val ROOMY_PICTURE = .6f

/** New UI 3: how strong the cover's shade is behind the panel, and how big a copy of the cover it is read from */
internal const val SHADE = .4f
private const val SHADE_COVER = 96

/** The cover beside the name, when a phone has no wide picture to show */
private val COVER_WIDTH = 138.dp
private const val ROOMY_WORDS = .46f
