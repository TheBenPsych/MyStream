package com.github.damontecres.wholphin.ui.books

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import coil3.asDrawable
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.services.BookLeaf
import com.github.damontecres.wholphin.services.BookLeafLine
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.TitleColors
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.roundToInt

/*
 * The open page of a book (Ben 2026-12-27, "Build it"): the paper of the reader with the words where you stopped, the
 * first page of a book you haven't started, an audiobook's chapters, or a manga's real page. It is drawn once, away from
 * the screen's own thread; what the TV then shows is one finished picture, like the picture of any other title.
 */

/** Draws [leaf]. Sizes are in steps, the way everything on the lines is measured ([step] = how many pixels one is). */
internal suspend fun drawOpenPage(
    context: Context,
    leaf: BookLeaf,
    wide: Int,
    tall: Int,
    step: Float,
    colors: TitleColors,
    /** Where the last line of words has to end, counted from the bottom (the lines wave over the end of the page) */
    under: Float = UNDER,
): Bitmap? {
    if (leaf.kind == "page") {
        val picture = leaf.picture?.let { mangaPage(context, it, wide) }
        if (picture != null) return picture
    }
    val page = createBitmap(wide, tall)
    val canvas = Canvas(page)
    canvas.drawColor(PAPER)
    val fold = wide * FOLD
    canvas.drawRect(
        0f,
        0f,
        fold,
        tall.toFloat(),
        Paint().apply { shader = LinearGradient(0f, 0f, fold, 0f, FOLD_SHADE, FOLD_SHADE and 0xFFFFFF, Shader.TileMode.CLAMP) },
    )
    val pen = Pen(context, canvas, step, wide, tall - under * step)
    val begun = leaf.head == STOPPED
    if (begun) pen.ribbon(colors.lines[RIBBON_LINE].toArgb())
    pen.head(leaf.head, leaf.number, begun)
    when {
        leaf.lines.isNotEmpty() -> pen.chapters(leaf.lines)
        leaf.kind == "about" && leaf.text.isBlank() -> pen.titlePage(leaf.title, leaf.read)
        else -> pen.words(leaf)
    }
    return page
}

private suspend fun mangaPage(
    context: Context,
    address: String,
    wide: Int,
): Bitmap? {
    val request =
        ImageRequest
            .Builder(context)
            .data(address)
            .size(wide, wide * 2)
            .allowHardware(false)
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .build()
    val result = context.imageLoader.execute(request) as? SuccessResult
    return result?.image?.asDrawable(context.resources)?.toBitmap(config = Bitmap.Config.ARGB_8888)
}

private class Pen(
    context: Context,
    private val canvas: Canvas,
    private val step: Float,
    private val wide: Int,
    /** Nothing is written below this */
    private val end: Float,
) {
    private val plain = font(context, R.font.glowfin_literata_regular)
    private val slanted = font(context, R.font.glowfin_literata_italic)
    private val left = LEFT * step
    private val right = wide - RIGHT * step
    private var at = FIRST_LINE * step

    private fun font(
        context: Context,
        id: Int,
    ): Typeface =
        try {
            ResourcesCompat.getFont(context, id) ?: Typeface.SERIF
        } catch (ex: Exception) {
            Timber.w(ex, "The book's own letters")
            Typeface.SERIF
        }

    private fun ink(
        size: Float,
        color: Int = INK,
        face: Typeface = plain,
    ) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = size * step
        typeface = face
        this.color = color
    }

    fun ribbon(color: Int) {
        val from = wide - (RIBBON_END + RIBBON_WIDE) * step
        val to = wide - RIBBON_END * step
        val long = RIBBON_TALL * step
        canvas.drawPath(
            Path().apply {
                moveTo(from, 0f)
                lineTo(to, 0f)
                lineTo(to, long)
                lineTo((from + to) / 2f, long - RIBBON_CUT * step)
                lineTo(from, long)
                close()
            },
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color },
        )
    }

    fun head(
        words: String,
        number: String,
        ribbon: Boolean,
    ) {
        val small = ink(SMALL, FADED_INK, slanted)
        val numberInk = ink(SMALL, FADED_INK)
        val stop = right - if (ribbon) (RIBBON_WIDE + RIBBON_END) * step - RIGHT * step / 2 else 0f
        val room = stop - left - numberInk.measureText(number) - WORDS_GAP * step
        canvas.drawText(cut(words, small, room), left, HEAD_LINE * step, small)
        canvas.drawText(number, stop - numberInk.measureText(number), HEAD_LINE * step, numberInk)
    }

    private fun cut(
        words: String,
        ink: TextPaint,
        room: Float,
    ): String = TextUtils.ellipsize(words, ink, room.coerceAtLeast(0f), TextUtils.TruncateAt.END).toString()

    private fun laid(
        words: CharSequence,
        ink: TextPaint,
        pitch: Float,
        middle: Boolean = false,
    ): StaticLayout {
        val room = (right - left).roundToInt().coerceAtLeast(1)
        val usual = ink.fontMetrics.run { descent - ascent }
        return StaticLayout.Builder
            .obtain(words, 0, words.length, ink, room)
            .setAlignment(if (middle) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(pitch * step - usual, 1f)
            .setIncludePad(false)
            .build()
    }

    /** Only whole lines: half a line of words at the bottom looks broken */
    private fun put(layout: StaticLayout) {
        val lines = (0 until layout.lineCount).count { at + layout.getLineBaseline(it) <= end }
        if (lines > 0) {
            // (letters like g and y hang under their line)
            val bottom = layout.getLineBottom(lines - 1).toFloat()
            canvas.withTranslation(left, at) {
                withClip(-left, 0f, wide.toFloat(), bottom) { layout.draw(this) }
            }
        }
        at += layout.height
    }

    fun words(leaf: BookLeaf) {
        if (leaf.title.isNotBlank()) {
            at += TITLE_ABOVE * step
            put(laid(leaf.title, ink(TITLE), TITLE_PITCH, middle = true))
            at += TITLE_UNDER * step
        }
        // (the part before your place is the end of the same paragraph, unless it ends in a new line)
        val before = leaf.read.trimEnd(' ')
        val joined = if (before.isEmpty() || before.endsWith('\n')) before else "$before "
        val whole = SpannableStringBuilder(joined + leaf.text)
        if (joined.isNotEmpty()) {
            whole.setSpan(ForegroundColorSpan(READ_INK), 0, joined.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        var from = 0
        whole.toString().split('\n').forEach { paragraph ->
            val to = from + paragraph.length
            if (from > 0 && paragraph.isNotEmpty()) {
                whole.setSpan(
                    LeadingMarginSpan.Standard((INDENT * step).roundToInt(), 0),
                    from,
                    to,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            from = to + 1
        }
        put(laid(whole, ink(BODY), PITCH))
    }

    fun chapters(lines: List<BookLeafLine>) {
        at += CHAPTERS_ABOVE * step
        val pitch = CHAPTER_PITCH * step
        lines.forEach { line ->
            val y = at + BODY * step
            if (y > end) return
            val now = line.state == "now"
            val words = ink(BODY, if (line.state == "done") READ_INK else INK).apply { isFakeBoldText = now }
            val time = ink(SMALL, if (now) INK else FADED_INK)
            canvas.drawText(line.number, left, y, words)
            val name = left + NUMBER_ROOM * step
            val timeWide = time.measureText(line.time)
            canvas.drawText(cut(line.title, words, right - name - timeWide - WORDS_GAP * step), name, y, words)
            canvas.drawText(line.time, right - timeWide, y, time)
            at += pitch
        }
    }

    /** A book without any words we can show: its name and who wrote it, like the first leaf of a real one */
    fun titlePage(
        name: String,
        by: String,
    ) {
        at += NAME_ABOVE * step
        put(laid(name, ink(NAME), NAME_PITCH, middle = true))
        at += TITLE_UNDER * step
        if (by.isNotBlank()) put(laid(by, ink(BODY, FADED_INK, slanted), PITCH, middle = true))
    }
}

/** Phones and tablets: the same page as a piece of paper of its own, on the book's page */
@Composable
internal fun PaperPage(
    leaf: BookLeaf,
    colors: TitleColors,
    tall: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Card
    if (leaf.kind == "page" && leaf.picture != null) {
        AsyncImage(
            model = leaf.picture,
            contentDescription = leaf.head,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = modifier.fillMaxWidth().height(tall).clip(shape),
        )
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth().height(tall).clip(shape)) {
        val context = LocalContext.current
        val density = LocalDensity.current
        val across = with(density) { maxWidth.roundToPx() }
        val down = with(density) { tall.roundToPx() }
        val page by produceState<Bitmap?>(null, leaf, colors, across, down) {
            value =
                withContext(WholphinDispatchers.IO) {
                    try {
                        drawOpenPage(context, leaf, across, down, density.density, colors, under = PHONE_UNDER)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.d(ex, "Open page")
                        null
                    }
                }
        }
        page?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = listOf(leaf.head, leaf.title, leaf.read + leaf.text).joinToString(". "),
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxWidth().height(tall),
            )
        }
    }
}

/** The words Tower puts at the top of a page you stopped on */
internal const val STOPPED = "Where you stopped"

// The paper is the reader's own Paper colour, and its ink
private const val PAPER = 0xFFECE7DB.toInt()
private const val INK = 0xFF26221B.toInt()
private const val READ_INK = 0xFF8F897D.toInt()
private const val FADED_INK = 0xFF6F6A60.toInt()
private const val FOLD_SHADE = 0x38000000
private const val FOLD = .09f

// All in steps
private const val LEFT = 40f
private const val RIGHT = 28f
private const val HEAD_LINE = 28f
private const val FIRST_LINE = 40f
private const val SMALL = 12.5f
private const val BODY = 16f
private const val PITCH = 24f
private const val INDENT = 20f
private const val TITLE = 21f
private const val TITLE_PITCH = 27f
private const val TITLE_ABOVE = 6f
private const val TITLE_UNDER = 10f
private const val NAME = 27f
private const val NAME_PITCH = 34f
private const val NAME_ABOVE = 26f
private const val CHAPTERS_ABOVE = 9f
private const val CHAPTER_PITCH = 29f
private const val NUMBER_ROOM = 30f
private const val WORDS_GAP = 12f
private const val UNDER = 20f
private const val PHONE_UNDER = 12f
private const val RIBBON_WIDE = 12f
private const val RIBBON_END = 24f
private const val RIBBON_TALL = 38f
private const val RIBBON_CUT = 6f
private const val RIBBON_LINE = 2
