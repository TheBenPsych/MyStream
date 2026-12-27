"""
Glowfin (Ben 2026-12-27, "Build it"): the Server page's two new brains.

1. Something's wrong. The page asks "What's going wrong?" with six plain sentences. Each one runs the checks that
   fit it (the same ones the old tool pages show), says what it found in one sentence and offers the fix:
   GET /api/admin/card/wrongvideo, wrongsound, wrongmissing, wrongaccess, wronggame, wrongslow.
2. What Tower does by itself: seven jobs with how the last run went and one switch each:
   GET /api/admin/card/byitself.

All of them are normal keeper cards (benflix_keeper.add_card). A button may also carry "go": the name of the page
in Glowfin it opens, instead of "do". Rows here are "What was checked".
"""

import threading
import time

try:
    import benflix_quiet as _quiet
except ImportError:  # an older helper that doesn't have it yet
    class _quiet:  # noqa: N801
        @staticmethod
        def noted(where, error):
            return None

_keeper = None
_tools = None
_care = None

BUSY_CPU = 85
OPEN_LOG = {"label": "See what each screen sent", "go": "apphealth"}


def start(keeper, tools=None, care=None):
    """Called once by the helper when it starts, after the other modules added their cards"""
    global _keeper, _tools, _care
    _keeper, _tools, _care = keeper, tools, care
    for name, fn in WRONG.items():
        keeper.add_card(name, fn, _do)
    keeper.add_card("byitself", byitself_card, byitself_do)
    print("Something's wrong: ready", flush=True)


# ---------------------------------------------------------------------------------------------- small helpers


class _Look:
    """What one "Something's wrong" page looked at: the rows, and what it found (the most likely cause first)"""

    def __init__(self):
        self.rows = []
        self.found = []

    def ok(self, text, more=""):
        self.rows.append({"light": "ok", "t": text, "s": more, "acts": []})

    def off(self, text, more="", acts=None):
        self.rows.append({"light": "off", "t": text, "s": more, "acts": acts or []})

    def bad(self, text, more="", acts=None, headline=None, reason=None, light="warn", weight=5):
        """[weight]: how likely it is to be the cause (higher first)"""
        self.rows.append({"light": light, "t": text, "s": more, "acts": acts or []})
        self.found.append({"weight": weight, "headline": headline or text, "reason": reason or more, "acts": acts or [], "row": len(self.rows) - 1})

    def check(self, name, fn):
        """One check that can't be done never stops the others"""
        try:
            fn(self)
        except Exception as e:  # noqa: BLE001 - shown as a grey line
            _quiet.noted("wrong:" + name, e)
            self.off(f"Couldn't check {name}", str(getattr(e, "message", "") or "Tower didn't get an answer.")[:160])

    def card(self, title, fine, why, acts):
        """[fine] and [why]: what to say when nothing was found, with the buttons that help then"""
        self.found.sort(key=lambda f: -f["weight"])
        if self.found:
            top = self.found[0]
            # The main find has the big words and its buttons at the top, so its line below doesn't repeat them
            self.rows[top["row"]]["acts"] = []
            more = len(self.found) - 1
            reason = top["reason"]
            if more:
                reason = (reason.rstrip(". ") + ". " if reason else "") + (
                    "One more thing was found, it's marked below." if more == 1 else f"{more} more things were found, they're marked below."
                )
            order = {"bad": 0, "warn": 1, "ok": 2, "off": 3}
            rows = sorted(self.rows, key=lambda r: order.get(r["light"], 3))
            level = "bad" if any(r["light"] == "bad" for r in rows) else "warn"
            return {"title": title, "intro": "", "level": level, "headline": top["headline"], "reason": reason, "acts": top["acts"] or acts, "rows": rows}
        return {"title": title, "intro": "", "level": "ok", "headline": fine, "reason": why, "acts": acts, "rows": self.rows}


def _and(names):
    names = list(names)
    if len(names) < 2:
        return "".join(names)
    return ", ".join(names[:-1]) + " and " + names[-1]


def _many(n, one, more):
    return f"{n} {one if n == 1 else more}"


def _apps():
    """Tower's apps, or an empty list when Docker can't be asked"""
    return (_tools.apps() if _tools is not None else None) or []


def _app_down(look, words, does, weight=9):
    """The apps with one of these words in their name: a stopped one is found, with Start it again"""
    mine = [a for a in _apps() if any(w in a["name"].lower() for w in words)]
    down = [a for a in mine if a.get("problem")]
    for a in down:
        look.bad(
            f"{a['nice']} isn't running right",
            a.get("status") or "",
            acts=[{"label": "Start it again", "do": "restart:" + a["name"], "ask": f"Start {a['nice']} again now?"}] if a.get("restartable") else [],
            headline=f"{a['nice']} isn't running right",
            reason=f"{a['nice']} {does}.",
            light="bad",
            weight=weight,
        )
    if mine and not down:
        running = [a["nice"] for a in mine if a.get("running")]
        if running:
            look.ok(f"{_and(running[:4])} {'is' if len(running) == 1 else 'are'} running")
    return mine


def _busy_tasks():
    """Jellyfin's own jobs that are running right now"""
    tasks = _keeper._jf("GET", "/ScheduledTasks?isHidden=false") or []
    return [t for t in tasks if isinstance(t, dict) and t.get("State") == "Running"]


def _task_words(t):
    key = str(t.get("Key") or "").lower()
    if key == "refreshlibrary":
        return "looking for new files"
    if "trickplay" in key:
        return "making the small pictures for skipping"
    if "chapter" in key:
        return "making chapter pictures"
    if "subtitle" in key:
        return "looking for subtitles"
    return "on one of Jellyfin's own jobs (" + str(t.get("Name") or "a job") + ")"


def _busy(look):
    """Is Tower too busy to send a video? The usual cause is a library scan at the wrong moment."""
    cpu = _tools.cpu_busy() if _tools is not None else None
    if cpu is not None and cpu >= BUSY_CPU:  # one look can catch a short burst
        time.sleep(1.5)
        cpu = _tools.cpu_busy()
    running = _busy_tasks()
    if cpu is not None and cpu >= BUSY_CPU:
        if running:
            t = running[0]
            done = t.get("CurrentProgressPercentage")
            look.bad(
                f"Tower is {round(cpu)}% busy",
                f"It's {_task_words(t)}" + (f", {round(done)}% done" if done else "") + ".",
                acts=[{"label": "Stop it for now", "do": "stoptask:" + str(t.get("Id"))}, {"label": "Let it finish", "go": "today"}],
                headline=f"Tower is busy {_task_words(t)}",
                reason="That can make videos stop and stutter. It ends by itself, or you can stop it for now and it runs again later.",
                weight=8,
            )
        else:
            look.bad(
                f"Tower is {round(cpu)}% busy",
                "More than usual, so videos can stop and stutter.",
                acts=[{"label": "See what's playing", "go": "now"}, {"label": "Tower's apps", "go": "apps"}],
                headline="Tower is very busy right now",
                reason="Someone's video may be getting converted, or an app is working hard.",
                weight=7,
            )
    else:
        look.ok("Tower isn't too busy" + (f" ({round(cpu)}%)" if cpu is not None else ""), ("It's " + _task_words(running[0]) + " at the same time, which is fine.") if running else "")


def _jellyfin_answers(look):
    try:
        info = _keeper._jf("GET", "/System/Info") or {}
    except Exception as e:  # noqa: BLE001
        if getattr(e, "status", 0) in (403, 503):  # it answers, Tower just isn't signed in to it yet
            look.off("Couldn't ask Jellyfin", str(getattr(e, "message", "")))
            return
        name = _keeper._find_container("jellyfin")
        look.bad(
            "Jellyfin isn't answering",
            "Nothing can play without it.",
            acts=[{"label": "Start it again", "do": "restart:" + name, "ask": "Start Jellyfin again? Anyone watching is stopped for a minute."}] if name else [],
            light="bad",
            weight=10,
        )
        return
    if info.get("HasPendingRestart"):
        look.off("Jellyfin is waiting for a restart", "Only to finish an update. It isn't the cause of this.", [{"label": "Restart it", "go": "chores"}])
    else:
        look.ok("Jellyfin is answering")


def _drives(look):
    if _tools is None:
        return
    d = _tools.drives()
    if not d.get("set_up"):
        return
    bad = [x for x in d.get("drives") or [] if not x["ok"]]
    if bad:
        look.bad(
            f"{_many(len(bad), 'drive has', 'drives have')} warning signs",
            _and(x["name"] for x in bad[:3]),
            acts=[{"label": "See the drives", "go": "drives"}],
            reason="A drive that is wearing out can make videos stop. Tower's drive page says which one.",
            light="bad",
            weight=6,
        )
    elif d.get("drives"):
        look.ok("The drives are healthy")


def _space(look):
    for d in _tools.disks() if _tools is not None else []:
        total = d["used"] + d["free"]
        full = d["used"] / total if total else 0
        if full >= 0.97:
            look.bad("Tower is nearly full", f"{round(full * 100)}% used.", acts=[{"label": "Biggest movies and shows", "go": "space"}],
                     reason="New movies and shows can't come in when there's no room for them.", light="bad", weight=7)
        else:
            look.ok("There's room for new things", f"{_keeper._size(d['free'])} left")


def _another_card(look, name, weight=4, go=None, headline=None):
    """Takes over what another card says, in one line"""
    fn = _keeper.CARDS.get(name)
    if fn is None:
        return None
    c = fn() or {}
    if c.get("level") in ("warn", "bad"):
        acts = [a for a in c.get("acts") or [] if a.get("do") and a.get("label")]
        look.bad(
            c.get("headline") or c.get("title") or name,
            c.get("reason") or "",
            acts=[dict(a, do=f"card:{name}:{a['do']}") for a in acts[:1]] + [{"label": "Show me more", "go": go or name}],
            headline=headline,
            light=c["level"],
            weight=weight,
        )
    elif c.get("level") == "ok" and c.get("headline"):
        look.ok(c["headline"])
    return c


def _sent(look, kinds, days=2):
    """What the TVs, phones and browsers sent by themselves lately"""
    lately = [x for x in _keeper.problems_list(days) if x.get("kind") in kinds]
    if not lately:
        look.ok("No screen sent a playing problem in the last two days")
        return []
    screens = {}
    for x in lately:
        screens[x["device"]] = screens.get(x["device"], 0) + 1
    worst = max(screens, key=screens.get)
    last = lately[0]
    what = f" with {last['what']}" if last.get("what") else ""
    if screens[worst] >= 3:
        look.bad(
            f"{worst} had trouble {screens[worst]} times",
            f"In the last two days. The last one was {_keeper._ago(last['at'])}{what}.",
            acts=[OPEN_LOG],
            headline=f"It keeps happening on {worst}",
            reason="Turn that TV or phone off and on again first. If it keeps going, tell Claude: the notes it sent are already saved.",
            weight=6,
        )
    else:
        look.off(f"{_many(len(lately), 'video', 'videos')} had trouble in the last two days", f"The last one on {last['device']}, {_keeper._ago(last['at'])}{what}. Most then played another way.", [OPEN_LOG])
    return lately


# ---------------------------------------------------------------------------------------------- the six pages


def wrong_video():
    look = _Look()
    look.check("Jellyfin", _jellyfin_answers)
    look.check("how busy Tower is", _busy)
    look.check("converting", lambda x: _another_card(x, "convert", 5))
    look.check("the drives", _drives)
    look.check("what the screens sent", lambda x: _sent(x, ("crash", "fail", "stuck", "slow")))

    def played(x):
        s = _care.playtest_status() if _care is not None else None
        if not s or not s.get("on"):
            return
        broken = s.get("broken") or []
        if broken:
            x.bad(f"{_many(len(broken), 'video is', 'videos are')} damaged", _and(str(b.get("name") or "A title") for b in broken[:3]),
                  acts=[{"label": "See which ones", "go": "tidy"}], reason="Tower tests new videos at night, and these didn't play right. Another copy fixes it.", weight=3)
        else:
            x.ok("New videos played fine when Tower tested them")

    look.check("the night test", played)
    return look.card(
        "A video won't play",
        "Tower looks fine",
        "Nothing here would stop a video, so it's most likely that one TV or that one file. While it plays, open Fix a problem in the player, or check the TV itself.",
        [{"label": "Check this device", "go": "devicecheck"}, {"label": "Can Tower send it fast enough?", "go": "speedtest"}],
    )


def wrong_sound():
    look = _Look()
    look.check("the sound and subtitle job", lambda x: _another_card(x, "tvready", 5))

    def off(x):
        c = _keeper.CARDS["tvready"]() if "tvready" in _keeper.CARDS else {}
        if c.get("level") == "off" and c.get("headline") == "Turned off":
            x.bad("Getting sound ready for every TV is off", "Some TVs stay silent on some movies without it.",
                  acts=[{"label": "Turn it on", "do": "card:tvready:on"}], reason="Tower can add a sound track every TV can play. That job is turned off.", weight=7)

    look.check("the job's switch", off)

    def told(x):
        words = ("sound", "audio", "subtitle", "language", "quiet", "words")
        mine = [r for r in _keeper._reports() if any(w in r["problem"].lower() for w in words) and time.time() - r["at"] < 14 * 86400]
        if mine:
            x.off(f"{_many(len(mine), 'person', 'people')} told you about this" if len(mine) > 1 else "Someone told you about this",
                  f"{mine[0]['title']}: {mine[0]['problem']}, {_keeper._ago(mine[0]['at'])}", [{"label": "See it", "go": "problems"}])
        else:
            x.ok("Nobody else said anything about sound or words lately")

    look.check("what people reported", told)
    look.check("what the screens sent", lambda x: _sent(x, ("fixer", "fallback")))
    look.check("Jellyfin", _jellyfin_answers)
    return look.card(
        "The sound or words are wrong",
        "Fix it while the video plays",
        "In the player, Fix a problem has a No sound button, and the subtitle menu has Subtitles are early or late. Both fix the one you're watching.",
        [{"label": "Tidy the names of sound and subtitles", "go": "tracks"}, {"label": "Check this device", "go": "devicecheck"}],
    )


def wrong_missing():
    look = _Look()
    if _tools is not None:
        look.check(
            "the download apps",
            lambda x: _app_down(x, ("angler", "harbor", "sonarr", "radarr", "qbittorrent", "prowlarr", "jellyseerr", "overseerr", "seerr"), "is one of the apps that brings in new movies and shows"),
        )

        def coming(x):
            rows, problems = _tools.downloads()
            stuck = [d for d in rows if d.get("stuck")]
            for d in stuck[:4]:
                x.bad(
                    f"{d['title']} is stuck",
                    d.get("why") or "",
                    acts=[
                        {"label": "Get another copy", "do": f"replace:{d['app']}:{d['id']}", "ask": f"Throw this download of {d['title']} away and look for another copy?"},
                        {"label": "Leave it", "go": "today"},
                    ],
                    reason=(d.get("why") or "It stopped on the way").rstrip(".") + ". Getting another copy usually fixes it.",
                    weight=8,
                )
            if len(stuck) > 4:
                x.off(f"{len(stuck) - 4} more are stuck", "", [{"label": "See them all", "go": "downloads"}])
            moving = len(rows) - len(stuck)
            if moving:
                x.ok(f"{_many(moving, 'thing is', 'things are')} coming in now", _and(d["title"] for d in rows if not d.get("stuck"))[:140])
            elif not stuck:
                x.off("Nothing is coming in right now", "It may still be looking, or it isn't out yet to buy or stream.")
            for p in problems[:2]:
                x.bad("The download list couldn't be read", p, weight=6)

        look.check("downloads", coming)
        look.check("room on Tower", _space)

    def looked(x):
        tasks = _keeper._jf("GET", "/ScheduledTasks?isHidden=false") or []
        t = next((t for t in tasks if isinstance(t, dict) and t.get("Key") == "RefreshLibrary"), None)
        if not t:
            return
        if t.get("State") == "Running":
            x.ok("Tower is looking for new files right now")
            return
        last = t.get("LastExecutionResult") or {}
        if str(last.get("Status") or "Completed") not in ("Completed", "Cancelled"):
            x.bad("The last look for new files didn't finish", "", acts=[{"label": "Look again", "do": "scan"}], reason="So something new can be on Tower without showing up yet.", weight=7)
        else:
            x.ok("Tower's last look for new files went fine")

    look.check("the last look for new files", looked)
    look.check("the outside sites", lambda x: _another_card(x, "sources", 3))
    return look.card(
        "A movie or episode is missing",
        "Nothing is stuck",
        "If it's already on Tower, looking for new files makes it show up. If you asked for it lately, it comes in by itself as soon as a good copy is out.",
        [{"label": "Look for new files", "do": "scan"}, {"label": "Missing episodes", "go": "missing"}, {"label": "Everything asked for", "go": "requests"}],
    )


def wrong_access():
    look = _Look()
    look.check("Jellyfin", _jellyfin_answers)

    def people(x):
        users = _keeper._jf("GET", "/Users") or []
        shut = [u for u in users if (u.get("Policy") or {}).get("IsDisabled")]
        for u in shut[:4]:
            name = u.get("Name") or "Someone"
            x.bad(
                f"{name} is turned off",
                "Too many wrong passwords in a row does this, or someone turned it off.",
                acts=[{"label": f"Let {name} back in", "do": "enable:" + str(u.get("Id")), "ask": f"Turn {name}'s profile back on?"}, {"label": "People", "go": "people"}],
                headline=f"{name}'s profile is turned off",
                reason="That happens after too many wrong passwords in a row, or when someone turns it off. They can't get in until it's back on.",
                weight=8,
            )
        home = [u.get("Name") or "Someone" for u in users if (u.get("Policy") or {}).get("EnableRemoteAccess") is False and not (u.get("Policy") or {}).get("IsDisabled")]
        if home:
            x.off(f"{_and(home[:4])} can only watch at your house", "You can change that on their page.", [{"label": "People", "go": "people"}])
        if not shut:
            x.ok("Nobody is locked out")

    look.check("people's profiles", people)
    look.check("watching away from home", lambda x: _another_card(x, "away", 7))
    return look.card(
        "Someone can't get in",
        "Everyone is allowed in",
        "The usual reason is a wrong password. Give them a new one: you'll see it on the next screen so you can send it to them.",
        [{"label": "Give someone a new password", "go": "people"}, {"label": "Check from outside again", "do": "card:away:now"}],
    )


def wrong_game():
    look = _Look()
    if _tools is not None:
        look.check("the games app", lambda x: _app_down(x, ("romm", "wolf", "gamestream"), "is where the games live"))
    look.check("game streaming", lambda x: _another_card(x, "gamestream", 6))
    look.check("each device", lambda x: _another_card(x, "gamechecks", 3))
    look.check("how busy Tower is", _busy)
    return look.card(
        "A game won't start",
        "The games side looks fine",
        "Close the game and open it again. If it still won't start, the list of games that failed says why.",
        [{"label": "Games that didn't start", "go": "games"}, {"label": "Game streaming", "go": "gamestream"}],
    )


def wrong_slow():
    look = _Look()
    look.check("how busy Tower is", _busy)
    look.check("Tower itself", lambda x: _another_card(x, "health", 6))
    if _tools is not None:

        def memory(x):
            m = _tools.memory_busy()
            if m is None:
                return
            if m >= 93:
                x.bad(f"Tower's memory is {round(m)}% full", "Apps get slow or stop when it runs out.", acts=[{"label": "Tower's apps", "go": "apps"}], weight=5)
            else:
                x.ok(f"There's memory to spare ({round(m)}% used)")

        def apps(x):
            down = [a for a in _apps() if a.get("problem")]
            for a in down[:4]:
                x.bad(f"{a['nice']} isn't running right", a.get("status") or "",
                      acts=[{"label": "Start it again", "do": "restart:" + a["name"], "ask": f"Start {a['nice']} again now?"}] if a.get("restartable") else [], light="bad", weight=7)
            if not down:
                x.ok("Every app on Tower is running")

        look.check("memory", memory)
        look.check("Tower's apps", apps)
        look.check("the drives", _drives)
        look.check("room on Tower", _space)
    look.check("room for apps", lambda x: _another_card(x, "dockerspace", 5))

    def where(x):
        at = [a for a in (_keeper._addresses() if _keeper._addresses else []) if isinstance(a, str)]
        if at:
            x.off("A TV can't find Tower?", "Put the TV on the same Wi-Fi as Tower. If it asks for an address, type " + at[0] + ".")

    look.check("Tower's address", where)
    return look.card(
        "Tower is slow or off",
        "Tower is running well",
        "It's on, not busy, and every app is running. If one TV can't find it, turn that TV off and on and check it's on your home Wi-Fi.",
        [{"label": "How fast each screen is", "go": "speed"}, {"label": "Check this device", "go": "devicecheck"}],
    )


WRONG = {
    "wrongvideo": wrong_video,
    "wrongsound": wrong_sound,
    "wrongmissing": wrong_missing,
    "wrongaccess": wrong_access,
    "wronggame": wrong_game,
    "wrongslow": wrong_slow,
}


def _do(do):
    """The fix buttons on the six pages"""
    what, _, rest = do.partition(":")
    if what == "restart" and rest and _tools is not None:
        return _tools.restart_app(rest)["message"]
    if what == "replace" and _tools is not None:
        app, _, queue_id = rest.partition(":")
        return _tools.download_action(app, queue_id, "replace")["message"]
    if what == "stoptask" and rest:
        if not any(str(t.get("Id")) == rest for t in _busy_tasks()):
            return "It already finished."
        _keeper._jf("DELETE", "/ScheduledTasks/Running/" + _clean_id(rest))
        return "Stopped for now. It runs again by itself later."
    if what == "scan":
        _keeper._jf("POST", "/Library/Refresh")
        return "Looking for new files now. New movies and shows show up as they're found."
    if what == "enable" and rest:
        user = _keeper._jf("GET", "/Users/" + _clean_id(rest)) or {}
        policy = user.get("Policy")
        if not isinstance(policy, dict):
            return "Couldn't read that profile. Try again in a moment."
        policy["IsDisabled"] = False
        policy["InvalidLoginAttemptCount"] = 0
        _keeper._jf("POST", f"/Users/{_clean_id(rest)}/Policy", policy)
        return f"{user.get('Name') or 'They'} can sign in again."
    if what == "card":
        name, _, button = rest.partition(":")
        return _press(name, button)
    return "Glowfin didn't understand that button."


def _clean_id(text):
    return "".join(ch for ch in str(text) if ch.isalnum() or ch == "-")


def _press(name, button):
    """Presses a button of another card (through the keeper, so every card works the same way)"""
    answer = _keeper.admin_route("POST", f"/api/admin/card/{name}/do", lambda: {"do": button})
    return (answer[1] or {}).get("message") or "Done." if answer else "Glowfin didn't understand that button."


# ---------------------------------------------------------------------------------------------- by itself

# id, what it does in plain words, the card with everything about it, the keeper jobs it stands for
BY_ITSELF = (
    ("updates", "Update the apps", "updates", ()),
    ("unstick", "Restart an app that gets stuck", "unstick", ()),
    ("dockerspace", "Clear out old files", "dockerspace", ()),
    ("tvready", "Get sound and subtitles ready for every TV", "tvready", ()),
    ("anime", "Put anime movies and specials with their shows", "animemovies", ("specials", "extras")),
    ("playtest", "Test new videos before you watch", None, ("playtest",)),
    ("backup", "Save a safety copy of Glowfin", "backup", ("backup",)),
)
OFF_WARNING = {
    "backup": "Turn the safety copy off? If Tower breaks, everyone's profiles and settings could be lost.",
    "tvready": "Turn this off? Some TVs stay silent on some movies without it.",
}
_flip = threading.Lock()


def _is_on(job_id, card, jobs):
    if jobs:
        return not any(_keeper.is_off(j) for j in jobs)
    if card == "updates":  # this one starts off, and its button flips it
        return any(a.get("do") == "toggle" and a.get("label") == "Turn off" for a in (_keeper.CARDS[card]() or {}).get("acts") or [])
    return any(a.get("do") == "off" for a in (_keeper.CARDS[card]() or {}).get("acts") or [])


def _last_words(job_id, card, jobs):
    """How the last run went, in a few words, and its light"""
    if job_id == "playtest":
        s = _care.playtest_status() if _care is not None else {}
        broken = len(s.get("broken") or [])
        week = s.get("checked_this_week") or 0
        if broken:
            return "warn", f"{_many(broken, 'video needs', 'videos need')} a look"
        return "ok", f"{_many(week, 'video', 'videos')} tested this week, all fine" if week else "Runs tonight"
    c = _keeper.CARDS[card]() or {}
    return c.get("level") or "ok", c.get("headline") or ""


def byitself_card():
    rows, on_count, bad = [], 0, 0
    for job_id, title, card, jobs in BY_ITSELF:
        if (card and card not in _keeper.CARDS) or (job_id == "playtest" and _care is None):
            continue
        try:
            on = _is_on(job_id, card, jobs)
            level, words = _last_words(job_id, card, jobs) if on else ("off", "Turned off")
        except Exception as e:  # noqa: BLE001 - one job that can't answer never hides the others
            _quiet.noted("wrong:byitself", e)
            on, level, words = True, "off", "Couldn't ask it just now"
        on_count += on
        bad += level in ("warn", "bad")
        act = {"label": "Turn off" if on else "Turn on", "do": f"{job_id}:{'off' if on else 'on'}"}
        if on and job_id in OFF_WARNING:
            act["ask"] = OFF_WARNING[job_id]
        rows.append({"id": job_id, "light": level, "t": title, "s": words, "on": on, "go": card or "tidy", "acts": [act]})
    return {
        "title": "What Tower does by itself",
        "intro": "",
        "level": "warn" if bad else "ok",
        "headline": f"{_many(bad, 'job needs', 'jobs need')} a look" if bad else "All of it is going well",
        "reason": f"{on_count} of {len(rows)} are on. Most of it happens at night, while nobody is watching.",
        "acts": [],
        "rows": rows,
    }


def byitself_do(do):
    job_id, _, want = do.partition(":")
    found = next((x for x in BY_ITSELF if x[0] == job_id), None)
    if not found or want not in ("on", "off"):
        return "Glowfin didn't understand that button."
    _, title, card, jobs = found
    with _flip:  # two quick presses can't undo each other
        if _is_on(job_id, card, jobs) == (want == "on"):
            return "It's already " + want + "."
        if jobs:
            for j in jobs:
                _keeper.set_off(j, want == "off")
        else:
            _press(card, "toggle" if card == "updates" else want)
    return f"{title}: {want}."
