package com.github.damontecres.wholphin.ui.main

/*
 * The Server page from scratch (Ben 2026-12-27, "throw everything out"): 54 pages became four words, Today, People,
 * Library and Tower. Every older page still works and sits behind one of them; this file says where. The browser's
 * list is SPOTS in server/web/js/portal.js.
 */

/** The four words along the top */
internal enum class ServerSpot(
    val word: String,
) {
    TODAY("Today"),
    PEOPLE("People"),
    LIBRARY("Library"),
    TOWER("Tower"),
}

/** A page made only of lines (or the six sentences), and the page Back goes to; null is the word itself */
internal enum class ServerPage(
    val spot: ServerSpot,
    val title: String,
    val line: String,
    val words: String = "",
) {
    WRONG(ServerSpot.TODAY, "Something's wrong", "Say what is going wrong, and Tower looks for the cause", "help fix broken problem"),
    BY_ITSELF(ServerSpot.TOWER, "What Tower does by itself", "Seven jobs, each with a switch", "night jobs on off switch"),
    LATELY(ServerSpot.TOWER, "What happened lately", "The week, crashes and changes", "health diary"),
    SETUP_ALL(ServerSpot.TOWER, "Setup and add-ons", "The setup command, add-ons and lists"),
    RESTART(ServerSpot.TOWER, "Restart", "Jellyfin, one app, or all of Tower", "reboot"),
}

/** One of the six plain sentences: Tower's card of the same name runs the checks ([more] are the pages that look closer) */
internal enum class ServerWrong(
    val card: String,
    val title: String,
    val line: String,
) {
    VIDEO("wrongvideo", "A video won't play", "or it stops and stutters"),
    SOUND("wrongsound", "The sound or words are wrong", "no sound, wrong language, late subtitles"),
    MISSING("wrongmissing", "A movie or episode is missing", "you asked for it and it never came"),
    ACCESS("wrongaccess", "Someone can't get in", "password, or not working away from home"),
    GAME("wronggame", "A game won't start", "or it plays badly"),
    SLOW("wrongslow", "Tower is slow or off", "or a TV can't find it"),
    ;

    val more: List<ServerLine>
        get() =
            when (this) {
                VIDEO -> {
                    listOf(ServerPart.NOW.asLine()) +
                        listOf(
                            ServerTool.DEVICE_CHECK,
                            ServerTool.DEVICE_CHECKS,
                            ServerTool.APP_HEALTH,
                            ServerTool.SPEED,
                            ServerTool.CONVERT,
                        ).map { it.asLine() }
                }

                SOUND -> {
                    listOf(ServerTool.TRACKS, ServerTool.TV_READY).map { it.asLine() } + ServerPart.PROBLEMS.asLine()
                }

                MISSING -> {
                    listOf(ServerTool.DOWNLOADS, ServerTool.MISSING, ServerTool.CHECKUP, ServerTool.SOURCES).map { it.asLine() }
                }

                ACCESS -> {
                    listOf(ServerTool.AWAY, ServerTool.VERSIONS).map { it.asLine() }
                }

                GAME -> {
                    listOf(ServerTool.GAMES, ServerTool.GAME_STREAM, ServerTool.GAME_CHECKS).map { it.asLine() }
                }

                SLOW -> {
                    listOf(ServerTool.HEALTH, ServerTool.APPS, ServerTool.SPEED, ServerTool.SMALL, ServerTool.SOURCES).map { it.asLine() }
                }
            }
}

/** An older page that isn't one of Tower's tools */
internal enum class ServerPart(
    val spot: ServerSpot,
    val up: ServerPage?,
    val title: String,
    val line: String,
    val words: String,
) {
    WEEK(ServerSpot.TOWER, ServerPage.LATELY, "This week", "Tower's week, and your Sunday report card", "summary"),
    PROBLEMS(ServerSpot.TODAY, ServerPage.WRONG, "Problems", "Reported by the family, and from the server", "errors log reports"),
    NOW(ServerSpot.TODAY, null, "Right now", "Who's watching, and how hard the server works for it", "watching streams stop pause"),
    ACTIVITY(ServerSpot.PEOPLE, null, "What everyone watched", "Who watches what, and when", "activity hours"),
}

/** Tower's tools: where each sits, its name, one line, Tower's card when it has one, and other words people look for */
internal enum class ServerTool(
    val spot: ServerSpot,
    val up: ServerPage?,
    val title: String,
    val line: String,
    val card: String? = null,
    val words: String = "",
) {
    // Today, Something's wrong
    DEVICE_CHECK(
        ServerSpot.TODAY,
        ServerPage.WRONG,
        "Check this device",
        "Find problems here, then a report for Claude",
        words = "tv phone test",
    ),
    DEVICE_CHECKS(
        ServerSpot.TODAY,
        ServerPage.WRONG,
        "Device checks",
        "Each TV, phone and browser's last check",
        card = "devicechecks",
    ),
    APP_HEALTH(ServerSpot.TODAY, ServerPage.WRONG, "Glowfin problems", "Crashes and failed plays on each screen", card = "apphealth"),
    SMALL(
        ServerSpot.TODAY,
        ServerPage.WRONG,
        "Small problems this week",
        "Small things that keep going wrong",
        card = "smallproblems",
    ),
    SPEED(
        ServerSpot.TODAY,
        ServerPage.WRONG,
        "Speed",
        "How fast each screen opens and plays",
        card = "speed",
        words = "internet stutter startup slow",
    ),
    CONVERT(ServerSpot.TODAY, ServerPage.WRONG, "Converting", "How Tower converts for your TVs", card = "convert", words = "transcoding"),
    TRACKS(
        ServerSpot.TODAY,
        ServerPage.WRONG,
        "Track names",
        "Sound and subtitle names that read well",
        words = "audio labels languages",
    ),
    AWAY(ServerSpot.TODAY, ServerPage.WRONG, "Away check", "Can people reach Tower from outside", card = "away", words = "internet remote"),
    SOURCES(
        ServerSpot.TODAY,
        ServerPage.WRONG,
        "Outside sites",
        "Which sites answer, and which backups are in use",
        card = "sources",
    ),
    GAMES(ServerSpot.TODAY, ServerPage.WRONG, "Games that didn't start", "Games that failed to open"),
    GAME_STREAM(ServerSpot.TODAY, ServerPage.WRONG, "Game streaming", "Games Tower plays and sends to your TV", card = "gamestream"),
    GAME_CHECKS(ServerSpot.TODAY, ServerPage.WRONG, "Game checks", "Which devices could stream a big game", card = "gamechecks"),
    FIX_LIST(
        ServerSpot.TODAY,
        ServerPage.WRONG,
        "Tell Claude",
        "What you marked Not right, gathered for Claude",
        card = "fixlist",
        words = "fix list report",
    ),

    // People
    VERSIONS(ServerSpot.PEOPLE, null, "Glowfin versions", "Who needs to update", words = "out of date"),
    MESSAGES(ServerSpot.PEOPLE, null, "Pop-up message", "Send a note to someone's screen", words = "message everyone"),
    KIDS_RATINGS(ServerSpot.PEOPLE, null, "Kids titles with no rating", "Say how old you have to be for each", words = "kids ratings age"),

    // Library
    DOWNLOADS(ServerSpot.LIBRARY, null, "Coming in", "What's downloading, and stuck ones", words = "downloads sonarr radarr"),

    // Ben 2026-12-15: Sonarr's missing list split in two, real episodes first and specials apart
    MISSING(
        ServerSpot.LIBRARY,
        null,
        "Missing episodes",
        "Real episodes you still need, specials kept apart",
        card = "missing",
    ),
    POSTERS(ServerSpot.LIBRARY, null, "Posters to fix", "Missing, blurry or wrong-shaped posters", words = "pictures art fix posters"),
    SPACE(ServerSpot.LIBRARY, null, "Biggest movies and shows", "What takes the most space", words = "what takes space"),
    TIDY(ServerSpot.LIBRARY, null, "Videos that need a look", "The night-time play test, and a tidy-up list", words = "tidy play test"),
    CHECKUP(
        ServerSpot.LIBRARY,
        null,
        "Find a better copy",
        "Low quality movies, no trailer, no subtitles",
        words = "library checkup",
    ),
    MUSIC(
        ServerSpot.LIBRARY,
        null,
        "Music files",
        "Tidy up old music, and a folder for new songs",
        words = "tidy up old music drop folder soulsync leftovers",
    ),
    SCAN(ServerSpot.LIBRARY, null, "Look in one library", "Look for new files in just one", words = "scan refresh new files"),

    // Tower
    APPS(ServerSpot.TOWER, null, "Apps", "Sonarr, Radarr and the rest", words = "your apps docker"),
    DRIVES(
        ServerSpot.TOWER,
        null,
        "Drives",
        "How healthy and how full each one is, and what is on it",
        card = "drivemap",
        words = "disks full storage",
    ),
    HEALTH(
        ServerSpot.TOWER,
        ServerPage.LATELY,
        "How Tower is doing",
        "Heat, parts, and the last 24 hours",
        card = "health",
        words = "temperature memory freeze watchdog",
    ),
    CRASHES(ServerSpot.TOWER, ServerPage.LATELY, "Crash notebook", "The black box before a crash", card = "crashes"),
    DIARY(ServerSpot.TOWER, ServerPage.LATELY, "Changes diary", "What changed on Tower", card = "diary"),
    UPDATES(ServerSpot.TOWER, ServerPage.BY_ITSELF, "Update the apps", "Tower's apps update one at a time, at night", card = "updates"),
    UNSTICK(
        ServerSpot.TOWER,
        ServerPage.BY_ITSELF,
        "Apps that get stuck",
        "An app that stops answering gets a restart",
        card = "unstick",
    ),
    DOCKER_SPACE(
        ServerSpot.TOWER,
        ServerPage.BY_ITSELF,
        "Clear out old files",
        "Old app versions and big logs, cleared at night",
        card = "dockerspace",
        words = "app space",
    ),
    TV_READY(
        ServerSpot.TOWER,
        ServerPage.BY_ITSELF,
        "Sound and subtitles for every TV",
        "Files every TV plays, fixed at night",
        card = "tvready",
    ),
    ANIME_MOVIES(ServerSpot.TOWER, ServerPage.BY_ITSELF, "Anime movies", "Anime movies into their shows", card = "animemovies"),
    BACKUP(ServerSpot.TOWER, ServerPage.BY_ITSELF, "Safety copy", "A copy of Glowfin's settings", card = "backup", words = "save"),
    HEALTH_FIX(ServerSpot.TOWER, ServerPage.BY_ITSELF, "Warn me and fix it", "What Tower fixed by itself", card = "healthfix"),
    ONE_PACE(ServerSpot.TOWER, ServerPage.BY_ITSELF, "One Pace", "Sort One Pace into its seasons", card = "onepace"),
    SPECIALS(
        ServerSpot.TOWER,
        ServerPage.BY_ITSELF,
        "Specials and bonus videos",
        "Specials and bonus videos for shows",
        card = "specialsbonus",
    ),
    SKIPPED_GROUPS(
        ServerSpot.TOWER,
        ServerPage.BY_ITSELF,
        "Skipped uploaders",
        "Uploaders skipped after two bad copies",
        card = "groups",
    ),
    CHORES(
        ServerSpot.TOWER,
        ServerPage.BY_ITSELF,
        "Every job on Tower",
        "Glowfin's jobs and Jellyfin's",
        card = "jobs",
        words = "chores tasks scheduled",
    ),
    SETUP(ServerSpot.TOWER, ServerPage.SETUP_ALL, "Setup command", "Tower's setup and updates", words = "helper terminal"),
    ADDONS(ServerSpot.TOWER, ServerPage.SETUP_ALL, "Jellyfin add-ons", "Add-ons and their updates", card = "addons", words = "plugins"),
    BOOKS(ServerSpot.TOWER, ServerPage.SETUP_ALL, "Book lists and keys", "Lists for the Books page", words = "nyt bestsellers myanimelist"),
    TRY(ServerSpot.TOWER, ServerPage.SETUP_ALL, "Test drive", "Try new things, one at a time", card = "try"),
    JELLYFIN(ServerSpot.TOWER, ServerPage.SETUP_ALL, "Rarely needed", "These stay in Jellyfin", card = "jellyfin"),
    ;

    companion object {
        /** The pages of the seven jobs, for a Tower that can't switch them on and off yet */
        val jobs: List<ServerTool> = listOf(UPDATES, UNSTICK, DOCKER_SPACE, TV_READY, ANIME_MOVIES, BACKUP)
    }
}

/** One page in a list: what it is called, and where it lives */
internal data class ServerLine(
    val key: String,
    val title: String,
    val line: String,
    val spot: ServerSpot,
    val up: ServerPage? = null,
    val words: String = "",
    val part: ServerPart? = null,
    val tool: ServerTool? = null,
)

internal fun ServerPart.asLine(): ServerLine = ServerLine("part-$name", title, line, spot, up, words, part = this)

internal fun ServerTool.asLine(): ServerLine = ServerLine(name, title, line, spot, up, words, tool = this)

internal fun ServerPage.asLine(): ServerLine = ServerLine("page-$name", title, line, spot, null, words)

internal object ServerMap {
    /** Every page behind the four words */
    val lines: List<ServerLine> by lazy {
        ServerPage.entries.map { it.asLine() } + ServerPart.entries.map { it.asLine() } + ServerTool.entries.map { it.asLine() }
    }

    fun line(key: String): ServerLine? = lines.firstOrNull { it.key == key }

    /** Settings' "Find a setting": every page whose name, short line, word or extra words have it */
    fun find(query: String): List<ServerLine> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return lines.filter { "${it.title} ${it.line} ${it.spot.word} ${it.words}".lowercase().contains(q) }
    }

    /** What is open when a page is reached from outside: the page it sits on, then the page itself */
    fun trailTo(line: ServerLine): List<String> = listOfNotNull(line.up?.asLine()?.key, line.key)

    /** The page Tower means when a card's button says where to go (benflix_wrong.py) */
    fun go(name: String): ServerLine? =
        when (name) {
            "now" -> ServerPart.NOW.asLine()
            "problems" -> ServerPart.PROBLEMS.asLine()
            "apps" -> ServerTool.APPS.asLine()
            "chores" -> ServerTool.CHORES.asLine()
            "drives" -> ServerTool.DRIVES.asLine()
            "space" -> ServerTool.SPACE.asLine()
            "devicecheck" -> ServerTool.DEVICE_CHECK.asLine()
            "speedtest" -> ServerTool.SPEED.asLine()
            "tidy" -> ServerTool.TIDY.asLine()
            "tracks" -> ServerTool.TRACKS.asLine()
            "downloads" -> ServerTool.DOWNLOADS.asLine()
            "games" -> ServerTool.GAMES.asLine()
            else -> ServerTool.entries.firstOrNull { it.card == name }?.asLine()
        }
}

/**
 * Opens the Server page on one of its pages ([ServerLine.key]): set just before going there, read once by it.
 * Settings' "Find a setting" uses it to land right on a Server page.
 */
object ServerPageJump {
    @Volatile
    var key: String? = null

    fun take(): String? {
        val out = key
        key = null
        return out
    }
}
