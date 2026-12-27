package com.github.damontecres.wholphin.ui.games.look

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ButtonDefaults
import com.github.damontecres.wholphin.ui.games.party.Fan
import com.github.damontecres.wholphin.ui.games.party.FanEnd
import com.github.damontecres.wholphin.ui.games.party.FanShape
import com.github.damontecres.wholphin.ui.games.party.FiveLines
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.turns.TurnFace
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.theme.buttonBorder
import com.github.damontecres.wholphin.ui.theme.glowfinButtonBorder
import com.github.damontecres.wholphin.ui.theme.pickedAtRest
import com.github.damontecres.wholphin.ui.theme.plainAtRest
import com.github.damontecres.wholphin.ui.tryRequestFocus

/*
 * The look every game that is played on one screen shares (Ben 2026-12-26): a plain page, the lit thing is white, and
 * the logo's lines show the time and who got furthest.
 */

internal val StageWide = 960.dp
internal val StageTall = 540.dp

/** Where everything starts and how wide the page is between its sides */
internal const val SIDE = 48
internal const val WIDE = 864

/** A game's page on a TV: 960 x 540, made as big as the TV is */
@Composable
internal fun GameStage(content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
        val grow = minOf(maxWidth / StageWide, maxHeight / StageTall)
        val density = LocalDensity.current.density
        CompositionLocalProvider(LocalDensity provides Density(density * grow, 1f)) {
            Box(Modifier.size(StageWide, StageTall), content = content)
        }
    }
}

/** A game's page on a phone: one thing under the other, and it scrolls when it is long */
@Composable
internal fun GamePhone(content: @Composable ColumnScope.() -> Unit) {
    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            content = content,
        )
    }
}

/** A place on the page, counted from its top left corner */
internal fun Modifier.at(
    x: Int,
    y: Int,
): Modifier = offset(x.dp, y.dp)

/** The game's name on the left and how far it is in the middle */
@Composable
internal fun StageHead(
    title: String,
    note: String?,
) {
    Words(title, 18.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.at(SIDE, 24))
    if (note != null) {
        Words(
            note,
            15.sp,
            color = BenflixColors.Muted,
            align = TextAlign.Center,
            lines = 1,
            modifier = Modifier.at(SIDE, 26).width(WIDE.dp),
        )
    }
}

/** The same on a phone, with [end] on the right */
@Composable
internal fun PhoneHead(
    title: String,
    note: String?,
    end: @Composable () -> Unit = {},
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Words(title, 18.sp, weight = FontWeight.SemiBold, lines = 1)
            if (note != null) Words(note, 14.sp, color = BenflixColors.Muted, lines = 1)
        }
        end()
    }
}

/** The lives that are left, as dots and in words */
@Composable
internal fun LivesDots(
    left: Int,
    of: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        repeat(of) { i ->
            Box(Modifier.size(13.dp).background(if (i < left) BenflixColors.Text else BenflixColors.Line, CircleShape))
        }
        Words(
            if (left == 1) "1 life" else "$left lives",
            15.sp,
            color = BenflixColors.Soft,
            lines = 1,
            modifier = Modifier.padding(start = 5.dp),
        )
    }
}

/** "Theo, it's your turn" with their picture and a line under it. It never asks to hand the remote over. */
@Composable
internal fun YourTurn(
    player: TurnPlayer,
    seat: Int,
    note: String,
    modifier: Modifier = Modifier,
    words: String = "${player.name}, it's your turn",
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        TurnFace(player, seat, 46.dp)
        Column {
            Words(words, 18.sp, weight = FontWeight.SemiBold, lines = 1)
            Words(note, 15.sp, color = BenflixColors.Muted, lines = 1)
        }
    }
}

/**
 * A button for the remote, white while the remote is on it. It watches that by itself: when a page changes, the TV
 * library's button can get the focus before it listens for it, and then it works but never lights up.
 *
 * @param fill its colour whatever the remote does, once an answer is in
 * @param picked it is the one picked: aqua while the remote is somewhere else (see ButtonRest)
 * @param content gets the colour for its words
 */
@Composable
internal fun GameButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fill: Color? = null,
    onFill: Color = BenflixColors.Text,
    shape: Shape = BenflixShapes.Card,
    picked: Boolean = false,
    onLit: (Boolean) -> Unit = {},
    content: @Composable BoxScope.(Color) -> Unit,
) {
    var lit by remember { mutableStateOf(false) }
    val rest = if (picked) pickedAtRest(shape) else plainAtRest()
    val back = fill ?: if (lit) BenflixColors.FocusFill else rest.fill
    val words =
        when {
            fill != null -> onFill
            lit -> BenflixColors.OnFocusFill
            else -> rest.words
        }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonDefaults.shape(shape),
        colors =
            ButtonDefaults.colors(
                containerColor = back,
                contentColor = words,
                focusedContainerColor = back,
                focusedContentColor = words,
                pressedContainerColor = back,
                pressedContentColor = words,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = BenflixColors.Muted,
            ),
        border = if (picked) rest.buttonBorder(shape) else glowfinButtonBorder(shape),
        contentPadding = PaddingValues(0.dp),
        modifier =
            modifier.onFocusChanged {
                if (lit != it.isFocused) {
                    lit = it.isFocused
                    onLit(it.isFocused)
                }
            },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) { content(words) }
    }
}

/** A [GameButton] with only words on it */
@Composable
internal fun WordButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 18,
    enabled: Boolean = true,
    fill: Color? = null,
    onFill: Color = BenflixColors.Text,
    onLit: (Boolean) -> Unit = {},
) {
    GameButton(onClick, modifier, enabled = enabled, fill = fill, onFill = onFill, onLit = onLit) { color ->
        Words(
            label,
            size.sp,
            weight = FontWeight.SemiBold,
            color = color,
            align = TextAlign.Center,
            lines = 2,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

/** What a tile looks like once the answer is in: the right one is white, the others step back */
internal fun answerFill(right: Boolean): Color = if (right) BenflixColors.Text else BenflixColors.Raised.copy(alpha = .5f)

internal fun answerWords(right: Boolean): Color = if (right) BenflixColors.PlainPage else BenflixColors.Muted

/** The logo's five lines lying across the page, close together on the left and further apart on the right */
@Composable
internal fun LightLines(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val middle = size.height / 2
        val path = Path()
        FiveLines.forEachIndexed { i, light ->
            val from = middle + (i - 2).dp.toPx()
            val to = middle + ((i - 2) * 4.6f).dp.toPx()
            path.rewind()
            path.moveTo(0f, from)
            path.cubicTo(size.width * .2f, from, size.width * .52f, to, size.width, to)
            drawPath(path, light, style = Stroke(2.dp.toPx()))
        }
    }
}

/** One player's place at the end of a game */
internal data class EndPlace(
    val player: TurnPlayer,
    val seat: Int,
    /** How far their line of light goes: the most wins */
    val score: Int,
    val note: String,
)

/** "Theo wins!", or everyone who shares first place */
internal fun winnersLine(places: List<EndPlace>): String {
    val top = places.maxOfOrNull { it.score } ?: 0
    val winners = places.filter { it.score == top }
    return when {
        top <= 0 -> "Nobody scored"
        winners.size > 1 -> "It's a tie: " + winners.joinToString(" and ") { it.player.name }
        else -> "${winners[0].player.name} wins!"
    }
}

/** The end of a game with more than one player: everyone's line of light, and the best one goes furthest */
@Composable
internal fun WinnerPage(
    title: String,
    isTv: Boolean,
    places: List<EndPlace>,
    buttons: List<Pair<String, () -> Unit>>,
    headline: String = winnersLine(places),
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (isTv) first.tryRequestFocus() }
    val sorted = places.sortedByDescending { it.score }
    if (isTv) {
        GameStage {
            val spots = remember(sorted) { FanShape.finish(sorted.map { it.score }) }
            Fan(
                from = FanShape.start,
                ends = spots.mapIndexed { i, spot -> FanEnd(spot.at, spot.width, sorted[i].seat) },
                moves = true,
            )
            sorted.forEachIndexed { i, place ->
                val spot = spots[i]
                PlaceLine(
                    place,
                    spot.size.dp,
                    big = spot.won && spot.size > 66f,
                    modifier =
                        Modifier
                            .offset((spot.at.x - 4).dp, (spot.at.y - spot.size / 2).dp)
                            .size(StageWide - spot.at.x.dp - 16.dp, spot.size.dp),
                )
            }
            Column(Modifier.at(SIDE, 46).width(330.dp)) {
                Words(headline, if (headline.length > 14) 28.sp else 40.sp, weight = FontWeight.SemiBold, lines = 3)
                Words(title, 18.sp, color = BenflixColors.Soft, lines = 1, modifier = Modifier.padding(top = 8.dp, bottom = 26.dp))
                buttons.forEachIndexed { i, (label, act) ->
                    WordButton(
                        label,
                        act,
                        Modifier
                            .padding(bottom = 12.dp)
                            .size(190.dp, 48.dp)
                            .then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                    )
                }
            }
        }
    } else {
        GamePhone {
            Words(headline, 28.sp, weight = FontWeight.SemiBold)
            Words(title, 16.sp, color = BenflixColors.Soft)
            sorted.forEachIndexed { i, place -> PlaceLine(place, if (i == 0) 72.dp else 52.dp, big = i == 0) }
            buttons.forEachIndexed { i, (label, act) ->
                WordButton(
                    label,
                    act,
                    Modifier.fillMaxWidth().height(52.dp),
                    fill = if (i == 0) BenflixColors.Text else null,
                    onFill = BenflixColors.PlainPage,
                )
            }
        }
    }
}

@Composable
private fun PlaceLine(
    place: EndPlace,
    size: Dp,
    big: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        TurnFace(place.player, place.seat, size)
        Column {
            Words(place.player.name, if (big) 28.sp else 18.sp, weight = FontWeight.SemiBold, lines = 1)
            Words(
                place.note,
                if (big) 18.sp else 15.sp,
                color = if (big) BenflixColors.Soft else BenflixColors.Muted,
                lines = 1,
            )
        }
    }
}
