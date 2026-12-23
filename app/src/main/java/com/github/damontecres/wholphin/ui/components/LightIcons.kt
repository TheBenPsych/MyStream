package com.github.damontecres.wholphin.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/*
 * Light Trails (Ben approved 2026-12-23): Glowfin's own menu icons. They draw the same things as the section pictures
 * ([SectionArt]), all in one line thickness and one colour. The thin outline is for a place you're not on, the solid
 * one for the page you're on and the place the remote is on. The browser version draws the same shapes (js/icons.js).
 */

/** One shape on the 24 x 24 grid. [width] 0 = no line around it. */
internal class IconPiece(
    val d: String,
    val width: Float,
    val filled: Boolean,
)

private fun line(
    d: String,
    width: Float = LINE,
) = IconPiece(d, width, filled = false)

private fun fill(d: String) = IconPiece(d, 0f, filled = true)

/** Filled, with the same rounded line around it as the outline icon */
private fun solid(d: String) = IconPiece(d, LINE, filled = true)

/** [outline] while resting; [solid] with [holes] cut out of it on the page you're on and under the remote */
internal class LightArt(
    private val outline: List<IconPiece>,
    private val solid: List<IconPiece>,
    private val holes: List<IconPiece>,
) {
    fun lineVector(name: String) = build(name, outline)

    fun fillVector(name: String) = build(name + "_solid", solid)

    fun cutVector(name: String) = if (holes.isEmpty()) null else build(name + "_holes", holes)

    private fun build(
        name: String,
        pieces: List<IconPiece>,
    ): ImageVector {
        val builder =
            ImageVector.Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            )
        pieces.forEach { piece ->
            builder.addPath(
                pathData = addPathNodes(piece.d),
                fill = if (piece.filled) SolidColor(Color.White) else null,
                stroke = if (piece.width > 0f) SolidColor(Color.White) else null,
                strokeLineWidth = piece.width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}

/** How thick every line is, on the 24 x 24 grid */
private const val LINE = 1.7f

/** The drawings, by place */
internal object LightIcons {
    /** Search: a looking glass */
    val Search =
        LightArt(
            outline =
                listOf(
                    line("M4.1 10.6a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0z"),
                    line("M15.4 15.4 20.5 20.5"),
                ),
            solid =
                listOf(
                    line("M10.6 4.3a6.3 6.3 0 1 0 0 12.6a6.3 6.3 0 1 0 0-12.6z", 2.9f),
                    line("M15.5 15.5 20.2 20.2", 3.1f),
                ),
            holes = emptyList(),
        )

    /** Home: a house */
    val Home =
        LightArt(
            outline =
                listOf(
                    line("M4 10.7 11 4.6a1.5 1.5 0 0 1 2 0l7 6.1v8a1.9 1.9 0 0 1-1.9 1.9H5.9A1.9 1.9 0 0 1 4 18.7z"),
                    line("M9.7 20.4v-4.7a1.1 1.1 0 0 1 1.1-1.1h2.4a1.1 1.1 0 0 1 1.1 1.1v4.7"),
                ),
            solid =
                listOf(
                    solid("M4 10.7 11 4.6a1.5 1.5 0 0 1 2 0l7 6.1v8a1.9 1.9 0 0 1-1.9 1.9H5.9A1.9 1.9 0 0 1 4 18.7z"),
                ),
            holes =
                listOf(
                    fill("M10 22v-6.4a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1V22z"),
                ),
        )

    /** Movies: a movie camera */
    val Movies =
        LightArt(
            outline =
                listOf(
                    line("M3.2 7.6a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0 -5.8 0z"),
                    line("M10.7 8.2a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0z"),
                    line("M5.2 10.5h8.6a2 2 0 0 1 2 2v5.6a2 2 0 0 1 -2 2h-8.6a2 2 0 0 1 -2 -2v-5.6a2 2 0 0 1 2 -2z"),
                    line("M15.8 14.2l3.9-2.2a.75.75 0 0 1 1.12.65v5.7a.75.75 0 0 1-1.12.65l-3.9-2.2"),
                ),
            solid =
                listOf(
                    solid("M3.2 7.6a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0 -5.8 0z"),
                    solid("M10.7 8.2a2.3 2.3 0 1 0 4.6 0a2.3 2.3 0 1 0 -4.6 0z"),
                    solid("M5.2 10.5h8.6a2 2 0 0 1 2 2v5.6a2 2 0 0 1 -2 2h-8.6a2 2 0 0 1 -2 -2v-5.6a2 2 0 0 1 2 -2z"),
                    solid("M15.8 14.2l3.9-2.2a.75.75 0 0 1 1.12.65v5.7a.75.75 0 0 1-1.12.65l-3.9-2.2z"),
                ),
            holes =
                listOf(
                    fill("M4.95 7.4a1.15 1.15 0 1 0 2.3 0a1.15 1.15 0 1 0 -2.3 0z"),
                    fill("M12.1 8a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0z"),
                    line("M16.7 11v9", 1.4f),
                ),
        )

    /** Shows: a TV set */
    val Shows =
        LightArt(
            outline =
                listOf(
                    line(
                        "M5.5 7.4h13a2.5 2.5 0 0 1 2.5 2.5v7.6a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-7.6a2.5 2.5 0 0 1 2.5 -2.5z",
                    ),
                    line("M8.3 3.3 12 7.2l3.7-3.9"),
                    fill("M16.15 11.7a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0z"),
                    fill("M16.15 15a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0z"),
                ),
            solid =
                listOf(
                    solid(
                        "M5.5 7.4h13a2.5 2.5 0 0 1 2.5 2.5v7.6a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-7.6a2.5 2.5 0 0 1 2.5 -2.5z",
                    ),
                    line("M8.3 3.3 12 7.2l3.7-3.9", 2.2f),
                ),
            holes =
                listOf(
                    fill("M16 11.7a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z"),
                    fill("M16 15.3a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z"),
                ),
        )

    /** Anime: a shrine gate */
    val Anime =
        LightArt(
            outline =
                listOf(
                    line("M2.9 4.6c3.6 1.3 14.6 1.3 18.2 0M4.9 9.9h14.2M7.3 5.6 6.7 20.4M16.7 5.6l.6 14.8"),
                ),
            solid =
                listOf(
                    line("M3.2 4.5c3.6 1.5 14 1.5 17.6 0", 3f),
                    line("M4.9 10.3h14.2", 2.4f),
                    line("M7.3 6 6.8 20M16.7 6l.5 14", 2.8f),
                ),
            holes = emptyList(),
        )

    /** Live: a dish */
    val Live =
        LightArt(
            outline =
                listOf(
                    line("M5.2 7.7 16.3 18.8A8.3 8.3 0 0 1 5.2 7.7z"),
                    line("M10.75 13.25 14.3 9.7"),
                    fill("M13.4 9.1a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0z"),
                    line("M15.2 3.9a5.6 5.6 0 0 1 4.9 4.9M7 17.4 5.9 20.7M3.4 20.7h5.4"),
                ),
            solid =
                listOf(
                    solid("M5.2 7.7 16.3 18.8A8.3 8.3 0 0 1 5.2 7.7z"),
                    line("M10.75 13.25 14.3 9.7", 2.2f),
                    fill("M12.9 9.1a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z"),
                    line("M15.2 3.9a5.6 5.6 0 0 1 4.9 4.9", 2.3f),
                    line("M7 17.2 5.9 20.4M3.6 20.5h5.2", 2.2f),
                ),
            holes = emptyList(),
        )

    /** Music: a record */
    val Music =
        LightArt(
            outline =
                listOf(
                    line("M3.2 12a8.8 8.8 0 1 0 17.6 0a8.8 8.8 0 1 0 -17.6 0z"),
                    line("M9.3 12a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0 -5.4 0z"),
                    line("M12 6.3a5.7 5.7 0 0 1 5.7 5.7"),
                ),
            solid =
                listOf(
                    solid("M3.2 12a8.8 8.8 0 1 0 17.6 0a8.8 8.8 0 1 0 -17.6 0z"),
                ),
            holes =
                listOf(
                    line("M9.4 12a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0z", 1.5f),
                    line("M12 6.2a5.8 5.8 0 0 1 5.8 5.8M12 17.8a5.8 5.8 0 0 1-5.8-5.8", 1.5f),
                ),
        )

    /** Games: a controller */
    val Games =
        LightArt(
            outline =
                listOf(
                    line(
                        "M7.7 6.2h8.6a5 5 0 0 1 4.9 4.1l.9 5.1a2.75 2.75 0 0 1-4.8 2.3l-2-2.2H8.7l-2 2.2a2.75 2.75 0 0 1-4.8-2.3l.9-5.1a5 5 0 0 1 4.9-4.1z",
                    ),
                    line("M8.2 8.9v3.6M6.4 10.7h3.6"),
                    fill("M15.85 9.5a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0z"),
                    fill("M13.85 11.9a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0z"),
                ),
            solid =
                listOf(
                    solid(
                        "M7.7 6.2h8.6a5 5 0 0 1 4.9 4.1l.9 5.1a2.75 2.75 0 0 1-4.8 2.3l-2-2.2H8.7l-2 2.2a2.75 2.75 0 0 1-4.8-2.3l.9-5.1a5 5 0 0 1 4.9-4.1z",
                    ),
                ),
            holes =
                listOf(
                    line("M8.2 8.9v3.6M6.4 10.7h3.6"),
                    fill("M15.7 9.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z"),
                    fill("M13.7 11.9a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z"),
                ),
        )

    /** Books: an open book */
    val Books =
        LightArt(
            outline =
                listOf(
                    line(
                        "M12 6.3C9.9 4.8 7 4.2 3.7 4.3a.9.9 0 0 0-.9.9v12.2a.9.9 0 0 0 .9.9c3.3-.1 6.2.5 8.3 2 2.1-1.5 5-2.1 8.3-2a.9.9 0 0 0 .9-.9V5.2a.9.9 0 0 0-.9-.9C17 4.2 14.1 4.8 12 6.3z",
                    ),
                    line("M12 6.3v14"),
                ),
            solid =
                listOf(
                    solid(
                        "M12 6.3C9.9 4.8 7 4.2 3.7 4.3a.9.9 0 0 0-.9.9v12.2a.9.9 0 0 0 .9.9c3.3-.1 6.2.5 8.3 2 2.1-1.5 5-2.1 8.3-2a.9.9 0 0 0 .9-.9V5.2a.9.9 0 0 0-.9-.9C17 4.2 14.1 4.8 12 6.3z",
                    ),
                ),
            holes =
                listOf(
                    line("M12 7v15", 1.6f),
                ),
        )

    /** Requests: a paper plane */
    val Requests =
        LightArt(
            outline =
                listOf(
                    line(
                        "M20 3.2 3.5 8.7a.75.75 0 0 0-.08 1.39l6.88 3.27a.75.75 0 0 1 .35.35l3.27 6.88a.75.75 0 0 0 1.39-.08L20.8 4a.63.63 0 0 0-.8-.8z",
                    ),
                    line("M10.6 13.4 14.8 9.2"),
                ),
            solid =
                listOf(
                    solid(
                        "M20 3.2 3.5 8.7a.75.75 0 0 0-.08 1.39l6.88 3.27a.75.75 0 0 1 .35.35l3.27 6.88a.75.75 0 0 0 1.39-.08L20.8 4a.63.63 0 0 0-.8-.8z",
                    ),
                ),
            holes =
                listOf(
                    line("M10 14 15 9", 1.6f),
                ),
        )

    /** Mine: an armchair */
    val Mine =
        LightArt(
            outline =
                listOf(
                    line("M6.5 10.5V6.9a3.1 3.1 0 0 1 3.1-3.1h4.8a3.1 3.1 0 0 1 3.1 3.1v3.6"),
                    line(
                        "M4.7 10.3a2.15 2.15 0 0 1 2.15 2.15v2.25h10.3v-2.25a2.15 2.15 0 1 1 3.05 1.96v3.09a1.7 1.7 0 0 1-1.7 1.7H5.5a1.7 1.7 0 0 1-1.7-1.7v-3.09a2.15 2.15 0 0 1 .9-4.11z",
                    ),
                    line("M6.7 19.3v1.5M17.3 19.3v1.5"),
                ),
            solid =
                listOf(
                    fill("M5.6 9V6.9a4 4 0 0 1 4-4h4.8a4 4 0 0 1 4 4V9a3.7 3.7 0 0 0-2.7 3.5v.8H8.3v-.8A3.7 3.7 0 0 0 5.6 9z"),
                    solid(
                        "M4.7 10.3a2.15 2.15 0 0 1 2.15 2.15v2.25h10.3v-2.25a2.15 2.15 0 1 1 3.05 1.96v3.09a1.7 1.7 0 0 1-1.7 1.7H5.5a1.7 1.7 0 0 1-1.7-1.7v-3.09a2.15 2.15 0 0 1 .9-4.11z",
                    ),
                    line("M6.7 19.3v1.5M17.3 19.3v1.5", 2.2f),
                ),
            holes = emptyList(),
        )

    /** Settings: three sliders */
    val Settings =
        LightArt(
            outline =
                listOf(
                    line("M6 3.7v7.8M6 17v3.3M12 3.7v2M12 11.2v9.1M18 3.7v6.5M18 15.7v4.6"),
                    line("M3.4 14.25a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0z"),
                    line("M9.4 8.45a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0z"),
                    line("M15.4 12.95a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0 -5.2 0z"),
                ),
            solid =
                listOf(
                    line("M6 3.7v16.6M12 3.7v16.6M18 3.7v16.6", 2.2f),
                    solid("M3.3 14.25a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0 -5.4 0z"),
                    solid("M9.3 8.45a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0 -5.4 0z"),
                    solid("M15.3 12.95a2.7 2.7 0 1 0 5.4 0a2.7 2.7 0 1 0 -5.4 0z"),
                ),
            holes = emptyList(),
        )

    /** Server: the Tower */
    val Server =
        LightArt(
            outline =
                listOf(
                    line(
                        "M7.4 3h9.2a2.4 2.4 0 0 1 2.4 2.4v13.2a2.4 2.4 0 0 1 -2.4 2.4h-9.2a2.4 2.4 0 0 1 -2.4 -2.4v-13.2a2.4 2.4 0 0 1 2.4 -2.4z",
                    ),
                    line("M5 9h14M5 15h14"),
                    fill("M7.65 6a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0z"),
                    fill("M7.65 12a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0z"),
                    fill("M7.65 18a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0z"),
                ),
            solid =
                listOf(
                    solid(
                        "M7.4 3h9.2a2.4 2.4 0 0 1 2.4 2.4v13.2a2.4 2.4 0 0 1 -2.4 2.4h-9.2a2.4 2.4 0 0 1 -2.4 -2.4v-13.2a2.4 2.4 0 0 1 2.4 -2.4z",
                    ),
                ),
            holes =
                listOf(
                    line("M3 9h18M3 15h18", 1.5f),
                    fill("M7.6 5.9a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z"),
                    fill("M7.6 12a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z"),
                    fill("M7.6 18.1a1.1 1.1 0 1 0 2.2 0a1.1 1.1 0 1 0 -2.2 0z"),
                ),
        )

    /** Help: a life ring */
    val Help =
        LightArt(
            outline =
                listOf(
                    line("M3.2 12a8.8 8.8 0 1 0 17.6 0a8.8 8.8 0 1 0 -17.6 0z"),
                    line("M8.3 12a3.7 3.7 0 1 0 7.4 0a3.7 3.7 0 1 0 -7.4 0z"),
                    line("M5.78 5.78 9.38 9.38M14.62 14.62l3.6 3.6M18.22 5.78l-3.6 3.6M9.38 14.62l-3.6 3.6"),
                ),
            solid =
                listOf(
                    solid("M3.2 12a8.8 8.8 0 1 0 17.6 0a8.8 8.8 0 1 0 -17.6 0z"),
                ),
            holes =
                listOf(
                    fill("M9.1 12a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0 -5.8 0z"),
                    line("M4 4 20 20M20 4 4 20", 1.6f),
                ),
        )

    /** Update: an arrow into a tray */
    val Update =
        LightArt(
            outline =
                listOf(
                    line("M12 3.6v11.2M7.5 10.5l4.5 4.5 4.5-4.5M3.7 14.7v3.5a2.2 2.2 0 0 0 2.2 2.2h12.2a2.2 2.2 0 0 0 2.2-2.2v-3.5"),
                ),
            solid =
                listOf(
                    line("M12 3.9v10.4M7.4 10.2l4.6 4.6 4.6-4.6M3.9 14.7v3.3a2.1 2.1 0 0 0 2.1 2.1h12a2.1 2.1 0 0 0 2.1-2.1v-3.3", 2.8f),
                ),
            holes = emptyList(),
        )

    /** Switch: two people */
    val Switch =
        LightArt(
            outline =
                listOf(
                    line("M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z"),
                    line("M2.7 19.9a6.3 6.3 0 0 1 12.6 0M15.5 4.7a3.5 3.5 0 0 1 0 6.6M17.7 14.3a6.3 6.3 0 0 1 3.7 5.6"),
                ),
            solid =
                listOf(
                    solid("M5.5 8a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0z"),
                    solid("M2.7 19.9a6.3 6.3 0 0 1 12.6 0z"),
                    line("M15.7 4.8a3.5 3.5 0 0 1 0 6.4M18 14.6a6.3 6.3 0 0 1 3.3 5.3", 2.3f),
                ),
            holes = emptyList(),
        )

    /** Party: a die */
    val Party =
        LightArt(
            outline =
                listOf(
                    line("M7.5 3.5h9a4 4 0 0 1 4 4v9a4 4 0 0 1 -4 4h-9a4 4 0 0 1 -4 -4v-9a4 4 0 0 1 4 -4z"),
                    fill("M7.15 8.3a1.15 1.15 0 1 0 2.3 0a1.15 1.15 0 1 0 -2.3 0z"),
                    fill("M14.55 8.3a1.15 1.15 0 1 0 2.3 0a1.15 1.15 0 1 0 -2.3 0z"),
                    fill("M10.85 12a1.15 1.15 0 1 0 2.3 0a1.15 1.15 0 1 0 -2.3 0z"),
                    fill("M7.15 15.7a1.15 1.15 0 1 0 2.3 0a1.15 1.15 0 1 0 -2.3 0z"),
                    fill("M14.55 15.7a1.15 1.15 0 1 0 2.3 0a1.15 1.15 0 1 0 -2.3 0z"),
                ),
            solid =
                listOf(
                    solid("M7.5 3.5h9a4 4 0 0 1 4 4v9a4 4 0 0 1 -4 4h-9a4 4 0 0 1 -4 -4v-9a4 4 0 0 1 4 -4z"),
                ),
            holes =
                listOf(
                    fill("M6.9 8.3a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"),
                    fill("M14.3 8.3a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"),
                    fill("M10.6 12a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"),
                    fill("M6.9 15.7a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"),
                    fill("M14.3 15.7a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0 -2.8 0z"),
                ),
        )

    /** More: four tiles */
    val More =
        LightArt(
            outline =
                listOf(
                    line(
                        "M5.6 3.7h2.7a1.9 1.9 0 0 1 1.9 1.9v2.7a1.9 1.9 0 0 1 -1.9 1.9h-2.7a1.9 1.9 0 0 1 -1.9 -1.9v-2.7a1.9 1.9 0 0 1 1.9 -1.9z",
                    ),
                    line(
                        "M15.7 3.7h2.7a1.9 1.9 0 0 1 1.9 1.9v2.7a1.9 1.9 0 0 1 -1.9 1.9h-2.7a1.9 1.9 0 0 1 -1.9 -1.9v-2.7a1.9 1.9 0 0 1 1.9 -1.9z",
                    ),
                    line(
                        "M5.6 13.8h2.7a1.9 1.9 0 0 1 1.9 1.9v2.7a1.9 1.9 0 0 1 -1.9 1.9h-2.7a1.9 1.9 0 0 1 -1.9 -1.9v-2.7a1.9 1.9 0 0 1 1.9 -1.9z",
                    ),
                    line(
                        "M15.7 13.8h2.7a1.9 1.9 0 0 1 1.9 1.9v2.7a1.9 1.9 0 0 1 -1.9 1.9h-2.7a1.9 1.9 0 0 1 -1.9 -1.9v-2.7a1.9 1.9 0 0 1 1.9 -1.9z",
                    ),
                ),
            solid =
                listOf(
                    solid(
                        "M5.6 3.7h2.7a1.9 1.9 0 0 1 1.9 1.9v2.7a1.9 1.9 0 0 1 -1.9 1.9h-2.7a1.9 1.9 0 0 1 -1.9 -1.9v-2.7a1.9 1.9 0 0 1 1.9 -1.9z",
                    ),
                    solid(
                        "M15.7 3.7h2.7a1.9 1.9 0 0 1 1.9 1.9v2.7a1.9 1.9 0 0 1 -1.9 1.9h-2.7a1.9 1.9 0 0 1 -1.9 -1.9v-2.7a1.9 1.9 0 0 1 1.9 -1.9z",
                    ),
                    solid(
                        "M5.6 13.8h2.7a1.9 1.9 0 0 1 1.9 1.9v2.7a1.9 1.9 0 0 1 -1.9 1.9h-2.7a1.9 1.9 0 0 1 -1.9 -1.9v-2.7a1.9 1.9 0 0 1 1.9 -1.9z",
                    ),
                    solid(
                        "M15.7 13.8h2.7a1.9 1.9 0 0 1 1.9 1.9v2.7a1.9 1.9 0 0 1 -1.9 1.9h-2.7a1.9 1.9 0 0 1 -1.9 -1.9v-2.7a1.9 1.9 0 0 1 1.9 -1.9z",
                    ),
                ),
            holes = emptyList(),
        )
}
