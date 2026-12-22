package com.github.damontecres.wholphin.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.LiteMode
import com.github.damontecres.wholphin.ui.detail.title.rememberImageLight
import com.github.damontecres.wholphin.ui.detail.title.tinyCopyUrl
import com.github.damontecres.wholphin.ui.touch.rememberIsTv

/*
 * Glass theme upgrade (Ben 2026-12-12, "Glass for old TVs"): glass only looks like glass when there is colour behind
 * it, and the only costly part of real glass is blurring what's behind it on every frame. So nothing here blurs.
 *
 * - The colour behind the page is a picture 48 dots wide, stretched over the screen by the graphics chip (stretching a
 *   tiny picture is a blur, for free). It is the same tiny copy Glowfin already fetches to measure how bright the top
 *   picture is (ArtLight), so it costs no new download. It changes only when the top picture changes, in one short fade.
 * - Pages with no title (Settings, Search, Live TV, Who's watching) get one fixed deep-sea colour picture instead.
 * - Glass pieces are flat paint made once per size: a curved see-through fill, a rim that is bright along the top,
 *   fine grain inside the glass only, and a painted shadow under the big pieces.
 * TV only (phones keep today's glass bar), never in Lite mode, and Settings > Look > Glass colour can turn it off.
 */

/** Settings > Look > Glass colour (D5) */
enum class GlassColourMode { PICTURE, DEEP_SEA, OFF }

/** What sits behind the glass right now */
object GlassWash {
    /** The top picture of the title you're on, or null on pages with no title (they get the deep-sea colour) */
    var url by mutableStateOf<String?>(null)

    /** The person's pick in Settings > Look > Glass colour */
    var mode by mutableStateOf(GlassColourMode.PICTURE)
}

/**
 * Whether the colour behind the glass is drawn: the Glass theme on a TV, not Lite mode, and not turned off.
 * Pages that paint a solid background use this to leave it out so the colour shows through.
 */
@Composable
fun rememberGlassWashOn(): Boolean {
    val context = LocalContext.current
    val isTv = rememberIsTv()
    val lite = remember { LiteMode.isOn(context) }
    return isTv && !lite && GlowfinTheme.glass && GlassWash.mode != GlassColourMode.OFF
}

/**
 * Finish W2 (Ben 2026-12-15): the default look gets a quiet version of the same colour behind the top words, from
 * the picture of the title you're on. TV only, never in Lite mode, and never with the Glass theme (it has its own).
 * Glass colour set to Off turns this off too.
 */
@Composable
fun rememberCalmWashOn(): Boolean {
    val context = LocalContext.current
    val isTv = rememberIsTv()
    val lite = remember { LiteMode.isOn(context) }
    return isTv && !lite && GlowfinTheme.calm && !GlowfinTheme.glass && GlassWash.mode != GlassColourMode.OFF
}

/**
 * Finish W2: the colour itself. The same tiny copy of the picture the brightness check already fetched, stretched
 * over the top of the page (stretching a tiny picture is a blur, for free), much fainter than the Glass theme's.
 * It melts into the page's own black on the left, where the side menu is, and at the bottom, where the rows are.
 * It changes only when the top picture does, in one short fade. Nothing here is worked out while you move.
 */
@Composable
fun CalmWash(
    url: String?,
    bright: Boolean,
    modifier: Modifier = Modifier,
    /** New UI 1: how far a title on this page is opened, 0 to 1. The colour is fuller behind an opened title. */
    open: () -> Float = { 0f },
) {
    val context = LocalContext.current
    val ink = Glowfin.Ink
    val rest = if (bright) CALM_WASH_BRIGHT_ALPHA else CALM_WASH_ALPHA
    val full = if (bright) OPEN_WASH_BRIGHT_ALPHA else OPEN_WASH_ALPHA
    Box(
        modifier.drawWithCache {
            val left = Brush.horizontalGradient(0f to ink, .14f to Color.Transparent)
            val bottom = Brush.verticalGradient(.35f to Color.Transparent, .8f to ink.copy(alpha = .8f), 1f to ink)
            onDrawWithContent {
                drawContent()
                drawRect(left)
                drawRect(bottom)
            }
        },
    ) {
        Crossfade(
            targetState = url,
            animationSpec = tween(WASH_FADE_MS),
            label = "calmWash",
            modifier =
                Modifier.graphicsLayer {
                    // (only how strongly the one tiny picture is painted changes, so it costs nothing extra)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = (rest + (full - rest) * open()) / full
                },
        ) { picture ->
            if (picture != null) {
                val request =
                    remember(picture) {
                        ImageRequest
                            .Builder(context)
                            .data(tinyCopyUrl(picture))
                            .size(TINY_SIZE)
                            .allowHardware(false)
                            .bitmapConfig(android.graphics.Bitmap.Config.ARGB_8888)
                            .build()
                    }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    alpha = full,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Tells the glass which picture the page is showing (null for none). Clears it when the page goes, unless another took over. */
@Composable
fun GlassWashFrom(url: String?) {
    DisposableEffect(url) {
        GlassWash.url = url
        onDispose { if (GlassWash.url == url) GlassWash.url = null }
    }
}

/**
 * The colour behind every page on the Glass theme. Sits at the bottom of the app, under the pages, which are
 * see-through. One stretched tiny picture and one painted shade toward the bottom (so rows read). Nothing moves.
 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier) {
    if (!rememberGlassWashOn()) return
    val context = LocalContext.current
    val url = if (GlassWash.mode == GlassColourMode.PICTURE) GlassWash.url else null
    // D3: very bright pictures make a quieter colour so white words stay clear
    val light = rememberImageLight(url)
    val strength = if (light != null && light > BRIGHT_WASH) WASH_BRIGHT_ALPHA else WASH_ALPHA
    var lightWaited by remember(url) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(url) {
        kotlinx.coroutines.delay(LIGHT_WAIT_MS)
        lightWaited = true
    }
    // 12D: ArtLight fetches this same tiny picture to measure it. The colour keeps showing the last picture until that
    // copy is in (a moment at most), then fades to the new one out of the picture cache, so Tower is asked once.
    var shown by remember { mutableStateOf(url) }
    androidx.compose.runtime.LaunchedEffect(url, light, lightWaited) {
        if (url == null || light != null || lightWaited) shown = url
    }
    Box(
        modifier
            .fillMaxSize()
            .drawWithCache {
                val sink =
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        .3f to Color.Transparent,
                        .62f to Color.Black.copy(alpha = .5f),
                        1f to Color.Black.copy(alpha = .84f),
                    )
                onDrawWithContent {
                    drawContent()
                    drawRect(sink)
                }
            },
    ) {
        Crossfade(targetState = shown, animationSpec = tween(WASH_FADE_MS), label = "glassWash") { picture ->
            if (picture == null) {
                Image(
                    painter = painterResource(R.drawable.glass_deep_sea),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    alpha = DEEP_SEA_ALPHA,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // P1: the same request ArtLight makes, so it comes out of the picture cache
                val request =
                    remember(picture) {
                        ImageRequest
                            .Builder(context)
                            .data(tinyCopyUrl(picture))
                            .size(TINY_SIZE)
                            .allowHardware(false)
                            .bitmapConfig(android.graphics.Bitmap.Config.ARGB_8888)
                            .build()
                    }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    alpha = strength,
                    filterQuality = FilterQuality.Low,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** The fine grain tile, loaded once for the whole app */
object GlassGrain {
    @Volatile private var bitmap: ImageBitmap? = null

    fun brush(context: Context): ShaderBrush {
        val b =
            bitmap ?: BitmapFactory
                .decodeResource(context.resources, R.drawable.glass_grain)
                .asImageBitmap()
                .also { bitmap = it }
        return ShaderBrush(ImageShader(b, TileMode.Repeated, TileMode.Repeated))
    }
}

/**
 * A glass slab: curved see-through fill, fine grain, a rim that is bright along the top and a painted shadow
 * underneath ([shadow], for big pieces only). Everything is worked out once per size. [lens] is the brighter glass
 * that marks where you are. Grain is left out in Lite mode.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape,
    lens: Boolean = false,
    shadow: Boolean = false,
): Modifier {
    val context = LocalContext.current
    val grain = remember { if (LiteMode.isOn(context)) null else GlassGrain.brush(context) }
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val shadows =
            if (shadow) {
                SHADOW_STEPS.map { (grow, alpha) ->
                    val g = grow.dp.toPx()
                    Triple(g, alpha, shape.createOutline(Size(size.width + g * 2, size.height + g * 2), layoutDirection, this))
                }
            } else {
                emptyList()
            }
        val drop = SHADOW_DROP.toPx()
        val rim = 1.dp.toPx()
        onDrawBehind {
            shadows.forEach { (g, alpha, o) -> translate(-g, -g + drop) { drawOutline(o, Color.Black.copy(alpha = alpha)) } }
            drawGlass(outline, lens, grain, rim)
        }
    }
}

/** Paints one glass slab into [outline] (used by [glassSurface] and by pieces that draw their own shape) */
fun DrawScope.drawGlass(
    outline: Outline,
    lens: Boolean,
    grain: Brush?,
    rimWidth: Float,
) {
    drawOutline(outline, if (lens) GlassPieces.LensFillBrush else GlassPieces.FillBrush)
    if (grain != null) drawOutline(outline, grain, alpha = GRAIN_ALPHA)
    drawOutline(outline, if (lens) GlassPieces.LensRimBrush else GlassPieces.RimBrush, style = Stroke(rimWidth))
}

/**
 * G4 frosted sheet (pop-ups and side panels on the Glass theme): a dark base with the same tiny colour picture
 * stretched inside it, a soft tint, fine grain and a rim bright along the top. It looks frosted with no blur, and it
 * looks the same on every TV. Pop-ups open in their own window, so the colour is drawn inside the sheet itself.
 * Off the Glass theme (or in Lite mode) it is the plain [fallback] colour, as before.
 */
@Composable
fun Modifier.frostedSheet(
    shape: Shape,
    fallback: Color,
): Modifier {
    if (!GlowfinTheme.glass) return this.background(fallback, shape)
    val context = LocalContext.current
    val lite = remember { LiteMode.isOn(context) }
    val isTv = rememberIsTv()
    val colourOn = isTv && !lite && GlassWash.mode != GlassColourMode.OFF
    val url = if (colourOn && GlassWash.mode == GlassColourMode.PICTURE) GlassWash.url else null
    val painter =
        when {
            !colourOn -> {
                null
            }

            url != null -> {
                coil3.compose.rememberAsyncImagePainter(
                    model =
                        remember(url) {
                            ImageRequest
                                .Builder(context)
                                .data(tinyCopyUrl(url))
                                .size(TINY_SIZE)
                                .allowHardware(false)
                                .bitmapConfig(android.graphics.Bitmap.Config.ARGB_8888)
                                .build()
                        },
                    filterQuality = FilterQuality.Low,
                )
            }

            else -> {
                painterResource(R.drawable.glass_deep_sea)
            }
        }
    val grain = remember { if (lite) null else GlassGrain.brush(context) }
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clip = Path().apply { addOutline(outline) }
        val rim = 1.dp.toPx()
        onDrawBehind {
            drawOutline(outline, SHEET_BASE)
            if (painter != null) {
                clipPath(clip) { with(painter) { draw(size, alpha = SHEET_COLOUR_ALPHA) } }
            }
            drawOutline(outline, SHEET_TINT)
            if (grain != null) drawOutline(outline, grain, alpha = GRAIN_ALPHA)
            drawOutline(outline, GlassPieces.RimBrush, style = Stroke(rim))
        }
    }
}

private val SHEET_BASE = Color(0xFF111316).copy(alpha = .96f)
private val SHEET_TINT =
    Brush.verticalGradient(
        0f to Color.White.copy(alpha = .08f),
        .5f to Color.Black.copy(alpha = .16f),
        1f to Color.Black.copy(alpha = .38f),
    )
private const val SHEET_COLOUR_ALPHA = .5f

/** Each soft step of the painted shadow under a big glass piece: how far past it (dp) and how dark */
private val SHADOW_STEPS = listOf(8f to .12f, 4f to .16f)
private val SHADOW_DROP: Dp = 6.dp

private const val GRAIN_ALPHA = .55f
private const val TINY_SIZE = 48
private const val WASH_FADE_MS = BenflixMotion.SLOW_MS

/** 12D: how long the colour waits for the brightness check's copy of the picture before fetching its own */
private const val LIGHT_WAIT_MS = 1_500L
private const val WASH_ALPHA = .62f

/** Finish W2: the default look's colour is about half as strong as the Glass theme's (quieter still under bright art) */
private const val CALM_WASH_ALPHA = .34f
private const val CALM_WASH_BRIGHT_ALPHA = .22f

/** New UI 1: the same behind a title that is opened in place */
private const val OPEN_WASH_ALPHA = .52f
private const val OPEN_WASH_BRIGHT_ALPHA = .32f
private const val WASH_BRIGHT_ALPHA = .4f
private const val DEEP_SEA_ALPHA = .9f
private const val BRIGHT_WASH = .55f
