"""App space on Tower (Batch list 2, H1; Ben 2026-12-05 "yes"). Unraid keeps every app inside one fixed-size file
(docker.img). When it fills up, apps stop updating and can crash, and nothing watched it before. Now Tower:

  * clears app versions no app uses any more, every night (Docker's "prune unused images", only ones older than a day),
  * keeps each app's log under 50 MB (a log over that is emptied; the app keeps running and writing),
  * warns on the Server page when docker.img is 80% full, and says what takes the room.

The logs are reached through /dockerlogs (the setup command shares /var/lib/docker/containers with the helper).
Card: GET /api/admin/card/dockerspace (benflix_keeper.add_card), with Clear now and Turn off / Turn on.
"""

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

STATE_DIRS = ("/skips/dockerspace", "/saves/.benflix/dockerspace", "/tmp/benflix-dockerspace")
LOGS = "/dockerlogs"
LOG_CAP = 50 * 1024 * 1024
WARN_AT = 0.80
NIGHT_HOUR = 4
CHECK_EVERY = 1800

_lock = threading.Lock()
_dir = None
_tools = None  # benflix_server_tools (its _docker talks to Docker)
_state = {"off": False, "last": 0, "freed": 0, "logs": 0, "used": None, "log": [], "night": None}


def log(text):
    print(f"App space: {text}", flush=True)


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
    tmp = os.path.join(_dir, "state.json.tmp")
    try:
        with open(tmp, "w") as f:
            f.write(data)
        os.replace(tmp, os.path.join(_dir, "state.json"))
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
        _quiet.noted("dockerspace:_load", _qe)


def _note(text):
    with _lock:
        _state["log"] = (_state["log"] + [{"at": int(time.time()), "t": text}])[-20:]
    log(text)


def _gb(n):
    return f"{n / 1e9:.1f} GB" if n >= 1e8 else f"{max(1, round(n / 1e6))} MB"


def used():
    """How full docker.img is: (fraction, used bytes, total bytes), or None when Tower can't see it"""
    try:
        st = os.statvfs(LOGS)
    except OSError:
        return None
    total = st.f_blocks * st.f_frsize
    free = st.f_bavail * st.f_frsize
    if not total:
        return None
    return (total - free) / total, total - free, total


def trim_logs():
    """Empties any app log over 50 MB. Returns (logs trimmed, bytes freed)."""
    trimmed, freed = 0, 0
    try:
        names = os.listdir(LOGS)
    except OSError:
        return 0, 0
    for cid in names:
        path = os.path.join(LOGS, cid, f"{cid}-json.log")
        try:
            size = os.path.getsize(path)
        except OSError:
            continue
        if size <= LOG_CAP:
            continue
        try:
            # Emptied in place (not deleted), so Docker keeps writing to the same file
            with open(path, "r+b") as f:
                f.truncate(0)
            trimmed += 1
            freed += size
        except OSError as e:
            log(f"couldn't trim a log ({e})")
    return trimmed, freed


def prune():
    """Clears app versions no app uses any more (older than a day). Returns bytes freed."""
    filters = urllib.parse.quote(json.dumps({"dangling": ["false"], "until": ["24h"]}))
    answer = _tools._docker("POST", f"/images/prune?filters={filters}", timeout=600) or {}
    gone = len(answer.get("ImagesDeleted") or [])
    freed = int(answer.get("SpaceReclaimed") or 0)
    if gone:
        _note(f"cleared {gone} unused app version{'s' if gone != 1 else ''} ({_gb(freed)})")
    return freed


def run(why="night"):
    """The night clean-up (also the card's Clear now)"""
    freed = 0
    try:
        freed += prune()
    except Exception as e:  # noqa: BLE001
        _note(f"couldn't clear unused app versions ({getattr(e, 'message', e)})")
    n, f = trim_logs()
    if n:
        _note(f"emptied {n} app log{'s' if n != 1 else ''} over 50 MB ({_gb(f)})")
    freed += f
    with _lock:
        _state.update(last=int(time.time()), freed=freed, logs=n)
    check()
    _save()
    return freed


def check():
    u = used()
    with _lock:
        _state["used"] = list(u) if u else None
    if u and u[0] >= WARN_AT:
        # Over the line: empty big logs straight away rather than waiting for the night
        n, _ = trim_logs()
        if n:
            _note(f"emptied {n} big app log{'s' if n != 1 else ''} early (app space was {round(u[0] * 100)}% full)")
            with _lock:
                _state["used"] = list(used() or u)


def _loop():
    time.sleep(240)
    while True:
        try:
            with _lock:
                off = _state["off"]
                night = _state.get("night")
            today = time.strftime("%Y-%m-%d")
            if not off and time.localtime().tm_hour == NIGHT_HOUR and night != today:
                with _lock:
                    _state["night"] = today
                run()
            else:
                check()
        except Exception as e:  # noqa: BLE001
            log(f"problem ({e})")
        time.sleep(CHECK_EVERY)


def card():
    with _lock:
        s = json.loads(json.dumps(_state))
    u = s.get("used")
    rows = []
    if u:
        pct = round(u[0] * 100)
        rows.append({"light": "bad" if u[0] >= WARN_AT else "ok", "t": f"App space {pct}% full", "s": f"{_gb(u[1])} of {_gb(u[2])} (Unraid's docker.img)", "acts": []})
    for x in sorted(s.get("log") or [], key=lambda x: -x.get("at", 0))[:8]:
        rows.append({"light": "ok", "t": x.get("t", "").capitalize(), "s": time.strftime("%b %d, %I:%M %p", time.localtime(x.get("at", 0))), "acts": []})
    if s.get("off"):
        level, head, why = "off", "Turned off", "Tower doesn't clear old app versions or big logs by itself."
    elif not u:
        level, head, why = "warn", "Can't see the app space yet", "Run the Glowfin setup command on Tower once more so the helper can check it."
    elif u[0] >= WARN_AT:
        level, head = "bad", f"App space is {round(u[0] * 100)}% full"
        why = "Apps can stop updating or crash when it fills. Press Clear now, or make docker.img bigger in Unraid's Settings > Docker."
    else:
        level, head = "ok", f"App space is {round(u[0] * 100)}% full"
        last = s.get("last")
        why = "Tower clears unused app versions every night at 4 AM and keeps each app's log under 50 MB." + (
            f" Last night it freed {_gb(s.get('freed') or 0)}." if last and time.time() - last < 2 * 86400 and s.get("freed") else ""
        )
    acts = [{"label": "Clear now", "do": "now"}, {"label": "Turn on" if s.get("off") else "Turn off", "do": "on" if s.get("off") else "off"}]
    return {"title": "App space", "intro": "Old app versions and big logs, cleared at night.", "level": level, "headline": head, "reason": why, "acts": acts, "rows": rows}


def card_do(do):
    if do == "now":
        freed = run("asked")
        return f"Done. Freed {_gb(freed)}." if freed else "Done. Nothing needed clearing."
    if do in ("on", "off"):
        with _lock:
            _state["off"] = do == "off"
        _save()
        return "Turned off." if do == "off" else "Turned on. Tower clears old app versions and big logs at night."
    return "Glowfin didn't understand that button."


def problem():
    """For Health: a line when app space is nearly full, else None"""
    with _lock:
        u = _state.get("used")
    if u and u[0] >= WARN_AT:
        return f"App space (docker.img) is {round(u[0] * 100)}% full"
    return None


def start(tools, keeper=None):
    global _dir, _tools
    _tools = tools
    _dir = _pick_dir()
    _load()
    threading.Thread(target=_loop, name="dockerspace", daemon=True).start()
    if keeper is not None:
        keeper.add_card("dockerspace", card, card_do)
        keeper.job("dockerspace", "Clear unused app versions and big logs", "Every night at 4 AM", run=run)
    log(f"ready (notes in {_dir})")
