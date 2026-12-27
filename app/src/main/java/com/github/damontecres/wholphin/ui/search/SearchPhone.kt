package com.github.damontecres.wholphin.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.components.BenflixTipId
import com.github.damontecres.wholphin.ui.components.BenflixTipLine
import com.github.damontecres.wholphin.ui.nav.LocalTopBarOverlap
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay

/**
 * Search on a phone or tablet (Ben 2026-12-26): the same page with the phone's own keyboard. The word you type is the
 * title; a tap on a cover opens it, or its ask sheet, at once.
 */
@Composable
internal fun SearchPhone(
    query: State<String>,
    onType: (String) -> Unit,
    /** The keyboard's Search key: look now, don't wait */
    onSearchNow: () -> Unit,
    talk: State<(() -> Unit)?>,
    presses: SearchPresses,
    viewModel: SearchViewModel,
    modifier: Modifier = Modifier,
) {
    val shown by viewModel.shown.collectAsState()
    val rows = coverRows(shown, viewModel, phone = true)
    val spots = remember { CoverSpots().apply { comeBack = viewModel.lastOpened } }
    LaunchedEffect(Unit) { viewModel.lastOpened = null }
    var all by rememberSaveable { mutableStateOf<String?>(null) }
    val allRow = all?.let { name -> rows.firstOrNull { it.key == name } }
    val top = LocalTopBarOverlap.current
    if (allRow != null) {
        BackHandler { all = null }
        SeeAllPage(
            row = allRow,
            words = shown.fixed ?: shown.typed,
            isTv = false,
            top = top + 8.dp,
            spots = spots,
            onOpen = presses.onOpen,
            onMore = presses.onMore,
            isHidden = presses.isHidden,
            modifier = modifier,
        )
        return
    }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Only an empty Search brings the keyboard up; coming back to results it would cover them
        delay(FIRST_FOCUS_MS)
        if (query.value.isBlank()) field.tryRequestFocus()
    }
    Column(modifier.fillMaxSize().padding(top = top)) {
        TypedWord(
            query = query,
            onType = onType,
            onSearchNow = onSearchNow,
            talk = talk.value,
            field = field,
        )
        PhoneShowing(shown, query)
        BenflixTipLine(tip = BenflixTipId.SEARCH, modifier = Modifier.padding(horizontal = 16.dp))
        Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
            if (rows.isNotEmpty()) {
                key(shown.typed) {
                    CoverRows(
                        rows = rows,
                        tall = if (shown.typed.isEmpty()) START_COVER else RESULT_COVER,
                        isTv = false,
                        spots = spots,
                        onOpen = presses.onOpen,
                        onMore = presses.onMore,
                        onSeeAll = { all = it.key },
                        isHidden = presses.isHidden,
                        modifier = Modifier.fillMaxSize(),
                        under = if (shown.askFailed) ({ AskFailedLine(Modifier.padding(horizontal = 16.dp)) }) else null,
                    )
                }
            } else if (shown.typed.isNotEmpty() && !shown.looking) {
                NothingFound(shown, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

@Composable
private fun PhoneShowing(
    shown: SearchShown,
    query: State<String>,
) = ShowingWords(shown, query.value, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp))

@Composable
private fun TypedWord(
    query: State<String>,
    onType: (String) -> Unit,
    onSearchNow: () -> Unit,
    talk: (() -> Unit)?,
    field: FocusRequester,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val typed = query.value
    val style =
        LocalTextStyle.current.copy(
            color = BenflixColors.Text,
            fontSize = if (typed.length > LONG_WORD) 20.sp else 27.sp,
            fontWeight = FontWeight.Light,
        )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(60.dp).padding(start = 16.dp, end = 4.dp),
    ) {
        BasicTextField(
            value = typed,
            onValueChange = onType,
            textStyle = style,
            singleLine = true,
            cursorBrush = SolidColor(Glowfin.Aqua),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions =
                KeyboardActions(
                    onSearch = {
                        keyboard?.hide()
                        onSearchNow()
                    },
                ),
            modifier = Modifier.weight(1f).focusRequester(field),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (typed.isEmpty()) {
                        Text(
                            "What are you looking for?",
                            color = BenflixColors.Muted,
                            style = style.copy(fontSize = BenflixType.pageTitle),
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        if (typed.isNotEmpty()) {
            RoundTap(BenflixIcon.CLOSE, "Clear") {
                onType("")
                field.tryRequestFocus()
            }
        } else if (talk != null) {
            RoundTap(BenflixIcon.MIC, "Talk", talk)
        }
    }
}

@Composable
private fun RoundTap(
    icon: BenflixIcon,
    words: String,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(48.dp).clickable(onClickLabel = words, role = Role.Button, onClick = onClick),
    ) {
        BenflixIconImage(icon, BenflixColors.Text, 22.dp, contentDescription = words)
    }
}

private const val LONG_WORD = 20
private const val FIRST_FOCUS_MS = 60L
private val START_COVER = 128.dp
private val RESULT_COVER = 144.dp
