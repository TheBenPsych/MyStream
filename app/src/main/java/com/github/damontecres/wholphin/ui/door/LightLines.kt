package com.github.damontecres.wholphin.ui.door

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.tv.material3.Text
import coil3.asDrawable
import coil3.imageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import com.github.damontecres.wholphin.services.HighScore
import com.github.damontecres.wholphin.ui.main.PageLight
import com.github.damontecres.wholphin.ui.main.colorsOf
import com.github.damontecres.wholphin.ui.music.MusicPillViewModel
import com.github.damontecres.wholphin.ui.music.songLength
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.GlowfinTheme
import com.github.damontecres.wholphin.ui.theme.KidsLook
import com.github.damontecres.wholphin.ui.theme.TitleColors
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

/*
 * Light Trails part 3 (Ben 2026-12-26): the logo's lines at the top right of Music, Books and Games. Each one tells you
 * something: how far the song is, how far you are in the book, or who leads the game. The page behind takes the colours
 * of the cover you are on, the way Home and Movies take theirs from the picture.
 */

/**
 * The page takes the colours of the cover at [url] ([own] = a Glowfin game's own two colours) and gives them back for the
 * lines. Null until they are known; Kids keep their own look.
 */
@Composable
internal fun coverLight(
    url: String?,
    /** Game box art from Tower needs the games token */
    token: String? = null,
    own: List<Color> = emptyList(),
): TitleColors? {
    val context = LocalContext.current
    var colors by remember { mutableStateOf<TitleColors?>(null) }
    LaunchedEffect(url, own) {
        val now =
            when {
                own.isNotEmpty() -> TitleColors.of(IntArray(own.size) { own[it].toArgb() })
                url.isNullOrBlank() -> TitleColors.Glowfin
                else -> known.get(url)
            }
        if (now != null || url == null) {
            colors = now
            return@LaunchedEffect
        }
        val request =
            ImageRequest
                .Builder(context)
                .data(url)
                .apply { token?.let { httpHeaders(NetworkHeaders.Builder().set("X-Benflix-Token", it).build()) } }
                .size(SMALL_COPY)
                .allowHardware(false)
                .bitmapConfig(Bitmap.Config.ARGB_8888)
                .build()
        val found =
            withContext(WholphinDispatchers.IO) {
                try {
                    (context.imageLoader.execute(request) as? SuccessResult)?.let {
                        colorsOf(it.image.asDrawable(context.resources).toBitmap(config = Bitmap.Config.ARGB_8888))
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.d(ex, "Cover colours")
                    null
                } catch (ex: OutOfMemoryError) {
                    Timber.w(ex, "Cover colours")
                    null
                }
            }
        if (found != null) known.put(url, found)
        colors = found ?: TitleColors.Glowfin
    }
    PageLight(colors != null, colors?.ground.takeIf { !GlowfinTheme.glass && !KidsLook.on })
    return colors
}

/**
 * A song as five lines of light: bright up to where it is, dim after that, with a white mark between them. Every song
 * has its own wave. It is only drawn again when [progress] moves.
 */
@Composable
internal fun SongWave(
    song: String,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    colors: List<Color> = TitleColors.Glowfin.lines,
) {
    Spacer(
        modifier.drawWithCache {
            val turn = (abs(song.hashCode()) % 628) / 100f
            val lines = List(colors.size) { songLine(it, turn, size) }
            val line = Stroke(1.5.dp.toPx())
            val mark = 2.dp.toPx()
            onDrawBehind {
                val at = progress().coerceIn(0f, 1f) * size.width
                clipRect(left = at) {
                    lines.forEachIndexed { i, path -> drawPath(path, colors[i], alpha = STILL_TO_COME, style = line) }
                }
                clipRect(right = at) {
                    lines.forEachIndexed { i, path -> drawPath(path, colors[i], style = line) }
                }
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset((at - mark / 2f).coerceIn(0f, size.width - mark), 0f),
                    size = Size(mark, size.height),
                    cornerRadius = CornerRadius(mark / 2f),
                )
            }
        },
    )
}

/** One of the five lines: loud and quiet parts at the same places as the others, so they swing apart and meet again */
private fun songLine(
    line: Int,
    turn: Float,
    size: Size,
): Path {
    val path = Path()
    val middle = size.height / 2f
    for (i in 0..WAVE_STEPS) {
        val t = i / WAVE_STEPS.toFloat()
        val ends = sin(t * PI.toFloat()).coerceAtLeast(0f).pow(.45f)
        val loud = (.35f + .65f * abs(sin(t * 9.4f + turn))) * ends
        val swing = .72f * sin(t * 21f + turn * 2f + line * .52f) + .28f * sin(t * 47f + turn + line * .8f)
        val x = t * size.width
        val y = middle + (swing * loud * .84f + (line - 2) * .05f) * middle
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

/** Music's line: the song playing right now, how far it is and how much is left. Nothing when no music is on. */
@Composable
internal fun PlayingLine(
    colors: TitleColors?,
    viewModel: MusicPillViewModel = hiltViewModel(),
) {
    val music by viewModel.musicService.state.collectAsState()
    val audio = music.currentAudio
    if (music.queueSize == 0 || audio == null) return
    val player = viewModel.musicService.player
    val at = remember(audio) { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    val length = remember(audio) { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }
    LaunchedEffect(audio) {
        while (true) {
            at.longValue = player.currentPosition.coerceAtLeast(0L)
            length.longValue = player.duration.coerceAtLeast(0L)
            delay(ONE_SECOND_MS)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SongWave(
            song = audio.id.toString(),
            progress = { if (length.longValue > 0) at.longValue.toFloat() / length.longValue else 0f },
            modifier = Modifier.fillMaxWidth().height(40.dp),
            colors = (colors ?: TitleColors.Glowfin).lines,
        )
        SongTimes({ at.longValue }, { length.longValue })
    }
}

@Composable
private fun SongTimes(
    at: () -> Long,
    length: () -> Long,
) {
    if (length() <= 0) return
    Row(Modifier.fillMaxWidth()) {
        SmallWords(songLength(at().milliseconds), Modifier.weight(1f))
        SmallWords(songLength((length() - at()).coerceAtLeast(0L).milliseconds) + " left")
    }
}

/** Books' line: how far you are, with a knob at your page */
@Composable
internal fun ReadingLine(
    words: String,
    progress: Float,
    colors: TitleColors?,
) {
    val lines = (colors ?: TitleColors.Glowfin).lines
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallWords(words)
        Spacer(
            Modifier.fillMaxWidth().height(KNOB).drawBehind {
                val knob = size.height / 2f
                val x = knob + progress.coerceIn(0f, 1f) * (size.width - 2 * knob)
                val thick = 3.dp.toPx()
                drawLine(BenflixColors.Dim, Offset(x, knob), Offset(size.width, knob), thick)
                drawLine(Brush.horizontalGradient(listOf(lines.last(), lines.first()), endX = x), Offset(0f, knob), Offset(x, knob), thick)
                drawCircle(Color.White, knob, Offset(x, knob))
            },
        )
    }
}

/** Games' line: the best three, each as far along it as their score is of the best one */
@Composable
internal fun ScoreLine(
    scores: List<HighScore>,
    colors: TitleColors?,
) {
    // The best one is at the right end
    val best = scores.filter { it.score > 0 }.sortedBy { it.score }.takeLast(PLACES)
    if (best.isEmpty()) return
    val lines = (colors ?: TitleColors.Glowfin).lines
    val spots = remember(best) { scoreSpots(best.map { it.score }) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SmallWords("Best scores")
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val run = maxWidth - NAME_WIDTH
            Spacer(
                Modifier.fillMaxWidth().height(KNOB).drawBehind {
                    val dot = size.height / 2f
                    val half = NAME_WIDTH.toPx() / 2f
                    val end = size.width - half
                    drawLine(
                        Brush.horizontalGradient(listOf(lines.last(), lines.first()), endX = end),
                        Offset(0f, dot),
                        Offset(end, dot),
                        3.dp.toPx(),
                    )
                    spots.forEach { drawCircle(Color.White, dot, Offset(half + it * (size.width - 2 * half), dot)) }
                },
            )
            best.forEachIndexed { i, score ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.offset(x = run * spots[i], y = KNOB + 4.dp).width(NAME_WIDTH),
                ) {
                    Text(
                        text = "%,d".format(score.score),
                        color = BenflixColors.Text,
                        fontSize = BenflixType.small,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    Text(
                        text = score.name.uppercase(),
                        color = BenflixColors.Muted,
                        fontSize = BenflixType.tag,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Where scores (lowest first) stand on the line, 0 to 1: as far as they are of the best, but never on top of each other */
internal fun scoreSpots(scores: List<Int>): List<Float> {
    val top = scores.lastOrNull()?.takeIf { it > 0 } ?: return scores.map { 0f }
    val spots = scores.map { it / top.toFloat() }.toMutableList()
    for (i in spots.size - 2 downTo 0) spots[i] = spots[i].coerceAtMost(spots[i + 1] - LEAST_APART)
    return spots.map { it.coerceAtLeast(0f) }
}

@Composable
private fun SmallWords(
    words: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = words,
        color = BenflixColors.Soft,
        fontSize = BenflixType.small,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** The colours of covers seen before, so going back along a row doesn't work them out again */
private val known = LruCache<String, TitleColors>(120)

private const val SMALL_COPY = 64
private const val WAVE_STEPS = 120
private const val STILL_TO_COME = .28f
private const val ONE_SECOND_MS = 1_000L
private const val PLACES = 3
private const val LEAST_APART = .32f
private val KNOB = 12.dp
private val NAME_WIDTH = 72.dp
