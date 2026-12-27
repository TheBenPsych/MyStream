#!/usr/bin/env python3
"""
Benflix audit robot. Drives the app on an emulator with adb (like a person with a remote or a finger),
takes a screenshot of every screen, checks every button can be reached with the D-pad (TV),
times how long screens take to load, then does a random "monkey" stress test and collects any crashes.

Usage: drive.py <tv|phone> <package> <results dir>
Server: the public Jellyfin demo server (no password), so no private server is needed.
"""
import json
import signal
import os
import re
import subprocess
import sys
import time
import urllib.request
import xml.etree.ElementTree as ET

MODE, PKG, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
# SMOKE=1: the quick check that runs on every pull request. Signs in, opens every tab, a details page and
# the player, then fails if the app crashed, or if the player opened but the picture never moved or no
# sound played (Ben 2026-12-07, after 1.0.790's black screen passed this check). Skips the slow button sweep
# and the random stress test.
SMOKE = os.environ.get("SMOKE") == "1"
# SHELF=<file>: the tricky-video shelf (Ben 2026-12-08, W3). Signs in to the robot's own Jellyfin, then plays each
# clip in the file (10-bit, AV1, HDR, styled subtitles, surround, TrueHD, two languages) and checks the picture moves.
SHELF = os.environ.get("SHELF")
SERVER = os.environ.get("AUDIT_SERVER", "https://demo.jellyfin.org/stable")
USER = os.environ.get("AUDIT_USER", "demo")
os.makedirs(OUT, exist_ok=True)
# keep the report of an earlier try (when the emulator crashed and was started again)
if os.path.exists(f"{OUT}/report.json"):
    n = len([f for f in os.listdir(OUT) if f.startswith("report-try")]) + 1
    os.rename(f"{OUT}/report.json", f"{OUT}/report-try{n}.json")
REPORT = {"mode": MODE, "steps": [], "timings": {}, "unreachable": {}, "problems": []}
shot_no = [0]
DEADLINE = time.time() + (20 if SHELF else 12 if SMOKE else 36) * 60


def out_of_time():
    return time.time() > DEADLINE


def adb(*args, check=False, timeout=60):
    try:
        r = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
        return r.stdout.decode("utf-8", "replace")
    except subprocess.TimeoutExpired:
        return ""


def reconnect():
    """adb sometimes loses the emulator; get it back"""
    state = subprocess.run(["adb", "get-state"], capture_output=True, text=True).stdout.strip()
    if state == "device":
        return
    print(f"[{MODE}] adb lost the device ({state!r}), reconnecting", flush=True)
    REPORT.setdefault("adb_reconnects", 0)
    REPORT["adb_reconnects"] += 1
    subprocess.run(["adb", "reconnect"], capture_output=True, timeout=30)
    time.sleep(3)
    if subprocess.run(["adb", "get-state"], capture_output=True, text=True).stdout.strip() != "device":
        subprocess.run(["adb", "kill-server"], capture_output=True, timeout=30)
        subprocess.run(["adb", "start-server"], capture_output=True, timeout=30)
        subprocess.run(["adb", "wait-for-device"], capture_output=True, timeout=120)


def sh(cmd, timeout=60):
    return adb("shell", cmd, timeout=timeout)


def save_report():
    with open(f"{OUT}/report.json", "w") as f:
        json.dump(REPORT, f, indent=1)


def log(msg):
    print(f"[{MODE}] {msg}", flush=True)
    REPORT["steps"].append(msg)
    if len(REPORT["steps"]) % 5 == 0:
        save_report()


# text that only shows once you are on the home screen (Benflix rows, or plain Wholphin's rows)
HOME_RE = r"^Good (morning|afternoon|evening)|^Happy |^Merry |^Live TV$|Continue watching|Keep watching|^Home$"
PKG_LABEL = re.compile(r"Glowfin|Benflix|MyStream", re.I)
SYSTEM_POPUPS = re.compile(r"isn't responding|keeps stopping|has stopped")


def dump(dismiss=True):
    """Returns the screen's UI tree, or None when the screen never settled"""
    for attempt in range(3):
        if attempt:
            reconnect()
        out = sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; cat /sdcard/ui.xml", timeout=20)
        if "<hierarchy" in out:
            try:
                root = ET.fromstring(out[out.index("<?xml") if "<?xml" in out else out.index("<hierarchy"):])
            except ET.ParseError:
                root = None
            if root is not None and dismiss:
                popup = [n.get("text") or "" for n in root.iter("node") if SYSTEM_POPUPS.search(n.get("text") or "")]
                if popup:
                    if PKG_LABEL.search(popup[0]):
                        REPORT["problems"].append({"type": "system popup", "text": popup[0]})
                    for n in root.iter("node"):
                        if (n.get("text") or "") in ("Wait", "Close app", "OK"):
                            tap(n)
                            time.sleep(2)
                            break
                    continue
            if root is not None:
                LAST_ROOT[0] = root
                return root
        time.sleep(1)
    return None


def nodes(root):
    return [] if root is None else list(root.iter("node"))


def texts(root):
    return [n.get("text") or n.get("content-desc") or "" for n in nodes(root)]


def find(root, pattern):
    rx = re.compile(pattern, re.I)
    for n in nodes(root):
        if rx.search(n.get("text") or "") or rx.search(n.get("content-desc") or ""):
            return n
    return None


def find_all(root, pattern):
    rx = re.compile(pattern, re.I)
    return [n for n in nodes(root) if rx.search(n.get("text") or "") or rx.search(n.get("content-desc") or "")]


def center(n):
    a, b, c, d = map(int, re.findall(r"\d+", n.get("bounds")))
    return (a + c) // 2, (b + d) // 2


def shot(name):
    shot_no[0] += 1
    base = f"{OUT}/{shot_no[0]:03d}-{re.sub(r'[^a-z0-9]+', '-', name.lower()).strip('-')}"
    with open(base + ".png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
    root = dump()
    if root is not None:
        with open(base + ".txt", "w") as f:
            for n in nodes(root):
                t = n.get("text") or n.get("content-desc")
                if t or n.get("focused") == "true":
                    f.write(f"{'*' if n.get('focused') == 'true' else ' '} {n.get('bounds')} {t}\n")
    check_crash(name)
    log(f"screen {name}: " + " | ".join(t for t in texts(root) if t)[:300])
    return root


def key(k, times=1, wait=0.35):
    for _ in range(times):
        sh(f"input keyevent {k}")
        time.sleep(wait)


LAST_ROOT = [None]


def bounds(n):
    return tuple(map(int, re.findall(r"\d+", n.get("bounds"))))


def resolve(n):
    """The button a label belongs to: the thing itself, the smallest button around it, or the closest button"""
    def actionable(c):
        return c.get("clickable") == "true" or c.get("focusable") == "true"

    if actionable(n) or LAST_ROOT[0] is None:
        return n
    x, y = center(n)
    best = None
    for c in nodes(LAST_ROOT[0]):
        if not actionable(c):
            continue
        a, b, cc, d = bounds(c)
        if a <= x <= cc and b <= y <= d:
            dist = -1e9 + (cc - a) * (d - b)  # containing: prefer the smallest
        else:
            cx, cy = (a + cc) / 2, (b + d) / 2
            dist = ((cx - x) ** 2 + (cy - y) ** 2) ** 0.5
            if dist > 250:
                continue
        if best is None or dist < best[0]:
            best = (dist, c)
    return best[1] if best is not None else n


def touch_tap(n):
    target = resolve(n)
    x, y = center(target)
    sh(f"input tap {x} {y}")


def focused_node(root):
    found = None
    for n in nodes(root):
        if n.get("focused") == "true":
            found = n  # deepest wins
    return found


def contains(outer, inner):
    a, b, c, d = bounds(outer)
    x, y = center(inner)
    return a <= x <= c and b <= y <= d


def label_under(tile, label):
    """True if the label sits just below the tile (Who's watching shows the name under the picture)"""
    a, b, c, d = bounds(tile)
    x, y = center(label)
    return a <= x <= c and d <= y <= d + 120


def tap(n):
    """Phone: a finger tap. TV: walk the focus to it with the D-pad, then press OK"""
    if MODE != "tv":
        touch_tap(n)
        return
    label = n.get("text") or n.get("content-desc") or ""
    words, n = n, resolve(n)
    # A name under a picture belongs to the lit picture; words inside their own button (a list row) never do. Without
    # this, asking for Spanish pressed OK on English, the row above it.
    under = not contains(n, words) or n is words
    tx, ty = center(n)
    for _ in range(30):
        root = LAST_ROOT[0] if _ == 0 else dump(dismiss=False)
        f = focused_node(root)
        if f is None:
            key("DPAD_DOWN", wait=0.4)
            continue
        # is the target inside the focused thing (or the focused thing inside the target)?
        if contains(f, n) or contains(n, f) or (under and label_under(f, n)):
            key("DPAD_CENTER", wait=0.8)
            return
        fx, fy = center(f)
        dx, dy = tx - fx, ty - fy
        if abs(dy) > 40 and abs(dy) >= abs(dx) / 3:
            key("DPAD_DOWN" if dy > 0 else "DPAD_UP", wait=0.4)
        else:
            key("DPAD_RIGHT" if dx > 0 else "DPAD_LEFT", wait=0.4)
    log(f"TV: could not move focus to '{label}'")
    REPORT["problems"].append({"type": "could not reach with remote", "text": label})


def press(pattern, timeout=15):
    """Taps (phone) or focuses + presses OK (TV) the thing whose text matches"""
    end = time.time() + timeout
    while time.time() < end:
        root = dump()
        n = find(root, pattern)
        if n is not None:
            tap(n)  # a tap also works on TV emulators for things the remote would press
            time.sleep(1.5)
            return True
        time.sleep(1)
    log(f"could not find '{pattern}'")
    return False


def wait_for(pattern, timeout=40):
    """Seconds until text matching pattern shows, or None"""
    start = time.time()
    while time.time() - start < timeout:
        if find(dump(), pattern) is not None:
            return round(time.time() - start, 1)
        time.sleep(0.5)
    return None


def app_running():
    return bool(sh(f"pidof {PKG}").strip())


crash_seen = set()


def app_uid():
    m = re.search(r"userId=(\d+)", sh(f"dumpsys package {PKG}"))
    return m.group(1) if m else None


def frame_sample():
    """A sample of the middle of the screen, as raw pixel bytes (None if the screen couldn't be read)"""
    try:
        raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True, timeout=30).stdout
    except subprocess.TimeoutExpired:
        return None
    if len(raw) < 16:
        return None
    w = int.from_bytes(raw[0:4], "little")
    h = int.from_bytes(raw[4:8], "little")
    if not w or not h:
        return None
    head = len(raw) - w * h * 4
    if head not in (12, 16):
        return None
    out = bytearray()
    # every 8th pixel of every 8th row, in the middle half of the screen (away from the clock and buttons)
    for y in range(h // 4, h * 3 // 4, 8):
        row = head + y * w * 4
        out += raw[row + (w // 4) * 4:row + (w * 3 // 4) * 4:32]
    return bytes(out)


def frames_differ(a, b):
    if not a or not b or len(a) != len(b):
        return False
    changed = sum(1 for x, y in zip(a, b) if abs(x - y) > 12)
    return changed > len(a) * 0.01


def sound_playing(uid):
    """True if the app has a sound stream playing, False if not, None if Android didn't say"""
    out = sh("dumpsys audio", timeout=30)
    if "AudioPlaybackConfiguration" not in out:
        return None
    return any(f"u/pid:{uid}/" in line and "state:started" in line for line in out.splitlines())


def playback_check(label=None):
    """The player is on screen: for about 20 seconds, check the picture changes and sound plays"""
    uid = app_uid()
    frames, heard, asked = [], False, False
    start = time.time()
    while time.time() - start < 22:
        f = frame_sample()
        if f:
            frames.append(f)
        if uid:
            got = sound_playing(uid)
            if got is not None:
                asked = True
                heard = heard or got
        time.sleep(2.5)
    moved = any(frames_differ(frames[i], frames[j]) for i in range(len(frames)) for j in range(i + 1, len(frames)))
    if frames:
        # how bright the samples were (0 = black), to tell a black screen from a frozen picture
        log("playback frame brightness: " + ", ".join(str(sum(f) // max(1, len(f))) for f in frames))
    if not moved:
        sess = [l.strip() for l in sh("dumpsys media_session", timeout=30).splitlines() if PKG in l or "state=PlaybackState" in l]
        log("media session: " + " / ".join(sess[:6])[:600])
    result = {"frames": len(frames), "picture moved": moved, "sound": heard if asked else "not reported"}
    if label:
        REPORT.setdefault("shelf", {})[label] = result
    else:
        REPORT["playback"] = result
    who = f"{label}: " if label else ""
    log(f"{who}playback check: {len(frames)} frames, picture moved {moved}, sound {heard if asked else 'not reported'}")
    if len(frames) >= 3 and not moved:
        REPORT["problems"].append({"type": "playback", "what": f"{who}the picture never moved for 20 seconds after Play"})
    if asked and not heard:
        REPORT["problems"].append({"type": "playback", "what": f"{who}no sound played for 20 seconds after Play"})
    return moved


def find_video():
    """Ask the demo server for a real movie (or else an episode) that has a video file, so the play check never
    lands on an empty playlist or a music folder (Ben 2026-12-08: the TV robot kept opening "No songs in this
    playlist yet" and failed every pull request). Returns (id, name), or None if the server didn't answer."""
    auth = 'MediaBrowser Client="Glowfin robot", Device="robot", DeviceId="glowfin-robot", Version="1.0"'
    try:
        req = urllib.request.Request(
            f"{SERVER}/Users/AuthenticateByName",
            data=json.dumps({"Username": USER, "Pw": os.environ.get("AUDIT_PASSWORD", "")}).encode(),
            headers={"Content-Type": "application/json", "Authorization": auth},
        )
        with urllib.request.urlopen(req, timeout=20) as r:
            login = json.load(r)
        token, uid = login["AccessToken"], login["User"]["Id"]
        sid = login.get("ServerId") or login["User"].get("ServerId", "")
        for kind in ("Movie", "Episode"):
            url = (f"{SERVER}/Items?userId={uid}&IncludeItemTypes={kind}&Recursive=true&MediaTypes=Video"
                   "&Filters=IsNotFolder&Fields=MediaSources&SortBy=SortName&Limit=30")
            req = urllib.request.Request(url, headers={"Authorization": f'{auth}, Token="{token}"'})
            with urllib.request.urlopen(req, timeout=20) as r:
                items = json.load(r).get("Items", [])
            for it in items:
                if it.get("MediaSources") and (it.get("RunTimeTicks") or 0) > 60 * 10**7:
                    # serverId + userId: without them the app shows Who's watching instead of the movie
                    return f"itemId={it['Id']}&serverId={sid}&userId={uid}", it.get("Name", "?")
    except Exception as ex:  # the demo server is busy or changed: fall back to walking the screens
        log(f"couldn't ask the server for a video ({ex})")
    return None


def open_video_details():
    """Open a real movie's details page. First choice: a link straight to a video the server says has a file.
    Fallback: the first poster in Continue watching / Keep watching on Home (always a movie or episode)."""
    found = find_video()
    if found:
        query, name = found
        log(f"opening '{name}' for the play check")
        sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity -d 'wholphin://view?{query}'", timeout=60)
        time.sleep(4)
        if wait_for(r"^Play$|^Resume$", 20) is not None:
            return
        log(f"the link didn't open '{name}', using Keep watching instead")
        if find(dump(), r"Who's watching") is not None:
            sign_in()
    back_to_home()
    time.sleep(3)
    if MODE == "tv":
        # Home lands on its first row (Keep watching), focused on the first poster
        key("DPAD_CENTER", wait=1)
    else:
        # tap the first title under Keep watching (a playlist row further down is never picked)
        all_nodes = nodes(dump())
        heads = [i for i, n in enumerate(all_nodes) if re.search(r"^(Keep|Continue) watching$", n.get("text") or "", re.I)]
        title = next((n for n in all_nodes[heads[0] + 1:] if (n.get("text") or "").strip()), None) if heads else None
        if title is not None:
            tap(title)
        else:
            log("no Keep watching row found on phone Home")


def on_player():
    """True once the player is showing, not a details page or a playlist page that still has its Play button"""
    root = dump(dismiss=False)
    if root is None:
        return True
    if find(root, r"^PLAYLIST$|No songs in this playlist") is not None:
        return False
    # words only: the player's own pause button can be described as "Play" for screen readers
    return not any(re.search(r"^Play$|^Resume$|^More like this$", n.get("text") or "", re.I) for n in nodes(root))


def check_crash(where):
    out = adb("logcat", "-d", "-b", "crash")
    for block in re.split(r"(?=FATAL EXCEPTION)", out):
        if "FATAL EXCEPTION" in block and PKG in block:
            sig = block[:600]
            if sig not in crash_seen:
                crash_seen.add(sig)
                REPORT["problems"].append({"type": "crash", "where": where, "trace": block[:4000]})
                log(f"CRASH near '{where}'")
    # The app catches its own crashes to send a report to Tower (ACRA), so Android's crash list never hears of them.
    # That hid Settings closing on every TV (2026-12-21): the report said "no problems".
    out = sh(f"logcat -d -v brief '*:E' | grep -A 14 'ACRA caught a .* for {PKG}'")
    for block in re.split(r"(?=^.*ACRA caught a )", out, flags=re.M):
        if "ACRA caught a " not in block:
            continue
        trace = re.sub(r"^\S+\s*\(\s*\d+\): ?", "", block, flags=re.M).strip()
        sig = "\n".join(trace.splitlines()[:4])
        if sig not in crash_seen:
            crash_seen.add(sig)
            REPORT["problems"].append({"type": "crash", "where": where, "trace": trace[:4000]})
            log(f"CRASH near '{where}': " + " / ".join(trace.splitlines()[1:2]))
    anr = sh("ls /data/anr 2>/dev/null")
    if anr.strip() and "anr" not in crash_seen:
        crash_seen.add("anr")
        REPORT["problems"].append({"type": "anr", "where": where, "files": anr})


def focus_sweep(name, max_moves=60):
    """TV: walks the D-pad over the screen and lists clickable things that never got focus"""
    root = dump()
    clickable = {}
    for n in nodes(root):
        if n.get("clickable") == "true" or n.get("focusable") == "true":
            label = n.get("text") or n.get("content-desc") or ""
            if not label:
                for c in n.iter("node"):
                    label = c.get("text") or c.get("content-desc") or ""
                    if label:
                        break
            if label:
                clickable[n.get("bounds")] = label
    seen = set()

    def record():
        r = dump()
        for n in nodes(r):
            if n.get("focused") == "true":
                seen.add(n.get("bounds"))
                for c in n.iter("node"):
                    seen.add(c.get("bounds"))

    record()
    # the top menu first: up into it, then all the way right and back
    key("DPAD_UP", 8, wait=0.2)
    record()
    for _ in range(12):
        key("DPAD_RIGHT", wait=0.25)
        record()
    for _ in range(12):
        key("DPAD_LEFT", wait=0.2)
    record()
    # then the page: snake right across, down one, left across, down one ...
    for row in range(6):
        for _ in range(8):
            key("DPAD_RIGHT" if row % 2 == 0 else "DPAD_LEFT", wait=0.25)
            record()
        key("DPAD_DOWN", wait=0.3)
        record()
    key("DPAD_UP", 12, wait=0.15)
    record()
    missed = sorted({v for b, v in clickable.items() if b not in seen})
    REPORT["unreachable"][name] = missed
    log(f"focus sweep '{name}': {len(clickable)} buttons, {len(missed)} never focused")


MENU_NAMES = re.compile(r"^(Search|Home|Movies|Shows|Anime|Live TV|Music|Games|Books|Requests)$")


def tv_menu_names(root):
    """TV: the names standing under each other in the open side menu. The same name also stands large over the page
    (the section picture) and in the words at the top, and those are not the menu."""
    if root is None:
        return []
    wide = max((bounds(n)[2] for n in nodes(root)), default=0)
    left = [n for n in nodes(root) if (n.get("text") or "") and bounds(n)[0] < wide * 0.1]
    for start in sorted({bounds(n)[0] for n in left if MENU_NAMES.search(n.get("text"))}):
        column = [n for n in left if abs(bounds(n)[0] - start) <= 6]
        if len({n.get("text") for n in column if MENU_NAMES.search(n.get("text"))}) >= 3:
            return column
    return []


def tv_in_menu(root):
    """TV: the remote is in the side menu: its names show, and the lit thing starts at the left edge (a page's own
    things start further in)"""
    f = focused_node(root) if root is not None else None
    if f is None or not tv_menu_names(root):
        return False
    wide = max(bounds(n)[2] for n in nodes(root))
    return bounds(f)[0] < wide * 0.06


def tv_menu_open():
    """TV: Left until the remote is in the side menu"""
    for _ in range(10):
        if tv_in_menu(dump()):
            time.sleep(1)
            return True
        key("DPAD_LEFT", wait=0.5)
    return False


def tv_menu_pick(rx):
    """TV, side menu open: Up/Down until the item whose name matches has the focus, then OK"""
    for _ in range(24):
        root = dump()
        if root is None:
            time.sleep(0.5)
            continue
        f = focused_node(root)
        target = next((n for n in tv_menu_names(root) if re.search(rx, n.get("text"), re.I)), None)
        if f is not None and target is not None:
            a, b, c, e = bounds(f)
            # the focused thing is one menu row (not the whole menu) and the name sits inside it
            if (e - b) < 260 and contains(f, target):
                key("DPAD_CENTER", wait=3)
                return True
            key("DPAD_UP" if center(target)[1] < (b + e) // 2 else "DPAD_DOWN", wait=0.4)
        else:
            key("DPAD_DOWN", wait=0.4)
    return False


def tv_open_profile():
    """TV: your picture is the last thing in the side menu and opens the Me page (where Settings lives)"""
    if not tv_menu_open():
        return False
    # Down goes round (the last thing leads back to the first): go until it jumps up, then one step back
    last = None
    for _ in range(18):
        f = focused_node(dump())
        now = bounds(f)[1] if f is not None else None
        if now is not None and last is not None and now < last:
            key("DPAD_UP", wait=0.5)
            break
        last = now if now is not None else last
        key("DPAD_DOWN", wait=0.35)
    key("DPAD_CENTER", wait=2.5)
    return True


def phone_bar_more(root):
    """More on the phone's bottom bar (a title page has its own More button, with no Home beside it)"""
    if root is None:
        return None
    homes = find_all(root, r"^Home$")
    for n in find_all(root, r"^More$"):
        if any(abs(bounds(h)[1] - bounds(n)[1]) < 40 for h in homes):
            return n
    return None


def open_place(name):
    """Glowfin menu: open a place (Home, Movies, Live TV...) from wherever the robot is.
    TV: Left goes to the side menu. Phone: the bottom bar, or More.
    Presses Back one step at a time only when the menu can't be reached (never mashes Back: on Home that leaves the app)."""
    rx = rf"^{name}$"
    for _ in range(4):
        # The app went back to Who's watching: pick the profile again
        if find(dump(), r"^Who's watching") is not None:
            sign_in()
        # The phone offers its keyboard while a TV on the same account is on Search (the TV robot is)
        n = find(dump(), r"^Done$") if MODE != "tv" and find(dump(), r"^Type for ") is not None else None
        if n is not None:
            tap(n)
            time.sleep(2)
        if MODE == "tv":
            for _ in range(10):
                if tv_in_menu(dump()):
                    # Walk to the name with the remote and press OK, like a person. (Tapping the name used to land
                    # two rows off after the redesign, so "Movies" stayed on Home and "Music" opened Anime.)
                    if tv_menu_pick(rx):
                        return True
                    break  # not in this menu (Kids has a shorter one)
                key("DPAD_LEFT", wait=0.5)
        else:
            root = dump()
            # the bottom bar is the lowest thing on screen with that name (a row title higher up is not it)
            hits = [x for x in nodes(root) if re.search(rx, x.get("text") or "", re.I)] if root is not None else []
            n = max(hits, key=lambda x: bounds(x)[1]) if hits else None
            bar = phone_bar_more(root)
            if n is not None and bar is not None and abs(bounds(n)[1] - bounds(bar)[1]) < 40:
                tap(n)
                time.sleep(3)
                return True
            more = bar
            if more is not None:
                tap(more)
                time.sleep(2)
                n = find(dump(), rx)
                if n is not None:
                    tap(n)
                    time.sleep(3)
                    return True
        key("BACK", wait=1.5)
        top = sh("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'")
        if PKG not in top:
            sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
            time.sleep(6)
    log(f"could not open '{name}' from the menu")
    return False


def back_to_home():
    """Go to Home through the menu (the redesign has no greeting to look for, and Back on Home leaves the app)"""
    if find(dump(), HOME_GREETING_RE) is not None:
        return
    open_place("Home")


def tv_stress(presses=1500):
    """TV: random remote presses (arrows, OK, now and then Back), like a toddler with the remote"""
    import random

    rnd = random.Random(42)
    keys = ["DPAD_UP"] * 20 + ["DPAD_DOWN"] * 25 + ["DPAD_LEFT"] * 20 + ["DPAD_RIGHT"] * 25 + ["DPAD_CENTER"] * 8 + ["BACK"] * 2
    out = []
    relaunches = 0
    for i in range(0, presses, 25):
        batch = " ".join(f"input keyevent {rnd.choice(keys)};" for _ in range(25))
        sh(batch, timeout=120)
        if i % 100 == 0:
            top = sh("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'")
            if PKG not in top:
                relaunches += 1
                out.append(f"left the app after ~{i} presses: {top.strip()[:160]}")
                sh(f"am start -n {PKG}/com.github.damontecres.wholphin.MainActivity")
                time.sleep(4)
            check_crash(f"stress {i}")
    out.append(f"done: {presses} presses, {relaunches} relaunches")
    return "\n".join(out)


def monkey():
    """Random stress: thousands of remote presses / taps"""
    back_to_home()
    log("monkey test")
    args = "--pct-nav 35 --pct-majornav 35 --pct-syskeys 5 --pct-appswitch 0 --pct-anyevent 0"
    if MODE == "tv":
        args += " -c android.intent.category.LEANBACK_LAUNCHER --pct-touch 0 --pct-motion 0 --pct-trackball 0 --pct-flip 0 --pct-pinchzoom 0 --pct-rotation 0 --pct-permission 0"
    else:
        args = "--pct-touch 45 --pct-motion 20 --pct-nav 10 --pct-majornav 15 --pct-syskeys 5 --pct-appswitch 0 --pct-rotation 0 --pct-anyevent 0 --pct-permission 0"
    if MODE == "tv":
        mk = tv_stress()
    else:
        mk = adb("shell", f"monkey -p {PKG} -s 42 --throttle 120 {args} --ignore-security-exceptions -v 2500 2>&1", timeout=900)
    with open(f"{OUT}/monkey.txt", "w") as f:
        f.write(mk)
    shot("after-monkey")
    # random taps on a phone can open quick settings and turn off Wi-Fi; put the network back
    sh("cmd statusbar collapse; svc wifi enable; svc data enable; cmd connectivity airplane-mode disable")
    time.sleep(5)
    check_crash("monkey")
    if not app_running():
        REPORT["problems"].append({"type": "not running after monkey"})
    # a fresh start of the app for the guided tour (still signed in)
    sh(f"am force-stop {PKG}")
    sh(f"am start -n {PKG}/com.github.damontecres.wholphin.MainActivity")
    time.sleep(8)
    sign_in()



def type_answer(edit, text):
    """Clear the sign-in answer and type [text] in small pieces (a slow emulator drops letters)"""
    if MODE != "tv" and edit:
        tap(edit[0])
        time.sleep(1)
        sh("input keyevent MOVE_END")
    sh("input keyevent " + " ".join(["DEL"] * 60))
    for i in range(0, len(text), 6):
        sh("input text '%s'" % text[i : i + 6])
        time.sleep(0.4)
    time.sleep(1)


def sign_in():
    """Sign in to the demo server (or pick the profile again): look at the screen and do the next sensible thing"""
    typed_server = typed_user = False
    end = time.time() + 240
    step = 0
    while time.time() < end:
        step += 1
        root = dump()
        if find(root, HOME_RE) is not None or (SHELF and find(root, DOORS_RE) is not None):
            log("signed in")
            break
        if find(root, r"^Step 1 of \d+$") is not None:
            log("signed in (first-time setup is showing)")
            break
        # "Glowfin got better" (an update is waiting): not now, the robot tests this build
        if find(root, r"got better$") is not None:
            n = find(root, r"^Not now$")
            if n is not None:
                tap(n)
            else:
                key("BACK", wait=1.5)
            time.sleep(2)
            continue
        # Signed in, but the demo server was too slow for Home's rows: the page looks again by itself, and so do we
        if find(root, r"^Tower is restarting or offline$") is not None:
            n = find(root, r"^Try again$")
            if n is not None and step % 3 == 0:
                tap(n)
            if step % 3 == 1:
                shot(f"login-{step}")
            time.sleep(6)
            continue
        if root is None:
            # the screen can't be read right now (it never "settles" while something animates); wait and look again
            shot(f"login-unreadable-{step}")
            time.sleep(3)
            continue
        if step % 3 == 1:
            shot(f"login-{step}")
        edit = [n for n in nodes(root) if n.get("class", "").endswith("EditText")]
        # Sign-in from scratch (2026-12-27): one question per page (TV types with key presses, which the letters take)
        if find(root, r"^Found your server$|^Which one is yours\?$") is not None:
            n = find(root, r"^Use a different one$")
            if n is not None:
                tap(n)
                time.sleep(2)
                continue
        # A TV: no server on this Wi-Fi, or the square for a phone's camera. The robot types.
        if find(root, r"^Your server isn't|^Sign in with\s+your phone$|^Type it here for now$|^That one didn't answer$") is not None:
            n = find(root, r"^Type it here$")
            if n is not None:
                tap(n)
                time.sleep(2)
                continue
        if find(root, r"^What's the address\?$") is not None:
            if find(root, "^" + re.escape(SERVER) + "$") is None:
                type_answer(edit, SERVER)
                shot("typed-server")
                if find(dump(), "^" + re.escape(SERVER) + "$") is None:
                    log("server address came out wrong, typing again")
                    continue
            n = find(dump(), r"^Go in$")
            if n is not None:
                tap(n)
            time.sleep(5)
            continue
        # A phone: the name and the password on one page. Its sentence says "Sign in" too, so the button is the last one.
        if find(root, r"^Password, if you have one$") is not None:
            if find(root, rf"^{USER}$") is None:
                type_answer(edit, USER)
                shot("typed-user")
                continue
            buttons = [n for n in nodes(dump()) if (n.get("text") or "") == "Sign in"]
            if buttons:
                tap(buttons[-1])
            time.sleep(6)
            log("sign-in screen: " + " | ".join(x for x in texts(dump()) if x)[:300])
            continue
        if find(root, r"^What's your name\?$") is not None:
            if find(root, rf"^{USER}$") is None:
                type_answer(edit, USER)
                shot("typed-user")
            n = find(dump(), r"^Next$")
            if n is not None:
                tap(n)
            time.sleep(3)
            continue
        if find(root, r"Your password\?$|^That's not the password$") is not None:
            if MODE != "tv" and step % 2 == 0:
                key("ENTER", wait=0.5)  # the phone keyboard's Go key signs in
            else:
                n = find(root, r"^Sign in$")
                if n is not None:
                    tap(n)
            time.sleep(6)
            log("password step: " + " | ".join(x for x in texts(dump()) if x)[:300])
            continue
        if find(root, r"Enter Server IP or URL") is not None and edit:
            if not typed_server or (edit[0].get("text") or "") != SERVER:
                if MODE != "tv":  # on TV the box already has focus; pressing OK would open the keyboard
                    tap(edit[0])
                time.sleep(1)
                # clear whatever is there, then type in small pieces (a slow emulator drops letters)
                sh("input keyevent MOVE_END; " + "input keyevent DEL; " * 5)
                sh("input keyevent " + " ".join(["DEL"] * 60))
                for i in range(0, len(SERVER), 6):
                    sh("input text '%s'" % SERVER[i : i + 6])
                    time.sleep(0.4)
                time.sleep(1)
                typed_server = True
                field = [n for n in nodes(dump()) if n.get("class", "").endswith("EditText")]
                shot("typed-server")
                if field and (field[0].get("text") or "") != SERVER:
                    log("server address came out wrong, typing again")
                    continue
            if MODE == "tv":
                key("ENTER", wait=3)  # the keyboard's Go button
                if find(dump(), r"Enter Server IP or URL") is not None:
                    key("ESCAPE", wait=1)
                    key("DPAD_DOWN", wait=0.5)
                    key("DPAD_CENTER", wait=3)
            else:
                n = find(dump(), r"^Submit$")
                if n is not None:
                    tap(n)
            time.sleep(4)
            continue
        if find(root, r"^Username$") is not None and edit:
            if not typed_user:
                if find(root, rf"^{USER}$") is None:
                    if MODE != "tv":
                        tap(edit[0])
                    time.sleep(1)
                    sh(f"input text {USER}")
                typed_user = True
                shot("typed-user")
            if MODE == "tv":
                key("ENTER", wait=4)  # the keyboard's Go button on the password box
                if find(dump(), r"^Username$") is not None:
                    key("ESCAPE", wait=1)
                    key("DPAD_DOWN", wait=0.5)
                    key("DPAD_CENTER", wait=4)
            else:
                n = find(dump(), r"^Login$")
                if n is not None:
                    tap(n)
                time.sleep(4)
            continue
        n = find(root, r"Username or password|username/password")
        if n is not None and find(root, r"Quick Connect") is not None:
            tap(n)
            time.sleep(2)
            continue
        n = find(root, rf"^{USER}$")
        if n is not None and find(root, r"Who's watching|Select User") is not None:
            f = focused_node(root)
            if MODE == "tv" and f is not None and (contains(f, n) or label_under(f, n)):
                # Who's watching starts with the focus on the first profile: just press OK
                key("DPAD_CENTER", wait=0.8)
            else:
                tap(n)
            time.sleep(4)
            continue
        n = find(root, r"^Someone new$")
        if n is not None:
            tap(n)
            time.sleep(2)
            continue
        n = find(root, r"^Enter server address$")
        if n is not None:
            tap(n)
            time.sleep(2)
            continue
        n = find(root, r"^Add Server$|^Add a server$")
        if n is not None:
            tap(n)
            time.sleep(3)
            continue
        time.sleep(2)


def welcome_setup():
    """The first-time welcome setup opens over Home for an account that hasn't done it: go through every step"""
    if wait_for(r"^Step 1 of \d+$", 25) is None:
        log("welcome setup: didn't open (this account already did it)")
        REPORT["welcome"] = "not shown"
        return
    REPORT["welcome"] = "started"
    # what to press on each step, in order of preference. There's no Skip any more, and Back (on every
    # step after the first) is never pressed; the search box on the favourites step is left alone.
    # Hello: Let's go. Device check, picture, subtitles, a TV that already has a PIN, favourites: Next.
    # Easy read: Looks good. Parent PIN: No thanks. Hide genres (last): Done. Then the finish screen: Go to Home.
    # Redesign 2: the Parent PIN step's main button sets a PIN, so the robot uses "Skip for now" there.
    buttons = [r"^Let's go$", r"^Next", r"^Looks good$", r"^No thanks$", r"^Done$", r"^Skip for now$"]
    seen = []
    tries = {}
    finished = False
    for _ in range(40):
        root = dump()
        step = find(root, r"^Step \d+ of \d+$")
        # TV: moving down scrolls the step dots off the top; still the same step while its buttons show
        if step is None and seen and find(root, r"^Next$|^Back$|^Skip for now$|^Looks good$|^No thanks$") is not None:
            step = ET.Element("node", {"text": seen[-1]})
        if step is None:
            # the "You're all set" screen has no step dots
            n = find(root, r"^Go to Home$")
            if n is not None:
                shot("welcome-finish")
                tap(n)
                finished = True
            elif find(root, r"^All set") is not None or find(root, HOME_RE) is not None:
                # the redesign's "All set" opens Home by itself
                shot("welcome-finish")
                finished = True
            break
        label = step.get("content-desc") or step.get("text") or ""
        if label not in seen:
            seen.append(label)
            shot("welcome-" + label.split()[1])
        tries[label] = tries.get(label, 0) + 1
        # stuck on a step (a choice the robot doesn't understand): use its small "Skip for now"
        if tries[label] > 4:
            n = find(root, r"^Skip for now$")
            if n is not None:
                log(f"welcome setup: skipping {label}")
                tap(n)
                time.sleep(2)
                continue
        # subtitles: pick a mode first (Next stays off until one is picked)
        # (once picked it shows a tick; on TV the explanation underneath can also read just
        # "Only for other languages", so don't keep pressing it)
        n = find(root, r"^Only for other languages$")
        if n is not None and find(root, r"^✓ ") is None and tries[label] <= 1:
            tap(n)
            time.sleep(1.5)
            continue
        # favourites: pick 3 posters before Next turns on
        if find(root, r"^Pick a few things you love$") is not None:
            unpicked = [p for p in nodes(root) if re.match(r"^Poster: (?!.*\(picked\)$)", p.get("content-desc") or "")]
            picked = [p for p in nodes(root) if re.match(r"^Poster: .*\(picked\)$", p.get("content-desc") or "")]
            if len(picked) < 3 and unpicked:
                tap(unpicked[0])
                time.sleep(1.5)
                continue
        for b in buttons:
            n = find(root, b)
            if n is not None:
                log(f"welcome {label}: pressing '{n.get('text') or n.get('content-desc')}' (try {tries[label]})")
                tap(n)
                time.sleep(2)
                if tries[label] in (2, 5):
                    shot(f"welcome-{label.split()[1]}-try{tries[label]}")
                break
        else:
            # TV: the button can sit below the bottom of the screen until the remote moves down to it
            if MODE == "tv" and tries[label] <= 3:
                key("DPAD_DOWN", 3, wait=0.5)
                continue
            REPORT["problems"].append({"type": "welcome setup: no button to go on", "text": label})
            break
    REPORT["welcome_steps"] = seen
    if not finished:
        REPORT["problems"].append({"type": "welcome setup: never reached Go to Home"})
    if wait_for(HOME_RE, 30) is None:
        REPORT["problems"].append({"type": "welcome setup didn't end on Home"})
    else:
        REPORT["welcome"] = "finished"
        log(f"welcome setup done: {len(seen)} steps")


# Benflix redesign: Home shows a greeting and the four doors
HOME_GREETING_RE = r"^Good (morning|afternoon|evening)|^Happy |^Merry |Día de"
# Glowfin redesign: Home has no greeting and the menu shows icons only, so also know Home by its rows
DOORS_RE = HOME_GREETING_RE + r"|^Live TV$|^(Continue|Keep) watching$|^Recently added$|^(Next up|Up next)$|^Home$"


def shelf():
    """W3: play every clip on the tricky-video shelf straight from its id, and check each one really plays"""
    with open(SHELF) as f:
        info = json.load(f)
    clips = info["clips"]
    sh("pm grant %s android.permission.POST_NOTIFICATIONS" % PKG)
    adb("logcat", "-c")
    adb("logcat", "-b", "crash", "-c")
    sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
    time.sleep(8)
    sign_in()
    welcome_setup()
    for name in ["close", "later", "not now", "dismiss", "ok", "skip"]:
        n = find(dump(), rf"^{name}$")
        if n is not None:
            tap(n)
            time.sleep(1)
    if wait_for(DOORS_RE, 60) is None:
        log("never got signed in; stopping here")
        REPORT["problems"].append({"type": "robot could not sign in"})
        return
    for clip in clips:
        if out_of_time():
            break
        name = clip["name"]
        log(f"playing {name}")
        sh(
            f"am start -W -a com.github.damontecres.wholphin.PLAYBACK -n {PKG}/com.github.damontecres.wholphin.MainActivity "
            f"-e itemId {clip['id']} -e serverId {info['server']} -e userId {info['user']}",
            timeout=60,
        )
        # Tower converts what the TV can't play, which can take a few seconds to begin
        time.sleep(10)
        shot(f"shelf-{name}")
        playback_check(name)
        check_crash(name)
        shot(f"shelf-{name}-after")
        key("BACK", 2, wait=1.5)
        back_to_home()
        save_report()
    with open(f"{OUT}/logcat.txt", "w") as f:
        f.write(adb("logcat", "-d", "-v", "time", timeout=120))
    check_crash("end")


def open_in_place():
    """New UI 1: a title on Home opens without leaving the page. Pictures of it open, then Back closes it."""
    if MODE == "tv":
        key("DPAD_CENTER", wait=5)
        shot("home-opened")
        key("DPAD_DOWN", wait=1.5)
        shot("home-opened-episodes")
    else:
        # The first cover: something tappable and taller than wide in the middle of the screen
        covers = []
        for n in nodes(dump()):
            b = [int(x) for x in re.findall(r"\d+", n.get("bounds", ""))]
            if len(b) == 4 and n.get("clickable") == "true" and b[2] - b[0] > 200 and b[1] > 250 and b[3] - b[1] > 200:
                covers.append(n)
        if not covers:
            log("no cover to open on Home")
            return
        tap(covers[0])
        time.sleep(5)
        shot("home-opened")
    check_crash("title opened on Home")
    key("BACK", wait=2)
    shot("home-closed")


def main():
    global focus_sweep, monkey
    if SHELF:
        return shelf()
    if SMOKE:
        focus_sweep = lambda *_args, **_kw: None  # noqa: E731
        monkey = lambda *_args, **_kw: None  # noqa: E731
    sh("pm grant %s android.permission.POST_NOTIFICATIONS" % PKG)
    adb("logcat", "-G", "16M")
    adb("logcat", "-c")
    adb("logcat", "-b", "crash", "-c")
    out = sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
    m = re.search(r"TotalTime: (\d+)", out)
    REPORT["timings"]["cold start (ms, first frame)"] = int(m.group(1)) if m else None
    for i in range(6):
        time.sleep(3)
        shot(f"start-{i}")
    sign_in()
    shot("after-login")
    welcome_setup()
    for name in ["close", "later", "not now", "dismiss", "ok", "skip"]:
        n = find(dump(), rf"^{name}$")
        if n is not None:
            tap(n)
            time.sleep(1)
    # Benflix redesign: Home is a greeting and four doors (Movies, Shows, Live TV, Games)
    t = wait_for(DOORS_RE, 60)
    REPORT["timings"]["home doors visible (s)"] = t
    shot("home")
    if t is None:
        log("never got signed in; stopping here")
        REPORT["problems"].append({"type": "robot could not sign in"})
        return
    save_report()
    open_in_place()
    monkey()
    save_report()
    home = dump()
    REPORT["home_texts"] = [x for x in texts(home) if x][:200]
    if MODE == "tv":
        focus_sweep("home")
        shot("home-after-sweep")
    else:
        for i in range(5):
            sh("input swipe 500 1500 500 500 400")
            time.sleep(1.2)
            shot(f"home-scroll-{i}")
        sh("input swipe 500 500 500 2000 300")

    # Open every place in the menu (full check batch 12, 2026-12-21). This used to look for the names on the page
    # itself, but on a TV they only show while the side menu is open, and on a phone half of them sit under More,
    # so the robot had not opened a single tab on the TV since the redesign.
    # Search goes last: its text box can hold on to the remote.
    REPORT["places"] = {}
    for name in ["Movies", "Shows", "Anime", "Live TV", "Music", "Games", "Books", "Requests", "Search"]:
        if out_of_time():
            break
        start = time.time()
        opened = open_place(name)
        REPORT["places"][name] = opened
        if not opened:
            shot(f"no-{name}")
            continue
        shot(f"tab-{name}")
        check_crash(f"opening {name}")
        REPORT["timings"][f"open {name} (s)"] = round(time.time() - start, 1)
        # A page with nothing but Try again (the demo server has no books or channels) needs no walk
        if MODE == "tv" and find(dump(), r"^Try again$") is None:
            focus_sweep(name)

    # Open a real movie's details page, then play it for a bit
    open_video_details()
    t = wait_for(r"^Play$|Resume|Episodes|More like this", 30)
    REPORT["timings"]["details page (s)"] = t
    shot("details")
    time.sleep(4)
    shot("details-trailer")
    # Play comes before the button sweep: the sweep ends inside the side menu, which hid the Play button
    if press(r"^Play$|^Resume$", timeout=8):
        time.sleep(6)
        shot("playing-start")
        if on_player():
            playback_check()
        else:
            REPORT["problems"].append({"type": "playback", "what": "pressed Play on a movie but the player never opened"})
            log("pressed Play but the player never opened")
        check_crash("player")
        shot("playing")
        key("DPAD_CENTER", wait=1)
        shot("player-controls")
        key("BACK", 2, wait=1.5)
        shot("after-player")
    if MODE == "tv" and not SMOKE and not out_of_time():
        open_video_details()
        focus_sweep("details")

    # Settings: your picture at the bottom of the side menu (TV) or of the More page (phone), then Settings
    back_to_home()
    if MODE == "tv":
        tv_open_profile()
    elif press(r"^More$", timeout=6):
        press(rf"^{re.escape(USER)}$", timeout=6)
    pressed = press(r"^Settings$", timeout=8)
    time.sleep(2)
    shot("settings")
    check_crash("opening Settings")
    REPORT["places"]["Settings"] = pressed and find(dump(), r"^Find a setting") is not None

    # The fish tank screensaver: under a minute, and it leaves the app, so it goes after the pages
    fish_tank()

    # Ember Road (the pixel adventure): walk through a short journey on both TV and phone. It goes last: it takes
    # minutes, and before the tabs it left no time to open them and Settings.
    if not out_of_time():
        back_to_home()
        ember_road()
        check_crash("Ember Road")

    # Save the app's log
    with open(f"{OUT}/logcat.txt", "w") as f:
        f.write(adb("logcat", "-d", "-v", "time", timeout=120))
    check_crash("end")
    with open(f"{OUT}/report.json", "w") as f:
        json.dump(REPORT, f, indent=1)
    print(json.dumps({k: REPORT[k] for k in ("timings", "unreachable", "problems")}, indent=1)[:20000])


def find_scrolling(pattern, tries=8):
    """Phone: swipe up until the text shows on screen (TV: the remote scrolls by itself)"""
    for _ in range(tries):
        root = dump()
        n = find(root, pattern)
        if n is not None:
            a, b, c, d = bounds(n)
            if MODE == "tv" or (b > 100 and d < 2330):
                return n
        if MODE == "tv":
            return n
        sh("input swipe 500 1600 500 700 400")
        time.sleep(1.2)
    return None


def tv_focus_down_to(pattern, presses=30, right_of=None, press_key="DPAD_DOWN"):
    """TV: press down until the focused thing holds the text, then OK.
    right_of: a button that sits just left of the one we want (press right from it)
    press_key: DPAD_RIGHT for a button further along the same row"""
    for _ in range(presses):
        root = dump(dismiss=False)
        f = focused_node(root)
        # The same words can stand on a filter, a row name and a cover: any of them inside the lit thing counts
        if f is not None and any(contains(f, label) for label in find_all(root, pattern)):
            key("DPAD_CENTER", wait=1.5)
            return True
        if right_of and f is not None:
            beside = find(root, right_of)
            if beside is not None and contains(f, beside):
                key("DPAD_RIGHT", wait=0.6)
                continue
        key(press_key, wait=0.5)
    return False


def screen_colours(across=8, down=5):
    """A few spots of the screen, as rrggbb, row by row"""
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout
    if len(raw) < 16:
        return ["000000"] * (across * down)
    w, h = int.from_bytes(raw[0:4], "little"), int.from_bytes(raw[4:8], "little")
    head = len(raw) - w * h * 4  # 12 bytes on old Androids, 16 on newer ones
    out = []
    for j in range(down):
        for i in range(across):
            at = head + (int((j + .5) * h / down) * w + int((i + .5) * w / across)) * 4
            out.append(raw[at:at + 3].hex())
    return out


def fish_tank():
    """The fish tank screensaver draws with the graphics chip, which only a running device can check.
    Starts from the open Settings page. It is looked at twice: inside the app, and as Android's own screensaver"""
    if MODE == "tv":  # inside the app the screensaver only exists on a TV
        opened = tv_focus_down_to(r"^Screensaver settings$", presses=15)
        time.sleep(2)
        shot("screensaver settings")
        if opened and tv_focus_down_to(r"^Start screensaver$", presses=25):
            watch_tank("in the app")
            key("BACK", wait=2)
            check_crash("leaving the fish tank")
        else:
            shot("no Start screensaver")
            log(f"fish tank: could not press Start screensaver (its settings opened: {opened})")
    before = sh("settings get secure screensaver_components").strip()
    sh(f"settings put secure screensaver_components {PKG}/com.github.damontecres.wholphin.WholphinDreamService")
    sh("settings put secure screensaver_enabled 1")
    # Newer Androids only let the root user start it like this; older ones have a hidden page for it
    said = sh("su 0 cmd dreams start-dreaming 2>&1").strip()
    if "not found" in said:
        said = adb("root").strip()
        time.sleep(4)
        reconnect()
        said += " " + sh("cmd dreams start-dreaming 2>&1").strip()
    if said:
        log(f"starting Android's screensaver: {said[:200]}")
        sh("am start -n com.android.systemui/.Somnambulator")
    watch_tank("as Android's screensaver")
    sh("su 0 cmd dreams stop-dreaming")
    key("BACK", wait=2)
    check_crash("leaving Android's screensaver")
    if before and before != "null":
        sh(f"settings put secure screensaver_components {before}")
    # A phone shows its lock screen after a screensaver
    sh("input keyevent KEYCODE_WAKEUP")
    sh("wm dismiss-keyguard")
    sh(f"am start -n {PKG}/com.github.damontecres.wholphin.MainActivity")
    time.sleep(3)


def tank_says():
    return [x.split("Fish tank:")[-1].strip() for x in sh("logcat -d | grep 'Fish tank:'").splitlines()]


def watch_tank(where):
    """Waits until the fish tank draws, then looks at the screen itself: the app can think it draws while
    the screen stays black"""
    old = len(tank_says())
    said = []
    # First it tries out how much this device can draw, which takes a while without a real graphics chip
    for _ in range(25):
        time.sleep(2)
        said = tank_says()[old:]
        if any("drawing at" in x or "can't draw it" in x for x in said):
            break
    if not said:
        log(f"fish tank {where}: it did not start")
        return
    time.sleep(6)
    seen = []
    for i in range(3):
        with open(f"{OUT}/fish-tank-{where.replace(' ', '-').replace(chr(39), '')}-{i}.png", "wb") as f:
            f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
        seen.append(screen_colours())
        time.sleep(3)
    log(f"fish tank {where}: " + " | ".join(tank_says()[old:]))
    for row in range(5):
        log("  colours: " + " ".join(seen[-1][row * 8:row * 8 + 8]))
    wrong = None
    if any("can't draw it" in x for x in said):
        wrong = "it can't draw: " + sh("logcat -d | grep -A 12 \"can't draw it\"")[:2000]
    elif sum(int(c[4:], 16) > 40 for c in seen[-1]) < len(seen[-1]) / 2:
        wrong = "it drew, but the screen looks black"
    elif seen[0] == seen[-1]:
        wrong = "it drew, but nothing moves"
    if wrong:
        log(f"fish tank {where}: {wrong}")
        REPORT["problems"].append({"type": "fish tank", "where": where, "what": wrong})
    check_crash(f"fish tank {where}")


def ember_fit(root, name):
    """Log buttons or words that stick out past the left or right edge of the screen"""
    if root is None:
        return
    m = re.search(r"(\d+)x(\d+)", sh("wm size"))
    width = int(m.group(1)) if m else 1080
    if MODE == "tv" and m and int(m.group(1)) < int(m.group(2)):
        width = int(m.group(2))
    for n in nodes(root):
        t = n.get("text") or n.get("content-desc")
        if not t or not n.get("bounds"):
            continue
        a, b, c, d = bounds(n)
        if c > width + 2 or a < -2:
            log(f"EMBER FIT {name}: '{t[:40]}' sticks out ({a}..{c} on a {width} wide screen)")
            REPORT["problems"].append({"type": "Ember Road off screen", "where": name, "text": t[:60]})


def ember_shot(name):
    root = shot(name)
    ember_fit(root, name)
    return root


def ember_road():
    if not open_place("Games"):
        log("Ember Road: no Games page found")
        return
    time.sleep(4)
    # It leads Party games as one wide card (Light Trails part 3); Party is a filter inside All
    press(r"^All$", timeout=8)
    time.sleep(2)
    press(r"^Party$", timeout=8)
    time.sleep(2)
    if MODE == "tv":
        for _ in range(2):
            if not tv_focus_down_to(r"^Ember Road$"):
                log("Ember Road: the remote could not reach the tile")
                REPORT["problems"].append({"type": "could not reach with remote", "text": "Ember Road"})
                return
            if wait_for(r"New journey|Continue the journey", 8) is not None:
                break
            key("DPAD_DOWN", wait=0.8)
    else:
        if find_scrolling(r"^Ember Road$") is None:
            log("Ember Road: tile not found")
            REPORT["problems"].append({"type": "Ember Road tile missing"})
            return
        for _ in range(2):
            hits = find_all(dump(), r"^Ember Road$")
            if hits:
                tap(max(hits, key=lambda x: bounds(x)[1]))
            if wait_for(r"New journey|Continue the journey", 8) is not None:
                break
    if wait_for(r"New journey|Continue the journey", 20) is None:
        ember_shot("ember-title-missing")
        return
    ember_shot("ember-title")
    press(r"^New journey", timeout=6)
    time.sleep(2)
    if find(dump(), r"Skip, just the TV") is not None:
        ember_shot("ember-phones-lobby")
        press(r"Skip, just the TV", timeout=5)
        time.sleep(2)
    for step in range(4):
        ember_shot(f"ember-setup-{step + 1}")
        target = r"^Set out!$" if step == 3 else r"^Next$"
        if MODE == "tv":
            # the button can sit below the screen edge: walk down to it with the remote like a person would
            if not tv_focus_down_to(target, presses=40, right_of=r"^(Back|Cancel)$"):
                log(f"Ember Road: the remote could not reach {target} on setup step {step + 1}")
                REPORT["problems"].append({"type": "could not reach with remote", "text": target})
                break
        else:
            n = find_scrolling(target)
            if n is None:
                log(f"Ember Road: no {target} on setup step {step + 1}")
                break
            tap(n)
        time.sleep(1.5)
    time.sleep(2)
    ember_shot("ember-road")
    # A few days on the road: keep going, pick the first choice, continue
    for i in range(14):
        if out_of_time():
            break
        root = dump()
        for pattern in (r"^Keep going$", r"^Continue$", r"^Go this way$", r"^Pack up and go on$", r"^Leave$", r"^Done shopping$"):
            n = find(root, pattern)
            if n is not None:
                break
        else:
            n = None
        if n is None:
            ember_shot(f"ember-step-{i}")
            if MODE == "tv":
                f = focused_node(root)
                log("Ember Road: focused on '%s'" % ((f.get("text") or f.get("content-desc") or "?")[:60] if f is not None else "nothing"))
                if f is None:
                    key("DPAD_DOWN", wait=0.8)
                key("DPAD_CENTER", wait=1.5)
            else:
                # an event: tap the first button under the words
                below = [
                    c for c in nodes(root)
                    if c.get("clickable") == "true" and center(c)[1] > 1100
                ]
                if below:
                    sh("input tap %d %d" % center(min(below, key=lambda c: center(c)[1])))
            time.sleep(1.5)
            continue
        if i % 3 == 0:
            ember_shot(f"ember-step-{i}")
        if MODE == "tv":
            # use the remote like a person (a touch tap would put the TV in touch mode and lose the focus)
            # Leave is the last button of the row that starts with Look
            if not tv_focus_down_to(pattern, presses=12, press_key="DPAD_RIGHT" if "Leave" in pattern else "DPAD_DOWN"):
                log(f"Ember Road: the remote could not reach {pattern}")
                REPORT["problems"].append({"type": "could not reach with remote", "text": pattern})
        else:
            tap(n)
        time.sleep(2)
    ember_shot("ember-later")
    # The menu (Back) and the creature book
    key("BACK", wait=1.5)
    ember_shot("ember-menu")
    press(r"Save and go to the start", timeout=6)
    time.sleep(2)
    if press(r"^Creatures ", timeout=6):
        time.sleep(2)
        ember_shot("ember-creature-book")
        key("BACK", wait=1.5)
    key("BACK", wait=1.5)


def on_term(*_):
    save_report()
    sys.exit(1)


signal.signal(signal.SIGTERM, on_term)

if __name__ == "__main__":
    try:
        main()
    finally:
        with open(f"{OUT}/report.json", "w") as f:
            json.dump(REPORT, f, indent=1)
    if SHELF:
        rows = REPORT.get("shelf", {})
        lines = ["| Clip | Picture moved | Sound |", "|---|---|---|"]
        lines += [f"| {k} | {'yes' if v['picture moved'] else 'NO'} | {v['sound']} |" for k, v in rows.items()]
        print("\n".join(lines), flush=True)
        if os.environ.get("GITHUB_STEP_SUMMARY"):
            with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
                f.write(f"### Tricky-video shelf ({MODE})\n\n" + "\n".join(lines) + "\n")
    places = REPORT.get("places") or {}
    if places:
        shut = [k for k, v in places.items() if not v]
        line = f"The {MODE} robot opened {len(places) - len(shut)} of {len(places)} places." + (f" Not opened: {', '.join(shut)}." if shut else "")
        print(line, flush=True)
        if os.environ.get("GITHUB_STEP_SUMMARY"):
            with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as f:
                f.write(line + "\n")
    crashed = [p for p in REPORT["problems"] if p.get("type") == "crash"]
    if (SMOKE or SHELF) and crashed:
        print(f"[{MODE}] Benflix CRASHED during the quick check:", flush=True)
        for p in crashed:
            print(f"--- near '{p.get('where')}' ---\n{p.get('trace', '')[:3000]}", flush=True)
        sys.exit(3)
    stuck = [p for p in REPORT["problems"] if p.get("type") == "playback"]
    if (SMOKE or SHELF) and stuck:
        print(f"[{MODE}] The player opened but didn't really play:", flush=True)
        for p in stuck:
            print(f"--- {p.get('what')} ---", flush=True)
        sys.exit(4)
