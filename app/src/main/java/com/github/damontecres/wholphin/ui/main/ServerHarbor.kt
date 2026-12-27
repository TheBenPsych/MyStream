package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.HarborAlert
import com.github.damontecres.wholphin.services.HarborComing
import com.github.damontecres.wholphin.services.HarborGlance
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items

/*
 * Harbor on the TV (Harbor redesign 3, part 6; Ben 2026-11-30, "Harbor on the TV in Glowfin: Yes"). When Harbor is
 * on Tower, the Server page's Overview reads it instead of Sonarr and Seerr: Tower's problem line, the same six
 * tiles as Harbor's Home, the requests waiting for Ben (Approve or Turn down with the remote) and what's coming in.
 * Glowfin only reads Harbor; it is not a second Harbor. Drawn for the TCL TVs (960x540 dp), plain fills, no blur.
 * Glowfin's own tools (watching, Jellyfin admin, books, song trimming, One Pace) stay where they were.
 */

/** Harbor's six tiles, in Harbor's order: Processor, Arc, Memory, Watching, Space, Power */
internal fun harborTiles(
    hb: HarborGlance,
    watching: Int?,
    freeBytes: Long?,
    spaceLow: Boolean,
    onTower: () -> Unit,
    onWatching: () -> Unit,
    onSpace: () -> Unit,
): List<GlanceTile> {
    val dash = "–"
    val hot: (Int?, Int, Int) -> Light? = { t, amber, red ->
        when {
            t == null -> null
            t >= red -> Light.BAD
            t >= amber -> Light.WARN
            else -> null
        }
    }
    return listOf(
        GlanceTile(
            label = "Processor",
            icon = BenflixIcon.SERVER,
            value = hb.cpuTemp?.let { "$it°C" } ?: dash,
            valueLight = hot(hb.cpuTemp, CPU_WARM, CPU_HOT),
            line = "Heat",
            onClick = onTower,
        ),
        GlanceTile(
            label = "Arc",
            icon = BenflixIcon.STAR,
            value = hb.arcTemp?.let { "$it°C" } ?: dash,
            valueLight = hot(hb.arcTemp, ARC_WARM, ARC_HOT),
            line =
                when (hb.arcJobs) {
                    0 -> "Resting"
                    1 -> "1 job"
                    else -> "${hb.arcJobs} jobs"
                },
            onClick = onTower,
        ),
        GlanceTile(
            label = "Memory",
            icon = BenflixIcon.STATS,
            value = hb.memUsedGb?.let { "$it GB" } ?: dash,
            line = hb.memAllGb?.let { "of $it GB" } ?: "In use",
            onClick = onTower,
        ),
        GlanceTile(
            label = "Watching",
            icon = BenflixIcon.PLAY,
            value = watching?.toString() ?: dash,
            line = if (watching == 0) "Nobody now" else "Right now",
            onClick = onWatching,
        ),
        GlanceTile(
            label = "Space",
            icon = BenflixIcon.LIST,
            value = freeBytes?.let { spaceWords(it) } ?: dash,
            valueLight = if (spaceLow) Light.WARN else null,
            line = "Free",
            onClick = onSpace,
        ),
        GlanceTile(
            label = "Power",
            icon = BenflixIcon.HEART,
            value =
                when (hb.power) {
                    "mains" -> "Mains"
                    "battery" -> "Battery"
                    else -> dash
                },
            valueLight = if (hb.power == "battery") Light.BAD else null,
            line = if (hb.power == "battery") "Power is out" else "Power",
            onClick = onTower,
        ),
    )
}

/** Harbor's requests as "Needs you" lines, each with Approve and Turn down */
internal fun harborNeeds(
    hb: HarborGlance,
    onAnswer: (id: Int, yes: Boolean) -> Unit,
): List<NeedLine> =
    hb.needs.map { a ->
        NeedLine(
            key = "harbor-ask-${a.id}",
            text = a.name,
            light = Light.WARN,
            supporting =
                listOfNotNull(
                    "${a.who} asked",
                    a.kind.ifBlank { null },
                    a.what.ifBlank { null },
                    a.year?.toString(),
                ).joinToString(" · "),
            poster = a.poster,
            actions = listOf("Approve" to { onAnswer(a.id, true) }, "Turn down" to { onAnswer(a.id, false) }),
        )
    }

/** Tower's problem line from Harbor: the worst one, and how many more */
internal fun LazyListScope.harborAlertItem(alerts: List<HarborAlert>) {
    val first = alerts.firstOrNull() ?: return
    item(key = "harbor-alert") { HarborAlertLine(first, alerts.size - 1) }
}

@Composable
private fun HarborAlertLine(
    alert: HarborAlert,
    more: Int,
) {
    val isTv = rememberIsTv()
    val color = if (alert.red) BenflixColors.Problem else BenflixColors.Check
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(BenflixShapes.Card)
                .background(color.copy(alpha = .14f))
                .border(1.dp, color.copy(alpha = .55f), BenflixShapes.Card)
                .padding(horizontal = if (isTv) 20.dp else 14.dp, vertical = if (isTv) 14.dp else 12.dp),
    ) {
        BenflixIconImage(BenflixIcon.SERVER, color = color, size = if (isTv) 24.dp else 20.dp)
        Spacer(Modifier.width(14.dp))
        Text(
            text = alert.title,
            fontSize = if (isTv) BenflixType.lead else BenflixType.body,
            fontWeight = FontWeight.Medium,
            color = BenflixColors.Text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (alert.text.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = alert.text,
                fontSize = if (isTv) BenflixType.lead else BenflixType.body,
                color = BenflixColors.Muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(.01f))
        }
        if (more > 0) {
            Spacer(Modifier.width(12.dp))
            Text(text = "+$more more", fontSize = BenflixType.small, color = BenflixColors.Muted, maxLines = 1)
        }
    }
}

/** "Coming in": what Harbor is downloading, as cards with a bar, across like Home's rows */
internal fun LazyListScope.harborComingItems(coming: List<HarborComing>) {
    if (coming.isEmpty()) return
    item(key = "harbor-coming-title") { ServerRowName("Coming in", if (coming.size == 1) "1 thing" else "${coming.size} things") }
    item(key = "harbor-coming") {
        val isTv = rememberIsTv()
        val wide = isTv || LocalConfiguration.current.screenWidthDp >= WIDE_DP
        if (wide) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(coming, key = { it.name }) { ComingCard(it, Modifier.width(if (isTv) 250.dp else 230.dp)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                coming.forEach { ComingCard(it, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun ComingCard(
    c: HarborComing,
    modifier: Modifier,
) {
    val isTv = rememberIsTv()
    val shape = BenflixShapes.Panel
    // Focusable so the remote can move along the row and nothing jumps
    Surface(
        onClick = {},
        shape = ClickableSurfaceDefaults.shape(shape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Glowfin.Raise,
                contentColor = Glowfin.Text,
                focusedContainerColor = Glowfin.Raise,
                focusedContentColor = Glowfin.Text,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.glowFocus(shape, spread = 8.dp),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = if (isTv) 14.dp else 12.dp)) {
            Text(
                text = c.name,
                fontSize = BenflixType.body,
                fontWeight = FontWeight.Medium,
                color = BenflixColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(BenflixShapes.Pill)
                    .background(BenflixColors.Line),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(c.progress.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .clip(BenflixShapes.Pill)
                        .background(if (c.stuck) BenflixColors.Check else BenflixColors.Ok),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = c.words(),
                fontSize = BenflixType.small,
                color = if (c.stuck) BenflixColors.Check else BenflixColors.Muted,
                maxLines = 1,
            )
        }
    }
}

/** "Stuck at 40%", "4 min left" or "40%" */
internal fun HarborComing.words(): String =
    when {
        stuck -> "Stuck at ${(progress * 100).toInt()}%"
        eta != null -> etaWords(eta) + " left"
        else -> "${(progress * 100).toInt()}%"
    }

/** "4 min", "1 h 10 min", "2 days" */
internal fun etaWords(sec: Int): String {
    val min = (sec + 59) / 60
    return when {
        min < 60 -> "$min min"
        min < 60 * 24 -> if (min % 60 == 0) "${min / 60} h" else "${min / 60} h ${min % 60} min"
        else -> (min / (60 * 24)).let { if (it == 1) "1 day" else "$it days" }
    }
}

private fun spaceWords(bytes: Long): String {
    val tb = bytes / 1_000_000_000_000.0
    return if (tb >= 1) "%.1f TB".format(tb) else "%.0f GB".format(bytes / 1_000_000_000.0)
}

private const val CPU_WARM = 80
private const val CPU_HOT = 90
private const val ARC_WARM = 85
private const val ARC_HOT = 95
