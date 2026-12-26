package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber
import javax.inject.Inject

/** One game a TV, phone or browser said didn't start */
data class GameProblem(
    val id: Int,
    val name: String,
    val console: String,
    val what: String,
    val device: String,
    val who: String,
    val at: Long,
)

/**
 * Benflix Server page (Playback fixes > Games that didn't start), Idea Box 24: games that showed only a black
 * screen, couldn't load, or closed by themselves in their first half minute, on any TV, phone or browser.
 */
@HiltViewModel
class GameProblemsViewModel
    @Inject
    constructor(
        private val client: GameLibraryClient,
    ) : ViewModel() {
        private val _problems = MutableStateFlow<List<GameProblem>?>(null)
        val problems: StateFlow<List<GameProblem>?> = _problems

        private val _failed = MutableStateFlow<String?>(null)
        val failed: StateFlow<String?> = _failed

        fun load() {
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    val arr = client.getJson("/api/games/problems").optJSONArray("problems")
                    _problems.value =
                        (0 until (arr?.length() ?: 0)).map { i ->
                            val p = arr!!.getJSONObject(i)
                            GameProblem(
                                id = p.optInt("id"),
                                name = p.optString("name"),
                                console = p.optString("console"),
                                what = p.optString("what"),
                                device = p.optString("device"),
                                who = p.optString("who"),
                                at = p.optLong("at"),
                            )
                        }
                    _failed.value = null
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Game problems")
                    _failed.value = ex.message ?: "Couldn't ask Tower."
                }
            }
        }

        /** Takes one game (or, with null, every game) off the list */
        fun clear(id: Int?) {
            viewModelScope.launch(WholphinDispatchers.IO) {
                try {
                    client.deleteJson("/api/games/problems" + (id?.let { "?id=$it" } ?: ""))
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Game problems: clear")
                }
                load()
            }
        }
    }

internal fun LazyListScope.gameProblemItems() {
    item { SectionTitle("Games that didn't start") }
    item(key = "game-problems") { GameProblemRows() }
}

private fun daysAgo(at: Long): String {
    val days = ((System.currentTimeMillis() / 1000 - at) / 86_400).toInt()
    return when {
        days <= 0 -> "Today"
        days == 1 -> "Yesterday"
        else -> "$days days ago"
    }
}

@Composable
private fun GameProblemRows(viewModel: GameProblemsViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { viewModel.load() }
    val problems by viewModel.problems.collectAsState()
    val failed by viewModel.failed.collectAsState()
    val list = problems
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            list == null && failed != null -> {
                ServerActionRow(
                    headline = "Couldn't get the list",
                    supporting = failed,
                    leading = { Dot(Light.UNKNOWN) },
                    onClick = { viewModel.load() },
                    actions = listOf("Try again" to { viewModel.load() }),
                )
            }

            list == null -> {
                LoadingBox("Checking…")
            }

            list.isEmpty() -> {
                ServerActionRow(
                    headline = "Every game started fine",
                    supporting = "If a game shows only a black screen, can't load, or closes by itself, it shows up here.",
                    leading = { Dot(Light.GOOD) },
                )
            }

            else -> {
                ServerActionRow(
                    headline = if (list.size == 1) "1 game didn't start" else "${list.size} games didn't start",
                    supporting =
                        "Usually the copy is damaged (replace it in RomM) or the console needs a BIOS file in Games/bios. " +
                            "Pick Fixed once it's sorted.",
                    leading = { Dot(Light.WARN) },
                    actions = listOf("Clear the list" to { viewModel.clear(null) }),
                )
                list.forEach { p ->
                    ServerActionRow(
                        headline = p.name.ifBlank { "Game ${p.id}" },
                        supporting =
                            listOf(
                                p.what,
                                p.console,
                                p.device,
                                p.who,
                                daysAgo(p.at),
                            ).filter { it.isNotBlank() }.joinToString(" · "),
                        actions = listOf("Fixed" to { viewModel.clear(p.id) }),
                    )
                }
            }
        }
    }
}
