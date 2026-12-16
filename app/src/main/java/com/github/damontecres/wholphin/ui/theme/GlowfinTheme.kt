package com.github.damontecres.wholphin.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.preferences.GlowfinLook

/**
 * One theme = one of these (Ben 2026-11-27, "Themes"). It holds every colour and corner the app's pieces pick
 * from, so a new theme is one more [ThemeLook] and nothing else. Screens never read it directly: they keep
 * using [Glowfin], [BenflixColors] and [BenflixShapes], which hand out whatever the theme in use says.
 * Themes restyle pieces only; they never move things around a page. Kids always wins ([KidsLook]).
 */
@Immutable
data class ThemeLook(
    /** The background everything sits on */
    val ink: Color,
    /** Menus, panels and the open side menu */
    val deep: Color,
    /** Raised things: chips, cards without a picture, sheets */
    val raise: Color,
    /** Thin lines and panel edges */
    val line: Color,
    /** The row the remote is on in a list */
    val focusRow: Color,
    /** Main words, softer words, quiet words */
    val text: Color,
    val soft: Color,
    val dim: Color,
    /** The theme's three glow colours, start to end (a flat theme uses one colour three times) */
    val glowA: Color,
    val glowB: Color,
    val glowC: Color,
    /** One colour for places that can't take the glow (filled buttons) */
    val fillMid: Color,
    /** The ring round the button the remote is on, and the soft ring round a lit card */
    val focus: Color,
    /** The highlight colour (progress lines, the Play button, ticks) with [onAccent] words on it */
    val accent: Color,
    val onAccent: Color,
    /** The outline round a lit poster or card */
    val outline: Color,
    /** A lit button fills with this, with [onFocusFill] words on it */
    val focusFill: Color,
    val onFocusFill: Color,
    /** The colour "about a place" (picked filter chips, door words) with [onArea] words on it */
    val area: Color,
    val onArea: Color,
    /** Corners: tags and chips, posters and cards, menus and panels, buttons */
    val small: RoundedCornerShape,
    val card: RoundedCornerShape,
    val panel: RoundedCornerShape,
    val button: RoundedCornerShape,
    /** The soft glow outside a lit card (off = just the outline) */
    val halo: Boolean = true,
    /** A thin frame round every card while the remote is somewhere else (none on Glowfin) */
    val frame: Color? = null,
    /** Page tabs: Glowfin's see-through pills, or plain words with a line under the open one */
    val tabs: TabStyle = TabStyle.Pill,
    /** How much the one lit card grows (1 = not at all). Never in lite mode. */
    val grow: Float = 1f,
    /** How much a lit picture cover grows (posters, wide cards, episode pictures). 0 = the same as [grow]. */
    val coverGrow: Float = 0f,
    /**
     * Jellyfin feel M3 (Ben 2026-12-16): false = a lit picture cover shows no white frame, like Jellyfin's own TV
     * app. The lift and the shadow under it are what say "you are here". Lite mode has no lift, so it always keeps
     * the frame. Buttons, tiles and list lines keep their white highlight on every look.
     */
    val coverFrame: Boolean = true,
    /** A filled circle behind the watched tick (none = Glowfin's plain white tick) */
    val tickFill: Color? = null,
    /** A dark track behind a part-watched line, so the whole bottom edge reads as one bar */
    val progressTrack: Boolean = false,
    /** Settings and menu lists: Glowfin's see-through cards with a white lit row, or one plain list with thin lines */
    val lists: ListStyle = ListStyle.Card,
    /** How the side menu marks the page you're on: a soft rounded square, or a bar down its left edge */
    val menuMark: MenuMark = MenuMark.Tile,
    /** The shade over a page's top picture: Glowfin's fade from the left, or one even dim */
    val flatBackdrop: Boolean = false,
    /** A hard coloured edge down the right and bottom of the lit card, like a drop shadow with no blur (Neon) */
    val edge: Color? = null,
    /**
     * Calm redesign (Ben 2026-12-02, batch 1): a plain shadow under the lit card instead of a glow, no logo stripes
     * under it, grey Top 10 numbers, a quiet side menu and plain words with an aqua line for time left
     */
    val calm: Boolean = false,
    /**
     * Glass (Ben 2026-12-07): Apple-style clear glass pieces on top of the calm look. Faked for the TCL: see-through
     * white fills, a thin light rim and a soft shine, never a live blur (see [GlassPieces])
     */
    val glass: Boolean = false,
)

/**
 * How a theme draws one kind of piece (Ben 2026-11-28, "level 2"): a theme may restyle pieces, never move
 * pages. Every style of a piece is the same size, so nothing below it shifts when the theme changes.
 * Tabs' Glass style (Ben 2026-12-07): clear glass pills with a brighter glass "lens" on the open tab.
 */
enum class TabStyle { Pill, Underline, Glass }

/** How much this look's lit picture cover grows: its own amount, or the same as every other card */
val ThemeLook.coverLiftBy: Float get() = if (coverGrow > 0f) coverGrow else grow

enum class ListStyle { Card, Plain }

enum class MenuMark { Tile, Bar }

/** Glowfin as it has always looked: night blue with the logo's violet > blue > aqua glow */
val BluePurpleLook =
    ThemeLook(
        ink = Color(0xFF0B0D1A),
        deep = Color(0xFF12152A),
        raise = Color(0xFF1A1E38),
        line = Color(0xFF262A45),
        focusRow = Color(0xFF222645),
        text = Color(0xFFECEEFB),
        soft = Color(0xFFC6CBE8),
        dim = Color(0xFF9AA0C3),
        glowA = Color(0xFFA55BE0),
        glowB = Color(0xFF1FA8E6),
        glowC = Color(0xFF3FE0E8),
        fillMid = Color(0xFF6C6FE8),
        focus = Color(0xFF3FE0E8),
        accent = Color(0xFF3FE0E8),
        onAccent = Color(0xFF0B0D1A),
        outline = Color.White,
        focusFill = Color.White,
        onFocusFill = Color(0xFF1B1F3A),
        area = Color(0xFF7AA7FF),
        onArea = Color(0xFF0F1521),
        small = RoundedCornerShape(6.dp),
        card = RoundedCornerShape(10.dp),
        panel = RoundedCornerShape(16.dp),
        button = RoundedCornerShape(percent = 50),
    )

/**
 * Calm Glowfin (Ben 2026-12-02, calm redesign batch 1): a pure black page, dark grey panels and buttons, white and
 * soft grey words, and aqua only for progress, the tab you're on and small dots. The thing the remote is on is
 * white (a lifted poster with a plain shadow, a white fill on buttons), and there is no glow.
 */
val CalmLook =
    ThemeLook(
        // Jellyfin feel C1 (Ben 2026-12-15): soft charcoal like Jellyfin's own app instead of pure black, plain
        // greys with no blue in them. The aqua stays (Ben: "I like the aqua more"). The player stays black.
        ink = Color(0xFF101010),
        deep = Color(0xFF1C1C1C),
        raise = Color(0xFF262626),
        line = Color(0xFF303030),
        focusRow = Color(0xFF363636),
        text = Color(0xFFF2F3F5),
        // Calm C1 (Ben 2026-12-03): grey words are never darker than about 70% white, so they read on a TCL
        soft = Color(0xFFC2C5CA),
        dim = Color(0xFFAAAEB5),
        glowA = Color(0xFF3FD8F0),
        glowB = Color(0xFF3FD8F0),
        glowC = Color(0xFF3FD8F0),
        fillMid = Color(0xFF424242),
        focus = Color.White,
        accent = Color(0xFF3FD8F0),
        onAccent = Color(0xFF000000),
        outline = Color.White,
        focusFill = Color.White,
        onFocusFill = Color(0xFF000000),
        area = Color(0xFFF2F3F5),
        onArea = Color(0xFF000000),
        // Finish F4 (Ben 2026-12-15): three corner sizes for the whole look, 4 for small bits, 8 for covers and
        // cards, 16 for panels and sheets
        small = RoundedCornerShape(4.dp),
        card = RoundedCornerShape(8.dp),
        panel = RoundedCornerShape(16.dp),
        button = RoundedCornerShape(8.dp),
        halo = false,
        tabs = TabStyle.Underline,
        // Jellyfin feel J3 (Ben 2026-12-15): the one lit card lifts a little (never in Lite mode)
        grow = 1.06f,
        // Jellyfin feel M2 + M3 (Ben 2026-12-16): a lit picture cover has no white frame and lifts as far as
        // Jellyfin's does. Ben: "As long as the animation is pronounced enough like Jellyfin, you should know where
        // you are". The bigger cover fills the room its frame used to take, so it still touches nothing beside it.
        coverGrow = 1.15f,
        coverFrame = false,
        flatBackdrop = false,
        calm = true,
    )

/**
 * Glass (Ben 2026-12-07, "make this a theme"): Apple's Liquid Glass look on top of calm Glowfin. The black page,
 * words and aqua stay calm's; the side menu floats in a glass pill, tabs and buttons are clear glass with a light
 * rim, and the lit poster gets a white rim with a shine across its corner and a small lift. All painted, no blur,
 * so it costs about what calm does on the TCL. Phones and the browser use the same pieces.
 */
val GlassLook =
    CalmLook.copy(
        card = RoundedCornerShape(12.dp),
        panel = RoundedCornerShape(22.dp),
        button = RoundedCornerShape(percent = 50),
        tabs = TabStyle.Glass,
        grow = 1.06f,
        // Glass keeps its white rim and shine on the lit cover: that rim is the look
        coverGrow = 0f,
        coverFrame = true,
        glass = true,
    )

/** The glass theme's painted pieces: one place for every see-through fill, rim and shine */
object GlassPieces {
    /** A resting glass button, tab or panel */
    val Fill = Color.White.copy(alpha = .12f)

    /** The brighter glass "lens" on the page or tab you're on */
    val Lens = Color.White.copy(alpha = .22f)

    /** The thin light rim round glass, and the brighter one round a lens */
    val Rim = Color.White.copy(alpha = .18f)
    val LensRim = Color.White.copy(alpha = .4f)

    /** The shine across the top corner of a lit poster (fades out by [SHINE_END] of the way across) */
    val Shine = Color.White.copy(alpha = .32f)
    const val SHINE_END = .42f

    /** The glass pill behind the side menu and the phone's bar */
    val Panel = Color(0xFF1C1E22).copy(alpha = .78f)

    /** The menu pill when the glass colour is behind the page (lighter, so the colour shows through) */
    val PanelOverColour = Color(0xFF1C1E22).copy(alpha = .42f)

    /*
     * Glass upgrade (Ben 2026-12-12, G2 "thicker glass"): the fill is brighter at the top and bottom than in the
     * middle so the slab looks thick, and the rim is bright along the top (lit from above) and faint at the bottom.
     * Plain gradients, made once; no blur.
     */

    /** A resting glass slab's fill */
    val FillBrush =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = .17f),
            .5f to Color.White.copy(alpha = .06f),
            1f to Color.White.copy(alpha = .10f),
        )

    /** The brighter lens's fill */
    val LensFillBrush =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = .34f),
            1f to Color.White.copy(alpha = .18f),
        )

    /** The rim round resting glass: bright along the top, faint lower down */
    val RimBrush =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = .55f),
            .35f to Color.White.copy(alpha = .16f),
            1f to Color.White.copy(alpha = .10f),
        )

    /** The rim round a lens */
    val LensRimBrush =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = .75f),
            .4f to Color.White.copy(alpha = .38f),
            1f to Color.White.copy(alpha = .28f),
        )
}

/** Sunset (Ben 2026-11-27): the same Glowfin shapes in rose > orange > gold on a warm dark background */
val SunsetLook =
    BluePurpleLook.copy(
        ink = Color(0xFF140B12),
        deep = Color(0xFF1F121B),
        raise = Color(0xFF2B1A25),
        line = Color(0xFF3B2733),
        focusRow = Color(0xFF38222F),
        text = Color(0xFFFBEFF2),
        soft = Color(0xFFE3CBD3),
        dim = Color(0xFFC7AAB6),
        glowA = Color(0xFFF0567A),
        glowB = Color(0xFFFF8A3D),
        glowC = Color(0xFFFFC24A),
        fillMid = Color(0xFFF7743F),
        focus = Color(0xFFFFC24A),
        accent = Color(0xFFFFC24A),
        onAccent = Color(0xFF140B12),
        onFocusFill = Color(0xFF2A1420),
        area = Color(0xFFFFB36B),
        onArea = Color(0xFF24120A),
    )

/**
 * Slate (Ben 2026-11-27, inspired by the ElegantFin Jellyfin theme): calm blue-grey, every card in a thin
 * frame, softer square-ish corners, one indigo colour and a plain white outline with no glow.
 */
val SlateLook =
    ThemeLook(
        ink = Color(0xFF141B29),
        deep = Color(0xFF1E2836),
        raise = Color(0xFF1F2937),
        line = Color(0xFF31373F),
        focusRow = Color(0xFF2A3545),
        text = Color(0xFFF3F4F6),
        soft = Color(0xFFD1D5DB),
        dim = Color(0xFF9CA3AF),
        glowA = Color(0xFF5D55E7),
        glowB = Color(0xFF5D55E7),
        glowC = Color(0xFF756FE2),
        fillMid = Color(0xFF5D55E7),
        focus = Color.White,
        accent = Color(0xFF756FE2),
        onAccent = Color.White,
        outline = Color.White,
        focusFill = Color.White,
        onFocusFill = Color(0xFF111827),
        area = Color(0xFF756FE2),
        onArea = Color.White,
        small = RoundedCornerShape(8.dp),
        card = RoundedCornerShape(16.dp),
        panel = RoundedCornerShape(16.dp),
        button = RoundedCornerShape(10.dp),
        halo = false,
        frame = Color(0xFF31373F),
        grow = 1.05f,
    )

/** Classic (Ben 2026-11-27): the plain stock-Jellyfin look. Near-black, square corners, one blue. */
val ClassicLook =
    ThemeLook(
        ink = Color(0xFF101010),
        deep = Color(0xFF1C1C1C),
        raise = Color(0xFF202020),
        line = Color(0xFF2E2E2E),
        focusRow = Color(0xFF2A2A2A),
        text = Color(0xFFF2F2F2),
        soft = Color(0xFFD0D0D0),
        dim = Color(0xFFA0A0A0),
        glowA = Color(0xFF00A4DC),
        glowB = Color(0xFF00A4DC),
        glowC = Color(0xFF00A4DC),
        fillMid = Color(0xFF00A4DC),
        focus = Color.White,
        accent = Color(0xFF00A4DC),
        onAccent = Color.White,
        outline = Color(0xFF00A4DC),
        focusFill = Color(0xFF00A4DC),
        onFocusFill = Color.White,
        area = Color(0xFF00A4DC),
        onArea = Color.White,
        small = RoundedCornerShape(3.dp),
        card = RoundedCornerShape(3.dp),
        panel = RoundedCornerShape(4.dp),
        button = RoundedCornerShape(4.dp),
        halo = false,
        tabs = TabStyle.Underline,
        grow = 1.05f,
        tickFill = Color(0xFF00A4DC),
        progressTrack = true,
        lists = ListStyle.Plain,
        menuMark = MenuMark.Bar,
        flatBackdrop = true,
    )

/** Ocean (Ben 2026-11-28): the same Glowfin shapes in teal > sea green > lime on a deep sea dark */
val OceanLook =
    BluePurpleLook.copy(
        ink = Color(0xFF07141A),
        deep = Color(0xFF0D1F27),
        raise = Color(0xFF142C36),
        line = Color(0xFF21404B),
        focusRow = Color(0xFF1B3A45),
        text = Color(0xFFEAFBF8),
        soft = Color(0xFFC5E0DC),
        dim = Color(0xFF9FC3C2),
        glowA = Color(0xFF0FA3B1),
        glowB = Color(0xFF22D3A6),
        glowC = Color(0xFFB5F36B),
        fillMid = Color(0xFF1BBFA0),
        focus = Color(0xFF22D3A6),
        accent = Color(0xFF22D3A6),
        onAccent = Color(0xFF07141A),
        onFocusFill = Color(0xFF0B2630),
        area = Color(0xFF6FE3C4),
        onArea = Color(0xFF06231D),
    )

/** Berry (Ben 2026-11-28): the same Glowfin shapes in purple > hot pink > soft pink on a plum dark */
val BerryLook =
    BluePurpleLook.copy(
        ink = Color(0xFF150A17),
        deep = Color(0xFF201023),
        raise = Color(0xFF2D1831),
        line = Color(0xFF40243F),
        focusRow = Color(0xFF3A2040),
        text = Color(0xFFFCEFF8),
        soft = Color(0xFFE6CDE0),
        dim = Color(0xFFCBA8C6),
        glowA = Color(0xFFB63BE0),
        glowB = Color(0xFFFF4FA3),
        glowC = Color(0xFFFF9EC4),
        fillMid = Color(0xFFE046B8),
        focus = Color(0xFFFF6FB5),
        accent = Color(0xFFFF6FB5),
        onAccent = Color(0xFF150A17),
        onFocusFill = Color(0xFF2A1230),
        area = Color(0xFFFF9EC4),
        onArea = Color(0xFF2A0D1F),
    )

/** Marquee (Ben 2026-11-28): an old cinema. Warm black, one gold, sharp corners, no glow. */
val MarqueeLook =
    ThemeLook(
        ink = Color(0xFF0C0A08),
        deep = Color(0xFF15110C),
        raise = Color(0xFF1E1810),
        line = Color(0xFF3A2E1B),
        focusRow = Color(0xFF2A2114),
        text = Color(0xFFF6EEDD),
        soft = Color(0xFFDCCFB3),
        dim = Color(0xFFB9A988),
        glowA = Color(0xFFE8B04A),
        glowB = Color(0xFFE8B04A),
        glowC = Color(0xFFE8B04A),
        fillMid = Color(0xFFC8923A),
        focus = Color(0xFFE8B04A),
        accent = Color(0xFFE8B04A),
        onAccent = Color(0xFF17110A),
        outline = Color(0xFFE8B04A),
        focusFill = Color(0xFFE8B04A),
        onFocusFill = Color(0xFF17110A),
        area = Color(0xFFE8B04A),
        onArea = Color(0xFF17110A),
        small = RoundedCornerShape(2.dp),
        card = RoundedCornerShape(2.dp),
        panel = RoundedCornerShape(3.dp),
        button = RoundedCornerShape(2.dp),
        halo = false,
        tabs = TabStyle.Underline,
        tickFill = Color(0xFFE8B04A),
        progressTrack = true,
        lists = ListStyle.Plain,
        menuMark = MenuMark.Bar,
    )

/** Neon (Ben 2026-11-28): arcade night. Near-black violet, a cyan highlight with pink for places, framed cards, no glow. */
val NeonLook =
    ThemeLook(
        ink = Color(0xFF0A0714),
        deep = Color(0xFF110C20),
        raise = Color(0xFF17112B),
        line = Color(0xFF2C2350),
        focusRow = Color(0xFF221A40),
        text = Color(0xFFF1EEFF),
        soft = Color(0xFFCFC8EE),
        dim = Color(0xFFA49CCB),
        glowA = Color(0xFF00E5FF),
        glowB = Color(0xFF00E5FF),
        glowC = Color(0xFFFF3DCB),
        fillMid = Color(0xFF00B8D4),
        focus = Color(0xFF00E5FF),
        accent = Color(0xFF00E5FF),
        onAccent = Color(0xFF0A0714),
        outline = Color(0xFF00E5FF),
        focusFill = Color(0xFF00E5FF),
        onFocusFill = Color(0xFF0A0714),
        area = Color(0xFFFF3DCB),
        onArea = Color(0xFF0A0714),
        small = RoundedCornerShape(4.dp),
        card = RoundedCornerShape(4.dp),
        panel = RoundedCornerShape(6.dp),
        button = RoundedCornerShape(4.dp),
        halo = false,
        frame = Color(0xFF2C2350),
        tickFill = Color(0xFF00E5FF),
        edge = Color(0xFFFF3DCB),
    )

/**
 * One line of the Theme page: the saved [choice], the short [key] the browser version shares, the [title]
 * and [line] people read, and the [look] itself. A new theme is one more line here.
 */
class ThemeChoice(
    val choice: GlowfinLook,
    val key: String,
    val title: String,
    val line: String,
    val look: ThemeLook,
)

val ThemeChoices =
    listOf(
        // Calm redesign (Ben 2026-12-02): the calm look is Glowfin's own now; the earlier night blue stays as a choice
        ThemeChoice(GlowfinLook.LOOK_BLUE_PURPLE, "glowfin", "Glowfin", "Calm black with one aqua", CalmLook),
        ThemeChoice(
            GlowfinLook.LOOK_NIGHT_BLUE,
            "nightblue",
            "Night blue",
            "The earlier Glowfin: night blue with a violet-aqua glow",
            BluePurpleLook,
        ),
        ThemeChoice(GlowfinLook.LOOK_SUNSET, "sunset", "Sunset", "Rose, orange and gold on a warm dark", SunsetLook),
        ThemeChoice(GlowfinLook.LOOK_OCEAN, "ocean", "Ocean", "Teal, sea green and lime on a deep sea dark", OceanLook),
        ThemeChoice(GlowfinLook.LOOK_BERRY, "berry", "Berry", "Purple and pink on a plum dark", BerryLook),
        // Calm D2 (Ben 2026-12-02): Dark is retired (calm Glowfin is black now); anyone on Dark shows as Glowfin
        ThemeChoice(GlowfinLook.LOOK_SLATE, "slate", "Slate", "Calm blue-grey with framed cards and indigo", SlateLook),
        ThemeChoice(GlowfinLook.LOOK_CLASSIC, "classic", "Classic", "Plain and square, like stock Jellyfin", ClassicLook),
        ThemeChoice(GlowfinLook.LOOK_MARQUEE, "marquee", "Marquee", "Old cinema: warm black, gold and sharp corners", MarqueeLook),
        ThemeChoice(GlowfinLook.LOOK_NEON, "neon", "Neon", "Arcade night: cyan and pink with framed cards", NeonLook),
        ThemeChoice(GlowfinLook.LOOK_GLASS, "glass", "Glass", "Apple-style clear glass over calm black", GlassLook),
    )

/** The theme for a saved pick (anything this version doesn't know shows as Glowfin) */
fun GlowfinLook.toChoice(): ThemeChoice = ThemeChoices.firstOrNull { it.choice == this } ?: ThemeChoices.first()

/** The theme in use. Changing [look] redraws everything that reads a colour or corner. */
object GlowfinTheme {
    var look by mutableStateOf(CalmLook)

    /** The theme whose piece styles apply: Kids always keeps Glowfin's own pieces */
    val pieces: ThemeLook get() = if (KidsLook.on) BluePurpleLook else look

    /** The calm look is in use (never on Kids, which keeps its own look until its own batch) */
    val calm: Boolean get() = pieces.calm

    /** The glass theme is in use (never on Kids) */
    val glass: Boolean get() = pieces.glass
}
