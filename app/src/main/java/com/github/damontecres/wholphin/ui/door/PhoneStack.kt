package com.github.damontecres.wholphin.ui.door

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixSpace
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import org.jellyfin.sdk.model.api.BaseItemKind
import java.util.UUID

/**
 * Keep watching, New episodes for you and Up next on a phone held upright (Ben 2026-12-28): cards under each other, as
 * wide as the screen, each with its own Play button. The first few show, and Show all opens the rest right there.
 */
@Composable
internal fun PhoneStack(
    row: DoorRowData,
    /** The title that is open under its card */
    opened: UUID?,
    onTap: (BaseItem) -> Unit,
    onPlay: (BaseItem) -> Unit,
    under: @Composable (BaseItem?) -> Unit,
) {
    var all by rememberSaveable(row.key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = BenflixSpace.phoneEdge, end = BenflixSpace.phoneEdge, bottom = 8.dp),
        ) {
            Text(
                text = row.title,
                color = BenflixColors.Text,
                fontSize = BenflixType.rowName,
                lineHeight = BenflixType.rowName * NAME_TALL,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (row.items.size > FIRST) {
                Text(
                    text = if (all) "Show fewer" else "Show all",
                    color = Glowfin.Aqua,
                    fontSize = BenflixType.small,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.clickable { all = !all }.padding(start = 12.dp),
                )
            }
        }
        // (a title that is open stays, also when the others fold away)
        val shown = if (all) row.items else row.items.filterIndexed { index, item -> index < FIRST || item.id == opened }
        shown.forEachIndexed { index, item ->
            key(item.id) {
                KeepCard(
                    item = item,
                    onClick = { onTap(item) },
                    height = CARD,
                    note = row.chips[item.id.toString()],
                    // (a whole show has no one thing to start: a tap shows its episodes)
                    onPlay = if (item.type == BaseItemKind.SERIES) null else ({ onPlay(item) }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = BenflixSpace.phoneEdge, end = BenflixSpace.phoneEdge, top = if (index == 0) 0.dp else GAP),
                )
                under(item.takeIf { it.id == opened })
            }
        }
    }
}

/** How far down its row a card starts */
internal fun stackedAbove(card: Int): Dp = (CARD + GAP) * card

private const val FIRST = 3
private val CARD = 92.dp
private val GAP = 8.dp
private const val NAME_TALL = 1.25f
