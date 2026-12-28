package com.github.damontecres.wholphin.ui.games.oneremote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.games.table.TableButton
import com.github.damontecres.wholphin.ui.games.table.TableGame
import com.github.damontecres.wholphin.ui.games.table.TableTitle
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.Surface

internal val Building.title: String
    get() =
        when (this) {
            Building.APARTMENTS -> "The apartments"
            Building.HOSPITAL -> "The hospital"
            Building.HOTEL -> "The hotel"
            Building.SCHOOL -> "The school"
            Building.SHIP -> "The ship"
        }

/** Who stands in the hallway on the picture */
private val Building.face: Tenant get() = staff.firstOrNull() ?: Tenant.SUPER

internal const val ENDLESS = "Never-ending"
internal const val TODAY = "Today's ride"
private const val LOBBY = "The wall in the lobby"

/** Going down, before the ride: five buildings next to each other, or two by two on a phone held upright, and the rest */
@Composable
internal fun PickRide(
    scores: RideScores,
    /** False when today's floors couldn't be read */
    today: Boolean,
    onPick: (Building) -> Unit,
    onEndless: () -> Unit,
    onToday: () -> Unit,
    onWall: () -> Unit,
    onLeave: () -> Unit,
) {
    BackHandler { onLeave() }
    // Where the last ride was is where the remote starts
    val last = remember { scores.last }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(pagePadding(wide)),
        ) {
            Text(
                TableGame.GOING_DOWN.title,
                fontSize = BenflixType.lead,
                fontWeight = FontWeight.SemiBold,
                color = BenflixColors.Games,
            )
            TableTitle("Which building?")
            Building.entries.chunked(if (wide) Building.entries.size else 2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { building ->
                        BuildingTile(
                            building,
                            remember { scores.best(RideKind.WHOLE, building) },
                            wide,
                            { onPick(building) },
                            Modifier.weight(1f).then(if (building == last) Modifier.focusRequester(first) else Modifier),
                        )
                    }
                    if (!wide && row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            val endless = remember { scores.best(RideKind.ENDLESS) }
            val best = remember { scores.best(RideKind.TODAY) }
            val more =
                listOfNotNull(
                    Triple(ENDLESS, if (endless > 0) "Your best: $endless" else "Every building, faster and faster", onEndless),
                    Triple(TODAY, if (best > 0) "Your best today: $best" else "The same floors for everybody", onToday).takeIf { today },
                    Triple(LOBBY, "${remember { scores.wall.count { it in WallCells } }} of ${WallCells.size} found", onWall),
                )
            more.chunked(if (wide) more.size else 1).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { (label, sub, go) -> TableButton(label, go, Modifier.weight(1f), sub = sub, wide = true) }
                }
            }
        }
    }
}

@Composable
private fun BuildingTile(
    building: Building,
    best: Int,
    wide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val hall by produceState<ImageBitmap?>(null) { value = loadRidePicture(context, building.halls.first().picture, 2) }
    val person by produceState<ImageBitmap?>(null) { value = loadRidePicture(context, picture(building.face, Look.HUMAN), 2) }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(BenflixShapes.Card),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = BenflixColors.FocusFill,
                pressedContainerColor = BenflixColors.FocusFill,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier.onFocusChanged { focused = it.isFocused },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(6.dp)) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(if (wide) .74f else .9f).clip(BenflixShapes.Card)) {
                val s = size.height / HIGH
                withTransform({
                    scale(s, s, Offset.Zero)
                    translate(size.width / s / 2 - WIDE / 2, 0f)
                }) {
                    put(hall, HALL_LEFT, 0f, HALL_WIDTH, HIGH)
                    withTransform({
                        translate(WIDE / 2, HIGH - 50f)
                        scale(.8f, .8f, Offset.Zero)
                    }) { body(person, Strip.HUMAN, 0) }
                }
            }
            Text(
                building.title,
                fontSize = BenflixType.body,
                fontWeight = FontWeight.SemiBold,
                color = if (focused) BenflixColors.OnFocusFill else BenflixColors.Text,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                if (best > 0) "Your best: $best" else "Not ridden yet",
                fontSize = BenflixType.small,
                color = if (focused) BenflixColors.OnFocusFill else BenflixColors.Soft,
                maxLines = 1,
            )
        }
    }
}

/** Everybody there is, in the order of the picture: people, the same people changed, what crawls, and the big ones */
internal val WallCells: List<String> =
    Tenant.entries.map { it.name.lowercase() } +
        Tenant.entries.map { "${it.name}_face".lowercase() } +
        "crawler" +
        Building.entries.map { "big_${it.name}".lowercase() }

private const val WALL_ACROSS = 9
private const val WALL_DOWN = 5

/** The wall in the lobby: everybody ever saved, and every monster ever shut out. What isn't there yet is a shadow. */
@Composable
internal fun LobbyWall(
    have: Set<String>,
    onLeave: () -> Unit,
) {
    BackHandler { onLeave() }
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.tryRequestFocus() }
    val faces by produceState<ImageBitmap?>(null) { value = loadRidePicture(context, "wall") }
    val found = "${have.count { it in WallCells }} of ${WallCells.size} found"
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // As big as fits next to the title and the button
        val widest = maxHeight * .86f
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(pagePadding(maxWidth > maxHeight)),
        ) {
            Text(found, fontSize = BenflixType.lead, fontWeight = FontWeight.SemiBold, color = BenflixColors.Games)
            TableTitle(LOBBY)
            Canvas(
                Modifier
                    .widthIn(max = widest)
                    .fillMaxWidth()
                    .aspectRatio(WALL_ACROSS * 5f / (WALL_DOWN * 6f))
                    .semantics { contentDescription = found },
            ) {
                val wide = size.width / WALL_ACROSS
                val high = size.height / WALL_DOWN
                val gap = wide * .05f
                WallCells.forEachIndexed { i, name ->
                    val here = name in have
                    val at = Offset(i % WALL_ACROSS * wide + gap, i / WALL_ACROSS * high + gap)
                    val cell = Size(wide - gap * 2, high - gap * 2)
                    drawRoundRect(if (here) Color(0xFF403F36) else Color(0xFF1A1A17), at, cell, CornerRadius(wide * .12f))
                    faces?.let { image ->
                        val one = IntSize(image.width / WALL_ACROSS, image.height / WALL_DOWN)
                        drawImage(
                            image,
                            srcOffset = IntOffset(i % WALL_ACROSS * one.width, i / WALL_ACROSS * one.height),
                            srcSize = one,
                            dstOffset = IntOffset(at.x.toInt(), at.y.toInt()),
                            dstSize = IntSize(cell.width.toInt(), cell.height.toInt()),
                            alpha = if (here) 1f else .55f,
                            colorFilter = if (here) null else ColorFilter.tint(Color.Black),
                        )
                    }
                }
            }
            TableButton("Back", onLeave, Modifier.focusRequester(first), primary = true)
        }
    }
}
