"""Glowfin small problems (Batch list 4, M1, Ben 2026-12-05).

Many places on Tower carry on quietly when something small goes wrong (a file that couldn't be read, an app that
didn't answer). They used to leave no trace. Now each one is noted here:

- in the helper's log, at most once an hour for the same place and kind of problem (so a loop can't flood it)
- counted per day in quiet.json in the helper's own folder on Tower (kept for 8 days)

Server > Health shows "Small problems this week": only the ones that keep coming back (3 or more times on 2 or
more days, or 20 or more times), with how often and the last words. They go into the Fix list for Claude too.

A file that isn't there (FileNotFoundError) is normal and isn't noted.
"""

import json
import os
import sys
import threading
import time

try:
    from benflix_sources import plain as _plain
except ImportError:  # the helper's files arrive one by one
    _plain = str

STATE_DIRS = ("/saves/.benflix", "/skips/quiet", "/tmp/benflix-quiet")
LOG_EVERY = 3600  # seconds between log lines for the same place and kind
KEEP_DAYS = 8
SAVE_EVERY = 60  # seconds: counts are written at most once a minute
SKIP = (FileNotFoundError, FileExistsError, ProcessLookupError, BrokenPipeError, ConnectionResetError)

_lock = threading.Lock()
_logged = {}  # (where, kind) -> last log time
_days = None  # {"YYYY-MM-DD": {"where|kind": {"n", "last", "words"}}}
_dirty = False
_saved_at = 0.0
_file = None


def _path():
    """quiet.json in the first folder Tower lets the helper write to"""
    global _file
    if _file:
        return _file
    for d in STATE_DIRS:
        try:
            os.makedirs(d, exist_ok=True)
            if os.access(d, os.W_OK):
                _file = os.path.join(d, "quiet.json")
                return _file
        except OSError:
            continue
    _file = os.path.join(STATE_DIRS[-1], "quiet.json")
    return _file


def _load():
    global _days
    if _days is not None:
        return _days
    try:
        with open(_path()) as f:
            _days = json.load(f)
        if not isinstance(_days, dict):
            _days = {}
    except (OSError, ValueError):
        _days = {}
    return _days


def _save(force=False):
    """Crash-safe: a temp file, then swapped in one step"""
    global _dirty, _saved_at
    if not _dirty or (not force and time.time() - _saved_at < SAVE_EVERY):
        return
    days = _load()
    keep = sorted(days)[-KEEP_DAYS:]
    for d in list(days):
        if d not in keep:
            days.pop(d, None)
    try:
        path = _path()
        tmp = path + ".tmp"
        with open(tmp, "w") as f:
            json.dump(days, f)
        os.replace(tmp, path)
        _dirty = False
        _saved_at = time.time()
    except OSError as e:
        sys.stderr.write(f"[quiet] couldn't save the small problems list: {e}\n")


def noted(where, err=None):
    """A small problem at [where] ("music:_mix_artist"). Never raises."""
    global _dirty
    try:
        if isinstance(err, SKIP):
            return
        kind = type(err).__name__ if err is not None else "Problem"
        words = " ".join(str(err or "").split())[:160]
        now = time.time()
        key = f"{where}|{kind}"
        with _lock:
            day = _load().setdefault(time.strftime("%Y-%m-%d", time.localtime(now)), {})
            row = day.setdefault(key, {"n": 0})
            row["n"] = int(row.get("n") or 0) + 1
            row["last"] = int(now)
            row["words"] = words
            _dirty = True
            say = now - _logged.get(key, 0) >= LOG_EVERY
            if say:
                _logged[key] = now
            _save()
        if say:
            sys.stderr.write(f"[quiet] {where}: {kind}: {words}\n")
    except Exception:  # noqa: BLE001  (the note-taker must never break the thing it notes)
        return


def flush():
    with _lock:
        _save(force=True)


def week():
    """The ones that keep coming back this week, most first: [{"where", "kind", "n", "days", "last", "words"}]"""
    with _lock:
        days = dict(_load())
    since = time.strftime("%Y-%m-%d", time.localtime(time.time() - 7 * 86400))
    total = {}
    for d, rows in days.items():
        if d < since:
            continue
        for key, r in (rows or {}).items():
            t = total.setdefault(key, {"n": 0, "days": 0, "last": 0, "words": ""})
            t["n"] += int(r.get("n") or 0)
            t["days"] += 1
            if int(r.get("last") or 0) >= t["last"]:
                t["last"] = int(r.get("last") or 0)
                t["words"] = r.get("words") or ""
    out = []
    for key, t in total.items():
        if (t["n"] >= 3 and t["days"] >= 2) or t["n"] >= 20:
            where, _, kind = key.partition("|")
            out.append(dict(t, where=where, kind=kind))
    return sorted(out, key=lambda r: (-r["n"], -r["last"]))


AREAS = {
    "helper": "Glowfin helper",
    "books": "Books",
    "music": "Music",
    "livetv": "Live TV",
    "care": "Library care",
    "keeper": "Server page",
    "health": "Health",
    "onepace": "One Pace",
    "skips": "Skip times",
    "tools": "Tower tools",
    "tvready": "TV sound and subtitles",
}


def _area(where):
    mod = where.split(":")[0]
    return AREAS.get(mod, mod.replace("_", " ").capitalize())


def _known(r):
    """True when the problem has plain words of its own"""
    raw = f"{r['kind']} {r['words']}"
    return _plain(raw) != " ".join(raw.split())


def card():
    rows = week()
    card = {
        "title": "Small problems this week",
        "intro": "Places on Tower that carried on after a small problem. Only ones that keep coming back show here. "
        "They're in the Fix list for Claude too.",
        "level": "warn" if rows else "ok",
        "headline": "No repeating small problems",
        "reason": "",
        "acts": [],
        "rows": [],
    }
    # The same trouble in many places (one site that's out breaks every list that reads it) is one line here;
    # the Fix list for Claude still has each place on its own
    same = {}
    for r in rows:
        says = f"{_area(r['where'])}: {_plain(r['kind'] + ' ' + r['words']) if _known(r) else r['words'] or 'Something small went wrong'}"
        g = same.setdefault(says, {"n": 0, "days": 0, "last": 0, "places": 0, "most": 0})
        g["n"] += r["n"]
        g["places"] += 1
        g["days"] = max(g["days"], r["days"])
        g["last"] = max(g["last"], r["last"])
        g["most"] = max(g["most"], r["n"])
    if same:
        card["headline"] = "1 small problem keeps coming back" if len(same) == 1 else f"{len(same)} small problems keep coming back"
    for says, g in list(same.items())[:12]:
        card["rows"].append(
            {
                "light": "warn" if g["most"] >= 20 else "off",
                "t": says,
                "s": f"{g['n']} times on {g['days']} day{'' if g['days'] == 1 else 's'}"
                + (f", in {g['places']} places" if g["places"] > 1 else "")
                + time.strftime(", last %b %-d at %-I:%M %p", time.localtime(g["last"])),
            }
        )
    return card


def fix_lines():
    """For the Fix list for Claude"""
    return [f"- {r['where']}: {r['kind']} x{r['n']} over {r['days']} days: {r['words']}" for r in week()[:20]]


def _flusher():
    while True:
        time.sleep(300)
        flush()


def register(keeper):
    """Adds the Health card and writes the counts down every 5 minutes"""
    keeper.add_card("smallproblems", card, lambda do: "Glowfin didn't understand that button.")
    threading.Thread(target=_flusher, name="quiet-flush", daemon=True).start()
