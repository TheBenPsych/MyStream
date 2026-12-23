"""Harbor's music, books, audiobooks and manga pages, served from Tower's helper (Harbor redesign 3, the music and
books pick page; Ben said yes to all 11 on 2026-11-30).

Harbor is the face; until the switch-over (fixer step 3) the helper and the old apps still do the work: books and
audiobooks through Chaptarr, single songs through Lidarr with Soulseek after it, playlists and the Music Drop through
benflix_music. Harbor calls /api/harbor-media/... with its own Glowfin key (the glowfin-key file Harbor keeps in its
config folder, which the helper already reads for the Server page), so nobody copies a key by hand.

Everything here is Ben's (the owner's) only: Harbor's own pages are owner-only.
"""

import calendar as _calendar
import hmac
import json
import os
import re
import shutil
import threading
import time
import urllib.parse
import uuid

import benflix_books as books
import benflix_music as music

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

_lock = threading.RLock()
# Requests talk to Harbor (checklist line 17): the games helper hands these in when it starts
REQUESTS_FOLLOW = None  # () -> {"ok", "note"}: points Requests at Harbor or back at Seerr, as Harbor says
REQUESTS_TEST = None  # () -> link-test row for "seerr"
_dir = None  # /booksdata/harbor: this module's own notes (follows, narrator, checks, drafts, drop log)
_state = {"authors": [], "narrators": [], "checks": {}, "fixed": [], "drafts": {}, "keep": [], "drop": [], "named": {}}
_log_lines = []

BOOKS_DROP = os.path.join(books.MEDIA, "Books Drop")
NEEDS_YOU = "Couldn't sort"
CHECK_EVERY = 24 * 3600
KEEP_EVERY = 24 * 3600
NEWS_DAYS = 14


class MediaError(Exception):
    def __init__(self, status, message):
        super().__init__(message)
        self.status, self.message = status, message


def log(text):
    line = time.strftime("%Y-%m-%d %H:%M:%S ") + text
    _log_lines.append(line)
    del _log_lines[:-200]
    print("harbor-media: " + text, flush=True)


def _save():
    if not _dir:
        return
    p = os.path.join(_dir, "state.json")
    with _lock:
        data = json.dumps(_state)
    tmp = p + ".part"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(data)
    os.replace(tmp, p)


def start(data_dir):
    """Called once by the helper. data_dir is the books data folder (/booksdata)."""
    global _dir
    if not data_dir:
        return
    _dir = os.path.join(data_dir, "harbor")
    try:
        os.makedirs(_dir, exist_ok=True)
        with open(os.path.join(_dir, "state.json"), encoding="utf-8") as f:
            got = json.load(f)
        for k, v in got.items():
            if k in _state and isinstance(v, type(_state[k])):
                _state[k] = v
    except (OSError, ValueError) as _qe:
        _quiet.noted("harbor_media:start", _qe)
    books.FOLLOWED_AUTHORS = {books.author_key(a) for a in _state["authors"]}
    books.FAVOURITE_NARRATORS = list(_state["narrators"])
    books.CHAPTER_NAMES = _state["named"]
    threading.Thread(target=_loop, name="harbor-media", daemon=True).start()


def _loop():
    time.sleep(90)
    last_check = last_keep = 0.0
    while True:
        try:
            _books_drop_tick()
        except Exception as e:
            log(f"Books Drop problem: {e!r}")
        if time.time() - last_check > CHECK_EVERY:
            last_check = time.time()
            try:
                audio_checks_run(fix=True)
            except Exception as e:
                log(f"audiobook check problem: {e!r}")
        if time.time() - last_keep > KEEP_EVERY:
            last_keep = time.time()
            try:
                _keep_in_step()
            except Exception as e:
                log(f"playlist keep-in-step problem: {e!r}")
        time.sleep(120)


# ---------------------------------------------------------------------------
# Who may call: Harbor, with its own Glowfin key
# ---------------------------------------------------------------------------


def harbor_key_ok(sent, harbor_where):
    """True when [sent] is Harbor's Glowfin key. [harbor_where] is benflix_server_tools._harbor_where."""
    if not sent or harbor_where is None:
        return False
    try:
        _, key = harbor_where()
    except Exception:
        return False
    return bool(key) and hmac.compare_digest(str(sent).strip(), key)


def ben():
    """Ben's Jellyfin id (the admin music and books already remember), for asks made from Harbor"""
    return (music._state.get("admin") or {}).get("user") or ""


# ---------------------------------------------------------------------------
# Books: ebooks and audiobooks, one book per entry
# ---------------------------------------------------------------------------


def _format_of(t):
    out = {"id": t["id"], "added": t.get("added") or 0, "size": t.get("size") or 0}
    if t["kind"] == "book":
        out.update(ext=(t.get("ext") or "").lstrip(".").upper())
    return out


def _entry(t, other=None):
    m = books.meta_of(t) or {}
    e = t if t["kind"] == "book" else other
    a = t if t["kind"] == "audiobook" else other
    lead = e or a
    entry = {
        "id": lead["id"],
        "name": lead["name"],
        "author": lead.get("author") or m.get("author") or "",
        "series": lead.get("series") or books.clean_series(m.get("series"), lead["name"]),
        "seriesIndex": lead.get("seriesIndex"),
        "year": lead.get("year") or m.get("year"),
        "ol": (m.get("ol") or "").rsplit("/", 1)[-1],
        "ebook": _format_of(e) if e else None,
        "audiobook": _format_of(a) if a else None,
        "added": max(x.get("added") or 0 for x in (e, a) if x),
        "flag": "",
        "kind": "book",
    }
    if a and _state["checks"].get(a["id"], {}).get("what") == "missing":
        entry["flag"] = "missing"
    return entry


def shelf():
    with books._lock:
        titles = dict(books._lib["titles"])
    seen, out = set(), []
    for t in titles.values():
        if t["kind"] not in ("book", "audiobook") or t["id"] in seen:
            continue
        other = titles.get(t.get("linked")) if t.get("linked") else None
        seen.add(t["id"])
        if other:
            seen.add(other["id"])
        out.append(_entry(t, other))
    books._fill_series(out)
    out.sort(key=lambda x: books.natural(x["name"]))
    asked = []
    for r in books._state.get("requests") or []:
        if r.get("state") in ("no", "manga", "ready"):
            continue
        asked.append({"id": r["id"], "key": r.get("key"), "name": r.get("name"), "author": r.get("author"), "cover": r.get("cover"), "types": r.get("types") or [],
                      "state": r.get("state"), "words": books.words_for(r)})
    counts = {
        "all": len(out),
        "ebooks": sum(1 for x in out if x["ebook"]),
        "audiobooks": sum(1 for x in out if x["audiobook"]),
        "both": sum(1 for x in out if x["ebook"] and x["audiobook"]),
        "asked": len(asked),
    }
    size = sum((x["ebook"] or {}).get("size", 0) + (x["audiobook"] or {}).get("size", 0) for x in out)
    return {"books": out, "asked": asked, "counts": counts, "bytes": size, "chaptarr": bool(books.CH_URL), "scanned": books._lib.get("scanned") or 0,
            "folders": {k: [os.path.relpath(p, books.MEDIA) for p in books.section_dirs(k)] for k in ("book", "audiobook")}}


def _request_for(entry):
    key = "ol:" + entry["ol"] if entry.get("ol") else None
    for r in books._state.get("requests") or []:
        if r.get("state") in ("no", "manga"):
            continue
        if (key and r.get("key") == key) or (books.norm(r.get("name")) == books.norm(entry["name"]) and books.author_key(r.get("author") or "") == books.author_key(entry["author"])):
            return r
    return None


def book_page(tid):
    with books._lock:
        t = books._lib["titles"].get(tid)
        titles = dict(books._lib["titles"])
    if not t:
        raise MediaError(404, "That book isn't on Tower any more.")
    other = titles.get(t.get("linked")) if t.get("linked") else None
    entry = _entry(t, other)
    m = books.meta_of(other if t["kind"] == "audiobook" and other else t) or {}
    entry["desc"] = t.get("desc") or (other or {}).get("desc") or m.get("desc") or ""
    if entry["ebook"]:
        e = t if t["kind"] == "book" else other
        entry["ebook"]["words"] = f"{entry['ebook']['ext']} · {_size(e.get('size'))} · arrived {_day(e.get('added'))}"
    if entry["audiobook"]:
        a = t if t["kind"] == "audiobook" else other
        try:
            ab = books.audio_book(a)
        except Exception:
            ab = {"seconds": 0, "narrator": "", "missing": 0, "chapters": []}
        entry["audiobook"].update(seconds=round(ab["seconds"]), narrator=ab["narrator"], missing=ab["missing"], chapters=len(ab["chapters"]))
        bits = [_hours(ab["seconds"])]
        if ab["narrator"]:
            bits.append(f"read by {ab['narrator']}")
        if ab["missing"]:
            bits.append(f"{ab['missing']} chapters missing")
        entry["audiobook"]["words"] = " · ".join(b for b in bits if b)
    r = _request_for(entry)
    entry["request"] = None
    if r:
        entry["request"] = {"id": r["id"], "types": r.get("types") or [], "state": r.get("state"), "words": books.words_for(r), "problem": r.get("problem")}
    # The book's story in one line
    have = [k for k in ("ebook", "audiobook") if entry[k]]
    if len(have) == 2:
        story = "The ebook and the audiobook are both here."
    else:
        here, gone = ("ebook", "audiobook") if have == ["ebook"] else ("audiobook", "ebook")
        story = f"The {here} is here. The {gone} is not"
        if r and gone in (r.get("types") or []) and r.get("state") in ("searching", "downloading", "problem"):
            story += f": Tower is looking for it ({books.words_for(r).lower()})."
        else:
            story += "."
    entry["story"] = story
    entry["series_books"] = _series_books(entry, titles)
    return entry


def _series_books(entry, titles):
    """The other books of the series: what's here in each format, and the gaps (numbers with no book here)"""
    if not entry.get("series"):
        return []
    key = books.norm(entry["series"])
    found = {}
    for t in titles.values():
        if t["kind"] not in ("book", "audiobook"):
            continue
        s = t.get("series") or books.clean_series((books.meta_of(t) or {}).get("series"), t["name"])
        if books.norm(s) != key:
            continue
        idx = t.get("seriesIndex")
        k = idx if idx is not None else books.norm(t["name"])
        row = found.setdefault(k, {"name": t["name"], "index": idx, "id": t["id"], "ebook": False, "audiobook": False})
        row["ebook" if t["kind"] == "book" else "audiobook"] = True
    rows = sorted(found.values(), key=lambda x: (x["index"] is None, x["index"] or 0, books.natural(x["name"])))
    nums = sorted({int(x["index"]) for x in rows if isinstance(x["index"], (int, float)) and float(x["index"]).is_integer()})
    if nums:
        for n in range(1, nums[-1]):
            if n not in nums:
                rows.append({"name": f"Book {n}", "index": n, "id": None, "ebook": False, "audiobook": False, "gap": True})
    rows.sort(key=lambda x: (x["index"] is None, x["index"] or 0))
    return rows[:40]


def _size(n):
    n = n or 0
    for unit in ("B", "KB", "MB", "GB"):
        if n < 1024 or unit == "GB":
            return f"{n:.0f} {unit}" if unit in ("B", "KB") else f"{n:.1f} {unit}"
        n /= 1024.0
    return f"{n:.1f} GB"


def _day(ts):
    return time.strftime("%b %d", time.localtime(ts or time.time())).replace(" 0", " ")


def _hours(seconds):
    seconds = int(seconds or 0)
    h, m = seconds // 3600, (seconds % 3600) // 60
    return f"About {h} h {m} min" if h else f"About {m} min"


def get_book(body):
    """Get it for me: one format of a book (on the shelf or from a search)"""
    fmt = str(body.get("format") or "")
    if fmt not in ("ebook", "audiobook", "both"):
        raise MediaError(400, "Ebook or audiobook?")
    types = ["ebook", "audiobook"] if fmt == "both" else [fmt]
    tid = str(body.get("id") or "")
    key = str(body.get("key") or "")
    name, author, cover = str(body.get("name") or ""), str(body.get("author") or ""), body.get("cover")
    if tid:
        page = book_page(tid)
        if not page.get("ol"):
            raise MediaError(409, "Tower hasn't looked this book up yet, so it can't ask for it. Try again in a few minutes.")
        key, name, author = "ol:" + page["ol"], page["name"], page["author"]
    if not key:
        raise MediaError(400, "Which book?")
    got = books.ask(ben() or "harbor", "Ben", True, {"key": key, "name": name, "author": author, "cover": cover, "year": body.get("year"), "types": types})
    return {"words": got.get("words") or "Asked for.", "request": got.get("request")}


# ---------- Choose a copy (Chaptarr's results, best first, with plain reasons) ----------

_authors_cache = {"at": 0.0, "list": []}


def _ch_authors():
    if time.time() - _authors_cache["at"] > 600:
        _authors_cache.update(at=time.time(), list=books.ch("GET", "/api/v1/author") or [])
    return _authors_cache["list"]


def _ch_book(name, author, fmt):
    """Chaptarr's record of one format of a book, or None"""
    ak = books.author_key(author)
    for a in _ch_authors():
        if books.author_key(a.get("authorName") or "") != ak:
            continue
        for b in books.ch("GET", f"/api/v1/book?authorId={a.get('id')}") or []:
            if books.link_key(b.get("title") or "") == books.link_key(name):
                return books._book_formats(b).get(fmt)
    return None


REASONS = (
    (r"mismatch", "The name doesn't spell out the author"),
    (r"quality", "Not a format your rule takes"),
    (r"size", "Bigger or smaller than a normal copy"),
    (r"seeder", "Nobody is sharing it right now"),
    (r"language", "Not in English"),
    (r"already", "You already have this copy"),
    (r"blocklist|blocked", "Turned down before"),
)


def _plain(reason):
    low = str(reason or "").lower()
    for pat, words in REASONS:
        if re.search(pat, low):
            return words
    return str(reason or "")[:120]


def copies(tid, fmt, name="", author=""):
    if fmt not in ("ebook", "audiobook"):
        raise MediaError(400, "Ebook or audiobook?")
    if tid:
        page = book_page(tid)
        name, author = page["name"], page["author"]
    b = _ch_book(name, author, fmt)
    if not b:
        raise MediaError(404, f"Chaptarr doesn't have the {fmt} of {name} on its list yet. Press Get it for me first; then the copies show here.")
    res = books.ch("GET", f"/api/v1/release?bookId={b['id']}", timeout=180) or []
    if isinstance(res, dict):
        res = (res.get("releases") or []) + (res.get("hiddenReleases") or [])
    fav = [books.norm(n) for n in _state["narrators"] if n]
    out = []
    for x in res:
        why = [_plain(r.get("reason") if isinstance(r, dict) else r) for r in (x.get("rejectionDetails") or x.get("rejections") or [])]
        title = str(x.get("title") or "")
        narr = next((n for n in _state["narrators"] if n and books.norm(n) in books.norm(title)), "")
        out.append({
            "guid": x.get("guid"), "indexerId": x.get("indexerId"), "bookId": b["id"], "name": title, "size": x.get("size") or 0,
            "site": x.get("indexer") or "", "seeders": x.get("seeders"), "protocol": x.get("protocol") or "", "ok": bool(x.get("approved")),
            "why": [w for w in dict.fromkeys(why) if w], "narrator": narr, "hours": round((x.get("ageHours") or 0) / 24),
        })
    out.sort(key=lambda c: (not c["ok"], not c["narrator"] if fav else False, -(min(c["seeders"] or 0, 50))))
    return {"book": name, "format": fmt, "copies": out[:60]}


def take_copy(body):
    for k in ("guid", "indexerId", "bookId"):
        if body.get(k) in (None, ""):
            raise MediaError(400, "Which copy?")
    books.ch("POST", "/api/v1/release", {"guid": body["guid"], "indexerId": body["indexerId"], "bookId": body["bookId"]}, timeout=120)
    log(f"Ben chose a copy by hand in Angler: {str(body.get('name') or body['guid'])[:120]}")
    return {"words": "Taken. It shows under Downloads in a moment."}


# ---------------------------------------------------------------------------
# Audiobook checks: missing chapters, narrator saved as author, wrong folder, loose files with no names
# ---------------------------------------------------------------------------

GENERIC = re.compile(r"(?i)^(chapter|track|part|ch)?\s*\d{1,3}$")


def _right_author(t, titles):
    """The real author of an audiobook: its ebook's, else the one Open Library gave"""
    other = titles.get(t.get("linked")) if t.get("linked") else None
    if other and other.get("author"):
        return other["author"]
    return books.clean_author((books.meta_of(t) or {}).get("author") or "")


def _check_one(t, titles):
    try:
        ab = books.audio_book(t)
    except Exception:
        return None
    folder = t.get("folder") or ""
    rel = os.path.relpath(folder, books.MEDIA) if folder else ""
    parts = rel.split(os.sep)
    have = len(ab["chapters"])
    if ab["missing"]:
        return {"what": "missing", "words": f"{have} of {have + ab['missing']} chapters · {ab['missing']} missing", "fix": "copy"}
    right = _right_author(t, titles)
    folder_author = t.get("author") or ""
    if right and folder_author and books.author_key(right) != books.author_key(folder_author) and len(parts) == 3:
        narrator_like = ab["narrator"] and books.author_key(ab["narrator"]) == books.author_key(folder_author)
        tags_narrator = False
        try:
            tags = books.probe(t["files"][0])[1]
            tags_narrator = any(books.author_key(tags.get(k) or "") == books.author_key(folder_author) for k in ("narrator", "composer"))
        except Exception as _qe:
            _quiet.noted("harbor_media:_check_one", _qe)
        what = "narrator" if (narrator_like or tags_narrator) else "folder"
        words = f"The narrator ({folder_author}) was saved as the author" if what == "narrator" else f"Book was in the wrong author folder ({folder_author})"
        return {"what": what, "words": words, "fix": "move", "to": right}
    titles_now = [c["title"] for c in ab["chapters"]]
    if len(t.get("files") or []) > 3 and all(GENERIC.match(x.strip()) or x.startswith("Chapter ") for x in titles_now) and t["id"] not in _state["named"]:
        return {"what": "names", "words": f"{len(t['files'])} loose {os.path.splitext(t['files'][0])[1].lstrip('.').upper()} files, no chapter names", "fix": "name"}
    return None


def audio_checks_run(fix=False):
    with books._lock:
        titles = dict(books._lib["titles"])
    found = {}
    for t in titles.values():
        if t["kind"] != "audiobook":
            continue
        c = _check_one(t, titles)
        if c:
            c.update(id=t["id"], name=t["name"], author=t.get("author") or "")
            found[t["id"]] = c
    with _lock:
        _state["checks"] = found
    if fix:
        for c in list(found.values()):
            if c["fix"] in ("move", "name"):
                try:
                    fix_check(c["id"], quiet=True)
                except MediaError as e:
                    log(f"Couldn't fix {c['name']}: {e.message}")
    _save()
    return audio_checks()


def audio_checks():
    with _lock:
        need = [dict(c) for c in _state["checks"].values()]
        fixed = list(_state["fixed"][-30:])
    need.sort(key=lambda c: (c["what"] != "missing", books.natural(c["name"])))
    return {"needs": need, "fixed": list(reversed(fixed)), "narrators": list(_state["narrators"]),
            "words": f"{sum(1 for c in need if c['what'] == 'missing')} need a fuller copy · {len(fixed)} fixed by Angler"}


def fix_check(tid, quiet=False):
    with books._lock:
        titles = dict(books._lib["titles"])
    t = titles.get(tid)
    c = _state["checks"].get(tid)
    if not t or not c:
        raise MediaError(404, "That audiobook has no problem to fix any more.")
    if c["fix"] == "move":
        folder = t["folder"]
        roots = [r for r in books.section_dirs("audiobook") if folder.startswith(r + os.sep)]
        if not roots:
            raise MediaError(409, "That audiobook isn't in an Audiobooks folder.")
        dest = os.path.join(roots[0], music.safe(c["to"]), os.path.basename(folder))
        if os.path.exists(dest):
            raise MediaError(409, f"{c['to']} already has a folder called {os.path.basename(folder)}.")
        os.makedirs(os.path.dirname(dest), exist_ok=True)
        shutil.move(folder, dest)
        old_author = os.path.dirname(folder)
        try:
            if not os.listdir(old_author):
                os.rmdir(old_author)
        except OSError as _qe:
            _quiet.noted("harbor_media:fix_check", _qe)
        done = "Fixed" if c["what"] == "narrator" else "Moved"
        undo = {"from": dest, "to": folder}
    elif c["fix"] == "name":
        other = titles.get(t.get("linked")) if t.get("linked") else None
        names = []
        if other and other.get("ext") == ".epub":
            try:
                names = [x["title"] for x in books.epub_cached(other["path"])["chapters"]]
            except Exception:
                names = []
        n = len(t["files"])
        if len(names) != n:
            names = [f"Chapter {i + 1}" for i in range(n)]
            done = "Numbered"
        else:
            done = "Named from the book"
        _state["named"][tid] = names
        books.CHAPTER_NAMES = _state["named"]
        undo = {"names": tid}
    else:
        raise MediaError(400, "This one needs a fuller copy: use Get a full copy.")
    with _lock:
        _state["checks"].pop(tid, None)
        _state["fixed"].append({"id": tid, "name": t["name"], "words": c["words"], "done": done, "at": int(time.time()), "undo": undo})
        del _state["fixed"][:-100]
    _save()
    books._kick.set()
    if not quiet:
        log(f"{done}: {t['name']}")
    return audio_checks()


def undo_fix(at):
    with _lock:
        f = next((x for x in _state["fixed"] if x.get("at") == at and x.get("undo")), None)
    if not f:
        raise MediaError(404, "Nothing to put back.")
    u = f["undo"]
    if u.get("from"):
        if os.path.exists(u["to"]) or not os.path.exists(u["from"]):
            raise MediaError(409, "The old folder is back already, or the book moved again.")
        os.makedirs(os.path.dirname(u["to"]), exist_ok=True)
        shutil.move(u["from"], u["to"])
    elif u.get("names"):
        _state["named"].pop(u["names"], None)
    with _lock:
        f["undo"] = None
        f["done"] = "Put back"
    _save()
    books._kick.set()
    return audio_checks()


def set_narrators(body):
    names = [str(n).strip()[:80] for n in (body.get("narrators") or []) if str(n).strip()][:12]
    with _lock:
        _state["narrators"] = names
    books.FAVOURITE_NARRATORS = names
    _save()
    return audio_checks()


# ---------------------------------------------------------------------------
# Follow authors (new books added by themselves, with Undo)
# ---------------------------------------------------------------------------


def authors():
    with books._lock:
        titles = list(books._lib["titles"].values())
    counts = {}
    for t in titles:
        if t["kind"] in ("book", "audiobook") and t.get("author"):
            k = books.author_key(t["author"])
            row = counts.setdefault(k, {"name": t["author"], "books": 0})
            row["books"] += 1
    followed = {books.author_key(a) for a in _state["authors"]}
    out = [{"name": v["name"], "books": v["books"], "following": k in followed} for k, v in counts.items()]
    for a in _state["authors"]:
        if books.author_key(a) not in counts:
            out.append({"name": a, "books": 0, "following": True})
    out.sort(key=lambda x: (not x["following"], -x["books"], books.natural(x["name"])))
    return {"authors": out[:400]}


def follow_author(body):
    name = str(body.get("name") or "").strip()[:120]
    on = bool(body.get("on"))
    if not name:
        raise MediaError(400, "Which author?")
    k = books.author_key(name)
    with _lock:
        _state["authors"] = [a for a in _state["authors"] if books.author_key(a) != k] + ([name] if on else [])
        books.FOLLOWED_AUTHORS = {books.author_key(a) for a in _state["authors"]}
    _save()
    words = f"Following {name}: new books come in by themselves." if on else f"Stopped following {name}."
    if books.CH_URL:
        try:
            a = next((x for x in _ch_authors() if books.author_key(x.get("authorName") or "") == k), None)
            if a:
                full = books.ch("GET", f"/api/v1/author/{a['id']}") or a
                change = {"monitorNewItems": "all" if on else "none"}
                for f in ("ebook", "audiobook"):
                    if f"{f}MonitorNewItems" in full:
                        change[f"{f}MonitorNewItems"] = "all" if on else "none"
                books.ch("PUT", f"/api/v1/author/{a['id']}", dict(full, **change))
            elif on:
                words += " Chaptarr doesn't know this author yet; ask for one of their books first."
        except books.BooksError as e:
            words += f" (Chaptarr: {e.message})"
    return {"words": words, **authors()}


def news():
    """New books by followed authors that Chaptarr added by itself in the last two weeks"""
    if not books.CH_URL or not _state["authors"]:
        return {"books": []}
    followed = {books.author_key(a) for a in _state["authors"]}
    since = time.time() - NEWS_DAYS * 86400
    out = []
    asked = {books.norm(r.get("name")) for r in books._state.get("requests") or []}
    try:
        for a in _ch_authors():
            if books.author_key(a.get("authorName") or "") not in followed:
                continue
            for b in books.ch("GET", f"/api/v1/book?authorId={a.get('id')}") or []:
                added = _ts(b.get("added"))
                if not b.get("monitored") or added < since or books.norm(b.get("title")) in asked:
                    continue
                here = bool(b.get("hasFiles") or ((b.get("statistics") or {}).get("bookFileCount") or 0))
                out.append({"id": b["id"], "name": b.get("title") or "", "author": a.get("authorName") or "", "format": b.get("mediaType") or "ebook",
                            "release": (b.get("releaseDate") or "")[:10], "here": here, "added": int(added)})
    except books.BooksError as e:
        return {"books": [], "error": e.message}
    out.sort(key=lambda x: -x["added"])
    return {"books": out[:30]}


def undo_news(body):
    bid = body.get("id")
    if not isinstance(bid, int):
        raise MediaError(400, "Which book?")
    books.ch("PUT", "/api/v1/book/monitor", {"bookIds": [bid], "monitored": False})
    return {"words": "Undone: Angler won't get that book."}


def _ts(text):
    try:
        return _calendar.timegm(time.strptime(str(text)[:19], "%Y-%m-%dT%H:%M:%S"))
    except (TypeError, ValueError):
        return 0.0


# ---------------------------------------------------------------------------
# Songs: just this song, with a preview first
# ---------------------------------------------------------------------------


def songs(q):
    found = music.search(q)
    return {"songs": found.get("songs") or []}


def get_song(body):
    sid = body.get("id")
    if not sid and body.get("title"):
        q = f'artist:"{body.get("artist") or ""}" track:"{body["title"]}"' if body.get("artist") else str(body["title"])
        hits = music.deezer("/search", q=q, limit=5).get("data") or []
        want = str(body.get("album") or "")
        pick = next((h for h in hits if music.same_song(h.get("title"), body["title"]) and (not want or music.same((h.get("album") or {}).get("title"), want))), None)
        pick = pick or next((h for h in hits if music.same_song(h.get("title"), body["title"])), None)
        if not pick:
            raise MediaError(404, "Couldn't find that song in the music catalogue.")
        sid = pick["id"]
    return music.ask("song", sid)


# ---------------------------------------------------------------------------
# Playlists: load it first, untick what you don't want, then get the rest (optionally kept in step)
# ---------------------------------------------------------------------------


def _match(a, s):
    """One playlist line -> the catalogue's song (Deezer), or None"""
    if a == "deezer":
        t = music.deezer(f"/track/{s}")
        return t if t.get("id") else None
    q = f'artist:"{a}" track:"{s}"' if a else s
    found = music.deezer("/search", q=q, limit=5).get("data") or []
    if not found and a:
        found = music.deezer("/search", q=f"{a} {s}", limit=5).get("data") or []
    return next((x for x in found if music.same(x.get("title"), s)), found[0] if found else None)


def playlist_load(body):
    link = str(body.get("link") or "").strip()
    if not link:
        raise MediaError(400, "Paste a playlist link or a list of songs first.")
    if "music.apple.com" in link:
        name, raw = _apple_music(link)
    else:
        name, raw = music._read_playlist(link)
    name = name or "Pasted list"
    if not raw:
        raise MediaError(400, "That playlist looks empty.")
    try:
        have = set(music._have_songs())
    except OSError:
        have = set()
    rows, lost = [], []
    for a, s in raw[:500]:
        try:
            t = _match(a, s)
        except Exception:
            t = None
        if not t:
            lost.append({"artist": a if a != "deezer" else "", "title": s if a != "deezer" else ""})
            continue
        one = music._song(t)
        here = music._owned(one, have)
        rows.append({"id": t["id"], "title": one.get("title"), "artist": one.get("artist"), "album": one.get("album"), "cover": one.get("cover"),
                     "seconds": t.get("duration") or 0, "here": bool(here)})
    draft = uuid.uuid4().hex[:12]
    with _lock:
        _state["drafts"] = {k: v for k, v in _state["drafts"].items() if time.time() - v.get("at", 0) < 86400}
        _state["drafts"][draft] = {"at": time.time(), "link": link if re.match(r"https?://", link) else "", "name": name, "songs": rows}
    _save()
    return {"draft": draft, "name": name, "songs": rows, "lost": lost[:100], "here": sum(1 for r in rows if r["here"])}


def _apple_music(link):
    """Apple Music's public playlist page: its name and songs from the page's own song list (JSON-LD)"""
    try:
        html = music._http(link, raw=True, headers={"User-Agent": music.UA, "Accept": "text/html"}, timeout=30)
    except Exception:
        raise MediaError(502, "Couldn't open that Apple Music page.")
    html = html.decode("utf-8", "replace") if isinstance(html, bytes) else str(html)
    name, songs = "", []
    for block in re.findall(r'<script[^>]+application/ld\+json[^>]*>(.*?)</script>', html, re.S):
        try:
            j = json.loads(block)
        except ValueError:
            continue
        for item in j if isinstance(j, list) else [j]:
            if not isinstance(item, dict) or "MusicPlaylist" not in str(item.get("@type")):
                continue
            name = item.get("name") or name
            for t in item.get("track") or []:
                if not isinstance(t, dict) or not t.get("name"):
                    continue
                by = t.get("byArtist") or {}
                artist = by.get("name") if isinstance(by, dict) else (by[0].get("name") if isinstance(by, list) and by and isinstance(by[0], dict) else "")
                songs.append((artist or "", t["name"]))
    if not songs:
        raise MediaError(400, "Couldn't read the songs on that Apple Music page. Paste the songs as lines like 'Artist - Song' instead.")
    return name, songs


def playlist_get(body):
    draft = _state["drafts"].get(str(body.get("draft") or ""))
    if not draft:
        raise MediaError(404, "Load the playlist again first (loaded lists are kept for a day).")
    pick = {int(x) for x in body.get("ids") or [] if str(x).isdigit()}
    songs_ = [s for s in draft["songs"] if s["id"] in pick or s["here"]]
    if not songs_:
        raise MediaError(400, "Tick at least one song.")
    name = (str(body.get("name") or "") or draft["name"] or "Imported playlist").strip()[:80]
    p = {
        "id": uuid.uuid4().hex[:12], "name": name, "created": time.time(), "state": "reading", "make": body.get("playlist", True) is not False,
        "songs": [{"deezer": s["id"]} for s in songs_],
    }
    with music._lock:
        music._state["playlists"].insert(0, p)
        music._save()
    threading.Thread(target=music._playlist_read, args=(p,), name="music-playlist", daemon=True).start()
    if body.get("keep") and draft.get("link"):
        unticked = [s["id"] for s in draft["songs"] if s["id"] not in pick and not s["here"]]
        with _lock:
            _state["keep"] = [k for k in _state["keep"] if k.get("link") != draft["link"]]
            _state["keep"].append({"link": draft["link"], "playlist": p["id"], "name": name, "known": [s["id"] for s in draft["songs"]], "skip": unticked, "at": time.time()})
    _save()
    log(f"Angler: getting playlist {name} ({len(songs_)} songs{', kept in step' if body.get('keep') else ''})")
    return {"playlist": music._playlist_public(p), "words": f"Getting {sum(1 for s in songs_ if not s['here'])} songs."}


def _keep_in_step():
    """Once a day: songs added to a kept-in-step playlist since last time are asked for and added"""
    for k in list(_state["keep"]):
        try:
            _, raw = music._read_playlist(k["link"])
        except Exception as e:
            log(f"Couldn't read {k['name']} again: {e!r}")
            continue
        new = []
        for a, s in raw[:1000]:
            try:
                t = _match(a, s)
            except Exception:
                t = None
            if t and t["id"] not in k["known"]:
                k["known"].append(t["id"])
                new.append(t["id"])
        k["at"] = time.time()
        if not new:
            continue
        with music._lock:
            p = next((x for x in music._state["playlists"] if x["id"] == k["playlist"]), None)
            if p is None:
                _state["keep"].remove(k)
                continue
            p["songs"] += [{"deezer": i} for i in new]
            p["state"] = "reading"
            music._save()
        threading.Thread(target=music._playlist_read, args=(p,), name="music-playlist", daemon=True).start()
        log(f"{k['name']}: {len(new)} new songs on the playlist")
    _save()


def playlists():
    with music._lock:
        pls = [music._playlist_public(p) for p in music._state.get("playlists") or []]
    kept = {k["playlist"] for k in _state["keep"]}
    for p in pls:
        p["keep"] = p["id"] in kept
    return {"playlists": pls[:40]}


def keep_off(pid):
    with _lock:
        _state["keep"] = [k for k in _state["keep"] if k.get("playlist") != pid]
    _save()
    return playlists()


# ---------------------------------------------------------------------------
# Drop folders: Music Drop (benflix_music) and Books Drop (here)
# ---------------------------------------------------------------------------


def _drop_say(text):
    with _lock:
        _state["drop"].append({"at": int(time.time()), "text": text})
        del _state["drop"][:-60]


def _ebook_info(path):
    ext = os.path.splitext(path)[1].lower()
    info = {}
    if ext == ".epub":
        try:
            info = books._epub_meta(path)
        except Exception:
            info = {}
    opf = os.path.join(os.path.dirname(path), "metadata.opf")
    if not info.get("title") and os.path.isfile(opf):
        info = books._opf_file(opf)
    author = books.clean_author(info.get("author") or "")
    title = books.tidy_title(info.get("title") or "")
    if not title:
        m = re.match(r"(.+?)\s+-\s+(.+)", books.tidy_name(os.path.splitext(os.path.basename(path))[0]))
        if m:
            author, title = author or books.clean_author(m.group(1)), m.group(2)
    return author, title


def _audio_info(folder, files):
    try:
        tags = books.probe(files[0])[1]
    except Exception:
        tags = {}
    author = books.clean_author(tags.get("album_artist") or tags.get("artist") or "")
    title = books.tidy_title(tags.get("album") or "")
    if not title:
        m = re.match(r"(.+?)\s+-\s+(.+)", books.tidy_name(os.path.basename(folder)))
        if m:
            author, title = author or books.clean_author(m.group(1)), m.group(2)
    return author, title


def _settled(paths, wait=120):
    now = time.time()
    for p in paths:
        try:
            if now - os.path.getmtime(p) < wait:
                return False
        except OSError:
            return False
    return True


def _books_drop_tick():
    if not os.path.isdir(BOOKS_DROP):
        try:
            os.makedirs(BOOKS_DROP, exist_ok=True)
        except OSError:
            return
    ebook_root = (books.section_dirs("book") or [os.path.join(books.MEDIA, "Books")])[0]
    audio_root = (books.section_dirs("audiobook") or [os.path.join(books.MEDIA, "Audiobooks")])[0]
    moved = 0
    for folder, dirs, files in os.walk(BOOKS_DROP):
        if NEEDS_YOU in os.path.relpath(folder, BOOKS_DROP).split(os.sep):
            dirs[:] = []
            continue
        sounds = sorted([f for f in files if os.path.splitext(f)[1].lower() in books.AUDIO], key=books.natural)
        reads = [f for f in files if os.path.splitext(f)[1].lower() in books.EBOOK]
        if sounds and folder != BOOKS_DROP:
            paths = [os.path.join(folder, f) for f in sounds]
            if not _settled(paths):
                continue
            author, title = _audio_info(folder, paths)
            dirs[:] = []
            moved += _place([folder], author, title, audio_root, whole_folder=True)
            continue
        for f in reads + (sounds if folder == BOOKS_DROP else []):
            p = os.path.join(folder, f)
            if not _settled([p]):
                continue
            if os.path.splitext(f)[1].lower() in books.AUDIO:
                author, title = _audio_info(folder, [p])
                moved += _place([p], author, title, audio_root)
            else:
                author, title = _ebook_info(p)
                moved += _place([p], author, title, ebook_root)
    if moved:
        books._kick.set()
        _save()


def _place(paths, author, title, root, whole_folder=False):
    name = paths[0] if whole_folder else os.path.basename(paths[0])
    if not author or not title:
        dest = os.path.join(BOOKS_DROP, NEEDS_YOU, os.path.basename(name))
        if os.path.abspath(paths[0]) != os.path.abspath(dest) and not os.path.exists(dest):
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            shutil.move(paths[0], dest)
            _drop_say(f"Couldn't work out: {os.path.basename(name)}")
        return 0
    target = os.path.join(root, music.safe(author), music.safe(title))
    if whole_folder:
        if os.path.exists(target):
            target = target + f" ({time.strftime('%Y%m%d')})"
        os.makedirs(os.path.dirname(target), exist_ok=True)
        shutil.move(paths[0], target)
    else:
        os.makedirs(target, exist_ok=True)
        dest = os.path.join(target, os.path.basename(paths[0]))
        if os.path.exists(dest):
            _drop_say(f"Already there: {author} · {title}")
            return 0
        shutil.move(paths[0], dest)
    kind = "audiobook" if root in books.section_dirs("audiobook") or "audio" in root.lower() else "ebook"
    _drop_say(f"{os.path.basename(name)} filed as {author} · {title} · {kind}")
    return 1


def drops():
    def waiting(folder, exts):
        n = 0
        for f, d, files in os.walk(folder):
            if NEEDS_YOU in f:
                continue
            n += sum(1 for x in files if os.path.splitext(x)[1].lower() in exts)
        return n

    music_left = os.path.join(music.LEFT, "Couldn't sort")
    out = {
        "music": {
            "folder": os.path.relpath(music.DROP, books.MEDIA), "waiting": waiting(music.DROP, music.AUDIO) if os.path.isdir(music.DROP) else 0,
            "sorted": [{"text": x[16:].strip(), "at": x[:15].strip()} for x in list(music._drop["lines"])[-15:]][::-1],
            "needs": sorted(os.listdir(music_left))[:40] if os.path.isdir(music_left) else [],
        },
        "books": {
            "folder": os.path.relpath(BOOKS_DROP, books.MEDIA), "waiting": waiting(BOOKS_DROP, books.AUDIO | books.EBOOK) if os.path.isdir(BOOKS_DROP) else 0,
            "sorted": [{"text": x["text"], "at": time.strftime("%d %b %H:%M", time.localtime(x["at"]))} for x in _state["drop"][-15:]][::-1],
            "needs": sorted(os.listdir(os.path.join(BOOKS_DROP, NEEDS_YOU)))[:40] if os.path.isdir(os.path.join(BOOKS_DROP, NEEDS_YOU)) else [],
        },
    }
    return out


def drop_tell(body):
    kind = str(body.get("kind") or "")
    name = os.path.basename(str(body.get("file") or ""))
    if not name or name.startswith("."):
        raise MediaError(400, "Which file?")
    if kind == "music":
        src = os.path.join(music.LEFT, "Couldn't sort", name)
        artist, title = str(body.get("artist") or "").strip(), str(body.get("title") or "").strip()
        if not os.path.isfile(src) or not artist or not title:
            raise MediaError(400, "Say the artist and the song name.")
        tags = {"artist": artist, "album_artist": artist, "title": title, "album": str(body.get("album") or "").strip() or "Singles"}
        music._retag(src, tags)
        music.sort_files([src], os.path.dirname(src), "apply", music._drop_say, convert=True, look_up=False)
        return drops()
    if kind == "books":
        src = os.path.join(BOOKS_DROP, NEEDS_YOU, name)
        author, title = str(body.get("author") or "").strip(), str(body.get("title") or "").strip()
        if not os.path.exists(src) or not author or not title:
            raise MediaError(400, "Say the author and the book name.")
        audio = os.path.isdir(src) or os.path.splitext(src)[1].lower() in books.AUDIO
        root = (books.section_dirs("audiobook" if audio else "book") or [os.path.join(books.MEDIA, "Audiobooks" if audio else "Books")])[0]
        _place([src], author, title, root, whole_folder=os.path.isdir(src))
        books._kick.set()
        _save()
        return drops()
    raise MediaError(400, "Music or books?")


# ---------------------------------------------------------------------------
# Calendar, switch-over, manga reading place
# ---------------------------------------------------------------------------


def calendar(start, end):
    if not books.CH_URL:
        return {"dates": []}
    try:
        got = books.ch("GET", f"/api/v1/calendar?start={urllib.parse.quote(start)}&end={urllib.parse.quote(end)}&unmonitored=false&includeAuthor=true") or []
    except books.BooksError as e:
        return {"dates": [], "error": e.message}
    out = []
    for b in got:
        here = bool(b.get("hasFiles") or ((b.get("statistics") or {}).get("bookFileCount") or 0))
        out.append({"date": (b.get("releaseDate") or "")[:10], "name": b.get("title") or "", "author": ((b.get("author") or {}).get("authorName")) or "",
                    "format": b.get("mediaType") or "ebook", "here": here})
    return {"dates": out}


def kinds():
    """Who does songs, ebooks and audiobooks today, and how asks have gone (for Harbor's switch-over cards)"""
    week = time.time() - 7 * 86400
    reqs = books._state.get("requests") or []

    def stuck(fmt):
        return sum(1 for r in reqs if fmt in (r.get("types") or []) and r.get("state") in ("searching", "problem") and (r.get("at") or 0) < week)

    def never(fmt):
        mine = [r for r in reqs if fmt in (r.get("types") or []) and r.get("state") in ("ready", "cant", "searching", "downloading", "problem")]
        return sum(1 for r in mine if r.get("state") == "cant"), len(mine)

    sreqs = [r for r in music._state.get("requests") or [] if r.get("kind") == "song"]
    out = {
        "songs": {"by": "Glowfin helper" + (" + Soulseek" if music._slsk_on() else ""), "on": bool(music.LIDARR_URL or music._slsk_on()),
                  "stuck": sum(1 for r in sreqs if r.get("state") not in ("ready", "not_found") and (r.get("created") or 0) < week),
                  "notFound": sum(1 for r in sreqs if r.get("state") == "not_found"), "asked": len(sreqs)},
    }
    for fmt in ("ebook", "audiobook"):
        cant, asked = never(fmt)
        out[fmt + "s"] = {"by": "Chaptarr", "on": bool(books.CH_URL), "stuck": stuck(fmt), "notFound": cant, "asked": asked}
    return out


def reading(name):
    """Ben's place in a manga in Glowfin: the chapter or volume number he's on"""
    uid = ben()
    if not uid:
        return {"at": None}
    key = books.norm(name)
    with books._lock:
        t = next((x for x in books._lib["titles"].values() if x["kind"] in ("manga", "comic") and books.norm(x["name"]) == key), None)
    if not t:
        return {"at": None}
    u = books._user(uid)
    p = u["place"].get(t["id"]) or {}
    vol = books._lib["vols"].get(p.get("vol") or "")
    done = [books._lib["vols"][v]["num"] for v in t.get("vols") or [] if v in u["done"]]
    return {"at": vol["num"] if vol else None, "unit": vol["unit"] if vol else None, "readTo": max(done) if done else None}


# ---------------------------------------------------------------------------
# A file just came in through Harbor (fixers 12 and 13, Ben said yes 2026-11-30)
# ---------------------------------------------------------------------------


def _from_harbor(path):
    """Harbor sees Homelab/Media at /data, the helper at /media"""
    import benflix_server_tools as tools

    p = os.path.normpath(str(path or ""))
    if p.startswith("/data/"):
        p = tools.MEDIA + p[len("/data"):]
    if not p.startswith(tools.MEDIA + "/") or ".." in p.split("/"):
        return None
    return p


def arrived(body):
    """Harbor tells the helper about each new file as it lands. A better copy gets its first "date added" back in
    Jellyfin right away (benflix_arrivals), and every new file gets the track tidy-up (benflix-fix-tracks.py)."""
    import benflix_server_tools as tools

    paths = [p for p in (_from_harbor(x) for x in (body.get("paths") or [])[:50]) if p]
    if not paths:
        return {"ok": False}
    try:
        import benflix_arrivals as arrivals

        arrivals.nudge(paths)
    except Exception as e:  # noqa: BLE001
        log(f"couldn't nudge the date keeper: {e}")
    tools.tracks_files(paths)
    if body.get("upgrade"):
        log(f"better copy of {body.get('name') or 'something'} came in through Angler; keeping its first date")
    return {"ok": True}


# ---------------------------------------------------------------------------
# Routes
# ---------------------------------------------------------------------------


def route(method, path, query, read_json):
    """/api/harbor-media/... (Harbor only). Returns (status, answer) or (status, bytes, content type)."""
    q = lambda k: (query.get(k) or [""])[0].strip()  # noqa: E731
    try:
        if method == "GET" and path == "/api/harbor-media/books":
            return 200, shelf()
        if method == "GET" and path == "/api/harbor-media/books/search":
            # Harbor's Discover box finds books too, marked when they're here or asked for (2026-12-22)
            return 200, books.search(q("q"), False)
        m = re.fullmatch(r"/api/harbor-media/book/(\w+)", path)
        if method == "GET" and m:
            return 200, book_page(m.group(1))
        m = re.fullmatch(r"/api/harbor-media/cover/(\w+)", path)
        if method == "GET" and m:
            data, kind = books.cover(m.group(1), int(q("w") or 320) if q("w").isdigit() else 320)
            return 200, data, kind
        if method == "POST" and path == "/api/harbor-media/book/get":
            return 200, get_book(read_json())
        if method == "GET" and path == "/api/harbor-media/copies":
            return 200, copies(q("id"), q("format"), q("name"), q("author"))
        if method == "POST" and path == "/api/harbor-media/copy":
            return 200, take_copy(read_json())
        if method == "GET" and path == "/api/harbor-media/audio-checks":
            return 200, audio_checks()
        if method == "POST" and path == "/api/harbor-media/audio-checks/run":
            return 200, audio_checks_run(fix=False)
        if method == "POST" and path == "/api/harbor-media/audio-checks/fix":
            return 200, fix_check(str(read_json().get("id") or ""))
        if method == "POST" and path == "/api/harbor-media/audio-checks/undo":
            return 200, undo_fix(int(read_json().get("at") or 0))
        if method == "POST" and path == "/api/harbor-media/narrators":
            return 200, set_narrators(read_json())
        if method == "GET" and path == "/api/harbor-media/authors":
            return 200, authors()
        if method == "POST" and path == "/api/harbor-media/authors/follow":
            return 200, follow_author(read_json())
        if method == "GET" and path == "/api/harbor-media/news":
            return 200, news()
        if method == "POST" and path == "/api/harbor-media/news/undo":
            return 200, undo_news(read_json())
        if method == "GET" and path == "/api/harbor-media/songs":
            return 200, songs(q("q"))
        if method == "GET" and path == "/api/harbor-media/preview":
            return 200, music.preview(q("id"))
        if method == "POST" and path == "/api/harbor-media/song":
            return 200, get_song(read_json())
        if method == "GET" and path == "/api/harbor-media/song-asks":
            with music._lock:
                rs = [music._public(r) for r in music._state.get("requests") or [] if r.get("kind") == "song"][:60]
            return 200, {"asks": rs}
        if method == "POST" and path == "/api/harbor-media/playlist/load":
            return 200, playlist_load(read_json())
        if method == "POST" and path == "/api/harbor-media/playlist/get":
            return 200, playlist_get(read_json())
        if method == "GET" and path == "/api/harbor-media/playlists":
            return 200, playlists()
        m = re.fullmatch(r"/api/harbor-media/playlist/([\w-]+)/keep-off", path)
        if method == "POST" and m:
            return 200, keep_off(m.group(1))
        if method == "GET" and path == "/api/harbor-media/drops":
            return 200, drops()
        if method == "POST" and path == "/api/harbor-media/drops/tell":
            return 200, drop_tell(read_json())
        if method == "GET" and path == "/api/harbor-media/calendar":
            return 200, calendar(q("from"), q("to"))
        if method == "GET" and path == "/api/harbor-media/kinds":
            return 200, kinds()
        if method == "GET" and path == "/api/harbor-media/reading":
            return 200, reading(q("name"))
        if method == "POST" and path == "/api/harbor-media/arrived":
            return 200, arrived(read_json() or {})
        if method == "GET" and path == "/api/harbor-media/link-test":
            import benflix_server_tools as tools

            try:
                out = tools.link_test()
            except tools.ToolError as e:
                return e.status, {"error": e.message}
            if REQUESTS_TEST is not None:
                try:
                    out.setdefault("apps", {})["seerr"] = REQUESTS_TEST()
                except Exception as e:
                    out.setdefault("apps", {})["seerr"] = {"by": "old", "ok": False, "checks": [], "note": f"Glowfin's helper tripped testing Requests ({e})"}
            return 200, out
        if method == "POST" and path == "/api/harbor-media/requests-follow":
            if REQUESTS_FOLLOW is None:
                return 503, {"error": "Glowfin's helper hasn't started Requests yet"}
            return 200, REQUESTS_FOLLOW()
    except MediaError as e:
        return e.status, {"error": e.message}
    except books.BooksError as e:
        return e.status, {"error": e.message}
    except music.MusicError as e:
        return e.status, {"error": e.message}
    return 404, {"error": "Not found"}
