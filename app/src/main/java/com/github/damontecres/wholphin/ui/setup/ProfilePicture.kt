package com.github.damontecres.wholphin.ui.setup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.theme.ProfileColours
import com.github.damontecres.wholphin.ui.theme.themeIndex
import java.io.ByteArrayOutputStream
import java.util.UUID

/** The rows of the picture chooser, in order */
enum class PictureGroup(
    val title: String,
) {
    CHARACTERS("Characters"),
    WORLDS("Little worlds"),
    MOVIES("Movie night"),
    LIGHT("Shapes of light"),
}

/**
 * The 100 Glowfin profile pictures (56 on 2026-12-23, 44 more on 2026-12-28), every one different. They replaced the sea
 * friends. Square, shown in a circle. The [number] is what is saved for a person, so never change one or use it again: a
 * new picture gets the next free number (they are listed by group, so the numbers are not in order). [backdrop] is the
 * colour behind it, shown for the blink until the picture is read.
 */
enum class ProfilePicture(
    val number: Int,
    val title: String,
    val group: PictureGroup,
    @param:DrawableRes val res: Int,
    private val backdropColour: Long,
) {
    ASTRONAUT(100, "Astronaut", PictureGroup.CHARACTERS, R.drawable.pic_astronaut, 0xFF073388),
    WIZARD(101, "Wizard", PictureGroup.CHARACTERS, R.drawable.pic_wizard, 0xFF32178A),
    RACER(102, "Racer", PictureGroup.CHARACTERS, R.drawable.pic_racer, 0xFFC48A10),
    PIRATE(103, "Pirate", PictureGroup.CHARACTERS, R.drawable.pic_pirate, 0xFF056D75),
    POPSTAR(104, "Pop star", PictureGroup.CHARACTERS, R.drawable.pic_popstar, 0xFF70B1E1),
    KNIGHT(105, "Knight", PictureGroup.CHARACTERS, R.drawable.pic_knight, 0xFF7E1813),
    ROBOT(106, "Robot", PictureGroup.CHARACTERS, R.drawable.pic_robot, 0xFF067B7C),
    ARCHER(107, "Archer", PictureGroup.CHARACTERS, R.drawable.pic_archer, 0xFF3B873C),
    DETECTIVE(108, "Detective", PictureGroup.CHARACTERS, R.drawable.pic_detective, 0xFFB5781C),
    HEROINE(109, "Superhero", PictureGroup.CHARACTERS, R.drawable.pic_heroine, 0xFFE7721A),
    NINJA(110, "Ninja", PictureGroup.CHARACTERS, R.drawable.pic_ninja, 0xFFA91543),
    VIKING(111, "Viking", PictureGroup.CHARACTERS, R.drawable.pic_viking, 0xFF365B84),
    DIVER(112, "Diver", PictureGroup.CHARACTERS, R.drawable.pic_diver, 0xFF03849C),
    COWBOY(113, "Cowboy", PictureGroup.CHARACTERS, R.drawable.pic_cowboy, 0xFF86381A),
    SAMURAI(114, "Samurai", PictureGroup.CHARACTERS, R.drawable.pic_samurai, 0xFF900B27),
    PILOT(115, "Pilot", PictureGroup.CHARACTERS, R.drawable.pic_pilot, 0xFF3B84BB),
    PHARAOH(156, "Pharaoh", PictureGroup.CHARACTERS, R.drawable.pic_pharaoh, 0xFF18949B),
    CHEF(157, "Chef", PictureGroup.CHARACTERS, R.drawable.pic_chef, 0xFFDD6C62),
    FIREFIGHTER(158, "Firefighter", PictureGroup.CHARACTERS, R.drawable.pic_firefighter, 0xFF0D3F8D),
    VAMPIRE(159, "Vampire", PictureGroup.CHARACTERS, R.drawable.pic_vampire, 0xFF142D90),
    ALIEN(160, "Alien", PictureGroup.CHARACTERS, R.drawable.pic_alien, 0xFFDD6AB7),
    DISCO(161, "Disco star", PictureGroup.CHARACTERS, R.drawable.pic_disco, 0xFFE98D4D),
    ROCKER(162, "Rocker", PictureGroup.CHARACTERS, R.drawable.pic_rocker, 0xFF5ABBA8),
    SPARTAN(163, "Spartan", PictureGroup.CHARACTERS, R.drawable.pic_spartan, 0xFF4577B0),
    QUEEN(164, "Queen", PictureGroup.CHARACTERS, R.drawable.pic_queen, 0xFF8F47C1),
    SNOWBOARDER(165, "Snowboarder", PictureGroup.CHARACTERS, R.drawable.pic_snowboarder, 0xFF88C7E9),
    MAGICIAN(166, "Magician", PictureGroup.CHARACTERS, R.drawable.pic_magician, 0xFFBF102E),
    LUCHADOR(167, "Wrestler", PictureGroup.CHARACTERS, R.drawable.pic_luchador, 0xFF2386CE),
    CASTLE(116, "Castle", PictureGroup.WORLDS, R.drawable.pic_castle, 0xFFA25CA3),
    SHIP(117, "Pirate ship", PictureGroup.WORLDS, R.drawable.pic_ship, 0xFFA0798E),
    CABIN(118, "Snowy cabin", PictureGroup.WORLDS, R.drawable.pic_cabin, 0xFF304EA7),
    ROCKET(119, "Moon rocket", PictureGroup.WORLDS, R.drawable.pic_rocket, 0xFF092C8F),
    ISLAND(120, "Island", PictureGroup.WORLDS, R.drawable.pic_island, 0xFF57B8E7),
    CINEMA(121, "Cinema", PictureGroup.WORLDS, R.drawable.pic_cinema, 0xFF651A9B),
    MUSHROOMS(122, "Mushroom house", PictureGroup.WORLDS, R.drawable.pic_mushrooms, 0xFF0A7179),
    VOLCANO(123, "Volcano", PictureGroup.WORLDS, R.drawable.pic_volcano, 0xFFE9672B),
    LIGHTHOUSE(124, "Lighthouse", PictureGroup.WORLDS, R.drawable.pic_lighthouse, 0xFFA35B81),
    FARM(125, "Farm visitor", PictureGroup.WORLDS, R.drawable.pic_farm, 0xFF3321A7),
    PAGODA(126, "Pagoda", PictureGroup.WORLDS, R.drawable.pic_pagoda, 0xFFCF98BD),
    FERRIS(127, "Ferris wheel", PictureGroup.WORLDS, R.drawable.pic_ferris, 0xFF762985),
    IGLOO(128, "Igloo", PictureGroup.WORLDS, R.drawable.pic_igloo, 0xFF3B55A3),
    TREEHOUSE(129, "Treehouse", PictureGroup.WORLDS, R.drawable.pic_treehouse, 0xFFAB9A5F),
    CITY(130, "City at night", PictureGroup.WORLDS, R.drawable.pic_city, 0xFF260E7A),
    DESERT(131, "Desert", PictureGroup.WORLDS, R.drawable.pic_desert, 0xFFCD604E),
    PLANET(132, "Planet", PictureGroup.WORLDS, R.drawable.pic_planet, 0xFF5D0E92),
    WINDMILL(133, "Windmill", PictureGroup.WORLDS, R.drawable.pic_windmill, 0xFF99B1C7),
    CAMP(134, "Campfire", PictureGroup.WORLDS, R.drawable.pic_camp, 0xFF03657D),
    BALLOON(135, "Hot air balloon", PictureGroup.WORLDS, R.drawable.pic_balloon, 0xFF6D92D6),
    PYRAMIDS(168, "Pyramids", PictureGroup.WORLDS, R.drawable.pic_pyramids, 0xFFB1799E),
    WATERFALL(169, "Waterfall", PictureGroup.WORLDS, R.drawable.pic_waterfall, 0xFF86D0D3),
    TRAIN(170, "Steam train", PictureGroup.WORLDS, R.drawable.pic_train, 0xFFBA8B97),
    OBSERVATORY(171, "Observatory", PictureGroup.WORLDS, R.drawable.pic_observatory, 0xFF242CAC),
    DINOSAUR(172, "Dinosaur", PictureGroup.WORLDS, R.drawable.pic_dinosaur, 0xFFC3C78E),
    DRIVEIN(173, "Drive-in", PictureGroup.WORLDS, R.drawable.pic_drivein, 0xFF5633CB),
    DINER(174, "Diner", PictureGroup.WORLDS, R.drawable.pic_diner, 0xFF9E4877),
    SUBMARINE(175, "Submarine", PictureGroup.WORLDS, R.drawable.pic_submarine, 0xFF48D2D6),
    TEMPLE(176, "Temple", PictureGroup.WORLDS, R.drawable.pic_temple, 0xFFD3AECD),
    CANDY(177, "Candy house", PictureGroup.WORLDS, R.drawable.pic_candy, 0xFFEEB3CF),
    COASTER(178, "Roller coaster", PictureGroup.WORLDS, R.drawable.pic_coaster, 0xFF609FEB),
    CRYSTALS(179, "Crystals", PictureGroup.WORLDS, R.drawable.pic_crystals, 0xFF2D0B7A),
    POPCORN(136, "Popcorn", PictureGroup.MOVIES, R.drawable.pic_popcorn, 0xFFE89428),
    GAMEPAD(137, "Controller", PictureGroup.MOVIES, R.drawable.pic_gamepad, 0xFF57B876),
    GLASSES_3D(138, "3D glasses", PictureGroup.MOVIES, R.drawable.pic_glasses3d, 0xFFEDB041),
    ARCADE(139, "Arcade machine", PictureGroup.MOVIES, R.drawable.pic_arcade, 0xFF1E9EDD),
    TV(140, "Old TV", PictureGroup.MOVIES, R.drawable.pic_tv, 0xFFCE74A9),
    SODA(141, "Soda", PictureGroup.MOVIES, R.drawable.pic_soda, 0xFFDC6743),
    TICKET(142, "Tickets", PictureGroup.MOVIES, R.drawable.pic_ticket, 0xFF239B8F),
    VINYL(143, "Record", PictureGroup.MOVIES, R.drawable.pic_vinyl, 0xFF943EC1),
    PIZZA(144, "Pizza", PictureGroup.MOVIES, R.drawable.pic_pizza, 0xFF2E9F9C),
    CLAPPER(145, "Clapperboard", PictureGroup.MOVIES, R.drawable.pic_clapper, 0xFF168C94),
    HEADPHONES(146, "Headphones", PictureGroup.MOVIES, R.drawable.pic_headphones, 0xFF5843C4),
    REEL(147, "Film reel", PictureGroup.MOVIES, R.drawable.pic_reel, 0xFFD5873A),
    MOVIECAM(180, "Movie camera", PictureGroup.MOVIES, R.drawable.pic_moviecam, 0xFF358ED6),
    CHAIR(181, "Director's chair", PictureGroup.MOVIES, R.drawable.pic_chair, 0xFFF0BB49),
    REMOTE(182, "Remote", PictureGroup.MOVIES, R.drawable.pic_remote, 0xFF8857CF),
    AWARD(183, "Star award", PictureGroup.MOVIES, R.drawable.pic_award, 0xFFD2466D),
    BURGER(184, "Burger", PictureGroup.MOVIES, R.drawable.pic_burger, 0xFF74CA7D),
    ICECREAM(185, "Ice cream", PictureGroup.MOVIES, R.drawable.pic_icecream, 0xFFA48AE9),
    DONUT(186, "Donut", PictureGroup.MOVIES, R.drawable.pic_donut, 0xFF62B7D8),
    BOOMBOX(187, "Boombox", PictureGroup.MOVIES, R.drawable.pic_boombox, 0xFFC26DCD),
    GUITAR(188, "Guitar", PictureGroup.MOVIES, R.drawable.pic_guitar, 0xFFDA6F54),
    VHS(189, "Video tape", PictureGroup.MOVIES, R.drawable.pic_vhs, 0xFF48B0BF),
    DICE(190, "Dice", PictureGroup.MOVIES, R.drawable.pic_dice, 0xFF6F5FDB),
    SOFA(191, "Sofa", PictureGroup.MOVIES, R.drawable.pic_sofa, 0xFF3DB197),
    SPIRAL(148, "Spiral", PictureGroup.LIGHT, R.drawable.pic_spiral, 0xFF270150),
    FLAME(149, "Flame", PictureGroup.LIGHT, R.drawable.pic_flame, 0xFF43010D),
    WAVE(150, "Wave", PictureGroup.LIGHT, R.drawable.pic_wave, 0xFF00313B),
    BLOOM(151, "Flower", PictureGroup.LIGHT, R.drawable.pic_bloom, 0xFF370120),
    KNOT(152, "Ribbon", PictureGroup.LIGHT, R.drawable.pic_knot, 0xFF090251),
    SUNRISE(153, "Sunrise", PictureGroup.LIGHT, R.drawable.pic_sunrise, 0xFF420342),
    ORBIT(154, "Rings", PictureGroup.LIGHT, R.drawable.pic_orbit, 0xFF020D51),
    PEAKS(155, "Mountains", PictureGroup.LIGHT, R.drawable.pic_peaks, 0xFF022755),
    STAR(192, "Star", PictureGroup.LIGHT, R.drawable.pic_star, 0xFF452901),
    HEART(193, "Heart", PictureGroup.LIGHT, R.drawable.pic_heart, 0xFF460128),
    BOLT(194, "Lightning", PictureGroup.LIGHT, R.drawable.pic_bolt, 0xFF00224D),
    MOONLIGHT(195, "Moon", PictureGroup.LIGHT, R.drawable.pic_moonlight, 0xFF030549),
    DIAMOND(196, "Diamond", PictureGroup.LIGHT, R.drawable.pic_diamond, 0xFF011D59),
    BUTTERFLY(197, "Butterfly", PictureGroup.LIGHT, R.drawable.pic_butterfly, 0xFF330145),
    SOUND(198, "Sound", PictureGroup.LIGHT, R.drawable.pic_sound, 0xFF160151),
    LEAF(199, "Leaf", PictureGroup.LIGHT, R.drawable.pic_leaf, 0xFF003B2A),
    ;

    val backdrop: Color get() = Color(backdropColour)

    companion object {
        /** Kids always get the hot air balloon */
        val KIDS = BALLOON

        /**
         * What each old sea friend turned into: a row per animal (saved as 0 to 7), in the order of the 8 old colours.
         * Tower (server/benflix_seafriends.py) and the browser (js/pictures.js) have the same list.
         */
        private val seaFriends =
            listOf(
                // Fish
                listOf(PLANET, ISLAND, PIRATE, HEROINE, HEADPHONES, TV, GAMEPAD, VIKING),
                // Whale
                listOf(WIZARD, ASTRONAUT, DIVER, LIGHTHOUSE, FARM, CASTLE, PIZZA, IGLOO),
                // Octopus
                listOf(CINEMA, ARCADE, ROBOT, DETECTIVE, CITY, NINJA, ARCHER, CITY),
                // Jellyfish
                listOf(VINYL, ORBIT, WAVE, POPCORN, KNOT, BLOOM, WAVE, PEAKS),
                // Turtle
                listOf(SPIRAL, DIVER, MUSHROOMS, DESERT, CABIN, PAGODA, TREEHOUSE, CABIN),
                // Crab
                listOf(HEADPHONES, PILOT, TICKET, COWBOY, POPSTAR, SAMURAI, MUSHROOMS, WINDMILL),
                // Puffer
                listOf(FERRIS, WINDMILL, CLAPPER, SODA, ROCKET, POPSTAR, TICKET, ROCKET),
                // Starfish
                listOf(KNOT, ROCKET, CAMP, REEL, ORBIT, SUNRISE, ROBOT, ORBIT),
            )

        /** True for a saved number that stands for a picture, an old sea friend too */
        fun isKnown(number: Int): Boolean = number in seaFriends.indices || entries.any { it.number == number }

        /** The picture a saved [number] stands for. An old sea friend becomes a new one close to the colour [id] had. */
        fun saved(
            id: UUID,
            number: Int,
        ): ProfilePicture? =
            seaFriends.getOrNull(number)?.let { it[ProfileColours.get(id)?.themeIndex() ?: number] }
                ?: entries.firstOrNull { it.number == number }

        /** The picture [id] picked, or null when they never did. Read on the main thread. */
        fun picked(id: UUID): ProfilePicture? = AvatarChoices.get(id)?.let { saved(id, it) }

        /** The picture for someone without one: always the same for each person, and the Kids one for a profile named Kids */
        fun automatic(
            id: UUID,
            name: String?,
        ): ProfilePicture =
            if (name?.trim().equals("kids", ignoreCase = true)) {
                KIDS
            } else {
                saved(id, Math.floorMod(id.hashCode(), seaFriends.size)) ?: ASTRONAUT
            }

        /** The picture [id] picked, otherwise their automatic one */
        fun shown(
            id: UUID,
            name: String?,
        ): ProfilePicture = picked(id) ?: automatic(id, name)
    }
}

/**
 * A profile picture, always round. It is read in the background at about the size it is shown and then kept, so a row of
 * them stays quick on older TVs; until it is there (a blink) the circle has the picture's colour.
 */
@Composable
fun ProfilePictureImage(
    picture: ProfilePicture,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
) {
    AsyncImage(
        model = picture.res,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        alpha = alpha,
        modifier = modifier.clip(CircleShape).background(picture.backdrop.copy(alpha = alpha)),
    )
}

/**
 * The same picture as a [size] x [size] JPEG, for saving to the person's Jellyfin account (so Jellyfin's own apps show
 * it too).
 */
fun profilePictureJpeg(
    context: Context,
    picture: ProfilePicture,
    size: Int,
): ByteArray {
    val options = BitmapFactory.Options().apply { inScaled = false }
    val full = BitmapFactory.decodeResource(context.resources, picture.res, options)
    val small = Bitmap.createScaledBitmap(full, size, size, true)
    return ByteArrayOutputStream().use { out ->
        small.compress(Bitmap.CompressFormat.JPEG, 90, out)
        out.toByteArray()
    }
}
