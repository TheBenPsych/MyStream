"""
Glowfin Lobby: a town by the sea in web Glowfin where the family walks around together, watches movies in step,
plays games and chats (designed 2026-11-13; made completely new 2026-12-22).

This file is Tower's "room helper". The browser side is server/web/js/lobby.js. It keeps in memory:
- Who is in each lobby and what each of them last said about themselves: which place they are in, where they stand, what
  they are doing (every browser sends its own about 8 times a second and gets everyone else's back in the same answer).
- The little messages the games between friends send each other (a throw, a cart's place in the race, a knock on a cabin
  door). Tower doesn't know the games: it only checks the size and hands each message to the people it is for, once.
- The chat (the last 60 lines).
- What every screen is playing and where it is in the movie, so every browser can stay in step.

Saved to disk, one small file per account: their look, and what they won, scored and built (see "What people keep").

Rules: up to 8 people a lobby. Kids profiles can't use the Lobby at all (Ben, 2026-11-15). A lobby closes 15 minutes after the
last person leaves. Someone who opens the Lobby in a second window moves to that window: the first one stops.
Only uses the Python standard library.
"""

import json
import os
import random
import re
import threading
import time

MAX_PEOPLE = 8
MAX_LOBBIES = 6
GONE_AFTER = 12  # seconds without hearing from a browser = that person left
LOADING_AFTER = 45  # the same while the places are still loading there: a slow computer can be busy for a while
CLOSE_AFTER = 15 * 60  # an empty lobby closes after this long
CHAT_KEEP = 60
PLACES = {  # where people can be, and what "brought everyone to" calls it
    "boardwalk": "the Boardwalk", "cinema": "the Glowfin Cinema", "lounge": "the Harbor Lounge", "arcade": "the Tidepool Arcade",
    "bowl": "Bayside Bowl", "skate": "the Low Tide Skate Park", "warehouse": "the Warehouse", "golf": "Rooftop Golf", "cabin": "the cabins",
}
SCREEN_NAMES = {"1": "Screen 1", "2": "Screen 2", "3": "Screen 3", "lounge": "the Lounge screen", "dock": "the dock-in screen"}
SCREEN_KEYS = tuple(SCREEN_NAMES)  # always there. Every cabin has a TV too: "cabin:" and its owner's id, made when something goes on it
MAX_INBOX = 400  # game messages waiting for one person
MAX_MESSAGE = 6000  # letters in one game message
MAX_OUT = 60  # game messages in one go
LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ"

_lock = threading.Lock()
_lobbies = {}  # code -> lobby (a dict)
_newest = {}  # account id -> the browser window that opened the Lobby last (the only one that counts)
_save_lock = threading.Lock()

# ---------- What people keep (2026-12-22) ----------
# Arcade tickets and prizes, bowling, skating, Warehouse wins, golf rounds, Lounge wins and their cabin: one file per account in
# SAVES_DIR (the games helper sets it; without it everything stays in memory). The browser sends the whole of one kind at a
# time; only parts we know are kept, each within what is possible. The *_FILE ones are from the old Lobby (one file for
# everybody each): they are only read, once per account, so nobody starts again from nothing.
SAVES_DIR = None
ARCADE_FILE = BOWL_FILE = SKATE_FILE = WAREHOUSE_FILE = None
_saves = {}  # account id -> {kind: what they keep}
FASTEST_LAP = 40  # seconds. A very good lap of the Warehouse's Grand Loop is about 55
GOLF_HOLES = {"full": 18, "front": 9, "back": 9}


def _int(v, hi, default=0):
    return int(_num(v, 0, hi, default))


def _dict(v):
    return v if isinstance(v, dict) else {}


def _word(v, most=16):
    """A short plain word (a machine, a ride, a prize), or nothing."""
    v = str(v if v is not None else "")
    return v if len(v) <= most and re.fullmatch(r"[A-Za-z0-9_.:-]+", v) else ""


def _keep_arcade(b, was):
    own = b.get("own") if isinstance(b.get("own"), list) else []
    return {"tokens": _int(b.get("tokens"), 100_000), "tickets": _int(b.get("tickets"), 10_000_000), "won": _int(b.get("won"), 100_000_000),
            "best": {_word(k): _int(v, 1_000_000_000) for k, v in list(_dict(b.get("best")).items())[:60] if _word(k)},
            "own": [w for w in dict.fromkeys(_word(p) for p in own[:60]) if w]}


def _keep_bowl(b, was):
    return {"best": _int(b.get("best"), 300), "games": _int(b.get("games"), 1_000_000), "strikes": _int(b.get("strikes"), 10_000_000),
            "spares": _int(b.get("spares"), 10_000_000), "wins": _int(b.get("wins"), 1_000_000), "ball": _int(b.get("ball"), 7, 4)}


def _keep_skate(b, was):
    return {"chal": {_word(k): 1 for k, v in list(_dict(b.get("chal")).items())[:40] if _word(k) and v}, "best": _int(b.get("best"), 100_000_000),
            "run": _int(b.get("run"), 1_000_000_000), "wins": _int(b.get("wins"), 1_000_000), "board": _int(b.get("board"), 7),
            "speed": b.get("speed") if b.get("speed") in ("chill", "fast", "turbo") else "fast"}


def _keep_warehouse(b, was):
    won, opt = _dict(b.get("won")), _dict(b.get("opt"))
    lap, old = _num(b.get("lap"), 0, 3600), _num(_dict(was).get("lap"), 0, 3600)
    if lap and lap < FASTEST_LAP:  # nobody drives that fast: keep the one from before
        lap = old
    return {"won": {k: _int(won.get(k), 1_000_000) for k in ("hide", "prop", "race")}, "lap": round(lap, 3), "opt": _opts(opt)}


def _keep_golf(b, was):
    best = {}
    for k, v in list(_dict(b.get("best")).items())[:20]:
        few = GOLF_HOLES.get(k) or (3 if re.fullmatch(r"deck[0-5]", str(k)) else 0)
        if few and _num(v, 0, 1000) >= few:  # a hole takes one stroke at the very least
            best[k] = _int(v, 1000)
    holes = {k: _int(v, 100) for k, v in list(_dict(b.get("holes")).items())[:18] if re.fullmatch(r"[1-9]|1[0-8]", str(k)) and _num(v, 0, 100) >= 1}
    return {"best": best, "holes": holes, "aces": _int(b.get("aces"), 1_000_000), "rounds": _int(b.get("rounds"), 1_000_000),
            "taught": 1 if b.get("taught") else 0, "opt": _opts(_dict(b.get("opt")))}


def _keep_lounge(b, was):
    """Wins and losses at each table: {"pool": [3, 1], ...}, and the odd best score."""
    out = {}
    for k, v in list(b.items())[:40]:
        k = _word(k)
        if k and isinstance(v, list):
            out[k] = [_int(n, 1_000_000) for n in v[:4]]
        elif k and isinstance(v, (int, float)):
            out[k] = _int(v, 1_000_000)
    return out


def _keep_cabin(b, was):
    """A room is a list of furniture and colours: {v, paint, fire, items}. art = the picture they painted themselves."""
    room = b.get("room") if isinstance(b.get("room"), dict) else None
    if room is not None and (not isinstance(room.get("items"), list) or len(room["items"]) > 600 or len(json.dumps(room)) > 200_000):
        raise LobbyError(400, "That cabin is too full to keep.")
    art = b.get("art")
    art = art if isinstance(art, str) and len(art) <= 200_000 and re.fullmatch(r"data:image/jpeg;base64,[A-Za-z0-9+/=]+", art) else None
    return {"home": 0, "night": round(_num(b.get("night"), 0, 1, 0.55), 3), "open": bool(b.get("open")), "room": room, "art": art}


def _opts(d):
    """What someone last picked in a game's menu: a handful of short words and numbers."""
    out = {}
    for k, v in list(d.items())[:12]:
        if _word(k) and (isinstance(v, (int, float)) and not isinstance(v, bool) and abs(v) < 10_000 or isinstance(v, str) and _word(v)):
            out[_word(k)] = v
    return out


KEEP = {"arcade": _keep_arcade, "bowl-score": _keep_bowl, "skate-save": _keep_skate, "ware-save": _keep_warehouse, "bay-golf": _keep_golf,
        "lounge-score": _keep_lounge, "bay-cabin": _keep_cabin}


def _old_file(path, user_id):
    """What the old Lobby kept for this account in one of its files."""
    try:
        with open(path, encoding="utf-8") as f:
            return _dict(_dict(json.load(f)).get(user_id))
    except (OSError, ValueError, TypeError):
        return {}


def _from_old(user_id):
    out = {}
    a, b, s, w = (_old_file(p, user_id) for p in (ARCADE_FILE, BOWL_FILE, SKATE_FILE, WAREHOUSE_FILE))
    if a:
        out["arcade"] = {"tokens": max(20, _int(a.get("tokens"), 100_000)), "tickets": _int(a.get("tickets"), 10_000_000), "best": {}, "own": [], "won": 0}
    if b:
        out["bowl-score"] = _keep_bowl(dict(b, ball=4), None)
    if s:
        out["skate-save"] = _keep_skate({"best": s.get("best"), "speed": s.get("speed")}, None)
    if w:  # (not the lap: the track is a new one)
        out["ware-save"] = _keep_warehouse({"won": {"hide": w.get("hs"), "prop": w.get("ph"), "race": w.get("race")},
                                            "opt": {"diff": "normal", "hide": "hide", "prop": "hide", "laps": 3, "len": 240}}, None)
    return out


def _saves_path(user_id):
    name = re.sub(r"[^A-Za-z0-9-]", "", user_id)[:64]
    return os.path.join(SAVES_DIR, name + ".json") if SAVES_DIR and name else None


def _saves_of(user_id):
    """Everything this account keeps. Call with _save_lock held."""
    if user_id not in _saves:
        got, path = None, _saves_path(user_id)
        if path and os.path.exists(path):
            try:
                with open(path, encoding="utf-8") as f:
                    got = _dict(json.load(f))
            except ValueError:  # half a file (Tower lost power?): put it aside, never write over it
                os.replace(path, path + ".broken")
            except OSError:
                raise LobbyError(500, "Tower couldn't read your Lobby things just now. Try again in a moment.")
        _saves[user_id] = _from_old(user_id) if got is None else got
    return _saves[user_id]


def saves(method, read_json, user_id):
    """GET: everything this account keeps. POST {k, v, cid}: keep one kind of it."""
    if not user_id:
        raise LobbyError(401, "Sign in again to keep your scores.")
    body = _dict(read_json()) if method == "POST" else {}
    with _save_lock:
        mine = _saves_of(user_id)
        if method == "GET":
            return 200, {"saves": mine}
        if _newest.get(user_id, body.get("cid")) != body.get("cid"):
            raise LobbyError(409, "The Lobby is open in another window now.")  # so yesterday's tickets never go over today's
        k, v = body.get("k"), body.get("v")
        if k not in KEEP or not isinstance(v, dict):
            raise LobbyError(400, "That can't be kept.")
        new = dict(mine, **{k: KEEP[k](v, mine.get(k))})
        path = _saves_path(user_id)
        if path:
            try:
                os.makedirs(SAVES_DIR, exist_ok=True)
                with open(path + ".tmp", "w", encoding="utf-8") as f:
                    json.dump(new, f)
                os.replace(path + ".tmp", path)
            except OSError:
                raise LobbyError(500, "Tower couldn't save that just now.")
        _saves[user_id] = new
        return 200, {"ok": True}


# ---------- Your look (2026-12-21, the new Boardwalk) ----------
# Each Jellyfin account's Lobby character (face, hair, clothes, colours) and up to 24 looks they saved in the Fitting
# room, in one small file. Everyone in a lobby gets each other's look. The games helper sets LOOK_FILE.
LOOK_FILE = None
_looks = None
LOOK_SLOTS = ("face", "hair", "body", "legs", "feet", "hat", "glasses", "back")
MAX_SAVED_LOOKS = 24


def _looks_load():
    global _looks
    if _looks is None:
        _looks = {}
        if LOOK_FILE:
            try:
                with open(LOOK_FILE, encoding="utf-8") as f:
                    d = json.load(f)
                if isinstance(d, dict):
                    _looks = d
            except (OSError, ValueError):
                pass
    return _looks


def _hex(v, default):
    return v if isinstance(v, str) and re.fullmatch(r"#[0-9A-Fa-f]{6}", v) else default


def _clean_look(d):
    """Only the parts a look is made of, each one checked, or None when it isn't a look."""
    if not isinstance(d, dict) or d.get("sex") not in ("m", "w"):
        return None
    out = {"sex": d["sex"]}
    for s in LOOK_SLOTS:
        v = d.get(s)
        out[s] = v if isinstance(v, str) and re.fullmatch(r"[a-z0-9]{1,16}", v) else None
    if not (out["face"] and out["body"] and out["legs"] and out["feet"]):
        return None
    out["beard"] = d.get("beard") if d.get("beard") in ("tache", "full") else ""
    out["skin"], out["hairc"], out["eyes"] = _hex(d.get("skin"), "#e0a07a"), _hex(d.get("hairc"), "#4a2a1c"), _hex(d.get("eyes"), "#1d120c")
    out["height"], out["build"] = round(_num(d.get("height"), 0.85, 1.12, 1.0), 3), round(_num(d.get("build"), 0.85, 1.22, 1.0), 3)
    part = r"[a-z]{1,10}\.[A-Za-z0-9_ ]{1,24}"
    col = d.get("col") if isinstance(d.get("col"), dict) else {}
    out["col"] = {k: v for k, v in list(col.items())[:60] if re.fullmatch(part, str(k)) and _hex(v, "")}
    off = d.get("off") if isinstance(d.get("off"), list) else []
    out["off"] = [v for v in off[:40] if isinstance(v, str) and re.fullmatch(part, v)]
    return out


def _clean_pic(v):
    """The small picture of a look (made by the Fitting room), or nothing."""
    return v if isinstance(v, str) and len(v) <= 40_000 and re.fullmatch(r"data:image/(?:jpeg|png|webp);base64,[A-Za-z0-9+/=]+", v) else ""


def look_of(method, read_json, user_id):
    """GET: this person's look and saved looks. POST {look, pic, ready}: wear it. POST {keep: {...}} / {drop: id}: the saved ones."""
    if not user_id:
        raise LobbyError(401, "Sign in again to keep your look.")
    body = (read_json() or {}) if method == "POST" else {}
    if not isinstance(body, dict):
        raise LobbyError(400, "That isn't a look.")
    with _save_lock:
        ls = _looks_load()
        mine = ls.get(user_id) or {"look": None, "pic": "", "ready": -1, "n": 0, "saved": []}
        if method == "GET":
            return 200, mine
        mine = dict(mine, saved=list(mine.get("saved") or []))
        if "look" in body:
            look = _clean_look(body["look"])
            if not look:
                raise LobbyError(400, "That isn't a look.")
            mine.update(look=look, pic=_clean_pic(body.get("pic")), ready=int(_num(body.get("ready"), -1, 99, -1)), n=mine.get("n", 0) + 1)
        if isinstance(body.get("keep"), dict):
            k, look = body["keep"], _clean_look(body["keep"].get("look"))
            kid = _text(k.get("id"), 24)
            if not look or not kid:
                raise LobbyError(400, "That isn't a look.")
            row = {"id": kid, "name": _text(k.get("name"), 30) or "My look", "look": look, "pic": _clean_pic(k.get("pic")), "at": int(_num(k.get("at"), 0, 1e14))}
            mine["saved"] = ([row] + [s for s in mine["saved"] if s.get("id") != kid])[:MAX_SAVED_LOOKS]
        if body.get("drop"):
            mine["saved"] = [s for s in mine["saved"] if s.get("id") != str(body["drop"])]
        ls[user_id] = mine
        if LOOK_FILE:
            try:
                os.makedirs(os.path.dirname(LOOK_FILE), exist_ok=True)
                tmp = LOOK_FILE + ".tmp"
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(ls, f)
                os.replace(tmp, LOOK_FILE)
            except OSError:
                raise LobbyError(500, "Tower couldn't save your look just now.")
        return 200, {"ok": True, "n": mine["n"]}


def _look_for(uid):
    """(number, look) for someone in a lobby. The number goes up with every change, so browsers only fetch a look once."""
    m = _looks_load().get(uid) or {}
    return m.get("n", 0), m.get("look")


class LobbyError(Exception):
    def __init__(self, status, message):
        super().__init__(message)
        self.status = status
        self.message = message


def _num(v, lo, hi, default=0.0):
    try:
        v = float(v)
    except (TypeError, ValueError):
        return default
    if v != v:  # not a number
        return default
    return max(lo, min(hi, v))


def _text(v, most):
    return re.sub(r"\s+", " ", str(v or "")).strip()[:most]


def _pass_host(lob):
    """The host left: whoever has been here the longest becomes the host, so someone is always in charge."""
    new = min(lob["people"].items(), key=lambda kv: kv[1]["came"])
    lob["host"], lob["host_name"] = new[0], new[1]["name"]
    _say(lob, None, f"{new[1]['name']} is the host now")


def _tidy():
    """Drops people who stopped answering and lobbies that have been empty for a while. Call with _lock held."""
    now = time.time()
    for code in list(_lobbies):
        lob = _lobbies[code]
        for uid in [u for u, p in lob["people"].items() if now - p["seen"] > (GONE_AFTER if p["place"] else LOADING_AFTER)]:
            _leave(lob, uid)
        if lob["people"]:
            lob["empty_since"] = None
        elif lob["empty_since"] is None:
            lob["empty_since"] = now
        elif now - lob["empty_since"] > CLOSE_AFTER:
            del _lobbies[code]


def _leave(lob, uid):
    name = lob["people"].pop(uid)["name"]
    _say(lob, None, f"{name} left the lobby")
    if not any(p["scr"] == "cabin:" + uid for p in lob["people"].values()):
        lob["screens"].pop("cabin:" + uid, None)  # nobody is in their cabin watching the TV
    if lob["host"] == uid and lob["people"]:
        _pass_host(lob)


def _say(lob, person, text, uid=None):
    lob["chat_n"] += 1
    lob["chat"].append({
        "n": lob["chat_n"],
        "name": person["name"] if person else "",
        "uid": uid or "",
        "text": text,
        "at": time.time(),
    })
    del lob["chat"][:-CHAT_KEEP]


def _tv_now(tv):
    """Where the movie is right now, in seconds."""
    pos = tv["pos"]
    if tv["playing"]:
        pos += time.time() - tv["at"]
    return pos


def _new_screen():
    return {"item": "", "title": "", "kids_ok": True, "playing": False, "pos": 0.0, "at": time.time(), "n": 0, "by": "", "by_id": "",
            "pre": [], "wait": "", "start_at": 0.0, "year": "", "runtime": 0}


def _screen_name(lob, key):
    if key in SCREEN_NAMES:
        return SCREEN_NAMES[key]
    owner = lob["people"].get(key[6:])
    return f"{owner['name']}'s cabin TV" if owner else "the cabin TV"


def _screen_watchers(lob, key):
    return [p["name"] for p in lob["people"].values() if p["scr"] == key]


def _public_screen(lob, key):
    sc = lob["screens"][key]
    return {
        "item": sc["item"], "title": sc["title"], "kids_ok": sc["kids_ok"], "playing": sc["playing"], "pos": round(_tv_now(sc), 3),
        "n": sc["n"], "by": sc["by"], "pre": sc["pre"], "wait": sc["wait"], "start_at": sc["start_at"], "year": sc["year"],
        "runtime": sc["runtime"], "watching": _screen_watchers(lob, key), "locked": key in lob["locked"],
    }


def _screens_tick(lob):
    """Starts screens that were waiting for two people to sit down, or for their start time. Call with _lock held."""
    now = time.time()
    for key, sc in lob["screens"].items():
        if not sc["item"] or not sc["wait"]:
            continue
        go = False
        if sc["wait"] == "two":
            seated = [p for p in lob["people"].values() if p["scr"] == key and p["sit"]]
            go = len(seated) >= 2
        elif sc["wait"] == "time":
            go = now >= sc["start_at"]
        if go:
            sc.update(wait="", playing=True, pos=0.0, at=now)
            sc["n"] += 1
            _say(lob, None, f"{sc['title']} is starting on {_screen_name(lob, key)}")


def _summary(lob, user_id):
    return {
        "code": lob["code"],
        "room": lob["room"],
        "host_name": lob["host_name"],
        "mine": lob["host"] == user_id,
        "title": ", ".join(sc["title"] for sc in lob["screens"].values() if sc["item"]),
        "people": [p["name"] for p in lob["people"].values()],
    }


# ---------- what people say about themselves, and to each other ----------
def _clean_state(s):
    """Where someone is and what they are doing, in the shape app/net.js in the Lobby's source sends it, or just the place."""
    out = {"p": s.get("p") if s.get("p") in PLACES else ""}
    if not out["p"] or not all(isinstance(s.get(k), (int, float)) for k in ("x", "y", "z", "f")):
        return dict(out, p="")  # still loading, or between two places
    for k, most in (("x", 2000), ("y", 500), ("z", 2000), ("f", 100)):
        out[k] = round(_num(s[k], -most, most), 3)
    out.update(m=_word(s.get("m"), 20) or "idle", sit=1 if s.get("sit") else 0, em=_word(s.get("em"), 12), en=_int(s.get("en"), 1_000_000_000), h=_word(s.get("h"), 20))
    tb = s.get("tb")  # the game table they are at: {k: which, h: who runs it, n: who is in, w: room for more, x: a note}
    if isinstance(tb, dict) and isinstance(tb.get("n"), list) and _table(tb.get("k")) and _small(tb.get("x"), 600):
        out["tb"] = {"k": tb["k"], "h": str(tb.get("h") or "")[:64], "n": [str(i)[:64] for i in tb["n"][:MAX_PEOPLE]], "w": 1 if tb.get("w") else 0, "x": tb.get("x")}
    if s.get("ex") is not None and _small(s["ex"], 3000):  # whatever the place itself needs to draw them (a skateboard, a hiding spot)
        out["ex"] = s["ex"]
    return out


def _table(v):
    return v if isinstance(v, str) and re.fullmatch(r"[A-Za-z0-9_./:-]{1,60}", v) else ""


def _small(v, most):
    return len(json.dumps(v)) <= most


def _hand_out(lob, me, user_id, body):
    """Puts this person's game messages in the boxes of whoever they are for. A batch that comes twice (the answer to the
    first got lost on the way) only counts once."""
    out, batch = body.get("out"), _int(body.get("b"), 1e12)
    if not isinstance(out, list) or not out or batch <= me["batch"]:
        return
    me["batch"] = batch
    for m in out[:MAX_OUT]:
        if not isinstance(m, dict) or not _table(m.get("k")) or not isinstance(m.get("e"), str) or len(m["e"]) > 24 or not _small(m.get("d"), MAX_MESSAGE):
            continue
        if m["k"] == "popcorn" and not lob["popcorn"]:
            continue
        for to in (m.get("to") if isinstance(m.get("to"), list) else [])[:MAX_PEOPLE]:
            p = lob["people"].get(str(to))
            if p and p is not me:
                p["box_n"] += 1
                p["box"].append({"n": p["box_n"], "id": user_id, "k": m["k"], "e": m["e"], "d": m.get("d")})
                del p["box"][:-MAX_INBOX]


def _get(code):
    lob = _lobbies.get(str(code or "").upper())
    if not lob:
        raise LobbyError(404, "That lobby has closed. Open a new one from the Lobby page.")
    return lob


def route(method, path, read_json, user_id, user_name, is_admin, is_kids):
    """Answers /api/lobby/... Returns (status, answer)."""
    parts = [p for p in path.split("/") if p][2:]  # after "api", "lobby"
    if is_kids:
        # The Lobby is for grown-ups only, never Kids profiles (Ben, 2026-11-15)
        if method == "GET" and parts == ["list"]:
            return 200, {"lobbies": []}
        raise LobbyError(403, "The Lobby isn't for Kids profiles.")
    if method == "GET" and parts == ["list"]:
        with _lock:
            _tidy()
            return 200, {"lobbies": [_summary(l, user_id) for l in _lobbies.values() if l["people"] or l["host"] == user_id]}
    if method == "POST" and parts == ["open"]:
        with _lock:
            _tidy()
            # One lobby per host: opening again goes back to the one you have
            lob = next((l for l in _lobbies.values() if l["host"] == user_id), None)
            if lob is None:
                if len(_lobbies) >= MAX_LOBBIES:
                    raise LobbyError(429, "There are already 6 lobbies open. Join one of those instead.")
                code = "".join(random.choice(LETTERS) for _ in range(4))
                while code in _lobbies:
                    code = "".join(random.choice(LETTERS) for _ in range(4))
                lob = _lobbies[code] = {
                    "code": code, "host": user_id, "host_name": user_name or "Someone", "made": time.time(),
                    "room": "boardwalk", "room_n": 0, "people": {}, "chat": [], "chat_n": 0, "empty_since": None,
                    "screens": {k: _new_screen() for k in SCREEN_KEYS}, "locked": [], "popcorn": True, "pause_lock": False,
                }
            if not lob["people"]:  # opening it again never moves the people already inside
                lob["room"] = "boardwalk"
            return 200, _summary(lob, user_id)
    if parts == ["look"] and method in ("GET", "POST"):
        return look_of(method, read_json, user_id)
    if parts == ["saves"] and method in ("GET", "POST"):
        return saves(method, read_json, user_id)
    if len(parts) != 2 or method != "POST":
        raise LobbyError(404, "Not found")
    code, what = parts
    body = _dict(read_json())
    with _lock:
        _tidy()
        lob = _get(code)
        me = lob["people"].get(user_id)
        if what == "leave":
            if me and me["cid"] == body.get("cid"):  # (an old window closing doesn't throw you out of the new one)
                _leave(lob, user_id)
            return 200, {"ok": True}
        if what == "sync":
            return 200, _sync(lob, me, body, user_id, user_name)
        if me is None:
            raise LobbyError(403, "Come into the lobby first.")
        if what == "say":
            text = _text(body.get("text"), 160)
            if text:
                _say(lob, me, text, user_id)
            return 200, {"ok": True}
        if what == "screen":
            return 200, _screen_action(lob, body, user_id, me)
        if what == "settings":
            if lob["host"] != user_id:
                raise LobbyError(403, "Only the host can change the lobby.")
            if body.get("room") in PLACES:
                lob["room"] = body["room"]
                lob["room_n"] += 1
                _say(lob, None, f"{me['name']} brought everyone to {PLACES[body['room']]}")
            if "popcorn" in body:
                lob["popcorn"] = bool(body["popcorn"])
            if "pause_lock" in body:
                lob["pause_lock"] = bool(body["pause_lock"])
            if body.get("lock") in SCREEN_KEYS:
                k = body["lock"]
                if k in lob["locked"]:
                    lob["locked"].remove(k)
                else:
                    lob["locked"].append(k)
            return 200, {"room": lob["room"], "popcorn": lob["popcorn"], "pause_lock": lob["pause_lock"], "locked": lob["locked"], "room_n": lob["room_n"]}
    raise LobbyError(404, "Not found")


def _sync(lob, me, body, user_id, user_name):
    """One round with one browser: what they say about themselves goes in, everything about the others comes out.
    Call with _lock held."""
    if not isinstance(body.get("s"), dict) or not body.get("cid"):
        raise LobbyError(409, "The Lobby is completely new. Reload the page to come in.")  # a page from before 2026-12-22
    cid = str(body["cid"])[:40]
    if body.get("hello"):
        _newest[user_id] = cid
        for other in _lobbies.values():
            if other is not lob and user_id in other["people"]:
                _leave(other, user_id)
    elif _newest.get(user_id, cid) != cid:
        raise LobbyError(409, "You opened the Lobby in another window, so this one has stopped.")
    if me is None:
        if len(lob["people"]) >= MAX_PEOPLE:
            raise LobbyError(409, "This lobby is full (8 people).")
        me = lob["people"][user_id] = {"name": user_name or "Someone", "came": time.time(), "cid": cid, "place": "", "scr": "", "sit": 0, "s": {"p": ""}, "box": [], "box_n": 0, "batch": 0}
        _say(lob, None, f"{me['name']} came in")
    elif me["cid"] != cid:  # a new window starts fresh
        me.update(cid=cid, box=[], batch=0)
    s = _clean_state(body["s"])
    key = str(body.get("scr") or "")
    me.update(s=s, place=s["p"], seen=time.time(), sit=1 if body.get("sit") else 0, scr=key if s["p"] and (key in SCREEN_KEYS or re.fullmatch(r"cabin:[\w-]{1,64}", key)) else "")
    got = _int(body.get("got"), 1e12)
    me["box"] = [m for m in me["box"] if m["n"] > got]
    _hand_out(lob, me, user_id, body)
    _screens_tick(lob)
    since, known, looks = _int(body.get("chat_since"), 1e9), _dict(body.get("looks")), {}
    for uid in lob["people"]:
        if uid != user_id:
            n, look = _look_for(uid)
            if look and known.get(uid) != n:
                looks[uid] = {"n": n, "look": look}
    return {
        "v": 2,  # so the page knows Tower has the new Lobby
        "now": time.time(),
        "room": lob["room"],
        "room_n": lob["room_n"],  # goes up every time the host brings everyone somewhere, also to the same place again
        "host": lob["host"] == user_id,
        "host_name": lob["host_name"],
        "people": [{"id": uid, "name": p["name"], "s": p["s"]} for uid, p in lob["people"].items() if uid != user_id],
        "looks": looks,
        "g": me["box"],  # stays here until the browser says it has it
        "screens": {k: _public_screen(lob, k) for k in lob["screens"]},
        "popcorn": lob["popcorn"],
        "pause_lock": lob["pause_lock"],
        "chat": [c for c in lob["chat"] if c["n"] > since],
        "chat_n": lob["chat_n"],
    }


def _screen_action(lob, body, user_id, me):
    """The Cinema's screens, the Lounge's, the dock-in and the TVs in people's cabins. Call with _lock held.
    Anyone can put something on a free screen. A busy screen can be changed by the host, the person who started it,
    or someone watching it. A cabin's TV belongs to whoever lives there and is for the people in that room. Pausing works for anyone watching (unless the host turned that off)."""
    key = str(body.get("screen") or "")
    owner = key[6:] if key.startswith("cabin:") else ""
    if key not in SCREEN_KEYS and owner not in lob["people"]:
        raise LobbyError(400, "Which screen?")
    host = lob["host"] == user_id
    watching = me.get("scr") == key
    if owner and not (owner == user_id or watching):
        raise LobbyError(403, "That TV is in someone's cabin. Visit them first.")
    if len(json.dumps(body)) > 4000:
        raise LobbyError(400, "That's too much for one screen.")
    sc = lob["screens"].setdefault(key, _new_screen())
    mine = user_id in (sc["by_id"], owner)
    name = _screen_name(lob, key)
    action = body.get("action")
    if action == "set":
        if key in lob["locked"] and not host:
            raise LobbyError(403, f"{lob['host_name']} locked {name}.")
        if sc["item"] and not (host or mine or watching):
            who = _screen_watchers(lob, key)
            raise LobbyError(409, f"{', '.join(who) if who else sc['by'] or 'Someone'} {'are' if len(who) > 1 else 'is'} watching {sc['title']} on {name}. Ask in chat, or walk in and change it.")
        pre = []
        for t in (body.get("pre") or [])[:2]:
            if isinstance(t, dict) and t.get("item"):
                pre.append({"item": re.sub(r"[^0-9A-Za-z-]", "", str(t["item"]))[:64], "len": round(_num(t.get("len"), 5, 600, 120), 2)})
        wait = body.get("wait") if body.get("wait") in ("two", "time") else ""
        sc.update(
            item=re.sub(r"[^0-9A-Za-z-]", "", str(body.get("item") or ""))[:64],
            title=_text(body.get("title"), 120), kids_ok=bool(body.get("kids_ok")), year=_text(body.get("year"), 8),
            runtime=int(_num(body.get("runtime"), 0, 60 * 12)), pre=pre, wait=wait,
            start_at=_num(body.get("start_at"), 0, 4e9) if wait == "time" else 0.0,
            playing=not wait, pos=0.0, at=time.time(), by=me["name"], by_id=user_id,
        )
        sc["n"] += 1
        _say(lob, None, f"{me['name']} put {sc['title'] or 'something'} on {name}")
    elif action in ("play", "pause", "seek"):
        if not sc["item"]:
            raise LobbyError(400, f"Nothing is on {name} yet.")
        if not (host or ((watching or mine) and not (lob["pause_lock"] and action != "seek"))):
            raise LobbyError(403, f"Only {lob['host_name']} can pause right now." if lob["pause_lock"] else f"Go to {name} to control it.")
        pos = _num(body.get("pos"), 0, 60 * 60 * 12, _tv_now(sc)) if "pos" in body else _tv_now(sc)
        sc["pos"], sc["at"] = pos, time.time()
        if action != "seek":
            sc["playing"] = action == "play"
            sc["wait"] = ""
            _say(lob, None, f"{me['name']} {'pressed play' if sc['playing'] else 'paused'} on {name}")
        sc["n"] += 1
        sc["by"] = me["name"]
    elif action == "skip":
        if not (host or mine):
            raise LobbyError(403, f"Only {lob['host_name']} can skip the trailers.")
        pre_len = sum(t["len"] for t in sc["pre"])
        now = _tv_now(sc)
        sc["pos"], sc["at"], sc["pre"] = max(0.0, now - pre_len), time.time(), []
        sc["n"] += 1
    elif action == "stop":
        if not (host or mine):
            raise LobbyError(403, f"Only {lob['host_name']} or {sc['by'] or 'whoever started it'} can stop {name}.")
        lob["screens"][key] = dict(_new_screen(), n=sc["n"] + 1)
        _say(lob, None, f"{me['name']} stopped {name}")
    else:
        raise LobbyError(400, "Unknown screen button.")
    return _public_screen(lob, key)
