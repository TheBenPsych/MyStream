"""
Glowfin "Anime movies go inside their show" (Ben 2026-11-22).

Anime movies that belong to a show (like Demon Slayer: Mugen Train) used to land in Movies, away from the show.
This puts them in the show's Specials (Season 0), at the spot TheTVDB gives them, so they play in story order.

Loaded by benflix-games-helper.py (it sits next to it on Tower).
  * Which show: the fan-made anime lists (github.com/Anime-Lists/anime-lists) say "TMDB movie 635302 is
    TheTVDB show 348545". They are only used to find the show.
  * Which special and where: TheTVDB alone, read through Sonarr (Sonarr's show details come from TheTVDB).
    The movie must match a TheTVDB special by name or by date, or Ben is asked. Glowfin never guesses.
  * Moving: the file (and its subtitles) is moved into the show's Specials folder with Sonarr's own naming,
    with a small .nfo note next to it (title, date, "airs after Season 1"). Radarr stops looking for the
    movie, Sonarr and Jellyfin are told to look again.
  * Double check: a few minutes later Glowfin reads back what Jellyfin shows for the file. If the title or
    number doesn't match TheTVDB it goes on the card in red with a Fix button. Every week every anime show's
    specials are checked the same way, including ones filed by hand.
  * Movies already here when this started wait for Ben's "Move all" on Server > Tools > Library.
    New ones move by themselves. Every move is noted so it can be put back.
  * Missing pieces: for each anime show, the movies and specials that aren't here, labelled Canon, Mixed,
    Filler, Recap, Extra or Not sure (from TheTVDB, AniList and Anime Filler List). Filler episode labels
    for the regular episodes come from Anime Filler List too (for "Skip filler").
  * Heads-up: when a new canon or mixed movie appears for a show that's here, it goes on Radarr's list so it
    arrives (and moves into the show) as soon as it's out.

Saves its notes in /skips/specials. Only uses the Python standard library.
"""

import difflib
import json
import os
import re
import shutil
import threading
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timezone

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

try:  # MyAnimeList: Jikan first, the official MyAnimeList site when Jikan can't be reached (2026-12-15)
    import benflix_mal as _mal
except ImportError:
    _mal = None

LISTS_URL = "https://raw.githubusercontent.com/Anime-Lists/anime-lists/master/anime-list-master.xml"
IDS_URL = "https://raw.githubusercontent.com/Fribb/anime-lists/master/anime-list-mini.json"
ANILIST_URL = "https://graphql.anilist.co"
JIKAN_URL = "https://api.jikan.moe/v4"  # MyAnimeList's free reader (no key): first source for every anime fact (Ben 2026-12-02)
AFL_URL = "https://www.animefillerlist.com"
EVERY = 600  # seconds between looks
CHECK_AFTER = 180  # wait this long after a move before reading Jellyfin back
CHECK_TRIES = 4
WEEK = 7 * 86400
DAY = 86400
VIDEO = {".mkv", ".mp4", ".avi", ".m4v", ".mov", ".ts", ".webm", ".wmv"}
SIDE = {".srt", ".ass", ".ssa", ".sub", ".idx", ".vtt", ".sup", ".nfo"}
LABEL_WORDS = {
    "canon": "Canon",
    "mixed": "Mixed",
    "filler": "Filler",
    "recap": "Recap",
    "extra": "Extra",
    "unsure": "Not sure",
}
SHOWN_LABELS = ("canon", "mixed", "unsure")  # what Missing pieces lists; filler, recaps and extras hide

_jf = None  # helper's jellyfin_call(method, path, token=None, body=None) -> (status, bytes, type)
_admin = None  # () -> (token, user id)
_tools = None  # benflix_server_tools (Radarr, Sonarr)
_arrivals = None
_dir = None
_lock = threading.RLock()
_wake = threading.Event()
_log_lines = []
_state = {}  # saved: moves, keep, picks, started, known movies, checks
_lists = {"movies": {}, "shows": {}, "loaded": 0}  # tmdb movie -> entries; tvdb -> entries
_ids = {}  # anidb -> {"anilist", "mal"}
_fribb = {"anilist": {}, "mal": {}, "tv": {}, "movie": {}, "tvdb": {}}  # AniList / MAL number <-> TheTVDB / TMDB numbers (watch order)
_cache = {}  # (kind, key) -> (time, value)
_view = {"rows": [], "ready": [], "pick": [], "waiting": [], "bad": [], "last": None, "problem": None}
_status = {"busy": False}


def log(text):
    print("specials: " + text, flush=True)
    with _lock:
        _log_lines.append(time.strftime("%Y-%m-%d %H:%M ") + text)
        del _log_lines[:-80]


# ---------------------------------------------------------------- saving


def _pick_dir():
    for d in (os.environ.get("SPECIALS_DIR"), "/skips/specials", "/tracks/benflix-specials", "/tmp/benflix-specials"):
        if not d:
            continue
        try:
            os.makedirs(d, exist_ok=True)
            test = os.path.join(d, ".write-test")
            with open(test, "w") as f:
                f.write("ok")
            os.remove(test)
            return d
        except OSError:
            continue
    return None


def _read(name, default=None):
    if not _dir:
        return default
    try:
        with open(os.path.join(_dir, name)) as f:
            return json.load(f)
    except (OSError, ValueError, TypeError):
        return default


def _write(name, data):
    if not _dir:
        return
    tmp = os.path.join(_dir, name + ".tmp")
    try:
        with open(tmp, "w") as f:
            json.dump(data, f)
        os.replace(tmp, os.path.join(_dir, name))
    except OSError as e:
        log(f"couldn't save {name}: {e}")


def _save():
    with _lock:
        _write("state.json", _state)


# ---------------------------------------------------------------- small helpers


def _norm(text):
    text = unicodedata.normalize("NFKD", str(text or "")).encode("ascii", "ignore").decode().lower()
    text = re.sub(r"\b(the movie|gekijouban|gekijoban|movie|film|the|a|an|eiga|hen|arc|part)\b", " ", text)
    return re.sub(r"[^a-z0-9]+", "", text)


def _alike(a, b):
    """How alike two titles are, 0 to 1"""
    x, y = _norm(a), _norm(b)
    if not x or not y:
        return 0.0
    if len(x) >= 5 and len(y) >= 5 and (x in y or y in x):
        return 0.95
    return difflib.SequenceMatcher(None, x, y).ratio()


def _disagree(item, ep_no, title):
    """Why Jellyfin and TheTVDB disagree about one special, or "" when they agree.

    The title is what counts: when Jellyfin shows TheTVDB's title, the special is in the right spot even if
    Jellyfin's own number differs (its order can come from another site, a two-part file covers two numbers,
    or the number is blank). The number only decides when there is no title to compare."""
    name = item.get("Name")
    if title and name:
        if _alike(name, title) >= 0.6:
            return ""
        return f"Jellyfin calls special {ep_no} \"{name}\" but TheTVDB says \"{title}\""
    first, last = item.get("IndexNumber"), item.get("IndexNumberEnd") or item.get("IndexNumber")
    if first is None or ep_no is None or first <= ep_no <= last:
        return ""
    return f"Jellyfin numbers it {first} instead of {ep_no}"


def _day(text):
    """'2020-10-16' or an ISO time -> seconds, or None"""
    if not text:
        return None
    try:
        return datetime.fromisoformat(str(text)[:10]).replace(tzinfo=timezone.utc).timestamp()
    except ValueError:
        return None


def _iso(seconds):
    return datetime.fromtimestamp(seconds, timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.0000000Z")


def _safe_name(text):
    text = re.sub(r'[<>:"/\\|?*\x00-\x1f]', "", str(text or "")).strip().rstrip(".")
    return re.sub(r"\s+", " ", text)[:150] or "Special"


def _get_url(url, timeout=60, data=None, headers=None):
    req = urllib.request.Request(url, data=data, headers={"User-Agent": "Glowfin-helper/1.0", **(headers or {})})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def _cached(kind, key, max_age, fetch):
    hit = _cache.get((kind, key))
    if hit and time.time() - hit[0] < max_age:
        return hit[1]
    value = fetch()
    _cache[(kind, key)] = (time.time(), value)
    return value


def _arr(app, method, path, body=None, timeout=30):
    return _tools._arr(app, method, path, body, timeout=timeout)


def _arr_ready():
    return _tools is not None and _tools.arr_ready("sonarr") and _tools.arr_ready("radarr")


def _jget(path, token):
    status, body, _ = _jf("GET", path, token=token)
    if status != 200:
        raise RuntimeError(f"Jellyfin said {status} for {path.split('?')[0]}")
    return json.loads(body or b"{}")


def _token():
    try:
        token, user = _admin() if _admin else (None, None)
    except Exception:  # noqa: BLE001
        token, user = None, None
    return token, user


# Paths: Radarr and Sonarr see the Media folder as /data, Jellyfin and the helper as /media
_PREFIXES = ("/data", "/media", "/mnt/user/Homelab/Media", "/mnt/user/media")


def _local(path):
    if not path:
        return None
    if os.path.exists(path):
        return path
    for prefix in _PREFIXES:
        if path.startswith(prefix + "/"):
            guess = "/media" + path[len(prefix):]
            if os.path.exists(guess):
                return guess
    return None


def _arr_path(local_path, like):
    """The helper's /media/... as Radarr/Sonarr see it, using one of their own paths ([like]) for the prefix"""
    for prefix in _PREFIXES:
        if like and like.startswith(prefix + "/"):
            return prefix + local_path[len("/media"):] if local_path.startswith("/media/") else local_path
    return local_path


# ---------------------------------------------------------------- the anime lists


def _load_lists(force=False):
    """Reads the fan-made anime lists (downloaded once a day, kept in the notes folder)"""
    if not force and _lists["loaded"] and time.time() - _lists["loaded"] < DAY:
        return
    raw = None
    path = os.path.join(_dir, "anime-list-master.xml") if _dir else None
    fresh = path and os.path.exists(path) and time.time() - os.path.getmtime(path) < DAY
    if not fresh:
        try:
            raw = _get_url(LISTS_URL, timeout=120)
            if path:
                with open(path, "wb") as f:
                    f.write(raw)
        except Exception as e:  # noqa: BLE001
            log(f"couldn't download the anime lists ({e}); using the last copy")
    if raw is None and path and os.path.exists(path):
        with open(path, "rb") as f:
            raw = f.read()
    if not raw:
        raise RuntimeError("Couldn't get the anime lists from GitHub. Check Tower can reach the internet.")
    movies, shows = {}, {}
    for a in ET.fromstring(raw).iter("anime"):
        tvdb = a.get("tvdbid") or ""
        if not tvdb.isdigit():
            continue
        tvdb = int(tvdb)
        season = a.get("defaulttvdbseason") or ""
        tmdb = a.get("tmdbid") or ""
        name = (a.findtext("name") or "").strip()
        ep = None
        if season == "0":
            off = a.get("episodeoffset") or "0"
            ep = (int(off) if off.lstrip("-").isdigit() else 0) + 1
            for m in a.iter("mapping"):
                if m.get("anidbseason") == "1" and m.get("tvdbseason") == "0" and m.text:
                    pair = re.search(r";1-(\d+)", m.text)
                    if pair and int(pair.group(1)) > 0:
                        ep = int(pair.group(1))
        entry = {
            "anidb": int(a.get("anidbid") or 0),
            "tvdb": tvdb,
            "season": int(season) if season.isdigit() else None,
            "ep": ep,
            "tmdb": int(tmdb) if tmdb.isdigit() else None,
            "name": name,
        }
        shows.setdefault(tvdb, []).append(entry)
        if entry["tmdb"] and season == "0":
            movies.setdefault(entry["tmdb"], []).append(entry)
    with _lock:
        _lists.update({"movies": movies, "shows": shows, "loaded": time.time()})
    try:
        ids = json.loads(_get_url(IDS_URL, timeout=120))
        _ids.clear()
        by_anilist, by_mal, by_tv, by_movie, by_tvdb = {}, {}, {}, {}, {}
        for row in ids if isinstance(ids, list) else []:
            if row.get("anidb_id"):
                _ids[int(row["anidb_id"])] = {"anilist": row.get("anilist_id"), "mal": row.get("mal_id")}
            if not row.get("anilist_id") and not isinstance(row.get("mal_id"), int):
                continue
            tmdb = row.get("themoviedb_id") if isinstance(row.get("themoviedb_id"), dict) else {}
            # Some rows give a list of numbers ("movie": [225745]); the first is the one
            tmdb = {k: (v[0] if isinstance(v, list) and v else v) for k, v in tmdb.items()}
            season = row.get("season") if isinstance(row.get("season"), dict) else {}
            slim = {
                "anilist": int(row["anilist_id"]) if row.get("anilist_id") else None,
                "mal": row.get("mal_id") if isinstance(row.get("mal_id"), int) else None,
                "anidb": row.get("anidb_id"),
                "tvdb": row.get("tvdb_id") if isinstance(row.get("tvdb_id"), int) else None,
                "tvdb_season": season.get("tvdb") if isinstance(season.get("tvdb"), int) else None,
                "tmdb_tv": tmdb.get("tv") if isinstance(tmdb.get("tv"), int) else None,
                "tmdb_season": season.get("tmdb") if isinstance(season.get("tmdb"), int) else None,
                "tmdb_movie": tmdb.get("movie") if isinstance(tmdb.get("movie"), int) else None,
            }
            if slim["anilist"]:
                by_anilist[slim["anilist"]] = slim
            if slim["mal"]:
                by_mal[slim["mal"]] = slim
            if slim["tmdb_tv"]:
                by_tv.setdefault(slim["tmdb_tv"], []).append(slim)
            if slim["tmdb_movie"]:
                by_movie.setdefault(slim["tmdb_movie"], []).append(slim)
            if slim["tvdb"]:
                by_tvdb.setdefault(slim["tvdb"], []).append(slim)
        with _lock:
            _fribb.update({"anilist": by_anilist, "mal": by_mal, "tv": by_tv, "movie": by_movie, "tvdb": by_tvdb})
    except Exception as e:  # noqa: BLE001
        log(f"couldn't download the AniList number list ({e}); labels will say Not sure more often")
    log(f"anime lists read: {len(movies)} movies that belong to shows")


# ---------------------------------------------------------------- Sonarr, Radarr, Jellyfin reads


def _series_all():
    return _cached("sonarr", "series", 300, lambda: _arr("sonarr", "GET", "/api/v3/series") or [])


def _series_by_tvdb():
    return {s.get("tvdbId"): s for s in _series_all() if s.get("tvdbId")}


def _episodes(series_id):
    return _cached("sonarr-eps", series_id, 300, lambda: _arr("sonarr", "GET", f"/api/v3/episode?seriesId={series_id}") or [])


def _radarr_by_tmdb():
    return _cached("radarr", "movies", 300, lambda: {m.get("tmdbId"): m for m in (_arr("radarr", "GET", "/api/v3/movie") or []) if m.get("tmdbId")})


def _jf_movies(token):
    """Every movie in Jellyfin with its TMDB number and file"""

    def fetch():
        out, start, page = [], 0, 1000
        while True:
            q = urllib.parse.urlencode(
                {
                    "IncludeItemTypes": "Movie",
                    "Recursive": "true",
                    "Fields": "ProviderIds,Path,DateCreated,PremiereDate,ProductionYear,OriginalTitle",
                    "EnableImages": "false",
                    "EnableUserData": "false",
                    "StartIndex": str(start),
                    "Limit": str(page),
                }
            )
            items = _jget("/Items?" + q, token).get("Items") or []
            out.extend(items)
            if len(items) < page:
                return out
            start += page

    return _cached("jf", "movies", 240, fetch)


def _jf_series(token):
    def fetch():
        q = urllib.parse.urlencode({"IncludeItemTypes": "Series", "Recursive": "true", "Fields": "ProviderIds,Path", "EnableImages": "false"})
        return _jget("/Items?" + q, token).get("Items") or []

    return _cached("jf", "series", 300, fetch)


def _jf_show_for(series, token):
    """Jellyfin's show for a Sonarr show (by its folder, else by TheTVDB number)"""
    local = _local(series.get("path"))
    tvdb = str(series.get("tvdbId") or "")
    for s in _jf_series(token):
        if local and s.get("Path") and os.path.normpath(s["Path"]) == os.path.normpath(local):
            return s
    for s in _jf_series(token):
        if tvdb and str((s.get("ProviderIds") or {}).get("Tvdb") or "") == tvdb:
            return s
    return None


def _filed(token=None):
    """Ben 2026-11-29: every anime movie that sits in a show's Specials, as TMDB number -> Jellyfin episode id,
    whoever put it there (Glowfin's move, Sonarr, or by hand). Requests, ask pages and watch order use it so a
    movie living in its show's Specials counts as here (Infinity Castle was Special 16 but Requests said ask)."""
    token = token or _token()[0]

    def fetch():
        out = {}
        with _lock:
            for tmdb, n in (_state.get("moves") or {}).items():
                if n.get("jf"):
                    out[str(tmdb)] = n["jf"]
        if not token:
            return out
        # (the anime lists are read by the helper's own look a minute after it starts; never wait on them here)
        q = urllib.parse.urlencode(
            {
                "IncludeItemTypes": "Episode",
                "Recursive": "true",
                "ParentIndexNumber": "0",
                "IsMissing": "false",
                "Fields": "Path",
                "EnableImages": "false",
                "EnableUserData": "false",
            }
        )
        try:
            eps = _jget("/Items?" + q, token).get("Items") or []
            shows = _jf_series(token)
        except Exception:  # noqa: BLE001
            return out
        by_show = {}
        for e in eps:
            if e.get("ParentIndexNumber") not in (0, None) or e.get("LocationType") == "Virtual" or not e.get("Path"):
                continue
            by_show.setdefault(e.get("SeriesId"), []).append(e)
        tvdb_of = {s.get("Id"): str((s.get("ProviderIds") or {}).get("Tvdb") or "") for s in shows}
        specials = {}  # tvdb -> that show's specials in Jellyfin
        for sid, lst in by_show.items():
            if tvdb_of.get(sid, "").isdigit():
                specials.setdefault(int(tvdb_of[sid]), []).extend(lst)
        radarr = {}
        try:
            radarr = _radarr_by_tmdb() if _arr_ready() else {}
        except Exception as _qe:  # noqa: BLE001
            _quiet.noted("specials:fetch", _qe)

        def holds(e, n):
            first = e.get("IndexNumber")
            return first is not None and first <= n <= max(first, e.get("IndexNumberEnd") or first)

        for tmdb, entries in (_lists.get("movies") or {}).items():
            if str(tmdb) in out:
                continue
            r = radarr.get(tmdb) or {}
            titles = [t for t in (r.get("title"), r.get("originalTitle")) if t]
            for entry in entries:
                lst = specials.get(entry["tvdb"]) or []
                hit = None
                if titles:
                    best = max(lst, key=lambda e: max(_alike(t, e.get("Name")) for t in titles), default=None)
                    if best is not None and max(_alike(t, best.get("Name")) for t in titles) >= 0.75:
                        hit = best
                if hit is None and entry.get("ep"):
                    hit = next((e for e in lst if holds(e, entry["ep"])), None)
                if hit is not None:
                    out[str(tmdb)] = hit["Id"]
                    break
        # A movie that's in Movies AND already has its special (a double) is here too
        with _lock:
            ready = list(_view.get("ready") or [])
        for row in ready:
            if not row.get("has_file") or row["tmdb"] in out:
                continue
            lst = specials.get(int(row.get("tvdb") or 0)) or []
            hit = next((e for e in lst if holds(e, int(row.get("ep") or 0))), None)
            if hit is not None:
                out[row["tmdb"]] = hit["Id"]
        return out

    return _cached("filed", "all", 600, fetch)


def _playing_paths(token):
    try:
        status, body, _ = _jf("GET", "/Sessions?activeWithinSeconds=300", token=token)
        sessions = json.loads(body or b"[]") if status == 200 else []
    except Exception:  # noqa: BLE001
        return set()
    return {(s.get("NowPlayingItem") or {}).get("Path") for s in sessions if s.get("NowPlayingItem")}


# ---------------------------------------------------------------- where a special goes


def _placement(special, eps):
    """Where a special sits among the regular episodes, from TheTVDB dates: (nfo tags, words)"""
    when = _day(special.get("airDate"))
    regular = sorted(
        (e for e in eps if (e.get("seasonNumber") or 0) > 0 and _day(e.get("airDate"))),
        key=lambda e: (_day(e.get("airDate")), e.get("seasonNumber"), e.get("episodeNumber")),
    )
    if not regular:
        return {}, ""
    last_season = max(e["seasonNumber"] for e in regular)
    if when is None:
        return {"airsafter_season": last_season}, f"after Season {last_season}"
    after = next((e for e in regular if _day(e.get("airDate")) > when), None)
    if after is None:
        return {"airsafter_season": last_season}, f"after Season {last_season}"
    s, n = after["seasonNumber"], after["episodeNumber"]
    if n == 1 and s > 1:
        return {"airsafter_season": s - 1}, f"after Season {s - 1}"
    if n == 1:
        return {"airsbefore_season": s, "airsbefore_episode": 1}, f"before Season {s}"
    return {"airsbefore_season": s, "airsbefore_episode": n}, f"during Season {s}, before episode {n}"


def _match(movie, specials, listed_ep):
    """TheTVDB special for a movie: (episode, how sure) - 'sure' only when TheTVDB's own name or date agrees"""
    titles = [movie.get("title"), movie.get("originalTitle")] + [t.get("title") for t in movie.get("alternateTitles") or []]
    titles = [t for t in titles if t]
    released = [_day(movie.get(k)) for k in ("inCinemas", "physicalRelease", "digitalRelease", "premiereDate")]
    released = [d for d in released if d]
    year = movie.get("year")

    def score(ep):
        name = max((_alike(t, ep.get("title")) for t in titles), default=0.0)
        aired = _day(ep.get("airDate"))
        close = bool(aired and any(abs(aired - d) <= 60 * DAY for d in released))
        same_year = bool(aired and year and str(ep.get("airDate", ""))[:4] == str(year))
        return name, close, same_year

    if listed_ep is not None:
        ep = next((e for e in specials if e.get("episodeNumber") == listed_ep), None)
        if ep:
            name, close, same_year = score(ep)
            if name >= 0.6 or close or (same_year and name >= 0.4):
                return ep, "sure"
    best = []
    for ep in specials:
        name, close, same_year = score(ep)
        if name >= 0.75 or (close and name >= 0.35) or (close and same_year):
            best.append((name + (0.3 if close else 0), ep))
    best.sort(key=lambda x: -x[0])
    if len(best) == 1 or (len(best) > 1 and best[0][0] - best[1][0] >= 0.25):
        return best[0][1], "sure"
    return None, "ask"


def _candidates(movie, specials, listed_ep, n=3):
    titles = [movie.get("title"), movie.get("originalTitle")]
    scored = sorted(specials, key=lambda e: -max(_alike(t, e.get("title")) for t in titles if t) if any(titles) else 0)
    out = scored[:n]
    listed = next((e for e in specials if e.get("episodeNumber") == listed_ep), None)
    if listed and listed not in out:
        out = [listed] + out[: n - 1]
    return out


# ---------------------------------------------------------------- the look


def _scan():
    """Finds every anime movie in Movies that belongs to a show, and what to do with it"""
    token, _ = _token()
    if not token:
        raise RuntimeError("Waiting for Ben to open Glowfin once (Tower needs the admin sign-in to read Jellyfin).")
    _load_lists()
    series = _series_by_tvdb()
    radarr = _radarr_by_tmdb()
    with _lock:
        keep = set(map(str, _state.get("keep", [])))
        moves = dict(_state.get("moves", {}))
        picks = dict(_state.get("picks", {}))
        started = _state.get("started") or time.time()
    ready, pick, waiting = [], [], []
    for it in _jf_movies(token):
        tmdb = str((it.get("ProviderIds") or {}).get("Tmdb") or "")
        if not tmdb.isdigit() or int(tmdb) not in _lists["movies"] or tmdb in keep:
            continue
        if tmdb in moves and moves[tmdb].get("state") in ("moved", "checked", "mismatch"):
            continue  # Jellyfin hasn't noticed the move yet
        local = _local(it.get("Path"))
        if not local or not os.path.isfile(local):
            continue
        r = radarr.get(int(tmdb)) or {}
        movie = {
            "title": r.get("title") or it.get("Name"),
            "originalTitle": r.get("originalTitle") or it.get("OriginalTitle"),
            "alternateTitles": r.get("alternateTitles") or [],
            "inCinemas": r.get("inCinemas"),
            "physicalRelease": r.get("physicalRelease"),
            "digitalRelease": r.get("digitalRelease"),
            "premiereDate": it.get("PremiereDate"),
            "year": r.get("year") or it.get("ProductionYear"),
        }
        entries = _lists["movies"][int(tmdb)]
        owned = [(e, series[e["tvdb"]]) for e in entries if e["tvdb"] in series]
        base = {
            "tmdb": tmdb,
            "movie": movie["title"],
            "file": local,
            "radarr": r.get("id"),
            "added": _day(it.get("DateCreated")) or 0,
            "new": (_day(it.get("DateCreated")) or 0) > started,
        }
        if not owned:
            waiting.append({**base, "show": entries[0]["name"], "tvdb": entries[0]["tvdb"]})
            continue
        entry, show = owned[0]
        eps = _episodes(show["id"])
        specials = [e for e in eps if e.get("seasonNumber") == 0]
        chosen = picks.get(tmdb)
        if chosen and int(chosen.get("tvdb", 0)) in series:
            show = series[int(chosen["tvdb"])]
            eps = _episodes(show["id"])
            specials = [e for e in eps if e.get("seasonNumber") == 0]
            ep = next((e for e in specials if e.get("episodeNumber") == int(chosen["ep"])), None)
            how = "sure" if ep else "ask"
        else:
            ep, how = _match(movie, specials, entry.get("ep"))
        row = {**base, "show": show.get("title"), "tvdb": show.get("tvdbId"), "series": show["id"]}
        if how != "sure" or ep is None:
            row["choices"] = [
                {"ep": e.get("episodeNumber"), "title": e.get("title") or f"Special {e.get('episodeNumber')}"}
                for e in _candidates(movie, specials, entry.get("ep"))
            ]
            pick.append(row)
            continue
        _, where = _placement(ep, eps)
        row.update({"ep": ep.get("episodeNumber"), "ep_id": ep.get("id"), "ep_title": ep.get("title"), "where": where, "has_file": bool(ep.get("hasFile"))})
        ready.append(row)
    return ready, pick, waiting


# ---------------------------------------------------------------- moving


def _nfo(ep, eps, show_title):
    tags, _ = _placement(ep, eps)

    def esc(t):
        return str(t or "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    lines = [
        '<?xml version="1.0" encoding="utf-8" standalone="yes"?>',
        "<episodedetails>",
        f"  <title>{esc(ep.get('title'))}</title>",
        f"  <showtitle>{esc(show_title)}</showtitle>",
        "  <season>0</season>",
        f"  <episode>{int(ep.get('episodeNumber') or 0)}</episode>",
    ]
    if ep.get("airDate"):
        lines += [f"  <aired>{esc(ep['airDate'])}</aired>", f"  <premiered>{esc(ep['airDate'])}</premiered>"]
    if ep.get("overview"):
        lines.append(f"  <plot>{esc(ep['overview'])}</plot>")
    if ep.get("tvdbId"):
        lines.append(f'  <uniqueid type="tvdb" default="true">{int(ep["tvdbId"])}</uniqueid>')
    for k, v in tags.items():
        lines.append(f"  <{k}>{int(v)}</{k}>")
    lines.append("</episodedetails>")
    return "\n".join(lines) + "\n"


def _specials_folder(show):
    try:
        naming = _cached("sonarr", "naming", 3600, lambda: _arr("sonarr", "GET", "/api/v3/config/naming") or {})
        f = naming.get("specialsFolderFormat") or "Specials"
        return f if "{" not in f else "Specials"
    except Exception:  # noqa: BLE001
        return "Specials"


def _move_one(row, token, why):
    """Moves one movie into its show's Specials. Returns words for the card."""
    series = next((s for s in _series_all() if s.get("id") == row["series"]), None)
    if not series:
        raise RuntimeError(f"Sonarr doesn't have {row['show']} any more.")
    show_dir = _local(series.get("path"))
    if not show_dir:
        raise RuntimeError(f"Tower can't see the folder for {row['show']} ({series.get('path')}).")
    src = row["file"]
    if not os.path.isfile(src):
        raise RuntimeError(f"The file for {row['movie']} isn't there any more.")
    if src in _playing_paths(token):
        return f"{row['movie']} is playing right now, so it moves after."
    eps = _episodes(series["id"])
    ep = next((e for e in eps if e.get("id") == row["ep_id"]), None)
    if not ep:
        raise RuntimeError(f"TheTVDB no longer lists that special for {row['show']}.")
    if ep.get("hasFile"):
        return f"{row['show']} already has Specials episode {row['ep']}, so {row['movie']} stays in Movies. Use Keep in Movies or remove one of them."
    folder = os.path.join(show_dir, _specials_folder(series))
    os.makedirs(folder, exist_ok=True)
    stem = _safe_name(f"{series.get('title')} - S00E{int(row['ep']):02d} - {ep.get('title') or row['movie']}")
    src_dir, src_name = os.path.split(src)
    src_stem, ext = os.path.splitext(src_name)
    moved = []
    dst = os.path.join(folder, stem + ext.lower())
    if os.path.exists(dst):
        raise RuntimeError(f"There's already a file called {os.path.basename(dst)} in {row['show']}.")
    shutil.move(src, dst)
    moved.append([src, dst])
    for name in os.listdir(src_dir):
        if name.startswith(src_stem) and name != src_name and os.path.splitext(name)[1].lower() in SIDE - {".nfo"}:
            a = os.path.join(src_dir, name)
            b = os.path.join(folder, stem + name[len(src_stem):])
            if not os.path.exists(b):
                shutil.move(a, b)
                moved.append([a, b])
    nfo = os.path.join(folder, stem + ".nfo")
    with open(nfo + ".tmp", "w", encoding="utf-8") as f:  # crash-safe (Batch list 4, M1)
        f.write(_nfo(ep, eps, series.get("title")))
    os.replace(nfo + ".tmp", nfo)
    _cache.pop(("sonarr-eps", series["id"]), None)
    _cache.pop(("jf", "movies"), None)
    note = {
        "state": "moved",
        "movie": row["movie"],
        "show": row["show"],
        "tvdb": row["tvdb"],
        "tmdb": row["tmdb"],
        "series": series["id"],
        "ep": row["ep"],
        "ep_id": row["ep_id"],
        "ep_title": ep.get("title"),
        "where": row.get("where"),
        "files": moved,
        "nfo": nfo,
        "radarr": row.get("radarr"),
        "added": row.get("added"),
        "keep_date": not row.get("new"),
        "when": time.time(),
        "why": why,
        "tries": 0,
    }
    with _lock:
        _state.setdefault("moves", {})[row["tmdb"]] = note
    _save()
    _after_move(note, token, back=False)
    log(f"moved {row['movie']} into {row['show']} Specials {row['ep']} ({why})")
    return f"Moved {row['movie']} into {row['show']}, {row.get('where') or 'Specials'}."


def _movie_id_now(saved):
    """Gap check S7 (Ben 2026-12-17): the movie's number in whatever app does movies TODAY. A note or row keeps
    the number from when it was written, and Harbor numbers movies differently from Radarr, so an old number
    could point at another movie after the move. Looked up fresh by TMDB id; None when it isn't found."""
    tmdb = saved.get("tmdb")
    try:
        _cache.pop(("radarr", "movies"), None)
        m = _radarr_by_tmdb().get(int(tmdb)) if tmdb else None
    except Exception as e:  # noqa: BLE001
        log(f"couldn't look up {saved.get('movie')} by its TMDB id: {e}")
        return None
    return (m or {}).get("id")


def _show_ids_now(note):
    """Gap check S7, the show side: the show's and episode's numbers in whatever app does shows TODAY, found by
    TheTVDB id and the special's number. Falls back to the saved numbers when the show can't be looked up."""
    sid, eid = note.get("series"), note.get("ep_id")
    try:
        s = _series_by_tvdb().get(note.get("tvdb"))
        if not s or s.get("id") == sid:
            return sid, eid
        sid = s["id"]
        ep = next((e for e in _episodes(sid) if e.get("seasonNumber") == 0 and e.get("episodeNumber") == note.get("ep")), None)
        return sid, (ep or {}).get("id") or eid
    except Exception as e:  # noqa: BLE001
        log(f"couldn't look up {note.get('show')} by its TheTVDB id: {e}")
        return sid, eid


def _after_move(note, token, back):
    """Tells Radarr, Sonarr and Jellyfin about a move"""
    rid = _movie_id_now(note)
    if rid:
        try:
            m = _arr("radarr", "GET", f"/api/v3/movie/{rid}")
            if m:
                m["monitored"] = bool(back)
                _arr("radarr", "PUT", f"/api/v3/movie/{rid}", m)
            _arr("radarr", "POST", "/api/v3/command", {"name": "RefreshMovie", "movieIds": [rid]})
        except Exception as e:  # noqa: BLE001
            log(f"Radarr didn't take the change for {note.get('movie')}: {e}")
    try:
        _arr("sonarr", "POST", "/api/v3/command", {"name": "RescanSeries", "seriesId": _show_ids_now(note)[0]})
    except Exception as e:  # noqa: BLE001
        log(f"Sonarr didn't rescan {note.get('show')}: {e}")
    updates = []
    for a, b in note.get("files", []):
        if os.path.splitext(a)[1].lower() in VIDEO:
            updates += [{"Path": a, "UpdateType": "Deleted" if not back else "Created"}, {"Path": b, "UpdateType": "Created" if not back else "Deleted"}]
    if updates:
        try:
            _jf("POST", "/Library/Media/Updated", token=token, body=json.dumps({"Updates": updates}).encode())
        except Exception as e:  # noqa: BLE001
            log(f"Jellyfin didn't hear about the move: {e}")
    _cache.pop(("radarr", "movies"), None)


def _drop_double(row, token):
    """Ben 2026-11-29: a movie that's in Movies and already in its show's Specials. Radarr deletes the Movies copy
    (only that file) and stops watching for it, so the Specials copy is the one left."""
    if row["file"] in _playing_paths(token):
        return f"{row['movie']} is playing right now. Try again when it's done."
    rid = _movie_id_now(row)
    m = _arr("radarr", "GET", f"/api/v3/movie/{rid}") if rid else None
    mf = (m or {}).get("movieFile") or {}
    if not m or not mf.get("id"):
        raise RuntimeError(f"Radarr doesn't have a file for {row['movie']}, so Glowfin won't touch it.")
    if os.path.normpath(_local(mf.get("path")) or "") != os.path.normpath(row["file"]):
        raise RuntimeError(f"Radarr's file for {row['movie']} isn't the one in Movies, so Glowfin won't touch it.")
    m["monitored"] = False
    _arr("radarr", "PUT", f"/api/v3/movie/{rid}", m)
    _arr("radarr", "DELETE", f"/api/v3/moviefile/{mf['id']}")
    try:
        _jf("POST", "/Library/Media/Updated", token=token, body=json.dumps({"Updates": [{"Path": row["file"], "UpdateType": "Deleted"}]}).encode())
    except Exception as _qe:  # noqa: BLE001
        _quiet.noted("specials:_drop_double", _qe)
    for k in (("radarr", "movies"), ("jf", "movies"), ("filed", "all")):
        _cache.pop(k, None)
    with _lock:
        _view["ready"] = [x for x in _view["ready"] if x["tmdb"] != row["tmdb"]]
    log(f"removed the Movies double of {row['movie']} (kept {row['show']} Special {row['ep']})")
    return f"Removed the Movies copy of {row['movie']}. It stays in {row['show']} as Special {row['ep']}."


def _undo(tmdb, token):
    with _lock:
        note = (_state.get("moves") or {}).get(tmdb)
    if not note:
        return "Glowfin has no note of moving that one."
    for a, b in reversed(note.get("files", [])):
        if os.path.exists(b) and not os.path.exists(a):
            os.makedirs(os.path.dirname(a), exist_ok=True)
            shutil.move(b, a)
    try:
        if note.get("nfo") and os.path.exists(note["nfo"]):
            os.remove(note["nfo"])
    except OSError as _qe:
        _quiet.noted("specials:_undo", _qe)
    _after_move(dict(note, tmdb=note.get("tmdb") or tmdb), token, back=True)
    with _lock:
        _state["moves"].pop(tmdb, None)
        keep = set(_state.get("keep", []))
        keep.add(tmdb)
        _state["keep"] = sorted(keep)
    _save()
    _cache.pop(("jf", "movies"), None)
    log(f"put {note.get('movie')} back in Movies")
    return f"Put {note.get('movie')} back in Movies. It stays there from now on."


# ---------------------------------------------------------------- double check


def _episode_in_jellyfin(note, token):
    note = dict(note)
    note["series"], note["ep_id"] = _show_ids_now(note)
    series = next((s for s in _series_all() if s.get("id") == note["series"]), None)
    if not series:
        return None, "Sonarr doesn't have the show any more."
    show = _jf_show_for(series, token)
    if not show:
        return None, "Jellyfin hasn't found the show yet."
    eps = _jget(f"/Shows/{show['Id']}/Episodes?season=0&Fields=Path,ProviderIds,DateCreated", token).get("Items") or []
    video = next((b for a, b in note.get("files", []) if os.path.splitext(b)[1].lower() in VIDEO), None)
    for e in eps:
        if video and e.get("Path") and os.path.normpath(e["Path"]) == os.path.normpath(video):
            return e, None
    return None, "Jellyfin hasn't found the file in Specials yet."


def _check_moves(token):
    with _lock:
        moves = {k: dict(v) for k, v in (_state.get("moves") or {}).items()}
    changed = False
    for tmdb, note in moves.items():
        if note.get("state") != "moved" or time.time() - note.get("when", 0) < CHECK_AFTER:
            continue
        try:
            item, problem = _episode_in_jellyfin(note, token)
        except Exception as e:  # noqa: BLE001
            item, problem = None, str(e)
        if item is None:
            note["tries"] = note.get("tries", 0) + 1
            if note["tries"] >= CHECK_TRIES:
                note.update({"state": "mismatch", "problem": problem})
            changed = True
        else:
            wrong = []
            if item.get("ParentIndexNumber") not in (0, None):
                wrong.append(f"Jellyfin put it in season {item.get('ParentIndexNumber')} instead of Specials")
            problem = _disagree(item, note["ep"], note.get("ep_title"))
            if problem:
                wrong.append(problem)
            note.update({"state": "mismatch" if wrong else "checked", "problem": "; ".join(wrong), "jf": item.get("Id")})
            if not wrong and note.get("keep_date") and note.get("added") and _arrivals is not None:
                # Movies that were already here keep their first date, so they don't show up as new episodes
                try:
                    _, user = _token()
                    _arrivals._set_date(item["Id"], note["added"], token, user)
                except Exception as _qe:  # noqa: BLE001
                    _quiet.noted("specials:_check_moves", _qe)
            changed = True
        with _lock:
            if tmdb in _state.get("moves", {}):
                _state["moves"][tmdb] = note
    if changed:
        _save()


def _fix(tmdb, token):
    """Writes the TheTVDB note again and asks Jellyfin to read it fresh"""
    with _lock:
        note = dict((_state.get("moves") or {}).get(tmdb) or {})
    if note:
        note["series"], note["ep_id"] = _show_ids_now(note)
        eps = _episodes(note["series"])
        ep = next((e for e in eps if e.get("id") == note.get("ep_id")), None)
        series = next((s for s in _series_all() if s.get("id") == note["series"]), {})
        if ep and note.get("nfo"):
            with open(note["nfo"] + ".tmp", "w", encoding="utf-8") as f:  # crash-safe (Batch list 4, M1)
                f.write(_nfo(ep, eps, series.get("title")))
            os.replace(note["nfo"] + ".tmp", note["nfo"])
        item_id = note.get("jf")
        if not item_id:
            item, _ = _episode_in_jellyfin(note, token)
            item_id = item and item.get("Id")
        if item_id:
            _refresh_item(item_id, token)
        note.update({"state": "moved", "when": time.time(), "tries": 0, "problem": ""})
        with _lock:
            _state["moves"][tmdb] = note
        _save()
        return f"Asked Jellyfin to read {note.get('movie')} again. Glowfin checks it in a few minutes."
    with _lock:
        bad = dict((_state.get("weekly") or {}).get("bad", {}).get(tmdb) or {})
    if bad:
        if bad.get("nfo_text") and bad.get("nfo"):
            with open(bad["nfo"] + ".tmp", "w", encoding="utf-8") as f:  # crash-safe (Batch list 4, M1)
                f.write(bad["nfo_text"])
            os.replace(bad["nfo"] + ".tmp", bad["nfo"])
        _refresh_item(bad["jf"], token)
        with _lock:
            _state["weekly"]["bad"].pop(tmdb, None)
        _save()
        return f"Asked Jellyfin to read {bad.get('show')} special {bad.get('ep')} again."
    return "That one is already fixed."


def _refresh_item(item_id, token):
    q = urllib.parse.urlencode({"MetadataRefreshMode": "FullRefresh", "ImageRefreshMode": "Default", "ReplaceAllMetadata": "true", "ReplaceAllImages": "false"})
    _jf("POST", f"/Items/{item_id}/Refresh?{q}", token=token, body=b"")


def weekly(token=None):
    """Every anime show's specials: does Jellyfin agree with TheTVDB? (also ones filed by hand)"""
    token = token or _token()[0]
    if not token or not _arr_ready():
        return
    _load_lists()
    bad = {}
    for tvdb, s in _series_by_tvdb().items():
        if tvdb not in _lists["shows"]:
            continue
        eps = [e for e in _episodes(s["id"]) if e.get("seasonNumber") == 0 and e.get("hasFile")]
        if not eps:
            continue
        show = _jf_show_for(s, token)
        if not show:
            continue
        try:
            jeps = _jget(f"/Shows/{show['Id']}/Episodes?season=0&Fields=Path", token).get("Items") or []
        except Exception:  # noqa: BLE001
            continue
        files = {}
        try:
            for f in _arr("sonarr", "GET", f"/api/v3/episodefile?seriesId={s['id']}") or []:
                files[f.get("id")] = _local(f.get("path"))
        except Exception as _qe:  # noqa: BLE001
            _quiet.noted("specials:weekly", _qe)
        for ep in eps:
            path = files.get(ep.get("episodeFileId"))
            j = next((x for x in jeps if path and x.get("Path") and os.path.normpath(x["Path"]) == os.path.normpath(path)), None)
            if not j:
                continue
            problem = _disagree(j, ep.get("episodeNumber"), ep.get("title"))
            if problem:
                key = f"w{tvdb}-{ep.get('episodeNumber')}"
                bad[key] = {
                    "show": s.get("title"),
                    "ep": ep.get("episodeNumber"),
                    "tvdb_title": ep.get("title"),
                    "jf_title": j.get("Name"),
                    "jf_number": j.get("IndexNumber"),
                    "problem": problem,
                    "jf": j["Id"],
                    "nfo": os.path.splitext(path)[0] + ".nfo",
                    "nfo_text": _nfo(ep, _episodes(s["id"]), s.get("title")),
                }
    with _lock:
        _state["weekly"] = {"when": time.time(), "bad": bad}
    _save()
    log(f"weekly check: {len(bad)} specials where Jellyfin and TheTVDB disagree")


# ---------------------------------------------------------------- missing pieces


def _anilist(ids):
    """AniList entries (format and relations) for a few AniList numbers, kept a week"""
    ids = sorted({int(i) for i in ids if i})
    if not ids:
        return {}

    def fetch():
        q = """query($ids:[Int]){Page(perPage:50){media(id_in:$ids,type:ANIME){id format episodes duration
          title{romaji english} relations{edges{relationType node{id format title{romaji english}}}}}}}"""
        body = json.dumps({"query": q, "variables": {"ids": ids[:50]}}).encode()
        raw = _get_url(ANILIST_URL, timeout=30, data=body, headers={"Content-Type": "application/json", "Accept": "application/json"})
        media = ((json.loads(raw).get("data") or {}).get("Page") or {}).get("media") or []
        return {m["id"]: m for m in media}

    try:
        return _cached("anilist", tuple(ids), WEEK, fetch)
    except Exception as e:  # noqa: BLE001
        log(f"AniList didn't answer ({e})")
        return {}


RELATION_LABEL = {
    "PREQUEL": "canon",
    "SEQUEL": "canon",
    "PARENT": "canon",
    "SIDE_STORY": "mixed",
    "SUMMARY": "recap",
    "COMPILATION": "recap",
    "SPIN_OFF": "filler",
    "CHARACTER": "filler",
    "OTHER": "filler",
}
RECAP_WORDS = re.compile(r"(?i)\b(recap|digest|compilation|summary|retold|special edition|soushuuhen|総集編)\b")


def _label(entry_anilist, relations, title, runtime):
    if entry_anilist and entry_anilist in relations:
        return relations[entry_anilist]
    if RECAP_WORDS.search(str(title or "")):
        return "recap"
    if runtime and runtime <= 12:
        return "extra"
    return "unsure"


def pieces(tvdb, token=None):
    """Missing pieces for one anime show: its movies and specials, labelled, with what's here"""
    _load_lists()
    tvdb = int(tvdb)
    entries = _lists["shows"].get(tvdb) or []
    if not entries:
        return {"anime": False, "pieces": [], "complete": None}
    s = _series_by_tvdb().get(tvdb)
    eps = _episodes(s["id"]) if s else []
    specials = {e.get("episodeNumber"): e for e in eps if e.get("seasonNumber") == 0}
    main_ids = [(_ids.get(e["anidb"]) or {}).get("anilist") for e in entries if (e.get("season") or 0) >= 1]
    sp_entries = [e for e in entries if e.get("season") == 0]
    sp_ids = [(_ids.get(e["anidb"]) or {}).get("anilist") for e in entries if e.get("season") == 0]
    media = _anilist(main_ids + sp_ids)
    relations = {}
    for m in media.values():
        for edge in (m.get("relations") or {}).get("edges") or []:
            lab = RELATION_LABEL.get(edge.get("relationType"))
            node = edge.get("node") or {}
            if lab and node.get("id") and node["id"] not in relations:
                relations[node["id"]] = lab
    radarr = _radarr_by_tmdb() if _arr_ready() else {}
    token = token or _token()[0]
    in_movies = set()
    if token:
        try:
            in_movies = {str((m.get("ProviderIds") or {}).get("Tmdb") or "") for m in _jf_movies(token)}
        except Exception as _qe:  # noqa: BLE001
            _quiet.noted("specials:pieces", _qe)
    with _lock:
        moved = {k for k, v in (_state.get("moves") or {}).items()}
    out, seen_eps = [], set()
    for e in sp_entries:
        anilist = (_ids.get(e["anidb"]) or {}).get("anilist")
        ep = specials.get(e.get("ep"))
        english = ((media.get(anilist) or {}).get("title") or {}).get("english") if anilist else None
        title = (ep or {}).get("title") or english or e["name"]
        kind = "movie" if e.get("tmdb") else "special"
        have = bool(ep and ep.get("hasFile")) or (e.get("tmdb") and (str(e["tmdb"]) in in_movies or str(e["tmdb"]) in moved))
        r = radarr.get(e.get("tmdb")) if e.get("tmdb") else None
        tvdb_eps = [(ep or {}).get("episodeNumber")] if ep else []
        seen_eps.update(tvdb_eps)
        _, where = _placement(ep, eps) if ep else ({}, "")
        out.append(
            {
                "kind": kind,
                "title": title,
                "ep": (ep or {}).get("episodeNumber"),
                "ep_id": (ep or {}).get("id"),
                "tmdb": e.get("tmdb"),
                "label": _label(anilist, relations, title, (ep or {}).get("runtime")),
                "have": bool(have),
                "coming": bool(r and r.get("monitored") and not r.get("hasFile")) or bool(ep and ep.get("monitored") and not ep.get("hasFile") and s),
                "aired": (ep or {}).get("airDate") or "",
                "where": where,
            }
        )
    for n, ep in specials.items():
        if n in seen_eps:
            continue
        _, where = _placement(ep, eps)
        out.append(
            {
                "kind": "special",
                "title": ep.get("title") or f"Special {n}",
                "ep": n,
                "ep_id": ep.get("id"),
                "tmdb": None,
                "label": _label(None, relations, ep.get("title"), ep.get("runtime")),
                "have": bool(ep.get("hasFile")),
                "coming": bool(ep.get("monitored") and not ep.get("hasFile")),
                "aired": ep.get("airDate") or "",
                "where": where,
            }
        )
    out.sort(key=lambda p: (p["ep"] is None, p["ep"] or 0, p["title"]))
    for p in out:
        p["label_words"] = LABEL_WORDS[p["label"]]
        p["shown"] = p["label"] in SHOWN_LABELS
    needed = [p for p in out if p["label"] in ("canon", "mixed")]
    return {
        "anime": True,
        "show": (s or {}).get("title") or entries[0]["name"],
        "here": bool(s),
        "pieces": out,
        "missing": sum(1 for p in out if p["shown"] and not p["have"]),
        "complete": bool(needed) and all(p["have"] for p in needed),
        "sources": "TheTVDB (through Sonarr), AniList, Anime Filler List",
    }


def _radarr_defaults():
    """Quality and folder for a new anime movie: the same as most anime movies already in Radarr"""
    movies = _radarr_by_tmdb()
    anime = [m for t, m in movies.items() if t in _lists["movies"]] or list(movies.values())
    prof, roots = {}, {}
    for m in anime:
        prof[m.get("qualityProfileId")] = prof.get(m.get("qualityProfileId"), 0) + 1
        root = os.path.dirname(str(m.get("path") or "").rstrip("/"))
        roots[root] = roots.get(root, 0) + 1
    profile = max(prof, key=prof.get) if prof else None
    root = max(roots, key=roots.get) if roots else None
    if not profile:
        profile = ((_arr("radarr", "GET", "/api/v3/qualityprofile") or [{}])[0]).get("id")
    if not root:
        root = ((_arr("radarr", "GET", "/api/v3/rootfolder") or [{}])[0]).get("path")
    return profile, root


def get_piece(tmdb=None, ep_id=None, why="asked"):
    """Asks Radarr (a movie) or Sonarr (a special) to get one missing piece"""
    if not _arr_ready():
        raise RuntimeError("Sonarr and Radarr aren't connected to the helper yet.")
    if tmdb:
        tmdb = int(tmdb)
        have = _radarr_by_tmdb().get(tmdb)
        if have:
            have["monitored"] = True
            _arr("radarr", "PUT", f"/api/v3/movie/{have['id']}", have)
            _arr("radarr", "POST", "/api/v3/command", {"name": "MoviesSearch", "movieIds": [have["id"]]})
            with _lock:
                _state["keep"] = [k for k in _state.get("keep", []) if k != str(tmdb)]
            _save()
            return f"Looking for {have.get('title')} again."
        found = _arr("radarr", "GET", f"/api/v3/movie/lookup/tmdb?tmdbId={tmdb}")
        found = found[0] if isinstance(found, list) and found else found
        if not found:
            raise RuntimeError("Radarr couldn't find that movie.")
        profile, root = _radarr_defaults()
        body = {
            **found,
            "qualityProfileId": profile,
            "rootFolderPath": root,
            "monitored": True,
            "minimumAvailability": "released",
            "addOptions": {"searchForMovie": True},
        }
        _arr("radarr", "POST", "/api/v3/movie", body)
        _cache.pop(("radarr", "movies"), None)
        log(f"asked Radarr for {found.get('title')} ({why})")
        return f"Getting {found.get('title')}. It goes into its show by itself when it arrives."
    if ep_id:
        _arr("sonarr", "PUT", "/api/v3/episode/monitor", {"episodeIds": [int(ep_id)], "monitored": True})
        _arr("sonarr", "POST", "/api/v3/command", {"name": "EpisodeSearch", "episodeIds": [int(ep_id)]})
        _cache.clear()
        return "Getting that special."
    raise RuntimeError("Nothing to get.")


def get_all(tvdb):
    info = pieces(tvdb)
    said = []
    for p in info["pieces"]:
        if p["label"] in ("canon", "mixed") and not p["have"] and not p["coming"]:
            try:
                get_piece(p.get("tmdb"), None if p.get("tmdb") else p.get("ep_id"))
                said.append(p["title"])
            except Exception as e:  # noqa: BLE001
                log(f"couldn't get {p['title']}: {e}")
    return f"Getting {len(said)}: {', '.join(said)}." if said else "Nothing canon or mixed is missing."


def _heads_up():
    """New canon or mixed movies for shows that are here go on Radarr's list (only ones that showed up after this started)"""
    with _lock:
        known = set(_state.get("known_movies") or [])
        first = not known
    series = _series_by_tvdb()
    fresh = []
    for tmdb, entries in _lists["movies"].items():
        if str(tmdb) in known:
            continue
        known.add(str(tmdb))
        if first:
            continue
        if any(e["tvdb"] in series for e in entries):
            fresh.append((tmdb, entries[0]))
    for tmdb, e in fresh:
        try:
            info = pieces(e["tvdb"])
            p = next((x for x in info["pieces"] if x.get("tmdb") == tmdb), None)
            if p and p["label"] in ("canon", "mixed") and not p["have"] and tmdb not in _radarr_by_tmdb():
                get_piece(tmdb, why="new movie for a show you have")
                with _lock:
                    _state.setdefault("heads_up", []).append({"tmdb": tmdb, "title": p["title"], "show": info["show"], "when": time.time()})
                    del _state["heads_up"][:-20]
        except Exception as ex:  # noqa: BLE001
            log(f"heads-up for {e['name']} didn't work: {ex}")
    with _lock:
        _state["known_movies"] = sorted(known)
    _save()


# ---------------------------------------------------------------- filler labels for regular episodes (Anime Filler List)


AFL_KIND = {"manga_canon": "canon", "anime_canon": "canon", "mixed_canon/filler": "mixed", "filler": "filler"}


def _afl_index():
    def fetch():
        html = _get_url(AFL_URL + "/shows", timeout=30).decode("utf-8", "replace")
        return {m.group(2).strip(): m.group(1) for m in re.finditer(r'href="/shows/([a-z0-9-]+)"[^>]*>([^<]+)</a>', html)}

    return _cached("afl", "index", WEEK, fetch)


def filler(tvdb):
    """{'1x5': 'filler', ...} for a show's regular episodes, from Anime Filler List (empty when it isn't listed)"""
    s = _series_by_tvdb().get(int(tvdb))
    if not s:
        return {}
    names = [s.get("title")] + [t.get("title") for t in s.get("alternateTitles") or []]

    def fetch():
        index = _afl_index()
        best, slug = 0.0, None
        for name in names:
            for shown, sl in index.items():
                score = difflib.SequenceMatcher(None, _norm(name), _norm(shown)).ratio()
                if score > best:
                    best, slug = score, sl
        if not slug or best < 0.85:
            return {}
        html = _get_url(f"{AFL_URL}/shows/{slug}", timeout=30).decode("utf-8", "replace")
        kinds = {}
        for row in re.finditer(r'<tr class="([a-z_/]+)[^"]*">(.*?)</tr>', html, re.S):
            num = re.search(r'class="Number">\s*(\d+)', row.group(2))
            kind = AFL_KIND.get(row.group(1))
            if num and kind:
                kinds[int(num.group(1))] = kind
        return {"slug": slug, "kinds": kinds}

    try:
        got = _cached("afl-show", int(tvdb), WEEK, fetch)
    except Exception as e:  # noqa: BLE001
        log(f"Anime Filler List didn't answer ({e})")
        return {}
    if not got:
        return {}
    regular = sorted((e for e in _episodes(s["id"]) if (e.get("seasonNumber") or 0) > 0), key=lambda e: (e["seasonNumber"], e["episodeNumber"]))
    out = {}
    for i, e in enumerate(regular, start=1):
        n = e.get("absoluteEpisodeNumber") or i
        kind = got["kinds"].get(n)
        if kind:
            out[f"{e['seasonNumber']}x{e['episodeNumber']}"] = kind
    return out


# ---------------------------------------------------------------- the loop


def check():
    """One look: double check earlier moves, find what can move, move the new ones"""
    if not _arr_ready():
        with _lock:
            _view["problem"] = "Sonarr and Radarr aren't connected to the helper yet. Run the Glowfin setup command once."
        return
    token, _ = _token()
    with _lock:
        _status["busy"] = True
    try:
        if token:
            _check_moves(token)
        ready, pick, waiting = _scan()
        with _lock:
            first = not _state.get("started")
            if first:
                _state["started"] = time.time()
        if first:
            ready = [{**r, "new": False} for r in ready]
            _save()
        said = []
        for r in ready:
            if r.get("new") and not r.get("has_file"):
                try:
                    said.append(_move_one(r, token, "arrived"))
                except Exception as e:  # noqa: BLE001
                    log(f"couldn't move {r['movie']}: {e}")
        if said:
            ready, pick, waiting = _scan()
        try:
            _heads_up()
        except Exception as e:  # noqa: BLE001
            log(f"heads-up look didn't work: {e}")
        with _lock:
            _view.update({"ready": ready, "pick": pick, "waiting": waiting, "last": time.time(), "problem": None})
            last_week = (_state.get("weekly") or {}).get("when") or 0
        if token and time.time() - last_week > WEEK:
            weekly(token)
    except Exception as e:  # noqa: BLE001
        with _lock:
            _view["problem"] = str(e)
        log(f"look didn't work: {e}")
    finally:
        with _lock:
            _status["busy"] = False


def _loop():
    time.sleep(90)
    while True:
        try:
            check()
        except Exception as e:  # noqa: BLE001
            log(f"loop: {e}")
        _wake.wait(EVERY)
        _wake.clear()


def start(jellyfin_call, admin, tools=None, arrivals=None):
    """Called once by the helper when it starts"""
    global _jf, _admin, _tools, _arrivals, _dir
    _jf, _admin, _tools, _arrivals = jellyfin_call, admin, tools, arrivals
    _dir = _pick_dir()
    with _lock:
        _state.clear()
        _state.update(_read("state.json", {}) or {})
        # Older checks also flagged specials whose title matched but whose number didn't: drop those false alarms
        bad = (_state.get("weekly") or {}).get("bad") or {}
        for key in [k for k, b in bad.items() if b.get("tvdb_title") and _alike(b.get("jf_title"), b.get("tvdb_title")) >= 0.6]:
            bad.pop(key, None)
        for note in (_state.get("moves") or {}).values():
            if note.get("state") == "mismatch" and str(note.get("problem") or "").startswith("Jellyfin numbers it") and "calls" not in str(note.get("problem")):
                note.update({"state": "moved", "tries": 0})
    threading.Thread(target=_loop, name="specials", daemon=True).start()
    log(f"ready (notes in {_dir})")


# ---------------------------------------------------------------- Server page card (Server > Tools > Library)


def card():
    with _lock:
        v = {k: list(x) if isinstance(x, list) else x for k, x in _view.items()}
        moves = dict(_state.get("moves") or {})
        weekly_bad = dict((_state.get("weekly") or {}).get("bad") or {})
        heads = list(_state.get("heads_up") or [])
    rows = []
    for r in v["pick"]:
        acts = [{"label": f"Special {c['ep']}: {c['title']}"[:60], "do": f"pick:{r['tmdb']}:{r['tvdb']}:{c['ep']}"} for c in r.get("choices", []) if c.get("ep") is not None]
        acts.append({"label": "Keep in Movies", "do": f"keep:{r['tmdb']}"})
        rows.append({"light": "warn", "t": f"{r['movie']}: which special in {r['show']}?", "s": "TheTVDB has no clear match, so Glowfin won't guess. Pick one, or keep it in Movies.", "acts": acts})
    for tmdb, n in moves.items():
        if n.get("state") == "mismatch":
            rows.append({"light": "bad", "t": f"{n['movie']} in {n['show']}: Jellyfin doesn't agree with TheTVDB", "s": n.get("problem") or "", "acts": [{"label": "Fix it", "do": f"fix:{tmdb}"}, {"label": "Put back in Movies", "do": f"undo:{tmdb}"}]})
    for key, b in list(weekly_bad.items())[:15]:
        rows.append({"light": "bad", "t": f"{b['show']} special {b['ep']}: Jellyfin doesn't agree with TheTVDB", "s": b.get("problem") or f"TheTVDB says special {b['ep']} is \"{b['tvdb_title']}\".", "acts": [{"label": "Fix it", "do": f"fix:{key}"}]})
    for r in v["ready"]:
        if r.get("has_file"):
            rows.append({"light": "warn", "t": f"{r['movie']} is in Movies and in {r['show']} Specials", "s": f"Special {r['ep']} already has a file, so the Movies copy is a double. Remove it to keep only the Specials copy.", "acts": [{"label": "Remove the Movies copy", "do": f"double:{r['tmdb']}", "ask": f"Remove {r['movie']} from Movies? The copy in {r['show']} Specials stays."}, {"label": "Keep in Movies", "do": f"keep:{r['tmdb']}"}]})
        else:
            rows.append({"light": "warn", "t": f"{r['movie']} → {r['show']}", "s": f"Specials episode {r['ep']} on TheTVDB ({r.get('ep_title') or ''}), {r.get('where') or ''}".strip(" ,"), "acts": [{"label": "Move", "do": f"move:{r['tmdb']}"}, {"label": "Keep in Movies", "do": f"keep:{r['tmdb']}"}]})
    for h in heads[-5:]:
        rows.append({"light": "ok", "t": f"New movie for {h['show']}: {h['title']}", "s": "On Radarr's list. It goes into the show by itself when it arrives.", "acts": []})
    for r in v["waiting"][:10]:
        rows.append({"light": "off", "t": f"{r['movie']} waits for its show", "s": f"It belongs to {r['show']}. It moves by itself when the show is on Tower.", "acts": [{"label": "Keep in Movies", "do": f"keep:{r['tmdb']}"}]})
    done = sorted(((k, n) for k, n in moves.items() if n.get("state") in ("moved", "checked")), key=lambda x: -x[1].get("when", 0))
    for tmdb, n in done[:10]:
        rows.append({"light": "ok" if n["state"] == "checked" else "off", "t": f"{n['movie']} is in {n['show']}", "s": ("Checked in Jellyfin. " if n["state"] == "checked" else "Checking Jellyfin… ") + f"Special {n['ep']}, {n.get('where') or ''}".rstrip(", "), "acts": [{"label": "Put back in Movies", "do": f"undo:{tmdb}"}]})
    movable = [r for r in v["ready"] if not r.get("has_file")]
    bad = sum(1 for r in rows if r["light"] == "bad")
    if v.get("problem"):
        level, headline, reason = "bad", "Can't check anime movies right now", v["problem"]
    elif movable or v["pick"]:
        level = "warn"
        headline = f"{len(movable)} anime movie{'s' if len(movable) != 1 else ''} can go into {'their shows' if len(movable) != 1 else 'its show'}" if movable else "A movie needs you to pick its special"
        reason = "Nothing is deleted. Files are only moved and renamed, and each one can be put back."
    elif bad:
        level, headline, reason = "bad", f"{bad} special{'s' if bad != 1 else ''} where Jellyfin and TheTVDB disagree", "Fix it asks Jellyfin to read TheTVDB's name and number again."
    else:
        level, headline, reason = "ok", "Every anime movie is in its show", "New ones move by themselves when they arrive."
    acts = []
    if movable:
        acts.append({"label": f"Move all {len(movable)}", "do": "moveall"})
    acts.append({"label": "Check now", "do": "check"})
    return {
        "title": "Anime movies into their shows",
        "intro": "Anime movies that belong to a show go into its Specials, at the spot TheTVDB gives them, so they play in story order.",
        "level": level,
        "headline": headline,
        "reason": reason,
        "acts": acts,
        "rows": rows,
    }


def card_do(do):
    token, _ = _token()
    if not token:
        return "Open Glowfin once as Ben first, so Tower can read Jellyfin."
    with _lock:
        ready = list(_view["ready"])
        pick = list(_view["pick"])
    if do == "check":
        _wake.set()
        return "Checking now."
    if do == "moveall":
        said, problems = 0, []
        for r in ready:
            if r.get("has_file"):
                continue
            try:
                _move_one(r, token, "Move all")
                said += 1
            except Exception as e:  # noqa: BLE001
                problems.append(f"{r['movie']}: {e}")
        _wake.set()
        return f"Moved {said}." + (f" Didn't move: {'; '.join(problems)}" if problems else "")
    kind, _, rest = do.partition(":")
    if kind == "move":
        r = next((x for x in ready if x["tmdb"] == rest), None)
        if not r:
            return "That one already moved, or isn't in Movies any more."
        msg = _move_one(r, token, "Move")
        _wake.set()
        return msg
    if kind == "keep":
        with _lock:
            keep = set(_state.get("keep", []))
            keep.add(rest)
            _state["keep"] = sorted(keep)
            _view["ready"] = [x for x in _view["ready"] if x["tmdb"] != rest]
            _view["pick"] = [x for x in _view["pick"] if x["tmdb"] != rest]
            _view["waiting"] = [x for x in _view["waiting"] if x["tmdb"] != rest]
        _save()
        return "It stays in Movies."
    if kind == "pick":
        tmdb, tvdb, ep = rest.split(":")
        with _lock:
            _state.setdefault("picks", {})[tmdb] = {"tvdb": int(tvdb), "ep": int(ep)}
        _save()
        r = next((x for x in pick if x["tmdb"] == tmdb), None)
        if r:
            ready2, _, _ = _scan()
            r2 = next((x for x in ready2 if x["tmdb"] == tmdb), None)
            if r2 and not r2.get("has_file"):
                return _move_one(r2, token, "picked")
        _wake.set()
        return "Got it. It moves on the next look."
    if kind == "undo":
        msg = _undo(rest, token)
        _wake.set()
        return msg
    if kind == "fix":
        return _fix(rest, token)
    if kind == "double":
        r = next((x for x in ready if x["tmdb"] == rest and x.get("has_file")), None)
        if not r:
            return "That double is already gone."
        msg = _drop_double(r, token)
        _wake.set()
        return msg
    return "Glowfin didn't understand that button."


# ---------------------------------------------------------------- for the apps (anyone signed in)



# ---------------------------------------------------------------- watch order (Ben 2026-11-28)
# The whole franchise of an anime in the order to watch: every show, season, movie and special, with what's
# here, what's on its way and what's missing. AniList says how the pieces connect; the Fribb anime list turns
# each AniList number into TheTVDB / TMDB numbers so Sonarr, Radarr and Jellyfin can say what's here.

FRANCHISE_FOLLOW = {"PREQUEL", "SEQUEL", "PARENT", "SIDE_STORY", "ALTERNATIVE", "SPIN_OFF", "SUMMARY", "COMPILATION", "CONTAINS"}
FRANCHISE_MAX = 60  # pieces; stops a walk across a huge universe (Gundam) from running forever
FORMAT_WORDS = {
    "TV": "Show",
    "TV_SHORT": "Short show",
    "MOVIE": "Movie",
    "SPECIAL": "Special",
    "OVA": "OVA",
    "ONA": "Web show",
    "MUSIC": "Music video",
}


def _anilist_walk(root):
    """Every anime linked to `root` on AniList (sequels, side stories, retellings, spin-offs), kept a day"""

    def fetch():
        q = """query($ids:[Int]){Page(perPage:50){media(id_in:$ids,type:ANIME){id format episodes duration status
          startDate{year month day} title{romaji english} coverImage{large} bannerImage
          relations{edges{relationType node{id type}}}}}}"""
        seen, todo = {}, [int(root)]
        while todo and len(seen) < FRANCHISE_MAX:
            ask, todo = todo[:50], todo[50:]
            body = json.dumps({"query": q, "variables": {"ids": ask}}).encode()
            raw = _get_url(ANILIST_URL, timeout=30, data=body, headers={"Content-Type": "application/json", "Accept": "application/json"})
            media = ((json.loads(raw).get("data") or {}).get("Page") or {}).get("media") or []
            if not media:
                break
            for m in media:
                seen[m["id"]] = m
                for edge in (m.get("relations") or {}).get("edges") or []:
                    node = edge.get("node") or {}
                    nid = node.get("id")
                    if node.get("type") == "ANIME" and edge.get("relationType") in FRANCHISE_FOLLOW and nid not in seen and nid not in todo:
                        todo.append(nid)
        return seen

    return _cached("franchise", int(root), DAY, fetch)


# ---------------------------------------------------------------- MyAnimeList first (Ben 2026-12-02)
# Every anime fact starts at MyAnimeList (through Jikan, its free reader); AniList only fills in when MAL has
# no entry or hasn't answered within 2 seconds. Tower keeps MAL's answers on disk (a week, a day for shows still
# airing), so the app and Harbor never call MAL themselves and a title page never waits on it.

MAL_TYPES = {"tv": "TV", "movie": "MOVIE", "ova": "OVA", "ona": "ONA", "special": "SPECIAL", "tv special": "SPECIAL", "music": "MUSIC", "cm": "MUSIC", "pv": "MUSIC"}
MAL_LINKS = {
    "sequel": "SEQUEL",
    "prequel": "PREQUEL",
    "parent story": "PARENT",
    "full story": "PARENT",
    "side story": "SIDE_STORY",
    "alternative version": "ALTERNATIVE",
    "spin-off": "SPIN_OFF",
    "summary": "SUMMARY",
}
MAL_WAIT = 2.0  # seconds a title page waits for MAL before AniList answers instead
_jikan_gate = threading.Lock()
_jikan_last = [0.0]
_mal_walks = {}  # MAL root -> thread walking it right now


def _jikan(path):
    """One Jikan answer, or None when MAL has no such entry. Spaced to stay under Jikan's 60 a minute.
    Ben 2026-12-15: through benflix_mal.py when it's there, so a Jikan that can't be reached is left alone for a while
    and the official MyAnimeList site answers instead (raises when neither can: AniList answers then)."""
    if _mal is not None:
        try:
            return _mal.get(path.lstrip("/"), 20)
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return None
            raise
    for attempt in range(3):
        with _jikan_gate:
            wait = 1.05 - (time.time() - _jikan_last[0])
            if wait > 0:
                time.sleep(wait)
            _jikan_last[0] = time.time()
        try:
            return json.loads(_get_url(JIKAN_URL + path, timeout=20))
        except urllib.error.HTTPError as e:
            if e.code == 404:
                return None
            if e.code in (429, 500, 502, 503, 504) and attempt < 2:
                time.sleep(3 + attempt * 3)
                continue
            raise
    return None


def _minutes(text):
    """ "24 min per ep" -> 24, "1 hr 47 min" -> 107 """
    text = str(text or "")
    hours = re.search(r"(\d+)\s*hr", text)
    mins = re.search(r"(\d+)\s*min", text)
    total = (int(hours.group(1)) * 60 if hours else 0) + (int(mins.group(1)) if mins else 0)
    return total or None


def _mal_shape(d):
    """A Jikan anime entry in the same shape the watch order reads from AniList"""
    kind = str(d.get("type") or "").lower()
    fmt = MAL_TYPES.get(kind, "SPECIAL")
    mins = _minutes(d.get("duration"))
    if fmt == "TV" and mins and mins < 15:
        fmt = "TV_SHORT"
    english = d.get("title_english") or next((t.get("title") for t in d.get("titles") or [] if t.get("type") == "English"), None)
    status = str(d.get("status") or "").lower()
    start = ((d.get("aired") or {}).get("prop") or {}).get("from") or {}
    jpg = (d.get("images") or {}).get("jpg") or {}
    edges = []
    for group in d.get("relations") or []:
        rel = MAL_LINKS.get(str(group.get("relation") or "").strip().lower(), "OTHER")
        for e in group.get("entry") or []:
            if e.get("mal_id"):
                edges.append({"relationType": rel, "node": {"id": int(e["mal_id"]), "type": "ANIME" if e.get("type") == "anime" else "MANGA"}})
    return {
        "id": int(d["mal_id"]),
        "format": fmt,
        "episodes": d.get("episodes"),
        "duration": mins,
        "status": "NOT_YET_RELEASED" if "not yet" in status else ("RELEASING" if "airing" in status and "finished" not in status else "FINISHED"),
        "startDate": {"year": start.get("year"), "month": start.get("month"), "day": start.get("day")},
        "title": {"romaji": d.get("title"), "english": english, "native": d.get("title_japanese")},
        "coverImage": {"large": jpg.get("large_image_url") or jpg.get("image_url")},
        "bannerImage": None,
        "score": d.get("score"),
        "relations": {"edges": edges},
        # Ben 2026-12-08: MyAnimeList's age rating, shortened ("R+"), for Requests title pages
        "age": _mal_age(d.get("rating")),
    }


_MAL_AGES = {"G": "G", "PG": "PG", "PG-13": "PG-13", "R": "R 17+", "R+": "R+", "RX": "Rx"}


def _mal_age(text):
    """ "R+ - Mild Nudity" -> "R+", "R - 17+ (violence & profanity)" -> "R 17+", "" when MyAnimeList has none """
    return _MAL_AGES.get(str(text or "").split(" - ")[0].strip().upper(), "")


def _mal_entry(mal_id, need_age=False):
    """One MAL anime, from Tower's saved copy when it's fresh enough, otherwise from Jikan (then saved)"""
    name = f"mal/anime-{int(mal_id)}.json"
    saved = _read(name)
    # need_age: a copy saved before age ratings were kept is looked up again (only for the title page's age)
    if saved and saved.get("m") and (not need_age or "age" in saved["m"]):
        age = time.time() - (saved.get("at") or 0)
        if age < (DAY if saved["m"].get("status") == "RELEASING" else WEEK):
            return saved["m"]
    try:
        raw = _jikan(f"/anime/{int(mal_id)}/full")
    except Exception as e:  # noqa: BLE001
        log(f"MyAnimeList didn't answer for {mal_id} ({e})")
        return (saved or {}).get("m")
    data = (raw or {}).get("data")
    if not data:
        return (saved or {}).get("m")
    m = _mal_shape(data)
    if _dir:
        os.makedirs(os.path.join(_dir, "mal"), exist_ok=True)
    _write(name, {"at": time.time(), "m": m})
    return m


def _mal_walk_now(root):
    """Every anime linked to `root` on MAL (sequels, side stories, retellings, spin-offs). Slow: Jikan is spaced."""
    seen, todo = {}, [int(root)]
    while todo and len(seen) < FRANCHISE_MAX:
        nid = todo.pop(0)
        m = _mal_entry(nid)
        if not m:
            if nid == int(root):
                return {}
            continue
        seen[nid] = m
        for edge in m["relations"]["edges"]:
            node = edge["node"]
            if node["type"] == "ANIME" and edge["relationType"] in FRANCHISE_FOLLOW and node["id"] not in seen and node["id"] not in todo:
                todo.append(node["id"])
    return seen


def _mal_walk(root, wait=MAL_WAIT):
    """The MAL franchise of `root` from Tower's saved copy, or a fresh walk if it finishes within `wait` seconds.
    A walk that takes longer carries on in the background and is saved, so the next look gets MAL."""
    root = int(root)
    name = f"mal/walk-{root}.json"
    saved = _read(name)
    if saved and saved.get("ids") and time.time() - (saved.get("at") or 0) < DAY:
        media = {}
        for i in saved["ids"]:
            m = (_read(f"mal/anime-{int(i)}.json") or {}).get("m")
            if m:
                media[int(i)] = m
        if root in media:
            return media
    result = {}

    def walk():
        try:
            media = _mal_walk_now(root)
            if media:
                _write(name, {"at": time.time(), "ids": sorted(media)})
            result["media"] = media
        except Exception as e:  # noqa: BLE001
            log(f"MyAnimeList walk from {root} stopped ({e})")
        finally:
            with _lock:
                _mal_walks.pop(root, None)

    with _lock:
        t = _mal_walks.get(root)
        if t is None:
            t = threading.Thread(target=walk, name=f"mal-{root}", daemon=True)
            _mal_walks[root] = t
            t.start()
    t.join(wait)
    return result.get("media") or None


def mal_info(mal_id):
    """One anime's MAL facts (English name, score, cover) for the app and Harbor: GET /api/specials/mal?id="""
    m = _mal_entry(mal_id)
    if not m:
        return None
    return {
        "mal": m["id"],
        "title": m["title"].get("english") or m["title"].get("romaji") or "",
        "japanese": m["title"].get("native") or m["title"].get("romaji") or "",
        "score": m.get("score"),
        "cover": m["coverImage"].get("large") or "",
        "kind": FORMAT_WORDS.get(m["format"], "Special"),
        "year": m["startDate"].get("year"),
        "age": m.get("age") or "",
    }


def age_for(query):
    """GET /api/specials/age?tmdb=123&kind=tv (or ?mal= / ?anilist=) -> {"mal": n, "age": "R+"} for a Requests title
    page (Ben 2026-12-08: MyAnimeList's age rating first); {"age": ""} when it isn't an anime MyAnimeList knows"""
    root = _root_for(query)
    mal = (root or {}).get("mal")
    if not mal:
        return {"mal": None, "age": ""}
    m = _mal_entry(mal, need_age=True)
    return {"mal": int(mal), "age": (m or {}).get("age") or ""}


def _edges(m):
    return [(e.get("relationType"), (e.get("node") or {}).get("id")) for e in (m.get("relations") or {}).get("edges") or []]


def _when(m):
    d = m.get("startDate") or {}
    return (d.get("year") or 9999, d.get("month") or 13, d.get("day") or 32)


def _franchise_order(media, root):
    """Puts the pieces in watch order: the main story by date, then retellings, then spin-offs.
    Pieces joined by sequel/prequel links form a run; the run holding the root's earliest show is the story."""
    ids = set(media)
    group = {i: i for i in ids}

    def top(i):
        while group[i] != i:
            group[i] = group[group[i]]
            i = group[i]
        return i

    for i, m in media.items():
        for rel, other in _edges(m):
            if rel in ("SEQUEL", "PREQUEL") and other in ids:
                group[top(i)] = top(other)
    runs = {}
    for i in ids:
        runs.setdefault(top(i), []).append(i)

    def has_show(run):
        return any(media[i].get("format") in ("TV", "TV_SHORT") and (media[i].get("episodes") or 0) >= 8 for i in run)

    # The story run: the one holding the root, unless the root's run is a retelling with no show of its own
    main = top(int(root)) if int(root) in ids else None
    if main is None or not has_show(runs[main]):
        shows = [r for r in runs if has_show(runs[r])]
        if shows:
            main = min(shows, key=lambda r: min(_when(media[i]) for i in runs[r]))
    story_runs = {main} if main is not None else set()
    kind_of = {}
    # A run linked to the story by a spin-off link is a spin-off; one linked as an alternative with a show of
    # its own continues the story (Steins;Gate 0 after 23β); other alternatives are retellings (SAO Progressive)
    changed = True
    while changed:
        changed = False
        for r, run in runs.items():
            if r in story_runs or r in kind_of:
                continue
            rels = set()
            for i in run:
                for rel, other in _edges(media[i]):
                    if other in ids and top(other) in story_runs:
                        rels.add(rel)
                for j in ids:
                    if top(j) in story_runs:
                        for rel, other in _edges(media[j]):
                            if other == i:
                                rels.add({"PARENT": "SIDE_STORY", "SPIN_OFF": "SPIN_OFF"}.get(rel, rel))
            if not rels:
                continue
            if "SPIN_OFF" in rels:
                kind_of[r] = "spinoff"
            elif "ALTERNATIVE" in rels:
                if has_show(run):
                    story_runs.add(r)
                    changed = True
                else:
                    kind_of[r] = "retelling"
            elif rels & {"SUMMARY", "COMPILATION"}:
                kind_of[r] = "skip"
            else:
                kind_of[r] = "side"
    # Sequels of spin-offs and retellings (GGO II, Scherzo) went in their run already; anything left is a spin-off
    for r in runs:
        if r not in story_runs and r not in kind_of:
            kind_of[r] = "spinoff"
    out = []
    for i, m in media.items():
        r = top(i)
        fmt = m.get("format") or ""
        short = (m.get("duration") or 0) and (m.get("duration") or 0) <= 12 and fmt not in ("TV", "TV_SHORT")
        title = ((m.get("title") or {}).get("english") or (m.get("title") or {}).get("romaji") or "").strip()
        recap = bool(RECAP_WORDS.search(title))
        if fmt == "MUSIC":
            continue
        if r in story_runs:
            part = "story"
            # Extra Edition-style specials in the middle of the story are mostly a recap with a little new bit
            tag = "skip" if (short or recap) else ("nice" if fmt == "SPECIAL" else "story")
        else:
            part = {"spinoff": "spinoff", "retelling": "side", "skip": "story", "side": "story"}[kind_of[r]]
            if kind_of[r] == "side":
                # Side stories of the story: movies and shows count, short or extra episodes are nice to have
                tag = "skip" if (short or recap) else ("story" if fmt in ("MOVIE", "TV") else "nice")
            elif kind_of[r] == "skip":
                tag = "skip"
            else:
                tag = "skip" if short else ("retelling" if kind_of[r] == "retelling" else "spinoff")
        out.append({"id": i, "part": part, "tag": tag, "m": m})
    rank = {"story": 0, "side": 1, "spinoff": 2}
    out.sort(key=lambda p: (rank[p["part"]], _when(p["m"]), p["id"]))
    return out


def _root_for(query):
    """Where to start: {"mal": n, "anilist": n} (either may be None), from ?mal=, ?anilist=, ?tmdb=&kind=tv|movie or ?tvdb="""
    _load_lists()
    one = lambda k: (query.get(k) or [""])[0]  # noqa: E731

    def both(row):
        return {"mal": row.get("mal"), "anilist": row.get("anilist")} if row else None

    if one("mal").isdigit():
        mal = int(one("mal"))
        return {"mal": mal, "anilist": (_fribb["mal"].get(mal) or {}).get("anilist")}
    if one("anilist").isdigit():
        anilist = int(one("anilist"))
        return {"mal": (_fribb["anilist"].get(anilist) or {}).get("mal"), "anilist": anilist}
    rows = []
    if one("tmdb").isdigit():
        tmdb = int(one("tmdb"))
        kind = one("kind")
        if kind != "movie":
            rows = _fribb["tv"].get(tmdb) or []
        if not rows and kind != "tv":
            rows = _fribb["movie"].get(tmdb) or []
        if not rows and kind != "tv":
            # Movies the Fribb list doesn't know: the anime lists say which AniDB entry, then MAL / AniList
            for e in _lists["movies"].get(tmdb) or []:
                known = _ids.get(e["anidb"]) or {}
                if known.get("mal") or known.get("anilist"):
                    return {"mal": known.get("mal"), "anilist": known.get("anilist")}
    if not rows and one("tvdb").isdigit():
        rows = _fribb["tvdb"].get(int(one("tvdb"))) or []
    if not rows:
        return None
    # The first season, if the show is split over several entries
    rows = sorted(rows, key=lambda r: (r.get("tmdb_season") in (None, 0), r.get("tmdb_season") or 99, r.get("tvdb_season") or 99))
    return both(rows[0])


def _piece_state(row, fmt, token, in_movies, radarr, series, eps_for):
    """Here / some / coming / missing / unknown, plus what Ask should send, for one AniList entry"""
    if not row:
        return {"state": "unknown", "ask": None}
    movie = row.get("tmdb_movie")
    tvdb, season = row.get("tvdb"), row.get("tvdb_season")
    if not movie and fmt == "MOVIE" and tvdb:
        movie = next((e.get("tmdb") for e in _lists["shows"].get(tvdb) or [] if e.get("anidb") == row.get("anidb") and e.get("tmdb")), None)
    if movie and (fmt == "MOVIE" or not row.get("tmdb_tv")):
        r = radarr.get(movie)
        with _lock:
            moved = str(movie) in (_state.get("moves") or {})
        if str(movie) in in_movies or moved or (r and r.get("hasFile")) or str(movie) in _filed(token):
            return {"state": "here", "ask": None}
        if r and r.get("monitored"):
            return {"state": "coming", "ask": None}
        return {"state": "missing", "ask": {"kind": "movie", "tmdb": movie}}
    s = series.get(tvdb) if tvdb else None
    if season == 0:
        # A special inside the show's Specials: find its TheTVDB number through the anime lists
        ep_no = None
        for e in _lists["shows"].get(tvdb) or []:
            if e.get("anidb") == row.get("anidb") and e.get("season") == 0:
                ep_no = e.get("ep")
        ep = None
        if s and ep_no:
            ep = next((e for e in eps_for(s["id"]) if e.get("seasonNumber") == 0 and e.get("episodeNumber") == ep_no), None)
        if ep and ep.get("hasFile"):
            return {"state": "here", "ask": None}
        if ep and ep.get("monitored"):
            return {"state": "coming", "ask": None}
        if ep:
            return {"state": "missing", "ask": {"kind": "special", "episode_id": ep.get("id")}}
        return {"state": "missing", "ask": None, "why": "Ask for the show first, then its specials can be asked for."}
    if tvdb and season:
        sea = next((x for x in (s or {}).get("seasons") or [] if x.get("seasonNumber") == season), None)
        st = (sea or {}).get("statistics") or {}
        files, total = st.get("episodeFileCount") or 0, st.get("episodeCount") or st.get("totalEpisodeCount") or 0
        if sea and files and files >= total:
            return {"state": "here", "ask": None}
        if sea and sea.get("monitored"):
            return {"state": "coming" if not files else "some", "ask": None}
        ask = {"kind": "tv", "tmdb": row["tmdb_tv"], "season": row.get("tmdb_season") or season} if row.get("tmdb_tv") else None
        return {"state": "some" if files else "missing", "ask": ask}
    if row.get("tmdb_tv"):
        return {"state": "missing", "ask": {"kind": "tv", "tmdb": row["tmdb_tv"], "season": row.get("tmdb_season") or 1}}
    return {"state": "unknown", "ask": None}


def _special_by_name(m, ordered, p, series, key="anilist"):
    """An OVA or special the number lists don't know: look for it by name in the Specials of the nearest show"""
    names = [x for x in ((m.get("title") or {}).get("english"), (m.get("title") or {}).get("romaji")) if x]
    near = []
    at = ordered.index(p)
    for q in ordered[at::-1] + ordered[at + 1 :]:
        row = _fribb[key].get(q["id"])
        if row and row.get("tvdb") and row["tvdb"] not in near:
            near.append(row["tvdb"])
    for tvdb in near[:2]:
        s = series.get(tvdb)
        if not s:
            continue
        best, score = None, 0.0
        for ep in _episodes(s["id"]):
            if ep.get("seasonNumber") != 0 or len(_norm(ep.get("title"))) < 6:
                continue
            got = max(_alike(n, ep.get("title")) for n in names)
            if got > score:
                best, score = ep, got
        if best and score >= 0.8:
            if best.get("hasFile"):
                return {"state": "here", "ask": None}
            if best.get("monitored"):
                return {"state": "coming", "ask": None}
            return {"state": "missing", "ask": {"kind": "special", "episode_id": best.get("id")}}
    if near and not any(series.get(t) for t in near[:2]):
        return {"state": "missing", "ask": None, "why": "Ask for the show first, then its specials can be asked for."}
    return None


def franchise(root, token=None):
    """The whole franchise of one anime, in watch order, with what's here"""
    _load_lists()
    if not isinstance(root, dict):
        root = {"anilist": int(root), "mal": (_fribb["anilist"].get(int(root)) or {}).get("mal")}
    # MyAnimeList first; AniList when MAL has no entry or is still being read (its walk carries on and is saved)
    media, key = None, "mal"
    if root.get("mal"):
        media = _mal_walk(root["mal"])
    if not media and root.get("anilist"):
        key = "anilist"
        try:
            media = _anilist_walk(root["anilist"])
        except Exception as e:  # noqa: BLE001
            log(f"AniList didn't answer either ({e})")
            media = None
    if not media:
        building = bool(root.get("mal")) and root["mal"] in _mal_walks
        return {"anime": bool(building), "building": building, "pieces": []}
    root_id = int(root[key])
    ordered = _franchise_order(media, root_id)
    ready = _arr_ready()
    radarr = _radarr_by_tmdb() if ready else {}
    series = _series_by_tvdb() if ready else {}
    token = token or _token()[0]
    in_movies = set()
    if token:
        try:
            in_movies = {str((m.get("ProviderIds") or {}).get("Tmdb") or "") for m in _jf_movies(token)}
        except Exception as _qe:  # noqa: BLE001
            _quiet.noted("specials:franchise", _qe)
    today = datetime.now(timezone.utc)
    now = (today.year, today.month, today.day)
    out = []
    for p in ordered:
        m = p["m"]
        fmt = m.get("format") or ""
        row = _fribb[key].get(p["id"])
        st = _piece_state(row, fmt, token, in_movies, radarr, series, _episodes)
        if st["state"] == "unknown" and fmt not in ("TV", "TV_SHORT"):
            st = _special_by_name(m, ordered, p, series, key) or st
        out_yet = m.get("status") not in ("NOT_YET_RELEASED",) and _when(m) <= now
        if not out_yet and st["state"] != "here":
            st = {"state": "soon", "ask": st.get("ask") if st.get("ask") and st["ask"]["kind"] != "special" else None}
        title = (m.get("title") or {}).get("english") or (m.get("title") or {}).get("romaji") or ""
        eps, mins = m.get("episodes"), m.get("duration")
        if fmt == "MOVIE":
            size = f"{mins // 60} h {mins % 60} min" if mins and mins >= 60 else (f"{mins} min" if mins else "")
        elif eps and eps > 1:
            size = f"{eps} episodes"
        else:
            size = f"{mins} min" if mins else ""
        year = (m.get("startDate") or {}).get("year")
        out.append(
            {
                "anilist": p["id"] if key == "anilist" else ((row or {}).get("anilist") or 0),
                "mal": p["id"] if key == "mal" else ((row or {}).get("mal") or 0),
                "title": title,
                "japanese": (m.get("title") or {}).get("native") or (m.get("title") or {}).get("romaji") or "",
                "kind": FORMAT_WORDS.get(fmt, "Special"),
                "format": fmt,
                "year": year,
                "size": size,
                "part": p["part"],  # story / side / spinoff
                "tag": p["tag"],  # story / nice / retelling / spinoff / skip
                "state": st["state"],  # here / some / coming / missing / soon / unknown
                "ask": st.get("ask"),
                "why": st.get("why") or "",
                "image": m.get("bannerImage") or ((m.get("coverImage") or {}).get("large")) or "",
                "poster": (m.get("coverImage") or {}).get("large") or "",
                "tmdb": (row or {}).get("tmdb_movie") if fmt == "MOVIE" else (row or {}).get("tmdb_tv"),
                "tvdb": (row or {}).get("tvdb"),
                "season": (row or {}).get("tvdb_season"),
                "root": p["id"] == root_id,
            }
        )
    # "Watch after": the story piece before each one
    last = None
    for piece in out:
        if piece["part"] == "story" and piece["tag"] != "skip":
            piece["after"] = last or ""
            last = piece["title"]
        else:
            piece["after"] = ""
    story = [x for x in out if x["tag"] in ("story",)]
    return {
        "anime": True,
        "name": next((x["title"] for x in out if x["part"] == "story" and x["format"] in ("TV", "TV_SHORT")), out[0]["title"] if out else ""),
        "pieces": out,
        "story_missing": sum(1 for x in story if x["state"] == "missing" and x["ask"]),
        "source": "MyAnimeList" if key == "mal" else "AniList",
        "sources": ("MyAnimeList" if key == "mal" else "AniList") + " (how the pieces connect), Fribb anime list (TheTVDB / TMDB numbers), Sonarr, Radarr, Jellyfin",
    }


def _tvdb_for(query):
    tvdb = (query.get("tvdb") or [""])[0]
    if tvdb.isdigit():
        return int(tvdb)
    tmdb = (query.get("tmdb") or [""])[0]
    if tmdb.isdigit():
        for s in _series_all():
            if str(s.get("tmdbId") or "") == tmdb:
                return s.get("tvdbId")
        raw_path = os.path.join(_dir, "anime-list-master.xml") if _dir else None
        if raw_path and os.path.exists(raw_path):
            for a in ET.parse(raw_path).iter("anime"):
                if a.get("tmdbtv") == tmdb and (a.get("tvdbid") or "").isdigit():
                    return int(a.get("tvdbid"))
    return None


def route(method, path, query, read_json, is_admin, is_kids):
    """GET /api/specials/show?tvdb=|tmdb=, GET /api/specials/franchise?tmdb=&kind=|tvdb=|anilist=, POST /api/specials/get, GET /api/specials/moved. Returns (status, answer)."""
    try:
        if method == "GET" and path == "/api/specials/moved":
            with _lock:
                moves = _state.get("moves") or {}
                keep = list(_state.get("keep", []))
            items = {k: v for k, v in _filed().items() if k not in keep}
            return 200, {"tmdb": sorted(set(moves.keys()) | set(items.keys())), "items": items, "keep": keep}
        if method == "GET" and path == "/api/specials/franchise":
            root = _root_for(query)
            if not root:
                return 200, {"anime": False, "pieces": []}
            info = franchise(root)
            info["can_get"] = not is_kids
            if is_kids:
                for x in info["pieces"]:
                    x["ask"] = None
            return 200, info
        if method == "GET" and path == "/api/specials/age":
            return 200, age_for(query)
        if method == "GET" and path == "/api/specials/mal":
            mal = (query.get("id") or [""])[0]
            info = mal_info(int(mal)) if mal.isdigit() else None
            return (200, info) if info else (404, {"error": "MyAnimeList has no such anime."})
        if method == "GET" and path == "/api/specials/show":
            tvdb = _tvdb_for(query)
            if not tvdb or not _arr_ready():
                return 200, {"anime": False, "pieces": [], "complete": None, "filler": {}}
            info = pieces(tvdb)
            if not info.get("anime"):
                return 200, {**info, "filler": {}}
            info["filler"] = filler(tvdb) if info.get("here") else {}
            info["tvdb"] = tvdb
            info["can_get"] = not is_kids
            return 200, info
        if method == "POST" and path == "/api/specials/get":
            if is_kids:
                return 403, {"error": "Ask a grown-up to get this."}
            body = read_json() or {}
            if body.get("all") and body.get("tvdb"):
                return 200, {"message": get_all(int(body["tvdb"]))}
            return 200, {"message": get_piece(body.get("tmdb"), body.get("episode_id"))}
        if method == "GET" and path == "/api/specials/status":
            with _lock:
                return 200, {**_status, "view": {k: (len(v) if isinstance(v, list) else v) for k, v in _view.items()}, "log": list(_log_lines[-30:])}
    except Exception as e:  # noqa: BLE001
        return 502, {"error": str(e)}
    return 404, {"error": "Not found"}
