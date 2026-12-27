package com.github.damontecres.wholphin.ui.main

import java.util.UUID

/**
 * Watching together (Ben 2026-12-27): who else was ticked on Who's watching. The next Home opens on What fits tonight
 * with them filled in under Who's here. Kept only until that Home has it, never saved.
 */
object Couch {
    private var others: Set<UUID> = emptySet()

    /** Nobody = this Home opens as always */
    @Synchronized
    fun sit(people: Set<UUID>) {
        others = people
    }

    /** The people for Who's here, once */
    @Synchronized
    fun take(): Set<UUID> = others.also { others = emptySet() }
}
