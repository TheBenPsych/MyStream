package com.github.damontecres.wholphin.ui.setup

import androidx.annotation.DrawableRes
import com.github.damontecres.wholphin.R

/**
 * The 8 Glowfin sea friends (Ben's pick 2026-12-23): cute 3D portraits with big eyes and a smile, on a plain backdrop
 * in their own colour (never lifelike, Ben found those creepy). Each has one finished picture per colour, in the order
 * of [SeaColours]. The pictures are square and shown in a circle. In picture order (a saved picture number 0 to 7 is
 * one of these).
 */
enum class SeaFriend(
    val title: String,
    internal val pictures: List<Int>,
) {
    FISH(
        "Fish",
        listOf(
            R.drawable.sea_fish_0,
            R.drawable.sea_fish_1,
            R.drawable.sea_fish_2,
            R.drawable.sea_fish_3,
            R.drawable.sea_fish_4,
            R.drawable.sea_fish_5,
            R.drawable.sea_fish_6,
            R.drawable.sea_fish_7,
        ),
    ),
    WHALE(
        "Whale",
        listOf(
            R.drawable.sea_whale_0,
            R.drawable.sea_whale_1,
            R.drawable.sea_whale_2,
            R.drawable.sea_whale_3,
            R.drawable.sea_whale_4,
            R.drawable.sea_whale_5,
            R.drawable.sea_whale_6,
            R.drawable.sea_whale_7,
        ),
    ),
    OCTOPUS(
        "Octopus",
        listOf(
            R.drawable.sea_octopus_0,
            R.drawable.sea_octopus_1,
            R.drawable.sea_octopus_2,
            R.drawable.sea_octopus_3,
            R.drawable.sea_octopus_4,
            R.drawable.sea_octopus_5,
            R.drawable.sea_octopus_6,
            R.drawable.sea_octopus_7,
        ),
    ),
    JELLYFISH(
        "Jellyfish",
        listOf(
            R.drawable.sea_jelly_0,
            R.drawable.sea_jelly_1,
            R.drawable.sea_jelly_2,
            R.drawable.sea_jelly_3,
            R.drawable.sea_jelly_4,
            R.drawable.sea_jelly_5,
            R.drawable.sea_jelly_6,
            R.drawable.sea_jelly_7,
        ),
    ),
    TURTLE(
        "Turtle",
        listOf(
            R.drawable.sea_turtle_0,
            R.drawable.sea_turtle_1,
            R.drawable.sea_turtle_2,
            R.drawable.sea_turtle_3,
            R.drawable.sea_turtle_4,
            R.drawable.sea_turtle_5,
            R.drawable.sea_turtle_6,
            R.drawable.sea_turtle_7,
        ),
    ),
    CRAB(
        "Crab",
        listOf(
            R.drawable.sea_crab_0,
            R.drawable.sea_crab_1,
            R.drawable.sea_crab_2,
            R.drawable.sea_crab_3,
            R.drawable.sea_crab_4,
            R.drawable.sea_crab_5,
            R.drawable.sea_crab_6,
            R.drawable.sea_crab_7,
        ),
    ),
    PUFFER(
        "Puffer",
        listOf(
            R.drawable.sea_puffer_0,
            R.drawable.sea_puffer_1,
            R.drawable.sea_puffer_2,
            R.drawable.sea_puffer_3,
            R.drawable.sea_puffer_4,
            R.drawable.sea_puffer_5,
            R.drawable.sea_puffer_6,
            R.drawable.sea_puffer_7,
        ),
    ),
    STARFISH(
        "Starfish",
        listOf(
            R.drawable.sea_star_0,
            R.drawable.sea_star_1,
            R.drawable.sea_star_2,
            R.drawable.sea_star_3,
            R.drawable.sea_star_4,
            R.drawable.sea_star_5,
            R.drawable.sea_star_6,
            R.drawable.sea_star_7,
        ),
    ),
    ;

    /** The finished picture in [colour] (a [SeaColours] index), or the Kids rainbow starfish for [SEA_KIDS] */
    @DrawableRes
    fun picture(colour: Int): Int = if (colour == SEA_KIDS) R.drawable.sea_kids else pictures.getOrElse(colour) { pictures[0] }
}
