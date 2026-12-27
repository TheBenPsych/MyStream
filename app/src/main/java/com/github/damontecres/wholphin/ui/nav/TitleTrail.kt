package com.github.damontecres.wholphin.ui.nav

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.NavigationManager
import org.jellyfin.sdk.model.api.BaseItemKind

/**
 * Easier to use 25 (Ben 2026-12-26): on a TV a title opens its own page, so looking through a row was open, Back,
 * Right, open. The row you came from is remembered here, and the title page offers the one before and after it.
 * Back still goes to the row, on the title you stopped at.
 */
object TitleTrail {
    class Trail(
        val items: List<BaseItem>,
        val at: Int,
    ) {
        val before: BaseItem? get() = items.getOrNull(at - 1)
        val after: BaseItem? get() = items.getOrNull(at + 1)
    }

    private var pending: Trail? = null
    private var pendingAt = 0L

    /** How deep a page sits in the back stack to the row it was opened from */
    private val trails = HashMap<Int, Trail>()

    /** The page that opens next lands on its Next (1) or Previous (-1), so you can keep pressing OK */
    private var landing = 0

    @Volatile private var nav: NavigationManager? = null

    /** A cover in a row or grid is being opened. Call it right before the page opens */
    @Synchronized
    fun from(
        items: List<BaseItem>,
        opened: BaseItem,
    ) {
        val titles = items.filter { it.type in TITLES }
        val at = titles.indexOfFirst { it.id == opened.id }
        pending = if (at >= 0 && titles.size > 1) Trail(titles, at) else null
        pendingAt = System.currentTimeMillis()
    }

    /** A page opened at [depth] in the back stack */
    @Synchronized
    internal fun opening(
        manager: NavigationManager,
        depth: Int,
    ) {
        nav = manager
        trails.keys.removeAll { it >= depth }
        pending?.takeIf { System.currentTimeMillis() - pendingAt < FRESH_MS }?.let { trails[depth] = it }
        pending = null
        landing = 0
    }

    @Synchronized
    internal fun forget() {
        trails.clear()
        pending = null
        landing = 0
    }

    /** How deep the page that is opening now sits. A page asks once, when it is first drawn */
    fun depth(): Int = nav?.backStack?.lastIndex ?: -1

    @Synchronized
    fun at(depth: Int): Trail? = trails[depth]

    /** 1 or -1 once, right after Next or Previous was pressed */
    @Synchronized
    fun takeLanding(): Int = landing.also { landing = 0 }

    /** Swaps the page at [depth] for the title before ([by] = -1) or after (1) it in the row */
    fun step(
        depth: Int,
        by: Int,
    ) {
        val manager = nav ?: return
        // (a second press while the next page is still opening)
        if (manager.backStack.lastIndex != depth) return
        val to: Trail
        val item: BaseItem
        synchronized(this) {
            val trail = trails[depth] ?: return
            item = trail.items.getOrNull(trail.at + by) ?: return
            to = Trail(trail.items, trail.at + by)
            trails[depth] = to
            landing = by
        }
        manager.swapTop(item.destination(), item.id.toString())
    }

    private val TITLES = setOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE)
    private const val FRESH_MS = 1_500L
}
