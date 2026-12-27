package com.github.damontecres.wholphin.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.ConfirmDialog
import com.github.damontecres.wholphin.ui.door.DoorTab
import com.github.damontecres.wholphin.ui.door.TAB_PAD
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.nav.tabLineDown
import com.github.damontecres.wholphin.ui.nav.underRail
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.GlowfinDisplayFont
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/*
 * The Server page from scratch (Ben 2026-12-27): the frame and the few pieces every page is made of. "Server" and four
 * words along the top, one big sentence, and calm lines. The page's colour says how Tower is.
 */

/** Every line's highlight hangs this far out, so its words sit on the page's left line */
internal val SPOT_PAD = TAB_PAD

/** "Server", the four words, and the page's colour: calm blue when all is fine, warm brown when something needs you */
@Composable
internal fun ServerFrame(
    spot: ServerSpot,
    /** How many things need you, beside Today */
    needs: Int,
    warm: Boolean,
    /** The page under the words: where Down goes */
    page: FocusRequester,
    onSpot: (ServerSpot) -> Unit,
    /** The remote came up to the words */
    onWords: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isTv = rememberIsTv()
    val ground =
        animateColorAsState(
            if (warm) BenflixColors.ServerWarm else BenflixColors.ServerCalm,
            tween(BenflixMotion.SLOW_MS),
            label = "server",
        )
    val top = LocalTopBarOverlap.current
    val words = remember { ServerSpot.entries.associateWith { FocusRequester() } }
    val line: @Composable (Modifier) -> Unit = { m ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                m
                    .onFocusChanged { if (it.hasFocus) onWords() }
                    .tabLineDown(page)
                    .focusRestorer(words.getValue(spot))
                    .focusGroup(),
        ) {
            ServerSpot.entries.forEach { s ->
                SpotWord(
                    word = s.word,
                    count = if (s == ServerSpot.TODAY) needs else 0,
                    here = s == spot,
                    onClick = { onSpot(s) },
                    modifier = Modifier.focusRequester(words.getValue(s)),
                )
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().underRail().drawBehind { drawRect(ground.value) })
        if (isTv) {
            // (it starts under the words, so nothing scrolls through them)
            Box(Modifier.fillMaxSize().padding(top = top)) { content() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(start = BenflixSpace.tvEdge, top = WORDS_TOP, end = CLOCK_ROOM)
                        .height((top - WORDS_GAP).coerceAtLeast(40.dp)),
            ) {
                Text(
                    text = "Server",
                    fontSize = BenflixType.rowName,
                    fontFamily = GlowfinDisplayFont,
                    fontWeight = FontWeight.SemiBold,
                    color = BenflixColors.Text,
                )
                Spacer(Modifier.width(14.dp))
                line(Modifier)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(top = top)) {
                // (a tablet's own top line already says Server)
                if (top == 0.dp) PhoneName(onBack)
                line(Modifier.fillMaxWidth().padding(horizontal = BenflixSpace.phoneEdge - SPOT_PAD))
                Box(Modifier.fillMaxWidth().weight(1f)) { content() }
            }
        }
    }
}

/** Phones: the way back, and the page's name */
@Composable
private fun PhoneName(onBack: () -> Unit) {
    LineSurface(
        background = Color.Transparent,
        words = BenflixColors.Text,
        onClick = onBack,
        onLongClick = null,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.height(48.dp).padding(start = 6.dp, end = 14.dp),
        ) {
            BenflixIconImage(BenflixIcon.BACK, color = LocalContentColor.current, size = 22.dp, contentDescription = "Back")
            Text(text = "Server", fontSize = BenflixType.rowName, fontFamily = GlowfinDisplayFont, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SpotWord(
    word: String,
    count: Int,
    here: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DoorTab(
            label = word,
            selected = here,
            wide = true,
            onClick = onClick,
            modifier =
                modifier.drawBehind {
                    if (!here) return@drawBehind
                    val pad = SPOT_PAD.toPx()
                    val thick = 2.dp.toPx()
                    drawRect(Glowfin.Aqua, Offset(pad, size.height), Size((size.width - pad * 2).coerceAtLeast(0f), thick))
                },
        )
        if (count > 0) {
            Text(
                text = count.toString(),
                fontSize = BenflixType.badge,
                fontWeight = FontWeight.SemiBold,
                color = Glowfin.Ink,
                modifier =
                    Modifier
                        .offset(x = -BADGE_IN)
                        .background(BenflixColors.Check, BenflixShapes.Round)
                        .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

/** The one big sentence. [small] is said above it: the page Back goes to, or what you picked */
@Composable
internal fun SpotHead(
    text: String,
    small: String? = null,
    /** Touch screens can press the small line to go back */
    onBack: (() -> Unit)? = null,
) {
    val isTv = rememberIsTv()
    Column(Modifier.padding(start = SPOT_PAD, end = SPOT_PAD, top = if (isTv) 6.dp else 10.dp, bottom = 6.dp)) {
        if (small != null) {
            if (!isTv && onBack != null) {
                LineSurface(
                    background = Color.Transparent,
                    words = BenflixColors.Soft,
                    onClick = onBack,
                    onLongClick = null,
                    modifier = Modifier.offset(x = -SMALL_IN),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.heightIn(min = 44.dp).padding(start = 4.dp, end = 12.dp),
                    ) {
                        BenflixIconImage(BenflixIcon.BACK, color = LocalContentColor.current, size = 16.dp, contentDescription = null)
                        Text(text = small, fontSize = BenflixType.body)
                    }
                }
            } else {
                Text(text = small, fontSize = BenflixType.small, color = BenflixColors.Soft, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        Text(
            text = text,
            fontSize = BenflixType.pageTitle,
            lineHeight = BenflixType.pageTitle * 1.2f,
            fontFamily = GlowfinDisplayFont,
            fontWeight = FontWeight.Light,
            color = BenflixColors.Text,
        )
    }
}

/** The quiet words under the big sentence */
@Composable
internal fun SpotSay(text: String) {
    if (text.isBlank()) return
    Text(
        text = text,
        fontSize = BenflixType.body,
        lineHeight = BenflixType.body * 1.45f,
        color = BenflixColors.Soft,
        modifier = Modifier.padding(horizontal = SPOT_PAD).widthIn(max = 620.dp).padding(bottom = 6.dp),
    )
}

/** A row's name, like "Watching now" */
@Composable
internal fun SpotRowName(text: String) {
    Text(
        text = text,
        fontSize = BenflixType.lead,
        fontFamily = GlowfinDisplayFont,
        fontWeight = FontWeight.Medium,
        color = BenflixColors.Text,
        modifier = Modifier.padding(start = SPOT_PAD, top = 16.dp, bottom = 6.dp),
    )
}

/** Buttons side by side, onto a second line when a phone runs out of room */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpotButtons(
    buttons: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
    /** The first one is what most people want: white on touch screens (on a TV the lit one is white) */
    lead: Boolean = true,
) {
    if (buttons.isEmpty()) return
    val isTv = rememberIsTv()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        buttons.forEachIndexed { i, (label, press) ->
            MusicButton(
                label = label,
                icon = null,
                onClick = press,
                primary = lead && i == 0 && !isTv,
                plain = BenflixColors.ServerButton,
            )
        }
    }
}

/** One line: its name, and a short answer at the right (with a dot when it needs you), or a switch */
@Composable
internal fun SpotLine(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    sub: String? = null,
    warn: Boolean = false,
    on: Boolean? = null,
) {
    LineSurface(
        background = Color.Transparent,
        words = BenflixColors.Text,
        onClick = onClick,
        onLongClick = null,
        modifier = modifier.fillMaxWidth(),
    ) {
        val own = LocalContentColor.current
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = LINE_TALL).padding(horizontal = SPOT_PAD, vertical = 6.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = BenflixType.body,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (sub != null) {
                    Text(
                        text = sub,
                        fontSize = BenflixType.small,
                        color = own.copy(alpha = .7f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (warn) Box(Modifier.size(8.dp).background(BenflixColors.Check, CircleShape))
            if (value != null) {
                Text(
                    text = value,
                    fontSize = BenflixType.small,
                    color = own.copy(alpha = .7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = if (rememberIsTv()) 420.dp else 180.dp),
                )
            }
            if (on != null) SpotSwitch(on)
        }
    }
}

/** How a switch looks. The line or button around it is what you press */
@Composable
internal fun SpotSwitch(on: Boolean) {
    val own = LocalContentColor.current
    Box(
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        modifier =
            Modifier
                .size(width = 42.dp, height = 24.dp)
                .background(if (on) BenflixColors.ServerSwitch else own.copy(alpha = .28f), BenflixShapes.Round)
                .padding(3.dp),
    ) {
        Box(Modifier.size(18.dp).background(BenflixColors.Text, CircleShape))
    }
}

/** What needs you: its name, one plain line, and its own buttons */
@Composable
internal fun SpotNeed(need: NeedLine) {
    val isTv = rememberIsTv()
    val words: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(text = need.text, fontSize = BenflixType.lead, fontWeight = FontWeight.Medium, color = BenflixColors.Text, maxLines = 2)
            need.supporting?.let {
                Text(text = it, fontSize = BenflixType.small, color = BenflixColors.Soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val card =
        Modifier
            .padding(horizontal = SPOT_PAD, vertical = 5.dp)
            .fillMaxWidth()
            .clip(BenflixShapes.Panel)
            .background(ServerCardColor)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    if (isTv) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = card) {
            words(Modifier.weight(1f))
            SpotButtons(need.actions)
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = card) {
            words(Modifier)
            SpotButtons(need.actions)
        }
    }
}

/** One of the six sentences */
@Composable
internal fun SpotTile(
    title: String,
    line: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LineSurface(background = ServerCardColor, words = BenflixColors.Text, onClick = onClick, onLongClick = null, modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp)) {
            Text(text = title, fontSize = BenflixType.lead, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = line,
                fontSize = BenflixType.small,
                color = LocalContentColor.current.copy(alpha = .7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One thing Tower checked: a tick, or an amber mark on what it found */
@Composable
internal fun SpotCheck(
    row: TowerCardRow,
    buttons: List<Pair<String, () -> Unit>>,
) {
    val hot = row.light == "warn" || row.light == "bad"
    val isTv = rememberIsTv()
    val look: @Composable (Modifier) -> Unit = { m ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = m) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(22.dp).background(if (hot) BenflixColors.Check else ServerCardColor, CircleShape),
            ) {
                if (hot) {
                    Text(text = "!", fontSize = BenflixType.small, fontWeight = FontWeight.SemiBold, color = Glowfin.Ink)
                } else if (row.light == "ok") {
                    BenflixIconImage(BenflixIcon.CHECK, color = Glowfin.Aqua, size = 13.dp, contentDescription = null)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = row.title,
                    fontSize = BenflixType.body,
                    fontWeight = if (hot) FontWeight.Medium else FontWeight.Normal,
                    color = if (hot) BenflixColors.Text else BenflixColors.Soft,
                )
                if (row.sub.isNotBlank()) Text(text = row.sub, fontSize = BenflixType.small, color = BenflixColors.Muted)
            }
        }
    }
    val room = Modifier.fillMaxWidth().padding(horizontal = SPOT_PAD, vertical = 5.dp)
    if (isTv && buttons.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = room) {
            look(Modifier.weight(1f))
            SpotButtons(buttons, lead = false)
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = room) {
            look(Modifier.fillMaxWidth())
            SpotButtons(buttons, Modifier.padding(start = 34.dp), lead = false)
        }
    }
}

/** Presses a Tower card's button: goes to the page it names, or asks Tower's question first when it has one */
@Composable
internal fun rememberCardPress(
    name: String,
    model: TowerCardsViewModel,
    onGo: (String) -> Unit,
): (TowerCardAction) -> Unit {
    var asking by remember(name) { mutableStateOf<TowerCardAction?>(null) }
    asking?.let { a ->
        ConfirmDialog(
            title = a.label,
            body = a.ask,
            onCancel = { asking = null },
            onConfirm = {
                asking = null
                model.press(name, a)
            },
        )
    }
    return { a ->
        when {
            a.go != null -> onGo(a.go)
            a.ask != null -> asking = a
            else -> model.press(name, a)
        }
    }
}

/** The TV header's row: 18dp from the top, with 6dp under it (see BenflixPageHeader), and room for the clock */
private val WORDS_TOP = 18.dp
private val WORDS_GAP = 24.dp
private val CLOCK_ROOM = 160.dp
private val LINE_TALL = 44.dp
private val BADGE_IN = 8.dp
private val SMALL_IN = 4.dp
