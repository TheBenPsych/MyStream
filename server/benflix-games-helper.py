"""
Benflix games helper: a tiny web service on the Unraid server (port 8097).

- Benflix asks it for the game list. It checks the person is signed in to Jellyfin (and isn't a kids
  account), then reads the games from RomM using the RomM login saved on the server. So nobody has to
  type a RomM login on the TV.
- Games play ON the TV or phone: Benflix downloads the game's files (/api/rom), any BIOS files it needs
  (/api/bios) and the person's saves (/api/save) from here, and sends the saves back when they quit.
  Saves are kept per Jellyfin account in /saves/<account id>/<game id>/.
- Server page tools (admin only): apps, downloads, how busy Tower is, track tidy. See benflix_server_tools.py.
- Music (admin only): ask for songs and albums (Lidarr does the downloading), playlists, the Music Drop
  folder and the music tidy-up. See benflix_music.py.
- Books (everyone): manga, ebooks and audiobooks from Tower's book folders, your place in each, and asking
  for books (LazyLibrarian does the downloading). See benflix_books.py.
- Benflix in a web browser: open http://<server>:8097 and anyone signs in with their Benflix name.
  The app is in web/ next to this file (benflix_web.py serves it and keeps it up to date from GitHub).
  /api/web/login signs in through Jellyfin, /api/web/jf/... passes the browser's requests on to
  Jellyfin, and /api/web/stream/... streams video (so the browser only talks to this helper).
  The old tools page (benflix-web.html) is only used if web/ is missing.

Settings come from environment variables: ROMM_URL, ROMM_USER, ROMM_PASS, JELLYFIN_URL.
Started by benflix-games-helper-setup.sh. Only uses the Python standard library.
"""

import calendar
import base64
import gzip
import hashlib
import hmac
import json
import os
import re
import shutil
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

try:  # Server > Health's outside-sources card (Backups F11, Ben 2026-12-08)
    import benflix_sources as _sources
except ImportError:  # the hourly self-update hasn't copied it yet
    _sources = None

try:  # MyAnimeList: Jikan first, the official MyAnimeList site when Jikan can't be reached (benflix_mal.py, 2026-12-15)
    import benflix_mal as _mal
except ImportError:  # pragma: no cover
    _mal = None

try:  # Free Live TV channels for Jellyfin, checked nightly (benflix_livetv.py next to this file)
    import benflix_livetv as livetv
except ImportError:
    livetv = None

try:  # Where the intro and credits really are, worked out on Tower (benflix_skips.py next to this file)
    import benflix_skips as skips
except ImportError:
    skips = None

try:  # Benflix in a web browser (the files, Quick Connect, video), in benflix_web.py next to this file
    import benflix_web as web
except ImportError:
    web = None

try:  # Music requests (Lidarr), the Music Drop folder and the music tidy-up, in benflix_music.py next to this file
    import benflix_music as music
except ImportError:
    music = None

try:  # Books: manga, ebooks and audiobooks, your places, and asking for books, in benflix_books.py next to this file
    import benflix_books as books
except ImportError:
    books = None

try:  # Harbor's music, books and manga pages (Harbor redesign 3), in benflix_harbor_media.py next to this file
    import benflix_harbor_media as harbor_media
except Exception:
    harbor_media = None

try:  # Benflix Server page tools (admin only), in benflix_server_tools.py next to this file
    import benflix_server_tools as tools
except ImportError:
    tools = None

try:  # Report card, tidy-up, night-time play test and subtitle fixer, in benflix_care.py next to this file
    import benflix_care as care
except ImportError:
    care = None

try:  # Better copies from Radarr/Sonarr keep their first "date added", so they don't show as new, in benflix_arrivals.py
    import benflix_arrivals as arrivals
except ImportError:
    arrivals = None

try:  # Real frames from the movie files for the Scene by scene game (benflix_scenes.py next to this file)
    import benflix_scenes as scenes
except ImportError:
    scenes = None

try:  # Famous lists tab on Movies and Shows (IMDb Top 250, Oscars, Emmys), in benflix_famous.py
    import benflix_famous as famous
except ImportError:
    famous = None
try:  # Requests > For you: each person's picks with the reason, and Finish what you started (benflix_foryou.py, 2026-12-27)
    import benflix_foryou as foryou
except ImportError:
    foryou = None
try:  # Requests > Coming soon: ready at home this week, and in theaters (benflix_coming.py, 2026-12-27)
    import benflix_coming as coming
except ImportError:
    coming = None
try:  # Anime movies go into their show's Specials, plus Missing pieces and filler labels, in benflix_specials.py
    import benflix_specials as specials
except ImportError:
    specials = None

try:  # Watch order on every title page (anime MAL first, movie series, ready-made orders) with tracking, in benflix_watchorder.py
    import benflix_watchorder as watchorder
except ImportError:
    watchorder = None

try:  # Sub and dub for every anime show and movie, one list for the app and the browser (benflix_subdub.py, 2026-12-18)
    import benflix_subdub as subdub
except ImportError:
    subdub = None

try:  # The name someone meant when they typed it wrong in Search (benflix_spelling.py, 2026-12-26)
    import benflix_spelling as spelling
except ImportError:
    spelling = None

try:  # Old sea friend drawings on people's accounts become the new pictures (benflix_seafriends.py, 2026-12-23)
    import benflix_seafriends as seafriends
except ImportError:
    seafriends = None

try:  # Specials and bonus videos for shows: labels, pack hunting and sorting, in benflix_extras.py
    import benflix_extras as extras
except ImportError:
    extras = None

try:  # One Pace (the One Piece fan edit): sorts the One Pace Drop folder into arcs with titles and posters, in benflix_onepace.py
    import benflix_onepace as onepace
except ImportError:
    onepace = None

try:  # Fix posters: blurry poster finder and night-time fill of missing pictures, in benflix_posters.py
    import benflix_posters as posters
except ImportError:
    posters = None

try:  # Tower's jobs list, nightly safety copy, away check and the Test drive and Fix list, in benflix_keeper.py
    import benflix_keeper as keeper
except ImportError:
    keeper = None

try:  # Server > Health: the black box, crash notebook, parts and changes diary, in benflix_health.py
    import benflix_health as health
except ImportError:
    health = None

try:  # Tower looking after itself (Idea Box 30): let go when paused, watched downloads first, drive list, night updates
    import benflix_nightwatch as nightwatch
except ImportError:
    nightwatch = None

try:  # Ben 2026-12-27: the Server page's "Something's wrong" and "What Tower does by itself"
    import benflix_wrong as wrong
except ImportError:
    wrong = None

try:  # Batch list 1 (A3 + A4): a sound track every TV plays, and word subtitles made from picture ones, at night
    import benflix_tvready as tvready
except ImportError:
    tvready = None

try:  # Batch list 1 (D2): an app that stops answering gets one restart by itself
    import benflix_unstick as unstick
except ImportError:
    unstick = None

try:  # Batch list 2 (I1): Report a problem keeps a picture of the screen and the last minute of the app's log
    import benflix_reports as reports
except ImportError:
    reports = None

try:  # Check this TV / phone / browser (Ben 2026-12-09): test clips, line speed, drive wake and the saved reports
    import benflix_devicecheck as devicecheck
except ImportError:
    devicecheck = None

try:  # Batch list 2 (H1): unused app versions cleared at night, app logs kept small, warning when docker.img fills
    import benflix_dockerspace as dockerspace
except ImportError:
    dockerspace = None

try:  # Game streaming (Ben 2026-12-22): big console games play on Tower and stream to a screen, off until he turns it on
    import benflix_gamestream as gamestream
except ImportError:
    gamestream = None

ROMM_URL = os.environ.get("ROMM_URL", "http://127.0.0.1:8095").rstrip("/")
ROMM_AUTH = "Basic " + base64.b64encode(
    f"{os.environ.get('ROMM_USER', '')}:{os.environ.get('ROMM_PASS', '')}".encode()
).decode()
JELLYFIN_URL = os.environ.get("JELLYFIN_URL", "http://127.0.0.1:8096").rstrip("/")
ROMS = "/ROMs"  # The same folder the game app sees
BIOS = "/bios"  # Games/bios on the server
SAVES = "/saves"  # Games/saves on the server, one folder per Jellyfin account
SAVE_KINDS = {"srm": 16 * 1024 * 1024, "state": 96 * 1024 * 1024, "png": 4 * 1024 * 1024}
# The three save slots from the game menu, each with a picture
for _slot in (1, 2, 3):
    SAVE_KINDS[f"state{_slot}"] = SAVE_KINDS["state"]
    SAVE_KINDS[f"png{_slot}"] = SAVE_KINDS["png"]
PORT = int(os.environ.get("PORT", "8097"))

# Which RetroArch emulator (core) plays each console. Keys are RomM folder names.
CORES = {
    "nes": "mesen",
    "famicom": "mesen",
    "snes": "snes9x",
    "sfam": "snes9x",
    "n64": "mupen64plus_next",
    "gb": "gambatte",
    "gbc": "gambatte",
    "gba": "mgba",
    "nds": "desmume",
    "genesis": "genesis_plus_gx",
    "megadrive": "genesis_plus_gx",
    "genesis-slash-megadrive": "genesis_plus_gx",
    "sms": "genesis_plus_gx",
    "gamegear": "genesis_plus_gx",
    "segacd": "genesis_plus_gx",
    "sega32": "picodrive",
    "psx": "swanstation",
    "ps2": "pcsx2",
    "ngc": "dolphin",
    "gc": "dolphin",
    "wii": "dolphin",
    "psp": "ppsspp",
    "dc": "flycast",
    "dreamcast": "flycast",
    "saturn": "mednafen_saturn",
    "tg16": "mednafen_pce_fast",
    "pce": "mednafen_pce_fast",
    "atari2600": "stella2014",
    "atari-2600": "stella2014",
    "turbografx16--1": "mednafen_pce_fast",
    "turbografx-16": "mednafen_pce_fast",
    "pc-engine": "mednafen_pce_fast",
    "pcengine": "mednafen_pce_fast",
    "tg-cd": "mednafen_pce_fast",
    "pce-cd": "mednafen_pce_fast",
    "atari-7800": "prosystem",
    "atari-lynx": "handy",
    "neo-geo-pocket": "mednafen_ngp",
    "neo-geo-pocket-color": "mednafen_ngp",
    "wsc": "mednafen_wswan",
    "ws": "mednafen_wswan",
    "virtual-boy": "mednafen_vb",
    "coleco": "gearcoleco",
    "arcade": "fbneo",
    "fbneo": "fbneo",
    "mame": "fbneo",
    "cps1": "fbneo",
    "cps2": "fbneo",
    "cps3": "fbneo",
    "neogeoaes": "fbneo",
    "neogeomvs": "fbneo",
    "atari7800": "prosystem",
    "lynx": "handy",
    "ngp": "mednafen_ngp",
    "ngpc": "mednafen_ngp",
    "wonderswan": "mednafen_wswan",
    "wonderswan-color": "mednafen_wswan",
    "virtualboy": "mednafen_vb",
    "msx": "bluemsx",
    "colecovision": "gearcoleco",
    "intellivision": "freeintv",
    "vectrex": "vecx",
    "3do": "opera",
    # Other folder names the app knows (games/Consoles.kt), so games in them don't say "Can't play here yet"
    "fds": "fceumm",
    "sega-cd": "genesis_plus_gx",
    "ps1": "swanstation",
    "playstation": "swanstation",
    "a2600": "stella2014",
    "2600": "stella2014",
    "a7800": "prosystem",
    "7800": "prosystem",
    "atarilynx": "handy",
    "neogeopocket": "mednafen_ngp",
    "neogeopocketcolor": "mednafen_ngp",
    "wonderswancolor": "mednafen_wswan",
    "vb": "mednafen_vb",
    "neo-geo": "fbneo",
    "nintendo-64": "mupen64plus_next",
    "nintendo64": "mupen64plus_next",
    "turbografx16": "mednafen_pce_fast",
    "pcecd": "mednafen_pce_fast",
}

# For games that are a folder of files, the file to start from (best first)
START_FILES = (".m3u", ".cue", ".gdi", ".chd", ".iso", ".rvz", ".wbfs", ".cso", ".pbp")

try:  # The Lobby: a 3D room to walk around in and watch together (who's where, chat, the screens, scores), in benflix_lobby.py
    import benflix_lobby as lobby
    lobby.SAVES_DIR = os.path.join(SAVES, ".benflix", "lobby")  # what each account won, scored and built in the Lobby, one file each
    # The next three and WAREHOUSE_FILE are the old Lobby's, only read the first time someone comes in
    lobby.ARCADE_FILE = os.path.join(SAVES, ".benflix", "arcade-wallets.json")  # Tidepool Arcade tickets/tokens per account
    lobby.BOWL_FILE = os.path.join(SAVES, ".benflix", "bowl-stats.json")  # Bayside Bowl best game, strikes, shoes per account
    lobby.SKATE_FILE = os.path.join(SAVES, ".benflix", "skate-stats.json")  # Low Tide Skate Park best combo, challenges, speed per account
    lobby.LOOK_FILE = os.path.join(SAVES, ".benflix", "lobby-looks.json")  # each account's Lobby character and saved looks
    lobby.WAREHOUSE_FILE = os.path.join(SAVES, ".benflix", "warehouse-stats.json")  # Big Crate Warehouse games, wins and best kart lap per account
except ImportError:
    lobby = None

AWAY_PATH = "/benflix-games"

# Benflix security: pages from inside an ebook (the reader shows them in a frame) may never run their own code.
# Ebooks come from the internet, and a booby-trapped one could otherwise read the reader's sign-in.
BOOK_PAGE_RULES = "script-src 'none'; object-src 'none'; base-uri 'self'; form-action 'none'; frame-ancestors 'self'"

# Benflix: bump this (and SETUP_NEEDED in the app's TowerSetupCheck.kt and web server.js) whenever a change only
# starts working after Ben runs the setup command on Tower again. Older helpers say 0 (they don't send it).
SETUP_VERSION = 25
# 2026-11-16: autosetup now also syncs Recyclarr settings from GitHub (this line makes Tower pick that up)
# 2026-11-16: autosetup now also syncs Benflix custom formats (files.txt) for English or original audio only
# 2026-11-21: autosetup now also keeps Harbor on its newest build

_games = {}  # RomM id -> (platform folder, file name)
_tokens = {}  # Jellyfin token -> (time it was checked, account id, is admin)
_names = {}  # Jellyfin account id -> the profile's name (for "asked by")
_kids_big = {}  # Jellyfin kids account id -> True when its Jellyfin max rating is PG-13 / TV-14 (movies and shows)
_lock = threading.Lock()
# Benflix silent updates: when someone last used the helper (anything but the quick health checks), so Tower's
# hourly self-update can wait until nobody is using Benflix
_last_use = {"at": 0.0}
QUIET_FOR_S = 15 * 60


class HelperError(Exception):
    def __init__(self, status, message):
        super().__init__(message)
        self.status = status
        self.message = message


def romm_get(path, raw=False):
    req = urllib.request.Request(ROMM_URL + path, headers={"Authorization": ROMM_AUTH, "Accept": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            data = r.read()
            return (data, r.headers.get("Content-Type", "image/jpeg")) if raw else json.loads(data)
    except urllib.error.HTTPError as e:
        if e.code in (401, 403):
            raise HelperError(502, "The game library (RomM) didn't accept the login saved on the server. Run the setup command again.")
        raise HelperError(502, f"The game library (RomM) answered with an error ({e.code}).")
    except (urllib.error.URLError, OSError):
        raise HelperError(502, "The server couldn't reach the game library (RomM). Check it's running.")


# How long a checked sign-in is trusted before Jellyfin is asked again. Short, so removing someone or
# switching a profile to Kids takes hold within a couple of minutes.
TOKEN_MEMORY_S = 120


def check_signed_in(token):
    """Only people signed in to Jellyfin get the games. Returns (account id, is admin, is kids account).
    Kids accounts only get games rated for everyone (see kids_safe)."""
    if not token:
        raise HelperError(401, "Sign in to Glowfin first.")
    with _lock:
        known = _tokens.get(token)
        if known and time.time() - known[0] < TOKEN_MEMORY_S:
            return known[1], known[2], known[3]
    req = urllib.request.Request(
        JELLYFIN_URL + "/Users/Me", headers={"Authorization": f'MediaBrowser Token="{token}"', "Accept": "application/json"}
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            user = json.loads(r.read())
    except urllib.error.HTTPError:
        raise HelperError(401, "Your Glowfin sign-in wasn't accepted. Try signing in again.")
    except (urllib.error.URLError, OSError):
        raise HelperError(502, "Tower's helper couldn't reach Jellyfin to check your sign-in.")
    policy = user.get("Policy") or {}
    is_kids = policy.get("MaxParentalRating") is not None or user.get("Name", "").lower() == "kids"
    user_id = re.sub(r"[^0-9a-fA-F-]", "", str(user.get("Id", "")))
    if not user_id:
        raise HelperError(502, "Jellyfin didn't say who you are.")
    is_admin = bool(policy.get("IsAdministrator"))
    # A kids account Jellyfin lets watch PG-13 / TV-14 (rating score 13 or more) gets those movies and shows too
    try:
        big = is_kids and int(policy.get("MaxParentalRating") or 0) >= 13
    except (TypeError, ValueError):
        big = False
    with _lock:
        # Forget sign-ins that haven't been used for a while, so the list never grows without end
        now = time.time()
        for old in [t for t, k in _tokens.items() if now - k[0] > 10 * TOKEN_MEMORY_S]:
            del _tokens[old]
        _tokens[token] = (time.time(), user_id, is_admin, is_kids)
        _kids_big[user_id] = big
        _names[user_id] = str(user.get("Name") or "")
    return user_id, is_admin, is_kids


_family = [0.0, []]  # (when, people) for Ben's "Request for" picker


def family_people(token):
    """Everyone on Benflix who can be asked for (Ben's "Request for" picker): grown-up profiles only, never Kids.
    Needs the admin's sign-in. Kept for 5 minutes."""
    with _lock:
        if time.time() - _family[0] < 300 and _family[1]:
            return _family[1]
    status, data, _ = jellyfin_call("GET", "/Users", token=token, device_id="benflix-helper")
    if status != 200:
        raise HelperError(502, "Jellyfin didn't hand over the list of profiles.")
    people = []
    for u in json.loads(data or b"[]"):
        policy = u.get("Policy") or {}
        name = str(u.get("Name") or "")
        if policy.get("IsDisabled") or policy.get("MaxParentalRating") is not None or name.lower() == "kids":
            continue
        uid = re.sub(r"[^0-9a-fA-F-]", "", str(u.get("Id", "")))
        if uid and name:
            people.append({"id": uid, "name": name, "admin": bool(policy.get("IsAdministrator"))})
    people.sort(key=lambda p: (not p["admin"], p["name"].lower()))
    try:
        _add_seerr_ids(token, people)
    except Exception as e:  # Seerr can be down: music and books still work, movies and shows say so
        print(f"Request for: couldn't match Seerr accounts ({e!r})", flush=True)
    with _lock:
        _family[0], _family[1] = time.time(), people
    return people


def _seerr_link(token):
    """Seerr's address and key, read from the Jellyfin Enhanced plugin's settings (admin sign-in), or None"""
    status, data, _ = jellyfin_call("GET", "/Plugins", token=token, device_id="benflix-helper")
    if status != 200:
        return None
    plugin = next((x for x in json.loads(data or b"[]") if "enhanced" in str(x.get("Name", "")).lower()), None)
    if not plugin:
        return None
    status, data, _ = jellyfin_call("GET", f"/Plugins/{plugin.get('Id')}/Configuration", token=token, device_id="benflix-helper")
    if status != 200:
        return None
    conf = json.loads(data or b"{}")
    key = str(conf.get("JellyseerrApiKey") or "").strip()
    urls = [u.strip().rstrip("/") for u in re.split(r"[\s,;]+", str(conf.get("JellyseerrUrls") or conf.get("JellyseerrUrl") or "")) if u.strip()]
    return (urls, key) if urls and key else None


def _seerr(link, method, path, body=None):
    urls, key = link
    last = None
    for base in urls:
        req = urllib.request.Request(
            base + "/api/v1" + path, method=method, data=json.dumps(body).encode() if body is not None else None,
            headers={"X-Api-Key": key, "Accept": "application/json", "Content-Type": "application/json"},
        )
        try:
            with urllib.request.urlopen(req, timeout=15) as r:
                return json.loads(r.read() or b"null")
        except (urllib.error.URLError, OSError, ValueError) as e:
            last = e
    raise last or OSError("no Seerr address")


def _add_seerr_ids(token, people):
    """Puts each person's Seerr account number on them ("seerr"), so movies and shows can be asked for them.
    Anyone who isn't in Seerr yet gets brought in from Jellyfin (Seerr's own "Import Jellyfin users")."""
    link = _seerr_link(token)
    if not link:
        return
    def match():
        got = _seerr(link, "GET", "/user?take=1000") or {}
        return {str(u.get("jellyfinUserId") or "").replace("-", "").lower(): u.get("id") for u in got.get("results") or []}
    ids = match()
    missing = [p["id"] for p in people if p["id"].replace("-", "").lower() not in ids]
    if missing:
        try:
            # "people" carries the names, so Harbor's Requests door can bring them in too (Seerr ignores it)
            named = [{"id": p["id"].replace("-", ""), "name": p["name"]} for p in people if p["id"] in missing]
            _seerr(link, "POST", "/user/import-from-jellyfin", {"jellyfinUserIds": [m.replace("-", "") for m in missing], "people": named})
            ids = match()
        except Exception as e:
            print(f"Request for: couldn't bring {len(missing)} profile(s) into Seerr ({e!r})", flush=True)
    for p in people:
        sid = ids.get(p["id"].replace("-", "").lower())
        if sid:
            p["seerr"] = sid


# ---------------------------------------------------------------- Requests talk to Harbor (checklist line 17)
# Ben 2026-12-01: Glowfin's Requests pages talk to Harbor directly. Harbor answers Seerr's language at
# <Harbor>/seerr (its Requests door), so once Seerr is moved on Harbor's switch-over page, the helper points the
# Jellyfin Enhanced plugin (which carries Requests for the TV, phone and browser) at that door, and brings every
# profile into Harbor. Seerr's own address and key are kept, and go back on "Put it back".
REQUESTS_DOOR_FILE = os.path.join(SAVES, ".benflix", "requests-door.json")
_door_lock = threading.Lock()


def _admin_token():
    return (getattr(skips, "_admin", None) or {}).get("token") if skips is not None else None


def _je_config(token):
    """(plugin id, settings) of the Jellyfin Enhanced plugin, or (None, None)"""
    status, data, _ = jellyfin_call("GET", "/Plugins", token=token, device_id="benflix-helper")
    if status != 200:
        return None, None
    plugin = next((x for x in json.loads(data or b"[]") if "enhanced" in str(x.get("Name", "")).lower()), None)
    if not plugin:
        return None, None
    status, data, _ = jellyfin_call("GET", f"/Plugins/{plugin.get('Id')}/Configuration", token=token, device_id="benflix-helper")
    if status != 200:
        return None, None
    return plugin.get("Id"), json.loads(data or b"{}")


def is_harbor_door(link):
    """True when Requests already go to Harbor's door (an address ending in /seerr)"""
    return bool(link) and any(u.rstrip("/").endswith("/seerr") for u in link[0])


def _door_address(old_urls, harbor_base):
    """Harbor's door as Jellyfin reaches it: the host Jellyfin used for Seerr, with Harbor's port"""
    port = urllib.parse.urlsplit(harbor_base).port or 6262
    for u in old_urls:
        parts = urllib.parse.urlsplit(u if "://" in u else "http://" + u)
        host = parts.hostname or ""
        if not host or host in ("localhost", "127.0.0.1"):
            continue
        if host.lower() in ("seerr", "jellyseerr", "overseerr"):  # a Docker network name: Harbor's is "harbor"
            host = "harbor"
        return f"{parts.scheme or 'http'}://{host}:{port}/seerr"
    tower = os.environ.get("BENFLIX_TOWER_IP", "").strip()
    return f"http://{tower}:{port}/seerr" if tower else None


def _door_state():
    try:
        with open(REQUESTS_DOOR_FILE) as f:
            return json.load(f)
    except (OSError, ValueError):
        return {}


def _door_save(state):
    try:
        os.makedirs(os.path.dirname(REQUESTS_DOOR_FILE), exist_ok=True)
        with open(REQUESTS_DOOR_FILE + ".tmp", "w") as f:
            json.dump(state, f)
        os.replace(REQUESTS_DOOR_FILE + ".tmp", REQUESTS_DOOR_FILE)
    except OSError as _qe:
        _quiet.noted("helper:_door_save", _qe)


def requests_follow():
    """Points Requests at Harbor or back at Seerr, as Harbor's switch-over page says. {"ok", "note", "where"}"""
    if tools is None:
        return {"ok": False, "note": "The helper's Tower tools aren't loaded"}
    token = _admin_token()
    if not token:
        return {"ok": False, "note": "The helper needs Ben's sign-in first (open Glowfin once as Ben)"}
    apps = tools.harbor_link(fresh=True) or {}
    if "seerr" not in apps:  # Harbor didn't answer (or is older): leave Requests where they are
        return {"ok": False, "note": "Angler didn't say where Requests go"}
    door = apps.get("seerr") or {}
    base, _ = tools._harbor_where()
    with _door_lock:
        pid, conf = _je_config(token)
        if not pid:
            return {"ok": False, "note": "Jellyfin Enhanced isn't installed in Jellyfin"}
        urls = [u.strip().rstrip("/") for u in re.split(r"[\s,;]+", str(conf.get("JellyseerrUrls") or "")) if u.strip()]
        key = str(conf.get("JellyseerrApiKey") or "").strip()
        state = _door_state()
        on_door = is_harbor_door((urls, key))
        if door.get("by") == "harbor":
            if not (base and door.get("path") and door.get("key")):
                return {"ok": False, "note": "Angler hasn't handed Glowfin its Requests door yet"}
            if not on_door:
                state["old"] = {"urls": "\n".join(urls), "key": key, "enabled": bool(conf.get("JellyseerrEnabled"))}
            want = _door_address(urls or (state.get("old") or {}).get("urls", "").split("\n"), base)
            if not want:
                return {"ok": False, "note": "The helper couldn't tell Tower's address for Jellyfin"}
            if urls != [want] or key != door["key"] or not conf.get("JellyseerrEnabled"):
                conf["JellyseerrUrls"], conf["JellyseerrApiKey"], conf["JellyseerrEnabled"] = want, door["key"], True
                status, _, _ = jellyfin_call("POST", f"/Plugins/{pid}/Configuration", token=token, body=json.dumps(conf).encode(), device_id="benflix-helper")
                if status >= 300:
                    return {"ok": False, "note": f"Jellyfin didn't save Jellyfin Enhanced's settings ({status})"}
                state.update(on=True, at=time.time())
                _door_save(state)
                _doctor_log(f"Requests now go to Angler ({want})")
            with _lock:
                _family[0] = 0.0  # everyone's Requests number is Harbor's now
            try:
                family_people(token)  # brings every grown-up profile into Harbor
            except Exception as e:
                return {"ok": True, "note": f"Requests go to Angler; bringing profiles in waits ({e})", "where": "harbor"}
            return {"ok": True, "where": "harbor"}
        old = state.get("old") or {}
        if on_door and old.get("urls") and old.get("key"):
            conf["JellyseerrUrls"], conf["JellyseerrApiKey"] = old["urls"], old["key"]
            conf["JellyseerrEnabled"] = old.get("enabled", True)
            status, _, _ = jellyfin_call("POST", f"/Plugins/{pid}/Configuration", token=token, body=json.dumps(conf).encode(), device_id="benflix-helper")
            if status >= 300:
                return {"ok": False, "note": f"Jellyfin didn't save Jellyfin Enhanced's settings ({status})"}
            state.update(on=False, at=time.time())
            _door_save(state)
            with _lock:
                _family[0] = 0.0
            _doctor_log("Requests went back to Seerr")
        return {"ok": True, "where": "seerr"}


def requests_follow_loop():
    """Every 5 minutes: Requests follow Harbor's switch-over page (Move or Put it back) even if Harbor's nudge was missed"""
    time.sleep(90)
    while True:
        try:
            if tools is not None and _admin_token() and (tools.harbor_link() or {}).get("seerr"):
                out = requests_follow()
                if not out.get("ok"):
                    print(f"Requests follow: {out.get('note')}", flush=True)
        except Exception as e:
            print(f"Requests follow problem ({e!r})", flush=True)
        time.sleep(300)


def requests_door_test():
    """The switch-over page's "Glowfin is ready" check: the door answers with its key, and every profile is found"""
    if tools is None:
        return {"by": "old", "ok": False, "note": "The helper's Tower tools aren't loaded", "checks": []}
    apps = tools.harbor_link(fresh=False) or {}
    door = apps.get("seerr") or {}
    base, _ = tools._harbor_where()
    row = {"by": door.get("by") or "old", "ok": False, "note": "", "checks": []}
    if not (base and door.get("path") and door.get("key")):
        row["note"] = "Angler hasn't handed Glowfin its Requests door yet."
        return row
    token = _admin_token()
    pid, conf = _je_config(token) if token else (None, None)
    row["checks"].append({"app": "seerr", "name": "Jellyfin Enhanced found", "ok": bool(pid)})
    link = ([base + door["path"]], door["key"])
    try:
        users = (_seerr(link, "GET", "/user?take=1000") or {}).get("results") or []
        row["checks"].append({"app": "seerr", "name": "Angler's Requests door answers", "ok": True})
    except Exception as e:
        row["checks"].append({"app": "seerr", "name": "Angler's Requests door answers", "ok": False, "note": str(e)[:120]})
        row["note"] = "Glowfin's helper couldn't reach Angler's Requests door."
        return row
    if not pid:
        row["note"] = "Jellyfin Enhanced isn't installed in Jellyfin, so the TVs couldn't reach Angler's Requests."
        return row
    row["ok"] = True
    try:
        people = family_people(token) if token else []
        linked = {str(u.get("jellyfinUserId") or "").lower() for u in users}
        missing = [p["name"] for p in people if p["id"].replace("-", "").lower() not in linked]
        row["note"] = ("Everyone's profile is ready in Angler." if not missing else
                       f"{len(missing)} profile(s) join Angler when Seerr moves: {', '.join(missing[:6])}.")
    except Exception as _qe:
        _quiet.noted("helper:requests_door_test", _qe)
    return row


def asking_for(token, body):
    """Ben asked for someone else ("for": their Jellyfin id): (their id, their name), or None for himself"""
    want = re.sub(r"[^0-9a-fA-F]", "", str(body.get("for") or "")).lower()
    if not want:
        return None
    for p in family_people(token):
        if p["id"].replace("-", "").lower() == want:
            return p["id"], p["name"]
    raise HelperError(400, "That person can't be asked for (they're not on Glowfin, or it's the Kids profile).")


# Ratings that mean "fine for kids" (ESRB, PEGI, CERO, USK) and ones that mean "not for kids"
KIDS_OK = {"E", "EC", "E10", "E10+", "EVERYONE", "EVERYONE10+", "3", "7", "A", "CEROA", "0", "6", "USK0", "USK6", "G", "ALL"}
KIDS_NO = {"T", "M", "AO", "TEEN", "MATURE", "ADULTSONLY", "12", "16", "18", "B", "C", "D", "Z", "USK12", "USK16", "USK18", "RP"}


# Teen-rated games (shown as "teen" on the Server page; off for Kids unless switched on): ESRB E10+ and Teen, PEGI 12, CERO B, USK 12
TEEN_OK = {"E10", "E10+", "EVERYONE10+", "T", "TEEN", "12", "B", "USK12"}
GROWN_UP = {"M", "AO", "MATURE", "ADULTSONLY", "16", "18", "C", "D", "Z", "USK16", "USK18"}


def age_ratings(g):
    """The game's age ratings from RomM, tidied up ("ESRB E10+" -> "E10+")"""
    m = g.get("metadatum") or {}
    ratings = m.get("age_ratings") or g.get("age_ratings") or []
    seen = set()
    for r in ratings:
        text = str((r.get("rating") or r.get("name") or "") if isinstance(r, dict) else r)
        for prefix in ("ESRB", "PEGI", "CERO", "USK"):
            text = text.upper().replace(prefix, "")
        seen.add(re.sub(r"[^A-Z0-9+]", "", text.upper()))
    seen.discard("")
    return seen


def rating_level(g):
    """"everyone", "teen", "grown" or "none" (no rating RomM knows of)"""
    seen = age_ratings(g)
    if not seen or seen <= {"RP"}:
        return "none"
    if seen & GROWN_UP:
        return "grown"
    if seen & (TEEN_OK - KIDS_OK):
        return "teen"
    return "everyone" if seen & KIDS_OK else "none"


def kids_safe(g):
    """True when the game is for everyone (or Ben switched it on for Kids). Games with no rating are left
    out unless Ben says so, like movies on the Kids profile."""
    choice = kids_choices().get(str(g.get("id")))
    if choice is not None:
        return bool(choice.get("kids"))
    return rating_level(g) == "everyone"


# Ben's own choices from the Server page, kept with the saves: {"<game id>": {"kids": bool}} (old files may also hold "big", ignored)
KIDS_CHOICES = os.path.join(SAVES, ".benflix", "kids-games.json")
_kids_choices = None


def kids_choices():
    global _kids_choices
    if _kids_choices is None:
        try:
            with open(KIDS_CHOICES) as f:
                _kids_choices = json.load(f) or {}
        except (OSError, ValueError):
            _kids_choices = {}
    return _kids_choices


def set_kids_choice(game_id, kids=None, reset=False):
    """Server page: switches one game on or off for Kids (reset = back to its age rating)"""
    choices = dict(kids_choices())
    key = str(int(game_id))
    if reset:
        choices.pop(key, None)
    else:
        now = dict(choices.get(key) or {})
        now.pop("big", None)
        if kids is not None:
            now["kids"] = bool(kids)
        now.setdefault("kids", False)
        choices[key] = now
    os.makedirs(os.path.dirname(KIDS_CHOICES), exist_ok=True)
    tmp = KIDS_CHOICES + ".tmp"
    with open(tmp, "w") as f:
        json.dump(choices, f)
    os.replace(tmp, KIDS_CHOICES)
    global _kids_choices
    _kids_choices = choices
    return {"ok": True}


def kids_games_list():
    """Server page: every game, its age rating, and whether Kids get it"""
    load_games()
    out = []
    with _lock:
        raw = list(_raw_games)
    for g in raw:
        level = rating_level(g)
        choice = kids_choices().get(str(g.get("id")))
        out.append(
            {
                "id": g["id"],
                "name": g.get("name") or g.get("fs_name_no_tags") or g.get("fs_name") or "Unknown game",
                "console": g.get("platform_display_name") or g.get("platform_name") or g.get("platform_fs_slug") or "",
                "rating": ", ".join(sorted(age_ratings(g))) or "No rating",
                "level": level,
                "kids": kids_safe(g),
                "chosen": choice is not None,
            }
        )
    out.sort(key=lambda x: (x["level"] != "none", x["name"].lower()))
    return {"games": out}


# ---------- "Didn't start" list (Idea Box 24) ----------
# TVs, phones and browsers quietly say when a game showed only a black screen, couldn't load, or closed by itself in
# its first half minute. The Server page lists them so bad copies get replaced. Newest first, at most 200 kept.
GAME_PROBLEMS = os.path.join(SAVES, ".benflix", "game-problems.json")
_problems_lock = threading.Lock()


def game_problems():
    try:
        with open(GAME_PROBLEMS) as f:
            return json.load(f) or []
    except (OSError, ValueError):
        return []


def add_game_problem(body, who):
    try:
        game_id = int(body.get("id") or 0)
    except (TypeError, ValueError):
        game_id = 0
    if game_id <= 0:
        raise HelperError(400, "Which game?")
    clip = lambda v, n: str(v or "")[:n]  # noqa: E731
    entry = {
        "id": game_id,
        "name": clip(body.get("name"), 120),
        "console": clip(body.get("console"), 60),
        "what": clip(body.get("what"), 60) or "Didn't start",
        "device": clip(body.get("device"), 80),
        "who": clip(who, 60),
        "at": int(time.time()),
    }
    with _problems_lock:
        now = game_problems()
        # The same game on the same device within a day counts once
        now = [p for p in now if not (p.get("id") == game_id and p.get("device") == entry["device"] and entry["at"] - p.get("at", 0) < 86400)]
        now.insert(0, entry)
        os.makedirs(os.path.dirname(GAME_PROBLEMS), exist_ok=True)
        tmp = GAME_PROBLEMS + ".tmp"
        with open(tmp, "w") as f:
            json.dump(now[:200], f)
        os.replace(tmp, GAME_PROBLEMS)
    return {"ok": True}


def clear_game_problems(game_id=None):
    with _problems_lock:
        now = [] if game_id is None else [p for p in game_problems() if p.get("id") != game_id]
        os.makedirs(os.path.dirname(GAME_PROBLEMS), exist_ok=True)
        with open(GAME_PROBLEMS + ".tmp", "w") as f:  # crash-safe (Batch list 4, M1)
            json.dump(now, f)
        os.replace(GAME_PROBLEMS + ".tmp", GAME_PROBLEMS)
    return {"ok": True}


_kids_ids = set()  # games a kids account may download, filled by load_games()
_raw_games = []  # RomM's own list, for the Server page


WEB_PAGE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "benflix-web.html")


def jellyfin_auth(token=None, device_id="benflix-web"):
    auth = f'MediaBrowser Client="Benflix Web", Device="Web browser", DeviceId="{device_id}", Version="2.0"'
    if token:
        auth += f', Token="{token}"'
    return auth


def jellyfin_call(method, path, token=None, body=None, device_id="benflix-web", content_type="application/json"):
    """Sends one request to Jellyfin for the browser page. Returns (status, body bytes, content type)."""
    headers = {"Authorization": jellyfin_auth(token, device_id), "Accept": "application/json"}
    if body is not None:
        headers["Content-Type"] = content_type or "application/json"
    req = urllib.request.Request(JELLYFIN_URL + path, data=body, method=method, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return r.status, r.read(), r.headers.get("Content-Type", "application/json")
    except urllib.error.HTTPError as e:
        return e.code, e.read() or b"", e.headers.get("Content-Type", "application/json")
    except (urllib.error.URLError, OSError):
        raise HelperError(502, "The helper couldn't reach Jellyfin. Check it's running.")


# ---------- Kids accounts in the browser ----------
# The same rules as the app's Kids profile (services/KidsMode.kt): lists of movies & shows only hold kid
# ratings, and anything with no rating at all is left out. Jellyfin's own max-rating setting lets unrated
# titles through (and an account just named "Kids" has no limit at all), so the helper checks every list.
KIDS_RATINGS = {"G", "PG", "TV-Y", "TV-Y7", "TV-Y7-FV", "TV-G", "TV-PG", "U", "UC", "ALL", "APPROVED", "0", "6", "7", "FSK-0", "FSK-6"}
BIG_KIDS_RATINGS = {"PG-13", "TV-14", "12", "12A", "13", "FSK-12", "M", "PG13"}
KIDS_RATED_TYPES = {"Movie", "Series", "Episode", "Season", "Video", "Trailer", "MusicVideo", "BoxSet"}
KIDS_LIST_PATH = re.compile(
    r"(?i)(Items(/Latest|/Resume|/Suggestions)?|/Shows/NextUp|/Shows/Upcoming|/Shows/[^/]+/(Episodes|Seasons)|/Similar|/Search/Hints)$"
)
_kids_series = {}  # show id -> its rating ("" when it has none)


def kids_list_path(jf_path, big):
    """The browser's Jellyfin address with the kids limits added (or None when it isn't a list of titles)"""
    path, _, q = jf_path.partition("?")
    if not KIDS_LIST_PATH.search(path):
        return None
    params = urllib.parse.parse_qsl(q, keep_blank_values=True)
    names = {k.lower(): v for k, v in params}
    if "maxofficialrating" not in names:
        params.append(("maxOfficialRating", "PG-13" if big else "PG"))
    # Ben's "Kids profile: Let it through / Hide it" choice is the title's custom rating, so ask for it too
    fkey = next((k for k, _ in params if k.lower() == "fields"), None)
    if fkey is None:
        params.append(("Fields", "CustomRating"))
    elif "customrating" not in names.get("fields", "").lower():
        params = [(k, v + ",CustomRating" if k == fkey else v) for k, v in params]
    types = names.get("includeitemtypes")
    if types is not None and "episode" not in types.lower() and "season" not in types.lower() and "hasparentalrating" not in names:
        params.append(("hasParentalRating", "true"))
    return path + "?" + urllib.parse.urlencode(params)


def _kids_rating(item):
    """Ben's own choice (custom rating) first, else the official rating"""
    for key in ("CustomRating", "OfficialRating"):
        r = item.get(key)
        if r and str(r).strip():
            return str(r).strip()
    return None


def kids_filter(data, token, device_id, big):
    """Takes out of a Jellyfin answer every movie, show or episode that isn't rated for kids"""
    try:
        answer = json.loads(data)
    except ValueError:
        return b'{"Items":[],"TotalRecordCount":0}'
    lists = [answer] if isinstance(answer, list) else [answer.get(k) for k in ("Items", "SearchHints") if isinstance(answer.get(k), list)]
    missing = set()
    for items in lists:
        for it in items:
            if isinstance(it, dict) and it.get("Type") in ("Episode", "Season") and not _kids_rating(it):
                sid = str(it.get("SeriesId") or "")
                if sid and sid not in _kids_series:
                    missing.add(sid)
    if missing:
        status, body, _ = jellyfin_call("GET", "/Items?Fields=CustomRating&ids=" + ",".join(sorted(missing)), token=token, device_id=device_id)
        if status == 200:
            for it in (json.loads(body).get("Items") or []):
                _kids_series[str(it.get("Id"))] = _kids_rating(it) or ""

    def allowed(it):
        if not isinstance(it, dict) or it.get("Type") not in KIDS_RATED_TYPES:
            return True
        rating = _kids_rating(it)
        if not rating and it.get("Type") in ("Episode", "Season"):
            rating = _kids_series.get(str(it.get("SeriesId") or "")) or None
        if not rating:
            return False
        r = rating.upper()
        return r in KIDS_RATINGS or (big and r in BIG_KIDS_RATINGS)

    if isinstance(answer, list):
        answer = [it for it in answer if allowed(it)]
    else:
        for k in ("Items", "SearchHints"):
            if isinstance(answer.get(k), list):
                answer[k] = [it for it in answer[k] if allowed(it)]
    return json.dumps(answer).encode()


def web_login(info):
    name, password = str(info.get("username") or "").strip(), str(info.get("password") or "")
    if not name:
        raise HelperError(400, "Type your Jellyfin user name.")
    device = "benflix-web-" + re.sub(r"[^\w-]", "", str(info.get("device") or ""))[:40]
    body = json.dumps({"Username": name, "Pw": password}).encode()
    status, data, _ = jellyfin_call("POST", "/Users/AuthenticateByName", body=body, device_id=device)
    # Benflix redesign 2: plain words (the web page turns these into a card with one button)
    if status == 401:
        raise HelperError(401, "Wrong password. Check the name and password and try again.")
    if status == 403:
        # Jellyfin's "max active sessions" limit on the account (or the account is switched off)
        ask = "" if name.lower() == "ben" else ", or ask Ben"
        raise HelperError(403, f"{name}'s account is on too many TVs. Sign out on one{ask}.")
    if status != 200:
        raise HelperError(502, f"Jellyfin answered with an error ({status}). If you limit how many devices a person can use, sign out somewhere else first.")
    return web_session(json.loads(data))


def web_session(auth):
    """What the browser keeps after signing in: the Jellyfin sign-in and who the person is"""
    user = auth.get("User") or {}
    policy = user.get("Policy") or {}
    return {
        "token": auth.get("AccessToken"),
        "name": user.get("Name"),
        "id": user.get("Id"),
        "admin": bool(policy.get("IsAdministrator")),
        "kids": policy.get("MaxParentalRating") is not None or str(user.get("Name", "")).lower() == "kids",
        "image": user.get("PrimaryImageTag"),
    }


# ---------- the parent PIN, when someone leaves Kids in the browser ----------
# Full check 1C (Ben 2026-12-21). The app saves the PIN (scrambled) in each grown-up's Jellyfin settings, see
# BenflixParentPin in services/BenflixBedtime.kt. The newest one counts, the same as on a TV.
PIN_TRIES = 5
PIN_WAIT = 30
_pin_wrong = {}  # whose PIN it is -> (wrong tries in a row, when the last one was)
_pin_lock = threading.Lock()


def parent_pin_hash(user_id, pin):
    """The same scramble as the app's BenflixParentPin.hash (the app writes the user id with dashes)"""
    return hashlib.sha256(f"benflix:{uuid.UUID(user_id)}:{pin}".encode()).hexdigest()


def parent_pin(info):
    """Is a parent PIN set by any grown-up signed in on this browser, and is [pin] the right one?"""
    newest, read = None, False
    people = info.get("people")
    for who in (people if isinstance(people, list) else [])[:12]:
        try:
            user_id, token = str(uuid.UUID(str(who.get("id")))), str(who.get("token") or "")
        except (AttributeError, ValueError):
            continue
        if not re.fullmatch(r"[\w-]{8,128}", token):
            continue
        device = "benflix-web-" + re.sub(r"[^\w-]", "", str(who.get("device") or ""))[:60]
        status, data, _ = jellyfin_call("GET", f"/DisplayPreferences/default?userId={user_id}&client=Wholphin", token=token, device_id=device)
        if status != 200:
            continue
        read = True
        prefs = json.loads(data).get("CustomPrefs") or {}
        saved = str(prefs.get("benflix.parentPin") or "").strip()
        at = str(prefs.get("benflix.parentPinAt") or "")
        at = int(at) if at.isdigit() else 0
        # A time with no PIN means it was turned off then
        if (saved or at) and (newest is None or at > newest[2]):
            newest = (user_id, saved, at)
    if not read:
        raise HelperError(502, "Couldn't check the parent PIN. Try again in a minute.")
    if newest is None or not newest[1]:
        return {"set": False, "ok": True}
    pin = str(info.get("pin") or "")
    if not pin:
        return {"set": True, "ok": False}
    with _pin_lock:
        wrong, last = _pin_wrong.get(newest[0], (0, 0))
        left = int(last + PIN_WAIT - time.time()) + 1
        if wrong >= PIN_TRIES and left > 0:
            raise HelperError(429, f"Too many tries. Wait {left} seconds.")
        if hmac.compare_digest(parent_pin_hash(newest[0], pin), newest[1]):
            _pin_wrong.pop(newest[0], None)
            return {"set": True, "ok": True}
        _pin_wrong[newest[0]] = (wrong + 1, time.time())
    return {"set": True, "ok": False}


def load_games():
    games, offset = [], 0
    while True:
        page = romm_get(
            f"/api/roms?limit=250&offset={offset}&order_by=name&order_dir=asc&with_char_index=false"
            "&with_filter_values=false&with_rom_id_index=false&with_provider_metadata=false"
        )
        items = page.get("items", []) if isinstance(page, dict) else page
        games.extend(items)
        offset += len(items)
        total = page.get("total") if isinstance(page, dict) else None
        if len(items) < 250 or (total is not None and offset >= total):
            break
    consoles, slugs = {}, {}
    with _lock:
        for g in games:
            folder = g.get("platform_fs_slug") or g.get("platform_slug") or ""
            _games[g["id"]] = (folder, g.get("fs_name") or "")
            name = g.get("platform_display_name") or g.get("platform_custom_name") or g.get("platform_name") or folder
            slugs[name] = folder
            has_cover = bool(g.get("path_cover_large") or g.get("path_cover_small") or g.get("url_cover"))
            consoles.setdefault(name, []).append(
                {
                    "id": g["id"],
                    "name": g.get("name") or g.get("fs_name_no_tags") or g.get("fs_name") or "Unknown game",
                    "cover": f"/api/cover/{g['id']}" if has_cover else None,
                    "playable": folder in CORES,
                    "size": g.get("fs_size_bytes") or 0,
                    "year": release_year(g),
                    "genres": genres_of(g),
                    "kids": kids_safe(g),
                    "rating": rating_of(g),
                    "players": players_of(g),
                }
            )
            if kids_safe(g):
                _kids_ids.add(g["id"])
            else:
                _kids_ids.discard(g["id"])
        _raw_games[:] = games
    return {
        "consoles": [
            {"name": n, "slug": slugs.get(n, ""), "games": sorted(gs, key=lambda x: x["name"].lower())}
            for n, gs in sorted(consoles.items())
        ]
    }


def release_year(g):
    """The year a game came out, from RomM's metadata (0 if unknown)"""
    m = g.get("metadatum") or {}
    when = m.get("first_release_date") or g.get("first_release_date")
    try:
        if isinstance(when, (int, float)) and when > 0:
            return time.gmtime(when / 1000 if when > 10**11 else when).tm_year
        if isinstance(when, str) and len(when) >= 4 and when[:4].isdigit():
            return int(when[:4])
    except Exception as _qe:
        _quiet.noted("helper:release_year", _qe)
    return 0


def rating_of(g):
    """How well loved a game is, 0-100 (0 if unknown). RomM fills this in from IGDB (and ScreenScraper or
    LaunchBox when it uses those). Used for the Games "Best on <console>" rows."""
    m = g.get("metadatum") or {}
    igdb = g.get("igdb_metadata") or {}
    for value in (
        m.get("average_rating"),
        igdb.get("total_rating"),
        igdb.get("aggregated_rating"),
        (g.get("ss_metadata") or {}).get("ss_score"),
        (g.get("launchbox_metadata") or {}).get("community_rating"),
    ):
        try:
            r = float(value)
        except (TypeError, ValueError):
            continue
        if r <= 0:
            continue
        # Some sources score out of 5 or 10
        if r <= 5:
            r *= 20
        elif r <= 10:
            r *= 10
        return round(min(r, 100.0), 1)
    return 0


def players_of(g):
    """Idea Box 25 "Games for two": how many people can play at once (0 = one, or unknown). RomM gives a
    player count like "1-4" (ScreenScraper) or game modes like "Co-operative" / "Split screen" (IGDB)."""
    m = g.get("metadatum") or {}
    count = str(m.get("player_count") or g.get("player_count") or "")
    nums = [int(n) for n in re.findall(r"\d+", count)]
    if nums and max(nums) >= 2:
        return min(max(nums), 8)
    modes = " ".join(str(x.get("name") if isinstance(x, dict) else x) for x in (m.get("game_modes") or g.get("game_modes") or [])).lower()
    if any(w in modes for w in ("multiplayer", "co-operative", "cooperative", "split screen", "split-screen")):
        return 2
    return 0


def genres_of(g):
    m = g.get("metadatum") or {}
    out = m.get("genres") or g.get("genres") or []
    return [x.get("name") if isinstance(x, dict) else str(x) for x in out if x][:4]


def game_info(game_id):
    """The game details page: story, year, genres, players and makers"""
    g = romm_get(f"/api/roms/{game_id}")
    m = g.get("metadatum") or {}
    igdb = g.get("igdb_metadata") or {}
    players = m.get("player_count") or igdb.get("player_count") or ""
    companies = m.get("companies") or g.get("companies") or []
    return {
        "summary": (g.get("summary") or "").strip(),
        "year": release_year(g),
        "genres": genres_of(g),
        "players": str(players) if players else "",
        "companies": [c.get("name") if isinstance(c, dict) else str(c) for c in companies if c][:2],
    }


def cover(game_id):
    g = romm_get(f"/api/roms/{game_id}")
    path = g.get("path_cover_large") or g.get("path_cover_small")
    if path:
        # RomM may give "roms/2/308/cover/big.png" or the full "/assets/romm/resources/roms/...?ts=2026-11-01 03:24:05"
        path = path.split("?")[0].lstrip("/")
        if not path.startswith("assets/"):
            path = "assets/romm/resources/" + path
        return romm_get("/" + urllib.parse.quote(path), raw=True)
    url = g.get("url_cover")
    if url:
        if url.startswith("//"):
            url = "https:" + url
        with urllib.request.urlopen(url, timeout=20) as r:
            return r.read(), r.headers.get("Content-Type", "image/jpeg")
    raise HelperError(404, "No box art")


def start_file(path):
    """A game can be one file, or a folder (multi-disc, cue + bin). Pick the file RetroArch should open."""
    if os.path.isfile(path):
        return path
    if not os.path.isdir(path):
        raise HelperError(404, "That game's file wasn't found on the server. Try a RomM scan.")
    files = sorted(f for f in os.listdir(path) if os.path.isfile(os.path.join(path, f)))
    for ext in START_FILES:
        for f in files:
            if f.lower().endswith(ext):
                return os.path.join(path, f)
    if not files:
        raise HelperError(404, "That game's folder is empty.")
    return os.path.join(path, max(files, key=lambda f: os.path.getsize(os.path.join(path, f))))


def game_path(game_id):
    """Where a game lives in the ROMs folder: (console folder, full path of its file or folder)"""
    with _lock:
        known = _games.get(game_id)
    if known is None:
        g = romm_get(f"/api/roms/{game_id}")
        known = (g.get("platform_fs_slug") or g.get("platform_slug") or "", g.get("fs_name") or "")
        with _lock:
            _games[game_id] = known
    folder, name = known
    path = os.path.realpath(os.path.join(ROMS, folder, name))
    if not path.startswith(ROMS + "/") or not name:
        raise HelperError(400, "That game's file name looks wrong.")
    return folder, path


# Multi-disc games (Idea Box 24): a folder with one .cue (or .chd / .iso) per disc gets a made-up list file, so the
# game player opens disc 1 and can swap to the others ("Swap disc" in the game menu). The files themselves stay as
# they are. Folders that already have their own .m3u use that.
DISC_LIST = "Benflix discs.m3u"
DISC_KINDS = (".cue", ".chd", ".iso", ".pbp", ".cso")


def disc_order(name):
    """Disc 1 before Disc 2 before Disc 10 (by the first "disc/disk/cd N" in the name, then the name)"""
    m = re.search(r"(?:disc|disk|cd)\s*[-_]?\s*(\d+)", name, re.I)
    return (int(m.group(1)) if m else 0, name.lower())


def disc_list(path):
    """The made-up .m3u for a multi-disc folder (as bytes), or None when there's nothing to list"""
    if not os.path.isdir(path):
        return None
    files = [f for f in os.listdir(path) if os.path.isfile(os.path.join(path, f))]
    if any(f.lower().endswith(".m3u") for f in files):
        return None
    for kind in DISC_KINDS:
        discs = sorted((f for f in files if f.lower().endswith(kind)), key=disc_order)
        if len(discs) > 1:
            return ("\n".join(discs) + "\n").encode("utf-8")
        if discs:
            return None
    return None


def rom_files(game_id):
    """The files Benflix downloads to play a game on the TV/phone, and which one to start"""
    folder, path = game_path(game_id)
    start = start_file(path)
    if os.path.isfile(path):
        files = [os.path.basename(path)]
    else:
        files = sorted(f for f in os.listdir(path) if os.path.isfile(os.path.join(path, f)))
    listed = [{"name": f, "size": os.path.getsize(os.path.join(os.path.dirname(start), f))} for f in files]
    discs = disc_list(path)
    if discs is not None:
        listed.append({"name": DISC_LIST, "size": len(discs)})
        start = os.path.join(path, DISC_LIST)
    return {
        "console": folder,
        "start": os.path.basename(start),
        "files": listed,
        "discs": discs.decode("utf-8").count("\n") if discs else 1,
    }


def send_rom_zip(handler, game_id):
    """The browser's game player can only fetch one file, so a game made of several files (a .cue and its .bin
    files, or several discs) is sent as one .zip, packed as it goes (nothing is written to Tower's drives)."""
    import zipfile

    _, path = game_path(game_id)
    if not os.path.isdir(path):
        return handler.send_file(path)
    files = sorted(f for f in os.listdir(path) if os.path.isfile(os.path.join(path, f)))
    discs = disc_list(path)
    handler.send_response(200)
    handler.send_header("Content-Type", "application/zip")
    handler.send_header("Content-Disposition", 'attachment; filename="game.zip"')
    handler.end_headers()

    class Out:
        """The connection, as something zipfile can write to (it can't jump back, so zipfile adds sizes after)"""

        def __init__(self, w):
            self.w = w

        def write(self, b):
            self.w.write(b)
            return len(b)

        def flush(self):
            self.w.flush()

    with zipfile.ZipFile(Out(handler.wfile), "w", zipfile.ZIP_STORED) as z:
        if discs is not None:
            z.writestr(DISC_LIST, discs)
        for f in files:
            full = os.path.join(path, f)
            info = zipfile.ZipInfo(f, time.localtime(os.path.getmtime(full))[:6])
            info.file_size = os.path.getsize(full)
            with open(full, "rb") as src, z.open(info, "w", force_zip64=info.file_size > 2**31 - 1) as dst:
                while True:
                    chunk = src.read(1024 * 1024)
                    if not chunk:
                        break
                    dst.write(chunk)


def rom_file(game_id, name):
    _, path = game_path(game_id)
    base = path if os.path.isdir(path) else os.path.dirname(path)
    full = os.path.realpath(os.path.join(base, name))
    if os.path.dirname(full) != os.path.realpath(base) or not os.path.isfile(full):
        raise HelperError(404, "That game file wasn't found on the server.")
    if os.path.isfile(path) and full != path:
        raise HelperError(404, "That game file wasn't found on the server.")
    return full


def bios_list():
    """Every file in Games/bios (any sub-folder), so Benflix can fetch the ones its emulators need"""
    out = []
    if os.path.isdir(BIOS):
        for root, _, files in os.walk(BIOS):
            for f in files:
                full = os.path.join(root, f)
                out.append({"name": f, "path": os.path.relpath(full, BIOS), "size": os.path.getsize(full)})
    return {"files": sorted(out, key=lambda x: x["path"].lower())}


def bios_file(rel):
    full = os.path.realpath(os.path.join(BIOS, rel))
    if not full.startswith(os.path.realpath(BIOS) + "/") or not os.path.isfile(full):
        raise HelperError(404, "That BIOS file wasn't found on the server.")
    return full


def save_dir(user_id, game_id):
    return os.path.join(SAVES, user_id, str(game_id))


def save_info(user_id, game_id):
    """Which saves this account has for a game, and when they were made (milliseconds)"""
    d = save_dir(user_id, game_id)
    out = {}
    for kind in SAVE_KINDS:
        f = os.path.join(d, "save." + kind)
        if os.path.isfile(f):
            out[kind] = {"time": int(os.path.getmtime(f) * 1000), "size": os.path.getsize(f)}
    return out


_popular = {"at": 0.0, "items": None}
_popular_lock = threading.Lock()
POPULAR_DAYS = 30
POPULAR_CACHE_S = 3600


def _played_at(text):
    """Jellyfin's "2026-11-07T14:00:00.0000000Z" as seconds, or 0"""
    try:
        return calendar.timegm(time.strptime(str(text)[:19], "%Y-%m-%dT%H:%M:%S"))
    except (ValueError, TypeError):
        return 0


def busy_now():
    """For Tower's hourly self-update (benflix-autosetup.sh, asked from Tower itself only): is anyone using
    Benflix right now? Busy when Jellyfin is playing anything for anyone (paused counts too), or the helper
    was used in the last 15 minutes (web videos, games, the Lobby, Home lists). "jellyfin" says whether
    Jellyfin could be asked (it needs Ben to have opened Benflix once since Tower started)."""
    # Jellyfin first, so "playing" is always named when something plays (the hourly check holds an update back
    # for ever only for that; "used in the last 15 minutes" alone gives way after 3 hours)
    used = time.time() - _last_use["at"] < QUIET_FOR_S
    if gamestream is not None and gamestream.playing():
        # The video shrinker and the hourly update both wait for the word "playing"
        return {"busy": True, "why": "A game is playing", "jellyfin": True}
    token = (getattr(skips, "_admin", None) or {}).get("token") if skips is not None else None
    if not token:
        if used:
            return {"busy": True, "why": "Glowfin was used in the last 15 minutes", "jellyfin": False}
        return {"busy": False, "why": "", "jellyfin": False}
    try:
        status, data, _ = jellyfin_call("GET", "/Sessions?ActiveWithinSeconds=900", token=token)
    except Exception:
        # Jellyfin not answering: play it safe
        return {"busy": True, "why": "Jellyfin didn't answer", "jellyfin": False}
    if status != 200:
        if used:
            return {"busy": True, "why": "Glowfin was used in the last 15 minutes", "jellyfin": False}
        return {"busy": False, "why": "", "jellyfin": False}
    playing = [x for x in json.loads(data) if x.get("NowPlayingItem")]
    if playing:
        return {"busy": True, "why": f"{len(playing)} playing in Jellyfin", "jellyfin": True}
    if used:
        return {"busy": True, "why": "Glowfin was used in the last 15 minutes", "jellyfin": True}
    return {"busy": False, "why": "", "jellyfin": True}


def stream_file(game_id):
    """For game streaming: the game's file as its box sees it (/ROMs is the same folder there), and every disc when
    there is more than one"""
    _, path = game_path(game_id)
    discs = disc_list(path)
    names = discs.decode("utf-8").splitlines() if discs is not None else []
    return start_file(path), [os.path.join(path, name) for name in names]


def household_popular():
    """What the household watched most in the last 30 days: movies and shows, ranked by how many
    people watched them (then by plays). Uses the admin's sign-in that Tower keeps for skip times,
    and leaves out Kids accounts. Worked out at most once an hour."""
    with _popular_lock:
        if _popular["items"] is not None and time.time() - _popular["at"] < POPULAR_CACHE_S:
            return _popular["items"]
        token = (getattr(skips, "_admin", None) or {}).get("token") if skips is not None else None
        if not token:
            raise HelperError(503, "Ben needs to open Glowfin once so Tower can see what everyone watched.")
        status, data, _ = jellyfin_call("GET", "/Users", token=token)
        if status != 200:
            raise HelperError(503, "Tower couldn't read the people list. Ben needs to open Glowfin again.")
        cutoff = time.time() - POPULAR_DAYS * 86400
        people, plays = {}, {}
        for user in json.loads(data):
            policy = user.get("Policy") or {}
            if policy.get("IsDisabled") or policy.get("MaxParentalRating") is not None:
                continue
            uid = user.get("Id")
            query = urllib.parse.urlencode(
                {
                    "Recursive": "true",
                    "IsPlayed": "true",
                    "IncludeItemTypes": "Movie,Episode",
                    "Fields": "SeriesId",
                    "SortBy": "DatePlayed",
                    "SortOrder": "Descending",
                    "Limit": "400",
                    "EnableImages": "false",
                }
            )
            st, body, _ = jellyfin_call("GET", f"/Users/{uid}/Items?{query}", token=token)
            if st != 200:
                continue
            for item in json.loads(body).get("Items") or []:
                if _played_at((item.get("UserData") or {}).get("LastPlayedDate")) < cutoff:
                    break
                if item.get("Type") == "Episode":
                    key = ("Series", item.get("SeriesId"))
                else:
                    key = ("Movie", item.get("Id"))
                if not key[1]:
                    continue
                people.setdefault(key, set()).add(uid)
                plays[key] = plays.get(key, 0) + 1
        ranked = sorted(people, key=lambda k: (len(people[k]), plays[k]), reverse=True)[:20]
        items = [{"id": k[1], "type": k[0], "people": len(people[k])} for k in ranked]
        _popular.update({"at": time.time(), "items": items})
        return items


def recent_saves(user_id):
    """This account's games with a "pick up where you left off" save, newest first"""
    base = os.path.join(SAVES, user_id)
    out = []
    if os.path.isdir(base):
        for g in os.listdir(base):
            f = os.path.join(base, g, "save.state")
            if g.isdigit() and os.path.isfile(f):
                out.append({"id": int(g), "time": int(os.path.getmtime(f) * 1000)})
    return {"games": sorted(out, key=lambda x: -x["time"])[:20]}


def put_save(user_id, game_id, kind, body, when):
    d = save_dir(user_id, game_id)
    os.makedirs(d, exist_ok=True)
    f = os.path.join(d, "save." + kind)
    tmp = f + ".tmp"
    with open(tmp, "wb") as out:
        out.write(body)
    os.replace(tmp, f)
    if when:
        os.utime(f, (when / 1000, when / 1000))
    return {"ok": True}


class Handler(BaseHTTPRequestHandler):
    _page_rules = None

    # Performance check 2026-12-12 (E5): the helper used to close the connection after every answer, so a page that
    # asks for 20 small things opened 20 connections (slow away from home, where each one is a fresh handshake).
    # Now an ordinary answer (a list, a page, a script, a small picture sent by send()) leaves the connection open
    # for the next ask. Anything else (videos, downloads, uploads, errors) still closes it, exactly as before, and
    # a connection nobody uses for KEEP_OPEN_S is closed so idle ones never pile up.
    protocol_version = "HTTP/1.1"
    KEEP_OPEN_S = 20
    _keep_open = False

    def handle(self):
        self.close_connection = True
        self.handle_one_request()
        while not self.close_connection:
            # Only the wait for the next ask is timed. route() takes the timer off again, so a long video or a
            # paused download is never cut short.
            try:
                self.connection.settimeout(self.KEEP_OPEN_S)
            except OSError:
                return
            self.handle_one_request()

    def end_headers(self):
        keep = self._keep_open
        self._keep_open = False
        # send_header also sets close_connection, which is what really keeps or closes the connection
        self.send_header("Connection", "keep-alive" if keep else "close")
        # Benflix security, on every reply: other websites can't show Tower's pages inside theirs (clickjacking),
        # and browsers use the file type Tower says instead of guessing (so a picture is never run as a page)
        self.send_header("X-Frame-Options", "SAMEORIGIN")
        self.send_header("X-Content-Type-Options", "nosniff")
        if self._page_rules:
            self.send_header("Content-Security-Policy", self._page_rules)
        super().end_headers()

    def send(self, status, body, content_type="application/json", etag=None, forever=False):
        if not isinstance(body, bytes):
            body = json.dumps(body).encode()
        ctype = content_type or ""
        # E5: keep the connection for the next ask only after a plain, complete answer to a request with no body
        self._keep_open = (
            self.command in ("GET", "HEAD")
            and status < 400
            and self.request_version == "HTTP/1.1"
            and "close" not in (self.headers.get("Connection") or "").lower()
            and not self.headers.get("Content-Length")
            and not self.headers.get("Transfer-Encoding")
        )
        if etag and status == 200 and etag in (self.headers.get("If-None-Match") or ""):
            # The browser already has this exact file: say so instead of sending it again (much faster away from home)
            self.send_response(304)
            self.send_header("ETag", etag)
            self.send_header("Cache-Control", "no-cache")
            self.end_headers()
            return
        # Text (pages, JavaScript, lists from Jellyfin) shrinks to about a quarter when packed, so it loads much faster
        # over the internet. Pictures, video and sound are already packed.
        packed = False
        if (
            len(body) > 1024
            and "gzip" in (self.headers.get("Accept-Encoding") or "")
            and (ctype.startswith("text/") or "json" in ctype or "javascript" in ctype or "svg" in ctype or "font/ttf" in ctype)
        ):
            # Speed batch 1 (W2): a web file is packed once per version, not on every ask
            body = web.packed(etag, body) if (etag and web is not None and hasattr(web, "packed")) else gzip.compress(body, 5)
            packed = True
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        if packed:
            self.send_header("Content-Encoding", "gzip")
            self.send_header("Vary", "Accept-Encoding")
        if etag and forever:
            # A stamped web file (js/core.js?v=...): the stamp changes whenever the file does, so keep it for a year
            self.send_header("ETag", etag)
            self.send_header("Cache-Control", "public, max-age=31536000, immutable")
        elif etag:
            self.send_header("ETag", etag)
            self.send_header("Cache-Control", "no-cache")
        elif ctype.startswith("image/") and re.search(r"[?&]tag=[0-9a-fA-F]", self.path or ""):
            # Speed batch 3 (C5): a picture asked for by its tag never changes (a new picture gets a new tag)
            self.send_header("Cache-Control", "public, max-age=31536000, immutable")
        elif ctype.startswith("image/"):
            self.send_header("Cache-Control", "max-age=86400")
        elif ctype.startswith("text/"):
            self.send_header("Cache-Control", "no-cache")
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)

    def send_file(self, path):
        size = os.path.getsize(path)
        self.send_response(200)
        self.send_header("Content-Type", "application/octet-stream")
        self.send_header("Content-Length", str(size))
        self.end_headers()
        with open(path, "rb") as f:
            while True:
                chunk = f.read(1024 * 1024)
                if not chunk:
                    break
                self.wfile.write(chunk)

    def send_range(self, path, content_type, head=False):
        """A big file (an audiobook chapter, an ebook, a PDF) with Range support, so players can jump around"""
        size = os.path.getsize(path)
        start, end = 0, size - 1
        rng = self.headers.get("Range", "")
        m = re.fullmatch(r"bytes=(\d*)-(\d*)", rng.strip())
        partial = False
        if m and (m.group(1) or m.group(2)):
            if m.group(1):
                start = int(m.group(1))
                end = int(m.group(2)) if m.group(2) else size - 1
            else:
                start = max(0, size - int(m.group(2)))
            end = min(end, size - 1)
            if start > end:
                self.send_response(416)
                self.send_header("Content-Range", f"bytes */{size}")
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            partial = True
        self.send_response(206 if partial else 200)
        self.send_header("Content-Type", content_type)
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        self.send_header("Cache-Control", "private, max-age=3600")
        if partial:
            self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        self.end_headers()
        if head:
            return
        with open(path, "rb") as f:
            f.seek(start)
            left = end - start + 1
            while left > 0:
                chunk = f.read(min(1024 * 1024, left))
                if not chunk:
                    break
                self.wfile.write(chunk)
                left -= len(chunk)

    def read_body(self, limit):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0 or length > limit:
            raise HelperError(413, "That save is too big.")
        data = b""
        while len(data) < length:
            chunk = self.rfile.read(min(1024 * 1024, length - len(data)))
            if not chunk:
                raise HelperError(400, "The save didn't arrive in one piece.")
            data += chunk
        return data

    def read_json(self, most=64 * 1024):
        length = int(self.headers.get("Content-Length") or 0)
        if length <= 0:
            return {}
        if length > most:
            raise HelperError(413, "That's too big.")
        try:
            return json.loads(self.rfile.read(length) or b"{}")
        except ValueError:
            raise HelperError(400, "That didn't make sense to the helper.")

    def web_device(self):
        """The browser's own device id (each profile signed in on a browser has its own)"""
        d = re.sub(r"[^\w-]", "", self.headers.get("X-Benflix-Device", ""))[:60]
        return "benflix-web-" + d if d else "benflix-web"

    def quick_connect(self, method, path):
        """Sign in with a code: the browser shows a code, the person types it on a TV or phone already signed in"""
        device = self.web_device()
        try:
            if method == "POST" and path == "/api/web/qc/start":
                return self.send(200, web.quick_connect_start(jellyfin_call, device))
            body = self.read_json() if method == "POST" else {}
            secret = str(body.get("secret") or "")
            if method == "POST" and path == "/api/web/qc/check":
                return self.send(200, web.quick_connect_check(jellyfin_call, device, secret))
            if method == "POST" and path == "/api/web/qc/finish":
                return self.send(200, web_session(web.quick_connect_finish(jellyfin_call, device, secret)))
        except ValueError as e:
            raise HelperError(400, str(e))
        return self.send(404, {"error": "Not found"})

    def admin_route(self, method, path, query, token):
        """The Server page tools. Returns False when the path isn't one of them."""
        if tools is None:
            raise HelperError(503, "The Server page tools aren't on the server yet. Run the Glowfin setup command again.")
        if method == "POST" and path == "/api/admin/livetv/refresh" and livetv is not None:
            return self.send(200, {"started": livetv.refresh(), **livetv.status()})
        if method == "GET" and path == "/api/admin/arrivals" and arrivals is not None:
            return self.send(200, arrivals.status())
        if method == "GET" and path == "/api/admin/drives":
            return self.send(200, tools.drives(fresh=(query.get("fresh") or ["0"])[0] == "1"))
        if method == "GET" and path == "/api/admin/harbor":
            return self.send(200, tools.harbor())
        # Harbor on the TV (part 6): the Server page's Tower line, tiles, requests and Coming in, from Harbor
        if method == "GET" and path == "/api/admin/harbor/glance":
            return self.send(200, tools.harbor_glance(fresh=(query.get("fresh") or ["0"])[0] == "1"))
        if method == "POST" and path == "/api/admin/harbor/answer":
            body = self.read_json()
            if not str(body.get("id") or "").isdigit():
                raise HelperError(400, "Which request?")
            return self.send(200, tools.harbor_answer(int(body["id"]), bool(body.get("yes"))))
        if method == "GET" and path == "/api/admin/tower":
            return self.send(200, tools.tower(fresh=(query.get("fresh") or ["0"])[0] == "1"))
        m = re.fullmatch(r"/api/admin/apps/([\w.-]+)/restart", path)
        if method == "POST" and m:
            return self.send(200, tools.restart_app(m.group(1)))
        m = re.fullmatch(r"/api/admin/downloads/(sonarr|radarr)/(\d+)/(retry|replace)", path)
        if method == "POST" and m:
            return self.send(200, tools.download_action(m.group(1), int(m.group(2)), m.group(3)))
        if path in ("/api/admin/holdup", "/api/admin/holdup/search", "/api/admin/holdup/copies"):
            kind, tmdb = (query.get("kind") or [""])[0], (query.get("tmdb") or [""])[0]
            if kind not in ("movie", "tv") or not tmdb.isdigit():
                raise HelperError(400, "Which movie or show?")
            if method == "GET" and path == "/api/admin/holdup":
                return self.send(200, tools.holdup(kind, tmdb))
            if method == "GET" and path == "/api/admin/holdup/copies" and kind == "movie":
                return self.send(200, tools.holdup_copies(tmdb))
            if method == "POST" and path == "/api/admin/holdup/search":
                return self.send(200, _ask_look_again(token, kind, int(tmdb)))
        if method == "POST" and path == "/api/admin/search/missing":
            return self.send(200, tools.search_missing(self.read_json()))
        if method == "POST" and path == "/api/admin/search/better":
            return self.send(200, tools.search_better(self.read_json()))
        if method == "GET" and path == "/api/admin/tracks":
            return self.send(200, tools.tracks_status())
        if method == "POST" and path == "/api/admin/tracks":
            body = self.read_json()
            return self.send(200, tools.tracks_start(body.get("mode"), body.get("folder"), body.get("undo")))
        return False

    def route(self, method):
        try:
            self.connection.settimeout(None)  # E5: the keep-open timer only covers the wait between asks
        except OSError:
            pass
        parsed = urllib.parse.urlparse(self.path)
        path = parsed.path
        query = urllib.parse.parse_qs(parsed.query)
        # Away from home the app comes in through Tower's web proxy at https://<jellyfin address>/benflix-games.
        # Some proxies keep that start of the path, some drop it; both work.
        via_internet = bool(self.headers.get("X-Forwarded-For") or self.headers.get("X-Real-IP"))
        if path == AWAY_PATH or path.startswith(AWAY_PATH + "/"):
            path = path[len(AWAY_PATH):] or "/"
            via_internet = True
        self._page_rules = BOOK_PAGE_RULES if path.startswith("/api/books/x/") else None
        try:
            if via_internet and (path.startswith("/api/admin/") or (web is None and path in ("/", "/web", "/index.html"))):
                # Tower's tools (restarting apps, fixing files) only work from home, never through the internet.
                # Benflix in a browser does work away from home (https://<internet address>/benflix-games/):
                # it signs in through Jellyfin like the apps do, and Jellyfin checks every request.
                raise HelperError(403, "Tower's tools only work at home.")
            if via_internet:
                learn_internet_address(
                    self.headers.get("X-Forwarded-Host") or self.headers.get("Host"),
                    self.headers.get("X-Forwarded-Proto") or self.headers.get("X-Forwarded-Scheme"),
                )
            if method == "GET" and path == "/api/addresses":
                return self.send(200, tower_addresses())
            if method == "GET" and path == "/busy":
                # Only Tower itself may ask (it says whether someone is watching)
                if via_internet or self.client_address[0] not in ("127.0.0.1", "::1"):
                    raise HelperError(403, "Only Tower can ask this.")
                return self.send(200, busy_now())
            if method == "GET" and path == "/update/release.json":
                return self.send(200, update_release_copy())
            m = re.fullmatch(r"/update/files/((?:Benflix|Putback)-release-[\w-]+\.apk)", path)
            if method == "GET" and m:
                f = os.path.join(COPIES, "update", m.group(1))
                if not os.path.isfile(f):
                    raise HelperError(404, "Tower has no copy of that file.")
                return self.send_file(f)
            if method == "GET" and (path.startswith("/ejs/") or path.startswith("/cores/")):
                kind, rel = path[1:].split("/", 1)
                f = kept_file(kind, rel)
                ctype = KEPT_TYPES.get(os.path.splitext(f)[1].lower(), "application/octet-stream")
                return self.send_range(f, ctype)
            if path not in ("/health", "/api/addresses"):
                _last_use["at"] = time.time()
            if method == "GET" and path == "/health":
                return self.send(
                    200,
                    {
                        "ok": True,
                        "local_play": True,
                        "server_tools": tools is not None,
                        "web": True,
                        "live_tv": livetv is not None,
                        "web_app": web is not None,
                        "skips": skips is not None and skips.tools_ok(),
                        "music": music is not None,
                        "care": care is not None and care.ffmpeg_ok(),
                        "facts": True,  # old apps look for this; the facts module itself is gone
                        "books": books is not None,
                        "lobby": lobby is not None,
                        # A TV's square opens the browser version on a phone, where one Yes lets the TV in
                        "let_in": web is not None,
                        # Which setup the helper came from (the app and web show the yellow setup card when it's older)
                        "setup": SETUP_VERSION,
                    },
                )
            if method == "GET" and path == "/anime-status":
                # Ben 2026-12-08 (rows said "can't reach Tower", ?list=status asked for a sign-in): the Requests > Anime
                # rows' state, which lists this helper knows, and Tower's last update notes; at home, no sign-in needed
                if via_internet:
                    raise HelperError(403, "This only works at home.")
                return self.send(200, anime_status_page())
            if livetv is not None and method in ("GET", "HEAD") and path.startswith("/livetv/play/"):
                # One live channel: the first of its copies that plays right now (works away from home too,
                # since it only hands out the free services' own public streams)
                key = path[len("/livetv/play/"):].split(".")[0]
                try:
                    skip = max(0, min(5, int((query.get("skip") or ["0"])[0])))
                except ValueError:
                    skip = 0
                found = livetv.play(key, skip)
                if not found:
                    raise HelperError(503, "This channel isn't working right now. Try another one.")
                if found[0] == "go":
                    self.send_response(302)
                    self.send_header("Location", found[1])
                    self.send_header("Content-Length", "0")
                    self.end_headers()
                    return
                return self.send(200, found[1], "application/vnd.apple.mpegurl")
            if livetv is not None and method == "GET" and path == "/livetv/channels.m3u" and not via_internet:
                if not os.path.isfile(livetv.M3U_FILE):
                    raise HelperError(503, "The Live TV list is still being made. Try again in about 15 minutes.")
                return self.send(200, livetv.m3u(self.headers.get("Host")), "audio/x-mpegurl")
            if livetv is not None and method == "GET" and path.startswith("/livetv/"):
                # Jellyfin reads the channel list and guide from here (at home only, no sign-in needed)
                if via_internet:
                    raise HelperError(403, "Live TV lists only work at home.")
                if path == "/livetv/status":
                    return self.send(200, livetv.status())
                found = livetv.file_for(path)
                if not found:
                    raise HelperError(404, "Not found")
                if not os.path.isfile(found[0]):
                    raise HelperError(503, "The Live TV list is still being made. Try again in about 15 minutes.")
                with open(found[0], "rb") as f:
                    return self.send(200, f.read(), found[1])
            if web is not None and method in ("GET", "HEAD") and (
                path in ("/", "/web", "/index.html", "/sw.js", "/manifest.webmanifest", "/favicon.ico") or path.startswith("/web/")
            ):
                # Benflix in a web browser (server/web in the repo). The install helper (sw.js) and the
                # app description sit at the top so "Install Benflix" covers the whole site.
                rel = path[len("/web/"):] if path.startswith("/web/") else path.lstrip("/") if path in ("/sw.js", "/manifest.webmanifest") else "index.html"
                if path == "/favicon.ico":  # browsers ask for this for bookmarks: give them the fin
                    rel = "icons/fin-32.png"
                if hasattr(web, "served"):
                    # Speed batch 1 (W2): pages come with a stamp on every file they use; a stamped file is kept by the
                    # browser until it changes. Each file is read, stamped and fingerprinted once per change.
                    got = web.served(rel)
                    if got:
                        return self.send(200, got[0], got[1], etag=got[2], forever=bool(query.get("v")) and not rel.endswith(".html"))
                found = web.file_for(rel)
                if found:
                    with open(found[0], "rb") as f:
                        data = f.read()
                    # A fingerprint of the file, so a browser that already has it doesn't download it again
                    return self.send(200, data, found[1], etag='"' + hashlib.sha1(data).hexdigest()[:20] + '"')
                if path.startswith("/web/"):
                    raise HelperError(404, "Not found")
            if method == "GET" and path in ("/", "/web", "/index.html"):
                if not os.path.isfile(WEB_PAGE):
                    raise HelperError(404, "The tools page isn't on the server yet. Run the Glowfin setup command again.")
                with open(WEB_PAGE, "rb") as f:
                    return self.send(200, f.read(), "text/html; charset=utf-8")
            if method == "POST" and path == "/api/web/login":
                return self.send(200, web_login(self.read_json()))
            if method == "POST" and path == "/api/web/pin":
                return self.send(200, parent_pin(self.read_json()))
            if web is not None and path.startswith("/api/web/qc/"):
                return self.quick_connect(method, path)
            if method == "GET" and path == "/api/web/version":
                return self.send(200, web.status() if web is not None else {"ready": False})
            if path.startswith("/api/harbor-media/"):
                # Harbor's music, books and manga pages (Harbor redesign 3): Harbor signs with its own Glowfin key
                if harbor_media is None or books is None or music is None or tools is None:
                    raise HelperError(503, "Angler's music and books pages need the helper's newest files. They arrive with Tower's next hourly update.")
                if not harbor_media.harbor_key_ok(self.headers.get("X-Harbor-Key", ""), tools._harbor_where):
                    raise HelperError(401, "Only Angler can use this.")
                answer = harbor_media.route(method, path, query, self.read_json)
                if len(answer) == 3:
                    return self.send(answer[0], answer[1], answer[2])
                return self.send(answer[0], answer[1])
            token = self.headers.get("X-Benflix-Token", "")
            if not token and method in ("GET", "HEAD") and (
                (path.startswith("/api/web/jf/") and "/Images/" in path)
                or path.startswith("/api/web/stream/")
                or re.fullmatch(r"/api/scenes/[0-9a-fA-F-]+/(?:\d|s\d{1,3}-\d)\.jpg", path)
                or re.fullmatch(r"/api/report/picture/\d{10,14}\.jpg", path)
                or (path.startswith("/api/devicecheck/clip/") or path.startswith("/api/devicecheck/moviefile/"))
                or re.fullmatch(r"/api/(?:cover/\d+|rom/\d+/(?:file|zip)|bios/file)", path)
                or re.fullmatch(r"/api/books/(?:cover/\w+|vol/\w+/p/\d+|file/\w+(?:/\d+)?|x/\w+/.+)", path)
            ):
                # Pictures, video and game files in the browser (an <img>, <video> or emulator can't send the
                # header, so the sign-in rides along in the address)
                token = (query.get("api_key") or [""])[0]
                if not token and path.startswith("/api/books/x/"):
                    # The ebook reader's pages and pictures carry the sign-in in a cookie (relative links inside a book can't)
                    for part in (self.headers.get("Cookie") or "").split(";"):
                        k, _, v = part.strip().partition("=")
                        if k == "bftoken":
                            token = urllib.parse.unquote(v)
            user_id, is_admin, is_kids = check_signed_in(token)
            if skips is not None and is_admin:
                # Lets Tower check every season's skip times by itself, without waiting for someone to press play
                skips.remember_admin(token, user_id)
            if method == "POST" and path == "/api/livetv/broken":
                # Benflix "This channel is broken" (anyone signed in)
                if livetv is None:
                    raise HelperError(503, "Live TV isn't on the server yet. Run the Glowfin setup command again.")
                return self.send(200, livetv.report_broken(self.read_json(), user_id))
            if path.startswith("/api/skips/"):
                # Skip intro / credits times for the player (anyone signed in; fixes not from kids accounts)
                if skips is None:
                    raise HelperError(503, "Skip times aren't on the server yet. Run the Glowfin setup command again.")
                status, answer = skips.route(method, path, query, token, user_id, is_admin, is_kids, self.read_json)
                return self.send(status, answer)
            if path.startswith("/api/report/"):
                # Report a problem's picture and log (Batch list 2, I1): anyone signed in sends, only Ben sees
                if reports is None:
                    raise HelperError(503, "Report pictures aren't on the server yet. They arrive with Tower's next hourly update.")
                status, answer, kind = reports.route(method, path, query, self, user_id, is_admin)
                if kind:
                    return self.send(status, answer, kind)
                return self.send(status, answer)
            if path.startswith("/api/devicecheck/"):
                # Check this TV / phone / browser (Ben 2026-12-09): anyone signed in runs it, only Ben reads the list
                if devicecheck is None:
                    raise HelperError(503, "The device check isn't on Tower yet. It arrives with Tower's next hourly update.")
                answer = devicecheck.route(method, path, query, self, user_id, is_admin, _names.get(user_id, ""))
                if answer is None:
                    return None
                return self.send(*answer)
            if path.startswith("/api/scenes/"):
                # Scene by scene pictures taken from the movie itself (anyone signed in who can see the title)
                if scenes is None:
                    raise HelperError(503, "Scene pictures aren't on the server yet. They arrive with Tower's next hourly update.")
                status, answer, kind = scenes.route(method, path, token, user_id)
                if kind:
                    return self.send(status, answer, kind, etag='"' + hashlib.sha1(answer).hexdigest()[:20] + '"')
                return self.send(status, answer)
            if path.startswith("/api/lobby/"):
                # The Lobby (everyone signed in, never Kids)
                if lobby is None:
                    raise HelperError(503, "The Lobby isn't on the server yet. Run the Glowfin setup command again.")
                try:
                    read = self.read_json if path != "/api/lobby/saves" else lambda: self.read_json(600 * 1024)  # a cabin with its own painting is big
                    status, answer = lobby.route(method, path, read, user_id, _names.get(user_id, ""), is_admin, is_kids)
                except lobby.LobbyError as e:
                    raise HelperError(e.status, e.message)
                return self.send(status, answer)
            if path == "/api/speed/report" and method == "POST":
                # Speed batch 6 (F6): a TV, phone or browser says how long it took to open and to start a video
                if keeper is None or not hasattr(keeper, "note_speed"):
                    return self.send(200, {"ok": False})
                return self.send(200, keeper.note_speed(self.read_json() or {}, _names.get(user_id, "")))
            if path == "/api/problems/report" and method == "POST":
                # Glowfin (W1 + W2): a TV, phone or browser sends a crash or playback problem by itself
                if keeper is None or not hasattr(keeper, "note_problem"):
                    return self.send(200, {"ok": False})
                return self.send(200, keeper.note_problem(self.read_json() or {}, _names.get(user_id, "")))
            if path == "/api/sources" and method == "GET":
                # Backups (Ben 2026-12-08, F11): Server > Health's card of outside sites and which backup each area uses
                if not is_admin:
                    raise HelperError(403, "Only the admin can see this.")
                return self.send(200, _sources.status() if _sources is not None else {"sources": [], "areas": [], "out": 0, "onBackup": 0})
            if path == "/api/problems/list" and method == "GET":
                # Glowfin (W1 + W2): the last week's problems, newest first (admins only: crash lines can name files)
                if not is_admin:
                    raise HelperError(403, "Only the admin can see this.")
                if keeper is None or not hasattr(keeper, "problems_list"):
                    return self.send(200, {"problems": []})
                return self.send(200, {"problems": keeper.problems_list(7)})
            if path.startswith("/api/posters/"):
                # A details page with no title logo asks Tower to find one (everyone signed in; only fills missing ones)
                if posters is None:
                    raise HelperError(503, "The poster tools aren't on the server yet. They arrive with Tower's next hourly update.")
                answer = posters.user_route(method, path, query)
                if answer is None:
                    return self.send(404, {"error": "Not found"})
                return self.send(answer[0], answer[1])
            if path == "/api/anime/scores":
                # Shared anime scores (Ben 2026-11-24): AniList and MyAnimeList scores looked up once and kept
                # on Tower for every TV, phone and browser, so each device doesn't ask AniList again (rate limits)
                if method == "GET":
                    return self.send(200, anime_scores_get())
                if method == "POST":
                    return self.send(200, anime_scores_add(self.read_json()))
            if method == "GET" and path == "/api/anime/mal":
                # MyAnimeList scores and covers Tower looked up (Ben 2026-12-05: MAL first, then AniList)
                return self.send(200, anime_mal_get(query))
            if method == "GET" and path == "/api/anime/extras":
                # An anime page's cast, voices, tags and next episode, kept on Tower (Ben 2026-12-08, F6: MAL first)
                return self.send(200, anime_extras_get(query))
            if method == "GET" and path == "/api/anime/top":
                # Top 10 anime: MyAnimeList's live lists in order, with TMDB numbers (Ben 2026-12-07)
                return self.send(200, anime_top_get())
            if method == "GET" and path == "/api/anime/requests":
                # Requests > Anime rows Tower keeps ready (Ben 2026-12-07: rows took long, MyAnimeList first)
                return self.send(200, anime_lists_get(query))
            if method == "GET" and path == "/api/home/soon":
                # New UI 2 (Ben 2026-12-21, "Home about tonight"): the next episodes on their way of the shows you watch
                return self.send(200, {"shows": [] if is_kids else soon_for(token, user_id)})
            if method == "GET" and path == "/api/home/airing":
                # Better rows (Ben 2026-12-26): Airing this season = what MyAnimeList says is airing, with the next day
                return self.send(200, airing_for(token, user_id))
            if method == "POST" and path == "/api/home/seen":
                # Light Trails (Ben 2026-12-23): Home > What fits tonight, "Who's here"
                return self.send(200, {"people": [], "seen": {}} if is_kids else seen_by_everyone(self.read_json(), token))
            if method == "GET" and path == "/api/have":
                # Glowfin (Ben 2026-12-08, S2): ONE "do we have it?" list for the app, the browser and Requests
                return self.send(200, have_answer(have_list(token, user_id), ",".join(query.get("code", []))))
            if method == "GET" and path == "/api/anime/voices":
                # Performance check 2026-12-12 (Z3): which episodes of an anime have English voices, worked out here
                return self.send(200, anime_voices(query, token, user_id))
            if path == "/api/anime/subdub":
                # Ben 2026-12-18 (D1-D7): which anime have English voices (dub) and which have Japanese with subtitles (sub)
                if subdub is None:
                    raise HelperError(503, "Sub and dub isn't on the server yet. It arrives with Tower's next hourly update.")
                status, answer = subdub.route(method, path)
                return self.send(status, answer)
            if path == "/api/search/spelling":
                # Search from scratch (Ben 2026-12-26): "avengrs" -> The Avengers, also when it isn't on Glowfin yet
                if is_kids or spelling is None:
                    return self.send(200, {"name": "", "off": 0})
                status, answer = spelling.route(method, path, query)
                return self.send(status, answer)
            if method == "GET" and path == "/api/anime/tmdb":
                # AniList / MyAnimeList numbers -> TMDB numbers, so the Anime tab opens exactly the right title
                return self.send(200, anime_tmdb(query))
            if path.startswith("/api/requests/foryou"):
                if foryou is None:
                    return self.send(404, {"error": "Tower's helper isn't up to date yet."})
                status, answer = foryou.route(method, path, token, user_id, is_kids, self.read_json, is_admin)
                return self.send(status, answer)
            if path == "/api/requests/coming":
                if coming is None:
                    return self.send(404, {"error": "Tower's helper isn't up to date yet."})
                status, answer = coming.route(method, path, token, user_id, is_kids)
                return self.send(status, answer)
            if path.startswith("/api/famous/"):
                # Movies and Shows, Famous lists tab (everyone signed in except Kids)
                if famous is None:
                    raise HelperError(503, "Famous lists aren't on the server yet. They arrive with Tower's next hourly update.")
                status, answer = famous.route(method, path, is_kids)
                return self.send(status, answer)
            if path.startswith("/api/extras/"):
                # Shows: Specials & bonus counts and labels, "Get all specials" (everyone signed in; Kids can't ask)
                if extras is None:
                    raise HelperError(503, "Specials & bonus isn't on the server yet. It arrives with Tower's next hourly update.")
                status, answer = extras.route(method, path, query, self.read_json, is_admin, is_kids)
                return self.send(status, answer)
            if path in ("/api/watchorder", "/api/watchorder/after"):
                # Title pages (and the player's Up next, /after, Batch list 2 F2): the Watch order tab, with where you are in it (everyone signed in; Kids can't ask)
                if watchorder is None:
                    raise HelperError(503, "Watch order isn't on the server yet. It arrives with Tower's next hourly update.")
                status, answer = watchorder.route(method, path, query, token, user_id, is_kids)
                return self.send(status, answer)
            if path.startswith("/api/specials/"):
                # Anime shows: Missing pieces, filler labels, Get (everyone signed in; Kids can't Get)
                if specials is None:
                    raise HelperError(503, "Missing pieces aren't on the server yet. They arrive with Tower's next hourly update.")
                status, answer = specials.route(method, path, query, self.read_json, is_admin, is_kids)
                return self.send(status, answer)
            if path.startswith("/api/asks/"):
                # Why Ben said no (everyone reads, Ben writes) and who gets an automatic yes (Ben only)
                return self.send(200, asks_route(method, path, token, user_id, is_admin, is_kids, self.read_json))
            if path == "/api/reviews" or path == "/api/reviews/key":
                return self.send(200, reviews_route(method, path, query, is_admin, is_kids, self.read_json))
            if path == "/api/anime/mal-key":
                # Ben 2026-12-15: the free MyAnimeList Client ID, used when Jikan can't be reached (Ben only)
                if not is_admin:
                    raise HelperError(403, "Only Ben can do that.")
                if _mal is None:
                    raise HelperError(503, "Run the Glowfin setup command again first.")
                if method == "POST":
                    out = _mal.set_client_id((self.read_json() or {}).get("clientId"))
                    if out.get("ok"):
                        _mal_fill_wake.set()
                        _anime_lists_wake.set()
                    return self.send(200, out)
                return self.send(200, _mal.status())
            if method == "GET" and path == "/api/activity":
                # Server, Activity: hours watched by each person, most watched, busiest times (Ben only)
                if not is_admin:
                    raise HelperError(403, "Only Ben can see this.")
                return self.send(200, activity_page((query.get("month") or [""])[0]))
            if method == "GET" and path == "/api/family":
                # Ben's "Request for" picker: who he can ask for (grown-ups only, never Kids)
                if not is_admin:
                    raise HelperError(403, "Only Ben can ask for someone else.")
                return self.send(200, {"people": family_people(token), "me": user_id})
            read_json, for_person = self.read_json, None
            if method == "POST" and is_admin and path in ("/api/music/request", "/api/books/request"):
                # Ben asking on behalf of someone in the family: it's theirs (their list, their "it's ready" news)
                body = self.read_json()
                for_person = asking_for(token, body)
                read_json = lambda: body  # noqa: E731
            if method == "POST" and path == "/api/follow-show":
                # Glowfin new look: "Every new season from now on" on the season picker (everyone but Kids)
                if is_kids:
                    raise HelperError(403, "Ask a grown-up to ask for this.")
                if tools is None:
                    raise HelperError(503, "The Server page tools aren't on the server yet. Run the Glowfin setup command again.")
                try:
                    return self.send(200, tools.follow_show(self.read_json(), _names.get(user_id, "")))
                except tools.ToolError as e:
                    raise HelperError(e.status, e.message)
            if method == "POST" and path == "/api/bad-copy":
                # Player > Fix a problem > This copy is bad (everyone but Kids): Radarr / Sonarr throw the file away,
                # never take that download again, and look for a new copy (Idea Box 29)
                if is_kids:
                    raise HelperError(403, "Ask a grown-up to fix this one.")
                if tools is None:
                    raise HelperError(503, "The Server page tools aren't on the server yet. Run the Glowfin setup command again.")
                item_id = str(self.read_json().get("id") or "")
                if not re.fullmatch(r"[0-9a-fA-F-]{32,36}", item_id):
                    raise HelperError(400, "Which movie or episode?")
                status, raw, _ = jellyfin_call("GET", f"/Users/{user_id}/Items/{item_id}?Fields=ProviderIds,Path", token)
                if status != 200:
                    raise HelperError(404, "That isn't on Glowfin any more.")
                item = json.loads(raw or b"{}")
                # One Pace isn't in Sonarr: its own sorter fetches a fresh copy (Ben 2026-12-17)
                if (
                    item.get("Type") == "Episode"
                    and onepace is not None
                    and (item.get("SeriesName") == "One Pace" or "/One Pace/" in str(item.get("Path") or ""))
                ):
                    _names_who = _names.get(user_id, "") or user_id
                    print(f"bad copy: {_names_who} asked for a new One Pace copy", flush=True)
                    return self.send(200, {"message": onepace.bad_copy(item.get("ParentIndexNumber"), item.get("IndexNumber"))})
                info = {"type": item.get("Type"), "tmdb": (item.get("ProviderIds") or {}).get("Tmdb"), "name": item.get("Name")}
                if item.get("Type") == "Episode":
                    info.update({"season": item.get("ParentIndexNumber"), "episode": item.get("IndexNumber"), "name": item.get("SeriesName")})
                    status, raw, _ = jellyfin_call("GET", f"/Users/{user_id}/Items/{item.get('SeriesId')}?Fields=ProviderIds", token)
                    ids = (json.loads(raw or b"{}").get("ProviderIds") or {}) if status == 200 else {}
                    info.update({"tvdb": ids.get("Tvdb"), "tmdb": ids.get("Tmdb")})
                try:
                    return self.send(200, tools.bad_copy(info, _names.get(user_id, "") or user_id))
                except tools.ToolError as e:
                    raise HelperError(e.status, e.message)
            if path.startswith("/api/music/"):
                # Music requests, playlists and the music tidy-up (only the admin, Ben, can use them)
                if music is None:
                    raise HelperError(503, "Music isn't on the server yet. Run the Glowfin setup command again.")
                status, answer = music.route(
                    method, path, query, token, user_id, is_admin, read_json, is_kids=is_kids, user_name=_names.get(user_id, ""), for_person=for_person
                )
                return self.send(status, answer)
            if path.startswith("/api/books/"):
                # Books: manga, ebooks and audiobooks (everyone; Kids only see kids' books)
                if books is None:
                    raise HelperError(503, "Books aren't on the server yet. Run the Glowfin setup command again.")
                answer = books.route(method, path, query, token, user_id, is_admin, is_kids, read_json, user_name=_names.get(user_id, ""), for_person=for_person)
                if answer[0] == "file":
                    return self.send_range(answer[1], answer[2], head=(method == "HEAD"))
                if len(answer) == 3:
                    return self.send(answer[0], answer[1], answer[2])
                return self.send(answer[0], answer[1])
            if path.startswith("/api/subwords/"):
                # The browser player is showing picture subtitles: Tower makes word ones (benflix_tvready.py)
                wanted = re.fullmatch(r"/api/subwords/([0-9a-fA-F-]{32,36})", path)
                if tvready is None or method != "GET" or not wanted:
                    raise HelperError(404, "Not found")
                return self.send(200, tvready.words_status(wanted.group(1)))
            if path.startswith("/api/subsync/"):
                # The player's "Subtitles are off" button: Tower lines them up with the voices
                if care is None:
                    raise HelperError(503, "The subtitle fixer isn't on the server yet. Run the Glowfin setup command again.")
                if is_kids:
                    raise HelperError(403, "Ask a grown-up to fix these subtitles.")
                status, answer = care.user_route(method, path, self.read_json, who=_names.get(user_id, ""))
                return self.send(status, answer)
            if path.startswith("/api/admin/"):
                if not is_admin:
                    raise HelperError(403, "Only the server admin can use the Server page tools.")
                if care is not None and path.startswith("/api/admin/care/"):
                    care.remember_admin(token, user_id)
                    answer = care.admin_route(method, path, query, self.read_json)
                    if answer is not None:
                        return self.send(answer[0], answer[1])
                if keeper is not None and path.startswith("/api/admin/card/"):
                    answer = keeper.admin_route(method, path, self.read_json, token)
                    if answer is not None:
                        return self.send(answer[0], answer[1])
                if posters is not None and path.startswith("/api/admin/posters/"):
                    posters.remember_admin(token, user_id)
                    answer = posters.admin_route(method, path, query, self.read_json)
                    if answer is not None:
                        return self.send(answer[0], answer[1])
                if self.admin_route(method, path, query, token) is not False:
                    return
                return self.send(404, {"error": "Not found"})
            if web is not None and path.startswith("/api/web/stream/") and method in ("GET", "HEAD"):
                # Video, sound and subtitles for the browser player, passed on from Jellyfin a piece at a time
                jf_path = path[len("/api/web/stream"):] + (("?" + parsed.query) if parsed.query else "")
                return web.stream(self, JELLYFIN_URL + jf_path, jellyfin_auth(token, self.web_device()), key=token)
            if path.startswith("/api/web/jf/"):
                # The browser's Jellyfin requests. Everyone signed in can use them; Jellyfin itself checks
                # what each person is allowed to see and change.
                body = None
                if method in ("POST", "PUT", "DELETE"):
                    length = int(self.headers.get("Content-Length") or 0)
                    if length > 1024 * 1024:
                        raise HelperError(413, "That's too big.")
                    body = self.rfile.read(length) if length > 0 else b""
                jf_path = path[len("/api/web/jf"):] + (("?" + parsed.query) if parsed.query else "")
                kids_path = kids_list_path(jf_path, _kids_big.get(user_id, False)) if is_kids and method == "GET" else None
                status, data, ctype = jellyfin_call(
                    method, kids_path or jf_path, token=token, body=body, device_id=self.web_device(), content_type=self.headers.get("Content-Type")
                )
                if kids_path and status == 200 and "json" in (ctype or ""):
                    # Kids accounts: only titles rated for kids (unrated ones are left out, like in the app)
                    data = kids_filter(data, token, self.web_device(), _kids_big.get(user_id, False))
                return self.send(status, data, ctype)
            if method == "GET" and path == "/api/games":
                games = load_games()
                if is_kids:
                    games["consoles"] = [
                        dict(c, games=[x for x in c["games"] if x["kids"]]) for c in games["consoles"]
                    ]
                    games["consoles"] = [c for c in games["consoles"] if c["games"]]
                return self.send(200, games)
            if path == "/api/games/problems":
                if method == "POST":
                    return self.send(200, add_game_problem(self.read_json(), _names.get(user_id, "")))
                if not is_admin:
                    raise HelperError(403, "Only the main profile can see this.")
                if method == "GET":
                    return self.send(200, {"problems": game_problems()})
                if method == "DELETE":
                    gid = (query.get("id") or [""])[0]
                    return self.send(200, clear_game_problems(int(gid) if gid.isdigit() else None))
            if path == "/api/games/kids":
                # Server page: which games Kids get (the main profile only)
                if not is_admin:
                    raise HelperError(403, "Only the main profile can change this.")
                if method == "GET":
                    return self.send(200, kids_games_list())
                if method == "POST":
                    body = self.read_json()
                    return self.send(200, set_kids_choice(body.get("id"), body.get("kids"), bool(body.get("reset"))))
            m = re.fullmatch(r"/api/(?:info|cover|rom|save)/(\d+)(?:/.*)?", path)
            if is_kids and m:
                if not _kids_ids:
                    load_games()
                if int(m.group(1)) not in _kids_ids:
                    raise HelperError(403, "That game isn't rated for kids.")
            m = re.fullmatch(r"/api/info/(\d+)", path)
            if method == "GET" and m:
                return self.send(200, game_info(int(m.group(1))))
            m = re.fullmatch(r"/api/cover/(\d+)", path)
            if method == "GET" and m:
                data, ctype = cover(int(m.group(1)))
                return self.send(200, data, ctype)
            m = re.fullmatch(r"/api/rom/(\d+)", path)
            if method == "GET" and m:
                return self.send(200, rom_files(int(m.group(1))))
            m = re.fullmatch(r"/api/rom/(\d+)/file", path)
            if method == "GET" and m:
                name = (query.get("name") or [""])[0]
                if name == DISC_LIST:
                    _, gpath = game_path(int(m.group(1)))
                    discs = disc_list(gpath)
                    if discs is None:
                        raise HelperError(404, "That game file wasn't found on the server.")
                    return self.send(200, discs, "audio/x-mpegurl")
                return self.send_file(rom_file(int(m.group(1)), name))
            m = re.fullmatch(r"/api/rom/(\d+)/zip", path)
            if method == "GET" and m:
                return send_rom_zip(self, int(m.group(1)))
            if method == "GET" and path == "/api/bios":
                return self.send(200, bios_list())
            if method == "GET" and path == "/api/bios/file":
                return self.send_file(bios_file((query.get("path") or [""])[0]))
            if method == "GET" and path == "/api/popular":
                # Search's Popular row: what the household watches most (not for Kids)
                if is_kids:
                    return self.send(200, {"items": []})
                return self.send(200, {"items": household_popular()})
            if method == "GET" and path == "/api/saves/recent":
                return self.send(200, recent_saves(user_id))
            m = re.fullmatch(r"/api/save/(\d+)", path)
            if method == "GET" and m:
                return self.send(200, save_info(user_id, int(m.group(1))))
            m = re.fullmatch(r"/api/save/(\d+)/(srm|state[1-3]?|png[1-3]?)", path)
            if m:
                game_id, kind = int(m.group(1)), m.group(2)
                f = os.path.join(save_dir(user_id, game_id), "save." + kind)
                if method == "GET":
                    if not os.path.isfile(f):
                        raise HelperError(404, "No save yet.")
                    return self.send_file(f)
                if method == "PUT":
                    when = int((query.get("time") or ["0"])[0] or 0)
                    return self.send(200, put_save(user_id, game_id, kind, self.read_body(SAVE_KINDS[kind]), when))
                if method == "DELETE":
                    if os.path.isfile(f):
                        os.remove(f)
                    return self.send(200, {"ok": True})
            self.send(404, {"error": "Not found"})
        except HelperError as e:
            self.send(e.status, {"error": e.message})
        except (BrokenPipeError, ConnectionResetError):
            pass  # The TV stopped the download
        except Exception as e:  # Keep the helper running whatever happens
            if tools is not None and isinstance(e, tools.ToolError):
                return self.send(e.status, {"error": e.message})
            self.log_error("Unexpected error: %r", e)
            try:
                self.send(500, {"error": "Something went wrong in Tower's helper."})
            except OSError as _qe:
                _quiet.noted("helper:route", _qe)

    def do_GET(self):
        self.route("GET")

    def do_POST(self):
        self.route("POST")

    def do_PUT(self):
        self.route("PUT")

    def do_DELETE(self):
        self.route("DELETE")

    def do_HEAD(self):
        self.route("HEAD")



# Benflix: Tower's "address book". The apps ask for it while they're connected and remember every address, so when
# one stops working (Tower moved, the phone left home, the internet address changed) they quietly try the others.
_ADDR_FILES = ("/skips/benflix-addresses.json", "/musicdata/benflix-addresses.json", "/tmp/benflix-addresses.json")
_addr_lock = threading.Lock()


def _addr_file():
    for f in _ADDR_FILES:
        if os.path.isdir(os.path.dirname(f)):
            return f
    return _ADDR_FILES[-1]


def _addr_saved():
    try:
        with open(_addr_file()) as f:
            data = json.load(f)
        return data if isinstance(data, dict) else {}
    except (OSError, ValueError):
        return {}


def learn_internet_address(host, proto):
    """Remembers the internet name (like myserver.duckdns.org) people reach Tower by, from the proxy's Host header."""
    host = (host or "").strip().lower().split(":")[0]
    if not host or not re.fullmatch(r"[a-z0-9.-]+\.[a-z]{2,}", host) or host.startswith("tower"):
        return
    url = ("https://" if (proto or "https").lower() != "http" else "http://") + host
    with _addr_lock:
        data = _addr_saved()
        known = [u for u in data.get("internet", []) if isinstance(u, str)]
        if url in known:
            return
        data["internet"] = ([url] + known)[:4]
        try:
            with open(_addr_file(), "w") as f:
                json.dump(data, f)
        except OSError as _qe:
            _quiet.noted("helper:learn_internet_address", _qe)


def _own_ip(towards):
    import socket

    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        try:
            s.connect((towards, 80))
            return s.getsockname()[0]
        finally:
            s.close()
    except OSError:
        return None


def tower_addresses():
    """Every address Tower's Jellyfin can be reached at, best first. The apps check each one is really this server."""
    port = urllib.parse.urlparse(JELLYFIN_URL).port or 8096
    out = []

    def add(url, kind):
        if url and url not in [a["url"] for a in out]:
            out.append({"url": url, "kind": kind})

    home = _own_ip("1.1.1.1")
    if home and not home.startswith("127."):
        add(f"http://{home}:{port}", "home")
    add(f"http://tower:{port}", "name")
    saved = _addr_saved()
    for u in saved.get("internet", []):
        add(u, "internet")
    ts = _own_ip("100.100.100.100")
    if ts and ts.startswith("100.") and 64 <= int(ts.split(".")[1]) <= 127:
        add(f"http://{ts}:{port}", "tailscale")
    for u in saved.get("extra", []):
        add(u, "extra")
    server_id = None
    try:
        server_id = json.loads(urllib.request.urlopen(JELLYFIN_URL + "/System/Info/Public", timeout=4).read()).get("Id")
    except Exception as _qe:
        _quiet.noted("helper:tower_addresses", _qe)
    return {"id": server_id, "addresses": out, "checked": int(time.time())}


# ---------------------------------------------------------------------------------------------------------------
# Request doctor (Ben 2026-11-17): movie and show requests that go through Seerr into Radarr and Sonarr.
#  - Anime movies: Seerr only knows "anime" for shows, so anime movies went to the normal Movies folder with the
#    normal movie rules (which block Japanese + English audio). A Seerr override rule now sends Japanese animated
#    movies to Radarr's anime profile and anime folder. Seerr's Sonarr anime profile/folder are filled in if empty.
#  - Requests Seerr couldn't hand to Radarr/Sonarr ("failed") are retried every few hours instead of looking declined.
#  - Asks that Radarr/Sonarr never got, or lost, are sent over again once (_doctor_lost_asks).
#  - Anime ids: AniList / MyAnimeList number -> TMDB number, so the Anime tab opens the right title instead of
#    guessing by name (the live-action One Piece instead of the anime). From Fribb's anime-lists, refreshed daily.
ANIME_IDS_URL = "https://raw.githubusercontent.com/Fribb/anime-lists/master/anime-list-full.json"
ANIME_IDS_FILE = os.path.join(SAVES, ".benflix", "anime-tmdb-ids.json")
DOCTOR_FILE = os.path.join(SAVES, ".benflix", "request-doctor.json")
RETRY_EVERY_S = 6 * 3600
_anime_ids = {"at": 0, "al": {}, "mal": {}}
_anime_ids_lock = threading.Lock()


def _doctor_log(text):
    print(f"Request doctor: {text}", flush=True)


def _anime_ids_load():
    """The AniList/MAL -> TMDB table, from disk or GitHub (once a day)"""
    with _anime_ids_lock:
        if _anime_ids["al"] and time.time() - _anime_ids["at"] < 86400:
            return _anime_ids
        try:
            with open(ANIME_IDS_FILE) as f:
                saved = json.load(f)
            if time.time() - saved.get("at", 0) < 86400 and saved.get("al"):
                _anime_ids.update(saved)
                return _anime_ids
        except (OSError, ValueError):
            saved = None
        try:
            with urllib.request.urlopen(ANIME_IDS_URL, timeout=60) as r:
                rows = json.loads(r.read())
            al, mal = {}, {}
            for x in rows:
                t = x.get("themoviedb_id")
                if not isinstance(t, dict):
                    continue
                key = f"movie:{t['movie']}" if t.get("movie") else (f"tv:{t['tv']}" if t.get("tv") else None)
                if not key:
                    continue
                if x.get("anilist_id"):
                    al[str(x["anilist_id"])] = key
                if x.get("mal_id"):
                    mal[str(x["mal_id"])] = key
            _anime_ids.update({"at": time.time(), "al": al, "mal": mal})
            try:
                os.makedirs(os.path.dirname(ANIME_IDS_FILE), exist_ok=True)
                with open(ANIME_IDS_FILE + ".tmp", "w") as f:
                    json.dump(_anime_ids, f)
                os.replace(ANIME_IDS_FILE + ".tmp", ANIME_IDS_FILE)
            except OSError as _qe:
                _quiet.noted("helper:_anime_ids_load", _qe)
        except Exception as e:  # GitHub down: keep the old table, the apps fall back to names
            _doctor_log(f"couldn't get the anime id list ({e})")
            if saved and saved.get("al"):
                _anime_ids.update(saved)
        return _anime_ids


# Shared anime scores (Ben 2026-11-24, "AniList rate limits quickly"): the first device that looks a title up
# hands its AniList match and score (and the MyAnimeList score) to Tower, and every other device reads them from
# here instead of asking AniList and Jikan itself. Kept 30 days, then looked up again by whichever device is first.
ANIME_SCORES_FILE = os.path.join(SAVES, ".benflix", "anime-scores.json")
ANIME_SCORES_KEEP_S = 30 * 86400
_anime_scores = None
_anime_scores_lock = threading.Lock()


def _anime_scores_table():
    global _anime_scores
    if _anime_scores is None:
        try:
            with open(ANIME_SCORES_FILE) as f:
                saved = json.load(f)
            _anime_scores = {"jf": dict(saved.get("jf") or {}), "mal": dict(saved.get("mal") or {})}
        except (OSError, ValueError, AttributeError):
            _anime_scores = {"jf": {}, "mal": {}}
    return _anime_scores


def anime_scores_get():
    """GET /api/anime/scores -> {"jf": {jellyfinId: {"al", "s", "mal", "t", "at"}}, "mal": {malId: {"s", "at"}}}"""
    with _anime_scores_lock:
        table = _anime_scores_table()
        old = time.time() - ANIME_SCORES_KEEP_S
        return {
            "jf": {k: v for k, v in table["jf"].items() if v.get("at", 0) > old},
            "mal": {k: v for k, v in table["mal"].items() if v.get("at", 0) > old},
        }


def _num(x, lo, hi):
    return x if isinstance(x, (int, float)) and not isinstance(x, bool) and lo <= x <= hi else None


def anime_scores_add(body):
    """POST /api/anime/scores with the same shape as GET: only numbers and short tags are kept"""
    jf = body.get("jf") if isinstance(body, dict) else None
    mal = body.get("mal") if isinstance(body, dict) else None
    now = time.time()
    added = 0
    with _anime_scores_lock:
        table = _anime_scores_table()
        for k, v in list((jf or {}).items())[:500] if isinstance(jf, dict) else []:
            key = str(k).replace("-", "").lower()
            if not re.fullmatch(r"[0-9a-f]{32}", key) or not isinstance(v, dict):
                continue
            al = _num(v.get("al"), 1, 10**9)
            if not al:
                continue
            tags = [t[:40] for t in (v.get("t") or []) if isinstance(t, str)][:8] if isinstance(v.get("t"), list) else []
            table["jf"][key] = {"al": int(al), "s": _num(v.get("s"), 0, 100), "mal": _num(v.get("mal"), 0, 10**9), "t": tags, "at": now}
            added += 1
        for k, v in list((mal or {}).items())[:500] if isinstance(mal, dict) else []:
            if not str(k).isdigit() or not isinstance(v, dict):
                continue
            had = table["mal"].get(str(int(k))) or {}
            if had.get("tw") and had.get("at", 0) > now - ANIME_SCORES_KEEP_S:
                continue  # Tower's own lookup (with the cover) wins
            age = v.get("r") if isinstance(v.get("r"), str) and v.get("r") in ("",) + tuple(_MAL_AGES.values()) else None
            table["mal"][str(int(k))] = {"s": _num(v.get("s"), 0, 10), "at": now, **({"r": age} if age is not None else {})}
            added += 1
        # MyAnimeList numbers a device asked about (its own Jikan lookup failed): Tower looks them up itself
        wanted = body.get("want") if isinstance(body, dict) else None
        for k in (wanted if isinstance(wanted, list) else [])[:500]:
            if str(k).isdigit() and int(k) > 0:
                _mal_wanted.add(str(int(k)))
        if added:
            _anime_scores_save(table, now)
    if added or _mal_wanted:
        _mal_fill_wake.set()
    return {"added": added}


def _anime_scores_save(table, now):
    """Writes the shared table (old entries dropped); call with _anime_scores_lock held"""
    old = now - ANIME_SCORES_KEEP_S
    for part in ("jf", "mal"):
        table[part] = {k: v for k, v in table[part].items() if v.get("at", 0) > old}
    try:
        os.makedirs(os.path.dirname(ANIME_SCORES_FILE), exist_ok=True)
        with open(ANIME_SCORES_FILE + ".tmp", "w") as f:
            json.dump(table, f)
        os.replace(ANIME_SCORES_FILE + ".tmp", ANIME_SCORES_FILE)
    except OSError as _qe:
        _quiet.noted("helper:anime_scores_add", _qe)


# MyAnimeList scores filled in by Tower (Ben 2026-12-05: "I only see AniList", MAL first then AniList): every anime
# the devices matched has a MyAnimeList number, and Tower asks Jikan for its score itself, one a little over a second
# apart, so the MAL score shows on every TV, phone and browser even when a device can't reach Jikan.
_mal_wanted = set()
_mal_fill_wake = threading.Event()
MAL_FILL_GAP_S = 1.2
# Ben 2026-12-08 (TV anime rows took a minute or more): while Tower builds the Requests > Anime rows, the background
# score and age fill waits, so the rows get MyAnimeList's turns first (the age fill can be hundreds of questions)
_anime_lists_building = threading.Event()
LISTS_FIRST_MAX_S = 15 * 60
# Ben 2026-12-07 (every anime row failed in the browser): Tower, the TVs, phones and browsers all reach MyAnimeList and
# AniList from the same home internet address, and both sites count questions per address. Tower now leaves room for
# the devices (a Jikan question at most every 1.6 s, AniList every 4 s) and, when a site says "slow down" (429), it
# stops asking that site at all until the wait is over instead of trying again and again.
_JIKAN_GAP_S = 1.6
_jikan_gate = threading.Lock()
_jikan_last = [0.0]
_anime_rest = {"jikan": 0.0, "anilist": 0.0, "kitsu": 0.0}


class AnimeSiteResting(Exception):
    """MyAnimeList (Jikan) or AniList asked Tower to slow down; nothing is asked until the wait is over"""


def _anime_site_rest(site, e=None, default=90):
    secs = default
    try:
        secs = int((e.headers.get("Retry-After") if e is not None and e.headers else None) or default)
    except (TypeError, ValueError):
        secs = default
    _anime_rest[site] = time.time() + min(max(secs, 30), 600)


def _anime_site_check(site):
    if time.time() < _anime_rest[site]:
        raise AnimeSiteResting(site)


def _jikan_body(path, timeout=20):
    """Jikan's whole answer for path. Ben 2026-12-15 (Fix list: thousands of "Network unreachable" a week): when Jikan
    can't be reached Tower stops asking it for a while, and the official MyAnimeList site answers instead once its
    Client ID is saved (benflix_mal.py). Raises AnimeSiteResting when neither can answer now."""
    if _mal is None:
        _anime_site_check("jikan")
        _jikan_turn()
        req = urllib.request.Request("https://api.jikan.moe/v4/" + path, headers={"Accept": "application/json", "User-Agent": "Glowfin-Tower/1.0"})
        try:
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return json.load(r) or {}
        except urllib.error.HTTPError as e:
            if e.code == 429:
                _anime_site_rest("jikan", e)
            raise
    try:
        return _mal.get(path, timeout)
    except _mal.Resting as e:
        _anime_rest["jikan"] = max(_anime_rest["jikan"], min(_mal.rest_until(), time.time() + 600))
        raise AnimeSiteResting("jikan") from e


def _jikan_turn():
    """Every Jikan question Tower asks (scores, Top 10, Requests rows) takes its turn, a little over a second apart,
    so together they stay under MyAnimeList's limit"""
    with _jikan_gate:
        wait = _jikan_last[0] + _JIKAN_GAP_S - time.time()
        if wait > 0:
            time.sleep(wait)
        _jikan_last[0] = time.time()


# Age ratings (Ben 2026-12-08: "Requests pages do not show age ratings?"): MyAnimeList's own rating, shortened.
# "R+ - Mild Nudity" and "Rx - Hentai" are adult; the devices put an "Adult" label on those covers.
_MAL_AGES = {"G": "G", "PG": "PG", "PG-13": "PG-13", "R": "R 17+", "R+": "R+", "RX": "Rx"}


def _mal_age(text):
    """ "R+ - Mild Nudity" -> "R+", "R - 17+ (violence & profanity)" -> "R 17+"; None when MAL has no rating """
    head = str(text or "").split(" - ")[0].strip().upper()
    return _MAL_AGES.get(head)


def _jikan_mal_score(mal_id, kind="anime"):
    """(score 0-10 or None, cover url or None, age rating or None) from Jikan; (None, None, None) when MyAnimeList
    doesn't have it; raises when Jikan can't answer now"""
    try:
        data = (_jikan_body(f"{kind}/{int(mal_id)}") or {}).get("data") or {}
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return None, None, None
        raise
    s = data.get("score")
    jpg = (data.get("images") or {}).get("jpg") or {}
    cover = jpg.get("large_image_url") or jpg.get("image_url")
    return (float(s) if isinstance(s, (int, float)) and not isinstance(s, bool) and s > 0 else None), cover, _mal_age(data.get("rating"))


def _anime_mal_fill_once():
    now = time.time()
    with _anime_scores_lock:
        table = _anime_scores_table()
        old = now - ANIME_SCORES_KEEP_S
        want = {str(v["mal"]) for v in table["jf"].values() if isinstance(v.get("mal"), int) and v["mal"] > 0}
        # Ben 2026-12-08 (no Adult tag yet on v810): what the Requests rows and devices asked about goes first, so
        # their age ratings don't wait behind the whole library's
        asked = set(_mal_wanted)
        want |= asked
        _mal_wanted.clear()
        # Not known, older than 30 days, only a device's score (Tower adds the cover), or no age rating yet
        todo = sorted(
            (
                m for m in want
                if table["mal"].get(m, {}).get("at", 0) <= old or not table["mal"][m].get("tw") or "r" not in table["mal"][m]
            ),
            key=lambda m: (m not in asked, int(m) if m.isdigit() else 0),
        )
    fails = 0
    since_save = 0
    for m in todo[:600]:
        waited = 0
        while _anime_lists_building.is_set() and waited < LISTS_FIRST_MAX_S:
            time.sleep(5)
            waited += 5
        try:
            s, cover, age = _jikan_mal_score(m)
        except AnimeSiteResting:
            _mal_wanted.update(todo[todo.index(m):600])  # MyAnimeList said slow down: the rest wait for next round
            break
        except urllib.error.HTTPError as e:
            if e.code == 429:  # too many questions: stop for now, these come next round
                _mal_wanted.update(todo[todo.index(m):600])
                break
            fails += 1
        except Exception as e:  # noqa: BLE001
            fails += 1
            if fails == 1:
                _quiet.noted("helper:anime_mal_fill", e)
        else:
            with _anime_scores_lock:
                table = _anime_scores_table()
                table["mal"][m] = {"s": s, "c": cover if isinstance(cover, str) else None, "r": age or "", "tw": 1, "at": time.time()}
                since_save += 1
                if since_save >= 20:
                    _anime_scores_save(table, time.time())
                    since_save = 0
        if fails >= 5:  # Jikan is down: try again next round
            break
        time.sleep(MAL_FILL_GAP_S)
    if since_save:
        with _anime_scores_lock:
            _anime_scores_save(_anime_scores_table(), time.time())


def anime_mal_get(query):
    """GET /api/anime/mal?ids=1,2 -> {"1": {"s": 8.6, "c": "https://cdn.myanimelist.net/...", "r": "R+"}} for the ones
    Tower knows ("r" = MyAnimeList's age rating, "" when it has none, left out when Tower hasn't looked yet); the rest
    are looked up in the background (ask again a minute later)"""
    ids = [i for i in re.split(r"[,\s]+", ",".join(query.get("ids", []))) if i.isdigit() and int(i) > 0][:200]
    now = time.time()
    out = {}
    with _anime_scores_lock:
        table = _anime_scores_table()
        for i in ids:
            key = str(int(i))
            v = table["mal"].get(key)
            if v and v.get("at", 0) > now - ANIME_SCORES_KEEP_S:
                out[key] = {"s": v.get("s"), "c": v.get("c")}
                if "r" in v:
                    out[key]["r"] = v["r"]
                if not v.get("tw") or "r" not in v:  # only a device's score so far, or no age yet: Tower adds them
                    _mal_wanted.add(key)
            else:
                _mal_wanted.add(key)
    if _mal_wanted:
        _mal_fill_wake.set()
    return out


# Backups (Ben 2026-12-08, F6, MyAnimeList first): an anime's page extras (cast and voices, fan tags, next episode,
# related seasons) kept on Tower for every device and the browser. Cast and voices come from MyAnimeList first,
# AniList's answer fills in the tags, the next episode and the related seasons. When AniList is out the page is made
# from MyAnimeList alone; when both are out the copy kept last time is used. Answer: {"media": <AniList's shape>, "from"}.
ANIME_EXTRAS_FILE = os.path.join(SAVES, ".benflix", "anime-extras.json")
ANIME_EXTRAS_KEEP_S = 2 * 86400
ANIME_EXTRAS_MAX = 800
_anime_extras = {"table": None, "saved": 0.0}
_anime_extras_lock = threading.Lock()
_ANIME_TITLE = "title { english romaji native } synonyms"
ANIME_EXTRAS_QUERY = (
    "query ($id: Int, $idMal: Int) { Media(id: $id, idMal: $idMal, type: ANIME) { id idMal format averageScore meanScore status genres "
    + _ANIME_TITLE
    + " startDate { year month } tags { name rank isMediaSpoiler isGeneralSpoiler isAdult } nextAiringEpisode { episode airingAt }"
    " characters(sort: [ROLE, RELEVANCE, ID], perPage: 16) { edges { role node { name { full } image { medium } }"
    " japanese: voiceActors(language: JAPANESE, sort: [RELEVANCE, ID]) { name { full } image { medium } }"
    " english: voiceActors(language: ENGLISH, sort: [RELEVANCE, ID]) { name { full } image { medium } } } }"
    " relations { edges { relationType node { id type format status " + _ANIME_TITLE + " startDate { year month } nextAiringEpisode { episode airingAt }"
    " relations { edges { relationType node { id type format " + _ANIME_TITLE + " nextAiringEpisode { episode airingAt } } } } } } } } }"
)


def _anime_extras_table():
    if _anime_extras["table"] is None:
        try:
            with open(ANIME_EXTRAS_FILE) as f:
                _anime_extras["table"] = json.load(f)
        except (OSError, ValueError):
            _anime_extras["table"] = {}
        if not isinstance(_anime_extras["table"], dict):
            _anime_extras["table"] = {}
    return _anime_extras["table"]


def _anime_extras_save():
    if time.time() - _anime_extras["saved"] < 120:
        return
    _anime_extras["saved"] = time.time()
    t = _anime_extras_table()
    if len(t) > ANIME_EXTRAS_MAX:
        for k, _v in sorted(t.items(), key=lambda kv: kv[1].get("at") or 0)[: len(t) - ANIME_EXTRAS_MAX]:
            t.pop(k, None)
    try:
        os.makedirs(os.path.dirname(ANIME_EXTRAS_FILE), exist_ok=True)
        with open(ANIME_EXTRAS_FILE + ".tmp", "w") as f:
            json.dump(t, f)
        os.replace(ANIME_EXTRAS_FILE + ".tmp", ANIME_EXTRAS_FILE)
    except OSError as e:
        _quiet.noted("helper:anime_extras_save", e)


def _anime_extras_anilist(anilist, mal):
    variables = {"id": int(anilist)} if anilist else {"idMal": int(mal)}
    req = urllib.request.Request(
        "https://graphql.anilist.co",
        data=json.dumps({"query": ANIME_EXTRAS_QUERY, "variables": variables}).encode(),
        headers={"Content-Type": "application/json", "Accept": "application/json", "User-Agent": "Glowfin-Tower/1.0"},
    )
    _anime_site_check("anilist")
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            media = (((json.load(r) or {}).get("data") or {}).get("Media")) or None
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return None
        if e.code == 429:
            _anime_site_rest("anilist", e)
        raise
    return media


def _mal_person(n):
    """MyAnimeList writes "Last, First": shown as "First Last" like AniList"""
    n = (n or "").strip()
    if ", " in n:
        last, first = n.split(", ", 1)
        return f"{first} {last}"
    return n


def _anime_extras_mal_cast(mal):
    """MyAnimeList's characters and voices, as AniList's character edges"""
    edges = []
    rows = _jikan_list(f"anime/{int(mal)}/characters")
    rows.sort(key=lambda c: (c.get("role") != "Main", -(c.get("favorites") or 0)))
    for c in rows[:16]:
        ch = c.get("character") or {}
        voices = c.get("voice_actors") or []

        def voice(lang):
            return [{"name": {"full": _mal_person((v.get("person") or {}).get("name"))}, "image": {"medium": (((v.get("person") or {}).get("images") or {}).get("jpg") or {}).get("image_url")}}
                    for v in voices if v.get("language") == lang][:1]

        edges.append({
            "role": "MAIN" if c.get("role") == "Main" else "SUPPORTING",
            "node": {"name": {"full": _mal_person(ch.get("name"))}, "image": {"medium": ((ch.get("images") or {}).get("jpg") or {}).get("image_url")}},
            "japanese": voice("Japanese"),
            "english": voice("English"),
        })
    return edges


def _anime_extras_mal_media(mal, anilist):
    """The page from MyAnimeList alone (AniList out of reach)"""
    rows = _jikan_list(f"anime/{int(mal)}/full")
    d = rows if isinstance(rows, dict) else {}
    if not d:
        return None
    aired = ((d.get("aired") or {}).get("prop") or {}).get("from") or {}
    status = {"Finished Airing": "FINISHED", "Currently Airing": "RELEASING", "Not yet aired": "NOT_YET_RELEASED"}.get(d.get("status") or "", "")
    themes = [g.get("name") for g in (d.get("themes") or []) + (d.get("demographics") or []) if g.get("name")]
    return {
        "id": int(anilist) if anilist else None,
        "idMal": int(mal),
        "format": {"TV": "TV", "Movie": "MOVIE", "OVA": "OVA", "ONA": "ONA", "Special": "SPECIAL", "Music": "MUSIC"}.get(d.get("type") or "", "TV"),
        "averageScore": None,
        "meanScore": None,
        "status": status,
        "genres": [g.get("name") for g in d.get("genres") or [] if g.get("name")],
        "title": {"english": d.get("title_english"), "romaji": d.get("title"), "native": d.get("title_japanese")},
        "synonyms": list(d.get("title_synonyms") or []),
        "startDate": {"year": aired.get("year"), "month": aired.get("month")},
        "tags": [{"name": t, "rank": 80, "isMediaSpoiler": False, "isGeneralSpoiler": False, "isAdult": False} for t in themes],
        "nextAiringEpisode": None,
        "characters": {"edges": []},
        "relations": {"edges": []},
    }


def anime_extras_get(query):
    """GET /api/anime/extras?id=<AniList>&mal=<MyAnimeList>"""
    one = lambda k: (query.get(k) or [""])[0].strip()  # noqa: E731
    anilist = int(one("id")) if one("id").isdigit() else 0
    mal = int(one("mal")) if one("mal").isdigit() else 0
    if not anilist and not mal:
        raise HelperError(400, "Which anime?")
    key = f"a{anilist}" if anilist else f"m{mal}"
    with _anime_extras_lock:
        kept = _anime_extras_table().get(key) or (_anime_extras_table().get(f"m{mal}") if mal else None)
    if kept:
        nxt = ((kept.get("media") or {}).get("nextAiringEpisode") or {}).get("airingAt")
        fresh = time.time() - (kept.get("at") or 0) < ANIME_EXTRAS_KEEP_S and not (nxt and nxt < time.time())
        if fresh:
            return {"media": kept["media"], "from": kept.get("from") or "kept"}
    media, source = None, ""
    try:
        media = _anime_extras_anilist(anilist, mal)
        source = "anilist"
        if _sources is not None:
            _sources.note("anilist", True)
    except Exception as e:  # noqa: BLE001 - AniList out of reach: MyAnimeList alone
        _quiet.noted("helper:anime_extras_anilist", e)
        if _sources is not None:
            _sources.note("anilist", False, repr(e))
    mal = mal or (media or {}).get("idMal") or 0
    if mal:
        try:
            cast = _anime_extras_mal_cast(mal)
            if media is None:
                media = _anime_extras_mal_media(mal, anilist)
            if media is not None and cast:
                media["characters"] = {"edges": cast}
            source = "mal" if media is not None else source
            if _sources is not None:
                _sources.note("mal", True)
        except Exception as e:  # noqa: BLE001 - MyAnimeList out of reach: AniList's cast stays
            if not isinstance(e, AnimeSiteResting):  # out of reach is already on the Outside sites card
                _quiet.noted("helper:anime_extras_mal", e)
            if _sources is not None:
                _sources.note("mal", False, repr(e))
    if media is None:
        if kept:
            return {"media": kept["media"], "from": "kept"}
        raise HelperError(502, "Couldn't reach MyAnimeList or AniList for this anime. Try again in a minute.")
    if _sources is not None:
        _sources.served("Anime page extras", source, "mal")
    with _anime_extras_lock:
        entry = {"media": media, "from": source, "at": int(time.time())}
        t = _anime_extras_table()
        t[key] = entry
        if mal:
            t[f"m{mal}"] = entry
        _anime_extras_save()
    return {"media": media, "from": source}


# Backups (Ben 2026-12-08, F8 + F9): copies Tower keeps of outside files, so they still come when the site is out.
# - Updates (F8): every 15 minutes Tower asks GitHub about the newest Glowfin (a "nothing new" answer doesn't count
#   towards GitHub's 60-an-hour limit for the home) and keeps the answer plus the TV and phone install files. Devices
#   and the browser ask GitHub first and Tower when GitHub can't answer (or the home's limit is used up).
#   GET /update/release.json  and  GET /update/files/<name>.apk   (no sign-in: they're public on GitHub too)
# - Game players (F9): the browser's game player (EmulatorJS) and the TV/phone emulators (libretro) are fetched
#   through Tower the first time and kept, so later plays never need those sites.
#   GET /ejs/<path>  and  GET /cores/<abi>/<file>.so.zip   (no sign-in: open-source files)
COPIES = os.path.join(SAVES, ".benflix", "copies")
UPDATE_API = "https://api.github.com/repos/TheBenPsych/MyStream/releases/tags/latest-build"
UPDATE_KEEP = re.compile(r"^(Benflix|Putback)-release-(arm64-v8a|armeabi-v7a)\.apk$")
EJS_BASE = "https://cdn.emulatorjs.org/"
CORES_BASE = "https://buildbot.libretro.com/nightly/android/latest/"
_copy_locks = {}
_copy_locks_lock = threading.Lock()


def _copy_lock(key):
    with _copy_locks_lock:
        if len(_copy_locks) > 500:
            _copy_locks.clear()
        return _copy_locks.setdefault(key, threading.Lock())


def _fetch_to(url, dest, timeout=60):
    """Downloads url to dest (through a .part file); raises when it can't"""
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": "Glowfin-Tower/1.0"})
    with urllib.request.urlopen(req, timeout=timeout) as r, open(dest + ".part", "wb") as f:
        shutil.copyfileobj(r, f, 1024 * 1024)
    os.replace(dest + ".part", dest)


def update_copy_tick():
    folder = os.path.join(COPIES, "update")
    os.makedirs(folder, exist_ok=True)
    info_path = os.path.join(folder, "release.json")
    etag_path = os.path.join(folder, "etag.txt")
    headers = {"Accept": "application/vnd.github+json", "User-Agent": "Glowfin-Tower/1.0"}
    try:
        with open(etag_path) as f:
            if os.path.isfile(info_path):
                headers["If-None-Match"] = f.read().strip()
    except OSError:
        pass
    try:
        with urllib.request.urlopen(urllib.request.Request(UPDATE_API, headers=headers), timeout=30) as r:
            body = r.read()
            release = json.loads(body)
            etag = r.headers.get("ETag") or ""
    except urllib.error.HTTPError as e:
        if e.code == 304:
            release = None  # nothing new; the files are checked below anyway
        else:
            if _sources is not None:
                _sources.note("github", False, f"GitHub answered {e.code}")
            return
    except (urllib.error.URLError, OSError, ValueError) as e:
        if _sources is not None:
            _sources.note("github", False, repr(e))
        return
    if _sources is not None:
        _sources.note("github", True)
    if release is not None:
        with open(info_path + ".tmp", "wb") as f:
            f.write(body)
        os.replace(info_path + ".tmp", info_path)
        with open(etag_path, "w") as f:
            f.write(etag)
    try:
        with open(info_path) as f:
            release = json.load(f)
    except (OSError, ValueError):
        return
    wanted = {}
    for a in release.get("assets") or []:
        if UPDATE_KEEP.match(a.get("name") or ""):
            wanted[a["name"]] = a
    for name, a in wanted.items():
        dest = os.path.join(folder, name)
        if os.path.isfile(dest) and os.path.getsize(dest) == a.get("size"):
            continue
        try:
            _fetch_to(a.get("browser_download_url"), dest, timeout=600)
            print(f"kept a copy of {name} for updates", flush=True)
        except Exception as e:  # noqa: BLE001 - tried again in 15 minutes
            _quiet.noted("helper:update_copy", e)
    for n in os.listdir(folder):
        if n.endswith(".apk") and n not in wanted:
            try:
                os.remove(os.path.join(folder, n))
            except OSError:
                pass


def update_copy_loop():
    time.sleep(90)
    while True:
        try:
            update_copy_tick()
        except Exception as e:  # noqa: BLE001
            _quiet.noted("helper:update_copy_loop", e)
        time.sleep(15 * 60)


def update_release_copy():
    """The kept GitHub answer, with each kept install file's link pointing at Tower (relative /update/files/...)"""
    folder = os.path.join(COPIES, "update")
    try:
        with open(os.path.join(folder, "release.json")) as f:
            release = json.load(f)
    except (OSError, ValueError):
        raise HelperError(404, "Tower has no copy of the newest version yet.")
    for a in release.get("assets") or []:
        if os.path.isfile(os.path.join(folder, a.get("name") or "-")):
            a["tower_path"] = "/update/files/" + a["name"]
    release["from_tower"] = True
    return release


def kept_file(kind, rel):
    """A game-player file, from Tower's copy, fetched once from the site when Tower doesn't have it yet"""
    if not re.fullmatch(r"[\w.\-/]+", rel or "") or ".." in rel or rel.startswith("/"):
        raise HelperError(400, "Which file?")
    if kind == "ejs":
        if not rel.startswith("4.2.3/data/"):
            raise HelperError(404, "Not found")
        url, source = EJS_BASE + rel, "emulatorjs"
    else:
        if not re.fullmatch(r"(arm64-v8a|armeabi-v7a|x86_64|x86)/\w+_libretro_android\.so\.zip", rel):
            raise HelperError(404, "Not found")
        url, source = CORES_BASE + rel, "libretro"
    dest = os.path.join(COPIES, kind, rel)
    if not os.path.isfile(dest):
        with _copy_lock(dest):
            if not os.path.isfile(dest):
                try:
                    _fetch_to(url, dest, timeout=300)
                    if _sources is not None:
                        _sources.note(source, True)
                except urllib.error.HTTPError as e:
                    if e.code == 404:
                        raise HelperError(404, "Not found")
                    if _sources is not None:
                        _sources.note(source, False, f"answered {e.code}")
                    raise HelperError(502, "Couldn't get the game player.")
                except (urllib.error.URLError, OSError) as e:
                    if _sources is not None:
                        _sources.note(source, False, repr(e))
                    raise HelperError(502, "Couldn't get the game player.")
    return dest


KEPT_TYPES = {".js": "text/javascript", ".css": "text/css", ".json": "application/json", ".wasm": "application/wasm", ".html": "text/html", ".svg": "image/svg+xml", ".png": "image/png"}


# Top 10 anime (Ben 2026-12-07: "Anime has been showing Pokemon for a while", MyAnimeList first): Tower keeps
# MyAnimeList's live lists, in order, with each one's TMDB number so every TV, phone and browser can find the ones
# on Glowfin. Order: Top airing (MAL's ranking of what's airing now), then this season's most watched, then MAL's
# all-time top. AniList trending is the backup when MyAnimeList can't be reached.
ANIME_TOP_FILE = os.path.join(SAVES, ".benflix", "anime-top.json")
ANIME_TOP_KEEP_S = 24 * 3600  # Ben 2026-12-07: once a day is plenty for a Top 10
_anime_top = {"at": 0, "src": "", "items": []}
_anime_top_lock = threading.Lock()
_anime_top_wake = threading.Event()


def _jikan_list(path):
    try:
        got = (_jikan_body(path) or {}).get("data") or []
    except urllib.error.HTTPError as e:
        if e.code >= 500 and _sources is not None:
            _sources.note("mal", False, f"MyAnimeList answered {e.code}")
        raise
    return got


def _anime_top_from_mal():
    """[(mal id, which list)] in order, from MyAnimeList through Jikan; [] when Jikan can't answer"""
    out = []

    def add(rows, tag):
        for x in rows:
            m = x.get("mal_id") if isinstance(x, dict) else None
            if isinstance(m, int) and m > 0:
                out.append((m, tag))

    for page in (1, 2):
        add(_jikan_list(f"top/anime?filter=airing&sfw=true&limit=25&page={page}"), "airing")
        time.sleep(MAL_FILL_GAP_S)
    season = []
    for page in (1, 2):
        try:
            season += _jikan_list(f"seasons/now?sfw=true&limit=25&page={page}")
        except Exception as e:  # noqa: BLE001
            if not isinstance(e, AnimeSiteResting):
                _quiet.noted("helper:anime_top_season", e)
            break
        time.sleep(MAL_FILL_GAP_S)
    add(sorted(season, key=lambda x: -(x.get("members") or 0)), "season")
    for page in (1, 2, 3, 4):
        try:
            add(_jikan_list(f"top/anime?sfw=true&limit=25&page={page}"), "all")
        except Exception as e:  # noqa: BLE001
            if not isinstance(e, AnimeSiteResting):
                _quiet.noted("helper:anime_top_all", e)
            break
        time.sleep(MAL_FILL_GAP_S)
    return out


def _anime_top_from_anilist():
    """[(MAL id or None, AniList id, "anilist")] in AniList's trending order, the backup"""
    q = "query { Page(page: 1, perPage: 50) { media(type: ANIME, isAdult: false, sort: TRENDING_DESC) { id idMal } } }"
    req = urllib.request.Request(
        "https://graphql.anilist.co",
        data=json.dumps({"query": q}).encode(),
        headers={"Content-Type": "application/json", "Accept": "application/json", "User-Agent": "Glowfin-Tower/1.0"},
    )
    with urllib.request.urlopen(req, timeout=20) as r:
        media = ((((json.load(r) or {}).get("data") or {}).get("Page") or {}).get("media")) or []
    return [(m.get("idMal"), m.get("id"), "anilist") for m in media if isinstance(m, dict)]


def _anime_top_refresh():
    ids = _anime_ids_load()
    items, src = [], "mal"
    try:
        found = _anime_top_from_mal()
    except AnimeSiteResting:  # MyAnimeList can't answer now (out of reach or resting): AniList's Top 10 this time
        found = []
    except Exception as e:  # noqa: BLE001
        _quiet.noted("helper:anime_top_mal", e)
        found = []
    seen = set()
    for m, tag in found:
        t = ids["mal"].get(str(m))
        if t and t not in seen:
            seen.add(t)
            items.append({"mal": m, "tmdb": t, "from": tag})
    if not any(i["from"] == "airing" for i in items):
        try:
            # MyAnimeList's airing list didn't come: AniList's trending goes first, any MyAnimeList lists after it
            backup = []
            for m, a, tag in _anime_top_from_anilist():
                t = (m and ids["mal"].get(str(m))) or (a and ids["al"].get(str(a)))
                if t and t not in seen:
                    seen.add(t)
                    backup.append({"mal": m, "tmdb": t, "from": tag})
            items = backup + items
            src = "anilist"
        except Exception as e:  # noqa: BLE001
            _quiet.noted("helper:anime_top_anilist", e)
    if not items:
        return False
    with _anime_top_lock:
        _anime_top.update({"at": time.time(), "src": src, "items": items})
        try:
            os.makedirs(os.path.dirname(ANIME_TOP_FILE), exist_ok=True)
            with open(ANIME_TOP_FILE + ".tmp", "w") as f:
                json.dump(_anime_top, f)
            os.replace(ANIME_TOP_FILE + ".tmp", ANIME_TOP_FILE)
        except OSError as _qe:
            _quiet.noted("helper:anime_top_save", _qe)
    return True


def anime_top_loop():
    """Refreshes the Top 10 anime lists two minutes after start (unless saved ones are fresh), then every 6 hours"""
    try:
        with open(ANIME_TOP_FILE) as f:
            saved = json.load(f)
        if isinstance(saved, dict) and isinstance(saved.get("items"), list):
            with _anime_top_lock:
                _anime_top.update(saved)
    except (OSError, ValueError):
        pass
    time.sleep(120)
    while True:
        wait = ANIME_TOP_KEEP_S
        if time.time() - _anime_top.get("at", 0) >= ANIME_TOP_KEEP_S - 60:
            try:
                if not _anime_top_refresh():
                    wait = 1800  # nothing reachable: try again in half an hour
            except Exception as e:  # noqa: BLE001
                _quiet.noted("helper:anime_top", e)
                wait = 1800
        else:
            wait = max(60, ANIME_TOP_KEEP_S - (time.time() - _anime_top.get("at", 0)))
        _anime_top_wake.wait(wait)
        _anime_top_wake.clear()


def anime_top_get():
    """GET /api/anime/top -> {"at", "src": "mal"|"anilist", "items": [{"mal", "tmdb": "tv:123", "from"}]}, best first"""
    with _anime_top_lock:
        if not _anime_top.get("items"):
            _anime_top_wake.set()
        return {"at": _anime_top.get("at", 0), "src": _anime_top.get("src", ""), "items": list(_anime_top.get("items") or [])}


# Airing this season (Ben 2026-12-26, MyAnimeList first): every show MyAnimeList says is airing now, as TMDB numbers.
# The row used to show everything Jellyfin calls "Continuing", so also shows waiting years for a next season. AniList's
# list of what is releasing is the backup. Asked once a day; airing_for() adds the day of the next episode.
ANIME_AIRING_FILE = os.path.join(SAVES, ".benflix", "anime-airing.json")
ANIME_AIRING_PAGES = 12
ANIME_SEASON_PAGES = 6
ANIME_DONE_DAYS = 100  # a show that ended this lately stands under Finished this season
_anime_airing = {"at": 0, "src": "", "items": [], "done": []}
_anime_airing_lock = threading.Lock()


def _anime_season_before(day):
    """MyAnimeList's page of the season before this day's: "seasons/2026/fall" in winter 2027"""
    at = (day.month - 1) // 3
    return f"seasons/{day.year - (at == 0)}/{('winter', 'spring', 'summer', 'fall')[at - 1]}"


def _anime_done_at(x, now, this_season):
    """When a show on a season's list ended, in seconds, or None when it didn't end lately. This season's list may not
    have the day yet, and then it ended just now."""
    if x.get("status") != "Finished Airing" or x.get("type") not in ("TV", "ONA"):
        return None
    try:
        ended = datetime.fromisoformat((x.get("aired") or {}).get("to") or "").timestamp()
    except ValueError:
        return now if this_season else None
    return ended if ended > now - ANIME_DONE_DAYS * 86400 else None


def _anime_airing_from_mal():
    """The MyAnimeList numbers of everything airing now: its Top airing list to the end, then this season's list (a
    show that only just started has no score yet, so it isn't in the first). Beside it the ones that just ended, from
    this season's and last season's list, the last one first."""
    out, done, now = [], {}, time.time()
    before = _anime_season_before(datetime.now())
    for path, pages in (
        ("top/anime?filter=airing&sfw=true&limit=25", ANIME_AIRING_PAGES),
        ("seasons/now?sfw=true&limit=25", ANIME_SEASON_PAGES),
        (before + "?sfw=true&limit=25", ANIME_SEASON_PAGES),
    ):
        for page in range(1, pages + 1):
            body = _jikan_body(f"{path}&page={page}", timeout=25) or {}
            rows = [x for x in body.get("data") or [] if isinstance(x, dict) and isinstance(x.get("mal_id"), int)]
            out += [x["mal_id"] for x in rows if x.get("status") in (None, "", "Currently Airing")]
            for x in rows:
                ended = _anime_done_at(x, now, this_season=not path.startswith(before))
                if ended is not None:
                    done.setdefault(x["mal_id"], ended)
            time.sleep(MAL_FILL_GAP_S)
            if not rows or not (body.get("pagination") or {}).get("has_next_page"):
                break
    return out, sorted(done, key=lambda m: -done[m])


def _anime_airing_from_anilist():
    """[(MAL id or None, AniList id)] of what AniList says is releasing, the backup"""
    out = []
    for page in (1, 2, 3, 4):
        q = ("query { Page(page: %d, perPage: 50) { media(type: ANIME, isAdult: false, status: RELEASING, sort: POPULARITY_DESC) { id idMal } } }" % page)
        req = urllib.request.Request(
            "https://graphql.anilist.co",
            data=json.dumps({"query": q}).encode(),
            headers={"Content-Type": "application/json", "Accept": "application/json", "User-Agent": "Glowfin-Tower/1.0"},
        )
        with urllib.request.urlopen(req, timeout=20) as r:
            media = ((((json.load(r) or {}).get("data") or {}).get("Page") or {}).get("media")) or []
        out += [(m.get("idMal"), m.get("id")) for m in media if isinstance(m, dict)]
        time.sleep(_ANIME_AL_GAP_S)
        if len(media) < 50:
            break
    return out


def _anime_airing_refresh():
    ids, src, keys, ended = _anime_ids_load(), "mal", [], None
    try:
        airing, over = _anime_airing_from_mal()
        keys, ended = ([ids["mal"].get(str(m)) for m in found] for found in (airing, over))
    except AnimeSiteResting:
        pass
    except Exception as e:  # noqa: BLE001
        _quiet.noted("helper:anime_airing_mal", e)
    if not any(keys):
        try:
            src = "anilist"
            keys = [(m and ids["mal"].get(str(m))) or ids["al"].get(str(a)) for m, a in _anime_airing_from_anilist()]
        except Exception as e:  # noqa: BLE001
            _quiet.noted("helper:anime_airing_anilist", e)
    items = list(dict.fromkeys(k for k in keys if k and k.startswith("tv:")))
    if not items:
        return False
    with _anime_airing_lock:
        _anime_airing.update({"at": time.time(), "src": src, "items": items})
        if ended is not None:  # (AniList is only asked what airs: what ended stays as MyAnimeList last said)
            _anime_airing["done"] = list(dict.fromkeys(k for k in ended if k and k.startswith("tv:")))
        try:
            os.makedirs(os.path.dirname(ANIME_AIRING_FILE), exist_ok=True)
            with open(ANIME_AIRING_FILE + ".tmp", "w") as f:
                json.dump(_anime_airing, f)
            os.replace(ANIME_AIRING_FILE + ".tmp", ANIME_AIRING_FILE)
        except OSError as _qe:
            _quiet.noted("helper:anime_airing_save", _qe)
    return True


def anime_airing_loop():
    """Asks what is airing three minutes after start (unless the saved list is fresh), then once a day"""
    try:
        with open(ANIME_AIRING_FILE) as f:
            saved = json.load(f)
        if isinstance(saved, dict) and isinstance(saved.get("items"), list):
            if not isinstance(saved.get("done"), list):
                saved.update({"at": 0, "done": []})  # kept before Tower knew what ended: ask again now
            with _anime_airing_lock:
                _anime_airing.update(saved)
    except (OSError, ValueError):
        pass
    time.sleep(180)
    while True:
        wait = max(60, ANIME_TOP_KEEP_S - (time.time() - _anime_airing.get("at", 0)))
        if wait <= 60:
            wait = ANIME_TOP_KEEP_S
            try:
                if not _anime_airing_refresh():
                    wait = 1800  # nothing reachable: try again in half an hour
            except Exception as e:  # noqa: BLE001
                _quiet.noted("helper:anime_airing", e)
                wait = 1800
        time.sleep(wait)


def anime_mal_fill_loop():
    """Fills MyAnimeList scores a minute after start, when a device asks, and every 6 hours"""
    time.sleep(60)
    while True:
        try:
            _anime_mal_fill_once()
        except Exception as e:  # noqa: BLE001
            _quiet.noted("helper:anime_mal_fill", e)
        _mal_fill_wake.wait(6 * 3600)
        _mal_fill_wake.clear()
        time.sleep(5)  # let a burst of device posts land first


# Requests > Anime rows kept on Tower (Ben 2026-12-07: "Requests for anime takes a long time to load rows", and
# MyAnimeList first). Every TV, phone and browser used to build each row itself, one AniList or Jikan question at a
# time through one shared queue, so rows further down waited minutes and sometimes gave up. Tower now builds every
# row once, keeps it on disk, serves it at once and refreshes it in the background. MyAnimeList (Jikan) makes every
# list it can (this, last and next season, Top airing, movies, finished shows); AniList only fills in the extras
# MyAnimeList doesn't have (wide banner art, next episode number, "is this a later season") and makes the lists only it
# can (Trending on AniList, Hidden gems, the This week calendar). Cards use the app's AnimeCard field names.
ANIME_LISTS_FILE = os.path.join(SAVES, ".benflix", "anime-request-lists.json")
ANIME_LISTS_KEEP_S = 6 * 3600
ANIME_WEEK_KEEP_S = 3 * 3600
ANIME_SHOW_TYPES = ("TV", "ONA")
_anime_lists = {}
_anime_lists_lock = threading.Lock()
_anime_lists_wake = threading.Event()
_ANIME_AL_GAP_S = 4.0
_anime_al_last = [0.0]

_JIKAN_STATUS = {"Currently Airing": "RELEASING", "Finished Airing": "FINISHED", "Not yet aired": "NOT_YET_RELEASED"}
_SEASON_TAIL = re.compile(
    r"(\b(season|part|cour)\s*(\d+|[ivx]+)\b|\b\d+(st|nd|rd|th)\s+season\b|\b(second|third|fourth|fifth|final)\s+season\b)",
    re.I,
)


def anime_quarter(t=None):
    """("FALL", 2026) for the season airing now, MyAnimeList's way: Winter Jan-Mar, Spring Apr-Jun, Summer Jul-Sep,
    Fall Oct-Dec"""
    lt = time.localtime(t if t is not None else time.time())
    return ("WINTER", "SPRING", "SUMMER", "FALL")[(lt.tm_mon - 1) // 3], lt.tm_year


def _anime_quarter_step(q, n):
    order = ["WINTER", "SPRING", "SUMMER", "FALL"]
    i = order.index(q[0]) + n
    return order[i % 4], q[1] + i // 4


def _anime_label(q):
    return q[0].capitalize() + " " + str(q[1])


def _jikan_pages(path, pages):
    out = []
    for page in range(1, pages + 1):
        sep = "&" if "?" in path else "?"
        for attempt in range(2):
            try:
                body = _jikan_body(path + sep + f"sfw=true&limit=25&page={page}", timeout=25)
                break
            except urllib.error.HTTPError as e:
                if e.code in (500, 502, 503, 504) and attempt < 1:  # MyAnimeList was slow: once more
                    time.sleep(5)
                    continue
                raise
        out += [x for x in (body.get("data") or []) if isinstance(x, dict)]
        if not (body.get("pagination") or {}).get("has_next_page"):
            break
    return out


def _anime_al(query, variables):
    """One AniList question, at most one every four seconds (the home's devices share AniList's limit with Tower);
    when AniList says slow down, Tower stops asking it until the wait is over"""
    _anime_site_check("anilist")
    wait = _anime_al_last[0] + _ANIME_AL_GAP_S - time.time()
    if wait > 0:
        time.sleep(wait)
    req = urllib.request.Request(
        "https://graphql.anilist.co",
        data=json.dumps({"query": query, "variables": variables}).encode(),
        headers={"Content-Type": "application/json", "Accept": "application/json", "User-Agent": "Glowfin-Tower/1.0"},
    )
    _anime_al_last[0] = time.time()
    try:
        with urllib.request.urlopen(req, timeout=25) as r:
            return (json.load(r) or {}).get("data") or {}
    except urllib.error.HTTPError as e:
        if e.code == 429:
            _anime_site_rest("anilist", e, 70)
        raise


_AL_CARD = (
    "id idMal format status episodes popularity averageScore meanScore isAdult genres seasonYear "
    "title { english romaji native } synonyms startDate { year month day } coverImage { large medium } "
    "bannerImage description(asHtml: false) nextAiringEpisode { episode } relations { edges { relationType node { id format } } }"
)
_AL_SHOWS = ["TV", "TV_SHORT", "ONA"]


def _al_story(text):
    s = re.sub(r"\s+", " ", re.sub(r"<[^>]+>", " ", text or "")).strip()
    return s or None


def _day_text(year, month=None, day=None):
    """A start date as "2027-01-06", "2027-01" when only the month is known, "2027", or "" for no date yet"""
    if not isinstance(year, int) or year <= 0:
        return ""
    if not isinstance(month, int) or not 1 <= month <= 12:
        return str(year)
    return f"{year}-{month:02d}" + (f"-{day:02d}" if isinstance(day, int) and 1 <= day <= 31 else "")


def _al_later(m):
    if m.get("format") not in _AL_SHOWS:
        return False
    for e in ((m.get("relations") or {}).get("edges") or []):
        if e.get("relationType") == "PREQUEL" and ((e.get("node") or {}).get("format") in _AL_SHOWS):
            return True
    return False


def _al_card(m):
    if not isinstance(m, dict) or m.get("isAdult") or "Hentai" in (m.get("genres") or []) or not m.get("id"):
        return None
    t = m.get("title") or {}
    titles = []
    for n in [t.get("english"), t.get("romaji"), t.get("native")] + list(m.get("synonyms") or []):
        if isinstance(n, str) and n.strip() and n not in titles:
            titles.append(n)
    cover = m.get("coverImage") or {}
    return {
        "id": m["id"], "idMal": m.get("idMal"), "titles": titles, "format": m.get("format"),
        "year": (m.get("startDate") or {}).get("year") or m.get("seasonYear"),
        "score": m.get("averageScore") or m.get("meanScore"), "popularity": m.get("popularity"),
        "episodes": m.get("episodes"), "nextEpisode": (m.get("nextAiringEpisode") or {}).get("episode"),
        "status": m.get("status"), "cover": cover.get("large") or cover.get("medium"), "genres": m.get("genres") or [],
        "later": _al_later(m), "banner": m.get("bannerImage"), "story": _al_story(m.get("description")),
        "outOn": _day_text(*((m.get("startDate") or {}).get(k) for k in ("year", "month", "day"))),
    }


def _mal_card(x):
    mal = x.get("mal_id")
    if not isinstance(mal, int) or mal <= 0:
        return None
    titles = []
    for n in [x.get("title_english"), x.get("title"), x.get("title_japanese")] + list(x.get("title_synonyms") or []):
        if isinstance(n, str) and n.strip() and n not in titles:
            titles.append(n)
    genres = [g.get("name") for g in (x.get("genres") or []) + (x.get("explicit_genres") or []) if isinstance(g, dict)]
    if "Hentai" in genres or "Erotica" in genres:
        return None
    jpg = (x.get("images") or {}).get("jpg") or {}
    s = x.get("score")
    s = float(s) if isinstance(s, (int, float)) and not isinstance(s, bool) and s > 0 else None
    year = x.get("year") or ((((x.get("aired") or {}).get("prop") or {}).get("from") or {}).get("year"))
    story = re.sub(r"\s*\[Written by MAL Rewrite\]\s*$", "", (x.get("synopsis") or "").strip()) or None
    kind = x.get("type") or ""
    start = ((x.get("aired") or {}).get("prop") or {}).get("from") or {}
    return {
        "id": -mal, "idMal": mal, "titles": titles, "format": "MOVIE" if kind == "Movie" else ("ONA" if kind == "ONA" else "TV"),
        "year": year, "score": int(round(s * 10)) if s else None, "malScore": s, "popularity": x.get("members"),
        "episodes": x.get("episodes"), "nextEpisode": None, "status": _JIKAN_STATUS.get(x.get("status")),
        "cover": jpg.get("large_image_url") or jpg.get("image_url"), "genres": [g for g in genres if g],
        "later": bool(_SEASON_TAIL.search(" ".join(titles[:2]))), "banner": None, "story": story, "_type": kind,
        "age": _mal_age(x.get("rating")), "outOn": _day_text(start.get("year"), start.get("month"), start.get("day")),
    }


def _mal_with_anilist(cards):
    """Adds AniList's number, banner, next episode and "later season" to MyAnimeList cards (50 at a time); the cards
    stay as they are when AniList doesn't answer"""
    ids = [c["idMal"] for c in cards if c.get("idMal")]
    found = {}
    for i in range(0, len(ids), 50):
        try:
            page = (_anime_al(
                "query ($ids: [Int]) { Page(page: 1, perPage: 50) { media(type: ANIME, idMal_in: $ids) { "
                "id idMal format isAdult bannerImage nextAiringEpisode { episode } relations { edges { relationType node { id format } } } } } }",
                {"ids": ids[i:i + 50]},
            ).get("Page") or {})
        except AnimeSiteResting:
            break  # AniList asked to slow down: the cards go without its extras this time
        except Exception as e:  # noqa: BLE001
            _quiet.noted("helper:anime_lists_al_extras", e)
            break
        for m in page.get("media") or []:
            if isinstance(m, dict) and m.get("idMal"):
                found[m["idMal"]] = m
    out = []
    for c in cards:
        m = found.get(c["idMal"])
        if m:
            if m.get("isAdult"):
                continue
            c["id"] = m.get("id") or c["id"]
            c["banner"] = m.get("bannerImage")
            c["nextEpisode"] = (m.get("nextAiringEpisode") or {}).get("episode")
            c["later"] = _al_later(m)
        out.append(c)
    return out


def _mal_list(path, pages, types, keep_later=False, by_members=False):
    rows = _jikan_pages(path, pages)
    cards, seen = [], set()
    for x in rows:
        c = _mal_card(x)
        if not c or c["idMal"] in seen or c.pop("_type") not in types:
            continue
        seen.add(c["idMal"])
        cards.append(c)
    if by_members:
        cards.sort(key=lambda c: -(c.get("popularity") or 0))
    cards = _mal_with_anilist(cards)
    return cards if keep_later else [c for c in cards if not c.get("later")]


def _al_list(pages=2, **v):
    q = (
        "query ($page: Int, $sort: [MediaSort], $season: MediaSeason, $seasonYear: Int, $status: MediaStatus, "
        "$formats: [MediaFormat], $genres: [String], $tags: [String], $noGenres: [String], $noTags: [String], "
        "$scoreOver: Int, $popUnder: Int, $popOver: Int) { "
        "Page(page: $page, perPage: 50) { pageInfo { hasNextPage } media(type: ANIME, isAdult: false, sort: $sort, "
        "season: $season, seasonYear: $seasonYear, status: $status, format_in: $formats, genre_in: $genres, "
        "genre_not_in: $noGenres, tag_in: $tags, tag_not_in: $noTags, minimumTagRank: 50, "
        "averageScore_greater: $scoreOver, popularity_lesser: $popUnder, popularity_greater: $popOver) { " + _AL_CARD + " } } }"
    )
    keep_later = v.pop("keep_later", False)
    no_genres = sorted(set(v.pop("noGenres", [])) | {"Hentai", "Ecchi"})
    out, seen = [], set()
    for page in range(1, pages + 1):
        p = _anime_al(q, dict(v, page=page, noGenres=no_genres)).get("Page") or {}
        for m in p.get("media") or []:
            c = _al_card(m)
            if c and c["id"] not in seen and (keep_later or not c["later"]):
                seen.add(c["id"])
                out.append(c)
        if not (p.get("pageInfo") or {}).get("hasNextPage"):
            break
    return out


def _al_week():
    now = int(time.time())
    out = []
    q = (
        "query ($page: Int, $from: Int, $to: Int) { Page(page: $page, perPage: 50) { pageInfo { hasNextPage } "
        "airingSchedules(airingAt_greater: $from, airingAt_lesser: $to, sort: TIME) { episode airingAt media { " + _AL_CARD + " } } } }"
    )
    for page in range(1, 9):
        p = _anime_al(q, {"page": page, "from": now - 12 * 3600, "to": now + 7 * 86400}).get("Page") or {}
        for s in p.get("airingSchedules") or []:
            c = _al_card((s or {}).get("media"))
            if c and s.get("episode") and s.get("airingAt"):
                out.append({"card": c, "episode": s["episode"], "airingAt": s["airingAt"]})
        if not (p.get("pageInfo") or {}).get("hasNextPage"):
            break
    return out


# The Moods row (same as the app's ANIME_FEELS and the browser's FEELS)
ANIME_FEELS = {
    "Action": {"genres": ["Action"]},
    "Isekai": {"tags": ["Isekai"]},
    "Cosy": {"genres": ["Slice of Life"], "tags": ["Iyashikei"], "noGenres": ["Horror"], "noTags": ["Gore"]},
    "Romance": {"genres": ["Romance"]},
    "Sports": {"genres": ["Sports"]},
    "Mecha": {"genres": ["Mecha"]},
    "Mystery": {"genres": ["Mystery"]},
    "Horror": {"genres": ["Horror"]},
    "Comedy": {"genres": ["Comedy"]},
    "Fantasy": {"genres": ["Fantasy"]},
}
_anime_list_errors = {}
_anime_lists_woke = [0.0]


# Backups (Ben 2026-12-07 "Are there other ways to pull top anime shows without those services too as a fallback?"):
# Kitsu (free, no key) after MyAnimeList and AniList, then TMDB through Glowfin's own Seerr. Cards only keep what has a
# MyAnimeList number (Kitsu's own link, or the anime id table for TMDB), so every device can find them on Glowfin.
KITSU_URLS = ("https://kitsu.app/api/edge", "https://kitsu.io/api/edge")
_KITSU_GAP_S = 1.0
_kitsu_last = [0.0]
_KITSU_TYPES = {"TV": "TV", "ONA": "ONA", "movie": "MOVIE"}
_KITSU_STATUS = {"current": "RELEASING", "finished": "FINISHED", "upcoming": "NOT_YET_RELEASED", "unreleased": "NOT_YET_RELEASED"}


def _kitsu(path):
    """One Kitsu answer (JSON:API), trying its new address first"""
    _anime_site_check("kitsu")
    last = None
    for base in KITSU_URLS:
        wait = _kitsu_last[0] + _KITSU_GAP_S - time.time()
        if wait > 0:
            time.sleep(wait)
        _kitsu_last[0] = time.time()
        req = urllib.request.Request(
            base + path, headers={"Accept": "application/vnd.api+json", "User-Agent": "Glowfin-Tower/1.0"})
        try:
            with urllib.request.urlopen(req, timeout=25) as r:
                got = json.load(r) or {}
            if _sources is not None:
                _sources.note("kitsu", True)
            return got
        except urllib.error.HTTPError as e:
            if e.code == 429:
                _anime_site_rest("kitsu", e)
                raise
            last = e
        except (urllib.error.URLError, OSError, ValueError) as e:
            last = e
    if _sources is not None:
        _sources.note("kitsu", False, repr(last))
    raise last or OSError("Kitsu didn't answer")


def _kitsu_cards(body, types):
    """AnimeCards from a Kitsu answer that included its "mappings" (MyAnimeList numbers)"""
    mal_of = {}
    for x in body.get("included") or []:
        a = (x or {}).get("attributes") or {}
        if x.get("type") == "mappings" and a.get("externalSite") == "myanimelist/anime" and str(a.get("externalId", "")).isdigit():
            mal_of[x.get("id")] = int(a["externalId"])
    out, seen = [], set()
    for x in body.get("data") or []:
        a = (x or {}).get("attributes") or {}
        kind = _KITSU_TYPES.get(a.get("subtype") or a.get("showType") or "")
        if not kind or kind not in types or a.get("nsfw") or a.get("ageRating") == "R18":
            continue
        maps = (((x.get("relationships") or {}).get("mappings") or {}).get("data")) or []
        mal = next((mal_of[m.get("id")] for m in maps if m.get("id") in mal_of), None)
        if not mal or mal in seen:
            continue
        seen.add(mal)
        t = a.get("titles") or {}
        titles = []
        for n in [t.get("en"), t.get("en_us"), a.get("canonicalTitle"), t.get("en_jp"), t.get("ja_jp")] + list(a.get("abbreviatedTitles") or []):
            if isinstance(n, str) and n.strip() and n not in titles:
                titles.append(n)
        try:
            score = int(round(float(a.get("averageRating"))))
        except (TypeError, ValueError):
            score = None
        poster = a.get("posterImage") or {}
        start = str(a.get("startDate") or "")
        out.append({
            "id": -mal, "idMal": mal, "titles": titles, "format": kind,
            "year": int(start[:4]) if start[:4].isdigit() else None, "score": score, "malScore": None,
            "popularity": a.get("userCount"), "episodes": a.get("episodeCount"), "nextEpisode": None,
            "status": _KITSU_STATUS.get(a.get("status")), "cover": poster.get("large") or poster.get("original") or poster.get("medium"),
            "genres": [], "later": bool(_SEASON_TAIL.search(" ".join(titles[:2]))), "banner": None,
            "story": (a.get("synopsis") or "").strip() or None,
            "age": {"G": "G", "PG": "PG", "R": "R 17+"}.get(a.get("ageRating") or ""), "outOn": start[:10],
        })
    return out


def _kitsu_list(query, pages, types, keep_later=False):
    """A Kitsu anime list, like "filter[status]=current&sort=-userCount", 20 a page"""
    cards = []
    for page in range(pages):
        body = _kitsu(f"/anime?{query}&include=mappings&fields[mappings]=externalSite,externalId"
                      f"&page[limit]=20&page[offset]={page * 20}")
        cards += _kitsu_cards(body, types)
        if not (body.get("links") or {}).get("next"):
            break
    cards = _mal_with_anilist(list({c["idMal"]: c for c in cards}.values()))
    return cards if keep_later else [c for c in cards if not c.get("later")]


def _kitsu_trending():
    """Kitsu's trending anime (its own short list, best first), topped up with what's most watched airing now"""
    body = _kitsu("/trending/anime?limit=20&include=mappings&fields[mappings]=externalSite,externalId")
    cards = _kitsu_cards(body, ("TV", "ONA", "MOVIE"))
    if len(cards) < 10:
        cards += _kitsu_cards(_kitsu("/anime?filter[status]=current&sort=-userCount&include=mappings"
                                     "&fields[mappings]=externalSite,externalId&page[limit]=20"), ("TV", "ONA", "MOVIE"))
    return _mal_with_anilist(list({c["idMal"]: c for c in cards}.values()))


def _tmdb_anime(kind, pages, upcoming=False):
    """TMDB's most popular anime (its "anime" keyword) through Glowfin's own Seerr, the last backup; only titles the
    anime id table knows a MyAnimeList number for"""
    token = _admin_token()
    link = _seerr_link(token) if token else None
    if not link:
        raise OSError("Seerr isn't reachable for the TMDB backup")
    tmdb_to_mal = {v: int(k) for k, v in _anime_ids_load()["mal"].items() if str(k).isdigit()}
    out, seen = [], set()
    today = time.strftime("%Y-%m-%d")
    later = f"&{'primaryReleaseDateGte' if kind == 'movie' else 'firstAirDateGte'}={today}" if upcoming else ""
    for page in range(1, pages + 1):
        got = _seerr(link, "GET", f"/discover/{'movies' if kind == 'movie' else 'tv'}?page={page}&keywords=210024&sortBy=popularity.desc{later}") or {}
        for x in got.get("results") or []:
            mal = tmdb_to_mal.get(f"{kind}:{x.get('id')}")
            if not mal or mal in seen or x.get("adult"):
                continue
            seen.add(mal)
            titles = [n for n in dict.fromkeys([x.get("title") or x.get("name"), x.get("originalTitle") or x.get("originalName")]) if n]
            date = str(x.get("releaseDate") or x.get("firstAirDate") or "")
            if upcoming and date[:10] <= today:
                continue
            out.append({
                "id": -mal, "idMal": mal, "titles": titles, "format": "MOVIE" if kind == "movie" else "TV",
                "year": int(date[:4]) if date[:4].isdigit() else None,
                "score": int(round(float(x.get("voteAverage") or 0) * 10)) or None, "malScore": None,
                "popularity": None, "episodes": None, "nextEpisode": None, "status": "NOT_YET_RELEASED" if upcoming else None,
                "cover": ("https://image.tmdb.org/t/p/w500" + x["posterPath"]) if x.get("posterPath") else None,
                "genres": [], "later": False,
                "banner": ("https://image.tmdb.org/t/p/w1280" + x["backdropPath"]) if x.get("backdropPath") else None,
                "story": x.get("overview") or None, "outOn": date[:10],
            })
    return out


# Top 10 out now / Top 10 not out yet (Ben 2026-12-23): "If it is in Cinemas I think we count that as not out yet. I only
# want to go by official digital and physical copy releases". MyAnimeList only has a movie's cinema day, so TMDB's
# release list (through Glowfin's own Seerr) says when an anime movie is out to own: type 4 = digital, 5 = disc.
# The same rule is in the app (HomeRelease.kt) and the browser (B.homeOut).
HOME_RELEASE_TYPES = (4, 5)
# A movie with no digital or disc date that was in cinemas longer ago than this is just missing from the list, so it
# goes in neither Top 10
UNLISTED_AFTER_DAYS = 365


def _movie_home_day(details):
    """The first official US digital or disc day in Seerr's /movie/{id} answer ("2027-01-06"), or "" when none is listed"""
    days = []
    for country in ((details.get("releases") or {}).get("results") or []):
        if (country or {}).get("iso_3166_1") != "US":
            continue  # (Ben 2026-12-26: another country's disc doesn't make it ready here)
        for d in country.get("release_dates") or []:
            day = str(d.get("release_date") or "")[:10]
            if d.get("type") in HOME_RELEASE_TYPES and re.fullmatch(r"\d{4}-\d\d-\d\d", day):
                days.append(day)
    return min(days, default="")


def _movie_out_state(card, home, today):
    """"out", "later" or "" (can't say) for an anime movie, by its digital or disc day"""
    if home:
        return "out" if home <= today else "later"
    cinema = card.get("outOn") or ""
    oldest = time.strftime("%Y-%m-%d", time.localtime(time.time() - UNLISTED_AFTER_DAYS * 86400))
    return "" if cinema and cinema < oldest else "later"


def _anime_by_home_release(cards):
    """(cards out now, movies not out yet): shows stay as they are; movies go by their digital or disc day. A movie that
    can't be looked up goes in neither list"""
    movies = [c for c in cards if c.get("format") == "MOVIE"]
    if not movies:
        return list(cards), []
    token = _admin_token()
    link = _seerr_link(token) if token else None
    ids = _anime_ids_load() if link else {"mal": {}, "al": {}}
    today = time.strftime("%Y-%m-%d")
    out, later = [], []
    for c in cards:
        if c.get("format") != "MOVIE":
            out.append(c)
            continue
        key = str(ids["mal"].get(str(c.get("idMal"))) or ids["al"].get(str(c.get("id"))) or "")
        if not key.startswith("movie:"):
            continue
        try:
            home = _movie_home_day(_seerr(link, "GET", "/movie/" + key[6:]) or {})
        except (OSError, ValueError) as e:
            _quiet.noted("helper:anime_movie_home", e)
            continue
        state = _movie_out_state(c, home, today)
        if state == "out":
            out.append(dict(c, outOn=home))
        elif state == "later":
            # Without a digital or disc day the date on the cover is its cinema day, and says so
            later.append(dict(c, outOn=home) if home else dict(c, cinema=True))
    return out, later


def _anime_top_now(make):
    """Top 10 out now: what's airing, best first, without movies that are only in cinemas"""
    return _anime_by_home_release(make())[0]


def _anime_top_later(make):
    """Top 10 not out yet: the most wanted anime that hasn't started, plus this past year's movies that are still
    waiting for their digital or disc release, most members first"""
    cards = make()
    movies = []
    today = time.strftime("%Y-%m-%d")
    since = time.strftime("%Y-%m-%d", time.localtime(time.time() - UNLISTED_AFTER_DAYS * 86400))
    for ask in (
        lambda: _mal_list(f"anime?type=movie&start_date={since}&order_by=members&sort=desc", 1, ("Movie",), keep_later=True),
        lambda: _al_list(1, sort=["POPULARITY_DESC"], seasonYear=int(today[:4]), formats=["MOVIE"], keep_later=True),
    ):
        try:
            movies = ask()
            break
        except Exception as e:  # noqa: BLE001
            _quiet.noted("helper:anime_cinema_movies", e)
    have = {c.get("idMal") for c in cards}
    # Only movies whose cinema day has come: the ones still to come are in the first list already
    movies = [c for c in movies if c.get("idMal") not in have and "" < (c.get("outOn") or "") <= today]
    shows, waiting = _anime_by_home_release([c for c in cards if c.get("format") != "MOVIE"] + movies)
    shows = [c for c in shows if c.get("format") != "MOVIE"]
    # A movie that isn't even in cinemas yet can't be out at home: no need to look each one up
    coming = [dict(c, cinema=True) for c in cards if c.get("format") == "MOVIE"]
    return sorted(shows + coming + waiting, key=lambda c: -(c.get("popularity") or 0))


def _anime_list_recipes():
    """name -> (label, [(source, maker)]) in the order to try; the first that gives anything wins"""
    now = anime_quarter()
    last, nxt = _anime_quarter_step(now, -1), _anime_quarter_step(now, 1)

    def season_mal(q, keep_later, types=ANIME_SHOW_TYPES):
        return lambda: _mal_list(f"seasons/{q[1]}/{q[0].lower()}", 3, types, keep_later=keep_later, by_members=True)

    def season_al(q, keep_later, formats=_AL_SHOWS):
        return lambda: _al_list(2, sort=["POPULARITY_DESC"], season=q[0], seasonYear=q[1], formats=formats, keep_later=keep_later)

    def season_kitsu(q, keep_later, types=("TV", "ONA")):
        return lambda: _kitsu_list(f"filter[season]={q[0].lower()}&filter[seasonYear]={q[1]}&sort=-userCount", 3, types, keep_later)

    return {
        "season-now": (_anime_label(now), [
            ("mal", season_mal(now, True)), ("anilist", season_al(now, True)), ("kitsu", season_kitsu(now, True)),
        ]),
        "season-last": (_anime_label(last), [
            ("mal", season_mal(last, False)), ("anilist", season_al(last, False)), ("kitsu", season_kitsu(last, False)),
        ]),
        "season-next": (_anime_label(nxt), [
            ("mal", season_mal(nxt, False, ANIME_SHOW_TYPES + ("Movie",))),
            ("anilist", season_al(nxt, False, _AL_SHOWS + ["MOVIE"])),
            ("kitsu", season_kitsu(nxt, False, ("TV", "ONA", "MOVIE"))),
        ]),
        "top": ("", [
            # Two pages (Ben 2026-12-23): what's on Glowfin is left out, and the row still has ten
            ("mal", lambda: _anime_top_now(lambda: _mal_list("top/anime?filter=airing", 2, ANIME_SHOW_TYPES + ("Movie",), keep_later=True))),
            ("anilist", lambda: _anime_top_now(lambda: _al_list(1, sort=["TRENDING_DESC"], status="RELEASING", formats=_AL_SHOWS, keep_later=True))),
            ("kitsu", lambda: _anime_top_now(_kitsu_trending)),
            ("tmdb", lambda: _tmdb_anime("tv", 1)),
        ]),
        # Ben 2026-12-23: "a top 10 showing the trending not released yet": MyAnimeList's most wanted upcoming anime
        "upcoming": ("", [
            ("mal", lambda: _anime_top_later(lambda: _mal_list("top/anime?filter=upcoming", 2, ANIME_SHOW_TYPES + ("Movie",), keep_later=True))),
            ("anilist", lambda: _anime_top_later(lambda: _al_list(
                1, sort=["POPULARITY_DESC"], status="NOT_YET_RELEASED", formats=_AL_SHOWS + ["MOVIE"], keep_later=True))),
            ("kitsu", lambda: _anime_top_later(lambda: _kitsu_list("filter[status]=upcoming&sort=-userCount", 2, ("TV", "ONA", "MOVIE"), True))),
            ("tmdb", lambda: _tmdb_anime("tv", 2, upcoming=True)),
        ]),
        "movies": ("", [
            ("mal", lambda: _mal_list("top/anime?type=movie&filter=bypopularity", 2, ("Movie",), keep_later=True)),
            ("anilist", lambda: _al_list(2, sort=["POPULARITY_DESC"], formats=["MOVIE"])),
            ("kitsu", lambda: _kitsu_list("filter[subtype]=movie&sort=-userCount", 2, ("MOVIE",), True)),
            ("tmdb", lambda: _tmdb_anime("movie", 2)),
        ]),
        "finished": ("", [
            ("mal", lambda: _mal_list("anime?status=complete&type=tv&order_by=members&sort=desc", 6, ANIME_SHOW_TYPES)),
            ("anilist", lambda: _al_list(4, sort=["POPULARITY_DESC"], status="FINISHED", formats=_AL_SHOWS)),
            ("kitsu", lambda: _kitsu_list("filter[status]=finished&filter[subtype]=TV&sort=-userCount", 5, ("TV",))),
        ]),
        # Ben 2026-12-07: "also give a top 10 to Kitsu as well": Kitsu's own trending, next to AniList's and MyAnimeList's
        "trending-kitsu": ("", [("kitsu", _kitsu_trending)]),
        # Ben 2026-12-07: "we should have that [Trending on AniList] and one for MAL": MyAnimeList's Top airing, deeper
        # than the Top 10 (the rows leave out what the Top 10 shows)
        "trending-mal": ("", [
            ("mal", lambda: _mal_list("top/anime?filter=airing", 2, ANIME_SHOW_TYPES + ("Movie",), keep_later=True)),
        ]),
        # Only AniList can make these: what's trending this week, and great scores few people know
        "trending-anilist": ("", [("anilist", lambda: _al_list(2, sort=["TRENDING_DESC"], formats=_AL_SHOWS))]),
        "gems": ("", [("anilist", lambda: _al_list(
            2, sort=["SCORE_DESC"], formats=_AL_SHOWS + ["MOVIE"], scoreOver=79, popUnder=50000, popOver=2000))]),
        "week": ("", [("anilist", _al_week)]),
        **{
            "feel-" + name: ("", [("anilist", (lambda f=f: _al_list(
                2, sort=["POPULARITY_DESC"], formats=_AL_SHOWS + ["MOVIE"], **f)))])
            for name, f in ANIME_FEELS.items()
        },
    }


def _anime_lists_save():
    try:
        os.makedirs(os.path.dirname(ANIME_LISTS_FILE), exist_ok=True)
        with open(ANIME_LISTS_FILE + ".tmp", "w") as f:
            json.dump(_anime_lists, f)
        os.replace(ANIME_LISTS_FILE + ".tmp", ANIME_LISTS_FILE)
    except OSError as _qe:
        _quiet.noted("helper:anime_lists_save", _qe)


# How long each row is kept before Tower rebuilds it (Ben 2026-12-07: "only update the top 10 like maybe once a day
# or week and it would be fine"): Top 10s, trending and seasons once a day, the calendar twice a day, the rest weekly
_ANIME_DAILY = ("season-now", "season-last", "season-next", "top", "upcoming", "trending-mal", "trending-anilist", "trending-kitsu")


def _anime_list_keep(name):
    if name == "week":
        return 12 * 3600
    return 24 * 3600 if name in _ANIME_DAILY else 7 * 24 * 3600


def _anime_lists_refresh(force=False):
    """Rebuilds every list that's old (or made for a season that's over); True when all are fresh"""
    all_ok = True
    for name, (label, tries) in _anime_list_recipes().items():
        with _anime_lists_lock:
            have = _anime_lists.get(name) or {}
        fresh = time.time() - have.get("at", 0) < _anime_list_keep(name) - 60 and have.get("label", "") == label
        if fresh and have.get("items") and not force:
            continue
        got = None
        problems = []
        for src, make in tries:
            try:
                items = make()
            except AnimeSiteResting:
                problems.append(f"{src}: resting")
                continue
            except Exception as e:  # noqa: BLE001
                problems.append(f"{src}: {e}"[:200])
                _quiet.noted(f"helper:anime_lists_{name}_{src}", e)
                continue
            if items:
                got = {"at": time.time(), "src": src, "label": label, "items": items}
                break
            problems.append(f"{src}: empty")
        if got is None:
            _anime_list_errors[name] = "; ".join(problems)
            all_ok = False
            continue
        _anime_list_errors.pop(name, None)
        with _anime_lists_lock:
            _anime_lists[name] = got
            _anime_lists_save()
    return all_ok


def anime_lists_loop():
    """Builds the Requests > Anime rows 30 seconds after start (keeping saved ones that are fresh), then checks every
    10 minutes and rebuilds the ones that are old"""
    try:
        with open(ANIME_LISTS_FILE) as f:
            saved = json.load(f)
        if isinstance(saved, dict):
            with _anime_lists_lock:
                _anime_lists.update({k: v for k, v in saved.items() if isinstance(v, dict) and isinstance(v.get("items"), list)})
    except (OSError, ValueError):
        pass
    time.sleep(30)
    while True:
        _anime_lists_building.set()
        try:
            ok = _anime_lists_refresh()
        except Exception as e:  # noqa: BLE001
            _quiet.noted("helper:anime_lists", e)
            ok = False
        finally:
            _anime_lists_building.clear()
        # Missing lists are tried again once the sites' waits are over (at least two minutes apart), else every 10 minutes
        resting = max(_anime_rest.values()) - time.time()
        wait = 600 if ok else min(600, max(120, resting + 5))
        _anime_lists_wake.wait(wait)
        _anime_lists_wake.clear()
        time.sleep(5)


def anime_status_page():
    """GET /anime-status (at home, no sign-in): what anime_lists_get(status) gives, plus the lists this helper knows
    and Tower's last update notes, so a helper that didn't update (or was put back) shows at a glance"""
    out = anime_lists_get({"list": ["status"]})
    out["knows"] = sorted(_anime_list_recipes())
    try:
        with open("/app/autosetup.log", encoding="utf-8", errors="replace") as f:
            out["updates"] = [line.rstrip() for line in f.readlines()[-8:]]
    except OSError:
        out["updates"] = []
    # When Tower last turned down a new helper and kept (or went back to) the older one
    try:
        out["turned_down_new_helper_at"] = time.strftime("%Y-%m-%d %H:%M", time.localtime(os.path.getmtime("/app/.rejected")))
    except OSError:
        out["turned_down_new_helper_at"] = None
    return out


def anime_lists_get(query):
    """GET /api/anime/requests?list=season-now -> {"at", "src": "mal"|"anilist", "label", "items": [cards]}. An old
    list is still given (and rebuilt behind the scenes); "items" is empty only before Tower has made it once"""
    name = (query.get("list") or [""])[0]
    if name == "status":
        # For checking from a browser: every list's age, source, size and last problem, and any site wait
        with _anime_lists_lock:
            lists = {k: {"at": v.get("at", 0), "src": v.get("src", ""), "count": len(v.get("items") or [])} for k, v in _anime_lists.items()}
        for k, why in _anime_list_errors.items():
            lists.setdefault(k, {})["problem"] = why
        now = time.time()
        return {"lists": lists, "resting": {k: max(0, int(v - now)) for k, v in _anime_rest.items()}}
    if name not in _anime_list_recipes():
        raise HelperError(404, "Tower doesn't keep that anime list.")
    with _anime_lists_lock:
        have = dict(_anime_lists.get(name) or {})
    items = have.get("items") or []
    old = time.time() - have.get("at", 0) > _anime_list_keep(name)
    # A page view wakes the builder for an old or missing list, at most once every two minutes
    if (not items or old) and time.time() - _anime_lists_woke[0] > 120:
        _anime_lists_woke[0] = time.time()
        _anime_lists_wake.set()
    note = ""
    if not items:
        if time.time() < max(_anime_rest.values()):
            note = "The anime sites asked Glowfin to slow down. Tower gets these again in a few minutes."
        elif name in _anime_list_errors:
            note = "Tower couldn't get these from any anime site just now. It tries again in a few minutes."
        else:
            note = "Tower is getting these ready. Try again in a minute."
    return {"at": have.get("at", 0), "src": have.get("src", ""), "label": have.get("label", ""), "items": _with_ages(items), "note": note}


def _with_ages(items):
    """Cards without an age rating (AniList's, or kept from before) get MyAnimeList's from Tower's table; the ones
    Tower hasn't looked up yet are looked up in the background (Ben 2026-12-08: "Adult" label on covers)"""
    out = []
    wanted = False
    with _anime_scores_lock:
        table = _anime_scores_table()["mal"]
        for it in items:
            wrapped = isinstance(it, dict) and isinstance(it.get("card"), dict)
            card = it["card"] if wrapped else it
            if isinstance(card, dict) and not card.get("age") and isinstance(card.get("idMal"), int) and card["idMal"] > 0:
                v = table.get(str(card["idMal"])) or {}
                if v.get("r"):
                    card = dict(card, age=v["r"])
                    it = dict(it, card=card) if wrapped else card
                elif "r" not in v:
                    _mal_wanted.add(str(card["idMal"]))
                    wanted = True
            out.append(it)
    if wanted:
        _mal_fill_wake.set()
    return out


# Glowfin (Ben 2026-12-08, S2 "one do-we-have-it list"): what's on Glowfin used to be worked out in five places
# (anime rows, title pages, famous lists, music, the browser's Requests), each with its own ids, so one could say
# "ask for it" while another said "Watch now" (Sword Art Online Ordinal Scale). Tower now answers it once per person
# (their own Jellyfin view, so Kids and library limits count) by every id: TMDB, IMDb, TVDB, and MyAnimeList /
# AniList for anime, plus anime movies moved into their show's Specials. Kept 2 minutes, then asked again.
HAVE_KEEP_S = 120
# Speed batch 13 (13C): the list lived in memory only, so each time this helper updated itself (about hourly) the next
# page that needed it waited for a whole-library read again. It is now also saved on Tower's disk (only when it
# changed) and a kept list up to a day old is handed over at once while a fresh one is fetched behind it.
HAVE_STALE_OK_S = 86400
HAVE_FORGET_S = 14 * 86400
HAVE_FILE = os.path.join(SAVES, ".benflix", "have-kept.json")
_have_busy = set()
_have = {}
_have_lock = threading.Lock()
_have_loaded = [False]


def _have_load():
    """Once after a start: the lists saved before the restart (caller holds _have_lock)"""
    if _have_loaded[0]:
        return
    _have_loaded[0] = True
    try:
        with open(HAVE_FILE) as f:
            saved = json.load(f)
    except (OSError, ValueError):
        return
    if not isinstance(saved, dict):
        return
    for user, v in saved.items():
        if isinstance(v, dict) and isinstance(v.get("at"), (int, float)) and isinstance(v.get("tmdb"), dict) and time.time() - v["at"] < HAVE_FORGET_S:
            _have_code(v)
            _have.setdefault(user, v)


def _have_save():
    with _have_lock:
        keep = dict(_have)
    try:
        os.makedirs(os.path.dirname(HAVE_FILE), exist_ok=True)
        tmp = HAVE_FILE + ".tmp"
        with open(tmp, "w") as f:
            json.dump(keep, f)
        os.replace(tmp, HAVE_FILE)
    except (OSError, TypeError, ValueError) as e:
        _quiet.noted("helper:have_save", e)


def _have_code(have):
    """A short code for what's in the list: it changes only when a title is added or removed"""
    code = have.get("code")
    if not code:
        text = json.dumps([have.get(k) or {} for k in ("tmdb", "imdb", "tvdb", "mal", "anilist")], sort_keys=True)
        code = hashlib.sha1(text.encode()).hexdigest()[:16]
        have["code"] = code
    return code


# New UI 2 (Ben 2026-12-21, "Home about tonight"): "Coming up" on Home is the next episode of each show someone is
# watching. Sonarr (or Harbor, once shows move there) knows when each show is on next, and Jellyfin knows which shows
# the person has started or hearted. Only the show list and one episode list per show that is on soon are read.
SOON_DAYS = 45
SOON_KEEP_S = 2 * 3600
SOON_MINE_S = 300
SOON_MOST = 12
_soon = {"at": 0.0, "shows": []}
_soon_lock = threading.Lock()
_soon_mine = {}


def _soon_time(text):
    """"2026-12-23T02:00:00Z" -> seconds since 1970, or None"""
    try:
        at = datetime.fromisoformat(str(text).replace("Z", "+00:00"))
    except ValueError:
        return None
    return (at if at.tzinfo else at.replace(tzinfo=timezone.utc)).timestamp()


def soon_next(episodes, now, until):
    """The first episode that airs between now and until, as {"season", "episode", "name", "at"}, or None"""
    best = None
    for e in episodes or []:
        at = _soon_time(e.get("airDateUtc") or "")
        if at is None or not now <= at <= until or not e.get("seasonNumber") or not e.get("episodeNumber"):
            continue
        if best is None or at < best[0]:
            best = (at, e)
    if best is None:
        return None
    at, e = best
    return {"season": e["seasonNumber"], "episode": e["episodeNumber"], "name": str(e.get("title") or ""), "at": int(at)}


def _soon_shows():
    """Every show with an episode in the next weeks, soonest first (kept 2 hours)"""
    with _soon_lock:
        if _soon["at"] and time.time() - _soon["at"] < SOON_KEEP_S:
            return [x for x in _soon["shows"] if x["at"] > time.time()]
        if tools is None or not tools.arr_ready("sonarr"):
            return []
        now = time.time()
        until = now + SOON_DAYS * 86400
        out = []
        try:
            for show in tools._arr("sonarr", "GET", "/api/v3/series", timeout=60) or []:
                at = _soon_time(show.get("nextAiring") or "")
                if at is None or not now <= at <= until or not show.get("id"):
                    continue
                nxt = soon_next(tools._arr("sonarr", "GET", f"/api/v3/episode?seriesId={show['id']}", timeout=30), now, until)
                if nxt:
                    out.append(dict(nxt, tvdb=str(show.get("tvdbId") or ""), tmdb=str(show.get("tmdbId") or ""), imdb=str(show.get("imdbId") or "")))
        except tools.ToolError as e:
            # Not reachable just now: what was known stays, and it is asked again in a few minutes
            _quiet.noted("helper:soon", e)
            _soon["at"] = now - SOON_KEEP_S + 300
            return [x for x in _soon["shows"] if x["at"] > now]
        out.sort(key=lambda x: x["at"])
        _soon.update(at=now, shows=out)
        return out


def soon_for(token, user_id):
    """GET /api/home/soon -> [{"id": the show on Jellyfin, "season", "episode", "name", "at": seconds}], soonest first:
    only shows this person has started or hearted"""
    kept = _soon_mine.get(user_id)
    if kept and time.time() - kept[0] < SOON_MINE_S:
        return [x for x in kept[1] if x["at"] > time.time()]
    shows = _soon_shows()
    if not shows:
        return []
    have = have_list(token, user_id)
    here = {}
    for x in shows:
        jid = have["tvdb"].get(x["tvdb"]) or have["tmdb"].get("tv:" + x["tmdb"]) or have["imdb"].get(x["imdb"])
        if jid:
            here.setdefault(jid, x)
    if not here:
        return []
    mine = set()
    ids = list(here)
    for i in range(0, len(ids), 60):
        q = urllib.parse.urlencode({"Ids": ",".join(ids[i:i + 60]), "Fields": "RecursiveItemCount", "EnableUserData": "true",
                                    "EnableImages": "false", "EnableTotalRecordCount": "false"})
        status, data, _ = jellyfin_call("GET", f"/Users/{user_id}/Items?{q}", token=token, device_id="benflix-helper")
        if status != 200:
            raise HelperError(502, "Jellyfin didn't say which shows you watch just now. Try again in a moment.")
        for it in json.loads(data or b"{}").get("Items") or []:
            d = it.get("UserData") or {}
            started = d.get("Played") or (it.get("RecursiveItemCount") or 0) > (d.get("UnplayedItemCount") or 0)
            if started or d.get("IsFavorite"):
                mine.add(it.get("Id"))
    out = [{"id": jid, "season": x["season"], "episode": x["episode"], "name": x["name"], "at": x["at"]}
           for jid, x in here.items() if jid in mine][:SOON_MOST]
    _soon_mine[user_id] = (time.time(), out)
    return out


AIRING_SURE_S = 14 * 86400


def airing_for(token, user_id):
    """GET /api/home/airing -> {"shows": [{"id": the show on Jellyfin, "season", "episode", "at": seconds}]}, soonest
    first; a show whose next day isn't known has no "at" and stands after the others. MyAnimeList decides what is airing
    and Sonarr (or Harbor) only adds the day. A show the number list can't match to MyAnimeList yet (a brand new one)
    counts when its next episode is less than two weeks away; the row only shows the ones in the anime libraries.
    Empty until Tower has MyAnimeList's list, and the devices then use Jellyfin's own "Continuing".
    "done": the shows (by their number on Jellyfin) that just came to an end, the last one first (Anime > This week)."""
    with _anime_airing_lock:
        items, ended = list(_anime_airing.get("items") or []), list(_anime_airing.get("done") or [])
    if not items:
        return {"shows": [], "done": []}
    have = have_list(token, user_id)
    days, unmatched = {}, []
    try:
        table = _anime_ids_load()
        known = set(table["mal"].values()) | set(table["al"].values())
        for x in _soon_shows():
            jid = have["tvdb"].get(x["tvdb"]) or have["tmdb"].get("tv:" + x["tmdb"]) or have["imdb"].get(x["imdb"])
            if not jid or jid in days:
                continue
            days[jid] = x
            if "tv:" + x["tmdb"] not in known and x["at"] - time.time() < AIRING_SURE_S:
                unmatched.append(jid)
    except Exception as e:  # noqa: BLE001
        _quiet.noted("helper:airing_days", e)  # no days just now: the covers still show
    here = list(dict.fromkeys([j for j in (have["tmdb"].get(k) for k in items) if j] + unmatched))
    here.sort(key=lambda j: days[j]["at"] if j in days else float("inf"))
    over = [j for j in dict.fromkeys(have["tmdb"].get(k) for k in ended) if j and j not in here]
    shows = [dict({"id": j}, **({k: days[j][k] for k in ("season", "episode", "at")} if j in days else {})) for j in here]
    return {"shows": shows, "done": over}


SEEN_MOST = 240  # titles one question may name


def _ask_jellyfin(path, token):
    """One question to Jellyfin about everyone. The admin's kept sign-in when Tower has it, or else the person's own
    (which is enough when they are the admin). None when Jellyfin won't say."""
    if keeper is not None:
        try:
            return keeper._jf("GET", path)
        except keeper.CardError:
            pass
    status, data, _ = jellyfin_call("GET", path, token=token, device_id="benflix-helper")
    return json.loads(data or b"null") if status == 200 else None


def seen_by_everyone(body, token):
    """POST /api/home/seen {"ids": [titles]} -> {"people": [{"id", "name"}], "seen": {person: [the ones they finished]}}
    Home > What fits tonight: "Who's here" hides what somebody on the couch has already seen. Kids and switched-off
    profiles are left out. When Tower can't ask for everyone, the answer is empty and the page is about you alone."""
    ids = list(dict.fromkeys(i for i in (re.sub(r"[^0-9a-fA-F]", "", str(x)) for x in (body or {}).get("ids") or []) if len(i) == 32))[:SEEN_MOST]
    people = []
    for u in _ask_jellyfin("/Users", token) or []:
        policy = u.get("Policy") or {}
        name, uid = str(u.get("Name") or ""), re.sub(r"[^0-9a-fA-F]", "", str(u.get("Id") or ""))
        if uid and name and not policy.get("IsDisabled") and policy.get("MaxParentalRating") is None and name.lower() != "kids":
            people.append({"id": uid, "name": name})
    seen = {}
    for person in people:
        mine = seen[person["id"]] = []
        for i in range(0, len(ids), 80):
            q = urllib.parse.urlencode({"Ids": ",".join(ids[i:i + 80]), "IsPlayed": "true", "EnableUserData": "false",
                                        "EnableImages": "false", "EnableTotalRecordCount": "false"})
            found = _ask_jellyfin(f"/Users/{person['id']}/Items?{q}", token) or {}
            mine += [it["Id"] for it in found.get("Items") or [] if it.get("Id")]
    return {"people": people, "seen": seen}


def have_answer(have, their_code):
    """Speed batch 16 (16A): the app and the browser ask for this list again every two minutes while Search or
    Requests is open, and nearly every time nothing has changed. They now send the code of the list they hold
    (/api/have?code=...), and when it still matches, a few bytes saying so go back instead of the whole list."""
    code = _have_code(have)
    if their_code and their_code == code:
        return {"same": True, "code": code, "at": have.get("at")}
    return have


def have_list(token, user_id):
    """GET /api/have -> {"at", "tmdb": {"movie:123": jellyfin id, "tv:456": ...}, "imdb": {"tt1": id}, "tvdb": {"81189": id},
    "mal": {"5114": "tv:31910"}, "anilist": {...}} for the person asking"""
    with _have_lock:
        _have_load()
        kept = _have.get(user_id)
        if kept and time.time() - kept["at"] < HAVE_KEEP_S:
            return kept
        # Deeper performance check 2026-12-12 (Y7): past 2 minutes the next page that needed the list used to wait
        # while Jellyfin was asked for every movie and show again. Now the kept list is handed
        # over at once and a fresh one is fetched behind it, one fetch per person at a time (up to a day old since 13C).
        if kept and time.time() - kept["at"] < HAVE_STALE_OK_S:
            if user_id not in _have_busy:
                _have_busy.add(user_id)
                threading.Thread(target=_have_refresh, args=(token, user_id), name="have-refresh", daemon=True).start()
            return kept
    return _have_build(token, user_id, kept)


def _have_refresh(token, user_id):
    try:
        _have_build(token, user_id, None)
    except Exception as e:  # noqa: BLE001 - the kept list stays in use
        _quiet.noted("helper:have_refresh", e)
    finally:
        with _have_lock:
            _have_busy.discard(user_id)


def _have_build(token, user_id, kept):
    q = urllib.parse.urlencode({"Recursive": "true", "IncludeItemTypes": "Movie,Series", "Fields": "ProviderIds",
                                "EnableImages": "false", "EnableUserData": "false", "EnableTotalRecordCount": "false"})
    status, data, _ = jellyfin_call("GET", f"/Users/{user_id}/Items?{q}", token=token, device_id="benflix-helper")
    if status != 200:
        if kept:
            return kept
        raise HelperError(502, "Jellyfin didn't say what's on Glowfin just now. Try again in a moment.")
    tmdb, imdb, tvdb = {}, {}, {}
    for it in json.loads(data or b"{}").get("Items") or []:
        ids = {str(k).lower(): str(v) for k, v in (it.get("ProviderIds") or {}).items() if v}
        kind = "movie" if it.get("Type") == "Movie" else "tv"
        if ids.get("tmdb", "").isdigit():
            tmdb.setdefault(f"{kind}:{ids['tmdb']}", it.get("Id"))
        if ids.get("imdb", "").startswith("tt"):
            imdb.setdefault(ids["imdb"], it.get("Id"))
        if kind == "tv" and ids.get("tvdb", "").isdigit():
            tvdb.setdefault(ids["tvdb"], it.get("Id"))
    # Anime movies Tower moved into their show's Specials are still here (as an episode now)
    if specials is not None:
        try:
            _st, moved = specials.route("GET", "/api/specials/moved", {}, None, False, False)
            for t, jid in ((moved or {}).get("items") or {}).items():
                if str(t).isdigit():
                    tmdb.setdefault(f"movie:{t}", jid)
        except Exception as e:  # noqa: BLE001 - the rest of the list still counts
            _quiet.noted("helper:have_list moved", e)
    # MyAnimeList (first) and AniList numbers of every anime that's here, from the same table the Anime tab uses
    mal, anilist = {}, {}
    try:
        table = _anime_ids_load()
        for src, out in ((table.get("mal") or {}, mal), (table.get("al") or {}, anilist)):
            for aid, key in src.items():
                if key in tmdb:
                    out[aid] = key
    except Exception as e:  # noqa: BLE001 - names still work for anime without the table
        _quiet.noted("helper:have_list anime", e)
    answer = {"at": time.time(), "tmdb": tmdb, "imdb": imdb, "tvdb": tvdb, "mal": mal, "anilist": anilist}
    _have_code(answer)  # worked out once here, before anything else can be reading the list
    with _have_lock:
        was = _have.get(user_id)
        _have[user_id] = answer
        for old in [u for u, v in _have.items() if time.time() - v["at"] > HAVE_FORGET_S]:
            _have.pop(old, None)
    # Saved only when something was added or removed (or the saved copy is over 6 hours old), so Tower's disk rests
    same = was and all(was.get(k) == answer[k] for k in ("tmdb", "imdb", "tvdb", "mal", "anilist"))
    if not same or answer["at"] - _have_saved_at[0] > 6 * 3600:
        _have_saved_at[0] = answer["at"]
        _have_save()
    return answer


_have_saved_at = [0.0]


# Performance check 2026-12-12 (Z3): every TV and phone used to download every episode of an anime with every sound
# and subtitle track of every episode, each time its show page opened, only to write "English voices: episodes 1 to
# 24" and the SUB ONLY tags. Tower sits next to Jellyfin, so it reads that list instead and hands back one letter per
# episode. The answer is kept until the show's episode count changes (the app says how many it sees).
VOICES_KEEP_S = 6 * 3600
VOICES_MAX = 400
_voices = {}
_voices_lock = threading.Lock()
_ENGLISH = {"eng", "en", "english"}


def anime_voices(query, token, user_id):
    """GET /api/anime/voices?series=<id>&n=<episodes the app sees> -> {"n": 24, "eps": {"<episode id>": "D" or "A"}}
    D = has English voices, A = has sound but no English. Episodes with no file aren't listed."""
    series = re.sub(r"[^0-9a-fA-F]", "", ",".join(query.get("series", [])))
    if len(series) != 32:
        raise HelperError(400, "Which show?")
    seen = ",".join(query.get("n", []))
    with _voices_lock:
        kept = _voices.get(series)
        if kept and time.time() - kept["at"] < VOICES_KEEP_S and (not seen.isdigit() or int(seen) == kept["n"]):
            return {"n": kept["n"], "eps": kept["eps"]}
    q = urllib.parse.urlencode({"userId": user_id, "Fields": "MediaStreams", "EnableImages": "false",
                                "EnableUserData": "false", "IsMissing": "false"})
    status, data, _ = jellyfin_call("GET", f"/Shows/{series}/Episodes?{q}", token=token, device_id="benflix-helper")
    if status != 200:
        raise HelperError(502, "Jellyfin didn't list this show's episodes just now.")
    eps = {}
    items = json.loads(data or b"{}").get("Items") or []
    for it in items:
        audio = [m for m in (it.get("MediaStreams") or []) if m.get("Type") == "Audio"]
        if not audio or not it.get("Id"):
            continue
        english = any(str(m.get("Language") or "").lower() in _ENGLISH for m in audio)
        eps[str(it["Id"]).replace("-", "")] = "D" if english else "A"
    answer = {"at": time.time(), "n": len(items), "eps": eps}
    with _voices_lock:
        if len(_voices) >= VOICES_MAX:
            for old in sorted(_voices, key=lambda k: _voices[k]["at"])[: VOICES_MAX // 4]:
                del _voices[old]
        _voices[series] = answer
    return {"n": answer["n"], "eps": eps}


def anime_tmdb(query):
    """GET /api/anime/tmdb?anilist=1,21&mal=5 -> {"anilist": {"1": "tv:30991"}, "mal": {...}}"""
    table = _anime_ids_load()

    def pick(kind, src):
        ids = [i for i in re.split(r"[,\s]+", ",".join(query.get(kind, []))) if i.isdigit()][:100]
        return {i: src[i] for i in ids if i in src}

    return {"anilist": pick("anilist", table["al"]), "mal": pick("mal", table["mal"])}


def _doctor_state():
    try:
        with open(DOCTOR_FILE) as f:
            return json.load(f)
    except (OSError, ValueError):
        return {}


def _doctor_save(state):
    try:
        os.makedirs(os.path.dirname(DOCTOR_FILE), exist_ok=True)
        with open(DOCTOR_FILE + ".tmp", "w") as f:
            json.dump(state, f)
        os.replace(DOCTOR_FILE + ".tmp", DOCTOR_FILE)
    except OSError as _qe:
        _quiet.noted("helper:_doctor_save", _qe)


def _anime_profile(profiles):
    return next((p for p in profiles or [] if "anime" in str(p.get("name", "")).lower()), None)


def _anime_folder(folders, want_movies):
    folders = [f for f in folders or [] if "anime" in str(f.get("path", "")).lower()]
    words = ("movie", "film") if want_movies else ("show", "series", "tv")
    return next((f for f in folders if any(w in f["path"].lower() for w in words)), folders[0] if len(folders) == 1 else None)


def _doctor_anime_routing(link, state):
    """Anime movies -> Radarr's anime profile and folder; Seerr's Sonarr anime settings filled in when empty"""
    radarrs = [r for r in (_seerr(link, "GET", "/settings/radarr") or []) if not r.get("is4k")]
    radarr = next((r for r in radarrs if r.get("isDefault")), radarrs[0] if radarrs else None)
    if radarr:
        detail = _seerr(link, "GET", f"/service/radarr/{radarr['id']}") or {}
        prof, folder = _anime_profile(detail.get("profiles")), _anime_folder(detail.get("rootFolders"), True)
        if prof and folder:
            rules = _seerr(link, "GET", "/overrideRule") or []
            mine = [r for r in rules if r.get("radarrServiceId") == radarr["id"] and "16" in str(r.get("genre") or "").split(",")]
            if not mine:
                _seerr(link, "POST", "/overrideRule", {
                    "radarrServiceId": radarr["id"], "genre": "16", "language": "ja",
                    "profileId": prof["id"], "rootFolder": folder["path"],
                })
                _doctor_log(f"anime movies now go to {folder['path']} with {prof['name']}")
        elif not state.get("told-radarr"):
            state["told-radarr"] = True
            _doctor_log("Radarr has no anime profile or no anime movie folder, so anime movies stay with the normal ones")
    sonarrs = [x for x in (_seerr(link, "GET", "/settings/sonarr") or []) if not x.get("is4k")]
    sonarr = next((x for x in sonarrs if x.get("isDefault")), sonarrs[0] if sonarrs else None)
    if sonarr and (not sonarr.get("activeAnimeProfileId") or not sonarr.get("activeAnimeDirectory")):
        detail = _seerr(link, "GET", f"/service/sonarr/{sonarr['id']}") or {}
        prof, folder = _anime_profile(detail.get("profiles")), _anime_folder(detail.get("rootFolders"), False)
        if prof and folder:
            fixed = dict(sonarr)
            fixed.setdefault("animeSeriesType", "anime")
            if not fixed.get("activeAnimeProfileId"):
                fixed["activeAnimeProfileId"], fixed["activeAnimeProfileName"] = prof["id"], prof["name"]
            if not fixed.get("activeAnimeDirectory"):
                fixed["activeAnimeDirectory"] = folder["path"]
            _seerr(link, "PUT", f"/settings/sonarr/{sonarr['id']}", fixed)
            _doctor_log(f"anime shows now go to {fixed['activeAnimeDirectory']} with {prof['name']}")


def _doctor_retry_failed(link, state):
    """Requests Seerr couldn't hand to Radarr/Sonarr get another go every few hours"""
    tried = state.setdefault("retried", {})
    now = time.time()
    answer = _seerr(link, "GET", "/request?take=100&skip=0&filter=failed&sort=modified") or {}
    for req in answer.get("results") or []:
        rid = str(req.get("id"))
        if now - tried.get(rid, 0) < RETRY_EVERY_S:
            continue
        tried[rid] = now
        try:
            _seerr(link, "POST", f"/request/{rid}/retry")
            media = req.get("media") or {}
            _doctor_log(f"retried failed request {rid} ({media.get('mediaType')} {media.get('tmdbId')})")
        except Exception as e:
            _doctor_log(f"retry of request {rid} didn't work ({e})")
    # forget old ones
    state["retried"] = {k: v for k, v in tried.items() if now - v < 30 * 86400}


LOST_PER_PASS = 5


def _doctor_lost_asks(link, state):
    """Asks with a yes that Radarr / Sonarr don't have at all (Ben 2026-12-26: one was "asked for already" while nothing
    was looking for it). Each is sent over again once, a few an hour, so one Ben takes out by hand stays out. One that
    is only switched off waits for Ben's Look again. One that is fine but that Seerr lost track of is put right."""
    if tools is None:
        return
    asks, skip = [], 0
    while skip < 1000:
        got = (_seerr(link, "GET", f"/request?take=100&skip={skip}&filter=approved&sort=added") or {}).get("results") or []
        asks += got
        skip += 100
        if len(got) < 100:
            break
    old = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(time.time() - 3600))
    asks = [r for r in asks if not r.get("is4k") and (r.get("media") or {}).get("status") in (1, 3) and str(r.get("updatedAt") or "9") < old]
    sent, left = state.setdefault("sent-again", {}), LOST_PER_PASS
    for kind, app, number in (("movie", "radarr", "tmdbId"), ("tv", "sonarr", "tvdbId")):
        mine = [r for r in asks if ("movie" if r.get("type") == "movie" else "tv") == kind]
        if not mine or not tools.arr_ready(app):
            continue
        have = tools.arr_numbers(app)
        if not have:
            continue  # an empty answer is a Radarr / Sonarr that is just starting, not everything lost
        for r in mine:
            media = r["media"]
            n, tmdb = media.get(number), media.get("tmdbId")
            if not n or not tmdb:
                continue
            if n in have:
                if have[n]:
                    _ask_moving(link, media)
                continue
            key = f"{kind}:{tmdb}"
            if key in sent or left <= 0:
                continue
            sent[key], left = time.time(), left - 1
            try:
                info, live = _ask_live(link, kind, tmdb)
                _doctor_log(f"{key} was lost: {tools.hand_over(kind, tmdb, _ask_how(link, kind, info, live or [r]))}")
                _ask_moving(link, media)
            except Exception as e:
                _doctor_log(f"{key} was lost and couldn't be sent over again ({getattr(e, 'message', e)})")


# ---------------------------------------------------------------------------------------------------------------
# Asks (Ben 2026-11-21):
#  - Why not: when Ben says no to a request he can say why (a ready-made reason or his own words); the person
#    who asked sees it on their list instead of a bare "no".
#  - Auto-yes: people Ben trusts get their movie and show requests said yes to by Tower, up to a number each
#    week that Ben picks. Never Kids (Kids isn't in the family list). Everything past the number waits for Ben.
ASKS_FILE = os.path.join(SAVES, ".benflix", "asks.json")
ASKS_WEEK_S = 7 * 86400
ASKS_AUTO_KEEP_S = 365 * 86400  # Ben 2026-12-17: a year of auto-yes's to look back on (was 5 weeks)
_asks_lock = threading.Lock()


def _asks_load():
    try:
        with open(ASKS_FILE) as f:
            got = json.load(f)
    except (OSError, ValueError):
        got = {}
    got.setdefault("reasons", {})
    got.setdefault("trust", {})
    got.setdefault("auto", [])
    got.setdefault("wish", {})
    return got


def _asks_save(state):
    try:
        os.makedirs(os.path.dirname(ASKS_FILE), exist_ok=True)
        with open(ASKS_FILE + ".tmp", "w") as f:
            json.dump(state, f)
        os.replace(ASKS_FILE + ".tmp", ASKS_FILE)
    except OSError as _qe:
        _quiet.noted("helper:_asks_save", _qe)


def _asks_plain(uid):
    return re.sub(r"[^0-9a-f]", "", str(uid or "").lower())


def _asks_used(state, uid, now=None):
    now = now or time.time()
    return sum(1 for a in state["auto"] if a.get("user") == uid and now - a.get("at", 0) < ASKS_WEEK_S)


def asks_route(method, path, token, user_id, is_admin, is_kids, read_json):
    """/api/asks/reasons (everyone signed in reads; Ben writes), /api/asks/wish (your own My List of things that
    aren't on Glowfin yet; not Kids) and /api/asks/trust (Ben only)"""
    if path == "/api/asks/wish":
        uid = _asks_plain(user_id)
        if method == "GET":
            with _asks_lock:
                mine = _asks_load()["wish"].get(uid) or {}
            return {"items": sorted(mine.values(), key=lambda w: -w.get("at", 0))}
        if method == "POST":
            if is_kids:
                raise HelperError(403, "Ask a grown-up to add this one.")
            body = read_json() or {}
            kind = "movie" if str(body.get("type")) == "movie" else "tv"
            try:
                tmdb = int(body.get("tmdb"))
            except (TypeError, ValueError):
                raise HelperError(400, "Which title is this?")
            key = f"{kind}:{tmdb}"
            with _asks_lock:
                state = _asks_load()
                mine = state["wish"].setdefault(uid, {})
                if body.get("on", True):
                    mine[key] = {"type": kind, "tmdb": tmdb, "title": str(body.get("title") or "")[:200], "poster": str(body.get("poster") or "")[:200], "at": time.time()}
                    for old in sorted(mine, key=lambda k: -mine[k].get("at", 0))[200:]:
                        mine.pop(old, None)
                else:
                    mine.pop(key, None)
                _asks_save(state)
            return {"ok": True}
    if path == "/api/asks/reasons" and method == "GET":
        with _asks_lock:
            return {"reasons": {k: v.get("reason", "") for k, v in _asks_load()["reasons"].items()}}
    if not is_admin:
        raise HelperError(403, "Only Ben can change this.")
    if path == "/api/asks/reason" and method == "POST":
        body = read_json() or {}
        key = re.sub(r"[^\w:-]", "", str(body.get("key") or ""))[:80]
        reason = " ".join(str(body.get("reason") or "").split())[:140]
        if not key:
            raise HelperError(400, "Which request is this about?")
        with _asks_lock:
            state = _asks_load()
            if reason:
                state["reasons"][key] = {"reason": reason, "at": time.time()}
            else:
                state["reasons"].pop(key, None)
            # a year is plenty
            state["reasons"] = {k: v for k, v in state["reasons"].items() if time.time() - v.get("at", 0) < 365 * 86400}
            _asks_save(state)
        return {"ok": True}
    if path == "/api/asks/auto" and method == "GET":
        return _asks_auto_list(token)
    if path == "/api/asks/trust" and method == "GET":
        people = [p for p in family_people(token) if not p.get("admin")]
        with _asks_lock:
            state = _asks_load()
        out = []
        for p in people:
            uid = _asks_plain(p["id"])
            t = state["trust"].get(uid) or {}
            out.append({"id": p["id"], "name": p["name"], "on": bool(t.get("on")), "weekly": int(t.get("weekly") or 3), "used": _asks_used(state, uid)})
        return {"people": out}
    if path == "/api/asks/trust" and method == "POST":
        body = read_json() or {}
        uid = _asks_plain(body.get("id"))
        if not uid:
            raise HelperError(400, "Who is this for?")
        try:
            weekly = max(1, min(20, int(body.get("weekly") or 3)))
        except (TypeError, ValueError):
            weekly = 3
        with _asks_lock:
            state = _asks_load()
            state["trust"][uid] = {"on": bool(body.get("on")), "weekly": weekly}
            _asks_save(state)
        return {"ok": True}
    if path == "/api/asks/no" and method == "POST":
        body = read_json() or {}
        try:
            rid = int(body.get("id"))
        except (TypeError, ValueError):
            raise HelperError(400, "Which request is this about?")
        link = _seerr_link(token)
        if not link:
            raise HelperError(503, "Requests aren't connected on Tower yet. Check the Jellyfin Enhanced plugin's Seerr settings.")
        return _asks_no(link, rid, " ".join(str(body.get("reason") or "").split())[:140])
    if path in ("/api/asks/stop", "/api/asks/undo") and method == "POST":
        body = read_json() or {}
        try:
            rid = int(body.get("id"))
        except (TypeError, ValueError):
            raise HelperError(400, "Which request is this about?")
        link = _seerr_link(token)
        if not link:
            raise HelperError(503, "Requests aren't connected on Tower yet. Check the Jellyfin Enhanced plugin's Seerr settings.")
        if path == "/api/asks/undo":
            return _asks_undo(link, rid)
        return _asks_stop(link, rid, bool(body.get("delete")))
    raise HelperError(404, "Not found")


def _asks_request(link, rid):
    try:
        req = _seerr(link, "GET", f"/request/{rid}")
    except Exception:
        req = None
    if not isinstance(req, dict) or not req.get("id"):
        raise HelperError(404, "That request isn't there any more.")
    return req


def _seerr_said(e):
    """Seerr's (or Harbor's Requests door's) own words for a refusal, when it gave any"""
    try:
        d = json.loads(e.read() or b"null")
    except Exception:
        return ""
    if isinstance(d, dict):
        for k in ("message", "error"):
            if isinstance(d.get(k), str) and d[k].strip():
                return d[k].strip()
    return ""


def _asks_no(link, rid, reason):
    """Ben says no to a request (Ben 2026-12-14: a No with a reason stayed under Needs you and only showed "true").
    Tower tells Seerr (or Harbor's Requests door) itself with its own key, instead of going through the Jellyfin
    Enhanced plugin, keeps the reason, and checks that the request really left "waiting" before saying so."""
    urls, key = link
    said, last = "", None
    for base in urls:
        req = urllib.request.Request(
            base + f"/api/v1/request/{rid}/decline", method="POST",
            data=json.dumps({"reason": reason} if reason else {}).encode(),
            headers={"X-Api-Key": key, "Accept": "application/json", "Content-Type": "application/json"},
        )
        try:
            with urllib.request.urlopen(req, timeout=15) as r:
                r.read()
            last = None
            break
        except urllib.error.HTTPError as e:
            said, last = _seerr_said(e) or said, e
        except (urllib.error.URLError, OSError) as e:
            last = e
    if last is not None:
        if said:
            raise HelperError(502, f"Requests didn't take the no: {said}")
        raise HelperError(502, "Couldn't reach Requests on Tower. Try again in a minute.")
    if reason:
        with _asks_lock:
            state = _asks_load()
            state["reasons"][f"seerr:{rid}"] = {"reason": reason, "at": time.time()}
            _asks_save(state)
    try:
        now = _seerr(link, "GET", f"/request/{rid}") or {}
    except Exception:
        now = {}
    if isinstance(now, dict) and now.get("status") == 1:
        raise HelperError(502, "Requests said okay but it's still waiting. Try again in a minute.")
    return {"ok": True, "message": "Said no."}


def _asks_stop(link, rid, delete):
    """Stop a request that already had a yes (Ben, 2026-11-21): Seerr marks it as said no, and Radarr or Sonarr
    stop looking for it. With delete, whatever already arrived for THIS request goes too. A show keeps the
    seasons nobody asked to stop."""
    req = _asks_request(link, rid)
    media = req.get("media") or {}
    kind = "movie" if req.get("type") == "movie" else "tv"
    try:
        _seerr(link, "POST", f"/request/{rid}/decline")
    except Exception:
        raise HelperError(502, "Seerr didn't take that. Try again in a minute.")
    words = "Stopped."
    if tools is None:
        return {"ok": True, "message": words + " Tower's download tools aren't connected to the helper, so check Radarr or Sonarr yourself."}
    try:
        if kind == "movie":
            words = tools.stop_movie(media.get("tmdbId"), delete)
        else:
            seasons = [s.get("seasonNumber") for s in (req.get("seasons") or []) if isinstance(s.get("seasonNumber"), int)]
            words = tools.stop_show({"tvdb": media.get("tvdbId"), "tmdb": media.get("tmdbId")}, seasons, delete)
    except tools.ToolError as e:
        return {"ok": True, "message": f"Said no in Requests, but the download side didn't answer: {e.message}"}
    return {"ok": True, "message": words}


def _ask_live(link, kind, tmdb):
    """(what Seerr knows about a title, the asks for it that are still open): not 4K, not said no to, not finished"""
    info = _seerr(link, "GET", f"/{kind}/{tmdb}") or {}
    media = info.get("mediaInfo") or {}
    return info, [r for r in media.get("requests") or [] if not r.get("is4k") and r.get("status") not in (3, 5)]


def _ask_how(link, kind, info, asks):
    """How Seerr would set a title up in Radarr / Sonarr: the ask's own choices first, then Seerr's normal ones"""
    ask = asks[0] if asks else {}
    apps = [x for x in (_seerr(link, "GET", f"/settings/{'radarr' if kind == 'movie' else 'sonarr'}") or []) if not x.get("is4k")]
    app = next((x for x in apps if x.get("isDefault")), apps[0] if apps else {})
    how = {
        "profiles": [ask.get("profileId"), app.get("activeProfileId")],
        "folders": [ask.get("rootFolder"), app.get("activeDirectory")],
        "tags": ask.get("tags") or app.get("tags") or [],
        "minimum": app.get("minimumAvailability"),
    }
    if kind == "tv":
        words = " ".join(str(k.get("name") or "") for k in info.get("keywords") or []).lower()
        anime = "anime" in words
        if anime:
            how["profiles"].insert(1, app.get("activeAnimeProfileId"))
            how["folders"].insert(1, app.get("activeAnimeDirectory"))
            how["tags"] = ask.get("tags") or app.get("animeTags") or how["tags"]
        how.update({
            "tvdb": (info.get("mediaInfo") or {}).get("tvdbId") or (info.get("externalIds") or {}).get("tvdbId"),
            "seasons": sorted({s.get("seasonNumber") for r in asks for s in r.get("seasons") or [] if isinstance(s.get("seasonNumber"), int)}),
            "seriesType": (app.get("animeSeriesType") or "anime") if anime else (app.get("seriesType") or "standard"),
            "seasonFolder": app.get("enableSeasonFolders", True),
            "language": app.get("activeLanguageProfileId"),
        })
    return how


def _ask_moving(link, media):
    """Seerr had lost track of an ask that is being looked for: covers and title pages say On its way again"""
    if media.get("id") and media.get("status") in (1, 7):
        try:
            _seerr(link, "POST", f"/media/{media['id']}/processing", {"is4k": False})
        except Exception as _qe:
            _quiet.noted("helper:_ask_moving", _qe)


def _ask_look_again(token, kind, tmdb):
    """Look again now / Try again (Ben 2026-12-26, "That's asked for already, so there's nothing more to do"). An ask
    Seerr couldn't hand over is retried, one Radarr / Sonarr lost or switched off is sent over again, and anything
    else gets a fresh search."""
    link = _seerr_link(token)
    info, asks = {}, []
    if link:
        try:
            info, asks = _ask_live(link, kind, tmdb)
        except Exception as _qe:
            _quiet.noted("helper:_ask_look_again", _qe)  # Seerr is off: Radarr / Sonarr can still look
    if any(r.get("status") == 1 for r in asks):
        return {"message": "It's still waiting for your yes. Say yes to it first."}
    retried = 0
    for r in asks:
        # Angler's Requests door takes "try again" for any ask; Seerr itself only for one that failed
        if r.get("status") == 4 or is_harbor_door(link):
            try:
                _seerr(link, "POST", f"/request/{r['id']}/retry")
                retried += 1
            except Exception as _qe:
                _quiet.noted("helper:_ask_look_again", _qe)
    if retried:
        return {"message": "Sent over again. Tower is looking for it now."}
    how = {}
    if link and asks:
        try:
            how = _ask_how(link, kind, info, asks)
        except Exception as _qe:
            _quiet.noted("helper:_ask_look_again", _qe)
    answer = tools.holdup_search(kind, tmdb, how)
    if asks:
        _ask_moving(link, info.get("mediaInfo") or {})
    return answer


def _asks_undo(link, rid):
    """Changed my mind: a request Ben said no to goes back to a yes, and Tower starts looking"""
    _asks_request(link, rid)
    try:
        _seerr(link, "POST", f"/request/{rid}/approve")
    except Exception:
        raise HelperError(502, "Seerr didn't take that. Try again in a minute.")
    with _asks_lock:
        state = _asks_load()
        if state["reasons"].pop(f"seerr:{rid}", None) is not None:
            _asks_save(state)
    return {"ok": True, "message": "Back to a yes. Tower starts looking now."}


def _asks_auto_about(link, req):
    """What an auto-yes was for, saved at the moment Tower says yes (Ben 2026-12-17: the Auto-yes list in Manage
    must stay right after Seerr's own request list moves on)"""
    media = req.get("media") or {}
    kind = "movie" if req.get("type") == "movie" else "tv"
    tmdb = media.get("tmdbId")
    out = {"type": kind, "tmdb": tmdb,
           "seasons": [x.get("seasonNumber") for x in (req.get("seasons") or []) if isinstance(x.get("seasonNumber"), int)]}
    if tmdb:
        try:
            info = _seerr(link, "GET", f"/{kind}/{tmdb}") or {}
            out["title"] = str(info.get("title") or info.get("name") or "")[:200]
            out["poster"] = str(info.get("posterPath") or "")[:200]
            kw = " ".join(str(k.get("name") or "") for k in ((info.get("keywords") or []))).lower()
            out["anime"] = kind == "tv" and "anime" in kw
        except Exception as _qe:
            _quiet.noted("helper:_asks_auto_about", _qe)
    return out


def _asks_auto_list(token):
    """Every request Tower said yes to by itself, newest first (Ben only)"""
    with _asks_lock:
        auto = list(_asks_load()["auto"])
    try:
        names = {_asks_plain(p["id"]): p["name"] for p in family_people(token)}
    except Exception:
        names = {}
    items = []
    for a in sorted(auto, key=lambda a: -a.get("at", 0)):
        item = {k: a.get(k) for k in ("id", "at", "type", "tmdb", "title", "poster", "seasons", "anime")}
        item["who"] = names.get(a.get("user"), "")
        items.append(item)
    return {"items": items}


def _asks_auto_yes(link, token):
    """Says yes to waiting movie and show requests from trusted people who still have some left this week"""
    with _asks_lock:
        state = _asks_load()
    trusted = {uid: t for uid, t in state["trust"].items() if t.get("on")}
    if not trusted:
        return
    by_seerr = {p.get("seerr"): _asks_plain(p["id"]) for p in family_people(token) if p.get("seerr") and not p.get("admin")}
    answer = _seerr(link, "GET", "/request?take=50&skip=0&filter=pending&sort=added") or {}
    waiting = sorted(answer.get("results") or [], key=lambda r: str(r.get("createdAt") or ""))
    now, added = time.time(), []
    for req in waiting:
        uid = by_seerr.get((req.get("requestedBy") or {}).get("id"))
        t = trusted.get(uid) if uid else None
        if not t or _asks_used(state, uid, now) >= int(t.get("weekly") or 3):
            continue
        try:
            _seerr(link, "POST", f"/request/{req.get('id')}/approve")
        except Exception as e:
            _doctor_log(f"auto-yes for request {req.get('id')} didn't work ({e})")
            continue
        entry = {"user": uid, "at": now, "id": req.get("id")}
        entry.update(_asks_auto_about(link, req))
        state["auto"].append(entry)
        added.append(entry)
        _doctor_log(f"auto-yes for request {req.get('id')}")
    if added:
        with _asks_lock:
            fresh = _asks_load()
            fresh["auto"] = [a for a in fresh["auto"] + added if now - a.get("at", 0) < ASKS_AUTO_KEEP_S][-2000:]
            _asks_save(fresh)


def _asks_wish_arrivals(link, token):
    """My List for things not on Glowfin yet: once one arrives it goes on that person's real My List"""
    with _asks_lock:
        wish = _asks_load()["wish"]
    landed = []
    for uid, mine in wish.items():
        for key, w in mine.items():
            try:
                info = (_seerr(link, "GET", f"/{w.get('type')}/{w.get('tmdb')}") or {}).get("mediaInfo") or {}
            except Exception:
                continue
            item = re.sub(r"[^0-9a-fA-F]", "", str(info.get("jellyfinMediaId") or ""))
            if info.get("status") != 5 or not item:
                continue
            status, _, _ = jellyfin_call("POST", f"/UserFavoriteItems/{item}?userId={uid}", token=token, body=b"", device_id="benflix-helper")
            if status in (200, 204):
                landed.append((uid, key))
                _doctor_log(f"{w.get('title')} arrived and went on a My List")
    if landed:
        with _asks_lock:
            state = _asks_load()
            for uid, key in landed:
                (state["wish"].get(uid) or {}).pop(key, None)
            _asks_save(state)


def asks_auto_yes(admin):
    """Every 3 minutes, so a trusted person's request starts almost right away"""
    time.sleep(150)
    passes = 0
    while True:
        try:
            token = (admin() or (None, None))[0]
            link = _seerr_link(token) if token else None
            if link:
                _asks_auto_yes(link, token)
                if passes % 5 == 0:
                    _asks_wish_arrivals(link, token)
            passes += 1
        except Exception as e:
            _doctor_log(f"auto-yes problem ({e})")
        time.sleep(180)


# ---------- "What people said" (Ben 2026-11-21): two short reviews on the title page ----------
# From TMDb, where the posters come from. TMDb wants a free key for this, which Ben pastes in once on the
# Server page; until then the row simply doesn't show. Kids never get reviews. Kept for a week per title.
REVIEWS_FILE = os.path.join(SAVES, ".benflix", "reviews.json")
REVIEWS_KEEP_S = 7 * 86400
_reviews_lock = threading.Lock()


# The key has its own small file (2026-12-15, Ben: "TMDB needed the key again"). It used to sit inside reviews.json
# beside the week's reviews, a file rewritten after every title looked up. One bad read of that file (a drive waking,
# the share busy, a crash half way through a write) made the next save write an empty key over the real one, and
# the row quietly stopped until Ben pasted the key again. Now only Ben's own Save or Remove ever writes the key.
REVIEWS_KEY_FILE = os.path.join(SAVES, ".benflix", "reviews-key.json")


def _reviews_write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path + ".tmp", "w") as f:
        json.dump(data, f)
        f.flush()
        os.fsync(f.fileno())
    os.replace(path + ".tmp", path)


def _reviews_key(old_place=""):
    """The saved TMDb key. [old_place] is the key found in reviews.json, moved to its own file the first time."""
    try:
        with open(REVIEWS_KEY_FILE) as f:
            return str((json.load(f) or {}).get("key") or "")
    except FileNotFoundError:
        pass
    except (OSError, ValueError, AttributeError) as _qe:
        # It is there but couldn't be read just now: no key for this one answer, and nothing is written over it
        _quiet.noted("helper:_reviews_key", _qe)
        return ""
    if old_place:
        try:
            _reviews_write(REVIEWS_KEY_FILE, {"key": old_place})
        except OSError as _qe:
            _quiet.noted("helper:_reviews_key", _qe)
    return old_place


def _reviews_load():
    try:
        with open(REVIEWS_FILE) as f:
            got = json.load(f)
        if not isinstance(got, dict):
            got = {}
    except (OSError, ValueError):
        got = {}
    got["key"] = _reviews_key(str(got.get("key") or ""))
    if not isinstance(got.get("cache"), dict):
        got["cache"] = {}
    return got


def _reviews_save(state):
    """Keeps the looked-up reviews. The key is not written here (see REVIEWS_KEY_FILE)."""
    try:
        _reviews_write(REVIEWS_FILE, {"cache": state.get("cache") or {}})
    except OSError as _qe:
        _quiet.noted("helper:_reviews_save", _qe)


def _reviews_clean(text):
    text = re.sub(r"https?://\S+", "", str(text or ""))
    text = re.sub(r"<[^>]+>", "", text)
    text = re.sub(r"[*_#>`]+", "", text)
    text = re.sub(r"[ \t]+", " ", text.replace("\r", ""))
    return re.sub(r"\n{3,}", "\n\n", text).strip()


def _reviews_fetch(key, kind, tmdb):
    url = f"https://api.themoviedb.org/3/{kind}/{tmdb}/reviews?language=en-US&page=1"
    headers = {"Accept": "application/json"}
    if key.count(".") == 2:  # the long "API Read Access Token"
        headers["Authorization"] = "Bearer " + key
    else:
        url += "&api_key=" + urllib.parse.quote(key)
    with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=20) as r:
        rows = json.loads(r.read()).get("results") or []
    out = []
    for row in rows:
        text = _reviews_clean(row.get("content"))
        if len(text) < 120:
            continue
        score = (row.get("author_details") or {}).get("rating")
        out.append({"author": str(row.get("author") or "TMDb member")[:40], "score": score if isinstance(score, (int, float)) else None, "text": text[:4000]})
    # Reviews with a score first, and not walls of text
    out.sort(key=lambda r: (r["score"] is None, len(r["text"]) > 2500))
    return out[:2]


def reviews_route(method, path, query, is_admin, is_kids, read_json):
    if path == "/api/reviews/key":
        if not is_admin:
            raise HelperError(403, "Only Ben can change this.")
        with _reviews_lock:
            state = _reviews_load()
            if method == "POST":
                state["key"] = re.sub(r"\s", "", str(read_json().get("key") or ""))[:400]
                state["cache"] = {}
                try:
                    _reviews_write(REVIEWS_KEY_FILE, {"key": state["key"]})
                except OSError as e:
                    raise HelperError(500, f"Tower couldn't save the key ({e}). Try again in a minute.")
                _reviews_save(state)
            return {"set": bool(state["key"])}
    if method != "GET" or path != "/api/reviews":
        raise HelperError(404, "Not found")
    kind = "tv" if (query.get("type") or [""])[0] == "tv" else "movie"
    tmdb = re.sub(r"\D", "", (query.get("tmdb") or [""])[0])[:12]
    with _reviews_lock:
        state = _reviews_load()
    if is_kids or not tmdb or not state["key"]:
        return {"reviews": [], "ready": bool(state["key"])}
    ck = f"{kind}:{tmdb}"
    hit = state["cache"].get(ck)
    if hit and time.time() - hit.get("at", 0) < REVIEWS_KEEP_S:
        return {"reviews": hit.get("list") or [], "ready": True}
    try:
        found = _reviews_fetch(state["key"], kind, tmdb)
    except urllib.error.HTTPError as e:
        if e.code == 401:
            raise HelperError(502, "TMDb didn't accept the key. Check it on the Server page.")
        return {"reviews": (hit or {}).get("list") or [], "ready": True}
    except (urllib.error.URLError, OSError, ValueError):
        return {"reviews": (hit or {}).get("list") or [], "ready": True}
    with _reviews_lock:
        state = _reviews_load()
        state["cache"][ck] = {"at": int(time.time()), "list": found}
        if len(state["cache"]) > 3000:
            for old in sorted(state["cache"], key=lambda k: state["cache"][k].get("at", 0))[:1000]:
                state["cache"].pop(old, None)
        _reviews_save(state)
    return {"reviews": found, "ready": True}


# ---------- Activity (Ben 2026-11-21, Ben only): who watches what, and when ----------
# Once a minute Tower looks at who is playing something and adds that minute to this month's totals: per person,
# per title, and per hour of the week (kept in UTC; the page turns it into the viewer's own clock). Counting
# starts the day this runs for the first time, and 13 months are kept.
ACTIVITY_FILE = os.path.join(SAVES, ".benflix", "activity.json")
ACTIVITY_STEP = 60
ACTIVITY_TYPES = {"Movie", "Episode", "Video", "MusicVideo", "TvChannel", "Program", "LiveTvProgram", "Recording"}
_activity_lock = threading.Lock()
_activity = None


def _activity_load():
    global _activity
    if _activity is None:
        try:
            with open(ACTIVITY_FILE) as f:
                _activity = json.load(f)
        except (OSError, ValueError):
            _activity = {}
        _activity.setdefault("months", {})
        _activity.setdefault("since", int(time.time()))
    return _activity


def _activity_save():
    try:
        os.makedirs(os.path.dirname(ACTIVITY_FILE), exist_ok=True)
        with open(ACTIVITY_FILE + ".tmp", "w") as f:
            json.dump(_activity, f)
        os.replace(ACTIVITY_FILE + ".tmp", ACTIVITY_FILE)
    except OSError as _qe:
        _quiet.noted("helper:_activity_save", _qe)


def _playing_sessions(token):
    status, body, _ = jellyfin_call("GET", "/Sessions?activeWithinSeconds=180", token)
    if status != 200:
        return None
    return [x for x in json.loads(body or b"[]") if x.get("NowPlayingItem")]


def _activity_tick(token):
    sessions = _playing_sessions(token)
    if not sessions:
        return
    now = time.gmtime()
    key = time.strftime("%Y-%m", now)
    changed = False
    with _activity_lock:
        state = _activity_load()
        month = state["months"].setdefault(key, {"people": {}, "titles": {}, "grid": [[0] * 24 for _ in range(7)]})
        for x in sessions:
            item = x.get("NowPlayingItem") or {}
            if item.get("Type") not in ACTIVITY_TYPES or (x.get("PlayState") or {}).get("IsPaused"):
                continue
            who = x.get("UserName") or "Someone"
            live = item.get("Type") in ("TvChannel", "Program", "LiveTvProgram")
            tid = "live" if live else str(item.get("SeriesId") or item.get("Id") or "")
            name = "Live TV" if live else str(item.get("SeriesName") or item.get("Name") or "Something")
            month["people"][who] = month["people"].get(who, 0) + ACTIVITY_STEP
            t = month["titles"].setdefault(tid, {"name": name, "s": 0})
            t["name"] = name
            t["s"] += ACTIVITY_STEP
            month["grid"][now.tm_wday][now.tm_hour] += ACTIVITY_STEP
            changed = True
        if not changed:
            return
        if len(month["titles"]) > 600:  # keep the file small: the long tail of barely-watched titles goes
            keep = sorted(month["titles"].items(), key=lambda kv: -kv[1]["s"])[:400]
            month["titles"] = dict(keep)
        for old in sorted(state["months"])[:-13]:
            state["months"].pop(old, None)
        _activity_save()


def activity_page(month):
    with _activity_lock:
        state = _activity_load()
        months = sorted(state["months"], reverse=True)
        key = month if month in state["months"] else (months[0] if months else time.strftime("%Y-%m", time.gmtime()))
        m = state["months"].get(key) or {"people": {}, "titles": {}, "grid": [[0] * 24 for _ in range(7)]}
        return {
            "month": key,
            "months": months,
            "since": state.get("since"),
            "people": sorted(({"name": k, "s": v} for k, v in m["people"].items()), key=lambda r: -r["s"]),
            "titles": sorted(({"name": v["name"], "s": v["s"]} for v in m["titles"].values()), key=lambda r: -r["s"])[:10],
            "grid": m["grid"],
        }


# ---------- Missing actor photos (Ben 2026-11-21) ----------
# Jellyfin often never fetches photos for the cast of older movies, so they show as a letter in a circle. While
# nobody is watching, Tower asks Jellyfin to look up a few of the actors with no photo (from TMDb, where the
# posters come from). Each actor is only tried once a month; when there truly is no photo, the letter stays.
CAST_FILE = os.path.join(SAVES, ".benflix", "cast-photos.json")
CAST_BATCH = 25
CAST_RETRY_S = 30 * 86400


def _cast_pass(token, user):
    if _playing_sessions(token):
        return  # someone is watching: Tower stays out of the way
    try:
        with open(CAST_FILE) as f:
            state = json.load(f)
    except (OSError, ValueError):
        state = {}
    tried = state.setdefault("tried", {})
    start = int(state.get("start") or 0)
    now = time.time()
    done = 0
    status, body, _ = jellyfin_call("GET", f"/Persons?userId={user}&startIndex={start}&limit=400&enableImages=true&enableUserData=false", token)
    people = (json.loads(body or b"{}").get("Items") or []) if status == 200 else []
    for person in people:
        pid = person.get("Id")
        if not pid or (person.get("ImageTags") or {}).get("Primary") or now - tried.get(pid, 0) < CAST_RETRY_S:
            continue
        jellyfin_call("POST", f"/Items/{pid}/Refresh?metadataRefreshMode=FullRefresh&imageRefreshMode=FullRefresh&replaceAllMetadata=false&replaceAllImages=false", token, body=b"")
        tried[pid] = int(now)
        done += 1
        if done >= CAST_BATCH:
            break
        time.sleep(2)
    # Move on to the next page once this one has nothing left to try (back to the start at the end of the list)
    if done < CAST_BATCH:
        state["start"] = start + 400 if len(people) == 400 else 0
    for pid in [k for k, at in tried.items() if now - at > CAST_RETRY_S * 2]:
        tried.pop(pid, None)
    try:
        os.makedirs(os.path.dirname(CAST_FILE), exist_ok=True)
        with open(CAST_FILE + ".tmp", "w") as f:
            json.dump(state, f)
        os.replace(CAST_FILE + ".tmp", CAST_FILE)
    except OSError as _qe:
        _quiet.noted("helper:_cast_pass", _qe)


def activity_watch(admin):
    """Every minute: count who is watching. Every 20 minutes: fetch a few missing actor photos."""
    time.sleep(90)
    passes = 0
    while True:
        try:
            token, user = admin() or (None, None)
            if token:
                _activity_tick(token)
                if passes % 20 == 10 and user:
                    _cast_pass(token, user)
            passes += 1
        except Exception as e:
            _doctor_log(f"activity problem ({e})")
        time.sleep(ACTIVITY_STEP)


def request_doctor(admin):
    """Hourly. admin() gives (token, user id) of Ben's sign-in (needed to read Seerr's address and key)."""
    time.sleep(120)
    while True:
        try:
            token = (admin() or (None, None))[0]
            link = _seerr_link(token) if token else None
            if link and is_harbor_door(link):
                link = None  # Harbor holds requests now and looks after these itself
            if link:
                state = _doctor_state()
                for job in (_doctor_anime_routing, _doctor_retry_failed, _doctor_lost_asks):
                    try:
                        job(link, state)
                    except Exception as e:  # an older Seerr without override rules, Radarr down, ...
                        _doctor_log(f"{job.__name__} skipped ({e})")
                _doctor_save(state)
            _anime_ids_load()
            if keeper is not None:
                keeper.ran("doctor")
        except Exception as e:
            _doctor_log(f"problem ({e})")
            if keeper is not None:
                keeper.ran("doctor", False, str(e)[:160])
        time.sleep(3600)


def wifi_finder():
    """Benflix: answers "who is JellyfinServer?" on port 7360, so TVs find Tower on the Wi-Fi even when Jellyfin
    (in Docker) can't hear the question or names an old address. The answer says Tower's real address."""
    import socket

    try:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        sock.bind(("0.0.0.0", 7360))
    except Exception as e:
        print(f"Wi-Fi finder off: {e}", flush=True)
        return
    jf_port = urllib.parse.urlparse(JELLYFIN_URL).port or 8096
    while True:
        try:
            data, sender = sock.recvfrom(1024)
            if b"jellyfin" not in data.lower():
                continue
            info = json.loads(urllib.request.urlopen(JELLYFIN_URL + "/System/Info/Public", timeout=4).read())
            # Tower's own address on the network the question came from
            probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            probe.connect(sender)
            mine = probe.getsockname()[0]
            probe.close()
            answer = {"Address": f"http://{mine}:{jf_port}", "Id": info.get("Id"), "Name": info.get("ServerName"), "EndpointAddress": None}
            sock.sendto(json.dumps(answer).encode(), sender)
        except Exception as e:
            print(f"Wi-Fi finder: {e}", flush=True)


if __name__ == "__main__":
    if livetv is not None:
        livetv.start()
    if skips is not None:
        skips.start(jellyfin_call)
    if scenes is not None:
        scenes.start(jellyfin_call)
    if web is not None:
        web.start()
    if music is not None:
        music.start(jellyfin_call)
    if books is not None:
        books.start(jellyfin_call)
        if harbor_media is not None and music is not None:
            # Harbor's music, books and manga pages (Ben 2026-11-30)
            harbor_media.start(books._dir)
            harbor_media.REQUESTS_FOLLOW, harbor_media.REQUESTS_TEST = requests_follow, requests_door_test
    if care is not None:
        care.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            tools,
        )
    if posters is not None:
        posters.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            tools,
        )
    if arrivals is not None:
        arrivals.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            tools,
        )
    if tools is not None and hasattr(tools, "start_follow"):
        tools.start_follow()
    if specials is not None:
        specials.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            tools,
            arrivals,
        )
    if extras is not None:
        extras.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            tools,
            _seerr_link,
            _seerr,
        )
    if watchorder is not None:
        watchorder.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            _seerr_link,
            _seerr,
            specials,
        )
    if subdub is not None:
        subdub.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
        )
    if spelling is not None:
        spelling.start()
    if seafriends is not None and web is not None:
        seafriends.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            web.file_for,
        )
    if onepace is not None:
        onepace.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
        )
    if famous is not None:
        famous.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            _seerr_link,
            _seerr,
        )
    if foryou is not None:
        foryou.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            _seerr_link,
            _seerr,
            have_list,
            family_people,
            famous,
        )
        if coming is not None:
            coming.start()
    if keeper is not None:
        # Every job below is noted each time it runs (keeper wraps the function), and listed on Server > Tools > Tower > Jobs
        keeper.start(tower_addresses, tools._docker if tools is not None else None, jellyfin_call)
        if care is not None:
            keeper.job("playtest", "Play test: start a few random titles", "Every night between 1 and 3 AM", care, "playtest", run=lambda: care.playtest(5, "asked"))
        if skips is not None:
            keeper.job("skips", "Find intros and credits in new episodes", "Every night between 3 and 5 AM", skips, "sweep", run=lambda: skips.sweep("asked"))
        if posters is not None:
            keeper.job("posters", "Fill in missing posters and actor photos", "Every night between 3 and 5 AM", posters, "fill_missing", run=lambda: posters.fill_missing(why="asked"))
        if web is not None:
            keeper.job("web", "Update the browser version of Glowfin", "Every hour", web, "update", run=lambda: web.update())
        if specials is not None:
            keeper.job("specials", "Put anime movies into their shows' Specials", "Every 10 minutes", specials, "check", run=specials.check)
            keeper.job("specials-week", "Check every anime show's specials against TheTVDB", "Every week", specials, "weekly", run=specials.weekly)
            keeper.add_card("animemovies", specials.card, specials.card_do)
        if onepace is not None:
            keeper.add_card("onepace", onepace.card, onepace.card_do)
        if extras is not None:
            keeper.job("extras", "Sort specials and bonus videos from finished packs, look for missing story specials", "Every 10 minutes", extras, "sort_round", run=lambda: extras.sort_round(True))
            keeper.add_card("specialsbonus", extras.card, extras.card_do)
            keeper.add_card("missing", extras.missing_card, extras.missing_do)
        if famous is not None:
            keeper.job("famous", "Gather the Famous lists (IMDb Top 250, Oscars, Emmys)", "Every week", famous, "gather", run=lambda: famous.gather(True))
        if foryou is not None:
            keeper.job("foryou", "Work out everyone's picks for Requests", "Every day", foryou, "refresh_all", run=foryou.refresh_all)
            if coming is not None:
                keeper.job("coming", "Look up what's coming soon for Requests", "Twice a day", coming, "refresh", run=coming.refresh)
        if arrivals is not None:
            keeper.job("arrivals", "Keep first dates when a better copy arrives", "Every few minutes", arrivals, "check")
        keeper.job("doctor", "Fix asks that got stuck", "Every hour")
        if health is not None:
            health.start(tools)
            health.register(keeper)
        if _sources is not None:  # Backups (F11): Server > Health > Outside sites
            _sources.register(keeper)
        if hasattr(_quiet, "register"):  # Batch list 4 (M1): Server > Health > Small problems this week
            _quiet.register(keeper)
            if tools is not None:
                tools.HEALTH = health.summary  # the Server page's Health dot and Overview line
        if books is not None:
            keeper.job("books", "Look for new books and audiobooks", "Every 10 minutes", books, "scan", run=lambda: books.scan())
    if tvready is not None:
        tvready.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            keeper,
        )
    if unstick is not None and tools is not None:
        unstick.start(tools, keeper)
    if reports is not None:
        reports.start()
    if devicecheck is not None:
        devicecheck.start(keeper)
    if dockerspace is not None and tools is not None:
        dockerspace.start(tools, keeper)
    if gamestream is not None and tools is not None:
        for part in (keeper, skips, tvready, nightwatch):
            if part is not None:
                part.GAME_ON = gamestream.playing
        gamestream.start(
            tools,
            keeper,
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            load_games,
            stream_file,
            cover,
            health.graphics_busy if health is not None else None,
        )
    if nightwatch is not None:
        nightwatch.start(
            jellyfin_call,
            lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),
            tools,
            keeper,
        )
    if wrong is not None and keeper is not None:
        wrong.start(keeper, tools, care)
    threading.Thread(
        target=request_doctor,
        args=(lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),),
        name="request-doctor",
        daemon=True,
    ).start()
    threading.Thread(
        target=asks_auto_yes,
        args=(lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),),
        name="asks-auto-yes",
        daemon=True,
    ).start()
    threading.Thread(
        target=activity_watch,
        args=(lambda: ((getattr(skips, "_admin", None) or {}).get("token"), (getattr(skips, "_admin", None) or {}).get("user")) if skips is not None else (None, None),),
        name="activity-watch",
        daemon=True,
    ).start()
    threading.Thread(target=wifi_finder, daemon=True).start()
    threading.Thread(target=requests_follow_loop, name="requests-follow", daemon=True).start()
    threading.Thread(target=anime_mal_fill_loop, name="anime-mal-fill", daemon=True).start()
    threading.Thread(target=anime_top_loop, name="anime-top", daemon=True).start()
    threading.Thread(target=anime_airing_loop, name="anime-airing", daemon=True).start()
    threading.Thread(target=update_copy_loop, name="update-copy", daemon=True).start()
    threading.Thread(target=anime_lists_loop, name="anime-lists", daemon=True).start()
    print(f"Benflix games helper on port {PORT} (RomM {ROMM_URL}, Jellyfin {JELLYFIN_URL})", flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
