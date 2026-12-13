"""Glowfin Watch order on every title page (calm redesign batch 5, Ben 2026-12-02).

Any title with an order to follow gets a Watch order tab: anime (the whole franchise, MyAnimeList first through
benflix_specials), movie series (TMDB collections, read through Seerr) and mixed movie + show orders such as Star
Wars or Marvel (the ready-made lists below). Every line says where YOU are: Watched (tick), Watching (how far),
Up next, Here, On its way, or Ask for it, and the list starts with "2 of 7 watched · next: Season 2, Episode 33".

GET /api/watchorder?item=<Jellyfin id>  (signed in; Kids see the list but can't ask)
GET /api/watchorder/after?item=<episode id>  (Batch list 2, F2): at the end of a season, what the order says comes
next (a movie, a special, the next season), for the player's Up next and end screen
The order itself is worked out once and kept; only the "where you are" part is read fresh (a minute's cache).
"""

import json
import os
import re
import threading
import time
import unicodedata
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone

_jf = None  # helper's jellyfin_call(method, path, token=None, body=None, device_id=...) -> (status, bytes, type)
_admin = None  # () -> (admin token, admin user id)
_seerr_link = None  # (admin token) -> (urls, key) or None
_seerr = None  # (link, method, path, body=None) -> json
_specials = None  # benflix_specials (anime franchise, MAL first)
_lock = threading.RLock()
_cache = {}  # (kind, key) -> (time, value)
_tmdb_names = {}  # (kind, normalised title, year) -> {"tmdb": n, "status": n} | {} (looked up once)

MINUTE = 60
DAY = 86400
# Speed batch 1 (Ben 2026-12-06): the person's watched marks are kept 10 minutes (reading every movie and show with
# its watched count is the slow part), and "this title has no Watch order" is kept 6 hours
LIBRARY_KEEP = 600
NONE_KEEP = 6 * 3600


def log(text):
    print("watchorder: " + text, flush=True)


def start(jellyfin_call, admin, seerr_link, seerr, specials=None):
    """Called once by the helper when it starts"""
    global _jf, _admin, _seerr_link, _seerr, _specials
    _jf, _admin, _seerr_link, _seerr, _specials = jellyfin_call, admin, seerr_link, seerr, specials
    _kept_load()
    log("ready")


# Speed batch 13 (13C): the slow look-ups behind a Watch order tab (a movie's series, and the TMDB number of each line
# of a ready-made order, all asked through Seerr) lived in memory only, so every time Tower's helper updated itself
# (about hourly) the next Watch order tab waited for them again. They are now also saved on Tower's disk for a day.
KEPT_FILE = "/saves/.benflix/watchorder-kept.json"
_names_at = {}  # same keys as _tmdb_names -> when it was looked up


def _kept_load():
    try:
        with open(KEPT_FILE) as f:
            saved = json.load(f)
    except (OSError, ValueError):
        return
    if not isinstance(saved, dict):
        return
    now, n = time.time(), 0
    with _lock:
        for k, v in (saved.get("collections") or {}).items():
            if str(k).isdigit() and isinstance(v, list) and len(v) == 2 and now - v[0] < DAY:
                _cache.setdefault(("collection", int(k)), (v[0], v[1]))
                n += 1
        for v in saved.get("names") or []:
            if isinstance(v, list) and len(v) == 5 and now - v[3] < DAY and isinstance(v[4], dict):
                key = (v[0], v[1], v[2])
                _tmdb_names.setdefault(key, v[4])
                _names_at.setdefault(key, v[3])
                n += 1
    if n:
        log(f"{n} saved look-ups read back")


def _kept_save():
    now = time.time()
    with _lock:
        out = {
            "collections": {str(k[1]): [v[0], v[1]] for k, v in _cache.items() if k[0] == "collection" and now - v[0] < DAY},
            "names": [[k[0], k[1], k[2], _names_at.get(k, now), v] for k, v in _tmdb_names.items() if now - _names_at.get(k, now) < DAY],
        }
    try:
        os.makedirs(os.path.dirname(KEPT_FILE), exist_ok=True)
        tmp = KEPT_FILE + ".tmp"
        with open(tmp, "w") as f:
            json.dump(out, f)
        os.replace(tmp, KEPT_FILE)
    except (OSError, TypeError, ValueError) as e:
        log(f"couldn't save the look-ups ({e})")


def _cached(kind, key, max_age, fetch):
    with _lock:
        hit = _cache.get((kind, key))
    if hit and time.time() - hit[0] < max_age:
        return hit[1]
    value = fetch()
    with _lock:
        _cache[(kind, key)] = (time.time(), value)
        if len(_cache) > 400:
            for k in sorted(_cache, key=lambda k: _cache[k][0])[:100]:
                _cache.pop(k, None)
    if kind == "collection":
        _kept_save()
    return value


def _norm(text):
    text = unicodedata.normalize("NFKD", str(text or "")).encode("ascii", "ignore").decode().lower()
    text = text.replace("&", "and")
    return re.sub(r"[^a-z0-9]", "", text)


# ---------------------------------------------------------------- ready-made orders (mixed movies + shows)
# Story order. "show" = one line for the whole show. "alt" = other names Jellyfin or TMDB might use.


def _m(title, year, alt=()):
    return {"title": title, "year": year, "show": False, "alt": list(alt)}


def _tv(title, year, alt=()):
    return {"title": title, "year": year, "show": True, "alt": list(alt)}


ORDERS = {
    "Marvel": [
        _m("Captain America: The First Avenger", 2011),
        _m("Captain Marvel", 2019),
        _m("Iron Man", 2008),
        _m("Iron Man 2", 2010),
        _m("The Incredible Hulk", 2008),
        _m("Thor", 2011),
        _m("The Avengers", 2012, ["Marvel's The Avengers", "Avengers Assemble"]),
        _m("Thor: The Dark World", 2013),
        _m("Iron Man 3", 2013),
        _m("Captain America: The Winter Soldier", 2014),
        _m("Guardians of the Galaxy", 2014),
        _m("Guardians of the Galaxy Vol. 2", 2017),
        _m("Avengers: Age of Ultron", 2015),
        _m("Ant-Man", 2015),
        _m("Captain America: Civil War", 2016),
        _m("Black Widow", 2021),
        _m("Black Panther", 2018),
        _m("Spider-Man: Homecoming", 2017),
        _m("Doctor Strange", 2016),
        _m("Thor: Ragnarok", 2017),
        _m("Ant-Man and the Wasp", 2018),
        _m("Avengers: Infinity War", 2018),
        _m("Avengers: Endgame", 2019),
        _tv("Loki", 2021),
        _tv("What If...?", 2021, ["What If"]),
        _tv("WandaVision", 2021),
        _tv("The Falcon and the Winter Soldier", 2021),
        _m("Shang-Chi and the Legend of the Ten Rings", 2021),
        _m("Eternals", 2021),
        _m("Spider-Man: Far From Home", 2019),
        _m("Spider-Man: No Way Home", 2021),
        _m("Doctor Strange in the Multiverse of Madness", 2022),
        _tv("Hawkeye", 2021),
        _tv("Moon Knight", 2022),
        _m("Black Panther: Wakanda Forever", 2022),
        _tv("She-Hulk: Attorney at Law", 2022),
        _tv("Ms. Marvel", 2022),
        _m("Thor: Love and Thunder", 2022),
        _m("Ant-Man and the Wasp: Quantumania", 2023),
        _m("Guardians of the Galaxy Vol. 3", 2023),
        _tv("Secret Invasion", 2023),
        _m("The Marvels", 2023),
        _tv("Echo", 2024),
        _tv("Agatha All Along", 2024),
        _m("Deadpool & Wolverine", 2024, ["Deadpool and Wolverine"]),
        _tv("Daredevil: Born Again", 2025),
        _m("Captain America: Brave New World", 2025),
        _m("Thunderbolts*", 2025, ["Thunderbolts"]),
        _tv("Ironheart", 2025),
        _m("The Fantastic Four: First Steps", 2025),
    ],
    "Star Wars": [
        _tv("The Acolyte", 2024),
        _m("Star Wars: Episode I - The Phantom Menace", 1999, ["The Phantom Menace"]),
        _m("Star Wars: Episode II - Attack of the Clones", 2002, ["Attack of the Clones"]),
        _m("Star Wars: The Clone Wars", 2008),
        _tv("Star Wars: The Clone Wars", 2008, ["The Clone Wars"]),
        _m("Star Wars: Episode III - Revenge of the Sith", 2005, ["Revenge of the Sith"]),
        _tv("Star Wars: The Bad Batch", 2021, ["The Bad Batch"]),
        _m("Solo: A Star Wars Story", 2018, ["Solo"]),
        _tv("Obi-Wan Kenobi", 2022),
        _tv("Andor", 2022),
        _tv("Star Wars Rebels", 2014, ["Rebels"]),
        _m("Rogue One: A Star Wars Story", 2016, ["Rogue One"]),
        _m("Star Wars", 1977, ["A New Hope", "Star Wars: Episode IV - A New Hope"]),
        _m("The Empire Strikes Back", 1980, ["Star Wars: Episode V - The Empire Strikes Back"]),
        _m("Return of the Jedi", 1983, ["Star Wars: Episode VI - Return of the Jedi"]),
        _tv("The Mandalorian", 2019),
        _tv("The Book of Boba Fett", 2021),
        _tv("Ahsoka", 2023),
        _tv("Star Wars: Skeleton Crew", 2024, ["Skeleton Crew"]),
        _tv("Star Wars Resistance", 2018, ["Resistance"]),
        _m("Star Wars: The Force Awakens", 2015, ["The Force Awakens"]),
        _m("Star Wars: The Last Jedi", 2017, ["The Last Jedi"]),
        _m("Star Wars: The Rise of Skywalker", 2019, ["The Rise of Skywalker"]),
    ],
    "Harry Potter": [
        _m("Fantastic Beasts and Where to Find Them", 2016),
        _m("Fantastic Beasts: The Crimes of Grindelwald", 2018),
        _m("Fantastic Beasts: The Secrets of Dumbledore", 2022),
        _m("Harry Potter and the Philosopher's Stone", 2001, ["Harry Potter and the Sorcerer's Stone"]),
        _m("Harry Potter and the Chamber of Secrets", 2002),
        _m("Harry Potter and the Prisoner of Azkaban", 2004),
        _m("Harry Potter and the Goblet of Fire", 2005),
        _m("Harry Potter and the Order of the Phoenix", 2007),
        _m("Harry Potter and the Half-Blood Prince", 2009),
        _m("Harry Potter and the Deathly Hallows: Part 1", 2010),
        _m("Harry Potter and the Deathly Hallows: Part 2", 2011),
    ],
    "Middle-earth": [
        _tv("The Lord of the Rings: The Rings of Power", 2022, ["The Rings of Power"]),
        _m("The Lord of the Rings: The War of the Rohirrim", 2024, ["The War of the Rohirrim"]),
        _m("The Hobbit: An Unexpected Journey", 2012),
        _m("The Hobbit: The Desolation of Smaug", 2013),
        _m("The Hobbit: The Battle of the Five Armies", 2014),
        _m("The Lord of the Rings: The Fellowship of the Ring", 2001),
        _m("The Lord of the Rings: The Two Towers", 2002),
        _m("The Lord of the Rings: The Return of the King", 2003),
    ],
    "Fast & Furious": [
        _m("The Fast and the Furious", 2001),
        _m("2 Fast 2 Furious", 2003),
        _m("Fast & Furious", 2009, ["Fast and Furious"]),
        _m("Fast Five", 2011),
        _m("Fast & Furious 6", 2013, ["Fast and Furious 6"]),
        _m("The Fast and the Furious: Tokyo Drift", 2006, ["Tokyo Drift"]),
        _m("Furious 7", 2015),
        _m("The Fate of the Furious", 2017),
        _m("Fast & Furious Presents: Hobbs & Shaw", 2019, ["Hobbs & Shaw", "Hobbs and Shaw"]),
        _m("F9", 2021, ["F9: The Fast Saga", "Fast & Furious 9"]),
        _m("Fast X", 2023),
    ],
    "Breaking Bad": [
        _tv("Breaking Bad", 2008),
        _m("El Camino: A Breaking Bad Movie", 2019, ["El Camino"]),
        _tv("Better Call Saul", 2015),
    ],
    "Avatar: The Last Airbender": [
        _tv("Avatar: The Last Airbender", 2005),
        _tv("The Legend of Korra", 2012),
    ],
    "Game of Thrones": [
        _tv("House of the Dragon", 2022),
        _tv("A Knight of the Seven Kingdoms", 2026),
        _tv("Game of Thrones", 2011),
    ],
    "The Conjuring": [
        _m("The Nun", 2018),
        _m("The Nun II", 2023),
        _m("Annabelle: Creation", 2017),
        _m("Annabelle", 2014),
        _m("The Conjuring", 2013),
        _m("Annabelle Comes Home", 2019),
        _m("The Conjuring 2", 2016),
        _m("The Curse of La Llorona", 2019),
        _m("The Conjuring: The Devil Made Me Do It", 2021),
        _m("The Conjuring: Last Rites", 2025),
    ],
    "Dexter": [
        _tv("Dexter: Original Sin", 2024),
        _tv("Dexter", 2006),
        _tv("Dexter: New Blood", 2021),
        _tv("Dexter: Resurrection", 2025),
    ],
}


def _names(entry):
    return {_norm(entry["title"])} | {_norm(a) for a in entry["alt"]}


def _ready_made_for(name, year, is_show):
    """The ready-made order holding this title (by name and year), or None"""
    key = _norm(name)
    for title, entries in ORDERS.items():
        for e in entries:
            if e["show"] == is_show and key in _names(e) and (not year or not e["year"] or abs(e["year"] - year) <= 1):
                return title, entries
    return None


# ---------------------------------------------------------------- reading Jellyfin as the person


def _get(path, token):
    status, data, _ = _jf("GET", path, token=token, device_id="benflix-helper")
    if status != 200:
        raise RuntimeError(f"Jellyfin answered {status} for {path.split('?')[0]}")
    return json.loads(data or b"null")


def _library(token, user):
    """The person's movies and shows with their watched marks, kept a minute"""

    def fetch():
        out = {"movie_tmdb": {}, "movie_name": {}, "show_tmdb": {}, "show_tvdb": {}, "show_name": {}}
        fields = "Fields=ProviderIds,ProductionYear,RecursiveItemCount&EnableUserData=true&Recursive=true"
        for kind in ("Movie", "Series"):
            items = (_get(f"/Users/{user}/Items?IncludeItemTypes={kind}&{fields}", token) or {}).get("Items") or []
            for it in items:
                ids = it.get("ProviderIds") or {}
                ud = it.get("UserData") or {}
                total = it.get("RecursiveItemCount") or 0
                unplayed = ud.get("UnplayedItemCount")
                pct = (ud.get("PlayedPercentage") or 0) / 100
                if kind == "Series" and total and unplayed is not None:
                    pct = max(0.0, min(1.0, 1 - unplayed / total))
                one = {
                    "id": it.get("Id"),
                    "type": kind,
                    "name": it.get("Name") or "",
                    "year": it.get("ProductionYear"),
                    "played": bool(ud.get("Played")),
                    "pct": pct,
                    "started": bool(ud.get("PlaybackPositionTicks")) or (kind == "Series" and 0 < pct < 1),
                }
                if kind == "Movie":
                    if str(ids.get("Tmdb") or "").isdigit():
                        out["movie_tmdb"][int(ids["Tmdb"])] = one
                    out["movie_name"].setdefault(_norm(one["name"]), []).append(one)
                else:
                    if str(ids.get("Tmdb") or "").isdigit():
                        out["show_tmdb"][int(ids["Tmdb"])] = one
                    if str(ids.get("Tvdb") or "").isdigit():
                        out["show_tvdb"][int(ids["Tvdb"])] = one
                    out["show_name"].setdefault(_norm(one["name"]), []).append(one)
        return out

    return _cached("library", user, LIBRARY_KEEP, fetch)


def _seasons(series_id, token, user):
    def fetch():
        items = (_get(f"/Shows/{series_id}/Seasons?userId={user}&Fields=ChildCount&EnableUserData=true", token) or {}).get("Items") or []
        out = {}
        for s in items:
            if s.get("IndexNumber") is None:
                continue
            ud = s.get("UserData") or {}
            total = s.get("ChildCount") or 0
            unplayed = ud.get("UnplayedItemCount")
            pct = 1 - unplayed / total if total and unplayed is not None else 0.0
            out[int(s["IndexNumber"])] = {
                "id": s.get("Id"),
                "name": s.get("Name") or "",
                "played": bool(ud.get("Played")),
                "pct": max(0.0, min(1.0, pct)),
                "started": 0 < pct < 1,
            }
        return out

    return _cached("seasons", (series_id, user), MINUTE, fetch)


def _next_up(series_id, token, user):
    """ "Season 2, Episode 33" for the next episode to watch in a show, or None"""
    try:
        items = (_get(f"/Shows/NextUp?seriesId={series_id}&userId={user}&limit=1", token) or {}).get("Items") or []
    except Exception:  # noqa: BLE001
        return None
    if not items:
        return None
    ep = items[0]
    season, number = ep.get("ParentIndexNumber"), ep.get("IndexNumber")
    if season and number:
        return f"Season {season}, Episode {number}"
    if number:
        return f"Episode {number}"
    return None


# ---------------------------------------------------------------- TMDB numbers through Seerr


def _link():
    token = (_admin() or (None, None))[0] if _admin else None
    if not token or not _seerr_link:
        return None
    return _cached("seerr-link", 0, 600, lambda: _seerr_link(token))


def _find_tmdb(link, entry):
    """TMDB number + Seerr status for a ready-made order line (looked up once, by name and year)"""
    key = ("tv" if entry["show"] else "movie", _norm(entry["title"]), entry["year"])
    with _lock:
        if key in _tmdb_names:
            return _tmdb_names[key]
    found = {}
    try:
        from urllib.parse import quote

        answer = _seerr(link, "GET", "/search?query=" + quote(entry["title"]) + "&page=1&language=en") or {}
        want = key[0]
        names = _names(entry)
        for r in answer.get("results") or []:
            if r.get("mediaType") != want:
                continue
            name = r.get("title") or r.get("name") or ""
            date = r.get("releaseDate") or r.get("firstAirDate") or ""
            year = int(date[:4]) if date[:4].isdigit() else None
            if _norm(name) in names and (not year or abs(year - entry["year"]) <= 1):
                found = {"tmdb": r.get("id"), "status": (r.get("mediaInfo") or {}).get("status") or 0, "date": date, "poster": r.get("posterPath") or ""}
                break
    except Exception as e:  # noqa: BLE001
        log(f"Seerr search for {entry['title']} didn't work ({e})")
        return {}
    with _lock:
        _tmdb_names[key] = found
        _names_at[key] = time.time()
    return found


def _collection(tmdb):
    """A movie's TMDB collection (its parts in release order), or None"""
    link = _link()
    if not link:
        return None

    def fetch():
        movie = _seerr(link, "GET", f"/movie/{int(tmdb)}") or {}
        col = movie.get("collection") or {}
        if not col.get("id"):
            return None
        info = _seerr(link, "GET", f"/collection/{int(col['id'])}") or {}
        parts = [p for p in info.get("parts") or [] if p.get("id")]
        if len(parts) < 2:
            return None
        parts.sort(key=lambda p: (p.get("releaseDate") or "9999", p.get("id")))
        return {"name": info.get("name") or col.get("name") or "", "parts": parts}

    try:
        return _cached("collection", int(tmdb), DAY, fetch)
    except Exception as e:  # noqa: BLE001
        log(f"couldn't read the collection of movie {tmdb} ({e})")
        return None


# ---------------------------------------------------------------- building one order


SEERR_COMING = (2, 3)  # pending, processing
SEERR_HERE = (4, 5)  # partly / fully here


def _when_out(date):
    today = datetime.now(timezone.utc).strftime("%Y-%m-%d")
    return bool(date) and date[:10] > today


def _seerr_state(status, date):
    if status in SEERR_HERE:
        return "here"
    if status in SEERR_COMING:
        return "coming"
    if _when_out(date):
        return "soon"
    return "missing"


def _from_ready_made(title, entries, lib, can_ask):
    link = _link() if can_ask else None
    found = {}
    if link:
        todo = [e for e in entries]
        had = len(_names_at)
        with ThreadPoolExecutor(max_workers=6) as pool:
            for e, f in zip(todo, pool.map(lambda e: _find_tmdb(link, e), todo)):
                found[id(e)] = f
        if len(_names_at) != had:
            _kept_save()
    pieces = []
    for e in entries:
        f = found.get(id(e)) or {}
        mine = None
        if e["show"]:
            mine = lib["show_tmdb"].get(f.get("tmdb")) if f.get("tmdb") else None
            for n in _names(e):
                mine = mine or next((x for x in lib["show_name"].get(n, []) if not x["year"] or abs(x["year"] - e["year"]) <= 1), None)
        else:
            mine = lib["movie_tmdb"].get(f.get("tmdb")) if f.get("tmdb") else None
            for n in _names(e):
                mine = mine or next((x for x in lib["movie_name"].get(n, []) if not x["year"] or abs(x["year"] - e["year"]) <= 1), None)
        state = "here" if mine else (_seerr_state(f.get("status") or 0, f.get("date") or "") if f else ("soon" if e["year"] > datetime.now().year else "missing"))
        ask = None
        if not mine and f.get("tmdb") and state in ("missing", "soon"):
            ask = {"kind": "tv", "tmdb": f["tmdb"], "season": 1, "all": True} if e["show"] else {"kind": "movie", "tmdb": f["tmdb"]}
        pieces.append(
            {
                "title": mine["name"] if mine else e["title"],
                "kind": "Show" if e["show"] else "Movie",
                "year": e["year"],
                "size": "",
                "part": "story",
                "tag": "story",
                "state": state,
                "ask": ask,
                "why": "" if ask or mine else "Not on Glowfin yet",
                "image": "",
                "mine": mine,
                "tmdb": f.get("tmdb"),
                "show": e["show"],
            }
        )
    return {"name": title, "source": "Ready-made order", "pieces": pieces}


def _from_collection(col, lib):
    pieces = []
    for p in col["parts"]:
        tmdb = p.get("id")
        mine = lib["movie_tmdb"].get(tmdb)
        date = p.get("releaseDate") or ""
        state = "here" if mine else _seerr_state((p.get("mediaInfo") or {}).get("status") or 0, date)
        pieces.append(
            {
                "title": mine["name"] if mine else (p.get("title") or ""),
                "kind": "Movie",
                "year": int(date[:4]) if date[:4].isdigit() else None,
                "size": "",
                "part": "story",
                "tag": "story",
                "state": state,
                "ask": {"kind": "movie", "tmdb": tmdb} if not mine and state in ("missing", "soon") else None,
                "why": "",
                "image": ("https://image.tmdb.org/t/p/w300" + p["posterPath"]) if p.get("posterPath") else "",
                "mine": mine,
                "tmdb": tmdb,
                "show": False,
            }
        )
    name = re.sub(r"\s*[-–]?\s*(Collection|Saga)$", "", col["name"]).strip() or col["name"]
    return {"name": name, "source": "TMDB collection", "pieces": pieces}


def _from_anime(info, lib, token, user):
    """The anime franchise from benflix_specials with the person's marks added"""
    pieces = []
    for p in info.get("pieces") or []:
        mine = None
        season_mine = None
        if p.get("format") == "MOVIE" and p.get("tmdb"):
            mine = lib["movie_tmdb"].get(p["tmdb"])
        elif p.get("tvdb"):
            show = lib["show_tvdb"].get(p["tvdb"])
            if show and p.get("season"):
                try:
                    season_mine = _seasons(show["id"], token, user).get(int(p["season"]))
                except Exception:  # noqa: BLE001
                    season_mine = None
                if season_mine:
                    mine = {**season_mine, "series": show["id"], "id": show["id"], "type": "Series"}
                    # Owned seasons keep Jellyfin's own name when it says more than "Season 2"
                    if not re.fullmatch(r"(?i)season \d+", season_mine["name"].strip()):
                        p = {**p, "title": f"{season_mine['name']}"}
        title = (mine or {}).get("name") if mine and not season_mine else p.get("title")
        pieces.append({**p, "title": title or p.get("title") or "", "mine": mine, "show": p.get("format") in ("TV", "TV_SHORT")})
    return {"name": info.get("name") or "", "source": info.get("source") or "MyAnimeList", "pieces": pieces}


def _request_page(p):
    """Where a piece that isn't on Glowfin opens: its Requests page ({"kind": "movie" or "tv", "tmdb": N}), or None"""
    ask = p.get("ask") or {}
    tmdb = p.get("tmdb") if isinstance(p.get("tmdb"), int) else None
    if tmdb is None and isinstance(ask.get("tmdb"), int) and ask.get("kind") in ("movie", "tv"):
        return {"kind": ask["kind"], "tmdb": ask["tmdb"]}
    if tmdb is None:
        return None
    if p.get("format"):
        kind = "movie" if p["format"] == "MOVIE" else "tv"
    elif "show" in p:
        kind = "tv" if p["show"] else "movie"
    else:
        kind = ask.get("kind") if ask.get("kind") in ("movie", "tv") else "movie"
    return {"kind": kind, "tmdb": tmdb}


def _track(order, this_ids, token, user):
    """Adds watched / watching / up next, the summary line and where the list opens"""
    pieces = order["pieces"]
    counted = [p for p in pieces if p.get("part", "story") == "story" and p.get("tag") != "skip"]
    counted_ids = {id(p) for p in counted}
    watched = 0
    nxt = None
    for p in pieces:
        mine = p.get("mine")
        if mine and p["state"] in ("here", "some", "unknown"):
            if mine.get("played"):
                p["state"] = "watched"
            elif mine.get("started"):
                p["state"] = "watching"
                p["progress"] = round(mine.get("pct") or 0, 3)
        if id(p) in counted_ids and p["state"] == "watched":
            watched += 1
    # Up next: the piece you're part way through; otherwise the first one after the furthest you've watched
    # (so watching Harry Potter first doesn't send you back to Fantastic Beasts); otherwise the first unwatched
    nxt = next((p for p in counted if p["state"] == "watching"), None)
    if nxt is None:
        furthest = max((i for i, p in enumerate(counted) if p["state"] == "watched"), default=-1)
        nxt = next((p for p in counted[furthest + 1 :] if p["state"] != "watched"), None)
        nxt = nxt or next((p for p in counted if p["state"] != "watched"), None)
    next_words = None
    if nxt is not None:
        next_words = nxt["title"]
        if nxt["state"] == "watching" and nxt.get("mine") and nxt.get("show"):
            ep = _next_up(nxt["mine"].get("series") or nxt["mine"]["id"], token, user)
            if ep:
                next_words = f"{nxt['title']}, {ep}" if "season" not in ep.lower() or not nxt.get("season") else ep
        if nxt["state"] == "here":
            nxt["state"] = "next"
    open_at = None
    out = []
    for i, p in enumerate(pieces):
        mine = p.pop("mine", None) or {}
        p["page"] = None if mine.get("id") else _request_page(p)
        p.pop("show", None)
        p["item"] = mine.get("series") or mine.get("id")
        p["item_type"] = mine.get("type") or ""
        p["this"] = bool(mine.get("id")) and mine.get("id") in this_ids
        if p is nxt:
            open_at = i
        out.append(p)
    if open_at is None:
        open_at = next((i for i, p in enumerate(out) if p["this"]), 0)
    order["pieces"] = out
    order["watched"] = watched
    order["total"] = len(counted)
    order["next"] = next_words or ""
    order["open"] = open_at
    return order


def watch_order(item_id, token, user, is_kids):
    """The Watch order for one title, or {"pieces": []} when it has none"""
    item = _get(f"/Users/{user}/Items/{item_id}?Fields=ProviderIds,ProductionYear", token) or {}
    kind = item.get("Type")
    this_ids = {item.get("Id")}
    if kind in ("Episode", "Season") and item.get("SeriesId"):
        item = _get(f"/Users/{user}/Items/{item['SeriesId']}?Fields=ProviderIds,ProductionYear", token) or {}
        kind = item.get("Type")
    this_ids.add(item.get("Id"))
    if kind not in ("Movie", "Series"):
        return {"pieces": []}
    ids = item.get("ProviderIds") or {}
    tmdb = int(ids["Tmdb"]) if str(ids.get("Tmdb") or "").isdigit() else None
    tvdb = int(ids["Tvdb"]) if str(ids.get("Tvdb") or "").isdigit() else None
    is_show = kind == "Series"
    # Speed batch 1: the whole library (with watched marks) is only read once we know this title has a Watch order
    lib = None
    order = None
    # 1. A ready-made order (mixed movies and shows)
    made = _ready_made_for(item.get("Name") or "", item.get("ProductionYear"), is_show) or _ready_made_for(
        item.get("OriginalTitle") or "", item.get("ProductionYear"), is_show
    )
    if made:
        lib = _library(token, user)
        order = _from_ready_made(made[0], made[1], lib, not is_kids)
    # 2. Anime: the whole franchise, MyAnimeList first
    if order is None and _specials is not None and (tmdb or tvdb):
        query = {"tmdb": [str(tmdb)], "kind": ["tv" if is_show else "movie"]} if tmdb else {"tvdb": [str(tvdb)]}
        try:
            root = _specials._root_for(query)
            if not root and tvdb and tmdb:
                root = _specials._root_for({"tvdb": [str(tvdb)]})
            if root:
                info = _specials.franchise(root)
                if info.get("building"):
                    return {"pieces": [], "building": True}
                if len(info.get("pieces") or []) >= 2:
                    lib = lib or _library(token, user)
                    order = _from_anime(info, lib, token, user)
        except Exception as e:  # noqa: BLE001
            log(f"anime order for {item.get('Name')} didn't work ({e})")
    # 3. A movie series (TMDB collection)
    if order is None and not is_show and tmdb:
        col = _collection(tmdb)
        if col:
            lib = lib or _library(token, user)
            order = _from_collection(col, lib)
    if order is None or len(order["pieces"]) < 2:
        return {"pieces": []}
    if is_kids:
        for p in order["pieces"]:
            p["ask"] = None
    order = _track(order, this_ids, token, user)
    order["can_get"] = not is_kids
    return order


def _first_episode(series_id, season, token, user):
    """The first episode of a season to play (the first unwatched one, else the first)"""
    items = (_get(f"/Shows/{series_id}/Episodes?season={int(season)}&userId={user}&EnableUserData=true&Limit=60", token) or {}).get("Items") or []
    items = [e for e in items if (e.get("ParentIndexNumber") or 0) == int(season)]
    first = next((e for e in items if not (e.get("UserData") or {}).get("Played")), None) or (items[0] if items else None)
    return (first or {}).get("Id")


def after(item_id, token, user, is_kids):
    """Batch list 2 (F2): what the watch order says comes after this episode, when it ends a season.

    {} while the show simply goes on (the player's own Up next is right), else {"piece": <a watch order line>,
    "play": <Jellyfin id to play, or None>}. "play" is the movie, or the first episode to watch of that season.
    """
    ep = _get(f"/Users/{user}/Items/{item_id}?Fields=ProviderIds", token) or {}
    if ep.get("Type") != "Episode" or not ep.get("SeriesId"):
        return {}
    season = ep.get("ParentIndexNumber")
    if not season:
        return {}
    series = ep["SeriesId"]
    # Another episode left in this season: nothing to change
    rest = (_get(f"/Shows/{series}/Episodes?season={int(season)}&userId={user}&StartItemId={item_id}&Limit=3", token) or {}).get("Items") or []
    if any(e.get("Id") != item_id and (e.get("ParentIndexNumber") or 0) == int(season) for e in rest):
        return {}
    order = watch_order(series, token, user, is_kids)
    pieces = order.get("pieces") or []
    story = [p for p in pieces if p.get("part", "story") == "story" and p.get("tag") != "skip"]
    here = next((i for i, p in enumerate(story) if p.get("this") and str(p.get("season") or "") == str(season)), None)
    if here is None:
        return {}
    nxt = next((p for p in story[here + 1 :] if p.get("state") != "watched"), None)
    if nxt is None:
        return {}
    play = None
    if nxt.get("item") and nxt.get("state") in ("here", "next", "watching", "some", "unknown"):
        if (nxt.get("item_type") or "") == "Movie":
            play = nxt["item"]
        elif nxt.get("season"):
            # The same show's next season: the player's own Up next already goes there
            if nxt["item"] == series:
                return {}
            play = _first_episode(nxt["item"], nxt["season"], token, user)
    if play is None and not (nxt.get("ask") and order.get("can_get")):
        return {}
    return {"piece": nxt, "play": play}


def route(method, path, query, token, user_id, is_kids):
    """GET /api/watchorder?item=<Jellyfin id> (and /after). Returns (status, answer)."""
    if method != "GET" or path not in ("/api/watchorder", "/api/watchorder/after"):
        return 404, {"error": "Not found"}
    item = re.sub(r"[^0-9a-fA-F-]", "", (query.get("item") or [""])[0])
    if not item:
        return 400, {"error": "Which title?"}
    if path == "/api/watchorder/after":
        try:
            return 200, _cached("after", (item, user_id), MINUTE, lambda: after(item, token, user_id, is_kids))
        except Exception as e:  # noqa: BLE001
            log(f"what comes after {item} failed ({e})")
            return 502, {"error": str(e)}
    try:
        with _lock:
            none_at = _cache.get(("none", (item, is_kids)))
        if none_at and time.time() - none_at[0] < NONE_KEEP:
            return 200, {"pieces": []}
        answer = _cached("answer", (item, user_id), MINUTE, lambda: watch_order(item, token, user_id, is_kids))
        if answer.get("building"):
            with _lock:
                _cache.pop(("answer", (item, user_id)), None)
        elif not answer.get("pieces"):
            # Most shows have no Watch order: remember that for everyone, so opening them again asks nothing
            with _lock:
                _cache[("none", (item, is_kids))] = (time.time(), True)
        return 200, answer
    except Exception as e:  # noqa: BLE001
        log(f"watch order for {item} failed ({e})")
        return 502, {"error": str(e)}
