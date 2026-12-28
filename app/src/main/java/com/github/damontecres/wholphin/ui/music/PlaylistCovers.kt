package com.github.damontecres.wholphin.ui.music

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.toColorInt
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.svg.SvgDecoder
import com.github.damontecres.wholphin.services.BenflixMusic
import com.github.damontecres.wholphin.services.MusicMix
import com.github.damontecres.wholphin.ui.components.BenflixIcon
import com.github.damontecres.wholphin.ui.components.GlowfinNumberFont
import com.github.damontecres.wholphin.ui.theme.BenflixColors
import com.github.damontecres.wholphin.ui.theme.BenflixShapes
import com.github.damontecres.wholphin.ui.theme.BenflixType
import com.github.damontecres.wholphin.ui.theme.benflixFocusBorder
import com.github.damontecres.wholphin.ui.touch.Dialog
import com.github.damontecres.wholphin.ui.touch.rememberIsTv
import com.github.damontecres.wholphin.ui.util.LazyVerticalGrid
import com.github.damontecres.wholphin.ui.util.Surface
import com.github.damontecres.wholphin.ui.util.items
import com.github.damontecres.wholphin.util.launch
import com.github.damontecres.wholphin.util.rememberCoroutineScope
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.util.UUID

/**
 * Playlist covers (Ben 2026-12-14): every playlist gets its own drawn cover, picked from words in its name (Rock is
 * a lightning bolt, LoFi a cassette); a name with no match gets its first letter over waves. Made-for-you mixes get
 * a night-blue set of their own, and the Daily mix numbers are the Top 10 row numbers (hollow Anton).
 *
 * The drawings are flat shapes in playlist-covers.json, the very file the browser uses (the build copies it out of
 * server/web into the app), so nothing is downloaded per cover and nothing blurs. Change cover on a playlist's page
 * saves a drawing and colour on Tower, so every screen shows the same one.
 */
object PlaylistCovers {
    private val DECADE = Regex("\\b(?:19|20)(\\d0)s\\b")

    class Drawing(
        val key: String,
        val name: String,
        val bg: String,
        val art: String,
        val words: List<String>,
        /** Made for you: the mix keys this drawing covers ("" = any), and a word the mix's name must hold */
        val mix: List<String>,
        val has: String,
        val number: Boolean,
        /** Where the artist's own picture sits (centre x, centre y, radius, out of 100), or null */
        val artist: Triple<Float, Float, Float>?,
    )

    class Art(
        val shade: String,
        val colours: List<String>,
        val waveColours: List<String>,
        val waves: String,
        val dailyTints: List<String>,
        val yours: List<Drawing>,
        val made: List<Drawing>,
    )

    /** A cover picked by hand in Change cover: the drawing's key ("" = automatic, "wave" = letter and waves) and colour */
    data class Pick(
        val art: String,
        val bg: String,
    )

    /** What one cover shows, worked out from its name */
    class Look(
        val bg: String,
        val art: String,
        val number: Int? = null,
        val letter: String? = null,
        val artist: Triple<Float, Float, Float>? = null,
    )

    @Volatile
    private var art: Art? = null

    @Volatile
    private var tried = false

    /** Hand-picked covers by playlist id (no dashes, lower case), kept in step with Tower */
    val picks = mutableStateMapOf<String, Pick>()

    fun idOf(id: UUID): String = id.toString().replace("-", "").lowercase()

    /** The drawings (read once from the app's own files); null if they can't be read, and covers fall back */
    fun art(context: Context): Art? {
        art?.let { return it }
        if (tried) return null
        synchronized(this) {
            if (art == null && !tried) {
                tried = true
                try {
                    val text =
                        context.assets
                            .open("covers/playlist-covers.json")
                            .bufferedReader()
                            .use { it.readText() }
                    art = parse(JSONObject(text))
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't read the playlist cover drawings")
                }
            }
        }
        return art
    }

    private fun strings(a: JSONArray?): List<String> = (0 until (a?.length() ?: 0)).map { a!!.optString(it) }

    private fun drawings(a: JSONArray?): List<Drawing> =
        (0 until (a?.length() ?: 0)).mapNotNull { i ->
            val j = a!!.optJSONObject(i) ?: return@mapNotNull null
            val at = j.optJSONObject("artist")
            Drawing(
                key = j.optString("key"),
                name = j.optString("name"),
                bg = j.optString("bg"),
                art = j.optString("art"),
                words = strings(j.optJSONArray("words")),
                mix = strings(j.optJSONArray("mix")),
                has = j.optString("has"),
                number = j.optBoolean("number"),
                artist = at?.let { Triple(it.optDouble("cx").toFloat(), it.optDouble("cy").toFloat(), it.optDouble("r").toFloat()) },
            )
        }

    fun parse(j: JSONObject): Art =
        Art(
            shade = j.optString("shade"),
            colours = strings(j.optJSONArray("colours")),
            waveColours = strings(j.optJSONArray("waveColours")),
            waves = j.optString("waves"),
            dailyTints = strings(j.optJSONArray("dailyTints")),
            yours = drawings(j.optJSONArray("yours")),
            made = drawings(j.optJSONArray("made")),
        )

    private fun isWordChar(c: Char) = c in 'a'..'z' || c in '0'..'9'

    /** True when [word] stands on its own in [name] (so "pop" is not found inside "popcorn") */
    fun hasWord(
        name: String,
        word: String,
    ): Boolean {
        var from = 0
        while (true) {
            val at = name.indexOf(word, from)
            if (at < 0) return false
            val before = at == 0 || !isWordChar(name[at - 1])
            val end = at + word.length
            val after = end >= name.length || !isWordChar(name[end])
            if (before && after) return true
            from = at + 1
        }
    }

    fun forName(
        art: Art,
        name: String,
    ): Drawing? {
        val low = name.lowercase()
        return art.yours.firstOrNull { d -> d.words.any { hasWord(low, it) } }
    }

    fun forMix(
        art: Art,
        key: String,
        name: String,
    ): Drawing? {
        val low = name.lowercase()
        return art.made.firstOrNull { d ->
            d.mix.any { it.isEmpty() || key == it || key.startsWith("$it-") } && (d.has.isEmpty() || low.contains(d.has))
        }
    }

    /** The same sum as the browser's, so a no-match playlist gets the same wave colour everywhere */
    fun waveColour(
        art: Art,
        name: String,
    ): String {
        var h = 0L
        for (c in name.lowercase()) h = (h * 31 + c.code) and 0xFFFFFFFFL
        return art.waveColours.getOrNull((h % art.waveColours.size.coerceAtLeast(1)).toInt()) ?: "#274690"
    }

    private fun wave(
        art: Art,
        name: String,
    ) = Look(
        bg = waveColour(art, name),
        art = art.waves,
        // A decade shows itself (2010s and 2020s both showed a 2)
        letter =
            DECADE.find(name)?.groupValues?.get(1)
                ?: (name.firstOrNull { it.isLetterOrDigit() } ?: '#').uppercase(),
    )

    fun look(
        art: Art,
        name: String,
        liked: Boolean = false,
        mix: MusicMix? = null,
        pick: Pick? = null,
    ): Look {
        if (mix != null && mix.group.isBlank()) {
            val d = forMix(art, mix.key, name)
            if (d != null) {
                if (d.number) {
                    val n =
                        Regex("(\\d+)\\s*$")
                            .find(name)
                            ?.groupValues
                            ?.get(1)
                            ?.toIntOrNull() ?: 1
                    val tint = art.dailyTints.getOrNull((n - 1).mod(art.dailyTints.size.coerceAtLeast(1))) ?: "#3D8BF2"
                    return Look(d.bg, "<circle cx=\"78\" cy=\"22\" r=\"42\" fill=\"$tint\" fill-opacity=\".3\"/>", number = n)
                }
                return Look(d.bg, d.art, artist = d.artist)
            }
        }
        if (liked) {
            art.yours.firstOrNull { it.key == "liked" }?.let { return Look(it.bg, it.art) }
        }
        val picked = pick?.art?.takeIf { it.isNotEmpty() }
        val d = picked?.let { key -> art.yours.firstOrNull { it.key == key } } ?: if (picked == "wave") null else forName(art, name)
        val base = if (d != null) Look(d.bg, d.art) else wave(art, name)
        val bg = pick?.bg?.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: base.bg
        return Look(bg, base.art, letter = base.letter)
    }

    fun svg(
        art: Art,
        look: Look,
    ): String =
        "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\">" +
            "<rect width=\"100\" height=\"100\" fill=\"${look.bg}\"/>${look.art}${art.shade}</svg>"

    private fun parsePicks(j: JSONObject?): Map<String, Pick> {
        val out = HashMap<String, Pick>()
        j?.keys()?.forEach { id ->
            j.optJSONObject(id)?.let { out[id] = Pick(it.optString("art"), it.optString("bg")) }
        }
        return out
    }

    private fun take(j: JSONObject?) {
        val fresh = parsePicks(j)
        picks.keys.toList().forEach { if (it !in fresh) picks.remove(it) }
        picks.putAll(fresh)
    }

    /** Reads the hand-picked covers from Tower (quietly: with Tower away, covers are simply the automatic ones) */
    suspend fun refresh(music: BenflixMusic) {
        try {
            take(music.coverPicks())
        } catch (ex: Exception) {
            Timber.d(ex, "Couldn't read the picked playlist covers from Tower")
        }
    }

    /** Saves one playlist's cover on Tower; both empty = back to automatic. False when Tower didn't take it. */
    suspend fun save(
        music: BenflixMusic,
        id: UUID,
        artKey: String,
        bg: String,
    ): Boolean =
        try {
            take(music.pickCover(idOf(id), artKey, bg))
            true
        } catch (ex: Exception) {
            Timber.w(ex, "Couldn't save the playlist cover")
            false
        }
}

/** The colours a drawn cover is made of, its background counting most. Empty when the drawings can't be read. */
@Composable
internal fun playlistCoverColors(
    name: String,
    liked: Boolean,
    mix: MusicMix?,
    playlistId: UUID?,
): List<Color> {
    val context = LocalContext.current
    val art = remember { PlaylistCovers.art(context) } ?: return emptyList()
    val pick = playlistId?.let { PlaylistCovers.picks[PlaylistCovers.idOf(it)] }
    return remember(name, liked, mix?.key, pick) {
        val look = PlaylistCovers.look(art, name, liked, mix, pick)
        val back = colourOf(look.bg)
        List(BACK_COUNTS) { back } +
            HEX
                .findAll(look.art)
                .map { colourOf(it.value, back) }
                .take(MOST_COLOURS)
                .toList()
    }
}

private val HEX = Regex("#[0-9a-fA-F]{6}\\b")
private const val BACK_COUNTS = 6
private const val MOST_COLOURS = 24

private fun colourOf(
    hex: String,
    fallback: Color = Color(0xFF17191D),
): Color =
    try {
        Color(hex.toColorInt())
    } catch (_: Exception) {
        fallback
    }

/**
 * One drawn cover. [mix] for a made-for-you mix, [liked] for Liked songs, [playlistId] for a real playlist (so a
 * cover picked by hand shows). [showName] off draws only the picture (the tiles in Change cover).
 */
@Composable
fun PlaylistCover(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 136.dp,
    liked: Boolean = false,
    mix: MusicMix? = null,
    playlistId: UUID? = null,
    artistUrl: String? = null,
    showName: Boolean = true,
    fixed: PlaylistCovers.Look? = null,
) {
    val context = LocalContext.current
    val art = remember { PlaylistCovers.art(context) }
    if (art == null) {
        CalmPlaylistCover(
            name = name,
            icon =
                if (liked) {
                    BenflixIcon.HEART
                } else if (mix != null) {
                    BenflixIcon.NOTE
                } else {
                    BenflixIcon.LIST
                },
            size = size,
            modifier = modifier,
        )
        return
    }
    val pick = playlistId?.let { PlaylistCovers.picks[PlaylistCovers.idOf(it)] }
    val look = fixed ?: remember(name, liked, mix?.key, pick) { PlaylistCovers.look(art, name, liked, mix, pick) }
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceIn(48, 720)
    val request =
        remember(look, px) {
            val svg = PlaylistCovers.svg(art, look)
            ImageRequest
                .Builder(context)
                .data(svg.toByteArray())
                .decoderFactory(SvgDecoder.Factory())
                .memoryCacheKey("playlist-cover:${svg.hashCode()}:$px")
                .size(px)
                .build()
        }
    Box(
        modifier
            .clip(BenflixShapes.Card)
            .background(colourOf(look.bg)),
    ) {
        AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        look.artist?.let { (cx, cy, r) ->
            if (artistUrl != null) {
                AsyncImage(
                    model = artistUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .offset(x = size * ((cx - r) / 100f), y = size * ((cy - r) / 100f))
                            .size(size * (r * 2 / 100f))
                            .clip(CircleShape),
                )
            }
        }
        if (look.number != null || look.letter != null) {
            val measurer = rememberTextMeasurer(cacheSize = 1)
            val density = LocalDensity.current
            val family = LocalTextStyle.current.fontFamily
            Spacer(
                Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val number = look.number
                        if (number != null) {
                            // The Top 10 row number: hollow Anton, a thin grey-white outline, fully inside the cover
                            val layout =
                                measurer.measure(
                                    text = number.toString(),
                                    style =
                                        TextStyle(
                                            fontFamily = GlowfinNumberFont,
                                            fontSize =
                                                with(density) {
                                                    (
                                                        this@drawWithCache.size.height *
                                                            .74f
                                                    ).toSp()
                                                },
                                        ),
                                )
                            val x = this.size.width * .70f - layout.size.width / 2f
                            val y = this.size.height * .71f - layout.firstBaseline
                            val outline = Stroke(width = (this.size.height * .014f).coerceAtLeast(1.5f), join = StrokeJoin.Round)
                            onDrawBehind { drawText(layout, SolidColor(Color(0xFFD8DADD)), Offset(x, y), drawStyle = outline) }
                        } else {
                            val layout =
                                measurer.measure(
                                    text = look.letter.orEmpty(),
                                    style =
                                        TextStyle(
                                            fontFamily = family,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = with(density) { (this@drawWithCache.size.height * .54f).toSp() },
                                        ),
                                )
                            val x = this.size.width * .88f - layout.size.width
                            val y = this.size.height * .44f - layout.firstBaseline
                            onDrawBehind { drawText(layout, Color.White.copy(alpha = .92f), Offset(x, y)) }
                        }
                    },
            )
        }
        // In a list the name is right beside the little cover, so not on it too
        if (showName && size >= 80.dp) {
            Text(
                text = name,
                color = Color.White,
                fontSize = if (size < 120.dp) BenflixType.tag else BenflixType.small,
                lineHeight = BenflixType.small * 1.15f,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = size * .085f, end = size * .085f, bottom = size * .075f),
            )
        }
    }
}

/**
 * Change cover (Ben 2026-12-14): every drawing and eight colours for one playlist, in a panel on the right (TV) or
 * across the screen (phone). Each pick is saved on Tower at once, so every screen shows the same cover.
 */
@Composable
fun ChangeCoverPanel(
    playlistId: UUID,
    name: String,
    music: BenflixMusic,
    onDismiss: () -> Unit,
    onFailed: () -> Unit,
) {
    val context = LocalContext.current
    val art = remember { PlaylistCovers.art(context) }
    if (art == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val isTv = rememberIsTv()
    val scope = rememberCoroutineScope()
    val pick = PlaylistCovers.picks[PlaylistCovers.idOf(playlistId)]
    val auto = remember(name) { PlaylistCovers.forName(art, name)?.key ?: "wave" }
    val lit = pick?.art?.takeIf { it.isNotEmpty() } ?: auto
    val choices = remember { art.yours.filter { it.key != "liked" }.map { it.key } + "wave" }
    val first = remember { FocusRequester() }
    val save: (String, String) -> Unit = { artKey, bg ->
        scope.launch { if (!PlaylistCovers.save(music, playlistId, artKey, bg)) onFailed() }
    }
    LaunchedEffect(Unit) {
        try {
            first.requestFocus()
        } catch (_: Exception) {
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = if (isTv) Alignment.CenterEnd else Alignment.Center) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier =
                    Modifier
                        .then(if (isTv) Modifier.width(356.dp).fillMaxHeight() else Modifier.fillMaxWidth(.94f).fillMaxHeight(.9f))
                        .clip(if (isTv) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp))
                        .background(Color(0xFF101014))
                        .padding(horizontal = 24.dp, vertical = 22.dp),
            ) {
                Text("Change cover", color = Color.White, fontSize = BenflixType.rowName, fontWeight = FontWeight.SemiBold)
                Text("Drawing", color = BenflixColors.Muted, fontSize = BenflixType.tag)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding =
                        androidx.compose.foundation.layout
                            .PaddingValues(6.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    items(choices, key = { it }) { key ->
                        val look =
                            remember(key, pick?.bg, name) {
                                PlaylistCovers.look(art, name, pick = PlaylistCovers.Pick(key, pick?.bg.orEmpty()))
                            }
                        Surface(
                            onClick = { save(key, pick?.bg.orEmpty()) },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                            colors =
                                ClickableSurfaceDefaults.colors(
                                    containerColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                ),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                            border =
                                if (key == lit) {
                                    ClickableSurfaceDefaults.border(
                                        border =
                                            androidx.tv.material3.Border(
                                                androidx.compose.foundation
                                                    .BorderStroke(2.dp, Color.White.copy(alpha = .7f)),
                                                shape = RoundedCornerShape(8.dp),
                                            ),
                                        focusedBorder =
                                            androidx.tv.material3.Border(
                                                androidx.compose.foundation
                                                    .BorderStroke(3.dp, Color.White),
                                                shape = RoundedCornerShape(8.dp),
                                            ),
                                    )
                                } else {
                                    benflixFocusBorder(RoundedCornerShape(8.dp))
                                },
                            modifier =
                                Modifier.aspectRatio(1f).then(
                                    if (key ==
                                        choices.first()
                                    ) {
                                        Modifier.focusRequester(first)
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            PlaylistCover(name = name, size = 92.dp, showName = false, fixed = look, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
                Text("Colour", color = BenflixColors.Muted, fontSize = BenflixType.tag)
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
                    art.colours.forEach { hex ->
                        val on = pick?.bg.equals(hex, ignoreCase = true)
                        Surface(
                            onClick = { save(pick?.art.orEmpty(), hex) },
                            shape = ClickableSurfaceDefaults.shape(CircleShape),
                            colors = ClickableSurfaceDefaults.colors(containerColor = colourOf(hex), focusedContainerColor = colourOf(hex)),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                            border =
                                ClickableSurfaceDefaults.border(
                                    border =
                                        androidx.tv.material3.Border(
                                            androidx.compose.foundation
                                                .BorderStroke(2.dp, if (on) Color.White else Color.Transparent),
                                            shape = CircleShape,
                                        ),
                                    focusedBorder =
                                        androidx.tv.material3.Border(
                                            androidx.compose.foundation
                                                .BorderStroke(3.dp, Color.White),
                                            shape = CircleShape,
                                        ),
                                ),
                            modifier = Modifier.size(28.dp),
                        ) {}
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                    PanelButton("Done", onDismiss)
                    PanelButton("Back to automatic") { save("", "") }
                }
            }
        }
    }
}

@Composable
private fun PanelButton(
    words: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFF26262E),
                contentColor = Color.White,
                focusedContainerColor = Color.White,
                focusedContentColor = Color.Black,
            ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.height(44.dp),
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            Text(words, fontSize = BenflixType.body, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}
