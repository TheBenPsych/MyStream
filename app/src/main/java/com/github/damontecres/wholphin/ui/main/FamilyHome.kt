package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.ui.theme.BenflixDoor
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.KidsLook

/**
 * The places Kids has, in the side menu and the phone's bar. Its Home had them as three big buttons too, until Ben asked
 * for those to go, and for no games on Kids (2026-12-26): the Kids Home is now everyone's Home ([GlowfinHome]) with its own rows.
 */
val KidsDoors = listOf(BenflixDoor.MOVIES, BenflixDoor.SHOWS)

/** The Kids badge in the top bar */
@Composable
fun ProfileBadge(scale: Float = 1f) {
    val kids by KidsMode.active.collectAsState()
    if (!kids) return
    // Kids look: the badge is sunny yellow (amber on the grown-up look, if ever shown there)
    val text = KidsMode.displayName
    val bg = KidsLook.palette?.accent ?: KIDS_BADGE
    val fg = KidsLook.palette?.onAccent ?: Color(0xFF0B0C10)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = text,
            color = fg,
            fontSize = 14.sp * scale,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .background(bg, BenflixShapes.Pill)
                    .padding(horizontal = 12.dp * scale, vertical = 4.dp * scale),
        )
    }
}

/** The Kids badge colour (warm amber, as on the sheet) */
private val KIDS_BADGE = Color(0xFFFFB547)
