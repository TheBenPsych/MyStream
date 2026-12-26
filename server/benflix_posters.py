"""
Benflix posters: helps the Server page's "Fix posters" tool.

Loaded by benflix-games-helper.py (it sits next to it on Tower). Two jobs:
  * Finds blurry posters: asks Jellyfin how big each movie, show, season and collection poster is and
    lists the ones narrower than 500 pixels. It remembers what it already measured, so only new or
    changed posters are measured again.
  * Fills in missing pictures at night (Ben's pick: only ones that are missing, never replacing one):
    a missing poster, season poster, background or title logo gets the best English one Jellyfin can
    find online (TMDB, TheTVDB or Fanart.tv, whichever plugins are on).

It never contacts ThePosterDB (its rules don't allow programs to search or copy from it).

Saves its notes in /skips/posters (next to the skip times).
"""

import json
import os
import threading
import time
import urllib.parse

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

_jf = None  # The helper's jellyfin_call(method, path, token=None, body=None) -> (status, bytes, type)
_tools = None  # benflix_server_tools (Sonarr, Radarr), or None
_admin_from_helper = None  # () -> (token, user id) of the admin, known once they've signed in
_dir = None
_lock = threading.RLock()
_log_lines = []
_measuring = threading.Event()
_filling = threading.Event()

SMALL = 500  # posters narrower than this look soft on a TV
FILL_PER_NIGHT = 300
# Display preferences the TV / phone app and the web version share for the poster tools
PREFS_ID = "benflix-posters"
PREFS_CLIENT = "Wholphin"


class PosterError(Exception):
    def __init__(self, status, message):
        super().__init__(message)
        self.status = status
        self.message = message


def log(text):
    line = time.strftime("%H:%M:%S ") + text
    print("posters: " + text, flush=True)
    with _lock:
        _log_lines.append(line)
        del _log_lines[:-40]


def _pick_dir():
    for d in (os.environ.get("POSTERS_DIR"), "/skips/posters", "/tracks/benflix-posters"):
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


def start(jellyfin_call, admin, tools=None):
    """Called once by the helper when it starts. admin() gives (token, user id) of the admin."""
    global _jf, _admin_from_helper, _dir, _tools
    _jf, _admin_from_helper, _tools = jellyfin_call, admin, tools
    _dir = _pick_dir()
    if not _dir:
        log("no folder to save notes in, so the night-time poster fill is off")
        return
    threading.Thread(target=_nightly, name="posters-nightly", daemon=True).start()
    threading.Thread(target=_prewarm_loop, name="posters-prewarm", daemon=True).start()
    if _tools is not None:
        threading.Thread(target=_arr_match_loop, name="posters-arr-match", daemon=True).start()
    log(f"ready (saving in {_dir})")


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


def remember_admin(token, user_id):
    if not _dir or not token:
        return
    saved = _read("admin.json", {}) or {}
    if saved.get("token") != token:
        _write("admin.json", {"token": token, "user": user_id})


def _admin():
    token, user = (_admin_from_helper() if _admin_from_helper else (None, None)) or (None, None)
    if not token:
        saved = _read("admin.json", {}) or {}
        token, user = saved.get("token"), saved.get("user")
    return token, user


def _get(path):
    token = _admin()[0]
    if not token:
        raise PosterError(503, "Tower needs the main profile to sign in on Glowfin once first.")
    status, data, _ = _jf("GET", path, token=token)
    if status != 200:
        raise PosterError(502, f"Jellyfin answered with an error ({status}).")
    try:
        return json.loads(data or b"null")
    except ValueError:
        raise PosterError(502, "Jellyfin sent something the helper didn't understand.")


def _post(path):
    token = _admin()[0]
    if not token:
        raise PosterError(503, "Tower needs the main profile to sign in on Glowfin once first.")
    status, _, _ = _jf("POST", path, token=token, body=b"")
    return 200 <= status < 300


def _iso(seconds):
    return time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(seconds))


def _everything():
    """Every movie, show, season and collection with its picture tags"""
    _, user = _admin()
    q = urllib.parse.urlencode(
        {
            "IncludeItemTypes": "Movie,Series,Season,BoxSet",
            "Recursive": "true",
            "Fields": "PrimaryImageAspectRatio",
            "EnableImageTypes": "Primary,Backdrop,Logo",
            "EnableUserData": "false",
            "userId": user or "",
        }
    )
    return (_get("/Items?" + q) or {}).get("Items") or []


def _left_alone():
    """Titles Ben pressed "Leave it" on in the fixer (kept in his display preferences)"""
    _, user = _admin()
    try:
        q = urllib.parse.urlencode({"userId": user or "", "client": PREFS_CLIENT})
        prefs = _get(f"/DisplayPreferences/{PREFS_ID}?{q}") or {}
        text = (prefs.get("CustomPrefs") or {}).get("skip") or ""
        return set(x for x in text.split(",") if x)
    except PosterError:
        return set()


# ---------- Blurry posters ----------


def _measure():
    """Measures every poster that's new or changed since last time. Runs in the background."""
    if _measuring.is_set():
        return
    _measuring.set()
    try:
        saved = _read("sizes.json", {}) or {}
        sizes = saved.get("sizes") or {}  # id -> [tag, width, height]
        items = _everything()
        keep = {}
        done = 0
        for it in items:
            tag = (it.get("ImageTags") or {}).get("Primary")
            if not tag:
                continue
            iid = it.get("Id")
            old = sizes.get(iid)
            if old and old[0] == tag:
                keep[iid] = old
                continue
            try:
                infos = _get(f"/Items/{iid}/Images") or []
            except PosterError:
                continue
            info = next((x for x in infos if x.get("ImageType") == "Primary"), None)
            if info:
                keep[iid] = [tag, info.get("Width") or 0, info.get("Height") or 0]
            done += 1
            if done % 200 == 0:
                _write("sizes.json", {"at": saved.get("at"), "sizes": dict(sizes, **keep)})
        _write("sizes.json", {"at": time.time(), "sizes": keep})
        log(f"measured {done} new or changed posters ({len(keep)} in all)")
    except Exception as e:  # noqa: BLE001 - never stop the helper over this
        log(f"couldn't measure posters: {e}")
    finally:
        _measuring.clear()


def status():
    saved = _read("sizes.json", {}) or {}
    at = saved.get("at") or 0
    if time.time() - at > 6 * 3600 and not _measuring.is_set() and _admin()[0]:
        threading.Thread(target=_measure, name="posters-measure", daemon=True).start()
    small = [
        {"id": iid, "w": v[1], "h": v[2]}
        for iid, v in (saved.get("sizes") or {}).items()
        if v and 0 < (v[1] or 0) < SMALL
    ]
    night = _read("night.json", {}) or {}
    return {
        "small": small,
        "measuring": _measuring.is_set(),
        "measured_at": _iso(at) if at else None,
        "filling": _filling.is_set(),
        "night": night,
        "lines": list(_log_lines[-12:]),
    }


# ---------- Filling in missing pictures ----------


def _rank(images, kind):
    """Best first: English (or no words, for backgrounds), then most votes, best score, biggest"""

    def lang_group(x):
        lang = (x.get("Language") or "").lower()
        if kind == "Backdrop":
            return 0 if not lang else (1 if lang == "en" else 2)
        return 0 if lang == "en" else (1 if not lang else 2)

    return sorted(
        [x for x in images if x.get("Url")],
        key=lambda x: (lang_group(x), -(x.get("VoteCount") or 0), -(x.get("CommunityRating") or 0), -(x.get("Width") or 0)),
    )


def _best(item_id, kind):
    q = urllib.parse.urlencode({"type": kind, "limit": 60, "includeAllLanguages": "true"})
    found = (_get(f"/Items/{item_id}/RemoteImages?{q}") or {}).get("Images") or []
    ranked = _rank(found, kind)
    if not ranked:
        return None
    best = ranked[0]
    # Never put on a poster with words in another language by itself
    lang = (best.get("Language") or "").lower()
    if kind != "Backdrop" and lang not in ("", "en"):
        return None
    return best


TRY_AGAIN_DAYS = 7  # a title with nothing good online is looked at again after this many days


def fill_missing(limit=FILL_PER_NIGHT, why="night"):
    """Gives missing posters, season posters, backgrounds and title logos the best English picture"""
    if _filling.is_set():
        return
    _filling.set()
    filled, tried, names = 0, 0, []
    # Wrong matches first: once re-matched, Jellyfin brings the right poster with it
    names += [f"{n} (wrong match fixed)" for n in fix_arr_matches(recent_days=None)]
    names += [f"{n} (wrong match fixed)" for n in fix_wrong_matches()]
    filled += len(names)
    # Titles with nothing good online used to be tried again first every night and used up all the turns,
    # so newer titles never got their turn (Ben 2026-11-24, missing logos). Now each one rests a week.
    looked = _read("looked.json", {}) or {}
    now = time.time()
    looked = {k: v for k, v in looked.items() if now - (v or 0) < TRY_AGAIN_DAYS * 86400}
    try:
        skip = _left_alone()
        items = _everything()
        # Movies and shows first (their title logos show on every details page), then seasons and collections
        items.sort(key=lambda x: 0 if x.get("Type") in ("Movie", "Series") else 1)
        for it in items:
            if tried >= limit:
                break
            iid, kind_of = it.get("Id"), it.get("Type")
            if iid in skip:
                continue
            tags = it.get("ImageTags") or {}
            wanted = []
            if not tags.get("Primary"):
                wanted.append("Primary")
            if kind_of in ("Movie", "Series") and not it.get("BackdropImageTags"):
                wanted.append("Backdrop")
            if kind_of in ("Movie", "Series") and not tags.get("Logo"):
                wanted.append("Logo")
            for kind in wanted:
                if f"{iid}:{kind}" in looked:
                    continue
                tried += 1
                looked[f"{iid}:{kind}"] = now
                try:
                    best = _best(iid, kind)
                    if not best:
                        continue
                    q = urllib.parse.urlencode({"type": kind, "imageUrl": best["Url"]})
                    if _post(f"/Items/{iid}/RemoteImages/Download?{q}"):
                        filled += 1
                        label = {"Primary": "poster", "Backdrop": "background", "Logo": "title logo"}[kind]
                        name = it.get("Name") or "?"
                        if kind_of == "Season" and it.get("SeriesName"):
                            name = f"{it['SeriesName']} {name}"
                        names.append(f"{name} ({label})")
                except PosterError:
                    continue
        _write("looked.json", looked)
        _write("night.json", {"at": _iso(time.time()), "filled": filled, "names": names[:40], "why": why})
        log(f"filled {filled} missing pictures ({why})")
    except Exception as e:  # noqa: BLE001
        log(f"couldn't fill missing pictures: {e}")
    finally:
        _filling.clear()


# ---------- Wrong matches (a show or movie matched to an empty online entry) ----------
# Ben 2026-12-03: his Spanish show "Red Queen" (Reina Roja, Prime Video 2024) was matched to a never-made
# Peacock "Red Queen" with no pictures, so it had no poster anywhere. A title with no poster at all, and
# nothing online for it either, is almost always matched to the wrong entry. Then this looks for another
# entry with the same name and year that does have a poster, and only switches when exactly one fits.

MATCH_PER_RUN = 30


def _norm(text):
    return "".join(ch for ch in (text or "").lower() if ch.isalnum())


def _same_entry(a, b):
    """True when two lists of online ids point at the same entry (any one id the same)"""
    a = {k.lower(): str(v) for k, v in (a or {}).items() if v}
    b = {k.lower(): str(v) for k, v in (b or {}).items() if v}
    return any(a.get(k) == v for k, v in b.items())


def pick_better_match(item, results):
    """The one search result to switch a poster-less title to, or None when it isn't clear.
    item: {"Name", "OriginalTitle", "ProductionYear", "ProviderIds"}; results: Jellyfin RemoteSearch results."""
    names = {_norm(item.get("Name")), _norm(item.get("OriginalTitle"))} - {""}
    year = item.get("ProductionYear")
    by_site = {}
    for r in results or []:
        if not r.get("ImageUrl") or _same_entry(r.get("ProviderIds"), item.get("ProviderIds")):
            continue
        if _norm(r.get("Name")) not in names:
            continue
        ry = r.get("ProductionYear")
        if year and ry and abs(int(ry) - int(year)) > 1:
            continue
        by_site.setdefault(r.get("SearchProviderName") or "?", []).append(r)
    # One site at a time (TheMovieDb first), so the same show listed by two sites isn't counted twice
    for site in sorted(by_site, key=lambda s: 0 if "movie" in s.lower() else 1):
        found = by_site[site]
        if len(found) == 1:
            return found[0]
        if len(found) > 1:
            return None
    return None


def _jf_json(method, path, body):
    token = _admin()[0]
    if not token:
        raise PosterError(503, "Tower needs the main profile to sign in on Glowfin once first.")
    status, data, _ = _jf(method, path, token=token, body=json.dumps(body).encode())
    if not 200 <= status < 300:
        raise PosterError(502, f"Jellyfin answered with an error ({status}).")
    try:
        return json.loads(data or b"null")
    except ValueError:
        return None


def fix_wrong_matches(limit=MATCH_PER_RUN):
    """Re-matches shows and movies that have no poster and nothing online. Returns the names it fixed."""
    fixed = []
    looked = _read("looked.json", {}) or {}
    now = time.time()
    _, user = _admin()
    try:
        skip = _left_alone()
        tried = 0
        for it in _everything():
            if tried >= limit:
                break
            iid, kind_of = it.get("Id"), it.get("Type")
            if kind_of not in ("Movie", "Series") or iid in skip or (it.get("ImageTags") or {}).get("Primary"):
                continue
            key = f"{iid}:match"
            if now - (looked.get(key) or 0) < TRY_AGAIN_DAYS * 86400:
                continue
            tried += 1
            looked[key] = now
            try:
                if _best(iid, "Primary"):
                    continue  # a poster exists online, the night fill will put it on
                q = urllib.parse.urlencode({"userId": user or "", "Fields": "ProviderIds,OriginalTitle"})
                full = _get(f"/Items/{iid}?{q}") or {}
                info = {"Name": full.get("Name")}
                if full.get("ProductionYear"):
                    info["Year"] = full["ProductionYear"]
                results = []
                for name in {full.get("Name"), full.get("OriginalTitle")} - {None, ""}:
                    results += _jf_json("POST", f"/Items/RemoteSearch/{kind_of}", {"ItemId": iid, "SearchInfo": dict(info, Name=name)}) or []
                pick = pick_better_match(full, results)
                if not pick:
                    continue
                _jf_json("POST", f"/Items/RemoteSearch/Apply/{iid}?replaceAllImages=true", pick)
                fixed.append(full.get("Name") or "?")
                log(f"re-matched {full.get('Name')} ({full.get('ProductionYear')}) to {pick.get('SearchProviderName')} {pick.get('ProviderIds')}")
            except PosterError:
                continue
    except Exception as e:  # noqa: BLE001
        log(f"couldn't check for wrong matches: {e}")
    try:
        _write("looked.json", looked)
    except OSError as _qe:
        _quiet.noted("posters:fix_wrong_matches", _qe)
    return fixed


# ---------- One title's logo, right away ----------

_logo_asked = {}  # item id -> when the helper last looked online for it


# ---------- Wrong matches (Jellyfin picked a different title than Sonarr / Radarr) ----------
# Ben 2026-12-13: the anime "Fool Night" (2026), kept in Anime Shows/Fool Night (2026), showed on the Anime tab as
# Guy Fieri's "Flavortown Food Fight" (2026): Jellyfin guessed from the folder name and picked the wrong show.
# Sonarr and Radarr already know exactly which title each folder is (the one Ben added), so each show and movie
# folder Jellyfin has is checked against them: when none of Jellyfin's online numbers (TheTVDB, TheMovieDb, IMDb)
# agree with Sonarr's or Radarr's, Jellyfin is switched to Sonarr's or Radarr's title, the same as using
# Identify in Jellyfin by hand. New titles are checked every 20 minutes, everything once a night. Titles Ben
# pressed "Leave it" on in Fix posters are never touched, and each title is switched at most once a week.

ARR_MATCH_PER_RUN = 15
ARR_MATCH_EVERY_S = 20 * 60
ARR_MATCH_RECENT_DAYS = 3


def _folder_key(path):
    """The title's own folder name, lowercased ("fool night (2026)"), from a show folder or a movie file"""
    parts = [p for p in str(path or "").replace("\\", "/").split("/") if p]
    if not parts:
        return ""
    last = parts[-1]
    # A movie's Path is its video file: use the folder it sits in
    if "." in last and len(parts) > 1 and last.rsplit(".", 1)[-1].lower() in ("mkv", "mp4", "avi", "m4v", "ts", "mov", "wmv", "iso", "webm", "strm"):
        last = parts[-2]
    return last.strip().lower()


def arr_ids(entry):
    """Jellyfin-style online numbers of a Sonarr series or Radarr movie"""
    out = {}
    for key, name in (("tvdbId", "Tvdb"), ("tmdbId", "Tmdb"), ("imdbId", "Imdb")):
        v = entry.get(key)
        if v not in (None, "", 0, "0"):
            out[name] = str(v)
    return out


def arr_mismatch(jf_ids, arr_numbers):
    """True when Sonarr/Radarr knows the title and none of Jellyfin's numbers point at the same title"""
    if not arr_numbers:
        return False
    jf = {k.lower(): str(v) for k, v in (jf_ids or {}).items() if v and k.lower() in ("tvdb", "tmdb", "imdb")}
    if not jf:
        return True  # Jellyfin found nothing online for it, Sonarr/Radarr did
    return not _same_entry(jf, arr_numbers)


def _arr_by_folder():
    """{"series" or "movie": {folder name: Sonarr/Radarr entry}}; a folder name used twice is left out"""
    out = {}
    for app, kind, path in (("sonarr", "Series", "/api/v3/series"), ("radarr", "Movie", "/api/v3/movie")):
        try:
            if not _tools.arr_ready(app):
                continue
            rows = _tools._arr(app, "GET", path, timeout=60) or []
        except Exception as e:  # noqa: BLE001
            _quiet.noted("posters:_arr_by_folder", e)
            continue
        seen, dup = {}, set()
        for r in rows:
            k = _folder_key(r.get("path"))
            if not k:
                continue
            if k in seen:
                dup.add(k)
            seen[k] = r
        out[kind] = {k: v for k, v in seen.items() if k not in dup}
    return out


def fix_arr_matches(recent_days=ARR_MATCH_RECENT_DAYS, limit=ARR_MATCH_PER_RUN):
    """Switches shows and movies Jellyfin matched to a different title than Sonarr/Radarr. Returns their new names."""
    if _tools is None or not _admin()[0]:
        return []
    fixed = []
    try:
        arrs = _arr_by_folder()
        if not arrs:
            return []
        _, user = _admin()
        params = {
            "IncludeItemTypes": "Movie,Series",
            "Recursive": "true",
            "Fields": "Path,ProviderIds,DateCreated",
            "EnableImages": "false",
            "EnableUserData": "false",
            "userId": user or "",
        }
        if recent_days:
            params.update({"SortBy": "DateCreated", "SortOrder": "Descending", "Limit": "200"})
        items = (_get("/Items?" + urllib.parse.urlencode(params)) or {}).get("Items") or []
        if recent_days:
            since = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(time.time() - recent_days * 86400))
            items = [it for it in items if str(it.get("DateCreated") or "") >= since]
        skip = _left_alone()
        looked = _read("looked.json", {}) or {}
        now = time.time()
        for it in items:
            if len(fixed) >= limit:
                break
            iid, kind_of = it.get("Id"), it.get("Type")
            entry = (arrs.get(kind_of) or {}).get(_folder_key(it.get("Path")))
            if not entry or iid in skip:
                continue
            numbers = arr_ids(entry)
            if not arr_mismatch(it.get("ProviderIds"), numbers):
                continue
            key = f"{iid}:arrmatch"
            if now - (looked.get(key) or 0) < TRY_AGAIN_DAYS * 86400:
                continue
            looked[key] = now
            pick = {
                "Name": entry.get("title"),
                "ProductionYear": entry.get("year") or None,
                "ProviderIds": numbers,
                "SearchProviderName": "TheTVDB" if kind_of == "Series" and "Tvdb" in numbers else "TheMovieDb",
            }
            try:
                _jf_json("POST", f"/Items/RemoteSearch/Apply/{iid}?replaceAllImages=true", pick)
            except PosterError as e:
                log(f"couldn't switch {it.get('Name')} to {entry.get('title')}: {e.message}")
                continue
            fixed.append(entry.get("title") or "?")
            log(f"{it.get('Name')} was the wrong match for {it.get('Path')}: switched to {entry.get('title')} {numbers}")
        _write("looked.json", looked)
    except Exception as e:  # noqa: BLE001
        log(f"couldn't check matches against Sonarr/Radarr: {e}")
    return fixed


def _arr_match_loop():
    time.sleep(300)
    while True:
        try:
            names = fix_arr_matches()
            if names:
                log(f"fixed {len(names)} wrong matches: {', '.join(names[:10])}")
        except Exception as e:  # noqa: BLE001
            _quiet.noted("posters:_arr_match_loop", e)
        time.sleep(ARR_MATCH_EVERY_S)


def _logo_tag(item_id):
    _, user = _admin()
    q = urllib.parse.urlencode({"Ids": item_id, "EnableImageTypes": "Logo", "EnableUserData": "false", "userId": user or ""})
    items = (_get("/Items?" + q) or {}).get("Items") or []
    if not items:
        raise PosterError(404, "That title isn't on Glowfin.")
    return items[0], (items[0].get("ImageTags") or {}).get("Logo")


def _logo_loads(item_id):
    """Jellyfin can remember a logo whose picture file is gone, so it never shows. Check it really loads."""
    token = _admin()[0]
    try:
        status, data, _ = _jf("GET", f"/Items/{item_id}/Images/Logo?maxWidth=60", token=token)
        return status == 200 and bool(data)
    except Exception:  # noqa: BLE001
        return False


def logo(item_id):
    """
    A details page with no logo asks for one (Ben 2026-11-24): if the title has a working logo, says so; if it
    has none (or a broken one), puts on the best English one from TMDB / TheTVDB / Fanart.tv right away.
    Never replaces a logo that works. Each title is looked up online at most once a day.
    """
    item_id = "".join(c for c in (item_id or "") if c.isalnum())[:40]
    if not item_id:
        raise PosterError(400, "Which title?")
    it, tag = _logo_tag(item_id)
    if tag and _logo_loads(item_id):
        return {"has": True, "tag": tag}
    if it.get("Type") not in ("Movie", "Series"):
        return {"has": False}
    with _lock:
        last = _logo_asked.get(item_id) or 0
        if time.time() - last < 86400:
            return {"has": False}
        _logo_asked[item_id] = time.time()
    best = _best(item_id, "Logo")
    if not best:
        return {"has": False}
    q = urllib.parse.urlencode({"type": "Logo", "imageUrl": best["Url"]})
    if not _post(f"/Items/{item_id}/RemoteImages/Download?{q}"):
        return {"has": False}
    log(f"put a title logo on {it.get('Name') or item_id} (asked by a details page)")
    _, tag = _logo_tag(item_id)
    return {"has": bool(tag), "tag": tag, "new": True}


def user_route(method, path, query):
    """/api/posters/... for everyone signed in. Returns (status, answer) or None when it isn't one."""
    try:
        if method == "POST" and path == "/api/posters/logo":
            return 200, logo((query.get("id") or [""])[0])
        if method == "POST" and path == "/api/posters/sizes":
            return 200, note_sizes(query.get("s") or [])
    except PosterError as e:
        return e.status, {"error": e.message}
    return None


# Speed batch 2 (B3): pictures made ahead. Each TV, phone and browser tells Tower the picture sizes it asks
# Jellyfin for (type and size only). Tower asks Jellyfin for those sizes of every new arrival, and at night of the
# newest few hundred, so Jellyfin has already shrunk them when someone opens a page (the first ask of a size is slow).
SIZE_KEEP_DAYS = 30
SIZE_MAX = 24
PREWARM_NEW = 60
PREWARM_NIGHT = 400
_sizes_lock = threading.Lock()


def note_sizes(shapes):
    now = time.time()
    with _sizes_lock:
        sizes = _read("sizes.json", {}) or {}
        for shape in shapes[:20]:
            kind, _, q = str(shape).partition("|")
            if not kind.isalpha() or len(q) > 200 or not all(c.isalnum() or c in "=&._-" for c in q):
                continue
            sizes[f"{kind}|{q}"] = now
        sizes = {k: t for k, t in sizes.items() if now - t < SIZE_KEEP_DAYS * 86400}
        sizes = dict(sorted(sizes.items(), key=lambda kv: -kv[1])[:SIZE_MAX])
        _write("sizes.json", sizes)
    return {"ok": True}


def _picture(item_id, kind, tag, q):
    token = _admin()[0]
    path = f"/Items/{item_id}/Images/{kind}?" + (q + "&" if q else "") + "tag=" + urllib.parse.quote(tag)
    try:
        _jf("GET", path, token=token)
    except Exception as e:  # noqa: BLE001
        _quiet.noted("posters:_picture", e)


def prewarm(limit=PREWARM_NEW):
    """Asks Jellyfin for every known size of the newest titles' pictures it hasn't been asked for yet."""
    token, user = _admin()
    sizes = list((_read("sizes.json", {}) or {}).keys())
    if not token or not sizes:
        return 0
    q = urllib.parse.urlencode(
        {
            "IncludeItemTypes": "Movie,Series,Episode",
            "Recursive": "true",
            "SortBy": "DateCreated",
            "SortOrder": "Descending",
            "Limit": str(limit),
            "EnableImageTypes": "Primary,Backdrop,Thumb,Logo",
            "Fields": "ParentId",
            "EnableUserData": "false",
            "EnableTotalRecordCount": "false",
            "userId": user or "",
        }
    )
    items = (_get("/Items?" + q) or {}).get("Items") or []
    # 12D: kept in the order they were made, so trimming drops the oldest (a set dropped a random lot)
    order = list(_read("prewarmed.json", []) or [])
    done = set(order)
    made = 0
    for it in items:
        pics = []  # (item id, kind, tag)
        for kind, tag in (it.get("ImageTags") or {}).items():
            pics.append((it.get("Id"), kind, tag))
        for tag in (it.get("BackdropImageTags") or [])[:1]:
            pics.append((it.get("Id"), "Backdrop", tag))
        if it.get("SeriesId") and it.get("SeriesPrimaryImageTag"):
            pics.append((it["SeriesId"], "Primary", it["SeriesPrimaryImageTag"]))
        for item_id, kind, tag in pics:
            for shape in sizes:
                want, _, sq = shape.partition("|")
                if want.lower() != str(kind).lower():
                    continue
                key = f"{item_id}/{kind}/{tag}/{sq}"
                if key in done:
                    continue
                _picture(item_id, kind, tag, sq)
                done.add(key)
                order.append(key)
                made += 1
                time.sleep(0.05)
    _write("prewarmed.json", order[-20000:])
    return made


def _prewarm_loop():
    time.sleep(600)
    night_day = None
    while True:
        try:
            now = time.localtime()
            night = 4 <= now.tm_hour < 5 and night_day != now.tm_yday
            if night:
                night_day = now.tm_yday
            made = prewarm(PREWARM_NIGHT if night else PREWARM_NEW)
            if made:
                log(f"made {made} picture sizes ahead")
        except Exception as e:  # noqa: BLE001
            _quiet.noted("posters:_prewarm_loop", e)
        time.sleep(900)


def _nightly():
    time.sleep(900)
    done_day = None
    while True:
        time.sleep(600)
        now = time.localtime()
        if not (3 <= now.tm_hour < 5) or done_day == now.tm_yday:
            continue
        done_day = now.tm_yday
        try:
            if _admin()[0]:
                fill_missing()
                _measure()
        except Exception as e:  # noqa: BLE001 - tomorrow night still runs
            _quiet.noted("posters:_nightly", e)


def admin_route(method, path, query, read_json):
    """/api/admin/posters/... for the Fix posters tool. Returns (status, answer) or None when it isn't one."""
    try:
        if method == "GET" and path == "/api/admin/posters/status":
            return 200, status()
        if method == "POST" and path == "/api/admin/posters/fill":
            threading.Thread(target=fill_missing, kwargs={"why": "asked"}, name="posters-fill", daemon=True).start()
            return 200, {"message": "Filling in missing posters now. It takes a few minutes."}
        if method == "POST" and path == "/api/admin/posters/measure":
            threading.Thread(target=_measure, name="posters-measure", daemon=True).start()
            return 200, {"message": "Checking every poster's size now."}
    except PosterError as e:
        return e.status, {"error": e.message}
    return None
