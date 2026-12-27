package com.github.damontecres.wholphin.ui.door

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.edit
import com.github.damontecres.wholphin.services.KidsMode
import timber.log.Timber
import java.util.UUID

/**
 * Glowfin (ui-7, Ben 2026-11-18): Settings > Look > Home rows. Each person switches every row of Home, Movies,
 * Shows and Anime on or off and puts them in their own order. Continue watching (and Next up) always stay at the top,
 * so they aren't in the list.
 *
 * Better rows (Ben 2026-12-26): the choice follows the profile to every TV, phone and browser (it's saved to the
 * Jellyfin account by BenflixSettingsSync). A page keeps showing what it showed before until someone chooses its rows
 * on the new page; from then on that choice counts everywhere, in exactly that order.
 */
object PageRows {
    /** One row someone can switch on or off */
    data class Choice(
        val key: String,
        val label: String,
        val on: Boolean,
    )

    /** The pages that have rows to pick */
    enum class Page(
        val title: String,
    ) {
        HOME("Home"),
        MOVIES("Movies"),
        SHOWS("Shows"),
        ANIME("Anime"),
    }

    /** Counts up on every change, so open pages load their rows again */
    val changes = mutableIntStateOf(0)

    /** Every row a page can have (Home: all of them, the others: below Keep watching), in the usual order, with its name */
    fun all(page: Page): List<Pair<String, String>> =
        when (page) {
            Page.HOME -> {
                listOf(
                    DoorViewModel.KEEP to "Keep watching",
                    DoorViewModel.NEW_EPISODES to "New episodes for you",
                    DoorViewModel.ARRIVED to "Arrived today",
                    DoorViewModel.COMING to "Coming up",
                    DoorViewModel.HOLIDAY to "Holiday movies (Christmas and more)",
                    DoorViewModel.MY_LIST to "My List",
                    DoorViewModel.TOP_10 to "Top 10 this week",
                    DoorViewModel.BECAUSE to "Because you watched…",
                    DoorViewModel.NEW to "Recently added",
                    DoorViewModel.JUST_RELEASED to "Just released",
                    DoorViewModel.TRENDING_MISSING to "Trending, not on Glowfin",
                    DoorViewModel.AIRING to "Anime airing this season",
                    DoorViewModel.WATCH_AGAIN to "Watch it again",
                )
            }

            Page.MOVIES -> {
                listOf(
                    DoorViewModel.HOLIDAY to "Holiday movies (Christmas and more)",
                    DoorViewModel.TOP_10 to "Top 10 this week",
                    DoorViewModel.JUST_RELEASED to "Just released",
                    DoorViewModel.BECAUSE to "Because you watched…",
                    DoorViewModel.LOVED to "Because you loved…",
                    DoorViewModel.NEW to "Recently added",
                    DoorViewModel.TOP_RATED to "Top rated you haven't seen",
                    DoorViewModel.STAND_UP to "Stand-up",
                    DoorViewModel.TRENDING_MISSING to "Trending, not on Glowfin",
                )
            }

            Page.SHOWS -> {
                listOf(
                    DoorViewModel.TOP_10 to "Top 10 this week",
                    DoorViewModel.JUST_RELEASED to "Just released",
                    DoorViewModel.BECAUSE to "Because you watched…",
                    DoorViewModel.LOVED to "Because you loved…",
                    DoorViewModel.NEW to "Recently added",
                    DoorViewModel.TOP_RATED to "Top rated you haven't seen",
                    DoorViewModel.TRENDING_MISSING to "Trending, not on Glowfin",
                )
            }

            Page.ANIME -> {
                listOf(
                    DoorViewModel.TOP_10_ANIME to "Top 10 anime this week",
                    DoorViewModel.JUST_RELEASED to "Just released",
                    DoorViewModel.AIRING to "Airing this season",
                    DoorViewModel.BECAUSE to "Because you watched…",
                    DoorViewModel.GEMS to "Hidden gem anime",
                    DoorViewModel.ANIME_MOVIES to "Anime movies",
                    DoorViewModel.DUBBED to "Dubbed anime",
                    DoorViewModel.NEW to "Recently added",
                    DoorViewModel.TRENDING_MISSING to "Trending, not on Glowfin",
                )
            }
        }

    /** This person's rows for [page]: their order, with on/off. New rows (added in an update) join after the row they follow, on. */
    fun choices(
        context: Context,
        userId: UUID,
        page: Page,
    ): List<Choice> {
        val all = all(page)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val chosen = read(prefs, chosenKey(userId, page))
        if (!chosen.isNullOrBlank()) return RowOrder.read(chosen, all)
        // Not chosen since the choice follows the profile: what this TV or phone showed until now
        // Home's rarely opened rows start switched off (see [RARE])
        val off = if (page == Page.HOME && !rareChosen(context, userId)) RARE else emptySet()
        val before = RowOrder.read(read(prefs, key(userId, page)).orEmpty(), all).map { if (it.key in off) it.copy(on = false) else it }
        return if (page == Page.HOME) before else RowOrder.asBefore(before)
    }

    private fun read(
        prefs: SharedPreferences,
        key: String,
    ): String? =
        try {
            prefs.getString(key, null)
        } catch (ex: Exception) {
            Timber.w(ex, "Could not read the row choices")
            null
        }

    /** The row keys that are switched on, in order */
    fun shown(
        context: Context,
        userId: UUID,
        page: Page,
    ): List<String> = choices(context, userId, page).filter { it.on }.map { it.key }

    /**
     * Home's rarely opened rows. New UI 2 (Ben 2026-12-21) folded them into one line at the bottom of Home. Light
     * Trails (Ben 2026-12-23) lists them on Home's own page Choose your rows instead, switched off until you turn
     * them on. Someone who had brought them back with the old line keeps them.
     */
    private val RARE =
        setOf(
            DoorViewModel.NEW,
            DoorViewModel.JUST_RELEASED,
            DoorViewModel.TRENDING_MISSING,
            DoorViewModel.AIRING,
            DoorViewModel.WATCH_AGAIN,
        )

    /** This person has said which of the [RARE] rows they want (any choice made on Choose your rows says it) */
    private fun rareChosen(
        context: Context,
        userId: UUID,
    ): Boolean =
        try {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("$userId-unfolded", false)
        } catch (ex: Exception) {
            Timber.w(ex, "Could not read whether the rare rows were chosen")
            false
        }

    fun save(
        context: Context,
        userId: UUID,
        page: Page,
        list: List<Choice>,
    ) {
        try {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.edit {
                putString(chosenKey(userId, page), RowOrder.write(list))
                // (what's changed while the Kids profile is open never reaches the grown-up's account)
                if (!KidsMode.isActive) putStringSet(unsentKey(userId), unsentPages(prefs, userId) + page.name)
            }
        } catch (ex: Exception) {
            Timber.w(ex, "Could not keep the row choices")
        }
        changes.intValue++
    }

    private fun unsentPages(
        prefs: SharedPreferences,
        userId: UUID,
    ): Set<String> = prefs.getStringSet(unsentKey(userId), null).orEmpty().toSet()

    /** The pages whose rows were chosen here and aren't on the account yet, with those rows */
    fun unsent(
        context: Context,
        userId: UUID,
    ): Map<String, String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return unsentPages(prefs, userId)
            .mapNotNull { name ->
                val page = Page.entries.firstOrNull { it.name == name } ?: return@mapNotNull null
                read(prefs, chosenKey(userId, page))?.let { name to it }
            }.toMap()
    }

    /** These are on the account now (a page chosen again in the meantime still has to go) */
    fun sent(
        context: Context,
        userId: UUID,
        pages: Map<String, String>,
    ) {
        val now = unsent(context, userId)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit { putStringSet(unsentKey(userId), now.filter { (name, rows) -> pages[name] != rows }.keys) }
    }

    /**
     * Takes over the rows chosen on another TV, phone or browser ([saved] is what the account holds: each page's rows).
     * A choice made here that isn't on the account yet stays. Call on the main thread: open pages load again.
     */
    fun fromAccount(
        context: Context,
        userId: UUID,
        saved: String?,
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val unsent = unsentPages(prefs, userId)
        val fresh =
            RowOrder.pages(saved).filter { (name, rows) ->
                name !in unsent && Page.entries.any { it.name == name && read(prefs, chosenKey(userId, it)) != rows }
            }
        if (fresh.isEmpty()) return
        prefs.edit { fresh.forEach { (name, rows) -> putString(chosenKey(userId, Page.valueOf(name)), rows) } }
        changes.intValue++
    }

    /** Where a page's rows are kept since the choice follows the profile */
    private fun chosenKey(
        userId: UUID,
        page: Page,
    ) = "$userId-${page.name}-chosen"

    private fun unsentKey(userId: UUID) = "$userId-unsent"

    /** Where a page's rows were kept before that (only read) */
    private fun key(
        userId: UUID,
        page: Page,
    ) = "$userId-${page.name}"

    const val PREFS = "glowfin_page_rows"
}
