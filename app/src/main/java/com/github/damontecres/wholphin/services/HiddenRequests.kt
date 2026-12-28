package com.github.damontecres.wholphin.services

import android.content.Context
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.hilt.IoCoroutineScope
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.showToast
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** A title or a set that was hidden with "Hide this" or "Not for me" */
class HiddenTitle(
    /** The way Tower names it, like "movie:603" */
    val key: String,
    /** Blank when it was hidden without one */
    val title: String,
    /** An admin hid it for every profile */
    val forEveryone: Boolean,
)

/**
 * What is hidden from Requests. Ben 2026-12-27: "Hide this should be per profile not all of glowfin unless an admin marks
 * hide for all users". Tower keeps both lists (server/benflix_foryou.py), so they are the same on every TV and phone; the
 * copy on this device makes the pages right from the first moment, and holds what Tower couldn't be told yet.
 */
@Singleton
class HiddenRequests
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val serverRepository: ServerRepository,
        private val helper: GameLibraryClient,
        @param:IoCoroutineScope private val scope: CoroutineScope,
    ) {
        /** The lists of [user]: key to title */
        private class Lists(
            val user: String?,
            val mine: Map<String, String> = emptyMap(),
            val everyone: Map<String, String> = emptyMap(),
        )

        private var lists = Lists(null)
        private val tower = Mutex()

        /** Changes for everyone that Tower is being told right now: key to title, or to [BACK] */
        private val telling = HashMap<String, String>()

        private val _keys = MutableStateFlow<Set<String>>(emptySet())

        /** Hidden for whoever is signed in, the way Tower names them: "movie:603", and sets like "films:87359" */
        val keys: StateFlow<Set<String>> = _keys

        private val _requestKeys = MutableStateFlow<Set<String>>(emptySet())

        /** The same titles by request key: "MOVIE-603" */
        val requestKeys: StateFlow<Set<String>> = _requestKeys

        private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        private fun user(): String? = serverRepository.currentUser?.id?.toString()

        @Synchronized
        private fun put(now: Lists) {
            lists = now
            _keys.value = now.mine.keys + now.everyone.keys
            _requestKeys.value = _keys.value.mapTo(HashSet()) { it.replace(':', '-').uppercase() }
            val user = now.user ?: return
            prefs()
                .edit()
                .putString("mine-$user", JSONObject(now.mine).toString())
                .putString("everyone-$user", JSONObject(now.everyone).toString())
                .apply()
        }

        private fun kept(name: String): Map<String, String> =
            try {
                val o = JSONObject(prefs().getString(name, null) ?: "{}")
                o.keys().asSequence().associateWith { o.optString(it) }
            } catch (ex: org.json.JSONException) {
                Timber.w(ex, "Hidden titles kept on this device")
                emptyMap()
            }

        /** What Tower hasn't been told yet: key to title, or to [BACK] when it was brought back */
        @Synchronized
        private fun wait(
            user: String,
            key: String,
            what: String,
        ) = prefs().edit().putString("waiting-$user", JSONObject(kept("waiting-$user") + (key to what)).toString()).apply()

        @Synchronized
        private fun told(
            user: String,
            key: String,
            what: String,
        ) {
            val waiting = kept("waiting-$user")
            // (changed again while Tower was being told: that still has to go)
            if (waiting[key] == what) prefs().edit().putString("waiting-$user", JSONObject(waiting - key).toString()).apply()
        }

        /** The lists of whoever is signed in: what this device knows at once, then what Tower says */
        fun load() {
            val user = user()
            if (user != lists.user) put(if (user == null) Lists(null) else Lists(user, kept("mine-$user"), kept("everyone-$user")))
            if (user != null) scope.launchIO { refresh(user) }
        }

        /** Asks Tower for both lists */
        private suspend fun refresh(user: String) =
            tower.withLock {
                adoptOld(user)
                tellTower(user)
                val items =
                    try {
                        if (user() != user) return@withLock
                        helper.getJson(PATH).optJSONArray("items") ?: return@withLock
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        // (Tower is off, or a version behind: what this device knows still counts)
                        Timber.w(ex, "Hidden titles")
                        return@withLock
                    }
                // (the answer is for whoever is signed in now)
                if (user() != user) return@withLock
                val all = (0 until items.length()).mapNotNull { items.optJSONObject(it) }
                val (everyone, own) = all.partition { it.optBoolean("all") }
                val mine = own.associateTo(LinkedHashMap()) { it.optString("key") to it.optString("title") }
                synchronized(this) {
                    kept("waiting-$user").forEach { (key, what) -> if (what == BACK) mine.remove(key) else mine[key] = what }
                    // (an answer from just before a change for everyone doesn't undo it on the page)
                    val forAll = everyone.associateTo(LinkedHashMap()) { it.optString("key") to it.optString("title") }
                    telling.forEach { (key, what) -> if (what == BACK) forAll.remove(key) else forAll[key] = what }
                    if (lists.user == user) put(Lists(user, mine, forAll))
                }
            }

        /**
         * "Hide this" used to be one list for the whole device. Nobody knows who hid what, so it goes to the admin, who can
         * bring titles back; the other profiles start clean.
         */
        private fun adoptOld(user: String) {
            // (someone else may have signed in since: their being an admin says nothing about this person)
            val who = serverRepository.currentUserDto ?: return
            if (who.id.toString() != user || who.policy?.isAdministrator != true) return
            val old = context.getSharedPreferences(OLD_PREFS, Context.MODE_PRIVATE)
            val keys = old.getStringSet(OLD_KEY, null) ?: return
            keys.forEach { wait(user, it.replace('-', ':').lowercase(), "") }
            old.edit().remove(OLD_KEY).apply()
        }

        private suspend fun tellTower(user: String) {
            kept("waiting-$user").forEach { (key, what) ->
                // (someone else may have signed in since: it waits until this person is back)
                if (user() != user) return
                val body = JSONObject().put("key", key)
                try {
                    helper.postJson(PATH, if (what == BACK) body.put("undo", true) else body.put("title", what))
                    told(user, key, what)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Telling Tower about a hidden title")
                }
            }
        }

        /** Hides a title or a set at once, for whoever is signed in or, by an admin, [forEveryone] */
        fun hide(
            key: String,
            title: String,
            forEveryone: Boolean = false,
        ) = change(HiddenTitle(key, title, forEveryone), back = false)

        fun bringBack(hidden: HiddenTitle) = change(hidden, back = true)

        private fun change(
            what: HiddenTitle,
            back: Boolean,
        ) {
            val user = user() ?: return
            if (lists.user != user) load()
            val change = if (back) BACK else what.title
            if (what.forEveryone) synchronized(this) { telling[what.key] = change }
            // (noted before it shows: an answer from Tower that lands in between would undo it on the page)
            if (!what.forEveryone) wait(user, what.key, change)
            show(user, what, back)
            if (!what.forEveryone) {
                scope.launchIO { tower.withLock { tellTower(user) } }
                return
            }
            scope.launchIO {
                val body = JSONObject().put("key", what.key).put("title", what.title).put("all", true)
                val done =
                    tower.withLock {
                        try {
                            // (a Tower without this yet doesn't say "all" back)
                            helper.postJson(PATH, if (back) body.put("undo", true) else body).optBoolean("all")
                        } catch (ex: CancellationException) {
                            throw ex
                        } catch (ex: Exception) {
                            Timber.w(ex, "Hiding for everyone")
                            false
                        }
                    }
                synchronized(this@HiddenRequests) {
                    // (changed again in the meantime: that one says how it ends)
                    if (telling[what.key] == change) {
                        telling.remove(what.key)
                        show(user, what, if (done) back else !back)
                    }
                }
                showToast(
                    context,
                    when {
                        !done -> "Tower didn't take that. Try again in a little while."
                        back -> "Back for everyone"
                        else -> "Hidden for everyone"
                    },
                )
            }
        }

        @Synchronized
        private fun show(
            user: String,
            what: HiddenTitle,
            back: Boolean,
        ) {
            if (lists.user != user) return
            val was = if (what.forEveryone) lists.everyone else lists.mine
            val now = if (back) was - what.key else was + (what.key to what.title)
            put(if (what.forEveryone) Lists(user, lists.mine, now) else Lists(user, now, lists.everyone))
        }

        /** Everything hidden, straight from Tower when it answers */
        suspend fun list(): List<HiddenTitle> {
            load()
            user()?.let { refresh(it) }
            val now = lists
            return now.everyone.map { HiddenTitle(it.key, it.value, true) } + now.mine.map { HiddenTitle(it.key, it.value, false) }
        }

        private companion object {
            const val PATH = "/api/requests/foryou/no"
            const val PREFS = "benflix_requests_hidden"
            const val OLD_PREFS = "benflix_requests"
            const val OLD_KEY = "hidden"

            /** (no title is this) */
            const val BACK = "\u0000back"
        }
    }
