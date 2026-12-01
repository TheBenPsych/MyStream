#!/usr/bin/env python3
"""
Search check robot (TV, remote only). Ben 2026-12-01: "the normal search area is broken after a watch,
navigation doesn't work, and it's very slow moving between letters".

Walks Search before and after watching something, three ways, and after each one presses the arrows to see
whether the focus still moves (and how long a run of Right presses takes to land).

Usage: searchcheck.py tv <package> <results dir>
"""
import json
import os
import sys
import time

sys.path.insert(0, os.path.dirname(__file__))
os.environ.setdefault("SMOKE", "")
import drive as d  # noqa: E402
import journeys as j  # noqa: E402

OUT = d.OUT
R = {"checks": []}
d.DEADLINE = time.time() + 40 * 60
j.d.DEADLINE = d.DEADLINE


def save():
    with open(f"{OUT}/searchcheck.json", "w") as f:
        json.dump(R, f, indent=1)


def focus_label():
    return j.label(d.focused_node(d.dump()))


def focus_box():
    f = d.focused_node(d.dump())
    return f.get("bounds") if f is not None else None


def moves(name):
    """Press each arrow and note where the focus went (None = nothing has the focus)"""
    out = {"name": name, "start": focus_label(), "start_box": focus_box(), "moves": []}
    for k in ["DPAD_RIGHT", "DPAD_RIGHT", "DPAD_LEFT", "DPAD_DOWN", "DPAD_UP", "DPAD_UP", "DPAD_RIGHT"]:
        d.key(k, wait=0.9)
        out["moves"].append([k, focus_label(), focus_box()])
    j.step(name + "-after-moves")
    # A quick run of 8 Right presses (a person walking along the letters): where does it land, and when
    before = focus_label()
    t0 = time.time()
    d.sh("input keyevent " + " ".join(["22"] * 8))
    sent = round(time.time() - t0, 2)
    landed = []
    for _ in range(6):
        time.sleep(0.5)
        landed.append(focus_label())
    out["run_of_8_right"] = {"from": before, "seconds_to_send": sent, "every_half_second": landed}
    R["checks"].append(out)
    save()
    d.log(f"MOVES {name}: {json.dumps(out)[:600]}")
    return out


def gfx_reset():
    d.sh(f"dumpsys gfxinfo {d.PKG} reset")


def gfx_read():
    out = d.sh(f"dumpsys gfxinfo {d.PKG}")
    keep = [ln.strip() for ln in out.splitlines() if any(k in ln for k in (
        "Total frames", "Janky frames", "50th", "90th", "95th", "99th", "Slow UI", "Slow issue draw"))]
    return keep[:10]


def burst(name, key="22", n=8):
    """n presses sent together (as fast as possible), then n presses one at a time, with frame timings"""
    res = {"name": name}
    start = focus_label()
    gfx_reset()
    d.sh("input keyevent " + " ".join([key] * n))
    time.sleep(3)
    res["together"] = [start, focus_label()]
    back = {"22": "21", "21": "22", "20": "19", "19": "20"}[key]
    d.sh("input keyevent " + " ".join([back] * n))
    time.sleep(3)
    start = focus_label()
    t0 = time.time()
    for _ in range(n):
        d.sh(f"input keyevent {key}")
    res["one_by_one"] = [start, focus_label(), round(time.time() - t0, 2)]
    time.sleep(1)
    res["frames"] = gfx_read()
    R["checks"].append(res)
    save()
    d.log(f"BURST {name}: {json.dumps(res)}")
    j.step(name)


def calib():
    """The same quick presses on Home, the Search letters and the Search results"""
    d.back_to_home()
    time.sleep(3)
    d.key("DPAD_DOWN", 2, wait=0.8)
    burst("home-row")
    d.open_place("Search")
    time.sleep(3)
    d.key("DPAD_RIGHT", wait=0.8)
    burst("search-letters")
    d.sh("input text the")
    time.sleep(4)
    burst("search-letters-typed")
    into_results()
    burst("search-results")


def type_the():
    d.sh("input text the")
    time.sleep(4)
    j.step("typed")


def into_results():
    for _ in range(4):
        d.key("DPAD_DOWN", wait=0.9)
        f = d.focused_node(d.dump())
        b = d.bounds(f) if f is not None else None
        # a poster: taller than wide
        if b and (b[3] - b[1]) > (b[2] - b[0]) * 1.2:
            return j.label(f)
    return focus_label()


def watch_from_title():
    t = d.wait_for(r"^Play$|^Resume$|^Episodes$|^Overview$|More like this", 25)
    j.step("title-page", seconds=t)
    played = j.press_play()
    if not played:
        j.problem("no play", "no Play on the title page")
        return False
    time.sleep(12)
    j.step("playing")
    d.key("BACK", wait=2)
    for _ in range(3):
        if d.find(d.dump(), r"^Play$|^Resume$|^Overview$|^Episodes$") is not None:
            break
        d.key("BACK", wait=2)
    j.step("back-on-title")
    return True


def trip_a():
    """Search -> type -> a result -> Play -> Back to the title -> Back to Search"""
    d.open_place("Search")
    time.sleep(3)
    j.step("a-search-open")
    moves("a-fresh")
    d.key("DPAD_LEFT", 12, wait=0.2)
    d.key("DPAD_RIGHT", wait=0.6)
    type_the()
    picked = into_results()
    j.step("a-result-focused", picked=picked)
    d.key("DPAD_CENTER", wait=2)
    watch_from_title()
    d.key("BACK", wait=3)
    j.step("a-back-on-search")
    moves("a-after-watch")


def trip_b():
    """Search results -> the remote's Play button on a card -> Back -> Search"""
    d.open_place("Search")
    time.sleep(3)
    j.step("b-search-open")
    picked = into_results()
    j.step("b-result-focused", picked=picked)
    d.key("MEDIA_PLAY_PAUSE", wait=1)
    time.sleep(12)
    j.step("b-playing")
    d.key("BACK", wait=3)
    j.step("b-back-1")
    if d.find(d.dump(), r"^Play$|^Resume$") is not None:
        d.key("BACK", wait=3)
    j.step("b-back-on-search")
    moves("b-after-watch")


def trip_c():
    """Movies -> a movie -> Play -> Back -> Back, then Search from the side menu"""
    if not d.open_place("Movies"):
        return
    time.sleep(5)
    j.first_poster_tv()
    d.key("DPAD_CENTER", wait=2)
    watch_from_title()
    d.key("BACK", wait=2)
    d.open_place("Search")
    time.sleep(3)
    j.step("c-search-open")
    moves("c-search-after-watch")


def main():
    d.sh("pm grant %s android.permission.POST_NOTIFICATIONS" % d.PKG)
    d.adb("logcat", "-c")
    d.sh(f"am start -W -n {d.PKG}/com.github.damontecres.wholphin.MainActivity", timeout=90)
    time.sleep(8)
    d.sign_in()
    d.welcome_setup()
    for name in ["close", "later", "not now", "dismiss", "ok", "skip"]:
        n = d.find(d.dump(), rf"^{name}$")
        if n is not None:
            d.tap(n)
            time.sleep(1)
    if d.wait_for(d.DOORS_RE, 60) is None:
        j.step("never-got-to-home")
        return
    for trip in (calib, trip_b, trip_a):
        if d.out_of_time():
            break
        try:
            j.ensure_app()
            trip()
        except Exception as e:
            j.problem("robot error", repr(e)[:300])
    with open(f"{OUT}/logcat.txt", "w") as f:
        f.write(d.adb("logcat", "-d", "-v", "time", timeout=120))


if __name__ == "__main__":
    try:
        main()
    finally:
        save()
        j.save()
        d.save_report()
