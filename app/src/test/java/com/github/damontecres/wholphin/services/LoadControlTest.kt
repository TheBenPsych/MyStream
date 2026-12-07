package com.github.damontecres.wholphin.services

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.analytics.PlayerId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Ben 2026-12-07: every video stayed on a black loading screen in 1.0.790. The player's load control was a Kotlin
 * `LoadControl by ...` wrapper, and Kotlin doesn't pass Java's default methods on, so the calls the player makes
 * (onPrepared, shouldContinueLoading, ...) hit Media3's "not implemented" stubs and threw.
 */
@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class LoadControlTest {
    @Test
    fun playerCallsAllWork() {
        val control = QuickStartLoadControl.create()
        val id = PlayerId.UNSET
        // Each of these threw IllegalStateException with the old wrapper
        control.onPrepared(id)
        control.getBackBufferDurationUs(id)
        control.retainBackBufferFromKeyframe(id)
        control.onStopped(id)
        control.onPrepared(id)
        control.onReleased(id)
    }

    @Test
    fun noMedia3InterfaceIsWrappedWithBy() {
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val bad =
            root
                .walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filter { file ->
                    val text = file.readText()
                    DELEGATION.findAll(text).any { m ->
                        val type = m.groupValues[1].substringAfterLast('.')
                        Regex("""import androidx\.media3\.[\w.]*\b$type\b""").containsMatchIn(text) ||
                            m.groupValues[1].startsWith("androidx.media3.")
                    }
                }.map { it.path }
                .toList()
        assertTrue(
            "These files wrap a Media3 (player) interface with Kotlin's `by`. Kotlin doesn't pass Java's default " +
                "methods on that way, so the player hits 'not implemented' and videos stay black. Write every " +
                "method out, or use Media3's own classes (DefaultLoadControl, ForwardingPlayer...):\n" +
                bad.joinToString("\n"),
            bad.isEmpty(),
        )
    }

    @Test
    fun smartResumeStaysRemoved() {
        // Ben 2026-12-07: "rewinding 5 seconds" on resume is removed for good, app and browser
        val roots = listOf(File("src/main"), File("app/src/main"), File("../server/web"), File("server/web"))
        val hits =
            roots
                .filter { it.isDirectory }
                .flatMap { r -> r.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "js", "xml") }.toList() }
                .filter { f -> f.readText().let { "SmartResume" in it || "smart_resume" in it } }
                .map { it.path }
        assertFalse("Smart resume (start a few seconds early) was removed by Ben, never re-add it:\n$hits", hits.isNotEmpty())
    }

    private companion object {
        /** `class X(...) : Something by thing` (class headers only, not `val x: Y by lazy`) */
        val DELEGATION = Regex("""\bclass\s+\w+[^{]*?[:,]\s*([A-Za-z][\w.]*)\s+by\s+\w""")
    }
}
