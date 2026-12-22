#!/usr/bin/env python3
"""Tries out game streaming (benflix_gamestream.py) against a pretend streaming app, a pretend Docker and pretend
players, on any computer:  python3 server/tools/gamestream_check.py

It checks the list of games, starting, the rules (one game, movies first, nobody playing, screen gone), saving on the
way out, picking up again, and the scripts that run inside a game's box. Nothing on Tower is used."""

import http.server
import json
import os
import shutil
import socketserver
import struct
import subprocess
import sys
import tempfile
import threading
import time
import urllib.parse

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import benflix_gamestream as gs

TOP = tempfile.mkdtemp(prefix="gamestream-")
USER = "ben123"
passed = failed = 0


def ok(what, good, more=""):
    global passed, failed
    passed, failed = passed + bool(good), failed + (not good)
    print(f"{'  ok  ' if good else '  FAIL'}  {what}{'' if good else f'  {more}'}")


# ---- the pretend streaming app: the same questions and answers as Wolf's own (api/unix_socket_server.cpp)
def example(title, name, compositor=True):
    return {
        "title": title, "id": "77", "support_hdr": False, "icon_png_path": "x", "video_producer_buffer_caps": "caps", "h264_gst_pipeline": "vah264 A",
        "hevc_gst_pipeline": "qsvh265 A", "av1_gst_pipeline": "", "render_node": "/dev/dri/renderD129", "opus_gst_pipeline": "opus",
        "start_virtual_compositor": compositor, "start_audio_server": compositor, "runner": {"type": "docker", "name": name, "image": "i", "mounts": [], "env": [], "devices": [], "ports": [], "base_create_json": "{}"},
    }  # fmt: skip


class Wolf(http.server.BaseHTTPRequestHandler):
    apps = [example("Wolf UI", "Wolf-UI"), dict(example("Test ball", "x", False), id="78", runner={"type": "process", "run_cmd": "x"})]
    sessions, pending, listeners, calls = [], [], [], []

    def log_message(self, *a):
        pass

    def address_string(self):
        return "socket"

    def say(self, body, code=200):
        raw = json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def do_GET(self):
        path = self.path.removeprefix("/api/v1")
        if path == "/events":
            self.send_response(200)
            self.end_headers()
            Wolf.listeners.append(self.wfile)
            while self.wfile in Wolf.listeners:
                time.sleep(0.05)
            return
        self.say(
            {
                "/apps": {"success": True, "apps": Wolf.apps},
                "/profiles": {"success": True, "profiles": [{"id": "user", "name": "User", "apps": [example("Firefox", "WolfFirefox")]}]},
                "/sessions": {"success": True, "sessions": Wolf.sessions},
                "/clients": {"success": True, "clients": [{"client_id": "555"}]},
                "/pair/pending": {"success": True, "requests": Wolf.pending},
            }[path]
        )

    def do_POST(self):
        path = self.path.removeprefix("/api/v1")
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        Wolf.calls.append((path, body))
        if path == "/apps/add":
            assert int(body["id"]) < 2**31
            Wolf.apps.append(body)
        elif path == "/apps/delete":
            Wolf.apps[:] = [a for a in Wolf.apps if a["id"] != body["id"]]
        elif path == "/sessions/stop":
            Wolf.sessions.clear()
        self.say({"success": True})


class SocketServer(socketserver.ThreadingMixIn, socketserver.UnixStreamServer):
    daemon_threads = True


def news(kind, stream):
    for f in list(Wolf.listeners):
        f.write(f"event: wolf::core::events::{kind}\ndata: {json.dumps({'session_id': stream})}\n\n".encode())
        f.flush()


# ---- the pretend Docker and server tools
class Tools:
    cpu, up, started, boxes, posts = 20, True, "2026-12-22T20:00:00Z", {}, []

    @classmethod
    def cpu_busy(cls):
        return cls.cpu

    @classmethod
    def _docker(cls, method, path, timeout=30):
        if method == "POST":
            cls.posts.append(path)
            if "/stop" in path and path.startswith("/containers/box"):
                cls.boxes.clear()
            return None
        if path.startswith("/containers/json"):
            assert "Glowfin-" in urllib.parse.unquote(path)
            return [{"Id": f"box{g}", "Names": [f"/Glowfin-{g}_555"]} for g in cls.boxes]
        return {"State": {"Running": cls.up, "StartedAt": cls.started}}


sessions = []


def jellyfin(method, path, token=None):
    if path.startswith("/Users/"):
        return 200, b'{"Name": "Dad"}', ""
    if "604800" in path:
        return 200, json.dumps([{"RemoteEndPoint": "192.168.1.50", "DeviceName": "Living room TV"}]).encode(), ""
    return 200, json.dumps(sessions).encode(), ""


def movie(converting):
    return {"NowPlayingItem": {"Name": "x"}, "PlayState": {"IsPaused": False}, "TranscodingInfo": {"IsVideoDirect": not converting}}


GAMES = {
    "consoles": [
        {"name": "PlayStation 2", "slug": "ps2", "games": [{"id": 11, "name": "Ratchet & Clank: Going Commando"}, {"id": 12, "name": "Ben's \"Best\" 7/8: A?"}, {"id": 13, "name": "Gone"}]},
        {"name": "GameCube", "slug": "ngc", "games": [{"id": 21, "name": "Two Discs"}, {"id": 22, "name": "ratchet & clank - going commando"}]},
        {"name": "Super Nintendo", "slug": "snes", "games": [{"id": 31, "name": "Not streamed"}]},
    ]
}


def file_of(gid):
    if gid == 13:
        raise OSError("missing")
    if gid == 21:
        return "/ROMs/ngc/Two/d1.iso", ["/ROMs/ngc/Two/d1.iso", "/ROMs/ngc/Two/d2.iso"]
    return f"/ROMs/ps2/It's a game ({gid}).iso", []


def no_cover(gid):
    raise OSError("no cover")


def setup():
    for name in ("STATE_DIR", "SAVES", "RUN"):
        path = os.path.join(TOP, name.lower())
        os.makedirs(path)
        setattr(gs, name, path)
    gs.READY = os.path.join(TOP, "ready")
    gs.THREADS = os.path.join(TOP, "threads")
    with open(gs.THREADS, "w") as f:
        f.write("2,3,4,5\n")
    os.makedirs(os.path.join(gs.SAVES, "from-test", "ps2", "memcards"))
    with open(os.path.join(gs.SAVES, "from-test", "ps2", "memcards", "Mcd001.ps2"), "w") as f:
        f.write("card")
    gs._tools, gs._jellyfin, gs._admin = Tools, jellyfin, lambda: ("token", USER)
    gs._games, gs._file_of, gs._cover, gs._graphics = lambda: GAMES, file_of, no_cover, lambda: 12
    gs.log = lambda text: None
    server = SocketServer(os.path.join(gs.RUN, "wolf.sock"), Wolf)
    threading.Thread(target=server.serve_forever, daemon=True).start()


def box_said(gid, kind):
    try:
        with open(gs._box_file(gid, kind)) as f:
            return f.read()
    except OSError:
        return None


def ask(gid):
    """A game's box starts and asks"""
    with open(gs._box_file(gid, "ask"), "w"):
        pass
    Tools.boxes[gid] = 1
    gs.tick()
    return box_said(gid, "go")


def later(seconds):
    """Pretends that much time went by in the game being played"""
    n = gs._now
    n["started"] -= seconds
    for k in ("busy_since", "ended"):
        if n[k]:
            n[k] -= seconds
    if n["warned"]:
        n["warned"] = (n["warned"][0], n["warned"][1] - seconds)
    n["looked"] = n["ruled"] = 0
    press = gs._box_file(n["id"], "press")
    if os.path.exists(press):
        t = os.path.getmtime(press) - seconds
        os.utime(press, (t, t))


def pressed(gid):
    with open(gs._box_file(gid, "press"), "w"):
        pass


def gone(gid):
    Tools.boxes.pop(gid, None)
    if gs._now:
        gs._now["looked"] = 0
        gs._now["started"] = min(gs._now["started"], time.time() - 6)
    gs.tick()


def the_list():
    print("\nThe list of games")
    c = gs.card()
    ok("not set up: the page shows the command", c["level"] == "off" and c["copy"].startswith("true; curl") and c["copy"].endswith("; true"), c)
    ok("not set up: nothing runs", gs.tick() == 5 and not Wolf.calls)
    with open(gs.READY, "w") as f:
        f.write("ready")
    gs.tick()
    mine = {a["runner"].get("name"): a for a in Wolf.apps}
    ok("only the games are left, the streaming app's own are gone", sorted(mine) == ["Glowfin-11", "Glowfin-12", "Glowfin-21", "Glowfin-22"], sorted(mine))
    titles = [mine[k]["title"] for k in sorted(mine)]
    ok("names are safe for a folder and never the same twice", titles == ["Ratchet & Clank - Going Commando", "Ben's Best 7 8 - A", "Two Discs", "ratchet & clank - going commando (GameCube)"], titles)
    a = mine["Glowfin-11"]
    host = json.loads(a["runner"]["base_create_json"])["HostConfig"]
    ok("4 threads, 8 GB, last in line for the processor", (host["CpusetCpus"], host["Memory"], host["CpuShares"]) == ("2,3,4,5", 8 << 30, 256), host)
    ok("the Arc card's own picture settings", (a["render_node"], a["hevc_gst_pipeline"]) == ("/dev/dri/renderD129", "qsvh265 A"))
    ok("every folder it gets has exactly one name on each side", all(m.count(":") == 2 for m in a["runner"]["mounts"]), a["runner"]["mounts"])
    ok("games and BIOS files can only be read", {"/mnt/user/Homelab/Games/roms:/ROMs:ro", "/mnt/user/Homelab/Games/bios:/bios:ro"} <= set(a["runner"]["mounts"]))
    ok("its saves are this person's", f"/mnt/user/Homelab/Games/saves/.glowfin-stream/{USER}:/keep:rw" in a["runner"]["mounts"])
    ok("the test's memory card came along", os.path.exists(os.path.join(gs.SAVES, USER, "ps2/memcards/Mcd001.ps2")))
    with open(os.path.join(gs.STATE_DIR, "files/games/21")) as f:
        ok("two discs open through a list", f.read() == "gc\n/glowfin/games/21.m3u\n")
    with open(os.path.join(gs.STATE_DIR, "listed")) as f:
        ok("the setup command can see it is done", f.read().split() == [Tools.started, "4"])
    Wolf.calls.clear()
    gs._synced["at"] = gs._seen["idle_look"] = 0
    gs.tick()
    ok("looking again changes nothing", not Wolf.calls, Wolf.calls)
    # The streaming app restarted: it kept the games but gave them new numbers
    Tools.started = "2026-12-22T21:00:00Z"
    for i, x in enumerate(Wolf.apps):
        x["id"] = str(9000 + i)
    gs._seen["idle_look"] = 0
    gs.tick()
    ok("a restart of the streaming app keeps the games", not Wolf.calls, Wolf.calls)
    GAMES["consoles"][0]["games"].pop(1)
    gs._synced["at"] = gs._seen["idle_look"] = 0
    gs.tick()
    ok("a deleted game leaves the list, and only that", [p for p, _ in Wolf.calls] == ["/apps/delete"], Wolf.calls)
    c = gs.card()
    ok("the page says how many are ready", c["headline"] == "Nobody is streaming a game" and c["reason"] == "3 games ready to stream.", c["reason"])


def the_rules():
    print("\nThe rules")
    app = next(a["id"] for a in Wolf.apps if a["runner"]["name"] == "Glowfin-11")
    Wolf.sessions[:] = [{"app_id": app, "client_id": "555", "client_ip": "192.168.1.50"}]
    ok("a game may start", ask(11) == "ok\n" and gs.playing())
    threading.Thread(target=gs._listen, daemon=True).start()
    gs.tick()
    c = gs.card()
    ok("the page says who, what, where and how long", c["headline"] == "Dad is streaming a game" and c["reason"] == "Ratchet & Clank - Going Commando · Living room TV · 1 minute", c["reason"])
    ok("a second game has to wait", (ask(21) or "").startswith("no\nSomeone is already playing"))
    Tools.boxes.pop(21)
    ok("and the first one is still the one playing", gs._now["id"] == 11)
    pressed(11)
    later(590)
    gs.tick()
    ok("9 minutes 50 without a button: nothing yet", box_said(11, "say") is None and gs._now["warned"] is None)
    later(20)
    gs.tick()
    ok("10 minutes: it asks if you are still playing", (box_said(11, "say") or "").startswith("30\nStill playing?"))
    pressed(11)
    later(5)
    gs.tick()
    ok("a button takes the question away", box_said(11, "say") == "0\n-\n" and not gs._now["ended"])
    later(700)
    gs.tick()
    later(31)
    gs.tick()
    ok("still nothing: save and close", box_said(11, "close") and gs._now["ended"])
    ok("the page says it is saving", "Saving" in gs.card()["reason"] and not gs.card()["acts"])
    gone(11)
    last = gs._state["log"][-1]
    ok("it is written down with the reason", not gs.playing() and "10 minutes" in last["why"] and last["device"] == "Living room TV", last)
    ok("the notes to that game are cleaned up", not [f for f in os.listdir(os.path.join(gs.RUN, "box")) if f.startswith("11.")])

    sessions[:] = [movie(True)] * 3
    ok("3 movies converting: a game has to wait", BUSY in (ask(11) or "") and not gs.playing())
    sessions[:] = [movie(True)] * 2 + [movie(False)] * 4
    ok("2 converting and 4 playing as they are: fine", ask(11) == "ok\n")
    Tools.cpu = 95
    pressed(11)
    later(1)
    gs.tick()
    ok("the processor is full: not at once", box_said(11, "say") is None)
    later(61)
    pressed(11)
    gs.tick()
    ok("full for a minute: a 30 second warning", (box_said(11, "say") or "").startswith("30\nSaving your game"), box_said(11, "say"))
    Tools.cpu = 30
    later(5)
    gs.tick()
    ok("room again: the warning goes away", box_said(11, "say") == "0\n-\n" and not gs._now["ended"])
    Tools.cpu = 95
    for wait in (1, 61, 31):
        later(wait)
        pressed(11)
        gs.tick()
    ok("full for good: save and close", gs._now["ended"] and "movies" in gs._now["why"], gs._now)
    later(31)
    gs.tick()
    ok("a game that won't close is ended", ("/sessions/stop", {"session_id": "555"}) in Wolf.calls and any("/containers/box11/stop" in p for p in Tools.posts))
    gone(11)
    ok("a busy processor also stops a new game", BUSY in (ask(11) or ""))
    ok("unless that rule is off", gs.card_do("wins:off") and ask(11) == "ok\n")
    later(120)
    pressed(11)
    gs.tick()
    ok("and then movies don't close it", not gs._now["warned"] and not gs._now["ended"])
    gs.card_do("wins:on")
    Tools.cpu = 20
    sessions.clear()
    Wolf.sessions[:] = [{"app_id": app, "client_id": "555", "client_ip": "192.168.1.50"}]
    later(1)
    gs.tick()

    news("PauseStreamEvent", 555)
    time.sleep(0.3)
    ok("the TV went away: it is noticed", "555" in gs._away, gs._away)
    news("ResumeStreamEvent", 555)
    time.sleep(0.3)
    ok("it came back: all good", not gs._away)
    news("PauseStreamEvent", 555)
    time.sleep(0.3)
    gs._away["555"] -= 181
    pressed(11)
    later(1)
    gs.tick()
    ok("away for 3 minutes: save and close", gs._now["ended"] and "screen" in gs._now["why"])
    gone(11)

    ask(11)
    gs._now = None  # the helper restarted
    gs._seen["idle_look"] = 0
    gs.tick()
    ok("a restarted helper picks the game up again", gs.playing() and gs._now["name"] == "Ratchet & Clank - Going Commando")
    ok("Save and stop it", gs.card_do("stop").startswith("Saving") and box_said(11, "close"))
    gone(11)
    ok("the last games are on the page", any(r.get("head") == "Last played" for r in gs.card()["rows"]))

    Wolf.pending[:] = [{"pair_secret": "ABC123", "client_ip": "192.168.1.77"}]
    rows = [r for r in gs.card()["rows"] if "wants to connect" in r["t"]]
    ok("a new screen's PIN page is on the page", rows and rows[0]["s"].count("/pin/#ABC123") == 1, rows)
    Wolf.pending.clear()

    ask(11)
    said = gs.card_do("off")
    ok("off in the middle of a game saves it first", said.startswith("Saving") and wait_for(gs._box_file(11, "close")) and not any("glowfin-stream/stop" in p for p in Tools.posts))
    gone(11)
    time.sleep(2.5)
    ok("then the streaming app stops, and stays off after a restart", any("glowfin-stream/stop" in p for p in Tools.posts) and os.path.exists(os.path.join(gs.STATE_DIR, "off")))
    ok("the page says off", gs.card()["headline"] == "Game streaming is off" and gs.tick() == 5)
    gs.card_do("on")
    ok("on again", any("glowfin-stream/start" in p for p in Tools.posts) and not os.path.exists(os.path.join(gs.STATE_DIR, "off")))
    Tools.up = False
    ok("a streaming app that fell over shows red with a button", gs.card()["level"] == "bad" and gs.card()["acts"][0]["do"] == "on")
    Tools.up = True
    ok("every card row has what the TV, phone and browser draw", all({"light", "t", "s"} <= set(r) for r in gs.card()["rows"]))


# ---- a game's box, with a pretend player that saves when it is told to close, like the real ones
PLAYER = r"""#!/usr/bin/env python3
import os, signal, sys, time, ctypes
ctypes.CDLL(None).prctl(15, b"%(name)s", 0, 0, 0)
open(os.environ["HOME"] + "/ran", "a").write("\x1f".join(sys.argv[1:]) + "\n")
def bye(*a):
    if not os.path.exists(os.environ["HOME"] + "/nosave"):
        open(%(spot)s, "w").write("spot")
    sys.exit(0)
signal.signal(signal.SIGTERM, bye)
end = time.time() + float(open(os.environ["HOME"] + "/long").read())
while time.time() < end: time.sleep(0.05)
"""


def run_box(kind, long=60.0, during=None, answer="ok\n"):
    home = os.path.join(TOP, "home")
    b = os.path.join(TOP, "b")
    os.makedirs(home, exist_ok=True)
    os.makedirs(b, exist_ok=True)
    with open(os.path.join(home, "long"), "w") as f:
        f.write(str(long))
    env = dict(
        os.environ, HOME=home, GLOWFIN_GAME="7", GLOWFIN_BOX=b, GLOWFIN_KEEP=os.path.join(TOP, "keep"), GLOWFIN_PLAYERS=os.path.join(TOP, "players"), GLOWFIN_FILES=os.path.join(TOP, "files"),
        GLOWFIN_INPUT=os.path.join(TOP, "input"), GLOWFIN_BIOS=os.path.join(TOP, "bios"), GLOWFIN_PS2_INI=os.path.join(TOP, "PCSX2.ini"), PATH=os.path.join(TOP, "bin") + ":" + os.environ["PATH"],
    )  # fmt: skip
    with open(os.path.join(TOP, "files/games/7"), "w") as f:
        f.write(f"{kind}\n/ROMs/{kind}/It's a \"game\" (USA).iso\n")
    p = subprocess.Popen(["bash", os.path.join(TOP, "files/run.sh")], env=env, start_new_session=True)
    for _ in range(50):
        if os.path.exists(b + "/7.ask"):
            break
        time.sleep(0.05)
    os.remove(b + "/7.ask")  # the helper takes the question away before it answers
    with open(b + "/7.go", "w") as f:
        f.write(answer)
    if during:
        during(b, p)
    try:
        code = p.wait(40)
    except subprocess.TimeoutExpired:
        code = "stuck"
    subprocess.run(["pkill", "-s", str(p.pid)], check=False)  # Docker ends everything left in a box
    try:
        with open(home + "/ran") as f:
            ran = f.read().splitlines()
        os.remove(home + "/ran")
    except OSError:
        ran = []
    return code, ran


def wait_for(path, seconds=8):
    end = time.time() + seconds
    while time.time() < end:
        if os.path.exists(path):
            return True
        time.sleep(0.05)
    return False


def close_it(b, p):
    wait_for(os.path.join(TOP, "home/ran"))
    time.sleep(1.1)
    with open(b + "/7.close", "w") as f:
        f.write("please\n")


def ini_value(section, key):
    here = False
    with open(os.path.join(TOP, "home/.config/PCSX2/inis/PCSX2.ini")) as f:
        lines = f.read().splitlines()
    for line in lines:
        if line.startswith("["):
            here = line.strip() == f"[{section}]"
        elif here and line.startswith(key + " ="):
            return line.split("=", 1)[1].strip()
    return None


def the_box():
    print("\nInside a game's box")
    for d in ("files/games", "bin", "input", "bios/ps2", "players/pcsx2", "players/cores"):
        os.makedirs(os.path.join(TOP, d))
    for name, text in gs.BOX_FILES.items():
        with open(os.path.join(TOP, "files", name), "w") as f:
            f.write(text)
        ok(f"{name} has no typing mistakes", subprocess.run(["bash", "-n", os.path.join(TOP, "files", name)], check=False).returncode == 0)
    with open(os.path.join(TOP, "PCSX2.ini"), "w") as f:
        f.write("[UI]\nConfirmShutdown = true\n[Folders]\nBios = ../../bioses\nMemoryCards = memcards\n[EmuCore]\nSaveStateOnShutdown = false\n[EmuCore/GS]\nVsyncQueueSize = 2\n[Filenames]\nBIOS = \n[MemoryCards]\nSlot1_Filename = Mcd001.ps2\n")
    for name in ("SCPH-50009 jp.bin", "ps2-0230a-usa.bin", "small.bin"):
        with open(os.path.join(TOP, "bios/ps2", name), "wb") as f:
            f.truncate(4 << 20 if name != "small.bin" else 100)
    keep = os.path.join(TOP, "keep")
    spots = {"pcsx2-qt": f'"{keep}/ps2/states/7/SLUS-1 (AA).resume.p2s"', "retroarch": f'"{keep}/gc/states/7/game.state.auto"'}
    for name, where in (("pcsx2-qt", "players/pcsx2/AppRun"), ("retroarch", "bin/retroarch"), ("swaymsg", "bin/swaymsg"), ("swaynag", "bin/swaynag")):
        path = os.path.join(TOP, where)
        with open(path, "w") as f:
            f.write(PLAYER % {"name": name, "spot": spots[name]} if name in spots else f'#!/bin/bash\necho "$@" >>"{TOP}/{name}.said"\n')
        os.chmod(path, 0o755)

    def said(name):
        try:
            with open(f"{TOP}/{name}.said") as f:
                out = f.read()
            os.remove(f"{TOP}/{name}.said")
            return out
        except OSError:
            return ""

    spot = f"{keep}/ps2/states/7/SLUS-1 (AA).resume.p2s"
    code, ran = run_box("ps2", during=close_it)
    args = ran[0].split("\x1f") if ran else []
    ok("a PlayStation 2 game opens with its whole name", args[-2:] == ["--", '/ROMs/ps2/It\'s a "game" (USA).iso'] and "-statefile" not in args, args)
    ok("Save and close: it saved, and the box ended", code == 0 and os.path.exists(spot), code)
    ok("the screen said so, and closed", "Saving your game" in said("swaynag") and "exit" in said("swaymsg"))
    want = {
        ("EmuCore", "SaveStateOnShutdown"): "true", ("EmuCore/GS", "VsyncQueueSize"): "0", ("UI", "ConfirmShutdown"): "false", ("MemoryCards", "Slot1_Filename"): "Game 7.ps2",
        ("Folders", "MemoryCards"): f"{keep}/ps2/memcards", ("Folders", "Savestates"): f"{keep}/ps2/states/7", ("Filenames", "BIOS"): "ps2-0230a-usa.bin", ("Hotkeys", "OpenPauseMenu"): "SDL-0/Back & SDL-0/Start",
    }  # fmt: skip
    wrong = {k: ini_value(*k) for k, v in want.items() if ini_value(*k) != v}
    ok("its settings are right, with the US start-up file", not wrong, wrong)

    def by_docker(b, p):
        wait_for(os.path.join(TOP, "home/ran"))
        time.sleep(1.1)
        subprocess.run(["pkill", "-TERM", "-x", "-s", str(p.pid), "pcsx2-qt|retroarch"], check=False)

    code, ran = run_box("ps2", during=by_docker)
    ok("next time it opens where it was left", ran and f"-statefile\x1f{spot}" in ran[0], ran)
    ok("leaving from Moonlight's menu saves too", code == 0 and time.time() - os.path.getmtime(spot) < 10)
    time.sleep(1.1)
    code, ran = run_box("ps2", long=1.5)
    ok("closed without saving: the older spot is put away", not os.path.exists(spot) and os.path.exists(spot + ".older"))
    with open(spot, "w") as f:
        f.write("broken")
    code, ran = run_box("ps2", during=close_it)
    ok("a spot that wouldn't open last time isn't tried again", ran and "-statefile" not in ran[0] and os.path.exists(spot + ".didnt-open"), ran)
    code, ran = run_box("ps2", answer="no\nYour Glowfin server is busy.\n")
    ok("not allowed: the words show, no game opens", code == 0 and not ran and "server is busy" in said("swaynag"), ran)

    os.makedirs(f"{keep}/gc/config/dolphin-emu", exist_ok=True)
    with open(f"{keep}/gc/config/dolphin-emu/dolphin-emu.opt", "w") as f:
        f.write('dolphin_efb_scale = "x1 (640 x 528)"\ndolphin_other = "1"\n')
    code, ran = run_box("wii", during=close_it)
    with open(f"{keep}/gc/config/dolphin-emu/dolphin-emu.opt") as f:
        ok("GameCube games get twice as sharp", f.read() == 'dolphin_efb_scale = "x2 (1280 x 1056)"\ndolphin_other = "1"\n')
    code, ran2 = run_box("gc", during=close_it)
    with open(os.path.join(TOP, "home/.config/retroarch/retroarch.cfg")) as f:
        cfg = f.read()
    ok("GameCube and Wii save, close and pick up too", ran and ran2 and code == 0 and 'savestate_auto_load = "true"' in cfg and os.path.exists(f"{keep}/gc/states/7/game.state.auto"), (ran, ran2, code))

    # Buttons, from a pretend controller (the real one is a device file with the same 24 bytes per event)
    pad = os.path.join(TOP, "input/event5")
    os.mkfifo(pad)
    seen = {}

    def press(b, p):
        wait_for(b + "/7.press")
        with open(pad, "wb", buffering=0) as f:

            def send(kind, code, value):
                before = os.stat(b + "/7.press").st_mtime_ns
                f.write(struct.pack("=qqHHi", 1, 2, kind, code, value))
                time.sleep(1)
                return os.stat(b + "/7.press").st_mtime_ns != before

            seen["resting stick"] = send(3, 0, 900)
            seen["motion sensor"] = send(3, 2, 8192)
            seen["let go"] = send(1, 304, 0)
            seen["button"] = send(1, 304, 1)
            time.sleep(5)
            seen["stick left"] = send(3, 0, -30000)
        close_it(b, p)

    run_box("ps2", during=press)
    ok("buttons and sticks count as playing, a resting stick doesn't", seen == {"resting stick": False, "motion sensor": False, "let go": False, "button": True, "stick left": True}, seen)


BUSY = gs.BUSY_WORDS
if __name__ == "__main__":
    try:
        setup()
        the_list()
        the_rules()
        the_box()
    finally:
        shutil.rmtree(TOP, ignore_errors=True)
    print(f"\n{passed} fine, {failed} wrong")
    sys.exit(1 if failed else 0)
