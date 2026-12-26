package com.github.damontecres.wholphin.ui.games

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.QuickJoin
import com.github.damontecres.wholphin.services.QuickJoinInvite
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import javax.inject.Inject

/** Quick Join (calm W9 / F2): the TV telling phones it waits for players, and the phone's Join card and bar */
@HiltViewModel
class QuickJoinViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        fun announce(
            open: Boolean,
            kind: String,
            game: String,
            kidsOk: Boolean,
        ) {
            viewModelScope.launch(WholphinDispatchers.IO) {
                withContext(NonCancellable) {
                    QuickJoin.announce(api, serverRepository.currentUser?.id, open, kind, game, kidsOk)
                }
            }
        }

        /** Phone: Join was tapped, so open the right join screen (it picks the TV by itself) */
        fun join(invite: QuickJoinInvite) {
            QuickJoin.join(invite)
            navigationManager.navigateTo(if (invite.kind == "ember") Destination.EmberRoad else Destination.PartyJoin)
        }
    }

/**
 * TV: while [waiting] is true, phones signed in to Tower hear that this game waits for players (again about once a
 * minute, for phones opened later); when it stops waiting or the page closes they hear it's closed. Phones do nothing
 * here.
 */
@Composable
fun QuickJoinHost(
    waiting: Boolean,
    kind: String,
    game: String,
    kidsOk: Boolean,
    viewModel: QuickJoinViewModel = hiltViewModel(),
) {
    if (!rememberIsTv()) return
    LaunchedEffect(waiting, game) {
        if (!waiting) return@LaunchedEffect
        while (true) {
            viewModel.announce(true, kind, game, kidsOk)
            delay(QuickJoin.REPEAT_MS)
        }
    }
    val isWaiting by rememberUpdatedState(waiting)
    LaunchedEffect(waiting) {
        if (!waiting) viewModel.announce(false, kind, game, kidsOk)
    }
    DisposableEffect(kind) {
        onDispose { if (isWaiting) viewModel.announce(false, kind, game, kidsOk) }
    }
}

/**
 * Phone: the slim Join bar shown anywhere while a TV game waits for players (the same dark strip as the music bar).
 * One tap joins; the cross hides it for this lobby.
 */
@Composable
fun QuickJoinBar(
    modifier: Modifier = Modifier,
    viewModel: QuickJoinViewModel = hiltViewModel(),
) {
    if (rememberIsTv()) return
    val invite by QuickJoin.invite.collectAsState()
    LaunchedEffect(invite) {
        while (invite != null) {
            delay(30_000)
            QuickJoin.dropIfStale()
        }
    }
    val i = invite ?: return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .background(Glowfin.Raise, BenflixShapes.Panel)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Box(Modifier.size(8.dp).background(Glowfin.Aqua, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(
                i.game.ifBlank { "A game" } + " is waiting",
                color = BenflixColors.Text,
                fontSize = BenflixType.small,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "On ${i.tvName}",
                color = BenflixColors.Soft,
                fontSize = BenflixType.tag,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        JoinButton { viewModel.join(i) }
        Surface(
            onClick = QuickJoin::dismiss,
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors =
                ClickableSurfaceDefaults.colors(
                    containerColor = Glowfin.Raise,
                    contentColor = BenflixColors.Soft,
                    focusedContainerColor = Glowfin.Raise,
                    focusedContentColor = BenflixColors.Text,
                ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier = Modifier.size(44.dp),
        ) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                BenflixIconImage(BenflixIcon.CLOSE, color = BenflixColors.Soft, size = 16.dp, contentDescription = "Not now")
            }
        }
    }
}

/** Phone: the Join card on top of Games while a TV game waits for players */
@Composable
fun QuickJoinCard(
    modifier: Modifier = Modifier,
    viewModel: QuickJoinViewModel = hiltViewModel(),
) {
    if (rememberIsTv()) return
    val invite by QuickJoin.invite.collectAsState()
    val i = invite ?: return
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .background(Glowfin.Raise, BenflixShapes.Panel)
                .padding(16.dp),
    ) {
        Text("Join on ${i.tvName}", color = BenflixColors.Soft, fontSize = BenflixType.small)
        Text(
            i.game.ifBlank { "A game" } + " is waiting for players",
            color = BenflixColors.Text,
            fontSize = BenflixType.lead,
            fontWeight = FontWeight.Medium,
        )
        JoinButton { viewModel.join(i) }
    }
}

@Composable
private fun JoinButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = BenflixColors.FocusFill,
                contentColor = BenflixColors.OnFocusFill,
                focusedContainerColor = BenflixColors.FocusFill,
                focusedContentColor = BenflixColors.OnFocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Text(
            "Join",
            fontSize = BenflixType.small,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}
