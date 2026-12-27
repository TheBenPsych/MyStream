#!/usr/bin/env python3
"""Books as an open book (Ben 2026-12-27, "Build it"): what the Books page shows about the book you're on.

- leaf(): the page you stopped on (or the first page), the chapters of an audiobook, the real page of a manga
- spot(): "Chapter 12" and "about 3 h left" for the Keep reading cards
- rows(): Your books' rows, each book in one row only: Keep reading, Next for you (with the reason), New here,
  Short ones and Talked about
- WORDS: the plain words of Find a book (To listen to, Short, Funny ...)
- series_more(): the books of a series that aren't on Glowfin yet, in their place in the order

benflix_books.py hands itself over in start() and calls these; nothing is saved here.
"""

import re
import time
import zipfile
from html.parser import HTMLParser

try:
    import benflix_quiet as _quiet
except ImportError:

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, e: None)


_books = None
_lists = None

# An average reader's words a minute, and letters of an EPUB's file to a word (the same as on a book's own page)
WORDS_A_MINUTE = 250
FILE_LETTERS_A_WORD = 6.5
SHORT_PAGES = 220
# About how many letters fit on one screen of the reader: your place is where the screen starts, not where it ends
SCREEN_LETTERS = 1100
BEFORE_LETTERS = 170
AFTER_LETTERS = 1100
# Opening a book file takes a moment, so only the first cards of Keep reading get their chapter from the file
SPOTS = 14


def start(books_module, lists_module):
    global _books, _lists
    _books = books_module
    _lists = lists_module


# ---------- The words of a chapter ----------

_BLOCKS = {"p", "div", "li", "blockquote", "h1", "h2", "h3", "h4", "h5", "h6", "tr", "dt", "dd", "pre", "section", "article", "figure", "hr"}
_HEADS = {"h1", "h2", "h3", "h4", "h5", "h6"}
_SKIP = {"head", "script", "style", "svg", "math", "rt", "rp"}


class _Text(HTMLParser):
    """The paragraphs of a chapter, in order: [(is a heading, words)]"""

    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.out, self._now, self._skip, self._head = [], [], 0, 0

    def _end(self):
        words = " ".join("".join(self._now).split())
        if words:
            self.out.append((self._head > 0, words))
        self._now = []

    def handle_starttag(self, tag, attrs):
        if tag in _SKIP:
            self._skip += 1
        elif tag == "br":
            self._now.append(" ")
        elif tag in _BLOCKS:
            self._end()
            if tag in _HEADS:
                self._head += 1

    def handle_startendtag(self, tag, attrs):
        # (<script src="..."/> has nothing in it to skip)
        if tag == "br":
            self._now.append(" ")
        elif tag in _BLOCKS:
            self._end()

    def handle_endtag(self, tag):
        if tag in _SKIP:
            self._skip = max(0, self._skip - 1)
        elif tag in _BLOCKS:
            self._end()
            if tag in _HEADS:
                self._head = max(0, self._head - 1)

    def handle_data(self, data):
        if not self._skip:
            self._now.append(data)

    def close(self):
        super().close()
        self._end()


def paragraphs(data):
    p = _Text()
    p.feed(data.decode("utf-8", "replace") if isinstance(data, bytes) else data)
    p.close()
    return p.out


def _part(t, book, i):
    """The paragraphs of part [i] of an EPUB"""
    with zipfile.ZipFile(t["path"]) as z:
        return paragraphs(z.read(book["spine"][i]["href"]))


def _chapter_at(book, i):
    """The name of the chapter that part [i] of the book belongs to"""
    name = ""
    for c in book["chapters"]:
        if c["index"] > i:
            break
        name = c["title"]
    return name


def chapter_words(title, number=None):
    """"12" and "XII" are said as "Chapter 12" and "Chapter XII"; a real name stays as it is"""
    title = (title or "").strip()
    if not title:
        return f"Chapter {number}" if number else ""
    if re.fullmatch(r"\d{1,3}\.?|[IVXLC]{1,7}\.?", title):
        return "Chapter " + title.rstrip(".")
    return title


_NOT_THE_STORY = re.compile(
    r"(?i)^(cover|title( page)?|half.?title.*|copyright.*|(table of )?contents|toc|dedication|epigraph|acknowledge?ments?|"
    r"about the .*|also by.*|other books.*|books by.*|praise.*|landmarks|maps?|list of .*|newsletter.*|imprint|colophon|"
    r"start|begin reading|frontmatter|front matter|publisher.*|note on.*|cast of.*|dramatis.*|characters)$"
)


def _first_part(t, book):
    """Where the story starts: (part, chapter name). Skips the cover, the copyright page and the like."""
    tried = 0
    for c in book["chapters"]:
        if _NOT_THE_STORY.match(c["title"].strip()):
            continue
        tried += 1
        if tried > 6:
            break
        if sum(len(w) for h, w in _part(t, book, c["index"]) if not h) >= 400:
            return c["index"], c["title"]
    for i, s in enumerate(book["spine"][:14]):
        if (s.get("size") or 0) > 2500 and sum(len(w) for h, w in _part(t, book, i) if not h) >= 1200:
            return i, _chapter_at(book, i)
    return None, ""


def _cut_start(words, at):
    """[at] moved back to the start of a word"""
    return 0 if at <= 0 else words.rfind(" ", 0, at) + 1


def _same_words(a, b):
    a, b = _books.norm(a), _books.norm(b)
    return bool(a and b) and (a in b or b in a)


def _text_leaf(t, place):
    """An EPUB's page: {"title", "read", "text"} with a new line between paragraphs, or None when there are no words"""
    book = _books.epub_cached(t["path"])
    spine = book["spine"]
    if not spine:
        return None
    pct = place.get("pct") or 0
    if pct > 0.002 and isinstance(place.get("chapter"), int) and 0 <= place["chapter"] < len(spine):
        i = place["chapter"]
        said = [w for h, w in _part(t, book, i)]
        whole = "\n".join(said)
        if len(whole) < 60:
            return None  # (a picture, or the empty page between two parts)
        try:
            cpos = max(0.0, min(1.0, float(place.get("cpos") or 0)))
        except (TypeError, ValueError):
            cpos = 0.0
        at = int(cpos * max(0, len(whole) - SCREEN_LETTERS))
        # (from the start of the sentence, when that is close: a page that starts mid-sentence is hard to pick up)
        near = max(0, at - 160)
        ends = [e.end() for e in re.finditer(r"\n|[.?!][”\"’']?\s", whole[near:at])]
        at = near + ends[-1] if ends else _cut_start(whole, at)
        if at < BEFORE_LETTERS // 2:
            name = _chapter_at(book, i)
            return {"title": chapter_words(name), "read": "", "text": _body(said, name)}
        before = _cut_start(whole, at - BEFORE_LETTERS)
        return {"title": "", "read": whole[before:at].strip(" "), "text": whole[at : at + AFTER_LETTERS].strip()}
    i, name = _first_part(t, book)
    if i is None:
        return None
    part = _part(t, book, i)
    if not name:
        name = next((w for h, w in part[:3] if h and len(w) < 60), "")
    return {"title": chapter_words(name), "read": "", "text": _body([w for _h, w in part], name)}


def _body(said, name):
    """A chapter's first words without its name, which stands above them already"""
    rest = list(said)
    while len(rest) > 1 and len(rest[0]) < 60 and (_same_words(rest[0], name) or re.fullmatch(r"(?i)(chapter|part)?\s*([\divxlc]+|one|two|three|four|five|six|seven|eight|nine|ten)\.?", rest[0])):
        rest.pop(0)
    return "\n".join(rest)[:AFTER_LETTERS].strip()


# ---------- Where you are ----------


def about_time(minutes):
    """"about 3 h", "about 40 min" """
    if minutes < 55:
        return f"about {max(5, round(minutes / 5) * 5)} min"
    return f"about {max(1, round(minutes / 60))} h"


def _exact_time(seconds):
    m = max(1, round(seconds / 60))
    return f"{m // 60} h {m % 60} min" if m >= 60 and m % 60 else f"{m // 60} h" if m >= 60 else f"{m} min"


def _minutes(t, pages):
    """How long a book takes to read, 0 when we can't tell"""
    if t.get("ext") == ".epub":
        try:
            size = sum(s.get("size") or 0 for s in _books.epub_cached(t["path"])["spine"])
            return size / FILE_LETTERS_A_WORD / WORDS_A_MINUTE
        except Exception as e:
            _quiet.noted("openbook:minutes", e)
    return (pages or 0) * 1.5


def _audio_at(ab, pos):
    """The chapter playing at [pos] seconds"""
    return max((i for i, c in enumerate(ab["chapters"]) if c["at"] <= pos + 0.5), default=0)


def spot(t, u):
    """Where you are in a started book: {"where": "Chapter 12", "left": "about 3 h left"} (either can be missing)"""
    place = u["place"].get(t["id"]) or {}
    out = {}
    if t["kind"] in ("manga", "comic"):
        words = _books._vol_line(t, u)
        where, _, left = words.partition(" · ")
        out["where"] = where
        if left:
            out["left"] = left.replace(" left", " to go")
    elif t["kind"] == "audiobook":
        ab = _books.audio_book(t)
        pos = place.get("pos") or 0
        if ab["chapters"]:
            i = _audio_at(ab, pos)
            out["where"] = chapter_words(ab["chapters"][i]["title"], i + 1)
        if ab["seconds"]:
            out["left"] = _exact_time(ab["seconds"] - pos) + " left"
    elif t.get("ext") == ".epub":
        book = _books.epub_cached(t["path"])
        if isinstance(place.get("chapter"), int):
            out["where"] = chapter_words(_chapter_at(book, place["chapter"]))
        minutes = _minutes(t, 0) * (1 - (place.get("pct") or 0))
        if minutes:
            out["left"] = about_time(minutes) + " left"
    elif place.get("page") is not None and place.get("pages"):
        out["where"] = f"Page {int(place['page']) + 1} of {int(place['pages'])}"
    return {k: v for k, v in out.items() if v}


def with_spot(tile, u):
    """A tile with where you are in it, for the cards of Keep reading"""
    t = _books._lib["titles"].get(tile["id"])
    if not t:
        return tile
    try:
        return dict(tile, **spot(t, u))
    except Exception as e:
        _books.log(f"Where you are in {t['name']}: {e!r}")
        return tile


# ---------- The open page ----------


def leaf(tid, user_id):
    """What the top of the Books page shows of a book. "kind" says what it is:
    text (its words), chapters (an audiobook), page (a manga's page, as a picture) or about (the words on its back)."""
    t = _books._lib["titles"].get(tid)
    if not t:
        raise _books.BooksError(404, "That isn't on Glowfin any more.")
    u = _books._user(user_id)
    place = u["place"].get(tid) or {}
    status, frac = _books._status_of(t, u)
    if status == "done":
        place, frac = {}, 0.0  # (a finished book opens on its first page again)
    m = _books.meta_of(t)
    out = {"id": tid, "head": "The first page", "number": "", "title": "", "read": "", "text": "", "lines": [], "picture": None}
    # The book the other way: an audiobook has the words of its ebook on its back, and the other way round
    other = _books._lib["titles"].get(t.get("linked") or "") or {}
    try:
        got = None
        if t["kind"] in ("manga", "comic"):
            got = _manga_leaf(t, u)
        elif t["kind"] == "audiobook":
            got = _audio_leaf(t, place)
        elif t.get("ext") == ".epub":
            got = _text_leaf(t, place)
            if got:
                begun = frac > 0.002
                pages = m.get("pages") or 0
                got["kind"] = "text"
                got["head"] = "Where you stopped" if begun else "The first page"
                got["number"] = (str(max(1, round(frac * pages))) if pages else f"{round(frac * 100)}%") if begun else "1"
                minutes = _minutes(t, pages)
                got["time"] = about_time(minutes) if minutes else ""
        if got:
            return dict(out, **got)
    except Exception as e:
        # (a damaged file: the book still has the words on its back)
        _books.log(f"The open page of {t['name']}: {e!r}")
    about = t.get("desc") or m.get("desc") or other.get("desc") or (_books.meta_of(other).get("desc") if other else "") or ""
    return dict(out, kind="about", head="On the back", text=_books.clean_html(about)[:AFTER_LETTERS])


def _audio_leaf(t, place):
    ab = _books.audio_book(t)
    chapters = ab["chapters"]
    if len(chapters) < 2:
        return None
    pos = place.get("pos") or 0
    begun = pos > 5
    now = _audio_at(ab, pos) if begun else -1
    first = max(0, min(now - 2, len(chapters) - 5)) if begun else 0
    lines = []
    for i in range(first, min(first + 5, len(chapters))):
        c = chapters[i]
        left = c["at"] + c["length"] - pos
        lines.append(
            {
                "number": str(i + 1),
                "title": c["title"],
                "time": _exact_time(left) + " left" if i == now else _exact_time(c["length"]) if c["length"] else "",
                "state": "now" if i == now else "done" if i < now else "next",
            }
        )
    return {"kind": "chapters", "head": "Where you stopped" if begun else "Chapters", "number": f"{len(chapters)} chapters" if begun else "", "lines": lines, "by": ab["narrator"], "time": _exact_time(ab["seconds"]) if ab["seconds"] else ""}


def _manga_leaf(t, u):
    vols = t.get("vols") or []
    if not vols:
        return None
    place = u["place"].get(t["id"]) or {}
    vid = place.get("vol")
    if vid not in vols or vid in u["done"]:
        vid = next((v for v in vols if v not in u["done"]), vols[0])
    vol, (how, _where, names) = _books.pages_of(vid)
    if how == "pdf" or not names:
        return None
    at = u["place"].get(vid) or {}
    page = at.get("page") if isinstance(at.get("page"), int) and vid not in u["done"] else 0
    page = max(0, min(page, len(names) - 1))
    begun = page > 0
    return {
        "kind": "page",
        "head": "Where you stopped" if begun else "The first page",
        "title": vol["name"],
        "number": str(page + 1),
        "picture": f"/api/books/vol/{vid}/p/{page}?v={vol['added']}&w=800&ahead=0",
    }


# ---------- Your books ----------


def _day_words(at, now=None):
    """"today", "on Sunday", "in May" """
    now = now or time.time()
    day, today = time.localtime(at), time.localtime(now)
    days = (time.mktime((today.tm_year, today.tm_mon, today.tm_mday, 12, 0, 0, 0, 0, -1)) - time.mktime((day.tm_year, day.tm_mon, day.tm_mday, 12, 0, 0, 0, 0, -1))) / 86400
    days = round(days)
    if days <= 0:
        return "today"
    if days == 1:
        return "yesterday"
    if days < 7:
        return "on " + time.strftime("%A", day)
    if days < 330:
        return "in " + time.strftime("%B", day)
    return "in " + time.strftime("%Y", day)


def _number(n):
    return f"{n:g}" if isinstance(n, (int, float)) else ""


def ask_tile(card, series=""):
    """A book that isn't on Glowfin, in the shape of the ones that are"""
    return {
        "id": card["key"], "kind": "book", "name": card.get("name") or "", "author": card.get("author") or "", "series": series,
        "seriesIndex": card.get("pos"), "year": card.get("year"), "cover": card.get("cover"), "added": 0, "status": "not", "progress": 0,
        "line": card.get("author") or "", "notHere": True, "ask": True, "asked": card.get("asked") or "", "about": _books._short_about(card.get("desc") or ""),
        "genres": card.get("genres") or [], "want": False, "readable": False, "lastAt": 0,
    }


def series_more(name, tiles):
    """The books of a series that aren't on Glowfin, or [] when we don't know its order (no Hardcover key)"""
    if _lists is None or not name or not _books.can_ask():
        return []
    found = (_lists._lists.get("series_next") or {}).get(name) or {}
    have = {_books.norm(t["name"]) for t in tiles}
    places = {float(t["seriesIndex"]) for t in tiles if t.get("seriesIndex") is not None}
    year = time.localtime().tm_year
    out = []
    for b in found.get("books") or []:
        n = _books.norm(b.get("name"))
        # (a name in another name is the same book: "Tidewater" and "Tidewater: A Novel")
        same = any(n == h or n.startswith(h + " ") or h.startswith(n + " ") for h in have if h and n)
        if not b.get("pos") or same or float(b["pos"]) in places or (b.get("year") or 0) > year:
            continue
        out.append(ask_tile(dict(b, asked=_lists._asked(b)), name))
    return out


def in_order(name, tiles, is_kids=False):
    """Every book of a series in order, the ones to ask for in their place"""
    more = [] if is_kids else series_more(name, tiles)
    if any(t.get("seriesIndex") is None for t in tiles):
        # (we can't tell where they go between books without a number)
        return _books.series_order(tiles) + more
    return _books.series_order(tiles + more)


def _next_rows(tiles, u, is_kids):
    """Next for you: the next book of each series you're in, then more by writers you finished, then your kind of book"""
    finished = {t: at for t, at in u["finished"].items() if t in tiles and tiles[t]["kind"] in ("book", "audiobook")}
    out = []
    groups = {}
    for t in tiles.values():
        if t["series"] and t["kind"] in ("book", "audiobook"):
            groups.setdefault(_books.norm(t["series"]), []).append(t)
    in_series = []
    for books in groups.values():
        done = [t for t in books if t["id"] in finished]
        if not done or any(t["status"] == "reading" for t in books):
            continue  # (the one you're reading is in Keep reading already)
        last = max(done, key=lambda t: (t["seriesIndex"] or 0, finished[t["id"]]))
        order = in_order(last["series"], _books._one_per_book(sorted(books, key=lambda t: t["kind"] != last["kind"])), is_kids)
        names = {_books.norm(t["name"]) for t in done}
        ids = [i for i, t in enumerate(order) if t["id"] == last["id"] or _books.norm(t["name"]) == _books.norm(last["name"])]
        nxt = next((t for t in order[(ids[0] + 1 if ids else 0) :] if t["status"] != "done" and _books.norm(t["name"]) not in names), None)
        if nxt:
            what = f"book {_number(last['seriesIndex'])}" if last["seriesIndex"] else last["name"]
            in_series.append((finished[last["id"]], dict(nxt, why=f"You finished {what} {_day_words(finished[last['id']])}")))
    out += [t for _at, t in sorted(in_series, key=lambda x: -x[0])]
    recent = sorted(finished, key=lambda t: -finished[t])
    for tid in recent[:8]:
        last = tiles[tid]
        key = _books.author_key(last["author"])
        by = [t for t in tiles.values() if key and t["status"] == "not" and t["kind"] in ("book", "audiobook") and _books.author_key(t["author"]) == key and not t["series"]]
        out += [dict(t, why=f"More by {last['author']}, who wrote {last['name']}") for t in by[:3]]
    liked = [tiles[t] for t in recent[:10]] + sorted([t for t in tiles.values() if t["status"] == "reading" and t["kind"] != "manga"], key=lambda t: -t["lastAt"])[:6]
    scored = []
    for t in tiles.values():
        if t["status"] != "not" or t["kind"] not in ("book", "audiobook") or (t["series"] and (t["seriesIndex"] or 1) > 1):
            continue  # (never the third book of a series you haven't started)
        best, why = 0, None
        for k in liked:
            both = [g for g in t["genres"] if g in k["genres"] and g != "Kids"]
            if len(both) > best:
                best, why = len(both), k
        if why:
            m = _books.meta_of(_books._lib["titles"][t["id"]])
            scored.append((best, m.get("score") or 0, dict(t, why=f"Because you {'finished' if why['status'] == 'done' else 'are reading'} {why['name']}")))
    scored.sort(key=lambda x: (-x[0], -x[1]))
    # (three because of the same book, then another reason gets its turn)
    turns = {}
    for _n, _s, t in scored:
        turns[t["why"]] = turns.get(t["why"], 0) + 1
        if turns[t["why"]] <= 3:
            out.append(t)
    if len(out) < 6:
        # Nobody has finished anything yet: what other readers love
        for t in tiles.values():
            m = _books.meta_of(_books._lib["titles"][t["id"]]) if t["id"] in _books._lib["titles"] else {}
            if t["status"] == "not" and (m.get("score") or 0) >= 4 and (m.get("votes") or 0) >= 10 and not (t["series"] and (t["seriesIndex"] or 1) > 1):
                out.append(dict(t, why="Readers love this one"))
    return out


_LIST_WHY = {
    "top": "Everyone is reading it this week", "nytf": "A New York Times best seller", "nytn": "A New York Times best seller", "apple": "At the top on Apple Books",
    "trending": "Everyone is reading it this week", "awards": "Won a prize", "audio": "An audiobook people love",
}


def _talked_about(tiles):
    """One row out of every list we follow, the first of each, then the second of each ..."""
    if _lists is None:
        return []
    rows = [[dict(t, why=("Won the " + t["line"] if key == "awards" and t["status"] == "not" and t["line"] else _LIST_WHY.get(key, "People are talking about it"))) for t in got] for key, _title, got in _lists.home_rows(tiles)]
    out = []
    for i in range(max((len(r) for r in rows), default=0)):
        out += [r[i] for r in rows if i < len(r)]
    return out


def rows(tiles, deck, user_id, is_kids):
    """Your books. Every book is in one row only, the first one it fits."""
    u = _books._user(user_id)
    by_id = {t["id"]: t for t in tiles}
    deck = [with_spot(t, u) if i < SPOTS else t for i, t in enumerate(deck[:30])]
    seen = set()

    def fresh(found, limit=20):
        out = []
        for t in found:
            if t["id"] in seen or (t.get("linked") and t["linked"] in seen):
                continue
            seen.add(t["id"])
            out.append(t)
            if len(out) >= limit:
                break
        return out

    out = [{"key": "deck", "title": "Keep reading", "tiles": fresh(deck, 30)}]
    out.append({"key": "next", "title": "Next for you", "tiles": fresh(_next_rows(by_id, u, is_kids))})
    out.append({"key": "newhere", "title": "New here", "tiles": fresh(sorted((t for t in tiles if t["status"] == "not" or t["newCount"]), key=lambda t: -t["added"]))})
    short = sorted((t for t in tiles if t["status"] == "not" and "short" in t["words"]), key=lambda t: t["pages"])
    out.append({"key": "short", "title": "Short ones", "tiles": fresh(dict(t, why=f"Only {t['pages']} pages") for t in short)})
    out.append({"key": "talked", "title": "Talked about", "tiles": fresh(t for t in _talked_about(tiles) if t["status"] != "done")})
    # (one or two covers alone look like something is missing; Keep reading and Next for you are never too short)
    return [r for r in out if len(r["tiles"]) >= (1 if r["key"] in ("deck", "next", "newhere") else 3)]


# ---------- Find a book ----------

# (key, what the word says, the genres it stands for). Listening and Short are worked out below.
WORDS = [
    ("listen", "To listen to", ()),
    ("short", "Short", ()),
    ("funny", "Funny", ("Humor",)),
    ("mystery", "Mystery", ("Mystery", "Thriller")),
    ("fantasy", "Fantasy", ("Fantasy",)),
    ("space", "Space", ("Science fiction",)),
    ("love", "Love stories", ("Romance",)),
    ("scary", "Scary", ("Horror",)),
    ("true", "True stories", ()),
    ("classics", "Classics", ("Classics",)),
    ("kids", "For kids", ("Kids",)),
]
_TRUE = {"Biography", "Self-help", "Business", "Science", "History"}
_MADE_UP = {"Fantasy", "Science fiction", "Mystery", "Thriller", "Romance", "Horror", "Young adult", "Adventure"}


def words_of(t, m):
    """Which words of Find a book a title is under"""
    if t["kind"] in ("manga", "comic"):
        return []
    genres = set(m.get("genres") or [])
    out = [key for key, _label, wanted in WORDS if genres & set(wanted)]
    if t["kind"] == "audiobook" or t.get("linked"):
        out.append("listen")
    if t["kind"] == "book" and 0 < (m.get("pages") or 0) <= SHORT_PAGES:
        out.append("short")
    # "History" is also on novels that play in the past
    subjects = " ".join(m.get("subjects") or []).lower()
    if "Biography" in genres or (genres & _TRUE and not genres & _MADE_UP and not re.search(r"\bfiction\b", subjects.replace("nonfiction", "").replace("non-fiction", ""))):
        out.append("true")
    return out


def words_here(tiles):
    """The words that have at least a few books behind them, in order"""
    return [{"key": key, "label": label} for key, label, _g in WORDS if sum(1 for t in tiles if key in t["words"]) >= 3]
