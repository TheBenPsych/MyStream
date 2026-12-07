package com.github.damontecres.wholphin.ui.theme

import com.github.damontecres.wholphin.preferences.GlowfinLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Keeps every theme working when a new one is added (Ben 2026-12-07, Glass: "make sure the others still work too").
 * Each saved theme has exactly one line on the Theme page, the browser offers the same themes under the same short
 * names, and only the Glass theme turns the glass pieces on.
 */
class ThemeChoicesTest {
    @Test
    fun everyThemeHasOneLine() {
        assertEquals("Two themes share a short name", ThemeChoices.size, ThemeChoices.map { it.key }.toSet().size)
        assertEquals("Two themes share a saved pick", ThemeChoices.size, ThemeChoices.map { it.choice }.toSet().size)
        val missing =
            GlowfinLook
                .values()
                .filter { it != GlowfinLook.UNRECOGNIZED && it !in RETIRED }
                .filter { look -> ThemeChoices.none { it.choice == look } }
        assertTrue("These saved themes have no line on the Theme page: $missing", missing.isEmpty())
        GlowfinLook.values().filter { it != GlowfinLook.UNRECOGNIZED }.forEach { look ->
            assertTrue("$look has no theme to show", look.toChoice().look in ThemeChoices.map { it.look })
        }
    }

    @Test
    fun browserOffersTheSameThemes() {
        val me = listOf(File("../server/web/js/me.js"), File("server/web/js/me.js")).first { it.isFile }.readText()
        val list = Regex("""B\.THEMES = \[(.*?)];""").find(me)?.groupValues?.get(1) ?: error("B.THEMES not found in me.js")
        val web = Regex("""value: "([a-z]+)"""").findAll(list).map { it.groupValues[1] }.toList()
        assertEquals("The browser's themes (me.js B.THEMES) don't match the app's ThemeChoices", ThemeChoices.map { it.key }, web)
    }

    @Test
    fun onlyGlassHasGlassPieces() {
        ThemeChoices.forEach { theme ->
            assertEquals("${theme.title} glass pieces", theme.choice == GlowfinLook.LOOK_GLASS, theme.look.glass)
        }
        // Glass keeps every calm rule underneath (black page, no glow), so calm pages look right on it too
        assertTrue(GlassLook.calm)
        assertFalse(GlassLook.halo)
        assertEquals(CalmLook.ink, GlassLook.ink)
    }

    private companion object {
        /** Calm D2 (Ben 2026-12-02): Dark was retired, anyone on it shows as Glowfin */
        val RETIRED = setOf(GlowfinLook.LOOK_DARK)
    }
}
