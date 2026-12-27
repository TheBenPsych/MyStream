package com.github.damontecres.wholphin.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.discover.CALM_YELLOW
import com.github.damontecres.wholphin.ui.main.LineSurface
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.Surface

/*
 * Light Trails, the TV's lists (Settings, Server, Help, Update, Scores; Ben approved 2026-12-23): the groups on the
 * left, one list, and one fixed place at the bottom that explains the row you are on and holds its choices. Rows never
 * grow, so nothing moves while you pass them. Right (or OK) goes to the choices, Up, Left or Back returns to the row.
 */

/** One choice at the bottom */
class BoardAct(
    val words: String,
    /** The choice that is on now */
    val picked: Boolean = false,
    /** The remote stays on it after a press (minus and plus) */
    val stays: Boolean = false,
    val onClick: () -> Unit,
)

/** What the place at the bottom shows */
class FootLine(
    val title: String,
    val words: String?,
    val acts: List<BoardAct> = emptyList(),
    /** The row it belongs to, where the remote goes back to */
    val row: FocusRequester? = null,
)

/** The fixed place at the bottom, as the rows see it */
class BoardFoot {
    var line by mutableStateOf<FootLine?>(null)
        private set
    private var owner: Any? = null

    /** The first choice, or the one that is on now */
    val acts = FocusRequester()

    /** The row [who] is what the remote is on (or was on last): the bottom is about it until another row says so */
    fun follow(
        who: Any,
        lit: Boolean,
        now: () -> FootLine,
    ) {
        if (lit) owner = who
        if (owner === who) line = now()
    }

    fun toActs(): Boolean = line?.acts?.isNotEmpty() == true && acts.tryRequestFocus()
}

/** Set around a TV list: a setting row is then one line tall and explains itself at the bottom */
val LocalBoardFoot = compositionLocalOf<BoardFoot?> { null }

/** Right goes where [go] sends the remote. False = nothing there, the remote moves as usual. */
fun Modifier.toTheRight(go: () -> Boolean): Modifier =
    onPreviewKeyEvent { it.key == Key.DirectionRight && it.type == KeyEventType.KeyDown && go() }

/** The page: [groups] on the left (null = none, and the list is half as wide with [picture] beside it), [list], the bottom */
@Composable
fun ListBoard(
    foot: BoardFoot,
    modifier: Modifier = Modifier,
    groups: (@Composable ColumnScope.() -> Unit)? = null,
    picture: SectionArt? = null,
    list: @Composable () -> Unit,
) {
    var onActs by remember { mutableStateOf(false) }
    BackHandler(enabled = onActs) { foot.line?.row?.tryRequestFocus() }
    Column(modifier.fillMaxSize().padding(horizontal = BenflixSpace.tvEdge)) {
        CompositionLocalProvider(LocalBoardFoot provides foot) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                if (groups != null) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier =
                            Modifier
                                .width(GROUPS_WIDE)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .focusRestorer()
                                .focusGroup(),
                        content = groups,
                    )
                }
                Box(Modifier.padding(start = if (groups != null) 20.dp else 0.dp).weight(1f).fillMaxHeight()) {
                    list()
                }
                if (picture != null) {
                    SectionPicture(picture, Modifier.padding(start = 24.dp).weight(1f).fillMaxHeight())
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(BenflixColors.Line))
        OwnPart { FootStrip(foot, Modifier.onFocusChanged { onActs = it.hasFocus }) }
    }
}

@Composable
private fun FootStrip(
    foot: BoardFoot,
    modifier: Modifier,
) {
    val line = foot.line
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        modifier = modifier.fillMaxWidth().height(STRIP_TALL),
    ) {
        if (line == null) return@Row
        Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
            Text(
                text = line.title,
                fontSize = BenflixType.rowName,
                fontWeight = FontWeight.Medium,
                color = BenflixColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!line.words.isNullOrBlank()) {
                Text(
                    text = line.words,
                    fontSize = BenflixType.small,
                    lineHeight = BenflixType.small * 1.4f,
                    color = BenflixColors.Soft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val back = line.row ?: FocusRequester.Default
        val first = line.acts.indexOfFirst { it.picked }.coerceAtLeast(0)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.focusProperties { up = back }.focusGroup(),
        ) {
            line.acts.forEachIndexed { i, act ->
                LineSurface(
                    background = BenflixColors.Raised,
                    words = BenflixColors.Text,
                    onClick = {
                        if (!act.stays) line.row?.tryRequestFocus()
                        act.onClick()
                    },
                    onLongClick = null,
                    modifier =
                        Modifier
                            .height(BUTTON_TALL)
                            .focusProperties {
                                up = back
                                if (i == 0) left = back
                            }.then(if (i == first) Modifier.focusRequester(foot.acts) else Modifier),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                    ) {
                        if (act.picked) {
                            val own = LocalContentColor.current
                            BenflixIconImage(
                                BenflixIcon.CHECK,
                                color = if (own == BenflixColors.OnFocusFill) own else Glowfin.Aqua,
                                size = 14.dp,
                            )
                        }
                        Text(act.words, fontSize = BenflixType.small, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** True when [words] fit side by side at the bottom, next to the explaining words */
fun fitsAtTheBottom(words: List<String>): Boolean = words.sumOf { it.length * LETTER_WIDE + BUTTON_EDGES } <= BUTTONS_WIDE

/** A group's name at the left; the one the remote is in has the aqua mark */
@Composable
fun GroupWord(
    name: String,
    count: Int?,
    hot: Boolean,
    here: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    /** What the bottom says while the remote is on it */
    explain: String? = null,
) {
    val foot = LocalBoardFoot.current
    val who = remember { Any() }
    LineSurface(
        background = Color.Transparent,
        words = if (here) BenflixColors.Text else BenflixColors.Muted,
        onClick = onClick,
        onLongClick = null,
        modifier =
            modifier
                .onFocusChanged { if (it.isFocused && explain != null) foot?.follow(who, true) { FootLine(name, explain) } }
                .fillMaxWidth()
                .height(GROUP_TALL),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(end = 12.dp)) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .background(if (here) Glowfin.Aqua else Color.Transparent, BenflixShapes.Small),
            )
            Text(
                text = name,
                fontSize = BenflixType.body,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 9.dp).weight(1f),
            )
            if (count != null) {
                // (on the lit white row the amber is too light to read)
                val own = LocalContentColor.current
                Text(
                    text = count.toString(),
                    fontSize = BenflixType.small,
                    color = if (hot && own != BenflixColors.OnFocusFill) CALM_YELLOW else own.copy(alpha = .7f),
                    maxLines = 1,
                )
            }
        }
    }
}

/** A group's small grey name inside the list */
@Composable
fun BoardHead(name: String) {
    Text(
        text = name,
        fontSize = BenflixType.small,
        color = BenflixColors.Muted,
        maxLines = 1,
        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp),
    )
}

/**
 * One row: a small picture if it has one, its name, a few grey words, and what it is set to on the right. What it does
 * and its choices are at the bottom while the remote is on it.
 */
@Composable
fun BoardRow(
    title: String,
    value: String?,
    explain: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    acts: List<BoardAct> = emptyList(),
    /** This row needs you: its name and value are amber */
    hot: Boolean = false,
    hotColor: Color = CALM_YELLOW,
    side: String? = null,
    /** OK goes down to the choices instead of doing something itself */
    choose: Boolean = false,
    lead: (@Composable () -> Unit)? = null,
) {
    val foot = LocalBoardFoot.current
    // (.value, not `by`: read here, so the row is told when the remote comes; a read inside SideEffect isn't followed)
    val lit = interactionSource.collectIsFocusedAsState().value
    val mine = remember { FocusRequester() }
    val who = remember { Any() }
    SideEffect { foot?.follow(who, lit) { FootLine(title, explain, acts, mine) } }
    val words = if (hot) hotColor else BenflixColors.Text
    Surface(
        onClick = { if (!choose || foot?.toActs() != true) onClick() },
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Small),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                contentColor = words,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
                pressedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier =
            modifier
                .fillMaxWidth()
                .height(ROW_TALL)
                .focusRequester(mine)
                .toTheRight { foot != null && lit && foot.toActs() },
    ) {
        val own = LocalContentColor.current
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        ) {
            lead?.invoke()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = title,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (side != null) {
                    Text(side, fontSize = BenflixType.small, color = own.copy(alpha = .6f), maxLines = 1, softWrap = false)
                }
            }
            if (!value.isNullOrBlank()) {
                Text(
                    text = value,
                    fontSize = BenflixType.small,
                    color = if (hot) own else own.copy(alpha = .75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = VALUE_WIDE),
                )
            }
        }
    }
}

private val GROUPS_WIDE = 184.dp
private val GROUP_TALL = 36.dp
private val ROW_TALL = 40.dp
private val VALUE_WIDE = 260.dp
private val STRIP_TALL = 92.dp
private val BUTTON_TALL = 36.dp

/** Counted in dp: about how wide a letter is, what a button adds around its words, and the room for all of them */
private const val LETTER_WIDE = 8
private const val BUTTON_EDGES = 36
private const val BUTTONS_WIDE = 540
