package com.github.damontecres.wholphin.ui.setup

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Text
import coil3.imageLoader
import coil3.request.ImageRequest
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.Glowfin
import com.github.damontecres.wholphin.ui.theme.ProfileColours
import com.github.damontecres.wholphin.ui.theme.frostedSheet
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.ui.util.itemsIndexed
import java.util.UUID

/**
 * Pick one of the 56 profile pictures (Ben's pick 2026-12-23). On a TV: the one the remote is on, big and with its name
 * on the left, and a row per group on the right; OK saves it. On a phone or tablet: all of them with their names, and a
 * tap saves it. [onPick] gets the picture's number, or null for the automatic one.
 */
@Composable
fun AvatarPickerDialog(
    userId: UUID,
    onPick: (Int?) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    // Make sure the pick is saved on the device, even if no picture has been drawn yet
    AvatarChoices.init(context)
    ProfileColours.init(context)
    val current = ProfilePicture.picked(userId)
    val pick: (ProfilePicture?) -> Unit = {
        onPick.invoke(it?.number)
        onDismissRequest.invoke()
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().frostedSheet(RectangleShape, Glowfin.Ink)) {
            if (rememberIsTv()) {
                TvPictures(current, pick)
            } else {
                PhonePictures(current, pick, onDismissRequest)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TvPictures(
    current: ProfilePicture?,
    onPick: (ProfilePicture?) -> Unit,
) {
    val context = LocalContext.current
    val start = current ?: ProfilePicture.entries.first()
    var preview by remember { mutableStateOf(start) }
    // The pictures beside this one are read ahead at the big size, so moving along a row never shows an empty circle
    val previewPx = with(LocalDensity.current) { PREVIEW.roundToPx() }
    LaunchedEffect(preview) {
        val row = groups.getValue(preview.group)
        val at = row.indexOf(preview)
        listOfNotNull(row.getOrNull(at + 1), row.getOrNull(at - 1)).forEach {
            context.imageLoader.enqueue(
                ImageRequest
                    .Builder(context)
                    .data(it.res)
                    .size(previewPx)
                    .build(),
            )
        }
    }
    Row(Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(start = 40.dp).width(232.dp).fillMaxHeight(),
        ) {
            ProfilePictureImage(preview, contentDescription = null, modifier = Modifier.size(PREVIEW))
            Text(
                text = preview.title,
                fontSize = BenflixType.pageTitle,
                fontWeight = FontWeight.Medium,
                color = BenflixColors.Text,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 18.dp),
            )
            Text(
                text = preview.group.title,
                fontSize = BenflixType.body,
                color = BenflixColors.Soft,
                modifier = Modifier.padding(top = 2.dp, bottom = 28.dp),
            )
            CalmButton(label = stringResource(R.string.use_automatic_picture), onClick = { onPick(null) })
        }
        Column(Modifier.padding(start = 24.dp, top = 22.dp, bottom = 14.dp).fillMaxSize()) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides KeepNextInView) {
                groups.forEach { (group, pictures) ->
                    PictureRow(
                        group = group,
                        pictures = pictures,
                        start = start,
                        current = current,
                        lit = preview.group == group,
                        onFocus = { preview = it },
                        onPick = onPick,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PictureRow(
    group: PictureGroup,
    pictures: List<ProfilePicture>,
    start: ProfilePicture,
    current: ProfilePicture?,
    lit: Boolean,
    onFocus: (ProfilePicture) -> Unit,
    onPick: (ProfilePicture) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The remote starts on the picture you have now, with its row already moved along to it
    val startAt = pictures.indexOf(start)
    val state = rememberLazyListState((startAt - 3).coerceAtLeast(0))
    val startFocus = remember { FocusRequester() }
    var started by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(
            text = group.title,
            fontSize = BenflixType.body,
            fontWeight = FontWeight.Medium,
            color = if (lit) BenflixColors.Text else BenflixColors.Soft,
            modifier = Modifier.padding(start = 10.dp),
        )
        LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(start = 10.dp, end = 40.dp, top = 10.dp, bottom = 8.dp),
            modifier = Modifier.focusRestorer(),
        ) {
            itemsIndexed(pictures, key = { _, picture -> picture.number }) { index, picture ->
                PictureButton(
                    picture = picture,
                    chosen = picture == current,
                    onClick = { onPick(picture) },
                    modifier =
                        Modifier
                            .size(76.dp)
                            .onFocusChanged { if (it.isFocused) onFocus(picture) }
                            .then(if (index == startAt) Modifier.focusRequester(startFocus) else Modifier),
                )
                if (index == startAt) {
                    LaunchedEffect(Unit) {
                        if (!started) {
                            started = true
                            startFocus.tryRequestFocus()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhonePictures(
    current: ProfilePicture?,
    onPick: (ProfilePicture?) -> Unit,
    onClose: () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(76.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Pick your picture",
                    fontSize = BenflixType.pageTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = BenflixColors.Text,
                    modifier = Modifier.weight(1f),
                )
                CalmButton(label = "Close", hug = true, onClick = onClose)
            }
        }
        groups.forEach { (group, pictures) ->
            item(key = group.name, span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = group.title,
                    fontSize = BenflixType.rowName,
                    fontWeight = FontWeight.Medium,
                    color = BenflixColors.Text,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            items(pictures, key = { it.number }) { picture ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PictureButton(
                        picture = picture,
                        chosen = picture == current,
                        onClick = { onPick(picture) },
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    )
                    Text(
                        text = picture.title,
                        fontSize = BenflixType.small,
                        lineHeight = 17.sp,
                        color = if (picture == current) BenflixColors.Text else BenflixColors.Soft,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        item(key = "automatic", span = { GridItemSpan(maxLineSpan) }) {
            CalmButton(
                label = stringResource(R.string.use_automatic_picture),
                modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                onClick = { onPick(null) },
            )
        }
    }
}

/** One picture to pick: a white ring when the remote is on it, a grey one when it is yours now */
@Composable
private fun PictureButton(
    picture: ProfilePicture,
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
            ),
        border = pickRing(chosen),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = modifier,
    ) {
        ProfilePictureImage(picture, contentDescription = picture.title, modifier = Modifier.fillMaxSize())
    }
}

private val groups = ProfilePicture.entries.groupBy { it.group }

private val PREVIEW = 216.dp

/** Moves a row along so the picture after the lit one always shows too */
@OptIn(ExperimentalFoundationApi::class)
private object KeepNextInView : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        val room = size * 1.3f
        return when {
            offset < room -> offset - room
            offset + size > containerSize - room -> offset + size - containerSize + room
            else -> 0f
        }
    }
}
