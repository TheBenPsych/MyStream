#!/usr/bin/env python3
"""
The "look at Jellyfin's own app" robot (Ben 2026-12-15: make Glowfin feel more like Jellyfin's TV app).

Installs nothing itself: the workflow puts the official Jellyfin for Android TV app on a pretend TV. This
script signs in to the public demo server, walks the everyday areas with the remote (Home, a title page,
the top bar, Search, Settings, the Movies grid, a show, its episode list and the player), pictures every step with a list
of what is on screen and where the highlight is, and films short clips of the highlight moving so the
movement can be measured frame by frame.

It only looks. It changes nothing in Glowfin and is never part of a pull request's checks.

Usage: jellyfin_look.py <results dir>
"""
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

OUT = sys.argv[1]
PKG = "org.jellyfin.androidtv"
SERVER = "https://demo.jellyfin.org/stable"
USER = "demo"
HOME_RX = r"Continue Watching|Next Up|My Media|Latest |Recently Added|Libraries"
os.makedirs(OUT, exist_ok=True)
shot_no = [0]
NOTES = {"steps": [], "focus": [], "films": []}
DEADLINE = time.time() + 35 * 60


def adb(*args, timeout=60):
    try:
        return subprocess.run(["adb", *args], capture_output=True, timeout=timeout).stdout
    except subprocess.TimeoutExpired:
        return b""


def sh(cmd, timeout=60):
    return adb("shell", cmd, timeout=timeout).decode("utf-8", "replace")


def log(msg):
    print(f"[look] {msg}", flush=True)
    NOTES["steps"].append(msg)
    with open(f"{OUT}/look.json", "w") as f:
        json.dump(NOTES, f, indent=1)


def dump():
    """The screen's list of things, or None when the screen never settles (a moving picture)"""
    for _ in range(3):
        out = sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; cat /sdcard/ui.xml", timeout=25)
        if "<hierarchy" in out:
            try:
                return ET.fromstring(out[out.index("<hierarchy"):])
            except ET.ParseError:
                pass
        time.sleep(1)
    return None


def nodes(root):
    return [] if root is None else list(root.iter("node"))


def said(n):
    return n.get("text") or n.get("content-desc") or ""


def texts(root):
    return [said(n) for n in nodes(root) if said(n)]


def bounds(n):
    return tuple(map(int, re.findall(r"\d+", n.get("bounds"))))


def find(root, pattern, clickable=False):
    rx = re.compile(pattern, re.I)
    for n in nodes(root):
        if rx.search(said(n)) and (not clickable or n.get("clickable") == "true" or n.get("focusable") == "true"):
            return n
    return None


def focused(root):
    found = None
    for n in nodes(root):
        if n.get("focused") == "true":
            found = n
    return found


def tap(n):
    a, b, c, e = bounds(n)
    sh(f"input tap {(a + c) // 2} {(b + e) // 2}")


def key(k, times=1, wait=1.0):
    for _ in range(times):
        sh(f"input keyevent KEYCODE_{k}")
        time.sleep(wait)


def shot(name):
    shot_no[0] += 1
    base = f"{OUT}/{shot_no[0]:03d}-{re.sub(r'[^a-z0-9]+', '-', name.lower()).strip('-')}"
    with open(base + ".png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))
    root = dump()
    f_node = focused(root)
    if root is not None:
        with open(base + ".txt", "w") as f:
            for n in nodes(root):
                mark = "*" if n.get("focused") == "true" else " "
                if said(n) or mark == "*" or n.get("class", "").endswith("EditText"):
                    kind = n.get("class", "").split(".")[-1]
                    f.write(f"{mark} {n.get('bounds')} {kind} {n.get('resource-id', '').split('/')[-1]} {said(n)}\n")
    NOTES["focus"].append({"shot": shot_no[0], "step": name, "box": f_node.get("bounds") if f_node is not None else None})
    log(f"{shot_no[0]:03d} {name}: focus {f_node.get('bounds') if f_node is not None else None} | " + " | ".join(texts(root))[:260])
    return root


def at_home(root):
    return root is not None and re.search(HOME_RX, " | ".join(texts(root)), re.I) is not None


def in_app():
    return PKG in sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'")


def launch():
    sh(f"monkey -p {PKG} -c android.intent.category.LEANBACK_LAUNCHER 1 >/dev/null 2>&1")
    time.sleep(8)


def sign_in():
    done = set()
    tries = 0
    for i in range(30):
        root = shot(f"signin-{i}")
        if at_home(root):
            return True
        if root is None:
            key("DPAD_CENTER", wait=3)
            continue
        if not in_app():
            launch()
            continue
        edits = [n for n in nodes(root) if n.get("class", "").endswith("EditText")]
        todo = [n for n in edits if (n.get("resource-id"), n.get("bounds")) not in done]
        if todo:
            n = todo[0]
            done.add((n.get("resource-id"), n.get("bounds")))
            what = (n.get("resource-id", "") + " " + said(n) + " " + (n.get("hint") or "")).lower()
            tap(n)
            time.sleep(1.5)
            if "pass" in what:
                log("password box: left empty")
            elif (n.get("text") or "").strip().lower() == USER.lower():
                log("the name box already has the name: left as it is")
            elif "user" in what or ("name" in what and "server" not in what):
                sh(f"input text '{USER}'")
            else:
                sh(f"input text '{SERVER}'")
            time.sleep(1)
            if len(todo) == 1:
                key("ENTER", wait=6)
            continue
        who = find(root, rf"^{USER}$") if find(root, r"Who.s watching") is not None else None
        if who is not None:
            # The name under a round picture on "Who's watching?": the picture above it is the button
            tries += 1
            x1, y1, x2, y2 = bounds(who)
            if tries % 3 == 1:
                log("pressing the picture above the name")
                sh(f"input tap {(x1 + x2) // 2} {max(y1 - 130, 0)}")
            elif tries % 3 == 2:
                log("walking to the picture with the arrows")
                key("DPAD_UP", 2, wait=0.5)
                key("DPAD_LEFT", 3, wait=0.5)
                key("DPAD_CENTER")
            else:
                log("pressing the name")
                tap(who)
            time.sleep(7)
            continue
        for rx in [r"^Use a password$", rf"^{USER}$", r"Enter server address|Add server|Enter.*address|manual", r"^(Sign in|Log in|Login|Connect|Continue|Next|OK|Accept|Allow|Got it|Done|Skip)$"]:
            n = find(root, rx)
            if n is not None:
                log(f"pressing {said(n)!r}")
                tap(n)
                time.sleep(6)
                break
        else:
            key("DPAD_CENTER", wait=4)
    return False


def go_home():
    for _ in range(6):
        if not in_app():
            launch()
        root = dump()
        if at_home(root):
            return True
        key("BACK", wait=2.5)
    return at_home(dump())


def film(name, keys, gap=0.9):
    """Films the screen while pressing keys, for measuring how the highlight moves"""
    path = f"/sdcard/{name}.mp4"
    limit = int(len(keys) * (gap + 0.8) + 4)
    rec = subprocess.Popen(["adb", "shell", f"screenrecord --time-limit {limit} --bit-rate 8000000 {path}"])
    time.sleep(1.5)
    script = "; ".join(f"input keyevent KEYCODE_{k}; sleep {gap}" for k in keys)
    sh(script, timeout=limit + 20)
    try:
        rec.wait(timeout=limit + 15)
    except subprocess.TimeoutExpired:
        rec.kill()
    time.sleep(1)
    adb("pull", path, f"{OUT}/film-{name}.mp4", timeout=120)
    NOTES["films"].append({"name": name, "keys": keys, "gap": gap})
    log(f"filmed {name}: {' '.join(keys)}")


def part(name, fn):
    if time.time() > DEADLINE:
        log(f"out of time before {name}")
        return
    try:
        log(f"== {name}")
        fn()
    except Exception as e:  # one area failing must not stop the others
        log(f"{name} stopped: {e!r}")
    go_home()


def home_rows():
    shot("home-0")
    for i in range(1, 6):
        key("DPAD_RIGHT")
        shot(f"home-right-{i}")
    key("DPAD_LEFT", 5, wait=0.6)
    for i in range(1, 5):
        key("DPAD_DOWN")
        shot(f"home-down-{i}")
    key("DPAD_RIGHT", 2)
    shot("home-lower-row-right-2")
    key("DPAD_LEFT", 2, wait=0.6)
    key("DPAD_UP", 4, wait=0.8)
    film("home-move", ["DPAD_RIGHT"] * 4 + ["DPAD_LEFT"] * 2 + ["DPAD_DOWN"] * 2 + ["DPAD_UP"] * 2)
    film("home-hold", ["DPAD_RIGHT"] * 8, gap=0.15)


def title_page():
    key("DPAD_DOWN", wait=1.2)
    key("DPAD_CENTER", wait=5)
    shot("title-0")
    for i in range(1, 5):
        key("DPAD_RIGHT")
        shot(f"title-right-{i}")
    key("DPAD_LEFT", 4, wait=0.6)
    for i in range(1, 4):
        key("DPAD_DOWN")
        shot(f"title-down-{i}")
    key("DPAD_UP", 3, wait=0.8)
    film("title-buttons", ["DPAD_RIGHT"] * 3 + ["DPAD_LEFT"] * 3 + ["DPAD_DOWN", "DPAD_UP"])
    film("title-back", ["BACK"], gap=2.5)


def top_bar():
    key("DPAD_UP", 4, wait=0.8)
    shot("topbar-0")
    for i in range(1, 6):
        key("DPAD_RIGHT")
        shot(f"topbar-right-{i}")
    key("DPAD_LEFT", 6, wait=0.6)
    shot("topbar-left-end")
    film("topbar-move", ["DPAD_RIGHT"] * 3 + ["DPAD_LEFT"] * 3 + ["DPAD_DOWN", "DPAD_UP"])


def search():
    key("DPAD_UP", 4, wait=0.8)
    root = dump()
    n = find(root, r"^Search")
    if n is None:
        log("no Search on the top bar")
        return
    tap(n)
    time.sleep(4)
    shot("search-0")
    sh("input text 'the'")
    time.sleep(5)
    shot("search-typed")
    key("DPAD_DOWN", 2)
    shot("search-results-down")
    key("DPAD_RIGHT", 2)
    shot("search-results-right")


SETTINGS_ROOT_RX = r"^Customi[sz]ation$"


def open_settings():
    """Settings is a small panel that opens from the cog at the top right. BACK closes it."""
    key("DPAD_UP", 5, wait=0.7)
    root = dump()
    n = find(root, r"^Preferences$|^Settings$")
    if n is None:
        log("no Settings on the top bar")
        return False
    tap(n)
    time.sleep(3.5)
    return find(dump(), SETTINGS_ROOT_RX) is not None


def settings():
    if not open_settings():
        shot("settings-not-open")
        return
    shot("settings-0")
    for i in range(1, 6):
        key("DPAD_DOWN", wait=0.8)
        shot(f"settings-down-{i}")
    key("DPAD_UP", 5, wait=0.5)
    film("settings-move", ["DPAD_DOWN"] * 3 + ["DPAD_UP"] * 3)
    film("settings-close-open", ["BACK"], gap=2.0)
    # Every group, opened fresh from Home so one wrong turn cannot spoil the next
    for idx, word in enumerate(["login", "customization", "screensaver", "playback", "crash-reporting", "about"]):
        if time.time() > DEADLINE:
            return
        go_home()
        if not open_settings():
            log(f"Settings did not open for {word}")
            continue
        key("DPAD_DOWN", idx, wait=0.6)
        if word == "customization":
            film("settings-enter-group", ["DPAD_CENTER", "BACK", "DPAD_CENTER"], gap=1.8)
        else:
            key("DPAD_CENTER", wait=3)
        shot(f"settings-{word}-0")
        for i in (1, 2, 3, 4, 5, 6):
            key("DPAD_DOWN", wait=0.7)
            if i % 2 == 0:
                shot(f"settings-{word}-down-{i}")
        deep = 2
        if word in ("customization", "playback"):
            key("DPAD_UP", 6, wait=0.4)
            key("DPAD_CENTER", wait=3)
            shot(f"settings-{word}-first-opened")
            key("DPAD_DOWN", 2, wait=0.7)
            shot(f"settings-{word}-first-opened-down-2")
            if word == "playback":
                film("settings-inner-list", ["DPAD_DOWN"] * 3 + ["DPAD_UP"] * 3)
            deep = 3
        # Exactly as many BACKs as pages opened: one more at Home would leave the app
        key("BACK", deep, wait=1.5)


def open_library(word):
    root = dump()
    n = find(root, rf"^{word}$")
    if n is None:
        for _ in range(4):
            key("DPAD_DOWN", wait=1.2)
            root = dump()
            n = find(root, rf"^{word}$")
            if n is not None:
                break
    if n is None:
        log(f"no {word} card on Home")
        return False
    tap(n)
    time.sleep(6)
    if at_home(dump()):
        key("DPAD_CENTER", wait=6)
    return not at_home(dump())


def season_episode_player():
    """Shows > the first show > Season 1 > an episode > Play: the episode list, an episode's page, the player."""
    if not open_library("Shows"):
        return
    key("DPAD_CENTER", wait=6)
    root = dump()
    if find(root, r"^Seasons$") is None and find(root, r"Play next up|Play all") is None:
        log("not on a show's page")
        shot("season-lost")
        return
    key("DPAD_DOWN", wait=1.2)
    shot("show-on-season-card")
    film("season-open", ["DPAD_CENTER"], gap=3.0)
    time.sleep(3)
    shot("season-0")
    for i in range(1, 6):
        key("DPAD_DOWN")
        shot(f"season-down-{i}")
    key("DPAD_RIGHT", 2)
    shot("season-right-2")
    key("DPAD_LEFT", 2, wait=0.6)
    film("season-move", ["DPAD_DOWN"] * 2 + ["DPAD_UP"] * 2 + ["DPAD_RIGHT"] * 2 + ["DPAD_LEFT"] * 2)
    key("DPAD_CENTER", wait=6)
    shot("episode-0")
    for i in range(1, 4):
        key("DPAD_RIGHT")
        shot(f"episode-right-{i}")
    key("DPAD_LEFT", 3, wait=0.6)
    for i in range(1, 3):
        key("DPAD_DOWN")
        shot(f"episode-down-{i}")
    key("DPAD_UP", 3, wait=0.8)
    root = dump()
    n = find(root, r"^(Play|Resume.*|Play from beginning)$")
    if n is None:
        log("no Play on this page")
        return
    log(f"playing with {said(n)!r}")
    key("DPAD_CENTER", wait=14)
    shot("player-0")
    key("DPAD_CENTER", wait=0.6)
    shot("player-controls")
    key("DPAD_CENTER", wait=0.8)
    key("DPAD_DOWN", wait=0.6)
    shot("player-controls-down")
    key("DPAD_RIGHT", wait=0.6)
    shot("player-controls-right")
    key("DPAD_RIGHT", wait=0.6)
    shot("player-controls-right-2")
    key("DPAD_CENTER", wait=1.5)
    shot("player-menu-opened")
    key("BACK", wait=1.5)
    film("player-controls-show", ["DPAD_CENTER", "DPAD_RIGHT", "DPAD_RIGHT", "DPAD_LEFT", "DPAD_DOWN", "DPAD_UP"], gap=0.9)
    time.sleep(6)
    shot("player-after-wait")
    key("BACK", 2, wait=2.0)
    shot("player-left")


def library(word, deep):
    if not open_library(word):
        return
    shot(f"{word}-grid-0")
    for i in range(1, 4):
        key("DPAD_RIGHT")
        shot(f"{word}-grid-right-{i}")
    for i in range(1, 4):
        key("DPAD_DOWN")
        shot(f"{word}-grid-down-{i}")
    film(f"{word}-grid-move", ["DPAD_RIGHT"] * 2 + ["DPAD_DOWN"] * 2 + ["DPAD_LEFT"] * 2 + ["DPAD_UP"] * 2)
    key("DPAD_UP", 6, wait=0.6)
    shot(f"{word}-grid-top")
    key("DPAD_DOWN", 2, wait=1.0)
    if not deep:
        return
    key("DPAD_CENTER", wait=6)
    shot(f"{word}-title-0")
    for i in range(1, 6):
        key("DPAD_DOWN")
        shot(f"{word}-title-down-{i}")
    key("DPAD_CENTER", wait=6)
    shot(f"{word}-title-opened")
    for i in range(1, 4):
        key("DPAD_DOWN")
        shot(f"{word}-opened-down-{i}")
    key("DPAD_RIGHT", 2)
    shot(f"{word}-opened-right-2")


def main():
    sh("settings put global window_animation_scale 1; settings put global transition_animation_scale 1; settings put global animator_duration_scale 1")
    log("version: " + sh(f"dumpsys package {PKG} | grep versionName").strip())
    launch()
    if not sign_in():
        log("never reached Home")
        shot("stuck")
        return 1
    time.sleep(4)
    todo = os.environ.get("JELLYFIN_LOOK_PARTS", "new").split(",")
    if "new" in todo or "all" in todo:
        part("settings", settings)
        part("season, episode, player", season_episode_player)
    if "all" in todo:
        part("home rows", home_rows)
        part("title page", title_page)
        part("top bar", top_bar)
        part("search", search)
        part("movies", lambda: library("Movies", False))
        part("shows", lambda: library("Shows", True))
    log("done")
    return 0


if __name__ == "__main__":
    sys.exit(main())
