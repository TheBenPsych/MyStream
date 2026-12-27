package com.github.damontecres.wholphin.ui.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrAvailability
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.services.GameLibraryClient
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.toLocalDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject

/** A movie or show picked for this person, and the sentence that says why */
internal class ForYouPick(
    val item: DiscoverItem,
    val reason: String,
)

/** One film or season of a set */
internal class SetPart(
    val item: DiscoverItem,
    val year: String,
    val have: Boolean,
    val asked: Boolean,
    /** Its number, when the set is the seasons of a show */
    val season: Int?,
)

/** A set this person has some of: a film series, a show's seasons, or a Famous list */
internal class SetToFinish(
    val key: String,
    val title: String,
    val have: Int,
    val total: Int,
    val reason: String,
    val parts: List<SetPart>,
)

internal class ForYou(
    /** Hardly anything watched yet, so the picks are what everyone likes */
    val newHere: Boolean,
    /** Tower is working this person's page out for the first time */
    val building: Boolean,
    val picks: List<ForYouPick>,
    val sets: List<SetToFinish>,
    /** Popular titles straight from the request server, until Tower has this person's own picks */
    val standIn: Boolean = false,
)

/** Requests > For you: what Tower worked out for whoever is signed in (server/benflix_foryou.py) */
@HiltViewModel
class ForYouViewModel
    @Inject
    constructor(
        private val helper: GameLibraryClient,
        private val seerrService: SeerrService,
    ) : ViewModel() {
        internal val page = MutableStateFlow<ForYou?>(null)

        /** Neither Tower's picks nor the popular ones came, and there is nothing from last time */
        val failed = MutableStateFlow(false)

        /** Titles and sets with a "Not for me", gone at once while Tower is told */
        private val _gone = MutableStateFlow<Set<String>>(emptySet())
        val gone: StateFlow<Set<String>> = _gone

        /** Sets everything was just asked for from */
        private val _asked = MutableStateFlow<Set<String>>(emptySet())
        val asked: StateFlow<Set<String>> = _asked

        private var job: Job? = null

        /** The person's own picks, kept back while they are looking through the popular ones */
        private var next: ForYou? = null
        private var held = false

        /** Keeps asking until this person's own picks are here (Tower may be busy, or a version behind the app) */
        fun load() {
            if (job?.isActive == true) return
            job =
                viewModelScope.launchIO {
                    var tries = 0
                    while (true) {
                        val now = answer()
                        if (now?.building == false) {
                            show(now)
                            failed.value = false
                            return@launchIO
                        }
                        // (own picks from earlier are up already)
                        if (page.value?.standIn == false) return@launchIO
                        if (page.value == null) {
                            page.value = popular()
                            failed.value = page.value == null
                        }
                        delay(if (now != null && tries < QUICK_TRIES) BUILDING_MS else ASK_AGAIN_MS)
                        tries++
                    }
                }
        }

        /** Nobody is looking at the page: stop asking ([load] starts again) */
        fun rest() {
            job?.cancel()
        }

        /** [on] = someone is in the middle of the popular picks, so nothing may change under the remote */
        fun hold(on: Boolean) {
            held = on
            if (!on) {
                next?.let { page.value = it }
                next = null
            }
        }

        private fun show(now: ForYou) {
            if (held && page.value?.standIn == true) next = now else page.value = now
        }

        private suspend fun answer(): ForYou? =
            try {
                read(helper.getJsonKept(PATH))
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "For you")
                null
            }

        private suspend fun popular(): ForYou? =
            try {
                val movies = seerrService.discoverMovies()
                val shows = seerrService.discoverTv()
                val both =
                    (0 until maxOf(movies.size, shows.size))
                        .flatMap { listOfNotNull(movies.getOrNull(it), shows.getOrNull(it)) }
                        .filter { it.posterUrl != null && it.availability == SeerrAvailability.UNKNOWN }
                        .take(MOST_POPULAR)
                        .map { ForYouPick(it, "A lot of people are watching this right now") }
                if (both.isEmpty()) null else ForYou(newHere = false, building = false, picks = both, sets = emptyList(), standIn = true)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Popular picks")
                null
            }

        /** "Not for me" on a title or a set */
        fun no(
            key: String,
            title: String,
        ) {
            _gone.update { it + key }
            tell(JSONObject().put("key", key).put("title", title))
        }

        /** Everything missing from this set was asked for */
        internal fun askedFor(set: SetToFinish) {
            _asked.update { it + set.key }
            tell(JSONObject().put("key", set.key).put("asked", true))
        }

        /** Everything with a "Not for me", newest first; null while Tower is asked */
        internal val hiddenTitles = MutableStateFlow<List<HiddenTitle>?>(null)

        internal fun loadHidden() {
            hiddenTitles.value = null
            viewModelScope.launchIO {
                hiddenTitles.value =
                    try {
                        val items = helper.getJson("$PATH/no").optJSONArray("items") ?: JSONArray()
                        (0 until items.length()).mapNotNull { i ->
                            val o = items.optJSONObject(i) ?: return@mapNotNull null
                            HiddenTitle(o.optString("key"), o.optString("title").ifBlank { "Name not found" })
                        }
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        // (an older Tower without the list: what this device hid still shows)
                        Timber.w(ex, "Hidden titles")
                        emptyList()
                    }
            }
        }

        /** Undo a "Not for me" */
        internal fun bringBack(hidden: HiddenTitle) {
            _gone.update { it - hidden.key }
            tell(JSONObject().put("key", hidden.key).put("undo", true))
        }

        private fun tell(what: JSONObject) {
            viewModelScope.launchIO {
                try {
                    helper.postJson("$PATH/no", what)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Telling Tower about a pick")
                }
            }
        }

        private suspend fun read(answer: JSONObject) =
            ForYou(
                newHere = answer.optBoolean("new"),
                building = answer.optBoolean("building"),
                picks =
                    answer.optJSONArray("picks").objects().mapNotNull { p ->
                        item(p)?.let { ForYouPick(it, p.optString("reason")) }
                    },
                sets =
                    answer.optJSONArray("sets").objects().map { s ->
                        SetToFinish(
                            key = s.optString("key"),
                            title = s.optString("title"),
                            have = s.optInt("have"),
                            total = s.optInt("total"),
                            reason = s.optString("reason"),
                            parts =
                                s.optJSONArray("parts").objects().mapNotNull { p ->
                                    SetPart(
                                        item = item(p) ?: return@mapNotNull null,
                                        year = p.words("year").orEmpty(),
                                        have = p.optBoolean("have"),
                                        asked = p.optBoolean("asked"),
                                        season = p.optInt("season").takeIf { it > 0 },
                                    )
                                },
                        )
                    },
            )

        private suspend fun item(p: JSONObject): DiscoverItem? {
            val id = p.optInt("id").takeIf { it > 0 } ?: return null
            return DiscoverItem(
                id = id,
                type = if (p.optString("mediaType") == "movie") SeerrItemType.MOVIE else SeerrItemType.TV,
                title = p.words("title") ?: p.words("name"),
                subtitle = null,
                overview = p.words("overview"),
                availability =
                    when {
                        p.optBoolean("have") -> SeerrAvailability.AVAILABLE
                        p.optBoolean("asked") -> SeerrAvailability.PENDING
                        else -> SeerrAvailability.UNKNOWN
                    },
                releaseDate = toLocalDate(p.words("releaseDate") ?: p.words("firstAirDate")),
                posterUrl = seerrService.createImageUrl(ImageType.PRIMARY, p.words("posterPath"), null),
                backDropUrl = seerrService.createImageUrl(ImageType.BACKDROP, p.words("backdropPath"), null),
                logoUrl = null,
                jellyfinItemId = p.words("jellyfinId")?.toUUIDOrNull(),
                score = p.optDouble("voteAverage").takeIf { it > 0 },
            )
        }

        private companion object {
            const val PATH = "/api/requests/foryou"
            const val BUILDING_MS = 4_000L
            const val QUICK_TRIES = 45
            const val ASK_AGAIN_MS = 20_000L
            const val MOST_POPULAR = 24
        }
    }

/** How Tower names a title: "movie:603" */
internal fun DiscoverItem.towerKey(): String = if (type == SeerrItemType.MOVIE) "movie:$id" else "tv:$id"

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/** (an empty answer and a JSON null are both "nothing") */
private fun JSONObject.words(name: String): String? = if (isNull(name)) null else optString(name).ifBlank { null }
