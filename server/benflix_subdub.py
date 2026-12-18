"""Glowfin: sub and dub for every anime show and movie (Ben 2026-12-18, picks D1-D7).

Tower reads the sound and subtitle tracks of every anime episode and movie once, keeps one small list, and builds it
again every few hours (and soon after the helper starts), so the TV, phone and browser all show the same answer:

GET /api/anime/subdub  (everyone signed in)
  -> {"at": <seconds>, "building": false,
      "items": {"<id, no dashes>": {"v": "DS", "d": 52, "n": 52, "s": {"1": [13, 13], ...}}}}

  v  letters: D = has English voices (dub), S = has the original (Japanese) voices with subtitles (sub)
  d  episodes with English voices, n = episodes with any sound (shows only)
  s  per season (no specials): [episodes with English voices, episodes with sound] (shows only)

Movies get only "v". A title with no sound tracks read yet isn't listed. Which single episodes have English voices is
still /api/anime/voices (per show, for the SUB ONLY episode tags).
"""

import json
import os
import threading
import time
import urllib.parse

_jf = None  # helper's jellyfin_call(method, path, token=None, body=None, device_id=...) -> (status, bytes, type)
_admin = None  # () -> (admin token, admin user id)
_lock = threading.Lock()
_state = {"at": 0, "items": {}}
_building = threading.Event()

KEEP_FILE = "/saves/.benflix/anime-subdub.json"
REBUILD_S = 3 * 3600
FIRST_WAIT_S = 90
PAGE = 400
ENGLISH = {"eng", "en", "english"}


def log(text):
    print("subdub: " + text, flush=True)


def start(jellyfin_call, admin):
    """Called once by the helper when it starts"""
    global _jf, _admin
    _jf, _admin = jellyfin_call, admin
    try:
        with open(KEEP_FILE) as f:
            saved = json.load(f)
        if isinstance(saved.get("items"), dict):
            _state.update(at=float(saved.get("at") or 0), items=saved["items"])
    except (OSError, ValueError):
        pass
    threading.Thread(target=_loop, name="anime-subdub", daemon=True).start()
    log(f"ready ({len(_state['items'])} titles kept)")


def _loop():
    time.sleep(FIRST_WAIT_S)
    while True:
        if time.time() - _state["at"] >= REBUILD_S:
            build()
        time.sleep(600)


def _get(path, token):
    status, data, _ = _jf("GET", path, token=token, device_id="benflix-helper")
    if status != 200:
        raise RuntimeError(f"Jellyfin answered {status} for {path.split('?')[0]}")
    return json.loads(data or b"null") or {}


def _letters(streams):
    """(english, sub) for one file's tracks"""
    audio = [m for m in streams or [] if m.get("Type") == "Audio"]
    if not audio:
        return None
    english = any(str(m.get("Language") or "").lower() in ENGLISH for m in audio)
    original = any(str(m.get("Language") or "").lower() not in ENGLISH for m in audio)
    subs = any(m.get("Type") == "Subtitle" for m in streams or [])
    return english, original and subs


def _anime_libraries(token, user):
    views = (_get(f"/Users/{user}/Views", token).get("Items")) or []
    out = []
    for v in views:
        if "anime" in str(v.get("Name") or "").lower() and v.get("Id"):
            out.append((v["Id"], v.get("CollectionType") == "tvshows"))
    return out


def _pages(token, user, parent, kind):
    start = 0
    while True:
        q = urllib.parse.urlencode({
            "ParentId": parent, "IncludeItemTypes": kind, "Recursive": "true", "Fields": "MediaStreams",
            "EnableImages": "false", "EnableUserData": "false", "IsMissing": "false",
            "StartIndex": start, "Limit": PAGE,
        })
        items = (_get(f"/Users/{user}/Items?{q}", token).get("Items")) or []
        yield from items
        if len(items) < PAGE:
            return
        start += PAGE


def build():
    """Read every anime episode and movie once and keep the answer (runs in the background)"""
    if _building.is_set():
        return
    _building.set()
    began = time.time()
    try:
        token, user = _admin() if _admin else (None, None)
        if not token or not user:
            log("not signed in to Jellyfin yet, trying again later")
            return
        items = {}
        for parent, shows in _anime_libraries(token, user):
            if not shows:
                for it in _pages(token, user, parent, "Movie"):
                    got = _letters(it.get("MediaStreams"))
                    if got and it.get("Id"):
                        items[it["Id"].replace("-", "")] = {"v": ("D" if got[0] else "") + ("S" if got[1] else "")}
                continue
            for ep in _pages(token, user, parent, "Episode"):
                got = _letters(ep.get("MediaStreams"))
                series = str(ep.get("SeriesId") or "").replace("-", "")
                if not got or not series:
                    continue
                row = items.setdefault(series, {"v": "", "d": 0, "n": 0, "s": {}})
                english, sub = got
                if english and "D" not in row["v"]:
                    row["v"] = "D" + row["v"]
                if sub and "S" not in row["v"]:
                    row["v"] += "S"
                season = ep.get("ParentIndexNumber")
                if season == 0:
                    continue  # specials don't count toward "how far the dub goes"
                row["n"] += 1
                row["d"] += 1 if english else 0
                if isinstance(season, int):
                    pair = row["s"].setdefault(str(season), [0, 0])
                    pair[0] += 1 if english else 0
                    pair[1] += 1
        with _lock:
            _state.update(at=time.time(), items=items)
        try:
            os.makedirs(os.path.dirname(KEEP_FILE), exist_ok=True)
            with open(KEEP_FILE + ".tmp", "w") as f:
                json.dump(_state, f, separators=(",", ":"))
            os.replace(KEEP_FILE + ".tmp", KEEP_FILE)
        except OSError as e:
            log(f"couldn't save the list ({e})")
        dubbed = sum(1 for v in items.values() if "D" in v["v"])
        log(f"checked {len(items)} anime titles in {time.time() - began:.0f} s, {dubbed} have English voices")
    except Exception as e:  # noqa: BLE001
        log(f"check failed ({e}), keeping the last list")
    finally:
        _building.clear()


def route(method, path):
    """GET /api/anime/subdub. Returns (status, answer)."""
    if method != "GET" or path != "/api/anime/subdub":
        return 404, {"error": "Not found"}
    with _lock:
        answer = {"at": int(_state["at"]), "building": _building.is_set(), "items": _state["items"]}
    if not answer["items"] and not answer["building"]:
        threading.Thread(target=build, name="anime-subdub-now", daemon=True).start()
        answer["building"] = True
    return 200, answer
