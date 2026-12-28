package com.github.damontecres.wholphin.ui.discover

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.damontecres.wholphin.services.HiddenTitle
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog

/**
 * Hidden titles (Ben 2026-12-26: "Hidden titles only for admins"), from Manage > Choices: what this admin hid for
 * themselves and what is hidden for everyone. OK brings one back.
 */
@Composable
internal fun HiddenTitlesDialog(
    viewModel: BenflixRequestsViewModel,
    onDismiss: () -> Unit,
) {
    var all by remember { mutableStateOf<List<HiddenTitle>?>(null) }
    LaunchedEffect(Unit) { all = viewModel.hiddenTitles() }
    BenflixChoiceDialog(
        title = "Hidden titles",
        subtitle =
            when {
                all == null -> "One moment…"
                all.isNullOrEmpty() -> "Nothing is hidden. What you hide in Requests shows up here."
                else -> "Press one to bring it back."
            },
        choices =
            all
                .orEmpty()
                .map { hidden ->
                    BenflixChoice(
                        hidden.title,
                        { viewModel.bringBack(hidden) },
                        note = if (hidden.forEveryone) "Hidden for everyone" else "Hidden for you",
                    )
                }.ifEmpty { listOf(BenflixChoice("Close", onClick = {})) },
        onDismissRequest = onDismiss,
    )
}
