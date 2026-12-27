#!/usr/bin/env python3
"""
The Finish check (Ben 2026-12-15, "Glowfin Finish" F8).

Glowfin looks finished when every page takes its text sizes, corners, colours and speeds from the
one rulebook (app: ui/theme/BenflixSystem.kt and GlowfinTheme.kt; browser: the variables at the top
of server/web/css/benflix.css). This check counts the places that type their own instead, file by file,
and compares them with the counts written down in baseline.json.

  python3 tools/finish/check.py            fail if any file has MORE hand-typed values than before
  python3 tools/finish/check.py --update   write today's counts down (after you lowered them, or when
                                           a special case truly needs its own value: say why in the PR)

It only ever lets the numbers go down. Games, Kids, the player, drawn covers, the logo, Top 10
numbers and subtitles keep their own looks and are left out.
"""
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
UI = os.path.join(ROOT, "app/src/main/java/com/github/damontecres/wholphin/ui")
WEB = os.path.join(ROOT, "server/web")
BASELINE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "baseline.json")

# Places with a look of their own
# The games themselves keep their looks; the Games pages you browse follow the rulebook like any page
SKIP_DIRS = ("theme/", "playback/", "games/party/", "games/ember/", "games/puzzles/", "games/table/", "games/turns/", "games/oneremote/")
SKIP_NAMES = (
    "Cover", "Screensaver", "Reef", "Avatar", "Kids", "Logo", "GlowRank", "Intro", "Subtitle", "Lobby",
    "GuessTheMovie", "HigherLower", "MovieGame", "GameRoulette", "BoxArt", "FitScreen",
)

KOTLIN = {
    "text size": re.compile(r"fontSize\s*=\s*\d+(?:\.\d+)?\.sp\b"),
    "corner": re.compile(r"RoundedCornerShape\(\s*\d+(?:\.\d+)?\.dp\s*\)"),
    "colour": re.compile(r"\bColor\(0x[0-9A-Fa-f]{6,8}\)"),
    "see-through white": re.compile(r"Color\.White\.copy\(\s*alpha"),
    "speed": re.compile(r"\btween\(\s*(?:durationMillis\s*=\s*)?\d+"),
}
ADVICE = {
    "text size": "use BenflixType (hero, pageTitle, rowName, body, small, tag)",
    "corner": "use BenflixShapes (Small, Card, Panel, Pill, Round)",
    "colour": "use BenflixColors or the theme's look colours",
    "see-through white": "use BenflixColors (Text, Soft, Dim) for words and Line for lines",
    "speed": "use BenflixMotion (enter, exit, IN_MS, OUT_MS, SLOW_MS)",
}
WEB_ADVICE = {
    "text size": "use var(--fs-1) to var(--fs-6): 12, 14, 16, 20, 26, 34",
    "corner": "use var(--r-s), var(--r-c), var(--r-p) or var(--r-pill)",
    "speed": "use var(--t-out), var(--t-in) or var(--t-slow)",
}
CSS = {
    "text size": re.compile(r"font-size\s*:\s*([0-9.]+px)"),
    "corner": re.compile(r"border-radius\s*:\s*([0-9.]+px)"),
    "speed": re.compile(r"transition[^;{}]*?\b([0-9.]+m?s)\b"),
}


def kotlin_files():
    for folder, _, names in os.walk(UI):
        for name in sorted(names):
            if not name.endswith(".kt"):
                continue
            rel = os.path.relpath(os.path.join(folder, name), UI).replace(os.sep, "/")
            if rel.startswith(SKIP_DIRS) or any(word in name for word in SKIP_NAMES):
                continue
            yield rel


def count():
    """{"app": {file: {kind: how many}}, "browser": {file: {kind: how many different values}}}"""
    app = {}
    for rel in kotlin_files():
        with open(os.path.join(UI, rel), encoding="utf-8") as f:
            text = f.read()
        found = {kind: len(rx.findall(text)) for kind, rx in KOTLIN.items()}
        found = {kind: n for kind, n in found.items() if n}
        if found:
            app[rel] = found
    browser = {}
    for name in sorted(os.listdir(os.path.join(WEB, "css"))):
        if not name.endswith(".css") or name == "reader.css":  # the book reader keeps its own look
            continue
        with open(os.path.join(WEB, "css", name), encoding="utf-8") as f:
            text = f.read()
        # how many places type a size, corner or speed by hand instead of using a named step
        # (--fs-1 to --fs-6, --r-s / --r-c / --r-p / --r-pill, --t-out / --t-in / --t-slow)
        found = {kind: len(rx.findall(text)) for kind, rx in CSS.items()}
        browser["css/" + name] = {kind: n for kind, n in found.items() if n}
    return {"app": app, "browser": browser}


def lines_with(rel, kind):
    out = []
    with open(os.path.join(UI, rel), encoding="utf-8") as f:
        for number, line in enumerate(f, 1):
            if KOTLIN[kind].search(line):
                out.append(f"      line {number}: {line.strip()[:110]}")
    return out


def totals(counts):
    sums = {}
    for files in counts.values():
        for kinds in files.values():
            for kind, n in kinds.items():
                sums[kind] = sums.get(kind, 0) + n
    return sums


def main():
    now = count()
    if "--update" in sys.argv:
        with open(BASELINE, "w", encoding="utf-8") as f:
            json.dump(now, f, indent=1, sort_keys=True)
            f.write("\n")
        print("Wrote today's counts to tools/finish/baseline.json:", totals(now))
        return 0
    with open(BASELINE, encoding="utf-8") as f:
        before = json.load(f)
    problems = []
    for rel, kinds in now["app"].items():
        for kind, n in kinds.items():
            was = before.get("app", {}).get(rel, {}).get(kind, 0)
            if n > was:
                problems.append(
                    f"  {rel}: {n} hand-typed {kind} values (was {was}). Please {ADVICE[kind]}.\n"
                    + "\n".join(lines_with(rel, kind))
                )
    for name, kinds in now["browser"].items():
        for kind, n in kinds.items():
            was = before.get("browser", {}).get(name, {}).get(kind, 0)
            if n > was:
                problems.append(
                    f"  server/web/{name}: {n} hand-typed {kind} values (was {was}). Please {WEB_ADVICE[kind]}."
                )
    if problems:
        print("The Finish check found new hand-typed values. Glowfin stays tidy by taking these from the rulebook:\n")
        print("\n".join(problems))
        print(
            "\nIf a value truly has to be special, run `python3 tools/finish/check.py --update`, "
            "commit baseline.json and say why in the pull request."
        )
        return 1
    print("Finish check passed. Hand-typed values left:", totals(now), "(was", str(totals(before)) + ")")
    return 0


if __name__ == "__main__":
    sys.exit(main())
