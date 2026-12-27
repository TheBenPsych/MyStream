package com.github.damontecres.wholphin.ui.music

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.MusicMix
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BenflixHeartFilled
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.BenflixPlayFilled
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.coverBorder
import com.github.damontecres.wholphin.ui.theme.coverLift
import com.github.damontecres.wholphin.ui.theme.coverScale
import com.github.damontecres.wholphin.ui.theme.mainAtRest
import com.github.damontecres.wholphin.ui.theme.pickedAtRest
import com.github.damontecres.wholphin.ui.theme.plainAtRest
import com.github.damontecres.wholphin.ui.theme.surfaceBorder
import com.github.damontecres.wholphin.ui.theme.surfaceColors
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.extensions.ticks
import java.util.UUID
import kotlin.time.Duration

/** The square picture for an album, song (its album's cover), playlist or artist */
fun ImageUrlService.musicCover(
    item: BaseItem,
    px: Int,
): String? =
    if (item.type == BaseItemKind.AUDIO) {
        // The song's own picture when its album has none yet (Tower looks for missing album covers every hour)
        val ownOnly = item.data.albumPrimaryImageTag == null && item.data.imageTags?.get(ImageType.PRIMARY) != null
        item.data.albumId?.takeIf { !ownOnly }?.let { albumId ->
            getItemImageUrl(
                itemId = albumId,
                imageType = ImageType.PRIMARY,
                fillWidth = px,
                fillHeight = px,
                tag = item.data.albumPrimaryImageTag,
            )
        } ?: getItemImageUrl(item, ImageType.PRIMARY, fillWidth = px, fillHeight = px)
    } else {
        getItemImageUrl(item, ImageType.PRIMARY, fillWidth = px, fillHeight = px)
    }

/** An album cover by album id (for the made-for-you collages) */
fun ImageUrlService.albumCover(
    albumId: UUID,
    px: Int,
): String? = getItemImageUrl(itemId = albumId, imageType = ImageType.PRIMARY, fillWidth = px, fillHeight = px)

/** A square cover, or a dark square with a note when there's no picture */
@Composable
fun CoverImage(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = BenflixShapes.Card,
) {
    var failed by remember(url) { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .clip(shape)
                .background(BenflixColors.PanelHigh),
    ) {
        if (url != null && !failed) {
            AsyncImage(
                // Redesign 2: covers fade in over the dark square
                model =
                    com.github.damontecres.wholphin.ui.cards
                        .rememberFadeIn(url),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            BenflixIconImage(BenflixIcon.NOTE, color = BenflixColors.Muted, size = 28.dp)
        }
    }
}

/** The focus look for music cards: the white outline only, like the rest of the redesign */
@Composable
private fun musicSurfaceColors() =
    ClickableSurfaceDefaults.colors(
        containerColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        pressedContainerColor = Color.Transparent,
    )

/**
 * One square card in a row: the cover, then its name and a small line under it (artist, "Playlist", song
 * count). Artists are round.
 */
@Composable
fun MusicCard(
    item: BaseItem,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    line: String? = musicCardLine(item),
    onFocus: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val imageUrlService = LocalImageUrlService.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val url = remember(item.id, px) { imageUrlService.musicCover(item, px) }
    val round = item.type == BaseItemKind.MUSIC_ARTIST
    val shape = if (round) CircleShape else BenflixShapes.Card
    // Redesign 2 (rc-q-hold): holding any card opens the same menu as a poster, unless the page has its own
    var timesHeld by remember(item.id) { androidx.compose.runtime.mutableIntStateOf(0) }
    if (onLongClick == null && timesHeld > 0) {
        com.github.damontecres.wholphin.ui.components
            .PosterHoldMenu(item, timesHeld)
    }
    MusicCardFrame(
        name = item.title.orEmpty(),
        line = line,
        size = size,
        shape = shape,
        centred = round,
        onClick = onClick,
        onFocus = onFocus,
        onLongClick = onLongClick ?: { timesHeld += 1 },
        nameUnder = round || item.type == BaseItemKind.AUDIO || !GlowfinTheme.calm,
        modifier = modifier,
    ) {
        if (GlowfinTheme.calm && item.type == BaseItemKind.PLAYLIST) {
            PlaylistCover(name = item.title.orEmpty(), playlistId = item.id, size = size, modifier = Modifier.fillMaxSize())
        } else {
            // Redesign 2 (rc-p-noart): no cover = the dark card with the big white name and a violet line
            com.github.damontecres.wholphin.ui.cards.CardPicture(
                model = url,
                name = item.title.orEmpty(),
                door = BenflixColors.Music,
                small = size < 140.dp,
                centred = round,
                modifier = Modifier.fillMaxSize().clip(shape),
            )
        }
    }
}

fun musicCardLine(item: BaseItem): String? =
    when (item.type) {
        BaseItemKind.MUSIC_ALBUM -> item.data.albumArtist ?: item.data.artists?.firstOrNull()
        BaseItemKind.AUDIO -> item.data.artists?.joinToString(", ")
        BaseItemKind.PLAYLIST -> item.data.childCount?.let { songCount(it) } ?: "Playlist"
        else -> null
    }

fun songCount(n: Int) = if (n == 1) "1 song" else "$n songs"

/** The frame every music card shares: a focusable square, then the words under it */
@Composable
fun MusicCardFrame(
    name: String,
    line: String?,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = BenflixShapes.Card,
    centred: Boolean = false,
    onFocus: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    /** Full check 5D: no names under covers (Ben 2026-11-23); an artist's photo and a song's album cover don't say it, so they do */
    nameUnder: Boolean = centred || !GlowfinTheme.calm,
    picture: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start,
        modifier = modifier.width(size),
    ) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = musicSurfaceColors(),
            border = coverBorder(shape),
            scale = coverScale(),
            modifier =
                Modifier
                    .coverLift(shape)
                    .size(size)
                    .onFocusChanged { if (it.isFocused) onFocus?.invoke() },
        ) {
            picture()
        }
        // Redesign 2 (rc-p-phone): the name in up to 2 lines, then the artist or song count in grey
        if (nameUnder) {
            com.github.damontecres.wholphin.ui.cards.CardNameUnder(
                name = name,
                line = line,
                centred = centred,
            )
        }
    }
}

/**
 * A made-for-you cover (approved m2c-collage): four song covers in a square, with a violet strip along the
 * bottom holding the name in dark words.
 */
@Composable
fun MixCover(
    name: String,
    coverUrls: List<String?>,
    modifier: Modifier = Modifier,
    size: Dp,
    mix: MusicMix? = null,
) {
    if (GlowfinTheme.calm) {
        // Playlist covers (Ben 2026-12-14): a made-for-you mix gets its night-blue drawing, a themed one its own
        val images = LocalImageUrlService.current
        val artistUrl = remember(mix?.artistId) { mix?.artistId?.let { images.albumCover(it, 200) } }
        PlaylistCover(name = name, mix = mix, artistUrl = artistUrl, size = size, modifier = modifier)
        return
    }
    // One cover fills the square, two or three repeat to make four; none (a holiday still being filled) gets
    // a colour of its own with the name, instead of a grey square
    val urls = coverUrls.filterNotNull().take(4)
    val four = if (urls.size in 2..3) (urls + urls).take(4) else urls
    val empty = urls.isEmpty()
    Box(
        modifier =
            modifier
                .clip(BenflixShapes.Card)
                .then(
                    if (empty) {
                        Modifier.background(Brush.linearGradient(mixTint(name)))
                    } else {
                        Modifier.background(BenflixColors.PanelHigh)
                    },
                ),
    ) {
        val half = size / 2
        if (empty) {
            Text(
                text = name,
                color = Color.White,
                fontSize = BenflixType.body,
                lineHeight = BenflixType.body,
                fontWeight = FontWeight.Medium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = size * 0.1f, end = size * 0.1f, top = size * 0.14f),
            )
        }
        if (four.size == 1) {
            AsyncImage(model = four[0], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (four.size > 1) {
            four.forEachIndexed { i, url ->
                Box(
                    Modifier
                        .padding(start = if (i % 2 == 1) half else 0.dp, top = if (i > 1) half else 0.dp)
                        .size(half),
                ) {
                    AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
        }
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(size * 0.3f)
                    // Glowfin (M1): the name strip is the logo's glow, violet to aqua, with white words
                    .background(MixStrip)
                    .padding(horizontal = size * 0.07f),
        ) {
            Text(
                text = name,
                color = Color.White,
                fontSize = BenflixType.small,
                lineHeight = BenflixType.small,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The mix name strip: Glowfin's glow, a little see-through so the covers show under it */
private val MixStrip
    get() =
        Brush.horizontalGradient(
            0f to
                com.github.damontecres.wholphin.ui.theme.Glowfin.Violet
                    .copy(alpha = 0.92f),
            0.6f to
                com.github.damontecres.wholphin.ui.theme.Glowfin.Blue
                    .copy(alpha = 0.92f),
            1f to
                com.github.damontecres.wholphin.ui.theme.Glowfin.Aqua
                    .copy(alpha = 0.92f),
        )

/** A colour pair for a mix with no covers yet (Glowfin: night blues and violets only, picked by name) */
private fun mixTint(name: String): List<Color> {
    val tints =
        listOf(
            listOf(Color(0xFF3B2C6E), com.github.damontecres.wholphin.ui.theme.Glowfin.Violet),
            listOf(Color(0xFF12305A), com.github.damontecres.wholphin.ui.theme.Glowfin.Blue),
            listOf(Color(0xFF0E3B47), Color(0xFF2BB5C0)),
            listOf(Color(0xFF2A1F5C), Glowfin.FillMid),
        )
    return tints[(name.lowercase().hashCode() and 0x7fffffff) % tints.size]
}

/** Liked songs: the glow (violet to aqua) with a big white heart */
@Composable
fun LikedCover(
    modifier: Modifier = Modifier,
    size: Dp = 136.dp,
) {
    if (GlowfinTheme.calm) {
        PlaylistCover(name = "Liked songs", liked = true, size = size, modifier = modifier)
        return
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .clip(BenflixShapes.Card)
                .background(com.github.damontecres.wholphin.ui.theme.Glowfin.Glow),
    ) {
        Image(
            imageVector = BenflixHeartFilled,
            contentDescription = null,
            colorFilter = ColorFilter.tint(Color.White),
            modifier = Modifier.fillMaxSize(0.34f),
        )
    }
}

/** A dark tile at the end of a row: "Ask for music", "Import a playlist" */
@Composable
fun ActionCover(
    words: String,
    icon: BenflixIcon,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .clip(BenflixShapes.Card)
                .background(BenflixColors.Raised),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val calm = GlowfinTheme.calm
            BenflixIconImage(icon, color = if (calm) BenflixColors.Soft else BenflixColors.Music, size = 30.dp)
            Text(
                text = words,
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                fontWeight = if (calm) FontWeight.Medium else FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp),
            )
        }
    }
}

/**
 * Glowfin (M1): four small bars bouncing, violet to aqua, for the song that's playing now (instead of its
 * number). [color] tints them all one colour instead (Kids, or a coloured background).
 */
@Composable
fun PlayingBars(
    playing: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    color: Color? = null,
) {
    // Speed check (Ben 2026-11-18): the bars used to be rebuilt and laid out again 60 times a second; now they're
    // only drawn, and when the music is paused nothing runs at all
    val heights =
        if (playing) {
            val t = rememberInfiniteTransition(label = "playingBars")
            listOf(0, 140, 280, 420).map { delay ->
                t.animateFloat(
                    initialValue = 0.3f,
                    targetValue = 1f,
                    animationSpec =
                        infiniteRepeatable(
                            animation = tween(durationMillis = 420, delayMillis = delay, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                    label = "bar$delay",
                )
            }
        } else {
            null
        }
    // Calm U3 (Ben 2026-12-02): the playing song's bars are aqua (aqua = what's playing / progress)
    val colors =
        when {
            color != null -> List(BAR_COUNT) { color }
            GlowfinTheme.calm -> List(BAR_COUNT) { Glowfin.Aqua }
            else -> PlayingBarColors
        }
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val gap = size.toPx() * 0.1f
        val barWidth = (this.size.width - gap * (BAR_COUNT - 1)) / BAR_COUNT
        val corner =
            androidx.compose.ui.geometry
                .CornerRadius(1.dp.toPx())
        for (i in 0 until BAR_COUNT) {
            val f = heights?.get(i)?.value ?: PAUSED_BARS[i]
            val h = this.size.height * f
            drawRoundRect(
                color = colors[i],
                topLeft =
                    androidx.compose.ui.geometry
                        .Offset(i * (barWidth + gap), this.size.height - h),
                size =
                    androidx.compose.ui.geometry
                        .Size(barWidth, h),
                cornerRadius = corner,
            )
        }
    }
}

private const val BAR_COUNT = 4
private val PAUSED_BARS = floatArrayOf(0.5f, 0.85f, 0.4f, 0.65f)

/** Violet, two steps of blue, aqua: the logo's glow across the four bars */
private val PlayingBarColors
    get() =
        listOf(
            com.github.damontecres.wholphin.ui.theme.Glowfin.Violet,
            androidx.compose.ui.graphics.lerp(
                com.github.damontecres.wholphin.ui.theme.Glowfin.Violet,
                com.github.damontecres.wholphin.ui.theme.Glowfin.Blue,
                0.6f,
            ),
            com.github.damontecres.wholphin.ui.theme.Glowfin.Blue,
            com.github.damontecres.wholphin.ui.theme.Glowfin.Aqua,
        )

/** "3:45" */
fun songLength(d: Duration?): String {
    if (d == null) return ""
    val s = d.inWholeSeconds
    return "%d:%02d".format(s / 60, s % 60)
}

fun BaseItem.songLength(): String = songLength(data.runTimeTicks?.ticks)

/** "43 min" or "3 hr 10 min" */
fun totalLength(songs: List<BaseItem>): String {
    val mins = songs.sumOf { it.data.runTimeTicks ?: 0L } / 600_000_000L
    return when {
        mins < 60 -> "$mins min"
        mins % 60 == 0L -> "${mins / 60} hr"
        else -> "${mins / 60} hr ${mins % 60} min"
    }
}

/**
 * One song in a list (approved sr-num on albums, sr-cover on playlists and mixed lists): the number (or a
 * tiny cover and the artist), the name, a violet heart if liked, and the length. The playing song shows
 * small violet bouncing bars instead of its number, and its name turns violet.
 */
@Composable
fun SongRow(
    song: BaseItem,
    number: Int,
    withCover: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    liked: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    dimmed: Boolean = false,
    onFocus: (() -> Unit)? = null,
    /** Music redesign 3: on phones, swiping the song to the right adds it to the queue */
    onSwipeQueue: (() -> Unit)? = null,
) {
    val shape = BenflixShapes.Card
    val imageUrlService = LocalImageUrlService.current
    val swipe =
        remember {
            androidx.compose.animation.core
                .Animatable(0f)
        }
    val swipeScope = rememberCoroutineScope()
    val swipeAt = with(LocalDensity.current) { 88.dp.toPx() }
    // Music redesign 3: on phones every song can be swiped right to go on the queue (TV: More > Add to Up next)
    val context = androidx.compose.ui.platform.LocalContext.current
    val touch =
        !com.github.damontecres.wholphin.ui.touch
            .rememberIsTv()
    val swipeQueue =
        onSwipeQueue ?: if (touch && song.type == org.jellyfin.sdk.model.api.BaseItemKind.AUDIO) {
            {
                swipeScope.launch {
                    com.github.damontecres.wholphin.services
                        .musicService(context)
                        .addToUpNext(song)
                    com.github.damontecres.wholphin.ui.components.BenflixNotices
                        .pill("Added \"${song.title.orEmpty()}\" to the queue")
                }
            }
        } else {
            null
        }
    val onSwipe = androidx.compose.runtime.rememberUpdatedState(swipeQueue)
    val swipeMod =
        if (swipeQueue == null) {
            Modifier
        } else {
            Modifier
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val far = swipe.value >= swipeAt
                            if (far) onSwipe.value?.invoke()
                            swipeScope.launch { swipe.animateTo(0f) }
                        },
                        onDragCancel = { swipeScope.launch { swipe.animateTo(0f) } },
                    ) { change, dx ->
                        change.consume()
                        swipeScope.launch { swipe.snapTo((swipe.value + dx).coerceIn(0f, swipeAt * 1.3f)) }
                    }
                }.graphicsLayer { translationX = swipe.value }
        }

    // Dislikes (Ben 2026-12-02): a disliked song stays in the list, faded, with a small "Disliked" mark
    val me by remember(context) {
        com.github.damontecres.wholphin.services
            .musicService(context)
            .musicMe.state
    }.collectAsState()
    val disliked = song.type == org.jellyfin.sdk.model.api.BaseItemKind.AUDIO && song.id.toString() in me.dislikedIds
    val coverPx = with(LocalDensity.current) { 44.dp.roundToPx() }
    val cover = remember(song.id, withCover) { if (withCover) imageUrlService.musicCover(song, coverPx) else null }
    // Calm U3 (Ben 2026-12-02): a plain song list: the remote's song is a white bar with black words, the playing one
    // has small aqua bars, liked ones a grey heart
    val calm = GlowfinTheme.calm
    var lit by remember { mutableStateOf(false) }
    val litText = calm && lit
    Surface(
        onClick = onClick,
        onLongClick = onMore,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = BenflixColors.Text,
                focusedContainerColor = if (calm) BenflixColors.FocusFill else BenflixColors.FocusRow,
                focusedContentColor = if (calm) BenflixColors.OnFocusFill else BenflixColors.Text,
            ),
        border =
            if (calm) {
                ClickableSurfaceDefaults.border()
            } else {
                ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, BenflixColors.Focus), shape = shape),
                )
            },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .fillMaxWidth()
                .then(swipeMod)
                .onFocusChanged {
                    lit = it.isFocused
                    if (it.isFocused) onFocus?.invoke()
                },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .padding(horizontal = 10.dp, vertical = if (big) 10.dp else 6.dp)
                    .then(if (disliked && !isCurrent) Modifier.graphicsLayer { alpha = 0.5f } else Modifier),
        ) {
            val nameColor =
                when {
                    litText -> BenflixColors.OnFocusFill

                    calm && isCurrent -> BenflixColors.Text

                    // Glowfin (M1): the playing song's name is aqua
                    isCurrent -> com.github.damontecres.wholphin.ui.theme.Glowfin.Aqua

                    dimmed -> BenflixColors.Muted

                    else -> BenflixColors.Text
                }
            if (withCover) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(if (big) 48.dp else 40.dp)) {
                    CoverImage(cover, Modifier.fillMaxSize(), shape = BenflixShapes.Small)
                    if (isCurrent) {
                        Box(Modifier.fillMaxSize().background(Color(0x99000000), BenflixShapes.Small))
                        PlayingBars(isPlaying)
                    }
                }
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.width(28.dp)) {
                    if (isCurrent) {
                        PlayingBars(isPlaying, color = if (litText) BenflixColors.OnFocusFill else null)
                    } else {
                        Text(
                            text = number.toString(),
                            color = if (litText) BenflixColors.OnFocusFill.copy(alpha = .6f) else BenflixColors.Muted,
                            fontSize = if (big) BenflixType.lead else BenflixType.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title.orEmpty(),
                    color = nameColor,
                    fontSize = if (big) BenflixType.rowName else BenflixType.body,
                    fontWeight = if (calm) FontWeight.Medium else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (withCover) {
                    Text(
                        text =
                            song.data.artists
                                ?.joinToString(", ")
                                .orEmpty(),
                        color = if (litText) BenflixColors.OnFocusFill.copy(alpha = .6f) else BenflixColors.Muted,
                        fontSize = BenflixType.small,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (disliked) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    com.github.damontecres.wholphin.ui.components.BenflixIconImage(
                        BenflixIcon.THUMB_DOWN,
                        color = BenflixColors.Warning,
                        size = 16.dp,
                    )
                    Text(
                        "Disliked",
                        color = BenflixColors.Warning,
                        fontSize = BenflixType.small,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            } else if (liked) {
                Image(
                    imageVector = BenflixHeartFilled,
                    contentDescription = "Liked",
                    colorFilter =
                        ColorFilter.tint(
                            when {
                                litText -> BenflixColors.OnFocusFill.copy(alpha = .6f)
                                calm -> BenflixColors.Soft
                                else -> BenflixColors.Music
                            },
                        ),
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = song.songLength(),
                color = if (litText) BenflixColors.OnFocusFill.copy(alpha = .6f) else BenflixColors.Muted,
                fontSize = BenflixType.small,
                fontWeight = if (calm) FontWeight.Normal else FontWeight.SemiBold,
            )
        }
    }
}

/**
 * A pill button on music pages: white while the remote is on it, Play (the main thing to press) with a thin edge.
 * [label] null = just the icon (round).
 */
@Composable
fun MusicButton(
    label: String?,
    icon: BenflixIcon?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    big: Boolean = false,
    filledPlay: Boolean = false,
    filledHeart: Boolean = false,
    /** DT11/DT18: nothing to do yet (an empty playlist's Play): black inside, grey edge and grey words */
    off: Boolean = false,
    /** One of a few choices, and the one that is picked */
    picked: Boolean = false,
    /** How a button that isn't the main one looks, on a page with a colour of its own (Server) */
    plain: Color = BenflixColors.Raised,
) {
    val shape = BenflixShapes.Pill
    val isTv =
        com.github.damontecres.wholphin.ui.touch
            .rememberIsTv()
    // White only while the remote is on it (see ButtonRest)
    val calm = GlowfinTheme.calm
    var hasFocus by remember { mutableStateOf(false) }
    val rest =
        when {
            picked -> pickedAtRest(shape, plain)
            primary -> mainAtRest(shape, plain)
            else -> plainAtRest(plain)
        }
    val fg =
        when {
            off -> if (calm && hasFocus) BenflixColors.OnFocusFill else OFF_WORDS
            hasFocus -> BenflixColors.OnFocusFill
            else -> rest.words
        }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            if (off) {
                ClickableSurfaceDefaults.colors(
                    containerColor = if (calm) Color.Transparent else Color.Black,
                    contentColor = fg,
                    focusedContainerColor = if (calm) BenflixColors.FocusFill else BenflixColors.FocusRow,
                    focusedContentColor = fg,
                )
            } else {
                rest.surfaceColors()
            },
        border =
            if (off) {
                ClickableSurfaceDefaults.border(border = Border(BorderStroke(1.dp, OFF_EDGE), shape = shape))
            } else {
                rest.surfaceBorder(shape)
            },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.onFocusChanged { hasFocus = it.isFocused },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier =
                Modifier
                    // On phones at least 48 x 48 so a finger can't miss it (a leftover from the music build)
                    .then(if (isTv) Modifier else Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp))
                    .padding(
                        horizontal = if (label == null) (if (big) 14.dp else 11.dp) else (if (big) 26.dp else 20.dp),
                        vertical = if (big) 14.dp else 10.dp,
                    ),
        ) {
            val iconSize = if (big) 24.dp else 20.dp
            when {
                filledPlay -> {
                    Image(
                        BenflixPlayFilled,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(fg),
                        modifier = Modifier.size(iconSize),
                    )
                }

                filledHeart -> {
                    Image(
                        BenflixHeartFilled,
                        contentDescription = label ?: "Liked",
                        colorFilter = ColorFilter.tint(if (calm) fg else BenflixColors.Music),
                        modifier = Modifier.size(iconSize),
                    )
                }

                icon != null -> {
                    BenflixIconImage(icon, color = fg, size = iconSize, contentDescription = if (label == null) icon.name else null)
                }
            }
            if (label != null) {
                Text(
                    text = label,
                    color = fg,
                    fontSize = if (big) BenflixType.rowName else BenflixType.body,
                    fontWeight = if (calm) FontWeight.Medium else FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A row name, like on the Movies door */
@Composable
fun MusicRowName(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = BenflixColors.Text,
        fontSize = BenflixType.lead,
        fontWeight = if (GlowfinTheme.calm) FontWeight.Medium else FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** A small capital label in violet, like "MADE FOR YOU · NEW EVERY MORNING" */
@Composable
fun MusicKicker(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = BenflixColors.Music,
) {
    Text(
        text = text.uppercase(),
        color = color,
        fontSize = BenflixType.tag,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.14.em,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * Calm U1 (Ben 2026-12-02 note): playlists and mixes get their own calm cover instead of album art from inside: one
 * deep colour fixed for each playlist (picked from its name, so it never changes), a soft lighter circle, a line icon
 * for the kind (mix, liked, playlist) and the white name. Albums keep their real covers.
 */
@Composable
fun CalmPlaylistCover(
    name: String,
    icon: BenflixIcon,
    modifier: Modifier = Modifier,
    size: Dp = 136.dp,
) {
    val deep = remember(name) { CalmPlaylistColours[(name.lowercase().hashCode() and 0x7fffffff) % CalmPlaylistColours.size] }
    Box(
        modifier
            .clip(BenflixShapes.Card)
            .background(deep)
            .drawBehind {
                drawCircle(
                    color = Color.White.copy(alpha = .09f),
                    radius = this.size.minDimension * .42f,
                    center =
                        androidx.compose.ui.geometry
                            .Offset(this.size.width * .74f, this.size.height * .3f),
                )
            },
    ) {
        BenflixIconImage(
            icon,
            color = Color.White.copy(alpha = .82f),
            size = (size * .2f).coerceIn(16.dp, 30.dp),
            modifier = Modifier.padding(start = size * .09f, top = size * .09f),
        )
        Text(
            text = name,
            color = Color.White,
            fontSize = if (size < 120.dp) BenflixType.tag else BenflixType.small,
            lineHeight = BenflixType.small * 1.15f,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = size * .09f, end = size * .09f, bottom = size * .08f),
        )
    }
}

/** Deep, quiet colours for calm playlist covers (white words read on every one) */
private val CalmPlaylistColours =
    listOf(
        Color(0xFF1D2B4F),
        Color(0xFF173B3F),
        Color(0xFF3A1F3D),
        Color(0xFF3D2A1A),
        Color(0xFF1F3524),
        Color(0xFF2B2550),
        Color(0xFF402028),
        Color(0xFF243440),
    )

/** DT11/DT18: the grey of a button with nothing to do yet */
private val OFF_EDGE = Color(0xFF55575E)
private val OFF_WORDS = Color(0xFF8C8E95)
