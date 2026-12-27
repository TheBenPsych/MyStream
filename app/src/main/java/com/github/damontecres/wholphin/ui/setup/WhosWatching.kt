package com.github.damontecres.wholphin.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.ui.BenflixIntroState
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.QuietLook
import com.github.damontecres.wholphin.ui.toServerString
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.itemsIndexed

/*
 * Who's watching (Ben 2026-12-27, "elegant"): one sentence, everyone's picture under it, and the page takes the color of
 * the picture the remote is on. "Someone new" is the last circle. It never says what anyone has been watching: Ben
 * doesn't want everybody to see that.
 */

/** What Who's watching can do */
internal class WhoActions(
    val open: (JellyfinUser) -> Unit,
    val openKids: (JellyfinUser) -> Unit,
    val someoneNew: () -> Unit,
    val together: () -> Unit,
    val remove: (JellyfinUser) -> Unit,
    /** A profile picture was picked (null = automatic). Saved to their Jellyfin account so it follows them. */
    val pickPicture: (JellyfinUser, Int?) -> Unit,
)

/** One circle of the page */
private class Seat(
    val key: String,
    val name: String,
    /** The color behind their picture; null for Someone new */
    val backdrop: Color?,
    val onHold: (() -> Unit)? = null,
    val onOpen: () -> Unit,
    val picture: @Composable (Modifier) -> Unit,
)

@Composable
internal fun WhosWatching(
    users: List<JellyfinUserAndImage>,
    /** Whose saved sign-in the Kids circle borrows; null for no Kids circle */
    kidsUser: JellyfinUser?,
    currentUser: JellyfinUser?,
    /** The start-up logo is still gliding into its place on this page */
    introRunning: Boolean,
    canWatchTogether: Boolean,
    actions: WhoActions,
    modifier: Modifier = Modifier,
    message: @Composable BoxScope.() -> Unit = {},
) {
    AvatarChoices.init(LocalContext.current)
    val isTv = rememberIsTv()
    var holding by remember { mutableStateOf<JellyfinUserAndImage?>(null) }
    var pickPictureFor by remember { mutableStateOf<JellyfinUserAndImage?>(null) }
    val kidsName = stringResource(R.string.kids_profile)
    val seats =
        buildList {
            users.forEach { user -> add(seatOf(user, onHold = { holding = user }, onOpen = { actions.open(user.user) })) }
            if (kidsUser != null) {
                add(
                    Seat("kids", kidsName, ProfilePicture.KIDS.backdrop, onOpen = { actions.openKids(kidsUser) }) { room ->
                        ProfilePictureImage(ProfilePicture.KIDS, contentDescription = null, modifier = room)
                    },
                )
            }
            add(
                Seat("new", "Someone new", null, onOpen = actions.someoneNew) { room ->
                    Box(room.background(QuietLook.Raised), contentAlignment = Alignment.Center) {
                        BenflixIconImage(BenflixIcon.PLUS, color = QuietLook.Words, size = 44.dp)
                    }
                },
            )
        }
    // The remote starts on whoever watched last
    val start = remember { users.indexOfFirst { it.user.id == currentUser?.id }.coerceAtLeast(0) }
    var lit by remember { mutableStateOf(seats[start].key) }
    val backdrop = (seats.firstOrNull { it.key == lit } ?: seats.first()).backdrop
    val sweep = rememberSweep(waiting = introRunning)
    QuietPage(
        color =
            when {
                !isTv -> QuietLook.Night
                backdrop == null -> QuietLook.Plum
                else -> QuietLook.page(backdrop)
            },
        // The start-up logo glides into this one, so this one stays hidden until it lands
        logoModifier =
            Modifier
                .onGloballyPositioned { BenflixIntroState.whoLogo = it.boundsInWindow() }
                .graphicsLayer { alpha = if (introRunning) 0f else 1f },
        markModifier = Modifier.onGloballyPositioned { BenflixIntroState.whoMark = it.boundsInWindow() },
        modifier = modifier,
    ) {
        if (isTv) {
            SweepLines(
                sweep = sweep,
                picture = backdrop ?: QuietLook.Plum,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp)
                        .fillMaxWidth()
                        .height(155.dp),
            )
            Box(Modifier.fillMaxSize().withTheSweep(sweep)) {
                QuietHeadline(stringResource(R.string.select_user), Modifier.padding(start = QUIET_SIDE, top = 100.dp))
                SeatRow(seats, start, onLit = { lit = it.key }, modifier = Modifier.padding(top = SEATS_TOP))
                if (canWatchTogether) {
                    QuietButton(
                        label = "Watching together",
                        modifier = Modifier.padding(start = QUIET_SIDE, top = BUTTONS_TOP),
                        onClick = actions.together,
                    )
                }
            }
        } else {
            PhoneSeats(
                headline = stringResource(R.string.select_user),
                line = null,
                seats = seats,
                ticked = null,
                sweep = sweep,
                buttons =
                    if (canWatchTogether) {
                        { QuietButton("Watching together", onClick = actions.together) }
                    } else {
                        null
                    },
            )
        }
        message()
    }
    holding?.let { user ->
        HoldMenu(
            user = user,
            onPicture = { pickPictureFor = user },
            actions = actions,
            onClose = { holding = null },
        )
    }
    pickPictureFor?.let { user ->
        AvatarPickerDialog(
            userId = user.user.id,
            onPick = { index -> actions.pickPicture(user.user, index) },
            onDismissRequest = { pickPictureFor = null },
        )
    }
}

/**
 * Watching together (Ben 2026-12-27): tick everyone on the couch, then Home opens on What fits tonight with things none
 * of you have watched. [onFind] gets them in the order of the page.
 */
@Composable
internal fun WatchingTogether(
    grownUps: List<JellyfinUserAndImage>,
    currentUser: JellyfinUser?,
    onFind: (List<JellyfinUserAndImage>) -> Unit,
    onAlone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isTv = rememberIsTv()
    var ticked by remember {
        mutableStateOf(
            setOfNotNull(
                currentUser?.id?.toString()?.takeIf { id ->
                    grownUps.any {
                        it.user.id.toString() ==
                            id
                    }
                },
            ),
        )
    }
    val seats =
        grownUps.map { user ->
            val key = user.user.id.toString()
            seatOf(user, onHold = null, onOpen = { ticked = if (key in ticked) ticked - key else ticked + key })
        }
    var lit by remember { mutableStateOf(seats.firstOrNull()?.key) }
    val backdrop = seats.firstOrNull { it.key == lit }?.backdrop
    val headline = "Who's on the couch?"
    val line = "You'll only see things none of you have watched."
    val find = { onFind(grownUps.filter { it.user.id.toString() in ticked }) }
    val enough = ticked.size > 1
    BackHandler(onBack = onAlone)
    QuietPage(if (isTv && backdrop != null) QuietLook.page(backdrop) else QuietLook.Night, modifier) {
        if (isTv) {
            QuietHeadline(headline, Modifier.padding(start = QUIET_SIDE, top = 76.dp))
            QuietLine(line, Modifier.padding(start = QUIET_SIDE, top = 130.dp))
            SeatRow(seats, 0, onLit = { lit = it.key }, ticked = ticked, modifier = Modifier.padding(top = SEATS_TOP))
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = QUIET_SIDE, top = BUTTONS_TOP),
            ) {
                QuietButton("Find something", enabled = enough, onClick = find)
                QuietButton("Just one of us", onClick = onAlone)
            }
        } else {
            PhoneSeats(
                headline = headline,
                line = line,
                seats = seats,
                ticked = ticked,
                sweep = null,
                buttons = {
                    QuietButton("Find something", main = true, enabled = enough, onClick = find)
                    QuietButton("Just one of us", onClick = onAlone)
                },
            )
        }
    }
}

private fun seatOf(
    user: JellyfinUserAndImage,
    onHold: (() -> Unit)?,
    onOpen: () -> Unit,
): Seat {
    val id = user.user.id
    val name = user.user.name
    return Seat(
        key = id.toString(),
        name = name ?: id.toServerString(),
        backdrop = ProfilePicture.shown(id, name).backdrop,
        onHold = onHold,
        onOpen = onOpen,
    ) { room -> UserIconCardImage(id = id, name = name, imageUrl = user.imageUrl, modifier = room) }
}

/** A TV: everyone in one row, which slides when there are more people than fit */
@Composable
private fun SeatRow(
    seats: List<Seat>,
    start: Int,
    onLit: (Seat) -> Unit,
    modifier: Modifier = Modifier,
    ticked: Set<String>? = null,
) {
    val row = remember { FocusRequester() }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { row.requestFocusWhenReady() }
    LazyRow(
        state = rememberLazyListState(initialFirstVisibleItemIndex = (start - SEATS_BEFORE).coerceAtLeast(0)),
        horizontalArrangement = Arrangement.spacedBy(27.dp),
        // (room for the lit one, which is bigger)
        contentPadding = PaddingValues(horizontal = QUIET_SIDE, vertical = SEAT_ROOM),
        modifier = modifier.fillMaxWidth().focusRestorer(first).focusRequester(row),
    ) {
        itemsIndexed(seats, key = { _, seat -> seat.key }) { at, seat ->
            Face(
                seat = seat,
                size = 122.dp,
                ticked = ticked?.contains(seat.key),
                onLit = { onLit(seat) },
                modifier = if (at == start) Modifier.focusRequester(first) else Modifier,
            )
        }
    }
}

/** A phone or tablet: two big circles to a row (four on a tablet) and the buttons at the bottom. A tap opens. */
@Composable
private fun PhoneSeats(
    headline: String,
    line: String?,
    seats: List<Seat>,
    ticked: Set<String>?,
    /** The five lines run between the logo and the sentence; null for a page without them */
    sweep: (() -> Float)?,
    buttons: (@Composable () -> Unit)?,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val across = if (maxWidth >= 600.dp) 4 else 2
        // On its side a phone has no room for the lines, or for buttons that stay put
        val low = maxHeight < 500.dp
        val lines = sweep != null && !low
        if (sweep != null && !low) {
            SweepLines(sweep, picture = null, modifier = Modifier.padding(top = 50.dp).fillMaxWidth().height(56.dp))
        }
        val buttonColumn: @Composable () -> Unit = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = QUIET_PHONE_SIDE, vertical = 18.dp).widthIn(max = 460.dp),
            ) {
                buttons?.invoke()
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = if (lines) 108.dp else 60.dp)
                    .then(if (sweep != null) Modifier.withTheSweep(sweep) else Modifier)
                    .navigationBarsPadding(),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = QUIET_PHONE_SIDE).padding(top = 8.dp, bottom = 26.dp)) {
                    QuietHeadline(headline)
                    if (line != null) QuietLine(line, Modifier.padding(top = 8.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    seats.chunked(across).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(43.dp)) {
                            row.forEach { Face(seat = it, size = 128.dp, ticked = ticked?.contains(it.key)) }
                            // (a last row that isn't full keeps its places)
                            repeat(across - row.size) { Box(Modifier.width(128.dp)) }
                        }
                    }
                }
                Box(Modifier.height(20.dp))
                if (low) buttonColumn()
            }
            if (!low) buttonColumn()
        }
    }
}

/** One person: their picture and their name. The one the remote is on is bigger with a white ring. */
@Composable
private fun Face(
    seat: Seat,
    size: Dp,
    /** On the couch or not; null on Who's watching */
    ticked: Boolean?,
    modifier: Modifier = Modifier,
    onLit: () -> Unit = {},
) {
    val isTv = rememberIsTv()
    val presses = remember { MutableInteractionSource() }
    val focused by presses.collectIsFocusedAsState()
    val lit = focused && isTv
    val grown = animateFloatAsState(if (lit) LIT_SIZE else 1f, BenflixMotion.enter(), label = "face")
    val strong =
        when {
            lit || ticked == true -> 1f
            ticked == false -> UNTICKED
            isTv -> RESTING
            else -> 1f
        }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(size)) {
        Box(
            Modifier.size(size).graphicsLayer {
                scaleX = grown.value
                scaleY = grown.value
                alpha = strong
            },
        ) {
            Surface(
                onClick = seat.onOpen,
                onLongClick = seat.onHold,
                interactionSource = presses,
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        pressedContainerColor = Color.Transparent,
                    ),
                border =
                    ClickableSurfaceDefaults.border(
                        focusedBorder =
                            if (isTv) Border(BorderStroke(3.dp, QuietLook.Words), inset = (-3).dp, shape = CircleShape) else Border.None,
                    ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
                modifier = modifier.size(size).onFocusChanged { if (it.isFocused) onLit() },
            ) {
                seat.picture(Modifier.fillMaxSize().clip(CircleShape))
            }
            if (ticked == true) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 2.dp, bottom = 2.dp)
                            .size(34.dp)
                            .background(Glowfin.Aqua, CircleShape),
                ) {
                    BenflixIconImage(BenflixIcon.CHECK, color = QuietLook.Ink, size = 18.dp, contentDescription = "On the couch")
                }
            }
        }
        Text(
            text = seat.name,
            color = if (lit || !isTv || ticked == true) QuietLook.Words else QuietLook.Soft,
            fontSize = QuietLook.name,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .padding(top = if (isTv) 14.dp else 10.dp)
                    // (a name may be a little wider than its picture)
                    .requiredWidth(size + 24.dp)
                    // It moves down for the bigger picture
                    .graphicsLayer { translationY = (grown.value - 1f) / (LIT_SIZE - 1f) * NAME_DOWN.toPx() },
        )
    }
}

/** Hold OK (or press and hold) on a picture: change it, open it, or take the person off this device */
@Composable
private fun HoldMenu(
    user: JellyfinUserAndImage,
    onPicture: () -> Unit,
    actions: WhoActions,
    onClose: () -> Unit,
) {
    DialogPopup(
        showDialog = true,
        title = user.user.name ?: user.user.id.toServerString(),
        dialogItems =
            buildList {
                add(DialogItem(stringResource(R.string.change_picture), R.string.fa_user) { onPicture() })
                add(
                    DialogItem(stringResource(R.string.switch_user), R.string.fa_arrow_left_arrow_right) { actions.open(user.user) },
                )
                if (user.known) {
                    add(
                        DialogItem(stringResource(R.string.delete), BenflixIcon.TRASH.vector, BenflixColors.Problem) {
                            actions.remove(user.user)
                        },
                    )
                }
            },
        onDismissRequest = onClose,
        dismissOnClick = true,
        waitToLoad = true,
        properties = DialogProperties(),
    )
}

private const val LIT_SIZE = 1.13f
private const val RESTING = .86f
private const val UNTICKED = .6f
private const val SEATS_BEFORE = 2
private val NAME_DOWN = 5.dp

/** Room above and under the pictures in their row, and where that row and the buttons start */
private val SEAT_ROOM = 14.dp
private val SEATS_TOP = 182.dp
private val BUTTONS_TOP = 412.dp
