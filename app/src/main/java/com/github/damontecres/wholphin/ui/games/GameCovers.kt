package com.github.damontecres.wholphin.ui.games

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.R

/**
 * Glowfin's own game covers (Ben 2026-11-18, made in 3D 2026-12-26): one cover for every Glowfin game, the same
 * pictures as the browser (server/web/img/games). The 3D scenes live in the project files (game-covers-3d.zip).
 * [key] is the game's name: a MovieGame name, "EMBER" or "surprise".
 */
@DrawableRes
internal fun gameCover(key: String): Int? =
    when (key.uppercase()) {
        "GRID" -> R.drawable.game_cover_grid
        "TIMELINE" -> R.drawable.game_cover_timeline
        "ACTOR" -> R.drawable.game_cover_actor
        "QUOTE" -> R.drawable.game_cover_quote
        "ROLE" -> R.drawable.game_cover_role
        "BLITZ" -> R.drawable.game_cover_blitz
        "CAPTION" -> R.drawable.game_cover_caption
        "NAME_INTRO" -> R.drawable.game_cover_name_intro
        "GUESS" -> R.drawable.game_cover_guess
        "HIGHER_LOWER" -> R.drawable.game_cover_higher_lower
        "QUIZ" -> R.drawable.game_cover_quiz
        "FAKE_PLOT" -> R.drawable.game_cover_fake_plot
        "DRAW" -> R.drawable.game_cover_draw
        "CLOSEST" -> R.drawable.game_cover_closest
        "EMBER", "EMBER_ROAD" -> R.drawable.game_cover_ember
        "TABLE_SOLITAIRE" -> R.drawable.game_cover_table_solitaire
        "TABLE_CHECKERS" -> R.drawable.game_cover_table_checkers
        "TABLE_CHESS" -> R.drawable.game_cover_table_chess
        "TABLE_FOUR_ROW" -> R.drawable.game_cover_table_four_row
        "TABLE_FIVE_DICE" -> R.drawable.game_cover_table_five_dice
        "TABLE_HEARTS" -> R.drawable.game_cover_table_hearts
        "TABLE_SPADES" -> R.drawable.game_cover_table_spades
        "TABLE_CRAZY_EIGHTS" -> R.drawable.game_cover_table_crazy_eights
        "TABLE_RUMMY" -> R.drawable.game_cover_table_rummy
        "TABLE_GO_FISH" -> R.drawable.game_cover_table_go_fish
        "TABLE_HOLDEM" -> R.drawable.game_cover_table_holdem
        "TABLE_BLACKJACK" -> R.drawable.game_cover_table_blackjack
        "TABLE_ONE_MORE_ROLL" -> R.drawable.game_cover_table_one_more_roll
        "TABLE_BEAR" -> R.drawable.game_cover_table_bear
        "TABLE_BACK_TO_TV" -> R.drawable.game_cover_table_back_to_tv
        "TABLE_ISLAND" -> R.drawable.game_cover_table_island
        "TABLE_GOING_DOWN" -> R.drawable.game_cover_table_going_down
        "SURPRISE" -> R.drawable.game_cover_surprise
        else -> null
    }

/** Covers are 2 wide by 3 tall */
internal const val GAME_COVER_RATIO = 2f / 3f

/**
 * The cover blurred big behind a game's page: decoded tiny (1/16 size) and stretched, so it looks soft on every
 * TV, even ones too old for real blur, for almost no work.
 */
@Composable
internal fun GameCoverBackdrop(
    @DrawableRes cover: Int,
    modifier: Modifier = Modifier,
) {
    val res = LocalContext.current.resources
    val tiny =
        remember(cover) {
            runCatching {
                BitmapFactory.decodeResource(res, cover, BitmapFactory.Options().apply { inSampleSize = 16 })?.asImageBitmap()
            }.getOrNull()
        }
    if (tiny != null) {
        Image(
            bitmap = tiny,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.Low,
            alpha = .6f,
            modifier = modifier.fillMaxSize(),
        )
    }
}

/** The cover itself, at its own 2:3 shape with rounded corners */
@Composable
internal fun GameCoverImage(
    @DrawableRes cover: Int,
    title: String,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(cover),
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier =
            modifier
                .aspectRatio(GAME_COVER_RATIO)
                .clip(RoundedCornerShape(12.dp)),
    )
}
