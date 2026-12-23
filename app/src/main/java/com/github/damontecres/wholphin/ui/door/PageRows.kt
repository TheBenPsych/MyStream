package com.github.damontecres.wholphin.ui.door

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import timber.log.Timber
import java.util.UUID

/**
 * Glowfin (ui-7, Ben 2026-11-18): Settings > Look > Home rows. Each person switches every row of Home, Movies,
 * Shows and Anime on or off and puts them in their own order. Kept on this TV or phone, per profile.
 * Continue watching (and Next up) always stay at the top, so they aren't in the list.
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
                    DoorViewModel.ARRIVED to "Arrived today",
                    DoorViewModel.COMING to "Coming up",
                    DoorViewModel.HOLIDAY to "Holiday row (Christmas and more)",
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
                    DoorViewModel.HOLIDAY to "Holiday row (Christmas and more)",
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
                    DoorViewModel.HOLIDAY to "Holiday row (Christmas and more)",
                    DoorViewModel.TOP_10 to "Top 10 this week",
                    DoorViewModel.JUST_RELEASED to "Just released",
                    DoorViewModel.NEW_EPISODES to "New episodes",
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
        val saved =
            try {
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(userId, page), null)
            } catch (ex: Exception) {
                Timber.w(ex, "Could not read the row choices")
                null
            }
        // Home's rarely opened rows start switched off (see [RARE])
        val off = if (page == Page.HOME && !rareChosen(context, userId)) RARE else emptySet()
        if (saved.isNullOrBlank()) return all.map { (k, label) -> Choice(k, label, k !in off) }
        val labels = all.toMap()
        val mine =
            saved.split(",").mapNotNull { part ->
                val k = part.removePrefix("-")
                labels[k]?.let { Choice(k, it, !part.startsWith("-") && k !in off) }
            }
        // New rows (added in an update) join right after the row they follow in the usual order, on
        val result = mine.toMutableList()
        all.forEachIndexed { index, (k, label) ->
            if (result.none { it.key == k }) {
                val before = all.take(index).map { it.first }
                val at = result.indexOfLast { it.key in before } + 1
                result.add(at, Choice(k, label, k !in off))
            }
        }
        return result.distinctBy { it.key }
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
            context
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(key(userId, page), list.joinToString(",") { if (it.on) it.key else "-${it.key}" })
                .apply {
                    if (page == Page.HOME) putBoolean("$userId-unfolded", true)
                }.apply()
        } catch (ex: Exception) {
            Timber.w(ex, "Could not keep the row choices")
        }
        changes.intValue++
    }

    private fun key(
        userId: UUID,
        page: Page,
    ) = "$userId-${page.name}"

    private const val PREFS = "glowfin_page_rows"
}
