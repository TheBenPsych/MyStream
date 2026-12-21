package com.github.damontecres.wholphin.services

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Full check 1A (Ben 2026-12-21): a wrong address typed at setup must never bring up the nap page */
class ServerNapTest {
    private val tried = "http://192.168.1.50:8096/System/Info/Public".toHttpUrl()

    @Test
    fun `no server set up yet never counts`() {
        assertFalse(ServerNap.isCurrentServer(tried, null))
        assertFalse(ServerNap.isCurrentServer(tried, ""))
    }

    @Test
    fun `another address than the one in use never counts`() {
        assertFalse(ServerNap.isCurrentServer(tried, "http://192.168.1.105:8096"))
        assertFalse(ServerNap.isCurrentServer(tried, "http://192.168.1.50:8920"))
    }

    @Test
    fun `the server in use counts`() {
        assertTrue(ServerNap.isCurrentServer(tried, "http://192.168.1.50:8096"))
        assertTrue(ServerNap.isCurrentServer("https://tower.example/jellyfin/Items".toHttpUrl(), "https://tower.example/jellyfin/"))
    }
}
