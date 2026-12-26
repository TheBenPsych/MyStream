package com.github.damontecres.wholphin.ui.games

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.games.ember.EmberJson
import com.github.damontecres.wholphin.ui.games.ember.Phase
import com.github.damontecres.wholphin.ui.games.ember.RunState
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.TitleColors
import com.github.damontecres.wholphin.ui.theme.glowFocus
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.scrollAsOneBlock
import timber.log.Timber

/** A journey on Ember Road that was started and not finished: its [day], and how much of the road is behind it (0 to 1) */
internal class EmberJourney(
    val day: Int,
    val walked: Float,
)

/** This person's journey as it was last saved on this device. Reads a file, so not on the main thread. */
internal fun savedEmberJourney(
    context: Context,
    profile: String,
): EmberJourney? =
    try {
        context
            .getSharedPreferences("benflix_ember", Context.MODE_PRIVATE)
            .getString("save_$profile", null)
            ?.let { EmberJson.decodeFromString(RunState.serializer(), it) }
            ?.takeIf { it.phase != Phase.OVER }
            ?.let { run ->
                val part = if (run.legMiles > 0) (run.miles.toFloat() / run.legMiles).coerceIn(0f, 1f) else 0f
                EmberJourney(run.day, ((run.route.size - 1).coerceAtLeast(0) + part) / run.legs.coerceAtLeast(1))
            }
    } catch (ex: Exception) {
        Timber.w(ex, "Couldn't read the saved Ember Road journey")
        null
    }

/**
 * Ember Road leads Party games as one wide card (Ben 2026-12-23: "a fun exclusive item in Party Games instead of a tab
 * that loads the details"). The road on it is lit up to where your journey is.
 */
@Composable
internal fun EmberCard(
    journey: EmberJourney?,
    isTv: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = BenflixShapes.Card
    // (room for the highlight's edge, which the rows under it have too)
    Box(Modifier.scrollAsOneBlock().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(shape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, BenflixColors.Focus), shape = shape)),
            colors = ClickableSurfaceDefaults.colors(containerColor = NIGHT, focusedContainerColor = NIGHT, pressedContainerColor = NIGHT),
            modifier = modifier.glowFocus(shape).fillMaxWidth().height(if (isTv) 156.dp else 172.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(NIGHT, DUSK, EMBER)))) {
                val withRoad = maxWidth >= 560.dp
                Image(
                    painter = painterResource(R.drawable.game_cover_ember),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().aspectRatio(GAME_COVER_RATIO),
                )
                if (withRoad) {
                    EmberRoadLine(
                        journey?.walked ?: 0f,
                        Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 132.dp)
                            .width(maxWidth * .34f)
                            .fillMaxHeight(),
                    )
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    modifier =
                        Modifier
                            .fillMaxHeight()
                            .width(if (withRoad) maxWidth * .44f else maxWidth - 124.dp)
                            .padding(start = 18.dp),
                ) {
                    Text(
                        "Only on Glowfin",
                        color = Glowfin.Aqua,
                        fontSize = BenflixType.small,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                    Text(
                        "Ember Road",
                        color = BenflixColors.Text,
                        fontSize = BenflixType.pageTitle,
                        lineHeight = BenflixType.pageTitle * 1.15f,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        "Carry a dragon egg across a wild land, one chapter at a time.",
                        color = BenflixColors.Text.copy(alpha = .86f),
                        fontSize = BenflixType.small,
                        lineHeight = BenflixType.small * 1.35f,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (journey != null) "Day ${journey.day}, your journey is waiting" else "Android phones can join in",
                        color = BenflixColors.Text,
                        fontSize = BenflixType.small,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The road from left to right: lit up to where you are, with a fire burning there */
@Composable
private fun EmberRoadLine(
    walked: Float,
    modifier: Modifier,
) {
    Spacer(
        modifier.drawWithCache {
            val middle = size.height * .56f
            val swing = size.height * .16f
            val edge = FIRE.toPx()
            val end = size.width - edge
            val road =
                Path().apply {
                    moveTo(0f, middle + swing * .5f)
                    cubicTo(end * .3f, middle + swing * 1.6f, end * .45f, middle - swing * 1.8f, end * .7f, middle - swing * .4f)
                    cubicTo(end * .82f, middle + swing * .4f, end * .92f, middle, end, middle - swing * .5f)
                }
            val measure = android.graphics.PathMeasure(road.asAndroidPath(), false)
            val at = FloatArray(2)
            measure.getPosTan(measure.length * walked.coerceIn(0f, 1f), at, null)
            val thick = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
            val lit = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
            val colors = TitleColors.Glowfin.lines
            val glow =
                Brush.radialGradient(
                    0f to Color(0xFFFFE3A3),
                    .3f to Color(0xFFFFA63D),
                    1f to Color.Transparent,
                    center = Offset(at[0], at[1]),
                    radius = edge,
                )
            onDrawBehind {
                drawPath(road, BenflixColors.Dim, style = thick)
                if (walked > 0f) {
                    clipRect(right = at[0]) {
                        drawPath(road, Brush.horizontalGradient(listOf(colors.last(), colors.first()), endX = at[0]), style = lit)
                    }
                }
                drawCircle(glow, edge, Offset(at[0], at[1]))
            }
        },
    )
}

private val NIGHT = Color(0xFF17121F)
private val DUSK = Color(0xFF3A1D2C)
private val EMBER = Color(0xFF8A3A1E)
private val FIRE = 16.dp
