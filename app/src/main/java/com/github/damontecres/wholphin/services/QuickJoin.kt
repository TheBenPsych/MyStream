package com.github.damontecres.wholphin.services

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.model.api.GeneralCommand
import org.jellyfin.sdk.model.api.GeneralCommandType
import timber.log.Timber
import java.util.UUID

/** A TV game waiting for players, as a phone sees it */
data class QuickJoinInvite(
    val tvSessionId: String,
    val tvName: String,
    /** "party" (party and table games, joined from Join party) or "ember" (Ember Road) */
    val kind: String,
    /** The game's name, like "Movie quiz" or "Hearts" */
    val game: String,
    /** False for grown-up games (Kids profiles never see those) */
    val kidsOk: Boolean,
    /** The name the TV's game link goes by on the Wi-Fi (its model), so the phone joins the right TV by itself */
    val tvModel: String = "",
    val at: Long = System.currentTimeMillis(),
)

/**
 * Calm W9 / F2 (Ben 2026-12-02): Quick Join. While a party, table or Ember Road game on a TV waits for players, phones
 * with Glowfin open show a Join card on top of Games and a slim Join bar anywhere else: one tap joins, no code.
 *
 * It rides on the live connection to Tower every Glowfin already has (the same one "Type on your phone" uses), so
 * phones never ask over and over: the TV says "waiting" when its lobby opens (and again about once a minute while it
 * stays open, for phones opened later) and "closed" when the game starts or the lobby is left. A phone forgets an
 * invite it hasn't heard again for [STALE_MS]. Kids profiles only hear games marked fine for kids.
 */
object QuickJoin {
    const val ARG = "BenflixQuickJoin"
    private const val WAITING = "waiting"
    private const val CLOSED = "closed"
    private const val ARG_SESSION = "BenflixQuickJoinSession"
    private const val ARG_NAME = "BenflixQuickJoinName"
    private const val ARG_KIND = "BenflixQuickJoinKind"
    private const val ARG_GAME = "BenflixQuickJoinGame"
    private const val ARG_KIDS = "BenflixQuickJoinKids"
    private const val ARG_MODEL = "BenflixQuickJoinModel"
    private const val BENFLIX_DEVICE_PREFIX = "benflix-"

    /** The TV repeats "waiting" this often while its lobby stays open */
    const val REPEAT_MS = 60_000L

    /** A phone drops an invite it hasn't heard again within this long */
    const val STALE_MS = 150_000L

    private val _invite = MutableStateFlow<QuickJoinInvite?>(null)

    /** The TV game waiting for players right now (phones only) */
    val invite: StateFlow<QuickJoinInvite?> = _invite

    /** Set once this phone has joined (or the person closed the bar), so the bar doesn't come back for that lobby */
    private var dismissedSession: String? = null

    /** Phone: the TV the person tapped Join for; the join screen picks it by itself when it shows up */
    @Volatile
    var joining: QuickJoinInvite? = null

    /** Phone: tapped Join. Remembers which TV, and hides the bar for this lobby */
    fun join(invite: QuickJoinInvite) {
        joining = invite
        dismiss()
    }

    /** Phone join screens: the found TV to join by itself, if the person tapped Join for one (used once) */
    fun <T> pickTv(
        found: List<T>,
        name: (T) -> String,
    ): T? {
        val want = joining ?: return null
        val match =
            found.firstOrNull { want.tvModel.isNotBlank() && name(it).isNotBlank() && want.tvModel.startsWith(name(it)) }
                ?: found.singleOrNull()
                ?: return null
        joining = null
        return match
    }

    fun dismiss() {
        dismissedSession = _invite.value?.tvSessionId
        _invite.value = null
    }

    /** Drops an invite that went quiet (the TV was switched off mid-lobby) */
    fun dropIfStale(now: Long = System.currentTimeMillis()) {
        val i = _invite.value ?: return
        if (now - i.at > STALE_MS) _invite.value = null
    }

    /** Called for every SEND_STRING with [ARG]; true when it was one of these */
    fun onMessage(
        args: Map<String, String?>?,
        isTv: Boolean,
    ): Boolean {
        val what = args?.get(ARG) ?: return false
        if (isTv) return true
        val session = args[ARG_SESSION] ?: return true
        when (what) {
            WAITING -> {
                val kidsOk = args[ARG_KIDS] == "1"
                // No games on Kids (Ben 2026-12-26), so no invites to one either
                if (KidsMode.isActive) return true
                if (dismissedSession == session) return true
                _invite.value =
                    QuickJoinInvite(
                        tvSessionId = session,
                        tvName = args[ARG_NAME] ?: "the TV",
                        kind = args[ARG_KIND] ?: "party",
                        game = args[ARG_GAME].orEmpty(),
                        kidsOk = kidsOk,
                        tvModel = args[ARG_MODEL].orEmpty(),
                    )
            }

            CLOSED -> {
                if (_invite.value?.tvSessionId == session) _invite.value = null
                if (dismissedSession == session) dismissedSession = null
            }
        }
        return true
    }

    /** TV: tells the phones signed in to Tower that a game is waiting for players ([open]) or no longer is */
    suspend fun announce(
        api: ApiClient,
        userId: UUID?,
        open: Boolean,
        kind: String,
        game: String,
        kidsOk: Boolean,
    ) {
        if (userId == null) return
        try {
            val sessions = api.sessionApi.getSessions(controllableByUserId = userId).content
            val myDevice = api.deviceInfo.id
            val me = sessions.firstOrNull { it.deviceId == myDevice } ?: return
            val mySession = me.id ?: return
            sessions
                .filter {
                    it.deviceId != myDevice &&
                        it.deviceId?.startsWith(BENFLIX_DEVICE_PREFIX) == true &&
                        it.supportsRemoteControl
                }.distinctBy { it.deviceId }
                .forEach { phone ->
                    val id = phone.id ?: return@forEach
                    try {
                        api.sessionApi.sendFullGeneralCommand(
                            id,
                            GeneralCommand(
                                name = GeneralCommandType.SEND_STRING,
                                controllingUserId = userId,
                                arguments =
                                    mapOf(
                                        ARG to if (open) WAITING else CLOSED,
                                        ARG_SESSION to mySession,
                                        ARG_NAME to (me.deviceName ?: "the TV"),
                                        ARG_KIND to kind,
                                        ARG_GAME to game,
                                        ARG_KIDS to if (kidsOk) "1" else "0",
                                        ARG_MODEL to android.os.Build.MODEL,
                                        "String" to "",
                                    ),
                            ),
                        )
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.v(ex, "Quick Join: couldn't reach %s", phone.deviceName)
                    }
                }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.w(ex, "Quick Join: couldn't look for phones")
        }
    }
}
