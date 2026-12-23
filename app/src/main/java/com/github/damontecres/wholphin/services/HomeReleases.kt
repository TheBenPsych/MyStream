package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.SeerrItemType
import com.github.damontecres.wholphin.ui.discover.homeReleaseDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import timber.log.Timber
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** A movie's first digital or disc day ("2027-01-06"), or null when none is listed yet, and when that was looked up */
@Serializable
internal data class KeptHomeDay(
    val day: String? = null,
    val at: Long,
)

/**
 * When movies are officially out to own (Ben 2026-12-23: digital and disc releases only, for the two Top 10s in
 * Requests). The dates are kept on the device: a movie that's out is looked up again after a month, one that isn't
 * after a day. When Seerr doesn't answer, the day kept last time is used.
 */
@Singleton
class HomeReleases
    @Inject
    constructor(
        private val seerrService: SeerrService,
        private val diskCache: DiskCache,
    ) {
        private val kept = ConcurrentHashMap<String, KeptHomeDay>()
        private val loading = Mutex()
        private val serializer = MapSerializer(String.serializer(), KeptHomeDay.serializer())
        private var loaded = false

        /** [items] with each movie's home day filled in; movies that couldn't be looked up stay as they were */
        suspend fun fill(items: List<DiscoverItem>): List<DiscoverItem> {
            loading.withLock {
                if (!loaded) {
                    diskCache.read(FILE, serializer, Long.MAX_VALUE)?.let { kept.putAll(it) }
                    loaded = true
                }
            }
            val now = System.currentTimeMillis()
            val todo =
                items
                    .filter { it.type == SeerrItemType.MOVIE }
                    .map { it.id.toString() }
                    .distinct()
                    .filterNot { kept[it]?.fresh(now) == true }
            if (todo.isNotEmpty()) {
                val gate = Semaphore(AT_ONCE)
                withTimeoutOrNull(WAIT_MS) {
                    coroutineScope { todo.map { id -> async { gate.withPermit { lookUp(id) } } }.awaitAll() }
                }
                loading.withLock {
                    val old = now - FORGET_MS
                    kept.entries.removeAll { it.value.at < old }
                    diskCache.write(FILE, serializer, kept.toMap())
                }
            }
            return items.map { item ->
                val day = if (item.type == SeerrItemType.MOVIE) kept[item.id.toString()] else null
                if (day == null) item else item.copy(homeDate = day.date(), homeChecked = true)
            }
        }

        private suspend fun lookUp(id: String) {
            try {
                val details = seerrService.api.getRaw("/movie/$id")?.let { Json.parseToJsonElement(it).jsonObject } ?: return
                kept[id] = KeptHomeDay(homeReleaseDay(details)?.toString(), System.currentTimeMillis())
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.i("No release dates for movie %s right now: %s", id, ex.message)
            }
        }

        private fun KeptHomeDay.date(): LocalDate? = day?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        private fun KeptHomeDay.fresh(now: Long): Boolean {
            val out = date()?.isAfter(LocalDate.now()) == false
            return now - at < if (out) OUT_KEEP_MS else WAITING_KEEP_MS
        }

        private companion object {
            const val FILE = "movie-home-days"
            const val AT_ONCE = 6
            const val WAIT_MS = 15_000L
            const val DAY_MS = 24L * 60 * 60 * 1000
            const val OUT_KEEP_MS = 30 * DAY_MS
            const val WAITING_KEEP_MS = DAY_MS
            const val FORGET_MS = 60 * DAY_MS
        }
    }
