package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.toSubtitleStyle
import com.github.damontecres.wholphin.ui.setup.AvatarChoices
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.ui.setup.ProfilePictureImage
import com.github.damontecres.wholphin.ui.setup.QUIET_PHONE_SIDE
import com.github.damontecres.wholphin.ui.setup.QUIET_SIDE
import com.github.damontecres.wholphin.ui.setup.QuietButton
import com.github.damontecres.wholphin.ui.setup.QuietHeadline
import com.github.damontecres.wholphin.ui.setup.QuietLine
import com.github.damontecres.wholphin.ui.setup.QuietPage
import com.github.damontecres.wholphin.ui.setup.requestFocusWhenReady
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.QuietLook
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.SubtitlePlaybackMode

/*
 * The welcome (Ben 2026-12-27): three short pages the first time someone new opens Glowfin, on top of Home. Pick your
 * picture, pick a few you love, words on the screen, and you're all set. Every page has Skip. FirstRunGate decides who
 * is new; Kids and anyone who used Glowfin before never see it. The browser's are in server/web/js/welcome.js.
 */

private enum class WelcomePage { PICTURE, LOVE, WORDS, DONE }

@Composable
internal fun WelcomePages(
    newcomer: Newcomer,
    onDone: () -> Unit,
    viewModel: WelcomeViewModel = hiltViewModel(),
) {
    AvatarChoices.init(LocalContext.current)
    val before = remember { ProfilePicture.shown(newcomer.user.id, newcomer.user.name) }
    var at by remember { mutableIntStateOf(0) }
    var picture by remember { mutableStateOf(before) }
    var loved by remember { mutableStateOf(emptySet<UUID>()) }
    LaunchedEffect(Unit) { viewModel.begin(newcomer) }
    val next: () -> Unit = { at++ }
    // (the dialog keeps Back: it goes a page back, and a first page has nothing behind it)
    Dialog(
        onDismissRequest = { if (at > 0) at-- },
        properties =
            DialogProperties(
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
    ) {
        // (a server with nothing on it yet has nothing to love)
        val covers by viewModel.covers.collectAsState()
        val pages = remember(covers?.isEmpty()) { WelcomePage.entries.filter { it != WelcomePage.LOVE || covers?.isEmpty() != true } }
        val page = pages[at.coerceAtMost(pages.lastIndex)]
        QuietPage(
            color = QuietLook.page(picture.backdrop),
            corner = if (page == WelcomePage.DONE) null else "${at + 1} of ${pages.lastIndex}",
        ) {
            when (page) {
                WelcomePage.PICTURE -> {
                    PicturePage(
                        picture = picture,
                        onLit = { picture = it },
                        onNext = {
                            viewModel.savePicture(newcomer, picture)
                            next()
                        },
                        onSkip = {
                            picture = before
                            next()
                        },
                    )
                }

                WelcomePage.LOVE -> {
                    LovePage(
                        covers = covers,
                        loved = loved,
                        onLove = { loved = if (it in loved) loved - it else loved + it },
                        onNext = {
                            viewModel.love(newcomer, loved)
                            next()
                        },
                        onSkip = {
                            loved = emptySet()
                            next()
                        },
                    )
                }

                WelcomePage.WORDS -> {
                    val look by viewModel.subtitles.collectAsState(null)
                    WordsPage(
                        look = look,
                        onPick = {
                            viewModel.words(it)
                            next()
                        },
                        onSkip = next,
                    )
                }

                WelcomePage.DONE -> {
                    val waiting by viewModel.waiting.collectAsState()
                    LaunchedEffect(Unit) { viewModel.finish(newcomer, loved) }
                    DonePage(newcomer.user.name.orEmpty(), picture, waiting, onDone)
                }
            }
        }
    }
}

/** The words and the buttons at the left on a TV with [side] beside them; under each other on a phone */
@Composable
private fun BoxScope.TwoSides(
    headline: String,
    line: String?,
    onSkip: () -> Unit,
    onNext: (() -> Unit)?,
    under: (@Composable () -> Unit)? = null,
    side: @Composable (Modifier) -> Unit,
) {
    if (rememberIsTv()) {
        Column(Modifier.padding(start = QUIET_SIDE, top = 88.dp).width(290.dp)) {
            QuietHeadline(headline)
            if (line != null) QuietLine(line, Modifier.padding(top = 12.dp))
            Box(Modifier.padding(top = 18.dp)) { under?.invoke() }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = QUIET_SIDE, bottom = 34.dp),
        ) {
            if (onNext != null) QuietButton("Next", onClick = onNext)
            QuietButton("Skip", onClick = onSkip)
        }
        side(Modifier.align(Alignment.TopEnd).padding(top = 62.dp))
        return
    }
    Column(
        Modifier
            .align(Alignment.TopCenter)
            .widthIn(max = PHONE_WIDTH)
            .fillMaxSize()
            .padding(top = 60.dp)
            .navigationBarsPadding(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = QUIET_PHONE_SIDE)) {
            Column(Modifier.weight(1f).padding(top = 8.dp)) {
                QuietHeadline(headline)
                if (line != null) QuietLine(line, Modifier.padding(top = 8.dp))
            }
            under?.invoke()
        }
        side(Modifier.weight(1f).fillMaxWidth().padding(top = 18.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = QUIET_PHONE_SIDE, vertical = 18.dp),
        ) {
            QuietButton("Skip", Modifier.weight(1f), onClick = onSkip)
            if (onNext != null) QuietButton("Next", Modifier.weight(NEXT_WIDER), main = true, onClick = onNext)
        }
    }
}

/** On a TV the page and the big picture follow the remote, and OK takes the one it is on. A phone taps, then Next. */
@Composable
private fun BoxScope.PicturePage(
    picture: ProfilePicture,
    onLit: (ProfilePicture) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val isTv = rememberIsTv()
    val pictures = ProfilePicture.entries
    val start = remember { pictures.indexOf(picture).coerceAtLeast(0) }
    val state = rememberLazyGridState(initialFirstVisibleItemIndex = if (isTv) (start - ACROSS_FACES).coerceAtLeast(0) else 0)
    val first = remember { FocusRequester() }
    if (isTv) LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    TwoSides(
        headline = "Pick your picture",
        line = null,
        onSkip = onSkip,
        onNext = onNext,
        under = { ProfilePictureImage(picture, contentDescription = null, modifier = Modifier.size(if (isTv) 150.dp else 92.dp)) },
    ) { room ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (isTv) ACROSS_FACES else 4),
            state = state,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = if (isTv) PaddingValues(30.dp) else PaddingValues(horizontal = QUIET_PHONE_SIDE, vertical = 8.dp),
            modifier = if (isTv) room.width(584.dp).fillMaxHeight().focusRestorer(first) else room,
        ) {
            itemsIndexed(pictures, key = { _, it -> it.number }) { at, it ->
                Pickable(
                    round = true,
                    ringed = !isTv && it == picture,
                    onClick = { if (isTv) onNext() else onLit(it) },
                    modifier =
                        Modifier
                            .aspectRatio(1f)
                            .then(if (at == start) Modifier.focusRequester(first) else Modifier)
                            .onFocusChanged { state -> if (isTv && state.isFocused) onLit(it) },
                ) {
                    ProfilePictureImage(it, contentDescription = it.title, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun BoxScope.LovePage(
    covers: List<WelcomeCover>?,
    loved: Set<UUID>,
    onLove: (UUID) -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    val isTv = rememberIsTv()
    val first = remember { FocusRequester() }
    if (isTv && !covers.isNullOrEmpty()) LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    TwoSides(
        headline = "Pick a few you love",
        line = "Home starts with more like these, and so does Requests.",
        onSkip = onSkip,
        onNext = onNext,
    ) { room ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (isTv) 6 else 3),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = if (isTv) PaddingValues(26.dp) else PaddingValues(horizontal = QUIET_PHONE_SIDE, vertical = 8.dp),
            modifier = if (isTv) room.width(626.dp).fillMaxHeight().focusRestorer(first) else room,
        ) {
            itemsIndexed(covers.orEmpty(), key = { _, it -> it.id }) { at, it ->
                Pickable(
                    round = false,
                    ringed = false,
                    onClick = { onLove(it.id) },
                    modifier =
                        Modifier
                            .aspectRatio(COVER_SHAPE)
                            .then(if (at == 0) Modifier.focusRequester(first) else Modifier),
                ) {
                    Cover(it, Modifier.fillMaxSize())
                    if (it.id in loved) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier =
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .size(28.dp)
                                    .background(Glowfin.Aqua, CircleShape),
                        ) {
                            BenflixIconImage(BenflixIcon.CHECK, color = QuietLook.Ink, size = 15.dp, contentDescription = "Picked")
                        }
                    }
                }
            }
        }
    }
}

private class WordsChoice(
    val mode: SubtitlePlaybackMode,
    val name: String,
    val line: String,
)

private val wordsChoices =
    listOf(
        WordsChoice(SubtitlePlaybackMode.SMART, "Only when needed", "Other languages and signs"),
        WordsChoice(SubtitlePlaybackMode.ALWAYS, "Always", "Every movie and show"),
        WordsChoice(SubtitlePlaybackMode.NONE, "Never", "You can still turn them on"),
    )

@Composable
private fun BoxScope.WordsPage(
    look: SubtitlePreferences?,
    onPick: (SubtitlePlaybackMode) -> Unit,
    onSkip: () -> Unit,
) {
    val isTv = rememberIsTv()
    val first = remember { FocusRequester() }
    var lit by remember { mutableStateOf(SubtitlePlaybackMode.SMART) }
    if (isTv) LaunchedEffect(Unit) { first.requestFocusWhenReady() }
    val choices: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            wordsChoices.forEachIndexed { at, choice ->
                WordsButton(
                    choice = choice,
                    onClick = { onPick(choice.mode) },
                    modifier =
                        Modifier
                            .then(if (at == 0) Modifier.focusRequester(first) else Modifier)
                            .onFocusChanged { if (it.isFocused) lit = choice.mode },
                )
            }
        }
    }
    TwoSides(
        headline = "Words on the screen?",
        line = null,
        onSkip = onSkip,
        onNext = null,
        under = if (isTv) choices else null,
    ) { room ->
        val note = "This is how it looks. Change it any time in Settings."
        if (isTv) {
            Column(room.padding(top = 30.dp).width(588.dp)) {
                Scene(look, words = lit != SubtitlePlaybackMode.NONE)
                QuietLine(note, Modifier.padding(top = 14.dp))
            }
        } else {
            Column(room.verticalScroll(rememberScrollState()).padding(horizontal = QUIET_PHONE_SIDE)) {
                choices()
                Box(Modifier.height(22.dp))
                Scene(look, words = true)
                QuietLine(note, Modifier.padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun WordsButton(
    choice: WordsChoice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = QuietLook.Raised,
                contentColor = QuietLook.Words,
                focusedContainerColor = QuietLook.Words,
                focusedContentColor = QuietLook.Ink,
                pressedContainerColor = QuietLook.Soft,
                pressedContentColor = QuietLook.Ink,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(choice.name, fontSize = QuietLook.name, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(choice.line, fontSize = BenflixType.body, maxLines = 1)
        }
    }
}

/** A still with a line under it, drawn the way the player draws this person's subtitles */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun Scene(
    look: SubtitlePreferences?,
    words: Boolean,
) {
    Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(BenflixShapes.Card)) {
        Image(
            painter = painterResource(R.drawable.welcome_words),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (words && look != null) {
            AndroidView(
                factory = { SubtitleView(it) },
                update = {
                    it.setStyle(look.toSubtitleStyle(it.context))
                    // (as big for this small picture as the player's are for the whole screen)
                    it.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * SCENE_WORDS)
                    it.setCues(listOf(Cue.Builder().setText("Is anyone still keeping the light?").build()))
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun BoxScope.DonePage(
    name: String,
    picture: ProfilePicture,
    waiting: List<WelcomeCover>,
    onHome: () -> Unit,
) {
    val isTv = rememberIsTv()
    val home = remember { FocusRequester() }
    if (isTv) LaunchedEffect(Unit) { home.requestFocusWhenReady() }
    val side = if (isTv) QUIET_SIDE else QUIET_PHONE_SIDE
    Column(
        Modifier
            .align(if (isTv) Alignment.TopStart else Alignment.TopCenter)
            .then(if (isTv) Modifier else Modifier.widthIn(max = PHONE_WIDTH))
            .padding(start = side, end = side, top = 92.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfilePictureImage(picture, contentDescription = null, modifier = Modifier.size(if (isTv) 104.dp else 76.dp))
            Column(Modifier.padding(start = if (isTv) 28.dp else 18.dp)) {
                QuietHeadline("You're all set, $name")
                if (waiting.isNotEmpty()) QuietLine("These are waiting on your Home.", Modifier.padding(top = 6.dp))
            }
        }
        val across = if (isTv) 7 else 3
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 36.dp)) {
            waiting.take(if (isTv) 7 else 6).chunked(across).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(if (isTv) 17.dp else 12.dp)) {
                    row.forEach { Cover(it, Modifier.weight(1f).aspectRatio(COVER_SHAPE).clip(BenflixShapes.Card)) }
                    repeat(across - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
    QuietButton(
        label = "Open Home",
        main = true,
        onClick = onHome,
        modifier =
            Modifier
                .align(if (isTv) Alignment.BottomStart else Alignment.BottomCenter)
                .then(if (isTv) Modifier else Modifier.widthIn(max = PHONE_WIDTH).navigationBarsPadding())
                .padding(start = side, end = side, bottom = if (isTv) 34.dp else 18.dp)
                .focusRequester(home),
    )
}

@Composable
private fun Cover(
    cover: WelcomeCover,
    modifier: Modifier,
) {
    AsyncImage(
        model = cover.url,
        contentDescription = cover.name,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(QuietLook.Raised),
    )
}

/** A picture to pick: a little bigger with a white ring while the remote is on it */
@Composable
private fun Pickable(
    round: Boolean,
    /** A ring that stays, on a phone's picked one */
    ringed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val presses = remember { MutableInteractionSource() }
    val focused by presses.collectIsFocusedAsState()
    val lit = focused && rememberIsTv()
    val shape = if (round) CircleShape else BenflixShapes.Card
    val ring = Border(BorderStroke(3.dp, QuietLook.Words), inset = if (round) (-5).dp else 0.dp, shape = shape)
    Surface(
        onClick = onClick,
        interactionSource = presses,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
        border =
            ClickableSurfaceDefaults.border(
                border = if (ringed) ring else Border.None,
                focusedBorder = if (lit || ringed) ring else Border.None,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (lit) LIT_SIZE else 1f, pressedScale = 1f),
        modifier = modifier,
        content = content,
    )
}

private const val ACROSS_FACES = 5
private const val COVER_SHAPE = 2 / 3f
private const val LIT_SIZE = 1.08f
private const val NEXT_WIDER = 2f
private const val SCENE_WORDS = 1.25f
private val PHONE_WIDTH = 520.dp
