#!/usr/bin/env python3
"""
Benflix "deep check" robot for the TV (remote only) and the phone (finger only), against a private test
Jellyfin made by test_server.sh on the same GitHub computer (so nothing on Tower is touched).

Passes (each takes pictures and writes what it found to deep.json):
  1. Tricky files: plays each test video (1080p two languages, 4K HDR HEVC + 5.1, Dolby E-AC3 + styled
     subtitles, a kids cartoon) and asks the server whether it is really playing, how (direct or
     converted) and whether the time moves on.
  2. Sound and subtitles: switches to Spanish sound and subtitles in the player's Settings, checks
     the server sees the switch.
  3. Resume: after watching a while and going back, the title page should offer Resume.
  4. Next episode: an episode ends by itself and the next one should start.
  5. Bad Wi-Fi: Tower "freezes" (docker pause) in the middle of a movie, then comes back; and Tower
     switched off (docker stop) while browsing, then on again.
  6. Kids profile: Kids should only find the G-rated cartoon. And switching: five more people, one with a PIN, and
     Switch profile again and again, slowly and quickly, with animations on (they are off in the other passes).
  7. Speed: seconds for each door, title page and the player to show.
  8. Rough handling: on every page Android throws Glowfin out of memory and it is opened again, the screen
     is remade (bigger words), a phone is turned, and a movie is left half way and come back to.

Usage: deep.py <tv|phone> <package> <results dir> [only this pass, like "rough handling"]   (Jellyfin on 127.0.0.1:8096 for the server checks)
"""
import json
import os
import re
import sqlite3
import subprocess
import sys
import tempfile
import time
import urllib.request

sys.path.insert(0, os.path.dirname(__file__))
os.environ.setdefault("SMOKE", "")
import drive as d  # noqa: E402
import journeys as j  # noqa: E402  (step pictures + the trip-over checks)

MODE, PKG, OUT = d.MODE, d.PKG, d.OUT
J = j.J
J["deep"] = {"files": {}, "timings": {}, "notes": []}
DEEP = J["deep"]
d.DEADLINE = time.time() + 55 * 60
JF = "http://127.0.0.1:8096"
ONLY = sys.argv[4] if len(sys.argv) > 4 else ""
AUTH = 'MediaBrowser Client="deep-robot", Device="runner", DeviceId="deep-robot", Version="1"'
TOKEN = [None]
TITLES = ["Test Pattern One", "Big Color Test", "Surround Test", "Kids Cartoon Test"]


def note(text):
    DEEP["notes"].append(text)
    d.log("NOTE " + text)
    j.save()


def api(path, method="GET", body=None):
    if TOKEN[0] is None and not path.startswith("/Users/AuthenticateByName"):
        r = api("/Users/AuthenticateByName", "POST", {"Username": "demo", "Pw": ""})
        TOKEN[0] = r["AccessToken"]
        DEEP["user_id"] = r["User"]["Id"]
    req = urllib.request.Request(JF + path, method=method, data=json.dumps(body).encode() if body is not None else None)
    req.add_header("Content-Type", "application/json")
    req.add_header("X-Emby-Authorization", AUTH + (f', Token="{TOKEN[0]}"' if TOKEN[0] else ""))
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            data = r.read()
            return json.loads(data) if data else {}
    except Exception as e:  # the server paused/stopped on purpose, or a hiccup
        return {"error": repr(e)[:200]}


def app_session():
    """The app's playing session on the server, or None"""
    s = api("/Sessions?ActiveWithinSeconds=60")
    if not isinstance(s, list):
        return None
    playing = [x for x in s if x.get("DeviceId") != "deep-robot" and x.get("NowPlayingItem")]
    # the newest one (an older stopped video can linger for a moment)
    playing.sort(key=lambda x: x.get("LastPlaybackCheckIn") or x.get("LastActivityDate") or "", reverse=True)
    return playing[0] if playing else None


def play_info():
    s = app_session()
    if s is None:
        return None
    ps = s.get("PlayState", {})
    t = s.get("TranscodingInfo") or {}
    return {
        "item": s["NowPlayingItem"].get("Name"),
        "seconds": round(ps.get("PositionTicks", 0) / 1e7, 1),
        "paused": ps.get("IsPaused"),
        "method": ps.get("PlayMethod"),
        "audio_index": ps.get("AudioStreamIndex"),
        "subtitle_index": ps.get("SubtitleStreamIndex"),
        "converting_because": t.get("TranscodeReasons"),
        "video": t.get("VideoCodec"),
        "audio": t.get("AudioCodec"),
    }


def item_id(name):
    r = api(f"/Items?Recursive=true&SearchTerm={urllib.request.quote(name)}&IncludeItemTypes=Movie,Episode,Series&Fields=UserData")
    for it in r.get("Items", []) if isinstance(r, dict) else []:
        if it.get("Name") == name:
            return it
    return None


def docker(*args):
    r = subprocess.run(["docker", *args], capture_output=True, text=True, timeout=120)
    d.log(f"docker {' '.join(args)}: {r.returncode} {r.stderr.strip()[:120]}")
    return r.returncode == 0


def go_home():
    """Home through the menu, like the other robots (Back on Home leaves the app)"""
    j.ensure_app()
    d.back_to_home()
    time.sleep(2)


def type_search(words):
    """Types into the Search page's box (TV: OK on the box, then the letters)"""
    edit = [n for n in d.nodes(d.dump()) if n.get("class", "").endswith("EditText")]
    if MODE != "tv" and edit:
        d.touch_tap(edit[0])
        time.sleep(1)
    elif MODE == "tv":
        d.key("DPAD_CENTER", wait=1.5)  # TV: the box says "OK to type"
    d.sh("input keyevent " + " ".join(["DEL"] * 30))
    parts = words.split()
    for i, w in enumerate(parts):
        d.sh(f"input text '{w}'")
        if i < len(parts) - 1:
            d.sh("input keyevent SPACE")
        time.sleep(0.3)


def open_title(name):
    """Opens a title's page by its link (the journeys robot is the one that searches and walks the rows)"""
    j.ensure_app()
    it = item_id(name)
    if it is None:
        j.problem("test title missing on the server", name)
        return None
    sid = api("/System/Info/Public").get("Id", "")
    start = time.time()
    d.sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity "
         f"-d 'wholphin://view?itemId={it['Id']}&serverId={sid}&userId={DEEP['user_id']}'", timeout=60)
    if d.wait_for(r"^Play$|^Resume|^Play from start$|^Play S\d|^Episodes$", 25) is None:
        j.step(f"title-{name}")
        j.problem("title page didn't open", name)
        return None
    secs = round(time.time() - start, 1)
    DEEP["timings"][f"title page: {name}"] = secs
    return secs


def start_playing(label, button=r"^Play$|^Resume|^Play from start$|^Play S\d"):
    """Press Play and time until the server says the video is moving"""
    if not d.press(button, timeout=8):
        j.problem("no Play button", label)
        return None
    start = time.time()
    first = None
    while time.time() - start < 45:
        p = play_info()
        if p and p["seconds"] > 0.5:
            first = round(time.time() - start, 1)
            break
        time.sleep(1)
    DEEP["timings"][f"press Play to picture moving: {label}"] = first
    if first is None:
        j.step(f"{label}-not-playing")
        j.problem("the video never started playing", f"{label}: {play_info()}")
    return first


def watch(label, seconds=12):
    """Is the time moving on? (two looks at the server, [seconds] apart)"""
    a = play_info()
    time.sleep(seconds)
    b = play_info()
    moved = bool(a and b and b["seconds"] - a["seconds"] > seconds * 0.5)
    return a, b, moved


def tap_player():
    if MODE == "tv":
        d.key("DPAD_CENTER", wait=1.2)
        return
    root = d.dump()
    nodes = d.nodes(root)
    if nodes:
        a, b, c, e = d.bounds(nodes[0])
        d.sh(f"input tap {(a + c) // 2} {(b + e) // 3}")
    time.sleep(1)


def leave_player():
    for _ in range(4):
        if d.find(d.dump(), r"^Play$|^Resume$|^Play from start$|^Episodes$|^Overview$") is not None:
            return
        d.key("BACK", wait=2)


def tricky_files():
    for name in TITLES:
        if d.out_of_time():
            return
        info = {"title page seconds": open_title(name)}
        DEEP["files"][name] = info
        if info["title page seconds"] is None:
            continue
        j.step(f"file-{name}-title")
        info["seconds to start"] = start_playing(name)
        time.sleep(4)
        j.step(f"file-{name}-playing")
        a, b, moved = watch(name)
        info.update({"first look": a, "second look": b, "time moves on": moved})
        if info["seconds to start"] is not None and not moved:
            j.problem("video stuck (time not moving)", f"{name}: {a} -> {b}")
        on_screen = " | ".join(t for t in d.texts(d.dump()) if t)
        if re.search(r"can't play|cannot play|error|went wrong|not supported", on_screen, re.I):
            j.problem("error on the player", f"{name}: {on_screen[:200]}")
        j.save()
        leave_player()
        j.step(f"file-{name}-after-back")


def open_track_list(button, remote_key):
    for _ in range(3):
        tap_player()
        n = d.find(d.dump(), button)
        if n is not None:
            d.tap(n)
            return True
    d.key(remote_key, wait=2)
    return d.find(d.dump(), r"Spanish|Español|spa") is not None


def sound_and_subtitles():
    if open_title("Test Pattern One") is None:
        return
    if start_playing("Test Pattern One (switching)") is None:
        return
    time.sleep(3)
    before = play_info()
    # the player's own Audio button, or the remote's audio key: the controls hide after a second, often before the look is done
    opened = open_track_list(r"^Audio$", "MEDIA_AUDIO_TRACK")
    j.step("switch-audio-list")
    if not opened:
        if MODE == "tv":
            j.problem("no Audio button on the player controls", "Test Pattern One")
        else:  # a phone has no audio key, and its controls hide before the screen can be read
            note("phone: sound and subtitle switching not checked (the TV checks it)")
        leave_player()
        return
    time.sleep(1)
    if d.press(r"Spanish|Español|spa", timeout=5):
        time.sleep(6)
        j.step("switch-audio-spanish")
    after_audio = play_info()
    # subtitles: the player's own Subtitles button
    subs_open = open_track_list(r"^Subtitles$", "CAPTIONS")
    if subs_open:
        time.sleep(1)
        j.step("switch-subtitle-list")
        if d.press(r"Spanish|Español|spa", timeout=5):
            time.sleep(12)
            j.step("switch-subtitles-spanish")
    after_subs = play_info()
    DEEP["switching"] = {"before": before, "after sound": after_audio, "after subtitles": after_subs}
    if before and after_audio and before["audio_index"] == after_audio["audio_index"]:
        j.problem("switching the sound to Spanish didn't change it on the server", f"{before} -> {after_audio}")
    if before and after_subs and before["subtitle_index"] == after_subs["subtitle_index"]:
        j.problem("switching subtitles to Spanish didn't change them on the server", f"{before} -> {after_subs}")
    _, _, moved = watch("after switching", 8)
    if not moved:
        j.problem("video stuck after switching sound/subtitles", str(play_info()))
    leave_player()


def resume_check():
    if open_title("Test Pattern One") is None:
        return
    start_playing("Test Pattern One (resume)", r"^Resume|^Play$")
    time.sleep(60)  # the server only keeps a place after 5% of the movie (36 s of this 12 minute one)
    leave_player()
    time.sleep(3)
    root, s = j.step("resume-title-page")
    it = item_id("Test Pattern One") or {}
    pos = round((it.get("UserData") or {}).get("PlaybackPositionTicks", 0) / 1e7)
    DEEP["resume"] = {"server saved seconds": pos, "Resume on screen": d.find(root, r"^Resume") is not None}
    if pos < 10:
        j.problem("watching a while didn't save the place on the server", f"saved {pos}s")
    elif d.find(root, r"^Resume") is None:
        j.problem("title page shows no Resume after watching part of it", str(s.get("texts", [])[:12]))
    # going back in from Home: Continue watching?
    go_home()
    root, s = j.step("resume-home")
    DEEP["resume"]["Continue watching on Home"] = d.find(root, r"Continue watching|Keep watching|Test Pattern One") is not None


def next_episode():
    if open_title("Test Show") is None:
        return
    j.step("show-page")
    # Play on a show page starts the first unwatched episode (episode 1 here)
    if start_playing("Test Show") is None:
        return
    first = play_info()
    end = time.time() + 150
    seen = []
    while time.time() < end:
        p = play_info()
        name = p["item"] if p else None
        if name and name not in seen:
            seen.append(name)
        if name and first and name != first["item"]:
            break
        if p and p["seconds"] > 60 and len(seen) == 1 and "countdown" not in DEEP:
            DEEP["countdown"] = True
            j.step("episode-ending")
        time.sleep(3)
    j.step("episode-after-end")
    DEEP["next episode"] = {"played in order": seen}
    if len(seen) < 2:
        j.problem("the next episode didn't start by itself", f"saw {seen}")
    leave_player()


def bad_wifi():
    """Tower freezes for 45 s in the middle of a movie, then comes back"""
    if open_title("Test Pattern One") is None:
        return
    if start_playing("Test Pattern One (bad Wi-Fi)", r"^Resume|^Play$") is None:
        return
    time.sleep(5)
    j.step("wifi-before")
    docker("pause", "jellyfin")
    t0 = time.time()
    for at in (8, 25, 45):
        time.sleep(max(0, at - (time.time() - t0)))
        j.step(f"wifi-frozen-{at}s")
    docker("unpause", "jellyfin")
    back = None
    t1 = time.time()
    while time.time() - t1 < 60:
        p = play_info()
        if p:
            time.sleep(5)
            q = play_info()
            if q and q["seconds"] > p["seconds"] + 2:
                back = round(time.time() - t1, 1)
                break
        time.sleep(2)
    j.step("wifi-back")
    DEEP["bad wifi"] = {"seconds to play again after Tower came back": back}
    if back is None:
        j.problem("after Tower came back, the movie didn't carry on by itself", str(play_info()))
    leave_player()

    # Tower switched off while browsing: open Movies, then just wait like a person would
    d.open_place("Movies")
    time.sleep(4)
    docker("stop", "jellyfin")
    d.open_place("Shows")
    for at in (8, 30):
        time.sleep(at - (8 if at == 30 else 0))
        j.step(f"tower-off-{at}s")
    docker("start", "jellyfin")
    for _ in range(60):
        if "Version" in json.dumps(api("/System/Info/Public")):
            break
        time.sleep(2)
    TOKEN[0] = None
    t0 = time.time()
    t = None
    while time.time() - t0 < 60:
        root = d.dump()
        if d.find(root, r"Tower isn't answering") is None and d.texts(root):
            t = round(time.time() - t0, 1)
            break
        time.sleep(2)
    root, s = j.step("tower-back-on")
    landed = " | ".join(x for x in d.texts(root) if x)[:200]
    DEEP["tower off"] = {"seconds to leave the nap screen after Tower came back": t, "landed on": landed}
    if t is None:
        j.problem("still on the nap screen a minute after Tower came back", "")
    # Who's watching is where it should land (Ben 2026-11-16), so that is no problem


def open_mine():
    """The page behind your profile picture (TV: the last thing in the side menu, phone: first thing on More)"""
    if MODE == "tv":
        return d.tv_open_profile()
    return d.press(r"^More$", timeout=6) and d.press(r"^Your page", timeout=6)


def switch_profile(tile):
    """Profile picture -> Who's watching -> [tile]"""
    go_home()
    open_mine()
    d.press(r"^Switch( profile)?$", timeout=6)
    if d.wait_for(r"Who's watching", 15) is None:
        j.step(f"who-{tile}-missing")
        j.problem("couldn't get to Who's watching", tile)
        return False
    j.step(f"who-for-{tile}")
    if not d.press(rf"^{tile}$", timeout=6):
        j.problem("tile missing on Who's watching", tile)
        return False
    time.sleep(3)
    for b in (r"^Got it$", r"^OK$", r"^Close$"):
        n = d.find(d.dump(), b)
        if n is not None:
            d.tap(n)
    if d.wait_for(d.DOORS_RE, 30) is None:
        j.step(f"{tile}-no-home")
        j.problem("profile didn't reach Home", tile)
        return False
    return True


def kids():
    if switch_profile("Kids"):
        j.step("kids-home")
        d.open_place("Movies")
        time.sleep(4)
        root, s = j.step("kids-movies")
        seen = " | ".join(s.get("texts", []))
        bad = [t for t in TITLES[:3] if t in seen]
        DEEP["kids"] = {"grown-up titles seen in Kids Movies": bad, "cartoon seen": "Kids Cartoon Test" in seen}
        if bad:
            j.problem("Kids can see grown-up movies", ", ".join(bad))
        go_home()
    # back to the normal profile
    switch_profile("demo")

# The switch pass: a house with more people than fit in one row on a TV. Leo has a PIN.
PEOPLE = ["Maya", "Leo", "Grandma", "Sam", "Zoe"]
PIN_FOR = "Leo"


def who():
    """Your page -> Switch profile -> Who's watching"""
    go_home()
    open_mine()
    d.press(r"^Switch( profile)?$", timeout=6)
    if d.wait_for(r"Who's watching", 15) is None:
        j.step("who-missing")
        j.problem("couldn't get to Who's watching", "")
        return False
    return True


def landed(name):
    """After somebody was picked: the app is still open, shows Home, and nothing crashed"""
    time.sleep(5)
    seen = len(d.crash_seen)
    d.check_crash(name)
    if len(d.crash_seen) > seen or not d.app_running():
        j.step(f"{name}-crashed")
        j.ensure_app()
        return False
    ok = d.wait_for(d.DOORS_RE, 25) is not None
    j.step(name)
    if not ok:
        j.problem("profile didn't reach Home", name)
    return ok


def switching():
    """Switch profile, over and over (Ben 2026-12-27: "as I clicked a profile it crashed"), with animations on like on
    a real TV: slowly, quickly, the same person again, twice in a row, with a PIN, and everybody together"""
    before = TOKEN[0]
    TOKEN[0] = api("/Users/AuthenticateByName", "POST", {"Username": "robotadmin", "Pw": "robot-admin-pw"})["AccessToken"]
    for name in PEOPLE:
        api("/Users/New", "POST", {"Name": name, "Password": ""})
    TOKEN[0] = before
    mine = d.USER
    animations(1)
    try:
        switch_about(mine)
    finally:
        d.USER = mine
        animations(0)


def animations(on):
    for scale in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        d.sh(f"settings put global {scale} {on}")


def set_pin(name, pin):
    """The app's own list of people is changed on this computer (a TV has no sqlite3) and put back"""
    base = f"/data/data/{PKG}/databases/wholphin"
    owner = d.sh(f"stat -c %u:%g {base}").strip()
    with tempfile.TemporaryDirectory() as tmp:
        for end in ("", "-wal", "-shm"):
            d.adb("pull", base + end, f"{tmp}/w{end}")
        try:
            db = sqlite3.connect(f"{tmp}/w")
            changed = db.execute("update users set pin=? where name=?", (pin, name)).rowcount
            db.commit()
            db.execute("pragma wal_checkpoint(truncate)")
            db.close()
        except sqlite3.Error as e:
            j.problem("no PIN could be set", repr(e))
            return
        d.adb("push", f"{tmp}/w", base)
    d.sh(f"rm -f {base}-wal {base}-shm; chown {owner} {base}; restorecon {base}")
    d.log(f"PIN set for {changed} person")


def switch_about(mine):
    for name in PEOPLE:
        if not who():
            return
        d.press(r"^Someone new$", timeout=8)
        time.sleep(3)
        d.USER = name
        d.sign_in()
        d.welcome_setup()
        landed(f"new-{name}")
    d.USER = mine
    # The PIN goes straight into the app's own list of people
    d.sh(f"am force-stop {PKG}")
    set_pin(PIN_FOR, "1234")
    d.sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
    if d.wait_for(r"Who's watching", 30) is not None:
        j.step("who-everyone")
        d.press(rf"^{mine}$", timeout=6)
    landed("start-over")
    for name in (PEOPLE[0], PEOPLE[-1], mine, mine):
        if who():
            d.press(rf"^{name}$", timeout=6)
            landed(f"slow-{name}")
    if MODE == "tv":
        # OK the moment the page is there: on the one who watched last, one to the right, and twice in a row
        ok, right = "input keyevent DPAD_CENTER", "input keyevent DPAD_RIGHT"
        presses = {
            "quick-same": [ok],
            "quick-next": [right, ok],
            "quick-twice": [right, "input keyevent DPAD_CENTER DPAD_CENTER"],
            "quick-far": ["input keyevent " + " ".join(["DPAD_RIGHT"] * 5), "input keyevent DPAD_LEFT", ok],
        }
        for name, keys in presses.items():
            for wait in (0.1, 0.5, 1.2):
                go_home()
                open_mine()
                f = d.find(d.dump(), r"^Switch( profile)?$")
                if f is None:
                    j.problem("no Switch profile", name)
                    continue
                d.tap(f)  # (this already waits 0.8 s after OK)
                d.sh(f"sleep {wait}; " + "; ".join(keys))
                time.sleep(3)
                if d.find(d.dump(), r"'s PIN$") is not None:
                    d.key("BACK", wait=2)
                    d.press(rf"^{mine}$", timeout=6)
                landed(f"{name}-{wait}")
    else:
        for wait in (0.1, 0.5, 1.2):
            if not who():
                continue
            spot = d.find(d.dump(), rf"^{PEOPLE[0]}$")
            d.key("BACK", wait=1)
            j.ensure_app()
            if spot is None:
                continue
            x, y = d.center(spot)
            go_home()
            open_mine()
            f = d.find(d.dump(), r"^Switch( profile)?$")
            if f is None:
                continue
            a, b = d.center(f)
            d.sh(f"input tap {a} {b}; sleep {wait}; input tap {x} {y - 80}; input tap {x} {y - 80}")
            landed(f"quick-{wait}")
    # A PIN: a wrong one, then the right one
    if who():
        d.press(rf"^{PIN_FOR}$", timeout=6)
        time.sleep(2)
        j.step("pin")
        for pin in ("9999", "1234"):
            for n in pin:
                if MODE == "tv":
                    d.key(f"KEYCODE_{n}", wait=0.3)
                else:
                    d.press(rf"^{n}$", timeout=5)
        landed("pin-right")
    # Everybody together
    if who() and d.press(r"^Watching together$", timeout=6):
        time.sleep(1.5)
        for name in PEOPLE[2:4]:
            d.press(rf"^{name}$", timeout=5)
        j.step("together")
        d.press(r"^Find something$", timeout=5)
        landed("together-home")


def speed():
    for door in ("Movies", "Shows", "Live TV", "Music", "Games", "Books"):
        if d.out_of_time():
            return
        start = time.time()
        if not d.open_place(door):
            j.problem("could not open a page from the menu", door)
            continue
        # (with the walk through the menu, so only good for comparing with earlier runs)
        DEEP["timings"][f"door: {door}"] = round(time.time() - start, 1)
        j.step(f"speed-{door}")


def live_tv():
    """Live TV: On now, the menu under a held OK, the guide, All channels, Edit guide and a channel with its buttons"""
    if not d.open_place("Live TV"):
        j.problem("could not open a page from the menu", "Live TV")
        return
    time.sleep(6)
    j.step("live-on-now")
    if MODE != "tv":
        for word in ("Guide", "All"):
            if d.press(rf"^{word}$", timeout=6):
                time.sleep(3)
                j.step(f"live-{word.lower().replace(' ', '-')}")
        return
    d.key("DPAD_DOWN", wait=1.5)
    j.step("live-second-row")
    d.sh("input keyevent --longpress DPAD_CENTER")
    time.sleep(3)
    j.step("live-menu")
    d.key("DPAD_CENTER", wait=1.5)  # the first choice makes it a favourite
    if d.find(d.dump(), r"favorites$") is not None:
        d.key("BACK", wait=1.5)
    d.key("BACK", wait=1.5)
    j.step("live-back-to-the-first")
    # The guide, one word along
    d.key("DPAD_UP", wait=1)
    d.key("DPAD_RIGHT", wait=1)
    d.key("DPAD_CENTER", wait=2)
    d.key("DPAD_DOWN", wait=3)
    j.step("live-guide")
    d.key("DPAD_RIGHT", 2, wait=1)
    j.step("live-guide-later")
    d.key("DPAD_RIGHT", wait=1.5)
    j.step("live-guide-later-still")
    d.key("DPAD_CENTER", wait=1.5)
    j.step("live-guide-reminder")
    d.key("BACK", wait=2)
    j.step("live-guide-back-to-the-first")
    # Every type, one of them, and back
    d.key("DPAD_UP", wait=1)
    d.key("DPAD_RIGHT", wait=1)
    d.key("DPAD_CENTER", wait=2)
    d.key("DPAD_DOWN", wait=1.5)
    d.key("DPAD_RIGHT", wait=1)
    j.step("live-all-channels")
    d.key("DPAD_CENTER", wait=3)
    j.step("live-one-type")
    d.key("BACK", wait=2)
    j.step("live-back-to-all-channels")
    if d.press(r"^Edit guide$", timeout=6):
        time.sleep(2)
        d.key("DPAD_DOWN", 2, wait=0.6)
        j.step("live-edit-guide")
        d.key("BACK", wait=2)
    d.key("BACK", wait=2)
    j.step("live-back-to-on-now")
    d.key("DPAD_CENTER", wait=8)
    j.step("live-watching")
    # The next channel, so there is a last one to go back to. Then OK for the buttons, and Up to the ones at the top.
    d.key("DPAD_DOWN", wait=8)
    j.step("live-watching-the-next")
    d.key("DPAD_CENTER", wait=1.5)
    j.step("live-watching-buttons")
    time.sleep(7)
    d.key("DPAD_CENTER", wait=1)
    d.key("DPAD_UP", 2, wait=0.4)
    j.step("live-watching-top-buttons")
    d.key("BACK", 3, wait=2)


def open_again():
    """Opens Glowfin the way the launcher does: back where it was, not a fresh start"""
    category = "LEANBACK_LAUNCHER" if MODE == "tv" else "LAUNCHER"
    d.sh(f"am start -W -a android.intent.action.MAIN -c android.intent.category.{category} "
         f"-n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)


def alive(where):
    """The app is up, in front, and shows words within 30 seconds (an empty page or an endless circle is a problem too)"""
    d.check_crash(where)
    for _ in range(10):
        words = [t for t in d.texts(d.dump()) if t.strip()]
        if len(words) >= 3 and d.app_running():
            return True
        time.sleep(3)
    j.step(f"rough-{where}")
    j.problem("nothing on screen after rough handling", where)
    return False


def kept_place(where):
    """Who's watching is for a fresh start or a long time away, never for these few seconds"""
    if d.find(d.dump(), r"^Who's watching") is None:
        return True
    j.problem("asked Who's watching instead of staying on the page", where)
    d.sign_in()
    return False


def thrown_out(where):
    """Android needs the memory for something else: Glowfin is ended while away, then opened again"""
    before = d.sh(f"pidof {PKG}").strip()
    d.key("HOME", wait=3)
    d.sh(f"am kill {PKG}")
    time.sleep(2)
    if before and d.sh(f"pidof {PKG}").strip() == before:
        # something still holds it (music, a download): end it the hard way, its saved place stays
        d.sh(f"run-as {PKG} kill -9 {before} || su 0 kill -9 {before}")
        time.sleep(2)
    ended = d.sh(f"pidof {PKG}").strip() != before
    open_again()
    time.sleep(4)
    ok = alive(f"{where}, thrown out of memory")
    return ended, kept_place(f"{where}, thrown out of memory") and ok


def remade(where):
    """The words are made bigger in Android's settings, so the whole screen is made again"""
    for size in ("1.15", "1.0"):
        d.sh(f"settings put system font_scale {size}")
        time.sleep(3)
    d.sh("cmd uimode night no; sleep 2; cmd uimode night yes")
    time.sleep(3)
    ok = alive(f"{where}, screen made again")
    ok = kept_place(f"{where}, screen made again") and ok
    if MODE != "tv":
        d.sh("settings put system accelerometer_rotation 0")
        for turn in (1, 0):
            d.sh(f"settings put system user_rotation {turn}")
            time.sleep(3)
            ok = alive(f"{where}, turned {'sideways' if turn else 'back'}") and ok
    return ok


def rough():
    seen = DEEP["rough"] = {}
    pages = ["Home", "Movies", "Shows", "Anime", "Live TV", "Music", "Games", "Books", "Requests", "Search", "Settings"]
    for page in pages:
        if d.out_of_time():
            note(f"ran out of time before rough handling of {page}")
            break
        j.ensure_app()
        if not d.open_place(page):
            note(f"rough handling: {page} is not in the menu here")
            continue
        time.sleep(2)
        d.sh(f"am send-trim-memory {PKG} RUNNING_CRITICAL")
        seen[page] = {"screen made again": remade(page)}
        ended, ok = thrown_out(page)
        seen[page].update({"really ended": ended, "opened again": ok})
        j.step(f"rough-{page}")
    # A title page, and a movie half way
    if open_title("Test Pattern One") is not None:
        seen["title page"] = {"screen made again": remade("title page"), "opened again": thrown_out("title page")[1]}
    if open_title("Test Pattern One") is not None and start_playing("rough", r"^Resume|^Play$") is not None:
        time.sleep(5)
        d.key("HOME", wait=5)
        open_again()
        time.sleep(5)
        d.check_crash("came back to a movie")
        j.step("rough-back-to-movie")
        if d.on_player():
            if d.find(d.dump(), r"^Paused|^Resume$|^Play$") is not None or not watch("rough", 4)[2]:
                d.key("MEDIA_PLAY", wait=3)
            seen["movie plays after coming back"] = watch("rough", 8)[2]
        else:
            seen["movie plays after coming back"] = "landed on a page, not the player"
        d.sh("settings put system font_scale 1.15")
        time.sleep(4)
        d.sh("settings put system font_scale 1.0")
        time.sleep(4)
        d.check_crash("screen made again during a movie")
        if d.on_player():
            thrown_out("movie")
        else:
            j.step("rough-movie-remade")
        leave_player()
        for _ in range(3):
            d.key("BACK", wait=0.3)
        alive("fast Back out of a movie") if d.app_running() and PKG in d.sh(
            "dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'") else None
    # In and out quickly: opened and left before a page has finished loading
    for page in ("Movies", "Shows", "Live TV", "Music"):
        j.ensure_app()
        d.open_place(page)
        d.key("HOME", wait=0.3)
        open_again()
        d.key("BACK", wait=0.2)
    d.check_crash("in and out quickly")
    j.ensure_app()
    alive("in and out quickly")


def requests():
    """Requests with made-up asks in every place (pretend_asks.py): each tab's own asks, Your asks, Manage, a title"""
    if not ONLY:
        note("requests needs its own run (only = requests), it has a pretend Requests in front of the server")
        return

    def picks(which):
        urllib.request.urlopen(f"http://127.0.0.1:8097/pretend/picks/{which}", timeout=20).close()

    # First as it is while Tower hasn't the picks yet: words, then popular titles, then the person's own by themselves
    picks("nothing")
    if not d.open_place("Requests"):
        picks("own")
        j.problem("could not open a page from the menu", "Requests")
        return
    tv = MODE == "tv"
    time.sleep(12)
    j.step("rq-for-you-nothing-yet")
    picks("popular")
    time.sleep(24)
    j.step("rq-for-you-popular")
    picks("own")
    time.sleep(26)
    j.step("rq-for-you")
    if tv:
        # (it opens on the first cover, not on the words)
        d.key("DPAD_RIGHT", wait=2.5)
        j.step("rq-for-you-lit")
        d.key("DPAD_CENTER", wait=2)
        j.step("rq-ask-panel")
        d.key("BACK", wait=1.5)
        d.key("DPAD_DOWN", wait=3)
        j.step("rq-sets")
        d.key("DPAD_CENTER", wait=3)
        j.step("rq-set-open")
        d.key("DPAD_DOWN", wait=1)
        d.key("DPAD_RIGHT", wait=2.5)
        j.step("rq-set-cover")
        d.key("BACK", wait=2)
        j.step("rq-set-back")
        for name in ("rq-songs", "rq-books-or-asks", "rq-last-row"):
            d.key("DPAD_DOWN", wait=3)
            j.step(name)
    else:
        d.sh("input swipe 500 1700 500 600 400")
        time.sleep(2)
        j.step("rq-for-you-lower")
        n = d.find(d.dump(), r"^The Orbit films")
        if n is not None:
            d.tap(n)
            time.sleep(3)
            j.step("rq-set-open")
            d.key("BACK", wait=2)
        d.sh("input swipe 500 600 500 1700 400")
        d.sh("input swipe 500 600 500 1700 400")
    d.check_crash("Requests, For you")

    def word(name):
        if tv:
            d.key("BACK", wait=1.5)
        n = d.find(d.dump(), rf"^{name}\b")
        if n is None:
            note(f"Requests: no word {name} on the page")
            return False
        d.tap(n)
        time.sleep(7)
        d.check_crash(f"Requests, {name}")
        return True

    if word("Browse"):
        j.step("rq-browse")
        if tv:
            d.key("DPAD_DOWN", wait=1.5)
            j.step("rq-browse-kinds")
            d.key("DPAD_DOWN", wait=1.5)
            j.step("rq-browse-words")
            d.key("DPAD_DOWN", wait=3)
            j.step("rq-browse-covers")
            d.key("DPAD_DOWN", wait=3)
            j.step("rq-browse-second-row")
            d.key("DPAD_UP", wait=1)
            d.key("DPAD_UP", wait=2)
            j.step("rq-browse-up-again")
        for kind in ("Shows", "Anime", "Music", "Books", "Manga"):
            n = d.find(d.dump(), rf"^{kind}$")
            if n is None:
                note(f"Browse: no button {kind}")
                continue
            d.tap(n)
            time.sleep(8)
            j.step(f"rq-browse-{kind.lower()}")
            d.check_crash(f"Browse, {kind}")
            # A word over the covers fills the rows with that kind
            name = {"Anime": "Isekai", "Music": "Pop", "Books": "Fantasy", "Manga": "Comedy"}.get(kind)
            n = d.find(d.dump(), rf"^{name}$") if name else None
            if n is not None:
                d.tap(n)
                time.sleep(6)
                j.step(f"rq-browse-{kind.lower()}-word")
                if tv:
                    d.key("DPAD_DOWN", wait=3)
                    j.step(f"rq-browse-{kind.lower()}-word-lit")
                    d.key("DPAD_UP", wait=1.5)
    if word("Coming soon"):
        j.step("rq-coming")
        if tv:
            d.key("DPAD_DOWN", wait=2)
            d.key("DPAD_RIGHT", wait=1)
            d.key("DPAD_RIGHT", wait=3)
            j.step("rq-coming-lit")
            d.key("DPAD_DOWN", wait=3)
            j.step("rq-coming-theaters")
            for _ in range(14):
                d.key("DPAD_RIGHT", wait=0.4)
            time.sleep(2)
            j.step("rq-coming-row-end")
            d.key("DPAD_CENTER", wait=3)
            j.step("rq-coming-all")
            d.key("BACK", wait=3)
            j.step("rq-coming-back")
        d.check_crash("Coming soon")
    for name in ("Your asks", "Manage"):
        if not word(name):
            continue
        at = f"rq-{name.lower().replace(' ', '-')}"
        j.step(at)
        if tv:
            # (Down from the words lands on the first cover, or on the first person waiting)
            d.key("DPAD_DOWN", wait=2.5)
            j.step(f"{at}-lit")
            for n in (1, 2):
                d.key("DPAD_RIGHT", 2, wait=0.6)
                time.sleep(1.5)
                j.step(f"{at}-right-{n}")
            if name == "Your asks":
                d.key("DPAD_RIGHT", 5, wait=0.4)
                time.sleep(1.5)
                j.step(f"{at}-end")
                continue
            for n in range(1, 4):
                d.key("DPAD_DOWN", n, wait=0.8)
                j.step(f"{at}-down-{n}")
            d.key("DPAD_CENTER", wait=2)
            j.step(f"{at}-line-open")
            d.key("BACK", wait=1.5)
            d.key("DPAD_UP", 12, wait=0.3)
            j.step(f"{at}-top")
        else:
            d.sh("input swipe 500 1700 500 500 400")
            time.sleep(2)
            j.step(f"{at}-lower")
            d.sh("input swipe 500 1700 500 500 400")
            time.sleep(2)
            j.step(f"{at}-lowest")
            for _ in range(3):
                d.sh("input swipe 500 600 500 1700 200")
            time.sleep(1)
        n = d.find(d.dump(), r"^Choices$")
        if n is not None:
            d.tap(n)
            time.sleep(2)
            j.step(f"{at}-choices")
            n = d.find(d.dump(), r"^Hidden titles")
            if n is not None:
                d.tap(n)
                time.sleep(3)
                j.step(f"{at}-hidden")
                d.key("BACK", wait=1.5)
        elif name == "Manage":
            note("Manage: no Choices button")
        d.check_crash(f"Requests, {name}, inside")


def server_words():
    """Server's own four words, a page behind each, and Back landing where it came from"""
    j.step("sv-today")
    if MODE == "tv":
        d.key("DPAD_DOWN", 2, wait=0.6)
        j.step("sv-today-down")
    if d.press(r"^Something(.s| else is) wrong$", timeout=6):
        time.sleep(3)
        j.step("sv-wrong")
        if d.press(r"^A video won.t play$", timeout=6):
            time.sleep(6)
            j.step("sv-wrong-found")
            d.key("BACK", wait=2)
            j.step("sv-wrong-back")
        d.key("BACK", wait=2)
        j.step("sv-today-back")
    # A line on each word's page, the picture of what opens, and Back
    for word, line in (("People", r"^Glowfin versions$"), ("Library", r"^Coming in$"), ("Tower", r"^What Tower does by itself$")):
        if MODE == "tv":
            d.key("DPAD_UP", 25, wait=0.12)
        found = d.find_all(d.dump(), rf"^{word}$")
        if not found:
            note(f"Server: no word {word} along the top")
            continue
        d.tap(min(found, key=lambda x: d.center(x)[1]))
        time.sleep(6)
        j.step(f"sv-{word.lower()}")
        if MODE == "tv":
            d.key("DPAD_DOWN", wait=1)
            j.step(f"sv-{word.lower()}-first")
            d.key("DPAD_DOWN", 4, wait=0.6)
            j.step(f"sv-{word.lower()}-down")
        if word == "People" and d.press(rf"^(Open )?{re.escape(d.USER)}$", timeout=5):
            time.sleep(3)
            j.step("sv-person")
            if d.press(rf"^What {re.escape(d.USER)} can do$", timeout=5):
                time.sleep(2)
                j.step("sv-person-can")
                d.key("BACK", wait=2)
            j.step("sv-person-back")
            d.key("BACK", wait=2)
        if d.press(line, timeout=5):
            time.sleep(4)
            j.step(f"sv-{word.lower()}-opened")
            d.key("BACK", wait=2)
            j.step(f"sv-{word.lower()}-back")
        if word == "Library" and d.press(r"^Music files$", timeout=5):
            time.sleep(4)
            j.step("sv-music-files")
            if MODE == "tv":
                d.key("DPAD_DOWN", 2, wait=0.8)
                j.step("sv-music-files-down")
            d.key("BACK", wait=2)
        d.check_crash(f"Server, {word}")
        alive(f"Server, {word}")
    if d.press(r"^Restart$", timeout=5):
        time.sleep(2)
        j.step("sv-restart")
        d.key("BACK", wait=2)


def settings():
    """The pages behind your picture (own run, only = settings): every word along the top, a few lines down each"""
    if not ONLY:
        return
    d.back_to_home()
    if MODE == "tv":
        if not d.tv_open_profile():
            j.problem("could not find the profile picture", "side menu")
            return
        j.step("me-first")
        # (Server comes last: it has its own four words along the top)
        for word in ("Settings", "Help", "Update", "Server"):
            # Back up to the top first; Help is also a group at the left of Settings, so the highest one is the word
            d.key("DPAD_UP", 45, wait=0.15)
            found = d.find_all(d.dump(), rf"^{word}$")
            if not found:
                note(f"no word {word} along the top")
                continue
            n = min(found, key=lambda x: d.center(x)[1])
            d.tap(n)
            time.sleep(8)
            if word == "Server":
                server_words()
                continue
            j.step(f"me-{word.lower()}")
            d.key("DPAD_DOWN", 3, wait=0.6)
            j.step(f"me-{word.lower()}-down-3")
            d.key("DPAD_RIGHT", wait=1)
            j.step(f"me-{word.lower()}-choices")
            d.key("DPAD_LEFT", wait=0.8)
            j.step(f"me-{word.lower()}-row-again")
            if word == "Settings":
                d.key("DPAD_LEFT", wait=1)
                d.key("DPAD_DOWN", 3, wait=0.8)
                j.step(f"me-{word.lower()}-group")
                d.key("DPAD_RIGHT", wait=1)
                j.step(f"me-{word.lower()}-group-row")
                d.key("DPAD_CENTER", wait=4)
                j.step(f"me-{word.lower()}-opened")
                d.key("BACK", wait=2)
                j.step(f"me-{word.lower()}-back")
            if word == "Help":
                d.key("DPAD_UP", 3, wait=0.5)
                d.key("DPAD_DOWN", 2, wait=0.5)
                d.key("DPAD_CENTER", wait=3)
                j.step("me-help-opened")
                # The first Back only puts the keyboard away
                d.key("BACK", 2, wait=2)
                j.step("me-help-back")
            d.check_crash(word)
            alive(word)
    else:
        for word in ("Settings", "Server", "Help and updates"):
            d.back_to_home()
            d.press(r"^More$", timeout=6)
            d.press(rf"^{re.escape(d.USER)}$", timeout=6)
            if not d.press(rf"^{word}$", timeout=8):
                note(f"no {word} on the page")
                continue
            time.sleep(6)
            if word == "Server":
                server_words()
                continue
            j.step(f"me-{word.split()[0].lower()}")
            d.sh("input swipe 500 1700 500 700 400")
            time.sleep(1.5)
            j.step(f"me-{word.split()[0].lower()}-lower")
            d.check_crash(word)
    if d.open_place("Games"):
        time.sleep(4)
        for word in ("All", "Scores"):
            n = d.find(d.dump(), rf"^{word}$")
            if n is not None:
                d.tap(n)
                time.sleep(4)
        j.step("me-scores")
        if MODE == "tv":
            d.key("DPAD_DOWN", 3, wait=0.6)
            j.step("me-scores-down")
        d.check_crash("Scores")


def books():
    """Books with a made-up shelf (own run, only = books): every word along the top, a book, a series, and Back"""
    if not ONLY:
        return
    tv = MODE == "tv"
    if not d.open_place("Books"):
        j.problem("could not open a page from the menu", "Books")
        return
    time.sleep(9)
    j.step("bk-yours")

    def swipe():
        d.sh("input swipe 500 1700 500 800 400")
        time.sleep(1.5)

    if tv:
        d.key("DPAD_RIGHT", wait=3)
        j.step("bk-yours-listening")
        d.key("DPAD_RIGHT", 2, wait=0.5)
        time.sleep(3)
        j.step("bk-yours-manga")
        d.key("DPAD_DOWN", wait=3)
        j.step("bk-next")
        d.key("DPAD_DOWN", wait=3)
        j.step("bk-new")
        d.key("DPAD_CENTER", wait=6)
        j.step("bk-book")
        d.key("DPAD_DOWN", 2, wait=0.8)
        j.step("bk-book-down")
        d.key("BACK", wait=3)
        j.step("bk-back")
    else:
        swipe()
        j.step("bk-yours-lower")
        d.sh("input swipe 500 800 500 1700 400")
        time.sleep(1)
    for word in ("Find a book", "Series", "Manga", "My List"):
        if tv:
            d.key("DPAD_UP", 12, wait=0.15)
        found = d.find_all(d.dump(), rf"^{word}$")
        if not found:
            note(f"Books: no word {word} along the top")
            continue
        d.tap(min(found, key=lambda x: d.center(x)[1]))
        time.sleep(6)
        name = "bk-" + word.lower().replace(" ", "-")
        j.step(name)
        if tv:
            d.key("DPAD_DOWN", wait=3)
            j.step(name + "-down")
        if word == "Find a book":
            if d.press(r"^Short$", timeout=5):
                time.sleep(3)
                j.step(name + "-short")
            if tv:  # (By writer is past the edge: the last but one)
                d.key("DPAD_RIGHT", 14, wait=0.25)
                d.key("DPAD_LEFT", wait=0.5)
                d.key("DPAD_CENTER", wait=3)
            else:
                d.press(r"^By writer$", timeout=5)
                time.sleep(3)
            j.step(name + "-by-writer")
        if word == "Series" and d.press(r"^The Long Shore$", timeout=5):
            time.sleep(5)
            j.step("bk-series-opened")
            if tv:
                d.key("DPAD_RIGHT", wait=0.6)
                d.key("DPAD_CENTER", wait=5)
                j.step("bk-series-book")
                d.key("BACK", wait=3)
                j.step("bk-series-again")
            d.key("BACK", wait=3)
            j.step("bk-series-back")
        d.check_crash(f"Books, {word}")
        alive(f"Books, {word}")
    # One you're in: straight to your spot, and Back to the same card
    d.back_to_home()
    if d.open_place("Books"):
        time.sleep(5)
        if tv:
            d.key("DPAD_CENTER", wait=8)
        else:
            d.press(r"^Read$", timeout=5)
            time.sleep(8)
        j.step("bk-reader")
        d.key("BACK", wait=4)
        j.step("bk-reader-back")
        if not tv and d.press(r"^The Cartographer.s Winter$", timeout=5):
            time.sleep(6)
            j.step("bk-phone-book")
            swipe()
            j.step("bk-phone-book-lower")
    d.check_crash("Books, reading")


def browse():
    """Movies, Shows and Anime with made-up titles (own run, only = browse): the rows and every word along the top"""
    if not ONLY:
        return
    j.rows_trip()
    if MODE != "tv":
        for door in ("Movies", "Shows", "Anime"):
            if j.open_door(door):
                j.step(f"{door}-first-look")
                j.look_around(door)
    j.tabs_trip()


def main():
    dens = d.sh("wm density")
    try:
        j.DENSITY[0] = int(dens.strip().split()[-1]) / 160
    except (ValueError, IndexError):
        pass
    d.sh("pm grant %s android.permission.POST_NOTIFICATIONS" % PKG)
    d.adb("logcat", "-c")
    d.adb("logcat", "-b", "crash", "-c")
    start = time.time()
    d.sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
    d.sign_in()
    d.welcome_setup()
    for name in ["close", "later", "not now", "dismiss", "ok", "skip"]:
        n = d.find(d.dump(), rf"^{name}$")
        if n is not None:
            d.tap(n)
            time.sleep(1)
    if d.wait_for(d.DOORS_RE, 60) is None:
        d.shot("never got to Home")
        with open(f"{OUT}/logcat.txt", "w") as f:
            f.write(d.adb("logcat", "-d", "-v", "time", timeout=120))
        j.problem("robot", "never got to Home")
        return
    DEEP["timings"]["first start to Home (with sign-in)"] = round(time.time() - start, 1)
    j.step("home")
    for name, trip in (
        ("speed", speed),
        ("tricky files", tricky_files),
        ("sound and subtitles", sound_and_subtitles),
        ("resume", resume_check),
        ("next episode", next_episode),
        ("bad wifi", bad_wifi),
        ("kids", kids),
        ("switching", switching),
        ("live tv", live_tv),
        ("rough handling", rough),
        ("requests", requests),
        ("settings", settings),
        ("books", books),
        ("browse", browse),
    ):
        if ONLY and name != ONLY:
            continue
        if d.out_of_time():
            note(f"ran out of time before {name}")
            break
        d.log(f"=== {name} ===")
        try:
            j.ensure_app()
            trip()
        except Exception as e:
            j.problem("robot error", f"{name}: {repr(e)[:300]}")
    # a warm start after everything: close and open again
    d.sh(f"am force-stop {PKG}")
    start = time.time()
    d.sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
    t = d.wait_for(d.DOORS_RE + r"|Who's watching", 40)
    DEEP["timings"]["open the app again to Home"] = round(time.time() - start, 1) if t is not None else None
    j.step("reopened")
    d.check_crash("end")
    J["crashes"] = [p for p in d.REPORT["problems"] if p.get("type") in ("crash", "anr", "system popup")]
    with open(f"{OUT}/logcat.txt", "w") as f:
        f.write(d.adb("logcat", "-d", "-v", "time", timeout=120))


if __name__ == "__main__":
    try:
        main()
    finally:
        j.save()
        os.replace(f"{OUT}/journeys.json", f"{OUT}/deep.json")
        d.save_report()
