package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.ChannelPrefs
import com.github.damontecres.wholphin.services.ChannelProgram
import com.github.damontecres.wholphin.services.ChannelReminder
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.services.ChannelSession
import com.github.damontecres.wholphin.services.LiveMatch
import com.github.damontecres.wholphin.services.showName
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.BenflixPanelDialog
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus

/** One thing the menu can do */
private class LiveChoice(
    val label: String,
    val icon: BenflixIcon,
    val onClick: () -> Unit,
)

/** The words on the button for [LiveMatch] */
internal fun LiveMatch.label(): String = if (this is LiveMatch.Have) "Watch from the start" else "Ask for it"

internal fun LiveMatch.icon(): BenflixIcon = if (this is LiveMatch.Have) BenflixIcon.PLAY else BenflixIcon.PLUS

/**
 * Holding OK (or pressing and holding) on a show in Live TV: its story and everything you can do with it. Favorite is
 * first, so making one is hold, then OK. Watch from the start and Ask for it only show when Glowfin is sure what is on.
 */
@Composable
internal fun LiveMenu(
    schedule: ChannelSchedule,
    program: ChannelProgram,
    now: Long,
    find: suspend (ChannelSchedule, ChannelProgram) -> LiveMatch?,
    onWatch: () -> Unit,
    onMatch: (LiveMatch) -> Unit,
    onChannel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val favourites by ChannelPrefs.favourites.collectAsState()
    val reminders by ChannelPrefs.reminders.collectAsState()
    val everyTime by ChannelPrefs.everyTime.collectAsState()
    val coming = program.startMs > now
    val name = program.showName()
    var match by remember { mutableStateOf<LiveMatch?>(null) }
    LaunchedEffect(program.item.id) { match = find(schedule, program) }
    val favourite =
        LiveChoice(
            if (schedule.key in favourites) "Remove from favorites" else "Add to favorites",
            BenflixIcon.STAR,
        ) { ChannelPrefs.toggleFavourite(schedule.key) }
    val reminded = reminders.any { it.key == schedule.key && it.startMs == program.startMs }
    val every = "${schedule.key}|$name" in everyTime
    val choices =
        listOfNotNull(
            if (coming) {
                LiveChoice(if (reminded) "Cancel the reminder" else "Remind me", BenflixIcon.BELL) {
                    ChannelPrefs.toggleReminder(ChannelReminder(schedule.key, program.startMs, name))
                }
            } else {
                favourite
            },
            match?.let { found -> LiveChoice(found.label(), found.icon()) { onMatch(found) } },
            if (program.noGuide) {
                null
            } else {
                LiveChoice(if (every) "Stop reminding me every time" else "Remind me every time it’s on", BenflixIcon.REFRESH) {
                    ChannelPrefs.toggleEveryTime(schedule.key, name)
                    ChannelPrefs.addEveryTime(ChannelSession.lineup)
                }
            },
            if (coming) LiveChoice("Watch this channel now", BenflixIcon.PLAY, onWatch) else null,
            if (coming) favourite else null,
            LiveChoice("What’s coming up", BenflixIcon.CALENDAR, onChannel),
        )
    BenflixPanelDialog(onDismissRequest = onDismiss) {
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { first.tryRequestFocus() }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
            Text(
                if (program.noGuide) schedule.title else name,
                color = BenflixColors.Text,
                fontSize = BenflixType.rowName,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    schedule.title.takeIf { !program.noGuide },
                    "channel ${schedule.number}",
                    if (program.noGuide) null else "${clock(program.startMs)} to ${clock(program.endMs)}",
                ).joinToString(" · "),
                color = BenflixColors.Soft,
                fontSize = BenflixType.small,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            program.item.data.overview?.trim()?.takeIf { it.isNotEmpty() }?.let {
                Text(
                    it,
                    color = BenflixColors.Soft,
                    fontSize = BenflixType.small,
                    lineHeight = BenflixType.small * 1.4f,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            choices.forEachIndexed { index, choice ->
                androidx.compose.runtime.key(choice.icon) {
                    LiveSurface(
                        onClick = {
                            onDismiss()
                            choice.onClick()
                        },
                        onLongClick = null,
                        background = Color.Transparent,
                        shape = BenflixShapes.Card,
                        modifier = Modifier.fillMaxWidth().then(if (index == 0) Modifier.focusRequester(first) else Modifier),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 14.dp),
                        ) {
                            BenflixIconImage(choice.icon, LocalContentColor.current, 18.dp)
                            Text(choice.label, fontSize = BenflixType.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
