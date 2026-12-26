package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.UUID
import timber.log.Timber
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Favourite games (the heart). They used to stay on the device they were pressed on. Now they live on the
 * person's profile, in the same place the browser version keeps them, so a heart shows on every TV, phone
 * and browser.
 */
@Singleton
class GameFavourites
    @Inject
    constructor(
        private val displayPreferencesService: DisplayPreferencesService,
    ) {
        private val saveScope = CoroutineScope(SupervisorJob() + WholphinDispatchers.IO)

        /** Hearts on their way to the profile: a list read meanwhile may not have them yet */
        private val saving = AtomicInteger(0)

        /**
         * The hearts on the person's profile. The first time on a device ([joined] is false) the hearts already
         * on it are added to the profile's. Null when the server can't be asked (or a heart is
         * still being saved), so the device keeps its own.
         */
        suspend fun sync(
            userId: UUID,
            here: Set<Int>,
            joined: Boolean,
        ): Set<Int>? =
            withContext(WholphinDispatchers.IO) {
                try {
                    val saved = displayPreferencesService.getDisplayPreferences(userId).customPrefs[KEY]
                    val onProfile = decode(saved)
                    val all = merge(saved, here, joined)
                    if (all != onProfile) {
                        displayPreferencesService.updateDisplayPreferences(userId) { put(KEY, encode(decode(this[KEY]) + all)) }
                    }
                    all.takeIf { saving.get() == 0 }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not read the favourite games")
                    null
                }
            }

        /** Puts one heart on or takes it off, even when the page is closed straight after. [onFailed] = it didn't reach the profile. */
        fun set(
            userId: UUID,
            game: Int,
            on: Boolean,
            onFailed: () -> Unit,
        ) {
            saving.incrementAndGet()
            saveScope.launch {
                try {
                    displayPreferencesService.updateDisplayPreferences(userId) {
                        val now = decode(this[KEY]) - game
                        put(KEY, encode(if (on) setOf(game) + now else now))
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Could not save the favourite game")
                    onFailed()
                } finally {
                    saving.decrementAndGet()
                }
            }
        }

        companion object {
            /** The browser version (web/js/games.js) reads and writes the same name */
            const val KEY = "benflix_gamefavs"

            fun decode(saved: String?): Set<Int> =
                saved
                    .orEmpty()
                    .split(',')
                    .mapNotNull { it.trim().toIntOrNull() }
                    .filter { it > 0 }
                    .toSet()

            /** "0" means "none", so an emptied list isn't mistaken for one that was never saved */
            fun encode(games: Set<Int>): String = games.joinToString(",").ifEmpty { "0" }

            /** Once a device has joined, the profile's list is the right one; before that, nothing is lost */
            fun merge(
                saved: String?,
                here: Set<Int>,
                joined: Boolean,
            ): Set<Int> = if (joined && saved != null) decode(saved) else decode(saved) + here
        }
    }
