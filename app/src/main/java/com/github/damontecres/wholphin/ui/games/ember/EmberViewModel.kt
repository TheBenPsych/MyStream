package com.github.damontecres.wholphin.ui.games.ember

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.BenflixHighScores
import com.github.damontecres.wholphin.services.DisplayPreferencesService
import com.github.damontecres.wholphin.services.KidsMode
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.games.turns.TurnPlayer
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.jellyfin.sdk.api.client.ApiClient
import timber.log.Timber
import javax.inject.Inject
import kotlin.random.Random

enum class EmberScreen { LOADING, TITLE, WHO, SETUP, PLAY, GALLERY, BOOK, HOWTO, FAILED }

/** What this profile has found and done across all runs */
@Serializable
data class EmberMeta(
    val endings: MutableSet<String> = mutableSetOf(),
    val book: MutableSet<String> = mutableSetOf(),
    var runs: Int = 0,
    var best: Int = 0,
    val marks: MutableList<Mark> = mutableListOf(),
)

/** A trail marker someone left where their journey ended */
@Serializable
data class Mark(
    val land: String,
    val spot: Int,
    val line: String,
    val ending: String = "",
    val code: String = "",
)

/** The party being set up before a journey */
data class DraftMember(
    val name: String,
    val folk: String,
    val traits: List<String>,
    val face: Int,
    /** This person's skill (healer, merchant, ranger, bard, mage, smith) */
    val role: String = "healer",
    /** Somebody in the room plays them, so they get turns. The others come along for company. */
    val plays: Boolean = true,
)

/** The skills, in the order the setup button cycles through them */
val EmberSkills =
    linkedMapOf(
        "healer" to ("Healer" to "Brings extra herbs. Fevers are rarer."),
        "ranger" to ("Ranger" to "Brings a bow. Finds the way faster and hunts well."),
        "bard" to ("Bard" to "Brings a lute. Great at talking the party out of trouble."),
        "merchant" to ("Merchant" to "Brings more gold. Better prices at markets."),
        "mage" to ("Mage" to "Knows two more spells. Magic backfires less."),
        "smith" to ("Smith" to "Brings a hammer. Fixes the cart and opens locked things."),
    )

/** One button on screen */
data class Act(
    val id: String,
    val label: String,
    val hint: String = "",
)

@HiltViewModel
class EmberViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val displayPreferencesService: DisplayPreferencesService,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val prefs = context.getSharedPreferences("benflix_ember", Context.MODE_PRIVATE)
        private val gamePrefs = context.getSharedPreferences("benflix_games", Context.MODE_PRIVATE)

        var screen by mutableStateOf(EmberScreen.LOADING)
            private set

        /** Goes up whenever the game changes, so the screen redraws */
        var version by mutableIntStateOf(0)
            private set

        var story: Story? = null
            private set
        var engine: EmberEngine? = null
            private set

        /** A saved journey you can continue */
        var saved by mutableStateOf<RunState?>(null)
            private set

        var meta by mutableStateOf(EmberMeta())
            private set

        /** What just happened (travel, things done in a stop) */
        var log by mutableStateOf<Shown?>(null)
            private set

        var music by mutableStateOf(prefs.getBoolean("music", true))
            private set
        var crt by mutableStateOf(prefs.getBoolean("crt", false))
            private set

        val kids = KidsMode.isActive

        /** What the person at the remote just picked, for the page that shows what came of it */
        var picked by mutableStateOf("")
            private set

        // ---- family trail markers
        var family by mutableStateOf<List<Mark>>(emptyList())
            private set
        var myCode by mutableStateOf("???")
            private set

        // ---- setup
        val draft = mutableStateListOf<DraftMember>()
        var draftPet by mutableStateOf<String?>("owl")
        var draftLength by mutableStateOf("medium")
        var draftDifficulty by mutableStateOf("normal")
        var draftCart by mutableStateOf("wagon")

        /** The end of a run: was it a new best, and has a marker been left */
        var newBest by mutableStateOf(false)
            private set
        var markLeft by mutableStateOf(false)
            private set

        val player = EmberMusic()
        private var serverSaveJob: Job? = null

        private val profile: String
            get() {
                val id = serverRepository.currentUser?.id?.toString() ?: "guest"
                return if (kids) "${id}_kids" else id
            }
        private val serverSaveKey get() = if (kids) "benflix_ember_save_kids" else "benflix_ember_save"
        private val serverMetaKey get() = if (kids) "benflix_ember_me_kids" else "benflix_ember_me"

        init {
            player.enabled = music
            viewModelScope.launch {
                try {
                    val s =
                        withContext(WholphinDispatchers.IO) {
                            Story.parse(
                                context.assets
                                    .open("ember/story.json")
                                    .bufferedReader()
                                    .use { it.readText() },
                            )
                        }
                    story = s
                    loadLocal(s)
                    screen = EmberScreen.TITLE
                    loadServer(s)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Ember Road couldn't load its story")
                    screen = EmberScreen.FAILED
                }
            }
        }

        // -------------------------------------------------------------------------------------
        // Saving and loading

        private fun loadLocal(s: Story) {
            prefs.getString("meta_$profile", null)?.let { m ->
                runCatching { EmberJson.decodeFromString(EmberMeta.serializer(), m) }.getOrNull()?.let { meta = it }
            }
            prefs.getString("save_$profile", null)?.let { j ->
                runCatching { EmberJson.decodeFromString(RunState.serializer(), j) }.getOrNull()?.let { if (validSave(s, it)) saved = it }
            }
        }

        private fun validSave(
            s: Story,
            r: RunState,
        ): Boolean = r.phase != Phase.OVER && r.route.all { id -> s.lands.any { it.id == id } }

        /** Continue on another device: the server's save wins if it's newer */
        private suspend fun loadServer(s: Story) {
            val user = serverRepository.currentUser ?: return
            try {
                val custom = withContext(WholphinDispatchers.IO) { displayPreferencesService.getDisplayPreferences(user.id).customPrefs }
                custom[BenflixHighScores.KEY_CODE]?.takeIf { it.isNotBlank() }?.let { myCode = it }
                    ?: run { myCode = BenflixHighScores.shortName(user.name) }
                custom[serverMetaKey]?.let { m ->
                    runCatching { EmberJson.decodeFromString(EmberMeta.serializer(), m) }.getOrNull()?.let { remote ->
                        val merged =
                            EmberMeta(
                                endings = (meta.endings + remote.endings).toMutableSet(),
                                book = (meta.book + remote.book).toMutableSet(),
                                runs = maxOf(meta.runs, remote.runs),
                                best = maxOf(meta.best, remote.best),
                                marks = (if (meta.marks.size >= remote.marks.size) meta.marks else remote.marks).toMutableList(),
                            )
                        meta = merged
                        saveMetaLocal()
                    }
                }
                val remoteSave = custom[serverSaveKey]
                if (remoteSave.isNullOrBlank()) {
                    // The run was finished (or never started) on another device
                    val local = saved
                    if (local != null && custom.containsKey(serverSaveKey) && engine == null) {
                        // Another device finished this journey after this one last saved
                        val stamp = custom["${serverSaveKey}_at"]?.toLongOrNull() ?: 0L
                        if (stamp > local.lastTouched) {
                            saved = null
                            prefs.edit { remove("save_$profile") }
                        }
                    }
                } else {
                    runCatching { EmberJson.decodeFromString(RunState.serializer(), remoteSave) }.getOrNull()?.let { r ->
                        if (validSave(s, r) && r.lastTouched > (saved?.lastTouched ?: 0L) && engine == null) saved = r
                    }
                }
                family =
                    custom[BenflixHighScores.KEY_EMBER_FAMILY]
                        .orEmpty()
                        .lines()
                        .mapNotNull { parseFamily(it) }
                        .filter { it.code != myCode }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Ember Road couldn't reach the server for saves")
            }
        }

        private fun parseFamily(line: String): Mark? {
            val code = line.substringBefore('>', "").ifBlank { return null }
            val p = line.substringAfter('>').split('~')
            if (p.size < 3) return null
            return Mark(land = p[0], spot = p[1].toIntOrNull() ?: 50, line = p[2], ending = p.getOrNull(3).orEmpty(), code = code)
        }

        private fun saveMetaLocal() {
            prefs.edit { putString("meta_$profile", EmberJson.encodeToString(EmberMeta.serializer(), meta)) }
        }

        private fun saveRun() {
            val e = engine ?: return
            e.state.lastTouched = System.currentTimeMillis()
            val json = if (e.state.phase == Phase.OVER) null else EmberJson.encodeToString(RunState.serializer(), e.state)
            prefs.edit { if (json == null) remove("save_$profile") else putString("save_$profile", json) }
            queueServerSave(json)
        }

        private fun queueServerSave(json: String?) {
            val user = serverRepository.currentUser ?: return
            serverSaveJob?.cancel()
            serverSaveJob =
                viewModelScope.launch {
                    delay(if (json == null) 0 else 2500)
                    try {
                        withContext(WholphinDispatchers.IO) {
                            displayPreferencesService.updateDisplayPreferences(user.id) {
                                put(serverSaveKey, json.orEmpty())
                                put("${serverSaveKey}_at", System.currentTimeMillis().toString())
                                put(serverMetaKey, EmberJson.encodeToString(EmberMeta.serializer(), meta))
                            }
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Ember Road couldn't save to the server")
                    }
                }
        }

        /** Something changed: redraw and save */
        private fun changed() {
            version++
            val e = engine
            if (e != null) {
                saveRun()
                if (e.state.phase == Phase.OVER && !e.state.flags.contains("_counted")) runOver(e)
            }
            playMusicForScreen()
        }

        // -------------------------------------------------------------------------------------
        // Screens

        fun goTo(s: EmberScreen) {
            screen = s
            playMusicForScreen()
        }

        fun back(): Boolean {
            when (screen) {
                EmberScreen.GALLERY, EmberScreen.BOOK, EmberScreen.HOWTO, EmberScreen.WHO -> {
                    goTo(EmberScreen.TITLE)
                    return true
                }

                EmberScreen.SETUP -> {
                    goTo(EmberScreen.WHO)
                    return true
                }

                else -> {
                    return false
                }
            }
        }

        fun quit() {
            saveRun()
            engine = null
            saved =
                prefs
                    .getString(
                        "save_$profile",
                        null,
                    )?.let { runCatching { EmberJson.decodeFromString(RunState.serializer(), it) }.getOrNull() }
            goTo(EmberScreen.TITLE)
        }

        fun leaveGame() {
            saveRun()
            navigationManager.goBack()
        }

        fun toggleMusic() {
            music = !music
            prefs.edit { putBoolean("music", music) }
            player.enabled = music
            if (music) playMusicForScreen() else player.quiet()
        }

        fun toggleCrt() {
            crt = !crt
            prefs.edit { putBoolean("crt", crt) }
        }

        var musicPaused = false
            set(value) {
                field = value
                if (value) player.quiet() else playMusicForScreen()
            }

        private fun playMusicForScreen() {
            if (!music || musicPaused) return
            val e = engine
            val tune =
                when {
                    screen != EmberScreen.PLAY || e == null -> "title"
                    e.state.phase == Phase.CAMP -> "camp"
                    e.state.phase == Phase.OVER -> "end"
                    e.state.phase == Phase.STOP && e.currentStop?.final == true -> "4"
                    e.state.phase == Phase.STOP || e.state.phase == Phase.MARKET -> "5"
                    else -> e.land.music.toString()
                }
            player.play(tune)
        }

        override fun onCleared() {
            saveRun()
            player.stop()
            super.onCleared()
        }

        // -------------------------------------------------------------------------------------
        // Starting and continuing

        fun continueRun() {
            val s = story ?: return
            val r = saved ?: return
            engine = EmberEngine(s, r)
            log = null
            screen = EmberScreen.PLAY
            changed()
        }

        /** The people from "Who's playing?" are the party. Up to four go, so company joins a small one. */
        fun pickParty(people: List<TurnPlayer>) {
            val s = story ?: return
            prepareDraft(s)
            people.take(PARTY).forEachIndexed { i, p -> draft[i] = draft[i].copy(name = p.name, plays = true) }
            goTo(EmberScreen.SETUP)
        }

        private fun prepareDraft(s: Story) {
            draft.clear()
            val r = Random(System.currentTimeMillis())
            val folks = listOf("human", "elf", "dwarf", "human")
            val startSkills = listOf("healer", "ranger", "bard", "merchant")
            val startTraits = s.traits.shuffled(r).map { it.id }
            repeat(PARTY) { i ->
                val folk = folks[i]
                draft.add(
                    DraftMember(
                        randomName(s, folk, r),
                        folk,
                        listOfNotNull(startTraits.getOrNull(i)),
                        r.nextInt(12),
                        role = startSkills[i],
                        plays = false,
                    ),
                )
            }
            draftPet =
                s.names.pets
                    .firstOrNull()
                    ?.id
            draftLength = if (kids) "short" else "medium"
            draftDifficulty = if (kids) "easy" else "normal"
            draftCart = "wagon"
        }

        private fun randomName(
            s: Story,
            folk: String,
            r: Random = Random,
        ): String {
            val list =
                when (folk) {
                    "elf" -> s.names.elf
                    "dwarf" -> s.names.dwarf
                    "fox" -> s.names.fox
                    else -> s.names.human
                }
            return list.ifEmpty { listOf("Pip") }.random(r)
        }

        fun cycleFolk(i: Int) {
            if (i !in draft.indices) return
            val order = listOf("human", "elf", "dwarf", "fox")
            val next = order[(order.indexOf(draft[i].folk) + 1) % order.size]
            draft[i] = draft[i].copy(folk = next, face = Random.nextInt(12))
        }

        fun newLook(i: Int) {
            if (i in draft.indices) draft[i] = draft[i].copy(face = (draft[i].face + 1) % 12)
        }

        /** Next skill for this person (locked ones are skipped) */
        fun cycleSkill(i: Int) {
            if (i !in draft.indices) return
            val skills = EmberSkills.keys.filterNot { roleLocked(it) }
            val now = skills.indexOf(draft[i].role)
            draft[i] = draft[i].copy(role = skills[(now + 1) % skills.size])
        }

        /** Next trait for this person */
        fun cycleTrait(i: Int) {
            val s = story ?: return
            if (i !in draft.indices) return
            val all = s.traits.map { it.id }
            val now = all.indexOf(draft[i].traits.firstOrNull())
            draft[i] = draft[i].copy(traits = listOf(all[(now + 1) % all.size]))
        }

        fun removeMember(i: Int) {
            if (i in draft.indices && !draft[i].plays) draft.removeAt(i)
        }

        /** Unlocks: Mage after one finished journey, Smith after two, Hard after one, Royal cart after three */
        fun roleLocked(role: String) =
            when (role) {
                "mage" -> meta.runs < 1
                "smith" -> meta.runs < 2
                else -> false
            }

        fun difficultyLocked(d: String) = d == "hard" && meta.runs < 1

        fun cartLocked(c: String) =
            when (c) {
                "snail" -> meta.runs < 1
                "royal" -> meta.runs < 3
                else -> false
            }

        fun startJourney() {
            val s = story ?: return
            if (draft.isEmpty()) return
            val members =
                draft.mapIndexed { i, d ->
                    Member(
                        name = d.name.ifBlank { randomName(s, d.folk) },
                        folk = d.folk,
                        traits = d.traits,
                        leader = i == 0,
                        face = d.face,
                        role = if (roleLocked(d.role)) "healer" else d.role,
                        plays = d.plays,
                    )
                }
            val setup =
                RunSetup(
                    members = members,
                    role = members.first().role ?: "healer",
                    pet = draftPet,
                    length = draftLength,
                    difficulty = if (difficultyLocked(draftDifficulty)) "normal" else draftDifficulty,
                    kids = kids,
                    cart = draftCart,
                    seed = System.currentTimeMillis(),
                )
            engine = EmberEngine.newRun(s, setup, System.currentTimeMillis())
            log = Shown(s.land("hearthvale").blurb)
            newBest = false
            markLeft = false
            screen = EmberScreen.PLAY
            changed()
        }

        // -------------------------------------------------------------------------------------
        // Playing

        private fun passedMarkers(
            e: EmberEngine,
            before: Int,
            land: String,
        ): List<String> {
            if (e.state.route.last() != land || e.state.legMiles == 0) return emptyList()
            val now = e.state.miles * 100 / e.state.legMiles
            return family
                .filter { it.land == land && it.spot in (before + 1)..now }
                .map { "You pass a trail marker left by ${it.code}: \"${it.line}\"" }
        }

        fun travel() {
            val e = engine ?: return
            val land = e.state.route.last()
            val before = if (e.state.legMiles == 0) 0 else e.state.miles * 100 / e.state.legMiles
            val shown = e.travel()
            val marks = passedMarkers(e, before, land)
            log =
                when {
                    // The place tells about itself
                    e.state.phase == Phase.STOP -> null

                    marks.isEmpty() -> shown

                    else -> shown.copy(text = (shown.text + "\n" + marks.joinToString("\n")).trim())
                }
            changed()
        }

        private fun forage() {
            val e = engine ?: return
            log = e.forage()
            changed()
        }

        private fun setPace(pace: String) {
            val e = engine ?: return
            e.setPace(pace)
            changed()
        }

        /** Done with one thing at a stop: the page tells about the place again */
        fun lookAround() {
            log = null
            changed()
        }

        fun camp() {
            val e = engine ?: return
            e.camp()
            log = null
            changed()
        }

        fun leaveCamp() {
            engine?.leaveCamp()
            log = null
            changed()
        }

        fun cyclePace() {
            val e = engine ?: return
            val order = listOf("easy", "steady", "hard")
            e.setPace(order[(order.indexOf(e.state.pace) + 1) % order.size])
            changed()
        }

        fun cycleRations() {
            val e = engine ?: return
            val order = listOf("little", "normal", "lots")
            e.setRations(order[(order.indexOf(e.state.rations) + 1) % order.size])
            changed()
        }

        fun useHerbs() {
            val e = engine ?: return
            log = e.useHerbs()
            changed()
        }

        fun choose(index: Int) {
            val e = engine ?: return
            if (e.state.phase != Phase.EVENT) return
            picked = actions().firstOrNull { it.id == "c$index" }?.label.orEmpty()
            e.choose(index)
            changed()
        }

        fun continueOn() {
            val e = engine ?: return
            picked = ""
            log = e.continueOn()
            changed()
        }

        fun act(
            verb: Verb,
            thing: String,
            with: String? = null,
        ) {
            val e = engine ?: return
            picked = ""
            log = e.act(verb, thing, with)
            changed()
        }

        /** Typing a command */
        fun type(words: String): Shown? {
            val e = engine ?: return null
            if (e.state.phase != Phase.STOP) return null
            val r = e.typed(words)
            log = r.shown.copy(text = "> ${words.trim()}\n" + r.shown.text)
            changed()
            return r.shown
        }

        fun leaveStop() {
            engine?.leaveStop()
            log = null
            changed()
        }

        fun openMarket() {
            engine?.openMarket()
            log = null
            changed()
        }

        fun closeMarket() {
            engine?.closeMarket()
            log = null
            changed()
        }

        fun buy(id: String) {
            val e = engine ?: return
            log = e.buy(id)
            changed()
        }

        fun sell(id: String) {
            val e = engine ?: return
            log = e.sell(id)
            changed()
        }

        fun pickFork(id: String) {
            val e = engine ?: return
            e.pickFork(id)
            log = Shown(e.land.blurb)
            changed()
        }

        fun minigameDone(score: Int) {
            val e = engine ?: return
            e.minigameDone(score)
            changed()
        }

        // -------------------------------------------------------------------------------------
        // The end of a run

        private fun runOver(e: EmberEngine) {
            e.state.flags.add("_counted")
            val ending = e.endingDef
            val m =
                meta.copy(
                    endings = (meta.endings + listOfNotNull(ending?.id)).toMutableSet(),
                    book = (meta.book + e.state.book).toMutableSet(),
                    runs = meta.runs + 1,
                    best = maxOf(meta.best, e.state.score),
                )
            newBest = e.state.score > meta.best
            meta = m
            saveMetaLocal()
            // The Games page "Highest scores" board (not for Kids)
            val user = serverRepository.currentUser
            if (user != null && !kids) {
                val key = "${user.id}_$BOARD_KEY"
                if (e.state.score > gamePrefs.getInt(key, 0)) gamePrefs.edit { putInt(key, e.state.score) }
            }
            prefs.edit { remove("save_$profile") }
            saved = null
            queueServerSave(null)
        }

        /** Trail marker lines to pick from at the end */
        fun markerChoices(): List<String> {
            val s = story ?: return emptyList()
            val e = engine ?: return s.markerLines.take(4)
            val r = Random(e.state.setup.seed)
            return s.markerLines
                .shuffled(r)
                .take(4)
                .map { e.fill(it) }
        }

        fun leaveMark(line: String) {
            val e = engine ?: return
            if (markLeft) return
            markLeft = true
            val (land, spot) = e.markerSpot()
            val mark = Mark(land, spot.coerceIn(1, 99), line.replace('~', '-').replace('\n', ' ').take(80), e.state.ending.orEmpty())
            meta.marks.add(mark)
            while (meta.marks.size > 3) meta.marks.removeAt(0)
            saveMetaLocal()
            val user = serverRepository.currentUser ?: return
            if (kids) return
            val encoded = meta.marks.joinToString("\n") { "${it.land}~${it.spot}~${it.line}~${it.ending}" }
            viewModelScope.launch {
                try {
                    withContext(WholphinDispatchers.IO) {
                        displayPreferencesService.updateDisplayPreferences(user.id) {
                            put(BenflixHighScores.KEY_EMBER_MARKS, encoded)
                            put(serverMetaKey, EmberJson.encodeToString(EmberMeta.serializer(), meta))
                        }
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't save the trail marker")
                }
            }
        }

        /** The same people, another trip */
        fun goAgain() {
            engine = null
            log = null
            if (draft.isEmpty()) goTo(EmberScreen.WHO) else goTo(EmberScreen.SETUP)
        }

        fun backToTitle() {
            engine = null
            log = null
            goTo(EmberScreen.TITLE)
        }

        // -------------------------------------------------------------------------------------
        // The buttons for each part of the game

        fun actions(): List<Act> {
            val e = engine ?: return emptyList()
            return when (e.state.phase) {
                Phase.TRAVEL -> {
                    // With nothing left to eat, food comes first
                    val hungry = e.state.food == 0
                    listOfNotNull(
                        if (hungry) Act("forage", "Look for food", "There's nothing left to eat") else null,
                        Act("go", "Keep going", "Until something happens"),
                        Act("camp", "Make camp", if (e.eggHere && !e.hatched) "Rest, and warm the egg" else "Everyone rests"),
                        when {
                            hungry -> null
                            e.foodLow -> Act("forage", "Look for food", "Takes a day")
                            e.state.pace == "steady" -> Act("slower", "Slow down", "Everyone stays healthier")
                            e.state.pace == "hard" -> Act("steady", "Normal speed", "You're rushing now")
                            else -> Act("steady", "Normal speed", "You're going slowly now")
                        },
                        if (e.state.herbs > 0 && e.active.any { it.sick || it.health < 3 }) {
                            val who = e.active.filter { it.sick || it.health < 3 }.minBy { it.health }
                            Act("herbs", "Use herbs", if (who.sick) "${who.name} has a fever" else "${who.name} is hurt")
                        } else {
                            null
                        },
                    )
                }

                Phase.EVENT -> {
                    val ev = e.currentEvent ?: return emptyList()
                    e.choices(ev).flatMap { (i, c) ->
                        val roll = c.roll
                        listOfNotNull(
                            Act("c$i", e.choiceLabel(c), e.choiceHint(c)),
                            if (roll != null && e.emberReady && ev.choices.first { it.roll != null } == c) {
                                Act("c${i + EmberEngine.WITH_EMBER}", e.choiceLabel(c), "Ember helps")
                            } else {
                                null
                            },
                        )
                    }
                }

                Phase.RESULT, Phase.OVER -> {
                    if (e.state.phase == Phase.RESULT) listOf(Act("cont", "Go on")) else emptyList()
                }

                Phase.STOP -> {
                    val s = e.currentStop ?: return emptyList()
                    e.visibleThings(s).map { Act("thing:${it.id}", it.name.replaceFirstChar { c -> c.uppercase() }) } +
                        listOfNotNull(
                            if (s.market) Act("market", "The market") else null,
                            Act("leave", if (s.final) "Finish the trip" else "Move on"),
                        )
                }

                Phase.MARKET -> {
                    e.shopItems().map {
                        Act("buy:${it.id}", it.name.replaceFirstChar { c -> c.uppercase() }, "${e.price(it)} gold")
                    } + Act("close", "Done shopping")
                }

                Phase.FORK -> {
                    e.state.forkOptions.map { Act("fork:$it", e.story.land(it).name, e.forkLabel(it)) }
                }

                Phase.CAMP -> {
                    listOf(Act("leavecamp", "Pack up and go on"))
                }

                Phase.MINIGAME -> {
                    emptyList()
                }
            }
        }

        fun doAction(id: String) {
            when {
                id == "go" -> travel()
                id == "camp" -> camp()
                id == "forage" -> forage()
                id == "slower" -> setPace("easy")
                id == "steady" -> setPace("steady")
                id == "pace" -> cyclePace()
                id == "rations" -> cycleRations()
                id == "herbs" -> useHerbs()
                id.startsWith("c") && id.drop(1).toIntOrNull() != null -> choose(id.drop(1).toInt())
                id == "cont" -> continueOn()
                id == "market" -> openMarket()
                id == "leave" -> leaveStop()
                id.startsWith("buy:") -> buy(id.removePrefix("buy:"))
                id == "close" -> closeMarket()
                id.startsWith("fork:") -> pickFork(id.removePrefix("fork:"))
                id == "leavecamp" -> leaveCamp()
            }
        }

        /** Server, user and sign-in for watching a show on the side */
        fun sideShowAuth(): Triple<String, String, String>? {
            if (kids) return null
            val server = serverRepository.currentServer?.url ?: return null
            val user = serverRepository.currentUser ?: return null
            val token = user.accessToken ?: return null
            return Triple(server, user.id.toString(), token)
        }

        companion object {
            /** The "Highest scores" board key */
            const val BOARD_KEY = "EMBER_ROAD"

            /** How many go on the trip */
            const val PARTY = 4
        }
    }
