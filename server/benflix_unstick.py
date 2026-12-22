"""Stuck apps (Batch list 1, D2; Ben 2026-12-04 "yes"). An app on Tower that is still "running" but has stopped
answering (Jellyfin frozen, Sonarr hung on a database lock, qBittorrent's web page dead) used to stay that way until
Ben noticed and pressed Restart. Now Tower notices by itself and restarts it, carefully:

  * Every 2 minutes it knocks on each running app's own web address (or its port, for apps that don't speak web).
  * Only apps that answered at least once since the helper started are watched, so an app that never answers
    (no web page at all) is never restarted by mistake.
  * Stuck = no answer 5 times in a row (10 minutes), and it has been up for at least 10 minutes.
  * It is restarted ONCE for that hang. If it is still stuck afterwards it is left alone and the card says so.
  * At most 3 restarts a day for any one app, and never this helper itself.

Card: GET /api/admin/card/unstick (benflix_keeper.add_card), with Turn off / Turn on.
"""

import calendar
import json
import os
import threading
import time
import urllib.parse

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

STATE_DIRS = ("/skips/unstick", "/saves/.benflix/unstick", "/tmp/benflix-unstick")
EVERY = 120
MISSES = 5
MIN_UP = 600
PER_DAY = 3
SKIP = ("benflix-games", "glowfin-stream")  # restarting the streaming app would end a game

_lock = threading.Lock()
_dir = None
_tools = None  # benflix_server_tools
_seen_ok = set()  # container ids that answered at least once
_misses = {}  # container id -> misses in a row
_restarted = {}  # container id -> True after the one restart for this hang (cleared when it answers again)
_state = {"off": False, "log": [], "stuck": {}}


def log(text):
    print(f"Stuck apps: {text}", flush=True)


def _pick_dir():
    for d in STATE_DIRS:
        try:
            os.makedirs(d, exist_ok=True)
            probe = os.path.join(d, ".probe")
            with open(probe, "w") as f:
                f.write("ok")
            os.remove(probe)
            return d
        except OSError:
            continue
    return None


def _save():
    if not _dir:
        return
    with _lock:
        data = json.dumps(_state)
    try:
        with open(os.path.join(_dir, "state.json.tmp"), "w") as f:
            f.write(data)
        os.replace(os.path.join(_dir, "state.json.tmp"), os.path.join(_dir, "state.json"))
    except OSError as e:
        log(f"couldn't save notes ({e})")


def _load():
    if not _dir:
        return
    try:
        with open(os.path.join(_dir, "state.json")) as f:
            saved = json.load(f)
        with _lock:
            _state.update({k: v for k, v in saved.items() if k in _state})
    except (OSError, ValueError) as _qe:
        _quiet.noted("unstick:_load", _qe)


def _today_count(name):
    day = time.time() - 86400
    with _lock:
        return sum(1 for x in _state["log"] if x.get("app") == name and x.get("at", 0) > day and x.get("did") == "restart")


def _note(name, nice, did, why):
    with _lock:
        _state["log"].append({"app": name, "nice": nice, "did": did, "why": why, "at": time.time()})
        del _state["log"][:-60]
    log(f"{nice}: {did} ({why})")
    _save()


def _up_seconds(cid):
    """How long the app has been running since its last start (a big number when Docker can't say)"""
    try:
        info = _tools._docker("GET", f"/containers/{urllib.parse.quote(cid)}/json", timeout=10) or {}
        started = ((info.get("State") or {}).get("StartedAt") or "")[:19]
        return time.time() - calendar.timegm(time.strptime(started, "%Y-%m-%dT%H:%M:%S"))
    except Exception:  # noqa: BLE001
        return MIN_UP


def check():
    if _tools is None:
        return
    with _lock:
        if _state["off"]:
            return
    try:
        containers = _tools._docker("GET", "/containers/json") or []
    except Exception as e:  # noqa: BLE001
        log(f"couldn't list the apps ({e})")
        return
    running = set()
    for c in containers:
        cid = c.get("Id") or ""
        name = ((c.get("Names") or ["/?"])[0]).lstrip("/")
        if c.get("State") != "running" or name.lower() in SKIP or not cid:
            continue
        running.add(cid)
        answers, _ = _tools._second_opinion(c)
        nice = _tools._nice_name(name)
        if answers:
            with _lock:
                was_stuck = _state["stuck"].pop(name, None)
            _seen_ok.add(cid)
            _misses.pop(cid, None)
            if _restarted.pop(cid, None) or was_stuck:
                _note(name, nice, "answering again", "it came back")
            continue
        if answers is None or cid not in _seen_ok:
            continue  # no address to knock on, or never answered: not watched
        _misses[cid] = _misses.get(cid, 0) + 1
        if _misses[cid] < MISSES or _up_seconds(cid) < MIN_UP:
            continue
        if _restarted.get(cid):
            with _lock:
                first = name not in _state["stuck"]
                _state["stuck"][name] = {"nice": nice, "at": time.time(), "why": "Still not answering after a restart"}
            if first:
                _note(name, nice, "left alone", "still not answering after one restart; it needs a look in Unraid")
            continue
        if _today_count(name) >= PER_DAY:
            with _lock:
                first = name not in _state["stuck"]
                _state["stuck"][name] = {"nice": nice, "at": time.time(), "why": f"Restarted {PER_DAY} times today already"}
            if first:
                _note(name, nice, "left alone", f"already restarted {PER_DAY} times today")
            continue
        try:
            _tools._docker("POST", f"/containers/{urllib.parse.quote(cid)}/restart?t=30", timeout=120)
            _restarted[cid] = True
            _misses[cid] = 0
            _note(name, nice, "restart", f"no answer for {MISSES * EVERY // 60} minutes")
        except Exception as e:  # noqa: BLE001
            _note(name, nice, "couldn't restart", str(e)[:120])
    # Forget containers that are gone (an update makes a new one with a new id)
    for cid in list(_misses):
        if cid not in running:
            _misses.pop(cid, None)


def _loop():
    time.sleep(300)
    while True:
        try:
            check()
        except Exception as e:  # noqa: BLE001
            log(f"check failed ({e})")
        time.sleep(EVERY)


def card():
    with _lock:
        off = _state["off"]
        entries = sorted(_state["log"], key=lambda x: -x.get("at", 0))
        stuck = dict(_state["stuck"])
    week = time.time() - 7 * 86400
    restarts = [x for x in entries if x.get("did") == "restart" and x.get("at", 0) > week]
    rows = []
    for name, x in stuck.items():
        rows.append({"light": "bad", "t": x.get("nice") or name, "s": f"{x.get('why')}. Restart it in Unraid's Docker tab, or check its log.", "acts": []})
    for x in entries[:10]:
        when = time.strftime("%b %d, %I:%M %p", time.localtime(x.get("at", 0)))
        light = "ok" if x.get("did") in ("restart", "answering again") else "warn"
        words = {"restart": "Restarted", "answering again": "Answering again", "left alone": "Left alone", "couldn't restart": "Couldn't restart"}.get(x.get("did"), x.get("did"))
        rows.append({"light": light, "t": f"{x.get('nice')}: {words}", "s": f"{when}. {str(x.get('why') or '').capitalize()}.", "acts": []})
    if off:
        level, head, why = "off", "Turned off", "Tower won't restart stuck apps by itself."
    elif stuck:
        level, head, why = "bad", f"{len(stuck)} app{'s' if len(stuck) != 1 else ''} still stuck", "Tower restarted it once and it still doesn't answer, so it needs you."
    elif restarts:
        level, head, why = "ok", f"{len(restarts)} restart{'s' if len(restarts) != 1 else ''} this week", "Each app had stopped answering for 10 minutes and came back after one restart."
    else:
        level, head, why = "ok", "No stuck apps", "Tower checks every app every 2 minutes and restarts one that stops answering for 10 minutes (once, at most 3 times a day)."
    return {"title": "Stuck apps", "intro": "An app that stops answering gets one restart by itself.", "level": level, "headline": head, "reason": why,
            "acts": [{"label": "Turn on" if off else "Turn off", "do": "on" if off else "off"}], "rows": rows}


def card_do(do):
    if do in ("on", "off"):
        with _lock:
            _state["off"] = do == "off"
            if do == "off":
                _state["stuck"] = {}
        _save()
        return "Turned off." if do == "off" else "Turned on. Tower restarts an app that stops answering."
    return "Glowfin didn't understand that button."


def start(tools, keeper=None):
    global _dir, _tools
    _tools = tools
    _dir = _pick_dir()
    _load()
    threading.Thread(target=_loop, name="unstick", daemon=True).start()
    if keeper is not None:
        keeper.add_card("unstick", card, card_do)
        keeper.job("unstick", "Restart an app that stopped answering", "Every 2 minutes", run=check)
    log(f"ready (notes in {_dir})")
