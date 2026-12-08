"""Glowfin outside sources (Backups F11, Ben 2026-12-08: "We should never have an area just stop working").

Every area that reads an outside site (MyAnimeList, AniList, Kitsu, Deezer, Apple Music, Open Library, Hardcover,
Google Books, GitHub, LRCLIB, the game player sites...) tells this file two things:

- note(source, ok, words): did that site answer just now
- served(area, source, first): which source an area's last answer came from, and which one it tries first

Server > Health shows one card from status(): each area with the source it is using now ("Music Requests: using
Apple Music, Deezer out since 2:14 PM"), and each site with a dot: working, out (with since when) or not asked lately.
Kept in sources.json in the helper's own folder, so a restart doesn't forget a site that is out.
Only the Python standard library. Nothing here ever raises: it is only a report.
"""

import json
import os
import threading
import time

STATE_DIRS = ("/saves/.benflix", "/skips/quiet", "/tmp/benflix-quiet")
SAVE_EVERY = 60
FORGET = 7 * 86400  # a site not asked for a week drops off the card

NAMES = {
    "mal": "MyAnimeList",
    "anilist": "AniList",
    "kitsu": "Kitsu",
    "tmdb": "TMDB",
    "deezer": "Deezer",
    "apple-music": "Apple Music",
    "musicbrainz": "MusicBrainz",
    "lrclib": "LRCLIB (lyrics)",
    "books-openlibrary": "Open Library",
    "books-hardcover": "Hardcover",
    "books-googlebooks": "Google Books",
    "github": "GitHub (updates)",
    "emulatorjs": "EmulatorJS (browser games)",
    "libretro": "libretro (TV and phone games)",
}

_lock = threading.Lock()
_state = None  # {"sources": {id: {ok, fail, words, n}}, "areas": {area: {source, first, at}}}
_dirty = False
_saved_at = 0.0
_file = None


def _path():
    global _file
    if _file:
        return _file
    for d in STATE_DIRS:
        try:
            os.makedirs(d, exist_ok=True)
            if os.access(d, os.W_OK):
                _file = os.path.join(d, "sources.json")
                return _file
        except OSError:
            continue
    _file = os.path.join(STATE_DIRS[-1], "sources.json")
    return _file


def _load():
    global _state
    if _state is not None:
        return _state
    try:
        with open(_path()) as f:
            _state = json.load(f)
    except (OSError, ValueError):
        _state = None
    if not isinstance(_state, dict):
        _state = {}
    _state.setdefault("sources", {})
    _state.setdefault("areas", {})
    return _state


def _save_soon():
    global _dirty, _saved_at
    _dirty = True
    if time.time() - _saved_at < SAVE_EVERY:
        return
    _saved_at = time.time()
    try:
        tmp = _path() + ".tmp"
        with open(tmp, "w") as f:
            json.dump(_state, f)
        os.replace(tmp, _path())
        _dirty = False
    except OSError:
        pass


def note(source, ok, words=None):
    """source answered (ok=True) or couldn't be reached / said no (ok=False)"""
    try:
        with _lock:
            s = _load()["sources"].setdefault(str(source), {})
            now = int(time.time())
            if ok:
                s["ok"] = now
                s.pop("words", None)
                s["n"] = 0
            else:
                if not s.get("fail") or (s.get("ok") or 0) > s["fail"]:
                    s["since"] = now
                s["fail"] = now
                s["n"] = int(s.get("n") or 0) + 1
                if words:
                    s["words"] = str(words)[:160]
            _save_soon()
    except Exception:  # noqa: BLE001 - only a report
        pass


def served(area, source, first=None):
    """area's last answer came from source; first is the source it tries first (None = source)"""
    try:
        with _lock:
            _load()["areas"][str(area)] = {"source": str(source), "first": str(first or source), "at": int(time.time())}
            _save_soon()
    except Exception:  # noqa: BLE001
        pass


def _name(sid):
    return NAMES.get(sid, sid)


def status():
    """For Server > Health: areas on a backup first, then every site with its state"""
    with _lock:
        st = _load()
        now = time.time()
        sources = []
        for sid, s in st["sources"].items():
            last = max(s.get("ok") or 0, s.get("fail") or 0)
            if now - last > FORGET:
                continue
            out = (s.get("fail") or 0) > (s.get("ok") or 0)
            sources.append(
                {
                    "id": sid,
                    "name": _name(sid),
                    "state": "out" if out else "ok",
                    "since": s.get("since") if out else None,
                    "lastOk": s.get("ok"),
                    "words": s.get("words") if out else None,
                }
            )
        sources.sort(key=lambda x: (x["state"] != "out", x["name"].lower()))
        areas = []
        for area, a in st["areas"].items():
            if now - (a.get("at") or 0) > FORGET:
                continue
            backup = a.get("source") != a.get("first")
            areas.append({"area": area, "source": _name(a.get("source")), "first": _name(a.get("first")), "backup": backup, "at": a.get("at")})
        areas.sort(key=lambda x: (not x["backup"], x["area"].lower()))
        return {
            "sources": sources,
            "areas": areas,
            "out": sum(1 for x in sources if x["state"] == "out"),
            "onBackup": sum(1 for x in areas if x["backup"]),
        }


def _when(ts):
    return time.strftime("%a %-I:%M %p", time.localtime(ts)) if ts else "a while ago"


def card():
    """Server > Health > Outside sites (the card's shape is benflix_keeper's)"""
    st = status()
    rows = []
    for a in st["areas"]:
        if a["backup"]:
            rows.append({"light": "warn", "t": f"{a['area']}: using {a['source']}", "s": f"{a['first']} didn't answer, so the backup took over ({_when(a['at'])})", "acts": []})
    for x in st["sources"]:
        if x["state"] == "out":
            rows.append({"light": "bad", "t": f"{x['name']}: out since {_when(x['since'])}", "s": (x.get("words") or "Didn't answer") + (f". Last worked {_when(x['lastOk'])}" if x.get("lastOk") else ""), "acts": []})
        else:
            rows.append({"light": "ok", "t": f"{x['name']}: working", "s": f"Last answered {_when(x['lastOk'])}", "acts": []})
    for a in st["areas"]:
        if not a["backup"]:
            rows.append({"light": "off", "t": f"{a['area']}: {a['source']}", "s": "Its first choice", "acts": []})
    out, backup = st["out"], st["onBackup"]
    if not rows:
        return {"title": "Outside sites", "intro": "The websites Glowfin reads lists, covers and details from, and which backup each area is using.", "level": "ok", "headline": "Nothing asked yet", "reason": "Sites show up here the first time Tower asks them.", "rows": []}
    return {
        "title": "Outside sites",
        "intro": "The websites Glowfin reads lists, covers and details from, and which backup each area is using. When one is out, its backup or the last saved copy is shown instead of an error.",
        "level": "warn" if out or backup else "ok",
        "headline": (f"{out} site{'s' if out != 1 else ''} out" if out else "Every site is answering") + (f", {backup} area{'s' if backup != 1 else ''} on a backup" if backup else ""),
        "reason": "Nothing to do: each area goes back to its first choice by itself once the site answers again.",
        "rows": rows,
    }


def register(keeper):
    keeper.add_card("sources", card, lambda do: "Glowfin didn't understand that button.")
