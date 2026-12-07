package com.github.damontecres.wholphin.util

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import java.text.Normalizer
import java.util.UUID

/**
 * Benflix typo-forgiving search: when the server finds little or nothing ("avengrs", "shrek 3"
 * spelled wrong), compare the search with every movie and show title and offer the close ones.
 * The list of titles is fetched once and kept for 15 minutes.
 */
object FuzzyTitles {
    private data class Title(
        val id: UUID,
        val type: BaseItemKind,
        val clean: String,
        val words: List<String>,
        val dto: org.jellyfin.sdk.model.api.BaseItemDto,
    )

    private val mutex = Mutex()
    private var titles: List<Title> = emptyList()
    private var loadedFor: UUID? = null
    private var loadedAt = 0L

    fun clean(text: String): String =
        Normalizer
            .normalize(text, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .lowercase()
            .replace("&", "and")
            .replace(NOT_PLAIN, " ")
            .replace(SPACES, " ")
            .trim()

    // Made once: cleaning every title in the library used to build these three again for each name
    private val MARKS = Regex("\\p{M}+")
    private val NOT_PLAIN = Regex("[^a-z0-9 ]+")
    private val SPACES = Regex("\\s+")

    /** Fetch the list of names ahead of time (quietly), so the first misspelled search is quick */
    suspend fun warm(
        api: ApiClient,
        userId: UUID?,
    ) {
        try {
            load(api, userId)
        } catch (ex: kotlinx.coroutines.CancellationException) {
            throw ex
        } catch (ex: Exception) {
            // Tower is away: the search itself will try again
        }
    }

    /**
     * Batch list 3 (L2): the letters that can come next after [query] in some movie or show name on Glowfin, for the
     * TV keyboard to fade the rest. Null when it can't tell (nothing loaded, or no name has [query] in it), so every
     * letter stays bright.
     */
    suspend fun nextLetters(
        api: ApiClient,
        userId: UUID?,
        query: String,
    ): Set<Char>? {
        val all =
            try {
                load(api, userId)
            } catch (ex: kotlinx.coroutines.CancellationException) {
                throw ex
            } catch (ex: Exception) {
                return null
            }
        val base = clean(query)
        if (base.isEmpty()) return null
        val q = if (query.endsWith(" ")) "$base " else base
        val out = HashSet<Char>()
        for (title in all) {
            var at = title.clean.indexOf(q)
            while (at >= 0) {
                title.clean
                    .getOrNull(at + q.length)
                    ?.takeIf { it != ' ' }
                    ?.let { out.add(it) }
                at = title.clean.indexOf(q, at + 1)
            }
        }
        return out.takeIf { it.isNotEmpty() }
    }

    /**
     * Speed batch 7 (G3): movies and shows whose name has [query] in it, straight from the list already on the
     * device (no asking Tower), so Search shows something the moment a word is typed. Empty if the list isn't in yet.
     */
    fun instant(
        userId: UUID?,
        query: String,
        types: List<BaseItemKind>,
        limit: Int = 30,
    ): List<org.jellyfin.sdk.model.api.BaseItemDto> {
        val q = clean(query)
        if (q.length < 2 || loadedFor != userId) return emptyList()
        if (System.currentTimeMillis() - loadedAt > KEEP_MS) return emptyList()
        return titles
            .asSequence()
            .filter { it.type in types && it.clean.contains(q) }
            .sortedWith(compareBy({ !it.clean.startsWith(q) }, { it.clean.length }))
            .take(limit)
            .map { it.dto }
            .toList()
    }

    /** Ids of titles that look like a misspelling of [query], closest first */
    suspend fun closeMatches(
        api: ApiClient,
        userId: UUID?,
        query: String,
        types: List<BaseItemKind>,
        limit: Int = 20,
    ): List<UUID> {
        val q = clean(query)
        if (q.length < 3) return emptyList()
        val all = load(api, userId)
        val allowed = (q.length / 4).coerceIn(1, 3)
        return all
            .asSequence()
            .filter { it.type in types }
            .mapNotNull { title -> distance(q, title)?.takeIf { it <= allowed }?.let { title to it } }
            .sortedBy { it.second }
            .take(limit)
            .map { it.first.id }
            .toList()
    }

    /** How far the search is from this title: the whole title, its start, or any run of its words */
    private fun distance(
        q: String,
        title: Title,
    ): Int? {
        if (title.clean.isEmpty()) return null
        val qWords = q.split(" ").size
        var best = levenshtein(q, title.clean)
        if (title.clean.length > q.length) best = minOf(best, levenshtein(q, title.clean.take(q.length)))
        for (start in title.words.indices) {
            val end = minOf(title.words.size, start + qWords)
            val piece = title.words.subList(start, end).joinToString(" ")
            best = minOf(best, levenshtein(q, piece))
        }
        return best
    }

    private suspend fun load(
        api: ApiClient,
        userId: UUID?,
    ): List<Title> =
        mutex.withLock {
            val fresh = System.currentTimeMillis() - loadedAt < KEEP_MS && loadedFor == userId
            if (!fresh || titles.isEmpty()) {
                titles =
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                recursive = true,
                                includeItemTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.BOX_SET),
                                // Speed batch 7 (G3): with each poster's tag, the list can also show results instantly
                                enableImages = true,
                                imageTypeLimit = 1,
                                enableImageTypes = listOf(org.jellyfin.sdk.model.api.ImageType.PRIMARY),
                                enableUserData = false,
                                enableTotalRecordCount = false,
                            ),
                        ).content
                        .items
                        .mapNotNull { dto ->
                            val name = dto.name ?: return@mapNotNull null
                            val c = clean(name)
                            Title(dto.id, dto.type, c, c.split(" "), dto)
                        }
                loadedFor = userId
                loadedAt = System.currentTimeMillis()
            }
            titles
        }

    private fun levenshtein(
        a: String,
        b: String,
    ): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev
            prev = cur
            cur = t
        }
        return prev[b.length]
    }

    private const val KEEP_MS = 15L * 60 * 1000
}
