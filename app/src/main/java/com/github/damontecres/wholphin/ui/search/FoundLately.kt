package com.github.damontecres.wholphin.ui.search

import android.content.Context
import androidx.core.content.edit
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.services.KidsMode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber

/**
 * One cover someone opened from Search, for the Found lately row (Ben 2026-12-26): the covers themselves are easier to
 * pick from than the words that were typed. Kept on this device, for each person apart.
 */
@Serializable
internal data class FoundLately(
    /** Something on Glowfin: its id */
    val item: String? = null,
    val ask: DiscoverItem? = null,
    val read: SearchReadAsk? = null,
) {
    private val key: String
        get() = item ?: ask?.let { "${it.type.name}-${it.id}" } ?: read?.key.orEmpty()

    companion object {
        private const val PREFS = "benflix_search"
        private const val MAX = 12
        private val json =
            Json {
                ignoreUnknownKeys = true
                encodeDefaults = false
            }

        private fun place(account: String?): String? =
            when {
                account.isNullOrBlank() -> null
                KidsMode.isActive -> "lately_${account}_kids"
                else -> "lately_$account"
            }

        fun get(
            context: Context,
            account: String?,
        ): List<FoundLately> {
            val place = place(account) ?: return emptyList()
            val text = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(place, null) ?: return emptyList()
            return try {
                json.decodeFromString<List<FoundLately>>(text)
            } catch (ex: IllegalArgumentException) {
                Timber.w(ex, "Found lately")
                emptyList()
            }
        }

        fun add(
            context: Context,
            account: String?,
            entry: FoundLately,
        ) {
            val place = place(account) ?: return
            val list = (listOf(entry) + get(context, account).filter { it.key != entry.key }).take(MAX)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(place, json.encodeToString(list)) }
        }
    }
}
