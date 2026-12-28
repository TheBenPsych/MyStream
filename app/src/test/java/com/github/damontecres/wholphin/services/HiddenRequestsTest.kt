package com.github.damontecres.wholphin.services

import android.content.Context
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.ServerUserConfig
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.jellyfin.sdk.model.api.UserPolicy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet

/** Ben 2026-12-27: "Hide this should be per profile not all of glowfin unless an admin marks hide for all users" */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class HiddenRequestsTest {
    private val ben = UUID.randomUUID()
    private val mia = UUID.randomUUID()

    @Volatile
    private var here = ben

    @Volatile
    private var towerIsOff = false

    /** What the pretend Tower keeps: whose (null = everyone) and which title */
    private val kept = CopyOnWriteArraySet<Pair<UUID?, String>>()

    private val people = listOf(ben, mia).associateWith { who -> mockk<JellyfinUser> { every { id } returns who } }
    private val admin = mockk<UserPolicy> { every { isAdministrator } returns true }
    private val server =
        mockk<ServerRepository> {
            every { currentUser } answers { people[here] }
            every { currentUserDto } answers { ServerUserConfig(id = here, policy = admin.takeIf { here == ben }) }
        }
    private val helper =
        mockk<GameLibraryClient> {
            coEvery { getJson(any()) } answers {
                if (towerIsOff) throw GameLibraryException("off")
                val mine = kept.filter { it.first == null || it.first == here }
                JSONObject().put(
                    "items",
                    JSONArray(
                        mine.map {
                            JSONObject().put("key", it.second).put("title", "T").put(
                                "all",
                                it.first == null,
                            )
                        },
                    ),
                )
            }
            coEvery { postJson(any(), any()) } answers {
                if (towerIsOff) throw GameLibraryException("off")
                val body = secondArg<JSONObject>()
                val one = (if (body.optBoolean("all")) null else here) to body.getString("key")
                if (body.optBoolean("undo")) kept.remove(one) else kept.add(one)
                JSONObject().put("ok", true).put("all", body.optBoolean("all"))
            }
        }
    private val context: Context get() = RuntimeEnvironment.getApplication()

    private fun hides() = HiddenRequests(context, server, helper, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    private fun HiddenRequests.settled() = runBlocking { list().map { it.key to it.forEveryone } }

    @Test
    fun `hidden for one profile stays on the others`() {
        val hides = hides()
        hides.load()
        hides.hide("tv:456", "One")
        assertEquals(setOf("TV-456"), hides.requestKeys.value)
        assertEquals(listOf("tv:456" to false), hides.settled())
        here = mia
        hides.load()
        assertEquals(emptySet<String>(), hides.keys.value)
        assertEquals(emptyList<Pair<String, Boolean>>(), hides.settled())
        here = ben
        hides.load()
        assertEquals(setOf("tv:456"), hides.keys.value)
    }

    @Test
    fun `hidden for everyone is hidden on every profile`() {
        val hides = hides()
        assertEquals(emptyList<Pair<String, Boolean>>(), hides.settled())
        hides.hide("movie:7", "Seven", forEveryone = true)
        assertEquals(setOf("MOVIE-7"), hides.requestKeys.value)
        // (asked of Tower until it has been told)
        val end = System.currentTimeMillis() + 5_000
        while ((null to "movie:7") !in kept && System.currentTimeMillis() < end) Thread.sleep(20)
        here = mia
        assertEquals(listOf("movie:7" to true), hides.settled())
    }

    @Test
    fun `what Tower couldn't be told is told later`() {
        towerIsOff = true
        hides().run {
            hide("tv:456", "One")
            assertEquals(listOf("tv:456" to false), settled())
        }
        towerIsOff = false
        assertEquals(listOf("tv:456" to false), hides().settled())
        assertEquals(setOf<Pair<UUID?, String>>(ben to "tv:456"), kept)
    }

    @Test
    fun `the old list of the whole device goes to the admin only`() {
        val old = context.getSharedPreferences("benflix_requests", Context.MODE_PRIVATE)
        old.edit().putStringSet("hidden", setOf("MOVIE-603")).commit()
        here = mia
        assertEquals(emptyList<Pair<String, Boolean>>(), hides().settled())
        here = ben
        assertEquals(listOf("movie:603" to false), hides().settled())
        assertEquals(null, old.getStringSet("hidden", null))
    }
}
