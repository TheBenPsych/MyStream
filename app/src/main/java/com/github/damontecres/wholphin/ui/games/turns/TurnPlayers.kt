package com.github.damontecres.wholphin.ui.games.turns

import kotlinx.serialization.Serializable

/**
 * Someone playing a game that is shared on one screen (Ben 2026-12-26: one remote, no phones, the TV says whose turn it
 * is). [picture] is a ProfilePicture number. [key] is "u:" and the profile's id, or "g:" and the name for somebody
 * without a profile.
 */
@Serializable
data class TurnPlayer(
    val key: String,
    val name: String,
    val picture: Int,
) {
    val guest: Boolean get() = key.startsWith(GUEST)

    companion object {
        const val PROFILE = "u:"
        const val GUEST = "g:"
    }
}

/** Everyone who could play and who does, in the order they were picked, which is the order they take turns in */
data class TurnPicks(
    val people: List<TurnPlayer> = emptyList(),
    val picked: List<String> = emptyList(),
) {
    val playing: List<TurnPlayer> get() = picked.mapNotNull { key -> people.firstOrNull { it.key == key } }

    /** Which player this is, counted from 0, or -1 when they don't play */
    fun seat(key: String): Int = picked.indexOf(key)

    /** In or out. Nobody is added once [most] people play. */
    fun toggle(
        key: String,
        most: Int,
    ): TurnPicks =
        when {
            key in picked -> copy(picked = picked - key)
            picked.size >= most || people.none { it.key == key } -> this
            else -> copy(picked = picked + key)
        }

    /**
     * Someone typed a name or an initial. A name that is on the list already picks that person. Everybody new gets a
     * picture nobody else has, from [pictures]. Past [GUESTS_MOST] names, the oldest one who isn't playing makes room.
     */
    fun add(
        typed: String,
        pictures: List<Int>,
        most: Int,
    ): TurnPicks {
        val name = cleanName(typed)
        if (name.isEmpty()) return this
        val known = people.firstOrNull { it.name.equals(name, ignoreCase = true) }
        if (known != null) return if (known.key in picked) this else toggle(known.key, most)
        if (picked.size >= most) return this
        val taken = people.map { it.picture }.toSet()
        val free = pictures.filter { it !in taken }.ifEmpty { pictures }
        val player = TurnPlayer(TurnPlayer.GUEST + name.lowercase(), name, free[Math.floorMod(name.hashCode(), free.size)])
        val old = if (people.count { it.guest } >= GUESTS_MOST) people.firstOrNull { it.guest && it.key !in picked } else null
        return TurnPicks(people.filter { it != old } + player, picked + player.key)
    }

    companion object {
        const val NAME_LONGEST = 12
        const val GUESTS_MOST = 8

        fun cleanName(typed: String): String =
            typed
                .trim()
                .replace(Regex("\\s+"), " ")
                .take(NAME_LONGEST)
                .trim()

        /** Last time's players again, as far as they are still on the list, otherwise only [me] */
        fun start(
            people: List<TurnPlayer>,
            last: List<String>,
            me: String?,
            most: Int,
        ): TurnPicks {
            val known = people.map { it.key }.toSet()
            val again = last.filter { it in known }.distinct()
            return TurnPicks(people, again.ifEmpty { listOfNotNull(me?.takeIf { it in known }) }.take(most))
        }
    }
}

/** The seat after [at], going round the table past everyone who is [out]. Stays at [at] when nobody else is left. */
internal inline fun nextSeat(
    at: Int,
    seats: Int,
    out: (Int) -> Boolean = { false },
): Int {
    for (step in 1..seats) {
        val seat = (at + step) % seats
        if (!out(seat)) return seat
    }
    return at
}
