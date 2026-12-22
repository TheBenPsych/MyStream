"""Game streaming (Ben 2026-12-15 design, "Build it now" 2026-12-22): Tower plays a big console game and sends the
picture to a screen. Off until Ben runs benflix-stream.sh once.

Who does what:
  * benflix-stream.sh (one command on Tower) puts the streaming app Wolf in place, as the container glowfin-stream,
    with ONLY the Arc graphics card, and downloads the PlayStation 2 and GameCube / Wii players.
  * This file talks to Wolf through a socket FILE (/streamrun/wolf.sock). Wolf can start any container on Tower, so its
    control must never be opened on the network.
  * Every PlayStation 2, GameCube and Wii game is its own entry in Wolf, so a game opens straight away and leaving it
    ends the stream. There is never a list behind it that the last button press could open another game from.
  * The scripts that run inside a game's box are written from here (BOX_FILES), so they update with the helper.

The rules (approved in batch 2 of the design), all in _rules() and gate():
  watching always wins, one game at a time, only Ben for now, at home only. A game is saved and closed after 10 minutes
  without a button press, 3 minutes after its screen went away, or when Tower is needed for movies (30 seconds warning).

Talking to a running game goes through small files in /streamrun/box (the box and the helper both see that folder):
  <game>.ask    the box asks if it may start          <game>.go     the answer: "ok", or "no" and the words to show
  <game>.press  touched when a button is pressed      <game>.say    "seconds" and words to show over the game
  <game>.close  save and close, please
Card: GET /api/admin/card/gamestream (benflix_keeper.add_card).
"""

import glob
import hashlib
import http.client
import json
import os
import shutil
import socket
import subprocess
import threading
import time
import urllib.parse

try:  # Batch list 4 (M1): small problems are noted (log + Server > Health) instead of vanishing
    import benflix_quiet as _quiet
except ImportError:  # the setup command hasn't copied it to Tower yet

    class _quiet:  # noqa: N801
        noted = staticmethod(lambda where, err=None: None)

STATE_DIR = "/skips/gamestream"
HOST_STATE_DIR = "/mnt/user/appdata/benflix-skips/gamestream"  # the same folder, as Tower sees it
APP = "/mnt/user/appdata/glowfin-stream"
READY = "/appdata/glowfin-stream/ready"  # written by benflix-stream.sh when everything is in place
THREADS = "/appdata/glowfin-stream/threads"  # the processor threads it picked for games
RUN = "/streamrun"  # Tower's /tmp/glowfin-stream
HOST_RUN = "/tmp/glowfin-stream"
SAVES = "/saves/.glowfin-stream"
HOST_GAMES = "/mnt/user/Homelab/Games"
HOST_SAVES = HOST_GAMES + "/saves/.glowfin-stream"
FONTS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "web", "fonts")
CONTAINER = "glowfin-stream"
BOX = "Glowfin-"  # a game's box is called Glowfin-<game id>_<stream id>
IMAGE = "ghcr.io/games-on-whales/es-de:fedora"
COMMAND = "true; curl -fsSL https://raw.githubusercontent.com/TheBenPsych/MyStream/main/server/benflix-stream.sh | bash ; true"

# RomM's folder -> (how it is played, the console's name)
CONSOLES = {
    "ps2": ("ps2", "PlayStation 2"),
    "ngc": ("gc", "GameCube"),
    "gc": ("gc", "GameCube"),
    "gamecube": ("gc", "GameCube"),
    "wii": ("gc", "Wii"),
}

MAX_CONVERTING = 2  # a game may start while Tower converts up to this many videos
START_CPU = 60  # and while the processor is under this
FULL_CPU = 92  # in play: this busy for a minute, with a movie being converted, means the movies need the room
IDLE_SECONDS = 600
AWAY_SECONDS = 180
BUSY_SECONDS = 60
WARN_SECONDS = 30
CLOSE_SECONDS = 30
RULES_EVERY = 10
IDLE_LOOK_EVERY = 30
SYNC_EVERY = 1800
BUSY_WORDS = "Your Glowfin server is busy with movies right now. Try again in a bit."

_lock = threading.RLock()
_tools = None
_jellyfin = None
_admin = None
_games = None
_file_of = None
_cover = None
_graphics = None
_state = {"off": False, "wins": True, "who": None, "name": "", "log": []}
_now = None  # the game being played: see _begin()
_away = {}  # stream id -> when its screen went away
_seen = {"load": None, "at": 0.0, "idle_look": 0.0}  # the last look at how hard Tower is working
_synced = {"key": None, "at": 0.0, "count": 0, "error": ""}
_devices = {"at": 0.0, "by_ip": {}}


class StreamError(Exception):
    def __init__(self, message):
        super().__init__(message)
        self.message = message


def log(text):
    print(f"Game streaming: {text}", flush=True)


# --------------------------------------------------------------------------- small saved notes


def _save():
    with _lock:
        data = json.dumps(_state)
    try:
        os.makedirs(STATE_DIR, exist_ok=True)
        tmp = os.path.join(STATE_DIR, "state.json.tmp")
        with open(tmp, "w") as f:
            f.write(data)
        os.replace(tmp, os.path.join(STATE_DIR, "state.json"))
        # Tower's own start-up check (benflix-stream.sh boot) reads this, so "off" also holds after a restart
        off = os.path.join(STATE_DIR, "off")
        if _state["off"]:
            with open(off, "w") as f:
                f.write("Turned off on Glowfin's Server page\n")
        elif os.path.exists(off):
            os.remove(off)
    except OSError as e:
        log(f"couldn't save notes ({e})")


def _load():
    try:
        with open(os.path.join(STATE_DIR, "state.json")) as f:
            saved = json.load(f)
        with _lock:
            _state.update({k: v for k, v in saved.items() if k in _state})
    except FileNotFoundError:
        pass  # never used yet
    except (OSError, ValueError) as e:
        _quiet.noted("gamestream:_load", e)


def _who():
    """The person the saves belong to: only Ben (the admin) streams for now"""
    token, user = _admin() if _admin else (None, None)
    if user and user != _state["who"]:
        with _lock:
            _state.update(who=user, name="")
    if user and token and not _state["name"]:
        name = (_ask_jellyfin(f"/Users/{urllib.parse.quote(user)}") or {}).get("Name")
        if name:
            _state["name"] = name
            _save()
    return _state["who"]


def _ask_jellyfin(path):
    token, _ = _admin() if _admin else (None, None)
    if not token or _jellyfin is None:
        return None
    try:
        status, data, _ = _jellyfin("GET", path, token=token)
        return json.loads(data) if status == 200 else None
    except Exception as e:  # noqa: BLE001 - Jellyfin restarting: ask again later
        _quiet.noted("gamestream:_ask_jellyfin", e)
        return None


# --------------------------------------------------------------------------- talking to Wolf and Docker


def _wolf(method, path, body=None, timeout=20):
    """One question to the streaming app, through its socket file"""
    conn = http.client.HTTPConnection("localhost", timeout=timeout)
    sock = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
    sock.settimeout(timeout)
    try:
        sock.connect(os.path.join(RUN, "wolf.sock"))
        conn.sock = sock
        data = json.dumps(body).encode() if body is not None else None
        conn.request(method, "/api/v1" + path, body=data, headers={"Content-Type": "application/json"} if data else {})
        r = conn.getresponse()
        answer = json.loads(r.read() or b"{}")
    except (OSError, ValueError, http.client.HTTPException) as e:
        raise StreamError(f"The streaming app didn't answer ({e}).") from e
    finally:
        conn.close()
        sock.close()
    if r.status != 200 or answer.get("success") is False:
        raise StreamError(f"The streaming app said no to {path} ({answer.get('error') or r.status}).")
    return answer


def _container():
    """The streaming app's container, or None when it isn't there"""
    try:
        return _tools._docker("GET", f"/containers/{CONTAINER}/json", timeout=10)
    except Exception:  # noqa: BLE001 - not set up yet, or Docker is restarting
        return None


def _boxes():
    """Games running right now: {game id: container id}. None when Docker didn't answer."""
    q = urllib.parse.quote(json.dumps({"name": [BOX]}))
    try:
        found = _tools._docker("GET", f"/containers/json?filters={q}", timeout=10) or []
    except Exception as e:  # noqa: BLE001
        _quiet.noted("gamestream:_boxes", e)
        return None
    out = {}
    for c in found:
        name = (c.get("Names") or [""])[0].lstrip("/")
        gid = name[len(BOX) :].split("_")[0]
        if name.startswith(BOX) and gid.isdigit():
            out[int(gid)] = c.get("Id")
    return out


def _listen():
    """Follows the streaming app's news: a screen that went away (TV off, Wi-Fi gone) and one that came back"""
    while True:
        if not _on():
            time.sleep(10)
            continue
        sock = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
        try:
            sock.settimeout(90)  # it sends a sign of life more often than this
            sock.connect(os.path.join(RUN, "wolf.sock"))
            sock.sendall(b"GET /api/v1/events HTTP/1.0\r\nHost: localhost\r\n\r\n")
            kind = ""
            with sock.makefile("r", encoding="utf-8", errors="replace") as lines:
                for line in lines:
                    line = line.strip()
                    if line.startswith("event:"):
                        kind = line[6:].strip()
                    elif line.startswith("data:"):
                        _news(kind, line[5:].strip())
        except OSError as e:
            if _on():
                _quiet.noted("gamestream:_listen", e)
        finally:
            sock.close()
        time.sleep(5)


def _news(kind, data):
    if not any(k in kind for k in ("PauseStream", "ResumeStream", "StopStream")):
        return
    try:
        stream = str(json.loads(data).get("session_id"))
    except (ValueError, AttributeError):
        return
    with _lock:
        if "PauseStream" in kind:
            _away.setdefault(stream, time.time())
        else:
            _away.pop(stream, None)


# --------------------------------------------------------------------------- the list of games


def _title(name, console, taken):
    """What Moonlight shows. It is also a folder name and part of a Docker mount, so no / \\ : or odd characters."""
    out = "".join(ch if ch.isprintable() and ch not in '/\\:*?"<>|' else " " for ch in str(name).replace(": ", " - "))
    out = " ".join(out.split()).strip(". ")[:100].strip() or "Game"
    if out.lower() in taken:
        out = f"{out} ({console})"
    base, n = out, 2
    while out.lower() in taken:
        out = f"{base} {n}"
        n += 1
    taken.add(out.lower())
    return out


def _wanted():
    """Every game that can be streamed: {game id: {"title", "kind", "console", "file", "discs"}}"""
    out, taken = {}, set()
    for con in (_games() or {}).get("consoles", []):
        kind, console = CONSOLES.get(str(con.get("slug") or "").lower(), (None, None))
        if not kind:
            continue
        for g in con.get("games") or []:
            try:
                path, discs = _file_of(g["id"])
            except Exception as e:  # noqa: BLE001 - one missing file must not hide the other games
                _quiet.noted("gamestream:_wanted", e)
                continue
            out[int(g["id"])] = {"title": _title(g.get("name"), console, taken), "kind": kind, "console": console, "file": path, "discs": discs}
    return out


def _write(path, text, mode=0o644):
    """Only when it changed, and never half written (a game may be reading it)"""
    try:
        with open(path, encoding="utf-8") as f:
            if f.read() == text:
                return
    except (OSError, ValueError):
        pass  # not there yet
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path + ".tmp", "w", encoding="utf-8") as f:
        f.write(text)
    os.chmod(path + ".tmp", mode)
    os.replace(path + ".tmp", path)


def _write_box_files():
    files = os.path.join(STATE_DIR, "files")
    for name, text in BOX_FILES.items():
        _write(os.path.join(files, name), text, 0o755)
    for font in ("glowfin_lexend_medium.ttf", "glowfin_lexend_regular.ttf"):
        src, dst = os.path.join(FONTS, font), os.path.join(files, "fonts", font)
        if os.path.exists(src) and not os.path.exists(dst):
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copyfile(src, dst)


def _write_game(gid, g):
    """The box reads which game to play from here: how it is played, then the file (one per line)"""
    games = os.path.join(STATE_DIR, "files", "games")
    path = g["file"]
    if g["discs"] and g["kind"] == "gc":
        # Dolphin swaps discs with a list file
        _write(os.path.join(games, f"{gid}.m3u"), "\n".join(g["discs"]) + "\n")
        path = f"/glowfin/games/{gid}.m3u"
    _write(os.path.join(games, str(gid)), f"{g['kind']}\n{path}\n")


def _write_cover(gid):
    """Moonlight wants a PNG, so RomM's cover is made into one, once"""
    out = os.path.join(STATE_DIR, "covers", f"{gid}.png")
    if os.path.exists(out):
        return True
    fit = "scale=628:888:force_original_aspect_ratio=increase,crop=628:888"
    tmp = out + ".tmp.png"
    try:
        data, _ = _cover(gid)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", "pipe:0", "-frames:v", "1", "-vf", fit, tmp], input=data, timeout=60, check=True, capture_output=True)
        os.replace(tmp, out)
        return True
    except Exception:  # noqa: BLE001 - no cover: Moonlight draws the name instead
        return False


def _entry(gid, g, who, threads, template, cover):
    """One game, the way the streaming app wants it. The picture settings come from its own example."""
    files = HOST_STATE_DIR + "/files"
    # 4 threads and 8 GB, and when the processor is full everything else goes first (Docker's normal share is 1024)
    fence = {
        "IpcMode": "host",
        "Privileged": False,
        "CapAdd": ["NET_RAW", "MKNOD", "NET_ADMIN"],
        "DeviceCgroupRules": ["c 13:* rmw", "c 244:* rmw"],
        "CpusetCpus": threads,
        "CpuShares": 256,
        "Memory": 8 * 1024**3,
    }
    runner = {
        "type": "docker",
        "name": f"{BOX}{gid}",
        "image": IMAGE,
        "mounts": [
            f"{HOST_GAMES}/roms:/ROMs:ro",
            f"{HOST_GAMES}/bios:/bios:ro",
            f"{HOST_SAVES}/{who}:/keep:rw",
            f"{APP}/players:/players:ro",
            f"{APP}/shaders:/shaders:rw",
            f"{HOST_RUN}/box:/run/glowfin:rw",
            f"{files}:/glowfin:ro",
            # In place of the download's own start-up, which sets up a game menu we don't use
            f"{files}/setup.sh:/etc/cont-init.d/setup-de.sh:ro",
            f"{files}/play.sh:/opt/gow/startup-app.sh:ro",
        ],
        "env": [f"GLOWFIN_GAME={gid}", "GOW_REQUIRED_DEVICES=/dev/input/* /dev/dri/*", "MESA_SHADER_CACHE_DIR=/shaders"],
        "devices": [],
        "ports": [],
        "base_create_json": json.dumps({"HostConfig": fence}),
    }
    return dict(
        template,
        title=g["title"],
        id=str(1000000 + gid),
        support_hdr=False,
        icon_png_path=f"/covers/{gid}.png" if cover else "",
        start_virtual_compositor=True,
        start_audio_server=True,
        runner=runner,
    )


def _threads():
    try:
        with open(THREADS) as f:
            return f.read().strip()
    except OSError:
        return ""


def sync():
    """Makes the streaming app's list match the games. Its own example apps go, so only games show in Moonlight."""
    box = _container()
    if not (box and (box.get("State") or {}).get("Running")):
        return
    started = box["State"].get("StartedAt")
    if _synced["key"] and _synced["key"][0] == started and time.time() - _synced["at"] < SYNC_EVERY:
        return
    who = _who()
    if not who:
        raise StreamError("Open Glowfin's Server page once, signed in as yourself, so your saves get the right name.")
    _write_box_files()
    _save_folders(who)
    games = _wanted()
    if not games:
        raise StreamError("RomM has no PlayStation 2, GameCube or Wii games to stream.")
    threads = _threads()
    # The streaming app's own example apps hold the right picture settings for this graphics card, worked out again
    # every time it starts. They live in a profile Moonlight never shows.
    template = next((a for p in _wolf("GET", "/profiles").get("profiles") or [] for a in p.get("apps") or [] if a.get("start_virtual_compositor")), None)
    if template is None:
        raise StreamError("The streaming app has no example to copy its picture settings from.")
    want = {}
    for gid, g in games.items():
        _write_game(gid, g)
        want[f"{BOX}{gid}"] = _entry(gid, g, who, threads, template, _write_cover(gid))
    key = (started, hashlib.sha1(json.dumps(want, sort_keys=True).encode()).hexdigest())
    if key != _synced["key"]:
        have = set()
        for a in _wolf("GET", "/apps").get("apps") or []:
            name = (a.get("runner") or {}).get("name") or ""
            if name in want and name not in have and _same(a, want[name]):
                have.add(name)
            else:
                _wolf("POST", "/apps/delete", {"id": a["id"]})
        for name, a in want.items():
            if name not in have:
                _wolf("POST", "/apps/add", a)
        log(f"{len(want)} games can be streamed ({len(want) - len(have)} added or changed)")
    # The setup command waits for this line
    _write(os.path.join(STATE_DIR, "listed"), f"{started} {len(want)}\n")
    with _lock:
        _synced.update(key=key, at=time.time(), count=len(want), error="")


def _same(a, b):
    ra, rb = a.get("runner") or {}, b["runner"]
    return (
        all(a.get(k) == b.get(k) for k in ("title", "icon_png_path", "render_node", "h264_gst_pipeline", "hevc_gst_pipeline", "av1_gst_pipeline"))
        and all(list(ra.get(k) or []) == rb[k] for k in ("mounts", "env"))
        and ra.get("image") == rb["image"]
        and _json(ra.get("base_create_json")) == _json(rb["base_create_json"])
    )


def _json(text):
    try:
        return json.loads(text)
    except (TypeError, ValueError):
        return text


def _save_folders(who):
    """This person's saves, and once: what was saved during the streaming test"""
    mine = os.path.join(SAVES, who)
    test = os.path.join(SAVES, "from-test")
    if os.path.isdir(test) and not os.path.exists(mine):
        os.rename(test, mine)
    for d in ("", "ps2", "ps2/bios", "ps2/cache", "ps2/memcards", "ps2/states", "ps2/gamesettings", "gc", "gc/saves", "gc/states", "gc/config"):
        path = os.path.join(mine, d)
        os.makedirs(path, exist_ok=True)
        os.chown(path, 99, 100)  # the account games run under (Unraid's nobody:users)
    box = os.path.join(RUN, "box")
    os.makedirs(box, exist_ok=True)
    os.chmod(box, 0o777)


# --------------------------------------------------------------------------- the rules


def _on():
    return not _state["off"] and os.path.exists(READY) and os.path.exists(os.path.join(RUN, "wolf.sock"))


def playing():
    """Is a game being streamed right now? Night jobs, updates and the video shrinker wait for it."""
    return _now is not None


def _load_now():
    """How hard Tower is working: {"watching", "converting", "cpu", "graphics"}"""
    sessions = [s for s in (_ask_jellyfin("/Sessions?activeWithinSeconds=300") or []) if isinstance(s, dict) and s.get("NowPlayingItem")]
    out = {
        "watching": len(sessions),
        "converting": sum(1 for s in sessions if (s.get("TranscodingInfo") or {}).get("IsVideoDirect") is False and not (s.get("PlayState") or {}).get("IsPaused")),
        "cpu": _tools.cpu_busy(),
        "graphics": _graphics() if _graphics else None,
    }
    with _lock:
        _seen.update(load=out, at=time.time())
    return out


def _others(gid):
    """Another game's box. One that was just left needs a moment to close, so it gets 4 seconds."""
    for _ in range(4):
        if not any(other != gid for other in (_boxes() or {})):
            return False
        time.sleep(1)
    return True


def gate(gid):
    """May this game start? "" when it may, else the words to show on the screen."""
    if _state["off"]:
        return "Game streaming is turned off right now."
    if _others(gid):
        return "Someone is already playing a game. One game at a time for now."
    if not _state["wins"]:
        return ""
    load = _load_now()
    if load["converting"] > MAX_CONVERTING:
        return BUSY_WORDS
    if (load["cpu"] or 0) >= START_CPU:
        # One look can catch a short burst (a poster scan, an app starting), so look once more
        time.sleep(1.5)
        if (_tools.cpu_busy() or 0) >= START_CPU:
            return BUSY_WORDS
    return ""


def _box_file(gid, kind):
    return os.path.join(RUN, "box", f"{gid}.{kind}")


def _tell(gid, kind, text=""):
    path = _box_file(gid, kind)
    try:
        with open(path + ".tmp", "w") as f:
            f.write(text)
        os.chmod(path + ".tmp", 0o666)
        os.replace(path + ".tmp", path)
    except OSError as e:
        log(f"couldn't reach the game's box ({e})")


def _tidy(gid):
    for f in glob.glob(os.path.join(RUN, "box", f"{int(gid)}.*")):
        try:
            os.remove(f)
        except OSError as e:
            _quiet.noted("gamestream:_tidy", e)


def _asks():
    try:
        return [int(f[:-4]) for f in os.listdir(os.path.join(RUN, "box")) if f.endswith(".ask") and f[:-4].isdigit()]
    except OSError:
        return []


def _begin(gid):
    global _now
    known = {}
    try:
        known = next((a for a in _wolf("GET", "/apps").get("apps") or [] if (a.get("runner") or {}).get("name") == f"{BOX}{gid}"), {})
    except StreamError as e:
        _quiet.noted("gamestream:_begin", e)
    with _lock:
        _now = {
            "id": gid,
            "name": known.get("title") or "A game",
            "app": str(known.get("id") or ""),
            "started": time.time(),
            "stream": None,  # the streaming app's number for it, and the screen's address
            "ip": "",
            "ended": None,  # when it was asked to close, and why
            "why": "",
            "busy_since": None,
            "warned": None,  # (reason, when it closes)
            "looked": 0.0,
            "ruled": 0.0,
        }
    log(f"{_now['name']} started")


def _finish():
    global _now
    with _lock:
        n, _now = _now, None
    if n is None:
        return
    minutes = max(1, round((time.time() - n["started"]) / 60))
    line = {"at": int(n["started"]), "name": n["name"], "device": _device(n["ip"]), "minutes": minutes, "why": n["why"]}
    with _lock:
        _state["log"] = (_state["log"] + [line])[-20:]
        _away.pop(n["stream"], None)
    _tidy(n["id"])
    _save()
    log(f"{n['name']} ended after {minutes} min{' (' + n['why'] + ')' if n['why'] else ''}")


def _close(why):
    """Save and close: the box closes the player itself, which writes the save"""
    n = _now
    if n is None or n["ended"]:
        return
    n.update(ended=time.time(), why=why)
    _tell(n["id"], "close", "please\n")


def _find_stream(n):
    """Which stream belongs to the game, so its screen and its comings and goings are known"""
    for s in _wolf("GET", "/sessions").get("sessions") or []:
        if not n["app"] or str(s.get("app_id")) == n["app"]:
            n["stream"] = str(s.get("client_id"))
            n["ip"] = str(s.get("client_ip") or "")


def _last_press(n):
    try:
        return max(n["started"], os.path.getmtime(_box_file(n["id"], "press")))
    except OSError:
        return n["started"]


def _warn(n, reason, words):
    n["warned"] = (reason, time.time() + WARN_SECONDS)
    _tell(n["id"], "say", f"{WARN_SECONDS}\n{words}\n")


def _rules(n, now):
    """Every 10 seconds while a game runs"""
    if n["stream"] is None:
        try:
            _find_stream(n)
        except StreamError as e:
            _quiet.noted("gamestream:_find_stream", e)
    away = _away.get(n["stream"])
    if away and now - away >= AWAY_SECONDS:
        _close("the screen was turned off")
        return
    idle = now - _last_press(n) >= IDLE_SECONDS
    load = _load_now()
    # Games already come last when the processor is full (their share is small), so only a lasting squeeze closes one
    squeezed = bool(_state["wins"] and load["converting"] and (load["converting"] > MAX_CONVERTING or (load["cpu"] or 0) >= FULL_CPU))
    if not squeezed:
        n["busy_since"] = None
    elif not n["busy_since"]:
        n["busy_since"] = now
    if n["warned"]:
        reason, at = n["warned"]
        if (reason == "idle" and not idle) or (reason == "busy" and not squeezed):
            n["warned"] = None
            _tell(n["id"], "say", "0\n-\n")
        elif now >= at:
            _close("nobody pressed a button for 10 minutes" if reason == "idle" else "the server was needed for movies")
    elif n["busy_since"] and now - n["busy_since"] >= BUSY_SECONDS:
        _warn(n, "busy", "Saving your game in 30 seconds. The server is needed for movies. You can pick up right here later.")
    elif idle:
        _warn(n, "idle", "Still playing? Press any button, or your game is saved and closed in 30 seconds.")


def _end_by_force(n):
    """The game didn't close by itself in time: end the stream, then the box"""
    log(f"{n['name']} didn't close by itself, ending the stream")
    try:
        if n["stream"] is None:
            _find_stream(n)
        if n["stream"]:
            _wolf("POST", "/sessions/stop", {"session_id": n["stream"]})
    except StreamError as e:
        _quiet.noted("gamestream:_end_by_force", e)
    time.sleep(4)
    box = (_boxes() or {}).get(n["id"])
    if box:
        _tools._docker("POST", f"/containers/{box}/stop?t=10", timeout=30)


def _answer_asks():
    for gid in _asks():
        no = gate(gid)
        _tidy(gid)
        if no:
            _tell(gid, "go", f"no\n{no}\n")
            log(f"game {gid} not started: {no}")
            continue
        _tell(gid, "go", "ok\n")
        _finish()  # the game before this one, if its end wasn't noticed yet
        _begin(gid)


def _between_games(now):
    if now - _seen["idle_look"] < IDLE_LOOK_EVERY:
        return
    _seen["idle_look"] = now
    # The helper restarted in the middle of a game: pick it up again
    running = next(iter(_boxes() or {}), None)
    if running is not None:
        _begin(running)
        return
    try:
        sync()
    except (StreamError, OSError) as e:
        if str(e) != _synced["error"]:
            log(str(e))
        _synced["error"] = str(e)


def tick():
    """One turn of the loop. Returns how long to wait until the next."""
    if not _on() and _now is None:
        return 5
    now = time.time()
    _answer_asks()
    n = _now
    if n is None:
        _between_games(now)
        return 1
    if now - n["looked"] >= 3:
        n["looked"] = now
        boxes = _boxes()
        if boxes is not None and n["id"] not in boxes and now - n["started"] > 5:
            _finish()
            return 1
    if n["ended"]:
        if now - n["ended"] >= CLOSE_SECONDS:
            n["ended"] = now  # and once more after the same wait, if even that didn't work
            _end_by_force(n)
    elif now - n["ruled"] >= RULES_EVERY:
        n["ruled"] = now
        _rules(n, now)
    return 1


def _loop():
    time.sleep(20)
    while True:
        try:
            wait = tick()
        except Exception as e:  # noqa: BLE001 - the rules must keep running
            log(f"problem ({getattr(e, 'message', e)})")
            _quiet.noted("gamestream:_loop", e)
            wait = 10
        time.sleep(wait)


# --------------------------------------------------------------------------- the Server page


def _device(ip):
    """The name of the screen at a home address ("Living room TV"), from the devices Jellyfin has seen"""
    if not ip:
        return "a screen"
    if ip not in _devices["by_ip"] and time.time() - _devices["at"] > 60:
        found = {}
        for s in _ask_jellyfin("/Sessions?activeWithinSeconds=604800") or []:
            addr = str(s.get("RemoteEndPoint") or "").replace("::ffff:", "")
            if addr and s.get("DeviceName"):
                found.setdefault(addr, s["DeviceName"])
        _devices.update(at=time.time(), by_ip=found)
    return _devices["by_ip"].get(ip) or f"a screen at {ip}"


def _minutes(m):
    m = max(1, int(m))
    return f"{m} minute{'' if m == 1 else 's'}" if m < 60 else f"{m // 60} h {m % 60} min"


def _count(n, one, many):
    return f"{n} {one if n == 1 else many}"


def _load_rows():
    load = _seen["load"] if _seen["load"] and time.time() - _seen["at"] < 12 else _load_now()
    cpu, graphics = load["cpu"], load["graphics"]
    rows = [
        {
            "head": "How hard Tower is working",
            "light": "warn" if load["converting"] > MAX_CONVERTING else "ok",
            "t": "Movies and shows",
            "s": f"{load['watching']} being watched, {load['converting']} being converted" if load["watching"] else "Nobody is watching",
        }
    ]
    if cpu is not None:
        room = "plenty left" if cpu < START_CPU else "getting full" if cpu < FULL_CPU else "full"
        rows.append({"light": "ok" if cpu < START_CPU else "warn", "t": "Processor", "s": f"{cpu}%, {room}"})
    if graphics is not None:
        rows.append({"light": "ok" if graphics < 90 else "warn", "t": "Graphics card for games", "s": f"{graphics}%"})
    return rows


def _rule_rows():
    on, wins = not _state["off"], _state["wins"]
    return [
        {"head": "Rules", "light": "ok" if on else "off", "t": "Game streaming", "s": "On" if on else "Off", "acts": [{"label": "Turn off" if on else "Turn on", "do": "off" if on else "on"}]},
        {"light": "ok", "t": "Who can stream", "s": "Only you"},
        {"light": "ok", "t": "Where", "s": "At home only"},
        {"light": "ok", "t": "Streams at once", "s": "1"},
        {
            "light": "ok" if wins else "off",
            "t": "Watching always wins",
            "s": "On. A game waits, or is saved and closed, when movies need the server." if wins else "Off. Games keep running even when movies need the server.",
            "acts": [{"label": "Turn off" if wins else "Turn on", "do": "wins:off" if wins else "wins:on"}],
        },
    ]


def _screen_rows():
    """A new screen shows a 4 digit PIN. Glowfin's own player will answer this by itself later (piece 4)."""
    rows = []
    try:
        for p in _wolf("GET", "/pair/pending", timeout=5).get("requests") or []:
            name = _device(p.get("client_ip"))
            rows.append({"light": "warn", "t": f"{name[0].upper()}{name[1:]} wants to connect", "s": f"On a computer open http://{_tower_ip()}:47989/pin/#{p.get('pair_secret')} and type the PIN from the screen."})
        n = len(_wolf("GET", "/clients", timeout=5).get("clients") or [])
        rows.append({"light": "ok" if n else "off", "t": "Connected screens", "s": f"{_count(n, 'screen', 'screens')} can stream" if n else "None yet. Open the Moonlight app on your TV and pick Glowfin."})
    except StreamError as e:
        _quiet.noted("gamestream:_screen_rows", e)
    if rows:
        rows[0]["head"] = "Screens"
    return rows


def _log_rows():
    rows = []
    for x in reversed(_state["log"][-5:]):
        when = time.strftime("%a %-I:%M %p", time.localtime(x["at"]))
        why = f" · closed because {x['why']}" if x.get("why") else ""
        rows.append({"light": "off", "t": x["name"], "s": f"{when} · {_minutes(x['minutes'])} on {x['device']}{why}"})
    if rows:
        rows[0]["head"] = "Last played"
    return rows


def _tower_ip():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("192.0.2.1", 9))  # nothing is sent: this only asks which address Tower would use
        return s.getsockname()[0]
    except OSError:
        return "tower"
    finally:
        s.close()


def card():
    base = {"title": "Game streaming", "intro": "PlayStation 2, GameCube and Wii games that Tower plays and sends to your screen.", "acts": [], "rows": []}
    if not os.path.exists(READY):
        return dict(
            base,
            level="off",
            headline="Game streaming isn't set up yet",
            reason="One command on Tower adds it. Paste it in Unraid's web page > the >_ Terminal button. The first time takes about 15 minutes.",
            copy=COMMAND,
            copy_label="Copy the command",
        )
    _who()
    if _state["off"]:
        return dict(base, level="off", headline="Game streaming is off", reason="Tower isn't running anything for games.", rows=_rule_rows() + _log_rows())
    box = _container()
    if not (box and (box.get("State") or {}).get("Running")):
        return dict(base, level="bad", headline="The streaming app isn't running", reason="Press Start it. If it stops again, run the command once more.", acts=[{"label": "Start it", "do": "on"}], rows=_rule_rows() + _log_rows())
    out = dict(base, level="ok", rows=_load_rows() + _rule_rows() + _screen_rows() + _log_rows())
    n = _now
    if n is not None:
        out["headline"] = f"{_state['name'] or 'Someone'} is streaming a game"
        out["reason"] = f"{n['name']} · {_device(n['ip'])} · {_minutes((time.time() - n['started']) / 60)}"
        if n["ended"]:
            out["reason"] = f"Saving {n['name']} and closing it now."
        else:
            out["acts"] = [{"label": "Save and stop it", "do": "stop", "ask": f"Save {n['name']} and close it now?"}]
        return out
    out["headline"] = "Nobody is streaming a game"
    out["reason"] = f"{_count(_synced['count'], 'game', 'games')} ready to stream." if _synced["count"] else "Making the list of games."
    if _synced["error"]:
        out.update(level="warn", reason=_synced["error"])
    return out


def card_do(do):
    if do == "stop":
        if _now is None:
            return "Nobody is streaming a game any more."
        _close("you stopped it on the Server page")
        return "Saving the game, then closing it."
    if do in ("wins:on", "wins:off"):
        _state["wins"] = do == "wins:on"
        _save()
        return "Movies and shows always go first." if _state["wins"] else "Games keep running even when movies need the server."
    if do == "off":
        _state["off"] = True
        _save()
        threading.Thread(target=_shut, name="gamestream-off", daemon=True).start()
        return "Saving the game first, then turning off." if _now is not None else "Turned off. Nothing runs for games now."
    if do == "on":
        if not os.path.exists(READY):
            return "It isn't set up yet. Run the command first."
        _state["off"] = False
        _synced.update(key=None, error="")
        _save()
        _tools._docker("POST", f"/containers/{CONTAINER}/start", timeout=60)
        return "Turned on. The games are ready in about a minute."
    return "Glowfin didn't understand that button."


def _shut():
    """Off: an open game is saved first, then the streaming app stops"""
    _close("game streaming was turned off")
    until = time.time() + CLOSE_SECONDS + 15
    while _now is not None and time.time() < until:
        time.sleep(1)
    if not _state["off"]:  # turned back on in the meantime
        return
    try:
        _tools._docker("POST", f"/containers/{CONTAINER}/stop?t=20", timeout=60)
    except Exception as e:  # noqa: BLE001
        log(f"couldn't stop the streaming app ({getattr(e, 'message', e)})")


def start(tools, keeper, jellyfin, admin, games, file_of, cover, graphics):
    """games() -> RomM's list, file_of(game id) -> (path in the box, [disc paths]), cover(game id) -> (bytes, type),
    graphics() -> how busy the Arc card is in %, or None"""
    global _tools, _jellyfin, _admin, _games, _file_of, _cover, _graphics
    _tools, _jellyfin, _admin, _games, _file_of, _cover, _graphics = tools, jellyfin, admin, games, file_of, cover, graphics
    _load()
    if keeper is not None:
        keeper.add_card("gamestream", card, card_do)
    threading.Thread(target=_loop, name="gamestream", daemon=True).start()
    threading.Thread(target=_listen, name="gamestream-news", daemon=True).start()


# --------------------------------------------------------------------------- what runs inside a game's box

# In place of the download's own first step, which copies settings for ten players and downloads menu pictures for
# every new screen. It is read into another script, so it must not "exit".
SETUP_SH = r"""# Glowfin game streaming (benflix_gamestream.py): runs first in a game's box, as root
mkdir -p "$HOME/.config" "$HOME/.local/share/fonts"
cp -u /glowfin/fonts/*.ttf "$HOME/.local/share/fonts/" 2>/dev/null || true
chown "$UNAME:$UNAME" "$HOME" "$HOME/.config" "$HOME/.local" "$HOME/.local/share" "$HOME/.local/share/fonts" 2>/dev/null || true
"""

# The box's main program: a bare screen with only the game in it. When Docker stops the box it has 2 seconds, so the
# player is told straight away and writes its save.
PLAY_SH = r"""#!/bin/bash
# Glowfin game streaming (benflix_gamestream.py): the bare screen a game plays on
export SWAYSOCK=${XDG_RUNTIME_DIR}/sway.socket XDG_CURRENT_DESKTOP=sway XDG_SESSION_DESKTOP=sway XDG_SESSION_TYPE=wayland
W=${GAMESCOPE_WIDTH:-1920} H=${GAMESCOPE_HEIGHT:-1080}
CONF=$HOME/.config/glowfin-screen
cat >"$CONF" <<EOF
output * resolution ${W}x${H} position 0,0
output * max_render_time 4
default_border none
default_floating_border none
focus_on_window_activation focus
seat * hide_cursor 2000
exec bash /glowfin/run.sh
EOF
trap 'pkill -TERM -x "pcsx2-qt|retroarch"' TERM INT
dbus-run-session -- sway --unsupported-gpu -c "$CONF" &
SCREEN=$!
# A signal wakes "wait" early, so wait until the screen is really gone
while kill -0 $SCREEN 2>/dev/null; do wait $SCREEN; done
"""

RUN_SH = r"""#!/bin/bash
# Glowfin game streaming (benflix_gamestream.py): asks Tower if the game may start, plays it, and saves on the way out
G=${GLOWFIN_GAME:?}
B=${GLOWFIN_BOX:-/run/glowfin}
KEEP=${GLOWFIN_KEEP:-/keep}
PLAYERS=${GLOWFIN_PLAYERS:-/players}
FILES=${GLOWFIN_FILES:-/glowfin}
umask 0002
{ read -r KIND; read -r ROM; } <"$FILES/games/$G"
STARTED=$(date +%s)
NAG=""

# Words over the game: show SECONDS "words" (0 takes them away again)
show() {
  [ -n "$NAG" ] && kill "$NAG" 2>/dev/null
  NAG=""
  [ "$1" -gt 0 ] 2>/dev/null || return
  timeout "$1" swaynag -y overlay -e top -f "Lexend Medium 24" -m "$2" -s "" \
    --background 14171Cff --text FFFFFFff --border 14171Cff --border-bottom 3CC8D2ff --border-bottom-size 4 \
    --button-background 14171Cff --button-border-size 0 --message-padding 28 >/dev/null 2>&1 &
  NAG=$!
}

leave() { swaymsg exit >/dev/null 2>&1; exit 0; }

# ---- May it start? No answer in 12 seconds (the helper is restarting) counts as yes
for f in go say close press; do rm -f "${B:?}/${G:?}.$f"; done
: >"$B/$G.ask"
for _ in $(seq 1 120); do [ -s "$B/$G.go" ] && break; sleep 0.1; done
if [ "$(head -1 "$B/$G.go" 2>/dev/null)" = no ]; then
  show 12 "$(sed -n 2p "$B/$G.go")"
  sleep 9
  leave
fi

# Change one line in a settings file: ini FILE SECTION KEY VALUE
ini() {
  awk -v s="[$2]" -v k="$3" -v v="$4" '
    function put() { if (here && !done) { print k " = " v; done = 1 } }
    /^\[/ { put(); here = ($0 == s) }
    here && index($0, k " =") == 1 { put(); next }
    { print }
    END { if (!done) { if (!here) print s; print k " = " v } }' "$1" >"$1.new" && mv "$1.new" "$1"
}

newest() { find "$1" -type f -name "$2" -printf '%T@ %p\n' 2>/dev/null | sort -rn | head -1 | cut -d' ' -f2-; }

# ---- Pick up where it was left, unless that is what went wrong last time (it closed within 45 seconds)
case "$KIND" in
  ps2) SPOT_DIR=$KEEP/ps2/states/$G; SPOT="*.resume.p2s" ;;
  *) SPOT_DIR=$KEEP/gc/states/$G; SPOT="*.state.auto" ;;
esac
STARTING=$SPOT_DIR/starting
mkdir -p "$SPOT_DIR"
RESUME=$(newest "$SPOT_DIR" "$SPOT")
if [ -n "$RESUME" ] && [ -e "$STARTING" ]; then
  mv -f "$RESUME" "$RESUME.didnt-open"
  RESUME=""
fi
: >"$STARTING"
(sleep 45; rm -f "${STARTING:?}") &

play_ps2() {
  local conf=$HOME/.config/PCSX2/inis/PCSX2.ini first app=$PLAYERS/pcsx2/AppRun
  mkdir -p "$(dirname "$conf")" "$KEEP/ps2/bios"
  cp "${GLOWFIN_PS2_INI:-/cfg/pcsx2/PCSX2.ini}" "$conf"
  # A PlayStation 2 start-up file is 4 MB. A US one first (model numbers ending in 1 or 2), else any. The player
  # writes small files next to it (the clock and language), so it works from a copy
  cp -n "${GLOWFIN_BIOS:-/bios}"/ps2/* "$KEEP/ps2/bios/" 2>/dev/null
  first=$(find "$KEEP/ps2/bios" -maxdepth 1 -type f -size +3900k -size -4200k -printf '%f\n' | sort |
    awk 'tolower($0) ~ /usa|[-_ ]us|[0-9]000[12]|[0-9]001[12]|39001|70012|77001|90001/ { print "0 " $0; next } { print "1 " $0 }' | sort -s -k1,1n | head -1 | cut -d' ' -f2-)
  ini "$conf" Folders Bios "$KEEP/ps2/bios"
  ini "$conf" Filenames BIOS "$first"
  ini "$conf" Folders MemoryCards "$KEEP/ps2/memcards"
  ini "$conf" Folders Savestates "$SPOT_DIR"
  ini "$conf" Folders GameSettings "$KEEP/ps2/gamesettings"
  ini "$conf" Folders Cache "$KEEP/ps2/cache"
  # Every game has its own memory card (one card is full after about ten games); slot 2 is the card they share
  ini "$conf" MemoryCards Slot1_Filename "Game $G.ps2"
  ini "$conf" MemoryCards Slot2_Filename Mcd001.ps2
  ini "$conf" UI ConfirmShutdown false
  ini "$conf" AutoUpdater CheckAtStartup false
  ini "$conf" EmuCore SaveStateOnShutdown true
  ini "$conf" EmuCore/Speedhacks vuThread true
  # Button delay: no finished pictures kept waiting
  ini "$conf" EmuCore/GS VsyncQueueSize 0
  ini "$conf" EmuCore/GS OsdScale 150
  ini "$conf" Hotkeys OpenPauseMenu "SDL-0/Back & SDL-0/Start"
  # Opening the player's download directly also works, it only takes some seconds longer
  if [ -x "$app" ]; then CMD=("$app"); else CMD=(/Applications/pcsx2-emu.AppImage --appimage-extract-and-run); fi
  CMD+=(-batch -fullscreen)
  [ -n "$RESUME" ] && CMD+=(-statefile "$RESUME")
  CMD+=(-- "$ROM")
}

play_gc() {
  local conf=$HOME/.config/retroarch/retroarch.cfg opts back=true
  [ -n "$RESUME" ] || back=false
  mkdir -p "$(dirname "$conf")"
  cat >"$conf" <<EOF
video_fullscreen = "true"
video_max_swapchain_images = "2"
video_frame_delay_auto = "true"
video_hard_sync = "true"
input_joypad_driver = "sdl2"
input_menu_toggle_gamepad_combo = "4"
menu_swap_ok_cancel_buttons = "true"
menu_show_quit_retroarch = "true"
quit_on_close_content = "1"
confirm_quit = "false"
config_save_on_exit = "false"
system_directory = "$PLAYERS/system"
assets_directory = "$PLAYERS/menu"
savefile_directory = "$KEEP/gc/saves"
savestate_directory = "$SPOT_DIR"
rgui_config_directory = "$KEEP/gc/config"
savestate_auto_save = "true"
savestate_auto_load = "$back"
savestate_file_compression = "true"
EOF
  # Twice as sharp as a real GameCube. The player writes its options the first time it runs; after that this is
  # changed once, so a choice made in its menu stays
  opts=$(find "$KEEP/gc/config" -name '*.opt' -exec grep -l '^dolphin_efb_scale' {} + 2>/dev/null | head -1)
  if [ -n "$opts" ] && [ ! -e "$KEEP/gc/config/sharper" ]; then
    sed -i 's/^dolphin_efb_scale = "x1 .*"/dolphin_efb_scale = "x2 (1280 x 1056)"/; s/^dolphin_efb_scale = "1"/dolphin_efb_scale = "2"/' "$opts"
    : >"$KEEP/gc/config/sharper"
  fi
  CMD=("$(command -v retroarch || find /Applications -iname 'retroarch*.AppImage' 2>/dev/null | head -1)" --fullscreen --config "$conf" -L "$PLAYERS/cores/dolphin_libretro.so" "$ROM")
}

# ---- When was a button last pressed? Sticks count when pushed well over, so a worn one doesn't look like playing.
# Triggers are left out: a controller's motion sensor uses the same numbers and never sits still.
watch_pads() {
  local dev seen=" " now=()
  # One kind of awk saves its input up instead of looking at it right away
  awk -W version 2>&1 </dev/null | grep -q mawk && now=(-W interactive)
  : >"$B/$G.press"
  while sleep 5; do
    for dev in "${GLOWFIN_INPUT:-/dev/input}"/event*; do
      [ -r "$dev" ] || continue
      case "$seen" in *" $dev "*) continue ;; esac
      seen="$seen$dev "
      stdbuf -oL od -An -v -t d2 -w24 "$dev" 2>/dev/null | awk "${now[@]}" -v f="$B/$G.press" '
        { v = $11 < 0 ? -$11 : $11 }
        ($9 == 1 && v) || ($9 == 3 && (($10 == 0 || $10 == 1 || $10 == 3 || $10 == 4) && v > 12000 || ($10 == 16 || $10 == 17) && v)) {
          t = systime(); if (t - last >= 5) { last = t; printf "" > f; close(f) } }' &
    done
  done
}

if [ "$KIND" = ps2 ]; then play_ps2; else play_gc; fi
watch_pads &
"${CMD[@]}" >"$HOME/player.log" 2>&1 &
PLAYER=$!
CLOSING=""
while kill -0 $PLAYER 2>/dev/null; do
  if [ -e "$B/$G.close" ]; then
    rm -f "${B:?}/${G:?}.close"
    show 10 "Saving your game..."
    pkill -TERM -x "pcsx2-qt|retroarch"
    CLOSING=$(date +%s)
  fi
  # A player that won't close is ended, so the screen never hangs
  [ -n "$CLOSING" ] && [ $(($(date +%s) - CLOSING)) -ge 20 ] && pkill -KILL -x "pcsx2-qt|retroarch"
  if [ -s "$B/$G.say" ]; then
    { read -r LONG; read -r WORDS; } <"$B/$G.say"
    rm -f "${B:?}/${G:?}.say"
    show "$LONG" "$WORDS"
  fi
  sleep 0.5
done
wait $PLAYER 2>/dev/null

# ---- "Close without saving" was picked, or it stopped by itself: an older spot must not come back over newer saves
RESUME=$(newest "$SPOT_DIR" "$SPOT")
if [ -n "$RESUME" ]; then
  if [ "$(stat -c %Y "$RESUME")" -lt "$STARTED" ]; then mv -f "$RESUME" "$RESUME.older"; else rm -f "${STARTING:?}"; fi
fi
leave
"""

BOX_FILES = {"setup.sh": SETUP_SH, "play.sh": PLAY_SH, "run.sh": RUN_SH}
