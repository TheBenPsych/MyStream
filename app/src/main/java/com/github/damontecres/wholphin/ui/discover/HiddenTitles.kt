package com.github.damontecres.wholphin.ui.discover

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.damontecres.wholphin.ui.components.BenflixChoice
import com.github.damontecres.wholphin.ui.components.BenflixChoiceDialog

/** A title or a set that was hidden with "Not for me" or "Hide this" */
internal class HiddenTitle(
    /** The way Tower names it, like "movie:603" */
    val key: String,
    val title: String,
)

/**
 * Hidden titles (Ben 2026-12-26: "Hidden titles only for admins"), from Manage > Choices: everything that was hidden from
 * your picks. OK brings one back.
 */
@Composable
internal fun HiddenTitlesDialog(
    viewModel: BenflixRequestsViewModel,
    onDismiss: () -> Unit,
    forYou: ForYouViewModel = hiltViewModel(),
) {
    val onTower by forYou.hiddenTitles.collectAsState()
    var here by remember { mutableStateOf<List<HiddenTitle>?>(null) }
    LaunchedEffect(Unit) {
        forYou.loadHidden()
        here = viewModel.hiddenHere()
    }
    val all = onTower?.let { tower -> here?.let { (tower + it).distinctBy { t -> t.key } } }
    BenflixChoiceDialog(
        title = "Hidden titles",
        subtitle =
            when {
                all == null -> "One moment…"
                all.isEmpty() -> "Nothing is hidden. What you say \"Not for me\" to shows up here."
                else -> "Press one to bring it back to your picks."
            },
        choices =
            all
                .orEmpty()
                .map { hidden ->
                    BenflixChoice(hidden.title, {
                        forYou.bringBack(hidden)
                        viewModel.unhide(hidden.key)
                    })
                }.ifEmpty { listOf(BenflixChoice("Close", onClick = {})) },
        onDismissRequest = onDismiss,
    )
}
