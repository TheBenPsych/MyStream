package com.github.damontecres.wholphin.services

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.core.content.edit
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.UpdateUserItemDataDto
import org.json.JSONObject
import timber.log.Timber
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Benflix (Batch list 1, A2): where you got to in a video, saved on this device until Tower hears it.
 *
 * Watching a download with no internet, or a "stopped" that didn't reach Tower (Wi-Fi dropped right
 * as you left the player), used to be lost: the TV still offered the old spot and Continue watching
 * didn't move. Now each one waits here and is sent as soon as Tower can be reached (when the app
 * opens, when the internet comes back, and after every new one). Only the newest spot per video is
 * kept, and it never overwrites something newer watched on another device.
 */
@Singleton
class WatchProgressQueue
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + WholphinDispatchers.IO)
        private val lock = Mutex()
        private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        init {
            instance = this
            try {
                val callback =
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) = send()
                    }
                val connectivity = context.getSystemService(ConnectivityManager::class.java)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                    connectivity?.registerDefaultNetworkCallback(callback)
                } else {
                    connectivity?.registerNetworkCallback(
                        android.net.NetworkRequest
                            .Builder()
                            .build(),
                        callback,
                    )
                }
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't watch for the internet coming back")
            }
            send()
        }

        fun currentUserId(): UUID? = serverRepository.currentUser?.id

        /** Remember where [userId] got to in [itemId] (finished = mark it watched), then try to send it */
        fun add(
            userId: UUID?,
            itemId: UUID,
            positionMs: Long,
            finished: Boolean,
        ) {
            val who = userId ?: currentUserId() ?: return
            if (positionMs <= 0 && !finished) return
            val entry =
                JSONObject()
                    .put("user", who.toString())
                    .put("item", itemId.toString())
                    .put("pos", positionMs)
                    .put("done", finished)
                    .put("at", System.currentTimeMillis())
            prefs.edit { putString(key(who, itemId), entry.toString()) }
            send()
        }

        /** How many spots are still waiting for Tower */
        fun waiting(): Int = prefs.all.size

        /** Sends what's waiting for the current profile, oldest first; anything that fails stays for next time */
        fun send() {
            scope.launch {
                lock.withLock {
                    val me = currentUserId() ?: return@withLock
                    val entries =
                        prefs.all.values
                            .mapNotNull { (it as? String)?.let { s -> runCatching { JSONObject(s) }.getOrNull() } }
                            .filter { it.optString("user") == me.toString() }
                            .sortedBy { it.optLong("at") }
                    for (e in entries) {
                        val itemId = runCatching { UUID.fromString(e.getString("item")) }.getOrNull() ?: continue
                        val at = e.optLong("at")
                        val playedAt = LocalDateTime.ofEpochSecond(at / 1000, 0, ZoneOffset.UTC)
                        try {
                            val server =
                                api.userLibraryApi
                                    .getItem(itemId, me)
                                    .content.userData
                            val newerThere = server?.lastPlayedDate?.isAfter(playedAt.plusSeconds(5)) == true
                            if (!newerThere) {
                                if (e.optBoolean("done")) {
                                    api.playStateApi.markPlayedItem(itemId = itemId, userId = me, datePlayed = playedAt)
                                } else {
                                    api.itemsApi.updateItemUserData(
                                        itemId = itemId,
                                        userId = me,
                                        data =
                                            UpdateUserItemDataDto(
                                                playbackPositionTicks = e.optLong("pos") * TICKS_PER_MS,
                                                lastPlayedDate = playedAt,
                                            ),
                                    )
                                }
                            }
                            prefs.edit { remove(key(me, itemId)) }
                        } catch (ex: org.jellyfin.sdk.api.client.exception.InvalidStatusException) {
                            // Tower answered but doesn't know this video any more (deleted): nothing to keep
                            if (ex.status == 404) prefs.edit { remove(key(me, itemId)) } else return@withLock
                        } catch (ex: Exception) {
                            // No internet or Tower is off: try again later
                            Timber.d(ex, "Watch spot for %s still waiting", itemId)
                            return@withLock
                        }
                    }
                }
            }
        }

        private fun key(
            userId: UUID,
            itemId: UUID,
        ) = "$userId|$itemId"

        companion object {
            private const val PREFS = "benflix_watch_progress_queue"
            private const val TICKS_PER_MS = 10_000L

            @Volatile
            var instance: WatchProgressQueue? = null
                private set
        }
    }
