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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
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

/** Going down, before the ride: five buildings next to each other, or two by two on a phone held upright */
@Composable
internal fun PickBuilding(
    /** Where the last ride was, and where the remote starts */
    last: Building,
    best: (Building) -> Int,
    onPick: (Building) -> Unit,
    onLeave: () -> Unit,
) {
    BackHandler { onLeave() }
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
                            best(building),
                            wide,
                            { onPick(building) },
                            Modifier.weight(1f).then(if (building == last) Modifier.focusRequester(first) else Modifier),
                        )
                    }
                    if (!wide && row.size == 1) Spacer(Modifier.weight(1f))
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
            Canvas(Modifier.fillMaxWidth().aspectRatio(if (wide) .62f else .9f).clip(BenflixShapes.Card)) {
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
