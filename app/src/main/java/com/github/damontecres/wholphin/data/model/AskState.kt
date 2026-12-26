package com.github.damontecres.wholphin.data.model

import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest

/*
 * Where an ask is at (Ben 2026-12-26: "Ask for it" on Jim Gaffigan: Noble Ape, then "That's asked for already").
 * Seerr keeps two notes about a title: a status, and the list of asks. The status can go back to "nobody asked" while an
 * ask is still open, and Seerr then refuses a new one. So the open asks count too, never the status alone.
 */

/** The asks Seerr still holds for it: not 4K, not turned down, not finished. It refuses a second one while there is one. */
fun MediaInfo?.openAsks(): List<MediaRequest> =
    this
        ?.requests
        .orEmpty()
        .filter { it.is4k != true }
        .filter { it.status != RequestStatus.DECLINED.status && it.status != RequestStatus.COMPLETED.status }

/** Seerr's status, put right by its open asks. Use this instead of reading the status by itself. */
fun MediaInfo?.askAvailability(): SeerrAvailability {
    val status = SeerrAvailability.from(this?.status) ?: SeerrAvailability.UNKNOWN
    if (status != SeerrAvailability.UNKNOWN && status != SeerrAvailability.DELETED) return status
    val open = openAsks()
    return when {
        open.isEmpty() -> status
        open.any { it.status == RequestStatus.PENDING.status } -> SeerrAvailability.PENDING
        else -> SeerrAvailability.PROCESSING
    }
}

/** It got a yes, but by Seerr's own notes nothing is getting it: every ask failed, or its status went back to nobody asked */
fun MediaInfo?.askMayBeStuck(): Boolean {
    if (askAvailability() != SeerrAvailability.PROCESSING) return false
    val open = openAsks()
    return this?.status != SeerrAvailability.PROCESSING.status ||
        (open.isNotEmpty() && open.all { it.status == RequestStatus.FAILURE.status })
}
