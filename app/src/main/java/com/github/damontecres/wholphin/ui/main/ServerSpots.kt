package com.github.damontecres.wholphin.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.services.HarborGlance
import com.github.damontecres.wholphin.services.TowerStatus
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.BenflixIconImage
import com.github.damontecres.wholphin.ui.setup.ProfilePicture
import com.github.damontecres.wholphin.ui.setup.ProfilePictureImage
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.UserDto
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

/*
 * The Server page from scratch (Ben 2026-12-27): what each of the four words shows, and the pages made only of lines.
 * The browser's copy is server/web/js/portal.js.
 */

/** What the pages need to get around: open a page, one of Tower's places, a pop-up, and the spot of each line */
internal class ServerWays(
    val open: (ServerLine) -> Unit,
    /** A page that isn't in the list: one of the six sentences, or a person */
    val openKey: (String) -> Unit,
    /** Where one of Tower's buttons says to go */
    val go: (String) -> Unit,
    val dialog: (ServerToolsDialog) -> Unit,
    /** Each line's spot, so Back from its page lands on it */
    val focusOf: (String) -> FocusRequester,
)

/** A line that opens a page */
private fun LazyListScope.pageLine(
    ways: ServerWays,
    line: ServerLine,
    value: String? = null,
    warn: Boolean = false,
) {
    item(key = "line-" + line.key) {
        SpotLine(
            title = line.title,
            value = value,
            warn = warn,
            onClick = { ways.open(line) },
            modifier = Modifier.focusRequester(ways.focusOf(line.key)),
        )
    }
}

internal fun LazyListScope.pageLines(
    ways: ServerWays,
    lines: List<ServerLine>,
) = lines.forEach { pageLine(ways, it) }

// ---------- Today ----------

/** "about 900 more movies": room anyone can picture (a movie on Tower is about 7 GB) */
internal fun roomWords(bytes: Long): String {
    val n = bytes / MOVIE_BYTES
    val about =
        when {
            n < 10 -> return if (n == 1L) "1 more movie" else "$n more movies"
            n < 100 -> (n + 5) / 10 * 10
            n < 1000 -> (n + 25) / 50 * 50
            else -> (n + 50) / 100 * 100
        }
    return "about %,d more movies".format(about)
}

private const val MOVIE_BYTES = 7_000_000_000L

private val COUNTS =
    listOf("", "One thing needs", "Two things need", "Three things need", "Four things need", "Five things need", "Six things need")

internal fun LazyListScope.todayItems(
    ways: ServerWays,
    needs: List<NeedLine>,
    tower: TowerStatus?,
    freeBytes: Long?,
    watching: List<WatchingNow>?,
    /** Still asking: nothing is known yet */
    checking: Boolean,
) {
    if (needs.isEmpty()) {
        item(key = "today-head") { SpotHead(if (checking) "Checking Tower…" else "Tower is fine.\nNothing needs you.") }
        if (!checking) {
            item(key = "today-say") {
                val going = tower?.downloads.orEmpty().count { !it.stuck }
                val coming =
                    when {
                        tower == null -> null
                        going == 0 -> "Nothing new is coming in right now."
                        else -> "New things are coming in: $going download" + (if (going == 1) "" else "s") + ", all moving."
                    }
                SpotSay(
                    listOfNotNull(coming, freeBytes?.takeIf { it > 0 }?.let { "There's room for ${roomWords(it)}." }).joinToString("\n"),
                )
            }
        }
    } else {
        item(key = "today-head") { SpotHead((COUNTS.getOrNull(needs.size) ?: "${needs.size} things need") + " you") }
        items(needs, key = { "need-" + it.key }) { SpotNeed(it) }
    }
    item(key = "today-wrong") {
        val wrong = ServerPage.WRONG.asLine()
        SpotButtons(
            listOf((if (needs.isEmpty()) "Something's wrong" else "Something else is wrong") to { ways.open(wrong) }),
            Modifier.padding(start = SPOT_PAD, top = 10.dp, bottom = 4.dp).focusRequester(ways.focusOf(wrong.key)),
            lead = needs.isEmpty(),
        )
    }
    item(key = "today-now") { SpotRowName("Watching now") }
    item(key = "today-watching") {
        val now = ServerPart.NOW.asLine()
        if (watching.isNullOrEmpty()) {
            SpotLine(
                title = if (watching == null) "Looking…" else "Nobody right now",
                value = "What everyone watched",
                onClick = { ways.open(now) },
                modifier = Modifier.focusRequester(ways.focusOf(now.key)),
            )
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(horizontal = SPOT_PAD, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth().focusRequester(ways.focusOf(now.key)).focusRestorer(),
            ) {
                items(watching, key = { it.sessionId }) { w -> WatchCard(w) { ways.open(now) } }
            }
        }
    }
}

/** Who is watching: a wide picture, then their face, name, and what and how long */
@Composable
private fun WatchCard(
    w: WatchingNow,
    onClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.width(208.dp)) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
            colors = ClickableSurfaceDefaults.colors(containerColor = ServerCardColor, focusedContainerColor = ServerCardColor),
            border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = BenflixShapes.Card)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
        ) {
            AsyncImage(
                model = w.wideUrl ?: w.posterUrl,
                contentDescription = "${w.who}, ${w.what}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Face(w.userId, w.who, 32.dp)
            Column(Modifier.weight(1f)) {
                Text(text = w.who, fontSize = BenflixType.small, fontWeight = FontWeight.Medium, color = BenflixColors.Text, maxLines = 1)
                Text(
                    text = listOfNotNull(w.what, if (w.paused) "paused" else w.timeLeft).joinToString(" · "),
                    fontSize = BenflixType.small,
                    color = BenflixColors.Soft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Face(
    id: UUID?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    ProfilePictureImage(
        picture = ProfilePicture.shown(id ?: UUID.nameUUIDFromBytes(name.lowercase().toByteArray()), name),
        contentDescription = null,
        modifier = modifier.size(size),
    )
}

// ---------- Something's wrong ----------

internal const val WRONG_KEY = "wrong-"

internal fun LazyListScope.wrongItems(
    ways: ServerWays,
    isTv: Boolean,
    onBack: () -> Unit,
) {
    item(key = "wrong-head") { SpotHead("What's going wrong?", ServerSpot.TODAY.word, onBack) }
    items(ServerWrong.entries.chunked(if (isTv) 2 else 1), key = { "wrong-" + it.first().name }) { pair ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = SPOT_PAD, vertical = 5.dp),
        ) {
            pair.forEach { w ->
                SpotTile(
                    title = w.title,
                    line = w.line,
                    onClick = { ways.openKey(WRONG_KEY + w.name) },
                    modifier = Modifier.weight(1f).focusRequester(ways.focusOf(WRONG_KEY + w.name)),
                )
            }
        }
    }
    item(key = "wrong-else") {
        val tell = ServerTool.FIX_LIST.asLine()
        SpotButtons(
            listOf("Something else, tell Claude" to { ways.open(tell) }),
            Modifier.padding(start = SPOT_PAD, top = 12.dp).focusRequester(ways.focusOf(tell.key)),
            lead = false,
        )
    }
}

/** What Tower found for one of the six: the finding big, its fixes, what was checked, and the pages that look closer */
internal fun LazyListScope.foundItems(
    ways: ServerWays,
    wrong: ServerWrong,
    card: TowerCard?,
    press: (TowerCardAction) -> Unit,
    onAgain: () -> Unit,
    onBack: () -> Unit,
) {
    // A Tower that hasn't updated itself yet doesn't know this card
    val lost = card != null && card.headline.isBlank()
    item(key = "found-head") {
        SpotHead(
            when {
                card == null -> "Checking…"
                lost -> "Tower couldn't check this yet"
                else -> card.headline
            },
            wrong.title,
            onBack,
        )
    }
    item(key = "found-say") {
        SpotSay(
            when {
                card == null -> "Tower is looking at everything that could cause this."
                lost -> "Tower gets new checks by itself within the hour. Until then, these pages help."
                else -> listOfNotNull(card.said, card.reason.takeIf { it.isNotBlank() }).joinToString("\n")
            },
        )
    }
    if (card != null) {
        item(key = "found-buttons") {
            SpotButtons(
                if (lost) listOf("Check again" to onAgain) else card.actions.map { a -> a.label to { press(a) } },
                Modifier.padding(start = SPOT_PAD, end = SPOT_PAD, top = 4.dp),
            )
        }
    }
    if (card != null && !lost && card.rows.isNotEmpty()) {
        item(key = "found-checked") { SpotRowName("What was checked") }
        item(key = "found-rows") {
            Column { card.rows.forEach { r -> SpotCheck(r, r.actions.map { a -> a.label to { press(a) } }) } }
        }
    }
    // (after the finding is in, so the remote starts on its first button and not down here)
    if (card != null) {
        item(key = "found-closer") { SpotRowName("Look closer") }
        pageLines(ways, wrong.more)
    }
}

// ---------- People ----------

internal const val WHO_KEY = "who:"
internal const val WHO_DEVICES = "who-devices:"
internal const val WHO_CAN = "who-can:"
internal const val WHO_WATCHED = "who-watched:"

/** Someone with an account, with what they are doing and which of their TVs are behind */
internal class PersonFacts(
    val user: UserDto,
    val devices: List<AppVersionRow>,
    val watched: List<WatchedLine>,
    /** "6 h", this month */
    val hours: String?,
    val watching: Boolean,
) {
    val name: String get() = user.name.orEmpty()
    val off: Boolean get() = user.policy?.isDisabled == true
    val behind: AppVersionRow? get() = devices.firstOrNull { it.outOfDate }
    val kids: Boolean
        get() = name.lowercase() in KIDS_NAMES || (user.policy?.maxParentalRating != null && user.policy?.isAdministrator != true)
    val warn: Boolean get() = off || behind != null
    val lastHere: String? get() = user.lastActivityDate?.toLocalDate()?.let { dayWords(it) }

    /** Under the name: one or two words */
    val state: String
        get() =
            when {
                off -> "Turned off"
                watching -> "Watching now"
                behind != null -> "Needs an update"
                else -> lastHere ?: "Never signed in"
            }

    /** The big sentence about them */
    val say: String
        get() =
            when {
                off -> "$name's profile is turned off"
                watching -> "$name is watching right now"
                behind != null -> "${behind?.deviceName.orEmpty()} needs an update"
                lastHere != null -> "$name was last here ${midLine(lastHere.orEmpty())}"
                else -> "$name never signed in yet"
            }

    val more: String
        get() {
            val top = watched.firstOrNull()?.title
            val hoursLine =
                when {
                    hours != null -> "Watched $hours this month" + (top?.let { ", lately $it" } ?: "") + "."
                    top != null -> "Lately watched $top."
                    else -> null
                }
            return listOfNotNull(hoursLine, canWords(user)).joinToString("\n")
        }
}

private val KIDS_NAMES = listOf("kid", "kids")

/** A day in the middle of a sentence: "today", but "Friday" */
private fun midLine(day: String): String = if (day == "Today" || day == "Yesterday") day.lowercase() else day

/** "Today", "Yesterday", "Friday", "Dec 3" */
private fun dayWords(day: LocalDate): String {
    val ago = LocalDate.now().toEpochDay() - day.toEpochDay()
    return when {
        ago <= 0 -> "Today"
        ago == 1L -> "Yesterday"
        ago < 7 -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US)
        else -> day.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))
    }
}

private fun canWords(user: UserDto): String {
    val screens = user.policy?.maxActiveSessions ?: 0
    return (if (user.policy?.enableRemoteAccess == false) "Can only watch at your house" else "Can watch at home and away") +
        when {
            screens <= 0 -> ", on any number of screens."
            screens == 1 -> ", on 1 screen at once."
            else -> ", on $screens screens at once."
        }
}

/** Everyone, you first, then who is watching, then who was here last; Kids at the end */
internal fun peopleFacts(
    people: List<UserDto>,
    versions: AppVersions?,
    history: List<WatchedEntry>?,
    activity: ActivityMonth?,
    watching: List<WatchingNow>?,
    me: UUID?,
): List<PersonFacts> =
    people
        .map { u ->
            PersonFacts(
                user = u,
                devices = versions?.rows.orEmpty().filter { it.userId == u.id },
                watched =
                    watchedLines(history.orEmpty().filter { it.userId == u.id })
                        .map { WatchedLine(it.title.removePrefix("${u.name} · "), it.sub) },
                hours =
                    activity
                        ?.people
                        ?.firstOrNull { it.name == u.name }
                        ?.time,
                watching = watching.orEmpty().any { it.userId == u.id },
            )
        }.sortedWith(
            compareByDescending<PersonFacts> { it.user.id == me }
                .thenBy { it.kids }
                .thenByDescending { it.watching }
                .thenByDescending { it.user.lastActivityDate },
        )

internal fun LazyListScope.peopleSpotItems(
    ways: ServerWays,
    people: List<PersonFacts>?,
    failed: Boolean,
    isTv: Boolean,
    /** Who the sentence is about: the face the remote was on last */
    lit: MutableState<String?>,
) {
    if (people == null) {
        item(key = "people-head") { SpotHead(if (failed) "Couldn't read the list of people" else "Finding everyone…") }
        return
    }
    if (isTv) {
        item(key = "people-faces") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = PaddingValues(start = SPOT_PAD, end = 48.dp, top = 12.dp, bottom = 10.dp),
                modifier =
                    Modifier.fillMaxWidth().focusRestorer(
                        people.firstOrNull()?.let { ways.focusOf(WHO_KEY + it.user.id) } ?: FocusRequester.Default,
                    ),
            ) {
                items(people, key = { it.user.id.toString() }) { p ->
                    FaceTile(
                        name = p.name,
                        state = p.state,
                        warn = p.warn,
                        onClick = { ways.openKey(WHO_KEY + p.user.id) },
                        modifier =
                            Modifier
                                .focusRequester(ways.focusOf(WHO_KEY + p.user.id))
                                .onFocusChanged { if (it.isFocused) lit.value = p.user.id.toString() },
                    ) { Face(p.user.id, p.name, FACE) }
                }
                item(key = "add") {
                    FaceTile(
                        name = "Add",
                        state = "",
                        warn = false,
                        onClick = { ways.dialog(ServerToolsDialog.AddPerson) },
                    ) { PlusFace(FACE) }
                }
            }
        }
        item(key = "people-say") {
            val p = people.firstOrNull { it.user.id.toString() == lit.value } ?: people.firstOrNull() ?: return@item
            Column {
                SpotHead(p.say)
                SpotSay(p.more)
                SpotButtons(
                    listOf(
                        "Open ${p.name}" to { ways.openKey(WHO_KEY + p.user.id) },
                        "Message everyone" to { ways.dialog(ServerToolsDialog.WritePopup) },
                    ),
                    Modifier.padding(start = SPOT_PAD, top = 6.dp, bottom = 10.dp),
                )
            }
        }
    } else {
        items(people, key = { it.user.id.toString() }) { p ->
            FaceLine(p.name, p.state, p.warn, { ways.openKey(WHO_KEY + p.user.id) }) { Face(p.user.id, p.name, PHONE_FACE) }
        }
        item(key = "people-add") {
            FaceLine("Add someone", null, false, { ways.dialog(ServerToolsDialog.AddPerson) }) { PlusFace(PHONE_FACE) }
        }
        item(key = "people-message") {
            SpotButtons(
                listOf("Message everyone" to { ways.dialog(ServerToolsDialog.WritePopup) }),
                Modifier.padding(start = SPOT_PAD, top = 10.dp, bottom = 10.dp),
                lead = false,
            )
        }
    }
    pageLine(ways, ServerPart.ACTIVITY.asLine())
    val old = people.sumOf { p -> p.devices.count { it.outOfDate } }
    pageLine(
        ways,
        ServerTool.VERSIONS.asLine(),
        if (old ==
            0
        ) {
            null
        } else if (old == 1) {
            "1 needs an update"
        } else {
            "$old need an update"
        },
        old > 0,
    )
    pageLine(ways, ServerTool.KIDS_RATINGS.asLine())
}

@Composable
private fun FaceTile(
    name: String,
    state: String,
    warn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    face: @Composable () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(FACE + 12.dp)) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
            border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CircleShape)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
            modifier = modifier,
        ) { face() }
        Text(
            text = name,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            color = BenflixColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(
            text = state,
            fontSize = BenflixType.badge,
            color = if (warn) BenflixColors.Check else BenflixColors.Soft,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun FaceLine(
    name: String,
    state: String?,
    warn: Boolean,
    onClick: () -> Unit,
    face: @Composable () -> Unit,
) {
    LineSurface(
        background = Color.Transparent,
        words = BenflixColors.Text,
        onClick = onClick,
        onLongClick = null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = SPOT_PAD, vertical = 8.dp),
        ) {
            face()
            Column {
                Text(text = name, fontSize = BenflixType.rowName, fontWeight = FontWeight.Medium, maxLines = 1)
                if (state != null) {
                    Text(text = state, fontSize = BenflixType.small, color = if (warn) BenflixColors.Check else BenflixColors.Soft)
                }
            }
        }
    }
}

@Composable
private fun PlusFace(size: Dp) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size).clip(CircleShape).background(ServerCardColor)) {
        BenflixIconImage(BenflixIcon.PLUS, color = LocalContentColor.current, size = size * .32f, contentDescription = null)
    }
}

private val FACE = 88.dp
private val PHONE_FACE = 54.dp

/** One person: their face at the left (above on phones), and everything about them as lines */
internal fun LazyListScope.personItems(
    ways: ServerWays,
    p: PersonFacts?,
    isTv: Boolean,
    onBack: () -> Unit,
) {
    if (p == null) {
        item(key = "who-head") { SpotHead("One moment…", ServerSpot.PEOPLE.word, onBack) }
        return
    }
    val facts =
        listOfNotNull(
            if (p.watching) {
                "Watching now"
            } else {
                p.lastHere?.let { "Last here ${midLine(it)}" } ?: "Never signed in"
            },
            p.hours?.let { "$it this month" },
        ).joinToString("\n")
    if (!isTv) {
        item(key = "who-head") { SpotHead(p.name, ServerSpot.PEOPLE.word, onBack) }
        item(key = "who-face") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(horizontal = SPOT_PAD, vertical = 8.dp),
            ) {
                Face(p.user.id, p.name, 84.dp)
                Text(text = facts, fontSize = BenflixType.body, color = BenflixColors.Soft)
            }
        }
        item(key = "who-lines") { PersonLines(ways, p) }
        return
    }
    item(key = "who") {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.width(210.dp).padding(start = SPOT_PAD)) {
                Face(p.user.id, p.name, 126.dp)
                Text(
                    text = p.name,
                    fontSize = BenflixType.pageTitle,
                    fontWeight = FontWeight.Light,
                    color = BenflixColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = facts, fontSize = BenflixType.body, color = BenflixColors.Soft)
            }
            Column(Modifier.weight(1f)) { PersonLines(ways, p) }
        }
    }
}

@Composable
private fun PersonLines(
    ways: ServerWays,
    p: PersonFacts,
) {
    val id = p.user.id
    val behind = p.behind
    val opens: @Composable (String, String, String?, Boolean) -> Unit = { key, title, value, warn ->
        SpotLine(
            title = title,
            value = value,
            warn = warn,
            onClick = { ways.openKey(key) },
            modifier = Modifier.focusRequester(ways.focusOf(key)),
        )
    }
    Column {
        opens(
            WHO_DEVICES + id,
            "Devices",
            when {
                behind != null -> "${behind.deviceName} needs an update"
                p.devices.isEmpty() -> "None yet"
                p.devices.size == 1 -> "1, up to date"
                else -> "${p.devices.size}, all up to date"
            },
            behind != null,
        )
        val screens = p.user.policy?.maxActiveSessions ?: 0
        opens(
            WHO_CAN + id,
            "What ${p.name} can do",
            (if (p.user.policy?.enableRemoteAccess == false) "Home only" else "Home and away") +
                if (screens > 0) ", ${screensLabel(screens)}" else "",
            false,
        )
        opens(WHO_WATCHED + id, "What ${p.name} watched", p.watched.firstOrNull()?.title ?: "Nothing this week", false)
        if (p.kids) {
            val ratings = ServerTool.KIDS_RATINGS.asLine()
            SpotLine(ratings.title, { ways.open(ratings) }, Modifier.focusRequester(ways.focusOf(ratings.key)))
        }
        SpotLine("Send a message", { ways.dialog(ServerToolsDialog.WritePopupTo(p.user)) })
        SpotLine("New password", { ways.dialog(ServerToolsDialog.Person(p.user)) })
        SpotLine("Sign out everywhere", { ways.dialog(ServerToolsDialog.SignOut(p.user)) })
        if (p.user.policy?.isAdministrator != true) {
            SpotLine("Remove ${p.name}", { ways.dialog(ServerToolsDialog.RemovePerson(p.user)) })
        }
    }
}

internal fun LazyListScope.personDeviceItems(
    ways: ServerWays,
    p: PersonFacts,
    onBack: () -> Unit,
) {
    item(key = "devices-head") { SpotHead("${p.name}'s devices", p.name, onBack) }
    if (p.devices.isEmpty()) item(key = "devices-none") { SpotLine("No TV or phone with Glowfin yet", onBack) }
    val nudge = { ways.dialog(ServerToolsDialog.WritePopupToMany(setOf(p.user.id), "Message to ${p.name}", UPDATE_MESSAGE)) }
    items(p.devices, key = { it.key }) { d ->
        SpotLine(
            title = d.deviceName,
            sub = listOfNotNull(d.versionText?.let { "Glowfin $it" }, seenText(d.lastSeen)).joinToString(", "),
            value =
                when {
                    d.outOfDate -> "Needs an update"
                    d.behind == null -> null
                    else -> "Up to date"
                },
            warn = d.outOfDate,
            onClick = { if (d.outOfDate) nudge() },
        )
    }
    if (p.behind != null) {
        item(key = "devices-nudge") {
            SpotButtons(listOf("Ask ${p.name} to update" to { nudge() }), Modifier.padding(start = SPOT_PAD, top = 12.dp))
        }
    }
}

internal fun LazyListScope.personCanItems(
    ways: ServerWays,
    p: PersonFacts,
    libraries: List<BaseItemDto>?,
    onAllowed: (PersonAllowed) -> Unit,
    /** null: every library */
    onLibrary: (UUID?) -> Unit,
    onBack: () -> Unit,
) {
    val policy = p.user.policy
    item(key = "can-head") { SpotHead("What ${p.name} can do", p.name, onBack) }
    items(
        // The admin can't switch their own account off
        PersonAllowed.entries.filter { it != PersonAllowed.ACCOUNT || policy?.isAdministrator != true },
        key = { it.name },
    ) { what -> SpotLine(title = what.title, sub = what.line, on = what.isOn(policy), onClick = { onAllowed(what) }) }
    item(key = "can-screens") {
        SpotLine(
            "Screens at the same time",
            { ways.dialog(ServerToolsDialog.Screens(p.user)) },
            value = screensLabel(policy?.maxActiveSessions),
        )
    }
    item(key = "can-quality") {
        SpotLine(
            "Picture quality away from home",
            { ways.dialog(ServerToolsDialog.AwayQuality(p.user)) },
            value = awayQualityLabel(policy?.remoteClientBitrateLimit),
        )
    }
    item(key = "can-libraries") { SpotRowName("Libraries ${p.name} can see") }
    val all = policy?.enableAllFolders != false
    item(key = "can-all") {
        SpotLine(title = "Everything", sub = "Every library, new ones too", on = all, onClick = { if (!all) onLibrary(null) })
    }
    items(libraries.orEmpty(), key = { "can-lib-" + it.id }) { lib ->
        SpotLine(title = lib.name.orEmpty(), on = all || lib.id in policy?.enabledFolders.orEmpty(), onClick = { onLibrary(lib.id) })
    }
}

internal fun LazyListScope.personWatchedItems(
    p: PersonFacts,
    onBack: () -> Unit,
) {
    item(key = "watched-head") { SpotHead("What ${p.name} watched", p.name, onBack) }
    if (p.watched.isEmpty()) item(key = "watched-none") { SpotLine("Nothing this week", onBack) }
    items(p.watched) { w -> SpotLine(title = w.title, sub = w.sub, onClick = {}) }
}

// ---------- Library ----------

internal fun LazyListScope.librarySpotItems(
    ways: ServerWays,
    library: LibraryNumbers?,
    disks: List<ServerDisk>?,
    tower: TowerStatus?,
    missing: Int,
    broken: Int,
    onScan: () -> Unit,
) {
    val free = disks.orEmpty().sumOf { it.freeBytes }
    val used = disks.orEmpty().sumOf { it.usedBytes }
    item(key = "library-head") { SpotHead(if (free > 0) "Room for ${roomWords(free)}" else "Your library") }
    if (free + used > 0) {
        item(key = "library-bar") {
            Box(
                Modifier
                    .padding(horizontal = SPOT_PAD, vertical = 6.dp)
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(BenflixShapes.Round)
                    .background(ServerCardColor),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((used.toFloat() / (used + free)).coerceIn(.02f, 1f))
                        .height(9.dp)
                        .background(Glowfin.Aqua, BenflixShapes.Round),
                )
            }
        }
    }
    library?.let {
        item(key = "library-say") {
            SpotSay(
                "%,d %s and %,d %s. %,d new this week.".format(
                    it.movies,
                    if (it.movies == 1) "movie" else "movies",
                    it.shows,
                    if (it.shows == 1) "show" else "shows",
                    it.addedThisWeek,
                ),
            )
        }
    }
    item(key = "library-scan") {
        SpotButtons(listOf("Look for new files" to onScan), Modifier.padding(start = SPOT_PAD, top = 6.dp, bottom = 12.dp))
    }
    val going = tower?.downloads.orEmpty().size
    val stuck = tower?.downloads.orEmpty().count { it.stuck }
    pageLine(
        ways,
        ServerTool.DOWNLOADS.asLine(),
        when {
            tower == null -> null
            stuck > 0 -> "$stuck stuck"
            going > 0 -> "$going, all moving"
            else -> "Nothing right now"
        },
        stuck > 0,
    )
    if (missing > 0) pageLine(ways, ServerTool.MISSING.asLine(), missing.toString())
    pageLine(ways, ServerTool.TIDY.asLine(), if (broken > 0) broken.toString() else null, broken > 0)
    pageLines(ways, listOf(ServerTool.POSTERS, ServerTool.SPACE, ServerTool.CHECKUP, ServerTool.MUSIC, ServerTool.SCAN).map { it.asLine() })
}

// ---------- Tower ----------

internal fun LazyListScope.towerSpotItems(
    ways: ServerWays,
    tower: TowerStatus?,
    problem: String?,
    harbor: HarborGlance?,
    drives: DriveList?,
    byItself: TowerCard?,
    crashes: TowerCard?,
    setupWaiting: Boolean,
) {
    val sick = tower?.healthLevel == "warn" || tower?.healthLevel == "bad"
    item(key = "tower-head") {
        SpotHead(
            when {
                tower == null && problem != null -> "Tower isn't answering"
                tower == null -> "Checking Tower…"
                sick -> tower.healthHeadline ?: "Tower needs a look"
                else -> upWords(tower.upSeconds)
            },
        )
    }
    item(key = "tower-say") { SpotSay(if (tower == null) problem.orEmpty() else towerFacts(tower, harbor)) }
    val down = brokenApps(tower).size
    pageLine(
        ways,
        ServerTool.APPS.asLine(),
        when {
            tower?.apps == null -> null
            down == 1 -> "1 needs you"
            down > 1 -> "$down need you"
            else -> "All ${tower.apps.count { it.running }} running"
        },
        down > 0,
    )
    val all = drives?.drives.orEmpty()
    val bad = all.count { !it.ok }
    pageLine(
        ways,
        ServerTool.DRIVES.asLine(),
        when {
            all.isEmpty() -> null
            bad > 0 -> "$bad with warning signs"
            all.size == 1 -> "Healthy"
            else -> "All ${all.size} healthy"
        },
        bad > 0,
    )
    val jobs = byItself?.rows.orEmpty().filter { it.on != null }
    val on = jobs.count { it.on == true }
    pageLine(
        ways,
        ServerPage.BY_ITSELF.asLine(),
        when {
            jobs.isEmpty() -> null
            on == jobs.size -> "$on jobs, all on"
            else -> "$on of ${jobs.size} on"
        },
        byItself?.level == "warn",
    )
    pageLine(ways, ServerPage.LATELY.asLine(), crashes?.headline?.takeIf { it.isNotBlank() })
    pageLine(ways, ServerPage.SETUP_ALL.asLine(), if (setupWaiting) "Needs one command" else "Up to date", setupWaiting)
    pageLine(ways, ServerPage.RESTART.asLine())
}

private fun upWords(seconds: Long?): String {
    if (seconds == null) return "Tower is running"
    val days = seconds / 86_400
    val hours = (seconds / 3600).coerceAtLeast(1)
    return "Running well for " +
        when {
            days == 1L -> "1 day"
            days > 1 -> "$days days"
            hours == 1L -> "1 hour"
            else -> "$hours hours"
        }
}

/** "52°, not busy, and plugged into the wall." */
private fun towerFacts(
    tower: TowerStatus,
    harbor: HarborGlance?,
): String {
    val facts =
        listOfNotNull(
            harbor?.cpuTemp?.let { "$it°" },
            tower.cpu?.let {
                when {
                    it >= 85 -> "very busy"
                    it >= 50 -> "a bit busy"
                    else -> "not busy"
                }
            },
            when (harbor?.power) {
                "mains" -> "plugged into the wall"
                "battery" -> "running on its battery"
                else -> null
            },
        )
    val words =
        when (facts.size) {
            0 -> return ""
            1 -> facts[0]
            2 -> facts.joinToString(" and ")
            else -> facts.dropLast(1).joinToString(", ") + ", and " + facts.last()
        }
    return words.replaceFirstChar { it.uppercase() } + "."
}

/** Seven jobs, one switch each. The line opens everything about that job, the switch beside it turns it on or off */
internal fun LazyListScope.byItselfItems(
    ways: ServerWays,
    card: TowerCard?,
    press: (TowerCardAction) -> Unit,
    onBack: () -> Unit,
) {
    item(key = "self-head") { SpotHead(ServerPage.BY_ITSELF.title, ServerSpot.TOWER.word, onBack) }
    val jobs = card?.rows.orEmpty().filter { it.on != null }
    when {
        card == null -> item(key = "self-wait") { SpotSay("Asking Tower…") }
        jobs.isEmpty() -> pageLines(ways, ServerTool.jobs.map { it.asLine() })
    }
    card?.said?.let { said -> item(key = "self-said") { SpotSay(said) } }
    items(jobs, key = { "job-" + it.title }) { job ->
        val isTv = rememberIsTv()
        val warn = job.light == "warn" || job.light == "bad"
        val page = job.go?.let { ServerMap.go(it) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            SpotLine(
                title = job.title,
                value = job.sub.takeIf { isTv && it.isNotBlank() },
                sub = job.sub.takeIf { !isTv && it.isNotBlank() },
                warn = warn,
                onClick = { page?.let(ways.open) },
                modifier = Modifier.weight(1f).then(page?.let { Modifier.focusRequester(ways.focusOf(it.key)) } ?: Modifier),
            )
            LineSurface(
                background = Color.Transparent,
                words = BenflixColors.Text,
                onClick = { job.actions.firstOrNull()?.let(press) },
                onLongClick = null,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 44.dp).padding(horizontal = SPOT_PAD)) {
                    SpotSwitch(job.on == true)
                }
            }
        }
    }
    item(key = "self-more") { SpotRowName("More") }
    pageLines(
        ways,
        listOf(
            ServerTool.HEALTH_FIX,
            ServerTool.ONE_PACE,
            ServerTool.SPECIALS,
            ServerTool.SKIPPED_GROUPS,
            ServerTool.CHORES,
        ).map { it.asLine() },
    )
}

internal fun LazyListScope.latelyItems(
    ways: ServerWays,
    onBack: () -> Unit,
) {
    item(key = "lately-head") { SpotHead(ServerPage.LATELY.title, ServerSpot.TOWER.word, onBack) }
    pageLines(
        ways,
        listOf(ServerTool.HEALTH.asLine(), ServerPart.WEEK.asLine(), ServerTool.CRASHES.asLine(), ServerTool.DIARY.asLine()),
    )
}

internal fun LazyListScope.setupAllItems(
    ways: ServerWays,
    waiting: Boolean,
    onBack: () -> Unit,
) {
    item(key = "setup-head") { SpotHead(ServerPage.SETUP_ALL.title, ServerSpot.TOWER.word, onBack) }
    pageLine(ways, ServerTool.SETUP.asLine(), if (waiting) "Needs one command" else "Up to date", waiting)
    pageLines(ways, listOf(ServerTool.ADDONS, ServerTool.BOOKS, ServerTool.TRY, ServerTool.JELLYFIN).map { it.asLine() })
}

internal fun LazyListScope.restartItems(
    ways: ServerWays,
    /** When a planned restart will happen, in words */
    planned: String?,
    onRestart: () -> Unit,
    onCallOff: () -> Unit,
    onBack: () -> Unit,
) {
    item(key = "restart-head") { SpotHead(ServerPage.RESTART.title, ServerSpot.TOWER.word, onBack) }
    if (planned != null) {
        item(key = "restart-planned") {
            SpotLine("Call off the restart", onCallOff, sub = "Jellyfin restarts at $planned. Everyone was warned.", warn = true)
        }
    }
    item(key = "restart-jellyfin") {
        SpotLine("Restart Jellyfin", onRestart, sub = "Fixes most odd problems. You can warn everyone first.")
    }
    item(key = "restart-app") {
        val apps = ServerTool.APPS.asLine()
        SpotLine(
            "Restart one app",
            { ways.open(apps) },
            Modifier.focusRequester(ways.focusOf(apps.key)),
            sub = "Pick it from the list of apps.",
        )
    }
    item(key = "restart-all") {
        SpotCheck(
            TowerCardRow(
                light = "off",
                title = "Restart all of Tower",
                sub = "Open Unraid, then Main, and press Reboot at the bottom. It takes about five minutes.",
                actions = emptyList(),
            ),
            emptyList(),
        )
    }
}
