package com.github.damontecres.wholphin.services

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** One app (Docker container) on Tower, like Sonarr or qBittorrent */
data class TowerApp(
    val name: String,
    val nice: String,
    val running: Boolean,
    val ok: Boolean,
    val status: String,
    val restartable: Boolean,
    /** Needs a look: keeps restarting, not answering, or stopped by itself with an error. False when stopped on purpose. */
    val problem: Boolean = !ok,
)

/** One download in Sonarr or Radarr */
data class TowerDownload(
    val app: String,
    val id: Int,
    val title: String,
    val percent: Int,
    val timeLeft: String?,
    val stuck: Boolean,
    val paused: Boolean,
    val queued: Boolean,
    val why: String?,
    /** How many episodes this one download has: more than 1 for a season pack */
    val episodes: Int = 1,
)

/**
 * Harbor on the TV (Harbor redesign 3, part 6; Ben 2026-11-30): what Harbor says, read through the helper.
 * [linked] is false until Harbor is on Tower and has made its key for Glowfin; the Server page then shows
 * what it showed before (Sonarr and Seerr).
 */
data class HarborGlance(
    val linked: Boolean,
    val alerts: List<HarborAlert> = emptyList(),
    val cpuTemp: Int? = null,
    val arcTemp: Int? = null,
    val arcJobs: Int = 0,
    val memUsedGb: Int? = null,
    val memAllGb: Int? = null,
    /** "mains", "battery" or null when Tower can't tell */
    val power: String? = null,
    val needs: List<HarborAsk> = emptyList(),
    val coming: List<HarborComing> = emptyList(),
)

/** A Tower problem line: [red] needs you now, else it can wait */
data class HarborAlert(
    val red: Boolean,
    val title: String,
    val text: String,
)

/** A request waiting for Ben in Harbor */
data class HarborAsk(
    val id: Int,
    val name: String,
    val kind: String,
    val year: Int?,
    val who: String,
    val what: String,
    val poster: String?,
)

/** Something downloading in Harbor */
data class HarborComing(
    val name: String,
    val progress: Float,
    /** Seconds left, when Harbor knows */
    val eta: Int?,
    val stuck: Boolean,
)

internal fun harborGlanceOf(j: JSONObject): HarborGlance {
    if (!j.optBoolean("linked")) return HarborGlance(linked = false)
    val t = j.optJSONObject("tiles") ?: JSONObject()
    return HarborGlance(
        linked = true,
        alerts =
            j.optJSONArray("alerts")?.objects().orEmpty().map {
                HarborAlert(red = it.optString("level") == "red", title = it.optString("title"), text = it.optString("text"))
            },
        cpuTemp = t.intOrNull("cpu_temp"),
        arcTemp = t.intOrNull("arc_temp"),
        arcJobs = t.optInt("arc_jobs"),
        memUsedGb = t.intOrNull("mem_used_gb"),
        memAllGb = t.intOrNull("mem_all_gb"),
        power = t.textOrNull("power"),
        needs =
            j.optJSONArray("needs")?.objects().orEmpty().map {
                HarborAsk(
                    id = it.optInt("id"),
                    name = it.optString("name"),
                    kind = it.optString("kind"),
                    year = it.intOrNull("year")?.takeIf { y -> y > 0 },
                    who = it.optString("who", "Someone"),
                    what = it.optString("what"),
                    poster = it.textOrNull("poster"),
                )
            },
        coming =
            j.optJSONArray("coming")?.objects().orEmpty().map {
                HarborComing(
                    name = it.optString("name"),
                    progress = it.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f),
                    eta = it.intOrNull("eta")?.takeIf { s -> s > 0 },
                    stuck = it.optBoolean("stuck"),
                )
            },
    )
}

/** One drive's health, from the Scrutiny app on Tower (Idea Box 24) */
data class DriveHealth(
    val name: String,
    /** Like /dev/sdb */
    val where: String,
    val size: Long,
    val ok: Boolean,
    /** "Healthy", "Failing: ..." or "Warning signs: ..." */
    val words: String,
    val temp: Int?,
    val hours: Long?,
)

private fun driveOf(it: JSONObject) =
    DriveHealth(
        name = it.optString("name"),
        where = it.optString("where"),
        size = it.optLong("size"),
        ok = it.optBoolean("ok", true),
        words = it.optString("words"),
        temp = if (it.isNull("temp") || !it.has("temp")) null else it.optInt("temp"),
        hours = if (it.isNull("hours") || !it.has("hours")) null else it.optLong("hours"),
    )

/** What the Benflix helper on Tower says, in one answer */
data class TowerStatus(
    val upSeconds: Long?,
    val cpu: Int?,
    val memory: Int?,
    val gpu: Int?,
    /** null when the helper can't see the apps */
    val apps: List<TowerApp>?,
    val downloads: List<TowerDownload>,
    val sonarr: Boolean,
    val radarr: Boolean,
    val tracksReady: Boolean,
    val problems: List<String>,
    /** Free space where the movies and shows live (name, used bytes, free bytes) */
    val disks: List<Triple<String, Long, Long>> = emptyList(),
    /** Drives with warning signs (from Scrutiny) */
    val drivesBad: List<DriveHealth> = emptyList(),
    /** Server > Health's answer: ok, warn or bad (null when Tower doesn't have Health yet) */
    val healthLevel: String? = null,
    val healthHeadline: String? = null,
    /** The nightly safety copy or the away check found a problem */
    val notes: List<TowerNote> = emptyList(),
)

/** One of Tower's own lines for Today, and the page that explains it */
data class TowerNote(
    val bad: Boolean,
    val title: String,
    val line: String,
    val go: String,
)

/** The track tidy tool's state */
data class TrackTidy(
    val ready: Boolean,
    val running: Boolean,
    val mode: String?,
    val folder: String?,
    val lines: List<String>,
    val result: String?,
    val folders: List<String>,
    val undoFiles: List<String>,
    val problem: String?,
)

/**
 * Benflix Server page tools that need Tower itself (admin only): apps, downloads, how busy the server is,
 * Sonarr/Radarr searches and the track tidy tool. They go through the Benflix helper on port 8097
 * (the same one the games use), which checks the person is the admin.
 */
@Singleton
class BenflixTower
    @Inject
    constructor(
        private val helper: GameLibraryClient,
        private val api: ApiClient,
    ) {
        /**
         * Runs [block]. When Benflix uses an internet address for Jellyfin (like a duckdns name), the helper
         * isn't reachable there, so this asks Jellyfin for Tower's home address, tries that, and keeps it
         * (it fixes the Games page on this device too).
         */
        private suspend fun <T> atHome(block: suspend () -> T): T =
            try {
                block()
            } catch (ex: GameLibraryException) {
                if (!ex.askAddress) throw ex
                val home = if (helper.customAddress.isBlank()) homeAddress() else null
                if (home == null) throw notAtHome(ex)
                helper.saveAddress(home)
                try {
                    block()
                } catch (again: GameLibraryException) {
                    if (again.askAddress) {
                        helper.saveAddress("")
                        throw notAtHome(again)
                    }
                    throw again
                }
            }

        private suspend fun homeAddress(): String? =
            try {
                val local =
                    api.systemApi
                        .getSystemInfo()
                        .content.localAddress
                        ?.toHttpUrlOrNull()
                        ?.host
                local?.takeIf { it != helper.address.toHttpUrlOrNull()?.host }
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                null
            }

        private fun notAtHome(cause: GameLibraryException) =
            GameLibraryException(
                "Couldn't reach Tower. The Tower tools only work when this device is at home on your Wi-Fi.",
                askAddress = true,
                cause = cause,
            )

        suspend fun status(fresh: Boolean = false): TowerStatus = atHome { readStatus(fresh) }

        private suspend fun readStatus(fresh: Boolean): TowerStatus {
            val j = helper.getJson("/api/admin/tower" + if (fresh) "?fresh=1" else "")
            return TowerStatus(
                upSeconds = j.longOrNull("up_seconds"),
                cpu = j.intOrNull("cpu"),
                memory = j.intOrNull("memory"),
                gpu = j.intOrNull("gpu"),
                apps =
                    j.optJSONArray("apps")?.objects()?.map {
                        TowerApp(
                            name = it.optString("name"),
                            nice = it.optString("nice", it.optString("name")),
                            running = it.optBoolean("running"),
                            ok = it.optBoolean("ok"),
                            status = it.optString("status"),
                            restartable = it.optBoolean("restartable"),
                            // An older helper doesn't say, so anything not running properly counts
                            problem = it.optBoolean("problem", !it.optBoolean("ok")),
                        )
                    },
                downloads =
                    j.optJSONArray("downloads")?.objects().orEmpty().map {
                        TowerDownload(
                            app = it.optString("app"),
                            id = it.optInt("id"),
                            title = it.optString("title"),
                            percent = it.optInt("pct"),
                            timeLeft = it.textOrNull("left"),
                            stuck = it.optBoolean("stuck"),
                            paused = it.optBoolean("paused"),
                            queued = it.optBoolean("queued"),
                            why = it.textOrNull("why"),
                            episodes = it.optInt("episodes", 1).coerceAtLeast(1),
                        )
                    },
                sonarr = j.optBoolean("sonarr"),
                radarr = j.optBoolean("radarr"),
                tracksReady = j.optBoolean("tracks"),
                problems = j.optJSONArray("problems")?.strings().orEmpty(),
                disks =
                    j.optJSONArray("disks")?.objects().orEmpty().map {
                        Triple(it.optString("name"), it.optLong("used"), it.optLong("free"))
                    },
                drivesBad =
                    j
                        .optJSONArray("drives_bad")
                        ?.objects()
                        .orEmpty()
                        .map { driveOf(it) },
                healthLevel = j.optJSONObject("health")?.optString("level")?.takeIf { it.isNotBlank() },
                healthHeadline = j.optJSONObject("health")?.optString("headline")?.takeIf { it.isNotBlank() },
                notes =
                    j.optJSONArray("notes")?.objects().orEmpty().map {
                        TowerNote(it.optString("light") == "bad", it.optString("t"), it.optString("s"), it.optString("go"))
                    },
            )
        }

        /** Whether Scrutiny is connected, and every drive's health, worst first */
        suspend fun drives(fresh: Boolean = false): Pair<Boolean, List<DriveHealth>> =
            atHome {
                val j = helper.getJson("/api/admin/drives" + if (fresh) "?fresh=1" else "")
                j.optBoolean("set_up") to
                    j
                        .optJSONArray("drives")
                        ?.objects()
                        .orEmpty()
                        .map { driveOf(it) }
            }

        /** Harbor on the TV (part 6): Tower's problem lines, tiles, requests and Coming in, from Harbor */
        suspend fun harborGlance(fresh: Boolean = false): HarborGlance =
            atHome { harborGlanceOf(helper.getJson("/api/admin/harbor/glance" + if (fresh) "?fresh=1" else "")) }

        /** Each of these returns the helper's message in plain words, like "Sonarr restarted." */
        suspend fun restartApp(name: String): String = message(helper.postJson("/api/admin/apps/$name/restart"))

        suspend fun checkAgain(download: TowerDownload): String =
            message(helper.postJson("/api/admin/downloads/${download.app}/${download.id}/retry"))

        suspend fun replace(download: TowerDownload): String =
            message(helper.postJson("/api/admin/downloads/${download.app}/${download.id}/replace"))

        /** Asks Sonarr to find a show's missing episodes */
        suspend fun searchMissing(show: BaseItemDto): String = message(helper.postJson("/api/admin/search/missing", ids(show)))

        /** Asks Radarr to look for a better copy of a movie */
        suspend fun searchBetter(movie: BaseItemDto): String = message(helper.postJson("/api/admin/search/better", ids(movie)))

        /** What's the hold-up? Why something Ben said yes to hasn't arrived: [kind] is "movie" or "tv" */
        suspend fun holdUp(
            kind: String,
            tmdb: Int,
        ): JSONObject = atHome { helper.getJson("/api/admin/holdup?kind=$kind&tmdb=$tmdb") }

        /** The copies of a movie that are out there right now, and why none was good enough */
        suspend fun holdUpCopies(tmdb: Int): JSONObject = atHome { helper.getJson("/api/admin/holdup/copies?kind=movie&tmdb=$tmdb") }

        suspend fun holdUpSearch(
            kind: String,
            tmdb: Int,
        ): String = message(helper.postJson("/api/admin/holdup/search?kind=$kind&tmdb=$tmdb"))

        suspend fun holdUpReplace(
            app: String,
            id: String,
        ): String = message(helper.postJson("/api/admin/downloads/$app/$id/replace"))

        suspend fun tracks(): TrackTidy = atHome { tidy(helper.getJson("/api/admin/tracks")) }

        /** [mode] is "preview", "apply" or "undo" */
        suspend fun startTracks(
            mode: String,
            folder: String? = null,
            undoFile: String? = null,
        ): TrackTidy =
            tidy(
                helper.postJson(
                    "/api/admin/tracks",
                    JSONObject().put("mode", mode).put("folder", folder).put("undo", undoFile),
                ),
            )

        private fun ids(item: BaseItemDto): JSONObject {
            val p = item.providerIds.orEmpty()

            fun id(key: String) = p.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
            return JSONObject()
                .put("name", item.name)
                .put("year", item.productionYear)
                .put("tvdb", id("Tvdb"))
                .put("tmdb", id("Tmdb"))
                .put("imdb", id("Imdb"))
        }

        private fun tidy(j: JSONObject) =
            TrackTidy(
                ready = j.optBoolean("ready"),
                running = j.optBoolean("running"),
                mode = j.textOrNull("mode"),
                folder = j.textOrNull("folder"),
                lines = j.optJSONArray("lines")?.strings().orEmpty(),
                result = j.textOrNull("result"),
                folders = j.optJSONArray("folders")?.strings().orEmpty(),
                undoFiles = j.optJSONArray("undo_files")?.strings().orEmpty(),
                problem = j.textOrNull("problem"),
            )

        private fun message(j: JSONObject) = j.optString("message", "Done.")

        /** Report card, tidy-up and play test on Tower (benflix_care.py): [path] after /api/admin/care/ */
        suspend fun care(path: String): JSONObject = atHome { helper.getJson("/api/admin/care/$path") }

        /** Server, Activity: this month's hours by person, most watched and the busy hours (Tower counts them) */
        suspend fun activity(): JSONObject = atHome { helper.getJson("/api/activity") }

        /** Fix posters on Tower (benflix_posters.py): blurry poster sizes and last night's fill-in */
        suspend fun posters(path: String): JSONObject = atHome { helper.getJson("/api/admin/posters/$path") }

        /** A Tower card from benflix_keeper.py: [name] is jobs, backup, away or try */
        suspend fun card(name: String): JSONObject = atHome { helper.getJson("/api/admin/card/$name") }

        /** Presses a button on a Tower card; the answer is Tower's words, like "Safety copy made: 412 MB." */
        suspend fun cardDo(
            name: String,
            act: String,
        ): String = message(atHome { helper.postJson("/api/admin/card/$name/do", JSONObject().put("do", act)) })

        suspend fun carePost(
            path: String,
            body: JSONObject = JSONObject(),
        ): JSONObject = atHome { helper.postJson("/api/admin/care/$path", body) }
    }

private fun JSONObject.textOrNull(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

private fun JSONObject.intOrNull(key: String): Int? = if (isNull(key)) null else optInt(key)

private fun JSONObject.longOrNull(key: String): Long? = if (isNull(key)) null else optLong(key)

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONArray.strings(): List<String> = (0 until length()).map { optString(it) }
