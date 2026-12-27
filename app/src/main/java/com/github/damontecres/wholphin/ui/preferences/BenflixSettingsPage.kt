package com.github.damontecres.wholphin.ui.preferences

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.advancedPreferences
import com.github.damontecres.wholphin.preferences.basicPreferences
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BoardAct
import com.github.damontecres.wholphin.ui.components.BoardFoot
import com.github.damontecres.wholphin.ui.components.BoardRow
import com.github.damontecres.wholphin.ui.components.GroupWord
import com.github.damontecres.wholphin.ui.components.ListBoard
import com.github.damontecres.wholphin.ui.components.toTheRight
import com.github.damontecres.wholphin.ui.main.ServerGroup
import com.github.damontecres.wholphin.ui.main.ServerLine
import com.github.damontecres.wholphin.ui.main.ServerPageJump
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.LocalMeModel
import com.github.damontecres.wholphin.ui.nav.MeFrame
import com.github.damontecres.wholphin.ui.nav.MeSpot
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.OwnPart
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import kotlinx.coroutines.delay

/**
 * New UI 5 (Ben 2026-12-21, "Yes to all"): one part of the Settings list. The first one has no [hint]: it is the
 * settings people change most, always open. The rest are lines that fold, each saying how many settings it holds
 * (or [note], like "Update ready").
 */
data class SettingsFold(
    @param:StringRes val title: Int,
    @param:StringRes val hint: Int?,
    val groups: List<PreferenceGroup<AppPreferences>>,
    val icon: BenflixIcon? = null,
    val note: String? = null,
    val adminOnly: Boolean = false,
) {
    /** Its groups for the list: empty ones while it is folded, so every group keeps its place */
    fun shownGroups(open: Boolean): List<PreferenceGroup<AppPreferences>> =
        if (open || hint == null) groups else groups.map { PreferenceGroup(title = it.title, preferences = emptyList()) }

    fun count(
        preferences: AppPreferences,
        isShown: (AppPreference<AppPreferences, *>) -> Boolean,
    ): Int =
        groups.sumOf { group ->
            group.preferences.count { isShown(it) } +
                group.conditionalPreferences
                    .filter { it.condition.invoke(preferences) }
                    .sumOf { extra -> extra.preferences.count { isShown(it) } }
        }
}

/**
 * The settings changed most (each one also stays in its own group). TV also gets Surround to soundbar here, and
 * leaves out the phone-only ones; phones leave out the screensaver.
 */
private val mostChanged =
    PreferenceGroup(
        title = R.string.benflix_settings_most,
        preferences =
            listOf(
                AppPreference.SubtitleStyle,
                AppPreference.AutoPlayNextUp,
                AppPreference.ThemePref,
                AppPreference.ScreensaverSettings,
                AppPreference.MobileDataQualityPref,
                AppPreference.PhoneAlertsPref,
            ),
    )

private fun hintFor(
    @StringRes title: Int,
): Int =
    when (title) {
        R.string.benflix_settings_profile -> R.string.benflix_settings_hint_profile
        R.string.benflix_settings_watching -> R.string.benflix_settings_hint_watching
        R.string.benflix_settings_picture -> R.string.benflix_settings_hint_picture
        R.string.benflix_settings_look -> R.string.benflix_settings_hint_look
        R.string.benflix_settings_phone -> R.string.benflix_settings_hint_phone
        R.string.benflix_settings_parental -> R.string.benflix_settings_hint_parental
        else -> R.string.benflix_settings_hint_help
    }

/**
 * Jellyfin feel S1 (Ben 2026-12-16): a small line picture before each group, in the side menu's style, so a group
 * is found by its shape before its words are read.
 */
private fun iconFor(
    @StringRes title: Int,
): BenflixIcon =
    when (title) {
        R.string.benflix_settings_profile -> BenflixIcon.PERSON
        R.string.benflix_settings_watching -> BenflixIcon.PLAY
        R.string.benflix_settings_picture -> BenflixIcon.TV
        R.string.benflix_settings_look -> BenflixIcon.LOOK
        R.string.benflix_settings_parental -> BenflixIcon.PEOPLE
        R.string.benflix_settings_phone -> BenflixIcon.PHONE
        R.string.benflix_settings_advanced -> BenflixIcon.GEAR
        else -> BenflixIcon.HELP
    }

/**
 * Glowfin (S1): the 8 groups in Ben's order (You, Watching, Picture and sound, Look, Family, Phones and TVs,
 * Help, Behind the scenes), built from the same lists the settings search uses, so nothing can go missing.
 * An update that is ready says so on Help's line (the update is inside it).
 */
private fun buildFolds(
    isAdmin: Boolean,
    updateReady: Boolean,
): List<SettingsFold> =
    buildList {
        add(SettingsFold(title = R.string.benflix_settings_most, hint = null, groups = listOf(mostChanged)))
        basicPreferences.forEach { group ->
            if (group.title != R.string.more) {
                add(
                    SettingsFold(
                        title = group.title,
                        hint = hintFor(group.title),
                        groups = listOf(group),
                        icon = iconFor(group.title),
                        note = "Update ready".takeIf { updateReady && group.title == R.string.benflix_settings_help },
                    ),
                )
            } else if (isAdmin && AppPreference.AdvancedSettings in group.preferences) {
                // Approved ss-q-family: the family sees everything except Behind the scenes
                add(
                    SettingsFold(
                        title = R.string.benflix_settings_advanced,
                        hint = R.string.benflix_settings_hint_advanced,
                        groups = advancedPreferences,
                        icon = iconFor(R.string.benflix_settings_advanced),
                        adminOnly = true,
                    ),
                )
            }
        }
    }

/**
 * Glowfin Settings (New UI 5, Ben 2026-12-21; before that the groups down the left, pick S1). One list on every
 * screen: Find a setting, the ones people change most, then every group folded. OK or a tap opens a group right there.
 */
@Composable
fun BenflixSettingsPage(
    initialPreferences: AppPreferences,
    modifier: Modifier = Modifier,
    viewModel: PreferencesViewModel = hiltViewModel(),
) {
    val isTv = rememberIsTv()
    val currentUserDto by viewModel.currentUserDto.collectAsState()
    val isAdmin = currentUserDto?.policy?.isAdministrator == true
    // Get the Server page ready in the background for the admin
    com.github.damontecres.wholphin.ui.main
        .PreloadServerPage(isAdmin)
    val updateAlert =
        com.github.damontecres.wholphin.ui.components
            .rememberUpdateAlert()
    val folds = remember(isAdmin, updateAlert) { buildFolds(isAdmin, updateAlert) }
    var query by rememberSaveable { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    BackHandler(enabled = query.isNotBlank()) { query = "" }

    if (isTv) {
        SettingsTvPage(
            initialPreferences = initialPreferences,
            folds = folds,
            query = query,
            onFind = { showSearch = true },
            onAll = { query = "" },
            tools = if (isAdmin && query.length > 1) ServerGroup.find(query).take(MAX_SERVER_MATCHES) else emptyList(),
            onTool = { openServerPage(viewModel, it) },
            modifier = modifier,
        )
    } else {
        Column(modifier.fillMaxSize().benflixLookABackground()) {
            GlowfinPageHeading(stringResource(R.string.settings), Modifier.padding(start = LIST_EDGE + 6.dp))
            Box(Modifier.padding(horizontal = LIST_EDGE)) { FindBox(query = query, onClick = { showSearch = true }) }
            key(query) {
                if (isAdmin && query.isNotBlank()) {
                    Box(Modifier.padding(horizontal = LIST_EDGE, vertical = 8.dp)) {
                        ServerToolMatches(query, onOpen = { openServerPage(viewModel, it) })
                    }
                }
                PreferencesContent(
                    initialPreferences = initialPreferences,
                    preferenceScreenOption = PreferenceScreenOption.BASIC,
                    hostedFolds = folds,
                    hostedQuery = query.ifBlank { null },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }

    if (showSearch) {
        StringInputDialog(
            input =
                StringInput(
                    title = stringResource(R.string.benflix_settings_search),
                    value = query,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    onSubmit = {},
                ),
            onSave = {
                showSearch = false
                query = it.trim()
            },
            onDismissRequest = { showSearch = false },
        )
    }
}

/** A line at the end of one of the TV's groups that isn't a setting (Sign out) */
class SettingsMore(
    val title: String,
    val explain: String,
    val act: String,
    val onClick: () -> Unit,
)

/** The TV's one list of settings, as the groups on its left see it */
class SettingsBoard(
    val list: LazyListState,
) {
    /** The group (its title) the remote is in */
    var here by mutableStateOf<Int?>(null)
    var counts by mutableStateOf<Map<Int, Int>>(emptyMap())
    var moreIn: Map<Int, List<SettingsMore>> = emptyMap()

    /** The line of the list each group starts at */
    val startOf = HashMap<Int, Int>()
    private val firsts = HashMap<Int, FocusRequester>()
    private val words = HashMap<Int, FocusRequester>()

    /** A group's first setting */
    fun firstOf(group: Int) = firsts.getOrPut(group) { FocusRequester() }

    /** A group's name on the left */
    fun wordOf(group: Int) = words.getOrPut(group) { FocusRequester() }
}

/** Left from a setting goes to its group's name */
internal fun Modifier.goesLeftTo(word: FocusRequester): Modifier = focusProperties { left = word }

/**
 * Light Trails (Ben approved 2026-12-23), TV: the groups on the left, every setting in one list, and what the one you
 * are on does at the bottom with its choices. Find a setting is the last word at the top.
 */
@Composable
private fun SettingsTvPage(
    initialPreferences: AppPreferences,
    folds: List<SettingsFold>,
    query: String,
    onFind: () -> Unit,
    onAll: () -> Unit,
    /** The Server page's tools that match too */
    tools: List<ServerLine>,
    onTool: (ServerLine) -> Unit,
    modifier: Modifier,
) {
    val foot = remember { BoardFoot() }
    val listState = rememberLazyListState()
    val board = remember(listState) { SettingsBoard(listState) }
    val signOut = LocalMeModel.current?.item("Sign out")
    board.moreIn =
        if (signOut == null) {
            emptyMap()
        } else {
            mapOf(
                R.string.benflix_settings_profile to
                    listOf(SettingsMore("Sign out", "You need your password to sign in again on this TV.", "Sign out", signOut.onClick)),
            )
        }
    val scope = rememberCoroutineScope()
    val found = remember { FocusRequester() }
    LaunchedEffect(query) {
        if (query.isBlank()) return@LaunchedEffect
        delay(FOUND_MS)
        found.tryRequestFocus()
    }
    MeFrame(here = MeSpot.SETTINGS, modifier = modifier, findWord = "Find a setting", onFind = onFind, ownStart = true) { top ->
        ListBoard(
            foot = foot,
            modifier = Modifier.background(Glowfin.Ink).padding(top = top),
            groups = {
                if (query.isNotBlank()) {
                    GroupWord("Found", null, hot = false, here = true, onClick = { found.tryRequestFocus() }, modifier = Modifier)
                    GroupWord("Every setting", null, hot = false, here = false, onClick = onAll, modifier = Modifier)
                    return@ListBoard
                }
                folds.forEach { fold ->
                    OwnPart {
                        GroupWord(
                            // (the whole name is cut off at the left)
                            name = if (fold.title == R.string.benflix_settings_most) "Most changed" else stringResource(fold.title),
                            // (the first group is the settings you change most, all of them there again further down)
                            count =
                                if (fold.hint ==
                                    null
                                ) {
                                    null
                                } else {
                                    board.counts[fold.title]?.plus(board.moreIn[fold.title].orEmpty().size)
                                },
                            hot = fold.note != null,
                            here = (board.here ?: folds.first().title) == fold.title,
                            onClick = { board.firstOf(fold.title).tryRequestFocus() },
                            modifier =
                                Modifier
                                    .focusRequester(board.wordOf(fold.title))
                                    .onFocusChanged {
                                        if (!it.isFocused) return@onFocusChanged
                                        // (its first setting has to be on screen before Right can go to it)
                                        if (board.here != fold.title) {
                                            board.here = fold.title
                                            scope.launch { board.startOf[fold.title]?.let { at -> board.list.scrollToItem(at) } }
                                        }
                                    }.toTheRight { board.firstOf(fold.title).tryRequestFocus() },
                            explain = fold.hint?.let { stringResource(it) },
                        )
                    }
                }
            },
        ) {
            key(query) {
                Column(Modifier.fillMaxSize().focusRequester(found).focusGroup()) {
                    tools.forEach { line ->
                        BoardRow(
                            title = line.title,
                            value = "Server, " + line.group.title,
                            explain = line.line,
                            onClick = { onTool(line) },
                            acts = listOf(BoardAct("Open") { onTool(line) }),
                        )
                    }
                    PreferencesContent(
                        initialPreferences = initialPreferences,
                        preferenceScreenOption = PreferenceScreenOption.BASIC,
                        hostedFolds = folds,
                        hostedQuery = query.ifBlank { null },
                        board = board,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** How long the found settings take to be drawn before the remote goes to them */
private const val FOUND_MS = 150L

/** How far in the list's lines start (the settings list's own edge) */
private val LIST_EDGE = 16.dp

/**
 * Approved ss-family: the "Find a setting" box at the top of the list (for Ben it also finds Server tools).
 * The Server page uses it too, with its own [hint] ("Find a tool").
 */
@Composable
internal fun FindBox(
    query: String,
    onClick: () -> Unit,
    hint: String? = null,
) {
    val shape = BenflixShapes.Pill
    Surface(
        onClick = onClick,
        shape =
            androidx.tv.material3.ClickableSurfaceDefaults
                .shape(shape),
        colors =
            androidx.tv.material3.ClickableSurfaceDefaults.colors(
                containerColor = Glowfin.Raise,
                contentColor = Glowfin.Dim,
                focusedContainerColor = Glowfin.FocusRow,
                focusedContentColor = Glowfin.Text,
            ),
        border =
            androidx.tv.material3.ClickableSurfaceDefaults.border(
                border =
                    androidx.tv.material3.Border(
                        androidx.compose.foundation.BorderStroke(1.dp, Glowfin.Line),
                        shape = shape,
                    ),
                focusedBorder =
                    androidx.tv.material3.Border(
                        androidx.compose.foundation.BorderStroke(2.dp, Glowfin.Mark),
                        shape = shape,
                    ),
            ),
        scale =
            androidx.tv.material3.ClickableSurfaceDefaults
                .scale(focusedScale = 1f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            Icon(imageVector = BenflixIcon.SEARCH.vector, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = query.ifBlank { hint ?: stringResource(R.string.benflix_settings_search) },
                fontSize = 15.sp,
                color = if (query.isBlank()) Glowfin.Dim else Glowfin.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun openServerPage(
    viewModel: PreferencesViewModel,
    line: ServerLine,
) {
    ServerPageJump.key = line.key
    viewModel.navigationManager.navigateTo(Destination.ServerStatus)
}

/**
 * Approved ss-q-find: for Ben, "Find a setting" also finds Server tools (shown above the matching settings). They come
 * from the Server page's own list (full check 9C, 2026-12-21), so a new tool is always found, and OK opens it right away.
 */
@Composable
private fun ServerToolMatches(
    query: String,
    onOpen: (ServerLine) -> Unit,
) {
    if (query.trim().length < 2) return
    val found = remember(query) { ServerGroup.find(query) }
    if (found.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            text = "On the Server page",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = Glowfin.Dim,
            modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
        )
        found.take(MAX_SERVER_MATCHES).forEach { line ->
            GlowfinListRow(
                label = line.title,
                selected = false,
                supporting = "Server › " + line.group.title,
                chevron = true,
                onClick = { onOpen(line) },
            )
        }
    }
}

private const val MAX_SERVER_MATCHES = 5
