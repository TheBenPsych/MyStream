package com.github.damontecres.wholphin.services

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** Benflix: Tower's helper is older than this app needs, and what is waiting for the setup command */
data class TowerSetupNeed(
    val have: Int,
    val need: Int,
    /** Plain words for each thing that starts working once the setup command has run */
    val waiting: List<String>,
)

/**
 * Redesign 2 (Server and Settings, approved ss-p-setup): when the helper on Tower came from an older setup than
 * this app needs, the Server page shows a yellow card with the setup command (Copy + "Where do I paste it?") and
 * Ben gets a note on Home. The helper says which setup it came from on /health ("setup"); helpers from before
 * this check don't say, which counts as 0. Can't reach Tower (away from home, Tower off) = no card.
 */
@Singleton
class TowerSetupCheck
    @Inject
    constructor(
        private val helper: GameLibraryClient,
    ) {
        private val _need = MutableStateFlow<TowerSetupNeed?>(null)

        /** null = Tower is up to date (or couldn't be asked) */
        val need: StateFlow<TowerSetupNeed?> = _need

        @Volatile
        private var checkedAt = 0L

        /** Asks Tower (at most once a minute unless [fresh]) and returns what's waiting, or null */
        suspend fun check(fresh: Boolean = false): TowerSetupNeed? {
            val now = System.currentTimeMillis()
            if (!fresh && now - checkedAt < MIN_GAP_MS) return _need.value
            checkedAt = now
            val have =
                try {
                    helper.getJson("/health").optInt("setup", 0)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.i(ex, "Setup check: couldn't ask Tower")
                    return _need.value
                }
            _need.value =
                if (have >= SETUP_NEEDED) {
                    null
                } else {
                    TowerSetupNeed(
                        have = have,
                        need = SETUP_NEEDED,
                        waiting = WAITING.filterKeys { it > have }.values.flatten(),
                    )
                }
            return _need.value
        }

        companion object {
            /**
             * Bump this (and SETUP_VERSION in server/benflix-games-helper.py, and SETUP_NEEDED in web server.js)
             * whenever a change only works after the setup command runs again, and say what it is in [WAITING].
             */
            const val SETUP_NEEDED = 25

            /** For each setup number, what starts working once Tower has it */
            val WAITING: Map<Int, List<String>> =
                mapOf(
                    1 to
                        listOf(
                            "Glowfin can tell you when Tower needs this command (this card)",
                            "Anything from the last few updates that said it needs the setup command again",
                        ),
                    2 to
                        listOf(
                            "Safer ebook reading: book pages can't run hidden code",
                            "Other websites can't show Glowfin inside their pages",
                        ),
                    3 to
                        listOf(
                            "Kids accounts in the web browser only see titles rated for kids",
                            "Games in more console folders (like ps1 or fds) play everywhere",
                        ),
                    4 to
                        listOf(
                            "Kids game choices, and the \"Games that didn't start\" list",
                            "Games on more than one disc, and browser play for games made of several files",
                            "Drive health from Scrutiny on the Server page",
                        ),
                    5 to
                        listOf(
                            "The family can ask for music (it waits for Ben's Approve)",
                        ),
                    6 to
                        listOf(
                            "The Lobby: a 3D room in web Glowfin to watch together, chat and play pool",
                        ),
                    7 to
                        listOf(
                            "TVs find Tower on the Wi-Fi by themselves, even after Tower's address changes",
                        ),
                    8 to
                        listOf(
                            "Phones and TVs learn every way to reach Tower (home, internet name, Tailscale) so they never get stuck on one",
                        ),
                    9 to
                        listOf(
                            "Tower installs helper updates by itself, only when nobody is watching (this is the last time you'll need this command)",
                        ),
                    11 to
                        listOf(
                            "Music remembers what you played, your pins and your recent searches on every screen",
                        ),
                    12 to
                        listOf(
                            "Artist pages show their popular songs and Fans also like, artists get photos overnight, and your playlists get Songs to add",
                        ),
                    13 to
                        listOf(
                            "Send music to someone in the family, and find a song by a line of its words",
                        ),
                    14 to
                        listOf(
                            "Music gets Discover weekly, Release radar, a daylist, This is mixes, Fresh on Glowfin and skip learning",
                        ),
                    15 to
                        listOf(
                            "When Radarr or Sonarr swap in a better copy, the movie or episode keeps its first date and doesn't show as new again",
                        ),
                    16 to
                        listOf(
                            "What's the hold-up? on request pages: why something you said yes to hasn't arrived yet",
                        ),
                    17 to
                        listOf(
                            "Anime movies go into their show's Specials, in story order, and anime shows get Missing pieces",
                        ),
                    18 to
                        listOf(
                            "Server > Tower > What happened lately: Tower's black box, crash check, freeze timer and changes diary",
                        ),
                    19 to
                        listOf(
                            "Specials & bonus: looking for missing story specials inside complete-series packs (connects Prowlarr)",
                        ),
                    20 to
                        listOf(
                            "Angler: books, audiobook checks, just this song, playlists, follows and Drop folders",
                        ),
                    21 to
                        listOf(
                            "TV sound and word subtitles: Tower fixes DTS-only sound and picture subtitles at night",
                        ),
                    22 to
                        listOf(
                            "Night jobs run on your own clock, not 5 hours early",
                            "Stuck apps: an app that stops answering gets one restart by itself",
                        ),
                    23 to
                        listOf(
                            "App space: old app versions cleared at night, app logs kept under 50 MB, a warning at 80% full",
                            "Report a problem keeps a picture of the screen and the last minute of the log",
                        ),
                    24 to
                        listOf(
                            "Small problems on Tower are noted, and the repeating ones show on Server > Something's wrong > Tower is slow or off",
                        ),
                    25 to
                        listOf(
                            "About 1,400 live channels instead of 600, with new types like Music, Local news and Game shows",
                        ),
                )

            /** The command, exactly as Ben pastes it into Unraid's Terminal */
            const val COMMAND =
                "true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/" +
                    "benflix-games-helper-setup.sh | bash ; true"

            const val WHERE =
                "On your computer, open Unraid in the browser (http://tower, or Tower's home address), " +
                    "click the Terminal button (the >_ icon at the top right), paste the command, and press Enter. " +
                    "It takes about a minute, and Glowfin keeps working while it runs."

            private const val MIN_GAP_MS = 60_000L
        }
    }
