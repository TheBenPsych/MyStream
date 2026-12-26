#!/usr/bin/env python3
"""
Where does the time go? Records which parts of Glowfin's own code run while the TV emulator opens the app and walks
around, and prints it to the job log. speed.py says THAT something is slow, this says WHY.

Usage: why_slow.py <package> <results dir>
       why_slow.py <package> <results dir> <before.apk> <after.apk>   walks both builds in turns on the same TV and
                                                                      prints how long each picture took
Needs a build made with -dontobfuscate and <profileable android:shell="true"/> (profile.yml does both).
"""
import collections
import re
import struct
import sys
import time

PKG, OUT = sys.argv[1], sys.argv[2]
BUILDS = sys.argv[3:5]
sys.argv = [sys.argv[0], "tv", PKG, OUT]
import drive as d  # noqa: E402

ACT = f"{PKG}/com.github.damontecres.wholphin.MainActivity"
APP = "com.github.damontecres.wholphin"
WALK = ["DPAD_DOWN"] * 4 + ["DPAD_RIGHT"] * 6 + ["DPAD_LEFT"] * 3 + ["DPAD_DOWN"] * 2 + ["DPAD_UP"] * 6
PAGES = ["Home", "Movies", "Shows", "Anime", "Live TV", "Music", "Games", "Books", "Requests", "Search"]
SAMPLE_US = 1000


def read_trace(path):
    """An Android method trace -> {thread name: [(stack as a tuple of methods, microseconds of processor time)]}"""
    raw = open(path, "rb").read()
    end = raw.index(b"*end\n") + 5
    head = raw[:end].decode("utf-8", "replace")
    threads, methods, part = {}, {}, None
    for line in head.splitlines():
        if line.startswith("*"):
            part = line[1:]
        elif part == "threads":
            n, name = line.split("\t", 1)
            threads[int(n)] = name
        elif part == "methods":
            f = line.split("\t")
            methods[int(f[0], 16)] = f[1] + "." + f[2]
    magic, version, offset = struct.unpack_from("<IHH", raw, end)
    size = struct.unpack_from("<H", raw, end + 16)[0] if version >= 3 else 9
    stacks, last = collections.defaultdict(list), {}
    spent = collections.defaultdict(collections.Counter)
    for at in range(end + offset, len(raw) - size + 1, size):
        tid, method, cpu = struct.unpack_from("<HII", raw, at)
        stack = stacks[tid]
        if stack and cpu > last.get(tid, cpu):
            spent[tid][tuple(stack)] += cpu - last[tid]
        last[tid] = cpu
        if method & 3 == 0:
            stack.append(methods.get(method & ~3, "?"))
        elif stack:
            stack.pop()
    return {threads.get(t, str(t)): c for t, c in spent.items()}


def report(path, title):
    data = read_trace(path)
    print(f"\n===== {title} =====")
    totals = sorted(((sum(c.values()), n) for n, c in data.items()), reverse=True)
    print("Threads (ms of processor time): " + ", ".join(f"{n} {t // 1000}" for t, n in totals[:14]))
    groups = {"main": data.get("main", {})}
    rest = collections.Counter()
    for n, c in data.items():
        if n != "main":
            rest.update(c)
    groups["all the other threads"] = rest
    for name, stacks in groups.items():
        whole, own = collections.Counter(), collections.Counter()
        for stack, us in stacks.items():
            own[stack[-1]] += us
            for m in set(stack):
                whole[m] += us
        print(f"-- {name}: Glowfin's own code, with everything it calls (ms)")
        for m, us in [x for x in whole.most_common(3000) if x[0].startswith(APP)][:45]:
            print(f"{us / 1000:8.1f}  {m[len(APP) + 1:]}")
        print(f"-- {name}: everything, with what it calls (ms)")
        for m, us in whole.most_common(60):
            print(f"{us / 1000:8.1f}  {m}")
        print(f"-- {name}: by itself (ms)")
        for m, us in own.most_common(30):
            print(f"{us / 1000:8.1f}  {m}")


def frames():
    out = d.sh(f"dumpsys gfxinfo {PKG}")
    n = re.search(r"Total frames rendered: (\d+)", out)
    slow = re.search(r"Number Slow UI thread: (\d+)", out)
    return (int(n.group(1)) if n else -1), (int(slow.group(1)) if slow else -1)


def record(name, act):
    path = f"/data/local/tmp/{name}.trace"
    d.sh(f"am profile start --sampling {SAMPLE_US} {PKG} {path}")
    act()
    d.sh(f"am profile stop {PKG}")
    time.sleep(4)
    show(name, path)


def show(name, path):
    local = f"{OUT}/{name}.trace"
    d.adb("pull", path, local, timeout=120)
    d.sh(f"rm -f {path}")
    try:
        report(local, name)
    except Exception as e:  # one unreadable recording must not lose the others
        print(f"could not read {name}: {e!r}")


def walk():
    for k in WALK:
        d.sh(f"input keyevent {k}")
        time.sleep(0.45)
    time.sleep(1)


def start(name):
    d.sh(f"am force-stop {PKG}")
    time.sleep(3)
    path = f"/data/local/tmp/{name}.trace"
    d.sh("logcat -c")
    d.sh(f"am start -n {ACT} --start-profiler {path} --sampling {SAMPLE_US}")
    time.sleep(9)
    d.key("DPAD_CENTER", wait=9)
    d.sh(f"am profile stop {PKG}")
    time.sleep(4)
    d.shot(name)
    log = d.sh("logcat -d")
    print(name, re.findall(r"Benflix start-up summary: (.+)", log)[-1:])
    print(name, "memory clean-ups:", len(re.findall(r" GC freed ", log)), "skipped:", re.findall(r"Skipped (\d+) frames", log))
    show(name, path)


def main():
    d.sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    d.sh(f"am start -n {ACT}")
    d.sign_in()
    time.sleep(25)
    start("start-as-installed")
    d.sh(f"cmd package compile -m speed -f {PKG}", timeout=400)
    start("start-prepared")
    d.sign_in()
    time.sleep(5)
    for page in PAGES:
        if not d.open_place(page):
            print(f"could not open {page}")
            continue
        time.sleep(8)
        d.sh(f"dumpsys gfxinfo {PKG} reset")
        time.sleep(10)
        print(f"{page}: pictures drawn in 10 s of doing nothing: {frames()[0]}")
        d.sh(f"dumpsys gfxinfo {PKG} reset")
        walk()
        print(f"{page}: a walk drew {frames()[0]} pictures, {frames()[1]} held up by our own code")
        d.shot(f"page-{page.replace(' ', '')}")
    for page in ["Home", "Movies"]:
        if d.open_place(page):
            time.sleep(8)
            record(f"walk-{page}", walk)

    def title():
        d.key("DPAD_CENTER", wait=6)
        d.key("BACK", wait=3)

    record("open-title-and-back", title)
    print(d.sh(f"dumpsys meminfo {PKG}")[:3500])


def compare():
    d.sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    d.sh(f"am start -n {ACT}")
    d.sign_in()
    time.sleep(25)
    for turn in range(2):
        for name, apk in zip(("before", "after"), BUILDS):
            d.adb("install", "-r", "-g", apk, timeout=300)
            d.sh(f"cmd package compile -m speed -f {PKG}", timeout=400)
            d.sh(f"am force-stop {PKG}")
            time.sleep(5)
            d.sh(f"am start -n {ACT}")
            time.sleep(10)
            d.sign_in()
            time.sleep(8)
            for page in ("Home", "Movies", "Live TV"):
                if not d.open_place(page):
                    print(f"could not open {page}")
                    continue
                time.sleep(8)
                walk()  # the first walk loads the covers, the second is timed
                d.open_place(page)
                time.sleep(4)
                d.shot(f"{name}-{turn}-{page.replace(' ', '')}")
                d.sh(f"dumpsys gfxinfo {PKG} reset")
                walk()
                out = d.sh(f"dumpsys gfxinfo {PKG}")
                took = re.findall(r"(50|90)th (gpu )?percentile: (\d+)ms", out)
                print(f"{page} {name} (turn {turn + 1}): {frames()[0]} pictures, " + ", ".join(f"{'drawing ' if g else ''}{p}% within {ms} ms" for p, g, ms in took), flush=True)


if __name__ == "__main__":
    compare() if BUILDS else main()
