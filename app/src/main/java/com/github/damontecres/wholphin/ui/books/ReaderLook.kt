package com.github.damontecres.wholphin.ui.books

import android.content.Context
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix

/**
 * The look picked in the ebook reader's Aa (Paper, Light, Sepia, Dark, Night), remembered on this device so the
 * PDF page reader can follow it (Ben 2026-12-09): Paper = greys on warm paper, Night = dim grey on black.
 */
object ReaderLook {
    private const val PREFS = "glowfin_reader"
    private const val KEY = "look"

    fun get(context: Context): String = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "paper") ?: "paper"

    fun set(
        context: Context,
        look: String,
    ) {
        context
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, look)
            .apply()
    }

    /** The colour change for a PDF page in this look, or null to show it as it is */
    fun pdfFilter(look: String): ColorFilter? =
        when (look) {
            // Grey, then white becomes the paper colour (#EDEAE2) and black the soft charcoal (#1E1E1E)
            "paper" -> ColorFilter.colorMatrix(greyOnto(0xED, 0xEA, 0xE2, 0x1E))

            "sepia" -> ColorFilter.colorMatrix(greyOnto(0xF3, 0xE9, 0xD2, 0x3A))

            // Turned around: black page, dim grey text (kind to OLED screens at night)
            "night", "dark" -> ColorFilter.colorMatrix(night(if (look == "night") 0x8C else 0xD0))

            else -> null
        }

    private fun greyOnto(
        r: Int,
        g: Int,
        b: Int,
        ink: Int,
    ): ColorMatrix {
        // out = ink + grey * (paper - ink) / 255 for each colour
        fun row(paper: Int): FloatArray {
            val k = (paper - ink) / 255f
            return floatArrayOf(0.299f * k, 0.587f * k, 0.114f * k, 0f, ink.toFloat())
        }
        return ColorMatrix(row(r) + row(g) + row(b) + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    }

    private fun night(top: Int): ColorMatrix {
        // out = top * (1 - grey/255): white paper -> black, black text -> dim grey
        val k = -top / 255f
        val row = floatArrayOf(0.299f * k, 0.587f * k, 0.114f * k, 0f, top.toFloat())
        return ColorMatrix(row + row + row + floatArrayOf(0f, 0f, 0f, 1f, 0f))
    }
}
