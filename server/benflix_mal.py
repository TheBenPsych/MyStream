"""MyAnimeList for Tower: Jikan first, the official MyAnimeList site as the backup (Ben 2026-12-15 fix list).

Since Tue 2026-12-08 Ben's home internet can't reach Jikan (api.jikan.moe, "Network unreachable"), while the
official MyAnimeList site (api.myanimelist.net) still answers. Two things here:

- When Jikan can't be reached, Tower stops asking it for a while (10 minutes, then 20, 40... up to 6 hours) instead of
  trying every few seconds. That was thousands of errors a week on the Fix list.
- While Jikan is out, the same answer is made from the official MyAnimeList site, once Ben has saved a free
  MyAnimeList Client ID (Server > Tower > Book lists). The answers are made to look like Jikan's, so the rest of
  Tower doesn't need to know which one answered.

get(path) is used by the helper (anime scores, Top 10, Requests rows, title extras) and the books helper (manga).
Only the Python standard library.
"""

import json
import os
import re
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

try:
    import benflix_sources as _sources
except ImportError:  # pragma: no cover
    _sources = None

JIKAN = "https://api.jikan.moe/v4/"
OFFICIAL = "https://api.myanimelist.net/v2/"
UA = "Glowfin-Tower/1.0"
KEY_DIRS = ("/saves/.benflix", "/tmp/benflix-mal")
JIKAN_GAP_S = 1.6  # every Jikan question Tower asks, a little over a second apart (MyAnimeList's limit is per home)
OFFICIAL_GAP_S = 1.0
OUT_FIRST_S = 10 * 60  # Jikan out of reach: stop asking for 10 minutes, doubling each time it's still out...
OUT_MOST_S = 6 * 3600  # ...up to 6 hours


class Resting(Exception):
    """Neither Jikan nor the official MyAnimeList site can answer now (out of reach, said slow down, or no Client ID)"""


_lock = threading.Lock()
_jikan_gate = threading.Lock()
_official_gate = threading.Lock()
_state = {
    "jikan_rest": 0.0,  # nothing is asked from Jikan until then
    "jikan_steps": 0,  # how many times in a row Jikan was out of reach
    "jikan_out_since": 0.0,
    "jikan_why": "",
    "official_rest": 0.0,
    "official_ok": None,  # True / False / None (not tried yet)
    "official_problem": "",
    "official_at": 0.0,
    "jikan_last": 0.0,
    "official_last": 0.0,
}
_key = {"id": None}


# ---------- The Client ID (Ben makes one free at myanimelist.net/apiconfig) ----------


def _key_file():
    for d in KEY_DIRS:
        try:
            os.makedirs(d, exist_ok=True)
            if os.access(d, os.W_OK):
                return os.path.join(d, "mal-key.json")
        except OSError:
            continue
    return os.path.join(KEY_DIRS[-1], "mal-key.json")


def client_id():
    if _key["id"] is None:
        k = (os.environ.get("MAL_CLIENT_ID") or "").strip()
        if not k:
            try:
                with open(_key_file()) as f:
                    k = str((json.load(f) or {}).get("client_id") or "").strip()
            except (OSError, ValueError, AttributeError):
                k = ""
        _key["id"] = k
    return _key["id"]


def set_client_id(value):
    """Ben pastes (or clears) the Client ID; it is tried straight away. Returns the Server page's answer."""
    k = re.sub(r"\s+", "", str(value or ""))[:100]
    try:
        path = _key_file()
        with open(path + ".tmp", "w") as f:
            json.dump({"client_id": k}, f)
        os.replace(path + ".tmp", path)
    except OSError as e:
        return dict(status(), message=f"Tower couldn't save it ({e}).")
    _key["id"] = k
    with _lock:
        _state.update(official_ok=None, official_problem="", official_rest=0.0)
    if not k:
        return dict(status(), message="MyAnimeList Client ID removed.")
    try:
        body = _official_raw("anime/1?fields=mean")
        name = body.get("title") or "an anime"
        return dict(status(), message=f"MyAnimeList Client ID works (found {name}). Tower uses it whenever Jikan can't be reached.")
    except Resting:
        return dict(status(), message="Saved, but MyAnimeList didn't answer just now. Tower tries again by itself.")
    except Exception as e:  # noqa: BLE001
        return dict(status(), message=_official_problem(e))


def status():
    now = time.time()
    with _lock:
        s = dict(_state)
    return {
        "set": bool(client_id()),
        "ok": s["official_ok"],
        "problem": s["official_problem"] or None,
        "checkedAt": int(s["official_at"]) or None,
        "jikanOut": s["jikan_rest"] > now,
        "jikanOutSince": int(s["jikan_out_since"]) or None,
        "jikanTryAgainAt": int(s["jikan_rest"]) if s["jikan_rest"] > now else None,
        "jikanWhy": s["jikan_why"] or None,
    }


def jikan_out():
    return time.time() < _state["jikan_rest"]


def rest_until():
    """When Tower asks Jikan again (0 = it's asking now)"""
    return _state["jikan_rest"] if jikan_out() else 0.0


# ---------- Asking ----------


def _note(ok, words=None):
    if _sources is not None:
        _sources.note("mal", ok, words)


def _space(gate, which, gap):
    with gate:
        wait = _state[which] + gap - time.time()
        if wait > 0:
            time.sleep(wait)
        _state[which] = time.time()


def _jikan_out_of_reach(e):
    with _lock:
        steps = _state["jikan_steps"]
        secs = min(OUT_MOST_S, OUT_FIRST_S * (2 ** min(steps, 8)))
        if not steps:
            _state["jikan_out_since"] = time.time()
        _state.update(jikan_rest=time.time() + secs, jikan_steps=steps + 1, jikan_why=repr(e)[:160])
    _note(False, f"Jikan can't be reached ({e}); tried again in {int(secs // 60)} minutes")


def _jikan_slow_down(e):
    secs = 90
    try:
        secs = int((e.headers.get("Retry-After") if e.headers else None) or 90)
    except (TypeError, ValueError):
        secs = 90
    with _lock:
        _state["jikan_rest"] = time.time() + min(max(secs, 30), 600)


def _jikan(path, timeout):
    req = urllib.request.Request(JIKAN + path, headers={"Accept": "application/json", "User-Agent": UA})
    _space(_jikan_gate, "jikan_last", JIKAN_GAP_S)
    with urllib.request.urlopen(req, timeout=timeout) as r:
        body = json.load(r) or {}
    with _lock:
        _state.update(jikan_steps=0, jikan_out_since=0.0, jikan_why="")
    _note(True)
    return body


def get(path, timeout=20):
    """Jikan's whole answer for path ("anime/1/full", "top/anime?filter=airing&page=2", "manga/2"); when Jikan can't
    answer, the same answer made from the official MyAnimeList site. Raises HTTPError 404 when MyAnimeList doesn't
    have it, and Resting when neither can answer now."""
    path = path.lstrip("/")
    if not jikan_out():
        try:
            return _jikan(path, timeout)
        except urllib.error.HTTPError as e:
            if e.code == 404:
                raise
            if e.code == 429:
                _jikan_slow_down(e)
            elif e.code < 500:
                raise
            else:
                _note(False, f"Jikan answered {e.code}")
        except (urllib.error.URLError, OSError) as e:  # "Network unreachable", timed out, refused...
            _jikan_out_of_reach(e)
        except ValueError:  # a broken answer: the backup this time
            pass
    return official(path, timeout)


# ---------- The official MyAnimeList site, answers made to look like Jikan's ----------

ANIME_FIELDS = ("id,title,main_picture,alternative_titles,start_date,start_season,synopsis,mean,num_list_users,media_type,"
                "status,genres,num_episodes,rating")
MANGA_FIELDS = ("id,title,main_picture,alternative_titles,start_date,synopsis,mean,num_list_users,media_type,status,genres,"
                "num_chapters,num_volumes,authors{first_name,last_name}")
_TYPES = {"tv": "TV", "movie": "Movie", "ona": "ONA", "ova": "OVA", "special": "Special", "tv_special": "TV Special",
          "music": "Music", "cm": "CM", "pv": "PV", "manga": "Manga", "light_novel": "Light Novel", "novel": "Novel",
          "one_shot": "One-shot", "doujinshi": "Doujinshi", "manhwa": "Manhwa", "manhua": "Manhua", "oel": "OEL"}
_STATUS = {"finished_airing": "Finished Airing", "currently_airing": "Currently Airing", "not_yet_aired": "Not yet aired",
           "finished": "Finished", "currently_publishing": "Publishing", "not_yet_published": "Not yet published",
           "on_hiatus": "On Hiatus", "discontinued": "Discontinued"}
_RATINGS = {"g": "G - All Ages", "pg": "PG - Children", "pg_13": "PG-13 - Teens 13 or older",
            "r": "R - 17+ (violence & profanity)", "r+": "R+ - Mild Nudity", "rx": "Rx - Hentai"}
_RANKS = {"airing": "airing", "upcoming": "upcoming", "bypopularity": "bypopularity", "favorite": "favorite"}


def _official_problem(e):
    if isinstance(e, urllib.error.HTTPError) and e.code in (400, 401, 403):
        return "MyAnimeList didn't accept that Client ID. Copy the Client ID (not the Client Secret) from myanimelist.net/apiconfig."
    return f"MyAnimeList didn't answer ({e}). Tower tries again by itself."


def _official_raw(path, timeout=20):
    k = client_id()
    if not k:
        raise Resting("no MyAnimeList Client ID saved")
    if time.time() < _state["official_rest"]:
        raise Resting("the official MyAnimeList site is resting")
    sep = "&" if "?" in path else "?"
    req = urllib.request.Request(OFFICIAL + path + sep + "nsfw=false",
                                 headers={"Accept": "application/json", "User-Agent": UA, "X-MAL-CLIENT-ID": k})
    _space(_official_gate, "official_last", OFFICIAL_GAP_S)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            body = json.load(r) or {}
    except urllib.error.HTTPError as e:
        if e.code == 404:
            raise
        with _lock:
            _state.update(official_ok=False, official_problem=_official_problem(e), official_at=time.time(),
                          official_rest=time.time() + (600 if e.code in (401, 403, 429) or e.code >= 500 else 60))
        raise Resting(f"MyAnimeList answered {e.code}") from e
    except (urllib.error.URLError, OSError, ValueError) as e:
        with _lock:
            _state.update(official_ok=False, official_problem=_official_problem(e), official_at=time.time(),
                          official_rest=time.time() + 600)
        raise Resting(repr(e)) from e
    with _lock:
        _state.update(official_ok=True, official_problem="", official_at=time.time())
    _note(True)
    return body


def _as_jikan(n, kind):
    """One official MyAnimeList entry, shaped like Jikan's"""
    if not isinstance(n, dict) or not n.get("id"):
        return None
    alt = n.get("alternative_titles") or {}
    pic = n.get("main_picture") or {}
    sd = str(n.get("start_date") or "")
    year = int(sd[:4]) if sd[:4].isdigit() else (n.get("start_season") or {}).get("year")
    month = int(sd[5:7]) if sd[5:7].isdigit() else None
    day = int(sd[8:10]) if sd[8:10].isdigit() else None
    out = {
        "mal_id": int(n["id"]),
        "title": n.get("title"),
        "title_english": alt.get("en") or None,
        "title_japanese": alt.get("ja") or None,
        "title_synonyms": list(alt.get("synonyms") or []),
        "images": {"jpg": {"image_url": pic.get("medium") or pic.get("large"), "large_image_url": pic.get("large") or pic.get("medium")}},
        "score": n.get("mean"),
        "members": n.get("num_list_users"),
        "synopsis": n.get("synopsis"),
        "genres": [{"name": g.get("name")} for g in n.get("genres") or [] if isinstance(g, dict) and g.get("name")],
        "type": _TYPES.get(n.get("media_type") or "", (n.get("media_type") or "").upper() or None),
        "status": _STATUS.get(n.get("status") or ""),
    }
    if kind == "anime":
        out.update(year=year, episodes=n.get("num_episodes") or None, rating=_RATINGS.get(n.get("rating") or ""),
                   aired={"prop": {"from": {"year": year, "month": month, "day": day}}})
        secs = n.get("average_episode_duration")
        if isinstance(secs, (int, float)) and secs > 0:
            hrs, mins = divmod(int(round(secs / 60)), 60)
            out["duration"] = (f"{hrs} hr {mins} min" if hrs else f"{mins} min per ep")
        if "related_anime" in n or "related_manga" in n:
            # Jikan's "relations": [{"relation": "Sequel", "entry": [{"mal_id": 2, "type": "anime"}]}]
            groups = {}
            for kind_, key in (("anime", "related_anime"), ("manga", "related_manga")):
                for r in n.get(key) or []:
                    node = (r or {}).get("node") or {}
                    rel = str((r or {}).get("relation_type") or "other")
                    if node.get("id"):
                        name = "Spin-off" if rel == "spin_off" else rel.replace("_", " ").capitalize()
                        groups.setdefault(name, []).append({"mal_id": int(node["id"]), "type": kind_, "name": node.get("title")})
            out["relations"] = [{"relation": k, "entry": v} for k, v in groups.items()]
    else:
        out.update(chapters=n.get("num_chapters") or None, volumes=n.get("num_volumes") or None,
                   published={"prop": {"from": {"year": year, "month": month}}},
                   authors=[{"name": ", ".join(x for x in ((a.get("node") or {}).get("last_name"), (a.get("node") or {}).get("first_name")) if x)}
                            for a in n.get("authors") or [] if isinstance(a, dict)])
    return out


def _season_now():
    lt = time.localtime()
    return lt.tm_year, ("winter", "spring", "summer", "fall")[(lt.tm_mon - 1) // 3]


def official(path, timeout=20):
    """Jikan's answer for path, made from the official MyAnimeList site; Resting when that can't be done"""
    base, _, qs = path.partition("?")
    q = {k: v[-1] for k, v in urllib.parse.parse_qs(qs).items()}
    page = int(q.get("page") or 1) if str(q.get("page") or "1").isdigit() else 1
    size = min(int(q.get("limit") or 25) if str(q.get("limit") or "25").isdigit() else 25, 100)

    def one(kind, mal, full=False):
        fields = ANIME_FIELDS if kind == "anime" else MANGA_FIELDS
        if full and kind == "anime":
            fields += ",average_episode_duration,related_anime,related_manga"
        n = _official_raw(f"{kind}/{int(mal)}?fields={fields}", timeout)
        return {"data": _as_jikan(n, kind) or {}}

    def many(kind, api, per=None, keep=None):
        per = per or size
        sep = "&" if "?" in api else "?"
        body = _official_raw(f"{api}{sep}limit={per}&offset={(page - 1) * per}&fields={ANIME_FIELDS if kind == 'anime' else MANGA_FIELDS}", timeout)
        rows = [_as_jikan((x or {}).get("node"), kind) for x in body.get("data") or []]
        rows = [x for x in rows if x and (keep is None or keep(x))]
        return {"data": rows, "pagination": {"has_next_page": bool((body.get("paging") or {}).get("next"))}}

    m = re.fullmatch(r"(anime|manga)/(\d+)(/full)?", base)
    if m:
        return one(m.group(1), m.group(2), bool(m.group(3)))
    if re.fullmatch(r"anime/\d+/characters", base):
        return {"data": []}  # the official site has no cast list: AniList's cast stays on the page
    if base == "top/anime":
        kind = (q.get("type") or "").lower()
        rank = "movie" if kind == "movie" else _RANKS.get(q.get("filter") or "", "all")
        if kind and kind != "movie":
            rank = {"tv": "tv", "ova": "ova", "special": "special"}.get(kind, rank)
        return many("anime", f"anime/ranking?ranking_type={rank}")
    if base == "seasons/now":
        y, s = _season_now()
        return many("anime", f"anime/season/{y}/{s}?sort=anime_num_list_users")
    m = re.fullmatch(r"seasons/(\d{4})/(winter|spring|summer|fall)", base)
    if m:
        return many("anime", f"anime/season/{m.group(1)}/{m.group(2)}?sort=anime_num_list_users")
    if base == "anime" and not q.get("q") and q.get("start_date") and (q.get("type") or "").lower() == "movie":
        # Movies from the past year, most members first (Ben 2026-12-23, Top 10 not out yet): the last four seasons' movies
        y, s = _season_now()
        rows, names = [], ("winter", "spring", "summer", "fall")
        for back in range(4):
            i = names.index(s) - back
            got = many("anime", f"anime/season/{y + i // 4}/{names[i % 4]}?sort=anime_num_list_users", per=100, keep=lambda x: x.get("type") == "Movie")
            rows += got["data"]
        rows = list({x["mal_id"]: x for x in rows}.values())
        rows.sort(key=lambda x: -(x.get("members") or 0))
        return {"data": rows[:size], "pagination": {"has_next_page": False}}
    if base == "anime" and not q.get("q") and q.get("order_by") == "members":
        # Jikan's "most popular finished TV shows": the official popularity list, finished TV kept (100 a page)
        want_type = (q.get("type") or "").lower()
        want_done = q.get("status") == "complete"
        return many("anime", "anime/ranking?ranking_type=bypopularity", per=100, keep=lambda x: (
            (not want_type or (x.get("type") or "").lower() == want_type) and (not want_done or x.get("status") == "Finished Airing")))
    if base == "top/manga":
        rank = {"bypopularity": "bypopularity", "favorite": "favorite"}.get(q.get("filter") or "", "manga")
        return many("manga", f"manga/ranking?ranking_type={rank}")
    if base in ("anime", "manga") and len((q.get("q") or "").strip()) >= 3:
        return many(base, f"{base}?q={urllib.parse.quote((q.get('q') or '').strip()[:64])}")
    raise Resting(f"the official MyAnimeList site can't answer {base}")
