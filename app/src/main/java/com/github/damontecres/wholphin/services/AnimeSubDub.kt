package com.github.damontecres.wholphin.services

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.damontecres.wholphin.data.model.BaseItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Glowfin (Ben 2026-12-18, picks D1-D7): sub and dub for every anime show and movie. Tower reads the sound and
 * subtitle tracks of every anime episode and movie once (benflix_subdub.py, GET /api/anime/subdub) and the TV, phone
 * and browser all read that one list, so the Voices pills, the DUB / SUB cover tags, the Dubbed anime row, the title
 * pages and Search agree everywhere.
 */
data class SubDubInfo(
    /** Has English voices */
    val dub: Boolean,
    /** Has the original (Japanese) voices with subtitles */
    val sub: Boolean,
    /** Shows only: episodes with English voices, and episodes with any sound (specials left out) */
    val dubbedEpisodes: Int = 0,
    val episodes: Int = 0,
    /** Shows only: season number to (episodes with English voices, episodes with sound) */
    val seasons: Map<Int, Pair<Int, Int>> = emptyMap(),
) {
    /** "SUB | DUB", "DUB" or "SUB" for the facts line */
    val label: String?
        get() =
            when {
                sub && dub -> "SUB | DUB"
                dub -> "DUB"
                sub -> "SUB"
                else -> null
            }

    /** The small tag in a cover's corner (D2): DUB when it has English voices, SUB when it's Japanese with subtitles only */
    val tag: String?
        get() =
            when {
                dub -> "DUB"
                sub -> "SUB"
                else -> null
            }

    /** Partly dubbed: some episodes have English voices and some don't */
    val partial: Boolean get() = dub && episodes > 0 && dubbedEpisodes in 1 until episodes

    /**
     * D4: one or two plain lines for the title page, e.g. "English dub: Seasons 1 to 4, all 52 episodes" and
     * "Japanese with subtitles: all episodes". Movies: "English dub" / "Japanese with subtitles".
     */
    fun lines(show: Boolean): List<String> {
        val out = mutableListOf<String>()
        if (!show) {
            if (dub) out += "English dub"
            if (sub) out += "Japanese with subtitles"
            return out
        }
        if (dub) {
            val full = seasons.filter { (_, v) -> v.first > 0 }.keys.sorted()
            val where =
                when {
                    seasons.size <= 1 -> null
                    full.isEmpty() -> null
                    else -> seasonWords(full)
                }
            val count =
                when {
                    episodes == 0 -> null
                    dubbedEpisodes == episodes -> if (episodes == 1) "1 episode" else "all $episodes episodes"
                    else -> "$dubbedEpisodes of $episodes episodes"
                }
            out += "English dub: " + listOfNotNull(where, count).joinToString(", ").ifBlank { "yes" }
            val behind = seasons.filter { (_, v) -> v.first == 0 && v.second > 0 }.keys.sorted()
            if (dubbedEpisodes < episodes && behind.isNotEmpty() && seasons.size > 1) {
                out += "${seasonWords(behind)} ${if (behind.size == 1) "has" else "have"} no English voices yet"
            }
        }
        if (sub) out += "Japanese with subtitles"
        return out
    }

    private fun seasonWords(numbers: List<Int>): String {
        if (numbers.size == 1) return "Season ${numbers[0]}"
        val ranges = mutableListOf<IntRange>()
        numbers.forEach { n ->
            val last = ranges.lastOrNull()
            if (last != null && n == last.last + 1) ranges[ranges.size - 1] = last.first..n else ranges += n..n
        }
        val words = ranges.joinToString(", ") { if (it.first == it.last) "${it.first}" else "${it.first} to ${it.last}" }
        return "Seasons $words"
    }
}

/** The Voices pick on Anime's Shows and Movies tabs (D1) */
enum class VoicesFilter(
    val label: String,
) {
    ALL("All"),
    DUBBED("Dubbed"),
    SUB_ONLY("Sub only"),
    ;

    fun keeps(info: SubDubInfo?): Boolean =
        when (this) {
            ALL -> true
            DUBBED -> info?.dub == true
            SUB_ONLY -> info != null && info.sub && !info.dub
        }
}

@Singleton
class AnimeSubDub
    @Inject
    constructor(
        private val helper: GameLibraryClient,
    ) {
        private val mutex = Mutex()
        private var loadedAt = 0L

        /** Asks Tower for the list when it's more than a few minutes old (the answer is also kept on this device) */
        suspend fun ensure() {
            mutex.withLock {
                if (System.currentTimeMillis() - loadedAt < KEEP_MS && items.isNotEmpty()) return
                try {
                    val answer = helper.getJsonKept("/api/anime/subdub")
                    val list = answer.optJSONObject("items") ?: return
                    val out = HashMap<String, SubDubInfo>(list.length())
                    list.keys().forEach { id ->
                        val row = list.optJSONObject(id) ?: return@forEach
                        val v = row.optString("v")
                        val seasons = HashMap<Int, Pair<Int, Int>>()
                        row.optJSONObject("s")?.let { s ->
                            s.keys().forEach { k ->
                                val pair = s.optJSONArray(k)
                                val n = k.toIntOrNull()
                                if (pair != null && n != null) seasons[n] = pair.optInt(0) to pair.optInt(1)
                            }
                        }
                        out[id.replace("-", "").lowercase()] =
                            SubDubInfo(
                                dub = 'D' in v,
                                sub = 'S' in v,
                                dubbedEpisodes = row.optInt("d"),
                                episodes = row.optInt("n"),
                                seasons = seasons,
                            )
                    }
                    if (out.isNotEmpty() || items.isEmpty()) items = out
                    // Tower still making the list: ask again next time instead of keeping the empty answer
                    if (!answer.optBoolean("building") || out.isNotEmpty()) loadedAt = System.currentTimeMillis()
                    Timber.i("Sub and dub list: %s anime titles", out.size)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Tower didn't send the sub and dub list")
                }
            }
        }

        /** Backup (fallbacks rule): when Tower has no list, fill in what this device worked out itself */
        fun fillFrom(found: Map<UUID, DubInfo>) {
            if (found.isEmpty()) return
            val merged = HashMap(items)
            found.forEach { (id, info) -> merged.putIfAbsent(key(id), SubDubInfo(dub = info.dub, sub = info.sub)) }
            items = merged
        }

        companion object {
            private const val KEEP_MS = 10 * 60 * 1000L

            /** Read by covers and pages; a snapshot state so changing it redraws only what shows a tag */
            var items by mutableStateOf<Map<String, SubDubInfo>>(emptyMap())
                private set

            fun key(id: UUID): String = id.toString().replace("-", "").lowercase()

            /** Every title with English voices, always in the same order */
            fun dubbedIds(): List<UUID> =
                items
                    .filterValues { it.dub }
                    .keys
                    .filter { it.length == 32 }
                    .sorted()
                    .mapNotNull { k ->
                        val first = k.take(16).toULongOrNull(16)
                        val second = k.drop(16).toULongOrNull(16)
                        if (first == null || second == null) null else UUID(first.toLong(), second.toLong())
                    }

            fun infoFor(id: UUID?): SubDubInfo? = id?.let { items[key(it)] }

            /** The cover tag for a show or movie (an episode uses nothing; its show's page says it) */
            fun tagFor(item: BaseItem): String? =
                if (item.type == BaseItemKind.SERIES || item.type == BaseItemKind.MOVIE) infoFor(item.id)?.tag else null
        }
    }
