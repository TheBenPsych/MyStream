"""Glowfin Requests, the For you page (Ben 2026-12-26, "Build For you and Browse").

How it works, in plain words:
- Movies and shows for you: Tower looks at what this person watched lately (finished shows, films watched again,
  hearts, directors and actors they keep coming back to) and asks Seerr what goes with it. Every pick carries the
  sentence that says why, such as "Because you finished The Bear in three nights".
- Finish what you started: film series with some here and some missing, new seasons of shows they watch, and the
  Famous lists that are a good part done.
- Nothing that is already on Glowfin or already asked for, nothing explicit, and nothing they said "Not for me" to.
- Someone new (fewer than three things watched) gets popular titles, and the page says so.
- Worked out once a day for each person and kept on disk, so the page opens at once. Not on Kids.

GET  /api/requests/foryou     {"at", "new", "building", "picks": [...], "sets": [...]}
GET  /api/requests/foryou/no  {"items": [{"key", "title", "at", "all"}]}: everything this person hid, and what an admin hid
                              for everyone ("all": true), newest first
POST /api/requests/foryou/no  {"key": "movie:603" or a set's key, "title": "..."}  ("undo": true brings it back;
                              "all": true hides it for every profile or brings it back for them, admins only;
                              "asked": true instead says everything missing from that set was just asked for)
GET  /api/requests/foryou/start  {"titles": [Jellyfin ids]}: well-known titles that are here, for "Pick a few you love"
                                 in the welcome a new person gets (Ben 2026-12-27)
POST /api/requests/foryou/fresh  works this person's page out again (they just picked what they love)

Saved beside the skip times (/skips/foryou). Only uses the Python standard library.
"""

import json
import os
import random
import re
import threading
import time
import urllib.error
import urllib.parse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta

DAY = 86400
KEEP = 20 * 3600  # a person's page is worked out again after this long
DETAILS_KEEP = 30 * DAY  # a film's people and series
SEASONS_KEEP = 2 * DAY  # a show's seasons (new ones come out)
PAGE = 2  # goes up when a page gets something new in it: everyone's is then worked out again
REST = 60  # seconds between tries when a page couldn't be worked out
PICKS = 24
SETS = 16
PER_SEED = 3
LOVED = 6  # this many of the titles they love count
START = 18  # covers on the welcome's "Pick a few you love"
START_PAGES = 12  # of Seerr's list, best known first
FAMOUS_SHARE = 0.35  # a Famous list shows once this much of it is here
EVERYONE = "everyone"  # what an admin hid for every profile (Ben 2026-12-27), kept beside each person's own
ASKED = (2, 3, 4, 5)  # Seerr: waiting, coming, partly here, here
NUMBERS = ("no", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")

_jf = None  # helper's jellyfin_call(method, path, token=None, body=None, device_id=None) -> (status, bytes, type)
_admin = None  # () -> (token, user id)
_seerr_link = None  # (token) -> (urls, key) or None
_seerr = None  # (link, method, path) -> json
_have = None  # (token, user id) -> the helper's /api/have answer
_famous = None  # benflix_famous, or None
_people = None  # (token) -> [{"id", "name"}], grown-up profiles
_dir = None
_lock = threading.RLock()
_pages = {}  # user id -> {"at", "new", "picks", "sets"}
_nos = {}  # user id (or EVERYONE) -> {key: {"title", "at"}}
_details = {}  # "movie:603" / "tv:1396" / "collection:87359" / "person:525" -> {"at", "v"}
_busy = set()  # user ids being worked out now
_rest = {}  # user id -> no new try before this time (the last one went wrong)


def log(text):
    print("foryou: " + text, flush=True)


# ---------------------------------------------------------------- saving


def _pick_dir():
    for d in (os.environ.get("FORYOU_DIR"), "/skips/foryou", "/tracks/benflix-foryou", "/tmp/benflix-foryou"):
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


def _read(name):
    try:
        with open(os.path.join(_dir or "", name)) as f:
            got = json.load(f)
        return got if isinstance(got, dict) else {}
    except (OSError, ValueError):
        return {}


def _write(name, data):
    if not _dir:
        return
    path = os.path.join(_dir, name)
    try:
        with _lock:
            text = json.dumps(data)
            with open(path + ".tmp", "w") as f:
                f.write(text)
            os.replace(path + ".tmp", path)
    except OSError as e:
        log(f"couldn't save {name}: {e}")


# ---------------------------------------------------------------- asking Jellyfin and Seerr


def _items(token, user, **ask):
    q = dict({"Recursive": "true", "EnableImages": "false", "EnableTotalRecordCount": "false"}, **ask)
    status, data, _ = _jf("GET", f"/Users/{user}/Items?" + urllib.parse.urlencode(q), token=token, device_id="benflix-helper")
    if status != 200:
        raise OSError(f"Jellyfin answered {status}")
    return json.loads(data or b"{}").get("Items") or []


def _kept(key, max_age, fetch):
    """One saved answer from Seerr, or a fresh one. None when Seerr doesn't know it or can't be reached."""
    with _lock:
        hit = _details.get(key)
    if hit and time.time() - hit["at"] < max_age:
        return hit["v"]
    try:
        value = fetch()
    except urllib.error.HTTPError as e:
        if e.code != 404:
            return hit["v"] if hit else None
        value = None
    except (urllib.error.URLError, OSError, ValueError):
        return hit["v"] if hit else None
    with _lock:
        _details[key] = {"at": time.time(), "v": value}
    return value


def _film(link, tmdb):
    """Who made a film, who leads it and the series it belongs to"""

    def fetch():
        d = _seerr(link, "GET", f"/movie/{tmdb}") or {}
        credits = d.get("credits") or {}
        return {
            "directors": [[p["id"], p.get("name")] for p in credits.get("crew") or [] if p.get("job") == "Director" and p.get("id")][:2],
            "actors": [[p["id"], p.get("name")] for p in (credits.get("cast") or [])[:3] if p.get("id")],
            "collection": (d.get("collection") or {}).get("id"),
        }

    return _kept(f"movie:{tmdb}", DETAILS_KEEP, fetch)


def _show(link, tmdb):
    """A show's seasons that are out, as Seerr knows them"""

    def fetch():
        d = _seerr(link, "GET", f"/tv/{tmdb}") or {}
        asked = {}
        for s in (d.get("mediaInfo") or {}).get("seasons") or []:
            asked[s.get("seasonNumber")] = s.get("status")
        for r in (d.get("mediaInfo") or {}).get("requests") or []:
            if r.get("status") != 3:  # 3 = said no
                for s in r.get("seasons") or []:
                    asked.setdefault(s.get("seasonNumber"), 2)
        return {
            "title": d.get("name"),
            "overview": d.get("overview"),
            "posterPath": d.get("posterPath"),
            "backdropPath": d.get("backdropPath"),
            "seasons": [
                {"n": s["seasonNumber"], "date": s.get("airDate") or "", "episodes": s.get("episodeCount") or 0, "posterPath": s.get("posterPath"), "asked": asked.get(s["seasonNumber"]) in ASKED}
                for s in d.get("seasons") or []
                if s.get("seasonNumber")
            ],
        }

    return _kept(f"tv:{tmdb}", SEASONS_KEEP, fetch)


def _collection(link, cid):
    def fetch():
        d = _seerr(link, "GET", f"/collection/{cid}") or {}
        return {"name": d.get("name") or "", "parts": [_card(p, "movie") for p in d.get("parts") or [] if p.get("id") and not p.get("adult")]}

    return _kept(f"collection:{cid}", SEASONS_KEEP, fetch)


def _card(r, kind=None):
    """One title in the shape Seerr's own lists use, so the app and the browser read it like any other"""
    kind = kind or r.get("mediaType")
    out = {
        "id": r.get("id"),
        "mediaType": kind,
        "overview": (r.get("overview") or "")[:400],
        "posterPath": r.get("posterPath"),
        "backdropPath": r.get("backdropPath"),
        "voteAverage": r.get("voteAverage"),
        "genreIds": r.get("genreIds") or [],
        "originalLanguage": r.get("originalLanguage"),
        "mediaInfo": {"status": (r.get("mediaInfo") or {}).get("status") or 1},
    }
    if kind == "movie":
        out.update(title=r.get("title") or r.get("name"), releaseDate=r.get("releaseDate") or "")
    else:
        out.update(name=r.get("name") or r.get("title"), firstAirDate=r.get("firstAirDate") or "")
    return out


def _date(card):
    return card.get("releaseDate") or card.get("firstAirDate") or ""


def _key(card):
    return f"{card['mediaType']}:{card['id']}"


def _tmdb(item):
    ids = {str(k).lower(): str(v) for k, v in (item.get("ProviderIds") or {}).items()}
    return int(ids["tmdb"]) if ids.get("tmdb", "").isdigit() else None


def _today():
    return datetime.now().strftime("%Y-%m-%d")


# ---------------------------------------------------------------- what this person watches


def _loved(token, user):
    """What they pressed "Love it" on, or picked in the welcome: kept with their Glowfin settings by the app and the
    browser. The newest are at the end."""
    q = urllib.parse.urlencode({"userId": user, "client": "Wholphin"})
    status, data, _ = _jf("GET", f"/DisplayPreferences/default?{q}", token=token, device_id="benflix-helper")
    if status != 200:
        return []
    try:
        ids = list(json.loads((json.loads(data or b"{}").get("CustomPrefs") or {}).get("benflix.loved") or "{}"))[-LOVED:]
    except (ValueError, TypeError):
        return []
    if not ids:
        return []
    kinds = {"Movie": "movie", "Series": "tv"}
    return [{"id": _tmdb(it), "kind": kinds[it["Type"]], "name": it.get("Name"), "at": "", "why": f"Because you loved {it.get('Name')}", "strong": True}
            for it in _items(token, user, Ids=",".join(ids), Fields="ProviderIds") if it.get("Type") in kinds and _tmdb(it)]


def _night(stamp):
    """The evening something was watched: up to 9 in the morning in Tower's (UTC) clock still counts as the night before"""
    try:
        return (datetime.strptime(str(stamp)[:19], "%Y-%m-%dT%H:%M:%S") - timedelta(hours=9)).strftime("%Y-%m-%d")
    except ValueError:
        return ""


def _count(n):
    return NUMBERS[n] if 0 <= n < len(NUMBERS) else str(n)


def _taste(token, user):
    """(films watched, shows watched), newest first, each with the words that say what they did with it"""
    films, shows = [], []
    for it in _items(token, user, IncludeItemTypes="Movie", Filters="IsPlayed", SortBy="DatePlayed", SortOrder="Descending", Limit=60, Fields="ProviderIds"):
        tmdb, data = _tmdb(it), it.get("UserData") or {}
        if not tmdb:
            continue
        name, times = it.get("Name"), int(data.get("PlayCount") or 0)
        if times >= 3:
            why = f"Because you've watched {name} {_count(times)} times"
        elif data.get("IsFavorite"):
            why = f"Because {name} is one of your favorites"
        else:
            why = f"Because you watched {name}"
        films.append({"id": tmdb, "kind": "movie", "name": name, "at": data.get("LastPlayedDate") or "", "why": why, "strong": times >= 3 or bool(data.get("IsFavorite"))})

    seen = {}
    for e in _items(token, user, IncludeItemTypes="Episode", Filters="IsPlayed", SortBy="DatePlayed", SortOrder="Descending", Limit=800):
        data = e.get("UserData") or {}
        s = seen.setdefault(e.get("SeriesId"), {"nights": set(), "episodes": 0, "at": data.get("LastPlayedDate") or ""})
        s["episodes"] += 1
        s["nights"].add(_night(data.get("LastPlayedDate")))
    for it in _items(token, user, IncludeItemTypes="Series", Fields="ProviderIds,RecursiveItemCount"):
        s, tmdb, data = seen.get(it.get("Id")), _tmdb(it), it.get("UserData") or {}
        if not s or not tmdb:
            continue
        name, nights = it.get("Name"), len(s["nights"] - {""})
        done = bool(data.get("Played"))
        if done and s["episodes"] >= 4 and 1 <= nights <= 7:
            why = f"Because you finished {name} in {_count(nights)} night{'' if nights == 1 else 's'}"
        elif done:
            why = f"Because you finished {name}"
        elif data.get("IsFavorite"):
            why = f"Because {name} is one of your favorites"
        elif s["episodes"] >= 4:
            why = f"Because you're watching {name}"
        else:
            why = f"Because you started {name}"
        shows.append({"id": tmdb, "kind": "tv", "name": name, "at": s["at"], "why": why, "strong": (done and nights <= 7) or bool(data.get("IsFavorite")),
                      "jellyfin": it.get("Id"), "here": int(it.get("RecursiveItemCount") or 0), "started": s["episodes"] < 4 and not done})
    shows.sort(key=lambda s: s["at"], reverse=True)
    return films, shows


# ---------------------------------------------------------------- Movies and shows for you


def _good(card, have, nos, used):
    if not card.get("id") or card.get("mediaType") not in ("movie", "tv") or not card.get("posterPath"):
        return False
    k = _key(card)
    return k not in used and k not in have and k not in nos and card["mediaInfo"]["status"] not in ASKED and "" < _date(card) <= _today()


def _picks(link, films, shows, loved, have, nos, dice):
    # What they did last counts most, but a favorite or a show finished in a few nights says more than one evening
    recent = [x for x in films[:14] + shows[:14] if not x.get("started")]
    recent.sort(key=lambda s: (s["strong"], s["at"]), reverse=True)
    known = {(s["kind"], s["id"]) for s in recent[:8]}
    seeds = recent[:8] + [x for x in loved if (x["kind"], x["id"]) not in known] + recent[8:]
    seeds = seeds[:14]

    def ask(seed):
        try:
            got = _seerr(link, "GET", f"/{seed['kind']}/{seed['id']}/recommendations?page=1") or {}
        except (urllib.error.URLError, OSError, ValueError):
            return []
        return [r for r in got.get("results") or [] if not r.get("adult") and (r.get("voteCount") or 0) >= 100 and (r.get("voteAverage") or 0) >= 6.0]

    with ThreadPoolExecutor(max_workers=5) as pool:
        answers = list(pool.map(ask, seeds))
        details = list(pool.map(lambda f: _film(link, f["id"]), films[:40]))
    groups = [(s["why"], [_card(r, r.get("mediaType") or s["kind"]) for r in a]) for s, a in zip(seeds, answers)]

    # People they keep coming back to
    for what, least, most, words in (("directors", 2, 3, "by"), ("actors", 4, 2, "with")):
        counts = {}
        for d in details:
            for pid, name in (d or {}).get(what) or []:
                counts.setdefault(pid, [0, name])[0] += 1
        for pid, (n, name) in sorted(((p, c) for p, c in counts.items() if c[0] >= least), key=lambda x: -x[1][0])[:most]:
            groups.append((f"You've watched {_count(n)} films {words} {name}", _by_person(link, pid, what)))

    # A few from each, dealt round like cards, so one film never fills the row. The deal changes every day.
    used, dealt = set(), []
    for why, cards in groups:
        good = [c for c in cards if _good(c, have, nos, set())][:10]
        dice.shuffle(good)
        dealt.append((why, good))
    first, rest = dealt[:4], dealt[4:]
    dice.shuffle(rest)
    out = []
    for _turn in range(PER_SEED):
        for why, good in first + rest:
            while good:
                c = good.pop()
                if _key(c) not in used:
                    used.add(_key(c))
                    out.append(dict(c, reason=why))
                    break
    return out[:PICKS]


def _by_person(link, pid, what):
    def fetch():
        got = _seerr(link, "GET", f"/person/{pid}/combined_credits") or {}
        rows = [r for r in got.get("crew") or [] if r.get("job") == "Director"] if what == "directors" else got.get("cast") or []
        rows = [r for r in rows if r.get("mediaType") == "movie" and not r.get("adult") and (r.get("voteCount") or 0) >= 300 and (r.get("voteAverage") or 0) >= 6.0]
        rows.sort(key=lambda r: r.get("voteCount") or 0, reverse=True)
        return [_card(r) for r in rows[:20]]

    return _kept(f"person:{what}:{pid}", 7 * DAY, fetch) or []


def _popular(link, have, nos):
    """For someone who has hardly watched anything yet"""
    lists = []
    for path, kind in (("/discover/movies?page=1", "movie"), ("/discover/tv?page=1", "tv")):
        try:
            got = _seerr(link, "GET", path) or {}
        except (urllib.error.URLError, OSError, ValueError):
            got = {}
        cards = [_card(r, kind) for r in got.get("results") or [] if not r.get("adult")]
        lists.append([dict(c, reason="A lot of people are watching this right now") for c in cards if _good(c, have, nos, set())][:10])
    return [c for pair in zip(*lists) for c in pair] if all(lists) else lists[0] + lists[1]


def _start(user):
    """Titles nearly everyone has heard of that are here, movies and shows in turn, never many of one kind"""
    token, _who = _admin()
    link = _seerr_link(token) if token else None
    if not link:
        return []
    have = (_have(token, user) or {}).get("tmdb") or {}

    def best_known(path, number):
        def fetch():
            got = _seerr(link, "GET", f"/discover/{path}?page={number}&sortBy=vote_count.desc") or {}
            return [{"id": r["id"], "genre": (r.get("genreIds") or [0])[0]} for r in got.get("results") or [] if r.get("id") and not r.get("adult")]

        return _kept(f"start:{path}:{number}", DETAILS_KEEP, fetch) or []

    lists = []
    for path, kind in (("movies", "movie"), ("tv", "tv")):
        with ThreadPoolExecutor(max_workers=6) as pool:
            pages = list(pool.map(lambda n, path=path: best_known(path, n), range(1, START_PAGES + 1)))
        here = [(r["genre"], have[f"{kind}:{r['id']}"]) for page in pages for r in page if have.get(f"{kind}:{r['id']}")]
        count, mixed, rest = {}, [], []
        for genre, item in here:
            count[genre] = count.get(genre, 0) + 1
            (mixed if count[genre] <= 2 else rest).append(item)
        lists.append((mixed + rest)[:START])
    films, shows = lists
    out = [x for pair in zip(films, shows) for x in pair]
    short = min(len(films), len(shows))
    return list(dict.fromkeys(out + films[short:] + shows[short:]))[:START]


# ---------------------------------------------------------------- Finish what you started


def _set_name(name):
    return re.sub(r"\s*[-–:]?\s*(Film )?(Collection|Saga|Trilogy|Series|Anthology)$", "", name).strip() or name


def _film_sets(link, films, have, nos):
    out, seen = [], set()
    for f in films[:40]:
        cid = (_film(link, f["id"]) or {}).get("collection")
        if not cid or cid in seen:
            continue
        seen.add(cid)
        col = _collection(link, cid)
        if not col or f"films:{cid}" in nos:
            continue
        parts = [_part(p, have) for p in sorted(col["parts"], key=lambda p: _date(p) or "9999") if "" < _date(p) <= _today()]
        if len(parts) >= 2:
            name = _set_name(col["name"])
            out.append({"key": f"films:{cid}", "kind": "films", "title": f"{name} films", "name": re.sub(r"^The ", "", name), "at": f["at"], "parts": parts})
    return out


def _part(card, have):
    p = {k: card.get(k) for k in ("id", "mediaType", "posterPath", "backdropPath", "overview")}
    p.update(title=card.get("title") or card.get("name"), year=_date(card)[:4], jellyfinId=have.get(_key(card)))
    p["have"] = bool(p["jellyfinId"]) or card["mediaInfo"]["status"] == 5
    p["asked"] = not p["have"] and card["mediaInfo"]["status"] in (2, 3, 4)
    return p


def _season_sets(token, user, link, shows, nos):
    out = []
    for s in shows[:30]:
        if s["started"] or f"seasons:{s['id']}" in nos:
            continue
        info = _show(link, s["id"])
        aired = [x for x in (info or {}).get("seasons") or [] if "" < x["date"] <= _today() and x["episodes"]]
        # As many episodes here as are out: nothing is missing, however the seasons are numbered (long anime)
        if len(aired) < 2 or s["here"] >= sum(x["episodes"] for x in aired):
            continue
        here = {x.get("IndexNumber") for x in _items(token, user, ParentId=s["jellyfin"], IncludeItemTypes="Season", IsMissing="false")}
        parts = [
            {"id": s["id"], "mediaType": "tv", "season": x["n"], "title": f"Season {x['n']}", "year": x["date"][:4], "posterPath": x["posterPath"] or info["posterPath"],
             "backdropPath": info["backdropPath"], "overview": (info["overview"] or "")[:400], "have": x["n"] in here, "asked": x["asked"] and x["n"] not in here,
             "jellyfinId": s["jellyfin"] if x["n"] in here else None}
            for x in aired
        ]
        if any(p["have"] for p in parts):
            out.append({"key": f"seasons:{s['id']}", "kind": "seasons", "title": s["name"], "name": s["name"], "at": s["at"], "parts": parts})
    return out


def _famous_sets(nos):
    out = []
    if _famous is None:
        return out
    for which in ("movies", "shows"):
        for row in _famous.page(which).get("rows") or []:
            if f"famous:{row['key']}" in nos or not row["have"] < row["total"] or row["have"] / row["total"] < FAMOUS_SHARE:
                continue
            parts = [
                {"id": i["id"], "mediaType": i["mediaType"], "title": i["title"], "year": i.get("year") or "", "posterPath": i.get("posterPath"), "backdropPath": None,
                 "overview": "", "have": bool(i.get("jellyfinId")), "asked": False, "jellyfinId": i.get("jellyfinId")}
                for i in row["items"]
            ]
            here, missing = [p for p in parts if p["have"]], [p for p in parts if not p["have"]]
            out.append({"key": f"famous:{row['key']}", "kind": "famous", "title": row["title"], "name": row["title"], "at": "", "have": row["have"], "total": row["total"],
                        "parts": missing[:40] + here[:20]})
    return out


def _finish(s):
    """Counts and the sentence for one set, or None when nothing is left to ask for"""
    parts = s["parts"]
    missing = [p for p in parts if not p["have"] and not p["asked"]]
    if not missing or not any(p["have"] for p in parts):
        return None
    if s["kind"] != "famous":
        s["have"], s["total"] = sum(1 for p in parts if p["have"]), len(parts)
    left, name = s["total"] - s["have"], s["name"]
    if s["kind"] == "seasons":
        if len(missing) == 1:
            n = missing[0]["season"]
            newest = n == max(p["season"] for p in parts)
            s["reason"] = f"Season {n} of {name} is out" if newest else f"Season {n} of {name} is the one you're missing"
        else:
            s["reason"] = f"{_count(len(missing)).capitalize()} more seasons of {name} are out"
    elif s["kind"] == "films":
        s["reason"] = f"{_count(left).capitalize()} more and you have all the {name} films" if left <= 3 else f"You have {s['have']} of the {s['total']} {name} films"
    else:
        s["reason"] = f"You have {s['have']} of the {s['total']} on {name}" if "Top" in name else f"You have {s['have']} of the {s['total']} {name}"
    return s


def _sets(token, user, link, films, shows, have, nos):
    mine = [s for s in map(_finish, _film_sets(link, films, have, nos) + _season_sets(token, user, link, shows, nos)) if s]
    # Nearly done first, then what they watched last
    mine.sort(key=lambda s: s["at"], reverse=True)
    mine.sort(key=lambda s: s["total"] - s["have"] > 2)
    famous = [s for s in map(_finish, _famous_sets(nos)) if s]
    famous.sort(key=lambda s: s["have"] / s["total"], reverse=True)
    return mine[: SETS - min(len(famous), 4)] + _with_pictures(link, famous[:4])


def _with_pictures(link, sets):
    """The Famous lists know only names and covers: each title's wide picture and story come from Seerr"""

    def about(part):
        def fetch():
            d = _seerr(link, "GET", f"/{part['mediaType']}/{part['id']}") or {}
            return {"wide": d.get("backdropPath"), "story": (d.get("overview") or "")[:400]}

        got = _kept(f"about:{part['mediaType']}:{part['id']}", DETAILS_KEEP, fetch) or {}
        part["backdropPath"], part["overview"] = got.get("wide"), got.get("story") or ""

    with ThreadPoolExecutor(max_workers=5) as pool:
        list(pool.map(about, [p for s in sets for p in s["parts"]]))
    return sets


# ---------------------------------------------------------------- one person's page


def _part_of(what, work, otherwise, trouble):
    try:
        return work()
    except Exception as e:  # noqa: BLE001 (odd data in one title must not cost someone the whole page)
        log(f"couldn't work out {what}: {type(e).__name__} {e}")
        trouble.append(what)
        return otherwise


def build(user):
    """Works out one person's page and saves it. Returns True when it worked."""
    with _lock:
        if user in _busy or time.time() < _rest.get(user, 0):
            return False
        _busy.add(user)
        _rest[user] = time.time() + REST
    try:
        token, _who = _admin()
        link = _seerr_link(token) if token else None
        if not link:
            log("no admin sign-in or no Seerr yet, trying again later")
            return False
        have = (_have(token, user) or {}).get("tmdb") or {}
        nos = nos_for(user)
        # One part that goes wrong never takes the others with it: the picks fall back to popular titles
        trouble = []
        films, shows = _part_of("what they watched", lambda: _taste(token, user), ([], []), trouble)
        loved = _part_of("what they love", lambda: _loved(token, user), [], trouble)
        new = len(films) + sum(1 for s in shows if not s["started"]) < 3 and len(loved) < 2
        dice = random.Random(f"{user}{_today()}")
        picks = [] if new else _part_of("the picks", lambda: _picks(link, films, shows, loved, have, nos, dice), [], trouble)
        if not picks:
            new, picks = True, _popular(link, have, nos)
        page = {"v": PAGE, "at": int(time.time()), "new": new, "picks": picks, "sets": _part_of("the sets", lambda: _sets(token, user, link, films, shows, have, nos), [], trouble)}
        if not picks and not page["sets"]:
            log("nothing came back, trying again later")
            return False
        if trouble:
            if _page_for(user):
                return False  # the page from before is better than half a new one
            page["at"] -= KEEP - 1800  # worked out again in half an hour
        with _lock:
            _rest.pop(user, None)
            _pages[user] = page
            _write(f"page-{user}.json", page)
            _write("details.json", _details)
        log(f"worked out a page: {len(page['picks'])} picks, {len(page['sets'])} sets{', new here' if new else ''}")
        return True
    except Exception as e:  # noqa: BLE001 (someone is waiting for this page: say what went wrong and try again)
        log(f"couldn't work out a page: {type(e).__name__} {e}")
        return False
    finally:
        with _lock:
            _busy.discard(user)


def _old(page):
    return not page or page.get("v") != PAGE or time.time() - page["at"] > KEEP


def _page_for(user):
    with _lock:
        if user not in _pages:
            kept = _read(f"page-{user}.json")
            if kept.get("at"):
                _pages[user] = kept
        return _pages.get(user)


def _answer(page, have, nos):
    """The saved page with today's truth on it: what has arrived or been turned down since is gone"""
    picks = [p for p in page["picks"] if _key(p) not in have and _key(p) not in nos]
    sets = []
    for s in page["sets"]:
        if s["key"] in nos:
            continue
        arrived = 0
        parts = []
        for p in s["parts"]:
            here = None if p.get("season") else have.get(_key(p))
            if here and not p["have"]:
                p = dict(p, have=True, asked=False, jellyfinId=here)
                arrived += 1
            parts.append(p)
        s = _finish(dict(s, parts=parts, have=s["have"] + arrived))
        if s:
            sets.append(s)
    return {"at": page["at"], "new": page["new"], "picks": picks, "sets": sets}


def _asked_for(user, key):
    """Everything still missing from a set was just asked for, so it leaves the page until something new comes out"""
    page = _page_for(user)
    if not page:
        return
    with _lock:
        for s in page["sets"]:
            if s["key"] == key:
                for p in s["parts"]:
                    p["asked"] = p["asked"] or not p["have"]
        _details.pop(key.replace("seasons:", "tv:"), None)
        _write(f"page-{user}.json", page)


def nos_for(user):
    """Everything hidden on this person's pages: what they hid themselves and what an admin hid for everyone"""
    with _lock:
        return {**(_nos.get(EVERYONE) or {}), **(_nos.get(user) or {})}


def _listed(whose):
    return [{"key": k, "title": v.get("title") or "", "at": v.get("at") or 0, "all": whose == EVERYONE} for k, v in (_nos.get(whose) or {}).items()]


def route(method, path, token, user_id, is_kids, read_json, is_admin=False):
    if is_kids:
        return 403, {"error": "Requests aren't on Kids."}
    if path == "/api/requests/foryou" and method == "GET":
        page = _page_for(user_id)
        if _old(page):
            threading.Thread(target=build, args=(user_id,), daemon=True, name="foryou").start()
        if not page:
            return 200, {"at": 0, "new": False, "building": True, "picks": [], "sets": []}
        return 200, dict(_answer(page, (_have(token, user_id) or {}).get("tmdb") or {}, nos_for(user_id)), building=False)
    if path == "/api/requests/foryou/start" and method == "GET":
        try:
            return 200, {"titles": _start(user_id)}
        except (urllib.error.URLError, OSError, ValueError) as e:
            log(f"couldn't work out the welcome's titles: {e}")
            return 200, {"titles": []}
    if path == "/api/requests/foryou/fresh" and method == "POST":
        threading.Thread(target=build, args=(user_id,), daemon=True, name="foryou").start()
        return 200, {"ok": True}
    if path == "/api/requests/foryou/no" and method == "GET":
        with _lock:
            hidden = _listed(user_id) + _listed(EVERYONE)
        return 200, {"items": sorted(hidden, key=lambda x: -x["at"])}
    if path == "/api/requests/foryou/no" and method == "POST":
        body = read_json() or {}
        key = str(body.get("key") or "")
        if not re.fullmatch(r"(movie|tv|films|seasons|famous):[A-Za-z0-9]{1,24}", key):
            return 400, {"error": "Which one?"}
        if body.get("asked"):
            _asked_for(user_id, key)
            return 200, {"ok": True}
        everyone = bool(body.get("all"))
        if everyone and not is_admin:
            return 403, {"error": "Only an admin can hide something for everyone."}
        with _lock:
            whose = _nos.setdefault(EVERYONE if everyone else user_id, {})
            if body.get("undo"):
                whose.pop(key, None)
            else:
                whose[key] = {"title": str(body.get("title") or "")[:200], "at": int(time.time())}
            _write("nos.json", _nos)
        return 200, {"ok": True, "all": everyone}
    return 404, {"error": "No such page."}


def refresh_all():
    """Once a day: everyone's page, so nobody waits for theirs"""
    token, _who = _admin()
    if not token:
        return
    for p in _people(token):
        page = _page_for(p["id"])
        if _old(page):
            build(p["id"])
            time.sleep(5)


def _loop():
    time.sleep(240)
    while True:
        try:
            refresh_all()
        except Exception as e:  # noqa: BLE001 (never let the daily job die)
            log(f"problem: {e}")
        time.sleep(3600)


def start(jellyfin_call, admin, seerr_link, seerr, have, people, famous=None):
    """Called once by the helper when it starts"""
    global _jf, _admin, _seerr_link, _seerr, _have, _people, _famous, _dir
    _jf, _admin, _seerr_link, _seerr, _have, _people, _famous = jellyfin_call, admin, seerr_link, seerr, have, people, famous
    _dir = _pick_dir()
    _nos.update(_read("nos.json"))
    old = time.time() - DETAILS_KEEP
    _details.update({k: v for k, v in _read("details.json").items() if v.get("at", 0) > old})
    threading.Thread(target=_loop, daemon=True, name="foryou").start()
