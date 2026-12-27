"""Glowfin: finds the name someone meant when they typed it wrong (Search from scratch, Ben 2026-12-26).

What is on Glowfin the app can check by itself. This is for everything that isn't here yet: Tower keeps the names of the
best known movies and shows, taken once a week from the public list of names The Movie Database puts out every day
(https://developer.themoviedb.org/docs/daily-id-exports, no key needed).

GET /api/search/spelling?q=avengrs  (everyone signed in)
  -> {"name": "The Avengers", "off": 1}   off = how many letters it was wrong by
  -> {"name": "", "off": 0}               nothing well known looks like it, or it was spelled right
"""

import gzip
import heapq
import json
import os
import re
import threading
import time
import unicodedata
import urllib.request

KEEP_FILE = "/saves/.benflix/well-known-names.json"
URL = "https://files.tmdb.org/p/exports/{kind}_ids_{day}.json.gz"
LISTS = (("movie", "original_title", 24000), ("tv_series", "original_name", 10000))
REBUILD_S = 7 * 24 * 3600
TRY_AGAIN_S = 6 * 3600
FIRST_WAIT_S = 150
LEAST_LETTERS = 4

_lock = threading.Lock()
_state = {"at": 0, "names": []}
_index = []  # (plain name, its words, name), best known first


def log(text):
    print("spelling: " + text, flush=True)


def start():
    """Called once by the helper when it starts"""
    try:
        with open(KEEP_FILE, encoding="utf-8") as f:
            saved = json.load(f)
        if isinstance(saved.get("names"), list):
            _use(saved["names"], float(saved.get("at") or 0))
    except (OSError, ValueError, AttributeError):
        pass
    threading.Thread(target=_loop, name="spelling", daemon=True).start()
    log(f"ready ({len(_index)} names kept)")


def _loop():
    time.sleep(FIRST_WAIT_S)
    while True:
        if time.time() - _state["at"] >= REBUILD_S:
            try:
                build()
            except Exception as ex:  # the old names stay; it tries again later
                log(f"couldn't get the names: {ex}")
        time.sleep(TRY_AGAIN_S)


def build():
    names, seen = [], set()
    # Movies and shows take turns by how well known they are, so both are at the front
    for _, name in sorted((entry for kind in LISTS for entry in _best_known(*kind)), reverse=True):
        key = plain(name)
        if key and key not in seen:
            seen.add(key)
            names.append(name)
    if len(names) < 1000:
        raise RuntimeError(f"only {len(names)} names came back")
    now = time.time()
    os.makedirs(os.path.dirname(KEEP_FILE), exist_ok=True)
    with open(KEEP_FILE + ".new", "w", encoding="utf-8") as f:
        json.dump({"at": now, "names": names}, f, ensure_ascii=False)
    os.replace(KEEP_FILE + ".new", KEEP_FILE)
    _use(names, now)
    log(f"{len(names)} names")


def _best_known(kind, field, many):
    """[(how well known, name)] from today's list, or yesterday's when today's isn't out yet"""
    problem = None
    for days_ago in (0, 1, 2):
        day = time.strftime("%m_%d_%Y", time.gmtime(time.time() - days_ago * 86400))
        req = urllib.request.Request(URL.format(kind=kind, day=day), headers={"User-Agent": "Mozilla/5.0"})
        try:
            # Read line by line: the whole list is far bigger than what is kept
            with urllib.request.urlopen(req, timeout=60) as answer, gzip.GzipFile(fileobj=answer) as lines:
                return heapq.nlargest(many, _names_in(lines, field))
        except (OSError, EOFError) as ex:
            problem = ex
    raise RuntimeError(f"{kind}: {problem}")


def _names_in(lines, field):
    for line in lines:
        try:
            entry = json.loads(line)
        except ValueError:
            continue
        name = str(entry.get(field) or "").strip()
        if entry.get("adult") or not name or len(plain(name)) < 3:
            continue
        yield float(entry.get("popularity") or 0), name


def _use(names, at):
    global _index
    index = []
    for name in names:
        key = plain(name)
        if key:
            index.append((key, key.split(), name))
    with _lock:
        _state.update(at=at, names=names)
        _index = index


def plain(text):
    """No capitals, accents or punctuation, like the app's own matching"""
    text = unicodedata.normalize("NFKD", str(text or "")).lower().replace("&", " and ")
    text = "".join(c for c in text if not unicodedata.combining(c))
    return re.sub(r"[^a-z0-9]+", " ", text.replace("'", "").replace("\u2019", "")).strip()


def off_by(a, b, most):
    """How many letters apart, or [most] + 1 when it is more than that. Two letters swapped count as one mistake."""
    if abs(len(a) - len(b)) > most:
        return most + 1
    before, last = None, list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        now = [i]
        for j, y in enumerate(b, 1):
            best = min(last[j] + 1, now[j - 1] + 1, last[j - 1] + (x != y))
            if before is not None and j > 1 and x == b[j - 2] and a[i - 2] == y:
                best = min(best, before[j - 2] + 1)
            now.append(best)
        if min(now) > most:
            return most + 1
        before, last = last, now
    return min(last[-1], most + 1)


def _letters(text):
    """Which letters are in it, as bits: a quick way to skip names that can't be close"""
    bits = 0
    for c in text:
        bits |= 1 << (ord(c) & 31)
    return bits


def meant(typed):
    """(name, how many letters off) of the best known name that looks like it, or None"""
    q = plain(typed)
    if len(q) < LEAST_LETTERS:
        return None
    most = min(3, max(1, len(q) // 4))
    bits = _letters(q)
    words = len(q.split())
    best = None
    with _lock:
        index = _index
    for key, parts, name in index:
        whole = key[4:] if key.startswith("the ") else key
        pieces = [key, whole]
        # A longer name can be meant by its first words ("spidermn" for "Spider-Man: No Way Home" too)
        if len(parts) > words:
            pieces += [" ".join(parts[:words]), "".join(parts[: words + 1])]
        else:
            pieces.append(key.replace(" ", ""))
        limit = most if best is None else best[1] - 1
        for piece in pieces:
            if abs(len(piece) - len(q)) > limit or bin(bits ^ _letters(piece)).count("1") > 2 * limit:
                continue
            off = off_by(q, piece, limit)
            if off <= limit:
                if off == 0:
                    return name, 0
                # Only its first words were meant: "Spider-Man", not one of its movies
                best, limit = (name if piece in (key, whole) else _start_of(name, piece), off), off - 1
    return best


def _start_of(name, piece):
    """The front of [name] that reads as [piece], as it is really written"""
    want = piece.replace(" ", "")
    so_far = []
    for word in name.split():
        so_far.append(word)
        if plain(" ".join(so_far)).replace(" ", "") == want:
            return " ".join(so_far).rstrip(":,-–. ")
    return name


def route(method, path, query):
    """GET /api/search/spelling. Returns (status, answer)."""
    if method != "GET" or path != "/api/search/spelling":
        return 404, {"error": "Not found"}
    found = meant((query.get("q") or [""])[0][:80])
    return 200, {"name": found[0], "off": found[1]} if found and found[1] else {"name": "", "off": 0}
