package com.github.damontecres.wholphin.ui.main

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.door.titleArtUrl
import com.github.damontecres.wholphin.ui.theme.BenflixMotion
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.HomeLight
import com.github.damontecres.wholphin.ui.theme.TitleColors
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.model.api.ImageType
import timber.log.Timber
import kotlin.math.roundToInt

/** One title's picture, already cut to shape, with the lines in its colours */
private class HomeLook(
    val url: String?,
    val picture: ImageBitmap?,
    /** Null only when the TV had no memory left to draw them */
    val lines: ImageBitmap?,
    val colors: TitleColors?,
)

/**
 * Home's picture (Ben 2026-12-24): the whole picture with rounded corners like the cards below it, standing on the
 * logo's five lines, which are its bottom edge. Nothing fades and nobody in it is cut off. The lines and the page
 * behind take the picture's own colours ([TitleColors]). A dark or gray picture has none, so they come from the title's
 * cover then (Ben 2027-01-02); only a title that is black and white there too gives plain silver lines.
 *
 * The cutting and the colours are worked out once for each picture, away from the screen's own thread. What the TV then
 * draws is two finished pictures: no shapes to cut, no fades over it and no curves, also while the page slides.
 */
@Composable
internal fun BoxScope.HomePicture(
    item: () -> BaseItem?,
    /** A title to ask for goes before [item] */
    ask: () -> DiscoverItem?,
    grow: Float,
    intro: () -> Float,
    /** Movie sets: the covers of the movies in the set, the biggest first. Null for a title with a picture of its own. */
    standing: (BaseItem) -> List<BaseItem>? = { null },
) {
    val title = item()
    val asked = ask()
    val images = LocalImageUrlService.current
    val step = with(LocalDensity.current) { (1.dp * grow).toPx() }
    // An episode has its show's picture (Ben 2026-12-28), the one its own page has, so OK leaves the picture where it is
    val wide: (Int) -> String? = { tall ->
        if (asked != null) asked.backDropUrl else title?.let { images.getItemImageUrl(it, ImageType.BACKDROP, fillHeight = tall) }
    }
    val covers = if (asked == null) title?.let(standing) else null
    if (title != null && covers != null) {
        LightPicture(
            // (the covers of a set may come a moment after its name)
            title = title.id to covers.map { it.id },
            url = { null },
            place = HOME_SETS,
            grow = grow,
            intro = intro,
            records = { tall -> covers.mapNotNull { images.getItemImageUrl(it, ImageType.PRIMARY, fillHeight = tall) } },
        )
        return
    }
    LightPicture(
        // (nothing yet: the lines alone, until the first title is there)
        title = asked?.id ?: title?.id,
        url = { tall -> wide(tall) ?: if (asked != null) null else title?.let { titleArtUrl(images, it, tall) } },
        place = HOME_SIZE,
        grow = grow,
        intro = intro,
        seen = remember(title?.id, asked?.id, step) { wide(askTall(HOME_SIZE, step)) },
        plain = if (asked != null) asked.posterUrl else title?.let { images.coverForColors(it) },
    )
}

/**
 * The picture that was on the page last, with its lines: a title's page opened from Home stands there with it at once,
 * and so does Home when you come back (Ben 2026-12-28). One picture, already as small as it is shown.
 */
private class LastLook(
    val look: HomeLook,
    private val step: Float,
    private val place: LightSize,
) {
    fun fits(
        url: String,
        step: Float,
        place: LightSize,
    ) = look.url == url && this.step == step && this.place.wide == place.wide && this.place.tall == place.tall
}

@Volatile
private var lastLook: LastLook? = null

/** How many pixels tall a picture is asked for */
private fun askTall(
    place: LightSize,
    step: Float,
): Int = ((place.tall + PICTURE_MORE) * step).roundToInt()

/** How wide each record of a mix is, the biggest first, and the room between them */
private val RECORDS = listOf(190f, 144f, 100f)

/** How big a picture on the lines is and how far from the page's top it starts, in steps */
internal class LightSize(
    val wide: Float,
    val tall: Float,
    val top: Float,
    /** A cover keeps its own shape inside this place, standing on the lines */
    val ownShape: Boolean = false,
    /** How wide the covers standing beside each other are, the biggest first, and how tall for their width */
    val beside: List<Float> = RECORDS,
    val besideTall: Float = 1f,
)

/**
 * A picture the app makes by itself, standing on the lines in place of the one at the address: a book's open page. What
 * is at the address (its cover) only gives the colours.
 */
internal class DrawnPicture(
    /** A new picture for a new key */
    val key: String,
    /** The finished picture, as big as asked for; null when there is nothing to draw. Runs away from the screen's thread. */
    val draw: suspend (context: Context, wide: Int, tall: Int, step: Float, colors: TitleColors) -> Bitmap?,
)

/** The page takes the colour [ground] (null = the usual one) once it is [known], for as long as it is there */
@Composable
internal fun PageLight(
    known: Boolean,
    ground: Color?,
) {
    val me = remember { Any() }
    DisposableEffect(me) {
        HomeLight.arrive(me)
        onDispose { HomeLight.leave(me) }
    }
    LaunchedEffect(known, ground) { if (known) HomeLight.set(me, ground) }
}

/**
 * How many pixels tall Home, Movies, Shows and Anime ask for their picture on a page this wide. A title's own page asks
 * for the same one, so the picture you were just looking at is there at once instead of being fetched again.
 */
internal fun Density.homePictureTall(page: Dp): Int = askTall(HOME_SIZE, (1.dp * homeGrow(page)).toPx())

/** The picture on the lines in the page's top right corner: Home's, and the one on a title's own page */
@Composable
internal fun BoxScope.LightPicture(
    /** What the picture is of. Null = not known yet. */
    title: Any?,
    /** Where the picture is, for one so many pixels tall; null when there is none */
    url: suspend (Int) -> String?,
    place: LightSize,
    grow: Float,
    /** The request to load it with, for a picture that needs more than its address (a game's box art) */
    ask: ImageRequest? = null,
    drawn: DrawnPicture? = null,
    intro: () -> Float = { 1f },
    /** A mix: the covers of the records in it, up to three, for ones so many pixels tall. They stand in for [url]. */
    records: ((Int) -> List<String>)? = null,
    /** The picture's address, when it is known at once: if it is the one that was on the page before, it is there already */
    seen: String? = null,
    /** The title's cover: the lines and the page take its colours when the picture has none of its own */
    plain: String? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val step = with(density) { (1.dp * grow).toPx() }
    val before = remember(step) { lastLook?.takeIf { seen != null && it.fits(seen, step, place) }?.look }
    var look by remember(step) { mutableStateOf(before ?: emptyLook(step)) }
    var known by remember { mutableStateOf(before != null) }
    LaunchedEffect(title, step) {
        if (title == null) return@LaunchedEffect
        val tall = askTall(place, step)
        if (drawn != null) {
            val address = url(tall)
            val name = "${drawn.key} $address"
            if (name != look.url) look = drawnLook(context, name, address, step, place, drawn)
            known = true
            return@LaunchedEffect
        }
        val covers = records?.invoke(tall)?.take(place.beside.size)
        val from = if (covers != null) covers.joinToString("\n").ifEmpty { null } else url(tall)
        // (another episode of the same show has the same picture, so it just stays)
        val load: suspend () -> HomeLook = {
            if (covers != null) loadRecords(context, covers, step, place) else loadLook(context, from, step, place, ask, plain)
        }
        if (from == null || from != look.url) {
            coroutineScope {
                // A slow picture: the one of the title before doesn't stand beside this title's words for long. Its
                // lines and the page's colour stay until the new ones are there, so nothing flashes.
                val leave =
                    launch {
                        delay(OLD_PICTURE_MS)
                        if (look.picture != null) look = HomeLook(null, null, look.lines, look.colors)
                    }
                val next = load()
                leave.cancel()
                look = next
            }
        }
        known = true
        if (from != null && look.picture == null) {
            // A server that was slow for a moment: one more try while you are still on this title
            delay(TRY_AGAIN_MS)
            look = load()
        }
        if (look.picture != null) lastLook = LastLook(look, step, place)
    }
    val ground = look.colors?.ground.takeIf { !GlowfinTheme.glass }
    PageLight(known, ground)

    // Speed (Ben 2026-12-26): one picture fades into the next by drawing both with their own strength. A Crossfade
    // first drew each of them on a see-through layer of its own, extra work for a weak TV with every move.
    var shown by remember { mutableStateOf(look) }
    var gone by remember { mutableStateOf<HomeLook?>(null) }
    val swap = remember { Animatable(1f) }
    LaunchedEffect(look) {
        if (look === shown) return@LaunchedEffect
        gone = shown
        shown = look
        swap.snapTo(0f)
        swap.animateTo(1f, BenflixMotion.slow())
        gone = null
    }
    Spacer(
        Modifier
            .align(Alignment.TopEnd)
            .size(LINES_WIDTH.steps(grow), (place.top + place.tall + LINES_UNDER).steps(grow))
            .drawBehind {
                val much = intro()
                val part = swap.value
                gone?.let { drawLook(it, place, grow, much, 1f - part) }
                drawLook(shown, place, grow, much, part)
            },
    )
}

/** How much room a [CoverOnLines] needs under its cover and beside it */
internal val COVER_LINES_UNDER = LINES_UNDER.dp
internal val COVER_LINES_END = PICTURE_END.dp

/**
 * A cover the app draws by itself (a playlist's, a mix's) standing on the five lines, like the picture of any other
 * title. Nothing fades over it; the lines are its bottom edge.
 */
@Composable
internal fun CoverOnLines(
    colors: TitleColors?,
    /** How tall the cover is */
    size: Dp,
    modifier: Modifier = Modifier,
    /** How wide it is, for one that isn't square */
    wide: Dp = size,
    /** Less than 1 where the words need the room the lines would take */
    grow: Float = 1f,
    cover: @Composable (Modifier) -> Unit,
) {
    val step = with(LocalDensity.current) { (1.dp * grow).toPx() }
    val lines = remember(step, colors) { linesOrNone(step, colors) }
    val shape = remember(step) { AboveLines(step) }
    Box(modifier.size(LINES_WIDTH.steps(grow), size + LINES_UNDER.steps(grow))) {
        cover(
            Modifier
                .align(Alignment.TopEnd)
                .padding(end = PICTURE_END.steps(grow))
                .size(wide, size)
                .clip(shape),
        )
        Spacer(
            Modifier
                .align(Alignment.BottomEnd)
                .size(LINES_WIDTH.steps(grow), LINES_HEIGHT.steps(grow))
                .drawBehind { lines?.let { drawImage(it) } },
        )
    }
}

/** Everything of a cover that is above the first line */
private class AboveLines(
    private val step: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline =
        Outline.Generic(
            linePath(line = 0, step = step, right = size.width + PICTURE_END * step, base = size.height - BELOW_BASE * step)
                .apply {
                    lineTo(size.width + PICTURE_END * step, -step)
                    lineTo(size.width - LINES_WIDTH * step, -step)
                    close()
                }.asComposePath(),
        )
}

private fun DrawScope.drawLook(
    look: HomeLook,
    place: LightSize,
    grow: Float,
    intro: Float,
    strength: Float,
) {
    if (strength <= 0f) return
    if (look.picture != null && intro > 0f) {
        // (it was cut at just this size; a cover smaller than its place still stands on the lines)
        val wide = look.picture.width
        val tall = look.picture.height
        drawImage(
            image = look.picture,
            dstOffset =
                IntOffset(
                    size.width.roundToInt() - PICTURE_END.steps(grow).roundToPx() - wide,
                    (place.top + place.tall).steps(grow).roundToPx() - tall,
                ),
            dstSize = IntSize(wide, tall),
            alpha = strength * intro.coerceAtMost(1f),
        )
    }
    if (look.lines != null) {
        val tall = LINES_HEIGHT.steps(grow).roundToPx()
        // Right after someone was picked the lines are uncovered from left to right
        clipRect(right = size.width * intro.coerceIn(0f, 1f)) {
            drawImage(
                image = look.lines,
                dstOffset = IntOffset(0, size.height.roundToInt() - tall),
                dstSize = IntSize(size.width.roundToInt(), tall),
                alpha = strength,
            )
        }
    }
}

private fun Float.steps(grow: Float): Dp = (this * grow).dp

private suspend fun loadLook(
    context: Context,
    url: String?,
    step: Float,
    place: LightSize,
    ask: ImageRequest?,
    plain: String?,
): HomeLook =
    withContext(WholphinDispatchers.IO) {
        var wide = (place.wide * step).roundToInt()
        var tall = (place.tall * step).roundToInt()
        try {
            val request =
                (ask?.newBuilder(context) ?: ImageRequest.Builder(context).data(url))
                    .size(wide, ((place.tall + PICTURE_MORE) * step).roundToInt())
                    .allowHardware(false)
                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                    // Only the cut picture is kept, not this one as well
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .build()
            val result = if (url == null) null else context.imageLoader.execute(request)
            if (result is SuccessResult) {
                val whole = result.image.asDrawable(context.resources).toBitmap(config = Bitmap.Config.ARGB_8888)
                val colors = colorsOf(whole).let { if (it === TitleColors.Silver) coverColors(context, plain) ?: it else it }
                if (place.ownShape) {
                    val fit = minOf(wide / whole.width.toFloat(), tall / whole.height.toFloat())
                    wide = (whole.width * fit).roundToInt().coerceAtLeast(1)
                    tall = (whole.height * fit).roundToInt().coerceAtLeast(1)
                }
                HomeLook(url, cutPicture(whole, wide, tall, step).asImageBitmap(), drawLines(step, colors), colors)
            } else {
                // (the address is left out, so coming back to this title asks for its picture again)
                emptyLook(step)
            }
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.d(ex, "Home picture")
            emptyLook(step)
        } catch (ex: OutOfMemoryError) {
            // Stability (Ben 2026-12-26): a TV with no memory left shows Home without this picture instead of closing Glowfin
            Timber.w(ex, "No memory left for the Home picture")
            context.imageLoader.memoryCache?.clear()
            emptyLook(step)
        }
    }

/** The colours of the small cover at [address]; null when there is none */
private suspend fun coverColors(
    context: Context,
    address: String?,
): TitleColors? {
    val request =
        ImageRequest
            .Builder(context)
            .data(address ?: return null)
            .size(COVER_SAMPLE)
            .allowHardware(false)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .build()
    val cover = context.imageLoader.execute(request) as? SuccessResult
    return cover?.let { colorsOf(it.image.asDrawable(context.resources).toBitmap(config = Bitmap.Config.ARGB_8888)) }
}

/** Where a title's cover is, small, for its colours only. An episode has its show's. */
internal fun ImageUrlService.coverForColors(item: BaseItem): String? =
    getItemImageUrl(item, ImageType.PRIMARY, fillHeight = COVER_SAMPLE, useSeriesForPrimary = true)

/** The picture [drawn] makes, in the colours of the cover at [address]; without a cover it has the logo's own */
private suspend fun drawnLook(
    context: Context,
    name: String,
    address: String?,
    step: Float,
    place: LightSize,
    drawn: DrawnPicture,
): HomeLook =
    withContext(WholphinDispatchers.IO) {
        try {
            val colors = coverColors(context, address) ?: TitleColors.Glowfin
            val wide = (place.wide * step).roundToInt()
            val tall = (place.tall * step).roundToInt()
            val whole = drawn.draw(context, wide, tall, step, colors)
            HomeLook(name, whole?.let { cutPicture(it, wide, tall, step).asImageBitmap() }, drawLines(step, colors), colors)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.d(ex, "Drawn picture")
            emptyLook(step)
        } catch (ex: OutOfMemoryError) {
            Timber.w(ex, "No memory left for the drawn picture")
            context.imageLoader.memoryCache?.clear()
            emptyLook(step)
        }
    }

/**
 * Up to three records of a mix on the lines, the biggest at the right (Ben 2026-12-27). They are drawn into one finished
 * picture, so the TV has no more to do than for a single cover. The page takes the colours of the biggest.
 */
private suspend fun loadRecords(
    context: Context,
    urls: List<String>,
    step: Float,
    place: LightSize,
): HomeLook =
    withContext(WholphinDispatchers.IO) {
        try {
            val side = (place.beside.first() * place.besideTall * step).roundToInt()
            val covers =
                urls.mapNotNull { url ->
                    val request =
                        ImageRequest
                            .Builder(context)
                            .data(url)
                            .size(side)
                            .allowHardware(false)
                            .bitmapConfig(Bitmap.Config.ARGB_8888)
                            .memoryCachePolicy(CachePolicy.DISABLED)
                            .build()
                    (context.imageLoader.execute(request) as? SuccessResult)
                        ?.image
                        ?.asDrawable(context.resources)
                        ?.toBitmap(config = Bitmap.Config.ARGB_8888)
                }
            if (covers.isEmpty()) return@withContext emptyLook(step)
            val colors = colorsOf(covers.first())
            HomeLook(urls.joinToString("\n"), standRecords(covers, step, place).asImageBitmap(), drawLines(step, colors), colors)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.d(ex, "A mix's records")
            emptyLook(step)
        } catch (ex: OutOfMemoryError) {
            Timber.w(ex, "No memory left for a mix's records")
            context.imageLoader.memoryCache?.clear()
            emptyLook(step)
        }
    }

/** The covers side by side in one picture as wide as [place], each cut off along the first line under it */
private fun standRecords(
    covers: List<Bitmap>,
    step: Float,
    place: LightSize,
): Bitmap {
    val wide = (place.wide * step).roundToInt()
    val tall = (place.tall * step).roundToInt()
    val round = CORNER * step
    val board = createBitmap(wide, tall)
    val canvas = Canvas(board)
    val above =
        linePath(line = 0, step = step, right = wide + PICTURE_END * step, base = tall - BELOW_BASE * step).apply {
            lineTo(wide + PICTURE_END * step, -step)
            lineTo(wide - LINES_WIDTH * step, -step)
            close()
        }
    var right = wide.toFloat()
    covers.forEachIndexed { i, cover ->
        val side = (place.beside[i] * step).roundToInt()
        val high = (place.beside[i] * place.besideTall * step).roundToInt()
        val left = right - side
        val top = (tall - high).toFloat()
        val shape = Path().apply { addRoundRect(0f, 0f, side.toFloat(), high + round * 2, round, round, Path.Direction.CW) }
        shape.op(Path(above).apply { offset(-left, -top) }, Path.Op.INTERSECT)
        canvas.save()
        canvas.translate(left, top)
        canvas.drawPath(shape, fillingPaint(cover, side, high))
        canvas.restore()
        right = left - RECORD_GAP * step
    }
    board.prepareToDraw()
    return board
}

/** The colours a page takes from a picture */
internal fun colorsOf(picture: Bitmap): TitleColors {
    val few = picture.scale(SAMPLE_WIDE, SAMPLE_TALL)
    val pixels = IntArray(SAMPLE_WIDE * SAMPLE_TALL)
    few.getPixels(pixels, 0, SAMPLE_WIDE, 0, 0, SAMPLE_WIDE, SAMPLE_TALL)
    return TitleColors.of(pixels)
}

/** Nothing yet, or no picture: the lines alone */
private fun emptyLook(step: Float) = HomeLook(null, null, plainLines(step), null)

/** Draws [whole] so it fills a place this size, its middle in the middle and its top at the top */
private fun fillingPaint(
    whole: Bitmap,
    wide: Int,
    tall: Int,
): Paint {
    val fill = maxOf(wide / whole.width.toFloat(), tall / whole.height.toFloat())
    return Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader =
            BitmapShader(whole, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(
                    Matrix().apply {
                        setScale(fill, fill)
                        postTranslate((wide - whole.width * fill) / 2f, 0f)
                    },
                )
            }
    }
}

/** The picture filling its place, its top corners round and its bottom edge along the first line */
private fun cutPicture(
    whole: Bitmap,
    wide: Int,
    tall: Int,
    step: Float,
): Bitmap {
    val cut = createBitmap(wide, tall)
    val paint = fillingPaint(whole, wide, tall)
    val round = CORNER * step
    val shape =
        Path().apply {
            // (its bottom corners lie under the lines, cut away below)
            addRoundRect(0f, 0f, wide.toFloat(), tall + round * 2, round, round, Path.Direction.CW)
        }
    val above =
        linePath(line = 0, step = step, right = wide + PICTURE_END * step, base = tall - BELOW_BASE * step).apply {
            lineTo(wide + PICTURE_END * step, -step)
            lineTo(wide - LINES_WIDTH * step, -step)
            close()
        }
    shape.op(above, Path.Op.INTERSECT)
    Canvas(cut).drawPath(shape, paint)
    cut.prepareToDraw()
    return cut
}

/** The lines in the logo's own colours, or null when the TV has no memory left for them */
private fun plainLines(step: Float): ImageBitmap? = linesOrNone(step, null)

private fun linesOrNone(
    step: Float,
    colors: TitleColors?,
): ImageBitmap? =
    try {
        drawLines(step, colors)
    } catch (ex: OutOfMemoryError) {
        Timber.w(ex, "No memory left for the lines")
        null
    }

/** The five lines as one small finished picture. They come out of nothing at the left. */
private fun drawLines(
    step: Float,
    colors: TitleColors?,
): ImageBitmap {
    val wide = LINES_WIDTH * step
    val tall = LINES_HEIGHT * step
    val lines = createBitmap(wide.roundToInt(), tall.roundToInt())
    val canvas = Canvas(lines)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = LINE * step
        }
    (colors ?: TitleColors.Glowfin).lines.forEachIndexed { i, color ->
        paint.color = color.toArgb()
        canvas.drawPath(linePath(i, step, right = wide, base = (LINES_HEIGHT - LINES_UNDER - BELOW_BASE) * step), paint)
    }
    val start = wide * LINES_START
    val melt =
        Paint().apply {
            shader = LinearGradient(0f, 0f, start, 0f, 0, -0x1000000, Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
    canvas.drawRect(0f, 0f, start, tall, melt)
    lines.prepareToDraw()
    return lines.asImageBitmap()
}

/** One of the five lines, 0 the highest: a low wave to the screen's right edge. Each keeps its distance to the next. */
private fun linePath(
    line: Int,
    step: Float,
    right: Float,
    base: Float,
): Path {
    val o = line * LINE_GAP

    fun x(at: Float) = right + at * step

    fun y(
        at: Float,
        spread: Float = 1f,
    ) = base + (at + o * spread) * step
    return Path().apply {
        moveTo(x(-660f), y(10.4f, .15f))
        cubicTo(x(-598f), y(10.4f, .45f), x(-525f), y(5.2f), x(-472.5f), y(1f))
        cubicTo(x(-406f), y(-3.6f), x(-360f), y(-6.7f), x(-266f), y(-2.6f))
        cubicTo(x(-214.5f), y(0f), x(-111f), y(6.7f), x(0f), y(-5.2f))
    }
}

// Everything here is in steps: a page of 828 steps is as wide as the page (see PAGE_WIDTH)
internal const val HOME_PICTURE_WIDTH = 400f

/** Home's picture. It is clear of the clock, which ends just above it. */
internal val HOME_SIZE = LightSize(wide = HOME_PICTURE_WIDTH, tall = 220f, top = 56f)

/** The same place for a cover (a manga, an anime with no wide picture): whole, in its own shape */
internal val HOME_COVER_SIZE = LightSize(wide = HOME_PICTURE_WIDTH, tall = 220f, top = 56f, ownShape = true)

/** Movie sets: three covers, the next movie the biggest */
private val HOME_SETS =
    LightSize(wide = HOME_PICTURE_WIDTH, tall = 220f, top = 56f, beside = listOf(146f, 126f, 104f), besideTall = 1.5f)

private const val RECORD_GAP = 12f

/** The place for so many records of a mix: only as wide as they are, so the words get the rest */
internal fun recordsSize(count: Int): LightSize {
    val shown = RECORDS.take(count.coerceIn(1, RECORDS.size))
    return LightSize(wide = shown.sum() + RECORD_GAP * (shown.size - 1), tall = 220f, top = 56f)
}

/** A picture is asked for this much taller than its place, so none of it is stretched */
private const val PICTURE_MORE = 6f

/** How long after a picture that didn't come it is asked for once more */
private const val TRY_AGAIN_MS = 3_000L

/** How long the picture of the title before may stay while the next one loads */
private const val OLD_PICTURE_MS = 700L

internal const val PICTURE_END = 16f
private const val CORNER = 7f

/** The wave swings a little above and below its middle; the picture reaches its lowest point */
private const val BELOW_BASE = 8f

private const val LINES_WIDTH = 660f
private const val LINES_HEIGHT = 32f
private const val LINES_UNDER = 14f
private const val LINES_START = .2f
private const val LINE = 1.05f
private const val LINE_GAP = 2.6f

/** A cover that only gives its colours is read this small */
private const val COVER_SAMPLE = 160
private const val SAMPLE_WIDE = 48
private const val SAMPLE_TALL = 27
