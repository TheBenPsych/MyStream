package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.ChannelProgram
import com.github.damontecres.wholphin.services.ChannelSchedule
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType

/** A program on now, and the channel it's on */
internal typealias LivePick = Pair<ChannelSchedule, ChannelProgram>

/** Calm V1/V4: LIVE as a small red dot with white words (no red block) */
@Composable
internal fun LiveDotWords(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier,
    ) {
        Box(Modifier.width(8.dp).height(8.dp).background(LIVE_RED, BenflixShapes.Pill))
        Text(
            text = "LIVE",
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            color = Color.White,
        )
    }
}

private val LIVE_RED = Color(0xFFE5484D)
