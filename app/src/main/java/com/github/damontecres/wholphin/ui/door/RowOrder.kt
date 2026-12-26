package com.github.damontecres.wholphin.ui.door

import kotlinx.serialization.json.Json

/**
 * How a page's chosen rows are written down: their keys in order with a comma between, a minus before the ones that are
 * off ("mylist,-top10,new"). The browser version reads and writes the same words (home.js).
 */
internal object RowOrder {
    fun write(list: List<PageRows.Choice>): String = list.joinToString(",") { if (it.on) it.key else "-${it.key}" }

    /**
     * [saved] as choices for the rows this page can have ([all], in their usual order). A row that [saved] doesn't know
     * (it came with an update) joins right after the row it usually follows, on. Nothing saved: all of them, on.
     */
    fun read(
        saved: String,
        all: List<Pair<String, String>>,
    ): List<PageRows.Choice> {
        val labels = all.toMap()
        val list =
            saved
                .split(",")
                .mapNotNull { part ->
                    val key = part.removePrefix("-")
                    labels[key]?.let { PageRows.Choice(key, it, !part.startsWith("-")) }
                }.distinctBy { it.key }
                .toMutableList()
        all.forEachIndexed { index, (key, label) ->
            if (list.none { it.key == key }) {
                // right after the nearest row before it: one that somebody moved to the bottom doesn't pull it along
                // (every row before it is in the list by now, so only the very first has none)
                val follows = all.getOrNull(index - 1)?.first
                list.add(list.indexOfFirst { it.key == follows } + 1, PageRows.Choice(key, label, true))
            }
        }
        return list
    }

    /**
     * Movies, Shows and Anime used to put the holiday row, Top 10 and Just released on top whatever the order said. An
     * order from back then keeps looking the way it did until its rows are chosen again.
     */
    fun asBefore(list: List<PageRows.Choice>): List<PageRows.Choice> {
        val holiday = list.filter { it.on && it.key == DoorViewModel.HOLIDAY }
        val top = list.filter { it.on && (it.key == DoorViewModel.TOP_10 || it.key == DoorViewModel.TOP_10_ANIME) }
        val released = if (top.isEmpty()) emptyList() else list.filter { it.on && it.key == DoorViewModel.JUST_RELEASED }
        val first = holiday + top + released
        return first + (list - first.toSet())
    }

    /** What the account holds: each page's name and its rows. Anything that can't be read counts as nothing. */
    fun pages(saved: String?): Map<String, String> =
        try {
            if (saved.isNullOrBlank()) emptyMap() else json.decodeFromString<Map<String, String>>(saved).filterValues { it.isNotBlank() }
        } catch (ex: IllegalArgumentException) {
            emptyMap()
        }

    /** What the account holds with these pages put in: the other pages stay as they are */
    fun merged(
        saved: String?,
        pages: Map<String, String>,
    ): String = json.encodeToString(pages(saved) + pages)

    private val json = Json
}
