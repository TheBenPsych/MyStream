package com.github.damontecres.wholphin.ui.games.turns

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.games.table.TableButton
import com.github.damontecres.wholphin.ui.games.table.TableLine
import com.github.damontecres.wholphin.ui.games.table.TableTitle
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.setup.PictureGroup
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject

/** Remembers on this device who played last and the names people typed, so the next game starts with the same group */
@HiltViewModel
class WhoIsPlayingViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val serverRepository: ServerRepository,
        private val serverDao: JellyfinServerDao,
    ) : ViewModel() {
        private val prefs = context.getSharedPreferences("glowfin_turns", Context.MODE_PRIVATE)
        private val _picks = MutableStateFlow<TurnPicks?>(null)
        val picks: StateFlow<TurnPicks?> = _picks

        fun load(most: Int) {
            if (_picks.value != null) return
            viewModelScope.launchIO {
                val me = serverRepository.currentUser
                val saved =
                    try {
                        me?.let { serverDao.getServer(it.serverId)?.users }.orEmpty()
                    } catch (ex: Exception) {
                        Timber.w(ex, "Couldn't read the profiles for a game")
                        emptyList()
                    }
                val profiles =
                    (listOfNotNull(me) + saved)
                        .distinctBy { it.id }
                        .map {
                            TurnPlayer(
                                TurnPlayer.PROFILE + it.id,
                                TurnPicks
                                    .cleanName(
                                        it.name
                                            .orEmpty()
                                            .trim()
                                            .substringBefore(' '),
                                    ).ifEmpty { "Player" },
                                ProfilePicture.shown(it.id, it.name).number,
                            )
                        }
                val last = prefs.getString(PLAYED, null)?.split('\n').orEmpty()
                val start = TurnPicks.start(profiles + guests(), last, profiles.firstOrNull()?.key, most)
                _picks.update { it ?: start }
            }
        }

        private fun guests(): List<TurnPlayer> =
            try {
                prefs.getString(GUESTS, null)?.let { Json.decodeFromString<List<TurnPlayer>>(it) }.orEmpty()
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't read the names typed for games")
                emptyList()
            }

        fun toggle(
            key: String,
            most: Int,
        ) = _picks.update { it?.toggle(key, most) }

        fun add(
            typed: String,
            most: Int,
        ) = _picks.update { picks ->
            picks?.add(typed, ProfilePicture.entries.filter { it.group == PictureGroup.CHARACTERS }.map { it.number }, most)
        }

        /** Keeps this group for the next game */
        fun keep() {
            val now = _picks.value ?: return
            prefs.edit {
                putString(PLAYED, now.picked.joinToString("\n"))
                putString(GUESTS, Json.encodeToString(now.people.filter { it.guest }))
            }
        }

        private companion object {
            const val PLAYED = "played"
            const val GUESTS = "guests"
        }
    }

/**
 * "Who's playing?" before a game that is shared on one screen. Everyone with a profile on this device is there with
 * their picture, and anyone else types a name or an initial. Gives the game its players in the order they were picked.
 *
 * @param extra a game's own choices under the faces; it gets how many people play right now
 */
@Composable
fun WhoIsPlaying(
    title: String,
    least: Int,
    most: Int,
    onStart: (List<TurnPlayer>) -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WhoIsPlayingViewModel = hiltViewModel(),
    extra: (@Composable (people: Int) -> Unit)? = null,
) {
    LaunchedEffect(Unit) { viewModel.load(most) }
    val loaded by viewModel.picks.collectAsState()
    var naming by rememberSaveable { mutableStateOf(false) }
    var named by remember { mutableStateOf(false) }
    val picks = loaded
    if (picks == null) {
        BackHandler { onLeave() }
        return
    }
    if (naming) {
        NameStep(
            onDone = {
                viewModel.add(it, most)
                named = true
                naming = false
            },
            onCancel = {
                named = true
                naming = false
            },
            modifier = modifier,
        )
    } else {
        Faces(
            title = title,
            picks = picks,
            least = least,
            most = most,
            startAtAdd = named,
            onToggle = { viewModel.toggle(it, most) },
            onAdd = { naming = true },
            onStart = {
                viewModel.keep()
                onStart(picks.playing)
            },
            onLeave = onLeave,
            extra = extra,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Faces(
    title: String,
    picks: TurnPicks,
    least: Int,
    most: Int,
    /** Just back from typing a name: the remote stays by "Add someone", so a whole family goes quickly */
    startAtAdd: Boolean,
    onToggle: (String) -> Unit,
    onAdd: () -> Unit,
    onStart: () -> Unit,
    onLeave: () -> Unit,
    extra: (@Composable (people: Int) -> Unit)?,
    modifier: Modifier,
) {
    BackHandler { onLeave() }
    val people = picks.playing.size
    val ready = people >= least
    val full = people >= most
    val first = remember { FocusRequester() }
    val startHere = remember { ready && !startAtAdd }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        Text(title, fontSize = BenflixType.lead, fontWeight = FontWeight.SemiBold, color = BenflixColors.Games)
        TableTitle("Who's playing?")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.widthIn(max = 860.dp),
        ) {
            picks.people.forEach { player ->
                val seat = picks.seat(player.key)
                PersonTile(
                    name = player.name,
                    playing = seat >= 0,
                    onClick = { onToggle(player.key) },
                ) { TurnFace(player, seat, 76.dp, lit = seat >= 0) }
            }
            PersonTile(
                name = "Add someone",
                playing = false,
                onClick = { if (!full) onAdd() },
                modifier = if (startHere) Modifier else Modifier.focusRequester(first),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(
                                76.dp,
                            ).background(BenflixColors.Raised, CircleShape)
                            .border(1.dp, BenflixColors.Line, CircleShape),
                ) {
                    BenflixIconImage(BenflixIcon.PLUS, color = BenflixColors.Soft, size = 30.dp)
                }
            }
        }
        TableLine(
            when {
                !ready -> if (least - people == 1) "Pick one more player." else "Pick at least $least players."
                full -> "That's everyone: $most is the most for this game."
                people == 1 -> "1 player. Pick more people to take turns."
                else -> "$people players. You take turns in the order you picked."
            },
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
        ) {
            extra?.invoke(people)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TableButton("Back", onLeave, modifier = Modifier.weight(1f), wide = true)
                TableButton(
                    "Start",
                    { if (ready) onStart() },
                    primary = ready,
                    modifier = Modifier.weight(2f).then(if (startHere) Modifier.focusRequester(first) else Modifier),
                    wide = true,
                )
            }
        }
    }
}

@Composable
private fun PersonTile(
    name: String,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    face: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = BenflixColors.FocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.onFocusChanged { focused = it.isFocused }.semantics { selected = playing },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.width(104.dp).padding(vertical = 8.dp),
        ) {
            face()
            Text(
                name,
                fontSize = BenflixType.small,
                fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Normal,
                color =
                    when {
                        focused -> BenflixColors.OnFocusFill
                        playing -> BenflixColors.Text
                        else -> BenflixColors.Soft
                    },
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Typing a name or an initial. It sits at the top, so a TV's keyboard doesn't cover it. */
@Composable
private fun NameStep(
    onDone: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier,
) {
    BackHandler { onCancel() }
    var typed by rememberSaveable { mutableStateOf("") }
    val box = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        box.tryRequestFocus()
        keyboard?.show()
    }
    val ready = TurnPicks.cleanName(typed).isNotEmpty()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
    ) {
        TableTitle("Who else is playing?")
        TableLine("Type a name, or just a letter.")
        BasicTextField(
            value = typed,
            onValueChange = { typed = it.replace("\n", "").take(TurnPicks.NAME_LONGEST) },
            singleLine = true,
            textStyle =
                TextStyle(
                    fontFamily = BenflixFont,
                    color = BenflixColors.Text,
                    fontSize = BenflixType.pageTitle,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                ),
            cursorBrush = SolidColor(BenflixColors.Text),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (ready) onDone(typed) else keyboard?.hide() }),
            modifier =
                Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .focusRequester(box)
                    // The box keeps "down" for itself when it comes from a phone used as the remote
                    .onPreviewKeyEvent { e ->
                        val down = e.key == Key.DirectionDown
                        if (down && e.type == KeyEventType.KeyDown) focusManager.moveFocus(FocusDirection.Down)
                        down
                    }.background(BenflixColors.Raised, BenflixShapes.Card)
                    .border(2.dp, BenflixColors.Focus, BenflixShapes.Card)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
            TableButton("Cancel", onCancel, modifier = Modifier.weight(1f), wide = true)
            TableButton("Add", { if (ready) onDone(typed) }, primary = ready, modifier = Modifier.weight(2f), wide = true)
        }
    }
}
