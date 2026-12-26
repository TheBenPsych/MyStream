"""
Benflix "only really new things are new" (Ben 2026-11-17).

When Radarr or Sonarr swap a movie or episode for a better copy, Jellyfin sees a brand new file and gives it
today's "date added". Then Recently added, the NEW pills, Home's news and every "new" row on the TVs, phones
and the browser show it again as if it had just arrived. This puts the first date back.

Loaded by benflix-games-helper.py (it sits next to it on Tower).
  * Tower keeps a list of when each movie and each episode FIRST arrived (by its TMDB / IMDb / TVDB number,
    and for episodes the show plus season and episode number), so a new copy can be recognised later.
    The whole library is read into it when the helper starts and again every night.
  * Every few minutes Tower looks at what Jellyfin added lately. When something already had an earlier
    arrival date (from the list, or the first time Radarr or Sonarr brought it in, from their history),
    Tower sets Jellyfin's "date added" back to that first date, the same as editing it by hand in Jellyfin.
    Shows whose episodes were put back are refreshed, so the show's "new episodes" date goes back too.
  * First-time arrivals and brand new episodes are never touched, so they still show as new.

Saves its notes in /skips/arrivals (next to the skip times). Only uses the Python standard library.
"""

import json
import os
import re
import threading
import time
import urllib.parse
from datetime import datetime, timezone

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

_jf = None  # The helper's jellyfin_call(method, path, token=None, body=None) -> (status, bytes, type)
_admin_from_helper = None  # () -> (token, user id) of the admin, known once they've signed in
_tools = None  # benflix_server_tools (Radarr, Sonarr), or None
_dir = None
_lock = threading.RLock()
_first = {}  # key -> earliest arrival (seconds since 1970)
_checked = {}  # item id -> its date added when it was last checked (so each copy is only looked at once)
_arr_cache = {}  # "radarr"/"sonarr" -> (time, {lookup key -> id})
_series_keys = {}  # Jellyfin show id -> its keys
_gone = {}  # key -> when the nightly read first found nothing in the library with it (so a title asked for again is new)
_redone = {}  # item id -> times it was put back again after it was already done (see _later_than_first)
_log_lines = []
_status = {"fixed": 0, "last_check": None, "last_seed": None, "problem": None}

EVERY = 300  # seconds between looks at the newest things
LOOK_BACK = 45 * 86400  # only things Jellyfin added in the last 45 days are checked
SLACK = 6 * 3600  # an earlier date has to be at least this much earlier to count as an upgrade
SEED_EVERY = 86400
GONE_FORGET = 30 * 86400  # a title gone from the library this long, then back, is a new arrival again
REDO_LIMIT = 6  # times one item is put back again after it was already done, before Tower stops trying
NOT_NAMED_YET = 1800  # a movie Jellyfin hasn't matched yet is looked at again for this long before Tower settles


def log(text):
    print("arrivals: " + text, flush=True)
    with _lock:
        _log_lines.append(time.strftime("%Y-%m-%d %H:%M ") + text)
        del _log_lines[:-80]


# ---------- Start up and saving ----------


def _pick_dir():
    for d in (os.environ.get("ARRIVALS_DIR"), "/skips/arrivals", "/tracks/benflix-arrivals"):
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
    path = os.path.join(_dir, name)
    tmp = path + ".tmp"
    with open(tmp, "w") as f:
        json.dump(data, f)
    os.replace(tmp, path)


def _save():
    with _lock:
        first, checked = dict(_first), dict(_checked)
        stats = dict(_status)
        gone = dict(_gone)
    _write("gone.json", gone)
    _write("first-arrivals.json", first)
    _write("checked.json", checked)
    _write("status.json", stats)


def start(jellyfin_call, admin, tools=None):
    """Called once by the helper when it starts. admin() gives (token, user id) of the admin."""
    global _jf, _admin_from_helper, _tools, _dir
    _jf, _admin_from_helper, _tools = jellyfin_call, admin, tools
    _dir = _pick_dir()
    if not _dir:
        log("no folder to save notes in, so upgrades may still show as new")
        return
    with _lock:
        _first.update(_read("first-arrivals.json", {}) or {})
        _checked.update(_read("checked.json", {}) or {})
        _gone.update(_read("gone.json", {}) or {})
        _status.update(_read("status.json", {}) or {})
    threading.Thread(target=_loop, name="arrivals", daemon=True).start()
    log(f"ready ({len(_first)} first arrivals remembered)")


def _admin():
    token, user = (_admin_from_helper() if _admin_from_helper else (None, None)) or (None, None)
    return token, user


# ---------- Small helpers ----------


def _when(iso):
    """Jellyfin / Radarr time text -> seconds since 1970 (0 when there's none)"""
    if not iso:
        return 0
    try:
        text = re.sub(r"(\.\d+)", "", str(iso)).replace("Z", "+00:00")
        if not re.search(r"[+-]\d\d:\d\d$", text):
            text += "+00:00"
        return datetime.fromisoformat(text).timestamp()
    except ValueError:
        return 0


def _iso(seconds):
    return datetime.fromtimestamp(seconds, timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.0000000Z")


def _get(path, token):
    status, data, _ = _jf("GET", path, token=token)
    if status != 200:
        raise RuntimeError(f"Jellyfin answered {status} for {path.split('?')[0]}")
    return json.loads(data or b"null")


def _ids(p):
    """Lower-cased provider ids of an item"""
    return {str(k).lower(): str(v).strip() for k, v in (p or {}).items() if v not in (None, "")}


def _movie_keys(it):
    p = _ids(it.get("ProviderIds"))
    keys = [f"m:{k}:{p[k]}" for k in ("tmdb", "imdb") if p.get(k)]
    if not keys and it.get("Name"):
        keys.append(f"m:name:{it['Name'].strip().lower()}|{it.get('ProductionYear') or ''}")
    return keys


def _show_keys(series_id, token):
    """Keys of a show: its TVDB / TMDB / IMDb numbers, and its Jellyfin id as a last resort"""
    if series_id in _series_keys:
        return _series_keys[series_id]
    keys = [f"s:id:{series_id}"]
    try:
        q = urllib.parse.urlencode({"Ids": series_id, "Fields": "ProviderIds", "EnableImages": "false"})
        items = (_get("/Items?" + q, token) or {}).get("Items") or []
        if items:
            p = _ids(items[0].get("ProviderIds"))
            keys = [f"s:{k}:{p[k]}" for k in ("tvdb", "tmdb", "imdb") if p.get(k)] + keys
    except Exception as _qe:  # noqa: BLE001
        _quiet.noted("arrivals:_show_keys", _qe)
    # (a show Jellyfin hasn't matched yet is asked about again next time, not remembered without its numbers)
    if len(keys) > 1:
        _series_keys[series_id] = keys
    return keys


def _episode_keys(it, token):
    s, e = it.get("ParentIndexNumber"), it.get("IndexNumber")
    if s is None or e is None or not it.get("SeriesId"):
        return []
    return [f"e:{k[2:]}:{s}:{e}" for k in _show_keys(it["SeriesId"], token)]


def _keys(it, token):
    kind = it.get("Type")
    if kind == "Movie":
        return _movie_keys(it)
    if kind == "Episode":
        return _episode_keys(it, token)
    return []


def _earliest(keys):
    with _lock:
        dates = [_first[k] for k in keys if k in _first]
    return min(dates) if dates else 0


def _remember(keys, when):
    if not when:
        return
    with _lock:
        for k in keys:
            if k not in _first or when < _first[k]:
                _first[k] = when


def _back_after_long(keys):
    """Deep check 2026-11-29: first dates were kept for good, so a movie deleted long ago and asked for again got
    its old date back and never showed in Recently added. When everything Tower knew it by has been gone from the
    library for a month or more, the old date is forgotten and it's a new arrival. Returns True when that happened."""
    now = time.time()
    with _lock:
        known = [k for k in keys if k in _first]
        if not known or not all(k in _gone and now - _gone[k] > GONE_FORGET for k in known):
            return False
        for k in known:
            _first.pop(k, None)
            _gone.pop(k, None)
    return True


def _real(it):
    """A real file (not a missing episode Jellyfin only knows about)"""
    return it.get("LocationType") != "Virtual" and not it.get("IsMissing") and it.get("DateCreated")


# ---------- Reading the whole library (so later upgrades can be recognised) ----------


def seed(token):
    """Remembers the date added of every movie and episode in the library"""
    start_at, page, n = 0, 1000, 0
    present = set()
    while True:
        q = urllib.parse.urlencode(
            {
                "IncludeItemTypes": "Movie,Episode",
                "Recursive": "true",
                "Fields": "ProviderIds,DateCreated",
                "EnableImages": "false",
                "EnableUserData": "false",
                "IsMissing": "false",
                "StartIndex": str(start_at),
                "Limit": str(page),
            }
        )
        items = (_get("/Items?" + q, token) or {}).get("Items") or []
        for it in items:
            if _real(it):
                keys = _keys(it, token)
                present.update(keys)
                _remember(keys, _when(it.get("DateCreated")))
                n += 1
        if len(items) < page:
            break
        start_at += page
    with _lock:
        _status["last_seed"] = int(time.time())
        if n:
            # What's in the library tonight, and what Tower remembers that isn't (see _back_after_long)
            now = time.time()
            for k in _first:
                if k in present:
                    _gone.pop(k, None)
                else:
                    _gone.setdefault(k, now)
            for k in [k for k in _gone if k not in _first]:
                del _gone[k]
    log(f"read the whole library ({n} movies and episodes)")


# ---------- Radarr and Sonarr history: when did this first arrive? ----------


def _arr(app, path):
    if _tools is None or not _tools.arr_ready(app):
        return None
    return _tools._arr(app, "GET", path, timeout=60)


def _arr_index(app):
    """Radarr: TMDB/IMDb number -> movie id. Sonarr: TVDB/TMDB/IMDb number -> show id. Kept for an hour."""
    got = _arr_cache.get(app)
    if got and time.time() - got[0] < 3600:
        return got[1]
    index = {}
    for e in _arr(app, "/api/v3/movie" if app == "radarr" else "/api/v3/series") or []:
        for k in ("tmdbId", "imdbId", "tvdbId"):
            v = e.get(k)
            if v not in (None, "", 0):
                index[f"{k[:4].lower()}:{v}"] = e.get("id")
    _arr_cache[app] = (time.time(), index)
    return index


def _first_import(records):
    """Earliest "imported" date in a list of Radarr / Sonarr history records"""
    dates = [_when(r.get("date")) for r in records or [] if str(r.get("eventType", "")).lower() in ("downloadfolderimported", "3")]
    dates = [d for d in dates if d]
    return min(dates) if dates else 0


def _movie_first_import(it):
    index = _arr_index("radarr")
    if not index:
        return 0
    p = _ids(it.get("ProviderIds"))
    movie_id = index.get(f"tmdb:{p.get('tmdb')}") or index.get(f"imdb:{p.get('imdb')}")
    if not movie_id:
        return 0
    data = _arr("radarr", f"/api/v3/history/movie?movieId={movie_id}&eventType=3")
    return _first_import(data if isinstance(data, list) else (data or {}).get("records"))


def _show_imports(series_id, token, wanted):
    """{(season, episode): first import date} for one show, from Sonarr's history"""
    index = _arr_index("sonarr")
    if not index:
        return {}
    show = None
    for k in _show_keys(series_id, token):
        kind, _, value = k[2:].partition(":")
        show = index.get(f"{kind[:4]}:{value}")
        if show:
            break
    if not show:
        return {}
    out = {}
    for season in sorted(wanted):
        data = _arr("sonarr", f"/api/v3/history/series?seriesId={show}&seasonNumber={season}&eventType=3&includeEpisode=true")
        for r in data if isinstance(data, list) else (data or {}).get("records") or []:
            ep = r.get("episode") or {}
            d = _when(r.get("date"))
            key = (ep.get("seasonNumber"), ep.get("episodeNumber"))
            if d and key[1] is not None and (key not in out or d < out[key]):
                out[key] = d
    return out


# ---------- Putting the first date back ----------


def _set_date(item_id, when, token, user):
    """Sets Jellyfin's "date added" of one item, the same way Jellyfin's own Edit metadata page does"""
    full = None
    for path in (f"/Items/{item_id}?userId={user}", f"/Users/{user}/Items/{item_id}"):
        try:
            full = _get(path, token)
            break
        except Exception:  # noqa: BLE001
            continue
    if not full or not full.get("Id"):
        return False
    full["DateCreated"] = _iso(when)
    status, _, _ = _jf("POST", f"/Items/{item_id}", token=token, body=json.dumps(full).encode())
    return status in (200, 204)


def _refresh(item_id, token):
    """Lets Jellyfin work out a show's (or season's) "newest episode" date again from its episodes"""
    q = urllib.parse.urlencode(
        {"Recursive": "false", "MetadataRefreshMode": "Default", "ImageRefreshMode": "Default", "ReplaceAllMetadata": "false", "ReplaceAllImages": "false"}
    )
    try:
        _jf("POST", f"/Items/{item_id}/Refresh?{q}", token=token, body=b"")
    except Exception as _qe:  # noqa: BLE001
        _quiet.noted("arrivals:_refresh", _qe)


def _newest(token, kind, cut):
    """Every movie (or episode) Jellyfin added since `cut`, newest first, a page at a time.

    Movies and episodes are read apart so a night of the shrinker redoing hundreds of episodes can't push
    upgraded movies out of the list before they're looked at (the old single list of 400 could)."""
    out, start_at, page = [], 0, 300
    for _ in range(40):
        q = urllib.parse.urlencode(
            {
                "IncludeItemTypes": kind,
                "Recursive": "true",
                "SortBy": "DateCreated",
                "SortOrder": "Descending",
                "StartIndex": str(start_at),
                "Limit": str(page),
                "Fields": "ProviderIds,DateCreated",
                "EnableImages": "false",
                "EnableUserData": "false",
                "IsMissing": "false",
            }
        )
        items = (_get("/Items?" + q, token) or {}).get("Items") or []
        for it in items:
            added = _when(it.get("DateCreated"))
            if added and added < cut:
                return out
            if _real(it):
                out.append((it, added))
        if len(items) < page:
            break
        start_at += page
    return out


def _later_than_first(it, added, token):
    """True when Tower remembers this movie or episode arriving well before Jellyfin's date added for it"""
    try:
        first = _earliest(_keys(it, token))
    except Exception:  # noqa: BLE001
        return False
    if not first or first >= added - SLACK:
        return False
    with _lock:
        n = _redone.get(it["Id"], 0)
        if n >= REDO_LIMIT:
            return False  # Jellyfin keeps changing it back: leave it rather than fight forever (it's in the log)
        _redone[it["Id"]] = n + 1
        if n + 1 == REDO_LIMIT:
            log(f"{it.get('Name')}: Jellyfin keeps changing its date added back, so Tower stopped putting it back")
    return True


def _date_now(item_id, token, user):
    """Jellyfin's "date added" of one item right now (0 when it can't be read)"""
    for path in (f"/Items/{item_id}?userId={user}", f"/Users/{user}/Items/{item_id}"):
        try:
            return _when((_get(path, token) or {}).get("DateCreated"))
        except Exception:  # noqa: BLE001
            continue
    return 0


def check(token, user):
    """Looks at what Jellyfin added lately and puts the first date back on anything that was only a better copy"""
    cut = time.time() - LOOK_BACK
    fresh = []
    for kind in ("Movie", "Episode"):
        for it, added in _newest(token, kind, cut):
            with _lock:
                done = abs(_checked.get(it["Id"], 0) - added) < 1
            # 2026-12-01 (Ben: old titles back in Recently added): something already looked at is looked at again
            # whenever Tower knows an earlier first date for it. That catches a movie Jellyfin hadn't put a name to
            # yet when it was first looked at (it was never looked at again once it had one), and a date Jellyfin
            # put back to "today" later (a rescan or refresh) after Tower had fixed it.
            if done and not _later_than_first(it, added, token):
                continue
            fresh.append((it, added))
    if not fresh:
        return 0

    # Sonarr history, one look per show and season with new copies
    wanted = {}
    for it, _ in fresh:
        if it.get("Type") == "Episode" and it.get("SeriesId") and it.get("ParentIndexNumber") is not None:
            wanted.setdefault(it["SeriesId"], set()).add(it["ParentIndexNumber"])
    imports = {}
    for sid, seasons in wanted.items():
        try:
            imports[sid] = _show_imports(sid, token, seasons)
        except Exception as e:  # noqa: BLE001
            imports[sid] = None
            log(f"couldn't read Sonarr's history: {getattr(e, 'message', e)}")

    fixed, refresh = 0, set()
    for it, added in fresh:
        keys = _keys(it, token)
        # Deep check 2026-11-29: a movie looked at in the moments before Jellyfin worked out which movie it is has
        # no numbers yet. Tower saw nothing earlier, marked it done and never looked again. Now it waits.
        if it.get("Type") == "Movie" and not _ids(it.get("ProviderIds")) and time.time() - added < NOT_NAMED_YET:
            continue
        if it.get("Type") == "Episode" and not keys:
            if time.time() - added < NOT_NAMED_YET:
                continue
        returned = _back_after_long(keys)
        first = _earliest(keys)
        try:
            if returned:
                history = 0  # Radarr and Sonarr still remember the copy from long ago: that's the old one
            elif it.get("Type") == "Movie":
                history = _movie_first_import(it)
            else:
                history = (imports.get(it.get("SeriesId")) or {}).get((it.get("ParentIndexNumber"), it.get("IndexNumber")), 0)
        except Exception as e:  # noqa: BLE001
            history = 0
            unsure = True
            log(f"couldn't read Radarr's history: {getattr(e, 'message', e)}")
        else:
            unsure = False
        if it.get("Type") == "Episode" and imports.get(it.get("SeriesId")) is None and not returned:
            unsure = True
        best = min([d for d in (first, history) if d] or [added])
        final = added
        if best < added - SLACK:
            # Only counts once Jellyfin really kept the old date (it's read back); otherwise it's tried again next time
            if _set_date(it["Id"], best, token, user) and abs(_date_now(it["Id"], token, user) - best) < 120:
                final = best
                fixed += 1
                name = f"{it.get('SeriesName')} S{it.get('ParentIndexNumber')}E{it.get('IndexNumber')}" if it.get("Type") == "Episode" else it.get("Name")
                log(f"{name}: better copy, kept its first date {time.strftime('%Y-%m-%d', time.gmtime(best))}")
                if it.get("SeriesId"):
                    refresh.add(it["SeriesId"])
                    if it.get("SeasonId"):
                        refresh.add(it["SeasonId"])
            else:
                _retry(it, best)
                continue
        elif unsure and not first and _tries(it["Id"]) < 3:
            # Radarr / Sonarr couldn't be asked and nothing earlier is known yet: look again next time
            continue
        _remember(keys, final)
        with _lock:
            _checked[it["Id"]] = final
    for item_id in refresh:
        _refresh(item_id, token)
    with _lock:
        _status["fixed"] = int(_status.get("fixed") or 0) + fixed
        # Forget checks of things that are long gone from the newest list
        if len(_checked) > 20000:
            for k in sorted(_checked, key=_checked.get)[: len(_checked) - 16000]:
                del _checked[k]
    return fixed


_attempts = {}  # item id -> how many times it was looked at without an answer


def _tries(item_id):
    with _lock:
        _attempts[item_id] = _attempts.get(item_id, 0) + 1
        return _attempts[item_id] - 1


def _retry(it, best):
    """Jellyfin didn't keep the first date: try again next time, and give up (loudly) after a few goes"""
    if _tries(it["Id"]) >= 3:
        log(f"{it.get('Name')}: Jellyfin wouldn't keep its first date {time.strftime('%Y-%m-%d', time.gmtime(best))}")
        with _lock:
            _checked[it["Id"]] = _when(it.get("DateCreated"))


_wake = threading.Event()


def nudge(paths=()):
    """Harbor just put a file in (fixer 12): tell Jellyfin to look at it now, and look at Jellyfin's newest things
    in a minute and a half instead of waiting for the next 5-minute round."""
    token, _ = _admin()
    if token and _jf and paths:
        try:
            _jf("POST", "/Library/Media/Updated", token=token, body=json.dumps({"Updates": [{"Path": p, "UpdateType": "Modified"} for p in paths]}).encode())
        except Exception as e:  # noqa: BLE001
            log(f"couldn't tell Jellyfin about a new file: {e}")
    t = threading.Timer(90, _wake.set)
    t.daemon = True
    t.start()


def _loop():
    time.sleep(45)
    while True:
        try:
            token, user = _admin()
        except Exception as e:  # noqa: BLE001 - Jellyfin may be restarting: look again next time
            _quiet.noted("arrivals:_loop", e)
            token = user = None
        if token and user:
            try:
                last_seed = _status.get("last_seed") or 0
                if not _first or time.time() - last_seed > SEED_EVERY:
                    seed(token)
                check(token, user)
                with _lock:
                    _status.update(last_check=int(time.time()), problem=None)
            except Exception as e:  # noqa: BLE001
                with _lock:
                    _status["problem"] = str(getattr(e, "message", e))
                log(f"problem: {_status['problem']}")
            try:
                _save()
            except OSError as _qe:
                _quiet.noted("arrivals:_loop", _qe)
        _wake.wait(EVERY)
        _wake.clear()


def status():
    """For the Server page (admin only): how it's going"""
    with _lock:
        return {**_status, "remembered": len(_first), "log": list(_log_lines[-30:])}
