package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.ServerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The movies and shows someone picked "Love it" on. Jellyfin only knows liked or not, so this list lives on the
 * person's profile, in the same place the browser version keeps it. Before (up to 2026-12-26) the app called
 * anything liked that was also on My List "Loved", so the app and the browser didn't agree.
 */
@Singleton
class LovedTitles
    @Inject
    constructor(
        private val displayPreferencesService: DisplayPreferencesService,
        private val serverRepository: ServerRepository,
    ) {
        /** Reading and saving take turns, so an old answer never covers a new pick */
        private val turn = Mutex()
        private var readFor: UUID? = null
        private var readAt = 0L

        /** Reads the list when it is another person's, or old enough that the browser may have changed it */
        suspend fun load() {
            val userId = serverRepository.currentUser?.id ?: return
            turn.withLock {
                if (readFor == userId && System.currentTimeMillis() - readAt < FRESH_MS) return
                if (readFor != userId) _ids.value = emptySet()
                try {
                    _ids.value = decode(displayPreferencesService.getDisplayPreferences(userId).customPrefs[KEY])
                    readFor = userId
                    readAt = System.currentTimeMillis()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not read the loved titles")
                }
            }
        }

        /** Throws when it could not be saved, and then nothing has changed */
        suspend fun set(
            itemId: UUID,
            loved: Boolean,
        ) {
            val userId = serverRepository.currentUser?.id ?: return
            load()
            val id = key(itemId)
            if (readFor == userId && (id in _ids.value) == loved) return
            turn.withLock {
                var now = _ids.value
                displayPreferencesService.updateDisplayPreferences(userId) {
                    now = decode(this[KEY]).let { if (loved) it + id else it - id }
                    put(KEY, encode(now))
                }
                _ids.value = now
            }
        }

        companion object {
            /** The browser version (web/js/media.js) reads and writes the same name */
            const val KEY = "benflix.loved"
            private const val FRESH_MS = 5 * 60_000L

            private val _ids = MutableStateFlow<Set<String>>(emptySet())

            /** Read with [key] */
            val ids: StateFlow<Set<String>> = _ids

            /** An id the way Jellyfin writes it for the browser: no dashes */
            fun key(itemId: UUID): String = itemId.toString().replace("-", "")

            /** Saved as {"id": 1, ...} */
            fun decode(saved: String?): Set<String> =
                if (saved.isNullOrBlank()) {
                    emptySet()
                } else {
                    runCatching { (Json.parseToJsonElement(saved) as JsonObject).keys.toSet() }.getOrDefault(emptySet())
                }

            /** Null (nothing kept) when the list is empty */
            fun encode(ids: Set<String>): String? =
                if (ids.isEmpty()) null else JsonObject(ids.associateWith { JsonPrimitive(1) }).toString()
        }
    }
