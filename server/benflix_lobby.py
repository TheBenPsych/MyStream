"""
Benflix Lobby: a 3D room in web Benflix where the family walks around together, watches one movie on the
big TV in step, plays pool and chats (designed 2026-11-13, thread "Design a 3D watch-together lobby").

This file is Tower's "room helper". It keeps things in memory (only what belongs to a person is saved to disk: arcade
wallet, bowling, skating and warehouse results, and their look, each in its own small file, see below):
- Who is in each lobby and where they are standing (every browser sends its spot about 8 times a second
  and gets everyone else's back in the same answer).
- The chat (the last 60 lines).
- What the big TV is playing and where it is in the movie, so every browser can stay in step.
- The pool table: each shot (where the balls were and how hard the white ball was hit), so every browser
  plays the same shot.

Rules: up to 8 people a lobby. Kids profiles can't use the Lobby at all (Ben, 2026-11-15). A lobby closes 15 minutes after the
last person leaves. Only uses the Python standard library.
"""

import json
import math
import os
import random
import re
import threading
import time

MAX_PEOPLE = 8
MAX_LOBBIES = 6
GONE_AFTER = 12  # seconds without hearing from a browser = that person left
CLOSE_AFTER = 15 * 60  # an empty lobby closes after this long
CHAT_KEEP = 60
PLACES = ("boardwalk", "cinema", "lounge", "arcade", "bowl", "skate", "warehouse")  # (the Tidepool Arcade joined 2026-12-06, Bayside Bowl and Low Tide Skate Park 2026-12-16, the Big Crate Warehouse 2026-12-18) where each person is walking right now (batch 2, 2026-12-04: everyone walks in on their own)
SCREEN_KEYS = ("1", "2", "3", "dock")  # the Cinema's 3 screens and the dock-in screen at the marina
SCREEN_NAMES = {"1": "Screen 1", "2": "Screen 2", "3": "Screen 3", "dock": "the dock-in screen"}
POP_KEEP = 40
ROOMS = PLACES  # where the host last brought everyone (the old Living room, Home theater and Rooftop were removed 2026-12-04)
STYLES = ("pebble", "facet", "glow")
LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ"
# What Kids can say (the web page shows these as buttons; Tower only lets these through)
KIDS_PHRASES = (
    "Pause please",
    "So funny",
    "Can we play pool?",
    "I need a snack break",
    "Wow",
    "This is my favourite part",
    "Can we watch the next one?",
    "Good night",
)

_lock = threading.Lock()
_lobbies = {}  # code -> lobby (a dict)

# ---------- The arcade wallet (Lobby arcade batch 1, 2026-12-06) ----------
# Ben: "have coin or ticket totals tied to the Jellyfin account to keep when they come back". Each Jellyfin account's
# tickets, tokens, prizes and best scores in the Tidepool Arcade, saved in one small file. The games helper sets
# ARCADE_FILE to its saves folder; by itself it stays in memory.
ARCADE_FILE = None
START_TOKENS = 30
_wallets = None
_wallet_lock = threading.Lock()


def _wallets_load():
    global _wallets
    if _wallets is None:
        _wallets = {}
        if ARCADE_FILE:
            try:
                with open(ARCADE_FILE, encoding="utf-8") as f:
                    d = json.load(f)
                if isinstance(d, dict):
                    _wallets = d
            except (OSError, ValueError):
                pass
    return _wallets


def _clean_wallet(body):
    best = body.get("best") if isinstance(body.get("best"), dict) else {}
    prizes = body.get("prizes") if isinstance(body.get("prizes"), list) else []
    return {
        "tickets": int(_num(body.get("tickets"), 0, 10_000_000)),
        "tokens": int(_num(body.get("tokens"), 0, 1_000_000)),
        "prizes": [_text(p, 40) for p in prizes if isinstance(p, str) and p.strip()][-300:],
        "best": {_text(k, 30): int(_num(v, 0, 1e9)) for k, v in list(best.items())[:60] if isinstance(k, str) and k.strip()},
        "fountain": _text(body.get("fountain"), 12),
        "at": int(time.time()),
    }


def wallet(method, read_json, user_id):
    """GET: this person's arcade wallet (a new one starts with 30 tokens). POST: save it."""
    if not user_id:
        raise LobbyError(401, "Sign in again to keep your tickets.")
    with _wallet_lock:
        ws = _wallets_load()
        if method == "GET":
            w = ws.get(user_id) or {"tickets": 0, "tokens": START_TOKENS, "prizes": [], "best": {}, "fountain": ""}
            return 200, {"wallet": w}
        body = read_json() or {}
        if not isinstance(body, dict):
            raise LobbyError(400, "That isn't a wallet.")
        ws[user_id] = _clean_wallet(body)
        if ARCADE_FILE:
            try:
                os.makedirs(os.path.dirname(ARCADE_FILE), exist_ok=True)
                tmp = ARCADE_FILE + ".tmp"
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(ws, f)
                os.replace(tmp, ARCADE_FILE)
            except OSError:
                raise LobbyError(500, "Tower couldn't save your tickets just now.")
        return 200, {"ok": True}


# ---------- Bayside Bowl stats (opened 2026-12-16) ----------
# Each Jellyfin account's best game, games played, strikes, spares, turkeys, last 10 scores, rented shoes and house ball,
# saved in one small file like the arcade wallet. The games helper sets BOWL_FILE; by itself it stays in memory.
BOWL_FILE = None
_bowlers = None


def _bowl_load():
    global _bowlers
    if _bowlers is None:
        _bowlers = {}
        if BOWL_FILE:
            try:
                with open(BOWL_FILE, encoding="utf-8") as f:
                    d = json.load(f)
                if isinstance(d, dict):
                    _bowlers = d
            except (OSError, ValueError):
                pass
    return _bowlers


def _clean_bowl(body):
    hist = body.get("hist") if isinstance(body.get("hist"), list) else []
    return {
        "best": int(_num(body.get("best"), 0, 300)),
        "games": int(_num(body.get("games"), 0, 1_000_000)),
        "strikes": int(_num(body.get("strikes"), 0, 100_000_000)),
        "spares": int(_num(body.get("spares"), 0, 100_000_000)),
        "turkeys": int(_num(body.get("turkeys"), 0, 100_000_000)),
        "hist": [int(_num(v, 0, 300)) for v in hist[-10:]],
        "shoes": int(_num(body.get("shoes"), -1, 20, -1)),
        "lb": int(_num(body.get("lb"), 6, 16, 12)),
        "ball": int(_num(body.get("ball"), 0, 20)),
        "at": int(time.time()),
    }


def bowl_stats(method, read_json, user_id):
    """GET: this person's Bayside Bowl stats (new bowlers start at nothing). POST: save them."""
    if not user_id:
        raise LobbyError(401, "Sign in again to keep your bowling.")
    with _wallet_lock:
        bs = _bowl_load()
        if method == "GET":
            return 200, {"stats": bs.get(user_id) or {"best": 0, "games": 0, "strikes": 0, "spares": 0, "turkeys": 0, "hist": [], "shoes": -1, "lb": 12, "ball": 0}}
        body = read_json() or {}
        if not isinstance(body, dict):
            raise LobbyError(400, "Those aren't bowling stats.")
        bs[user_id] = _clean_bowl(body)
        if BOWL_FILE:
            try:
                os.makedirs(os.path.dirname(BOWL_FILE), exist_ok=True)
                tmp = BOWL_FILE + ".tmp"
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(bs, f)
                os.replace(tmp, BOWL_FILE)
            except OSError:
                raise LobbyError(500, "Tower couldn't save your bowling just now.")
        return 200, {"ok": True}


# ---------- Low Tide Skate Park (opened 2026-12-16) ----------
# Each Jellyfin account's best combo, which of the 7 park challenges are done and the speed they like, in one small file
# like the bowling stats. The games helper sets SKATE_FILE; by itself it stays in memory.
SKATE_FILE = None
_skaters = None
SKATE_CHALLENGES = ("skate", "coping", "rail", "stairs", "swell", "spin", "combo")


def _skate_load():
    global _skaters
    if _skaters is None:
        _skaters = {}
        if SKATE_FILE:
            try:
                with open(SKATE_FILE, encoding="utf-8") as f:
                    d = json.load(f)
                if isinstance(d, dict):
                    _skaters = d
            except (OSError, ValueError):
                pass
    return _skaters


def _clean_skate(body):
    chal = body.get("chal") if isinstance(body.get("chal"), list) else []
    return {
        "best": int(_num(body.get("best"), 0, 100_000_000)),
        "chal": [c for c in SKATE_CHALLENGES if c in chal],
        "speed": body.get("speed") if body.get("speed") in ("chill", "fast", "turbo") else "fast",
        "at": int(time.time()),
    }


def skate_stats(method, read_json, user_id):
    """GET: this person's skate park best combo, challenges and speed (new skaters start at nothing). POST: save them."""
    if not user_id:
        raise LobbyError(401, "Sign in again to keep your skating.")
    with _wallet_lock:
        ss = _skate_load()
        if method == "GET":
            return 200, {"stats": ss.get(user_id) or {"best": 0, "chal": [], "speed": "fast"}}
        body = read_json() or {}
        if not isinstance(body, dict):
            raise LobbyError(400, "Those aren't skating scores.")
        ss[user_id] = _clean_skate(body)
        if SKATE_FILE:
            try:
                os.makedirs(os.path.dirname(SKATE_FILE), exist_ok=True)
                tmp = SKATE_FILE + ".tmp"
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(ss, f)
                os.replace(tmp, SKATE_FILE)
            except OSError:
                raise LobbyError(500, "Tower couldn't save your skating just now.")
        return 200, {"ok": True}


# ---------- Big Crate Warehouse (opened 2026-12-18) ----------
# Each Jellyfin account's games played, wins in hide and seek, prop hunt and the kart race, and best kart lap (in
# thousandths of a second, 0 = none yet), in one small file like the skating. The games helper sets WAREHOUSE_FILE.
WAREHOUSE_FILE = None
_shoppers = None
WAREHOUSE_NEW = {"games": 0, "hs": 0, "ph": 0, "race": 0, "lap": 0}


def _warehouse_load():
    global _shoppers
    if _shoppers is None:
        _shoppers = {}
        if WAREHOUSE_FILE:
            try:
                with open(WAREHOUSE_FILE, encoding="utf-8") as f:
                    d = json.load(f)
                if isinstance(d, dict):
                    _shoppers = d
            except (OSError, ValueError):
                pass
    return _shoppers


def _clean_warehouse(body):
    return {
        "games": int(_num(body.get("games"), 0, 10_000_000)),
        "hs": int(_num(body.get("hs"), 0, 10_000_000)),
        "ph": int(_num(body.get("ph"), 0, 10_000_000)),
        "race": int(_num(body.get("race"), 0, 10_000_000)),
        "lap": int(_num(body.get("lap"), 0, 3_600_000)),
        "at": int(time.time()),
    }


def warehouse_stats(method, read_json, user_id):
    """GET: this person's warehouse games, wins and best kart lap (new players start at nothing). POST: save them."""
    if not user_id:
        raise LobbyError(401, "Sign in again to keep your warehouse wins.")
    with _wallet_lock:
        ss = _warehouse_load()
        if method == "GET":
            return 200, {"stats": ss.get(user_id) or dict(WAREHOUSE_NEW)}
        body = read_json() or {}
        if not isinstance(body, dict):
            raise LobbyError(400, "Those aren't warehouse results.")
        ss[user_id] = _clean_warehouse(body)
        if WAREHOUSE_FILE:
            try:
                os.makedirs(os.path.dirname(WAREHOUSE_FILE), exist_ok=True)
                tmp = WAREHOUSE_FILE + ".tmp"
                with open(tmp, "w", encoding="utf-8") as f:
                    json.dump(ss, f)
                os.replace(tmp, WAREHOUSE_FILE)
            except OSError:
                raise LobbyError(500, "Tower couldn't save your warehouse wins just now.")
        return 200, {"ok": True}


# ---------- Your look (2026-12-21, the new Boardwalk) ----------
# Each Jellyfin account's Lobby character (face, hair, clothes, colours) and up to 24 looks they saved in the Fitting
# room, in one small file like the wallets. Everyone in a lobby gets each other's look. The games helper sets LOOK_FILE.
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
    with _wallet_lock:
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


def _colour(v):
    v = str(v or "")
    return v if re.fullmatch(r"#[0-9A-Fa-f]{6}", v) else "#FFB547"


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
        for uid in [u for u, p in lob["people"].items() if now - p["seen"] > GONE_AFTER]:
            name = lob["people"].pop(uid)["name"]
            _say(lob, None, f"{name} left the lobby")
            if lob["host"] == uid and lob["people"]:
                _pass_host(lob)
        if lob["people"]:
            lob["empty_since"] = None
        elif lob["empty_since"] is None:
            lob["empty_since"] = now
        elif now - lob["empty_since"] > CLOSE_AFTER:
            del _lobbies[code]


def _say(lob, person, text, uid=None):
    lob["chat_n"] += 1
    lob["chat"].append({
        "n": lob["chat_n"],
        "name": person["name"] if person else "",
        "color": person["color"] if person else "",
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


def _screen_watchers(lob, key):
    return [p["name"] for p in lob["people"].values() if p.get("place") == ("boardwalk" if key == "dock" else "cinema") and p.get("scr") == key]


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
            seated = [p for p in lob["people"].values() if p.get("place") == ("boardwalk" if key == "dock" else "cinema") and p.get("scr") == key and p.get("sit", -1) >= 0]
            go = len(seated) >= 2
        elif sc["wait"] == "time":
            go = now >= sc["start_at"]
        if go:
            sc.update(wait="", playing=True, pos=0.0, at=now)
            sc["n"] += 1
            _say(lob, None, f"{sc['title']} is starting on {SCREEN_NAMES[key]}")


def _summary(lob, user_id):
    return {
        "code": lob["code"],
        "room": lob["room"],
        "host_name": lob["host_name"],
        "mine": lob["host"] == user_id,
        "title": ", ".join(sc["title"] for sc in lob["screens"].values() if sc["item"]),
        "kids_ok": all(sc["kids_ok"] for sc in lob["screens"].values() if sc["item"]),
        "people": [p["name"] for p in lob["people"].values()],
    }


# ---------- games in the Glowfin Cinema: Hide and seek, and Tag (the host starts them and picks the settings) ----------
GAME_SETTINGS = {
    # name: (smallest, biggest, usual)
    "hide": {"count": (10, 120, 45), "minutes": (1, 15, 5), "squeak": (0, 180, 75), "join": (0, 1, 0)},
    "tag": {"minutes": (1, 15, 3), "noback": (0, 10, 3), "infection": (0, 1, 0)},
}
TAG_READY = 5  # seconds everyone gets to scatter before a Tag round starts
TAG_REACH = 3.0  # metres: Tower's own check that the two really were next to each other (a little forgiving for lag)


def _new_game():
    return {"n": 0, "mode": "", "state": "idle", "set": {}, "it": [], "found": [], "safe": {}, "score": {}, "t_end": 0.0, "acc": 0.0, "result": "", "order": []}


def _names(lob, uids):
    names = [lob["people"][u]["name"] for u in uids if u in lob["people"]]
    return names[0] if len(names) == 1 else ", ".join(names[:-1]) + " and " + names[-1] if names else "Nobody"


def _game_over(lob, text):
    g = lob["game"]
    g["state"], g["result"], g["t_end"] = "over", text, time.time() + 20
    _say(lob, None, text)


def _in_cinema(lob):
    """Games are played by whoever is walking around the Glowfin Cinema (everyone goes where they like since 2026-12-04)."""
    return {u: p for u, p in lob["people"].items() if p.get("place") == "cinema"}


def _game_start(lob, body):
    mode = body.get("mode")
    if mode not in GAME_SETTINGS:
        raise LobbyError(400, "Pick Hide and seek or Tag.")
    players = _in_cinema(lob)
    if len(players) < 2:
        raise LobbyError(400, "You need at least two people in the Glowfin Cinema to play.")
    asked = body.get("set") if isinstance(body.get("set"), dict) else {}
    rules = {k: int(_num(asked.get(k), lo, hi, usual)) for k, (lo, hi, usual) in GAME_SETTINGS[mode].items()}
    first = body.get("it") if body.get("it") in players else random.choice(list(players))
    g = lob["game"]
    now = time.time()
    g.update(n=g["n"] + 1, mode=mode, state="count", set=rules, it=[first], found=[], safe={}, result="", order=[],
             score={u: 0.0 for u in players}, acc=now, t_end=now + (rules["count"] if mode == "hide" else TAG_READY))
    who = lob["people"][first]["name"]
    if mode == "hide":
        _say(lob, None, f"Hide and seek! {who} is counting to {rules['count']}. Everyone else, hide!")
    else:
        _say(lob, None, f"Tag! {who} is It. Run!")


def _game_tick(lob):
    """Moves the round along: counting -> playing -> over. Call with _lock held (every sync does)."""
    g = lob["game"]
    now = time.time()
    if g["state"] == "over":
        if now > g["t_end"]:
            g["state"], g["mode"] = "idle", ""
        return
    if g["state"] not in ("count", "play"):
        return
    here = _in_cinema(lob)
    if len(here) < 2:
        return _game_over(lob, "The game stopped because there aren't two players in the Cinema any more.")
    g["it"] = [u for u in g["it"] if u in here]
    g["found"] = [u for u in g["found"] if u in here]
    if not g["it"]:
        if g["mode"] == "hide":
            return _game_over(lob, "The seeker left, so the hiders win.")
        g["it"] = [random.choice(list(here))]
        _say(lob, None, f"{here[g['it'][0]]['name']} is It now.")
    hiders = [u for u in here if u not in g["it"] and u not in g["found"]]
    if g["state"] == "count":
        if now >= g["t_end"]:
            g["state"], g["acc"], g["t_end"] = "play", now, now + g["set"]["minutes"] * 60
            _say(lob, None, "Ready or not, here they come!" if g["mode"] == "hide" else "Go!")
        return
    # playing
    if g["mode"] == "tag" and not g["set"]["infection"]:
        for u in g["it"]:
            g["score"][u] = g["score"].get(u, 0.0) + (now - g["acc"])
    g["acc"] = now
    if g["mode"] == "hide":
        if not hiders:
            return _game_over(lob, f"Everyone was found. {_names(lob, g['it'][:1])} wins!" if not g["set"]["join"] else "Everyone was found. The seekers win!")
        if now >= g["t_end"]:
            return _game_over(lob, f"Time's up! {_names(lob, hiders)} stayed hidden and {'wins' if len(hiders) == 1 else 'win'}.")
    elif g["set"]["infection"]:
        if not hiders:
            last = g["order"][-1] if g["order"] and g["order"][-1] in here else None
            return _game_over(lob, f"Everyone got tagged. {here[last]['name']} lasted the longest and wins!" if last else "Everyone got tagged.")
        if now >= g["t_end"]:
            return _game_over(lob, f"Time's up! {_names(lob, hiders)} never got tagged and {'wins' if len(hiders) == 1 else 'win'}.")
    elif now >= g["t_end"]:
        best = min(here, key=lambda u: g["score"].get(u, 0.0))
        return _game_over(lob, f"Time's up! {here[best]['name']} wins with only {int(g['score'].get(best, 0))} seconds as It.")


def _game_tag(lob, user_id, target):
    g = lob["game"]
    here = lob["people"]
    now = time.time()
    if g["state"] != "play" or user_id not in g["it"] or target not in here or target in g["it"] or target in g["found"]:
        return False
    if g["safe"].get(target, 0) > now:
        return False
    a, b = here[user_id], here[target]
    if "x" not in b or math.hypot(a["x"] - b["x"], a["z"] - b["z"]) > TAG_REACH or abs(a.get("h", 0) - b.get("h", 0)) > 2.5:
        return False
    g["order"].append(target)
    if g["mode"] == "hide":
        g["found"].append(target)
        if g["set"]["join"]:
            g["it"].append(target)
        _say(lob, None, f"{a['name']} found {b['name']}!" + (f" {b['name']} is a seeker now." if g["set"]["join"] else ""))
    elif g["set"]["infection"]:
        g["it"].append(target)
        _say(lob, None, f"{a['name']} tagged {b['name']}. {b['name']} is It too!")
    else:
        g["it"] = [target]
        g["safe"] = {user_id: now + g["set"]["noback"]}
        _say(lob, None, f"{a['name']} tagged {b['name']}. {b['name']} is It!")
    _game_tick(lob)
    return True


def _public_game(lob):
    g = lob["game"]
    now = time.time()
    return {
        "n": g["n"], "mode": g["mode"], "state": g["state"], "set": g["set"], "it": g["it"], "found": g["found"],
        "safe": [u for u, t in g["safe"].items() if t > now], "left": round(max(0.0, g["t_end"] - now), 1),
        "score": {u: int(v) for u, v in g["score"].items()}, "result": g["result"],
    }


def _get(code):
    lob = _lobbies.get(str(code or "").upper())
    if not lob:
        raise LobbyError(404, "That lobby has closed. Open a new one from the Lobby page.")
    return lob


def _may_control(lob, user_id):
    return lob["host"] == user_id or lob["anyone_remote"]


def route(method, path, read_json, user_id, user_name, is_admin, is_kids):
    """Answers /api/lobby/... Returns (status, answer)."""
    parts = [p for p in path.split("/") if p][2:]  # after "api", "lobby"
    if is_kids:
        # The Lobby is for grown-ups only, never Kids profiles (Ben, 2026-11-15)
        if method == "GET" and parts == ["list"]:
            return 200, {"lobbies": [], "kids_phrases": []}
        raise LobbyError(403, "The Lobby isn't for Kids profiles.")
    with _lock:
        _tidy()
        if method == "GET" and parts == ["list"]:
            lobs = [_summary(l, user_id) for l in _lobbies.values() if l["people"] or l["host"] == user_id]
            if is_kids:
                lobs = [l for l in lobs if l["kids_ok"]]
            return 200, {"lobbies": lobs, "kids_phrases": list(KIDS_PHRASES) if is_kids else []}
    if method == "POST" and parts == ["open"]:
        if is_kids:
            raise LobbyError(403, "Ask a grown-up to open the lobby, then you can join.")
        body = read_json() or {}
        with _lock:
            _tidy()
            # One lobby per host: opening again just changes what's on and which room
            lob = next((l for l in _lobbies.values() if l["host"] == user_id), None)
            if lob is None:
                if len(_lobbies) >= MAX_LOBBIES:
                    raise LobbyError(429, "There are already 6 lobbies open. Join one of those instead.")
                code = "".join(random.choice(LETTERS) for _ in range(4))
                while code in _lobbies:
                    code = "".join(random.choice(LETTERS) for _ in range(4))
                lob = {
                    "code": code, "host": user_id, "host_name": user_name or "Someone", "made": time.time(),
                    "room": "boardwalk", "room_n": 0, "anyone_remote": False, "people": {}, "chat": [], "chat_n": 0, "empty_since": None,
                    "pool": {"n": 0, "shot": None},
                    "game": _new_game(),
                    "screens": {k: _new_screen() for k in SCREEN_KEYS},
                    "locked": [], "popcorn": True, "pause_lock": False,
                    "pop": [], "pop_n": 0,
                }
                _lobbies[code] = lob
            if body.get("room") in ROOMS and not lob["people"]:  # opening it again never moves the people already inside
                lob["room"] = body["room"]
            return 200, _summary(lob, user_id)
    if parts == ["look"] and method in ("GET", "POST"):
        return look_of(method, read_json, user_id)
    if parts == ["wallet"] and method in ("GET", "POST"):
        return wallet(method, read_json, user_id)
    if parts == ["bowl"] and method in ("GET", "POST"):
        return bowl_stats(method, read_json, user_id)
    if parts == ["skate"] and method in ("GET", "POST"):
        return skate_stats(method, read_json, user_id)
    if parts == ["warehouse"] and method in ("GET", "POST"):
        return warehouse_stats(method, read_json, user_id)
    if len(parts) != 2:
        raise LobbyError(404, "Not found")
    code, what = parts
    body = read_json() if method == "POST" else {}
    body = body if isinstance(body, dict) else {}
    with _lock:
        _tidy()
        lob = _get(code)
        me = lob["people"].get(user_id)
        if what == "leave" and method == "POST":
            if me:
                lob["people"].pop(user_id)
                _say(lob, None, f"{me['name']} left the lobby")
                if lob["host"] == user_id and lob["people"]:
                    _pass_host(lob)
            return 200, {"ok": True}
        if what == "sync" and method == "POST":
            if me is None:
                if is_kids and not all(sc["kids_ok"] for sc in lob["screens"].values() if sc["item"]):
                    raise LobbyError(403, "This lobby is showing something that isn't for Kids.")
                if len(lob["people"]) >= MAX_PEOPLE:
                    raise LobbyError(409, "This lobby is full (8 people).")
                me = lob["people"][user_id] = {"name": user_name or "Someone", "came": time.time(), "kids": bool(is_kids)}
                _say(lob, None, f"{me['name']} came in")
            spot = body.get("me") or {}
            me.update({
                "x": round(_num(spot.get("x"), -1000, 1000), 3),  # the Boardwalk is much bigger than a room
                "z": round(_num(spot.get("z"), -1000, 1000), 3),
                "yaw": round(_num(spot.get("yaw"), -100, 100), 3),
                "sit": int(_num(spot.get("sit"), -1, 99, -1)),
                "h": round(_num(spot.get("h"), -10, 80), 2),  # how high up they stand (the cinema has an upstairs, the Boardwalk a beach below it and tall rides)
                "cr": 1 if spot.get("cr") else 0,  # crouching
                "style": spot.get("style") if spot.get("style") in STYLES else "pebble",
                "color": _colour(spot.get("color")),
                "act": _text(spot.get("act"), 12),
                "ride": spot.get("ride") if re.fullmatch(r"[a-z]{1,12}:[0-9]{1,2}", str(spot.get("ride") or "")) else "",  # which Boardwalk ride and seat
                "hold": spot.get("hold") if re.fullmatch(r"[a-z]{1,8}(:[0-9])?", str(spot.get("hold") or "")) else "",  # ice cream, candy floss or a prize in their hand
                "place": spot.get("place") if spot.get("place") in PLACES else lob["room"],
                "scr": spot.get("scr") if spot.get("scr") in SCREEN_KEYS else "",
                "seen": time.time(),
            })
            _screens_tick(lob)
            _game_tick(lob)
            since = int(_num(body.get("chat_since"), 0, 1e9))
            pool_since = int(_num(body.get("pool_since"), 0, 1e9))
            pop_since = int(_num(body.get("pop_since"), 0, 1e9))
            known = body.get("looks") if isinstance(body.get("looks"), dict) else {}
            looks = {}
            places = {k: [] for k in PLACES}
            for uid, p in lob["people"].items():
                if p.get("place") in places:
                    places[p["place"]].append(p["name"])
                if uid != user_id:
                    n, look = _look_for(uid)
                    if look and known.get(uid) != n:
                        looks[uid] = {"n": n, "look": look}
            return 200, {
                "now": time.time(),
                "room": lob["room"],
                "room_n": lob["room_n"],  # goes up every time the host brings everyone somewhere, also to the same place again
                "looks": looks,
                "host": lob["host"] == user_id,
                "host_name": lob["host_name"],
                "anyone_remote": lob["anyone_remote"],
                "may_control": _may_control(lob, user_id),
                "people": [
                    {"id": uid, "name": p["name"], "color": p["color"], "style": p["style"], "x": p["x"], "z": p["z"], "yaw": p["yaw"], "sit": p["sit"], "h": p.get("h", 0), "cr": p.get("cr", 0), "act": p["act"], "ride": p.get("ride", ""), "hold": p.get("hold", ""), "kids": p["kids"]}
                    for uid, p in lob["people"].items() if uid != user_id and "x" in p and p.get("place") == me["place"]
                ],
                "places": places,
                "screens": {k: _public_screen(lob, k) for k in SCREEN_KEYS},
                "popcorn": lob["popcorn"],
                "pause_lock": lob["pause_lock"],
                "pop": [q for q in lob["pop"] if q["n"] > pop_since and q["place"] == me["place"] and q["uid"] != user_id],
                "pop_n": lob["pop_n"],
                "chat": [c for c in lob["chat"] if c["n"] > since],
                "chat_n": lob["chat_n"],
                "game": _public_game(lob),
                "pool": lob["pool"] if lob["pool"]["n"] > pool_since else None,
                "kids_phrases": list(KIDS_PHRASES) if is_kids else [],
            }
        if me is None:
            raise LobbyError(403, "Come into the lobby first.")
        if what == "say" and method == "POST":
            text = _text(body.get("text"), 140)
            if is_kids and text not in KIDS_PHRASES:
                raise LobbyError(403, "Kids pick from the ready-made phrases.")
            if text:
                _say(lob, me, text, user_id)
            return 200, {"ok": True}
        if what == "screen" and method == "POST":
            return 200, _screen_action(lob, body, user_id, me, is_kids)
        if what == "popcorn" and method == "POST":
            # A handful of popcorn thrown: where from and which way. Everyone in the same place sees it fly.
            if not lob["popcorn"]:
                raise LobbyError(403, f"{lob['host_name']} turned popcorn throwing off.")
            f, d = body.get("from") or [], body.get("dir") or []
            if not (isinstance(f, list) and isinstance(d, list) and len(f) == 3 and len(d) == 3):
                raise LobbyError(400, "A throw needs where from and which way.")
            lob["pop_n"] += 1
            lob["pop"].append({"n": lob["pop_n"], "uid": user_id, "place": me.get("place", lob["room"]),
                               "from": [round(_num(v, -1000, 1000), 3) for v in f], "dir": [round(_num(v, -40, 40), 3) for v in d]})
            del lob["pop"][:-POP_KEEP]
            return 200, {"n": lob["pop_n"]}
        if what == "settings" and method == "POST":
            if lob["host"] != user_id:
                raise LobbyError(403, "Only the host can change the lobby.")
            if body.get("room") in ROOMS:
                lob["room"] = body["room"]
                lob["room_n"] += 1
                _say(lob, None, f"{me['name']} brought everyone to the {dict(cinema='Glowfin Cinema', lounge='Harbor Lounge', boardwalk='Boardwalk', arcade='Tidepool Arcade', bowl='Bayside Bowl', skate='Low Tide Skate Park', warehouse='Big Crate Warehouse')[body['room']]}")
            if "anyone_remote" in body:
                lob["anyone_remote"] = bool(body["anyone_remote"])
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
            return 200, {"room": lob["room"], "anyone_remote": lob["anyone_remote"], "popcorn": lob["popcorn"], "pause_lock": lob["pause_lock"], "locked": lob["locked"], "room_n": lob["room_n"]}
        if what == "game" and method == "POST":
            # Hide and seek and Tag in the Cinema. The host starts and stops; whoever is It reports a tag and Tower checks it.
            action = body.get("action")
            if action in ("start", "stop") and lob["host"] != user_id:
                raise LobbyError(403, f"Only {lob['host_name']} can start or stop a game.")
            if action == "start":
                _game_start(lob, body)
            elif action == "stop":
                if lob["game"]["state"] in ("count", "play"):
                    _game_over(lob, f"{me['name']} stopped the game.")
            elif action == "tag":
                _game_tag(lob, user_id, str(body.get("target") or ""))
            else:
                raise LobbyError(400, "Unknown game button.")
            return 200, _public_game(lob)
        if what == "pool" and method == "POST":
            # A shot: where every ball was, and the white ball's push. Every browser plays the same shot.
            balls = body.get("balls")
            if not isinstance(balls, list) or len(balls) != 16:
                raise LobbyError(400, "The pool table needs all 16 balls.")
            clean = [[round(_num(b[0], -2, 2), 4), round(_num(b[1], -1, 1), 4), 1 if b[2] else 0] if isinstance(b, list) and len(b) == 3 else [0, 0, 1] for b in balls]
            push = body.get("push") or [0, 0]
            lob["pool"] = {
                "n": lob["pool"]["n"] + 1,
                "by": me["name"],
                "uid": user_id,
                "balls": clean,
                "push": [round(_num(push[0], -8, 8), 4), round(_num(push[1], -8, 8), 4)] if isinstance(push, list) and len(push) == 2 else [0, 0],
            }
            return 200, {"n": lob["pool"]["n"]}
    raise LobbyError(404, "Not found")


def _screen_action(lob, body, user_id, me, is_kids):
    """The Cinema's screens and the dock-in screen (batch 2). Call with _lock held.
    Anyone can put something on a free screen. A busy screen can be changed by the host, the person who started it,
    or someone watching it. Pausing works for anyone watching (unless the host turned that off)."""
    key = str(body.get("screen") or "")
    if key not in SCREEN_KEYS:
        raise LobbyError(400, "Which screen?")
    sc = lob["screens"][key]
    host = lob["host"] == user_id
    watching = me.get("scr") == key
    mine = sc["by_id"] == user_id
    name = SCREEN_NAMES[key]
    action = body.get("action")
    if action == "set":
        if is_kids:
            raise LobbyError(403, "Kids can't change what's on.")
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
            raise LobbyError(403, f"Only {lob['host_name']} can pause right now." if lob["pause_lock"] else f"Sit down in {name} to control it.")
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
