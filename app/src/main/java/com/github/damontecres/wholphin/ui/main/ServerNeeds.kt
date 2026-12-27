package com.github.damontecres.wholphin.ui.main

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.github.damontecres.wholphin.services.HarborGlance
import com.github.damontecres.wholphin.services.TowerDownload
import com.github.damontecres.wholphin.services.TowerStatus

/*
 * Server > Today: everything that needs Ben, worst first, each with its own fix buttons. The browser's copy is spProblems
 * in server/web/js/portal.js. Requests to approve are not here; they live in Requests.
 */

/** Stuck downloads you said to leave alone (kept on this device, like the browser does) */
internal class LeftAlone(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences("glowfin_server", Context.MODE_PRIVATE)
    private var keys by mutableStateOf(prefs.getStringSet(LEFT, null).orEmpty().toSet())

    operator fun contains(d: TowerDownload): Boolean = keyOf(d) in keys

    fun add(d: TowerDownload) {
        keys = (keys + keyOf(d)).toList().takeLast(MOST_LEFT).toSet()
        prefs.edit { putStringSet(LEFT, keys) }
    }

    private fun keyOf(d: TowerDownload) = "${d.app}/${d.id}"

    private companion object {
        const val LEFT = "left_alone"
        const val MOST_LEFT = 50
    }
}

internal fun towerNeeds(
    /** Whether Jellyfin answers; null while it's being asked */
    online: Boolean?,
    tower: TowerStatus?,
    towerProblem: String?,
    setupWaiting: Boolean,
    /** null when Angler isn't on Tower */
    harbor: HarborGlance?,
    signins: List<NewSignIn>,
    left: LeftAlone,
    isTv: Boolean,
    openTool: (ServerTool) -> Unit,
    onSlow: () -> Unit,
    /** Opens the page one of Tower's lines names */
    onGo: (String) -> Unit,
    onAsk: (TowerAsk) -> Unit,
    onSignin: (NewSignIn, Boolean) -> Unit,
    onCopy: () -> Unit,
): List<NeedLine> =
    buildList {
        if (online == false) {
            add(
                NeedLine(
                    "offline",
                    "Jellyfin isn't answering",
                    Light.BAD,
                    "Nothing can play until it's back.",
                    listOf("Find out why" to onSlow),
                ),
            )
        }
        if (tower == null && towerProblem != null) add(NeedLine("helper", "Tower's helper isn't answering", Light.BAD, towerProblem))
        brokenApps(tower).forEach { app ->
            val fix =
                if (app.restartable) {
                    "Start it again" to { onAsk(TowerAsk.Restart(app)) }
                } else {
                    "See it" to
                        { openTool(ServerTool.APPS) }
                }
            add(NeedLine("app-${app.name}", "${app.nice} isn't running right", Light.BAD, app.status, listOf(fix)))
        }
        if (setupWaiting) {
            val where = { openTool(ServerTool.SETUP) }
            add(
                NeedLine(
                    key = "setup",
                    text = "Tower needs one command",
                    light = Light.WARN,
                    // (a TV has nowhere to paste it)
                    supporting =
                        if (isTv) {
                            "It takes about a minute. It's easiest from Glowfin on your phone or computer."
                        } else {
                            "Copy it, then paste it in Unraid's Terminal. It takes about a minute."
                        },
                    actions = if (isTv) listOf("Show me" to where) else listOf("Copy it" to onCopy, "Where do I paste it?" to where),
                ),
            )
        }
        tower?.drivesBad.orEmpty().forEach { d ->
            val see = "See the drives" to { openTool(ServerTool.DRIVES) }
            add(NeedLine("drive-${d.where}-${d.name}", "The drive ${d.name} has a problem", driveLight(d), d.words, listOf(see)))
        }
        val stuck = tower?.downloads.orEmpty().filter { it.stuck && it !in left }
        if (stuck.size > MANY_STUCK) {
            val see = "See them" to { openTool(ServerTool.DOWNLOADS) }
            add(NeedLine("stuck", "${stuck.size} downloads are stuck", Light.WARN, "They stopped on the way in.", listOf(see)))
        } else {
            stuck.forEach { d ->
                add(
                    NeedLine(
                        key = "stuck-${d.app}-${d.id}",
                        text = "A download is stuck: ${d.title}",
                        light = Light.WARN,
                        supporting = d.why ?: "It stopped moving.",
                        actions = listOf("Get another copy" to { onAsk(TowerAsk.Replace(d)) }, "Leave it" to { left.add(d) }),
                    ),
                )
            }
        }
        tower?.disks.orEmpty().filter { (_, used, free) -> used + free > 0 && free.toDouble() / (used + free) < NEARLY_FULL }.forEach { d ->
            val see = "Biggest movies and shows" to { openTool(ServerTool.SPACE) }
            add(NeedLine("disk-${d.first}", "Tower is nearly full", Light.WARN, "Room for ${roomWords(d.third)}.", listOf(see)))
        }
        signins.forEach { s ->
            val where =
                when (s.away) {
                    true -> "away from home"
                    false -> "at home"
                    null -> null
                }
            add(
                NeedLine(
                    key = "signin-${s.id}",
                    text = "${s.user} signed in on something new",
                    light = Light.WARN,
                    supporting = listOfNotNull(s.device, where, s.whenWords()).joinToString(", "),
                    actions = listOf("That's fine" to { onSignin(s, false) }, "Sign it out" to { onSignin(s, true) }),
                ),
            )
        }
        tower?.notes.orEmpty().forEach { n ->
            val light = if (n.bad) Light.BAD else Light.WARN
            add(NeedLine("note-${n.go}", n.title, light, n.line.ifBlank { null }, listOf("See why" to { onGo(n.go) })))
        }
        if (tower?.healthLevel == "warn" || tower?.healthLevel == "bad") {
            val see = "See how Tower is doing" to { openTool(ServerTool.HEALTH) }
            val light = if (tower?.healthLevel == "bad") Light.BAD else Light.WARN
            add(NeedLine("health", tower?.healthHeadline ?: "Tower's health needs a look", light, null, listOf(see)))
        }
        harbor?.alerts.orEmpty().forEachIndexed { i, a ->
            add(NeedLine("alert-$i", a.title, if (a.red) Light.BAD else Light.WARN, a.text.ifBlank { null }))
        }
    }.sortedBy { it.light != Light.BAD }

private const val MANY_STUCK = 3
private const val NEARLY_FULL = .05
