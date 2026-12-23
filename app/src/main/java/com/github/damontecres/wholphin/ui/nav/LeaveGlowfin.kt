package com.github.damontecres.wholphin.ui.nav

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.music.MusicButton
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.BenflixWeight
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.frostedSheet
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

/**
 * Light Trails (Ben approved 2026-12-23): Back in the menu on Home asks before Glowfin closes. "Stay here" has the
 * remote, so one press too many never closes the app.
 */
@Composable
fun LeaveGlowfin(
    onStay: () -> Unit,
    onClose: () -> Unit,
) {
    val stay = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(FOCUS_WAIT_MS)
        stay.tryRequestFocus()
    }
    com.github.damontecres.wholphin.ui.touch.Dialog(onDismissRequest = onStay) {
        Column(
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.frostedSheet(BenflixShapes.Panel, Glowfin.Deep).padding(horizontal = 36.dp, vertical = 28.dp),
        ) {
            Text(
                text = "Close Glowfin?",
                color = BenflixColors.Text,
                fontSize = BenflixType.rowName,
                fontWeight = BenflixWeight.Name,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MusicButton(
                    label = "Stay here",
                    icon = null,
                    onClick = onStay,
                    primary = true,
                    modifier = Modifier.focusRequester(stay),
                )
                MusicButton(label = "Close", icon = null, onClick = onClose)
            }
        }
    }
}

/** Closes the app the way the remote's own Back button does (once [leaving] is on, no page is listening for Back) */
@Composable
internal fun LeaveNow(
    leaving: Boolean,
    onDone: () -> Unit,
) {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        delay(FOCUS_WAIT_MS)
        dispatcher?.onBackPressed()
        onDone()
    }
}

private const val FOCUS_WAIT_MS = 80L
