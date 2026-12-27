@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.damontecres.wholphin.ui.games.ember

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.look.GameButton
import com.github.damontecres.wholphin.ui.games.look.GamePhone
import com.github.damontecres.wholphin.ui.games.look.GameStage
import com.github.damontecres.wholphin.ui.games.look.SIDE
import com.github.damontecres.wholphin.ui.games.look.WIDE
import com.github.damontecres.wholphin.ui.games.look.at
import com.github.damontecres.wholphin.ui.games.party.Words
import com.github.damontecres.wholphin.ui.games.turns.WhoIsPlaying
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixFont
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus

/**
 * Benflix "Ember Road": an old-school pixel adventure. Carry a dragon egg across a wild magical
 * land to Ember Peak, half trail journey (food, weather, a cart, a party) and half text adventure
 * (look, talk, take, use, cast, or type what you want to do). Choices change each run.
 */
@Composable
fun EmberRoadPage(
    modifier: Modifier = Modifier,
    viewModel: EmberViewModel = hiltViewModel(),
) {
    val isTv = rememberIsTv()
    // Music stops when the app goes to the background
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs =
            LifecycleEventObserver { _, e ->
                if (e == Lifecycle.Event.ON_STOP) viewModel.musicPaused = true
                if (e == Lifecycle.Event.ON_START) viewModel.musicPaused = false
            }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    BackHandler(
        enabled =
            viewModel.screen != EmberScreen.TITLE && viewModel.screen != EmberScreen.PLAY && viewModel.screen != EmberScreen.LOADING,
    ) {
        if (!viewModel.back()) viewModel.leaveGame()
    }
    Box(
        modifier
            .fillMaxSize()
            .background(EmberBg),
    ) {
        when (viewModel.screen) {
            EmberScreen.LOADING -> {
                Text("Loading Ember Road…", color = EmberText, fontSize = 20.sp, modifier = Modifier.align(Alignment.Center))
            }

            EmberScreen.FAILED -> {
                Text(
                    "Ember Road couldn't start. Try updating Glowfin.",
                    color = EmberText,
                    fontSize = 20.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            EmberScreen.TITLE -> {
                TitleScreen(viewModel, isTv)
            }

            EmberScreen.WHO -> {
                WhoIsPlaying(
                    title = "Ember Road",
                    least = 1,
                    most = EmberViewModel.PARTY,
                    onStart = viewModel::pickParty,
                    onLeave = { viewModel.goTo(EmberScreen.TITLE) },
                )
            }

            EmberScreen.SETUP -> {
                SetupScreen(viewModel, isTv)
            }

            EmberScreen.PLAY -> {
                EmberPlay(viewModel, isTv)
            }

            EmberScreen.GALLERY -> {
                GalleryScreen(viewModel, isTv)
            }

            EmberScreen.BOOK -> {
                BookScreen(viewModel, isTv)
            }

            EmberScreen.HOWTO -> {
                HowToScreen(viewModel, isTv)
            }
        }
    }
}

/** A page with a title that scrolls on phones and fits on TVs */
@Composable
private fun EmberPage(
    title: String,
    isTv: Boolean,
    scroll: Boolean = true,
    content: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier =
            Modifier
                .let { if (scroll) it.fillMaxSize().verticalScroll(rememberScrollState()) else it.fillMaxWidth() }
                .padding(horizontal = if (isTv) 48.dp else 16.dp, vertical = if (isTv) 28.dp else 16.dp),
    ) {
        Text(
            title,
            fontFamily = BenflixFont,
            fontWeight = FontWeight.Bold,
            fontSize = BenflixType.pageTitle,
            color = EmberGold,
            textAlign = TextAlign.Center,
        )
        content()
    }
}

// -----------------------------------------------------------------------------------------------
// The first page

/** A painted scene behind a whole page, dark enough to read on */
@Composable
private fun PaintedPage(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        WideScene("title", SceneOpts(), Modifier.fillMaxSize(), bottom = EmberArt.H)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x990C0D12), Color(0xD90C0D12), Color(0xF20C0D12))),
            ),
        )
        content()
    }
}

@Composable
private fun TitleScreen(
    vm: EmberViewModel,
    isTv: Boolean,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (isTv) first.tryRequestFocus() }
    val s = vm.story ?: return
    val saved = vm.saved
    val land = s.lands.firstOrNull { it.id == saved?.route?.lastOrNull() }?.name
    val acts =
        listOfNotNull(
            saved?.let { Act("carry", "Carry on the last trip", "Day ${it.day}, ${land.orEmpty()}") },
            Act("new", "New trip"),
            Act("endings", "Endings", "${vm.meta.endings.size} of ${s.endings.size}"),
            Act("creatures", "Creatures", "${vm.meta.book.size} of ${s.creatures.size}"),
            Act("how", "How to play"),
        )
    val words: @Composable () -> Unit = {
        Words("Ember Road", if (isTv) 46.sp else 34.sp, weight = FontWeight.SemiBold)
        Words(
            "Carry a dragon's egg across the kingdom and keep it warm. Everyone takes turns deciding what to do.",
            if (isTv) 19.sp else 17.sp,
            color = BenflixColors.Soft,
            modifier = Modifier.widthIn(max = 640.dp),
        )
        if (vm.meta.best > 0) {
            Words(
                "Your best trip: ${"%,d".format(vm.meta.best)} points",
                15.sp,
                color = BenflixColors.Muted,
            )
        }
    }
    val buttons: @Composable () -> Unit = {
        acts.forEachIndexed { i, act ->
            PickButton(
                act,
                onClick = {
                    when (act.id) {
                        "carry" -> vm.continueRun()
                        "new" -> vm.goTo(EmberScreen.WHO)
                        "endings" -> vm.goTo(EmberScreen.GALLERY)
                        "creatures" -> vm.goTo(EmberScreen.BOOK)
                        else -> vm.goTo(EmberScreen.HOWTO)
                    }
                },
                modifier =
                    Modifier
                        .then(if (isTv) Modifier.width(427.dp) else Modifier.fillMaxWidth())
                        .height(50.dp)
                        .then(if (i == 0) Modifier.focusRequester(first) else Modifier),
            )
        }
    }
    PaintedPage {
        if (isTv) {
            GameStage {
                Column(Modifier.at(SIDE, 60).width(WIDE.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { words() }
                Column(Modifier.at(SIDE, 226), verticalArrangement = Arrangement.spacedBy(6.dp)) { buttons() }
            }
        } else {
            GamePhone {
                Spacer(Modifier.height(40.dp))
                words()
                Spacer(Modifier.height(40.dp))
                buttons()
            }
        }
    }
}

// -----------------------------------------------------------------------------------------------
// Pick your party

internal val folkName = mapOf("human" to "Human", "elf" to "Elf", "dwarf" to "Dwarf", "fox" to "Fox folk")

private val tripWords = mapOf("short" to "About 15 minutes", "medium" to "About 30 minutes", "long" to "An hour or more")
private val levelWords = mapOf("easy" to "Easy", "normal" to "Normal", "hard" to "Hard")
private val cartWords = mapOf("wagon" to "Trusty wagon", "snail" to "Giant snail", "royal" to "Royal coach")

/** The one after [now], round and round */
private fun <T> List<T>.after(now: T): T = this[(indexOf(now) + 1) % size]

@Composable
private fun SetupScreen(
    vm: EmberViewModel,
    isTv: Boolean,
) {
    val s = vm.story ?: return
    var changing by remember { mutableIntStateOf(-1) }
    val go = remember { FocusRequester() }
    val change = remember { FocusRequester() }
    val who = vm.draft.getOrNull(changing)
    LaunchedEffect(changing) {
        if (isTv) (if (changing >= 0) change else go).tryRequestFocus()
    }
    BackHandler(enabled = who != null) { changing = -1 }
    val acts =
        if (who == null) {
            listOfNotNull(
                Act("go", "Set off"),
                Act("trip", "Trip", tripWords[vm.draftLength].orEmpty()),
                if (vm.kids) null else Act("level", "Level", levelWords[vm.draftDifficulty].orEmpty()),
                Act(
                    "pet",
                    "Pet",
                    s.names.pets
                        .firstOrNull { it.id == vm.draftPet }
                        ?.name ?: "None",
                ),
                Act("cart", "Cart", cartWords[vm.draftCart].orEmpty()),
            )
        } else {
            listOfNotNull(
                Act("look", "New look"),
                Act("folk", "They are", folkName[who.folk].orEmpty()),
                Act("skill", "Good at", EmberSkills[who.role]?.first.orEmpty()),
                Act(
                    "trait",
                    "Always",
                    who.traits
                        .firstOrNull()
                        ?.let { s.trait(it)?.name }
                        .orEmpty(),
                ),
                if (who.plays || vm.draft.size < 2) null else Act("home", "Leave them home"),
                Act("ok", "That's them"),
            )
        }
    val onPick: (Act) -> Unit = { act ->
        when (act.id) {
            "go" -> {
                vm.startJourney()
            }

            "trip" -> {
                vm.draftLength = tripWords.keys.toList().after(vm.draftLength)
            }

            "level" -> {
                vm.draftDifficulty = levelWords.keys.filterNot { vm.difficultyLocked(it) }.after(vm.draftDifficulty)
            }

            "pet" -> {
                vm.draftPet = (s.names.pets.map { it.id } + null).after(vm.draftPet)
            }

            "cart" -> {
                vm.draftCart = cartWords.keys.filterNot { vm.cartLocked(it) }.after(vm.draftCart)
            }

            "look" -> {
                vm.newLook(changing)
            }

            "folk" -> {
                vm.cycleFolk(changing)
            }

            "skill" -> {
                vm.cycleSkill(changing)
            }

            "trait" -> {
                vm.cycleTrait(changing)
            }

            "home" -> {
                vm.removeMember(changing)
                changing = -1
            }

            else -> {
                changing = -1
            }
        }
    }
    val note =
        if (who == null) {
            "Press OK on someone to change their look or what they are good at."
        } else {
            listOfNotNull(EmberSkills[who.role]?.second, who.traits.firstOrNull()?.let { s.trait(it)?.desc }).joinToString(" ")
        }
    val card: @Composable (Int, DraftMember, Modifier) -> Unit = { i, d, mod ->
        GameButton(
            onClick = { changing = i },
            fill = if (i == changing) BenflixColors.Text else null,
            onFill = BenflixColors.PlainPage,
            modifier = mod,
        ) { color ->
            val face: @Composable () -> Unit = {
                RoundFace(Member(d.name, d.folk, d.traits, face = d.face), if (isTv) 84.dp else 50.dp)
            }
            val about = "${folkName[d.folk]}, ${EmberSkills[d.role]?.first.orEmpty().lowercase()}"
            val company = if (d.plays) null else "Comes along"
            if (isTv) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    face()
                    Words(
                        d.name,
                        20.sp,
                        weight = FontWeight.SemiBold,
                        color = color,
                        lines = 1,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Words(about, 15.sp, color = color.copy(alpha = .72f), lines = 1)
                    if (company != null) Words(company, 13.sp, color = color.copy(alpha = .6f), lines = 1)
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                ) {
                    face()
                    Column {
                        Words(d.name, 18.sp, weight = FontWeight.SemiBold, color = color, lines = 1)
                        Words(listOfNotNull(about, company).joinToString(". "), 14.sp, color = color.copy(alpha = .72f), lines = 1)
                    }
                }
            }
        }
    }
    val buttons: @Composable (Int) -> Unit = { cols ->
        acts.chunked(cols).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEachIndexed { c, act ->
                    PickButton(
                        act,
                        onClick = { onPick(act) },
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(48.dp)
                                .then(if (r == 0 && c == 0) Modifier.focusRequester(if (who == null) go else change) else Modifier),
                    )
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    PaintedPage {
        if (isTv) {
            GameStage {
                Words("Pick your party", 34.sp, weight = FontWeight.SemiBold, lines = 1, modifier = Modifier.at(SIDE, 44))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.at(SIDE, 112).width(WIDE.dp),
                ) {
                    vm.draft.forEachIndexed { i, d -> card(i, d, Modifier.width(204.dp).height(204.dp)) }
                }
                Column(Modifier.at(SIDE, 334).width(WIDE.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Words(note, 16.sp, color = BenflixColors.Soft, lines = 2, modifier = Modifier.height(48.dp))
                    buttons(3)
                }
            }
        } else {
            GamePhone {
                Words("Pick your party", 26.sp, weight = FontWeight.SemiBold)
                vm.draft.forEachIndexed { i, d -> card(i, d, Modifier.fillMaxWidth().height(76.dp)) }
                Words(note.replace("Press OK on", "Tap"), 15.sp, color = BenflixColors.Soft)
                buttons(1)
            }
        }
    }
}

// -----------------------------------------------------------------------------------------------
// Endings, creatures, how to play

@Composable
private fun GalleryScreen(
    vm: EmberViewModel,
    isTv: Boolean,
) {
    val s = vm.story ?: return
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
    EmberPage("Endings found: ${vm.meta.endings.size} of ${s.endings.size}", isTv) {
        EmberButton("Back", onClick = { vm.goTo(EmberScreen.TITLE) }, focusRequester = first)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            s.endings.sortedBy { it.order }.forEach { e ->
                val found = e.id in vm.meta.endings
                Column(
                    Modifier
                        .walkable(isTv)
                        .width(if (isTv) 250.dp else 165.dp)
                        .background(EmberPanel, BenflixShapes.Card)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (found) {
                        PixelScene(e.scene, SceneOpts(), Modifier.fillMaxWidth(), animate = false)
                    } else {
                        Box(
                            Modifier.fillMaxWidth().height(if (isTv) 130.dp else 88.dp).background(Color(0xFF0C080E)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "?",
                                color = EmberDim,
                                fontSize = BenflixType.pageTitle,
                                fontFamily = BenflixFont,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Text(
                        if (found) e.title else "???",
                        color = if (found) EmberGold else EmberDim,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun BookScreen(
    vm: EmberViewModel,
    isTv: Boolean,
) {
    val s = vm.story ?: return
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
    val found = vm.meta.book + (vm.engine?.state?.book ?: emptySet())
    EmberPage("Creature book: ${found.size} of ${s.creatures.size}", isTv) {
        EmberButton("Back", onClick = { vm.goTo(EmberScreen.TITLE) }, focusRequester = first)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            s.creatures.forEach { c ->
                val met = c.id in found
                Column(
                    Modifier
                        .walkable(isTv)
                        .width(if (isTv) 200.dp else 160.dp)
                        .background(EmberPanel, BenflixShapes.Card)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PixelCreature(c.art, met, Modifier.fillMaxWidth())
                    Text(
                        if (met) c.name else "???",
                        color = if (met) EmberGold else EmberDim,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (met) Text(c.note, color = EmberText, fontSize = 13.sp)
                }
            }
        }
    }
}

private val howToLines =
    listOf(
        "The trip" to "Bring the dragon's egg to Ember Peak. Every trip is different, and there are lots of ways it can end.",
        "Taking turns" to "The screen says who decides. When you're good at something, like a bard who talks to a troll, it goes better.",
        "Risky or not" to "The words beside a choice say how likely it is to work, from risky to almost sure.",
        "The egg" to "Make camp to warm it. Keep it warm for enough days and it hatches on the way, and then Ember comes along to help.",
        "Food and gold" to "Everyone eats every day. Buy more food at a market, or find some on the road.",
        "Stops" to "Pick something to look at, and then what to do with it. Look at everything, there are secrets.",
        "Magic" to "Spells are strong, but the more you cast, the wilder they get. A night in camp calms them.",
        "Party and bag" to "See how everyone feels, go faster or slower, and read the journal. Your trip saves by itself.",
    )

/** TV: a card the remote can land on (so the page scrolls down to it), with a gold edge while it's picked */
@Composable
private fun Modifier.walkable(isTv: Boolean): Modifier {
    if (!isTv) return this
    var focused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { focused = it.isFocused }
        .focusable()
        .border(2.dp, if (focused) EmberGold else Color.Transparent, BenflixShapes.Card)
}

@Composable
private fun HowToScreen(
    vm: EmberViewModel,
    isTv: Boolean,
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
    // TV: the remote can't scroll plain words, so the page is laid out in two columns and shrinks to fit the screen
    val page: @Composable () -> Unit = {
        EmberPage("How to play", isTv, scroll = !isTv) {
            @Composable
            fun Part(
                part: List<Pair<String, String>>,
                modifier: Modifier,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
                    part.forEach { (h, b) ->
                        Text(h, color = EmberGold, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(b, color = EmberText, fontSize = 16.sp)
                    }
                }
            }
            if (isTv) {
                Row(horizontalArrangement = Arrangement.spacedBy(36.dp), modifier = Modifier.fillMaxWidth()) {
                    Part(howToLines.take(4), Modifier.weight(1f))
                    Part(howToLines.drop(4), Modifier.weight(1f))
                }
            } else {
                Part(howToLines, Modifier.widthIn(max = 900.dp))
            }
            EmberButton("Back", onClick = { vm.goTo(EmberScreen.TITLE) }, focusRequester = first)
        }
    }
    if (isTv) {
        com.github.damontecres.wholphin.ui.games
            .FitScreen(isTv = true) { page() }
    } else {
        page()
    }
}
