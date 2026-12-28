#!/usr/bin/env python3
"""
Benflix "normal person" robot for the TV (remote only) and the phone (finger only).

drive.py checks every screen opens and every button can be reached. This one instead walks the everyday
trips a person makes and pictures every step, so someone can look at them in order and ask "does this
feel right?": Home -> a door -> a movie -> Play -> Back -> Back, a show and its episodes, Search,
the other doors, the profile menu and Settings, and Back from Home.

At every step it notes what a person would trip over:
  - TV: nothing has the focus (you press a key and nothing seems to happen)
  - TV: after Back, the focus isn't on the poster you came from
  - buttons on top of each other (you'd press the wrong one)
  - phone: buttons smaller than a fingertip (under 40 dp)
  - a page that needs Back pressed more than once to leave

Usage: journeys.py <tv|phone> <package> <results dir>
"""
import json
import os
import re
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(__file__))
os.environ.setdefault("SMOKE", "")
import drive as d  # noqa: E402  (signing in, the screen reader, key presses)

MODE, PKG, OUT = d.MODE, d.PKG, d.OUT
J = {"mode": MODE, "steps": [], "problems": []}
d.DEADLINE = time.time() + 40 * 60
DENSITY = [2.625]


def save():
    with open(f"{OUT}/journeys.json", "w") as f:
        json.dump(J, f, indent=1)


def problem(kind, text):
    J["problems"].append({"type": kind, "text": text})
    d.log(f"PROBLEM {kind}: {text}")
    save()


def label(n):
    if n is None:
        return None
    t = n.get("text") or n.get("content-desc") or ""
    if not t:
        for c in n.iter("node"):
            t = c.get("text") or c.get("content-desc") or ""
            if t:
                break
    return t[:80]


def checks(root):
    """Things on this screen a person would trip over"""
    out = {"covered": [], "small": []}
    clickable = [n for n in d.nodes(root) if n.get("clickable") == "true"]
    boxes = [(n, d.bounds(n)) for n in clickable]
    for i, (a, ba) in enumerate(boxes):
        for b, bb in boxes[i + 1:]:
            x1, y1 = max(ba[0], bb[0]), max(ba[1], bb[1])
            x2, y2 = min(ba[2], bb[2]), min(ba[3], bb[3])
            if x2 <= x1 or y2 <= y1:
                continue
            inter = (x2 - x1) * (y2 - y1)
            area_a = (ba[2] - ba[0]) * (ba[3] - ba[1])
            area_b = (bb[2] - bb[0]) * (bb[3] - bb[1])
            small = min(area_a, area_b)
            # one inside the other is a card with a button in it (fine); a partial overlap is not
            inside = inter >= 0.95 * small
            if not inside and small and inter > 0.3 * small:
                out["covered"].append(f"{label(a)} / {label(b)}")
    if MODE == "phone":
        for n, (a, b, c, e) in boxes:
            w, h = (c - a) / DENSITY[0], (e - b) / DENSITY[0]
            if (w < 40 or h < 40) and w > 1 and h > 1:
                out["small"].append(f"{label(n)} ({int(w)}x{int(h)} dp)")
    out["covered"] = sorted(set(out["covered"]))[:20]
    out["small"] = sorted(set(out["small"]))[:20]
    return out


def step(name, **extra):
    root = d.shot("j-" + name)
    f = d.focused_node(root)
    s = {"step": name, "shot": d.shot_no[0], "focused": label(f), "focus_box": f.get("bounds") if f is not None else None}
    if root is not None:
        s.update(checks(root))
        s["texts"] = [t for t in d.texts(root) if t][:40]
    else:
        s["unreadable"] = True
    s.update(extra)
    if MODE == "tv" and root is not None and f is None:
        problem("nothing has the focus", name)
    J["steps"].append(s)
    save()
    return root, s


def open_door(name):
    if not d.open_place(name):
        problem("could not find the door", name)
        return False
    time.sleep(5)
    return True


def first_poster_tv(downs=0, rights=1):
    d.key("DPAD_DOWN", downs, wait=0.6)
    d.key("DPAD_RIGHT", rights, wait=0.6)
    time.sleep(1)
    return label(d.focused_node(d.dump()))


def first_poster_phone():
    root = d.dump()
    cards = [(n, d.bounds(n)) for n in d.nodes(root) if n.get("clickable") == "true"]
    # below the top quarter of the screen, and not under the bottom bar
    bar = d.find(root, r"^More$")
    floor = d.bounds(bar)[1] - 40 if bar is not None else 10000
    cards = [(n, x) for n, x in cards if x[1] > 500 and (x[1] + x[3]) // 2 < floor]
    # a cover is taller than wide; Keep watching and Up next are wide cards since December 2026
    tall = [(n, x) for n, x in cards if (x[3] - x[1]) > (x[2] - x[0]) * 1.2 and (x[2] - x[0]) > 150]
    wide = [(n, x) for n, x in cards if (x[2] - x[0]) > 390 and (x[3] - x[1]) > 220 and (x[2] - x[0]) > (x[3] - x[1]) * 1.3]
    if not tall and not wide:
        return None
    n, (a, b, c, e) = (tall or wide)[0]
    name = label(n) or "a cover"
    d.sh(f"input tap {(a + c) // 2} {(b + e) // 2}")
    return name


# "Play", "Resume", and on a show "Play S1 E1" or "Resume S2 E9"
PLAY_RX = r"^(Play|Resume)( S\d+ ?E\d+)?$|^Play from start$"


def press_play():
    """TV: walk the focus onto Play with the remote and press OK (a tap can land on a
    cast picture instead). Phone: tap it."""
    if MODE != "tv":
        return d.press(PLAY_RX, timeout=6)
    if d.find(d.dump(), PLAY_RX) is None:
        return False
    # going back up the page ends on the Back button, one above Play
    for move in [None, "DPAD_DOWN", "DPAD_LEFT", "DPAD_LEFT", "DPAD_LEFT", "DPAD_DOWN"]:
        if move:
            d.key(move, wait=0.6)
        if re.search(PLAY_RX, label(d.focused_node(d.dump())) or "", re.I):
            d.key("DPAD_CENTER", wait=1.5)
            return True
    return d.press(PLAY_RX, timeout=3)


def keyboard_showing():
    return "mInputShown=true" in d.sh("dumpsys input_method")


def movie_trip(door):
    """A door -> scroll a bit -> open a poster -> look around -> Play -> Back -> Back"""
    if not open_door(door):
        return
    step(f"{door}-door")
    if MODE == "tv":
        picked = first_poster_tv()
        step(f"{door}-poster-focused", picked=picked)
        d.key("DPAD_CENTER", wait=1)
    else:
        d.sh("input swipe 500 1600 500 1000 400")
        time.sleep(1.5)
        step(f"{door}-door-scrolled")
        picked = first_poster_phone()
    t = d.wait_for(PLAY_RX + r"|^Episodes$|^Overview$|More like this", 25)
    root, s = step(f"{door}-title-page", opened=picked, seconds=t)
    if t is None:
        problem("title page didn't open (or has no Play/Overview)", f"{door}: {picked}")
    if MODE == "tv":
        # where does the focus land, and what does pressing down walk through?
        for i in range(1, 5):
            d.key("DPAD_DOWN", wait=0.8)
            step(f"{door}-title-down-{i}")
        d.key("DPAD_UP", 6, wait=0.4)
        step(f"{door}-title-back-up")
    else:
        for i in range(1, 3):
            d.sh("input swipe 500 1700 500 700 400")
            time.sleep(1.2)
            step(f"{door}-title-scrolled-{i}")
        d.sh("input swipe 500 600 500 2000 300")
        d.sh("input swipe 500 600 500 2000 300")
        time.sleep(1)
    played = press_play()
    if played:
        time.sleep(10)
        step(f"{door}-playing")
        if MODE == "tv":
            d.key("DPAD_CENTER", wait=1.2)
        else:
            d.sh("input tap 540 1100")
            time.sleep(1)
        step(f"{door}-player-controls")
        if MODE == "tv":
            d.key("DPAD_RIGHT", wait=1)
            step(f"{door}-player-right")
            d.key("DPAD_DOWN", wait=1)
            step(f"{door}-player-down")
            time.sleep(3)  # the controls put themselves away, then Up must land on the seek bar
            # The controls only stay a second and a picture over adb takes two, so the TV takes it itself, right after
            # the press: once with the remote on the bar, once more after Right moved it along.
            for name, more in (("up", ""), ("right", "input keyevent DPAD_RIGHT; sleep 0.3; ")):
                d.sh(f"input keyevent DPAD_UP; sleep 0.4; {more}screencap -p /sdcard/bar.png")
                with open(f"{d.OUT}/{d.shot_no[0]:03d}-j-{door.lower()}-player-{name}-on-bar.png", "wb") as f:
                    f.write(subprocess.run(["adb", "exec-out", "cat", "/sdcard/bar.png"], capture_output=True).stdout)
                time.sleep(3)
            step(f"{door}-player-up")
        d.key("BACK", wait=2)
        _, s1 = step(f"{door}-player-back-1")
        presses = 1
        while presses < 4 and d.find(d.dump(), PLAY_RX + r"|^Overview$|^Episodes$") is None:
            d.key("BACK", wait=2)
            presses += 1
            step(f"{door}-player-back-{presses}")
        if presses > 2:
            problem("Back from the player takes many presses", f"{door}: {presses} presses to get back to the title page")
    else:
        problem("no Play button on the title page's first screen", f"{door}: {picked}")
    d.key("BACK", wait=2)
    root, s = step(f"{door}-back-to-door")
    # after playing, Continue watching reorders itself, so a moved focus isn't a fault then
    if MODE == "tv" and picked and t is not None and not played and s.get("focused") != picked:
        problem("Back doesn't return to the poster you opened", f"{door}: opened '{picked}', focus came back on '{s.get('focused')}'")


def look_around(name):
    """A few steps down (and across on TV) with a picture each, on whatever page is open"""
    if MODE == "tv":
        d.key("DPAD_DOWN", 2, wait=0.8)
        step(f"{name}-down")
        d.key("DPAD_RIGHT", 2, wait=0.7)
        step(f"{name}-right")
    else:
        d.sh("input swipe 500 1700 500 800 400")
        time.sleep(1.5)
        step(f"{name}-scrolled")


def tabs_trip():
    """The other words of Movies, Shows and Anime (Find a movie, Movie sets, This week), and inside one set"""
    for door, tabs in (
        ("Movies", [r"^Find a movie$", r"^Funny$", r"^Movie sets$"]),
        ("Shows", [r"^Find a show$", r"^Short episodes$"]),
        ("Anime", [r"^This week$", r"^Find an anime$", r"^Dubbed$"]),
    ):
        for rx in tabs:
            if d.out_of_time():
                return
            # each tab starts from its door, so one that won't open doesn't cost the next
            if not open_door(door):
                break
            word = re.sub(r"[^A-Za-z]", "", rx.split("(")[0])
            name = f"{door}-{word}"
            # Funny, Short episodes and Dubbed are words inside Find a movie, Find a show and Find an anime
            if re.match(r"\^(Funny|Short episodes|Dubbed)", rx):
                tops = [n for n in d.nodes(d.dump()) if re.match(r"Find an? ", n.get("text") or "") and 0 < d.bounds(n)[1] < 500]
                if tops:
                    d.tap(tops[0])
                    time.sleep(3)
            # the tab line is at the top; the bottom bar and the side menu say Shows too
            hits = [n for n in d.nodes(d.dump()) if re.search(rx, n.get("text") or "", re.I) and 0 < d.bounds(n)[1] < 700]
            if not hits:
                problem("could not find the tab", name)
                continue
            d.tap(max(hits, key=lambda n: d.bounds(n)[0]) if MODE == "tv" else hits[0])
            time.sleep(4)
            step(name)
            look_around(name)
            if word != "Moviesets":
                continue
            if MODE == "tv":
                d.key("DPAD_CENTER", wait=1)
                picked = "the lit one"
            else:
                picked = first_poster_phone()
            if d.wait_for(r"in order$", 15) is None:
                # the demo server may have no sets at all
                step("collection-did-not-open", opened=picked)
                continue
            step("collection-page", opened=picked)
            look_around("collection")
            d.key("BACK", wait=2)
            step("collection-back")


def rows_trip():
    """TV: down the rows of Movies, Shows and Anime (the top half stays and describes the lit cover), then Back"""
    if MODE != "tv":
        return
    for door in ("Movies", "Shows", "Anime"):
        if d.out_of_time() or not open_door(door):
            return
        step(f"{door}-first-look")
        for i in range(1, 4):
            d.key("DPAD_DOWN", wait=1.5)
            step(f"{door}-down-{i}")
        d.key("DPAD_RIGHT", 2, wait=0.6)
        time.sleep(1.5)
        step(f"{door}-right-2")
        d.key("BACK", wait=2)
        step(f"{door}-back-from-row")


def covers_trip():
    """Music, Books and Games: down the rows, the page of the lit cover and back; a song playing; Party games"""
    for door in ("Music", "Books", "Games"):
        if d.out_of_time() or not open_door(door):
            continue
        step(f"{door}-first-look")
        if MODE == "tv":
            d.key("DPAD_RIGHT", 1, wait=0.6)
            time.sleep(1.5)
            step(f"{door}-right")
            d.key("DPAD_DOWN", wait=1.5)
            step(f"{door}-down")
            # (with one row only, Down stays where it is and Up would go to the words at the top)
            moved = J["steps"][-1].get("focused") != J["steps"][-2].get("focused")
            if moved:
                d.key("DPAD_UP", wait=1.5)
            if door == "Music":
                # (the second cover is an empty playlist on the pretend server; Liked songs, the first, plays)
                d.key("DPAD_LEFT", wait=1)
            d.key("DPAD_CENTER", wait=1)
        else:
            d.sh("input swipe 500 1600 500 1100 400")
            time.sleep(1.5)
            if door != "Music":
                first_poster_phone()
            else:
                d.press(r"^Liked songs$", timeout=8)
        time.sleep(5)
        step(f"{door}-opened")
        if door == "Music":
            # (OK on a cover plays it: the player is open now)
            time.sleep(4)
            step("Music-now-playing")
            if MODE == "tv":
                d.key("DPAD_UP", 2, wait=0.8)
                step("Music-player-songs")
                d.key("BACK", wait=1.5)
                step("Music-player-back-to-play")
            if d.press(r"^Words$", timeout=8):
                time.sleep(2)
                step("Music-player-words")
            if open_door("Music"):
                step("Music-while-playing")
                for word in ("Yours", "New music"):
                    if d.press(f"^{word}$", timeout=8):
                        time.sleep(5)
                        step(f"Music-{word.split()[0].lower()}")
                        if MODE == "tv":
                            d.key("DPAD_DOWN", 2, wait=1)
                            step(f"Music-{word.split()[0].lower()}-down")
            continue
        if MODE == "tv":
            look_around(f"{door}-opened")
        d.key("BACK", wait=2)
        step(f"{door}-back")
    if open_door("Games") and d.press(r"^All$", timeout=8):
        time.sleep(2)
        step("Games-all")
        if d.press(r"^Party$", timeout=8):
            time.sleep(2)
            step("Games-party")
            if MODE == "tv":
                d.key("DPAD_DOWN", 1, wait=1)
                step("Games-party-ember-lit")
                d.key("DPAD_DOWN", 1, wait=1.5)
                step("Games-party-down")


def around_trip():
    """Getting around: the jump list, Genre and Watched on All, Next on a TV's title page, a genre in About, the lit tab again"""
    if not open_door("Movies") or not d.press(r"^All$", timeout=8):
        return
    time.sleep(3)
    step("around-all")
    if MODE == "tv":
        # from the covers, Right past the last one lands on the jump list
        d.key("DPAD_DOWN", 2, wait=0.8)
        step("around-in-grid")
        d.key("DPAD_RIGHT", 9, wait=0.4)
        step("around-on-list")
        d.key("DPAD_DOWN", 2, wait=0.5)
        step("around-list-down")
        d.key("DPAD_CENTER", wait=2)
        step("around-jumped")
    else:
        w, h = [int(x) for x in re.findall(r"(\d+)x(\d+)", d.sh("wm size"))[-1]]
        d.sh(f"input swipe {w - 30} {int(h * .3)} {w - 30} {int(h * .6)} 900")
        time.sleep(1)
        step("around-slid")
        for i in (1, 2):
            tab = d.find(d.dump(), r"^Movies$")
            tabs = [n for n in d.nodes(d.dump()) if n.get("text") == "Movies" and d.bounds(n)[1] > h * .8]
            if tabs or tab is not None:
                d.tap(tabs[0] if tabs else tab)
            time.sleep(3)
            step(f"around-tab-again-{i}")
        d.press(r"^All$", timeout=8)
        time.sleep(3)
    for pick in ("Genre", "Watched"):
        if d.press(rf"^{pick}\W", timeout=8):
            time.sleep(2)
            step(f"around-pick-{pick}")
            d.key("BACK", wait=2)
    if not open_door("Movies"):
        return
    if MODE == "tv":
        first_poster_tv()
        d.key("DPAD_CENTER", wait=1)
    else:
        d.sh("input swipe 500 1600 500 1000 400")
        time.sleep(1.5)
        first_poster_phone()
    if d.wait_for(PLAY_RX, 25) is None:
        problem("title page didn't open (or has no Play)", "around trip")
        return
    if MODE == "tv":
        time.sleep(2)
        d.key("DPAD_UP", wait=1)
        step("around-title-up")
        for i in (1, 2):
            d.key("DPAD_CENTER", wait=6)
            step(f"around-next-{i}")
        d.key("DPAD_DOWN", wait=1)
        step("around-next-down")
        d.key("BACK", wait=4)
        step("around-back-to-row")
        d.key("DPAD_CENTER", wait=6)
    about = d.find(d.dump(), r"^About$")
    if about is not None:
        d.tap(about)
        time.sleep(2)
        step("around-about")
        if MODE == "tv":
            d.key("DPAD_DOWN", wait=0.8)
            d.key("DPAD_RIGHT", wait=0.8)
            step("around-about-links")
        for genre in (r"^(Animation|Comedy|Drama|Adventure|Action|Fantasy|Family|Horror|Science Fiction)$",):
            if d.press(genre, timeout=6):
                time.sleep(4)
                step("around-genre-page")


def title_tabs_trip():
    """Every tab on a movie's and a show's page (More like this, About, Bonus...), and back up to the buttons"""
    for door in ("Movies", "Shows"):
        if d.out_of_time() or not open_door(door):
            return
        if MODE == "tv":
            first_poster_tv()
            d.key("DPAD_CENTER", wait=1)
        else:
            d.sh("input swipe 500 1600 500 1000 400")
            time.sleep(1.5)
            first_poster_phone()
        if d.wait_for(PLAY_RX, 25) is None:
            problem("title page didn't open (or has no Play)", f"{door}: tabs trip")
            continue
        for word in ("Watch order", "Bonus", "More like this", "About"):
            n = d.find(d.dump(), rf"^{word}$")
            if n is None:
                continue
            d.tap(n)
            time.sleep(2)
            name = f"{door}-tab-{word.replace(' ', '')}"
            step(name)
            look_around(name)
            if MODE == "tv":
                d.key("DPAD_UP", 5, wait=0.5)
                step(f"{name}-up-again")
            else:
                d.sh("input swipe 500 600 500 2000 300")
                time.sleep(1)
        d.key("BACK", wait=2)


def frame_work(text):
    """From Android's frame list: how long the app itself worked on each frame, and how long drawing it took after that.
    A pretend TV draws without a graphics chip, so only the first says something about the app."""
    head, own, draw = None, [], []
    for line in text.splitlines():
        cells = line.strip().rstrip(",").split(",")
        if cells[0] == "Flags":
            head = cells
        elif head and len(cells) == len(head) and cells[0].isdigit():
            f = dict(zip(head, map(int, cells)))
            if f["Flags"] == 0 and f["FrameCompleted"] > f["SyncQueued"] > f["HandleInputStart"] > 0:
                own.append((f["SyncQueued"] - f["HandleInputStart"]) / 1e6)
                draw.append((f["FrameCompleted"] - f["SyncQueued"]) / 1e6)
    return own, draw


def letter_timing(rounds=6):
    """TV: types with the remote like a person in a hurry (OK, Right, OK, Right...) and has Android time every frame.
    Also works on builds from before the new Search, so the two can be laid side by side."""
    own, draw = [], []
    for n in range(rounds):
        d.sh(f"dumpsys gfxinfo {PKG} reset")
        # From the A to the F
        d.sh("for i in 1 2 3 4 5; do input keyevent 23; input keyevent 22; done", timeout=60)
        time.sleep(0.3)
        o, w = frame_work(d.sh(f"dumpsys gfxinfo {PKG} framestats"))
        d.log(f"letter presses, round {n + 1}: own work {[round(x) for x in o]} drawing {[round(x) for x in w]}")
        own += o
        draw += w
        time.sleep(3)
        if n == 0:
            step("search-five-letters")
        # Holding Delete isn't something the robot can do everywhere, so Backspace takes them off again
        d.sh("for i in 1 2 3 4 5; do input keyevent 67; done", timeout=60)
        d.key("DPAD_LEFT", 5, wait=0.2)
        time.sleep(2)

    def at(times, share):
        return round(sorted(times)[min(len(times) - 1, int(len(times) * share))], 1) if times else None

    found = {
        "frames": len(own),
        "own_half_ms": at(own, 0.5),
        "own_slow_ms": at(own, 0.9),
        "drawing_half_ms": at(draw, 0.5),
        "drawing_slow_ms": at(draw, 0.9),
    }
    J["letters"] = found
    d.log(f"letter presses: {found}")


def search_trip():
    # Search lives in the menu since the redesign (TV: side menu, phone: bottom bar or More)
    if not d.open_place("Search"):
        problem("could not find Search", "menu")
        return
    time.sleep(3)
    root, _ = step("search-open")
    if MODE == "tv":
        on = label(d.focused_node(root))
        if on != "A":
            problem("Search doesn't open on the letters", f"focus: {on}")
        letter_timing()
        root, _ = step("search-empty-again")
        if label(d.focused_node(root)) != "A":
            problem("robot", "typing five letters and going back Left didn't end on the A")
        # Then t, h, e with the remote
        for c in "THE":
            if not d.press(f"^{c}$", timeout=3):
                problem("could not press a letter", c)
    else:
        edit = [n for n in d.nodes(root) if n.get("class", "").endswith("EditText")]
        if edit:
            d.touch_tap(edit[0])
            time.sleep(1)
        d.sh("input text 'the'")
    time.sleep(4)
    root, _ = step("search-typed")
    if d.find(root, r"^the$") is None:
        problem("robot", "could not type in Search, so the search trip was skipped")
        if keyboard_showing():
            d.key("BACK", wait=1)
        return
    if MODE == "tv":
        # The letters stand at the left and the covers at the right, so a person goes Right
        d.key("DPAD_RIGHT", 6, wait=0.4)
        root, _ = step("search-covers")
        if d.find(root, r"^Q$") is None:
            problem("the letters went away", "they must always be there, also while you are on the covers")
        d.key("DPAD_DOWN", wait=1)
        step("search-second-row")
        d.key("DPAD_UP", wait=1)
        for _ in range(8):
            d.key("DPAD_RIGHT", wait=0.4)
        root, _ = step("search-row-end")
        if label(d.focused_node(root)) and d.find(root, r"^See all$") is not None:
            d.key("DPAD_CENTER", wait=2)
            step("search-see-all")
            d.key("BACK", wait=2)
            step("search-see-all-back")
        d.key("BACK", wait=1.5)
        root, _ = step("search-back-on-letters")
        on = label(d.focused_node(root)) or ""
        if len(on) != 1:
            problem("Back from the covers doesn't go to the letters", f"focus: {on}")
        d.key("DPAD_RIGHT", 6, wait=0.4)
        d.key("DPAD_LEFT", 8, wait=0.3)
        d.key("DPAD_RIGHT", 7, wait=0.4)
        picked = label(d.focused_node(d.dump()))
        d.key("DPAD_CENTER", wait=1)
    else:
        if keyboard_showing():
            d.key("BACK", wait=1)
        time.sleep(1)
        step("search-keyboard-closed")
        picked = first_poster_phone()
    time.sleep(4)
    step("search-opened-result", picked=picked)
    d.key("BACK", wait=3)
    root, s = step("search-back")
    if d.find(root, r"^the$") is None:
        problem("Back from a search result forgets what you typed", str(s.get("texts", [])[:8]))
    elif MODE == "tv":
        on = label(d.focused_node(root)) or ""
        if len(on) <= 1:
            problem("Back from a search result loses the cover", f"focus: {on}")
        # A name spelled wrong
        d.key("BACK", wait=1)
        d.sh("for i in 1 2 3; do input keyevent 67; done")
        d.sh("input text 'nosferatoo'")
        time.sleep(5)
        step("search-spelled-wrong")


def other_doors():
    for door in ["Live TV", "Music", "Games", "Books"]:
        if d.out_of_time():
            return
        if not open_door(door):
            continue
        name = door.replace(" ", "")
        step(f"{name}-door")
        if MODE == "tv":
            d.key("DPAD_DOWN", 2, wait=0.7)
            step(f"{name}-down-2")
            d.key("DPAD_RIGHT", 2, wait=0.7)
            step(f"{name}-right-2")
        else:
            d.sh("input swipe 500 1700 500 800 400")
            time.sleep(1.5)
            step(f"{name}-scrolled")
        d.key("BACK", wait=2)
        root, s = step(f"{name}-back-1")


def profile_and_settings():
    d.back_to_home()
    if MODE == "tv":
        # Your picture is at the bottom of the side menu since the redesign
        if not d.tv_open_profile():
            problem("could not find the profile picture", "side menu")
    else:
        root = d.dump()
        # the profile picture: the clickable thing furthest right in the top bar
        best = None
        for n in d.nodes(root):
            if n.get("clickable") == "true":
                a, b, c, e = d.bounds(n)
                if e < 400 and (best is None or c > d.bounds(best)[2]):
                    best = n
        if best is not None:
            d.touch_tap(best)
            time.sleep(1.5)
    step("profile-menu")
    if d.press(r"^Settings$", timeout=6):
        time.sleep(2)
        step("settings")
        if MODE == "tv":
            d.key("DPAD_DOWN", 5, wait=0.5)
            step("settings-down-5")
        else:
            d.sh("input swipe 500 1700 500 700 400")
            time.sleep(1)
            step("settings-scrolled")
        d.key("BACK", wait=2)
        step("settings-back-1")
        d.key("BACK", wait=2)
        step("settings-back-2")


def home_walk():
    d.back_to_home()
    root, s = step("home-first-look")
    if MODE == "tv":
        for i in range(1, 7):
            d.key("DPAD_DOWN", wait=0.8)
            step(f"home-down-{i}")
        d.key("DPAD_RIGHT", 3, wait=0.6)
        step("home-right-3")
        d.key("BACK", wait=1.5)
        step("home-back-from-row")
        # Back once more stands on the words at the top: What fits tonight and Choose your rows
        for name, rx in (("fits", r"^What fits tonight$"), ("rows", r"^Choose your rows$")):
            d.back_to_home()
            time.sleep(2)
            d.key("DPAD_UP", 7, wait=0.4)
            for _ in range(3):
                if re.search(rx, label(d.focused_node(d.dump())) or "", re.I):
                    break
                d.key("DPAD_RIGHT", wait=0.5)
            step(f"home-words-{name}")
            d.key("DPAD_CENTER", wait=4)
            step(f"home-{name}")
            d.key("DPAD_DOWN", 2, wait=0.8)
            step(f"home-{name}-down-2")
        # The menu: stop on a place and its picture shows
        d.back_to_home()
        if d.tv_menu_open():
            d.key("DPAD_DOWN", 2, wait=0.5)
            time.sleep(2)
            step("menu-picture")
            d.key("DPAD_DOWN", 4, wait=0.5)
            time.sleep(2)
            step("menu-picture-2")
            # Requests is the longest name: lit, it must still show in full
            d.key("DPAD_DOWN", 2, wait=0.5)
            time.sleep(1)
            step("menu-requests")
    else:
        for i in range(1, 5):
            d.sh("input swipe 500 1700 500 700 400")
            time.sleep(1.2)
            step(f"home-scroll-{i}")
        d.sh("input swipe 500 600 500 2000 300")
        for name, rx in (("fits", r"^What fits tonight$"), ("rows", r"^Choose your rows$"), ("more", r"^More$")):
            d.back_to_home()
            time.sleep(2)
            if d.press(rx, timeout=6):
                time.sleep(3)
                step(f"home-{name}")


def back_from_home():
    d.back_to_home()
    d.key("BACK", wait=2)
    root, s = step("home-press-back")
    J["back_from_home"] = s.get("texts", [])[:10]
    if not d.app_running():
        J["back_from_home"] = "app closed straight away"


def signin_trip():
    """Sign-in from scratch (2026-12-27): Who's watching, Someone new, typing, the PIN and the server list"""
    d.back_to_home()
    # The page behind your own picture (TV: the last thing in the side menu, phone: the first thing on More)
    if MODE == "tv":
        d.tv_open_profile()
    else:
        d.press(r"^More$", timeout=6)
        d.press(r"^Your page", timeout=6)
    d.press(r"^Switch( profile)?$", timeout=8)
    if d.wait_for(r"Who's watching", 20) is None:
        problem("couldn't get to Who's watching", "")
        return
    time.sleep(3)
    step("who")
    if MODE == "tv":
        d.key("DPAD_RIGHT", wait=1.5)
        step("who-next")
    if d.press(r"^Someone new$", timeout=8):
        time.sleep(4)
        step("new-square")
        if d.press(r"^Type it here( for now)?$", timeout=5):
            time.sleep(2)
            step("new-type")
        d.key("BACK", wait=2)
        d.key("BACK", wait=2)
        step("new-back")


def ensure_app():
    """Back on Home closes the app on a phone (like most apps): open it again so the next trip can start"""
    top = d.sh("dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity'")
    if PKG not in top:
        J["steps"].append({"step": "app was closed; opening it again"})
        d.sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
        time.sleep(6)
        d.sign_in()


def main():
    dens = d.sh("wm density")
    try:
        DENSITY[0] = int(dens.strip().split()[-1]) / 160
    except (ValueError, IndexError):
        pass
    d.sh("pm grant %s android.permission.POST_NOTIFICATIONS" % PKG)
    d.adb("logcat", "-c")
    d.adb("logcat", "-b", "crash", "-c")
    d.sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
    for i in range(3):
        time.sleep(3)
        step(f"start-{i}")
    # Glowfin's own crash report box at start: keep the phone's log of what crashed, then say "Do not send" and go on
    if d.find(d.dump(), r"Glowfin has crashed") is not None:
        problem("crash", "Glowfin crash report box showed at start")
        with open(f"{OUT}/crash-at-start.txt", "w") as f:
            f.write(d.adb("logcat", "-d", "-b", "all", "-v", "time", timeout=120))
        n = d.find(d.dump(), r"^Do not send$")
        if n is not None:
            d.tap(n)
        else:
            d.sh("input keyevent 4")
        time.sleep(4)
        d.sh(f"am start -W -n {PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
        time.sleep(6)
        step("after-crash-box")
    d.sign_in()
    step("after-sign-in")
    d.welcome_setup()
    for name in ["close", "later", "not now", "dismiss", "ok", "skip"]:
        n = d.find(d.dump(), rf"^{name}$")
        if n is not None:
            d.tap(n)
            time.sleep(1)
    if d.wait_for(d.DOORS_RE, 60) is None:
        step("never-got-to-home")
        problem("robot", "never got to Home")
        with open(f"{OUT}/logcat.txt", "w") as f:
            f.write(d.adb("logcat", "-d", "-b", "all", "-v", "time", timeout=120))
        return
    # Search goes last: on TV the remote can get held on the search box once it has letters in
    # it (Left and Right move the cursor), which used to cost every trip after it.
    trips = (home_walk, lambda: movie_trip("Movies"), lambda: movie_trip("Shows"), tabs_trip, title_tabs_trip, around_trip, other_doors, profile_and_settings, back_from_home, search_trip)
    if os.environ.get("TRIPS") == "home":
        trips = (home_walk, back_from_home)
    elif os.environ.get("TRIPS") == "signin":
        trips = (signin_trip,)
    elif os.environ.get("TRIPS") == "titles":
        trips = (rows_trip, lambda: movie_trip("Movies"), lambda: movie_trip("Shows"), title_tabs_trip)
    elif os.environ.get("TRIPS") == "covers":
        trips = (covers_trip,)
    elif os.environ.get("TRIPS") == "search":
        trips = (search_trip,)
    elif os.environ.get("TRIPS") == "around":
        trips = (around_trip,)
    for trip in trips:
        if d.out_of_time():
            break
        try:
            ensure_app()
            trip()
        except Exception as e:  # keep going: one broken trip shouldn't hide the rest
            problem("robot error", repr(e)[:300])
    d.check_crash("end")
    J["crashes"] = [p for p in d.REPORT["problems"] if p.get("type") in ("crash", "anr", "system popup")]
    with open(f"{OUT}/logcat.txt", "w") as f:
        f.write(d.adb("logcat", "-d", "-v", "time", timeout=120))


if __name__ == "__main__":
    try:
        main()
    finally:
        save()
        d.save_report()
