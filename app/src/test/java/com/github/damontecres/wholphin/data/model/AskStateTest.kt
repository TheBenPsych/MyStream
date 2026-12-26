package com.github.damontecres.wholphin.data.model

import com.github.damontecres.wholphin.api.seerr.model.MediaInfo
import com.github.damontecres.wholphin.api.seerr.model.MediaRequest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Ben 2026-12-26: "Ask for it" on Jim Gaffigan: Noble Ape, which Seerr refused because it was asked for already */
class AskStateTest {
    private fun info(
        status: Int?,
        vararg asks: MediaRequest,
    ) = MediaInfo(status = status, requests = asks.toList())

    private fun ask(
        status: RequestStatus,
        is4k: Boolean = false,
    ) = MediaRequest(id = 1, status = status.status, is4k = is4k)

    @Test
    fun `an open ask counts even when the status says nobody asked`() {
        assertEquals(SeerrAvailability.PROCESSING, info(1, ask(RequestStatus.APPROVED)).askAvailability())
        assertEquals(SeerrAvailability.PROCESSING, info(1, ask(RequestStatus.FAILURE)).askAvailability())
        assertEquals(SeerrAvailability.PENDING, info(1, ask(RequestStatus.PENDING)).askAvailability())
        assertEquals(SeerrAvailability.PROCESSING, info(7, ask(RequestStatus.APPROVED)).askAvailability())
    }

    @Test
    fun `turned down, finished and 4K asks leave it open to ask for`() {
        assertEquals(SeerrAvailability.UNKNOWN, info(1, ask(RequestStatus.DECLINED)).askAvailability())
        assertEquals(SeerrAvailability.DELETED, info(7, ask(RequestStatus.COMPLETED)).askAvailability())
        assertEquals(SeerrAvailability.UNKNOWN, info(1, ask(RequestStatus.APPROVED, is4k = true)).askAvailability())
        assertEquals(SeerrAvailability.UNKNOWN, (null as MediaInfo?).askAvailability())
    }

    @Test
    fun `what is here stays here`() {
        assertEquals(SeerrAvailability.AVAILABLE, info(5, ask(RequestStatus.APPROVED)).askAvailability())
        assertEquals(SeerrAvailability.PARTIALLY_AVAILABLE, info(4, ask(RequestStatus.PENDING)).askAvailability())
    }

    @Test
    fun `it may be stuck only when nothing seems to be getting it`() {
        assertEquals(true, info(1, ask(RequestStatus.APPROVED)).askMayBeStuck())
        assertEquals(true, info(3, ask(RequestStatus.FAILURE)).askMayBeStuck())
        assertEquals(false, info(3, ask(RequestStatus.APPROVED)).askMayBeStuck())
        assertEquals(false, info(3).askMayBeStuck())
        assertEquals(false, info(1, ask(RequestStatus.PENDING)).askMayBeStuck())
        assertEquals(false, info(1).askMayBeStuck())
    }
}
