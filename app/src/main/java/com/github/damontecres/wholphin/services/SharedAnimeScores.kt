package com.github.damontecres.wholphin.services

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Glowfin (Ben 2026-11-24, "AniList rate limits quickly"): anime scores shared through Tower. The first TV, phone
 * or browser that looks a title up hands its AniList match and score, and the MyAnimeList score, to Tower; every
 * other device reads them from there instead of asking AniList and Jikan again. Tower keeps them 30 days.
 * When Tower can't be reached, each device simply looks things up itself, as before.
 */
@Singleton
class SharedAnimeScores
    @Inject
    constructor(
        private val helper: GameLibraryClient,
    ) {
        /** What Tower has: AniList matches by Jellyfin id, and MyAnimeList scores by MAL id */
        data class Table(
            val matches: Map<UUID, AniListIndexEntry>,
            val mal: Map<Int, MalScoreEntry>,
        )

        suspend fun get(): Table? =
            try {
                val answer = helper.getJson(PATH)
                val matches = mutableMapOf<UUID, AniListIndexEntry>()
                answer.optJSONObject("jf")?.let { jf ->
                    jf.keys().forEach { key ->
                        val id = uuidOf(key) ?: return@forEach
                        val v = jf.optJSONObject(key) ?: return@forEach
                        val al = v.optInt("al", 0).takeIf { it > 0 } ?: return@forEach
                        val tags =
                            v.optJSONArray("t")?.let { a ->
                                (0 until a.length()).mapNotNull { a.optString(it).takeIf { t -> t.isNotBlank() } }
                            }
                        matches[id] =
                            AniListIndexEntry(
                                id = al,
                                tags = tags.orEmpty(),
                                score = if (v.isNull("s")) null else v.optInt("s"),
                                malId = if (v.isNull("mal")) null else v.optInt("mal"),
                            )
                    }
                }
                val mal = mutableMapOf<Int, MalScoreEntry>()
                answer.optJSONObject("mal")?.let { m ->
                    m.keys().forEach { key ->
                        val id = key.toIntOrNull() ?: return@forEach
                        val v = m.optJSONObject(key) ?: return@forEach
                        val at = (v.optDouble("at", 0.0) * 1000).toLong()
                        mal[id] = MalScoreEntry(if (v.isNull("s")) null else v.optDouble("s").takeIf { !it.isNaN() && it > 0 }, at)
                    }
                }
                Table(matches, mal)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i("Tower has no shared anime scores right now: %s", ex.message)
                null
            }

        /** Hands Tower the matches and scores it didn't have yet, a few hundred at a time */
        suspend fun add(
            matches: Map<UUID, AniListIndexEntry>,
            mal: Map<Int, MalScoreEntry>,
        ) {
            val found = matches.filter { it.value.id > 0 }.entries.toList()
            val scores = mal.entries.filter { it.value.at > 0 }
            if (found.isEmpty() && scores.isEmpty()) return
            try {
                found.chunked(BATCH).forEach { batch ->
                    val jf = JSONObject()
                    batch.forEach { (id, e) ->
                        jf.put(
                            id.toString(),
                            JSONObject()
                                .put("al", e.id)
                                .put("s", e.score ?: JSONObject.NULL)
                                .put("mal", e.malId ?: JSONObject.NULL)
                                .put("t", JSONArray(e.tags.take(8))),
                        )
                    }
                    helper.postJson(PATH, JSONObject().put("jf", jf))
                }
                scores.chunked(BATCH).forEach { batch ->
                    val m = JSONObject()
                    batch.forEach { (id, e) -> m.put(id.toString(), JSONObject().put("s", e.score ?: JSONObject.NULL)) }
                    helper.postJson(PATH, JSONObject().put("mal", m))
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i("Could not share anime scores with Tower: %s", ex.message)
            }
        }

        /** One MyAnimeList title as Tower knows it: its score (0 to 10) and cover */
        data class MalTower(
            val score: Double?,
            val cover: String?,
            /** MyAnimeList's age rating ("R+"), null when it has none or Tower hasn't looked yet */
            val age: String? = null,
        )

        /**
         * MyAnimeList scores and covers Tower looked up itself (Ben 2026-12-05: "I only see AniList"). Tower asks
         * Jikan for any it doesn't have yet, in the background, so they show next time. Null when Tower can't be reached.
         */
        suspend fun malFor(ids: Collection<Int>): Map<Int, MalTower>? {
            val list = ids.filter { it > 0 }.distinct()
            if (list.isEmpty()) return emptyMap()
            return try {
                val out = mutableMapOf<Int, MalTower>()
                list.chunked(MAL_BATCH).forEach { batch ->
                    val answer = helper.getJson("/api/anime/mal?ids=" + batch.joinToString(","))
                    answer.keys().forEach { key ->
                        val id = key.toIntOrNull() ?: return@forEach
                        val v = answer.optJSONObject(key) ?: return@forEach
                        out[id] =
                            MalTower(
                                score = if (v.isNull("s")) null else v.optDouble("s").takeIf { !it.isNaN() && it > 0 },
                                cover = if (v.isNull("c")) null else v.optString("c").takeIf { it.startsWith("http") },
                                age = if (v.isNull("r")) null else v.optString("r").takeIf { it.isNotBlank() && it.length <= 8 },
                            )
                    }
                }
                out
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i("Tower has no MyAnimeList scores right now: %s", ex.message)
                null
            }
        }

        /**
         * Top 10 anime (Ben 2026-12-07, MyAnimeList first): MyAnimeList's live lists that Tower keeps, best first, as
         * TMDB keys like "tv:30991" or "movie:129". Null when Tower can't be reached or has no list yet.
         */
        suspend fun topAnime(): List<String>? =
            try {
                val items = helper.getJson("/api/anime/top").optJSONArray("items")
                (0 until (items?.length() ?: 0))
                    .mapNotNull { items?.optJSONObject(it)?.optString("tmdb")?.takeIf { t -> t.contains(':') } }
                    .takeIf { it.isNotEmpty() }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i("Tower has no Top 10 anime list right now: %s", ex.message)
                null
            }

        /** A Requests > Anime row as Tower has it: the JSON text of its cards, or Tower's plain note when it has none yet */
        data class TowerAnimeList(
            val items: String?,
            val note: String?,
        )

        /**
         * One Requests > Anime row Tower keeps ready (Ben 2026-12-07: rows took long, MyAnimeList first), as the JSON
         * text of its cards (AnimeCard's names; the "week" list holds AnimeAiringCard). Null only when Tower can't be
         * reached (or is too old to keep rows); when Tower answers without cards, [TowerAnimeList.note] says why.
         * Ben 2026-12-08 ("can't reach Tower" on two rows): a hiccup (Tower restarting for its update) gets one
         * more try 3 seconds later before the row says Tower can't be reached.
         */
        suspend fun requestList(name: String): TowerAnimeList? {
            val started = System.currentTimeMillis()
            askList(name)?.let { return it }
            // A Tower that didn't answer at all in the wait gets no second wait (Ben 2026-12-08: rows took a minute)
            if (System.currentTimeMillis() - started >= TOWER_LIST_WAIT_MS - 500) return null
            delay(TOWER_RETRY_MS)
            return askList(name)
        }

        private suspend fun askList(name: String): TowerAnimeList? =
            try {
                withTimeoutOrNull(TOWER_LIST_WAIT_MS) {
                    val answer = helper.getJson("/api/anime/requests?list=$name")
                    TowerAnimeList(
                        items = answer.optJSONArray("items")?.takeIf { it.length() > 0 }?.toString(),
                        note = answer.optString("note").takeIf { it.isNotBlank() },
                    )
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i("Tower has no %s anime list right now: %s", name, ex.message)
                null
            }

        private fun uuidOf(key: String): UUID? {
            val hex = key.replace("-", "")
            if (hex.length != 32) return null
            return runCatching {
                UUID.fromString(
                    "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}",
                )
            }.getOrNull()
        }

        companion object {
            private const val PATH = "/api/anime/scores"
            private const val BATCH = 200
            private const val MAL_BATCH = 100
            private const val TOWER_LIST_WAIT_MS = 6_000L
            private const val TOWER_RETRY_MS = 3_000L
        }
    }
