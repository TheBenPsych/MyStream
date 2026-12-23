package com.github.damontecres.wholphin.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.theme.KidsLook

/**
 * Glowfin's icons on a 24 x 24 grid. The menu icons are the calm line drawings with a filled twin for the page
 * you're on (Ben 2026-12-02, batch 3b G4, see [NavArt]). The player's buttons keep their look (Player untouched):
 * [body] shapes get a soft fill and the outline, [lines] are outline only.
 */
enum class GlowfinIcon(
    val title: String,
    val body: List<String>,
    val lines: List<String> = emptyList(),
    /** Filled all the way (the player's Play, Pause and Next), not the soft two-tone fill */
    val solid: Boolean = false,
    /** A calm menu icon: a line drawing plus a filled twin (the player's icons have none and stay as they are) */
    internal val nav: NavArt? = null,
    /** Light Trails (Ben 2026-12-23): the menu icon everywhere but Kids, which keeps its [nav] drawing */
    internal val light: LightArt? = null,
) {
    // The menu icons: Light Trails' own family ([LightIcons], Ben 2026-12-23). Kids keeps the calm drawings from
    // 2026-12-02 ([NavArt]).
    SEARCH("Search", emptyList(), nav = SEARCH_ART, light = LightIcons.Search),
    HOME("Home", emptyList(), nav = HOME_ART, light = LightIcons.Home),
    MOVIES("Movies", emptyList(), nav = MOVIES_ART, light = LightIcons.Movies),
    SHOWS("Shows", emptyList(), nav = SHOWS_ART, light = LightIcons.Shows),

    /** A cherry blossom: five round petals and a little middle */
    ANIME("Anime", emptyList(), nav = ANIME_ART, light = LightIcons.Anime),
    LIVE("Live TV", emptyList(), nav = LIVE_ART, light = LightIcons.Live),
    MUSIC("Music", emptyList(), nav = MUSIC_ART, light = LightIcons.Music),
    GAMES("Games", emptyList(), nav = GAMES_ART, light = LightIcons.Games),
    BOOKS("Books", emptyList(), nav = BOOKS_ART, light = LightIcons.Books),
    REQUESTS("Requests", emptyList(), nav = REQUESTS_ART, light = LightIcons.Requests),

    /** A chunky 8-tooth cog (Ben 2026-11-18 and 2026-12-02: a cogwheel, never a sun) */
    SETTINGS("Settings", emptyList(), nav = SETTINGS_ART, light = LightIcons.Settings),

    // The video player's buttons (P1, Ben 2026-11-18). Back and Ahead get their "10" drawn in the middle by
    // the button; every shape here is measured so its outline sits exactly in the middle of the box.
    PLAY("Play", listOf("M6.8 5.6 17.2 12 6.8 18.4z"), solid = true),
    PAUSE("Pause", listOf("M6.6 5.4h3.6v13.2H6.6z", "M13.8 5.4h3.6v13.2h-3.6z"), solid = true),
    BACK("Back", emptyList(), listOf("M12 4.4A7.6 7.6 0 1 1 4.86 9.4", "M14 2.6 12 4.4 14 6.2")),
    AHEAD("Ahead", emptyList(), listOf("M12 4.4A7.6 7.6 0 1 0 19.14 9.4", "M10 2.6 12 4.4 10 6.2")),
    NEXT("Next episode", listOf("M5.6 5.6 14.6 12 5.6 18.4z"), listOf("M18.4 5.6v12.8"), solid = true),
    PREVIOUS("Previous episode", listOf("M18.4 5.6 9.4 12 18.4 18.4z"), listOf("M5.6 5.6v12.8"), solid = true),
    SUBTITLES(
        "Subtitles",
        listOf("M5 5.5h14a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z"),
        listOf("M7 12.2h3.6", "M13 12.2h4", "M7 15.2h10"),
    ),
    AUDIO(
        "Audio",
        listOf("M5.5 4.5h13a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-6.5L7.5 20v-3.5h-2a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z"),
        listOf("M8.8 9v3", "M12 8v5", "M15.2 9v3"),
    ),
    EPISODES(
        "Episodes",
        listOf("M5 4h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z"),
        listOf("M6.5 19h11"),
    ),
    VOLUME(
        "Volume",
        listOf("M3.8 9.4h3.4l4.8-4v13.2l-4.8-4H3.8z"),
        listOf("M15.4 9.2a4 4 0 0 1 0 5.6", "M18.2 6.6a7.8 7.8 0 0 1 0 10.8"),
    ),

    // Light Trails' other places
    MINE("My watching", emptyList(), light = LightIcons.Mine),
    SERVER("Server", emptyList(), light = LightIcons.Server),
    HELP("Help", emptyList(), light = LightIcons.Help),
    UPDATE("Update", emptyList(), light = LightIcons.Update),
    SWITCH("Switch profile", emptyList(), light = LightIcons.Switch),
    PARTY("Party games", emptyList(), light = LightIcons.Party),

    /** Phone bar: the rest of the menu */
    MORE("More", emptyList(), nav = MORE_ART, light = LightIcons.More),
    ;

    private val lightLine: ImageVector? by lazy { light?.lineVector(name) }
    private val lightSolid: ImageVector? by lazy { light?.fillVector(name) }
    private val lightHoles: ImageVector? by lazy { light?.cutVector(name) }

    /** Light Trails' drawing, or null where the older one is used (Kids, and the player's buttons) */
    private val isLight: Boolean get() = light != null && (nav == null || !KidsLook.on)

    /** White, so any colour can tint it */
    val vector: ImageVector get() = lightLine?.takeIf { isLight } ?: plainVector

    /** The solid twin (the page you're on), white */
    internal val filledVector: ImageVector? get() = if (isLight) lightSolid else navFilled

    /** The holes cut out of the solid twin (the door on Home, the cross on Games...) */
    internal val cutVector: ImageVector? get() = if (isLight) lightHoles else navCut

    /** Built once (the soft fill keeps its see-through look) */
    private val plainVector: ImageVector by lazy {
        nav?.let { return@lazy it.lineVector(name) }
        val builder =
            ImageVector.Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            )
        // Each shape is moved so its outline sits exactly in the middle of the 24 x 24 box, so it looks centred
        // inside the round glow and the phone bar's pill (Ben, 2026-11-18)
        val (dx, dy) = CentreShift[this] ?: (0f to 0f)
        builder.addGroup(translationX = dx, translationY = dy)
        body.forEach { d ->
            builder.addPath(pathData = addPathNodes(d), fill = SolidColor(Color.White), fillAlpha = if (solid) 1f else FILL_ALPHA)
        }
        (body + lines).forEach { d ->
            builder.addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.White),
                strokeLineWidth = LINE_WIDTH,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        builder.clearGroup()
        builder.build()
    }

    private val navFilled: ImageVector? by lazy { nav?.fillVector(name) }
    private val navCut: ImageVector? by lazy { nav?.cutVector(name) }
}

/**
 * One calm menu icon on the 24 x 24 grid. [lines] are 1.8 wide outlines, [dots] small filled dots. The filled twin
 * is [fills] (solid shapes), [fillLines] (thicker strokes kept as lines) and [fillDots], with [cuts], [cutLines]
 * and [cutDots] cut out of it as see-through holes. [dx], [dy] move the drawing so its outline sits exactly in the
 * middle of the box, and [scale] shrinks one that is drawn bigger than the rest (the cog).
 */
internal class NavArt(
    val lines: List<String>,
    val dots: List<Pair<Float, Float>>,
    val dotRadius: Float,
    val fills: List<String>,
    val fillLines: List<Pair<String, Float>>,
    val fillDots: List<Pair<Float, Float>>,
    val cuts: List<String>,
    val cutLines: List<Pair<String, Float>>,
    val cutDots: List<Pair<Float, Float>>,
    val dx: Float,
    val dy: Float,
    val scale: Float,
) {
    private fun build(
        name: String,
        draw: ImageVector.Builder.() -> Unit,
    ): ImageVector {
        val builder =
            ImageVector.Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            )
        builder.addGroup(translationX = dx, translationY = dy, scaleX = scale, scaleY = scale, pivotX = 12f, pivotY = 12f)
        builder.draw()
        builder.clearGroup()
        return builder.build()
    }

    private fun ImageVector.Builder.stroke(
        d: String,
        width: Float,
    ) {
        addPath(
            pathData = addPathNodes(d),
            stroke = SolidColor(Color.White),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun ImageVector.Builder.fill(d: String) {
        addPath(pathData = addPathNodes(d), fill = SolidColor(Color.White))
    }

    private fun ImageVector.Builder.dot(
        x: Float,
        y: Float,
        r: Float,
    ) = fill("M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z")

    fun lineVector(name: String) =
        build(name) {
            lines.forEach { stroke(it, NAV_LINE) }
            dots.forEach { (x, y) -> dot(x, y, dotRadius) }
        }

    fun fillVector(name: String) =
        build(name + "_filled") {
            fills.forEach { d ->
                // A thin outline in the same colour rounds the corners like the line icons
                addPath(
                    pathData = addPathNodes(d),
                    fill = SolidColor(Color.White),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = .6f,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
            fillLines.forEach { (d, w) -> stroke(d, w) }
            fillDots.forEach { (x, y) -> dot(x, y, 2.1f) }
        }

    fun cutVector(name: String) =
        build(name + "_cut") {
            cuts.forEach { fill(it) }
            cutLines.forEach { (d, w) -> stroke(d, w) }
            cutDots.forEach { (x, y) -> dot(x, y, 1.25f) }
        }
}

private const val NAV_LINE = 1.8f

/** Calm menu icons that aren't on your page are this lighter grey (G4), so they still read from the couch */
val CalmIconGrey = Color(0xFFA7ABB2)

/** Search */
private val SEARCH_ART =
    NavArt(
        lines = listOf("M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z", "M15.4 15.4 20 20"),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills = emptyList(),
        fillLines = listOf("M10.5 4.6a5.9 5.9 0 1 0 0 11.8a5.9 5.9 0 1 0 0-11.8z" to 2.8f, "M15.6 15.6 20 20" to 2.8f),
        fillDots = emptyList(),
        cuts = emptyList(),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = 0.0f,
        scale = 1f,
    )

/** Home */
private val HOME_ART =
    NavArt(
        lines =
            listOf(
                "M4 10.4 12 4l8 6.4V19a1.6 1.6 0 0 1-1.6 1.6H5.6A1.6 1.6 0 0 1 4 19z",
                "M9.8 20.6v-5.2a1 1 0 0 1 1-1h2.4a1 1 0 0 1 1 1v5.2",
            ),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills = listOf("M3.2 10.4 12 3.2l8.8 7.2V19a2.2 2.2 0 0 1-2.2 2.2H5.4A2.2 2.2 0 0 1 3.2 19z"),
        fillLines = emptyList(),
        fillDots = emptyList(),
        cuts = listOf("M10 21.4v-5.6a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1v5.6z"),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = -0.3f,
        scale = 1f,
    )

/** Movies */
private val MOVIES_ART =
    NavArt(
        lines = listOf("M4 10h16v8.4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2z", "M3.6 6.6 18.8 3.4l.7 3.3L4.3 9.9z", "M8.4 5.6l2 3", "M13.4 4.5l2 3"),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills = listOf("M3.4 10.2h17.2v8.2a2.6 2.6 0 0 1-2.6 2.6H6a2.6 2.6 0 0 1-2.6-2.6z", "M3 6.5 19.2 3l.9 4.2L3.9 10.7z"),
        fillLines = emptyList(),
        fillDots = emptyList(),
        cuts = listOf("M7.6 5.6l2.6 3.8-1.6.35L6 5.95z", "M13 4.4l2.6 3.8-1.6.35-2.6-3.8z"),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.2f,
        dy = 0.1f,
        scale = 1f,
    )

/** Shows */
private val SHOWS_ART =
    NavArt(
        lines =
            listOf(
                "M5.4 7.6h13.2a2.4 2.4 0 0 1 2.4 2.4v7.6a2.4 2.4 0 0 1-2.4 2.4H5.4A2.4 2.4 0 0 1 3 17.6V10a2.4 2.4 0 0 1 2.4-2.4z",
                "M8.6 3.6 12 7.2l3.4-3.6",
            ),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills = listOf("M5.4 7h13.2a3 3 0 0 1 3 3v7.6a3 3 0 0 1-3 3H5.4a3 3 0 0 1-3-3V10a3 3 0 0 1 3-3z"),
        fillLines = listOf("M8.6 3.4 12 6.8l3.4-3.4" to 2f),
        fillDots = emptyList(),
        cuts = emptyList(),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = 0.2f,
        scale = 1f,
    )

/** Anime */
private val ANIME_ART =
    NavArt(
        lines =
            listOf(
                "M8.51 7.60A3.5 3.5 0 1 1 15.49 7.60A3.5 3.5 0 1 1 17.64 14.23A3.5 3.5 0 1 1 12.00 18.33A3.5 3.5 0 1 1 6.36 14.23A3.5 3.5 0 1 1 8.51 7.60z",
                "M10.6 12.4a1.4 1.4 0 1 0 2.8 0a1.4 1.4 0 1 0-2.8 0z",
            ),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills =
            listOf(
                "M8.10 7.80a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z",
                "M12.47 10.98a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z",
                "M10.80 16.12a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z",
                "M5.40 16.12a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z",
                "M3.73 10.98a3.9 3.9 0 1 0 7.8 0a3.9 3.9 0 1 0-7.8 0z",
            ),
        fillLines = emptyList(),
        fillDots = emptyList(),
        cuts = listOf("M10.3 12.4a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0-3.4 0z"),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = 0.07f,
        scale = 1f,
    )

/** Live TV */
private val LIVE_ART =
    NavArt(
        lines =
            listOf(
                "M12 10a2 2 0 1 0 0 4a2 2 0 1 0 0-4z",
                "M8.2 8.2a5.4 5.4 0 0 0 0 7.6",
                "M15.8 8.2a5.4 5.4 0 0 1 0 7.6",
                "M5.4 5.4a9.3 9.3 0 0 0 0 13.2",
                "M18.6 5.4a9.3 9.3 0 0 1 0 13.2",
            ),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills = listOf("M12 9.2a2.8 2.8 0 1 0 0 5.6a2.8 2.8 0 1 0 0-5.6z"),
        fillLines =
            listOf(
                "M8.2 8.2a5.4 5.4 0 0 0 0 7.6" to 2.4f,
                "M15.8 8.2a5.4 5.4 0 0 1 0 7.6" to 2.4f,
                "M5.4 5.4a9.3 9.3 0 0 0 0 13.2" to 2.4f,
                "M18.6 5.4a9.3 9.3 0 0 1 0 13.2" to 2.4f,
            ),
        fillDots = emptyList(),
        cuts = emptyList(),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = 0.0f,
        scale = 1f,
    )

/** Music */
private val MUSIC_ART =
    NavArt(
        lines =
            listOf(
                "M6.8 15a2.6 2.6 0 1 0 0 5.2a2.6 2.6 0 1 0 0-5.2z",
                "M16.6 13a2.6 2.6 0 1 0 0 5.2a2.6 2.6 0 1 0 0-5.2z",
                "M9.4 17.6V6.6l9.8-2.2v11.2",
                "M9.4 9.6l9.8-2.2",
            ),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills =
            listOf(
                "M6.8 14.4a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4z",
                "M16.6 12.4a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4z",
                "M8.6 6l11.4-2.6v4.6L8.6 10.6z",
            ),
        fillLines = listOf("M9.6 17.6V7" to 2.2f, "M19.4 15.6V5" to 2.2f),
        fillDots = emptyList(),
        cuts = emptyList(),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.3f,
        dy = -0.3f,
        scale = 1f,
    )

/** Games */
private val GAMES_ART =
    NavArt(
        lines =
            listOf(
                "M7.6 7.4h8.8a4.5 4.5 0 0 1 4.4 3.6l.9 4.7a2.4 2.4 0 0 1-4.1 2.1L15.6 16H8.4l-2 1.8a2.4 2.4 0 0 1-4.1-2.1l.9-4.7a4.5 4.5 0 0 1 4.4-3.6z",
                "M8 10.4v3.4",
                "M6.3 12.1h3.4",
            ),
        dots = listOf(15.6f to 11.1f, 17.6f to 13.1f),
        dotRadius = 1.15f,
        fills =
            listOf(
                "M7.6 6.8h8.8a5 5 0 0 1 4.9 4l.95 4.8a2.9 2.9 0 0 1-5 2.5L15.4 16.6H8.6l-1.85 1.5a2.9 2.9 0 0 1-5-2.5l.95-4.8a5 5 0 0 1 4.9-4z",
            ),
        fillLines = emptyList(),
        fillDots = emptyList(),
        cuts = emptyList(),
        cutLines = listOf("M8 10.2v3.8" to 1.9f, "M6.1 12.1h3.8" to 1.9f),
        cutDots = listOf(15.6f to 11f, 17.7f to 13.1f),
        dx = 0.0f,
        dy = -0.97f,
        scale = 1f,
    )

/** Books */
private val BOOKS_ART =
    NavArt(
        lines =
            listOf(
                "M3.4 5.4h5.4a3.2 3.2 0 0 1 3.2 3.2V20a2.2 2.2 0 0 0-2.2-2H3.4z",
                "M20.6 5.4h-5.4a3.2 3.2 0 0 0-3.2 3.2V20a2.2 2.2 0 0 1 2.2-2h6.4z",
            ),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills =
            listOf(
                "M2.8 4.8h6a3.6 3.6 0 0 1 3.2 2v14a2.6 2.6 0 0 0-2.4-1.6H2.8z",
                "M21.2 4.8h-6a3.6 3.6 0 0 0-3.2 2v14a2.6 2.6 0 0 1 2.4-1.6h6.8z",
            ),
        fillLines = emptyList(),
        fillDots = emptyList(),
        cuts = emptyList(),
        cutLines = listOf("M12 7v13.6" to 1.2f),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = -0.7f,
        scale = 1f,
    )

/** Requests */
private val REQUESTS_ART =
    NavArt(
        lines = listOf("M12 3.6a8.4 8.4 0 1 0 0 16.8a8.4 8.4 0 1 0 0-16.8z", "M12 8.4v7.2", "M8.4 12h7.2"),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills = listOf("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z"),
        fillLines = emptyList(),
        fillDots = emptyList(),
        cuts = emptyList(),
        cutLines = listOf("M12 8v8" to 2.2f, "M8 12h8" to 2.2f),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = 0.0f,
        scale = 1f,
    )

/** Settings */
private val SETTINGS_ART =
    NavArt(
        lines =
            listOf(
                "M10.3 2.5h3.4l.5 2.6 1.9.8 2.2-1.5 2.4 2.4-1.5 2.2.8 1.9 2.6.5v3.4l-2.6.5-.8 1.9 1.5 2.2-2.4 2.4-2.2-1.5-1.9.8-.5 2.6h-3.4l-.5-2.6-1.9-.8-2.2 1.5-2.4-2.4 1.5-2.2-.8-1.9-2.6-.5v-3.4l2.6-.5.8-1.9-1.5-2.2 2.4-2.4 2.2 1.5 1.9-.8z",
                "M12 9.9a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4z",
            ),
        dots = emptyList(),
        dotRadius = 1.15f,
        fills =
            listOf(
                "M10.3 2.5h3.4l.5 2.6 1.9.8 2.2-1.5 2.4 2.4-1.5 2.2.8 1.9 2.6.5v3.4l-2.6.5-.8 1.9 1.5 2.2-2.4 2.4-2.2-1.5-1.9.8-.5 2.6h-3.4l-.5-2.6-1.9-.8-2.2 1.5-2.4-2.4 1.5-2.2-.8-1.9-2.6-.5v-3.4l2.6-.5.8-1.9-1.5-2.2 2.4-2.4 2.2 1.5 1.9-.8z",
            ),
        fillLines = emptyList(),
        fillDots = emptyList(),
        cuts = listOf("M12 10.1a3 3 0 1 0 0 6a3 3 0 1 0 0-6z"),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = -1.1f,
        scale = 0.82f,
    )

/** More */
private val MORE_ART =
    NavArt(
        lines = emptyList(),
        dots = listOf(5f to 12f, 12f to 12f, 19f to 12f),
        dotRadius = 1.8f,
        fills = emptyList(),
        fillLines = emptyList(),
        fillDots = listOf(5f to 12f, 12f to 12f, 19f to 12f),
        cuts = emptyList(),
        cutLines = emptyList(),
        cutDots = emptyList(),
        dx = 0.0f,
        dy = 0.0f,
        scale = 1f,
    )

/**
 * How far each icon's drawing is off the middle of its box (measured from its outline), to move it back.
 * Lazy, so loading this file never reaches into GlowfinIcon while GlowfinIcon itself is still loading.
 */
private val CentreShift: Map<GlowfinIcon, Pair<Float, Float>> by lazy {
    mapOf(
        GlowfinIcon.BACK to (0f to .9f),
        GlowfinIcon.AHEAD to (0f to .9f),
        GlowfinIcon.AUDIO to (0f to -.25f),
        GlowfinIcon.EPISODES to (0f to .5f),
        GlowfinIcon.VOLUME to (-.09f to 0f),
    )
}

/** How far [icon] is moved down to sit in the middle, in 24ths of its size (Back and Ahead move their "10" with it) */
fun GlowfinIcon.centreShiftY(): Float = CentreShift[this]?.second ?: 0f

private const val FILL_ALPHA = .28f
private const val LINE_WIDTH = 1.8f

/**
 * Draws a [GlowfinIcon] in [color]. [filled] draws a menu icon's filled twin (the page you're on, calm G4), with
 * its holes cut right through so whatever is behind shows (a white bar, a dark square, the black page).
 */
@Composable
fun GlowfinIconImage(
    icon: GlowfinIcon,
    color: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    /** Paints the icon with this instead of [color] (the side menu's page you're on uses the logo's gradient) */
    brush: Brush? = null,
    filled: Boolean = false,
) {
    val filter = remember(color, brush) { ColorFilter.tint(if (brush != null) Color.White else color) }
    val solid = if (filled) icon.filledVector else null
    if (solid != null) {
        val fill = rememberVectorPainter(solid)
        val cut = icon.cutVector?.let { rememberVectorPainter(it) }
        Spacer(
            modifier
                .size(size)
                .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawBehind {
                    with(fill) { draw(this@drawBehind.size, colorFilter = filter) }
                    if (cut != null) {
                        drawIntoCanvas { canvas ->
                            canvas.saveLayer(Rect(Offset.Zero, this.size), Paint().apply { blendMode = BlendMode.DstOut })
                            with(cut) { draw(this@drawBehind.size) }
                            canvas.restore()
                        }
                    }
                    if (brush != null) drawRect(brush, blendMode = BlendMode.SrcIn)
                },
        )
        return
    }
    Image(
        imageVector = icon.vector,
        contentDescription = contentDescription,
        colorFilter = filter,
        modifier =
            modifier
                .size(size)
                .then(
                    if (brush != null) {
                        Modifier
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawRect(brush, blendMode = BlendMode.SrcIn)
                            }
                    } else {
                        Modifier
                    },
                ),
    )
}
