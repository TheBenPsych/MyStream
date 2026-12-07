package com.github.damontecres.wholphin.ui.main

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.AniListSync
import com.github.damontecres.wholphin.services.MalImport
import com.github.damontecres.wholphin.services.MalSync
import com.github.damontecres.wholphin.services.ResumeTimer
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Button
import com.github.damontecres.wholphin.ui.touch.Dialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class AniListButtonViewModel
    @Inject
    constructor(
        val sync: AniListSync,
    ) : ViewModel() {
        fun refresh() {
            viewModelScope.launchIO { sync.refresh() }
        }

        fun signOut() {
            viewModelScope.launchIO { sync.signOut() }
        }

        /** Opens AniList's sign-in page; TVs without a web browser are told to use their phone */
        fun signIn(context: Context) {
            val intent = sync.signInIntent()
            try {
                if (intent.resolveActivity(context.packageManager) != null) {
                    // Coming back from the browser isn't "away" (no Who's watching)
                    ResumeTimer.expectedTrip = true
                    context.startActivity(intent)
                    return
                }
            } catch (ex: Exception) {
                ResumeTimer.expectedTrip = false
                Timber.w(ex, "Could not open the AniList sign-in page")
            }
            com.github.damontecres.wholphin.ui.components.BenflixNotices.pill(
                "Sign in on your phone instead: Settings > You > Anime list. This TV picks it up by itself.",
            )
        }
    }

@HiltViewModel
class MalButtonViewModel
    @Inject
    constructor(
        val sync: MalSync,
        val importer: MalImport,
    ) : ViewModel() {
        private val _result = MutableStateFlow<String?>(null)

        /** What the last "Bring in what I've watched" did, in plain words */
        val result: StateFlow<String?> = _result

        fun bringIn() {
            _result.value = null
            viewModelScope.launchIO { _result.value = importer.run() }
        }

        fun refresh() {
            viewModelScope.launchIO { sync.refresh() }
        }

        fun signOut() {
            viewModelScope.launchIO { sync.signOut() }
        }

        /** Opens MyAnimeList's sign-in page; TVs without a web browser are told to use their phone */
        fun signIn(context: Context) {
            val intent = sync.signInIntent()
            try {
                if (intent.resolveActivity(context.packageManager) != null) {
                    ResumeTimer.expectedTrip = true
                    context.startActivity(intent)
                    return
                }
            } catch (ex: Exception) {
                ResumeTimer.expectedTrip = false
                Timber.w(ex, "Could not open the MyAnimeList sign-in page")
            }
            com.github.damontecres.wholphin.ui.components.BenflixNotices.pill(
                "Sign in on your phone instead: Settings > You > Anime list. This TV picks it up by itself.",
            )
        }
    }

/**
 * Glowfin (Ben 2026-12-07): the one Anime list row in Settings > You. MyAnimeList comes first; AniList is
 * an extra inside it. Selecting it opens a small panel to sign in or out of each and to bring in what's
 * already marked watched on MyAnimeList.
 */
@Composable
fun AnimeListSetting(
    title: String,
    modifier: Modifier = Modifier,
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource =
        remember {
            androidx.compose.foundation.interaction
                .MutableInteractionSource()
        },
    mal: MalButtonViewModel = hiltViewModel(),
    aniList: AniListButtonViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) {
        mal.refresh()
        aniList.refresh()
    }
    val malName by mal.sync.name.collectAsState()
    val aniName by aniList.sync.name.collectAsState()
    var open by remember { mutableStateOf(false) }
    com.github.damontecres.wholphin.ui.preferences.ClickPreference(
        title = title,
        onClick = { open = true },
        modifier = modifier,
        summary =
            when {
                malName != null -> stringResource(R.string.benflix_anime_list_on, malName.orEmpty())
                aniName != null -> stringResource(R.string.benflix_anime_list_anilist_only, aniName.orEmpty())
                else -> stringResource(R.string.benflix_anime_list_off)
            },
        onLongClick = null,
        interactionSource = interactionSource,
    )
    if (open) {
        AnimeListDialog(malName, aniName, mal, aniList, onDismiss = { open = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimeListDialog(
    malName: String?,
    aniName: String?,
    mal: MalButtonViewModel,
    aniList: AniListButtonViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val importing by mal.importer.status.collectAsState()
    val result by mal.result.collectAsState()
    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier =
                Modifier
                    .widthIn(max = 480.dp)
                    .background(MaterialTheme.colorScheme.surface, BenflixShapes.Panel)
                    .padding(24.dp),
        ) {
            Text("Anime list", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text =
                    if (malName != null) {
                        "MyAnimeList: signed in as $malName. Anime episodes you finish on Glowfin are ticked off on your list."
                    } else {
                        "MyAnimeList: off. Sign in with your own account and anime episodes you finish are ticked off on your list."
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = .85f),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (malName == null) {
                    Button(onClick = { mal.signIn(context) }, scale = ButtonDefaults.scale(focusedScale = 1f)) {
                        Text("Sign in to MyAnimeList")
                    }
                } else {
                    Button(
                        onClick = { mal.bringIn() },
                        enabled = importing == null,
                        scale = ButtonDefaults.scale(focusedScale = 1f),
                    ) { Text("Bring in what I've watched") }
                    Button(onClick = { mal.signOut() }, scale = ButtonDefaults.scale(focusedScale = 1f)) {
                        Text("Sign out", color = Color.Unspecified)
                    }
                }
            }
            (importing ?: result)?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Text(
                text =
                    if (aniName != null) {
                        "AniList (extra): signed in as $aniName. Episodes are ticked off there too."
                    } else {
                        "AniList (extra): off. Only if you also keep a list on AniList."
                    },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = .85f),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (aniName == null) {
                    Button(onClick = { aniList.signIn(context) }, scale = ButtonDefaults.scale(focusedScale = 1f)) {
                        Text("Sign in to AniList")
                    }
                } else {
                    Button(onClick = { aniList.signOut() }, scale = ButtonDefaults.scale(focusedScale = 1f)) {
                        Text("Sign out of AniList", color = Color.Unspecified)
                    }
                }
                Button(onClick = onDismiss, scale = ButtonDefaults.scale(focusedScale = 1f)) { Text("Done") }
            }
        }
    }
}
