package com.github.damontecres.wholphin.ui.door

import java.util.UUID

/** Picked for tonight (Ben 2026-12-28): the lists of matches take turns, so the first covers are about different titles */
internal object Picks {
    /** A title that fits two of them is there once, for the first reason. [about] = the titles the reasons name. */
    fun mix(
        lists: List<List<Pick>>,
        about: Set<UUID>,
    ): List<Pick> =
        (0 until (lists.maxOfOrNull { it.size } ?: 0))
            .flatMap { at -> lists.mapNotNull { it.getOrNull(at) } }
            .filter { it.item.id !in about }
            .distinctBy { it.item.id }
}
