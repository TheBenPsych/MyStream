"""Glowfin Requests, the Coming soon page (Ben 2026-12-26, agreed in "Redesign Requests as its own portal").

How it works, in plain words:
- Ready at home this week: movies whose US digital or disc day is in the next seven days, and new seasons that start.
- In theaters: movies out in US theaters that can't be had at home yet, with the day they can, when there is one.
- Only US dates count, so something that came out on disc in another country isn't called ready.
- Nothing obscure: English, or known well enough here. No shorts, nothing explicit, nothing that's already here,
  asked for, or hidden with "Not for me".
- About a dozen in a row: the four biggest stay, the other eight change every day and lean towards what this person
  watches, with at least two that are less known. The ones shown the last few days rest. See all has every one.

GET /api/requests/coming  {"at", "building", "home": [...], "homeAll": [...], "theaters": [...], "theatersAll": [...]}
    each title is in the shape Seerr's lists use, with "homeDay" ("2027-01-06" or ""), "season" (a new season's
    number or null) and "reason" (words, or "")

What's coming is looked up twice a day for everyone, and saved beside the For you pages (/skips/foryou). Who watches
what comes from benflix_foryou.py. Only uses the Python standard library.
"""

import random
import threading
import time
import urllib.error
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta

import benflix_foryou as foryou

DAY = 86400
KEEP = 12 * 3600
REST = 120  # seconds between tries when it couldn't be looked up
TASTE_KEEP = 20 * 3600
MOVIE_PAGES = 10  # 20 titles each, best known first
SHOW_PAGES = 6
WEEK = 7
THEATER_DAYS = 200  # in theaters longer ago than this with no home day: the list is missing it
STAY = 4
ROW = 12
NEXT = 40
LESSER = 2
RESTS = 3  # days a title rests after it was in the changing part of the row
FEW_VOTES = 60  # a film in another language needs this many votes to be known here
SHORT = 60  # minutes

_lock = threading.RLock()
_pool = {}  # {"at", "home": [...], "theaters": [...]}
_tastes = {}  # user id -> {"at", "genres": {id: share}, "people": {id: words}}
_shown = {}  # user id -> {"day", "home": [keys], "theaters": [keys], "seen": {key: day}}
_state = {"busy": False, "rest": 0}


def log(text):
    print("coming: " + text, flush=True)


def _day(n=0):
    return (datetime.now() + timedelta(days=n)).strftime("%Y-%m-%d")


# ---------------------------------------------------------------- what's coming, for everyone


def us_days(details):
    """(first US theater day, first US digital or disc day) of a movie as Seerr tells it, "" when there is none"""
    theater, home = [], []
    for country in (details.get("releases") or {}).get("results") or []:
        if country.get("iso_3166_1") != "US":
            continue
        for r in country.get("release_dates") or []:
            day = str(r.get("release_date") or "")[:10]
            if len(day) == 10:
                if r.get("type") in (2, 3):
                    theater.append(day)
                elif r.get("type") in (4, 5):
                    home.append(day)
    return min(theater, default=""), min(home, default="")


def _known(d):
    """Made in English, or seen by enough people to be known here"""
    return d.get("originalLanguage") == "en" or (d.get("voteCount") or 0) >= FEW_VOTES or (d.get("popularity") or 0) >= FEW_VOTES


def _extra(card, d, home, season=None):
    credits = d.get("credits") or {}
    return dict(
        card, homeDay=home, season=season, popularity=d.get("popularity") or 0,
        genreIds=[g["id"] for g in d.get("genres") or [] if g.get("id")] or card.get("genreIds") or [],
        people=[p["id"] for p in credits.get("crew") or [] if p.get("job") in ("Director", "Creator") and p.get("id")][:2],
    )


def _movie(link, r):
    """("home" or "theaters", title) or None"""
    d = foryou._seerr(link, "GET", f"/movie/{r['id']}") or {}
    if d.get("adult") or 0 < (d.get("runtime") or 0) < SHORT or not d.get("posterPath") or not _known(d):
        return None
    theater, home = us_days(d)
    title = _extra(foryou._card(d, "movie"), d, home)
    if home and _day() <= home <= _day(WEEK - 1):
        return "home", title
    if theater and theater <= _day() and (home > _day() or (not home and theater >= _day(-THEATER_DAYS))):
        return "theaters", title
    return None


def _show(link, r):
    d = foryou._seerr(link, "GET", f"/tv/{r['id']}") or {}
    n = d.get("nextEpisodeToAir") or {}
    day = str(n.get("airDate") or "")[:10]
    if not d.get("posterPath") or not _known(d) or n.get("episodeNumber") != 1 or not n.get("seasonNumber") or not _day() <= day <= _day(WEEK - 1):
        return None
    return "home", _extra(foryou._card(d, "tv"), d, day, n["seasonNumber"])


def _look_up(link):
    asks = [(_movie, f"/discover/movies?page={p}&primaryReleaseDateGte={_day(-THEATER_DAYS)}&primaryReleaseDateLte={_day(WEEK)}") for p in range(1, MOVIE_PAGES + 1)]
    asks += [(_show, f"/discover/tv?page={p}") for p in range(1, SHOW_PAGES + 1)]
    asks += [(_show, f"/discover/tv?page=1&firstAirDateGte={_day()}&firstAirDateLte={_day(WEEK - 1)}")]
    missed = []

    def safely(work, *what):
        try:
            return work(*what)
        except (urllib.error.URLError, OSError, ValueError) as e:
            missed.append(str(e))
            return None

    with ThreadPoolExecutor(max_workers=5) as pool:
        lists = list(pool.map(lambda a: (a[0], safely(foryou._seerr, link, "GET", a[1]) or {}), asks))
        todo = {}
        for which, got in lists:
            for r in got.get("results") or []:
                if r.get("id") and not r.get("adult"):
                    todo.setdefault((which, r["id"]), r)
        found = list(pool.map(lambda x: safely(x[0][0], link, x[1]), todo.items()))
    if not todo or len(missed) > len(todo) / 3:
        raise OSError(f"Seerr didn't answer often enough ({len(missed)} missed, {missed[:1]})")
    out = {"at": int(time.time()), "home": [], "theaters": []}
    for f in found:
        if f:
            out[f[0]].append(f[1])
    for row in ("home", "theaters"):
        out[row].sort(key=lambda t: -t["popularity"])
    return out


def refresh():
    with _lock:
        if _state["busy"] or time.time() < _state["rest"]:
            return
        _state.update(busy=True, rest=time.time() + REST)
    try:
        token, _who = foryou._admin()
        link = foryou._seerr_link(token) if token else None
        if not link:
            log("no admin sign-in or no Seerr yet, trying again later")
            return
        got = _look_up(link)
        with _lock:
            _pool.clear()
            _pool.update(got)
            foryou._write("coming.json", got)
        log(f"{len(got['home'])} ready at home this week, {len(got['theaters'])} in theaters")
    except Exception as e:  # noqa: BLE001 (someone may be waiting for this page: say what went wrong and try again)
        log(f"couldn't look up what's coming: {type(e).__name__} {e}")
    finally:
        with _lock:
            _state["busy"] = False


# ---------------------------------------------------------------- one person's rows


def _taste(user):
    """Which kinds of films and shows this person watches, and the directors they've seen. Kept for a day."""
    kept = _tastes.get(user)
    if kept and time.time() - kept["at"] < TASTE_KEEP:
        return kept
    taste = {"at": time.time(), "genres": {}, "people": {}}
    try:
        token, _who = foryou._admin()
        link = foryou._seerr_link(token)
        films, _shows = foryou._taste(token, user)
        page = foryou._page_for(user) or {}
        for p in page.get("picks") or []:
            for g in p.get("genreIds") or []:
                taste["genres"][g] = taste["genres"].get(g, 0) + 1 / max(1, len(page["picks"]))
        for f in films[:40]:
            for pid, _name in (foryou._film(link, f["id"]) or {}).get("directors") or []:
                taste["people"].setdefault(pid, f"From the director of {f['name']}")
    except Exception as e:  # noqa: BLE001 (the row still works, it just doesn't lean anyone's way)
        log(f"couldn't read what they like: {type(e).__name__} {e}")
        taste["at"] -= TASTE_KEEP - 1800
    _tastes[user] = taste
    return taste


def _fits(title, taste):
    if any(p in taste["people"] for p in title.get("people") or []):
        return 2.0
    shares = [taste["genres"].get(g, 0) for g in title.get("genreIds") or []]
    return sum(shares) / len(shares) if shares else 0.0


def pick_row(titles, taste, rested, dice):
    """The dozen for today out of [titles] (best known first): the biggest stay, the rest is dealt"""
    stay, others = titles[:STAY], titles[STAY : STAY + NEXT]
    room = ROW - len(stay)
    if len(others) <= room:
        return stay + others
    fresh = [t for t in others if foryou._key(t) not in rested]
    if len(fresh) < room:
        fresh += [t for t in others if foryou._key(t) in rested][: room - len(fresh)]
    chance = {foryou._key(t): dice.random() * 0.6 + _fits(t, taste) for t in fresh}
    best = sorted(fresh, key=lambda t: -chance[foryou._key(t)])
    small = {foryou._key(t) for t in others[len(others) // 2 :]}
    lesser = [t for t in best if foryou._key(t) in small][:LESSER]
    taken = {foryou._key(t) for t in lesser}
    return stay + lesser + [t for t in best if foryou._key(t) not in taken][: room - len(lesser)]


def _rows(user, pool, have, nos):
    taste, today = _taste(user), _day()
    with _lock:
        mine = _shown.setdefault(user, {})
        if mine.get("day") != today:
            seen = {k: d for k, d in (mine.get("seen") or {}).items() if d > _day(-RESTS - 1)}
            for row in ("home", "theaters"):
                seen.update({k: mine["day"] for k in (mine.get(row) or [])[STAY:] if mine.get("day")})
            mine = _shown[user] = {"day": today, "seen": seen}
        out = {}
        for row in ("home", "theaters"):
            titles = []
            for t in pool[row]:
                k = foryou._key(t)
                here = k in have and not t["season"]
                asked = t["mediaInfo"]["status"] in foryou.ASKED and not t["season"]
                late = t["homeDay"] and t["homeDay"] < today
                if not (here or asked or late or k in nos):
                    why = next((taste["people"][p] for p in t.get("people") or [] if p in taste["people"]), "")
                    titles.append(dict({x: v for x, v in t.items() if x != "people"}, reason=why, people=t.get("people") or []))
            if row not in mine:
                mine[row] = [foryou._key(t) for t in pick_row(titles, taste, set(mine["seen"]), random.Random(f"{user}{today}{row}"))]
            # (the same dozen all day; one that was asked for or hidden just leaves)
            by_key = {foryou._key(t): t for t in titles}
            chosen = [by_key[k] for k in mine[row] if k in by_key]
            for name, some in ((row, chosen), (row + "All", titles)):
                out[name] = sorted(some, key=lambda t: t["homeDay"]) if row == "home" else some
        foryou._write("coming-shown.json", _shown)
    return out


def route(method, path, token, user_id, is_kids):
    if is_kids:
        return 403, {"error": "Requests aren't on Kids."}
    if method != "GET":
        return 404, {"error": "No such page."}
    with _lock:
        pool = dict(_pool)
    if not pool or time.time() - pool["at"] > KEEP:
        threading.Thread(target=refresh, daemon=True, name="coming").start()
    if not pool:
        return 200, {"at": 0, "building": True, "home": [], "homeAll": [], "theaters": [], "theatersAll": []}
    have = (foryou._have(token, user_id) or {}).get("tmdb") or {}
    return 200, dict(_rows(user_id, pool, have, foryou._nos.get(user_id) or {}), at=pool["at"], building=False)


def _loop():
    time.sleep(300)
    while True:
        if not _pool or time.time() - _pool["at"] > KEEP:
            refresh()
        time.sleep(1800)


def start():
    """Called once by the helper, after benflix_foryou has started"""
    kept = foryou._read("coming.json")
    if kept.get("at"):
        _pool.update(kept)
    _shown.update(foryou._read("coming-shown.json"))
    threading.Thread(target=_loop, daemon=True, name="coming").start()
