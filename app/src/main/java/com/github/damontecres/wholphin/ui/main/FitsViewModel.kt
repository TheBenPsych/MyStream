package com.github.damontecres.wholphin.ui.main

import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.ui.door.DoorDataService
import com.github.damontecres.wholphin.ui.launchIO
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.imageApi
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

data class FitsState(
    val loaded: Boolean = false,
    val titles: List<FitTitle> = emptyList(),
    /** Everyone else on Glowfin (empty when Tower can't say what they have seen) */
    val people: List<FitPerson> = emptyList(),
    val seen: Map<UUID, Set<UUID>> = emptyMap(),
    /** Who is watching along tonight (you always are) */
    val here: Set<UUID> = emptySet(),
)

/** Home > What fits tonight: gathers what you could watch, and asks Tower what the others have already seen */
@HiltViewModel
class FitsViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val data: DoorDataService,
        private val tower: GameLibraryClient,
        private val serverRepository: ServerRepository,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val _state = MutableStateFlow(FitsState())
        val state: StateFlow<FitsState> = _state

        /** The time you want to be done by, as a place on the line. It starts two hours or so from now. */
        val stop = mutableIntStateOf(START_STOP)

        val me: FitPerson? get() = serverRepository.currentUser?.let { FitPerson(it.id, it.name.orEmpty()) }

        private var loadedFor: UUID? = null
        private var loadedAt = 0L
        private var job: Job? = null

        fun load() {
            val userId = serverRepository.currentUser?.id ?: return
            if (loadedFor == userId && (job?.isActive == true || System.currentTimeMillis() - loadedAt < FRESH_MS)) return
            if (loadedFor != userId) _state.value = FitsState()
            loadedFor = userId
            job?.cancel()
            job =
                viewModelScope.launchIO {
                    val titles =
                        coroutineScope {
                            val movies = async { data.resumeMovies(userId) }
                            val episodes = async { data.continueEpisodes(userId) }
                            val next = async { data.nextUp(userId) }
                            val more = async { data.unseenForTonight(userId) }
                            val dislikes = async { data.disliked(userId) }
                            val mine = movies.await() + episodes.await() + next.await()
                            val shows = mine.mapNotNullTo(HashSet()) { it.data.seriesId }
                            val no = dislikes.await()
                            // What you're in the middle of comes first; each show stands here once
                            (mine + more.await().filter { it.id !in shows })
                                .distinctBy { it.data.seriesId ?: it.id }
                                .filter { it.id !in no && it.data.seriesId !in no }
                                .mapNotNull(Fits::title)
                        }
                    _state.update { it.copy(loaded = true, titles = titles) }
                    if (titles.isNotEmpty()) loadedAt = System.currentTimeMillis()
                    askWhoSaw(userId, titles)
                }
        }

        private var sat: Set<UUID>? = null

        /** Watching together: these people are here. Only once for each time Home opens; after that you say who is. */
        fun sitDown(people: Set<UUID>): Boolean {
            if (sat == people) return false
            sat = people
            _state.update { it.copy(here = people - setOfNotNull(serverRepository.currentUser?.id)) }
            return true
        }

        fun toggle(person: UUID) = _state.update { it.copy(here = if (person in it.here) it.here - person else it.here + person) }

        fun picture(person: UUID): String = api.imageApi.getUserImageUrl(person)

        private suspend fun askWhoSaw(
            userId: UUID,
            titles: List<FitTitle>,
        ) {
            if (titles.isEmpty()) return
            try {
                val answer =
                    tower.postJson(
                        "/api/home/seen",
                        JSONObject().put("ids", JSONArray(titles.map { it.item.id.toString() })),
                    )
                val people = answer.optJSONArray("people") ?: return
                val lists = answer.optJSONObject("seen") ?: return
                val found = mutableListOf<FitPerson>()
                val seen = HashMap<UUID, Set<UUID>>()
                for (i in 0 until people.length()) {
                    val o = people.optJSONObject(i) ?: continue
                    val id = o.optString("id").toUUIDOrNull() ?: continue
                    if (id == userId) continue
                    found += FitPerson(id, o.optString("name"))
                    val theirs = lists.optJSONArray(o.optString("id")) ?: JSONArray()
                    seen[id] = (0 until theirs.length()).mapNotNullTo(HashSet()) { theirs.optString(it).toUUIDOrNull() }
                }
                _state.update { it.copy(people = found, seen = seen) }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                // Tower is off, or hasn't updated itself yet: the page is about you alone, without Who's here
                Timber.i("Who has seen what isn't known: %s", ex.message)
            }
        }

        private companion object {
            const val FRESH_MS = 5 * 60_000L
            const val START_STOP = 3
        }
    }
